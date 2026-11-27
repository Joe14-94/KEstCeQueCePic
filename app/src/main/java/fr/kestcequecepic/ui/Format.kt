package fr.kestcequecepic.ui

import java.util.Locale
import kotlin.math.abs

/** Aides de formatage (affichage local). */

/** 45.9231°N — arrondi 4 décimales (~10 m). */
fun fmtCoord(value: Double, positive: String, negative: String): String =
    String.format(Locale.getDefault(), "%.4f°%s", abs(value), if (value >= 0) positive else negative)

/** 4808 -> "4 808" (séparateur de milliers local). */
fun fmtInt(value: Int): String = String.format(Locale.getDefault(), "%,d", value)

/** Azimut 327° -> "NO" (rose à 8 branches). */
fun octant(azDeg: Double): String {
    val names = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
    val az = ((azDeg % 360.0) + 360.0) % 360.0
    return names[Math.round(az / 45.0).toInt() % 8]
}
