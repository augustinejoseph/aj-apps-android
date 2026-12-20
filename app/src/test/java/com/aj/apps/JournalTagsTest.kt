package com.aj.apps

import com.aj.apps.journal.*
import org.junit.Assert.*
import org.junit.Test

class JournalTagsTest {
    @Test fun fuzzyMatchingSupportsPrefixesTyposAndInitials() {
        listOf("trav", "trvel", "trvl", "traveel").forEach { assertTrue(journalTagScore("Travel", it) > 0) }
        assertEquals(0, journalTagScore("Travel", "work"))
        assertEquals(0, journalTagScore("Travel", "tv"))
    }
    @Test fun suggestionsRankExistingTagsAndExcludeSelectedTags() {
        assertEquals(listOf("Travel", "Reading", "Work"), journalTagSuggestions(listOf("Work", "Travel", "Family", "Reading"), listOf(" family "), "", "Travel to see family"))
        assertEquals(listOf("Travel"), journalTagSuggestions(listOf("Work", "Travel"), emptyList(), "trvel", "Work"))
        assertTrue(journalTagSuggestions(emptyList(), emptyList(), "", "No invented tags").isEmpty())
    }
    @Test fun normalizationPreservesMultiwordAndMalayalamTags() {
        assertEquals(listOf("Quiet moments", "യാത്ര"), uniqueJournalTags(listOf(" Quiet   moments ", "quiet moments", "Quiet\u00a0moments", "", "യാത്ര", "യാത്ര")))
    }
}
