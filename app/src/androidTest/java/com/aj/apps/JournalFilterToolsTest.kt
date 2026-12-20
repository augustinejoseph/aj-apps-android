package com.aj.apps

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.aj.apps.journal.*
import com.aj.apps.shared.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class JournalFilterToolsTest {
    @get:Rule val rule = createComposeRule()
    @Test fun iconFilterOpensAndResetClearsTagSearchAndDate() {
        var state = Triple("", "day", "2026-12-20")
        rule.setContent {
            var tag by remember { mutableStateOf("") }
            var search by remember { mutableStateOf("day") }
            var date by remember { mutableStateOf("2026-12-20") }
            AJTheme(Appearance.Light) {
                JournalFilterTools(listOf("Travel", "Work"), tag, tag.isNotBlank() || search.isNotBlank() || date.isNotBlank(), "Synchronized",
                    onSelect = { tag = it; state = Triple(tag, search, date) },
                    onReset = { tag = ""; search = ""; date = ""; state = Triple(tag, search, date) }, onRetry = {})
            }
        }
        rule.onNodeWithText("Find tag").assertDoesNotExist()
        rule.onNodeWithContentDescription("Filter by tag").performClick()
        rule.onNodeWithText("Find tag").performTextInput("trvel")
        rule.onNodeWithText("Travel").performClick()
        rule.runOnIdle { assertEquals("Travel", state.first) }
        rule.onNodeWithContentDescription("Reset filters and search").performClick()
        rule.runOnIdle { assertEquals(Triple("", "", ""), state) }
        rule.onNodeWithContentDescription("Reset filters and search").assertIsNotEnabled()
    }
    @Test fun statusIndicatorSitsWithFilterAndOpensDetails() {
        rule.setContent { AJTheme(Appearance.Light) { JournalFilterTools(emptyList(), "", false, "Failed: Connection unavailable", {}, {}, {}) } }
        rule.onNodeWithContentDescription("Filter by tag").assertExists()
        rule.onNodeWithContentDescription("Failed: Connection unavailable").performClick()
        rule.onNodeWithText("Sync status").assertExists()
        rule.onNodeWithText("Failed: Connection unavailable").assertExists()
    }
}
