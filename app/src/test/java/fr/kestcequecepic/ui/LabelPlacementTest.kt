package fr.kestcequecepic.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cols invisibles à Pralognan : ils perdaient toujours la place face aux sommets. */
class LabelPlacementTest {

    private data class Box(val l: Float, val t: Float, val r: Float, val b: Float)

    private fun freeOf(boxes: List<Box>) = { l: Float, t: Float, r: Float, b: Float ->
        boxes.none { r > it.l && it.r > l && b > it.t && it.b > t }
    }

    @Test
    fun `un sommet a son etiquette au-dessus du repere`() {
        val s = LabelPlacement.place(500f, 800f, 200f, 60f, false, 50f, 8f, freeOf(emptyList()))!!
        assertFalse(s.below)
        assertEquals(800f - 50f - 60f, s.top, 0.01f)
        assertEquals(750f, s.stemEndY, 0.01f)
    }

    @Test
    fun `un col pend sous son repere, hors de la zone des sommets`() {
        // Étiquette d'un sommet voisin déjà posée juste au-dessus du col.
        val peakLabel = Box(480f, 680f, 720f, 745f)
        val s = LabelPlacement.place(500f, 800f, 200f, 60f, true, 50f, 8f, freeOf(listOf(peakLabel)))
        assertNotNull("le col doit trouver une place", s)
        assertTrue(s!!.below)
        assertEquals(850f, s.top, 0.01f)
    }

    @Test
    fun `col en repli au-dessus si le dessous est pris, sommet abandonne si occupe`() {
        val belowTaken = Box(480f, 840f, 720f, 920f)
        val s = LabelPlacement.place(500f, 800f, 200f, 60f, true, 50f, 8f, freeOf(listOf(belowTaken)))!!
        assertFalse(s.below)
        val aboveTaken = Box(480f, 680f, 720f, 745f)
        assertNull(LabelPlacement.place(500f, 800f, 200f, 60f, false, 50f, 8f, freeOf(listOf(aboveTaken))))
    }
}
