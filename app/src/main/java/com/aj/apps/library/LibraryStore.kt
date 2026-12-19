package com.aj.apps.library

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.Room
import androidx.work.*
import com.aj.apps.shared.NativeCredentials
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

class LibraryStore private constructor(private val context: Context) {
    val database = Room.databaseBuilder(context, LibraryDatabase::class.java, "library.db").build()
    val dao = database.library()
    val credentials = NativeCredentials(context, "library")
    val books = MutableStateFlow<List<JSONObject>>(emptyList())
    val operations = MutableStateFlow<List<LibraryDatabase.Operation>>(emptyList())
    val status = MutableStateFlow("")
    val syncing = MutableStateFlow(false)
    val revision = MutableStateFlow(0L)
    val serverResume = MutableStateFlow<String?>(null)
    private var warmedResume = ""
    fun account() = checkNotNull(credentials.account()) { "Sign in to Library first" }
    fun refresh() {
        val owner = credentials.account()?.scope
        books.value = if (owner == null) emptyList() else dao.records(owner).filter { it.id.startsWith("book:") }.map { row ->
            val book = JSONObject(row.json); val id = book.getString("id")
            book.put("state", state(owner, id))
            val marker = read(owner, "offline:$id")?.let(::JSONObject)
            book.put("_offline", marker != null && marker.text("sourceVersion") == book.text("sourceVersion") && marker.text("cardsVersion") == book.text("activeVersion") && original(owner, id).isFile)
        }.sortedByDescending { it.text("createdAt") }
        operations.value = if (owner == null) emptyList() else dao.operations(owner)
        serverResume.value = owner?.let { read(it, "resume") }
        revision.value++
    }
    fun rememberServerResume(owner: String, remote: List<JSONObject>): JSONObject? {
        val target = libraryLastReading(remote)
        if (target == null) dao.remove(owner, "resume") else write(owner, "resume", target)
        if (credentials.account()?.scope == owner) serverResume.value = target?.toString()
        return target
    }
    // Called in the background under the account connection lock, never from the navigation tap.
    fun refreshServerResume(owner: String) {
        val current = account()
        check(current.scope == owner) { "Account changed" }
        val http = LibraryHttp(current)
        val remote = JSONArray(http.call("GET", "books")).objects()
        val target = rememberServerResume(owner, remote) ?: return
        val id = target.getString("book")
        val book = remote.first { it.text("id") == id }
        database.runInTransaction {
            write(owner, "book:$id", pendingMetadata(owner, id, book))
            var state = book.optJSONObject("state") ?: emptyReadingState()
            dao.operations(owner).filter { it.book == id && it.kind == "mutation" }.forEach { state = LibraryModel.apply(state, JSONObject(it.json)) }
            write(owner, "state:$id", state)
        }
        refresh()
        val version = target.getString("version")
        val key = "$owner:$id:${book.text("sourceVersion")}:$version"
        if (warmedResume == key && asset(owner, "source:$id").isFile && (version == "original" || asset(owner, "cards:$id:$version").isFile)) return
        if (book.text("sourceVersion").isNotBlank() && read(owner, "source:$id")?.let(::JSONObject)?.text("version") != book.text("sourceVersion")) {
            write(owner, "source:$id", http.json("GET", "books/$id/source"))
        }
        if (version != "original" && read(owner, "cards:$id:$version") == null) write(owner, "cards:$id:$version", http.call("GET", "books/$id/runs/$version/cards"))
        warmedResume = key
        refresh()
    }
    private fun asset(owner: String, key: String) = File(directory(owner), NativeCredentials.hash(key) + ".json")
    private val assetLock = Any()
    fun read(owner: String, key: String): String? =
        if (key.startsWith("source:") || key.startsWith("cards:") || key.startsWith("runs:")) synchronized(assetLock) { val file = asset(owner, key); if (file.isFile || File(file.path + ".bak").isFile) android.util.AtomicFile(file).openRead().bufferedReader().use { it.readText() } else null }
        else dao.record(owner, key)?.json
    fun write(owner: String, key: String, value: Any) {
        if (key.startsWith("source:") || key.startsWith("cards:") || key.startsWith("runs:")) synchronized(assetLock) {
            val atomic = android.util.AtomicFile(asset(owner, key))
            val output = atomic.startWrite()
            try { output.write(value.toString().toByteArray()); atomic.finishWrite(output) }
            catch (e: Exception) { atomic.failWrite(output); throw e }
        } else dao.put(LibraryDatabase.Record().apply { this.owner = owner; id = key; json = value.toString() })
    }
    fun removeAssets(owner: String, id: String) {
        // The asset filename hashes its logical identity; remove all versions known by the cached runs.
        val runs = read(owner, "runs:$id")?.let(::JSONArray)?.objects() ?: emptyList()
        android.util.AtomicFile(asset(owner, "source:$id")).delete()
        File(directory(owner), "$id.cover").delete()
        runs.forEach { android.util.AtomicFile(asset(owner, "cards:$id:${it.text("id")}")).delete() }
        android.util.AtomicFile(asset(owner, "runs:$id")).delete()
        read(owner, "book:$id")?.let(::JSONObject)?.text("activeVersion")?.takeIf { it.isNotBlank() }?.let { android.util.AtomicFile(asset(owner, "cards:$id:$it")).delete() }
    }
    fun directory(owner: String) = File(context.filesDir, "library/$owner").apply { check(isDirectory || mkdirs()) { "Cannot open Library storage" } }
    fun original(owner: String, id: String): File { UUID.fromString(id); return File(directory(owner), "$id.original") }
    fun converted(owner: String, id: String): File { UUID.fromString(id); return File(directory(owner), "$id.epub") }
    fun state(owner: String, id: String) = read(owner, "state:$id")?.let(::JSONObject) ?: emptyReadingState()
    fun queue(kind: String, book: String, value: JSONObject) {
        val owner = account().scope
        database.runInTransaction {
            if (kind == "command" && value.text("method") == "PATCH" && value.text("path") == "books/$book") {
                read(owner, "book:$book")?.let(::JSONObject)?.let { current ->
                    value.getJSONObject("body").keys().forEach { field -> current.put(field, value.getJSONObject("body").get(field)) }
                    write(owner, "book:$book", current)
                }
            }
            dao.queue(LibraryDatabase.Operation().apply {
                this.owner = owner; id = UUID.randomUUID().toString(); this.book = book; this.kind = kind; json = value.toString(); created = System.currentTimeMillis()
            })
        }
        refresh(); enqueue(owner, refresh = false)
    }
    fun mutate(book: String, mutation: JSONObject) {
        val owner = account().scope
        require(mutation.text("version").length <= 100) { "Invalid reading version" }
        if (mutation.text("kind") != "progress") {
            require(mutation.text("text").length <= 20000) { "Notes and highlights must be at most 20,000 characters" }
            require(mutation.text("target").length in 1..200) { "Invalid passage" }
        }
        database.runInTransaction {
            write(owner, "state:$book", LibraryModel.apply(state(owner, book), mutation))
            dao.queue(LibraryDatabase.Operation().apply {
                this.owner = owner; id = mutation.getString("id"); this.book = book; kind = "mutation"; json = mutation.toString(); created = System.currentTimeMillis()
            })
        }
        refresh(); enqueue(owner, refresh = false)
    }
    fun pendingMetadata(owner: String, id: String, book: JSONObject): JSONObject {
        dao.operations(owner).filter { it.kind == "command" && it.book == id }.forEach { operation ->
            val request = JSONObject(operation.json)
            if (request.text("method") == "PATCH" && request.text("path") == "books/$id") {
                val fields = request.getJSONObject("body")
                fields.keys().forEach { book.put(it, fields.get(it)) }
            }
        }
        return book
    }
    fun command(book: String, method: String, path: String, body: JSONObject = JSONObject()) = queue("command", book,
        JSONObject().put("method", method).put("path", path).put("body", body))
    fun download(id: String) = queue("download", id, JSONObject())
    fun import(uri: Uri) {
        val owner = account().scope
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: error("Could not read the selected file name")
        require(name.substringAfterLast('.').lowercase() in listOf("pdf", "epub", "mobi")) { "Choose a PDF, EPUB or MOBI book" }
        val id = UUID.randomUUID().toString()
        val file = File(directory(owner), "$id.upload")
        val part = File(file.path + ".part")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            require(directory(owner).usableSpace > 108_003_328) { "Free at least 103 MiB before importing" }
            var size = 0L
            context.contentResolver.openInputStream(uri)!!.use { input -> part.outputStream().use { output ->
                val bytes = ByteArray(65536)
                while (true) {
                    val count = input.read(bytes); if (count < 0) break
                    size += count; require(size <= 104857600) { "Books must be at most 100 MiB" }
                    output.write(bytes, 0, count); digest.update(bytes, 0, count)
                }; output.fd.sync()
            } }
            require(size > 0) { "This file is empty" }; check(part.renameTo(file))
            val body = JSONObject().put("name", name).put("size", size).put("hash", digest.digest().joinToString("") { "%02x".format(it) }).put("file", file.name)
            queue("import", "", body)
        } catch (e: Exception) {
            // Scheduling can fail after the outbox commits; its staged original must survive.
            val queued = runCatching { dao.operations(owner).any { it.kind == "import" && JSONObject(it.json).text("file") == file.name } }.getOrDefault(true)
            if (!queued) file.delete()
            throw e
        }
        finally { part.delete() }
    }
    fun cancelOperation(id: String) {
        val owner = account().scope
        val operation = dao.operations(owner).firstOrNull { it.id == id } ?: return
        require(operation.kind != "mutation") { "Saved reading changes are retained until they sync" }
        dao.acknowledge(owner, id)
        if (operation.kind == "import") File(directory(owner), JSONObject(operation.json).getString("file")).delete()
        refresh(); enqueue(owner)
    }
    fun retry() {
        val owner = account().scope
        dao.operations(owner).forEach { dao.error(owner, it.id, "") }
        refresh(); enqueue(owner)
    }
    fun enqueue(owner: String = account().scope, refresh: Boolean = true) {
        val request = OneTimeWorkRequestBuilder<LibraryWorker>().setInputData(workDataOf("owner" to owner, "refresh" to refresh))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).addTag("library:$owner").build()
        WorkManager.getInstance(context).enqueueUniqueWork("library:$owner", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
    fun discard(owner: String) {
        check(directory(owner).deleteRecursively()) { "Could not remove downloaded Library files" }
        database.runInTransaction { dao.discardOperations(owner); dao.discardRecords(owner) }
    }
    companion object {
        @Volatile private var instance: LibraryStore? = null
        fun get(context: Context): LibraryStore = instance ?: synchronized(this) { instance ?: LibraryStore(context.applicationContext).also { instance = it } }
    }
}
