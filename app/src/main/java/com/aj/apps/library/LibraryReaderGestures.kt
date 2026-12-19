package com.aj.apps.library

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
internal fun Modifier.libraryReaderGestures(enabled: Boolean, swipeEnabled: Boolean = true,
                                            onPrevious: () -> Unit, onNext: () -> Unit, onToggle: () -> Unit): Modifier {
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val toggle by rememberUpdatedState(onToggle)
    val swipe by rememberUpdatedState(swipeEnabled)
    if (!enabled) return this
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var moved = false
            var horizontal = false
            var vertical = false
            var multiple = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size > 1) multiple = true
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                val delta = change.position - down.position
                if (delta.getDistance() > viewConfiguration.touchSlop) moved = true
                if (moved && !horizontal && !vertical) {
                    horizontal = swipe && abs(delta.x) > abs(delta.y) * 1.5f
                    vertical = !horizontal
                }
                if (horizontal && !multiple) change.consume()
                if (!change.pressed) {
                    if (!multiple && horizontal && abs(delta.x) > maxOf(48.dp.toPx(), size.width * .16f)) {
                        if (delta.x < 0) next() else previous()
                    } else if (!multiple && !moved && change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis &&
                        down.position.x in (size.width * .25f)..(size.width * .75f)) {
                        toggle()
                    }
                    break
                }
            }
        }
    }
}
