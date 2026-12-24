package fr.kestcequecepic.core

import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.tan

/** Direction et zoom du panorama dessiné, réglés au doigt. */
data class PanoramaView(
    val azDeg: Double,
    val elDeg: Double,
    val zoom: Float = 1f,
    /** Lieu simulé (« Voir depuis ici »), ou null. */
    val placeName: String? = null,
) {
    /** Champ (horizontal, vertical) en degrés, mêmes échelles sur les deux axes. */
    fun fovDeg(w: Float, h: Float): Pair<Double, Double> {
        val base = if (w > h) LANDSCAPE_HFOV_DEG else PORTRAIT_HFOV_DEG
        val halfW = tan(Math.toRadians(base / 2.0)) / zoom
        return Math.toDegrees(2 * atan(halfW)) to Math.toDegrees(2 * atan(halfW * h / w))
    }

    /** Le paysage suit le doigt : glisser à gauche fait tourner vers la droite. */
    fun dragged(dxPx: Float, dyPx: Float, zoomBy: Float, w: Float, h: Float): PanoramaView {
        if (w <= 0f || h <= 0f) return this
        val degPerPx = Math.toDegrees(2 * tan(Math.toRadians(fovDeg(w, h).first / 2.0)) / w)
        // En visant haut ou bas, un même écart d'azimut occupe moins d'écran.
        val azScale = 1.0 / cos(Math.toRadians(elDeg))
        return copy(
            azDeg = wrap360(azDeg - dxPx * degPerPx * azScale),
            elDeg = (elDeg + dyPx * degPerPx).coerceIn(-MAX_EL_DEG, MAX_EL_DEG),
            zoom = (zoom * zoomBy).coerceIn(1f, MAX_ZOOM),
        )
    }

    fun aimedAt(azDeg: Double, elDeg: Double): PanoramaView =
        copy(azDeg = wrap360(azDeg), elDeg = elDeg.coerceIn(-MAX_EL_DEG, MAX_EL_DEG))

    companion object {
        const val MAX_EL_DEG = 60.0
        const val MAX_ZOOM = 8f
        private const val PORTRAIT_HFOV_DEG = 50.0
        private const val LANDSCAPE_HFOV_DEG = 85.0
    }
}
