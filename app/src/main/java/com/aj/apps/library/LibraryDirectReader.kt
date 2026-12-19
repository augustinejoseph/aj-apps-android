package com.aj.apps.library

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
    var useExtracted by rememberSaveable { mutableStateOf(resume?.let(::JSONObject)?.text("version")?.let { it != "file" } == true) }
    var directLocation by rememberSaveable { mutableStateOf<String?>(null) }
    var extractedTab by rememberSaveable { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    LaunchedEffect(revision) { withContext(Dispatchers.IO) {
        val row = store.book(account.scope, id)
        val position = store.state(account.scope, id).optJSONObject("progress")
        val preserveExtractedPosition = position?.optJSONObject("file") == null && !position?.optJSONObject("original")?.text("location").isNullOrBlank()
        val original = if (row?.text("format") == "mobi") store.converted(account.scope, store.remoteId(account.scope, id)) else store.original(account.scope, id)
        withContext(Dispatchers.Main) { if (!loaded && resume == null && preserveExtractedPosition) useExtracted = true
            book = row; file = original.takeIf { it.isFile }; loaded = true }
    } }
    val row = book
    when {
        !loaded -> LoadingState("Opening book…")
        row == null -> LibraryBookScreen(store, account, id, revision, search, busy, onBack, onAction, onError, resume, onProgress)
        !useExtracted && (file != null || row.optBoolean("_local")) -> LibraryDirectReader(store, account, id, row, file, revision, busy, onBack,
            onExtracted = { destination -> useExtracted = true; extractedTab = destination }, onMutation = onProgress, onSync = { onAction { store.uploadLocal(id); store.retry() } }, initialLocation = directLocation)
        else -> Column(Modifier.fillMaxSize()) {
            TextButton(enabled = !downloading && !busy, onClick = {
                if (file != null) useExtracted = false
                else {
                    downloading = true
                    onAction {
                        try {
                            val remote = store.remoteId(account.scope, id)
                            LibraryWorker.connectionLock.lock()
                            try {
                                check(store.account().scope == account.scope) { "Account changed" }
                                val http = LibraryHttp(store.account())
                                val converted = row.text("format") == "mobi"
                                val target = if (converted) store.converted(account.scope, remote) else store.original(account.scope, id)
                                http.download(http.json("GET", "books/$remote/file" + if (converted) "?kind=converted" else "").getString("url"), target,
                                    if (converted) 104857600 else row.getLong("size"), if (converted) null else row.getLong("size"), if (converted) null else row.text("hash"))
                                withContext(Dispatchers.Main) { file = target; useExtracted = false }
                            } finally { LibraryWorker.connectionLock.unlock() }
                        } finally { withContext(Dispatchers.Main) { downloading = false } }
                    }
                }
            }) { Text(if (downloading) "Saving original…" else "Read original file") }
            LibraryBookScreen(store, account, row.text("id"), revision, search, busy, onBack, onAction, onError, resume, onProgress, extractedTab, onOriginalFile = { location -> directLocation = location; useExtracted = false })
        }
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
        window?.let { val controller = WindowCompat.getInsetsController(it, view)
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
        val mutation = LibraryModel.progress(state, "file", location, ((page + scroll) / titles.size).coerceIn(0.0, 1.0))
        state = LibraryModel.apply(state, mutation); onMutation(mutation)
    }
    fun annotate(kind: String, text: String = "") {
        val mutation = JSONObject().put("id", UUID.randomUUID().toString()).put("kind", kind).put("annotationId", UUID.randomUUID().toString())
            .put("version", "file").put("target", target()).put("text", text).put("baseRevision", 0).put("deleted", false)
        if (kind == "note") { note = mutation; noteText = text }
        else { state = LibraryModel.apply(state, mutation); onMutation(mutation) }
    }
    val saved = state.array("annotations").objects().filter { it.text("version") == "file" && !it.optBoolean("deleted") }
    Column(Modifier.fillMaxSize()) {
        if (!fullscreen) LibraryReaderToolbar(book.text("title"), "Read", search, { search = it }, onBack,
            onTab = { destination -> if (destination in listOf("Notes", "Highlights")) annotationsOpen = true else if (destination != "Read") { if (local) localInfo = true else onExtracted(destination) } },
            onSettings = { settings = true }, onContents = { contents = true }, onRefresh = onSync, refreshing = loading, busy = busy,
            onDownload = onSync, onBookmark = if (titles.isEmpty()) null else ({ annotate("bookmark") }), onNote = if (titles.isEmpty()) null else ({ annotate("note") }),
            onFinish = if (titles.isEmpty()) null else ({ val mutation = LibraryModel.progress(state, "file", target() + ":$scroll", 1.0, finished = true); state = LibraryModel.apply(state, mutation); onMutation(mutation) }),
            onReset = { reset = true }, savedOffline = true)
        if (!fullscreen) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (!local) TextButton(onClick = { onExtracted("Read") }, modifier = Modifier.weight(1f)) { Text("Extracted text & AI cards") }
            else TextButton(onClick = onSync, modifier = Modifier.weight(1f)) { Text(if (book.text("status") == "Local only") "Upload to Library" else "Saved on device · upload queued") }
            TextButton(onClick = { annotationsOpen = true }) { Text("Saved passages") }
        }
        when {
            loading -> Box(Modifier.weight(1f)) { LoadingState("Opening original file…") }
            error != null -> Box(Modifier.weight(1f)) { EmptyState("Cannot open original", error!!) }
            file != null && titles.isNotEmpty() && pdf -> key(index) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { LibraryPdf(file, index, emptyList()) }
            }
            epub != null && titles.isNotEmpty() -> {
                val ink = "#%06X".format(MaterialTheme.colorScheme.onSurface.toArgb() and 0xffffff)
                val paper = "#%06X".format(MaterialTheme.colorScheme.surface.toArgb() and 0xffffff)
                LibraryEpubView(epub!!, index, font, size, line, paragraph, letter, ink, paper,
                    saved.filter { it.text("kind") == "highlight" && it.text("target") == target() }, scroll, search,
                    Modifier.weight(1f).fillMaxWidth(), onChapter = { savePosition(it) }, onPosition = { savePosition(index, it) },
                    onSelection = { kind, range ->
                        when (kind) { "define" -> definition = range; "note" -> annotate("note", range.text("text")); else -> if (range.toString().length <= 20000) annotate("highlight", range.toString()) }
                    })
            }
            else -> Spacer(Modifier.weight(1f))
        }
        if (titles.isNotEmpty()) LibraryReadingNavigation(index, titles.size, busy, { savePosition(index - 1) }, { savePosition(index + 1) }, { contents = true }, { fullscreen = !fullscreen })
    }
    if (contents) ModalBottomSheet(onDismissRequest = { contents = false }) {
        Text("Contents", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        LazyColumn(Modifier.heightIn(max = 550.dp)) { itemsIndexed(titles) { i, title ->
            TextButton(onClick = { savePosition(i); contents = false }, modifier = Modifier.fillMaxWidth()) { Text("${i + 1}. $title" + if (i == index) " · Current" else "") }
        } }
    }
    if (settings) ModalBottomSheet(onDismissRequest = { settings = false }) {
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
    if (annotationsOpen) ModalBottomSheet(onDismissRequest = { annotationsOpen = false }) {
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
    if (reset) AlertDialog(onDismissRequest = { reset = false }, title = { Text("Reset reading progress?") }, text = {
        Text("Reset the original-file reading position. Extracted-text progress and saved passages are kept.")
    }, confirmButton = { TextButton(onClick = {
        page = 0; scroll = 0.0
        val mutation = LibraryModel.progress(state, "file", (if (pdf) "pdf:" else "epub:") + "0:0.0", 0.0, reset = true)
        state = LibraryModel.apply(state, mutation); onMutation(mutation); reset = false
    }) { Text("Reset") } }, dismissButton = { TextButton(onClick = { reset = false }) { Text("Cancel") } })
    if (localInfo) AlertDialog(onDismissRequest = { localInfo = false }, title = { Text("Saved on this device") }, text = {
        Text("Upload this book to Library to use AI cards, extracted text and processing details. Your local original and reading changes are kept while the upload waits.")
    }, confirmButton = { TextButton(onClick = { onSync(); localInfo = false }) { Text("Sync now") } }, dismissButton = { TextButton(onClick = { localInfo = false }) { Text("Close") } })
    note?.let { mutation -> AlertDialog(onDismissRequest = { note = null }, title = { Text("Note") }, text = {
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
        AlertDialog(onDismissRequest = { definition = null }, title = { Text(selection.text("text").take(150)) }, text = { Column { Text(meaning); if (meaningLanguage == "Malayalam") Text("Malayalam definitions: Olam · ODbL", style = MaterialTheme.typography.labelSmall) } },
            confirmButton = { TextButton(enabled = selection.toString().length <= 20000, onClick = { annotate("highlight", selection.toString()); definition = null }) { Text("Highlight") } },
            dismissButton = { TextButton(onClick = { definition = null }) { Text("Close") } })
    }
}
