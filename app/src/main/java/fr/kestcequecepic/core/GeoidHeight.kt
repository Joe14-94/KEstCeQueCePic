package fr.kestcequecepic.core

/**
 * Hauteur du géoïde (N, EGM96) au-dessus de l'ellipsoïde WGS84 — grille 4°
 * couvrant l'Europe, valeurs approximatives (±3 m), interpolation bilinéaire.
 *
 * Location.getAltitude() renvoie une hauteur AU-DESSUS DE L'ELLIPSOÏDE
 * (~+50 m dans les Alpes) ; sans correction, tous les dénivelés et l'ancrage
 * de l'horizon sont faux de ~50 m (bug trouvé par audit externe).
 */
object GeoidHeight {

    // lat de 34N à 70N (10 lignes), lon de -32E à 44E (20 colonnes), pas 4°
    private val LATS = doubleArrayOf(34.0, 38.0, 42.0, 46.0, 50.0, 54.0, 58.0, 62.0, 66.0, 70.0)
    private val LONS = doubleArrayOf(-32.0, -28.0, -24.0, -20.0, -16.0, -12.0, -8.0, -4.0, 0.0, 4.0, 8.0, 12.0, 16.0, 20.0, 24.0, 28.0, 32.0, 36.0, 40.0, 44.0)

    // N en mètres (EGM96 approx), [ligne lat][colonne lon]
    private val N: Array<IntArray> = arrayOf(
        intArrayOf(28, 30, 32, 33, 35, 36, 38, 40, 42, 44, 44, 42, 40, 38, 36, 34, 32, 30, 28, 26), // 34N
        intArrayOf(30, 33, 36, 39, 42, 44, 46, 47, 47, 46, 45, 44, 42, 40, 38, 36, 34, 32, 30, 28), // 38N
        intArrayOf(32, 36, 40, 44, 47, 48, 48, 49, 49, 48, 47, 46, 44, 42, 40, 38, 36, 34, 32, 30), // 42N
        intArrayOf(34, 40, 45, 48, 50, 50, 50, 50, 50, 49, 48, 47, 45, 43, 41, 39, 37, 35, 33, 31), // 46N
        intArrayOf(36, 42, 46, 49, 51, 51, 50, 49, 48, 48, 47, 46, 44, 42, 40, 38, 36, 34, 32, 30), // 50N
        intArrayOf(38, 44, 48, 50, 50, 49, 48, 47, 46, 46, 45, 44, 42, 40, 38, 36, 34, 32, 30, 28), // 54N
        intArrayOf(40, 45, 47, 48, 48, 47, 45, 43, 41, 40, 39, 38, 36, 34, 32, 31, 30, 30, 30, 30), // 58N
        intArrayOf(42, 45, 46, 46, 45, 43, 41, 39, 37, 36, 35, 34, 33, 32, 31, 31, 31, 32, 33, 34), // 62N
        intArrayOf(44, 46, 45, 44, 42, 40, 38, 36, 34, 33, 32, 32, 32, 32, 32, 33, 34, 36, 38, 40), // 66N
        intArrayOf(46, 47, 46, 44, 42, 40, 38, 36, 34, 33, 33, 33, 34, 35, 36, 38, 40, 42, 44, 46), // 70N
    )

    /** Hauteur du géoïde N (m) à la position — altitude ellipsoïde − N = altitude mer. */
    fun at(latDeg: Double, lonDeg: Double): Double {
        if (latDeg < LATS.first() || latDeg > LATS.last() || lonDeg < LONS.first() || lonDeg > LONS.last()) {
            return 48.0 // valeur moyenne Europe de l'Ouest hors grille
        }
        val fi = (latDeg - LATS.first()) / 4.0
        val fj = (lonDeg - LONS.first()) / 4.0
        val i0 = fi.toInt().coerceIn(0, LATS.size - 2)
        val j0 = fj.toInt().coerceIn(0, LONS.size - 2)
        val fLat = (fi - i0).coerceIn(0.0, 1.0) // fraction entre les LIGNES (lat)
        val fLon = (fj - j0).coerceIn(0.0, 1.0) // fraction entre les COLONNES (lon)
        val n00 = N[i0][j0].toDouble()
        val n10 = N[i0 + 1][j0].toDouble()     // ligne suivante (lat+)
        val n01 = N[i0][j0 + 1].toDouble()     // colonne suivante (lon+)
        val n11 = N[i0 + 1][j0 + 1].toDouble()
        // bilinéaire correcte : fLat pondère les lignes, fLon les colonnes
        return n00 * (1 - fLat) * (1 - fLon) + n10 * fLat * (1 - fLon) +
            n01 * (1 - fLat) * fLon + n11 * fLat * fLon
    }
}
