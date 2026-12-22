package fr.kestcequecepic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.kestcequecepic.AppViewModel
import kotlinx.coroutines.delay

/**
 * Écran de diagnostic capteurs : lit les valeurs BRUTES et les compteurs
 * — si la boussole est figée, cet écran dit OÙ la chaîne casse
 * (capteur absent ? événements reçus ? azimut muet ?).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(vm: AppViewModel, onBack: () -> Unit) {
    var snap by remember { mutableStateOf(vm.readDiagnostics()) }
    var running by remember { mutableStateOf(true) }

    // Sans capteurs démarrés, cet écran montrait des valeurs figées et accusait
    // à tort la boussole (v0.7.1). Les flux lus en instantané par
    // readDiagnostics() doivent aussi rester abonnés, sinon ils se périment.
    SensorsWhileVisible(vm, withBaroAnchor = true)
    vm.position.collectAsStateWithLifecycle()
    vm.declinationDeg.collectAsStateWithLifecycle()
    vm.horizon.collectAsStateWithLifecycle()

    // Rafraîchit toutes les 500 ms tant que l'écran est ouvert.
    LaunchedEffect(Unit) {
        while (running) {
            snap = vm.readDiagnostics()
            delay(500)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnostic capteurs") },
                navigationIcon = {
                    IconButton(onClick = { running = false; onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DiagTitle("Capteur d'orientation")
            DiagRow("Type", snap.rotationSensorName)
            DiagRow(
                "Événements reçus",
                if (snap.lastEventAgeMs < 0) "— (capteurs démarrés ?)" else "${snap.eventCount}",
            )
            DiagRow(
                "Âge du dernier événement",
                if (snap.lastEventAgeMs < 0) "—" else "${snap.lastEventAgeMs} ms",
            )

            DiagTitle("Angles bruts (capteur)")
            DiagRow("Azimut", "%.2f°".format(snap.azimuthDeg))
            DiagRow("Tangage", "%.2f°".format(snap.pitchDeg))
            DiagRow("Roulis", "%.2f°".format(snap.rollDeg))

            DiagTitle("Corrections")
            DiagRow("Déclinaison magnétique", "%+.2f°".format(snap.declinationDeg))

            DiagTitle("Magnétomètre")
            DiagRow(
                "Champ mesuré",
                if (snap.magMeasuredMicroT <= 0f) "—" else "%.1f µT".format(snap.magMeasuredMicroT),
            )
            DiagRow(
                "Champ attendu (WMM)",
                snap.magExpectedMicroT?.let { "%.1f µT".format(it) } ?: "—",
            )

            DiagTitle("Baromètre")
            DiagRow(
                "Altitude ancrée",
                snap.baroAltitudeM?.let { "${"%.0f".format(it)} m" } ?: "— (pas encore ancrée)",
            )

            DiagTitle("Position")
            DiagRow("Source", snap.positionSource)
            DiagRow("Coordonnées", snap.positionCoords)
            DiagRow("GPS activé", snap.gpsEnabled.toString())

            DiagTitle("Terrain (M2)")
            DiagRow("Pack embarqué", snap.terrainAvailable.toString())
            DiagRow(
                "Horizon calculé",
                if (snap.horizonComputed) {
                    "%.1f° à %.1f°".format(snap.horizonMinDeg ?: 0f, snap.horizonMaxDeg ?: 0f)
                } else {
                    "non"
                },
            )

            DiagTitle("Base de sommets")
            DiagRow("Source", snap.dataSource.name)

            Text(
                "⚠ Cet écran doit se rafraîchir seul toutes les 500 ms.\n" +
                    "Si l'azimut change quand vous tournez le téléphone mais pas la vue " +
                    "caméra, le problème est logiciel — rapportez ces valeurs.\n" +
                    "Si l'azimut ne bouge pas ici : capteur absent ou bloqué au niveau système.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
            Button(onClick = { snap = vm.readDiagnostics() }, modifier = Modifier.fillMaxWidth()) {
                Text("Rafraîchir maintenant")
            }
        }
    }
}

@Composable
private fun DiagTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun DiagRow(label: String, value: String) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}
