package com.aj.apps.journal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun JournalMenuItem(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    ListItem(headlineContent = { Text(label) }, leadingContent = { Icon(icon, null) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = enabled, onClick = onClick))
}

@Composable
internal fun JournalDetail(entry: JSONObject, status: String, store: JournalStore, owner: String, busy: Boolean,
    onClose: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onAddPhotos: () -> Unit,
    onCamera: () -> Unit, onPlay: () -> Unit, onStop: () -> Unit, onOffline: () -> Unit, onPhoto: (String) -> Unit) {
    val media = entry.optJSONArray("media") ?: JSONArray()
    val audio = (0 until media.length()).any { media.getJSONObject(it).optString("kind") == "audio" }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close entry") }
                    Text(if (entry.optBoolean("_draft")) "Draft" else "Entry", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (!entry.optBoolean("deleted")) {
                        IconButton(enabled = !busy, onClick = onEdit) { Icon(Icons.Outlined.Edit, "Edit entry") }
                        IconButton(enabled = !busy, onClick = onDelete) { Icon(Icons.Outlined.DeleteOutline, "Delete entry") }
                    }
                }
                HorizontalDivider()
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!entry.optBoolean("deleted")) {
                        ActionChip("Photos", Icons.Outlined.AddPhotoAlternate, !busy, onAddPhotos)
                        ActionChip("Camera", Icons.Outlined.PhotoCamera, !busy, onCamera)
                    }
                    if (media.length() > 0) ActionChip("Offline", Icons.Outlined.CloudDownload, !busy, onOffline)
                    if (audio) {
                        ActionChip("Play", Icons.Outlined.PlayArrow, !busy, onPlay)
                        ActionChip("Stop", Icons.Outlined.Stop, true, onStop)
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (entry.optString("title").isNotBlank()) Text(entry.optString("title"), style = MaterialTheme.typography.headlineSmall)
                    EntryMetadata(entry, status)
                    if (entry.optString("body").isNotBlank()) Text(entry.optString("body"), style = MaterialTheme.typography.bodyLarge)
                    repeat(media.length()) { index ->
                        val photo = media.getJSONObject(index)
                        if (photo.optString("kind") == "photo") {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f).clickable { if (!entry.optBoolean("deleted")) onPhoto(photo.getString("id")) }) {
                                JournalPhoto(store, owner, entry.getString("id"), photo.getString("id"), Modifier.fillMaxSize())
                            }
                        }
                    }
                    if (entry.optBoolean("deleted")) Text("Restore creates a new entry and requires the media to be saved on this device. Server deletion is permanent.")
                }
            }
        }
    }
}

@Composable
private fun ActionChip(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    AssistChip(onClick = onClick, enabled = enabled, label = { Text(label) }, leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) }, modifier = Modifier.heightIn(min = 48.dp))
}
