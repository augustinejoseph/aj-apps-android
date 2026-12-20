package com.aj.apps

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.aj.apps.library.*
import com.aj.apps.shared.NativeCredentials
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class LibraryPersistenceTest {
    @Test fun pendingProgressReplacesOlderValuesAndRetainsResetAndCompletion() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val owner = "coalescing-${UUID.randomUUID()}"
        val book = UUID.randomUUID().toString()
        try {
            store.saveMutation(owner, book, progress(fraction = .8, location = "p8"))
            store.saveMutation(owner, book, progress(fraction = .2, location = "p2"))
            assertEquals(1, store.dao.operations(owner).size)
            var queued = JSONObject(store.dao.operations(owner).single().json)
            assertEquals("p2", queued.text("location"))
            assertEquals(.8, queued.getDouble("furthest"), .0)
            assertEquals(setOf("p8", "p2"), queued.array("completed").strings().toSet())
            store.saveMutation(owner, book, progress(epoch = "2026-12-19T10:00:00.000Z", fraction = .0, location = "p1", reset = true))
            store.saveMutation(owner, book, progress(epoch = "2026-12-19T10:00:00.000Z", fraction = .1, location = "p2"))
            queued = JSONObject(store.dao.operations(owner).single().json)
            assertTrue(queued.getBoolean("reset"))
            assertEquals(.1, queued.getDouble("furthest"), .0)
            store.saveMutation(owner, book, progress(version = "cards-v1"))
            assertEquals(2, store.dao.operations(owner).size)
        } finally { store.dao.discardOperations(owner); store.dao.discardRecords(owner) }
    }
    @Test fun editsReplaceOnlyTheSamePendingAnnotationAndKeepServerBaseRevision() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val owner = "annotation-queue-${UUID.randomUUID()}"
        val book = UUID.randomUUID().toString()
        fun edit(annotation: String, text: String, revision: Int) = JSONObject().put("id", UUID.randomUUID().toString())
            .put("kind", "note").put("annotationId", annotation).put("target", "epub:0").put("version", "file")
            .put("text", text).put("baseRevision", revision).put("deleted", false)
        try {
            store.saveMutation(owner, book, edit("note-a", "First", 0))
            store.saveMutation(owner, book, edit("note-b", "Separate", 0))
            store.saveMutation(owner, book, edit("note-a", "Revised", 1))
            val queued = store.dao.operations(owner).map { JSONObject(it.json) }
            assertEquals(2, queued.size)
            assertEquals("Revised", queued.single { it.text("annotationId") == "note-a" }.text("text"))
            assertEquals(0, queued.single { it.text("annotationId") == "note-a" }.getInt("baseRevision"))
            assertEquals(setOf("Revised", "Separate"), store.state(owner, book).array("annotations").objects().map { it.text("text") }.toSet())
        } finally { store.dao.discardOperations(owner); store.dao.discardRecords(owner) }
    }
    @Test fun bundledDictionariesWorkWithoutCredentialsOrNetwork() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val account = NativeCredentials.Account("https://offline.invalid", "fixture@example.com", "dictionary-${UUID.randomUUID()}", "unused")
        assertFalse(LibraryDictionary.lookup(store, account, "English", "hello").isNullOrBlank())
        assertFalse(LibraryDictionary.lookup(store, account, "Malayalam", "hello").isNullOrBlank())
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
    @Test fun roomQueuePartitionsAccountsAndCommitsStateWithMutation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java).build()
        try {
            val dao = db.library()
            val operation = progress()
            db.runInTransaction {
                dao.put(LibraryDatabase.Record().apply { owner = "account-a"; id = "state:book"; json = LibraryModel.apply(emptyReadingState(), operation).toString() })
                dao.queue(LibraryDatabase.Operation().apply { owner = "account-a"; id = operation.getString("id"); book = "book"; kind = "mutation"; json = operation.toString() })
            }
            assertEquals(1, dao.records("account-a").size); assertEquals(1, dao.operations("account-a").size)
            assertTrue(dao.records("account-b").isEmpty()); assertTrue(dao.operations("account-b").isEmpty())
            dao.acknowledge("account-b", operation.getString("id")); assertEquals(1, dao.operations("account-a").size)
        } finally { db.close() }
    }
    @Test fun libraryCredentialAudienceCannotAcceptJournalToken() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val credentials = NativeCredentials(context, "library-test")
        credentials.clear()
        try {
            val result = JSONObject().put("audience", "aj-journal").put("token", "secret").put("email", "test@example.com").put("accountId", "test").put("expiresAt", "2027-01-01T00:00:00.000Z")
            assertThrows(IllegalArgumentException::class.java) { credentials.save("https://library.example", result) }
            assertNull(credentials.account())
            result.put("audience", "aj-library-test")
            credentials.save("https://library.example", result)
            assertEquals("secret", credentials.account()!!.token)
            assertNotEquals(NativeCredentials.Account("https://journal.example", "test@example.com", "test", "secret").scope, credentials.account()!!.scope)
        } finally { credentials.clear() }
    }
}
