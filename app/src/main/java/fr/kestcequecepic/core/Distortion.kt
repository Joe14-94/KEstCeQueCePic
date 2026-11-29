package fr.kestcequecepic.core

import kotlin.math.sqrt

/**
 * Correction de la distorsion optique de l'objectif.
 *
 * CameraX expose LENS_DISTORTION = [k1..k5] (modèle Brown-Conrady) sur les
 * coordonnées NORMALISÉES du capteur (par rapport au centre, en unités de
 * demi-dimension du capteur). Le recadrage FILL_CENTER de l'aperçu est un
 * scale uniforme : il suffit de diviser les coordonnées écran par la fraction
 * visible (fracX/fracY) pour revenir en normalisé capteur, appliquer la
 * distorsion, et re-projeter.
 *
 * Sans ça, la crête courbe aux bords de l'écran (effet barillet du grand-angle).
 */
data class LensDistortion(
    val k: FloatArray, // k1..k5, null si non fourni par le fabricant
    val fracX: Float,  // fraction horizontale de l'image capteur visible à l'écran
    val fracY: Float,
) {
    val enabled: Boolean get() = k.size >= 5 && k.any { it != 0f }

    /**
     * Applique la distorsion au point écran (px, py) — c'est la position où
     * apparaît réellement un point vu à cet angle : l'overlay doit s'y placer
     * pour coller à l'image caméra.
     */
    fun distort(px: Float, py: Float, w: Float, h: Float): Pair<Float, Float> {
        if (!enabled) return px to py
        // coordonnées écran normalisées (centre = 0, demi-taille = 1)
        val nx = (px - w / 2f) / (w / 2f)
        val ny = (py - h / 2f) / (h / 2f)
        // retour en normalisé capteur (annuler le recadrage FILL_CENTER)
        val cx = nx / fracX
        val cy = ny / fracY
        val r2 = cx * cx + cy * cy
        // Brown-Conrady : r' = r * (1 + k1 r² + k2 r⁴ + k3 r⁶ + k4 r⁸ + k5 r¹⁰)
        val f = 1f + k[0] * r2 + k[1] * r2 * r2 + k[2] * r2 * r2 * r2 +
            (if (k.size > 3) k[3] * r2 * r2 * r2 * r2 else 0f) +
            (if (k.size > 4) k[4] * r2 * r2 * r2 * r2 * r2 else 0f)
        val cx2 = cx * f
        val cy2 = cy * f
        // re-projection écran
        return (w / 2f + cx2 * fracX * (w / 2f)) to (h / 2f + cy2 * fracY * (h / 2f))
    }
}
