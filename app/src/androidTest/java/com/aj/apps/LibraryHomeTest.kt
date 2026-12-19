package com.aj.apps

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.aj.apps.library.*
import com.aj.apps.shared.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class LibraryHomeTest {
    @get:Rule val rule = createComposeRule()

    @Test fun cachedCoverDecodesAndDownsamplesWithoutDivisionByZero() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "cover-test-${UUID.randomUUID()}.png")
        val original = Bitmap.createBitmap(1600, 2400, Bitmap.Config.ARGB_8888)
        try {
            file.outputStream().use { original.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val decoded = decodeLibraryCover(file)
            assertNotNull(decoded)
            assertTrue(decoded!!.width <= 400 && decoded.height <= 600)
            decoded.recycle()
            file.writeText("invalid image")
            assertNull(decodeLibraryCover(file))
        } finally { original.recycle(); file.delete() }
    }

    @Test fun filtersShareRowViewSwitchWorksAndReadingNowFiltersBooks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = LibraryStore.get(context)
        val account = NativeCredentials.Account("https://library.example", "reader@example.com", "ui-test-${UUID.randomUUID()}", "unused")
        val folder = store.directory(account.scope)
        val titles = listOf("A very long book title that should wrap and stay inside its card", "Short title")
        val books = titles.mapIndexed { index, title ->
            val id = UUID.randomUUID().toString()
            val image = Bitmap.createBitmap(80, 120, Bitmap.Config.ARGB_8888)
            File(folder, "$id.cover").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            image.recycle()
            JSONObject().put("id", id).put("title", title).put("author", "Author").put("status", "ready").put("format", "epub")
                .put("categories", JSONArray().put("Fiction"))
                .put("state", JSONObject().put("progress", JSONObject().put("original", JSONObject().put("furthest", if (index == 0) .4 else 0.0).put("finished", false))))
        }
        try {
            rule.setContent {
                var tab by remember { mutableStateOf("Books") }
                AJTheme(Appearance.Light) {
                    LibraryHome(books, "Library is up to date", false, emptyList(), "", tab, { tab = it }, {}, {}, {}, false, store, account, 0L, {})
                }
            }
            val category = rule.onNodeWithText("All categories").fetchSemanticsNode().boundsInRoot
            val reading = rule.onNodeWithText("All books").fetchSemanticsNode().boundsInRoot
            assertEquals(category.center.y, reading.center.y, 1f)
            rule.onNodeWithText("Library is up to date").assertDoesNotExist()
            rule.onNodeWithText("EPUB · ready").assertDoesNotExist()
            rule.waitUntil(5000) { rule.onAllNodesWithContentDescription("Cover of ${titles[0]}").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription("Switch to grid view").performClick()
            rule.onNodeWithContentDescription("Switch to column view").assertExists()
            val first = rule.onNode(hasClickAction() and hasText(titles[0])).fetchSemanticsNode().boundsInRoot
            val second = rule.onNode(hasClickAction() and hasText(titles[1])).fetchSemanticsNode().boundsInRoot
            assertEquals(first.height, second.height, 1f)
            rule.onNodeWithContentDescription("Reading now").performClick()
            rule.onNodeWithText(titles[0]).assertExists()
            rule.onNodeWithText(titles[1]).assertDoesNotExist()
            rule.onNodeWithContentDescription("Settings").performClick()
            rule.onNodeWithText("Dictionary language").performScrollTo().assertIsDisplayed()
            rule.onNodeWithText("Sync queue").performScrollTo().performClick()
            rule.onNodeWithText("Nothing waiting to sync").assertExists()
            rule.onNodeWithContentDescription("Books").performClick()
            rule.onNodeWithContentDescription("Switch to column view").performClick()
            rule.onNodeWithText(titles[1]).assertExists()
        } finally { rule.runOnIdle { }; folder.deleteRecursively() }
    }
}
