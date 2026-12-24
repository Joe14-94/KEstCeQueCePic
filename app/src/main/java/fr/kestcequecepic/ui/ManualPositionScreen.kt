package fr.kestcequecepic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MenuAnchorType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.kestcequecepic.AppViewModel
import fr.kestcequecepic.data.PeakSight
import kotlinx.coroutines.delay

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
    var waypointName by remember { mutableStateOf("") }

    // Recherche par nom : évite de devoir connaître les coordonnées.
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PeakSight>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        searched = false
        if (query.isBlank()) {
            results = emptyList()
        } else {
            delay(200) // une recherche par pause de frappe, pas par lettre
            results = vm.searchSights(query).take(6)
            searched = query.trim().length >= 2
        }
    }

    // POI perso enregistrés : choisir un point existant remplit les champs.
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    var poiExpanded by remember { mutableStateOf(false) }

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
                value = query,
                onValueChange = { query = it },
                label = { Text("Chercher un sommet ou un col") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            results.forEach { sight ->
                TextButton(
                    onClick = {
                        lat = fmt5(sight.peak.latDeg)
                        lon = fmt5(sight.peak.lonDeg)
                        alt = if (sight.peak.eleM > 0) sight.peak.eleM.toString() else ""
                        waypointName = sight.displayName
                        query = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        sight.displayName +
                            (if (sight.peak.eleM > 0) " · ${sight.peak.eleM} m" else "") +
                            (if (sight.groundDistKm > 0) " · à %.0f km".format(sight.groundDistKm) else ""),
                    )
                }
            }
            if (searched && results.isEmpty()) Text("Aucun sommet ni col trouvé.")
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
                label = { Text("Altitude (m) — vide : niveau du sol") },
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
            // Choisir un POI déjà enregistré remplit lat/lon/alt + le nom.
            if (favorites.isNotEmpty()) {
                ExposedDropdownMenuBox(
                    expanded = poiExpanded,
                    onExpandedChange = { poiExpanded = it },
                ) {
                    OutlinedTextField(
                        value = "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("📌 Choisir un POI enregistré…") },
                        trailingIcon = {
                            Icon(
                                Icons.Filled.ArrowDropDown,
                                contentDescription = null,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(),
                    )
                    DropdownMenu(
                        expanded = poiExpanded,
                        onDismissRequest = { poiExpanded = false },
                    ) {
                        favorites.forEach { fav ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "${fav.name} · %.4f, %.4f".format(fav.latDeg, fav.lonDeg),
                                    )
                                },
                                onClick = {
                                    lat = fmt5(fav.latDeg)
                                    lon = fmt5(fav.lonDeg)
                                    alt = fmt0(fav.eleM.toDouble())
                                    waypointName = fav.name
                                    poiExpanded = false
                                },
                            )
                        }
                    }
                }
            }
            val isManual = position?.isManual == true
            Text(
                if (isManual) "Position manuelle en cours d'utilisation."
                else "L'application utilise actuellement le GPS.",
            )

            val parsedLat = lat.replace(',', '.').toDoubleOrNull()
            val parsedLon = lon.replace(',', '.').toDoubleOrNull()
            val parsedAlt = alt.replace(',', '.').toDoubleOrNull() ?: 0.0
            val valid = parsedLat != null && parsedLon != null &&
                parsedLat in -90.0..90.0 && parsedLon in -180.0..180.0

            Button(
                onClick = {
                    vm.viewFrom(
                        parsedLat ?: 0.0,
                        parsedLon ?: 0.0,
                        parsedAlt,
                        waypointName.ifBlank { null },
                    )
                    onBack()
                },
                enabled = valid,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Voir le panorama depuis ce point")
            }
            OutlinedButton(
                onClick = {
                    vm.leavePanorama()
                    vm.setManualPosition(
                        true,
                        parsedLat ?: 0.0,
                        parsedLon ?: 0.0,
                        parsedAlt.toFloat(),
                    )
                    onBack()
                },
                enabled = valid,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Garder la caméra avec cette position")
            }
            if (isManual) {
                TextButton(
                    onClick = {
                        vm.backToGps()
                        onBack()
                    },
                ) {
                    Text("Revenir au GPS")
                }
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
