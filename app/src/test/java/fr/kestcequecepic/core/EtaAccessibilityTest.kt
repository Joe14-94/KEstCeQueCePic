package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EtaCalculatorTest {

    private val pace = EtaCalculator.Pace()

    @Test
    fun `12 km 800 m D+ donne environ 3h45`() {
        val r = EtaCalculator.compute(12.0, 800, 0, steepDescent = false, pace = pace, sinuosity = 1.0)
        // 12/5 + 800/600 = 2.4 + 1.333 = 3.733 h
        assertEquals(3.733, r.hours, 0.01)
        assertEquals("3 h 44", r.format())
    }

    @Test
    fun `la sinuosite allonge le temps`() {
        val direct = EtaCalculator.compute(10.0, 500, 0, false, pace, sinuosity = 1.0)
        val sinueux = EtaCalculator.compute(10.0, 500, 0, false, pace, sinuosity = 1.3)
        assertTrue(sinueux.hours > direct.hours)
    }

    @Test
    fun `allure perso plus lente allonge`() {
        val lent = pace.copy(flatKmh = 3.5, upMph = 400.0)
        val r = EtaCalculator.compute(10.0, 600, 0, false, lent, sinuosity = 1.0)
        assertEquals(10.0 / 3.5 + 600.0 / 400.0, r.hours, 0.01)
    }

    @Test
    fun `descente raide penalisee`() {
        val douce = EtaCalculator.compute(10.0, 0, 800, steepDescent = false, pace = pace, sinuosity = 1.0)
        val raide = EtaCalculator.compute(10.0, 0, 800, steepDescent = true, pace = pace, sinuosity = 1.0)
        assertTrue(raide.hours > douce.hours)
    }

    @Test
    fun `facteur terrain multiplie`() {
        val normal = EtaCalculator.compute(8.0, 400, 0, false, pace, 1.0)
        val neige = EtaCalculator.compute(8.0, 400, 0, false, pace.copy(terrainFactor = 1.3), 1.0)
        assertEquals(normal.hours * 1.3, neige.hours, 0.001)
    }
}

class AccessibilityTest {

    private fun assess(slope: Accessibility.Level, ele: Int, vararg sac: SacLevel) =
        Accessibility.assess(slope, sac.toList(), ele)

    @Test
    fun `acces a pied annonce seulement avec un sentier cote`() {
        val flat = Accessibility.Level.TRAIL
        assertEquals(Accessibility.Access.HIKING, assess(flat, 1424, SacLevel.T1))
        // Voie normale : la plus facile des cotations, les non cotées ne comptent pas.
        assertEquals(Accessibility.Access.HIKING, assess(flat, 2784, SacLevel.T4, SacLevel.T2, SacLevel.UNKNOWN))
        // Mont Aiguille : tracé non coté au sommet, pente DEM trompeuse.
        assertEquals(Accessibility.Access.UNRATED_TRAIL, assess(flat, 2087, SacLevel.UNKNOWN))
        // Cervin coté T6 ; Grand Dru sans aucun sentier.
        assertEquals(Accessibility.Access.TECHNICAL, assess(flat, 4478, SacLevel.T6, SacLevel.UNKNOWN))
        assertEquals(Accessibility.Access.TECHNICAL, assess(flat, 3754))
        assertEquals(Accessibility.Access.NO_TRAIL, assess(flat, 900))
        assertEquals(Accessibility.Access.TECHNICAL, assess(Accessibility.Level.TECHNICAL, 900, SacLevel.T1))
        assertEquals(Accessibility.Access.STEEP, assess(Accessibility.Level.DIFFICULT, 900, SacLevel.T2))
    }

    @Test
    fun `distance a un sentier mesuree sur les segments`() {
        val m = 1.0 / 111320.0 // 1 m en latitude
        // Segment est-ouest de ~1,6 km passant 50 m au nord : ses extrémités sont loin.
        val trail = listOf(45.0 + 50 * m to 5.99, 45.0 + 50 * m to 6.01)
        assertEquals(50.0, Accessibility.distanceToTrailM(45.0, 6.0, trail), 0.5)
        assertEquals(50.0, Accessibility.distanceToTrailM(45.0, 6.0, listOf(45.0 + 50 * m to 6.0)), 0.5)
        assertTrue(Accessibility.distanceToTrailM(45.0, 6.0, emptyList()) > 1e6)
    }

    @Test
    fun `plat = TRAIL`() {
        val p = Accessibility.profile(
            sampler = { _, _ -> 1000.0 },
            fromLat = 45.0, fromLon = 6.0, fromAltM = 1000.0,
            toLat = 45.01, toLon = 6.0, toAltM = 1010.0, // ~1.1 km, +10 m
        )
        assertEquals(Accessibility.Level.TRAIL, p.level)
        assertTrue(p.maxSlopeDegNear < 30.0)
    }

    @Test
    fun `falaise de 300 m sur 300 m = TECHNICAL`() {
        // Pente de 45° sur tout le trajet : h monte de tan(45°)*d
        val distM = 1113.0
        val p = Accessibility.profile(
            sampler = { lat, _ ->
                // pente 45° : h = 1000 + (lat-45)*111320 * tan(45°)
                1000.0 + (lat - 45.0) * 111320.0 * 1.0
            },
            fromLat = 45.0, fromLon = 6.0, fromAltM = 1000.0,
            toLat = 45.01, toLon = 6.0, toAltM = 1000.0 + distM, // sommet à +1113 m
        )
        assertEquals(Accessibility.Level.TECHNICAL, p.level)
        assertTrue(p.maxSlopeDegNear > 40.0)
    }

    @Test
    fun `pente moderee 20 deg = TRAIL`() {
        val p = Accessibility.profile(
            sampler = { lat, _ -> 1000.0 + (lat - 45.0) * 111320.0 * kotlin.math.tan(Math.toRadians(20.0)) },
            fromLat = 45.0, fromLon = 6.0, fromAltM = 1000.0,
            toLat = 45.01, toLon = 6.0, toAltM = 1000.0 + 1113.2 * kotlin.math.tan(Math.toRadians(20.0)),
        )
        assertEquals(Accessibility.Level.TRAIL, p.level)
    }

    @Test
    fun `sommet ecrete par le DEM ne cree pas de pente fantome`() {
        // Terrain plat à 2000 m dans le DEM lissé, mais le sommet OSM est à 2300 m :
        // l'ancien code comparait 2300 au DEM sur le dernier pas (100 m) -> ~72° -> TECHNICAL.
        val p = Accessibility.profile(
            sampler = { _, _ -> 2000.0 },
            fromLat = 45.0, fromLon = 6.0, fromAltM = 2000.0,
            toLat = 45.02, toLon = 6.0, toAltM = 2300.0,
        )
        assertEquals(Accessibility.Level.TRAIL, p.level)
        assertTrue(p.maxSlopeDegNear < 1.0)
    }
}
