package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Formules barometriques (atmosphere standard, variation ancoree). */
class BaroAltitudeTest {

    @Test
    fun `atmosphere standard au niveau de la mer`() {
        assertEquals(0.0, BaroAltitude.standardAltitudeM(1013.25), 1.0)
    }

    @Test
    fun `atmosphere standard a 900 hPa est proche de 1000 m`() {
        // Altitude standard a 900 hPa : ~991 m (delta ~12 hPa / 100 m pres du sol).
        val alt = BaroAltitude.standardAltitudeM(900.0)
        assert(alt in 950.0..1030.0) { "altitude attendue ~991 m, obtenu $alt" }
    }

    @Test
    fun `a pression egale l'ancre est restituee exactement`() {
        assertEquals(2345.0, BaroAltitude.anchoredAltitudeM(760.0, 2345.0, 760.0), 0.001)
    }

    @Test
    fun `une baisse de pression correspond a une montee`() {
        // Le gradient decroit avec l'altitude : ~12 hPa/100 m au niveau de la mer,
        // mais ~8,9 hPa/100 m vers 760 hPa. Une baisse de 12 hPa a 760 hPa
        // correspond donc a ~134 m de montee.
        val up = BaroAltitude.anchoredAltitudeM(760.0, 1000.0, 748.0)
        assert(up - 1000.0 in 120.0..150.0) { "montee attendue ~134 m, obtenu ${up - 1000.0}" }
    }

    @Test
    fun `la symetrie pression est coherente`() {
        val up = BaroAltitude.anchoredAltitudeM(760.0, 0.0, 748.0)
        val down = BaroAltitude.anchoredAltitudeM(748.0, 0.0, 760.0)
        assertEquals(up, -down, 0.5)
    }
}
