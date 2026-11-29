package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar

/** Position du soleil : invariants physiques connus. */
class SunPositionTest {

    private fun at(year: Int, month: Int, day: Int, hourUtc: Int, lat: Double, lon: Double): Pair<Double, Double> {
        val cal = GregorianCalendar()
        cal.set(year, month - 1, day, hourUtc, 0, 0)
        cal.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return SunPosition.compute(lat, lon, cal.timeInMillis)
    }

    @Test
    fun `midi solaire a Greenwich le soleil est plein sud`() {
        // 21 juin 12h UTC a Greenwich (lon 0) : soleil ~ plein sud (azimut ~180)
        val (az, el) = at(2026, 6, 21, 12, 51.5, 0.0)
        assertEquals(180.0, az, 6.0)
        // Solstice d'ete a 51.5N : elevation max ~ 90 - 51.5 + 23.44 = ~62 deg
        assertTrue("elevation $el attendue ~62", el in 58.0..66.0)
    }

    @Test
    fun `solstice d hiver le soleil est plus bas`() {
        val (_, elEte) = at(2026, 6, 21, 12, 51.5, 0.0)
        val (_, elHiver) = at(2026, 12, 21, 12, 51.5, 0.0)
        assertTrue("hiver $elHiver < ete $elEte", elHiver < elEte - 40.0)
    }

    @Test
    fun `le matin le soleil est a l est`() {
        val (az, el) = at(2026, 6, 21, 6, 48.85, 2.35) // Paris 6h UTC = 8h legale
        assertTrue("azimut matin $az attendu ~90 (est)", az in 60.0..120.0)
        assertTrue(el > 0.0)
    }

    @Test
    fun `de nuit le soleil est sous l horizon`() {
        val (_, el) = at(2026, 6, 21, 23, 48.85, 2.35)
        assertTrue(el < 0.0)
    }
}
