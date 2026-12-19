package com.aj.apps.journal

import com.aj.apps.shared.AppTheme
import com.aj.apps.shared.NativeCredentials
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.aj.apps.shared.*
import kotlinx.coroutines.*
import java.io.File
import java.text.DateFormat
import java.util.Date

class JournalProofActivity : ComponentActivity() {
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
    private var playbackMessage by mutableStateOf<String?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = CaptureStore.get(this)
        setContent {
            val active by CaptureService.active.collectAsStateWithLifecycle()
            val status by CaptureService.message.collectAsStateWithLifecycle()
            val sessions by store.sessions.collectAsStateWithLifecycle()
            val storageError by store.error.collectAsStateWithLifecycle()
            var permissionError by remember { mutableStateOf<String?>(null) }
            val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    startCapture { permissionError = it }
                } else permissionError = "Microphone access was denied. You can grant it in Android app settings. Saved recordings are unchanged."
            }
            AppTheme {
                Surface(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.safeDrawingPadding(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item { TextButton(onClick = { finish() }) { Text("Back to Journal") } }
                        item { Text("Record audio", style = MaterialTheme.typography.headlineMedium) }
                        item { Text("Recordings are saved on this device and uploaded when a connection is available. If a recording is interrupted, its saved audio remains available.") }
                        item { Text(status) }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(enabled = storageError == null && !active, onClick = {
                                    permissionError = null
                                    stopPlayback()
                                    permissions.launch(if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(Manifest.permission.RECORD_AUDIO))
                                }) { Text("Start recording") }
                                Button(enabled = active, onClick = { startService(Intent(this@JournalProofActivity, CaptureService::class.java).setAction(CaptureService.STOP)) }) { Text("Stop and save") }
                            }
                        }
                        item { Text("Recording continues when you lock the screen or switch apps. Use Stop and save here or in the recording notification. If notifications are denied, return here to stop.") }
                        permissionError?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
                        storageError?.let { item {
                            Text(it, color = MaterialTheme.colorScheme.error)
                            TextButton(enabled = !active, onClick = { store.retryRecovery() }) { Text("Retry local recovery") }
                        } }
                        playbackMessage?.let { item { Text(it) } }
                        item { TextButton(onClick = { stopPlayback() }) { Text("Stop playback") } }
                        items(sessions.filter { it.owner == (NativeCredentials(this@JournalProofActivity).account()?.scope ?: "device-proof") }, key = { it.id }) { session ->
                            OutlinedCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(DateFormat.getDateTimeInstance().format(Date(session.startedAt)), style = MaterialTheme.typography.titleMedium)
                                    Text("${session.state} · ${session.segments} saved segments · ${session.bytes / PcmWave.BYTES_PER_SECOND} seconds")
                                    Text(session.message)
                                    TextButton(enabled = !active && session.segments > 0, onClick = { play(store, session.id) }) { Text("Play saved audio") }
                                    if (session.owner != "device-proof") TextButton(enabled = !active && session.segments > 0, onClick = {
                                        lifecycleScope.launch {
                                            try {
                                                withContext(Dispatchers.IO) { JournalStore.get(this@JournalProofActivity).importRecording(session) }
                                                playbackMessage = "Saved to Journal locally; queued for upload."
                                            } catch (e: Exception) { playbackMessage = "Could not add recording: ${e.message}" }
                                        }
                                    }) { Text("Save to Journal") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    private fun startCapture(onError: (String) -> Unit) {
        try { ContextCompat.startForegroundService(this, Intent(this, CaptureService::class.java).setAction(CaptureService.START)) }
        catch (e: Exception) { onError("Could not start recording: ${e.message}") }
    }
    private fun play(store: CaptureStore, id: String) {
        stopPlayback()
        playbackJob = lifecycleScope.launch {
            try {
                playbackMessage = "Checking and joining saved segments…"
                val file = withContext(Dispatchers.IO) { store.awaitReady(); store.playable(id, File.createTempFile("proof-playback-", ".wav", cacheDir)) }
                ensureActive()
                playbackFile = file
                requestPlaybackFocus()
                player = MediaPlayer().apply {
                    setDataSource(file.path)
                    setOnCompletionListener { stopPlayback() }
                    setOnErrorListener { _, _, _ -> stopPlayback(); playbackMessage = "Audio playback failed; saved segments are retained."; true }
                    setOnPreparedListener { it.start() }; prepareAsync()
                }
                playbackMessage = "Playing saved audio"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { playbackMessage = "Could not play audio: ${e.message}" }
        }
    }
    private fun stopPlayback() { playbackJob?.cancel(); playbackJob = null; player?.release(); player = null; playbackFocus?.let { getSystemService(android.media.AudioManager::class.java).abandonAudioFocusRequest(it) }; playbackFocus = null; playbackFile?.delete(); playbackFile = null; playbackMessage = null }
    override fun onStop() { stopPlayback(); super.onStop() }
}
