package dev.android.anotheriptvplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTextSearchTest {

    @Test
    fun steppedSearchTriggersAtFourThenEveryTwoCharacters() {
        var active = ""

        // Below 4 chars: never triggers search.
        for (input in listOf("a", "an", "ani")) {
            active = CatalogTextSearch.nextSteppedQuery(input, active)
            assertEquals("Expected empty query for '$input'", "", active)
        }

        // 4 chars: triggers first search.
        active = CatalogTextSearch.nextSteppedQuery("anim", active)
        assertEquals("anim", active)

        // 5 chars: holds previous 4-char search so typing doesn't pause.
        active = CatalogTextSearch.nextSteppedQuery("anima", active)
        assertEquals("anim", active)

        // 6 chars: triggers next search.
        active = CatalogTextSearch.nextSteppedQuery("animal", active)
        assertEquals("animal", active)

        // 7 chars: holds 6-char search.
        active = CatalogTextSearch.nextSteppedQuery("animal ", active)
        assertEquals("animal", active)
        active = CatalogTextSearch.nextSteppedQuery("animal k", active)
        assertEquals("animal k", active) // trimmed length 8 -> triggers

        // 9 chars: holds 8-char search.
        active = CatalogTextSearch.nextSteppedQuery("animal ki", active)
        assertEquals("animal k", active)

        // 10 chars: triggers search.
        active = CatalogTextSearch.nextSteppedQuery("animal kin", active)
        assertEquals("animal kin", active)

        // Backspace below 4 chars clears immediately.
        active = CatalogTextSearch.nextSteppedQuery("ani", active)
        assertEquals("", active)
    }

    @Test
    fun whitespaceOnlyPaddingDoesNotTriggerEarly() {
        assertEquals("", CatalogTextSearch.nextSteppedQuery("  ab  ", ""))
        assertEquals("abcd", CatalogTextSearch.nextSteppedQuery("  abcd  ", ""))
    }

    @Test
    fun pasteJumpFromEmptyRunsInsteadOfStayingBlank() {
        val active = CatalogTextSearch.nextSteppedQuery("house", "")
        assertEquals("house", active)
        // Adding 1 char reaches 6 (even step) -> updates; adding 1 more stays.
        val atSix = CatalogTextSearch.nextSteppedQuery("houses", active)
        assertEquals("houses", atSix)
        assertEquals("houses", CatalogTextSearch.nextSteppedQuery("housess", atSix))
    }

    @Test
    fun compiledQueryAndTurkishNormalizationMatchExpected() {
        val tokens = CatalogTextSearch.compileQuery("Animal  Kingdom")
        assertTrue(CatalogTextSearch.matchesCompiled(tokens, "Animal Kingdom (2016)"))
        assertFalse(CatalogTextSearch.matchesCompiled(tokens, "Animal Planet"))

        // Turkish dotted / dotless I normalization must remain exact.
        assertEquals("istanbul", CatalogTextSearch.normalize("İstanbul"))
        assertEquals("ısparta", CatalogTextSearch.normalize("ISPARTA"))
        assertTrue(CatalogTextSearch.matches("istanbul", "İSTANBUL TV"))
        assertTrue(CatalogTextSearch.matches("kanal1", "Kanal-1"))
    }
}
