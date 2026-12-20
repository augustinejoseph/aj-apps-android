package com.aj.apps.journal

import com.aj.apps.shared.NativeCredentials
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.work.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

class JournalStore private constructor(private val context: Context) {
    val database = Room.databaseBuilder(context, JournalDatabase::class.java, "journal.db").addMigrations(TAG_MIGRATION).build()
    val dao = database.journal()
    val records = MutableStateFlow<List<JournalDatabase.Record>>(emptyList())
    val tags = MutableStateFlow<List<String>>(emptyList())
    val status = MutableStateFlow("Saved entries are available offline")
    val syncing = MutableStateFlow(false)
    private fun account() = checkNotNull(NativeCredentials(context).account()) { "Sign in before creating Journal entries" }
    suspend fun discard(owner: String) {
        check(!CaptureService.active.value) { "Stop recording before discarding data" }
        CaptureStore.get(context).discard(owner)
        check(mediaDirectory(owner).deleteRecursively()) { "Could not remove all local media" }
        database.runInTransaction { dao.discardMutations(owner); dao.discardRecords(owner); dao.discardTags(owner) }
    }
    fun refresh() {
        val owner = NativeCredentials(context).account()?.scope
        val rows = if (owner == null) emptyList() else dao.records(owner)
        tags.value = if (owner == null) emptyList() else uniqueJournalTags(dao.tags(owner).map { it.name } + rows.flatMap { row ->
            val tags = JSONObject(row.json).optJSONArray("tags") ?: JSONArray()
            (0 until tags.length()).map { tags.getString(it) }
        }).sortedBy(::journalTagKey)
        records.value = rows.sortedByDescending { JSONObject(it.json).optString("createdAt") }
    }
    fun createTag(value: String): String {
        val owner = account().scope
        val name = cleanJournalTag(value)
        require(name.isNotEmpty() && name.length <= 60) { "Use a tag of 1–60 characters" }
        val key = journalTagKey(name)
        dao.insertTag(JournalDatabase.Tag().apply { this.owner = owner; this.key = key; this.name = name; pending = true })
        refresh()
        enqueue(owner)
        return dao.tags(owner).first { it.key == key }.name
    }
    private fun rememberEntryTags(value: JSONObject) {
        val values = value.optJSONArray("tags") ?: JSONArray()
        val names = uniqueJournalTags((0 until values.length()).map { values.getString(it) })
        require(names.size <= 30 && names.all { it.length <= 60 }) { "Use at most 30 tags of 60 characters" }
        val owner = account().scope
        names.forEach { name -> dao.insertTag(JournalDatabase.Tag().apply { this.owner = owner; key = journalTagKey(name); this.name = name; pending = true }) }
        value.put("tags", JSONArray(names))
    }
    fun mediaDirectory(owner: String): File = File(context.filesDir, "journal-media/$owner").apply { check(isDirectory || mkdirs()) { "Cannot open media storage" } }
    fun mediaFile(owner: String, id: String): File {
        UUID.fromString(id)
        return File(mediaDirectory(owner), id)
    }
    fun save(value: JSONObject, kind: String = "save") {
        val account = account()
        val id = value.getString("id")
        require(value.optString("title").length <= 200 && value.optString("body").length <= 200_000) { "Entry is too long" }
        val tags = value.optJSONArray("tags") ?: JSONArray()
        require(tags.length() <= 30 && (0 until tags.length()).all { tags.getString(it).length <= 60 }) { "Use at most 30 tags of 60 characters" }
        rememberEntryTags(value)
        val record = JournalDatabase.Record().apply { owner = account.scope; this.id = id; json = value.toString(); status = "Waiting to upload" }
        val mutation = JournalDatabase.Mutation().apply { owner = account.scope; entryId = id; operationId = UUID.randomUUID().toString(); json = value.toString(); this.kind = kind; createdAt = System.currentTimeMillis() }
        database.runInTransaction { dao.putRecord(record); dao.putMutation(mutation) }
        refresh()
        enqueue(account.scope)
    }
    fun draft(value: JSONObject) {
        val owner = account().scope
        val id = value.getString("id")
        rememberEntryTags(value)
        value.put("_draft", true)
        database.runInTransaction {
            dao.putRecord(JournalDatabase.Record().apply { this.owner = owner; this.id = id; json = value.toString(); status = "Draft saved locally" })
            dao.putMutation(JournalDatabase.Mutation().apply { this.owner = owner; entryId = id; operationId = UUID.randomUUID().toString(); json = value.toString(); kind = "draft"; createdAt = System.currentTimeMillis() })
        }
        refresh()
    }
    fun restore(value: JSONObject) {
        val owner = account().scope
        val copy = JSONObject(value.toString())
        val id = UUID.randomUUID().toString()
        val media = copy.optJSONArray("media") ?: JSONArray()
        val restoredIds = mutableMapOf<String, String>()
        repeat(media.length()) { index ->
            val item = media.getJSONObject(index)
            val source = mediaFile(owner, item.getString("id"))
            check(source.isFile) { "Original media is not saved on this device; this entry cannot be restored here" }
            val mediaId = UUID.randomUUID().toString()
            val target = mediaFile(owner, mediaId)
            check(target.parentFile!!.usableSpace > source.length() + 2_000_000) { "Not enough storage" }
            val part = File(target.path + ".part")
            source.inputStream().use { input -> part.outputStream().use { output -> input.copyTo(output); output.fd.sync() } }
            check(part.renameTo(target)) { "Could not restore media" }
            restoredIds[item.getString("id")] = mediaId
            item.put("id", mediaId)
        }
        copy.optJSONArray("photoOrder")?.let { order -> copy.put("photoOrder", JSONArray((0 until order.length()).mapNotNull { restoredIds[order.getString(it)] })) }
        save(copy.put("id", id).put("deleted", false).put("remote", false).put("nativeVersion", 0).put("_draft", false))
    }
    fun newEntry(kind: String = "text") = JSONObject().put("id", UUID.randomUUID().toString()).put("kind", kind)
        .put("createdAt", Instant.now().toString()).put("title", "").put("body", "").put("tags", JSONArray())
        .put("nativeVersion", 0).put("remote", false).put("media", JSONArray())
    fun importPhotos(uris: List<Uri>, title: String, body: String, entryId: String? = null, publish: Boolean = true, photoOrder: List<String>? = null) {
        require(uris.isNotEmpty() && uris.size <= 20) { "Select between 1 and 20 photos" }
        val owner = account().scope
        val entry = if (entryId == null) newEntry("photo").put("title", title).put("body", body)
            else JSONObject(checkNotNull(dao.record(owner, entryId)) { "Entry is unavailable" }.json)
        require(!entry.optBoolean("deleted")) { "Entry was deleted" }
        val media = entry.getJSONArray("media")
        val nextSequence = (0 until media.length()).map { media.getJSONObject(it) }.filter { it.optString("kind") == "photo" }.maxOfOrNull { it.getInt("sequence") }?.plus(1) ?: 0
        draft(entry)
        val imported = mutableMapOf<String, String>()
        uris.forEachIndexed { index, uri ->
            val mime = context.contentResolver.getType(uri) ?: error("Unknown photo type")
            require(mime in listOf("image/jpeg", "image/png", "image/webp", "image/heic", "image/heif")) { "Unsupported photo type" }
            val id = UUID.randomUUID().toString()
            val file = mediaFile(owner, id)
            val part = File(file.path + ".part")
            try {
                check(file.parentFile!!.usableSpace > 27_000_000) { "Not enough storage for a photo" }
                context.contentResolver.openInputStream(uri)!!.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var bytes = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            bytes += count
                            require(bytes <= 25_000_000) { "Each photo must be at most 25 MB" }
                            output.write(buffer, 0, count)
                        }
                        output.fd.sync()
                    }
                }
                require(part.length() > 0) { "Photo is empty" }
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(part.path, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Photo cannot be decoded" }
                check(part.renameTo(file)) { "Could not save photo" }
                imported[uri.toString()] = id
                media.put(JSONObject().put("id", id).put("kind", "photo").put("sequence", nextSequence + index).put("mime", mime).put("size", file.length()))
                draft(entry)
            } finally { part.delete() }
        }
        if (photoOrder != null) entry.put("photoOrder", JSONArray(photoOrder.map { imported[it] ?: it }.filter { id -> journalOrderedPhotos(entry).any { it.getString("id") == id } }.distinct()))
        if (publish) save(entry.put("_draft", false)) else draft(entry)
    }
    fun importRecording(session: CaptureStore.SavedSession) {
        val owner = account().scope
        require(session.owner == owner && session.state != "recording") { "Recording belongs to another account or is still active" }
        val capture = CaptureStore.get(context)
        // Stable entry/media identities make adding the same recording twice idempotent.
        if (dao.record(owner, session.id) != null) return
        val entry = newEntry("audio").put("id", session.id).put("title", "Voice entry").put("createdAt", Instant.ofEpochMilli(session.startedAt).toString())
        val media = entry.getJSONArray("media")
        require(session.segments > 0)
        val sources = capture.verifiedFiles(session.id)
        require(sources.size == session.segments)
        sources.forEachIndexed { sequence, source ->
            val id = UUID.nameUUIDFromBytes("${session.id}:$sequence".toByteArray()).toString()
            val destination = mediaFile(owner, id)
            check(destination.parentFile!!.usableSpace > source.length() + 2_000_000) { "Not enough storage" }
            val part = File(destination.path + ".part")
            source.inputStream().use { input -> part.outputStream().use { output -> input.copyTo(output); output.fd.sync() } }
            check(part.renameTo(destination)) { "Could not save recording" }
            media.put(JSONObject().put("id", id).put("kind", "audio").put("sequence", sequence).put("mime", "audio/wav").put("size", destination.length()))
        }
        save(entry)
    }
    suspend fun photo(owner: String, entryId: String, mediaId: String): File = withContext(Dispatchers.IO) {
        check(account().scope == owner) { "Account changed" }
        val entry = JSONObject(checkNotNull(dao.record(owner, entryId)).json)
        val media = entry.optJSONArray("media") ?: JSONArray()
        val item = (0 until media.length()).map { media.getJSONObject(it) }.first { it.getString("id") == mediaId && it.optString("kind") == "photo" }
        val file = mediaFile(owner, mediaId)
        val size = item.getLong("size")
        // Cached photos stay usable while the sync worker owns the connection lock.
        if (file.isFile && file.length() == size) return@withContext file
        JournalWorker.connectionLock.withLock {
            val current = account()
            check(current.scope == owner) { "Account changed" }
            val latest = JSONObject(checkNotNull(dao.record(owner, entryId)).json)
            check(!latest.optBoolean("deleted")) { "Deleted photo is not available offline" }
            if (!file.isFile || file.length() != size) {
                check(file.parentFile!!.usableSpace > size + 2_000_000) { "Not enough storage" }
                val http = JournalHttp(current)
                val url = http.json("GET", "entries/$entryId/media/$mediaId").getString("url")
                http.download(url, file, size)
            }
            file
        }
    }
    fun enqueue(owner: String = account().scope, download: String? = null) {
        val work = OneTimeWorkRequestBuilder<JournalWorker>().setInputData(workDataOf("owner" to owner, "download" to download))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).addTag("journal:$owner").build()
        WorkManager.getInstance(context).enqueueUniqueWork("journal:$owner", ExistingWorkPolicy.APPEND_OR_REPLACE, work)
    }
    companion object {
        internal val TAG_MIGRATION = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS tags (owner TEXT NOT NULL, `key` TEXT NOT NULL, name TEXT NOT NULL, pending INTEGER NOT NULL, PRIMARY KEY(owner, `key`))")
            }
        }
        @Volatile private var instance: JournalStore? = null
        fun get(context: Context): JournalStore = instance ?: synchronized(this) { instance ?: JournalStore(context.applicationContext).also { instance = it } }
    }
}
