package com.aj.apps

import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.aj.apps.shared.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule val rule = createComposeRule()

    @Test fun floatingDestinationsAndHeaderActionsAreReachable() {
        var selected = ""
        var syncs = 0
        var apps = 0
        var searches = 0
        rule.setContent {
            AJTheme(Appearance.Light) {
                androidx.compose.foundation.layout.Column {
                    AppHeader("Journal", { apps++ }, true, false, { syncs++ }, onSearch = { searches++ })
                    FloatingNavigation(listOf("Journal", "Photos", "More").map { AppDestination(it, Icons.Outlined.MoreHoriz) }, "Photos", { selected = it })
                }
            }
        }
        rule.onNodeWithContentDescription("Search").performClick()
        rule.onNodeWithText("Photos").assertDoesNotExist()
        rule.onNodeWithContentDescription("Queue").assertDoesNotExist()
        rule.onNodeWithContentDescription("Sync").performClick()
        rule.onNodeWithText("Apps").performClick()
        rule.onNodeWithContentDescription("Photos").assertIsSelected()
        listOf("Journal", "Photos", "More").forEach {
            rule.onNodeWithContentDescription(it).performClick()
            rule.runOnIdle { assertEquals(it, selected) }
        }
        rule.runOnIdle { assertEquals(1, syncs); assertEquals(1, apps); assertEquals(1, searches) }
    }
    @Test fun searchExpandsInHeaderAndCloseRestoresToolbar() {
        rule.setContent {
            var expanded by remember { mutableStateOf(false) }
            var query by remember { mutableStateOf("") }
            AJTheme(Appearance.Light) {
                AppHeader("Journal", {}, true, false, {}, onSearch = { expanded = true },
                    searchExpanded = expanded, searchQuery = query, onQueryChange = { query = it },
                    onCloseSearch = { expanded = false; query = "" })
            }
        }
        rule.onNodeWithContentDescription("Search").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("memories")
        rule.onNodeWithContentDescription("Sync").assertDoesNotExist()
        rule.onNodeWithText("Apps").assertDoesNotExist()
        rule.onNodeWithContentDescription("Close search").performClick()
        rule.onNodeWithContentDescription("Sync").assertExists()
        rule.onNodeWithText("AJ Journal").assertExists()
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test fun dateSelectionUsesCalendarWithoutManualInput() {
        var chosen = ""
        rule.setContent { AJTheme(Appearance.Light) { DateDropdown("2026-12-18", { chosen = it }) } }
        rule.onNodeWithContentDescription("Choose date").performClick()
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
        rule.onNode(SemanticsMatcher("Day 20 in the displayed month") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any {
                Regex("""\b20\b""").containsMatchIn(it.text) && it.text.contains("2026")
            } == true
        }).performClick()
        rule.onNodeWithText("Done").performClick()
        rule.runOnIdle { assertEquals("2026-12-20", chosen) }
    }

}
