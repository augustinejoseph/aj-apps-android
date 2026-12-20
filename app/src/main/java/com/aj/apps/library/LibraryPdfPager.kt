package com.aj.apps.library

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aj.apps.shared.AppHaptics
import com.aj.apps.shared.LoadingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@Composable
internal fun LibraryPdfPager(file: File, page: Int, onPage: (Int) -> Unit, onTap: (() -> Unit)?, onTurnReady: ((Int) -> Unit) -> Unit) {
    var pages by remember(file.path) { mutableStateOf<Map<Int, Bitmap>>(emptyMap()) }
    var count by remember(file.path) { mutableIntStateOf(0) }
    var error by remember(file.path) { mutableStateOf<String?>(null) }
    var width by remember { mutableFloatStateOf(1f) }
    var drag by remember(page) { mutableFloatStateOf(0f) }
    var animating by remember { mutableStateOf(false) }
    val animation = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val latestPage by rememberUpdatedState(onPage)
    val latestTap by rememberUpdatedState(onTap)
    val paper = MaterialTheme.colorScheme.surface
    LaunchedEffect(file.path, page) {
        error = null
        val cached = pages
        try {
            val result = withContext(Dispatchers.IO) {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        val indices = (page - 1..page + 1).filter { it in 0 until renderer.pageCount }
                        renderer.pageCount to indices.associateWith { index -> cached[index] ?: renderer.openPage(index).use { pdf ->
                            val scale = minOf(2.5f, 2200f / maxOf(pdf.width, pdf.height))
                            Bitmap.createBitmap((pdf.width * scale).toInt().coerceAtLeast(1), (pdf.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
                                it.eraseColor(android.graphics.Color.WHITE)
                                pdf.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        } }
                    }
                }
            }
            count = result.first; pages = result.second
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: "Could not open PDF. The original is retained." }
    }
    fun settle(direction: Int, feedback: Boolean) {
        if (animating) return
        val valid = direction != 0 && pages[page + direction] != null
        scope.launch {
            animating = true
            try {
                animation.snapTo(drag)
                animation.animateTo(if (valid) -direction * width else 0f, tween(220)) { drag = value }
                if (valid) { latestPage(direction); if (feedback) AppHaptics.perform(view) }
                drag = 0f
            } finally { animating = false }
        }
    }
    val latestTurn by rememberUpdatedState({ direction: Int -> settle(direction, false) })
    DisposableEffect(file.path) { onTurnReady { latestTurn(it) }; onDispose { } }
    if (pages[page] == null) {
        if (error == null) LoadingState("Rendering page ${page + 1}…") else Text(error!!)
        return
    }
    Canvas(Modifier.fillMaxSize().onSizeChanged { width = it.width.toFloat() }.semantics { contentDescription = "Original PDF page ${page + 1}" }
        .pointerInput(page) {
            detectHorizontalDragGestures(onDragStart = { if (!animating) drag = 0f },
                onHorizontalDrag = { change, amount ->
                    change.consume()
                    if (!animating) {
                        val next = drag + amount
                        if (pages[page + if (next < 0) 1 else -1] != null) drag = next.coerceIn(-size.width.toFloat(), size.width.toFloat())
                    }
                }, onDragEnd = {
                    val target = libraryPageTurnTarget(page, count, drag, 48.dp.toPx())
                    settle(target - page, true)
                }, onDragCancel = { settle(0, false) })
        }.pointerInput(page) { detectTapGestures(onTap = { latestTap?.invoke() }) }) {
        drawRect(paper)
        fun image(index: Int, shift: Float) {
            val bitmap = pages[index] ?: return
            val scale = minOf(size.width / bitmap.width, size.height / bitmap.height)
            val w = (bitmap.width * scale).roundToInt(); val h = (bitmap.height * scale).roundToInt()
            drawImage(bitmap.asImageBitmap(), dstOffset = IntOffset(((size.width - w) / 2 + shift).roundToInt(), ((size.height - h) / 2).roundToInt()), dstSize = IntSize(w, h))
        }
        if (drag != 0f) image(page + if (drag < 0) 1 else -1, 0f)
        image(page, drag)
        drawIntoCanvas { drawLibraryPageShadow(it.nativeCanvas, size.width, size.height, drag) }
    }
}
