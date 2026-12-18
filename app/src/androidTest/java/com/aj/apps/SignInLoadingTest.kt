package com.aj.apps

import com.aj.apps.journal.GoogleSignIn

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.aj.apps.shared.*
import org.junit.Rule
import org.junit.Test

class SignInLoadingTest {
    @get:Rule val rule = createComposeRule()
    @Test fun pendingSignInShowsProgressAndPreventsDuplicateRequests() {
        rule.setContent { AJTheme(Appearance.Light) { GoogleSignIn(true, {}, {}) } }
        rule.onNodeWithText("Signing in…").assertIsNotEnabled()
        rule.onNode(hasProgressBarRangeInfo(androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate)).assertExists()
        rule.onNodeWithText("Having trouble signing in?").assertIsNotEnabled()
    }
}
