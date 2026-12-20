package com.aj.apps.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.widget.TextView
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.ui.Alignment
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aj.apps.shared.LoadingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

internal class LibrarySelectionTextView(context: android.content.Context) : TextView(context) {
    var selectionReady: ((Int, Int, String) -> Unit)? = null
    var selectionMode: ActionMode? = null
    private var dragging = false
    private val deliver = Runnable {
        if (!dragging && hasSelection()) {
            val start = minOf(selectionStart, selectionEnd).coerceAtLeast(0)
            val end = maxOf(selectionStart, selectionEnd).coerceAtMost(text.length)
            if (end > start) {
                val selected = text.subSequence(start, end).toString()
                selectionMode?.finish()
                selectionReady?.invoke(start, end, selected)
            }
        }
    }
    private fun schedule() { removeCallbacks(deliver); if (hasSelection()) postDelayed(deliver, 350) }
    override fun onSelectionChanged(start: Int, end: Int) {
        super.onSelectionChanged(start, end)
        if (isAttachedToWindow) schedule()
    }
    override fun performClick(): Boolean = super.performClick()
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) { dragging = true; removeCallbacks(deliver) }
        val handled = super.onTouchEvent(event)
        if (event.actionMasked == android.view.MotionEvent.ACTION_UP || event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
            dragging = false; schedule()
        }
        return handled
    }
    override fun onDetachedFromWindow() { removeCallbacks(deliver); super.onDetachedFromWindow() }
}

internal val libraryReadingFonts = listOf("Literata", "Libre Baskerville", "Alice", "Comfortaa", "Merriweather", "Noto Serif", "Roboto", "System serif", "System sans")

@Composable
fun LibraryParagraph(paragraph: JSONObject, fontSize: Float, spacing: Float, annotations: List<JSONObject>, focused: Boolean,
                     typeface: android.graphics.Typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL),
                     paragraphSpacing: Float = 0.8f, letterSpacing: Float = 0f,
                     onSelection: (String, Int, Int, String) -> Unit) {
    val text = paragraph.text("text")
    val ink = MaterialTheme.colorScheme.onSurface.toArgb()
    val highlight = MaterialTheme.colorScheme.primaryContainer.toArgb()
    val currentAction by rememberUpdatedState(onSelection)
    val image = paragraph.text("image")
    if (image.isNotBlank()) {
        var bitmap by remember(image) { mutableStateOf<Bitmap?>(null) }
        var failed by remember(image) { mutableStateOf(false) }
        LaunchedEffect(image) {
            bitmap = withContext(Dispatchers.IO) { runCatching {
                val bytes = android.util.Base64.decode(image.substringAfter(","), android.util.Base64.DEFAULT)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val options = BitmapFactory.Options().apply { inSampleSize = 1; while (bounds.outWidth / inSampleSize > 1800 || bounds.outHeight / inSampleSize > 2400) inSampleSize *= 2 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            }.getOrNull() }; failed = bitmap == null
        }
        if (bitmap != null) Image(bitmap!!.asImageBitmap(), "Book illustration", Modifier.fillMaxWidth().heightIn(max = 500.dp))
        else if (failed) Text("This illustration could not be displayed. Inspect the original book.")
        else LoadingState("Loading illustration…")
    }
    if (text.isNotBlank()) AndroidView(factory = { context ->
        LibrarySelectionTextView(context).apply {
            setTextIsSelectable(true)
            includeFontPadding = false
            customSelectionActionModeCallback = object : ActionMode.Callback {
                override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                    selectionMode = mode
                    menu.add(0, 7003, 0, "Dictionary").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                    menu.add(0, 7001, 1, "Highlight").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                    menu.add(0, 7002, 2, "Note")
                    return true
                }
                override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false
                override fun onDestroyActionMode(mode: ActionMode) { selectionMode = null }
                override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                    if (item.itemId !in 7001..7003) return false
                    val start = minOf(selectionStart, selectionEnd).coerceAtLeast(0)
                    val end = maxOf(selectionStart, selectionEnd).coerceAtMost(text.length)
                    if (end > start) currentAction(when (item.itemId) { 7001 -> "highlight"; 7002 -> "note"; else -> "define" }, start, end, text.subSequence(start, end).toString())
                    mode.finish(); return true
                }
            }
        }
    }, modifier = Modifier.fillMaxWidth().padding(bottom = with(androidx.compose.ui.platform.LocalDensity.current) { (fontSize * paragraphSpacing).sp.toDp() }), update = { view ->
        view.selectionReady = { start, end, selected -> currentAction("selection", start, end, selected) }
        val styled = SpannableString(text)
        if (focused) styled.setSpan(BackgroundColorSpan(highlight), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        annotations.filter { it.text("kind") == "highlight" && !it.optBoolean("deleted") }.forEach { annotation ->
            runCatching {
                val range = JSONObject(annotation.text("text")); val start = range.getInt("start"); val end = range.getInt("end")
                if (start >= 0 && end > start && end <= text.length && text.substring(start, end) == range.text("text"))
                    styled.setSpan(BackgroundColorSpan(highlight), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        if (view.text.toString() != text || view.tag != styled.toString() + annotations.toString() + focused) {
            view.text = styled; view.tag = styled.toString() + annotations.toString() + focused
        }
        view.typeface = typeface; view.letterSpacing = letterSpacing
        view.textSize = fontSize; view.setTextColor(ink); view.setLineSpacing(0f, spacing)
    })
}

@Composable
fun LibraryPdf(file: File, page: Int, targets: List<JSONObject>, onZoom: (Boolean) -> Unit = {}, onTap: (() -> Unit)? = null, onPage: ((Int) -> Unit)? = null) {
    val zoomChanged by rememberUpdatedState(onZoom)
    var zoom by remember(file.path, page) { mutableFloatStateOf(1f) }
    LaunchedEffect(zoom) { zoomChanged(zoom > 1f) }
    var bitmap by remember(file.path, page) { mutableStateOf<Bitmap?>(null) }
    var error by remember(file.path, page) { mutableStateOf<String?>(null) }
    LaunchedEffect(file.path, page, zoom, targets.toString()) {
        bitmap = null; error = null
        try {
            bitmap = withContext(Dispatchers.IO) {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        require(page in 0 until renderer.pageCount) { "Page is not available" }
                        renderer.openPage(page).use { pdf ->
                            val scale = minOf(2.5f * zoom, 2200f / maxOf(pdf.width, pdf.height))
                            val image = Bitmap.createBitmap((pdf.width * scale).toInt().coerceAtLeast(1), (pdf.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                            image.eraseColor(android.graphics.Color.WHITE)
                            pdf.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val paint = android.graphics.Paint().apply { color = 0x55E3BD49 }
                            val canvas = android.graphics.Canvas(image)
                            targets.forEach { paragraph -> paragraph.optJSONArray("bbox")?.let { bounds ->
                                if (bounds.length() == 4) canvas.drawRect((bounds.getDouble(0) * scale).toFloat(), (bounds.getDouble(1) * scale).toFloat(), (bounds.getDouble(2) * scale).toFloat(), (bounds.getDouble(3) * scale).toFloat(), paint)
                            } }
                            image
                        }
                    }
                }
            }
        } catch (e: Exception) { error = e.message ?: "Could not open PDF. The original is retained." }
    }
    if (onPage != null) {
        var distance by remember(page) { mutableFloatStateOf(0f) }
        Box(Modifier.fillMaxSize().pointerInput(page) {
            detectHorizontalDragGestures(onDragStart = { distance = 0f }, onHorizontalDrag = { change, amount -> change.consume(); distance += amount },
                onDragEnd = { if (kotlin.math.abs(distance) > 48.dp.toPx()) onPage(if (distance < 0) 1 else -1) })
        }.pointerInput(onTap) { detectTapGestures(onTap = { onTap?.invoke() }) }, contentAlignment = Alignment.Center) {
            bitmap?.let { Image(it.asImageBitmap(), "Original PDF page ${page + 1}", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit) }
                ?: if (error == null) LoadingState("Rendering page ${page + 1}…") else Text(error!!)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        IconButton(enabled = zoom > 1f, onClick = { zoom = (zoom - .25f).coerceAtLeast(1f) }) { Icon(Icons.Outlined.ZoomOut, "Zoom out") }
        Text("${(zoom * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
        IconButton(enabled = zoom < 3f, onClick = { zoom = (zoom + .25f).coerceAtMost(3f) }) { Icon(Icons.Outlined.ZoomIn, "Zoom in") }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    bitmap?.let { image -> Box(Modifier.horizontalScroll(rememberScrollState())) {
        Image(image.asImageBitmap(), "Original PDF page ${page + 1}", Modifier.width((360 * zoom).dp).height((360 * zoom * image.height / image.width).dp))
    } } ?: if (error == null) LoadingState("Rendering page ${page + 1}…") else Unit
}
