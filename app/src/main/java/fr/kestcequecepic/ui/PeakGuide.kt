package fr.kestcequecepic.ui

import fr.kestcequecepic.core.ScreenProjection
import fr.kestcequecepic.core.wrap180
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class GuideSide { LEFT, RIGHT, UP, DOWN }

/** Côté vers lequel tourner le téléphone, et de combien de degrés. */
data class PeakGuide(val side: GuideSide, val deg: Int)

/**
 * Où se trouve un repère hors de l'écran ; null s'il est dans l'image.
 * L'azimut prime : on tourne d'abord sur soi-même, on lève ou baisse ensuite.
 */
fun peakGuide(
    w: Float,
    h: Float,
    hFovDeg: Double,
    vFovDeg: Double,
    centerAzDeg: Double,
    centerElDeg: Double,
    rollDeg: Double,
    azDeg: Double,
    elDeg: Double,
): PeakGuide? {
    if (w <= 0f || h <= 0f) return null
    val proj = ScreenProjection(w, h, hFovDeg, vFovDeg, centerAzDeg, centerElDeg)
    if (proj.project(azDeg, elDeg)) {
        // Même rotation que le dessin : -roulis autour du centre.
        val r = Math.toRadians(-rollDeg)
        val dx = proj.x - w / 2.0
        val dy = proj.y - h / 2.0
        val x = w / 2.0 + dx * cos(r) - dy * sin(r)
        val y = h / 2.0 + dx * sin(r) + dy * cos(r)
        if (x in 0.0..w.toDouble() && y in 0.0..h.toDouble()) return null
    }
    val dAz = wrap180(azDeg - centerAzDeg)
    val dEl = elDeg - centerElDeg
    // Écarts rapportés au champ : en portrait, le champ horizontal est étroit.
    return if (abs(dAz) / hFovDeg >= abs(dEl) / vFovDeg) {
        PeakGuide(if (dAz < 0) GuideSide.LEFT else GuideSide.RIGHT, abs(dAz).roundToInt())
    } else {
        PeakGuide(if (dEl > 0) GuideSide.UP else GuideSide.DOWN, abs(dEl).roundToInt())
    }
}
