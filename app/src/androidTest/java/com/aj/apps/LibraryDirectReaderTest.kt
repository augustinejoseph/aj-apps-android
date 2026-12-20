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
    private fun awaitSettled(view: LibraryBookWebView) {
        rule.waitUntil(5000) { var settled = false; rule.runOnIdle { settled = !view.isPageTurning }; settled }
    }
    private fun readerPoint(fraction: Float) = androidx.test.espresso.action.CoordinatesProvider { view ->
        val location = IntArray(2); view.getLocationOnScreen(location)
        floatArrayOf(location[0] + view.width * fraction, location[1] + view.height / 2f)
    }
    private fun visibleRows(view: LibraryBookWebView): JSONObject {
        val metrics = js(view, """(function(){var rows=new Set(),w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);while(w.nextNode()){var n=w.currentNode;if(/^(SCRIPT|STYLE)${'$'}/.test(n.parentElement.tagName))continue;var words=n.textContent.matchAll(/\S+/g);for(var word of words){var r=document.createRange();r.setStart(n,word.index);r.setEnd(n,word.index+word[0].length);for(var b of r.getClientRects()){if(b.left>=0&&b.right<=innerWidth+1&&b.top>=0&&b.bottom<=innerHeight)rows.add(Math.round(b.top))}}}return JSON.stringify({rows:rows.size,width:innerWidth,height:innerHeight,scroll:scrollX,extent:document.documentElement.scrollWidth,bodyHeight:parseFloat(getComputedStyle(document.body).height)})})()""")
        return JSONObject(org.json.JSONTokener(metrics).nextValue() as String)
    }
    @Test fun paginatedTextFillsTheFirstAndFollowingScreens() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = LibraryStore.get(context)
        val account = NativeCredentials.Account("https://library.example", "fixture@example.com", "visible-${UUID.randomUUID()}", "unused")
        val id = store.stageImport(account.scope, "visible.epub") { fixtureEpub("hello reader visible words across every page. ".repeat(600)).inputStream() }
        val book = store.book(account.scope, id)!!
        try {
            rule.setContent { AJTheme(Appearance.Light) {
                LibraryDirectReader(store, account, id, book, store.original(account.scope, id), 0L, false, {}, {}, {})
            } }
            rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("Next section").fetchSemanticsNodes().isNotEmpty() }
            val view = web()
            rule.waitUntil(10000) { js(view, "!!document.getElementById('aj-reader-style')") == "true" }
            repeat(4) { page ->
                val info = visibleRows(view)
                if (page == 0) {
                    InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { image ->
                        java.io.File(context.cacheDir, "paging-regression.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; image.recycle()
                    }
                }
                assertTrue("Page $page must contain multiple visible text lines: $info", info.getInt("rows") >= 8)
                if (page < 3) {
                    val before = js(view, "scrollX")
                    rule.runOnIdle { view.turnPage(1) }
                    rule.waitUntil(5000) { js(view, "scrollX") != before }
                    awaitSettled(view)
                }
            }
            rule.waitUntil(5000) { js(view, "!!window.__ajReaderAnchor") == "true" }
            val anchor = js(view, "window.__ajReaderAnchor.startOffset")
            val geometry = "(function(){var b=window.__ajReaderAnchor.getBoundingClientRect();return JSON.stringify({width:innerWidth,height:innerHeight,x:scrollX,extent:document.documentElement.scrollWidth,left:b.left,top:b.top})})()"
            val beforeToggle = js(view, geometry)
            rule.runOnIdle {
                val location = IntArray(2); view.getLocationOnScreen(location)
                val cutout = view.rootWindowInsets?.displayCutout?.safeInsetTop ?: 0
                assertTrue("Reader text must start below the camera cutout", location[1] >= cutout)
            }
            repeat(4) { toggle ->
                androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(LibraryBookWebView::class.java)).perform(androidx.test.espresso.action.ViewActions.click())
                if (toggle % 2 == 0) rule.onNodeWithContentDescription("Book actions").assertDoesNotExist()
                else rule.onNodeWithContentDescription("Book actions").assertExists()
                rule.waitUntil(5000) { visibleRows(view).let { it.getInt("rows") >= 8 && kotlin.math.abs(it.getDouble("bodyHeight") - it.getDouble("height")) <= 1 } }
                rule.waitUntil(5000) { js(view, "(function(){var b=window.__ajReaderAnchor.getBoundingClientRect();return b.left>=-1 && b.left<innerWidth && b.top>=0 && b.top<innerHeight})()") == "true" }
                android.os.SystemClock.sleep(300) // Let system bar animations finish before checking the viewport.
                assertEquals("Controls must not resize, repaginate or move the text", beforeToggle, js(view, geometry))
                assertEquals(anchor, js(view, "window.__ajReaderAnchor.startOffset"))
            }
        } finally { rule.runOnIdle { }; store.dao.discardOperations(account.scope); store.dao.discardRecords(account.scope); store.directory(account.scope).deleteRecursively() }
    }
    @Test fun swipingPreviewsTheNextPageAndCancellationKeepsProgress() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = LibraryStore.get(context)
        val account = NativeCredentials.Account("https://library.example", "fixture@example.com", "flip-${UUID.randomUUID()}", "unused")
        val id = store.stageImport(account.scope, "flip.epub") { fixtureEpub("Page turn preview text. ".repeat(1600)).inputStream() }
        val book = store.book(account.scope, id)!!
        var saves = 0
        try {
            rule.setContent { AJTheme(Appearance.Light) {
                LibraryDirectReader(store, account, id, book, store.original(account.scope, id), 0L, false, {}, {}, { saves++ })
            } }
            rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("Next section").fetchSemanticsNodes().isNotEmpty() }
            val view = web()
            rule.waitUntil(10000) { js(view, "!!window.__ajReaderAnchor && document.documentElement.scrollWidth>innerWidth*3") == "true" }
            var started = 0L
            fun touch(action: Int, fraction: Float) {
                rule.runOnIdle {
                    if (action == android.view.MotionEvent.ACTION_DOWN) started = android.os.SystemClock.uptimeMillis()
                    val event = android.view.MotionEvent.obtain(started, android.os.SystemClock.uptimeMillis(), action, view.width * fraction, view.height / 2f, 0)
                    view.dispatchTouchEvent(event); event.recycle()
                }
            }
            touch(android.view.MotionEvent.ACTION_DOWN, .8f)
            touch(android.view.MotionEvent.ACTION_MOVE, .45f)
            assertEquals("true", js(view, "scrollX>0 && scrollX<innerWidth"))
            assertEquals("A preview must not save progress", 0, saves)
            android.os.SystemClock.sleep(100) // Chromium presents the scrolled page on the next rendering frame.
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { image ->
                java.io.File(context.cacheDir, "page-flip-preview.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; image.recycle()
            }
            touch(android.view.MotionEvent.ACTION_CANCEL, .45f)
            rule.waitUntil(5000) { js(view, "Math.abs(scrollX)<1") == "true" }
            awaitSettled(view)
            assertEquals(0, saves)
            touch(android.view.MotionEvent.ACTION_DOWN, .8f)
            touch(android.view.MotionEvent.ACTION_MOVE, .4f)
            touch(android.view.MotionEvent.ACTION_UP, .4f)
            touch(android.view.MotionEvent.ACTION_DOWN, .8f)
            touch(android.view.MotionEvent.ACTION_MOVE, .2f)
            touch(android.view.MotionEvent.ACTION_UP, .2f)
            rule.waitUntil(5000) { saves == 1 }
            awaitSettled(view)
            assertEquals("A touch during the settling animation must not turn another page", 1, saves)
            assertEquals("true", js(view, "Math.abs(scrollX-innerWidth)<1"))
        } finally { rule.runOnIdle { }; store.dao.discardOperations(account.scope); store.dao.discardRecords(account.scope); store.directory(account.scope).deleteRecursively() }
    }

    @Test fun longChaptersPageSidewaysUseAvailableWidthAndOpenSelectionTools() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val account = NativeCredentials.Account("https://library.example", "fixture@example.com", "pages-${UUID.randomUUID()}", "unused")
        val content = "</p><h5 id='small-heading' style='height:1px;line-height:1px;position:absolute;top:0;margin-bottom:-30px'><small>Small heading</small></h5><p id='after-heading'>Following paragraph</p><div style='margin:0 160px;width:80px;max-width:80px'><p>" + "hello reader sideways pages ".repeat(1200) + "</p></div><p>"
        val id = store.stageImport(account.scope, "long.epub") { fixtureEpub(content).inputStream() }
        val book = store.book(account.scope, id)!!
        var mutations = 0
        var lastMutation: JSONObject? = null
        try {
            rule.setContent { AJTheme(Appearance.Light) {
                LibraryDirectReader(store, account, id, book, store.original(account.scope, id), 0L, false, {}, {}, { mutations++; lastMutation = it })
            } }
            rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("Next section").fetchSemanticsNodes().isNotEmpty() }
            val view = web()
            rule.waitUntil(10000) { js(view, "!!document.getElementById('aj-reader-style') && document.documentElement.scrollWidth>innerWidth*3") == "true" }
            assertEquals("Viewport matches device width", view.width / view.resources.displayMetrics.density, js(view, "innerWidth").toFloat(), 2f)
            assertEquals("true", js(view, "document.documentElement.scrollHeight<=innerHeight+1 && document.querySelector('div').getBoundingClientRect().width>=innerWidth-25"))
            assertEquals("Small headings must occupy their own lines", "true", js(view, "(function(){var h=document.getElementById('small-heading'),p=document.getElementById('after-heading');return h.getBoundingClientRect().height>10 && p.getBoundingClientRect().top>=h.getBoundingClientRect().bottom && getComputedStyle(h).position==='static'})()"))
            rule.onNodeWithText("Extracted text & AI cards").assertDoesNotExist()
            rule.onNodeWithText("Saved passages").assertDoesNotExist()
            rule.onNodeWithContentDescription("Book sections").performClick()
            rule.onNodeWithText("Extracted text").assertExists()
            rule.onNodeWithText("AI cards").assertExists()
            rule.onNodeWithText("Saved passages").assertExists()
            androidx.test.espresso.Espresso.pressBack()
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(LibraryBookWebView::class.java)).perform(androidx.test.espresso.action.GeneralSwipeAction(androidx.test.espresso.action.Swipe.FAST,
                readerPoint(.75f), readerPoint(.25f), androidx.test.espresso.action.Press.FINGER))
            rule.waitUntil(5000) { js(view, "scrollX>0 && scrollY===0") == "true" }
            awaitSettled(view)
            rule.waitUntil(5000) { mutations > 0 }
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(LibraryBookWebView::class.java)).perform(androidx.test.espresso.action.GeneralSwipeAction(androidx.test.espresso.action.Swipe.FAST,
                readerPoint(.25f), readerPoint(.75f), androidx.test.espresso.action.Press.FINGER))
            try { rule.waitUntil(5000) { js(view, "Math.abs(scrollX)<1") == "true" } }
            catch (e: Throwable) { throw AssertionError("Back swipe: " + js(view, "JSON.stringify({x:scrollX,y:scrollY,width:innerWidth,extent:document.documentElement.scrollWidth})"), e) }
            awaitSettled(view)
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(LibraryBookWebView::class.java)).perform(androidx.test.espresso.action.ViewActions.click())
            rule.onNodeWithContentDescription("Book actions").assertDoesNotExist()
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(LibraryBookWebView::class.java)).perform(androidx.test.espresso.action.ViewActions.click())
            rule.onNodeWithContentDescription("Book actions").assertExists()
            rule.runOnIdle { view.restorePage(0.0) }
            val rect = JSONObject(js(view, "(function(){var n=document.querySelector('#aj-reader-content div p').firstChild,r=document.createRange();r.setStart(n,0);r.setEnd(n,5);var b=r.getBoundingClientRect();scrollTo(Math.floor((scrollX+b.left)/innerWidth)*innerWidth,0);b=r.getBoundingClientRect();return JSON.stringify({x:b.left+b.width/2,y:b.top+b.height/2})})()").let { org.json.JSONTokener(it).nextValue() as String })
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(LibraryBookWebView::class.java)).perform(
                androidx.test.espresso.action.GeneralClickAction(androidx.test.espresso.action.Tap.LONG, { target ->
                    val location = IntArray(2); target.getLocationOnScreen(location)
                    val scale = target.resources.displayMetrics.density
                    floatArrayOf(location[0] + rect.getDouble("x").toFloat() * scale, location[1] + rect.getDouble("y").toFloat() * scale)
                }, androidx.test.espresso.action.Press.FINGER))
            try { rule.waitUntil(10000) { rule.onAllNodesWithText("Highlight", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() } }
            catch (e: Throwable) { throw AssertionError("Selection: " + js(view, "JSON.stringify({text:getSelection().toString(),width:innerWidth,height:innerHeight,scale:devicePixelRatio,x:scrollX})") + " hit=" + rect, e) }
            rule.onNodeWithText("Close").assertExists()
            rule.onNodeWithText("Highlight").performClick()
            rule.waitUntil(5000) { lastMutation?.text("kind") == "highlight" }
        } finally { rule.runOnIdle { }; store.dao.discardOperations(account.scope); store.dao.discardRecords(account.scope); store.directory(account.scope).deleteRecursively() }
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
            rule.waitUntil(10000) { rule.onAllNodesWithText("1 / 2", substring = true).fetchSemanticsNodes().isNotEmpty() }
            val view = web()
            rule.waitUntil(10000) { js(view, "document.body && document.body.innerText.includes('Original chapter text')") == "true" }
            assertEquals("true", js(view, "typeof window.publisherScriptRan==='undefined'"))
            rule.waitUntil(10000) { js(view, "document.getElementById('local').naturalWidth>0") == "true" }
            assertEquals("true", js(view, "document.getElementById('remote').naturalWidth===0 && document.getElementById('private').naturalWidth===0"))
            rule.waitUntil(5000) { js(view, "!!document.getElementById('aj-reader-style')") == "true" }
            assertEquals(0, mutations) // Simply opening a book must not save progress or annotations.
            rule.onNodeWithText("1 / 2", substring = true).performClick()
            rule.onNodeWithText("2. Second chapter").performClick()
            rule.onNodeWithText("2 / 2", substring = true).assertExists()
            val nextView = web()
            rule.waitUntil(10000) {
                var loaded = false
                rule.runOnIdle { loaded = nextView.isAttachedToWindow && nextView.progress == 100 && nextView.url?.endsWith("two.xhtml") == true }
                loaded
            }
            assertEquals("true", js(nextView, "document.body && document.body.innerText.includes('Second chapter body')"))
            assertEquals(1, mutations)
            rule.onNodeWithText("2 / 2", substring = true).performClick()
            rule.onNodeWithText("2. Second chapter · Current").assertIsDisplayed().assertIsSelected()
            androidx.test.espresso.Espresso.pressBack()
            rule.onNodeWithContentDescription("Reading settings").performClick()
            rule.onNodeWithText("Reading font").assertExists()
            rule.onNodeWithText("Paragraph spacing").assertExists()
            rule.onNodeWithText("Dictionary language").assertDoesNotExist()
            androidx.test.espresso.Espresso.pressBack()
            rule.onNodeWithText("2 / 2", substring = true).performClick()
            rule.onNodeWithText("1. First chapter").performClick()
            rule.onNodeWithText("1 / 2", substring = true).assertExists()
            assertTrue(store.read(account.scope, "source:$id") == null)
        } finally { rule.runOnIdle { }; store.dao.discardOperations(account.scope); store.dao.discardRecords(account.scope); store.directory(account.scope).deleteRecursively() }
    }
    @Test fun openingAlwaysUsesOriginalAndKeepsExtractedPosition() {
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
            rule.onNodeWithText("Read original file").assertDoesNotExist()
            rule.waitUntil(10000) { rule.onAllNodesWithText("1 / 2", substring = true).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(0, writes)
            assertEquals("p1", store.state(account.scope, id).getJSONObject("progress").getJSONObject("original").text("location"))
            assertNull(store.state(account.scope, id).getJSONObject("progress").optJSONObject("file"))
        } finally { rule.runOnIdle { }; store.dao.discardOperations(account.scope); store.dao.discardRecords(account.scope); store.directory(account.scope).deleteRecursively() }
    }

    @Test fun routeHonorsOriginalFileResumeWithoutExtractedContent() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val account = NativeCredentials.Account("https://library.example", "fixture@example.com", "resume-${UUID.randomUUID()}", "unused")
        val id = store.stageImport(account.scope, "book.epub") { fixtureEpub().inputStream() }
        try {
            rule.setContent { AJTheme(Appearance.Light) {
                LibraryBookRoute(store, account, id, 0L, "", false, {}, {}, {},
                    JSONObject().put("version", "file").put("location", "epub:1:0.0").toString(), {})
            } }
            rule.waitUntil(10000) { rule.onAllNodesWithText("2 / 2", substring = true).fetchSemanticsNodes().isNotEmpty() }
            val view = web()
            rule.waitUntil(10000) { js(view, "document.body && document.body.innerText.includes('Second chapter body')") == "true" }
            assertNull(store.read(account.scope, "source:$id"))
        } finally { rule.runOnIdle { }; store.dao.discardOperations(account.scope); store.dao.discardRecords(account.scope); store.directory(account.scope).deleteRecursively() }
    }

    @Test fun contentsOpensAtTheSelectedPageInALongBook() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val account = NativeCredentials.Account("https://library.example", "fixture@example.com", "toc-${UUID.randomUUID()}", "unused")
        val id = store.stageImport(account.scope, "long.pdf") { fixturePdf(40).inputStream() }
        val book = store.book(account.scope, id)!!
        val file = store.original(account.scope, id)
        try {
            rule.setContent { AJTheme(Appearance.Light) {
                LibraryDirectReader(store, account, id, book, file, 0L, false, {}, {}, {}, initialLocation = "pdf:24:0.0")
            } }
            rule.waitUntil(10000) { rule.onAllNodesWithText("25 / 40").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("25 / 40").performClick()
            rule.onNodeWithText("25. Page 25 · Current").assertIsDisplayed().assertIsSelected()
            rule.onNodeWithText("1. Page 1").assertDoesNotExist()
            androidx.test.espresso.Espresso.pressBack()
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
            rule.onNodeWithContentDescription("Original PDF page 1").performTouchInput { swipeLeft(startX = width * .75f, endX = width * .25f) }
            rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("Original PDF page 2").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription("Original PDF page 2").performTouchInput { swipeRight(startX = width * .25f, endX = width * .75f) }
            rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("Original PDF page 1").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription("Original PDF page 1").performTouchInput { click() }
            rule.onNodeWithContentDescription("Book actions").assertDoesNotExist()
            rule.onNodeWithContentDescription("Original PDF page 1").performTouchInput { click() }
            rule.onNodeWithContentDescription("Book actions").assertExists()
            rule.onNodeWithContentDescription("Next section").performClick()
            rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("Original PDF page 2").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("file", saved!!.text("version")); assertEquals("pdf:1:0.0", saved!!.text("location"))
            assertEquals(1.0, saved!!.getDouble("furthest"), 0.0)
            store.saveMutation(account.scope, id, saved!!)
            assertEquals("pdf:1:0.0", store.state(account.scope, id).getJSONObject("progress").getJSONObject("file").text("location"))
            rule.onNodeWithContentDescription("Next section").assertIsNotEnabled()
            assertNull(store.read(account.scope, "source:$id"))
        } finally { rule.runOnIdle { }; store.dao.discardOperations(account.scope); store.dao.discardRecords(account.scope); store.directory(account.scope).deleteRecursively() }
    }
}
