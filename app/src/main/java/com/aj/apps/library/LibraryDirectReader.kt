package com.aj.apps.library

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.aj.apps.shared.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

@Composable
fun LibraryBookRoute(store: LibraryStore, account: NativeCredentials.Account, id: String, revision: Long, search: String, busy: Boolean,
                     onBack: () -> Unit, onAction: (suspend () -> Unit) -> Unit, onError: (String) -> Unit,
                     resume: String?, onProgress: (JSONObject) -> Unit) {
    var loaded by remember { mutableStateOf(false) }
    var book by remember { mutableStateOf<JSONObject?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var useExtracted by rememberSaveable { mutableStateOf(false) }
    var directLocation by rememberSaveable { mutableStateOf<String?>(null) }
    var extractedTab by rememberSaveable { mutableStateOf<String?>(null) }
    var received by remember { mutableLongStateOf(0L) }
    var total by remember { mutableLongStateOf(0L) }
    var failure by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        failure = null
        try {
            withContext(Dispatchers.IO) {
                val row = store.book(account.scope, id) ?: error("Book is unavailable")
                val converted = row.text("format") == "mobi"
                val remote = store.remoteId(account.scope, id)
                val target = if (converted) store.converted(account.scope, remote) else store.original(account.scope, id)
                withContext(Dispatchers.Main) { book = row }
                if (!target.isFile && !row.optBoolean("_local")) {
                    LibraryWorker.connectionLock.lock()
                    try {
                        check(store.account().scope == account.scope) { "Account changed" }
                        if (!target.isFile) {
                            val http = LibraryHttp(store.account())
                            http.download(http.json("GET", "books/$remote/file" + if (converted) "?kind=converted" else "").getString("url"), target,
                                if (converted) 104857600 else row.getLong("size"), if (converted) null else row.getLong("size"), if (converted) null else row.text("hash"),
                                onProgress = { bytes, length -> received = bytes; total = length })
                        }
                    } finally { LibraryWorker.connectionLock.unlock() }
                }
                withContext(Dispatchers.Main) { file = target.takeIf { it.isFile }; loaded = true }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { failure = e.message ?: "Could not download book" }
    }
    val row = book
    when {
        !loaded -> Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            LibraryReaderToolbar(row?.text("title") ?: "Opening book", "Read", "", {}, onBack,
                onTab = {}, onSettings = {}, onContents = {}, onRefresh = {}, refreshing = false, busy = true,
                onDownload = {}, onBookmark = null, onNote = null, onFinish = null, onReset = {}, savedOffline = true)
            Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(if (failure == null) "Downloading book" else "Download paused", style = MaterialTheme.typography.titleLarge)
                Text(if (failure == null) "Saving a copy for offline reading." else failure!!)
                if (failure == null) {
                    if (total > 0) {
                        LinearProgressIndicator(progress = { (received.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        Text("${(received * 100 / total).coerceIn(0, 100)}% · ${android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, received)} of ${android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, total)}", style = MaterialTheme.typography.bodySmall)
                    } else LinearProgressIndicator(Modifier.fillMaxWidth())
                } else Button(onClick = { attempt++ }) { Text("Retry download") }
            }
        }
        row != null && !useExtracted -> LibraryDirectReader(store, account, id, row, file, revision, busy, onBack,
            onExtracted = { destination -> useExtracted = true; extractedTab = destination }, onMutation = onProgress,
            onSync = { onAction { store.uploadLocal(id); store.retry() } }, initialLocation = directLocation ?: resume?.let { runCatching { JSONObject(it) }.getOrNull() }?.takeIf { it.text("version") == "file" }?.text("location"))
        row != null -> LibraryBookScreen(store, account, row.text("id"), revision, search, busy, onBack, onAction, onError, resume, onProgress, extractedTab,
            onOriginalFile = { location -> directLocation = location; useExtracted = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryDirectReader(store: LibraryStore, account: NativeCredentials.Account, id: String, book: JSONObject, file: File?, revision: Long,
                                 busy: Boolean, onBack: () -> Unit, onExtracted: (String) -> Unit, onMutation: (JSONObject) -> Unit, onSync: () -> Unit = {}, initialLocation: String? = null) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("library-reader", android.content.Context.MODE_PRIVATE) }
    var epub by remember(file?.path) { mutableStateOf<LibraryEpub?>(null) }
    var titles by remember(file?.path) { mutableStateOf(emptyList<String>()) }
    var error by remember(file?.path) { mutableStateOf<String?>(null) }
    var loading by remember(file?.path) { mutableStateOf(file != null) }
    var state by remember { mutableStateOf(emptyReadingState()) }
    var page by rememberSaveable { mutableIntStateOf(-1) }
    var scroll by rememberSaveable { mutableDoubleStateOf(0.0) }
    var leaf by remember { mutableIntStateOf(0) }
    var leafCount by remember { mutableIntStateOf(1) }
    var turn by remember { mutableStateOf<((Int) -> Unit)?>(null) }
    var search by rememberSaveable { mutableStateOf("") }
    var contents by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var annotationsOpen by rememberSaveable { mutableStateOf(false) }
    var reset by rememberSaveable { mutableStateOf(false) }
    var localInfo by rememberSaveable { mutableStateOf(false) }
    var note by remember { mutableStateOf<JSONObject?>(null) }
    var noteText by rememberSaveable { mutableStateOf("") }
    var definition by remember { mutableStateOf<JSONObject?>(null) }
    var meaning by remember { mutableStateOf("") }
    var meaningLanguage by remember { mutableStateOf("") }
    var font by rememberSaveable { mutableStateOf(preferences.getString("reading-font", "System serif") ?: "System serif") }
    var size by rememberSaveable { mutableFloatStateOf(preferences.getFloat("font", 19f).coerceIn(14f, 32f)) }
    var line by rememberSaveable { mutableFloatStateOf(preferences.getFloat("spacing", 1.5f).coerceIn(1f, 2f)) }
    var paragraph by rememberSaveable { mutableFloatStateOf(preferences.getFloat("paragraph-spacing", .8f).coerceIn(.4f, 1.2f)) }
    var letter by rememberSaveable { mutableFloatStateOf(preferences.getFloat("letter-spacing", 0f).coerceIn(0f, .05f)) }
    val pdf = book.text("format") == "pdf"
    val local = book.optBoolean("_local")
    val view = LocalView.current
    val window = (context as? android.app.Activity)?.window
    BackHandler(onBack = onBack)
    BackHandler(fullscreen) { fullscreen = false }
    LaunchedEffect(fullscreen, settings, contents, definition, note, annotationsOpen) {
        window?.let { WindowCompat.setDecorFitsSystemWindows(it, false)
            val controller = WindowCompat.getInsetsController(it, view)
            controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (fullscreen && !settings && !contents && definition == null && note == null && !annotationsOpen) controller.hide(WindowInsetsCompat.Type.systemBars()) else controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(window) { onDispose { window?.let { WindowCompat.getInsetsController(it, view).show(WindowInsetsCompat.Type.systemBars()) } } }
    LaunchedEffect(revision) {
        state = withContext(Dispatchers.IO) { store.state(account.scope, id) }
        if (page < 0) {
            val location = initialLocation ?: state.optJSONObject("progress")?.optJSONObject("file")?.text("location") ?: ""
            val parts = location.split(':')
            page = parts.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            scroll = (parts.getOrNull(2)?.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1.0)
        }
    }
    LaunchedEffect(file?.path) {
        if (file == null) { error = "MOBI needs a one-time online conversion to EPUB. Upload this book, then open it again after processing."; return@LaunchedEffect }
        try {
            val result = withContext(Dispatchers.IO) {
                if (pdf) ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor -> PdfRenderer(descriptor).use { renderer ->
                    require(renderer.pageCount in 1..5000) { "PDF must have 1–5000 pages" }; null to List(renderer.pageCount) { "Page ${it + 1}" }
                } } else LibraryEpub(file).let { it to it.chapters.map { chapter -> chapter.title } }
            }
            epub = result.first; titles = result.second
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: "Cannot open this book" }
        finally { loading = false }
    }
    DisposableEffect(epub) { val opened = epub; onDispose { opened?.close() } }
    val index = page.coerceIn(0, titles.lastIndex.coerceAtLeast(0))
    fun target() = (if (pdf) "pdf:" else "epub:") + index
    fun savePosition(next: Int, offset: Double = 0.0) {
        if (titles.isEmpty()) return
        page = next.coerceIn(titles.indices); scroll = offset.coerceIn(0.0, 1.0)
        val location = (if (pdf) "pdf:" else "epub:") + "$page:$scroll"
        val mutation = LibraryModel.progress(state, "file", location, (if (pdf) (page + 1.0) / titles.size else (page + scroll) / titles.size).coerceIn(0.0, 1.0))
        state = LibraryModel.apply(state, mutation); onMutation(mutation)
    }
    fun annotate(kind: String, text: String = "") {
        val mutation = JSONObject().put("id", UUID.randomUUID().toString()).put("kind", kind).put("annotationId", UUID.randomUUID().toString())
            .put("version", "file").put("target", target()).put("text", text).put("baseRevision", 0).put("deleted", false)
        if (kind == "note") { note = mutation; noteText = text }
        else { state = LibraryModel.apply(state, mutation); onMutation(mutation) }
    }
    val saved = state.array("annotations").objects().filter { it.text("version") == "file" && !it.optBoolean("deleted") }
    LibraryReaderLayout(showChrome = !fullscreen, toolbar = {
        LibraryReaderToolbar(book.text("title"), "Read", search, { search = it }, onBack,
            onTab = { destination -> if (destination == "Saved passages") annotationsOpen = true else if (destination != "Read") { if (local) localInfo = true else onExtracted(if (destination == "Extracted text") "Read" else if (destination == "AI cards") "Cards" else destination) } },
            onSettings = { settings = true }, onContents = { contents = true }, onRefresh = onSync, refreshing = loading, busy = busy,
            onDownload = onSync, onBookmark = if (titles.isEmpty()) null else ({ annotate("bookmark") }), onNote = if (titles.isEmpty()) null else ({ annotate("note") }),
            onFinish = if (titles.isEmpty()) null else ({ val mutation = LibraryModel.progress(state, "file", target() + ":$scroll", 1.0, finished = true); state = LibraryModel.apply(state, mutation); onMutation(mutation) }),
            onReset = { reset = true }, savedOffline = true,
            sections = listOf("Read", "Extracted text", "AI cards", "Saved passages", "Processing", "Details"))
    }, navigation = {
        if (titles.isNotEmpty()) LibraryReadingNavigation(index, titles.size, busy,
            { turn?.invoke(-1) }, { turn?.invoke(1) }, { contents = true }, { fullscreen = true },
            canPrevious = index > 0 || leaf > 0, canNext = index < titles.lastIndex || leaf < leafCount - 1,
            pageLabel = if (!pdf && leafCount > 1) "${index + 1} / ${titles.size} · ${leaf + 1} / $leafCount" else null)
    }) {
        when {
            loading || page < 0 -> Box(Modifier.weight(1f)) { LoadingState("Opening original file…") }
            error != null -> Box(Modifier.weight(1f)) { EmptyState("Cannot open original", error!!) }
            file != null && titles.isNotEmpty() && pdf -> {
                Box(Modifier.weight(1f).fillMaxWidth()) { LibraryPdf(file, index, emptyList(), onTap = { fullscreen = !fullscreen }, onPage = { delta -> savePosition(index + delta) }, onTurnReady = { turn = it }) }
            }
            epub != null && titles.isNotEmpty() -> {
                val ink = "#%06X".format(MaterialTheme.colorScheme.onSurface.toArgb() and 0xffffff)
                val paper = "#%06X".format(MaterialTheme.colorScheme.surface.toArgb() and 0xffffff)
                LibraryEpubView(epub!!, index, font, size, line, paragraph, letter, ink, paper,
                    saved.filter { it.text("kind") == "highlight" && it.text("target") == target() }, scroll, search,
                    Modifier.weight(1f).fillMaxWidth(), onChapter = { savePosition(it) }, onPosition = { savePosition(index, it) },
                    onTap = { fullscreen = !fullscreen }, onPagination = { at, count -> leaf = at; leafCount = count },
                    onBoundary = { delta -> if (index + delta in titles.indices) savePosition(index + delta, if (delta < 0) 1.0 else 0.0) },
                    onTurnReady = { turn = it }, onSelection = { kind, range ->
                        when (kind) { "define" -> definition = range; "note" -> annotate("note", range.text("text")); else -> if (range.toString().length <= 20000) annotate("highlight", range.toString()) }
                    })
            }
            else -> Spacer(Modifier.weight(1f))
        }
    }
    if (contents) ModalBottomSheet(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { contents = false }) {
        Text("Contents", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        LazyColumn(Modifier.heightIn(max = 550.dp), state = rememberLazyListState(initialFirstVisibleItemIndex = index)) { itemsIndexed(titles) { i, title ->
            TextButton(onClick = { savePosition(i); contents = false }, modifier = Modifier.fillMaxWidth().semantics { selected = i == index },
                colors = ButtonDefaults.textButtonColors(containerColor = if (i == index) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)) { Text("${i + 1}. $title" + if (i == index) " · Current" else "") }
        } }
    }
    if (settings) ModalBottomSheet(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { settings = false }) {
        Column(Modifier.heightIn(max = 550.dp).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Reading settings", style = MaterialTheme.typography.titleLarge)
            if (pdf) Text("Original PDF layout. Open Extracted text for adjustable typography.")
            else {
                Text("Text size"); Slider(size, { size = it; preferences.edit().putFloat("font", it).apply() }, valueRange = 14f..32f)
                Text("Reading font"); LibraryChoice(font, libraryReadingFonts) { font = it; preferences.edit().putString("reading-font", it).apply() }
                Text("Line spacing"); Slider(line, { line = it; preferences.edit().putFloat("spacing", it).apply() }, valueRange = 1f..2f)
                Text("Paragraph spacing"); Slider(paragraph, { paragraph = it; preferences.edit().putFloat("paragraph-spacing", it).apply() }, valueRange = .4f..1.2f, steps = 1)
                Text("Letter spacing"); Slider(letter, { letter = it; preferences.edit().putFloat("letter-spacing", it).apply() }, valueRange = 0f..0.05f, steps = 1)
            }
        }
    }
    if (annotationsOpen) ModalBottomSheet(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { annotationsOpen = false }) {
        Text("Saved passages", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        LazyColumn(Modifier.heightIn(max = 550.dp), contentPadding = PaddingValues(16.dp)) {
            if (saved.isEmpty()) item { Text("No saved passages yet. Select EPUB text to highlight it or use Book actions to add a bookmark or note.") }
            itemsIndexed(saved) { _, annotation ->
                TextButton(onClick = { val at = annotation.text("target").substringAfter(':').toIntOrNull() ?: 0; savePosition(at); annotationsOpen = false }) {
                    Text(annotation.text("kind").replaceFirstChar { it.uppercase() } + " · " + (runCatching { JSONObject(annotation.text("text")).text("text") }.getOrNull() ?: annotation.text("text")).take(240))
                }
            }
        }
    }
    if (reset) AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { reset = false }, title = { Text("Reset reading progress?") }, text = {
        Text("Reset the original-file reading position. Extracted-text progress and saved passages are kept.")
    }, confirmButton = { TextButton(onClick = {
        page = 0; scroll = 0.0
        val mutation = LibraryModel.progress(state, "file", (if (pdf) "pdf:" else "epub:") + "0:0.0", 0.0, reset = true)
        state = LibraryModel.apply(state, mutation); onMutation(mutation); reset = false
    }) { Text("Reset") } }, dismissButton = { TextButton(onClick = { reset = false }) { Text("Cancel") } })
    if (localInfo) AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { localInfo = false }, title = { Text("Saved on this device") }, text = {
        Text("Upload this book to Library to use AI cards, extracted text and processing details. Your local original and reading changes are kept while the upload waits.")
    }, confirmButton = { TextButton(onClick = { onSync(); localInfo = false }) { Text("Sync now") } }, dismissButton = { TextButton(onClick = { localInfo = false }) { Text("Close") } })
    note?.let { mutation -> AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { note = null }, title = { Text("Note") }, text = {
        OutlinedTextField(noteText, { noteText = it }, label = { Text("Note text") })
    }, confirmButton = { TextButton(enabled = noteText.isNotBlank() && noteText.length <= 20000, onClick = {
        mutation.put("text", noteText); state = LibraryModel.apply(state, mutation); onMutation(mutation); note = null
    }) { Text("Save locally") } }, dismissButton = { TextButton(onClick = { note = null }) { Text("Cancel") } }) }
    definition?.let { selection ->
        LaunchedEffect(selection) {
            meaning = "Looking up meaning…"; meaningLanguage = ""
            val language = preferences.getString("language", "English") ?: "English"
            val result = withContext(Dispatchers.IO) {
                listOf(language, if (language == "English") "Malayalam" else "English").firstNotNullOfOrNull { candidate ->
                    runCatching { LibraryDictionary.lookup(store, account, candidate, selection.text("text")) }.getOrNull()?.let { candidate to it }
                }
            }
            meaningLanguage = result?.first ?: ""
            meaning = result?.second ?: "No dictionary meaning available for this selection."
        }
        ModalBottomSheet(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { definition = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(selection.text("text").take(150), style = MaterialTheme.typography.titleLarge)
                Text(meaning)
                if (meaningLanguage == "Malayalam") Text("Malayalam definitions: Olam · ODbL", style = MaterialTheme.typography.labelSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { definition = null }, modifier = Modifier.weight(1f)) { Text("Close") }
                    Button(enabled = selection.toString().length <= 20000, modifier = Modifier.weight(1f), onClick = { annotate("highlight", selection.toString()); definition = null }) { Text("Highlight") }
                }
            }
        }
    }
}
