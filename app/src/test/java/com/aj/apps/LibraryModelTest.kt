package com.aj.apps

import com.aj.apps.library.*
import com.aj.apps.shared.NativeCredentials
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class LibraryModelTest {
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
