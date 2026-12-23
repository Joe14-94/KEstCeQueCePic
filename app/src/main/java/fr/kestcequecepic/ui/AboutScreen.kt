package fr.kestcequecepic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.kestcequecepic.core.CrashJournal
import fr.kestcequecepic.data.Changelog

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
            Text("Version ${Changelog.versions.first().versionName}", style = MaterialTheme.typography.bodySmall)

            SectionTitle("Vie privée")
            Body(
                "Aucune connexion réseau par défaut : tout fonctionne hors-ligne (mode avion). " +
                    "Seule exception, si vous l'activez dans Réglages : « Me prévenir des nouvelles " +
                    "versions » interroge au plus une fois par jour la page publique GitHub, sans " +
                    "envoyer ni position ni identifiant. " +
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

            SectionTitle("Sources et crédits")
            Body(
                "Bases des sommets, cols et sentiers d'Europe embarquées : © Les contributeurs OpenStreetMap, " +
                    "licence ODbL — attribués ici et sur chaque photo prise depuis l'app.",
            )
            Body(
                "Modèle de terrain (silhouettes d'horizon) : tuiles Terrarium (AWS Open Data) " +
                    "— sources SRTM (NASA) et GMTED2010 (USGS), domaine public ; en Europe, " +
                    "elles intègrent l'EU-DEM : « Contains modified Copernicus data ».",
            )
            Body(
                "Modèle magnétique mondial WMM2025 : coefficients NOAA/NCEI, domaine public.",
            )

            SectionTitle("Boussole imprécise ?")
            Body(
                "Décrivez un « 8 » avec le téléphone, puis éloignez-vous des masses métalliques " +
                    "et aimants. Si un écart subsiste : visez un sommet connu, ouvrez sa fiche et " +
                    "touchez « calibrer », ou réglez le décalage dans Réglages > Boussole.",
            )

            SectionTitle("Historique des versions")
            Changelog.versions.forEachIndexed { index, v ->
                var expanded by remember { mutableStateOf(index == 0) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                        .padding(vertical = 6.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("v${v.versionName}", fontWeight = FontWeight.Bold)
                        Text(v.date, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        v.headline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (expanded) {
                        v.improvements.forEach { item ->
                            Text(
                                "•  $item",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }
            }
            SectionTitle("Licence et sources")
            Body(
                "Code : GNU GPLv3 — les versions modifiées distribuées doivent publier " +
                    "leurs sources. Sommets : © Les contributeurs OpenStreetMap " +
                    "et sentiers (ODbL). Modèle magnétique WMM2025 (NOAA, domaine public). " +
                    "Terrain : SRTM, GMTED2010 et EU-DEM (tuiles Terrarium).",
            )
            SectionTitle("Signaler un problème")
            val context = LocalContext.current
            val lastCrash = remember { CrashJournal.lastReport(context) }
            if (lastCrash != null) {
                Body(
                    "Dernier plantage enregistré (journal 100 % local, copiez ce " +
                        "texte pour le rapporter) :",
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        lastCrash,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            } else {
                Body("Aucun plantage enregistré.")
            }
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
