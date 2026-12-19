package com.aj.apps

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.aj.apps.library.LibraryActivity
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class LibraryDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<LibraryActivity>()

    @Test fun realLibraryHasNoSystemTitleBarAndAutomaticallyShowsCovers() {
        rule.waitUntil(10000) {
            rule.onAllNodesWithContentDescription("Books").fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithText("Sign in with Google").fetchSemanticsNodes().isNotEmpty()
        }
        rule.runOnIdle { assertNull(rule.activity.actionBar) }
        rule.onNodeWithText("AJ Apps Dev").assertDoesNotExist()
        assumeTrue("Requires an existing Library account", rule.onAllNodesWithContentDescription("Books").fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithContentDescription("Switch to grid view").performClick()
        rule.onNodeWithContentDescription("Switch to column view").assertExists()
        val cover = SemanticsMatcher("Rendered book cover") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("Cover of ") } == true
        }
        rule.waitUntil(15000) { rule.onAllNodes(cover, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Reading now").assertExists()
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.onNodeWithText("Sync queue").assertExists()
        rule.onNodeWithContentDescription("Books").performClick()
        rule.onNodeWithContentDescription("Switch to column view").performClick()
    }
    @Test fun realReaderUsesOneToolbarAndKeepsSettingsOutOfTheText() {
        rule.waitUntil(10000) {
            rule.onAllNodesWithContentDescription("Books").fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithText("Sign in with Google").fetchSemanticsNodes().isNotEmpty()
        }
        assumeTrue("Requires an existing Library account", rule.onAllNodesWithContentDescription("Books").fetchSemanticsNodes().isNotEmpty())
        val cover = SemanticsMatcher("Rendered book cover") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("Cover of ") } == true
        }
        rule.waitUntil(15000) { rule.onAllNodes(cover, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(15000) { com.aj.apps.library.LibraryStore.get(rule.activity).serverResume.value != null }
        rule.onNodeWithContentDescription("Reading now").performClick()
        rule.waitUntil(2000) { rule.onAllNodesWithContentDescription("Book actions").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("AJ Library").assertDoesNotExist()
        rule.onNodeWithText("Line spacing").assertDoesNotExist()
        rule.onNodeWithContentDescription("Reading settings").performClick()
        rule.onNodeWithText("Dictionary language").assertExists()
        androidx.test.espresso.Espresso.pressBack()
        rule.onNodeWithText("Dictionary language").assertDoesNotExist()
        rule.onNodeWithContentDescription("Book sections").performClick()
        rule.onNodeWithText("Details").assertExists()
        androidx.test.espresso.Espresso.pressBack()
        rule.onNodeWithContentDescription("Back to books").performClick()
        rule.onNodeWithContentDescription("Books").assertExists()
    }

    @Test fun appsSignOutIconRequiresConfirmationAndCancelKeepsAccount() {
        rule.waitUntil(10000) {
            rule.onAllNodesWithText("Library").fetchSemanticsNodes().isNotEmpty()
        }
        assumeTrue("Requires an existing Library account", rule.onAllNodesWithContentDescription("Books").fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithText("AJ Library").assertDoesNotExist()
        rule.onNodeWithText("Apps").performClick()
        rule.onNodeWithText("Your apps").assertExists()
        rule.onNodeWithContentDescription("Sign out of Library").performScrollTo().performClick()
        rule.onNodeWithText("Sign out of Library?").assertExists()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithContentDescription("Books").assertExists()
    }

}
