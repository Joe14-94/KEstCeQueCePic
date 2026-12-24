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
        val h = HorizonComputer.compute({ _, _ -> 0.0 }, 45.0, 6.0, 1000.0)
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
                if (Math.abs(dLat - 10_000.0) < 700.0 && Math.abs(dLon) < 700.0) 1000.0 else 0.0
            },
            45.0, 6.0, 0.0,
        )
        // Invariant physique : l'horizon au nord (mur) depasse largement
        // l'horizon au sud (mer plate, ~0 deg) d'au moins 5 degres.
        val north = Math.toDegrees(HorizonComputer.angleAt(h, 0.0).toDouble())
        val south = Math.toDegrees(HorizonComputer.angleAt(h, 180.0).toDouble())
        assertTrue("horizon nord $north deg devrait depasser 5 deg", north > 5.0)
        assertTrue(
            "le mur doit dominer l'horizon oppose de >5 deg (nord=$north, sud=$south)",
            north - south > 5.0,
        )
        assertTrue(south < 0f)
    }

    @Test
    fun `une crete plus haute derriere un sommet ne le masque pas`() {
        // Au nord : colline de 500 m à 5 km, mur de 3000 m à 20 km ; observateur à 0 m.
        val p = HorizonComputer.computeProfile(
            { lat, _ ->
                val north = (lat - 45.0) * 111195.0
                when {
                    north in 4_700.0..5_300.0 -> 500.0
                    north in 19_000.0..21_000.0 -> 3000.0
                    else -> 0.0
                }
            },
            45.0, 6.0, 0.0,
        )
        val crest = Math.toDegrees(HorizonComputer.angleAt(p.line, 0.0).toDouble())
        val hill = Math.toDegrees(HorizonComputer.apparentElevationRad(500.0, 0.0, 5_000.0))
        assertTrue("la crête ($crest) dépasse la colline ($hill)", crest > hill + 1.5)
        // La colline est devant : rien ne la cache.
        assertTrue(p.maxBeforeDeg(0.0, 5_000.0) < hill)
        // Un point bas entre les deux est, lui, caché par la colline.
        val low = Math.toDegrees(HorizonComputer.apparentElevationRad(300.0, 0.0, 10_000.0))
        assertTrue(p.maxBeforeDeg(0.0, 10_000.0) > low + 1.5)
        // Trop près pour que le DEM se prononce.
        assertTrue(p.maxBeforeDeg(0.0, 1_500.0) <= -90.0)
        // Rebouclage au nord.
        assertEquals(p.maxBeforeDeg(0.0, 10_000.0), p.maxBeforeDeg(360.0, 10_000.0), 1e-9)
    }

    @Test
    fun `depuis un sommet, un repere tres en contrebas n est pas masque`() {
        // Sommet isolé de 3000 m au-dessus d'une plaine à 0 m ; repère de 500 m à 5 km (-27°).
        val p = HorizonComputer.computeProfile({ _, _ -> 0.0 }, 45.0, 6.0, 3000.0)
        val target = Math.toDegrees(HorizonComputer.apparentElevationRad(500.0, 3000.0, 5_000.0))
        assertTrue(p.maxBeforeDeg(0.0, 5_000.0) < target)
    }

    @Test
    fun `silhouettes emboitees, de la plus proche a la crete`() {
        val p = HorizonComputer.computeProfile(
            { lat, _ -> ((lat - 45.0) * 20_000.0).coerceIn(0.0, 3000.0) }, 45.0, 6.0, 500.0,
        )
        val layers = p.layers(10)
        assertEquals(10, layers.size)
        for (i in 1 until layers.size) for (a in layers[i].indices) assertTrue(layers[i][a] >= layers[i - 1][a])
        for (a in p.line.indices) assertEquals(p.line[a], layers.last()[a], 1e-5f)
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

    @Test
    fun `altitude manuelle vide - sommets et crete ancres sur le sol du DEM`() {
        // Position manuelle à Pralognan sans altitude saisie (0 m) : DEM 1415 m.
        assertEquals(1415.0, HorizonComputer.anchorAltitudeM(0.0, 1415.0), 1e-9)
        // Altitude plausible (GPS, saisie) : elle prime sur le DEM lissé.
        assertEquals(1420.0, HorizonComputer.anchorAltitudeM(1420.0, 1415.0), 1e-9)
        assertEquals(1000.0, HorizonComputer.anchorAltitudeM(1000.0, 1415.0), 1e-9)
        // Sol sous 600 m (Lyon) : 0 m restait « plausible » en v0.7.1.
        assertEquals(266.0, HorizonComputer.anchorAltitudeM(0.0, 266.0), 1e-9)
        // Pas de DEM : on garde l'altitude déclarée.
        assertEquals(0.0, HorizonComputer.anchorAltitudeM(0.0, null), 1e-9)
    }
}
