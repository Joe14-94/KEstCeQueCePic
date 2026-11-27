package fr.kestcequecepic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("À propos") },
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
            Text("KEstCeQueCePic", style = MaterialTheme.typography.titleLarge)
            Text("Version 0.1 — prototype (M0)", style = MaterialTheme.typography.bodySmall)

            SectionTitle("Vie privée")
            Body(
                "Aucune connexion réseau : l'application ne demande même pas la " +
                    "permission INTERNET, Android lui interdit physiquement d'accéder au réseau. " +
                    "Pas de traceur, pas de publicité, pas de compte : aucune donnée ne quitte " +
                    "jamais votre appareil.",
            )

            SectionTitle("Comment ça marche ?")
            Body(
                "Votre position vient du GPS (récepteur satellite, fonctionne en mode avion) " +
                    "et l'orientation de la boussole vient des capteurs du téléphone. " +
                    "Les noms et altitudes des sommets sont superposés à l'image de la caméra " +
                    "en temps réel. Pincez l'écran pour zoomer (jusqu'à ×8), tapez une " +
                    "étiquette pour ouvrir la fiche détaillée du sommet.",
            )

            SectionTitle("Boussole et déclinaison")
            Body(
                "La boussole pointe le nord magnétique, pas le nord géographique : l'écart " +
                    "(la « déclinaison ») va de quelques degrés en France à plus de 10° en " +
                    "Islande ou en Laponie. KEstCeQueCePic corrige automatiquement cet écart " +
                    "grâce au modèle magnétique mondial WMM2025 de la NOAA, calculé " +
                    "entièrement hors-ligne sur votre appareil.",
            )

            SectionTitle("Sources des données")
            Body(
                "Cette version contient un jeu de démonstration d'une soixantaine de sommets " +
                    "européens emblématiques (positions approchées). À venir : la base complète " +
                    "des sommets d'Europe issue d'OpenStreetMap (© Les contributeurs " +
                    "OpenStreetMap sous licence ODbL) et le modèle de terrain Copernicus DEM " +
                    "(« Contains modified Copernicus data »), tous deux embarqués dans l'app.",
            )

            SectionTitle("Boussole imprécise ?")
            Body(
                "Décrivez un « 8 » avec le téléphone, puis éloignez-vous des masses métalliques " +
                    "et aimants. Un réglage manuel de décalage magnétique est prévu dans une " +
                    "prochaine version.",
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
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}
