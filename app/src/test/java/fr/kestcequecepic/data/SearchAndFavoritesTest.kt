package fr.kestcequecepic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchAndFavoritesTest {

    @Test
    fun `mots cherches - accents, tirets et apostrophes`() {
        assertEquals(listOf("mont", "blanc"), searchTokens("  Mont-Blanc "))
        assertEquals(listOf("col", "de", "l", "izoard"), searchTokens("Col de l'Izoard"))
        assertEquals(listOf("meije"), searchTokens("Méije"))
        assertTrue(searchTokens(" %_' ").isEmpty())
    }

    @Test
    fun `lettres nordiques, polonaises et allemandes`() {
        assertEquals("grossglockner", foldLetters(normalizeName("Großglockner")))
        assertEquals("galdhopiggen", foldLetters(normalizeName("Galdhøpiggen")))
        assertEquals("dlugi giewont", foldLetters(normalizeName("Długi Giewont")))
    }

    @Test
    fun `recherche par mot interieur et dans tous les ordres`() {
        fun names(q: String) = DemoPeaksSource.searchByName(searchTokens(q), 10).map { it.name }
        assertTrue("Col du Galibier" in names("galibier"))
        assertTrue("Col du Galibier" in names("galibier col"))
        assertTrue(names("x").isEmpty())
        assertTrue(names("").isEmpty())
    }

    @Test
    fun `le journal des versions est trie, la plus recente en tete`() {
        val codes = Changelog.versions.map { it.versionCode }
        assertEquals(codes.sortedDescending().distinct(), codes)
    }
}
