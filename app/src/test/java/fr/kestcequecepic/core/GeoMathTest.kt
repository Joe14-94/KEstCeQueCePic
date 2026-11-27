package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Invariants geodesiques du coeur de l'application (WGS84, ENU). */
class GeoMathTest {

    private val CHAM_LAT = 45.9231
    private val CHAM_LON = 6.8702
    private val CHAM_ALT = 1035.0

    @Test
    fun `un point plein est est a l'azimut 90`() {
        // Petit delta : sur l'ellipsoide, un point a latitude egale a 1 degre a
        // l'est n'est pas exactement a l'azimut 90 (courbure du parallele).
        val enu = GeoMath.enuOf(CHAM_LAT, CHAM_LON, 0.0, CHAM_LAT, CHAM_LON + 0.01, 0.0)
        assertEquals(90.0, enu.azimuthDeg, 0.05)
    }

    @Test
    fun `un point plein nord est a l'azimut 0`() {
        val enu = GeoMath.enuOf(CHAM_LAT, CHAM_LON, 0.0, CHAM_LAT + 0.01, CHAM_LON, 0.0)
        // Comparaison modulo 360 : le bruit de virgule flottante peut renvoyer
        // 359,99999999 deg au lieu de 0,0 — c'est le meme azimut.
        assertEquals(0.0, wrap180(enu.azimuthDeg), 0.05)
    }

    @Test
    fun `l'elevation suit la difference d'altitude`() {
        val above = GeoMath.enuOf(CHAM_LAT, CHAM_LON, 0.0, CHAM_LAT, CHAM_LON + 0.01, 1000.0)
        val below = GeoMath.enuOf(CHAM_LAT, CHAM_LON, 1000.0, CHAM_LAT, CHAM_LON + 0.01, 0.0)
        assertTrue(above.elevationDeg > 0.5)
        assertTrue(below.elevationDeg < -0.5)
    }

    @Test
    fun `la distance est symetrique`() {
        val ab = GeoMath.enuOf(CHAM_LAT, CHAM_LON, 0.0, 45.8336, 6.8647, 0.0)
        val ba = GeoMath.enuOf(45.8336, 6.8647, 0.0, CHAM_LAT, CHAM_LON, 0.0)
        assertEquals(ab.groundDistM, ba.groundDistM, 0.001)
    }

    @Test
    fun `chamonix mont_blanc ordres_de_grandeur_connus`() {
        // Chamonix (1035 m) -> sommet du Mont Blanc (4808 m) :
        // ~10 km au sud-sud-ouest, denivele ~3773 m.
        val enu = GeoMath.enuOf(CHAM_LAT, CHAM_LON, CHAM_ALT, 45.8336, 6.8647, 4808.0)
        assertEquals(9.96, enu.groundDistM / 1000.0, 0.35)
        assertTrue("azimut attendu vers 180-186, obtenu ${enu.azimuthDeg}", enu.azimuthDeg in 180.0..186.0)
        // La composante verticale de la CORDE est le denivele moins la fleche
        // (~d²/2R = 7,8 m pour 10 km) : tolerance elargie en consequence.
        assertEquals(3773.0, enu.u, 15.0)
    }

    @Test
    fun `wrap180_reboucle_les_angles`() {
        assertEquals(-170.0, wrap180(190.0), 1e-9)
        assertEquals(170.0, wrap180(-190.0), 1e-9)
        assertEquals(0.0, wrap180(360.0), 1e-9)
    }

    @Test
    fun `wrap360_reste_dans_0_360`() {
        assertEquals(350.0, wrap360(-10.0), 1e-9)
        assertEquals(10.0, wrap360(370.0), 1e-9)
    }
}
