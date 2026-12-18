package com.aj.apps

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.aj.apps.journal.NativeCredentials
import com.aj.apps.shared.Appearance
import com.aj.apps.shared.AppearanceStore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.*

class AppUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private var originalAppearance = Appearance.System
    @Before fun rememberAppearance() { originalAppearance = runBlocking { AppearanceStore(InstrumentationRegistry.getInstrumentation().targetContext).appearance.first() } }
    @After fun restoreAppearance() { runBlocking { AppearanceStore(InstrumentationRegistry.getInstrumentation().targetContext).set(originalAppearance) } }

    @Test fun unavailableModulesAndAppearanceSurviveRecreationWithoutSampleContent() {
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Apps").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("DESIGN PREVIEW · SAMPLE CONTENT").assertDoesNotExist()
        rule.onNodeWithText("The quiet on the way home").assertDoesNotExist()
        rule.onNodeWithText("Open Journal").assertDoesNotExist()
        rule.onNodeWithText("Apps").performClick()
        rule.onNodeWithText("Dark").performClick()
        rule.onNodeWithText("Notes").performClick()
        rule.onNodeWithText("Notes is unavailable").assertExists()
        rule.onNodeWithText("Monthly expenses").assertDoesNotExist()
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Notes is unavailable").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Apps").performClick()
        rule.onNodeWithText("Light").performClick()
        rule.onNodeWithText("Health").performClick()
        rule.onNodeWithText("Health is unavailable").assertExists()
        rule.onNodeWithText("Apps").performClick()
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("Library is unavailable").assertExists()
        rule.onNodeWithText("Go to Journal").performClick()
        rule.onNodeWithText("AJ Journal").assertExists()
    }
    @Test fun signedOutJournalShowsGoogleSignInWithoutServerSetupOrSamples() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        Assume.assumeTrue("Keep an existing signed-in account untouched", NativeCredentials(context).account() == null)
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Sign in with Google").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Sign in with Google").assertIsEnabled()
        rule.onNodeWithText("HTTPS Journal server").assertDoesNotExist()
        rule.onNodeWithText("Authorization code").assertDoesNotExist()
        rule.onNodeWithText("Try device-only recording proof").assertDoesNotExist()
    }
}
