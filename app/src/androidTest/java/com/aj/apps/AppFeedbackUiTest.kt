package com.aj.apps

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.aj.apps.shared.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AppFeedbackUiTest {
    @get:Rule val rule = createComposeRule()
    @Test fun hapticsSettingPersistsAcrossTheAllAppsPopup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val previous = AppHaptics.enabled(context)
        AppHaptics.setEnabled(context, true)
        try {
            rule.setContent {
                var opened by remember { mutableStateOf(true) }
                AJTheme(Appearance.Light) {
                    Button(onClick = { opened = true }) { Text("Open apps") }
                    if (opened) AppsSheet(AppModule.Library, Appearance.Light, {}, {}, { opened = false })
                }
            }
            rule.onNodeWithContentDescription("Haptics").performScrollTo().assertIsOn().performClick()
            assertFalse(AppHaptics.enabled(context))
            androidx.test.espresso.Espresso.pressBack()
            rule.onNodeWithText("Open apps").performClick()
            rule.onNodeWithContentDescription("Haptics").performScrollTo().assertIsOff()
        } finally { AppHaptics.setEnabled(context, previous) }
    }
    @Test fun handledActionsUseHapticsAndDisabledFeedbackStaysSilent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val previous = AppHaptics.enabled(context)
        var pulses = 0
        val feedback = object : View(context) {
            override fun performHapticFeedback(feedbackConstant: Int): Boolean { pulses++; return true }
        }
        try {
            AppHaptics.setEnabled(context, true)
            rule.setContent { AJTheme(Appearance.Light) {
                Box(Modifier.fillMaxSize().appActionHaptics(feedback)) {
                    Button(onClick = {}) { Text("Action") }
                }
            } }
            android.os.SystemClock.sleep(80)
            rule.onNodeWithText("Action").performTouchInput { click() }
            rule.runOnIdle { assertEquals(1, pulses) }
            AppHaptics.setEnabled(context, false)
            rule.onNodeWithText("Action").performTouchInput { click() }
            rule.runOnIdle { assertEquals(1, pulses) }
        } finally { AppHaptics.setEnabled(context, previous) }
    }
}
