package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Projection des sentiers (altitude DEM, masquage) et normalisation SAC — audit v0.7.0. */
class TrailProjectorTest {

    @Test
    fun `sac_scale normalise, la valeur la plus difficile gagne`() {
        assertEquals(SacLevel.T1, SacLevel.parse("hiking"))
        assertEquals(SacLevel.T5, SacLevel.parse("demanding_alpine_hiking"))
        assertEquals(SacLevel.T6, SacLevel.parse("difficult_alpine_hiking"))
        assertEquals(SacLevel.T2, SacLevel.parse("T2 - mountain hiking trail"))
        assertEquals(SacLevel.T3, SacLevel.parse("mountain_hiking;demanding_mountain_hiking"))
        assertEquals(SacLevel.T2, SacLevel.parse("muntain_hiking"))
        assertEquals(SacLevel.UNKNOWN, SacLevel.parse("yes"))
        assertEquals(SacLevel.UNKNOWN, SacLevel.parse(null))
    }

    @Test
    fun `sentier sur terrain plat a la hauteur de l oeil, pas au niveau de la mer`() {
        // Observateur et sentier sur un plateau à 2000 m : le sentier doit être
        // juste sous l'horizon (œil à 1,6 m), PAS ~60° plus bas (ancien bug : altitude 0).
        val trail = listOf(45.0 to 6.0 + 1000.0 / (111320.0 * Math.cos(Math.toRadians(45.0))))
        val p = TrailProjector.project(
            trails = listOf(SacLevel.T2 to trail),
            obsLatDeg = 45.0,
            obsLonDeg = 6.0,
            sampler = { _, _ -> 2000.0 },
        ).single()
        assertEquals(90.0, p.azDeg[0].toDouble(), 0.5) // plein est
        assertTrue("élévation ${p.elDeg[0]}", p.elDeg[0] > -0.5 && p.elDeg[0] < 0.0)
        assertTrue(p.visible[0])
    }

    @Test
    fun `sentier cache derriere une crete, visible devant`() {
        // Crête de 2300 m entre 1,5 et 2 km à l'est ; plateau à 2000 m ailleurs.
        val cosLat = Math.cos(Math.toRadians(45.0))
        fun lonAt(eastM: Double) = 6.0 + eastM / (111320.0 * cosLat)
        val sampler = { _: Double, lon: Double ->
            val east = (lon - 6.0) * 111320.0 * cosLat
            if (east in 1500.0..2000.0) 2300.0 else 2000.0
        }
        val p = TrailProjector.project(
            trails = listOf(SacLevel.T2 to listOf(45.0 to lonAt(1000.0), 45.0 to lonAt(3000.0))),
            obsLatDeg = 45.0,
            obsLonDeg = 6.0,
            sampler = sampler,
        ).single()
        assertTrue("devant la crête : visible", p.visible[0])
        assertFalse("derrière la crête : masqué", p.visible[1])
    }
}
