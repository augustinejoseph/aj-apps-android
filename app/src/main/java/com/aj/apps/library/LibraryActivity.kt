package com.aj.apps.library

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.work.WorkManager
import com.aj.apps.AppModule
import com.aj.apps.MainActivity
import com.aj.apps.shared.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import androidx.lifecycle.repeatOnLifecycle
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
class LibraryActivity : ComponentActivity() {
    private lateinit var store: LibraryStore
    private var account by mutableStateOf<NativeCredentials.Account?>(null)
    private val actionLock = Mutex()
    private var restoring by mutableStateOf(true)
    private var busy by mutableStateOf(false)
    private var signingIn by mutableStateOf(false)
    private var exchanging = false
    private var leftForAuth = false
    private var error by mutableStateOf<String?>(null)
    private var server by mutableStateOf("https://library.ajoseph.dev")
    private var similarImport by mutableStateOf<Pair<Uri, String>?>(null)
    private fun importBook(uri: Uri, allowSimilar: Boolean = false) {
        action {
            try { store.import(uri, allowSimilar) }
            catch (e: SimilarBook) { withContext(Dispatchers.Main) { similarImport = uri to e.title } }
        }
    }
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { importBook(it) }
    }
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) action { LibraryFolder(store).choose(store.account().scope, uri) }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = LibraryStore.get(this)
        restore(); handleCallback(intent)
        setContent {
            val books by store.books.collectAsStateWithLifecycle()
            val syncing by store.syncing.collectAsStateWithLifecycle()
            val status by store.status.collectAsStateWithLifecycle()
            val operations by store.operations.collectAsStateWithLifecycle()
            val revision by store.revision.collectAsStateWithLifecycle()
            val serverResume by store.serverResume.collectAsStateWithLifecycle()
            var resumeMessage by remember { mutableStateOf("Finding your last viewed book…") }
            val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
            LaunchedEffect(account?.scope) {
                val owner = account?.scope ?: return@LaunchedEffect
                lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                    while (isActive) {
                        try {
                            withContext(Dispatchers.IO) { LibraryWorker.connectionLock.withLock { store.refreshServerResume(owner) } }
                            resumeMessage = "No reading position saved yet. Open a book to start reading."
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { resumeMessage = "Connect to load your last viewed book." }
                        delay(60_000)
                    }
                }
            }
            var apps by rememberSaveable { mutableStateOf(false) }
            var help by rememberSaveable { mutableStateOf(false) }
            var code by rememberSaveable { mutableStateOf("") }
            var search by rememberSaveable { mutableStateOf("") }
            var searchOpen by rememberSaveable { mutableStateOf(false) }
            var selected by rememberSaveable { mutableStateOf<String?>(null) }
            var resume by rememberSaveable { mutableStateOf<String?>(null) }
            var tab by rememberSaveable { mutableStateOf("Books") }
            androidx.activity.compose.BackHandler(selected == null && tab == "Queue") { tab = "Settings" }
            var signOut by rememberSaveable { mutableStateOf(false) }
            var discard by rememberSaveable { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            AppTheme { appearance ->
                if (apps) AppsSheet(AppModule.Library, appearance, onSelect = {
                    apps = false
                    if (it != AppModule.Library) {
                        startActivity(Intent(this, MainActivity::class.java).putExtra("module", it.name).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
                        finish()
                    }
                }, onAppearance = { scope.launch { try { AppearanceStore(this@LibraryActivity).set(it) } catch (_: Exception) { error = "Could not save appearance" } } },
                    onDismiss = { apps = false }, accountEmail = account?.email, onSignOut = { apps = false; signOut = true }, accountModule = "Library")
                Column(Modifier.fillMaxSize().windowInsetsPadding(if (selected != null && account != null) WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal) else WindowInsets.safeDrawing)) {
                    if (selected == null || account == null) {
                        AppHeader(if (tab == "Queue") "Sync queue" else "Library", { apps = true }, account != null && !syncing, syncing, { account?.let { current -> action { LibraryFolder(store).scan(current.scope); store.enqueue(current.scope) } } },
                            onSearch = if (account != null) ({ searchOpen = true }) else null, searchExpanded = searchOpen, searchQuery = search,
                            onQueryChange = { search = it }, onCloseSearch = { searchOpen = false; search = "" },
                            onBack = if (tab == "Queue") ({ tab = "Settings" }) else null)
                        HorizontalDivider()
                    }
                    error?.let { message -> Row(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { error = null }) { Text("Dismiss") }
                    } }
                    if (busy && selected == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    when {
                        restoring -> LoadingState("Opening your library…")
                        account == null -> Column(Modifier.padding(horizontal = 24.dp)) {
                            GoogleSignIn(signingIn || busy, { signIn() }, { help = true }, title = "Your library, with you.",
                                description = "Sign in to read your books and cards, with progress and annotations from your existing Library account.")
                        }
                        selected != null -> key(account!!.scope, selected) {
                            LibraryBookRoute(store, account!!, selected!!, revision, search, busy, onBack = { selected = null },
                                onAction = { block -> action(block = block) }, onError = { error = it }, resume = resume,
                                onProgress = { mutation -> val bookId = selected!!; action(showBusy = false) { store.mutate(bookId, mutation) } })
                        }
                        else -> {
                            LibraryHome(books, status, syncing, operations, search, tab,
                                onTab = { destination ->
                                    if (destination == "Reading now") {
                                        val target = listOfNotNull(serverResume?.let(::JSONObject), libraryLastReading(books)).maxByOrNull { it.text("at") }
                                        if (target == null) error = resumeMessage
                                        else { resume = target.toString(); search = ""; searchOpen = false; selected = target.getString("book") }
                                    } else tab = destination
                                }, onOpen = { resume = null; selected = it }, onImport = { picker.launch(arrayOf("application/pdf", "application/epub+zip", "application/x-mobipocket-ebook", "application/octet-stream")) },
                                onRetry = { action { LibraryFolder(store).scan(store.account().scope); store.retry() } }, busy = busy, store = store, account = account!!,
                                revision = revision, onAction = { block -> action(block = block) }, onChooseFolder = { folderPicker.launch(null) })
                        }
                    }
                }
                similarImport?.let { candidate ->
                    AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { similarImport = null }, title = { Text("Import a similar book?") },
                        text = { Text("“${candidate.second}” is already in Library. Import this file as a separate book? Existing progress and notes will be kept.") },
                        confirmButton = { TextButton(enabled = !busy, onClick = { similarImport = null; importBook(candidate.first, true) }) { Text("Import separately") } },
                        dismissButton = { TextButton(onClick = { similarImport = null }) { Text("Cancel") } })
                }
                if (help) AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { help = false }, title = { Text("Finish signing in") }, text = {
                    Column {
                        OutlinedTextField(server, { server = it }, label = { Text("Library website HTTPS address") }, singleLine = true, enabled = !busy && !signingIn)
                        TextButton(enabled = !busy && !signingIn, onClick = { help = false; signIn() }) { Text("Start sign-in") }
                        Text("Start sign-in in this app, then paste the browser’s single-use Library code if it did not return automatically.")
                        OutlinedTextField(code, { code = it }, label = { Text("Authorization code") }, singleLine = true) }
                }, confirmButton = { TextButton(enabled = !busy && code.isNotBlank(), onClick = { exchange(code.trim()); code = ""; help = false }) { Text("Continue") } }, dismissButton = { TextButton(onClick = { help = false }) { Text("Cancel") } })
                if (signOut) AlertDialog(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { if (!busy) signOut = false }, title = { Text("Sign out of Library?") }, text = {
                    Column { Text("${operations.size} pending changes. Retain downloaded books and changes to resume with this account, or discard them from this device. A connection is required to revoke access.")
                        Row { Checkbox(discard, { discard = it }); Text("Permanently discard local Library data") }
                        TextButton(onClick = { store.enqueue(); signOut = false }) { Text("Sync first") } }
                }, confirmButton = { TextButton(enabled = !busy, onClick = { action {
                    val owner = store.account().scope
                    WorkManager.getInstance(this@LibraryActivity).cancelAllWorkByTag("library:$owner").result.get()
                    LibraryWorker.connectionLock.withLock {
                        val current = store.account()
                        try { LibraryHttp(current).json("POST", "revoke", JSONObject()) }
                        catch (e: LibraryHttp.Failure) { if (e.status != 401) throw e }
                        if (discard) store.discard(owner)
                        store.credentials.clear(); store.refresh()
                        withContext(Dispatchers.Main) { account = null; selected = null; signOut = false }
                    }
                } }) { Text("Sign out") } }, dismissButton = { TextButton(enabled = !busy, onClick = { signOut = false }) { Text("Cancel") } })
            }
        }
    }
    private fun restore() {
        lifecycleScope.launch {
            try {
                account = withContext(Dispatchers.IO) { store.credentials.account() }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "Could not read your saved sign-in. Reopen Library to retry." }
            finally { restoring = false }
            val current = account ?: return@launch
            server = current.server
            try { withContext(Dispatchers.IO) { store.refresh() } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "Could not load saved books. Your sign-in is kept. Use Sync to retry."; return@launch }
            try {
                withContext(Dispatchers.IO) { LibraryFolder(store).schedule(current.scope); store.enqueue(current.scope) }
                action(showBusy = false) { LibraryFolder(store).scan(current.scope) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { store.status.value = "Background sync could not start. Use Sync to retry." }
        }
    }
    private fun action(showBusy: Boolean = true, block: suspend () -> Unit) {
        if (showBusy && busy) return
        lifecycleScope.launch {
            if (showBusy) { busy = true; error = null }
            try { withContext(Dispatchers.IO) { actionLock.withLock { block() } } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Could not finish. Saved work is retained." }
            finally { if (showBusy) busy = false }
        }
    }
    private fun signIn() {
        if (signingIn || busy) return
        signingIn = true; leftForAuth = false
        lifecycleScope.launch {
            try {
                val url = withContext(Dispatchers.IO) { store.credentials.connect(server) }
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) { signingIn = false; error = "Could not open Google sign-in. Try again." }
        }
    }
    private fun exchange(code: String, state: String? = null) {
        if (busy || exchanging) return
        exchanging = true; signingIn = true
        action {
            try {
                val pending = store.credentials.pending() ?: error("Start sign-in in Library first")
                require(state == null || state == pending.getString("state")) { "Sign-in response does not match this request" }
                val server = pending.getString("server")
                val response = LibraryHttp.exchange(server, JSONObject().put("code", code).put("verifier", pending.getString("verifier")).put("state", pending.getString("state")))
                LibraryWorker.connectionLock.withLock { store.credentials.save(server, response); store.refresh() }
                withContext(Dispatchers.Main) { account = store.credentials.account() }
                val owner = store.account().scope
                LibraryFolder(store).schedule(owner); LibraryFolder(store).scan(owner)
                store.enqueue()
            } finally { withContext(Dispatchers.Main) { exchanging = false; signingIn = false } }
        }
    }
    private fun handleCallback(intent: Intent?) {
        val uri = intent?.data ?: return
        val trusted = uri.scheme == "ajlibrary" && uri.host == "library" || uri.scheme == "https" && uri.host == "library.ajoseph.dev"
        if (!trusted || uri.path != "/native/callback") return
        val code = uri.getQueryParameter("code") ?: return
        val state = uri.getQueryParameter("state") ?: return
        if (code.matches(Regex("[A-Za-z0-9_-]{43}")) && state.matches(Regex("[A-Za-z0-9_-]{32,128}"))) exchange(code, state)
        intent.data = null
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleCallback(intent) }
    override fun onPause() { if (signingIn) leftForAuth = true; super.onPause() }
    override fun onResume() {
        super.onResume()
        if (signingIn && leftForAuth && !exchanging) signingIn = false
        account?.let { current -> action(showBusy = false) { LibraryFolder(store).scan(current.scope) } }
    }
}
