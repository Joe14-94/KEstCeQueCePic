package fr.kestcequecepic.data

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Une version publiée et ses améliorations (français). */
data class AppVersion(
    val versionCode: Int,
    val versionName: String,
    val date: String,
    val headline: String,
    val improvements: List<String>,
)

/**
 * Historique des versions, EMBARQUE dans l'APK (aucun réseau requis).
 *
 * Procédure à chaque publication :
 * 1. bump `versionCode` / `versionName` dans app/build.gradle.kts ;
 * 2. ajouter l'entrée correspondante EN TÊTE de [versions] ;
 * 3. mettre la date réelle de publication.
 * L'écran « Quoi de neuf » s'affichera automatiquement chez les utilisateurs
 * lors du premier lancement après mise à jour.
 */
object Changelog {

    const val RELEASES_URL = "https://github.com/Joe14-94/KEstCeQueCePic/releases"

    val versions: List<AppVersion> = listOf(
        AppVersion(
            versionCode = 2,
            versionName = "0.1.1",
            date = "à paraître",
            headline = "Paysage, noms français, altitude barométrique",
            improvements = listOf(
                "Utilisable en portrait ET en paysage : axes capteurs et champ de vision " +
                    "recalculés, caméra sans interruption à la rotation",
                "Noms français des sommets quand OpenStreetMap les connaît " +
                    "(réglage « Locaux / Français » — ex. Matterhorn → Cervin)",
                "Altitude barométrique ancrée sur le GPS : dénivelés Δ affinés à ±5 m " +
                    "sur les téléphones équipés d'un baromètre",
                "Écran « Quoi de neuf » à chaque installation d'une nouvelle version, " +
                    "et historique complet dans À propos",
                "Vérification des mises à jour en un tap, via votre navigateur " +
                    "(l'app reste sans permission INTERNET)",
            ),
        ),
        AppVersion(
            versionCode = 1,
            versionName = "0.1.0",
            date = "27 nov. 2026",
            headline = "Première version publique (alpha)",
            improvements = listOf(
                "Vue caméra AR : noms, altitudes, dénivelés et distances superposés au paysage",
                "Boussole corrigée automatiquement de la déclinaison magnétique " +
                    "(modèle WMM2025 de la NOAA, embarqué et validé)",
                "Fiche détaillée au tap : distance à vol d'oiseau, mon altitude, dénivelé, " +
                    "azimut, élévation angulaire, direction de visée",
                "Recherche « Où est… ? » et liste des sommets autour, avec flèches de direction",
                "Favoris, waypoints personnels, position manuelle, zoom ×8, " +
                    "photo avec étiquettes gravées, lampe torche",
                "Alertes : champ magnétique perturbé, GPS désactivé",
                "100 % hors-ligne : aucune permission INTERNET, aucun traceur, " +
                    "aucune donnée ne quitte l'appareil",
            ),
        ),
    )

    /** Ouvre la page des versions dans le NAVIGATEUR (aucune permission requise). */
    fun openReleasesPage(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_URL)),
            )
        }
    }
}
