package fr.kestcequecepic.core

import kotlin.math.atan
import kotlin.math.max
import kotlin.math.tan

/**
 * FOV réellement visible à l'écran quand l'aperçu caméra est en FILL_CENTER.
 *
 * Le capteur est monté en PAYSAGE (grand axe = largeur physique).
 * En PORTRAIT, l'image est affichée tournée de 90° : l'horizontal de l'écran
 * correspond au PETIT axe du capteur, le vertical au GRAND axe — et le
 * FILL_CENTER ne montre qu'une fraction de l'image (34% en horizontal sur
 * un Pixel 10 Pro : FOV visible ~19,5° au lieu des 54° du petit axe).
 *
 * Sans cette correction, l'overlay et l'image caméra ne correspondent pas
 * (étiquettes ~3x trop écartées en horizontal) — cause principale de la
 * "crête incohérente" constatée sur le terrain.
 */
object VisibleFov {

    /**
     * @param screenW/H dimensions écran en px (portrait ou paysage)
     * @param portrait vrai si l'écran est en portrait
     * @param physW/H taille physique du capteur en mm (paysage : physW > physH)
     * @param focal focale en mm
     * @param zoomRatio zoom CameraX (1 = aucun)
     * @return paire (hFovDeg visible, vFovDeg visible)
     */
    fun compute(
        screenW: Float,
        screenH: Float,
        portrait: Boolean,
        physW: Float,
        physH: Float,
        focal: Float,
        zoomRatio: Float,
    ): Pair<Double, Double> {
        if (screenW <= 0 || screenH <= 0 || focal <= 0f || physW <= 0f || physH <= 0f) {
            return 62.0 to 45.0
        }
        // FOV capteur selon chaque axe, AVEC zoom (le zoom réduit le crop region).
        val fovWide = 2.0 * Math.toDegrees(atan(tan(Math.toRadians(
            2.0 * Math.toDegrees(atan(physW / (2.0 * focal))) / 2.0,
        ) / zoomRatio)))
        val fovNarrow = 2.0 * Math.toDegrees(atan(tan(Math.toRadians(
            2.0 * Math.toDegrees(atan(physH / (2.0 * focal))) / 2.0,
        ) / zoomRatio)))

        // Ratio de l'image capteur telle qu'affichée à l'écran.
        val imgRatio = if (portrait) physH / physW else physW / physH // largeur/hauteur de l'image affichée
        val iw = 1.0
        val ih = 1.0 / imgRatio
        // FILL_CENTER : on scale pour couvrir tout l'écran.
        val scale = max(screenW / iw, screenH / ih)
        val fracX = (screenW / scale) / iw // fraction horizontale de l'image visible
        val fracY = (screenH / scale) / ih // fraction verticale de l'image visible

        // En portrait, l'horizontal écran mappe sur le PETIT axe capteur (fovNarrow),
        // le vertical sur le GRAND axe (fovWide). En paysage c'est l'inverse.
        val (fovH, fovV) = if (portrait) fovNarrow to fovWide else fovWide to fovNarrow
        val hfov = 2.0 * Math.toDegrees(atan(tan(Math.toRadians(fovH) / 2.0) * fracX))
        val vfov = 2.0 * Math.toDegrees(atan(tan(Math.toRadians(fovV) / 2.0) * fracY))
        return hfov to vfov
    }
}
