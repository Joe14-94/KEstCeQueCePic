package fr.kestcequecepic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.kestcequecepic.AppViewModel
import fr.kestcequecepic.DataSource
import fr.kestcequecepic.data.Changelog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit, onDiagnostics: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val dataSource by vm.dataSource.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Réglages") },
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
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            SectionTitle("Étiquettes à l'écran")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Peu", "Normal", "Beaucoup").forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = settings.labelDensity == index,
                        onClick = { vm.setLabelDensity(index) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                    ) {
                        Text(label)
                    }
                }
            }
            SettingSwitch(
                label = "Afficher les cols",
                hint = "Repères « col » (violet, préfixe « col · ») en plus des sommets, " +
                    "issus d'OpenStreetMap (natural=saddle).",
                checked = settings.showSaddles,
                onCheckedChange = { vm.setShowSaddles(it) },
            )
            Text(
                "Règle le nombre de sommets lointains (plus de 15 km), choisis parmi ceux que " +
                    "le relief ne cache pas, dans chaque direction. Vos favoris passent en premier.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionTitle("Noms des sommets")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Locaux", "Français").forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = settings.nameLanguage == index,
                        onClick = { vm.setNameLanguage(index) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                    ) {
                        Text(label)
                    }
                }
            }
            Text(
                "« Locaux » affiche le nom du pays d'origine (ex. Matterhorn) ; " +
                    "« Français » le nom français quand OpenStreetMap le connaît (ex. Cervin).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionTitle("Mon allure (pour le temps estimé)")
            Text(
                "Règle de Naismith-Douglas ajustée à votre niveau. Le temps estimé " +
                    "apparaît dans la fiche d'un sommet/col (uniquement si l'accès n'est " +
                    "pas technique).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PaceSlider("Vitesse à plat", settings.paceFlatKmh, 3.0..7.0, "%.1f km/h") {
                vm.setPace(it, settings.paceUpMph, settings.paceDownMph, settings.paceTerrainFactor)
            }
            PaceSlider("Montée", settings.paceUpMph, 200.0..1000.0, "%.0f m/h") {
                vm.setPace(settings.paceFlatKmh, it, settings.paceDownMph, settings.paceTerrainFactor)
            }
            PaceSlider("Descente", settings.paceDownMph, 400.0..2000.0, "%.0f m/h") {
                vm.setPace(settings.paceFlatKmh, settings.paceUpMph, it, settings.paceTerrainFactor)
            }
            PaceSlider("Facteur terrain (éboulis, neige)", settings.paceTerrainFactor, 1.0..1.5, "×%.2f") {
                vm.setPace(settings.paceFlatKmh, settings.paceUpMph, settings.paceDownMph, it)
            }
            SettingSwitch(
                label = "Afficher le temps même si accès technique",
                hint = "Par défaut, pas de temps estimé si l'accès est alpin (T4 et plus), très raide, " +
                    "ou sans sentier connu au-dessus de 2 500 m.",
                checked = settings.etaOnTechnical,
                onCheckedChange = { vm.setEtaOnTechnical(it) },
            )
            SettingSwitch(
                label = "Surimpression des sentiers",
                hint = "Sentiers proches (5 km) tracés dans la vue caméra, masqués derrière le relief. " +
                    "Couleur = difficulté SAC : bleu T1 facile · orange T2 montagne · " +
                    "rouge-orange T3 exigeant · rouge T4 alpin · violet T5-T6 alpin difficile · " +
                    "gris non renseigné. Le tracé et sa difficulté viennent d'OpenStreetMap : " +
                    "vérifiez toujours sur une carte et sur place.",
                checked = settings.showTrails,
                onCheckedChange = { vm.setShowTrails(it) },
            )

            SectionTitle("Boussole")
            Text(
                "La déclinaison magnétique est corrigée automatiquement (modèle WMM2025). " +
                    "Si un écart subsiste (perturbation locale), ajustez-le ici : le décalage " +
                    "est soustrait de l'azimut mesuré.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Décalage manuel : %+.1f°".format(settings.compassOffsetDeg),
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = settings.compassOffsetDeg.toFloat(),
                onValueChange = { vm.setCompassOffset(it.toDouble()) },
                valueRange = -20f..20f,
                steps = 79, // pas de 0,5°
            )
            if (settings.calibAzOffsetDeg != 0.0 || settings.calibElOffsetDeg != 0.0) {
                Text(
                    "Calibration par repère : %+.1f° az, %+.1f° élév.".format(
                        settings.calibAzOffsetDeg,
                        settings.calibElOffsetDeg,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF7FD4A8),
                )
                TextButton(onClick = { vm.resetCalibration() }) {
                    Text("Réinitialiser la calibration par repère")
                }
            }

            SectionTitle("Écran")
            SettingSwitch(
                label = "Garder l'écran allumé",
                hint = "Empêche la mise en veille sur la vue caméra.",
                checked = settings.keepScreenOn,
                onCheckedChange = { vm.setKeepScreenOn(it) },
            )
            if (vm.hasBaroSensor) {
                SettingSwitch(
                    label = "Altitude barométrique",
                    hint = "Affine l'altitude GPS avec le baromètre du téléphone (±5 m au lieu de ±30 m) — dénivelés Δ plus précis.",
                    checked = settings.baroAltitude,
                    onCheckedChange = { vm.setUseBaroAltitude(it) },
                )
            }
            SettingSwitch(
                label = "Luminosité maximale",
                hint = "Force la luminosité à 100 % pendant la vue caméra (plein soleil).",
                checked = settings.maxBrightness,
                onCheckedChange = { vm.setMaxBrightness(it) },
            )

            SectionTitle("Diagnostic")
            Text(
                "Boussole ou vue suspectes ? Cet écran lit les valeurs brutes des " +
                    "capteurs et localise précisément où la chaîne casse.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onDiagnostics) {
                Text("Diagnostic capteurs")
            }

            SectionTitle("Mises à jour")
            Text(
                "Version installée : ${vm.installedVersion}",
                style = MaterialTheme.typography.bodyMedium,
            )
            val updateState by vm.updateState.collectAsStateWithLifecycle()
            SettingSwitch(
                label = "Me prévenir des nouvelles versions",
                hint = "Désactivé par défaut. Une fois par jour au plus, l'application " +
                    "interroge la page publique des versions sur GitHub (seul accès réseau " +
                    "de l'application) : aucune position, aucun identifiant n'est envoyé, " +
                    "rien ne se télécharge sans vous.",
                checked = settings.updateCheck,
                onCheckedChange = { vm.setUpdateCheck(it) },
            )
            Text(
                when (val st = updateState) {
                    AppViewModel.UpdateState.Idle -> ""
                    AppViewModel.UpdateState.Checking -> "Vérification en cours…"
                    AppViewModel.UpdateState.UpToDate -> "✓ Vous avez la dernière version."
                    is AppViewModel.UpdateState.Available ->
                        "Nouvelle version disponible : ${st.release.versionName}"
                    is AppViewModel.UpdateState.Failed -> "Vérification impossible : ${st.reason}"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (updateState is AppViewModel.UpdateState.Available) {
                    Color(0xFF7FD4A8)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.checkForUpdate(manual = true) },
                    enabled = updateState != AppViewModel.UpdateState.Checking,
                ) {
                    Text("Vérifier maintenant")
                }
                TextButton(onClick = { Changelog.openReleasesPage(context) }) {
                    Text("Page des versions")
                }
            }

            SectionTitle("Données")
            Text(
                when (dataSource) {
                    DataSource.PREPARING_EUROPE ->
                        "Préparation de la base des sommets d'Europe (copie initiale)…"
                    DataSource.EUROPE ->
                        "Base des sommets d'Europe active.\n" +
                            "Données © Les contributeurs OpenStreetMap, licence ODbL."
                    DataSource.DEMO ->
                        "Base d'Europe illisible : une soixantaine de repères de secours seulement.\n" +
                            "Libérez de l'espace de stockage puis relancez l'application."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun PaceSlider(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    format: String,
    onChange: (Double) -> Unit,
) {
    Column {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                format.format(value),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toDouble()) },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
        )
    }
}

@Composable
private fun SettingSwitch(
    label: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
