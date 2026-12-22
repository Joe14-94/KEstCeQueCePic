package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.tan

class ScreenProjectionTest {

    private val w = 1080f
    private val h = 2400f
    private fun proj(az: Double = 0.0, el: Double = 0.0) = ScreenProjection(w, h, 35.4, 71.0, az, el)

    @Test
    fun `centre et bords du champ`() {
        val p = proj(az = 350.0, el = 25.0)
        assertTrue(p.project(350.0, 25.0))
        assertEquals(w / 2, p.x, 0.1f)
        assertEquals(h / 2, p.y, 0.1f)
        val q = proj()
        assertTrue(q.project(17.7, 0.0))
        assertEquals(w, q.x, 0.5f)
        assertTrue(q.project(0.0, 35.5))
        assertEquals(0f, q.y, 0.5f)
    }

    @Test
    fun `perspective - pas une regle de trois`() {
        val p = proj()
        assertTrue(p.project(0.0, 20.0))
        val expected = h / 2 * (1 - tan(Math.toRadians(20.0)) / tan(Math.toRadians(35.5)))
        assertEquals(expected, p.y.toDouble(), 0.5)
        // L'ancienne règle « px par degré » était ~64 px à côté.
        assertTrue(p.y - (h / 2 - 20f * h / 71f) > 50f)
    }

    @Test
    fun `en visant haut, un ecart d azimut compte moins`() {
        val p = proj(el = 60.0)
        assertTrue(p.project(10.0, 60.0))
        val flat = proj().run { project(10.0, 0.0); x - w / 2 }
        assertTrue((p.x - w / 2) < 0.55f * flat)
    }

    @Test
    fun `derriere l objectif = non projete`() {
        assertFalse(proj().project(180.0, 0.0))
        assertFalse(proj().project(Double.NaN, 0.0))
        assertFalse(proj().mayBeVisible(90.0))
        assertTrue(proj(az = 359.0).mayBeVisible(2.0)) // passage du nord
    }

    @Test
    fun `la crete couvre toute la largeur, meme en visant haut ou bas`() {
        for (el in listOf(-40.0, 0.0, 30.0)) {
            // Relief à la hauteur visée : la crête traverse l'écran.
            val horizon = FloatArray(HorizonComputer.AZ_COUNT) { Math.toRadians(el).toFloat() }
            val pts = proj(az = 5.0, el = el).ridge(horizon)
            val xs = pts.filterIndexed { i, _ -> i % 2 == 0 }
            assertTrue("el $el", xs.first() <= 0f && xs.last() >= w)
            assertTrue("el $el : de gauche à droite", xs.zipWithNext().all { (a, b) -> b > a })
        }
    }
}
