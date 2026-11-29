package fr.kestcequecepic.data

/** Un sommet. */
data class Peak(
    val id: Long,
    val name: String,
    val latDeg: Double,
    val lonDeg: Double,
    val eleM: Int,
    /** Nom français si OpenStreetMap le fournit (name:fr), sinon null. */
    val nameFr: String? = null,
    /** Type de repère : sommet (pic) ou col (saddle). */
    val kind: PeakKind = PeakKind.PEAK,
)

enum class PeakKind { PEAK, SADDLE }

/** Type de marqueur : sommet, sommet favori, ou point personnel (waypoint). */
enum class MarkerKind { PEAK, FAVORITE, CUSTOM }

/** Point personnel ou sommet favori (stockage 100 % local). */
data class FavPoint(
    val id: Long,
    val name: String,
    val latDeg: Double,
    val lonDeg: Double,
    val eleM: Int,
    val custom: Boolean,
)

/** Visibilité d'un sommet par rapport au relief réel. */
enum class Visibility {
    VISIBLE, // au-dessus de la crête
    DIMMED,  // légèrement sous la crête : affiché grisé
    HIDDEN,  // fortement sous la crête : masqué de la vue
}

/** Un sommet « vu » : angles et distances depuis la position courante. */
data class PeakSight(
    val peak: Peak,
    val azDeg: Double,
    val elDeg: Double,
    val groundDistKm: Double,
    /** Dénivelé sommet − ma position (m). 0 = inconnu (altitude absente). */
    val dEleM: Int = 0,
    val kind: MarkerKind = MarkerKind.PEAK,
    /** Nom affiché selon la préférence de langue (local ou français). */
    val displayName: String = peak.name,
    /** Visibilité par rapport au relief (occlusion). */
    val visibility: Visibility = Visibility.VISIBLE,
) {
    /** Compatibilité : vrai si masqué (grisé ou caché). */
    val occluded: Boolean get() = visibility != Visibility.VISIBLE
}

/**
 * Source de sommets. M0 : jeu de demonstration.
 * M1 : implementation SQLite sur la base europeenne embarquee.
 */
interface PeakSource {
    /**
     * Selection ECONOME pour la vue : tout ce qui est proche (prio affichage)
     * + les farLimit plus hauts sommets dans le rayon lointain.
     * Rationale : autour de Pralognan, le rayon de 300 km contient ~27 000
     * sommets — nul besoin de calculer la geodesie pour tous.
     */
    fun peaksForView(
        latDeg: Double,
        lonDeg: Double,
        nearRadiusKm: Double,
        farRadiusKm: Double,
        farLimit: Int,
    ): List<Peak>

    /** Recherche par préfixe de nom NORMALISÉ (voir normalizeName). */
    fun searchByName(normalizedPrefix: String, limit: Int): List<Peak>
}

/** Normalisation : minuscules + accents retirés (« Écrins » -> « ecrins »). */
fun normalizeName(s: String): String =
    java.text.Normalizer
        .normalize(s.lowercase().trim(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
