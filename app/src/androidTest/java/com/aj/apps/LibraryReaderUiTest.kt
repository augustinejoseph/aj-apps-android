package com.aj.apps

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.aj.apps.library.*
import com.aj.apps.shared.*
import org.json.JSONObject
import org.json.JSONArray
import java.util.UUID
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream

class LibraryReaderUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun compactReaderKeepsSearchDestinationsAndActionsReachable() {
        var settings = 0
        var bookmarks = 0
        var downloads = 0
        var next = 0
        var contents = 0
        rule.setContent {
            var tab by remember { mutableStateOf("Read") }
            var search by remember { mutableStateOf("") }
            AJTheme(Appearance.Light) {
                Column {
                    LibraryReaderToolbar("A long title that remains inside the compact reader toolbar", tab, search, { search = it }, {}, { tab = it },
                        { settings++ }, { contents++ }, {}, false, false, { downloads++ }, { bookmarks++ }, {}, {}, {})
                    LibraryReadingNavigation(0, 2, false, {}, { next++ }, { contents++ })
                }
            }
        }
        rule.onNodeWithContentDescription("Previous section").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Next section").performClick()
        rule.onNodeWithText("1 / 2").performClick()
        rule.onNodeWithContentDescription("Reading settings").performClick()
        rule.onNodeWithContentDescription("Book sections").performClick()
        rule.onNodeWithText("Highlights").performClick()
        rule.onNodeWithText("Highlights").assertExists()
        rule.onNodeWithContentDescription("Book sections").performClick()
        rule.onNodeWithText("Read").performClick()
        rule.onNodeWithContentDescription("Book actions").performClick()
        rule.onNodeWithText("Bookmark section").performClick()
        rule.onNodeWithContentDescription("Book actions").performClick()
        rule.onNodeWithText("Save offline").performClick()
        rule.onNodeWithContentDescription("Search in book").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("passage")
        rule.onNodeWithContentDescription("Book actions").assertDoesNotExist()
        rule.onNodeWithContentDescription("Close book search").performClick()
        rule.onNodeWithContentDescription("Book actions").assertExists()
        rule.runOnIdle {
            assertEquals(1, settings); assertEquals(1, bookmarks); assertEquals(1, downloads)
            assertEquals(1, next); assertEquals(1, contents)
        }
    }

    @Test fun typographyUpdatesSelectableNativeText() {
        val paragraph = JSONObject().put("text", "Typography preview")
        var expanded by mutableStateOf(false)
        val serif = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL)
        val sans = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        rule.setContent {
            AJTheme(Appearance.Light) {
                LibraryParagraph(paragraph, if (expanded) 28f else 19f, if (expanded) 1.8f else 1.4f,
                    emptyList(), false, if (expanded) sans else serif, if (expanded) 1.2f else 0.4f,
                    if (expanded) 0.05f else 0f) { _, _, _, _ -> }
            }
        }
        var initialHeight = 0
        androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Typography preview"))
            .check { view, _ -> initialHeight = view.height; assertEquals(serif, (view as android.widget.TextView).typeface) }
        rule.runOnIdle { expanded = true }
        rule.waitForIdle()
        androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Typography preview"))
            .check { view, _ ->
                val text = view as android.widget.TextView
                assertEquals(sans, text.typeface)
                assertEquals(0.05f, text.letterSpacing, 0.001f)
                assertEquals(1.8f, text.lineSpacingMultiplier, 0.001f)
                org.junit.Assert.assertTrue(text.height > initialHeight)
                org.junit.Assert.assertTrue(text.text is android.text.Spannable)
            }
    }

    @Test fun embeddedIllustrationRendersWithInitializedSampleSize() {
        val bitmap = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        bitmap.recycle()
        val paragraph = JSONObject().put("image", "data:image/png;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP))
        rule.setContent { AJTheme(Appearance.Light) { LibraryParagraph(paragraph, 19f, 1.5f, emptyList(), false) { _, _, _, _ -> } } }
        rule.waitUntil(5000) { rule.onAllNodesWithContentDescription("Book illustration").fetchSemanticsNodes().isNotEmpty() }
    }
    @Test fun savedReaderShowsTextWithAnchoredNavigationAndSettingsInSheet() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val account = NativeCredentials.Account("https://library.example", "reader@example.com", "reader-ui-${UUID.randomUUID()}", "unused")
        val id = UUID.randomUUID().toString()
        val preferences = InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("library-reader", android.content.Context.MODE_PRIVATE)
        val previousLanguage = preferences.getString("language", null)
        preferences.edit().putString("language", "Malayalam").commit()
        var progressSaves = 0
        var annotationActions = 0
        val chapters = JSONArray()
        listOf("First chapter", "First chapter", "Second chapter").forEachIndexed { index, chapter ->
            chapters.put(JSONObject().put("id", "s$index").put("chapter", chapter).put("paragraphs", JSONArray().put(JSONObject().put("id", "intro$index").put("text", "Context\n\n\n\n\n")).put(
                JSONObject().put("id", "p$index").put("text", "A saved passage for chapter ${index + 1}."))))
        }
        store.write(account.scope, "book:$id", JSONObject().put("id", id).put("title", "Saved test book").put("format", "epub").put("status", "ready").put("sourceVersion", "v1"))
        store.write(account.scope, "source:$id", JSONObject().put("version", "v1").put("sections", chapters))
        try {
            rule.setContent { AJTheme(Appearance.Light) {
                LibraryBookScreen(store, account, id, 0L, "", false, {}, { annotationActions++ }, {},
                    initialResume = JSONObject().put("book", id).put("version", "original").put("location", "s1").toString(), onProgress = { progressSaves++ })
            } }
            rule.waitUntil(5000) { rule.onAllNodesWithText("2 / 3").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("First chapter").assertDoesNotExist()
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("A saved passage for chapter 2."))
                .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()))
            rule.onNodeWithText("Line spacing").assertDoesNotExist()
            rule.onNodeWithContentDescription("Previous section").assertIsEnabled()
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("A saved passage for chapter 2."))
                .perform(androidx.test.espresso.action.ViewActions.swipeLeft())
            rule.onNodeWithText("Second chapter").assertExists()
            rule.onNodeWithContentDescription("Next section").assertIsNotEnabled()
            rule.onNodeWithTag("Reader content").performTouchInput { swipeRight() }
            rule.onNodeWithText("2 / 3").assertExists()
            val readingBounds = rule.onNodeWithTag("Reader content").getUnclippedBoundsInRoot()
            rule.onNodeWithContentDescription("Read fullscreen").performClick()
            assertEquals(readingBounds, rule.onNodeWithTag("Reader content").getUnclippedBoundsInRoot())
            rule.onNodeWithContentDescription("Book actions").assertDoesNotExist()
            rule.onNodeWithContentDescription("Next section").assertDoesNotExist()
            rule.onNodeWithTag("Reader content").performTouchInput { click(center) }
            assertEquals(readingBounds, rule.onNodeWithTag("Reader content").getUnclippedBoundsInRoot())
            rule.onNodeWithContentDescription("Book actions").assertExists()
            rule.onNodeWithTag("Reader content").performTouchInput { click(center) }
            rule.onNodeWithContentDescription("Book actions").assertDoesNotExist()
            androidx.test.espresso.Espresso.pressBack()
            rule.onNodeWithContentDescription("Book actions").assertExists()
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("A saved passage for chapter 2."))
                .perform(androidx.test.espresso.action.ViewActions.click())
            rule.onNodeWithContentDescription("Book actions").assertDoesNotExist()
            rule.onNodeWithTag("Reader content").performTouchInput { click(center) }
            rule.onNodeWithContentDescription("Book actions").assertExists()
            rule.onNodeWithTag("Reader content").performTouchInput { swipeUp() }
            rule.onNodeWithText("2 / 3").assertExists()
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("A saved passage for chapter 2."))
                .perform(androidx.test.espresso.action.ViewActions.longClick())
            rule.waitUntil(5000) { rule.onAllNodesWithText("Selected text").fetchSemanticsNodes().isNotEmpty() }
            rule.waitUntil(5000) { rule.onAllNodesWithText("Malayalam definitions: Olam · ODbL").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Highlight").assertExists()
            rule.onNodeWithText("Close").performScrollTo().performClick()
            rule.onNodeWithText("Selected text").assertDoesNotExist()
            org.junit.Assert.assertEquals(2, progressSaves)
            rule.waitUntil(5000) {
                runCatching {
                    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("A saved passage for chapter 2."))
                        .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()))
                }.isSuccess
            }
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("A saved passage for chapter 2."))
                .perform(object : androidx.test.espresso.ViewAction {
                    override fun getDescription() = "Select the complete paragraph"
                    override fun getConstraints() = androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(android.widget.TextView::class.java)
                    override fun perform(controller: androidx.test.espresso.UiController, view: android.view.View) {
                        val paragraph = view as android.widget.TextView
                        android.text.Selection.setSelection(paragraph.text as android.text.Spannable, 0, paragraph.text.length)
                        controller.loopMainThreadUntilIdle()
                    }
                })
            rule.waitUntil(5000) { rule.onAllNodesWithText("No dictionary meaning available for this selection. You can still highlight it.").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Highlight").performClick()
            org.junit.Assert.assertEquals(1, annotationActions)
            rule.onNodeWithContentDescription("Reading settings").performClick()
            rule.onNodeWithText("Line spacing").assertExists()
            rule.onNodeWithText("Reading font").assertExists()
            rule.onNodeWithText("Paragraph spacing").assertExists()
            rule.onNodeWithText("Letter spacing").assertExists()
            rule.onNodeWithText("Dictionary language").assertDoesNotExist()
            androidx.test.espresso.Espresso.pressBack()
            rule.onNodeWithText("Line spacing").assertDoesNotExist()
            rule.onNodeWithText("2 / 3").performClick()
            rule.onNodeWithText("Contents").assertExists()
            org.junit.Assert.assertEquals(1, rule.onAllNodes(hasText("First chapter") and hasClickAction()).fetchSemanticsNodes().size)
            rule.onNodeWithText("Current").assertIsDisplayed()
            rule.onNode(hasText("First chapter") and hasClickAction()).assertIsSelected()
        } finally {
            rule.runOnIdle { }
            preferences.edit().apply { if (previousLanguage == null) remove("language") else putString("language", previousLanguage) }.commit()
            store.dao.remove(account.scope, "book:$id")
            store.directory(account.scope).deleteRecursively()
        }
    }

    @Test fun serverResumeCacheIsPersistedAndPartitionedByAccount() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val owner = "resume-ui-${UUID.randomUUID()}"
        val book = JSONObject().put("id", UUID.randomUUID().toString()).put("state", JSONObject().put("progress", JSONObject().put("original",
            JSONObject().put("location", "p7").put("locationAt", "2026-12-19T10:00:00.000Z"))))
        try {
            val target = store.rememberServerResume(owner, listOf(book))!!
            assertEquals(target.toString(), store.read(owner, "resume"))
            org.junit.Assert.assertNull(store.read("$owner-other", "resume"))
            store.rememberServerResume(owner, emptyList())
            org.junit.Assert.assertNull(store.read(owner, "resume"))
        } finally { store.dao.remove(owner, "resume") }
    }

    @Test fun serverCardResumeRestoresItsVersionAndCardInsteadOfTheActiveVersion() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val account = NativeCredentials.Account("https://library.example", "reader@example.com", "cards-ui-${UUID.randomUUID()}", "unused")
        val id = UUID.randomUUID().toString()
        val cards = JSONArray()
        (1..6).forEach { cards.put(JSONObject().put("id", "card$it").put("title", "Saved card $it").put("idea", "Card text $it")) }
        store.write(account.scope, "book:$id", JSONObject().put("id", id).put("title", "Card test book").put("status", "ready").put("activeVersion", "other-version"))
        store.write(account.scope, "cards:$id:server-version", JSONArray().put(JSONObject().put("cards", cards)))
        try {
            rule.setContent { AJTheme(Appearance.Light) {
                LibraryBookScreen(store, account, id, 0L, "", false, {}, {}, {}, initialResume = JSONObject()
                    .put("book", id).put("version", "server-version").put("location", "card4").toString())
            } }
            rule.waitUntil(5000) { rule.onAllNodesWithText("Saved card 4").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Cards").assertExists()
            rule.onNodeWithText("Saved card 4").assertIsDisplayed()
        } finally {
            rule.runOnIdle { }
            store.dao.remove(account.scope, "book:$id")
            store.directory(account.scope).deleteRecursively()
        }
    }

}
