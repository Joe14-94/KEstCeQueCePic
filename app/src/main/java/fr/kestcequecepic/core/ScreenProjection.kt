package fr.kestcequecepic.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Projection perspective (celle d'un objectif) d'une direction azimut/élévation
 * vers l'écran, partagée par la vue caméra, le test de tap et la photo.
 *
 * Remplace la règle « tant de pixels par degré » : fausse hors du centre
 * (~2° en visant l'horizon, ~6° dans les coins en visant à +25°).
 * Le roulis reste appliqué par une rotation du canevas autour du centre.
 */
class ScreenProjection(
    private val w: Float,
    private val h: Float,
    hFovDeg: Double,
    vFovDeg: Double,
    val centerAzDeg: Double,
    val centerElDeg: Double,
) {
    private val fx = w / 2.0 / tan(Math.toRadians(hFovDeg / 2.0))
    private val fy = h / 2.0 / tan(Math.toRadians(vFovDeg / 2.0))
    private val sinC = sin(Math.toRadians(centerElDeg))
    private val cosC = cos(Math.toRadians(centerElDeg))

    /** Résultat du dernier [project] réussi (évite une allocation par point). */
    var x = 0f
        private set
    var y = 0f
        private set

    /** Faux si la direction est derrière l'objectif ou presque perpendiculaire. */
    fun project(azDeg: Double, elDeg: Double): Boolean {
        val a = Math.toRadians(azDeg - centerAzDeg)
        val e = Math.toRadians(elDeg)
        val cosE = cos(e)
        val sinE = sin(e)
        val ahead = cosE * cos(a)
        val depth = ahead * cosC + sinE * sinC
        if (!(depth > MIN_DEPTH)) return false // couvre aussi NaN
        x = (w / 2.0 + cosE * sin(a) / depth * fx).toFloat()
        y = (h / 2.0 - (sinE * cosC - ahead * sinC) / depth * fy).toFloat()
        return x.isFinite() && y.isFinite()
    }

    /**
     * Demi-plage d'azimuts à parcourir pour couvrir l'écran, coins et marge de
     * roulis compris. Elle dépasse le demi-champ dès qu'on vise haut ou bas
     * (180° si le zénith ou le nadir est dans l'image).
     */
    val azHalfRangeDeg: Double = run {
        val side = w * MARGIN / fx
        val vert = h * MARGIN / fy
        val ahead = min(cosC - vert * sinC, cosC + vert * sinC)
        if (ahead <= 0.0) 180.0 else Math.toDegrees(atan2(side, ahead))
    }

    /** Vrai si l'azimut peut tomber à l'écran (tri rapide avant [project]). */
    fun mayBeVisible(azDeg: Double): Boolean =
        abs(wrap180(azDeg - centerAzDeg)) <= azHalfRangeDeg

    /** Ligne de crête à l'écran : suite x0, y0, x1, y1… de gauche à droite. */
    fun ridge(horizon: FloatArray): FloatArray {
        val step = min(0.5, max(azHalfRangeDeg / 120.0, 0.01))
        val n = (2.0 * azHalfRangeDeg / step).toInt()
        val out = FloatArray((n + 1) * 2)
        var k = 0
        for (i in 0..n) {
            val az = centerAzDeg - azHalfRangeDeg + i * step
            val el = Math.toDegrees(HorizonComputer.angleAtInterp(horizon, az).toDouble())
            if (project(az, el)) {
                out[k++] = x
                out[k++] = y
            }
        }
        return out.copyOf(k)
    }

    private companion object {
        const val MIN_DEPTH = 0.05
        const val MARGIN = 0.65 // moitié de l'écran + 30 % (roulis, étiquettes)
    }
}
