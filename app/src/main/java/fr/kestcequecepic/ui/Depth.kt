package fr.kestcequecepic.ui

import fr.kestcequecepic.data.MarkerKind
import fr.kestcequecepic.data.PeakKind
import fr.kestcequecepic.data.PeakSight
import fr.kestcequecepic.data.Visibility

/**
 * Classification visuelle des sommets par profondeur — 1er plan, 2nd plan,
 * arrière-plan — transcrite par la couleur (repère, tige, opacité du texte).
 */
enum class DepthPlane { FOREGROUND, MIDGROUND, BACKGROUND }

/** Bande de profondeur selon la distance au sol. */
fun depthPlaneOf(distKm: Double): DepthPlane = when {
    distKm <= 5.0 -> DepthPlane.FOREGROUND
    distKm <= 20.0 -> DepthPlane.MIDGROUND
    else -> DepthPlane.BACKGROUND
}

/**
 * Couleurs du marqueur selon type, profondeur et visibilité.
 * @return paire (tige, repère) en ARGB Long.
 */
fun markerColors(sight: PeakSight): Pair<Long, Long> {
    val plane = depthPlaneOf(sight.groundDistKm)
    return when {
        sight.visibility == Visibility.HIDDEN -> 0x738A9A97L to 0xFF8A9A97L
        sight.visibility == Visibility.DIMMED -> 0x99A9B5B2L to 0xFFB9C7C4L
        sight.kind == MarkerKind.FAVORITE -> 0xF27FD4A8L to 0xFF7FD4A8L
        sight.kind == MarkerKind.CUSTOM -> 0xF26EC1FFL to 0xFF6EC1FFL
        // COL : identification visuelle distincte — violet (sommet = ambre).
        sight.peak.kind == PeakKind.SADDLE -> 0xE6C9A8E8L to 0xFFCE93D8L
        plane == DepthPlane.FOREGROUND -> 0xE6FFFFFFL to 0xFFFFB74DL
        plane == DepthPlane.MIDGROUND -> 0x99FFFFFFL to 0xFFDFB98AL
        else -> 0x66FFFFFFL to 0xFF9AA8A4L
    }
}

/** Opacité du texte d'étiquette selon la profondeur et la visibilité. */
fun labelAlpha(sight: PeakSight): Float = when (sight.visibility) {
    Visibility.HIDDEN -> 0.0f
    Visibility.DIMMED -> 0.45f
    Visibility.VISIBLE -> when (depthPlaneOf(sight.groundDistKm)) {
        DepthPlane.FOREGROUND -> 1.0f
        DepthPlane.MIDGROUND -> 0.85f
        DepthPlane.BACKGROUND -> 0.65f
    }
}

/** Taille relative du repère selon la profondeur (1er plan plus présent). */
fun dotScale(sight: PeakSight): Float = when {
    sight.visibility == Visibility.HIDDEN -> 0.9f
    else -> when (depthPlaneOf(sight.groundDistKm)) {
        DepthPlane.FOREGROUND -> 1.3f
        DepthPlane.MIDGROUND -> 1.0f
        DepthPlane.BACKGROUND -> 0.8f
    }
}
