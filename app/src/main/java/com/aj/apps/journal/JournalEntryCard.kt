package com.aj.apps.journal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun JournalEntryCard(entry: JSONObject, status: String, store: JournalStore, owner: String, onOpen: () -> Unit, onRestore: () -> Unit, busy: Boolean) {
    val media = entry.optJSONArray("media") ?: JSONArray()
    val photos = (0 until media.length()).map { media.getJSONObject(it) }.filter { it.optString("kind") == "photo" }
    OutlinedCard(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(entry.optString("kind").uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(entry.optString("title").ifBlank { "Untitled entry" }, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (entry.optString("body").isNotBlank()) Text(entry.optString("body"), maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                EntryMetadata(entry, status, includeKind = false)
                if (entry.optBoolean("deleted")) TextButton(enabled = !busy, onClick = onRestore) { Text("Restore as new entry") }
            }
            if (photos.isNotEmpty()) Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                if (photos.size > 1) Surface(Modifier.size(86.dp).rotate(8f), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface)) {}
                if (photos.size > 2) Surface(Modifier.size(86.dp).rotate(-5f), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface)) {}
                Surface(Modifier.size(86.dp), shape = RoundedCornerShape(12.dp), shadowElevation = 4.dp, border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface)) {
                    Box {
                        JournalPhoto(store, owner, entry.getString("id"), photos.first().getString("id"), Modifier.fillMaxSize(), crop = true)
                        if (photos.size > 1) Surface(Modifier.align(Alignment.BottomEnd).padding(4.dp), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.inverseSurface) {
                            Text(photos.size.toString(), Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.inverseOnSurface)
                        }
                    }
                }
            }
        }
    }
}
