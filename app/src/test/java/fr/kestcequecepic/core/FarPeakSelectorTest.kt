package fr.kestcequecepic.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FarPeakSelectorTest {

    private val obsLat = 45.0
    private val obsLon = 6.0
    private val kmLat = 1.0 / 111.195

    /** Points (id, km au nord, km à l'est, altitude). */
    private fun points(vararg p: List<Number>) = FarPoints(
        p.map { it[0].toLong() }.toLongArray(),
        p.map { obsLat + it[1].toDouble() * kmLat }.toDoubleArray(),
        p.map { obsLon + it[2].toDouble() * kmLat / Math.cos(Math.toRadians(obsLat)) }.toDoubleArray(),
        p.map { it[3].toInt() }.toIntArray(),
    )

    private fun select(pts: FarPoints, profile: HorizonComputer.Profile? = null, perSector: Int = 2) =
        FarPeakSelector.select(pts, obsLat, obsLon, 1000.0, profile, 15_000.0, 300_000.0, perSector)

    @Test
    fun `un sommet cache derriere un mur n est pas choisi`() {
        // Mur de 3000 m à 20 km au nord ; plaine à 0 m ailleurs.
        val profile = HorizonComputer.computeProfile(
            { lat, _ -> if ((lat - obsLat) / kmLat in 19.0..21.0) 3000.0 else 0.0 },
            obsLat, obsLon, 1000.0,
        )
        val pts = points(
            listOf(1, 20, 0, 3000), // sur le mur : visible
            listOf(2, 60, 0, 4000), // plus haut, mais derrière : caché
            listOf(3, -60, 0, 1500), // au sud, dégagé
        )
        assertEquals(setOf(1L, 3L), select(pts, profile).toSet())
        assertEquals(setOf(1L, 2L, 3L), select(pts).toSet()) // sans relief : tous
    }

    @Test
    fun `chaque direction garde ses sommets`() {
        // Dix sommets de 4000 m au nord ne privent pas l'est de son sommet de 1500 m.
        val north = (0 until 10).map { listOf<Number>(it, 50 + it, 0.5, 4000 + it) }
        val got = select(points(*north.toTypedArray(), listOf(99, 0, 50, 1500)))
        assertTrue(99L in got)
        assertEquals(3, got.size)
    }

    @Test
    fun `trop pres, trop loin ou aucun point`() {
        assertArrayEquals(longArrayOf(), select(points(listOf(1, 10, 0, 3000), listOf(2, 320, 0, 4800))))
        assertArrayEquals(longArrayOf(), select(points()))
    }

    @Test
    fun `refraction coherente avec la ligne de crete`() {
        for (d in listOf(20_000.0, 100_000.0, 250_000.0)) {
            val enu = GeoMath.enuOf(obsLat, obsLon, 1000.0, obsLat + d / 111_140.0, obsLon, 4000.0)
            val ridge = Math.toDegrees(HorizonComputer.apparentElevationRad(4000.0, 1000.0, enu.groundDistM))
            assertEquals("d=$d", ridge, enu.elevationDeg + refractionDeg(enu.groundDistM), 0.02)
        }
        assertFalse(refractionDeg(200_000.0) < 0.12)
    }
}
