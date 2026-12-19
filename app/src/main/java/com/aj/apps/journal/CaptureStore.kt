package com.aj.apps.journal

import com.aj.apps.shared.NativeCredentials
import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.util.UUID

class CaptureStore private constructor(private val context: Context) {
    private val database = Room.databaseBuilder(context, ProofDatabase::class.java, "journal-proof.db").build()
    private val dao = database.manifest()
    val root = File(context.filesDir, "journal-proof")
    data class SavedSession(val id: String, val startedAt: Long, val state: String, val message: String, val owner: String, val segments: Int, val bytes: Long)
    private val mutableSessions = MutableStateFlow<List<SavedSession>>(emptyList())
    val sessions = mutableSessions.asStateFlow()
    val error = MutableStateFlow<String?>(null)
    // Recovery runs once per process, before capture. It never relabels a live service session.
    private var ready = beginRecovery()
    private fun beginRecovery() = CoroutineScope(SupervisorJob() + Dispatchers.IO).async {
        error.value = null
        try {
            check(root.isDirectory || root.mkdirs()) { "Cannot open local audio storage" }
            recover()
            refresh()
        } catch (e: Exception) {
            error.value = "Local recordings could not be opened: ${e.message}. Existing files are retained."
            throw e
        }
    }

    suspend fun awaitReady() { ready.await() }
    fun retryRecovery() {
        check(!CaptureService.active.value) { "Stop recording before recovery" }
        if (ready.isCompleted) ready = beginRecovery()
    }

    fun begin(): String {
        val session = ProofDatabase.Session().apply { id = UUID.randomUUID().toString(); owner = NativeCredentials(context).account()?.scope ?: "device-proof"; startedAt = System.currentTimeMillis() }
        dao.insertSession(session)
        check(directory(session.id).mkdirs()) { "Cannot create recording directory" }
        refresh()
        return session.id
    }
    suspend fun discard(owner: String) {
        awaitReady()
        check(!CaptureService.active.value) { "Stop recording before discarding data" }
        dao.sessions().filter { it.owner == owner }.forEach { check(directory(it.id).deleteRecursively()) { "Could not remove all local recording files" } }
        database.runInTransaction { dao.discardSegments(owner); dao.discardSessions(owner) }
        refresh()
    }
    fun directory(id: String) = File(root, id)
    fun segmentFile(id: String, sequence: Int) = File(directory(id), "%06d.wav".format(java.util.Locale.ROOT, sequence))
    fun checkpoint(id: String, sequence: Int) {
        val file = segmentFile(id, sequence)
        dao.insertSegment(ProofDatabase.Segment().apply {
            sessionId = id; this.sequence = sequence; bytes = PcmWave.payload(file); sha256 = PcmWave.hash(file)
        })
        refresh()
    }
    fun finish(id: String, state: String, message: String) {
        dao.finish(id, state, message)
        refresh()
    }
    fun refresh() {
        mutableSessions.value = dao.sessions().map { s ->
            val segments = dao.segments(s.id)
            SavedSession(s.id, s.startedAt, s.state, s.message, s.owner, segments.size, segments.sumOf { it.bytes })
        }
    }
    private fun recover() {
        dao.sessions().forEach { session ->
            val result = SegmentRecovery.inspect(directory(session.id), dao.segments(session.id).associate {
                it.sequence to SegmentRecovery.Expected(it.bytes, it.sha256)
            })
            result.orphans.forEach { checkpoint(session.id, it) }
            val damaged = result.damaged
            val partial = result.partial
            if (session.state == "recording" || damaged || partial) {
                dao.finish(session.id, "interrupted", buildString {
                    append("Recovered finalized audio only. Recording was not restarted.")
                    if (partial) append(" An unfinished buffer is retained but excluded from playback (up to 5 seconds).")
                    if (damaged) append(" Missing or damaged segments detected; files are retained for recovery.")
                })
            }
        }
    }
    fun verifiedFiles(id: String): List<File> {
        val segments = dao.segments(id)
        require(segments.map { it.sequence } == segments.indices.toList()) { "Audio segments are missing" }
        val files = segments.map { segment ->
            segmentFile(id, segment.sequence).also { file ->
                check(PcmWave.payload(file) == segment.bytes && PcmWave.hash(file) == segment.sha256) { "Audio integrity check failed" }
            }
        }
        return files
    }
    fun playable(id: String, destination: File): File {
        PcmWave.concatenate(verifiedFiles(id), destination)
        return destination
    }
    companion object {
        @Volatile private var instance: CaptureStore? = null
        fun get(context: Context): CaptureStore = instance ?: synchronized(this) {
            instance ?: CaptureStore(context.applicationContext).also { instance = it }
        }
    }
}
