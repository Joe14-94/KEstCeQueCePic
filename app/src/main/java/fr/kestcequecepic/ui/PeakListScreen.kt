package fr.kestcequecepic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.kestcequecepic.AppViewModel
import fr.kestcequecepic.core.trueAzimuthDeg
import fr.kestcequecepic.core.wrap180
import fr.kestcequecepic.data.PeakSight
import fr.kestcequecepic.data.Visibility

/**
 * Liste des sommets autour (triés par distance) + recherche par nom.
 * Taper une ligne : retour camera + fiche du sommet ouverte.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeakListScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onPoiList: () -> Unit,
    onSelect: (PeakSight) -> Unit,
) {
    val sights by vm.sights.collectAsStateWithLifecycle()
    val position by vm.position.collectAsStateWithLifecycle()
    val angles by vm.angles.collectAsStateWithLifecycle()
    val declination by vm.declinationDeg.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PeakSight>?>(null) }

    // Capteurs actifs uniquement ici (fleches de direction) — pas ailleurs.
    DisposableEffect(Unit) {
        vm.startOrientation()
        onDispose { vm.stopOrientation() }
    }

    LaunchedEffect(query) {
        results = if (query.isBlank()) null else vm.searchSights(query)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (results == null) "Sommets autour" else "Recherche") },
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
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                placeholder = { Text("Où est… ? (ex. Mont Blanc)") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
            )
            TextButton(
                onClick = onPoiList,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                Text("📌 Mes points personnels (POI) — favoris, waypoints, export GPX")
            }

            val items = results ?: sights.sortedBy { it.groundDistKm }
            val hasPosition = position != null
            if (items.isEmpty()) {
                Text(
                    text = if (results == null) {
                        "Aucun sommet dans un rayon de 300 km.\nVérifiez votre position (icône crayon sur la vue caméra)."
                    } else {
                        "Aucun sommet ne correspond à cette recherche."
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(items, key = { it.peak.id }) { sight ->
                        val cameraAzDeg =
                            if (hasPosition) trueAzimuthDeg(angles.azimuthDeg, declination) else null
                        PeakRow(
                            sight = sight,
                            hasPosition = hasPosition,
                            cameraAzDeg = cameraAzDeg,
                            onClick = { onSelect(sight) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeakRow(
    sight: PeakSight,
    hasPosition: Boolean,
    cameraAzDeg: Double?,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val arrowDeg = cameraAzDeg?.let { wrap180(sight.azDeg - it) }
        if (arrowDeg != null) {
            val (stemArgb, dotArgb) = markerColors(sight)
            Icon(
                Icons.Filled.ArrowUpward,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(arrowDeg.toFloat()),
                tint = Color(dotArgb),
            )
        } else {
            Spacer(Modifier.size(20.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Text(
                sight.displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
            if (hasPosition && sight.groundDistKm > 0.0) {
                Text(
                    text = subText(sight) +
                        when (sight.visibility) {
                            Visibility.HIDDEN -> " · masqué"
                            Visibility.DIMMED -> " · derrière une crête"
                            Visibility.VISIBLE -> ""
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (hasPosition && sight.groundDistKm > 0.0) {
            Text(
                "%.0f°".format(sight.azDeg),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
