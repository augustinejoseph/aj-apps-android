package com.aj.apps.journal

import android.Manifest
import android.app.*
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.*
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.aj.apps.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicReference

class CaptureService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stopReason = AtomicReference<String?>(null)
    private var job: Job? = null
    private var stopping = false
    private lateinit var audioManager: AudioManager
    private var focus: AudioFocusRequest? = null
    private val callback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            if (Build.VERSION.SDK_INT >= 29 && configs.any { it.isClientSilenced }) {
                requestStop("Microphone was silenced by Android or another app.")
            }
        }
    }

    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Journal recording", NotificationManager.IMPORTANCE_LOW)
        )
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            requestStop("Stopped by you.")
            if (job == null) stopSelf()
            return START_NOT_STICKY
        }
        if (job != null || stopping) return START_NOT_STICKY
        if (intent?.action != START) { stopSelf(); return START_NOT_STICKY }
        active.value = true
        stopReason.set(null)
        try {
            check(ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { "Microphone permission is required" }
            val stop = PendingIntent.getService(this, 1, Intent(this, CaptureService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val open = PendingIntent.getActivity(this, 2, Intent(this, JournalProofActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification = NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.aj_icon).setContentTitle("Journal is recording")
                .setContentText("Audio checkpoints are saved on this device.").setContentIntent(open)
                .setOngoing(true).setCategory(NotificationCompat.CATEGORY_SERVICE)
                .addAction(android.R.drawable.ic_media_pause, "Stop and save", stop).build()
            if (Build.VERSION.SDK_INT >= 30) startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(1, notification)
            focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener({ change ->
                    if (change != AudioManager.AUDIOFOCUS_GAIN) requestStop("Audio focus interrupted. Start a new recording when ready.")
                }, Handler(Looper.getMainLooper())).build()
            check(audioManager.requestAudioFocus(focus!!) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { "Microphone audio focus is unavailable" }
            job = scope.launch { capture() }
        } catch (e: Exception) {
            message.value = "Could not start recording: ${e.message}"
            releaseFocus()
            active.value = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }
    private fun requestStop(reason: String) { stopReason.compareAndSet(null, reason) }
    private suspend fun capture() {
        val store = CaptureStore.get(this)
        var id: String? = null
        var recorder: AudioRecord? = null
        var output: RandomAccessFile? = null
        var currentBytes = 0
        var sequence = 0
        var failure = false
        var importWarning: String? = null
        var wakeLock: PowerManager.WakeLock? = null
        try {
            store.awaitReady()
            if (stopReason.get() != null) return
            check(store.root.usableSpace > RESERVE + PcmWave.SEGMENT_BYTES) { "Not enough free storage" }
            id = store.begin()
            val bufferSize = AudioRecord.getMinBufferSize(PcmWave.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            check(bufferSize > 0) { "16 kHz microphone input is unsupported" }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) throw SecurityException("Microphone permission was revoked")
            recorder = AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(PcmWave.SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(bufferSize * 2, 6400)).build()
            check(recorder.state == AudioRecord.STATE_INITIALIZED) { "Microphone could not be initialized" }
            if (Build.VERSION.SDK_INT >= 29) recorder.registerAudioRecordingCallback(mainExecutor, callback)
            wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:journalCapture").apply { setReferenceCounted(false); acquire(60_000) }
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Microphone did not start" }
            message.value = "Recording · checkpoints every 5 seconds"
            val buffer = ByteArray(3200)
            var lastRenewal = SystemClock.elapsedRealtime()
            while (stopReason.get() == null) {
                if (SystemClock.elapsedRealtime() - lastRenewal >= 30_000) { wakeLock.acquire(60_000); lastRenewal = SystemClock.elapsedRealtime() }
                check(store.root.usableSpace > RESERVE) { "Storage is almost full" }
                if (output == null) {
                    check(sequence < 1_000_000) { "Recording segment limit reached" }
                    output = RandomAccessFile(store.segmentFile(id, sequence).resolveSibling("%06d.part".format(java.util.Locale.ROOT, sequence)), "rw")
                    output.write(PcmWave.header(0))
                    currentBytes = 0
                }
                val count = recorder.read(buffer, 0, minOf(buffer.size, PcmWave.SEGMENT_BYTES - currentBytes), AudioRecord.READ_BLOCKING)
                check(count > 0 && count % 2 == 0) { "Microphone read failed ($count)" }
                output.write(buffer, 0, count)
                currentBytes += count
                if (currentBytes == PcmWave.SEGMENT_BYTES) {
                    finalizeSegment(output, store, id, sequence, currentBytes)
                    output = null
                    currentBytes = 0
                    sequence++
                }
            }
        } catch (e: Exception) {
            failure = true
            stopReason.compareAndSet(null, "Recording failed: ${e.message}. Earlier checkpoints are retained.")
        } finally {
            try { recorder?.stop() } catch (_: Exception) { }
            try { if (Build.VERSION.SDK_INT >= 29) recorder?.unregisterAudioRecordingCallback(callback) } catch (_: Exception) { }
            try { recorder?.release() } catch (_: Exception) { }
            try {
                if (output != null && id != null && currentBytes > 0) finalizeSegment(output, store, id, sequence, currentBytes)
            } catch (e: Exception) {
                failure = true
                stopReason.set("Last buffer could not be finalized: ${e.message}. Earlier checkpoints are retained.")
            } finally { try { output?.close() } catch (_: Exception) { } }
            if (wakeLock?.isHeld == true) wakeLock.release()
            val reason = stopReason.get() ?: "Recording interrupted; saved checkpoints retained."
            try {
                if (id != null) {
                    store.finish(id, if (failure) "failed" else if (reason == "Stopped by you.") "complete" else "interrupted", reason)
                    val session = store.sessions.value.firstOrNull { it.id == id }
                    if (session != null && session.owner != "device-proof" && session.segments > 0) {
                        try { JournalStore.get(this@CaptureService).importRecording(session) }
                        catch (_: Exception) { importWarning = "Audio is saved. Open this recording and use Add to Journal to retry saving its Journal entry." }
                    }
                }
            } catch (_: Exception) { store.error.value = "Manifest could not be updated. Reopen the app to recover finalized audio." }
            message.value = importWarning ?: reason
            withContext(Dispatchers.Main) {
                releaseFocus()
                active.value = false
                stopping = true
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                scope.cancel()
            }
        }
    }
    private fun finalizeSegment(output: RandomAccessFile, store: CaptureStore, id: String, sequence: Int, bytes: Int) {
        output.seek(0)
        output.write(PcmWave.header(bytes.toLong()))
        output.fd.sync()
        output.close()
        val final = store.segmentFile(id, sequence)
        val part = final.resolveSibling("%06d.part".format(java.util.Locale.ROOT, sequence))
        check(part.renameTo(final)) { "Could not finalize audio file" }
        // Rename before manifest insertion: recovery adopts a complete orphan after a process crash.
        store.checkpoint(id, sequence)
    }
    private fun releaseFocus() { focus?.let { audioManager.abandonAudioFocusRequest(it) }; focus = null }
    override fun onDestroy() {
        requestStop("Recording service stopped. Saved checkpoints retained.")
        // Let the IO loop close its current segment; process death is handled by startup reconciliation.
        if (job == null) { releaseFocus(); active.value = false; scope.cancel() }
        super.onDestroy()
    }
    companion object {
        const val START = "com.aj.apps.journal.START"
        const val STOP = "com.aj.apps.journal.STOP"
        private const val CHANNEL = "journal_recording"
        private const val RESERVE = 2 * 1024 * 1024L
        val active = MutableStateFlow(false)
        val message = MutableStateFlow("Ready to record")
    }
}
