package fr.kestcequecepic.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import fr.kestcequecepic.AppViewModel
import fr.kestcequecepic.core.PoiGpx
import fr.kestcequecepic.core.trueAzimuthDeg
import fr.kestcequecepic.core.wrap180
import fr.kestcequecepic.data.FavPoint

/**
 * « Mes points » : liste de TOUS les favoris et waypoints personnels,
 * independamment de la position courante (contrairement a la vue camera
 * qui ne montre que le rayon de 300 km). Suppression, export GPX et
 * import GPX — le fichier va dans Téléchargements/KEstCeQueCePic/.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoiListScreen(vm: AppViewModel, onBack: () -> Unit, onGoCamera: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val position by vm.position.collectAsStateWithLifecycle()
    val angles by vm.angles.collectAsStateWithLifecycle()
    val cameraAz by vm.cameraAzimuthDeg.collectAsStateWithLifecycle()

    // L'écart « à N° de la visée » exige des capteurs actifs (azimut figé avant).
    SensorsWhileVisible(vm)

    // Import GPX via le sélecteur de fichiers (SAF, aucune permission).
    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        // Parse hors du thread principal (audit) ; on compte les AJOUTS réels.
        scope.launch {
            val points = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PoiGpx.parse(context, uri) }
            if (points.isEmpty()) {
                Toast.makeText(context, "Aucun <wpt> trouvé dans ce fichier", Toast.LENGTH_LONG).show()
            } else {
                val added = vm.importPoints(points)
                Toast.makeText(
                    context,
                    "$added point(s) importé(s) (${points.size} lus)",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val snackbar = remember { SnackbarHostState() }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Mes points (${favorites.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val msg = withContext(Dispatchers.IO) { PoiGpx.export(context, favorites) }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = "Exporter en GPX")
                    }
                    IconButton(onClick = { importPicker.launch("*/*") }) {
                        Icon(Icons.Filled.FileUpload, contentDescription = "Importer un GPX")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (favorites.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Aucun point enregistré.",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Créez un waypoint depuis la position manuelle (icône crayon → " +
                            "« Enregistrer comme waypoint perso »), ou ajoutez un sommet " +
                            "en favori (cœur dans sa fiche), ou importez un fichier GPX.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                val cameraAz = if (position != null) cameraAz else null
                LazyColumn(Modifier.fillMaxSize()) {
                    items(favorites, key = { it.id }) { fav ->
                        PoiRow(
                            fav = fav,
                            cameraAzDeg = cameraAz,
                            position = position,
                            onDelete = {
                                val index = favorites.indexOfFirst { it.id == fav.id }
                                vm.removePoint(fav.id)
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    val answer = snackbar.showSnackbar(
                                        message = "« ${fav.name} » supprimé",
                                        actionLabel = "Annuler",
                                        duration = SnackbarDuration.Long,
                                    )
                                    if (answer == SnackbarResult.ActionPerformed) vm.restorePoint(fav, index)
                                }
                            },
                            onSetPosition = {
                                vm.setManualPosition(true, fav.latDeg, fav.lonDeg, fav.eleM.toFloat())
                                onGoCamera()
                            },
                        )
                    }
                }
            }
            Text(
                "Export GPX → Téléchargements/KEstCeQueCePic/POI_<date>.gpx " +
                    "(réutilisable dans OsmAnd, Gaia GPS, Garmin…).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun PoiRow(
    fav: FavPoint,
    cameraAzDeg: Double?,
    position: fr.kestcequecepic.core.Position?,
    onDelete: () -> Unit,
    onSetPosition: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Place,
            contentDescription = null,
            tint = if (fav.custom) Color(0xFF6EC1FF) else Color(0xFF7FD4A8),
            modifier = Modifier.size(22.dp),
        )
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                fav.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
            val distText = position?.let {
                val dx = (fav.lonDeg - it.lonDeg) * 111.32 *
                    Math.cos(Math.toRadians(it.latDeg))
                val dy = (fav.latDeg - it.latDeg) * 111.32
                val d = Math.sqrt(dx * dx + dy * dy)
                val az = Math.toDegrees(Math.atan2(dx, dy)).let { a -> ((a % 360) + 360) % 360 }
                val arrow = cameraAzDeg?.let { " · à ${wrap180(az - it).toInt()}° de la visée" }
                "%.1f km · %.0f°%s".format(d, az, arrow ?: "")
            } ?: ""
            Text(
                "%.5f, %.5f · %.0f m".format(fav.latDeg, fav.lonDeg, fav.eleM.toFloat()) +
                    (if (distText.isNotEmpty()) " · $distText" else ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = "Supprimer",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Raccourci direct : active la position manuelle à ce POI.
        IconButton(onClick = onSetPosition) {
            Icon(
                Icons.Filled.MyLocation,
                contentDescription = "S'y positionner (position manuelle)",
                tint = Color(0xFF6EC1FF),
            )
        }
    }
}
