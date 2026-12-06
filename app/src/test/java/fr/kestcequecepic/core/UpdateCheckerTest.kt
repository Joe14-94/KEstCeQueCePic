package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `comparaison numerique et non alphabetique`() {
        assertTrue(UpdateChecker.isNewer("v0.7.10", "0.7.9"))
        assertTrue(UpdateChecker.isNewer("v0.8.0", "0.7.1"))
        assertTrue(UpdateChecker.isNewer("v1.0", "0.9.9"))
        assertTrue(UpdateChecker.isNewer("v0.7.1", "0.7"))
    }

    @Test
    fun `meme version ou plus ancienne, pas de notification`() {
        assertFalse(UpdateChecker.isNewer("v0.7.1", "0.7.1"))
        assertFalse(UpdateChecker.isNewer("v0.7.0", "0.7.1"))
        assertFalse(UpdateChecker.isNewer("v0.7", "0.7.0"))
        assertFalse(UpdateChecker.isNewer("v0.7.1-beta", "0.7.1"))
    }

    @Test
    fun `tag mal forme ne plante pas`() {
        assertEquals(listOf(0), UpdateChecker.parseVersion("latest"))
        assertFalse(UpdateChecker.isNewer("latest", "0.7.1"))
    }
}
