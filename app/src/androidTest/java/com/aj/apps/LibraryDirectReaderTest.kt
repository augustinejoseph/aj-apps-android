package com.aj.apps

import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.aj.apps.library.*
import com.aj.apps.shared.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class LibraryDirectReaderTest {
    @get:Rule val rule = createComposeRule()
    private fun web(): LibraryBookWebView {
        var result: LibraryBookWebView? = null
        androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(LibraryBookWebView::class.java))
            .check { view, _ -> result = view as LibraryBookWebView }
        return checkNotNull(result)
    }
    private fun js(view: LibraryBookWebView, script: String): String {
        val result = LinkedBlockingQueue<String>()
        rule.runOnIdle { view.evaluateJavascript(script) { result.offer(it) } }
        return result.poll(5, TimeUnit.SECONDS) ?: error("WebView did not answer")
    }
    @Test fun epubRendersOriginalWithLocalImagesAndBlocksPublisherScriptsAndExternalResources() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = LibraryStore.get(context)
        val account = NativeCredentials.Account("https://library.example", "fixture@example.com", "direct-${UUID.randomUUID()}", "unused")
        val id = store.stageImport(account.scope, "book.epub") { fixtureEpub().inputStream() }
        val book = store.book(account.scope, id)!!
        var mutations = 0
        try {
            rule.setContent { AJTheme(Appearance.Light) {
                LibraryDirectReader(store, account, id, book, store.original(account.scope, id), 0L, false, {}, {}, { mutations++ })
            } }
            rule.waitUntil(10000) { rule.onAllNodesWithText("1 / 2").fetchSemanticsNodes().isNotEmpty() }
            val view = web()
            rule.waitUntil(10000) { js(view, "document.body && document.body.innerText.includes('Original chapter text')") == "true" }
            assertEquals("true", js(view, "typeof window.publisherScriptRan==='undefined'"))
            rule.waitUntil(10000) { js(view, "document.getElementById('local').naturalWidth>0") == "true" }
            assertEquals("true", js(view, "document.getElementById('remote').naturalWidth===0 && document.getElementById('private').naturalWidth===0"))
            rule.waitUntil(5000) { js(view, "!!document.getElementById('aj-reader-style')") == "true" }
            assertEquals(0, mutations) // Simply opening a book must not save progress or annotations.
            rule.onNodeWithContentDescription("Next section").performClick()
            rule.onNodeWithText("2 / 2").assertExists()
            val nextView = web()
            rule.waitUntil(10000) {
                var loaded = false
                rule.runOnIdle { loaded = nextView.isAttachedToWindow && nextView.progress == 100 && nextView.url?.endsWith("two.xhtml") == true }
                loaded
            }
            assertEquals("true", js(nextView, "document.body && document.body.innerText.includes('Second chapter body')"))
            assertEquals(1, mutations)
            rule.onNodeWithContentDescription("Reading settings").performClick()
            rule.onNodeWithText("Reading font").assertExists()
            rule.onNodeWithText("Paragraph spacing").assertExists()
            rule.onNodeWithText("Dictionary language").assertDoesNotExist()
            androidx.test.espresso.Espresso.pressBack()
            rule.onNodeWithText("2 / 2").performClick()
            rule.onNodeWithText("1. First chapter").performClick()
            rule.onNodeWithText("1 / 2").assertExists()
            assertTrue(store.read(account.scope, "source:$id") == null)
        } finally { rule.runOnIdle { }; store.dao.discardOperations(account.scope); store.dao.discardRecords(account.scope); store.directory(account.scope).deleteRecursively() }
    }
    @Test fun switchingFromLegacyProgressToOriginalKeepsExtractedPosition() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val account = NativeCredentials.Account("https://library.example", "fixture@example.com", "route-${UUID.randomUUID()}", "unused")
        val localId = store.stageImport(account.scope, "book.epub") { fixtureEpub().inputStream() }
        val id = UUID.randomUUID().toString()
        val book = JSONObject().put("id", id).put("title", "Route fixture").put("format", "epub").put("status", "ready").put("sourceVersion", "fixture-source")
        store.completeImport(account.scope, localId, book)
        store.write(account.scope, "source:$id", JSONObject().put("version", "fixture-source").put("sections", org.json.JSONArray().put(
            JSONObject().put("id", "s1").put("chapter", "Legacy chapter").put("paragraphs", org.json.JSONArray().put(JSONObject().put("id", "p1").put("text", "Legacy text"))))))
        store.saveMutation(account.scope, id, LibraryModel.progress(emptyReadingState(), "original", "p1", .5))
        var writes = 0
        try {
            rule.setContent { AJTheme(Appearance.Light) {
                LibraryBookRoute(store, account, id, 0L, "", false, {}, {}, {},
                    JSONObject().put("version", "original").put("location", "p1").toString(), { writes++ })
            } }
            rule.waitUntil(10000) { rule.onAllNodesWithText("1 / 1").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Read original file").performClick()
            rule.waitUntil(10000) { rule.onAllNodesWithText("1 / 2").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(0, writes)
            assertEquals("p1", store.state(account.scope, id).getJSONObject("progress").getJSONObject("original").text("location"))
            assertNull(store.state(account.scope, id).getJSONObject("progress").optJSONObject("file"))
        } finally { rule.runOnIdle { }; store.dao.discardOperations(account.scope); store.dao.discardRecords(account.scope); store.directory(account.scope).deleteRecursively() }
    }

    @Test fun pdfOpensAndNavigatesWithoutExtractedSections() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = LibraryStore.get(context)
        val account = NativeCredentials.Account("https://library.example", "fixture@example.com", "pdf-${UUID.randomUUID()}", "unused")
        val id = store.stageImport(account.scope, "book.pdf") { fixturePdf().inputStream() }
        val book = store.book(account.scope, id)!!
        var saved: JSONObject? = null
        try {
            rule.setContent { AJTheme(Appearance.Light) {
                LibraryDirectReader(store, account, id, book, store.original(account.scope, id), 0L, false, {}, {}, { saved = it })
            } }
            rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("Original PDF page 1").fetchSemanticsNodes().isNotEmpty() }
            assertNull(saved)
            rule.onNodeWithContentDescription("Next section").performClick()
            rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("Original PDF page 2").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("file", saved!!.text("version")); assertEquals("pdf:1:0.0", saved!!.text("location"))
            rule.onNodeWithContentDescription("Next section").assertIsNotEnabled()
            assertNull(store.read(account.scope, "source:$id"))
        } finally { rule.runOnIdle { }; store.dao.discardOperations(account.scope); store.dao.discardRecords(account.scope); store.directory(account.scope).deleteRecursively() }
    }
}
