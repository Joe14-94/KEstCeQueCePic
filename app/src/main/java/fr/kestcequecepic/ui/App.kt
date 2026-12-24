package fr.kestcequecepic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.kestcequecepic.AppViewModel
import fr.kestcequecepic.data.PeakSight

// Theme sombre permanent : l'AR se superpose a la camera, la lisibilite prime.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD4A8),
    background = Color(0xFF0B1418),
    surface = Color(0xFF0F1B20),
    surfaceVariant = Color(0xFF182629),
    onSurface = Color(0xFFE2EDE9),
    onBackground = Color(0xFFE2EDE9),
)

private enum class Screen { Camera, PeakList, ManualPosition, Settings, Diagnostics, PoiList, About }

@Composable
fun KApp() {
    MaterialTheme(colorScheme = DarkColors) {
        val vm: AppViewModel = viewModel()
        var screen by rememberSaveable { mutableStateOf(Screen.Camera) }
        // Sommet selectionne (fiche) — partage entre la vue camera et la liste.
        var selectedSight by remember { mutableStateOf<PeakSight?>(null) }

        // NB : les capteurs sont demarrés/arretés PAR ÉCRAN (CameraScreen,
        // PeakListScreen) — rien ne tourne sur Réglages/À propos (autonomie).

        // « Quoi de neuf » : detecte automatiquement une version nouvellement
        // installee (changelog embarque, 100 % hors-ligne).
        val whatsNew by vm.whatsNew.collectAsStateWithLifecycle()
        whatsNew?.let { (version, firstInstall) ->
            WhatsNewDialog(
                version = version,
                isFirstInstall = firstInstall,
                onDismiss = { vm.dismissWhatsNew() },
                onOpenHistory = {
                    vm.dismissWhatsNew()
                    screen = Screen.About
                },
            )
        }

        // Nouvelle version publiée (vérification opt-in) — après « Quoi de neuf ».
        val updateNotice by vm.updateNotice.collectAsStateWithLifecycle()
        if (whatsNew == null) {
            updateNotice?.let { release ->
                UpdateDialog(
                    release = release,
                    installedVersion = vm.installedVersion,
                    onDismiss = { ignore -> vm.dismissUpdateNotice(ignore) },
                )
            }
        }

        // Bouton RETOUR d'Android (audit v0.7.0 : il quittait l'app depuis
        // n'importe quel écran). Retour = écran parent ; sur la caméra, il
        // ferme d'abord la fiche ouverte, puis laisse le système quitter.
        val panorama by vm.panorama.collectAsStateWithLifecycle()
        BackHandler(enabled = screen != Screen.Camera || selectedSight != null || panorama != null) {
            when {
                screen != Screen.Camera -> screen = parentOf(screen)
                selectedSight != null -> selectedSight = null
                else -> vm.leavePanorama()
            }
        }

        when (screen) {
            Screen.Camera -> CameraScreen(
                vm = vm,
                selectedSight = selectedSight,
                onSelectSight = { selectedSight = it },
                onManualPosition = { screen = Screen.ManualPosition },
                onAbout = { screen = Screen.About },
                onPeakList = { screen = Screen.PeakList },
                onSettings = { screen = Screen.Settings },
            )
            Screen.PeakList -> PeakListScreen(
                vm = vm,
                onBack = { screen = Screen.Camera },
                onPoiList = { screen = Screen.PoiList },
                onSelect = { sight ->
                    selectedSight = sight
                    screen = Screen.Camera
                },
            )
            Screen.PoiList -> PoiListScreen(
                vm = vm,
                onBack = { screen = Screen.PeakList },
                onGoCamera = { screen = Screen.Camera },
            )
            Screen.ManualPosition -> ManualPositionScreen(
                vm = vm,
                onBack = { screen = Screen.Camera },
            )
            Screen.Settings -> SettingsScreen(
                vm = vm,
                onBack = { screen = Screen.Camera },
                onDiagnostics = { screen = Screen.Diagnostics },
            )
            Screen.Diagnostics -> DiagnosticsScreen(vm = vm, onBack = { screen = Screen.Settings })
            Screen.About -> AboutScreen(onBack = { screen = Screen.Camera })
        }
    }
}

/** Écran parent (celui où ramène le bouton retour). */
private fun parentOf(screen: Screen): Screen = when (screen) {
    Screen.PoiList -> Screen.PeakList
    Screen.Diagnostics -> Screen.Settings
    else -> Screen.Camera
}
