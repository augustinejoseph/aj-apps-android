package com.aj.apps

import com.aj.apps.library.*
import com.aj.apps.shared.NativeCredentials
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class LibraryModelTest {
    @Test fun pageTurnsRespectThresholdDirectionAndBookBoundaries() {
        assertEquals(2, libraryPageTurnTarget(2, 5, -20f, 48f))
        assertEquals(3, libraryPageTurnTarget(2, 5, -80f, 48f))
        assertEquals(1, libraryPageTurnTarget(2, 5, 80f, 48f))
        assertEquals(0, libraryPageTurnTarget(0, 5, 80f, 48f))
        assertEquals(4, libraryPageTurnTarget(4, 5, -80f, 48f))
        assertEquals(0, libraryPageTurnTarget(0, 1, -80f, 48f))
    }

    @Test fun similarTitlesIgnoreCasePunctuationAndSmallEditionSuffixes() {
        assertTrue(librarySimilarTitle("The Great Book", "THE GREAT BOOK!"))
        assertTrue(librarySimilarTitle("A Long Journey Through Time", "A Long Journey Through Time revised"))
        assertTrue(librarySimilarTitle("മലയാളം പുസ്തകം", "മലയാളം പുസ്തകം!"))
        assertFalse(librarySimilarTitle("One book", "Another book"))
        assertFalse(librarySimilarTitle("", ""))
    }

    @Test fun readerOnlyShowsChapterAtBoundaryAndFiltersRunningHeader() {
        fun paragraph(id: String, text: String, top: Int) = JSONObject().put("id", id).put("text", text).put("bbox", org.json.JSONArray(listOf(0, top, 100, top + 20)))
        val sections = listOf(
            JSONObject().put("chapter", "Chapter one").put("height", 1000).put("paragraphs", org.json.JSONArray().put(paragraph("p0", "Body", 50))),
            JSONObject().put("chapter", "Chapter one").put("height", 1000).put("paragraphs", org.json.JSONArray().put(paragraph("p1", "Chapter one", 20)).put(paragraph("p2", "Chapter one", 500))),
            JSONObject().put("chapter", "Chapter two").put("paragraphs", org.json.JSONArray().put(paragraph("p3", "Chapter two", 20))))
        assertTrue(libraryShowChapter(sections, 0))
        assertFalse(libraryShowChapter(sections, 1))
        assertFalse(libraryShowChapter(sections, 2))
        assertEquals(listOf("p2"), libraryReaderParagraphs(sections, 1).map { it.text("id") })
        assertEquals(2, sections[1].array("paragraphs").length())
    }
    @Test fun dictionaryNormalizesPunctuationCaseAndUnicodeWithoutDroppingPhrases() {
        assertEquals("practice", LibraryDictionary.normalize("  “PRACTICE!” "))
        assertEquals("café", LibraryDictionary.normalize("Cafe\u0301"))
        assertEquals("take care", LibraryDictionary.normalize("Take care."))
    }

    @Test fun resumeChoosesLatestServerLocationAcrossBooksAndVersions() {
        fun book(id: String, version: String, location: String, at: String) = JSONObject().put("id", id).put("state", JSONObject().put("progress",
            JSONObject().put(version, JSONObject().put("location", location).put("locationAt", at))))
        val original = book("newer-import", "original", "p5", "2026-12-19T09:00:00.000Z")
        val cards = book("older-import", "cards-v2", "card7", "2026-12-19T10:00:00.000Z")
        val empty = book("no-position", "original", "", "2026-12-19T11:00:00.000Z")
        val target = libraryLastReading(listOf(empty, original, cards))!!
        assertEquals("older-import", target.text("book"))
        assertEquals("cards-v2", target.text("version"))
        assertEquals("card7", target.text("location"))
        assertNull(libraryLastReading(listOf(empty)))
    }
    @Test fun contentsGroupsRepeatedChapterTitlesWithoutRemovingSourceSections() {
        val sections = listOf(" One ", "ONE", "Two", "One", "", "").map { JSONObject().put("chapter", it) }
        assertEquals(listOf(0, 2, 4, 5), libraryContents(sections))
        assertEquals(6, sections.size)
    }
    @Test fun homeProgressUsesLatestOriginalOrActiveCardsAndIgnoresArchivedVersions() {
        val original = JSONObject().put("furthest", .2).put("locationAt", "2026-12-18T10:00:00.000Z")
        val cards = JSONObject().put("furthest", .4).put("locationAt", "2026-12-18T11:00:00.000Z")
        val archived = JSONObject().put("furthest", .9).put("locationAt", "2026-12-18T12:00:00.000Z")
        val book = JSONObject().put("activeVersion", "cards-v1").put("state", JSONObject().put("progress",
            JSONObject().put("original", original).put("cards-v1", cards).put("archived", archived)))
        assertEquals(.4, libraryBookProgress(book)!!.getDouble("furthest"), 0.0)
        original.put("locationAt", "2026-12-18T13:00:00.000Z")
        assertEquals(.2, libraryBookProgress(book)!!.getDouble("furthest"), 0.0)
        assertNull(libraryBookProgress(JSONObject()))
    }
    private fun progress(version: String = "original", epoch: String = "1970-01-01T00:00:00.000Z", fraction: Double = .5, location: String = "p2", reset: Boolean = false) =
        JSONObject().put("id", UUID.randomUUID().toString()).put("kind", "progress").put("version", version).put("epoch", epoch).put("reset", reset)
            .put("completed", org.json.JSONArray().put(location)).put("furthest", fraction).put("location", location).put("at", "2026-12-18T10:00:00.000Z").put("finished", false)
    @Test fun resetRejectsStaleDeviceProgressAndVersionsStayIndependent() {
        var state = LibraryModel.apply(emptyReadingState(), progress())
        state = LibraryModel.apply(state, progress(epoch = "2026-12-18T11:00:00.000Z", fraction = 0.0, location = "p1", reset = true))
        state = LibraryModel.apply(state, progress(fraction = 1.0, location = "p99"))
        assertEquals("p1", state.getJSONObject("progress").getJSONObject("original").getString("location"))
        assertEquals(0.0, state.getJSONObject("progress").getJSONObject("original").getDouble("furthest"), 0.0)
        state = LibraryModel.apply(state, progress(version = "cards-v1", fraction = .7))
        assertEquals(0.0, state.getJSONObject("progress").getJSONObject("original").getDouble("furthest"), 0.0)
        assertEquals(.7, state.getJSONObject("progress").getJSONObject("cards-v1").getDouble("furthest"), 0.0)
    }
    @Test fun conflictsRetainBothNotesAndBookmarkRetriesDoNotDuplicate() {
        fun annotation(kind: String, annotationId: String, text: String, revision: Int = 0) = JSONObject().put("id", UUID.randomUUID().toString()).put("kind", kind)
            .put("annotationId", annotationId).put("target", "p1").put("version", "original").put("text", text).put("baseRevision", revision).put("deleted", false)
        val id = UUID.randomUUID().toString()
        var state = LibraryModel.apply(emptyReadingState(), annotation("note", id, "Web note"))
        state = LibraryModel.apply(state, annotation("note", id, "Offline note"))
        assertEquals(setOf("Web note", "Offline note"), state.array("annotations").objects().map { it.text("text") }.toSet())
        assertEquals(id, state.array("annotations").getJSONObject(1).getString("conflictOf"))
        state = LibraryModel.apply(state, annotation("bookmark", UUID.randomUUID().toString(), ""))
        state = LibraryModel.apply(state, annotation("bookmark", UUID.randomUUID().toString(), ""))
        assertEquals(3, state.array("annotations").length())
    }
    @Test fun replayedConflictReceiptDoesNotDuplicateItsCopy() {
        val original = UUID.randomUUID().toString()
        fun note(text: String) = JSONObject().put("id", UUID.randomUUID().toString()).put("kind", "note").put("annotationId", original)
            .put("target", "p1").put("version", "original").put("text", text).put("baseRevision", 0).put("deleted", false)
        var state = LibraryModel.apply(emptyReadingState(), note("Web"))
        val pending = note("Android")
        state = LibraryModel.apply(state, pending)
        state = LibraryModel.apply(state, pending)
        assertEquals(2, state.array("annotations").length())
    }
    @Test fun generatedTimestampsUseTheSameMillisecondPrecisionAsTheServer() {
        val mutation = LibraryModel.progress(emptyReadingState(), "original", "p1", .2)
        assertTrue(mutation.getString("at").matches(Regex(".*\\.\\d{3}Z")))
        val reset = LibraryModel.progress(emptyReadingState(), "original", "p1", 0.0, reset = true)
        assertTrue(reset.getString("epoch").matches(Regex(".*\\.\\d{3}Z")))
    }
}
