package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.atan2

/** Calcul d'horizon terrain : physique du ray-casting (courbure + occlusion). */
class HorizonComputerTest {

    @Test
    fun `mer plate - l horizon marin est sous l horizontale`() {
        // Aucun terrain (tout a 0 m) : l'horizon ne peut pas monter au-dessus
        // de la tangente — il descend avec la courbure.
        val h = HorizonComputer.compute({ _, _ -> 0 }, 45.0, 6.0, 1000.0)
        assertTrue(h.all { it < 0f })
        // A 200 km avec obs a 1000 m : ~ -1,3 deg attendus.
        val drop = 200_000.0 * 200_000.0 / (2.0 * 6371000.0 * 7.0 / 6.0)
        val expected = Math.toDegrees(atan2(0.0 - 1000.0 - drop, 200_000.0))
        assertEquals(expected, Math.toDegrees(h[0].toDouble()), 0.6)
    }

    @Test
    fun `un mur a 10 km domine l horizon dans son azimut`() {
        // Mur de 1000 m exactement au nord (azimut 0), tout le reste a 0.
        val h = HorizonComputer.compute(
            { lat, lon ->
                val dLat = (lat - 45.0) * 111320.0
                val dLon = (lon - 6.0) * 111320.0 * Math.cos(Math.toRadians(45.0))
                if (Math.abs(dLat - 10_000.0) < 700.0 && Math.abs(dLon) < 700.0) 1000 else 0
            },
            45.0, 6.0, 0.0,
        )
        val drop = 10_000.0 * 10_000.0 / (2.0 * 6371000.0 * 7.0 / 6.0)
        val expected = Math.toDegrees(atan2(1000.0 - 0.0 - drop, 10_000.0))
        assertEquals(expected, Math.toDegrees(HorizonComputer.angleAt(h, 0.0).toDouble()), 0.35)
        // A l'oppose (azimut 180) le mur est absent : horizon marin bas.
        assertTrue(HorizonComputer.angleAt(h, 180.0) < 0f)
    }

    @Test
    fun `angleAt reboucle les azimuts`() {
        val h = FloatArray(HorizonComputer.AZ_COUNT) { it.toFloat() }
        assertEquals(h[0], HorizonComputer.angleAt(h, 360.0))
        assertEquals(h[0], HorizonComputer.angleAt(h, 0.0))
        // -0,1° tombe dans le bac 719 (arrondi vers le bas) — comportement voulu.
        assertEquals(h[719], HorizonComputer.angleAt(h, -0.1))
        assertEquals(h[360], HorizonComputer.angleAt(h, 180.4))
    }

    @Test
    fun `elevation apparente inclut la courbure`() {
        // Un point au meme niveau a 100 km parait ~672 m plus bas
        // (courbure + refraction standard) : -0,386 deg.
        val ang = HorizonComputer.apparentElevationRad(1000.0, 1000.0, 100_000.0)
        assertTrue(ang < 0.0)
        assertEquals(-0.00672, ang, 0.0003)
    }
}
