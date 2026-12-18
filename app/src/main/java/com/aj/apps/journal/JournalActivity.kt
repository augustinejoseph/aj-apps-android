package com.aj.apps.journal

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
import androidx.compose.material.icons.outlined.Apps
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.aj.apps.*
import com.aj.apps.shared.AppearanceStore
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
            val syncStatus by store.status.collectAsStateWithLifecycle()
            var moduleName by rememberSaveable { mutableStateOf(AppModule.Journal.name) }
            val module = AppModule.valueOf(moduleName)
            var apps by rememberSaveable { mutableStateOf(false) }
            var signInHelp by rememberSaveable { mutableStateOf(false) }
            val appearanceStore = remember { AppearanceStore(this) }
            val uiScope = rememberCoroutineScope()
            val syncing by store.syncing.collectAsStateWithLifecycle()
            var code by rememberSaveable { mutableStateOf("") }
            var search by rememberSaveable { mutableStateOf("") }
            var date by rememberSaveable { mutableStateOf("") }
            var tab by rememberSaveable { mutableStateOf(intent.getStringExtra("tab")?.takeIf { it in listOf("Journal", "Photos", "Calendar", "Queue", "Trash") } ?: "Journal") }
            var create by rememberSaveable { mutableStateOf(intent.getBooleanExtra("create", false)) }
            var editorId by rememberSaveable { mutableStateOf<String?>(null) }
            var editorJson by rememberSaveable { mutableStateOf("{}") }
            var title by rememberSaveable { mutableStateOf("") }
            var body by rememberSaveable { mutableStateOf("") }
            var tags by rememberSaveable { mutableStateOf("") }
            var signOut by remember { mutableStateOf(false) }
            var discardOnSignOut by remember { mutableStateOf(false) }
            var deleteId by remember { mutableStateOf<String?>(null) }
            var photoTarget by rememberSaveable { mutableStateOf<String?>(null) }
            var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
            fun edit(value: JSONObject) {
                editorId = value.getString("id"); editorJson = value.toString()
                title = value.optString("title"); body = value.optString("body")
                tags = value.optJSONArray("tags")?.let { a -> (0 until a.length()).joinToString(", ") { a.getString(it) } } ?: ""
            }
            fun edited() = JSONObject(editorJson).put("title", title).put("body", body).put("tags", JSONArray(tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()))
            fun keepDraft() {
                val value = edited()
                if (title.isNotBlank() || body.isNotBlank()) action { store.draft(value) }
                editorId = null
            }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
                if (uris.isNotEmpty()) action { store.importPhotos(uris, "Photos", "", photoTarget) }
            }
            val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
                val path = cameraPath
                if (path != null && success) action {
                    val file = File(path)
                    val uri = androidx.core.content.FileProvider.getUriForFile(this@JournalActivity, "$packageName.journal.files", file)
                    store.importPhotos(listOf(uri), "Photos", "", photoTarget)
                    file.delete()
                    cameraPath = null
                } else { path?.let { File(it).delete() }; cameraPath = null }
            }
            fun takePhoto(target: String?) {
                try {
                    photoTarget = target
                    val directory = File(cacheDir, "journal-camera").apply { check(isDirectory || mkdirs()) }
                    val file = File.createTempFile("capture-", ".jpg", directory)
                    cameraPath = file.path
                    camera.launch(androidx.core.content.FileProvider.getUriForFile(this@JournalActivity, "$packageName.journal.files", file))
                } catch (e: Exception) { error = "Could not open the camera: ${e.message}" }
            }
            JournalTheme { appearance ->
                if (apps) AppsSheet(module, appearance,
                    onSelect = { moduleName = it.name; apps = false },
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
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("AJ ${module.title}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = { apps = true }) { Icon(Icons.Outlined.Apps, null); Spacer(Modifier.width(6.dp)); Text("Apps") }
                    }
                    HorizontalDivider()
                    if (!module.available) {
                        EmptyState("${module.title} is unavailable", "This app is not available on Android yet. Your existing data is unchanged.", Modifier.weight(1f)) {
                            TextButton(onClick = { moduleName = AppModule.Journal.name }) { Text("Go to Journal") }
                        }
                    } else if (restoring) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { LoadingState("Opening your journal…") }
                    } else Surface(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        error?.let { item { OutlinedCard(Modifier.fillMaxWidth()) { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) } } }
                        if (busy && account != null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                        if (account == null) {
                            item {
                                GoogleSignIn(signingIn || busy, onSignIn = { signIn() }, onHelp = { signInHelp = true })
                            }
                        } else {
                            item {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(tab, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                                    TextButton(enabled = !syncing, onClick = { store.enqueue(account!!.scope) }) {
                                        if (syncing) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                                        Text(if (syncing) "Syncing…" else "Sync")
                                    }
                                }
                                if (syncing || syncStatus.startsWith("Waiting") || syncStatus.startsWith("Failed") || syncStatus.startsWith("Sign in")) Text(syncStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (syncStatus.startsWith("Sign in")) TextButton(onClick = { signIn() }) { Text("Sign in with Google") }
                            }
                            item {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(enabled = !busy, onClick = { edit(store.newEntry()) }) { Text("Write") }
                                    Button(enabled = !busy, onClick = { photoTarget = null; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Add photos") }
                                    Button(enabled = !busy, onClick = { takePhoto(null) }) { Text("Take photo") }
                                    Button(onClick = { startActivity(Intent(this@JournalActivity, JournalProofActivity::class.java)) }) { Text("Record") }
                                }
                            }
                            item {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Journal", "Photos", "Calendar", "Queue", "Trash").forEach { name -> FilterChip(tab == name, { tab = name }, label = { Text(name) }) }
                                }
                            }
                            item { OutlinedTextField(search, { search = it }, label = { Text("Search text or tags") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                            if (tab == "Calendar") item { OutlinedTextField(date, { date = it }, label = { Text("Local date · YYYY-MM-DD") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                            val filtered = records.filter { it.owner == account?.scope }.filter { record ->
                                val entry = JSONObject(record.json)
                                val deleted = entry.optBoolean("deleted")
                                val text = "${entry.optString("title")} ${entry.optString("body")} ${entry.optJSONArray("tags") ?: ""}"
                                val onDay = runCatching { Instant.parse(entry.getString("createdAt")).atZone(ZoneId.systemDefault()).toLocalDate().toString() }.getOrDefault("")
                                (if (tab == "Trash") deleted else !deleted) && text.contains(search, ignoreCase = true) &&
                                    (tab != "Photos" || entry.optJSONArray("media")?.let { a -> (0 until a.length()).any { a.getJSONObject(it).optString("kind") == "photo" } } == true) &&
                                    (tab != "Queue" || record.status != "Synchronized" && record.status != "Available offline") &&
                                    (tab != "Calendar" || date.isBlank() || onDay == date)
                            }
                            if (tab == "Calendar") {
                                val days = filtered.groupingBy { record -> runCatching { Instant.parse(JSONObject(record.json).getString("createdAt")).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrDefault(LocalDate.MIN) }.eachCount()
                                items(days.entries.toList().sortedByDescending { it.key }, key = { "day:${it.key}" }) { day -> TextButton(onClick = { date = day.key.toString() }) { Text("${day.key} · ${day.value} entries") } }
                            }
                            if (filtered.isEmpty()) item {
                                if (syncing && records.isEmpty()) LoadingState("Loading your journal…")
                                else if (syncStatus.startsWith("Failed") || syncStatus.startsWith("Sign in")) EmptyState("Your journal could not be updated", "Saved entries stay on this device. Check your connection or sign in again.") {
                                    TextButton(onClick = { store.enqueue(account!!.scope) }) { Text("Retry") }
                                }
                                else {
                                    val emptyTitle = when {
                                        search.isNotBlank() -> "No matching entries"
                                        tab == "Photos" -> "No photos saved yet"
                                        tab == "Queue" -> "Nothing waiting to sync"
                                        tab == "Trash" -> "Trash is empty"
                                        tab == "Calendar" && date.isNotBlank() -> "No entries for this date"
                                        else -> "No entries saved yet"
                                    }
                                    EmptyState(emptyTitle, if (search.isNotBlank()) "Try another word or tag." else "Create an entry or sync to load your existing journal.") {
                                        if (tab == "Photos") TextButton(enabled = !busy, onClick = { photoTarget = null; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Add your first photos") }
                                        else if (tab == "Journal") TextButton(enabled = !busy, onClick = { edit(store.newEntry()) }) { Text("Write your first entry") }
                                    }
                                }
                            }
                            items(filtered, key = { it.id }) { record ->
                                val entry = JSONObject(record.json)
                                OutlinedCard(Modifier.fillMaxWidth().clickable { selected = record.id }) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(entry.optString("title").ifBlank { "Untitled entry" }, style = MaterialTheme.typography.titleLarge)
                                        Text(entry.optString("body").take(240))
                                        Text("${entry.optString("kind")} · ${entry.optString("createdAt")} · ${record.status}", style = MaterialTheme.typography.bodySmall)
                                        Text(entry.optJSONArray("tags")?.toString() ?: "")
                                        if (entry.optBoolean("_draft")) Text("Draft · saved on this device")
                                        Row {
                                            if (!entry.optBoolean("deleted")) {
                                                TextButton(onClick = { edit(entry) }) { Text("Edit") }
                                                TextButton(onClick = { deleteId = record.id }) { Text("Delete") }
                                            } else TextButton(enabled = !busy, onClick = { action { store.restore(entry) } }) { Text("Restore as new entry") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (signInHelp) AlertDialog(onDismissRequest = { signInHelp = false }, title = { Text("Finish signing in") }, text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("If the browser did not return to the app, paste its one-time authorization code here. Start sign-in first if no code was shown.")
                            OutlinedTextField(code, { code = it }, label = { Text("Authorization code") }, singleLine = true)
                        }
                    }, confirmButton = { TextButton(enabled = !busy && code.isNotBlank(), onClick = { exchange(code.trim()); code = ""; signInHelp = false }) { Text("Continue") } }, dismissButton = { TextButton(onClick = { signInHelp = false }) { Text("Cancel") } })
                    if (create && account != null) ModalBottomSheet(onDismissRequest = { create = false }) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("New Journal entry", style = MaterialTheme.typography.headlineSmall)
                            TextButton(enabled = !busy, onClick = { create = false; edit(store.newEntry()) }) { Text("Write") }
                            TextButton(enabled = !busy, onClick = { create = false; photoTarget = null; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Add photos") }
                            TextButton(enabled = !busy, onClick = { create = false; takePhoto(null) }) { Text("Take photo") }
                            TextButton(onClick = { create = false; startActivity(Intent(this@JournalActivity, JournalProofActivity::class.java)) }) { Text("Record") }
                        }
                    }
                    if (editorId != null) AlertDialog(onDismissRequest = { keepDraft() }, title = { Text("Journal entry") }, text = {
                        androidx.compose.foundation.rememberScrollState().let { scroll ->
                            Column(Modifier.heightIn(max = 440.dp).then(Modifier.journalScroll(scroll)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(title, { title = it }, label = { Text("Title") })
                                OutlinedTextField(body, { body = it }, label = { Text("Body") }, minLines = 5)
                                OutlinedTextField(tags, { tags = it }, label = { Text("Tags · comma separated") })
                            }
                        }
                    }, confirmButton = { TextButton(enabled = !busy, onClick = {
                        val value = edited()
                        action(onSuccess = { editorId = null }) {
                            require(value.optString("kind") != "text" || body.isNotBlank()) { "Write something before saving" }
                            store.save(value.put("_draft", false))
                        }
                    }) { Text("Save locally") } }, dismissButton = { TextButton(onClick = { keepDraft() }) { Text("Keep draft") } })
                    selected?.let { id -> records.firstOrNull { it.id == id }?.let { record ->
                        val entry = JSONObject(record.json)
                        AlertDialog(onDismissRequest = { selected = null; stopPlayback() }, title = { Text(entry.optString("title")) }, text = {
                            Column(Modifier.heightIn(max = 450.dp).journalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(entry.optString("body"))
                                val media = entry.optJSONArray("media") ?: JSONArray()
                                repeat(media.length()) { index ->
                                    val item = media.getJSONObject(index)
                                    val file = store.mediaFile(account!!.scope, item.getString("id"))
                                    if (item.optString("kind") == "photo") LocalPhoto(file)
                                }
                                if ((0 until media.length()).any { media.getJSONObject(it).optString("kind") == "audio" }) TextButton(onClick = { play(entry) }) { Text("Play audio") }
                                TextButton(onClick = { stopPlayback() }) { Text("Stop playback") }
                                if (!entry.optBoolean("deleted")) {
                                    TextButton(enabled = !busy, onClick = { photoTarget = id; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Attach photos") }
                                    TextButton(enabled = !busy, onClick = { takePhoto(id) }) { Text("Take photo for this entry") }
                                }
                                TextButton(onClick = { store.enqueue(account!!.scope, id) }) { Text("Download media for offline use") }
                                Text("Restore creates a new entry and requires the media to be saved on this device. Server deletion is permanent.")
                            }
                        }, confirmButton = { TextButton(onClick = { selected = null; stopPlayback() }) { Text("Close") } })
                    } }
                    deleteId?.let { id -> AlertDialog(onDismissRequest = { deleteId = null }, title = { Text("Delete entry?") }, text = { Text("This queues permanent deletion from the server. A local copy stays in Trash so it can be restored as a new entry if its media is on this device.") }, confirmButton = { TextButton(onClick = {
                        records.firstOrNull { it.id == id }?.let { record -> action { store.save(JSONObject(record.json).put("deleted", true), "delete") } }
                        deleteId = null
                    }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Cancel") } }) }
                    if (signOut) AlertDialog(onDismissRequest = { signOut = false }, title = { Text("Sign out?") }, text = {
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
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleCallback(intent) }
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
    override fun onPause() { if (signingIn) authLeftApp = true; super.onPause() }
    override fun onResume() {
        super.onResume()
        if (signingIn && authLeftApp && !exchanging) { signingIn = false; error = "Sign-in was not completed. Try again when you are ready." }
        if (::store.isInitialized && !exchanging && !signingIn) restoreAccount()
    }
}

private fun Modifier.journalScroll(state: androidx.compose.foundation.ScrollState) = verticalScroll(state)

@Composable private fun LocalPhoto(file: File) {
    var bitmap by remember(file.path) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var loading by remember(file.path) { mutableStateOf(true) }
    var failed by remember(file.path) { mutableStateOf(false) }
    val modified = file.lastModified()
    LaunchedEffect(file.path, modified) {
        loading = true; failed = false
        try { bitmap = withContext(Dispatchers.IO) { loadJournalPhoto(file) } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
        finally { loading = false }
    }
    if (loading) LoadingState("Loading photo…")
    else bitmap?.let { Image(it.asImageBitmap(), "Journal photo", Modifier.fillMaxWidth().heightIn(max = 350.dp)) }
        ?: Text(if (failed || file.isFile) "This photo could not be opened." else "This photo is not saved offline. Download it while connected.")
}

internal fun loadJournalPhoto(file: File): android.graphics.Bitmap? {
    if (!file.isFile) return null
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
    val bitmap = android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val orientation = runCatching { android.media.ExifInterface(file.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
    val matrix = android.graphics.Matrix().apply {
        when (orientation) {
            2 -> setScale(-1f, 1f)
            3 -> setRotate(180f)
            4 -> setScale(1f, -1f)
            5 -> { setRotate(90f); postScale(-1f, 1f) }
            6 -> setRotate(90f)
            7 -> { setRotate(-90f); postScale(-1f, 1f) }
            8 -> setRotate(-90f)
        }
    }
    return if (matrix.isIdentity) bitmap else android.graphics.Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { if (it !== bitmap) bitmap.recycle() }
}
