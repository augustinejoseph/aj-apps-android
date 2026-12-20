package com.aj.apps.journal

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun JournalEditor(photo: Boolean, title: String, body: String, tags: List<String>, date: String,
    uris: List<String>, error: String? = null, dateEditable: Boolean = true, existingPhotos: @Composable () -> Unit, busy: Boolean, canSave: Boolean,
    onTitle: (String) -> Unit, onBody: (String) -> Unit, onTags: (List<String>) -> Unit, onDate: (String) -> Unit,
    onRemove: (Int) -> Unit, onAdd: () -> Unit, onCamera: () -> Unit,
    onSave: () -> Unit, onDraft: () -> Unit, knownTags: List<String> = emptyList(), onCreateTag: suspend (String) -> String = { it },
    photoItems: List<String>? = null, photoPreview: @Composable (String) -> Unit = {}, onMovePhoto: (Int, Int) -> Unit = { _, _ -> }) {
    Dialog(onDismissRequest = { if (!busy) onDraft() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = !busy, onClick = onDraft) { Icon(Icons.Outlined.Close, "Close editor") }
                    Text(if (photo) "Photo entry" else "Write", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(enabled = !busy && canSave, onClick = onSave) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.Check, null)
                        Spacer(Modifier.width(6.dp)); Text(if (busy) "Saving…" else "Save")
                    }
                }
                HorizontalDivider()
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
                    if (photo) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FilledTonalIconButton(enabled = !busy, onClick = onAdd) { Icon(Icons.Outlined.AddPhotoAlternate, "Add photos") }
                            FilledTonalIconButton(enabled = !busy, onClick = onCamera) { Icon(Icons.Outlined.PhotoCamera, "Take photo") }
                        }
                        if (photoItems != null) {
                            JournalPhotoStrip(photoItems, uris, !busy, photoPreview, onMovePhoto, onRemove)
                        } else existingPhotos()
                        if (photoItems == null && uris.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(uris) { index, uri ->
                                Box(Modifier.size(128.dp)) {
                                    SelectedPhoto(uri)
                                    FilledIconButton(enabled = !busy, onClick = { onRemove(index) }, modifier = Modifier.align(Alignment.TopEnd).size(48.dp)) {
                                        Icon(Icons.Outlined.Close, "Remove selected photo ${index + 1}")
                                    }
                                }
                            }
                        }
                    }
                    OutlinedTextField(title, onTitle, label = { Text("Title") }, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body, onBody, label = { Text(if (photo) "Add text" else "Your entry") }, enabled = !busy, minLines = 6, modifier = Modifier.fillMaxWidth())
                    com.aj.apps.shared.DateDropdown(date, onDate, enabled = !busy && dateEditable)
                    JournalTagPicker(tags, knownTags, "$title $body", !busy, onTags, onCreateTag)
                    TextButton(enabled = !busy, onClick = onDraft) { Icon(Icons.Outlined.Save, null); Spacer(Modifier.width(8.dp)); Text("Keep draft") }
                }
            }
        }
    }
}

@Composable
internal fun SelectedPhoto(uri: String) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                loadSelectedJournalPhoto(context.contentResolver, Uri.parse(uri))
            }.getOrNull()
        }
    }
    Surface(Modifier.fillMaxSize(), shape = MaterialTheme.shapes.medium) {
        bitmap?.let { Image(it.asImageBitmap(), "Selected photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Image, "Photo preview unavailable") }
    }
}
