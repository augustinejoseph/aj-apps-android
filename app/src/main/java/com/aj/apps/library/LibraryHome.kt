package com.aj.apps.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aj.apps.shared.*
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun LibraryHome(books: List<JSONObject>, status: String, syncing: Boolean, operations: List<LibraryDatabase.Operation>, search: String, tab: String,
                onTab: (String) -> Unit, onOpen: (String) -> Unit, onImport: () -> Unit, onRetry: () -> Unit, busy: Boolean,
                store: LibraryStore, account: NativeCredentials.Account, revision: Long, onAction: (suspend () -> Unit) -> Unit, onChooseFolder: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember { context.getSharedPreferences("library-reader", android.content.Context.MODE_PRIVATE) }
    var language by remember { mutableStateOf(preferences.getString("language", "English") ?: "English") }
    var category by rememberSaveable { mutableStateOf("All categories") }
    var reading by rememberSaveable { mutableStateOf("All books") }
    var grid by rememberSaveable { mutableStateOf(false) }
    var cancelOperation by rememberSaveable { mutableStateOf<String?>(null) }
    var settings by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(revision) { settings = withContext(Dispatchers.IO) { store.read(account.scope, "settings")?.let(::JSONObject) } }
    var folder by remember { mutableStateOf(JSONObject()) }
    LaunchedEffect(revision) { folder = withContext(Dispatchers.IO) { LibraryFolder(store).config(account.scope) } }
    var similarFile by remember { mutableStateOf<Pair<String, JSONObject>?>(null) }
    LaunchedEffect(revision) {
        similarFile = withContext(Dispatchers.IO) {
            store.dao.records(account.scope).firstOrNull { it.id.startsWith("folder-file:") && JSONObject(it.json).text("similar").isNotBlank() }
                ?.let { it.id to JSONObject(it.json) }
        }
    }
    similarFile?.let { (key, candidate) ->
        AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { onAction { LibraryFolder(store).dismissSimilar(account.scope, key) } },
            title = { Text("Import a similar book?") },
            text = { Text("${candidate.text("name")} looks similar to “${candidate.text("similar")}” in Library. Import it as a separate book? Existing progress and notes will be kept.") },
            confirmButton = { TextButton(enabled = !busy, onClick = { onAction { LibraryFolder(store).scan(account.scope, approvedKey = key) } }) { Text("Import separately") } },
            dismissButton = { TextButton(enabled = !busy, onClick = { onAction { LibraryFolder(store).dismissSimilar(account.scope, key) } }) { Text("Skip") } })
    }
    val browsing = tab == "Books" || tab == "Reading now"
    val listState = remember(tab, grid) { LazyGridState() }
    Column(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = if (browsing && grid) GridCells.Adaptive(156.dp) else GridCells.Fixed(1),
            state = listState,
            modifier = Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (status.isNotBlank() && status != "Library is up to date" && !syncing) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (tab == "Queue") {
                item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${operations.size} pending", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    FilledTonalButton(onClick = onRetry, enabled = !syncing && !busy) { Text(if (syncing) "Syncing…" else "Sync now") }
                } }
                if (operations.isEmpty()) item { EmptyState("Nothing waiting to sync", "Your saved Library changes have been uploaded.") }
                items(operations, key = { it.id }) { operation -> OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(books.firstOrNull { it.text("id") == operation.book }?.text("title")?.takeIf { it.isNotBlank() } ?: if (operation.book.isBlank()) "Library" else "Book", style = MaterialTheme.typography.titleMedium)
                        Text(when (operation.kind) { "mutation" -> JSONObject(operation.json).text("kind").replaceFirstChar { it.uppercase() }; "command" -> "Library update"; "import" -> "Book upload"; else -> "Book download" }, style = MaterialTheme.typography.titleMedium)
                        Text(operation.error.ifBlank { "Waiting to sync" }, color = if (operation.error.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (operation.book.isNotBlank()) TextButton(onClick = { onOpen(operation.book) }) { Text("Open book") }
                        if (operation.kind != "mutation") TextButton(enabled = !busy && !syncing, onClick = { cancelOperation = operation.id }) { Text("Cancel queued action") }
                    }
                } }
            } else if (tab == "Settings") {
                item { Text("Settings", style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif)) }
                item { LibrarySettingsCard("Account") {
                    Text(account.email, style = MaterialTheme.typography.bodyLarge)
                    Text(account.server, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Appearance and sign-out are available in Apps.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                item { LibrarySettingsCard("Sync") {
                    Text(if (operations.isEmpty()) "No pending changes" else "${operations.size} pending changes", style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = onRetry, enabled = !syncing && !busy, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Sync, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if (syncing) "Syncing…" else "Sync now")
                        }
                        TextButton(onClick = { onTab("Queue") }) { Text("Sync queue") }
                    }
                } }
                settings?.let { value ->
                    item { LibrarySettingsCard("AI model") {
                        LibraryChoice(value.text("model"), listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b"), Modifier.fillMaxWidth(), enabled = !busy) { model ->
                            onAction { store.command("", "PUT", "settings", JSONObject().put("model", model)) }
                        }
                        Text(if (value.optBoolean("aiEnabled")) "AI generation is available online." else "New AI generation is disabled on the server.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } }
                    item { val usage = value.optJSONObject("usage") ?: JSONObject()
                        LibrarySettingsCard("Recorded usage") {
                            LibrarySettingValue("Input tokens", usage.optLong("input").toString())
                            LibrarySettingValue("Output tokens", usage.optLong("output").toString())
                            LibrarySettingValue("Attempts", usage.optLong("attempts").toString())
                            LibrarySettingValue("Usage unavailable", usage.optLong("unavailable").toString())
                        }
                    }
                }
                item { LibrarySettingsCard("Books folder") {
                    Text(if (folder.text("uri").isBlank()) "Optional import folder: new books are copied into the app and queued for upload to your Library." else android.net.Uri.parse(folder.text("uri")).lastPathSegment.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                    Text("EPUB and PDF open locally. MOBI needs online conversion. Scans run when you open Library and approximately hourly. Removing a source file keeps its Library copy.", style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onChooseFolder, enabled = !busy) { Text(if (folder.text("uri").isBlank()) "Choose folder" else "Change folder") }
                        if (folder.text("uri").isNotBlank()) TextButton(enabled = !busy, onClick = { onAction { LibraryFolder(store).stop(account.scope) } }) { Text("Disconnect") }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Upload on Wi-Fi only", Modifier.weight(1f))
                        Switch(folder.optBoolean("wifiOnly", true), enabled = !busy, onCheckedChange = { value -> onAction { LibraryFolder(store).wifiOnly(account.scope, value); store.refresh() } })
                    }
                    if (folder.text("uri").isNotBlank()) TextButton(enabled = !busy, onClick = { onAction { LibraryFolder(store).scan(account.scope) } }) { Text("Scan folder now") }
                    if (folder.optInt("changed") > 0) {
                        Text("${folder.optInt("changed")} changed files. Existing books and annotations will be kept.")
                        TextButton(enabled = !busy, onClick = { onAction { LibraryFolder(store).scan(account.scope, acceptChanged = true) } }) { Text("Import changed files as new editions") }
                    }
                    if (folder.text("lastScan").isNotBlank()) Text("Last scan: ${folder.text("lastScan")}", style = MaterialTheme.typography.bodySmall)
                    if (folder.text("error").isNotBlank()) Text(folder.text("error"), color = MaterialTheme.colorScheme.error)
                } }
                item { LibrarySettingsCard("Dictionary language") {
                    LibraryChoice(language, listOf("English", "Malayalam")) { language = it; preferences.edit().putString("language", it).apply() }
                    Text("English and Malayalam dictionaries are included and work offline.", style = MaterialTheme.typography.bodySmall)
                } }
                item { LibrarySettingsCard("Reader") {
                    Text("Font, text size, line, paragraph and letter spacing are available inside each book.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LibraryChoice(category, listOf("All categories") + books.flatMap { it.array("categories").strings() }.distinct().sorted(), Modifier.weight(1f)) { category = it }
                        LibraryChoice(reading, listOf("All books", "Not started", "Reading", "Finished", "Downloaded"), Modifier.weight(1f)) { reading = it }
                        IconButton(onClick = { grid = !grid }) {
                            Icon(if (grid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView, if (grid) "Switch to column view" else "Switch to grid view")
                        }
                    }
                }
                val filtered = books.filter { book ->
                    val progress = libraryBookProgress(book)
                    val fraction = progress?.optDouble("furthest", 0.0) ?: 0.0
                    val finished = progress?.optBoolean("finished") == true
                    (book.text("title") + " " + book.text("author") + " " + book.array("categories")).contains(search, true) &&
                        (category == "All categories" || category in book.array("categories").strings()) &&
                        (tab != "Reading now" || fraction > 0 && !finished) && when (reading) {
                            "Not started" -> fraction == 0.0 && !finished
                            "Reading" -> fraction > 0 && !finished
                            "Finished" -> finished
                            "Downloaded" -> book.optBoolean("_offline")
                            else -> true
                        }
                }.let { matches -> if (tab == "Reading now") matches.sortedByDescending { libraryBookProgress(it)?.text("locationAt") } else matches }
                if (filtered.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    if (syncing && books.isEmpty()) LoadingState("Loading your books…")
                    else EmptyState(if (tab == "Reading now") "Nothing in progress" else if (books.isEmpty()) "Your library is empty" else "No matching books",
                        if (tab == "Reading now") "Start a book from Books to find it here." else "Import a PDF, EPUB or MOBI book, or adjust your filters.") {
                        if (tab == "Reading now") TextButton(onClick = { onTab("Books") }) { Text("Browse books") }
                        else TextButton(onClick = onImport, enabled = !busy) { Text("Import book") }
                    }
                }
                items(filtered, key = { it.getString("id") }) { book ->
                    LibraryHomeBookCard(book, grid, store, account, revision, onOpen)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            FloatingNavigation(listOf(AppDestination("Books", Icons.Outlined.LocalLibrary), AppDestination("Reading now", Icons.AutoMirrored.Outlined.MenuBook), AppDestination("Settings", Icons.Outlined.Settings)), if (tab == "Queue") "Settings" else tab, onTab)
            Spacer(Modifier.width(12.dp))
            FloatingActionButton(onClick = onImport, modifier = Modifier.size(56.dp)) { Icon(Icons.Outlined.Add, "Import book") }
        }
    }
    cancelOperation?.let { operation -> AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { if (!busy) cancelOperation = null }, title = { Text("Cancel queued action?") },
        text = { Text("Stop retrying this action. A pending upload’s local file will be removed. Changes already accepted by the server remain.") },
        confirmButton = { TextButton(enabled = !busy && !syncing, onClick = { onAction {
            LibraryWorker.connectionLock.withLock { store.cancelOperation(operation) }
            withContext(Dispatchers.Main) { cancelOperation = null }
        } }) { Text("Cancel action") } }, dismissButton = { TextButton(enabled = !busy, onClick = { cancelOperation = null }) { Text("Keep action") } }) }
}

@Composable
private fun LibraryHomeBookCard(book: JSONObject, grid: Boolean, store: LibraryStore, account: NativeCredentials.Account, revision: Long, onOpen: (String) -> Unit) {
    OutlinedCard(onClick = { onOpen(book.getString("id")) }, modifier = Modifier.fillMaxWidth().height(if (grid) 292.dp else 152.dp)) {
        if (grid) Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LibraryCover(store, account, book.getString("id"), book.text("title"), revision, Modifier.fillMaxWidth().height(144.dp))
            LibraryBookCaption(book, Modifier.weight(1f))
        } else Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LibraryCover(store, account, book.getString("id"), book.text("title"), revision, Modifier.width(80.dp).fillMaxHeight())
            LibraryBookCaption(book, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun LibraryBookCaption(book: JSONObject, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(book.text("title"), style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(book.text("author").ifBlank { "Unknown author" }, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        val progress = libraryBookProgress(book)
        val fraction = (progress?.optDouble("furthest", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (book.optBoolean("_offline")) Icon(Icons.Outlined.OfflinePin, "Saved offline", Modifier.size(16.dp))
            when {
                book.text("error").isNotBlank() -> Icon(Icons.Outlined.ErrorOutline, "Book needs attention", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                book.text("status") !in listOf("", "ready") -> Text(book.text("status").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                progress?.optBoolean("finished") == true -> Text("Finished", style = MaterialTheme.typography.labelSmall)
                fraction > 0 -> {
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.weight(1f))
                    Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun LibrarySettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun LibrarySettingValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun LibraryChoice(value: String, options: List<String>, modifier: Modifier = Modifier, enabled: Boolean = true, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 10.dp)) {
            Text(value.ifBlank { "Choose" }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp))
        }
        DropdownMenu(expanded = expanded, modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { expanded = false }) {
            options.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { expanded = false; onSelect(option) }) }
        }
    }
}
