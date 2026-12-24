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
            versionCode = 26,
            versionName = "0.9.0",
            date = "24 déc. 2026",
            headline = "Panorama au doigt, vue depuis n'importe quel sommet",
            improvements = listOf(
                "🏔 Bouton « Panorama » : relief dessiné, orienté au doigt, sans caméra ni " +
                    "boussole — pour préparer une sortie chez soi",
                "« Voir le panorama depuis ici » dans la fiche d'un sommet et dans vos points",
                "Position manuelle : recherche d'un sommet ou d'un col par son nom",
                "En panorama, choisir un sommet dans la liste tourne la vue vers lui",
                "Depuis un sommet, les repères situés nettement en contrebas ne sont plus " +
                    "considérés à tort comme masqués",
            ),
        ),
        AppVersion(
            versionCode = 25,
            versionName = "0.8.1",
            date = "23 déc. 2026",
            headline = "Retrouver un sommet, fiche plus pratique",
            improvements = listOf(
                "🎯 Le sommet choisi est entouré dans la vue ; hors champ, une flèche indique " +
                    "de quel côté tourner et de combien de degrés",
                "La fiche défile : tout son contenu est accessible, aussi en paysage",
                "Lampe et bouton photo masqués quand une fiche est ouverte (ils la recouvraient)",
                "Toucher le texte de la fiche ne la ferme plus",
                "Position manuelle : interrupteur sans effet retiré, état actuel indiqué",
            ),
        ),
        AppVersion(
            versionCode = 24,
            versionName = "0.8.0",
            date = "22 déc. 2026",
            headline = "Sommets lointains vraiment visibles, recherche par mot",
            improvements = listOf(
                "⛰ Sommets lointains choisis parmi ceux que le relief ne cache pas, dans " +
                    "chaque direction (avant : les plus hauts à 300 km, souvent invisibles)",
                "🔎 Recherche sur n'importe quel mot du nom, dans tous les ordres : " +
                    "« belledonne », « col galibier », « grossglockner »",
                "Toucher une étiquette ouvre le bon sommet même après avoir tourné",
                "Zoom limité à ce que la caméra permet : les étiquettes ne se décalent plus",
                "📷 Photos : sentiers inclus ; un échec affiche un message au lieu de planter",
                "Favoris en vert et affichés en priorité ; suppression annulable",
                "Alertes (boussole, base illisible) visibles aussi en paysage",
                "Temps et dénivelé corrigés vers les cols sans altitude connue",
            ),
        ),
        AppVersion(
            versionCode = 23,
            versionName = "0.7.2",
            date = "22 déc. 2026",
            headline = "Mode paysage réparé, sommets cachés à tort retrouvés",
            improvements = listOf(
                "Mode paysage : la direction de visée était fausse, elle est recalculée " +
                    "pour les 4 orientations d'écran",
                "⛰ Sommets et cols masqués seulement par le relief situé DEVANT eux " +
                    "(avant : aussi par les crêtes situées derrière)",
                "Étiquettes, crête et sentiers placés en perspective réelle : plus de " +
                    "décalage vers les bords de l'écran, ni en visant haut",
                "⚠ Fiche : accès annoncé d'après les sentiers cotés qui arrivent au repère ; " +
                    "sinon « difficulté inconnue », « aucun sentier connu » ou « technique »",
                "Position manuelle sans altitude : sol du relief utilisé partout, y compris " +
                    "sous 600 m",
                "Diagnostic et « Mes points » : capteurs réellement actifs",
                "Autorisations accordées dans les réglages Android prises en compte au retour",
                "Capteurs et GPS arrêtés quand l'application passe en arrière-plan",
                "GPS accepté même si l'heure du téléphone est fausse",
            ),
        ),
        AppVersion(
            versionCode = 22,
            versionName = "0.7.1",
            date = "5 déc. 2026",
            headline = "Cols visibles, sentiers des Alpes, sommets bien placés",
            improvements = listOf(
                "⛰ Cols : étiquette sous le repère — elles perdaient toujours la place face " +
                    "aux sommets plus hauts (0 col affiché à Pralognan)",
                "Position manuelle sans altitude : sommets et crête calculés depuis le sol " +
                    "du relief (avant : sommets vus depuis 0 m, très au-dessus de la crête)",
                "Cols et sommets sans altitude en base : placés sur le relief, plus sous terre",
                "🛤 Sentiers des Alpes occidentales et orientales, Vosges, Forêt-Noire et " +
                    "Tatras : zones vides dans la base précédente (erreur serveur ignorée). " +
                    "Base complète : 640 932 sentiers à < 150 m d'un sommet ou col nommé",
                "Base sommets/cols complétée : 376 613 repères (+51 280), dont 32 666 cols",
                "🔔 Nouvelle option « Me prévenir des nouvelles versions » (Réglages, " +
                    "désactivée par défaut) : une fenêtre signale la version publiée sur GitHub. " +
                    "C'est le seul accès réseau de l'app, anonyme et au plus une fois par jour",
                "+ sentiers projetés sur le relief avec masquage, temps de marche prudent, " +
                    "bouton retour Android, alerte de calibration de la boussole",
            ),
        ),
        AppVersion(
            versionCode = 21,
            versionName = "0.7.0",
            date = "29 nov. 2026",
            headline = "Sentiers en surimpression dans la vue caméra",
            improvements = listOf(
                "🛤 Surimpression des sentiers OSM (path/footway/track) passant près des " +
                    "repères, projetés dans la vue caméra — couleur selon la difficulté " +
                    "(sac_scale : bleu facile → rouge alpin)",
                "Base sentiers embarquée, filtrée et décimée (uniquement à < 200 m d'un " +
                    "repère nommé) ; interrupteur dans Réglages",
                "+ rendu multi-couches du relief et correction de distorsion optique (moteurs testés)",
            ),
        ),
        AppVersion(
            versionCode = 20,
            versionName = "0.6.3",
            date = "29 nov. 2026",
            headline = "Second audit : roulis, GPX, favoris, géoïde exact, listes alignées",
            improvements = listOf(
                "🔴 Roulis : rotation autour du CENTRE de l'écran (l'ancien code décalait " +
                    "de ~110 px à 5°) ; le tap sur étiquette et les photos suivent la même rotation",
                "🟠 Altitude GPS exacte via AltitudeConverterCompat (EGM96 embarqué par AndroidX)",
                "🟠 Import GPX sur thread IO (withContext) ; favoris écrits de façon atomique",
                "🟠 COARSE déclarée dans le manifeste ; listes POI/sommets alignées sur l'azimut calibré",
                "🟠 Photos : pied de page ODbL en ASCII propre + roulis appliqué",
                "🟠 Baromètre : ancrage uniquement si écart > 15 m, précision verticale utilisée",
                "🟠 ETA : D+ cumulé depuis le profil de pente (plus le dénivelé net)",
                "🟠 R8 allégé et validé sur appareil réel (Pixel 10 Pro) : aucun plantage",
            ),
        ),
        AppVersion(
            versionCode = 19,
            versionName = "0.6.2",
            date = "29 nov. 2026",
            headline = "Corrections d'audit : azimut vrai, calibration, géoïde, GPS",
            improvements = listOf(
                "🔴 Azimut vrai corrigé : vrai = magnétique + déclinaison (l'ancien code " +
                    "soustrayait → erreur de 2×D, ~6,5° à Chamonix, ~22° en Islande)",
                "🔴 Calibration par repère : signe corrigé, calculée depuis l'azimut brut " +
                    "(plus d'accumulation entre calibrations successives)",
                "🔴 Alerte « champ magnétique perturbé » : unité µT/nT corrigée — elle ne " +
                    "s'affichait plus en permanence",
                "🔴 Mise à jour de la base embarquée sur les installations existantes " +
                    "(hash de version comparé au démarrage)",
                "🟠 Altitude GPS corrigée du géoïde (ellipsoïde → mer, grille EGM96 embarquée)",
                "🟠 GPS : filtre âge < 60 s + précision < 100 m, try/catch, permission COARSE ajoutée",
                "🟠 Baromètre ancré uniquement sur les fix fiables (< 20 m) et corrigés du géoïde",
                "🟠 GPS/capteurs actifs uniquement sur la vue caméra ; roulis pris en compte dans la projection",
                "🟠 Import GPX réparé (flux ouvert pendant le parse, lecture hors thread UI)",
                "🟠 Photos : attribution ODbL en ASCII propre ; décodage photo sur thread IO",
                "🟠 Divers : favoris écrits de façon atomique, pas d'horizon à 10 km, R8 affiné, .pyc retiré du dépôt",
            ),
        ),
        AppVersion(
            versionCode = 18,
            versionName = "0.6.0",
            date = "29 nov. 2026",
            headline = "Temps estimé vers un repère, avec filtre anti-escalade",
            improvements = listOf(
                "Fiche sommet/col : « Temps estimé (sentier) » calculé par la règle de " +
                    "Naismith-Douglas, avec VOTRE allure réglable (vitesse plat, m/h montée, " +
                    "m/h descente, facteur terrain) dans Réglages → Mon allure",
                "Filtre anti-escalade : la pente vers le repère est profilée depuis le " +
                    "modèle de terrain — au-delà de 40° près du repère, l'accès est marqué " +
                    "« ⚠ technique, pas de sentier » et aucun temps n'est affiché " +
                    "(sauf si vous activez l'option)",
                "Dénivelés du trajet (+D / −D) affichés dans la fiche",
                "8 nouveaux tests unitaires (ETA + profil de pente) — 33 tests au total",
            ),
        ),
        AppVersion(
            versionCode = 17,
            versionName = "0.5.3",
            date = "29 nov. 2026",
            headline = "Calibration par repère connu + cols + choix de POI",
            improvements = listOf(
                "🎯 CALIBRATION PAR REPÈRE CONNU : dans la fiche d'un sommet/col que vous " +
                    "voyez réellement, « Je vise ce repère droit devant — calibrer » aligne " +
                    "l'overlay sur la réalité (offset azimut + élévation, persistant, " +
                    "réinitialisable dans Réglages)",
                "Position manuelle : liste déroulante des POI déjà enregistrés — un tap " +
                    "remplit lat/lon/alt et le nom",
                "Cols (natural=saddle) : affichage en violet avec préfixe « col · », " +
                    "fiche « Type : Col », interrupteur dédié dans Réglages — la base réelle " +
                    "arrive avec la prochaine génération de données",
            ),
        ),
        AppVersion(
            versionCode = 16,
            versionName = "0.5.2",
            date = "29 nov. 2026",
            headline = "Mes points (POI) : liste dédiée + export/import GPX",
            improvements = listOf(
                "Écran « Mes points » (depuis la liste) : TOUS les favoris et waypoints, " +
                    "même hors du rayon de 300 km — ils n'étaient plus visibles nulle part " +
                    "dès qu'on revenait au GPS réel (cause du « nom pas sauvegardé » perçu)",
                "Chaque point : nom, coordonnées, distance/azimut/direction, suppression",
                "Export GPX → Téléchargements/KEstCeQueCePic/POI_<date>.gpx (réutilisable " +
                    "dans OsmAnd, Gaia GPS, Garmin…) et import GPX via le sélecteur de fichiers",
                "Le favori enregistre le nom AFFICHÉ (traduction FR comprise)",
            ),
        ),
        AppVersion(
            versionCode = 15,
            versionName = "0.5.1",
            date = "29 nov. 2026",
            headline = "Alignement overlay/caméra corrigé + crête lissée",
            improvements = listOf(
                "CORRECTIF MAJEUR : le FOV réellement visible à l'écran est calculé " +
                    "depuis les dimensions physiques du capteur et le recadrage FILL_CENTER " +
                    "du preview — en portrait on ne voit que ~34 % de l'image (FOV ~19° " +
                    "et non 62°) : les étiquettes étaient ~3x trop écartées de l'image caméra",
                "Profil de crête : interpolation bilinéaire du modèle de terrain, " +
                    "lissage (moyenne glissante 1°), hauteur de l'œil (1,6 m) prise en compte",
            ),
        ),
        AppVersion(
            versionCode = 14,
            versionName = "0.5.0",
            date = "29 nov. 2026",
            headline = "Mode éco batterie, permissions définitives gérées, R8 réactivé",
            improvements = listOf(
                "Mode éco automatique sous 15 % de batterie (hors charge) : capteurs " +
                    "ralentis, GPS espacé à 30 s, horizon moins recalculé — indicateur " +
                    "dans la barre d'état",
                "Refus définitif des permissions : l'app propose désormais d'ouvrir " +
                    "les réglages du téléphone au lieu de re-demander en boucle",
                "Avertissement si la date dépasse 2030 (validité du modèle WMM2025)",
                "Minification R8 réactivée avec règles conservatrices, validée sur " +
                    "appareil réel — APK réduit",
            ),
        ),
        AppVersion(
            versionCode = 13,
            versionName = "0.4.5",
            date = "29 nov. 2026",
            headline = "Occlusion en 3 niveaux + lisibilité plein soleil",
            improvements = listOf(
                "Sommets derrière une crête : désormais en 3 niveaux — visible / " +
                    "grisé (légèrement sous la crête) / MASQUÉ (fortement sous la crête)",
                "Rayons d'horizon démarrant à ~900 m : le pixel propre de l'observateur " +
                    "(~460 m/pixel, en pente il peut dépasser le vrai sol de 400+ m) ne " +
                    "produit plus de muraille fantôme",
                "Ancrage : l'altitude déclarée (GPS ou saisie manuelle) prime quand elle " +
                    "est plausible ; sinon le sol du modèle",
                "Lisibilité en plein soleil : fond sombre arrondi + halo noir derrière " +
                    "chaque étiquette (vue caméra et photos)",
            ),
        ),
        AppVersion(
            versionCode = 12,
            versionName = "0.4.4",
            date = "29 nov. 2026",
            headline = "Crête du relief enfin réaliste",
            improvements = listOf(
                "CORRECTIF MAJEUR : le profil d'horizon partait de l'altitude déclarée, " +
                    "parfois 400+ m SOUS le pixel du modèle de terrain (~460 m/pixel) — " +
                    "d'où une muraille fantôme de +49° dans toutes les directions. " +
                    "L'observateur est désormais ancré au sol du modèle : profil validé " +
                    "par réplication indépendante (+2° à +35° selon les directions à Pralognan)",
                "CORRECTIF : échelle verticale séparée de l'échelle horizontale — " +
                    "les élévations étaient écrasées d'un facteur ~3,2 (FOV vertical ~40-45° " +
                    "traité comme l'horizontal 62°) : les hauts sommets s'affichaient au ras " +
                    "de l'horizon",
                "Les sommets masqués restent affichés grisés (l'occlusion à ~460 m/pixel " +
                    "reste approximative près du relief)",
            ),
        ),
        AppVersion(
            versionCode = 11,
            versionName = "0.4.3",
            date = "29 nov. 2026",
            headline = "Crête du relief lissée",
            improvements = listOf(
                "La silhouette du terrain présentait des marches d'escalier de ~9 px " +
                    "(bacs d'azimut de 0,5° non interpolés) — interpolation linéaire, " +
                    "crête désormais continue",
            ),
        ),
        AppVersion(
            versionCode = 10,
            versionName = "0.4.2",
            date = "29 nov. 2026",
            headline = "Boussole bloquée : l'app vous le dit maintenant",
            improvements = listOf(
                "Diagnostic établi sur appareil réel (Pixel 10 Pro) : le système peut " +
                    "REFUSER l'activation des capteurs de mouvement (tuile « Capteurs " +
                    "désactivés », économiseur de batterie agressif) — la boussole " +
                    "restait figée sans explication",
                "L'app détecte ce refus et l'affiche clairement dans la barre d'état, " +
                    "avec la marche à suivre",
            ),
        ),
        AppVersion(
            versionCode = 9,
            versionName = "0.4.1",
            date = "29 nov. 2026",
            headline = "Silhouette du relief corrigée + diagnostic capteurs",
            improvements = listOf(
                "CORRECTIF : la silhouette du terrain était écrasée 57× trop près " +
                    "de l'horizon (angles en radians dessinés sur une échelle en degrés) — " +
                    "désormais le relief est visible, avec masse ombrée sous la crête",
                "Bandes de profondeur renforcées : orange vif / ambre pâle / gris " +
                    "atténué, tailles de repères différenciées (1er plan ×1,3)",
                "Écran « Diagnostic capteurs » (Réglages) : type de capteur, compteur " +
                    "d'événements, âge du dernier événement, azimut brut — localise " +
                    "précisément un problème de boussole",
            ),
        ),
        AppVersion(
            versionCode = 8,
            versionName = "0.4.0",
            date = "29 nov. 2026",
            headline = "Plans de profondeur par couleur, boussole et paysage corrigés",
            improvements = listOf(
                "Classification visuelle par couleur : 1er plan (≤5 km, ambre vif), " +
                    "2nd plan (5-20 km, ambre pâle), arrière-plan (>20 km, estompé) — " +
                    "dans la vue, les photos et la liste",
                "Correction boussole figée : l'horodatage capteur est bogué sur " +
                    "certains appareils et rejetait tous les événements",
                "Barre d'état compacte en paysage (une ligne) — ne masque plus les sommets",
                "Cap en degrés affiché en permanence (« cap 237° ») : le nord vrai " +
                    "défile sous vos yeux, vérifiable à l'œil",
            ),
        ),
        AppVersion(
            versionCode = 7,
            versionName = "0.3.3",
            date = "29 nov. 2026",
            headline = "Boîte noire : les plantages s'affichent à l'écran",
            improvements = listOf(
                "Si un lancement se termine mal, le suivant affiche D'ABORD le " +
                    "rapport de plantage (écran minimaliste, copiable d'un appui long) " +
                    "— plus besoin d'adb ni de connexion pour rapporter",
                "Minification désactivée le temps d'isoler le plantage au lancement " +
                    "signalé sur v0.3.2",
            ),
        ),
        AppVersion(
            versionCode = 6,
            versionName = "0.3.2",
            date = "29 nov. 2026",
            headline = "Correction du plantage « Enregistrer » + autonomie",
            improvements = listOf(
                "CORRECTIF CRITIQUE : plantage à l'enregistrement d'une position " +
                    "— la latitude était lue dans la colonne du nom français depuis la " +
                    "v0.2.0 (aucune étiquette de sommet ne pouvait s'afficher)",
                "Autonomie : sélection économe (~450 sommets calculés au lieu de ~27 000), " +
                    "position « stable » débruitée (fini 135 000 calculs géodésiques/s), " +
                    "GPS espacé à 8 s, capteurs muets quand le téléphone ne bouge pas " +
                    "et coupés hors des écrans qui en ont besoin, caméra détachée " +
                    "quand on quitte la vue",
                "Journal de plantage local : le prochain incident s'affiche dans " +
                    "À propos, rapportable sans adb ni connexion",
                "Garde-fous : FOV borné, coordonnées de rendu vérifiées, écritures " +
                    "de réglages blindées",
            ),
        ),
        AppVersion(
            versionCode = 5,
            versionName = "0.3.1",
            date = "29 nov. 2026",
            headline = "Le paysage suit l'orientation physique du téléphone",
            improvements = listOf(
                "Correction du premier retour terrain : l'écran suit désormais le capteur " +
                    "d'orientation même quand la rotation automatique du système est " +
                    "verrouillée — indispensable pour qu'une vue AR reste juste",
            ),
        ),
        AppVersion(
            versionCode = 4,
            versionName = "0.3.0",
            date = "27 nov. 2026",
            headline = "Silhouettes de terrain et sommets cachés",
            improvements = listOf(
                "Silhouette du relief réel dessinée dans la vue caméra : le modèle " +
                    "de terrain (SRTM / GMTED2010, domaine public, ~460 m/pixel) est " +
                    "embarqué dans l'APK",
                "Les sommets masqués derrière une crête sont grisés et signalés " +
                    "(« masqué derrière une crête ») dans la vue, la liste et la fiche",
                "Les photos prises depuis l'app incluent désormais la silhouette du terrain",
                "Horizon marin correct : courbure terrestre et réfraction standard prises en compte",
                "Calcul d'horizon optimisé : recalculé seulement quand vous vous déplacez " +
                    "vraiment (~100 m), jamais à chaque image",
                "18 tests unitaires — dont la physique de l'horizon, qui a corrigé deux " +
                    "vrais bugs avant embarquement (radians/degrés, niveau de la mer ignoré)",
            ),
        ),
        AppVersion(
            versionCode = 3,
            versionName = "0.2.0",
            date = "27 nov. 2026",
            headline = "La vraie base des sommets d'Europe, enfin embarquée",
            improvements = listOf(
                "Base de ~297 000 sommets nommés d'Europe dans l'APK " +
                    "(des Açores au Cap Nord, © contributeurs OpenStreetMap, ODbL)",
                "Utilisable en portrait ET en paysage : axes capteurs et champ de vision " +
                    "recalculés, caméra sans interruption à la rotation",
                "Noms français des sommets quand OpenStreetMap les connaît " +
                    "(réglage « Locaux / Français » — ex. Matterhorn → Cervin)",
                "Altitude barométrique ancrée sur le GPS : dénivelés Δ affinés à ±5 m " +
                    "sur les téléphones équipés d'un baromètre",
                "Écran « Quoi de neuf » à chaque mise à jour, historique des versions, " +
                    "vérification manuelle via votre navigateur",
                "Code sous licence GPLv3 — les forks doivent rester open source",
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
