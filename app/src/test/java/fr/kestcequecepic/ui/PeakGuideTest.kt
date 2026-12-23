package fr.kestcequecepic.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PeakGuideTest {

    private fun guide(az: Double, el: Double, centerAz: Double = 0.0, centerEl: Double = 0.0, roll: Double = 0.0) =
        peakGuide(1080f, 2400f, 35.4, 71.0, centerAz, centerEl, roll, az, el)

    @Test
    fun `rien a signaler quand le repere est dans l image`() {
        assertNull(guide(0.0, 0.0))
        assertNull(guide(17.0, 5.0))
        assertNull(guide(2.0, 3.0, centerAz = 358.0))
    }

    @Test
    fun `le cote suit le chemin le plus court, meme au passage du nord`() {
        assertEquals(PeakGuide(GuideSide.RIGHT, 40), guide(40.0, 0.0))
        assertEquals(PeakGuide(GuideSide.RIGHT, 40), guide(30.0, 0.0, centerAz = 350.0))
        assertEquals(PeakGuide(GuideSide.LEFT, 40), guide(350.0, 0.0, centerAz = 30.0))
    }

    @Test
    fun `repere derriere soi`() {
        assertEquals(170, guide(170.0, 2.0)?.deg)
        assertEquals(PeakGuide(GuideSide.LEFT, 170), guide(190.0, 2.0))
    }

    @Test
    fun `telephone baisse ou leve`() {
        assertEquals(PeakGuide(GuideSide.UP, 60), guide(0.0, 5.0, centerEl = -55.0))
        assertEquals(PeakGuide(GuideSide.DOWN, 50), guide(0.0, 5.0, centerEl = 55.0))
    }

    @Test
    fun `le roulis change ce qui est dans l image`() {
        // 25 degrés au-dessus : dans l'image en portrait, dehors une fois penché à 90 degrés.
        assertNull(guide(0.0, 25.0))
        assertNotNull(guide(0.0, 25.0, roll = 90.0))
    }
}
