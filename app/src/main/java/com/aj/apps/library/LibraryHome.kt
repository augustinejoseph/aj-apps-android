package com.aj.apps.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily
import com.aj.apps.shared.*
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun LibraryHome(books: List<JSONObject>, status: String, syncing: Boolean, operations: List<LibraryDatabase.Operation>, search: String, tab: String,
                onTab: (String) -> Unit, onOpen: (String) -> Unit, onImport: () -> Unit, onRetry: () -> Unit, busy: Boolean,
                store: LibraryStore, account: NativeCredentials.Account, revision: Long, onAction: (suspend () -> Unit) -> Unit) {
    var category by rememberSaveable { mutableStateOf("All categories") }
    var reading by rememberSaveable { mutableStateOf("All books") }
    var cancelOperation by rememberSaveable { mutableStateOf<String?>(null) }
    var settings by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(revision) { settings = withContext(Dispatchers.IO) { store.read(account.scope, "settings")?.let(::JSONObject) } }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (status.isNotBlank()) item { Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (tab == "Queue") {
                if (operations.isEmpty()) item { EmptyState("Nothing waiting to sync", "Your saved Library changes have been uploaded.") }
                items(operations, key = { it.id }) { operation -> OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(when (operation.kind) { "mutation" -> "Reading changes"; "command" -> "Library update"; "import" -> "Book upload"; else -> "Book download" }, style = MaterialTheme.typography.titleMedium)
                        Text(operation.error.ifBlank { "Waiting to sync" }, color = if (operation.error.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (operation.book.isNotBlank()) TextButton(onClick = { onOpen(operation.book) }) { Text("Open book") }
                        if (operation.kind != "mutation") TextButton(enabled = !busy && !syncing, onClick = { cancelOperation = operation.id }) { Text("Cancel queued action") }
                    }
                } }
                item { Button(onClick = onRetry, enabled = !syncing) { Text("Sync / retry") } }
            } else if (tab == "Settings") {
                item { Text("Library settings", style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif)) }
                item { Text("${account.email}\n${account.server}") }
                settings?.let { value ->
                    item { Text("AI model", style = MaterialTheme.typography.titleMedium)
                        LibraryChoice(value.text("model"), listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b")) { model ->
                            onAction { store.command("", "PUT", "settings", JSONObject().put("model", model)) }
                        }
                        Text(if (value.optBoolean("aiEnabled")) "AI generation is available online." else "New AI generation is disabled on the server.")
                    }
                    item { val usage = value.optJSONObject("usage") ?: JSONObject()
                        Text("Recorded tokens: ${usage.optLong("input")} input · ${usage.optLong("output")} output\n${usage.optLong("attempts")} attempts · ${usage.optLong("unavailable")} with unavailable usage") }
                }
                item { Text("Appearance and account access are in Apps. Reader controls and dictionary language are available inside each book.") }
            } else {
                item { LibraryChoice(category, listOf("All categories") + books.flatMap { it.array("categories").strings() }.distinct().sorted()) { category = it }
                    LibraryChoice(reading, listOf("All books", "Not started", "Reading", "Finished", "Downloaded")) { reading = it } }
                val filtered = books.filter { book ->
                    val progress = book.optJSONObject("state")?.optJSONObject("progress")?.optJSONObject("original")
                    val fraction = progress?.optDouble("furthest", 0.0) ?: 0.0
                    val finished = progress?.optBoolean("finished") == true
                    (book.text("title") + " " + book.text("author") + " " + book.array("categories")).contains(search, true) &&
                        (category == "All categories" || category in book.array("categories").strings()) && when (reading) {
                            "Not started" -> fraction == 0.0 && !finished
                            "Reading" -> fraction > 0 && !finished
                            "Finished" -> finished
                            "Downloaded" -> book.optBoolean("_offline")
                            else -> true
                        }
                }
                if (filtered.isEmpty()) item {
                    if (syncing && books.isEmpty()) LoadingState("Loading your books…")
                    else EmptyState(if (books.isEmpty()) "Your library is empty" else "No matching books", "Import a PDF, EPUB or MOBI book, or sync your existing library.") {
                        TextButton(onClick = onImport, enabled = !busy) { Text("Import book") }
                    }
                }
                items(filtered, key = { it.getString("id") }) { book ->
                    OutlinedCard(onClick = { onOpen(book.getString("id")) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                LibraryCover(store, account, book.getString("id"), book.text("title"))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(book.text("title"), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif))
                                    Text(book.text("author"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("${book.text("format").uppercase()} · ${book.text("status")}" + if (book.optBoolean("_offline")) " · Saved offline" else "", style = MaterialTheme.typography.labelMedium)
                            if (book.array("categories").length() > 0) Text(book.array("categories").strings().joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                            book.optJSONObject("state")?.optJSONObject("progress")?.optJSONObject("original")?.let { p ->
                                LinearProgressIndicator(progress = { p.optDouble("furthest", 0.0).toFloat() }, modifier = Modifier.fillMaxWidth())
                                Text(if (p.optBoolean("finished")) "Finished" else "${(p.optDouble("furthest", 0.0) * 100).toInt()}% read", style = MaterialTheme.typography.labelSmall)
                            }
                            if (book.text("error").isNotBlank()) Text(book.text("error"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
            FloatingNavigation(listOf(AppDestination("Books", Icons.Outlined.LocalLibrary), AppDestination("Queue", Icons.Outlined.Sync), AppDestination("Settings", Icons.Outlined.Settings)), tab, onTab)
            Spacer(Modifier.width(12.dp))
            FloatingActionButton(onClick = onImport) { Icon(Icons.Outlined.Add, "Import book") }
        }
    }
    cancelOperation?.let { operation -> AlertDialog(onDismissRequest = { if (!busy) cancelOperation = null }, title = { Text("Cancel queued action?") },
        text = { Text("Stop retrying this action. A pending upload’s local file will be removed. Changes already accepted by the server remain.") },
        confirmButton = { TextButton(enabled = !busy && !syncing, onClick = { onAction {
            LibraryWorker.connectionLock.withLock { store.cancelOperation(operation) }
            withContext(Dispatchers.Main) { cancelOperation = null }
        } }) { Text("Cancel action") } }, dismissButton = { TextButton(enabled = !busy, onClick = { cancelOperation = null }) { Text("Keep action") } }) }

}

@Composable
fun LibraryChoice(value: String, options: List<String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text(value.ifBlank { "Choose" }); Icon(Icons.Outlined.ArrowDropDown, null) }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { expanded = false; onSelect(option) }) }
        }
    }
}
