package com.aj.apps

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.aj.apps.journal.*
import com.aj.apps.shared.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class JournalPresentationTest {
    @get:Rule val rule = createComposeRule()

    @Test fun galleryIncludesEveryPhotoAndExcludesDeletedEntriesAndAudio() {
        fun record(id: String, deleted: Boolean, vararg kinds: String) = JournalDatabase.Record().apply {
            this.id = id
            json = JSONObject().put("id", id).put("deleted", deleted).put("media", JSONArray().apply {
                kinds.forEachIndexed { index, kind -> put(JSONObject().put("id", "$id-$index").put("kind", kind)) }
            }).toString()
        }
        val photos = journalPhotos(listOf(record("a", false, "photo", "audio", "photo"), record("b", true, "photo"), record("c", false, "photo")))
        assertEquals(listOf("a-0", "a-2", "c-0"), photos.map { it.id })
    }

    @Test fun photoComposerPreservesTextWhileAddingAndRemovingPreviews() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "journal-camera").apply { mkdirs() }
        val file = File.createTempFile("composer-test-", ".jpg", directory)
        try {
            val bitmap = android.graphics.Bitmap.createBitmap(12, 12, android.graphics.Bitmap.Config.ARGB_8888)
            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }
            bitmap.recycle()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.journal.files", file).toString()
            var saved = false
            rule.setContent {
                var uris by remember { mutableStateOf(listOf<String>()) }
                var body by remember { mutableStateOf("A day to remember") }
                AJTheme(Appearance.Light) {
                    JournalEditor(true, "", body, emptyList(), "2026-12-18", uris,
                        existingPhotos = {}, busy = false, canSave = uris.isNotEmpty(),
                        onTitle = {}, onBody = { body = it }, onTags = {}, onDate = {},
                        onRemove = { index -> uris = uris.filterIndexed { i, _ -> i != index } }, onAdd = { uris = uris + uri }, onCamera = {},
                        onSave = { saved = true }, onDraft = {})
                }
            }
            rule.onNodeWithText("Save").assertIsNotEnabled()
            rule.onNodeWithContentDescription("Add photos").performClick()
            rule.onNodeWithContentDescription("Remove selected photo 1").assertExists().performClick()
            rule.onNodeWithText("Save").assertIsNotEnabled()
            rule.onNodeWithText("A day to remember").assertExists()
            rule.onNodeWithContentDescription("Add photos").performClick()
            rule.onNodeWithContentDescription("Selected photo").assertExists()
            rule.onNodeWithText("Save").performClick()
            rule.runOnIdle { assertTrue(saved) }
        } finally { file.delete() }
    }
}
