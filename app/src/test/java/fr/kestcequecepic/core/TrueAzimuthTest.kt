package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Signe de la déclinaison et calibration azimut — bugs trouvés par audit externe. */
class TrueAzimuthTest {

    @Test
    fun `declinaison positive est ajoutee - bug corrige v0-6-2`() {
        // Chamonix : D = +3,2°E. Si le capteur lit 100° (mag), le vrai est 103,2°.
        val az = trueAzimuthDeg(magAzDeg = 100.0, declinationDeg = 3.2)
        assertEquals(103.2, az, 0.001)
        // L'ancien code (soustraction) donnait 96,8 : erreur de 6,4° = 2×D.
    }

    @Test
    fun `declinaison negative ouest est soustraite`() {
        // Islande : D ≈ -11°. mag 100° -> vrai 89°.
        val az = trueAzimuthDeg(100.0, -11.0)
        assertEquals(89.0, az, 0.001)
    }

    @Test
    fun `offsets manuel et calibration se soustraient`() {
        val az = trueAzimuthDeg(100.0, 3.0, compassOffsetDeg = 1.0, calibAzOffsetDeg = 2.0)
        assertEquals(100.0, az, 0.001) // 100 + 3 - 1 - 2
    }

    @Test
    fun `calibration - viser le repere S depuis cameraAzRaw donne offset = raw - S`() {
        // Le repere est au vrai 105°. La visee brute (sans calib) est 100°.
        // Apres correction, on veut afficher 105 quand mag+D-compass = 100.
        // calib = 100 - 105 = -5 ; verifie : 100 + D - compass - (-5) = 105.
        val calib = calibAzOffsetDeg(sightAzDeg = 105.0, cameraAzRawDeg = 100.0)
        assertEquals(-5.0, calib, 0.001)
        val affiche = trueAzimuthDeg(magAzDeg = 100.0, declinationDeg = 0.0, calibAzOffsetDeg = calib)
        assertEquals(105.0, affiche, 0.001)
    }
}
