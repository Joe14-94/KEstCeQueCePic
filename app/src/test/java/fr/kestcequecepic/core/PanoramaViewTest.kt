package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanoramaViewTest {
    private val w = 1080f
    private val h = 2400f

    /** Un point du paysage reste sous le doigt pendant le glissement. */
    @Test
    fun `le paysage suit le doigt`() {
        for ((el, zoom) in listOf(0.0 to 1f, 0.0 to 4f, 30.0 to 1f, -40.0 to 2f)) {
            val before = PanoramaView(358.0, el, zoom)
            val after = before.dragged(-60f, 25f, 1f, w, h)
            val (hf, vf) = after.fovDeg(w, h)
            val p = ScreenProjection(w, h, hf, vf, after.azDeg, after.elDeg)
            assertTrue(p.project(before.azDeg, before.elDeg))
            assertEquals("x el=$el zoom=$zoom", w / 2 - 60f, p.x, 2f)
            assertEquals("y el=$el zoom=$zoom", h / 2 + 25f, p.y, 2f)
        }
    }

    @Test
    fun `memes echelles sur les deux axes, dans les deux sens`() {
        for ((a, b) in listOf(w to h, h to w)) {
            val (hf, vf) = PanoramaView(0.0, 0.0).fovDeg(a, b)
            val p = ScreenProjection(a, b, hf, vf, 0.0, 0.0)
            assertTrue(p.project(5.0, 0.0))
            val dx = p.x - a / 2
            assertTrue(p.project(0.0, 5.0))
            assertEquals(dx, b / 2 - p.y, 0.5f)
        }
    }

    @Test
    fun `limites et passage du nord`() {
        val v = PanoramaView(1.0, 0.0).dragged(200f, 0f, 1f, w, h)
        assertTrue(v.azDeg in 340.0..360.0)
        assertEquals(60.0, PanoramaView(0.0, 59.0).dragged(0f, 5000f, 1f, w, h).elDeg, 1e-9)
        assertEquals(8f, PanoramaView(0.0, 0.0).dragged(0f, 0f, 100f, w, h).zoom)
        assertEquals(1f, PanoramaView(0.0, 0.0).dragged(0f, 0f, 0.1f, w, h).zoom)
    }
}
