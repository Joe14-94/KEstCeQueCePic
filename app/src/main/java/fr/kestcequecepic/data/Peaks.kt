package fr.kestcequecepic.data

import fr.kestcequecepic.core.FarPoints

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
 * Source de repères : base européenne embarquée, ou jeu de démonstration en secours.
 */
interface PeakSource {
    /** Tous les repères (sommets et cols) dans un rayon proche. */
    fun peaksNear(latDeg: Double, lonDeg: Double, radiusKm: Double): List<Peak>

    /** Repères d'altitude connue dans la boîte englobant [radiusKm], sous forme compacte. */
    fun farPoints(latDeg: Double, lonDeg: Double, radiusKm: Double): FarPoints

    fun peaksByIds(ids: LongArray): List<Peak>

    /**
     * Recherche : chaque mot doit figurer dans le nom (voir [searchTokens]).
     * Nom exact d'abord, puis mots entiers, puis débuts de mot, puis altitude.
     */
    fun searchByName(tokens: List<String>, limit: Int): List<Peak>
}

/** Mots cherchés, normalisés : « Mont-Blanc » -> [mont, blanc]. */
fun searchTokens(query: String): List<String> =
    normalizeName(query).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

/** Normalisation : minuscules + accents retirés (« Écrins » -> « ecrins »). */
fun normalizeName(s: String): String =
    java.text.Normalizer
        .normalize(s.lowercase().trim(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")

/** Lettres que la décomposition Unicode ne ramène pas à l'alphabet de base (13 984 noms). */
internal val LETTER_FOLDS: List<Pair<String, String>> = listOf(
    "ø" to "o", "ł" to "l", "đ" to "d", "ß" to "ss", "æ" to "ae",
    "œ" to "oe", "ð" to "d", "þ" to "th", "ı" to "i",
)

/** « großglockner » -> « grossglockner ». */
internal fun foldLetters(s: String): String =
    LETTER_FOLDS.fold(s) { acc, (from, to) -> acc.replace(from, to) }
