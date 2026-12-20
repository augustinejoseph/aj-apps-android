package com.aj.apps.journal

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntSize

@Composable
internal fun JournalPhotoZoom(onTap: () -> Unit, onZoomed: (Boolean) -> Unit, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val tap by rememberUpdatedState(onTap)
    val zoomed by rememberUpdatedState(onZoomed)
    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { size = it }.testTag("Photo viewer image")
        .semantics { stateDescription = "${scale}x zoom"; onClick("Toggle photo details") { tap(); true } }
        .pointerInput(Unit) {
            var lastTap = 0L
            var lastPosition = Offset.Zero
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var transformed = false
                var moved = 0f
                var end = down.uptimeMillis
                do {
                    val event = awaitPointerEvent()
                    end = event.changes.maxOf { it.uptimeMillis }
                    moved = maxOf(moved, event.changes.firstOrNull { it.id == down.id }?.let { (it.position - down.position).getDistance() } ?: 0f)
                    val multiple = event.changes.count { it.pressed } > 1
                    if (multiple || scale > 1f) {
                        scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                        val pan = event.calculatePan()
                        val limitX = size.width * (scale - 1) / 2
                        val limitY = size.height * (scale - 1) / 2
                        offset = if (scale == 1f) Offset.Zero else Offset((offset.x + pan.x).coerceIn(-limitX, limitX), (offset.y + pan.y).coerceIn(-limitY, limitY))
                        transformed = transformed || multiple || moved > viewConfiguration.touchSlop
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                        zoomed(scale > 1f)
                    }
                } while (event.changes.any { it.pressed })
                if (!transformed && moved <= viewConfiguration.touchSlop) {
                    if (lastTap > 0 && end - lastTap <= viewConfiguration.doubleTapTimeoutMillis && (down.position - lastPosition).getDistance() < viewConfiguration.touchSlop * 2) {
                        scale = if (scale > 1f) 1f else 2.5f; offset = Offset.Zero; zoomed(scale > 1f); lastTap = 0
                    } else { tap(); lastTap = end; lastPosition = down.position }
                }
            }
        }) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }) { content() }
    }
}
