package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** FOV visible à l'écran avec recadrage FILL_CENTER du PreviewView. */
class VisibleFovTest {

    // Pixel 10 Pro : écran 1344x2992 portrait, capteur 6.4x4.8 mm paysage, focale 4.7 mm.
    private val sw = 1344f
    private val sh = 2992f
    private val physW = 6.4f
    private val physH = 4.8f
    private val focal = 4.7f

    @Test
    fun `en portrait le FOV horizontal visible est bien plus etroit que le capteur`() {
        val (h, v) = VisibleFov.compute(sw, sh, portrait = true, physW, physH, focal, 1f)
        // petit axe capteur = 54.1° ; FILL_CENTER n'en montre que ~60% -> ~34°
        assertTrue("hFov visible $h deg, attendu ~33-36", h in 32.0..36.0)
        // grand axe vertical : 100% visible -> ~68°
        assertTrue("vFov visible $v deg, attendu ~66-70", v in 66.0..70.0)
    }

    @Test
    fun `en paysage le grand axe devient horizontal`() {
        val (h, v) = VisibleFov.compute(sh, sw, portrait = false, physW, physH, focal, 1f)
        assertTrue("hFov paysage $h deg attendu ~66-70 (100% du grand axe)", h in 66.0..70.0)
        assertTrue("vFov paysage $v deg attendu ~33-36", v in 32.0..36.0)
    }

    @Test
    fun `le zoom reduit le FOV visible`() {
        val (h1, v1) = VisibleFov.compute(sw, sh, true, physW, physH, focal, 1f)
        val (h2, v2) = VisibleFov.compute(sw, sh, true, physW, physH, focal, 2f)
        assertTrue(h2 < h1)
        assertTrue(v2 < v1)
        assertEquals(h1 / 2.0, h2, 1.5) // zoom x2 ≈ FOV / 2 (petit angle)
    }

    @Test
    fun `valeurs degradees raisonnables`() {
        val (h, v) = VisibleFov.compute(0f, 0f, true, 0f, 0f, 0f, 1f)
        assertEquals(62.0, h, 0.01)
        assertEquals(45.0, v, 0.01)
    }
}
