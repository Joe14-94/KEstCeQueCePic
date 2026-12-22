package fr.kestcequecepic.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationFreshnessTest {
    @Test
    fun `age du fix mesure sur l horloge monotone`() {
        val s = 1_000_000_000L
        assertTrue(LocationTracker.isFresh(nowElapsedNs = 100 * s, fixElapsedNs = 95 * s))
        assertTrue(LocationTracker.isFresh(100 * s, 40 * s))
        assertFalse(LocationTracker.isFresh(100 * s, 39 * s))
    }
}
