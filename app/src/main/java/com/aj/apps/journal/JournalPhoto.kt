package com.aj.apps.journal

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.animation.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class JournalPhotoItem(val entry: JSONObject, val media: JSONObject, val status: String) {
    val id: String get() = media.getString("id")
}

internal fun journalPhotos(records: List<JournalDatabase.Record>): List<JournalPhotoItem> = records.flatMap { record ->
    val entry = JSONObject(record.json)
    val media = entry.optJSONArray("media")
    if (entry.optBoolean("deleted") || media == null) emptyList()
    else journalOrderedPhotos(entry)
        .map { JournalPhotoItem(entry, it, record.status) }
}

@Composable
internal fun JournalPhoto(store: JournalStore, owner: String, entryId: String, mediaId: String, modifier: Modifier = Modifier, crop: Boolean = false) {
    var bitmap by remember(owner, mediaId) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var loading by remember(owner, mediaId) { mutableStateOf(true) }
    var retry by remember(owner, mediaId) { mutableIntStateOf(0) }
    LaunchedEffect(owner, mediaId, retry) {
        loading = true
        try {
            val file = store.photo(owner, entryId, mediaId)
            bitmap = withContext(Dispatchers.IO) { loadJournalPhoto(file, if (crop) 512 else 2048) }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { bitmap = null }
        finally { loading = false }
    }
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            bitmap?.let { Image(it.asImageBitmap(), "Journal photo", Modifier.fillMaxSize(), contentScale = if (crop) ContentScale.Crop else ContentScale.Fit) }
                ?: if (loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else IconButton(onClick = { retry++ }) { Icon(Icons.Outlined.Refresh, "Photo unavailable. Retry download") }
        }
    }
}

@Composable
internal fun PhotoViewer(photos: List<JournalPhotoItem>, initialId: String, store: JournalStore, owner: String, onClose: () -> Unit, onEdit: (JSONObject) -> Unit) {
    val pager = rememberPagerState(initialPage = photos.indexOfFirst { it.id == initialId }.coerceAtLeast(0), pageCount = { photos.size })
    var details by rememberSaveable { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) { zoomed = false }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        LaunchedEffect(details, window) {
            window?.let {
                val controller = WindowCompat.getInsetsController(it, view)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (details) controller.show(WindowInsetsCompat.Type.systemBars()) else controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        DisposableEffect(window) {
            onDispose { window?.let { WindowCompat.getInsetsController(it, view).show(WindowInsetsCompat.Type.systemBars()) } }
        }
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                HorizontalPager(pager, Modifier.fillMaxSize(), key = { photos[it].id }, userScrollEnabled = !zoomed) { index ->
                    val photo = photos[index]
                    JournalPhotoZoom(onTap = { details = !details }, onZoomed = { if (index == pager.currentPage) zoomed = it }) {
                        JournalPhoto(store, owner, photo.entry.getString("id"), photo.id, Modifier.fillMaxSize())
                    }
                }
                AnimatedVisibility(details, modifier = Modifier.align(Alignment.TopCenter), enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
                        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close photo") }
                            Text("${pager.currentPage + 1} / ${photos.size}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            IconButton(onClick = { photos.getOrNull(pager.currentPage)?.let { onEdit(it.entry) } }) { Icon(Icons.Outlined.Edit, "Edit entry") }
                        }
                    }
                }
                AnimatedVisibility(details, modifier = Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
                    photos.getOrNull(pager.currentPage)?.let { photo ->
                        Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
                            Column(Modifier.fillMaxWidth().navigationBarsPadding().heightIn(max = 220.dp).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                EntryMetadata(photo.entry, photo.status)
                                if (photo.entry.optString("title").isNotBlank()) Text(photo.entry.optString("title"), style = MaterialTheme.typography.titleMedium)
                                if (photo.entry.optString("body").isNotBlank()) Text(photo.entry.optString("body"))
                            }
                        }
                    }
                }
            }
        }
    }
}
