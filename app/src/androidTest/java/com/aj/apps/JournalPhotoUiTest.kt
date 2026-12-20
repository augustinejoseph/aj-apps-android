package com.aj.apps

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.aj.apps.journal.*
import com.aj.apps.shared.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class JournalPhotoUiTest {
    @get:Rule val rule = createComposeRule()
    @Test fun fullScreenImagePinchesAndDoubleTapResetsZoom() {
        var zoomed = false
        rule.setContent { AJTheme(Appearance.Light) { JournalPhotoZoom({}, { zoomed = it }) { Box(Modifier.fillMaxSize()) } } }
        rule.onNodeWithTag("Photo viewer image").performTouchInput {
            pinch(Offset(center.x - 40, center.y), Offset(center.x + 40, center.y), Offset(center.x - 140, center.y), Offset(center.x + 140, center.y))
        }
        rule.runOnIdle { assertTrue(zoomed) }
        rule.onNodeWithTag("Photo viewer image").performTouchInput { doubleClick(center) }
        rule.runOnIdle { assertFalse(zoomed) }
        rule.onNodeWithTag("Photo viewer image").assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "1.0x zoom"))
    }
    @Test fun photoEditorMovesSecondPhotoToCover() {
        var order = listOf("one", "two")
        rule.setContent {
            var items by remember { mutableStateOf(order) }
            AJTheme(Appearance.Light) {
                JournalEditor(true, "Day", "Quiet", emptyList(), "2026-12-20", emptyList(), existingPhotos = {}, busy = false, canSave = true,
                    onTitle = {}, onBody = {}, onTags = {}, onDate = {}, onRemove = {}, onAdd = {}, onCamera = {}, onSave = {}, onDraft = {},
                    photoItems = items, photoPreview = { Box(Modifier.fillMaxSize()) }, onMovePhoto = { index, delta -> items = moveJournalPhoto(items, index, delta); order = items })
            }
        }
        rule.onNodeWithContentDescription("Move photo 2 earlier").performClick()
        rule.runOnIdle { assertEquals(listOf("two", "one"), order) }
        rule.onNodeWithText("Hold and drag to reorder · first photo is the cover").assertExists()
    }
    @Test fun longPressDragMovesPhotoToCover() {
        var order = listOf("one", "two", "three")
        rule.setContent {
            var items by remember { mutableStateOf(order) }
            AJTheme(Appearance.Light) {
                JournalPhotoStrip(items, emptyList(), true, { Box(Modifier.fillMaxSize()) },
                    { index, delta -> items = moveJournalPhoto(items, index, delta); order = items }, {})
            }
        }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("Reorder photo two").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(700)
        rule.onNodeWithTag("Photo reorder strip").assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Moving photo 2"))
        rule.onNodeWithTag("Reorder photo two").performTouchInput { moveBy(Offset(-width.toFloat() - 36f, 0f)); up() }
        rule.mainClock.advanceTimeBy(32)
        rule.mainClock.autoAdvance = true
        rule.runOnIdle { assertEquals(listOf("two", "one", "three"), order) }
    }

}
