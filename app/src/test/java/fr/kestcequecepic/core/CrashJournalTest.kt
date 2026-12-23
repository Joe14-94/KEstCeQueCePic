package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashJournalTest {
    @Test
    fun `la cause reste lisible meme loin dans la pile`() {
        val head = List(40) { "at ligne $it" }
        val report = (head + "Caused by: disque plein" + List(20) { "at cause $it" }).joinToString("\n")
        val lines = CrashJournal.excerpt(report).lines()
        assertTrue("Caused by: disque plein" in lines)
        assertEquals(29, lines.size)
        assertEquals("a\nb", CrashJournal.excerpt("a\nb"))
    }
}
