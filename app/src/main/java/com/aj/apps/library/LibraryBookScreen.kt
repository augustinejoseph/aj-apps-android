package com.aj.apps.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily
import com.aj.apps.shared.*
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryBookScreen(store: LibraryStore, account: NativeCredentials.Account, id: String, revision: Long, search: String, busy: Boolean,
                      onBack: () -> Unit, onAction: (suspend () -> Unit) -> Unit, onError: (String) -> Unit, initialResume: String? = null, onProgress: ((JSONObject) -> Unit)? = null, initialTab: String? = null, onOriginalFile: ((String) -> Unit)? = null) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("library-reader", android.content.Context.MODE_PRIVATE) }
    val resume = remember(initialResume) { initialResume?.let(::JSONObject) }
    var book by remember { mutableStateOf<JSONObject?>(null) }
    var source by remember { mutableStateOf<JSONObject?>(null) }
    var state by remember { mutableStateOf(emptyReadingState()) }
    var runs by remember { mutableStateOf(emptyList<JSONObject>()) }
    var cards by remember { mutableStateOf(emptyList<JSONObject>()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableStateOf(initialTab ?: if (resume != null && resume.text("version") !in listOf("original", "file")) "Cards" else "Read") }
    var page by rememberSaveable { mutableIntStateOf(-1) }
    var version by rememberSaveable { mutableStateOf(resume?.text("version")?.takeUnless { it in listOf("original", "file") } ?: "") }
    var focus by rememberSaveable { mutableStateOf(resume?.text("location") ?: "") }
    var original by rememberSaveable { mutableStateOf(true) }
    var font by rememberSaveable { mutableFloatStateOf(preferences.getFloat("font", 19f).coerceIn(14f, 32f)) }
    var spacing by rememberSaveable { mutableFloatStateOf(preferences.getFloat("spacing", 1.5f).coerceIn(1f, 2f)) }
    val language = preferences.getString("language", "English") ?: "English"
    var readingFont by rememberSaveable { mutableStateOf(preferences.getString("reading-font", "System serif") ?: "System serif") }
    var paragraphSpacing by rememberSaveable { mutableFloatStateOf(preferences.getFloat("paragraph-spacing", 0.8f).coerceIn(0.4f, 1.2f)) }
    var letterSpacing by rememberSaveable { mutableFloatStateOf(preferences.getFloat("letter-spacing", 0f).coerceIn(0f, 0.05f)) }
    val typeface = remember(readingFont) {
        if (readingFont in libraryReadingFonts && !readingFont.startsWith("System ")) android.graphics.Typeface.createFromAsset(context.assets, "fonts/$readingFont.ttf")
        else android.graphics.Typeface.create(if (readingFont == "System sans") "sans-serif" else "serif", android.graphics.Typeface.NORMAL)
    }
    var noteDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var noteText by rememberSaveable { mutableStateOf("") }
    var selectedPassage by rememberSaveable { mutableStateOf<String?>(null) }
    var delete by rememberSaveable { mutableStateOf(false) }
    var editMetadata by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var author by rememberSaveable { mutableStateOf("") }
    var categories by rememberSaveable { mutableStateOf("") }
    var quote by rememberSaveable { mutableStateOf<String?>(null) }
    var model by rememberSaveable { mutableStateOf("openai/gpt-oss-120b") }
    var exportConverted by rememberSaveable { mutableStateOf(false) }
    var usageExpanded by rememberSaveable { mutableStateOf(false) }
    var restoredCardVersion by remember { mutableStateOf("") }
    var toc by rememberSaveable { mutableStateOf(false) }
    var readerSettings by rememberSaveable { mutableStateOf(false) }
    var readerSearch by rememberSaveable { mutableStateOf(search) }
    var reset by rememberSaveable { mutableStateOf(false) }
    var settings by remember { mutableStateOf<JSONObject?>(null) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var pdfZoomed by remember { mutableStateOf(false) }
    val view = LocalView.current
    val window = (context as? android.app.Activity)?.window
    val immersive = fullscreen && tab == "Read" && !readerSettings && !toc && noteDraft == null && selectedPassage == null
    LaunchedEffect(immersive, window) {
        window?.let {
            WindowCompat.setDecorFitsSystemWindows(it, false)
            val controller = WindowCompat.getInsetsController(it, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (immersive) controller.hide(WindowInsetsCompat.Type.systemBars()) else controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(window) { onDispose { window?.let { WindowCompat.getInsetsController(it, view).show(WindowInsetsCompat.Type.systemBars()) } } }
    val exporter = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) onAction {
            val file = if (exportConverted) store.converted(account.scope, id) else store.original(account.scope, id)
            require(file.isFile) { "Save the book offline before exporting it" }
            context.contentResolver.openOutputStream(uri)?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: error("Could not open export destination")
        }
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    BackHandler(onBack = onBack)
    BackHandler(enabled = fullscreen && tab == "Read") { fullscreen = false }
    suspend fun cached(content: Boolean = true) = withContext(Dispatchers.IO) {
        val row = store.read(account.scope, "book:$id")?.let(::JSONObject)
        val text = source?.takeIf { it.text("version") == row?.text("sourceVersion") }
            ?: store.read(account.scope, "source:$id")?.let(::JSONObject)
        val savedState = store.state(account.scope, id)
        val savedRuns = if (content) store.read(account.scope, "runs:$id")?.let(::JSONArray)?.objects() ?: emptyList() else runs
        val savedSettings = store.read(account.scope, "settings")?.let(::JSONObject)
        val selectedVersion = version.ifBlank { row?.text("activeVersion") ?: "" }
        val savedCards = if (!content && selectedVersion == version) cards
            else if (selectedVersion.isNotBlank()) store.read(account.scope, "cards:$id:$selectedVersion")?.let(::JSONArray)?.objects() ?: emptyList() else emptyList()
        withContext(Dispatchers.Main) {
            book = row; source = text?.takeIf { it.text("version") == row?.text("sourceVersion") }; state = savedState; runs = savedRuns; settings = savedSettings
            if (version.isBlank()) version = selectedVersion
            cards = savedCards
            if (page < 0 && source != null) {
                val location = if (resume?.text("version") == "original") resume.text("location")
                    else savedState.optJSONObject("progress")?.optJSONObject("original")?.text("location")
                page = source!!.array("sections").objects().indexOfFirst { entry ->
                    entry.text("id") == location || entry.array("paragraphs").objects().any { it.text("id") == location }
                }.coerceAtLeast(0)
            }
        }
    }
    LaunchedEffect(revision) { cached(content = false) }
    LaunchedEffect(version) { if (version.isNotBlank()) cached() }
    LaunchedEffect(refreshKey) {
        loading = true; loadError = null
        cached()
        try {
            withContext(Dispatchers.IO) { LibraryWorker.connectionLock.withLock {
                check(store.credentials.account()?.scope == account.scope) { "Account changed" }
                val http = LibraryHttp(store.account())
                val currentBook = http.json("GET", "books/$id")
                store.write(account.scope, "book:$id", store.pendingMetadata(account.scope, id, currentBook))
                if (currentBook.text("sourceVersion").isNotBlank() && store.read(account.scope, "source:$id")?.let(::JSONObject)?.text("version") != currentBook.text("sourceVersion")) store.write(account.scope, "source:$id", http.json("GET", "books/$id/source"))
                store.write(account.scope, "runs:$id", http.call("GET", "books/$id/runs"))
                val active = currentBook.text("activeVersion")
                if (active.isNotBlank()) store.write(account.scope, "cards:$id:$active", http.call("GET", "books/$id/runs/$active/cards"))
                var nextState = currentBook.optJSONObject("state") ?: emptyReadingState()
                store.database.runInTransaction {
                    store.dao.operations(account.scope).filter { it.kind == "mutation" && it.book == id }.forEach { nextState = LibraryModel.apply(nextState, JSONObject(it.json)) }
                    store.write(account.scope, "state:$id", nextState)
                }
                store.refresh()
            } }
            cached()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { loadError = e.message ?: "Could not refresh. Downloaded content is available." }
        finally { loading = false }
    }
    LaunchedEffect(version) {
        if (version.isBlank()) return@LaunchedEffect
        try {
            withContext(Dispatchers.IO) { LibraryWorker.connectionLock.withLock {
                check(store.account().scope == account.scope)
                store.write(account.scope, "cards:$id:$version", LibraryHttp(store.account()).call("GET", "books/$id/runs/$version/cards"))
            } }; cached()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { if (cards.isEmpty()) loadError = e.message }
    }
    LaunchedEffect(id) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (isActive) {
            delay(1500L)
            val importing = book?.text("status") in listOf("queued", "extracting", "converting")
            val generating = runs.any { it.text("status") in listOf("queued", "running") }
            if (importing || generating) {
                val next = runs.filter { it.text("status") in listOf("queued", "running") }.mapNotNull { run ->
                    run.text("resumeAt").takeIf { it.isNotBlank() }?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
                }.minOrNull() ?: 0L
                delay(maxOf(2000L, next - System.currentTimeMillis()).coerceAtMost(60000L))
                try {
                    withContext(Dispatchers.IO) { LibraryWorker.connectionLock.withLock {
                        check(store.account().scope == account.scope)
                        if (next <= System.currentTimeMillis()) LibraryHttp(store.account()).json("POST", "books/$id/process", JSONObject())
                    } }
                    refreshKey++
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { loadError = e.message }
            }
            }
        }
    }
    val sections = source?.array("sections")?.objects() ?: emptyList()
    val section = sections.getOrNull(page.coerceAtLeast(0))
    LaunchedEffect(page, original) { pdfZoomed = false }
    val annotations = state.array("annotations").objects().filter { !it.optBoolean("deleted") }
    fun mutate(value: JSONObject) { onAction { store.mutate(id, value) } }
    fun progress(key: String, location: String, fraction: Double, completed: List<String> = emptyList(), finished: Boolean = false, clear: Boolean = false, quiet: Boolean = false) {
        val mutation = LibraryModel.progress(state, key, location, fraction, completed, finished, clear)
        if (quiet && onProgress != null) onProgress(mutation) else mutate(mutation)
    }
    fun navigate(index: Int, target: String = "") {
        if (sections.isEmpty()) return
        page = index.coerceIn(0, sections.lastIndex); focus = target
        progress("original", sections[page].text("id"), (page + 1).toDouble() / sections.size, quiet = true)
    }
    fun jump(target: String) {
        val index = sections.indexOfFirst { s -> s.text("id") == target || s.array("paragraphs").objects().any { it.text("id") == target } }
        if (index >= 0) { tab = "Read"; readerSearch = ""; navigate(index, target) } else onError("This passage is not available in the downloaded source version.")
    }
    fun annotate(kind: String, target: String, annotationVersion: String, text: String = "") {
        val value = JSONObject().put("id", UUID.randomUUID().toString()).put("kind", kind).put("annotationId", UUID.randomUUID().toString())
            .put("version", annotationVersion).put("target", target).put("text", text).put("baseRevision", 0).put("deleted", false)
        if (kind == "note") { noteDraft = value.toString(); noteText = text } else mutate(value)
    }
    fun command(action: String, body: JSONObject = JSONObject()) { onAction { store.command(id, "POST", "books/$id/$action", body) } }
    LibraryReaderLayout(overlay = tab == "Read", showChrome = !fullscreen || tab != "Read", toolbar = {
        LibraryReaderToolbar(
            title = book?.text("title") ?: "Opening book…", tab = tab, search = readerSearch,
            onSearch = { readerSearch = it }, onBack = onBack, onTab = { tab = it },
            onSettings = { readerSettings = true }, onContents = { toc = true },
            onRefresh = { refreshKey++ }, refreshing = loading, busy = busy || book == null,
            onDownload = { onAction { store.download(id) } },
            onBookmark = section?.let { { annotate("bookmark", it.text("id"), "original") } },
            onNote = section?.let { { annotate("note", it.text("id"), "original") } },
            onFinish = section?.let { { progress("original", it.text("id"), 1.0, finished = true) } },
            onReset = { reset = true },
        )
    }, navigation = {
        if (tab == "Read" && section != null) {
            LibraryReadingNavigation(
                page = page.coerceAtLeast(0), count = sections.size, busy = busy,
                onPrevious = { navigate(page - 1) }, onNext = { navigate(page + 1) }, onContents = { toc = true },
                onFullscreen = { fullscreen = true },
            )
        }
    }) {
        if (book == null && loading) { LoadingState("Loading book…"); return@LibraryReaderLayout }
        if (book == null) { EmptyState("Book unavailable", loadError ?: "Sync your library and try again.") { TextButton(onClick = { refreshKey++ }) { Text("Retry") } }; return@LibraryReaderLayout }
        loadError?.takeIf { (!fullscreen || tab != "Read") && (source == null || refreshKey > 0 || tab != "Read") }?.let { message ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (source != null) "Couldn’t refresh. Showing saved content." else message,
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { refreshKey++ }, enabled = !loading) { Text("Retry") }
            }
        }
        val listState = remember(tab, if (tab == "Read") page else version) { androidx.compose.foundation.lazy.LazyListState() }
        LaunchedEffect(page, tab, focus) {
            if (tab == "Read") {
                val paragraph = libraryReaderParagraphs(sections, page).indexOfFirst { it.text("id") == focus }
                if (paragraph >= 0) listState.scrollToItem(paragraph + if (libraryShowChapter(sections, page)) 1 else 0)
            }
        }
        LaunchedEffect(tab, version, cards.toString(), focus) {
            if (tab == "Cards" && cards.isNotEmpty() && (restoredCardVersion != version || focus.isNotBlank())) {
                val location = focus.ifBlank { state.optJSONObject("progress")?.optJSONObject(version)?.text("location") ?: "" }
                var index = 2
                for (group in cards) {
                    if (group.text("bookSummary").isNotBlank()) index++
                    if (group.text("summary").isNotBlank()) index++
                    val found = group.array("cards").objects().indexOfFirst { it.text("id") == location }
                    if (found >= 0) { listState.scrollToItem(index + found); break }
                    index += group.array("cards").length() + group.array("gaps").length()
                }
                restoredCardVersion = version
            }
        }
        LazyColumn(Modifier.weight(1f).testTag("Reader content").libraryReaderGestures(
            enabled = tab == "Read" && section != null, swipeEnabled = !pdfZoomed,
            canPrevious = !busy && page > 0, canNext = !busy && page < sections.lastIndex,
            onPrevious = { if (!busy && page > 0) navigate(page - 1) },
            onNext = { if (!busy && page < sections.lastIndex) navigate(page + 1) },
            onToggle = { fullscreen = !fullscreen },
        ), state = listState, contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(if (tab == "Read") 0.dp else 12.dp)) {
            if (tab != "Read") item { Text(book!!.text("title"), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif)) }
            when (tab) {
                "Read" -> {
                    if (readerSearch.isNotBlank()) {
                        val matches = sections.asSequence().flatMap { entry -> entry.array("paragraphs").objects().asSequence().map { entry to it } }
                            .filter { (_, paragraph) -> paragraph.text("text").contains(readerSearch, true) }.take(100).toList()
                        item { Text("Search in book", style = MaterialTheme.typography.titleMedium) }
                        if (matches.isEmpty()) item { Text("No passages match this search.") }
                        items(matches, key = { "match:${it.second.text("id")}" }) { (entry, paragraph) ->
                            OutlinedCard(onClick = { jump(paragraph.text("id")) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) { Text(entry.text("chapter"), style = MaterialTheme.typography.labelMedium); Text(paragraph.text("text").take(240)) }
                            }
                        }
                    }
                    if (section == null) item {
                        when {
                            loading -> LoadingState("Loading book content…")
                            book!!.text("status") == "ready" -> EmptyState("Content unavailable", "Connect to load this book, then save it for offline reading.") {
                                TextButton(onClick = { refreshKey++ }) { Text("Try again") }
                            }
                            else -> EmptyState("The source is not ready", "Finish extraction online, then save this book for offline reading.") {
                                TextButton(onClick = { tab = "Processing" }) { Text("Open processing") }
                            }
                        }
                    }
                    else {
                        if (libraryShowChapter(sections, page)) item {
                            Text(section.text("chapter"), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif))
                        }
                        val originalFile = store.original(account.scope, id)
                        if (original && book!!.text("format") == "pdf" && originalFile.isFile) item {
                            LibraryPdf(originalFile, section.optInt("page", 1) - 1, section.array("paragraphs").objects().filter { it.text("id") == focus }, onZoom = { pdfZoomed = it })
                        } else {
                            if (original && book!!.text("format") == "pdf") item { Text("Save offline to view the original PDF layout. Extracted text is available below.") }
                            val paragraphs = libraryReaderParagraphs(sections, page).filter { readerSearch.isBlank() || it.text("text").contains(readerSearch, true) }
                            items(paragraphs, key = { it.text("id") }) { paragraph ->
                                LibraryParagraph(paragraph, font, spacing, annotations.filter { it.text("version") == "original" && it.text("target") == paragraph.text("id") }, focus == paragraph.text("id"), typeface, paragraphSpacing, letterSpacing) { kind, start, end, text ->
                                    when (kind) {
                                        "define", "selection" -> selectedPassage = JSONObject().put("target", paragraph.text("id")).put("start", start).put("end", end).put("text", text).toString()
                                        "highlight" -> annotate(kind, paragraph.text("id"), "original", JSONObject().put("start", start).put("end", end).put("text", text).toString())
                                        else -> annotate(kind, paragraph.text("id"), "original", text)
                                    }
                                }
                            }
                        }
                        items(section.array("warnings").strings()) { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                "Cards" -> {
                    val versionLabels = runs.mapIndexed { index, run -> "Version ${runs.size - index} · ${run.text("model").substringAfter('/')} · ${run.text("createdAt").take(10)} · ${run.text("status")}" }
                    item { LibraryChoice(runs.firstOrNull { it.text("id") == version }?.let { "${it.text("createdAt").take(10)} · ${it.text("status")}" } ?: "Choose a version",
                        versionLabels) { label -> version = runs[versionLabels.indexOf(label)].text("id") } }
                    if (version.isBlank() || cards.isEmpty()) item { EmptyState("No cards available", "Generate cards in Processing, select a version, or refresh an unfinished preview.") }
                    cards.forEach { group ->
                        if (group.text("bookSummary").isNotBlank()) item { Text("Book summary", style = MaterialTheme.typography.titleLarge); Text(group.text("bookSummary")) }
                        if (group.text("summary").isNotBlank()) item { Text("Chapter summary", style = MaterialTheme.typography.titleMedium); Text(group.text("summary")) }
                        items(group.array("cards").objects().filter { readerSearch.isBlank() || it.toString().contains(readerSearch, true) }, key = { it.text("id") }) { card ->
                            OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(card.text("title"), style = MaterialTheme.typography.titleLarge); Text(card.text("idea"))
                                listOf("arguments", "examples", "caveats").forEach { field -> if (card.array(field).length() > 0) {
                                    Text(field.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall)
                                    card.array(field).strings().forEach { Text("• $it") }
                                } }
                                card.array("sources").strings().forEachIndexed { index, target -> TextButton(onClick = { jump(target) }) { Text("View source passage ${index + 1}") } }
                                Row { TextButton(enabled = !busy, onClick = { annotate("note", card.text("id"), version) }) { Text("Note") }
                                    TextButton(enabled = !busy, onClick = { annotate("bookmark", card.text("id"), version) }) { Text("Bookmark") } }
                                TextButton(enabled = !busy, onClick = {
                                    val total = cards.sumOf { it.array("cards").length() }.coerceAtLeast(1)
                                    val done = state.optJSONObject("progress")?.optJSONObject(version)?.array("completed")?.strings() ?: emptyList()
                                    progress(version, card.text("id"), (done + card.text("id")).distinct().size.toDouble() / total, listOf(card.text("id")))
                                }) { Text(if (state.optJSONObject("progress")?.optJSONObject(version)?.array("completed")?.strings()?.contains(card.text("id")) == true) "Completed" else "Mark completed") }
                            } }
                        }
                        items(group.array("gaps").strings()) { Text("Coverage: $it", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    if (version.isNotBlank()) item { TextButton(enabled = !busy, onClick = { reset = true }) { Text("Reset card progress") } }
                }
                "Notes", "Highlights" -> {
                    val visible = annotations.filter { (tab != "Highlights" || it.text("kind") == "highlight") && (readerSearch.isBlank() || it.text("text").contains(readerSearch, true)) }
                    if (visible.isEmpty()) item { EmptyState("No ${tab.lowercase()} yet", "Select text in the reader, or add a note or bookmark to a passage or card.") }
                    items(visible, key = { it.text("id") }) { annotation -> OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                        Text(annotation.text("kind").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
                        Text(if (annotation.text("kind") == "highlight") runCatching { JSONObject(annotation.text("text")).text("text") }.getOrDefault(annotation.text("text")) else annotation.text("text"))
                        if (annotation.text("conflictOf").isNotBlank()) Text("Conflicting edit retained", style = MaterialTheme.typography.labelSmall)
                        Row {
                            TextButton(onClick = {
                                if (annotation.text("version") == "file") onOriginalFile?.invoke(annotation.text("target"))
                                else if (annotation.text("version") == "original") jump(annotation.text("target"))
                                else { version = annotation.text("version"); tab = "Cards"; focus = annotation.text("target") }
                            }) { Text("Open source") }
                            if (annotation.text("kind") == "note") TextButton(enabled = !busy, onClick = {
                                noteDraft = JSONObject().put("id", UUID.randomUUID().toString()).put("kind", "note").put("annotationId", annotation.text("id"))
                                    .put("version", annotation.text("version")).put("target", annotation.text("target")).put("baseRevision", annotation.optInt("revision")).put("deleted", false).toString()
                                noteText = annotation.text("text")
                            }) { Text("Edit") }
                            TextButton(enabled = !busy, onClick = { mutate(JSONObject().put("id", UUID.randomUUID().toString()).put("kind", annotation.text("kind"))
                                .put("annotationId", annotation.text("id")).put("version", annotation.text("version")).put("target", annotation.text("target"))
                                .put("baseRevision", annotation.optInt("revision")).put("text", annotation.text("text")).put("deleted", true)) }) { Text("Remove") }
                        }
                    } } }
                }
                "Processing" -> {
                    item { Text("Import: ${book!!.text("status")} · ${book!!.optInt("extractedPages")} / ${book!!.optInt("pageCount")} pages")
                        if (book!!.text("error").isNotBlank()) Text(book!!.text("error"), color = MaterialTheme.colorScheme.error)
                        Row {
                            if (book!!.text("status") in listOf("failed", "cancelled")) TextButton(enabled = !busy, onClick = { command("retry-import") }) { Text("Retry import") }
                            if (book!!.text("status") in listOf("queued", "extracting", "converting")) TextButton(enabled = !busy, onClick = { command("cancel-import") }) { Text("Cancel import") }
                            TextButton(enabled = !busy, onClick = { onAction { LibraryWorker.connectionLock.withLock { LibraryHttp(store.account()).json("POST", "books/$id/process", JSONObject()) }; refreshKey++ } }) { Text("Continue processing") }
                        }
                    }
                    item { Text("New AI version", style = MaterialTheme.typography.titleLarge)
                        LibraryChoice(model, listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b")) { model = it }
                        Button(enabled = !busy && book!!.text("status") == "ready" && settings?.optBoolean("aiEnabled", true) != false, onClick = {
                            onAction { val result = LibraryHttp(store.account()).json("POST", "books/$id/estimate", JSONObject().put("model", model)); withContext(Dispatchers.Main) { quote = result.put("nativeRunId", UUID.randomUUID().toString()).toString() } }
                        }) { Text("Review estimate") }
                        Text("Generation starts only after confirmation. Keep this book open to advance AI work; quota pauses resume automatically. Existing versions stay available.", style = MaterialTheme.typography.bodySmall)
                    }
                    item { Text("Source coverage", style = MaterialTheme.typography.titleLarge); Text("A processing checklist; inspect the original for diagrams, tables and unsupported content.") }
                    items(sections, key = { "coverage:${it.text("id")}" }) { entry ->
                        TextButton(onClick = { tab = "Read"; navigate(sections.indexOf(entry)) }) {
                            Text("${entry.text("chapter")} · ${if (entry.array("paragraphs").objects().any { it.text("text").isNotBlank() }) "Text extracted" else "No usable text"}" + if (entry.array("warnings").length() > 0) " · Inspect source" else "")
                        }
                    }
                    items(runs, key = { it.text("id") }) { run -> OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${run.text("model")} · ${run.text("status")}", style = MaterialTheme.typography.titleMedium)
                        Text("${run.optInt("completed")} / ${run.optInt("total")} card passages")
                        if (run.text("resumeAt").isNotBlank()) Text("Quota pause until ${run.text("resumeAt")}")
                        if (run.text("error").isNotBlank()) Text(run.text("error"), color = MaterialTheme.colorScheme.error)
                        val attempts = run.array("attempts").objects()
                        val input = attempts.sumOf { it.optLong("input") }; val output = attempts.sumOf { it.optLong("output") }
                        Text("Recorded: $input input · $output output tokens · ${attempts.size} attempts\n${attempts.count { it.isNull("input") || it.isNull("output") }} attempts with unavailable usage")
                        Text("Recorded API cost: ${attempts.sumOf { it.text("cost").toDoubleOrNull() ?: 0.0 }} · ${attempts.count { it.isNull("cost") }} attempts with unavailable cost")
                        TextButton(onClick = { usageExpanded = !usageExpanded }) { Text(if (usageExpanded) "Hide usage by section" else "Usage by section") }
                        if (usageExpanded) attempts.groupBy { it.text("taskKey").ifBlank { "legacy:${it.optInt("part")}" } }.values.forEach { group ->
                            Text("${group.first().text("sectionTitle").ifBlank { "Passage / summary ${group.first().optInt("part") + 1}" }}\n${group.sumOf { it.optLong("input") }} input · ${group.sumOf { it.optLong("output") }} output · ${group.size} attempts", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(onClick = { version = run.text("id"); tab = "Cards" }) { Text("Preview cards") }
                            if (run.text("status") == "done") TextButton(enabled = !busy, onClick = { command("runs/${run.text("id")}/activate"); version = run.text("id") }) { Text(if (book!!.text("activeVersion") == run.text("id")) "Selected" else "Select version") }
                            if (run.text("status") in listOf("queued", "running")) TextButton(enabled = !busy, onClick = { command("runs/${run.text("id")}/cancel") }) { Text("Cancel") }
                            if (run.text("status") == "failed") TextButton(enabled = !busy, onClick = { command("runs/${run.text("id")}/retry") }) { Text("Retry") }
                        }
                    } } }
                }
                "Details" -> {
                    item { Text("${book!!.text("author")}\n${book!!.text("format").uppercase()} · ${book!!.optInt("pageCount")} pages · ${book!!.optLong("size") / 1024} KiB")
                        Text(book!!.array("categories").strings().joinToString(" · "))
                        TextButton(onClick = { title = book!!.text("title"); author = book!!.text("author"); categories = book!!.array("categories").strings().joinToString(", "); editMetadata = true }) { Text("Edit details") }
                        Text("Suggested categories: ${book!!.array("suggestions").strings().joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                    }
                    items(book!!.array("sourceWarnings").strings()) { Text(it) }
                    item { TextButton(enabled = !busy, onClick = { onAction { store.download(id) } }) { Text("Download original, source and selected cards") }
                        TextButton(enabled = !busy, onClick = {
                            exportConverted = false
                            exporter.launch(book!!.text("title").replace(Regex("[\\/\\\\]"), "_") + "." + book!!.text("format"))
                        }) { Text("Export original") }
                        if (book!!.text("format") == "mobi") {
                            Text("The download also saves the converted EPUB.")
                            TextButton(enabled = !busy, onClick = { exportConverted = true; exporter.launch("${book!!.text("title")}.epub") }) { Text("Export converted EPUB") }
                        }
                        TextButton(enabled = !busy, onClick = { delete = true }) { Text("Delete book") } }
                }
            }
        }
    }
    if (readerSettings) ModalBottomSheet(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { readerSettings = false }) {
        Column(Modifier.fillMaxWidth().heightIn(max = 550.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Reading settings", style = MaterialTheme.typography.titleLarge)
            if (book?.text("format") == "pdf") Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Original PDF layout", Modifier.weight(1f))
                Switch(original, { original = it })
            }
            if (!original || book?.text("format") != "pdf") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Text size"); Text("${font.toInt()}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(font, { font = it; preferences.edit().putFloat("font", it).apply() }, valueRange = 14f..32f)
                Text("Reading font")
                LibraryChoice(readingFont, libraryReadingFonts) { readingFont = it; preferences.edit().putString("reading-font", it).apply() }
                Text("Line spacing")
                Slider(spacing, { spacing = it; preferences.edit().putFloat("spacing", it).apply() }, valueRange = 1f..2f)
                Text("Paragraph spacing")
                Slider(paragraphSpacing, { paragraphSpacing = it; preferences.edit().putFloat("paragraph-spacing", it).apply() }, valueRange = 0.4f..1.2f, steps = 1)
                Text("Letter spacing")
                Slider(letterSpacing, { letterSpacing = it; preferences.edit().putFloat("letter-spacing", it).apply() }, valueRange = 0f..0.05f, steps = 1)
            }
        }
    }
    if (toc) ModalBottomSheet(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { toc = false }) {
        Text("Contents", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
        val entries = libraryContents(sections)
        val currentKey = section?.let(::libraryChapterKey)
        val current = entries.indexOfFirst { it == page || !currentKey.isNullOrBlank() && libraryChapterKey(sections[it]) == currentKey }.coerceAtLeast(0)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 550.dp), state = rememberLazyListState(initialFirstVisibleItemIndex = current), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            items(entries, key = { sections[it].text("id") }) { index ->
                val s = sections[index]
                val isCurrent = index == entries.getOrNull(current)
                TextButton(enabled = !busy, onClick = { toc = false; tab = "Read"; navigate(index) }, modifier = Modifier.fillMaxWidth().semantics { selected = isCurrent },
                    colors = ButtonDefaults.textButtonColors(containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("${index + 1}", style = MaterialTheme.typography.labelLarge)
                        Text(s.text("chapter").ifBlank { "Section ${index + 1}" }, Modifier.weight(1f))
                        if (isCurrent) Text("Current", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
    if (reset) AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { reset = false }, title = { Text("Reset reading progress?") }, text = { Text("Reset the reading position and completed cards for this version. Previously saved progress on older devices will be ignored.") }, confirmButton = {
        TextButton(enabled = !busy, onClick = { val key = if (tab == "Cards") version else "original"; progress(key, if (key == "original") sections.firstOrNull()?.text("id") ?: "p1" else "", 0.0, clear = true); page = 0; reset = false }) { Text("Reset") }
    }, dismissButton = { TextButton(onClick = { reset = false }) { Text("Cancel") } })
    noteDraft?.let { draft -> AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { if (!busy) noteDraft = null }, title = { Text("Note") }, text = {
        OutlinedTextField(noteText, { noteText = it }, label = { Text("Note text") }, modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp), enabled = !busy)
    }, confirmButton = { TextButton(enabled = !busy && noteText.isNotBlank() && noteText.length <= 20000, onClick = {
        onAction { store.mutate(id, JSONObject(draft).put("text", noteText)); withContext(Dispatchers.Main) { noteDraft = null } }
    }) { Text("Save locally") } }, dismissButton = { TextButton(enabled = !busy, onClick = { noteDraft = null }) { Text("Cancel") } }) }
    if (editMetadata) AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { if (!busy) editMetadata = false }, title = { Text("Book details") }, text = { Column {
        OutlinedTextField(title, { title = it }, enabled = !busy, label = { Text("Title") }); OutlinedTextField(author, { author = it }, enabled = !busy, label = { Text("Author") }); OutlinedTextField(categories, { categories = it }, enabled = !busy, label = { Text("Categories, separated by commas") })
    } }, confirmButton = { TextButton(enabled = !busy && title.isNotBlank(), onClick = { onAction {
        store.command(id, "PATCH", "books/$id", JSONObject().put("title", title.trim()).put("author", author.trim()).put("categories", JSONArray(categories.split(',').map { it.trim() }.filter { it.isNotBlank() }.distinct())))
        withContext(Dispatchers.Main) { editMetadata = false }
    } }) { Text("Save") } }, dismissButton = { TextButton(enabled = !busy, onClick = { editMetadata = false }) { Text("Cancel") } })
    if (delete) AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { delete = false }, title = { Text("Permanently delete this book?") }, text = { Text("The original, extracted content, cards, notes, progress and usage history will be removed from Library. This cannot be undone.") }, confirmButton = {
        TextButton(enabled = !busy, onClick = { onAction { store.command(id, "DELETE", "books/$id"); withContext(Dispatchers.Main) { delete = false; onBack() } } }) { Text("Delete permanently") }
    }, dismissButton = { TextButton(onClick = { delete = false }) { Text("Cancel") } })
    quote?.let { raw -> val estimate = JSONObject(raw)
        AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { if (!busy) quote = null }, title = { Text("Confirm AI generation") }, text = {
            Text("Model: ${estimate.text("model")}\nEstimated tokens: ${estimate.getJSONObject("estimate").optLong("input")} input · ${estimate.getJSONObject("estimate").optLong("output")} output\nEstimated API cost: ${estimate.getJSONObject("estimate").optDouble("cost")}\nInfrastructure charges are separate. Retries may consume additional tokens. Estimate expires in 15 minutes.")
        }, confirmButton = { TextButton(enabled = !busy, onClick = { onAction {
            store.command(id, "POST", "books/$id/runs", JSONObject().put("id", estimate.getString("nativeRunId")).put("token", estimate.getString("token")))
            withContext(Dispatchers.Main) { quote = null }
        } }) { Text("Confirm and generate") } }, dismissButton = { TextButton(enabled = !busy, onClick = { quote = null }) { Text("Cancel") } })
    }
    selectedPassage?.let { raw ->
        val selection = remember(raw) { JSONObject(raw) }
        val text = selection.text("text")
        var meanings by remember(raw) { mutableStateOf(emptyMap<String, String>()) }
        var looking by remember(raw) { mutableStateOf(text.length <= 150) }
        var lookupFailed by remember(raw) { mutableStateOf(false) }
        var chosen by remember(raw) { mutableStateOf<String?>(null) }
        LaunchedEffect(raw, language) {
            meanings = emptyMap(); looking = text.length <= 150; lookupFailed = false
            if (text.length <= 150) for (candidate in listOf(language, if (language == "English") "Malayalam" else "English")) {
                ensureActive()
                try {
                    val meaning = withContext(Dispatchers.IO) { LibraryDictionary.lookup(store, account, candidate, text) }
                    if (meaning != null) meanings = meanings + (candidate to meaning)
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { lookupFailed = true }
            }
            looking = false
        }
        val activeLanguage = chosen ?: language.takeIf { meanings.containsKey(it) } ?: meanings.keys.firstOrNull() ?: language
        ModalBottomSheet(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { selectedPassage = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Selected text", style = MaterialTheme.typography.titleLarge)
                Text(text, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("English", "Malayalam").forEach { candidate ->
                        FilterChip(selected = activeLanguage == candidate, onClick = { chosen = candidate }, enabled = meanings.containsKey(candidate), label = { Text(if (candidate == "Malayalam") "മലയാളം" else candidate) })
                    }
                }
                val meaning = meanings[activeLanguage]
                if (meaning != null) Text(meaning)
                else if (looking) LoadingState("Looking up meaning…")
                else Text(if (lookupFailed) "Dictionary could not be opened. You can still highlight this selection." else "No dictionary meaning available for this selection. You can still highlight it.")
                if (meaning != null && activeLanguage == "Malayalam") Text("Malayalam definitions: Olam · ODbL", style = MaterialTheme.typography.labelSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(modifier = Modifier.weight(1f), enabled = !busy && raw.length <= 20000, onClick = { annotate("highlight", selection.text("target"), "original", JSONObject().put("start", selection.getInt("start")).put("end", selection.getInt("end")).put("text", text).toString()); selectedPassage = null }) { Text("Highlight") }
                    OutlinedButton(modifier = Modifier.weight(1f), onClick = { selectedPassage = null }) { Text("Close") }
                }
            }
        }
    }
}
