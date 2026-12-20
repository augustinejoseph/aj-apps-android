package com.aj.apps.journal

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

internal data class JournalSearchRow(val record: JournalDatabase.Record, val entry: JSONObject, val text: String, val tags: Set<String>, val day: String, val hasPhotos: Boolean)
internal fun journalSearchRows(records: List<JournalDatabase.Record>): List<JournalSearchRow> = records.map { record ->
    val entry = JSONObject(record.json)
    val tags = entry.optJSONArray("tags") ?: JSONArray()
    val names = (0 until tags.length()).map { tags.getString(it) }
    val day = runCatching { java.time.Instant.parse(entry.getString("createdAt")).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() }.getOrDefault("")
    val media = entry.optJSONArray("media") ?: JSONArray()
    val hasPhotos = (0 until media.length()).any { media.getJSONObject(it).optString("kind") == "photo" }
    JournalSearchRow(record, entry, journalTagKey("${entry.optString("title")} ${entry.optString("body")} ${names.joinToString(" ")}"), names.map(::journalTagKey).toSet(), day, hasPhotos)
}
@Composable
internal fun JournalTagFilter(tags: List<String>, selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val suggestions = remember(tags, query) { journalTagSuggestions(tags, emptyList(), query, "") }
    Box {
        IconButton(onClick = { open = !open; query = "" }) {
            Icon(androidx.compose.material.icons.Icons.Outlined.FilterList, "Filter by tag", tint = if (selected.isEmpty()) LocalContentColor.current else MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false; query = "" }, modifier = Modifier.width(240.dp).heightIn(max = 320.dp)) {
            OutlinedTextField(query, { query = it }, placeholder = { Text("Find tag") }, singleLine = true,
                modifier = Modifier.padding(horizontal = 8.dp).fillMaxWidth())
            DropdownMenuItem(text = { Text("All tags") }, onClick = { onSelect(""); open = false })
            suggestions.forEach { tag -> DropdownMenuItem(text = { Text(tag) }, trailingIcon = { if (journalTagKey(selected) == journalTagKey(tag)) Icon(androidx.compose.material.icons.Icons.Outlined.Check, null) }, onClick = { onSelect(tag); open = false }) }
        }
    }
}

@Composable
internal fun JournalFilterTools(tags: List<String>, selected: String, active: Boolean, status: String,
    onSelect: (String) -> Unit, onReset: () -> Unit, onRetry: () -> Unit) {
    var showStatus by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        if (status.startsWith("Waiting") || status.startsWith("Failed") || status.startsWith("Sign in")) {
            IconButton(onClick = { showStatus = true }) { EntryStatus(status) }
        }
        IconButton(onClick = onReset, enabled = active) { Icon(androidx.compose.material.icons.Icons.Outlined.RestartAlt, "Reset filters and search") }
        JournalTagFilter(tags, selected, onSelect)
    }
    if (showStatus) AlertDialog(onDismissRequest = { showStatus = false }, title = { Text("Sync status") }, text = { Text(status) },
        confirmButton = { TextButton(onClick = { showStatus = false; onRetry() }) { Text("Retry") } },
        dismissButton = { TextButton(onClick = { showStatus = false }) { Text("Close") } })
}
