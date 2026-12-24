package fr.kestcequecepic.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.kestcequecepic.core.Accessibility.Access
import fr.kestcequecepic.core.SacLevel
import fr.kestcequecepic.core.wrap180
import fr.kestcequecepic.data.PeakKind
import fr.kestcequecepic.data.PeakSight
import fr.kestcequecepic.data.Visibility
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Fiche detail d'un sommet, affichee en bas de l'ecran quand on tape
 * une etiquette. Reste au-dessus de la camera, se ferme par ✕ ou en
 * tapant ailleurs. Le coeur ajoute/retire le sommet des favoris.
 */
@Composable
fun PeakDetailSheet(
    sight: PeakSight,
    myAltM: Double,
    myAltSource: String, // "manuelle", "GPS" ou "barométrique"
    cameraAzDeg: Double?,
    cameraElDeg: Double,
    calibAzOffsetDeg: Double,
    calibElOffsetDeg: Double,
    etaInfo: fr.kestcequecepic.AppViewModel.EtaInfo? = null,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    onCalibrate: () -> Unit,
    canCalibrate: Boolean,
    onViewFromHere: () -> Unit,
    onDismiss: () -> Unit,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
) {
    // Un autre sommet = une fiche lue depuis le début.
    val scroll = remember(sight.peak.id) { ScrollState(0) }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(12.dp)
            .navigationBarsPadding(),
        color = Color(0xE60F1B20),
        contentColor = Color(0xFFE2EDE9),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            Modifier
                .heightIn(max = maxHeight)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sight.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Favori",
                        tint = if (favorite) Color(0xFF7FD4A8) else Color(0xFFB9C7C4),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Fermer",
                        tint = Color(0xFFB9C7C4),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))

            // Titre, favori et fermeture restent fixes ; le détail défile. Sans cela,
            // la fin de la fiche était inaccessible en paysage.
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(scroll),
            ) {
                cameraAzDeg?.let { camAz ->
                    val delta = wrap180(sight.azDeg - camAz)
                    val direction = when {
                        abs(delta) < 4.0 -> "en face ✓"
                        delta > 0 -> "→ %d° à droite".format(abs(delta).roundToInt())
                        else -> "← %d° à gauche".format(abs(delta).roundToInt())
                    }
                    DetailRow("Direction de visée", direction)
                }
                DetailRow(
                    "Type",
                    if (sight.peak.kind == PeakKind.SADDLE) "Col" else "Sommet",
                )
                DetailRow(
                    "Altitude du sommet",
                    if (sight.peak.eleM > 0) "${fmtInt(sight.peak.eleM)} m" else "—",
                )
                DetailRow(
                    "Mon altitude ($myAltSource)",
                    if (myAltM > 1.0) "${fmtInt(myAltM.roundToInt())} m" else "—",
                )
                DetailRow(
                    "Dénivelé (sommet − moi)",
                    if (sight.dEleM != 0) "Δ%+d m".format(sight.dEleM) else "—",
                )
                DetailRow("Distance à vol d'oiseau", "%.1f km".format(sight.groundDistKm))
                etaInfo?.let { eta ->
                    // Libellés PRUDENTS (audit v0.7.0) : l'estimation suit la ligne
                    // droite sur un terrain à ~460 m/pixel. Elle ne connaît ni les
                    // sentiers réels, ni les falaises, ni les glaciers.
                    val (accessText, warn) = accessLabel(eta.access, eta.sacLevel, eta.maxSlopeDeg)
                    DetailRow("Accès", accessText, if (warn) Color(0xFFFFC178) else Color.Unspecified)
                    eta.etaText?.let { DetailRow("Temps indicatif (ligne droite)", it) }
                    if (eta.dPlusM > 0 || eta.dMinusM > 0) {
                        DetailRow(
                            "Dénivelés (ligne droite)",
                            "+${eta.dPlusM} m / −${eta.dMinusM} m",
                        )
                    }
                    Text(
                        "Estimation à vol d'oiseau sur un modèle de terrain grossier : " +
                            "ce n'est PAS un itinéraire. Vérifiez sur une carte, la météo " +
                            "et les conditions avant de partir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB9C7C4),
                        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                    )
                }
                DetailRow("Azimut", "%.0f° (%s)".format(sight.azDeg, octant(sight.azDeg)))
                DetailRow("Élévation angulaire", "%+.1f°".format(sight.elDeg))
                if (sight.occluded) {
                    DetailRow(
                        "Relief",
                        when (sight.visibility) {
                            Visibility.HIDDEN -> "fortement masqué derrière une crête — invisible depuis ici"
                            Visibility.DIMMED -> "légèrement sous la ligne de crête — probablement masqué"
                            Visibility.VISIBLE -> "visible"
                        },
                    )
                }
                OutlinedButton(
                    onClick = onViewFromHere,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                ) {
                    Text("Voir le panorama depuis ici")
                }
                // --- Calibration par repère connu ---
                if (cameraAzDeg != null && canCalibrate) {
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onCalibrate,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("🎯 Je vise ce repère droit devant — calibrer")
                    }
                    if (calibAzOffsetDeg != 0.0 || calibElOffsetDeg != 0.0) {
                        Text(
                            "Offset de calibration actif : %+.1f° az, %+.1f° élév.".format(
                                calibAzOffsetDeg,
                                calibElOffsetDeg,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF7FD4A8),
                        )
                    }
                }
                DetailRow(
                    "Coordonnées",
                    "${fmtCoord(sight.peak.latDeg, "N", "S")} · ${fmtCoord(sight.peak.lonDeg, "E", "O")}",
                )
            }
        }
    }
}

/** Texte d'accès, et vrai s'il s'agit d'un avertissement. */
internal fun accessLabel(access: Access, sac: SacLevel, slopeDeg: Double): Pair<String, Boolean> =
    when (access) {
        Access.HIKING -> "sentier coté $sac" to false
        Access.STEEP -> "⚠ sentier coté $sac, pente raide (~%.0f°)".format(slopeDeg) to true
        Access.UNRATED_TRAIL -> "⚠ tracé de difficulté inconnue" to true
        Access.NO_TRAIL -> "⚠ aucun sentier connu jusqu'ici" to true
        Access.TECHNICAL ->
            if (sac >= SacLevel.T4) "⚠ itinéraire alpin coté $sac" to true
            else "⚠ probablement technique" to true
    }

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFB9C7C4),
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            color = valueColor,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}
