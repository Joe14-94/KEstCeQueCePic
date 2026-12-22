package fr.kestcequecepic.core

import android.view.Surface
import kotlin.math.asin
import kotlin.math.atan2

/**
 * Angles de visée de la caméra arrière depuis la matrice de rotation du capteur,
 * pour les 4 orientations d'écran.
 *
 * Remplace remapCoordinateSystem + getOrientation : la table d'axes utilisée
 * jusqu'à la v0.7.1 était fausse en paysage (visée 40°/+10° lue -140°/+80°).
 * Forme pure, donc testable sans appareil.
 */
object CameraAngles {

    /**
     * @param r matrice 3x3 (ligne par ligne) appareil -> monde (Est, Nord, Haut)
     * @param displayRotation Surface.ROTATION_*
     * @return azimut magnétique, tangage (négatif quand on vise vers le haut),
     *   roulis (positif quand le téléphone penche dans le sens horaire)
     */
    fun compute(r: FloatArray, displayRotation: Int): OrientationAngles {
        // Colonnes de r = axes X, Y, Z de l'appareil. La caméra regarde vers -Z.
        val east = -r[2].toDouble()
        val north = -r[5].toDouble()
        val up = -r[8].toDouble()
        // Composantes verticales des axes « droite » et « haut » de l'ÉCRAN.
        val xUp = r[6].toDouble()
        val yUp = r[7].toDouble()
        val (rightUp, screenUp) = when (displayRotation) {
            Surface.ROTATION_90 -> -yUp to xUp
            Surface.ROTATION_180 -> -xUp to -yUp
            Surface.ROTATION_270 -> yUp to -xUp
            else -> xUp to yUp
        }
        return OrientationAngles(
            azimuthDeg = Math.toDegrees(atan2(east, north)),
            pitchDeg = -Math.toDegrees(asin(up.coerceIn(-1.0, 1.0))),
            rollDeg = Math.toDegrees(atan2(-rightUp, screenUp)),
        )
    }
}
