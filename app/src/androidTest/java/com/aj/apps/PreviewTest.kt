package com.aj.apps

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class PreviewTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @Test fun appearanceAndModuleSwitchRetainDraftAndDestination() {
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Apps").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Dark").performClick()
        rule.onNodeWithText("Photos").performClick()
        rule.onNodeWithContentDescription("New entry").performClick()
        rule.onNodeWithText("Journal preview draft").performTextInput("Keep this sample")
        rule.onNodeWithText("Keep preview draft").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Apps").performClick()
        rule.onNodeWithText("Notes", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Light").performClick()
        rule.onNodeWithText("Apps").performClick()
        rule.onNodeWithText("Journal", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Photos preview").assertExists()
        rule.onNodeWithContentDescription("New entry").performClick()
        rule.onNodeWithText("Keep this sample").assertExists()
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Keep this sample").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Keep this sample").assertExists()
    }
}
