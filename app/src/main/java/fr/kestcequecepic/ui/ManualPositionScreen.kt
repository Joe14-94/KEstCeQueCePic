package fr.kestcequecepic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.kestcequecepic.AppViewModel

/**
 * Position manuelle : simuler la vue depuis n'importe quel point
 * (sommet, col, ville...) pour preparer une sortie.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualPositionScreen(vm: AppViewModel, onBack: () -> Unit) {
    val position by vm.position.collectAsStateWithLifecycle()

    var lat by remember {
        mutableStateOf(position?.latDeg?.let { fmt5(it) } ?: "")
    }
    var lon by remember {
        mutableStateOf(position?.lonDeg?.let { fmt5(it) } ?: "")
    }
    var alt by remember {
        mutableStateOf(position?.altM?.takeIf { it != 0.0 }?.let { fmt0(it) } ?: "")
    }
    var manualEnabled by remember { mutableStateOf(position?.isManual ?: false) }
    var waypointName by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Position manuelle") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Retour",
                        )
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Simulez la vue depuis n'importe quel point pour préparer une course, " +
                    "même sans jamais vous déplacer.",
            )
            OutlinedTextField(
                value = lat,
                onValueChange = { lat = it },
                label = { Text("Latitude (°, ex. 45.9231)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = lon,
                onValueChange = { lon = it },
                label = { Text("Longitude (°, ex. 6.8702)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = alt,
                onValueChange = { alt = it },
                label = { Text("Altitude (m)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = waypointName,
                onValueChange = { waypointName = it },
                label = { Text("Nom du waypoint (optionnel, ex. « mon bivouac »)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = manualEnabled, onCheckedChange = { manualEnabled = it })
                Text("Activer la position manuelle", Modifier.padding(start = 8.dp))
            }

            val parsedLat = lat.replace(',', '.').toDoubleOrNull()
            val parsedLon = lon.replace(',', '.').toDoubleOrNull()
            val parsedAlt = alt.replace(',', '.').toDoubleOrNull() ?: 0.0
            val valid = parsedLat != null && parsedLon != null &&
                parsedLat in -90.0..90.0 && parsedLon in -180.0..180.0

            Button(
                onClick = {
                    vm.setManualPosition(
                        manualEnabled,
                        parsedLat ?: 0.0,
                        parsedLon ?: 0.0,
                        parsedAlt.toFloat(),
                    )
                    onBack()
                },
                enabled = valid,
            ) {
                Text(if (manualEnabled) "Enregistrer et utiliser" else "Enregistrer (GPS actif)")
            }
            TextButton(
                onClick = {
                    vm.setManualPosition(false, parsedLat ?: 0.0, parsedLon ?: 0.0, 0f)
                    onBack()
                },
            ) {
                Text("Revenir au GPS")
            }
            if (valid) {
                TextButton(
                    onClick = {
                        vm.addCustomPoint(
                            waypointName,
                            parsedLat ?: 0.0,
                            parsedLon ?: 0.0,
                            parsedAlt.toInt(),
                        )
                        onBack()
                    },
                ) {
                    Text("📌 Enregistrer comme waypoint perso")
                }
            }
        }
    }
}

private fun fmt5(v: Double): String = "%.5f".format(v)

private fun fmt0(v: Double): String = "%.0f".format(v)
