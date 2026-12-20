package com.aj.apps.journal

import com.aj.apps.shared.NativeCredentials
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.aj.apps.*
import com.aj.apps.shared.AppearanceStore
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.work.WorkManager
import com.aj.apps.shared.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
open class JournalActivity : ComponentActivity() {
    private lateinit var store: JournalStore
    private lateinit var credentials: NativeCredentials
    private var account by mutableStateOf<NativeCredentials.Account?>(null)
    private var error by mutableStateOf<String?>(null)
    private var player: MediaPlayer? = null
    private var playbackFocus: android.media.AudioFocusRequest? = null
    private fun requestPlaybackFocus() {
        val manager = getSystemService(android.media.AudioManager::class.java)
        playbackFocus = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener({ change -> if (change != android.media.AudioManager.AUDIOFOCUS_GAIN) stopPlayback() }, android.os.Handler(mainLooper)).build()
        check(manager.requestAudioFocus(playbackFocus!!) == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { "Audio playback focus is unavailable" }
    }
    private var playbackJob: Job? = null
    private var playbackFile: File? = null
    private var requestedModule by mutableStateOf<String?>(null)
    private var selected by mutableStateOf<String?>(null)
    private var busy by mutableStateOf(false)
    private var restoring by mutableStateOf(true)
    private var signingIn by mutableStateOf(false)
    private var exchanging = false
    private var authLeftApp = false
    private var restoreJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        credentials = NativeCredentials(this)
        store = JournalStore.get(this)
        handleCallback(intent)
        if (!exchanging) restoreAccount(sync = true)
        setContent {
            val records by store.records.collectAsStateWithLifecycle()
            val knownTags by store.tags.collectAsStateWithLifecycle()
            val syncStatus by store.status.collectAsStateWithLifecycle()
            var moduleName by rememberSaveable { mutableStateOf(intent.getStringExtra("module")?.takeIf { it in listOf("Notes", "Health") } ?: AppModule.Journal.name) }
            LaunchedEffect(requestedModule) { requestedModule?.let { moduleName = it } }
            val module = AppModule.valueOf(moduleName)
            var apps by rememberSaveable { mutableStateOf(false) }
            var signInHelp by rememberSaveable { mutableStateOf(false) }
            val appearanceStore = remember { AppearanceStore(this) }
            val uiScope = rememberCoroutineScope()
            val syncing by store.syncing.collectAsStateWithLifecycle()
            var code by rememberSaveable { mutableStateOf("") }
            var showSearch by rememberSaveable { mutableStateOf(false) }
            var selectedPhoto by rememberSaveable { mutableStateOf<String?>(null) }
            var photoOrder by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
            var tagFilter by rememberSaveable { mutableStateOf("") }
            var photoUris by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
            var editorDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
            var search by rememberSaveable { mutableStateOf("") }
            var date by rememberSaveable { mutableStateOf("") }
            var tab by rememberSaveable { mutableStateOf(intent.getStringExtra("tab")?.takeIf { it in listOf("Journal", "Photos", "Calendar", "Queue", "Trash") } ?: "Photos") }
            var more by rememberSaveable { mutableStateOf(false) }
            var create by rememberSaveable { mutableStateOf(intent.getBooleanExtra("create", false)) }
            var editorId by rememberSaveable { mutableStateOf<String?>(null) }
            var editorJson by rememberSaveable { mutableStateOf("{}") }
            var title by rememberSaveable { mutableStateOf("") }
            var body by rememberSaveable { mutableStateOf("") }
            var tags by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
            var signOut by remember { mutableStateOf(false) }
            var discardOnSignOut by remember { mutableStateOf(false) }
            var deleteId by remember { mutableStateOf<String?>(null) }
            var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
            fun edit(value: JSONObject) {
                photoUris = arrayListOf()
                photoOrder = ArrayList(journalOrderedPhotos(value).map { it.getString("id") })
                editorDate = runCatching { Instant.parse(value.getString("createdAt")).atZone(ZoneId.systemDefault()).toLocalDate().toString() }.getOrDefault(LocalDate.now().toString())
                editorId = value.getString("id"); editorJson = value.toString()
                title = value.optString("title"); body = value.optString("body")
                tags = ArrayList(value.optJSONArray("tags")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList())
            }
            fun edited() = JSONObject(editorJson).put("title", title).put("body", body).put("tags", JSONArray(uniqueJournalTags(tags))).put("photoOrder", JSONArray(photoOrder.filter { id -> journalOrderedPhotos(JSONObject(editorJson)).any { it.getString("id") == id } }))
            fun saveEditor(publish: Boolean) {
                val value = edited()
                val uris = photoUris.map(Uri::parse)
                val day = editorDate
                val order = photoOrder.toList()
                if (!journalEditorChanged(JSONObject(editorJson), value, day, photoUris) && (!publish || !JSONObject(editorJson).optBoolean("_draft"))) { editorId = null; return }
                if (!publish && title.isBlank() && body.isBlank() && uris.isEmpty() && (value.optJSONArray("media")?.length() ?: 0) == 0) { editorId = null; return }
                action(onSuccess = { editorId = null; photoUris = arrayListOf() }) {
                    val original = Instant.parse(value.getString("createdAt")).atZone(ZoneId.systemDefault()).toLocalDate()
                    val chosen = LocalDate.parse(day)
                    if (chosen != original) value.put("createdAt", chosen.atStartOfDay(ZoneId.systemDefault()).toInstant().toString())
                    require(!publish || value.optString("kind") != "text" || value.optString("body").isNotBlank()) { "Write something before saving" }
                    if (uris.isNotEmpty()) {
                        store.draft(value)
                        store.importPhotos(uris, value.optString("title"), value.optString("body"), value.getString("id"), publish, order)
                    } else if (publish) store.save(value.put("_draft", false)) else store.draft(value)
                }
            }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
                uris.forEach { uri ->
                    try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) { }
                }
                photoUris = ArrayList((photoUris + uris.map { it.toString() }).distinct().take(20))
                photoOrder = ArrayList((photoOrder + photoUris).distinct())
            }
            val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
                val path = cameraPath
                if (path != null && success) {
                    val uri = androidx.core.content.FileProvider.getUriForFile(this@JournalActivity, "$packageName.journal.files", File(path))
                    photoUris = ArrayList((photoUris + uri.toString()).take(20))
                    photoOrder = ArrayList((photoOrder + photoUris).distinct())
                } else path?.let { File(it).delete() }
                cameraPath = null
            }
            fun takePhoto() {
                try {
                    val directory = File(cacheDir, "journal-camera").apply { check(isDirectory || mkdirs()) }
                    val file = File.createTempFile("capture-", ".jpg", directory)
                    cameraPath = file.path
                    camera.launch(androidx.core.content.FileProvider.getUriForFile(this@JournalActivity, "$packageName.journal.files", file))
                } catch (e: Exception) { error = "Could not open the camera: ${e.message}" }
            }
            val searchRows = remember(records, account?.scope) { journalSearchRows(records.filter { it.owner == account?.scope }) }
            val filteredRows = remember(searchRows, search, tagFilter, tab, date) {
                val query = journalTagKey(search)
                val tag = journalTagKey(tagFilter)
                searchRows.filter { row ->
                    (if (tab == "Trash") row.entry.optBoolean("deleted") else !row.entry.optBoolean("deleted")) &&
                        row.text.contains(query) && (tag.isEmpty() || tag in row.tags) &&
                        (tab != "Photos" || row.hasPhotos) &&
                        (tab != "Queue" || row.record.status != "Synchronized" && row.record.status != "Available offline") &&
                        (tab != "Calendar" || date.isBlank() || row.day == date)
                }
            }
            AppTheme { appearance ->
                if (apps) AppsSheet(module, appearance,
                    onSelect = {
                        if (it == AppModule.Library) startActivity(Intent(this@JournalActivity, com.aj.apps.library.LibraryActivity::class.java))
                        else moduleName = it.name
                        apps = false
                    },
                    onAppearance = { value -> uiScope.launch {
                        try { appearanceStore.set(value) } catch (_: java.io.IOException) { error = "Your appearance preference could not be saved." }
                    } }, onDismiss = { apps = false }, accountEmail = account?.email,
                    onSignOut = {
                        apps = false
                        moduleName = AppModule.Journal.name
                        if (CaptureService.active.value) error = "Stop recording before signing out."
                        else signOut = true
                    })
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    AppHeader(module.title, onApps = { apps = true },
                        syncEnabled = module == AppModule.Journal && account != null && !restoring && !syncing,
                        syncing = module == AppModule.Journal && syncing,
                        onSync = { account?.let { store.enqueue(it.scope) } },
                        onSearch = if (module == AppModule.Journal && account != null) ({ showSearch = true }) else null,
                        searchExpanded = showSearch && module == AppModule.Journal, searchQuery = search,
                        onQueryChange = { search = it }, onCloseSearch = { showSearch = false; search = "" })
                    HorizontalDivider()
                    if (!module.available) {
                        EmptyState("${module.title} is unavailable", "This app is not available on Android yet. Your existing data is unchanged.", Modifier.weight(1f)) {
                            TextButton(onClick = { moduleName = AppModule.Journal.name }) { Text("Go to Journal") }
                        }
                    } else if (restoring) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { LoadingState("Opening your journal…") }
                    } else Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyVerticalGrid(columns = if (tab == "Photos") GridCells.Adaptive(110.dp) else GridCells.Fixed(1), horizontalArrangement = Arrangement.spacedBy(if (tab == "Photos") 3.dp else 12.dp), contentPadding = PaddingValues(start = if (tab == "Photos") 3.dp else 20.dp, end = if (tab == "Photos") 3.dp else 20.dp, top = 12.dp, bottom = if (account != null) 100.dp else 20.dp), verticalArrangement = Arrangement.spacedBy(if (tab == "Photos") 3.dp else 16.dp)) {
                        error?.let { item(span = { GridItemSpan(maxLineSpan) }) { OutlinedCard(Modifier.fillMaxWidth()) { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) } } }
                        if (busy && account != null) item(span = { GridItemSpan(maxLineSpan) }) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                        if (account == null) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                GoogleSignIn(signingIn || busy, onSignIn = { signIn() }, onHelp = { signInHelp = true })
                            }
                        } else {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                JournalFilterTools(knownTags, tagFilter, tagFilter.isNotBlank() || search.isNotBlank() || date.isNotBlank(), syncStatus,
                                    onSelect = { tagFilter = it }, onReset = { tagFilter = ""; search = ""; date = ""; showSearch = false },
                                    onRetry = { if (syncStatus.startsWith("Sign in")) signIn() else store.enqueue(account!!.scope) })
                                if (syncStatus.startsWith("Sign in")) TextButton(onClick = { signIn() }) { Text("Sign in with Google") }
                            }
                            if (tab == "Calendar") item(span = { GridItemSpan(maxLineSpan) }) { DateDropdown(date, { date = it }) }
                            val filtered = filteredRows.map { it.record }
                            if (tab == "Calendar") {
                                val days = filtered.groupingBy { record -> runCatching { Instant.parse(JSONObject(record.json).getString("createdAt")).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrDefault(LocalDate.MIN) }.eachCount()
                                items(days.entries.toList().sortedByDescending { it.key }, key = { "day:${it.key}" }, span = { GridItemSpan(maxLineSpan) }) { day -> TextButton(onClick = { date = day.key.toString() }) { Text("${day.key} · ${day.value} entries") } }
                            }
                            if (filtered.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                                if (syncing && records.isEmpty()) LoadingState("Loading your journal…")
                                else if (syncStatus.startsWith("Failed") || syncStatus.startsWith("Sign in")) EmptyState("Your journal could not be updated", "Saved entries stay on this device. Check your connection or sign in again.") {
                                    TextButton(onClick = { store.enqueue(account!!.scope) }) { Text("Retry") }
                                }
                                else {
                                    val emptyTitle = when {
                                        search.isNotBlank() || tagFilter.isNotBlank() -> "No matching entries"
                                        tab == "Photos" -> "No photos saved yet"
                                        tab == "Queue" -> "Nothing waiting to sync"
                                        tab == "Trash" -> "Trash is empty"
                                        tab == "Calendar" && date.isNotBlank() -> "No entries for this date"
                                        else -> "No entries saved yet"
                                    }
                                    EmptyState(emptyTitle, if (search.isNotBlank() || tagFilter.isNotBlank()) "Try another word or tag." else "Create an entry or sync to load your existing journal.") {
                                        if (tab == "Photos") TextButton(enabled = !busy, onClick = { edit(store.newEntry("photo")) }) { Text("Add your first photos") }
                                        else if (tab == "Journal") TextButton(enabled = !busy, onClick = { edit(store.newEntry()) }) { Text("Write your first entry") }
                                    }
                                }
                            }
                            if (tab == "Photos") {
                                val gallery = journalPhotos(filtered)
                                items(gallery, key = { it.id }) { photo ->
                                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clickable { selectedPhoto = photo.id }) {
                                        JournalPhoto(store, account!!.scope, photo.entry.getString("id"), photo.id, Modifier.fillMaxSize(), crop = true)
                                    }
                                }
                            } else items(filtered, key = { it.id }) { record ->
                                val entry = JSONObject(record.json)
                                JournalEntryCard(entry, record.status, store, account!!.scope,
                                    onOpen = { selected = record.id }, onRestore = { action { store.restore(entry) } }, busy = busy)
                            }
                        }
                    }
                    if (account != null) {
                        Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            FloatingNavigation(listOf(
                                AppDestination("Journal", Icons.AutoMirrored.Outlined.MenuBook),
                                AppDestination("Photos", Icons.Outlined.PhotoLibrary),
                                AppDestination("More", Icons.Outlined.MoreHoriz)
                            ), if (tab in listOf("Calendar", "Trash", "Queue")) "More" else tab,
                                onSelect = { if (it == "More") more = true else tab = it })
                            FloatingActionButton(onClick = { create = true }, shape = androidx.compose.foundation.shape.CircleShape, modifier = Modifier.size(56.dp)) {
                                Icon(Icons.Outlined.Add, "New entry")
                            }
                        }
                    }
                    if (more) ModalBottomSheet(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { more = false }) {
                        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                            Text("More", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
                            listOf("Queue" to Icons.Outlined.Sync, "Trash" to Icons.Outlined.DeleteOutline).forEach { (destination, icon) ->
                                JournalMenuItem(destination, icon) { tab = destination; more = false }
                            }
                            JournalMenuItem("Appearance and account", Icons.Outlined.Settings) { more = false; apps = true }
                        }
                    }
                    if (signInHelp) AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { signInHelp = false }, title = { Text("Finish signing in") }, text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("If the browser did not return to the app, paste its one-time authorization code here. Start sign-in first if no code was shown.")
                            OutlinedTextField(code, { code = it }, label = { Text("Authorization code") }, singleLine = true)
                        }
                    }, confirmButton = { TextButton(enabled = !busy && code.isNotBlank(), onClick = { exchange(code.trim()); code = ""; signInHelp = false }) { Text("Continue") } }, dismissButton = { TextButton(onClick = { signInHelp = false }) { Text("Cancel") } })
                    if (create && account != null) ModalBottomSheet(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { create = false }) {
                        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                            Text("New entry", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
                            JournalMenuItem("Write", Icons.Outlined.Edit, !busy) { create = false; edit(store.newEntry()) }
                            JournalMenuItem("Add photos", Icons.Outlined.AddPhotoAlternate, !busy) { create = false; edit(store.newEntry("photo")) }
                            JournalMenuItem("Take photo", Icons.Outlined.PhotoCamera, !busy) { create = false; edit(store.newEntry("photo")); takePhoto() }
                            JournalMenuItem("Record", Icons.Outlined.Mic, !busy) { create = false; startActivity(Intent(this@JournalActivity, JournalProofActivity::class.java)) }
                        }
                    }
                    if (editorId != null) {
                        val value = JSONObject(editorJson)
                        val media = value.optJSONArray("media") ?: JSONArray()
                        val photos = journalOrderedPhotos(value)
                        JournalEditor(value.optString("kind") == "photo" || photos.isNotEmpty() || photoUris.isNotEmpty(), title, body, tags, editorDate, photoUris, error = error, dateEditable = !value.optBoolean("remote"),
                            existingPhotos = {}, photoItems = photoOrder.filter { item -> photos.any { it.getString("id") == item } || item in photoUris },
                            photoPreview = { item ->
                                if (item in photoUris) SelectedPhoto(item)
                                else JournalPhoto(store, account!!.scope, value.getString("id"), item, Modifier.fillMaxSize(), crop = true)
                            }, onMovePhoto = { index, delta -> photoOrder = ArrayList(moveJournalPhoto(photoOrder, index, delta)) },
                            busy = busy, canSave = if (value.optString("kind") == "photo") photoUris.isNotEmpty() || photos.isNotEmpty() else body.isNotBlank(),
                            onTitle = { title = it }, onBody = { body = it }, onTags = { tags = ArrayList(it) }, onDate = { editorDate = it },
                            onRemove = { index -> val uri = photoUris[index]; photoUris = ArrayList(photoUris.filterIndexed { i, _ -> i != index }); photoOrder = ArrayList(photoOrder.filter { it != uri }) },
                            onAdd = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, onCamera = { takePhoto() },
                            onSave = { saveEditor(true) }, onDraft = { saveEditor(false) }, knownTags = knownTags,
                            onCreateTag = { name -> withContext(Dispatchers.IO) { store.createTag(name) } })
                    }
                    val gallery = remember(filteredRows) { journalPhotos(filteredRows.map { it.record }) }
                    selectedPhoto?.let { id -> if (gallery.any { it.id == id } && account != null) {
                        PhotoViewer(gallery, id, store, account!!.scope, onClose = { selectedPhoto = null }, onEdit = { selectedPhoto = null; edit(it) })
                    } }
                    selected?.let { id -> records.firstOrNull { it.id == id }?.let { record ->
                        val entry = JSONObject(record.json)
                        JournalDetail(entry, record.status, store, account!!.scope, busy,
                            onClose = { selected = null; stopPlayback() },
                            onEdit = { selected = null; stopPlayback(); edit(entry) },
                            onDelete = { selected = null; stopPlayback(); deleteId = id },
                            onAddPhotos = { selected = null; edit(entry); picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            onCamera = { selected = null; edit(entry); takePhoto() },
                            onPlay = { play(entry) }, onStop = { stopPlayback() },
                            onPhoto = { selected = null; selectedPhoto = it })
                    } }
                    deleteId?.let { id -> AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { deleteId = null }, title = { Text("Delete entry?") }, text = { Text("This queues permanent deletion from the server. A local copy stays in Trash so it can be restored as a new entry if its media is on this device.") }, confirmButton = { TextButton(onClick = {
                        records.firstOrNull { it.id == id }?.let { record -> action { store.save(JSONObject(record.json).put("deleted", true), "delete") } }
                        deleteId = null
                    }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Cancel") } }) }
                    if (signOut) AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { signOut = false }, title = { Text("Sign out?") }, text = {
                        Column {
                            Text("Pending work stops syncing. Retain it to resume after signing in to the same account, or discard it permanently from this device. Signing out requires a connection. If it cannot be completed, your account stays signed in.")
                            Row { Checkbox(discardOnSignOut, { discardOnSignOut = it }); Text("Permanently discard this account’s local drafts, entries, recordings and media") }
                            TextButton(onClick = { account?.let { store.enqueue(it.scope) }; signOut = false }) { Text("Sync first") }
                        }
                    }, confirmButton = { TextButton(enabled = !busy, onClick = {
                        action(onSuccess = { signOut = false; selected = null }) {
                            val owner = account?.scope ?: return@action
                            WorkManager.getInstance(this@JournalActivity).cancelAllWorkByTag("journal:$owner").result.get()
                            JournalWorker.connectionLock.withLock {
                                val current = credentials.account() ?: return@withLock
                                try { JournalHttp(current).json("POST", "revoke", JSONObject()) }
                                catch (e: JournalHttp.Failure) { if (e.status != 401) throw e }
                                if (discardOnSignOut) store.discard(current.scope)
                                credentials.clear(); account = null; store.refresh()
                            }
                        }
                    }) { Text(if (discardOnSignOut) "Discard data and sign out" else "Sign out") } }, dismissButton = { TextButton(onClick = { signOut = false }) { Text("Cancel") } })
                }
                }
            }
        }
    }
    private fun action(onSuccess: () -> Unit = {}, onComplete: () -> Unit = {}, block: suspend () -> Unit) {
        lifecycleScope.launch {
            busy = true; error = null
            try { withContext(Dispatchers.IO) { block() }; onSuccess() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Operation failed; saved work is retained" }
            finally { busy = false; onComplete() }
        }
    }
    private fun exchange(code: String, state: String? = null) {
        exchanging = true; signingIn = true
        action(onComplete = { exchanging = false; signingIn = false; restoring = false }) {
        check(!CaptureService.active.value) { "Stop recording before changing the connection" }
        val pending = credentials.pending() ?: error("Start sign-in in this app first")
        require(state == null || pending.getString("state") == state) { "Sign-in response does not match this request" }
        val server = pending.getString("server")
        val result = JournalHttp.exchange(server, JSONObject().put("code", code).put("verifier", pending.getString("verifier")).put("state", pending.getString("state")))
        JournalWorker.connectionLock.withLock {
            credentials.save(server, result); account = credentials.account(); store.refresh(); account?.let { store.enqueue(it.scope) }
        }
    }
        }
    private fun handleCallback(intent: Intent?) {
        val uri = intent?.data ?: return
        val trustedTarget = (uri.scheme == "https" && uri.host == "journal.ajoseph.dev") ||
            (uri.scheme == "ajjournal" && uri.host == "journal")
        if (!trustedTarget || uri.path != "/native/callback") return
        val code = uri.getQueryParameter("code") ?: return
        val state = uri.getQueryParameter("state") ?: return
        if (code.matches(Regex("[A-Za-z0-9_-]{43}"))) exchange(code, state)
        intent.data = null
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); requestedModule = intent.getStringExtra("module")?.takeIf { it in listOf("Journal", "Notes", "Health") }; handleCallback(intent) }
    private fun play(entry: JSONObject) {
        if (CaptureService.active.value) { error = "Stop recording before playing audio"; return }
        stopPlayback()
        val owner = account?.scope ?: return
        val media = entry.optJSONArray("media") ?: return
        playbackJob = lifecycleScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val audio = (0 until media.length()).map { media.getJSONObject(it) }.filter { it.optString("kind") == "audio" }.sortedBy { it.getInt("sequence") }
                    require(audio.map { it.getInt("sequence") } == audio.indices.toList()) { "Audio segments are missing" }
                    val parts = audio.map { store.mediaFile(owner, it.getString("id")) to it.getString("mime") }
                    File.createTempFile("journal-playback-", ".audio", cacheDir).also { output -> JournalAudio.concatenate(parts, output) }
                }
                ensureActive(); playbackFile = file
                requestPlaybackFocus()
                player = MediaPlayer().apply {
                    setDataSource(file.path); setOnCompletionListener { stopPlayback() }
                    setOnErrorListener { _, _, _ -> stopPlayback(); error = "Audio playback failed; files are retained"; true }
                    setOnPreparedListener { it.start() }; prepareAsync()
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = "Could not play audio: ${e.message}" }
        }
    }
    private fun stopPlayback() { playbackJob?.cancel(); playbackJob = null; player?.release(); player = null; playbackFocus?.let { getSystemService(android.media.AudioManager::class.java).abandonAudioFocusRequest(it) }; playbackFocus = null; playbackFile?.delete(); playbackFile = null }
    override fun onStop() { stopPlayback(); super.onStop() }
    private fun restoreAccount(sync: Boolean = false) {
        if (restoreJob?.isActive == true || exchanging) return
        restoring = true
        restoreJob = lifecycleScope.launch {
            try {
                val restored = withContext(Dispatchers.IO) { credentials.account().also { store.refresh() } }
                account = restored
                if (sync && restored != null) store.enqueue(restored.scope)
            } catch (_: Exception) { error = "Your account could not be opened. Please sign in again." }
            finally { restoring = false }
        }
    }
    private fun signIn() {
        if (signingIn || busy) return
        signingIn = true; authLeftApp = false; error = null
        lifecycleScope.launch {
            try {
                val url = withContext(Dispatchers.IO) { credentials.connect("https://journal.ajoseph.dev") }
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) { signingIn = false; error = "Google sign-in could not be opened. Check your connection and try again." }
        }
    }
    override fun onPause() {
        if (signingIn) { authLeftApp = true }
        super.onPause()
    }
    override fun onResume() {
        super.onResume()
        if (signingIn && authLeftApp && !exchanging) { signingIn = false; error = "Sign-in was not completed. Try again when you are ready." }
        if (::store.isInitialized && !exchanging && !signingIn) restoreAccount()
    }
}
