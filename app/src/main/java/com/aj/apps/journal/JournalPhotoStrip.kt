package com.aj.apps.journal

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

@Composable
internal fun JournalPhotoStrip(items: List<String>, uris: List<String>, enabled: Boolean,
    preview: @Composable (String) -> Unit, onMove: (Int, Int) -> Unit, onRemove: (Int) -> Unit) {
    val list = rememberLazyListState()
    val currentItems by rememberUpdatedState(items)
    val move by rememberUpdatedState(onMove)
    var dragged by remember { mutableStateOf<String?>(null) }
    var startX by remember { mutableFloatStateOf(0f) }
    var distance by remember { mutableFloatStateOf(0f) }
    var draggedWidth by remember { mutableIntStateOf(0) }
    var lastTarget by remember { mutableIntStateOf(-1) }
    val edge = with(LocalDensity.current) { 48.dp.toPx() }
    fun moveAtCenter() {
        val id = dragged ?: return
        val from = currentItems.indexOf(id)
        val center = startX + distance + draggedWidth / 2
        val targetItem = list.layoutInfo.visibleItemsInfo.filter { it.key != id }
            .minByOrNull { kotlin.math.abs(center - it.offset - it.size / 2) } ?: return
        val target = targetItem.index
        val crossed = target > from && center >= targetItem.offset + targetItem.size / 2 || target < from && center <= targetItem.offset + targetItem.size / 2
        if (crossed && from >= 0 && target != from && target != lastTarget) { lastTarget = target; move(from, target - from) }
    }
    LaunchedEffect(dragged) {
        while (dragged != null) {
            withFrameNanos { }
            val info = list.layoutInfo
            val center = startX + distance + draggedWidth / 2
            val scroll = when {
                center < info.viewportStartOffset + edge -> (center - info.viewportStartOffset - edge).coerceAtLeast(-edge) / 4
                center > info.viewportEndOffset - edge -> (center - info.viewportEndOffset + edge).coerceAtMost(edge) / 4
                else -> 0f
            }
            // Keep the dragged photo in viewport coordinates while the strip scrolls beneath it.
            if (scroll != 0f) list.scrollBy(scroll)
            moveAtCenter()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (items.isNotEmpty()) Text("Hold and drag to reorder · first photo is the cover", style = MaterialTheme.typography.labelMedium)
        LazyRow(state = list, userScrollEnabled = dragged == null, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().testTag("Photo reorder strip").semantics { stateDescription = dragged?.let { "Moving photo ${currentItems.indexOf(it) + 1}" } ?: "Hold a photo to reorder" }
            .pointerInput(enabled) {
                if (enabled) detectDragGesturesAfterLongPress(
                    onDragStart = { point ->
                        list.layoutInfo.visibleItemsInfo.firstOrNull { point.x >= it.offset && point.x <= it.offset + it.size }?.let { item ->
                            dragged = item.key as String; startX = item.offset.toFloat(); distance = 0f; draggedWidth = item.size; lastTarget = item.index
                        }
                    },
                    onDrag = { change, amount -> if (dragged != null) { change.consume(); distance += amount.x; moveAtCenter() } },
                    onDragEnd = { dragged = null }, onDragCancel = { dragged = null })
            }) {
            itemsIndexed(items, key = { _, item -> item }) { index, item ->
                val dragging = dragged == item
                val position = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == item }?.offset ?: 0
                Column(Modifier.width(128.dp).testTag("Reorder photo $item").zIndex(if (dragging) 1f else 0f).graphicsLayer {
                    translationX = if (dragging) startX + distance - position else 0f
                    scaleX = if (dragging) 1.04f else 1f; scaleY = scaleX
                    shadowElevation = if (dragging) 8.dp.toPx() else 0f
                }) {
                    Box(Modifier.size(128.dp)) {
                        preview(item)
                        Icon(Icons.Outlined.DragIndicator, "Drag photo ${index + 1} to reorder", Modifier.align(Alignment.TopEnd).padding(4.dp), tint = MaterialTheme.colorScheme.onSurface)
                    }
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        IconButton(enabled = enabled && !dragging && index > 0, onClick = { onMove(index, -1) }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Move photo ${index + 1} earlier") }
                        IconButton(enabled = enabled && !dragging && index < items.lastIndex, onClick = { onMove(index, 1) }) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Move photo ${index + 1} later") }
                    }
                    if (item in uris) TextButton(enabled = enabled && !dragging, onClick = { onRemove(uris.indexOf(item)) }) { Text("Remove photo ${index + 1}") }
                }
            }
        }
    }
}
