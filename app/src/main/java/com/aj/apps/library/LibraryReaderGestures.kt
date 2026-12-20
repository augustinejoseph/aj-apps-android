package com.aj.apps.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
internal fun Modifier.libraryReaderGestures(enabled: Boolean, swipeEnabled: Boolean = true, canPrevious: Boolean = true, canNext: Boolean = true,
                                            onPrevious: () -> Unit, onNext: () -> Unit, onToggle: () -> Unit): Modifier {
    val hapticView = androidx.compose.ui.platform.LocalView.current
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val animation = remember { Animatable(0f) }
    var displacement by remember { mutableFloatStateOf(0f) }
    var outgoing by remember { mutableStateOf<ImageBitmap?>(null) }
    var captureJob by remember { mutableStateOf<Job?>(null) }
    var turning by remember { mutableStateOf(false) }
    val paper = androidx.compose.material3.MaterialTheme.colorScheme.surface
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val toggle by rememberUpdatedState(onToggle)
    val swipe by rememberUpdatedState(swipeEnabled)
    val allowPrevious by rememberUpdatedState(canPrevious)
    val allowNext by rememberUpdatedState(canNext)
    if (!enabled) return this
    return drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        if (turning) {
            drawLayer(layer)
            outgoing?.let { drawImage(it, topLeft = androidx.compose.ui.geometry.Offset(displacement, 0f)) }
        } else {
            drawRect(paper)
            translate(left = displacement) { drawLayer(layer) }
        }
        drawIntoCanvas { drawLibraryPageShadow(it.nativeCanvas, size.width, size.height, displacement) }
    }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (turning) return@awaitEachGesture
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
                if (horizontal && !multiple) {
                    change.consume()
                    if (outgoing == null && captureJob?.isActive != true) captureJob = scope.launch { outgoing = layer.toImageBitmap() }
                    displacement = if (delta.x < 0 && allowNext || delta.x > 0 && allowPrevious) delta.x.coerceIn(-size.width.toFloat(), size.width.toFloat()) else 0f
                }
                if (!change.pressed) {
                    if (!multiple && horizontal && abs(delta.x) > maxOf(48.dp.toPx(), size.width * .16f)) {
                        val forward = delta.x < 0
                        val allowed = if (forward) allowNext else allowPrevious
                        turning = true
                        scope.launch {
                            try {
                                captureJob?.join()
                                if (allowed) {
                                    if (outgoing == null) outgoing = layer.toImageBitmap()
                                    if (forward) next() else previous()
                                    com.aj.apps.shared.AppHaptics.perform(hapticView)
                                }
                                animation.snapTo(displacement)
                                animation.animateTo(if (!allowed) 0f else if (forward) -size.width.toFloat() else size.width.toFloat(), tween(220)) { displacement = value }
                            } finally { displacement = 0f; outgoing = null; turning = false }
                        }
                    } else if (!multiple && !moved && change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis &&
                        down.position.x in (size.width * .25f)..(size.width * .75f)) {
                        toggle()
                        com.aj.apps.shared.AppHaptics.perform(hapticView)
                    } else if (horizontal || multiple) {
                        turning = true
                        scope.launch {
                            try {
                                captureJob?.cancelAndJoin()
                                animation.snapTo(displacement)
                                animation.animateTo(0f, tween(180)) { displacement = value }
                            } finally { displacement = 0f; outgoing = null; turning = false }
                        }
                    }
                    break
                }
            }
        }
    }
}
