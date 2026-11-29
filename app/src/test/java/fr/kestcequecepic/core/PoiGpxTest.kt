package fr.kestcequecepic.core

import fr.kestcequecepic.data.FavPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Round-trip GPX : sérialisation -> relecture (parseur tolérant sur la chaîne). */
class PoiGpxTest {

    private val points = listOf(
        FavPoint(-1, "Mon bivouac & <co>", 45.4167, 6.7167, 1420, custom = true),
        FavPoint(42, "Mont Blanc", 45.8336, 6.8647, 4808, custom = false),
        FavPoint(-3, "Plage", 43.2965, 5.3698, 0, custom = true),
    )

    @Test
    fun `le gpx contient tous les points avec lat lon name ele`() {
        val gpx = PoiGpx.toGpx(points)
        assertTrue(gpx.contains("<gpx version=\"1.1\""))
        assertTrue(gpx.contains("lat=\"45.416700\" lon=\"6.716700\""))
        assertTrue(gpx.contains("<name>Mont Blanc</name>"))
        assertTrue(gpx.contains("<ele>4808</ele>"))
        assertEquals(3, gpx.split("<wpt ").size - 1)
    }

    @Test
    fun `les caracteres speciaux sont echappes`() {
        val gpx = PoiGpx.toGpx(points)
        assertTrue(gpx.contains("Mon bivouac &amp; &lt;co&gt;"))
        // Aucun '&' brut ne doit subsister dans un nom
        val nameLine = gpx.lineSequence().first { it.contains("<name>") && it.contains("bivouac") }
        assertTrue(!nameLine.contains(" & "))
    }

    @Test
    fun `un point sans altitude n a pas de balise ele`() {
        val gpx = PoiGpx.toGpx(listOf(points[2]))
        assertTrue(!gpx.contains("<ele>"))
    }
}
