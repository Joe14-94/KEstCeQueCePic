package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DistortionTest {

    private val w = 1344f
    private val h = 2992f

    @Test
    fun `sans coefficients le centre et les bords sont inchanges`() {
        val lens = LensDistortion(FloatArray(5), fracX = 0.6f, fracY = 1.0f)
        val (x, y) = lens.distort(100f, 500f, w, h)
        assertEquals(100f, x, 0.01f)
        assertEquals(500f, y, 0.01f)
    }

    @Test
    fun `le centre reste fixe meme avec distorsion`() {
        val lens = LensDistortion(floatArrayOf(-0.3f, 0.1f, 0f, 0f, 0f), 0.6f, 1.0f)
        val (x, y) = lens.distort(w / 2f, h / 2f, w, h)
        assertEquals(w / 2f, x, 0.5f)
        assertEquals(h / 2f, y, 0.5f)
    }

    @Test
    fun `barillet negatif rapproche les bords du centre`() {
        // k1 < 0 (grand-angle Pixel) : un point au bord HAUT doit remonter vers le centre (y diminue).
        val lens = LensDistortion(floatArrayOf(-0.3f, 0f, 0f, 0f, 0f), 0.6f, 1.0f)
        val (_, y0) = lens.distort(w / 2f, 0f, w, h) // bord haut
        assertTrue("bord haut y=$y0 doit etre > 0 et < h/2 (rapproché du centre)", y0 > 0f && y0 < h / 2f)
        val (_, y1) = lens.distort(w / 2f, h, w, h) // bord bas
        assertTrue("bord bas y=$y1 doit etre > h/2 (rapproché du centre)", y1 > h / 2f && y1 < h)
    }
}
