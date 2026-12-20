package com.aj.apps

import com.aj.apps.journal.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class JournalPhotoOrderTest {
    private fun entry() = JSONObject().put("createdAt", Instant.now().toString()).put("title", "Day").put("body", "Quiet").put("tags", JSONArray().put("Travel"))
        .put("media", JSONArray().put(JSONObject().put("id", "one").put("kind", "photo").put("sequence", 0)).put(JSONObject().put("id", "two").put("kind", "photo").put("sequence", 1)))
    private fun day(entry: JSONObject) = Instant.parse(entry.getString("createdAt")).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
    @Test fun unchangedEditorDoesNotCreateDraftEvenWithExpandedDefaultOrder() {
        val original = entry()
        val edited = JSONObject(original.toString()).put("photoOrder", JSONArray().put("one").put("two"))
        assertFalse(journalEditorChanged(original, edited, day(original), emptyList()))
        assertFalse(original.optBoolean("_draft"))
        assertTrue(journalEditorChanged(original, edited.put("body", "Changed"), day(original), emptyList()))
        assertTrue(journalEditorChanged(original, original, day(original), listOf("content://new")))
    }
    @Test fun reorderChangesCoverAndPreservesFallbackAndUploadSequence() {
        val original = entry()
        val edited = JSONObject(original.toString()).put("photoOrder", JSONArray().put("two"))
        assertEquals(listOf("two", "one"), journalOrderedPhotos(edited).map { it.getString("id") })
        assertTrue(journalEditorChanged(original, edited, day(original), emptyList()))
        assertEquals(0, original.getJSONArray("media").getJSONObject(0).getInt("sequence"))
        assertEquals(listOf("two", "one"), moveJournalPhoto(listOf("one", "two"), 1, -1))
    }
    @Test fun searchMetadataHasExactNormalizedTags() {
        val row = journalSearchRows(listOf(JournalDatabase.Record().apply { json = entry().toString() })).single()
        assertTrue("travel" in row.tags)
        assertFalse("trav" in row.tags)
        assertTrue(row.text.contains("quiet"))
    }
}
