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

class LibraryStore private constructor(internal val context: Context) {
    internal val sending = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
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
        books.value = if (owner == null) emptyList() else dao.records(owner).filter { it.id.startsWith("book:") || it.id.startsWith("local-book:") && JSONObject(it.json).text("remoteId").isBlank() }.map { row ->
            val book = JSONObject(row.json); val id = book.getString("id")
            book.put("state", state(owner, id))
            book.put("_offline", if (book.text("format") == "mobi") converted(owner, id).isFile else original(owner, id).isFile)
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
        if (version == "file") {
            val converted = book.text("format") == "mobi"
            val file = if (converted) converted(owner, id) else original(owner, id)
            if (!file.isFile) {
                val url = http.json("GET", "books/$id/file" + if (converted) "?kind=converted" else "").getString("url")
                http.download(url, file, if (converted) 104857600 else book.getLong("size"), if (converted) null else book.getLong("size"), if (converted) null else book.text("hash"))
            }
            warmedResume = key; refresh(); return
        }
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
    fun remoteId(owner: String, id: String): String = read(owner, "local-book:$id")?.let(::JSONObject)?.text("remoteId")?.takeIf { it.isNotBlank() } ?: id
    fun book(owner: String, id: String): JSONObject? = read(owner, "book:${remoteId(owner, id)}")?.let(::JSONObject)
        ?: read(owner, "local-book:$id")?.let(::JSONObject)
    fun original(owner: String, id: String): File { UUID.fromString(id); return File(directory(owner), "$id.original") }
    fun converted(owner: String, id: String): File { UUID.fromString(id); return File(directory(owner), "$id.epub") }
    fun state(owner: String, id: String) = read(owner, "state:${remoteId(owner, id)}")?.let(::JSONObject) ?: emptyReadingState()
    fun queue(kind: String, book: String, value: JSONObject) {
        val owner = account().scope
        database.runInTransaction {
            if (kind == "command" && value.text("method") == "PATCH" && value.text("path") == "books/$book") {
                read(owner, "book:$book")?.let(::JSONObject)?.let { current ->
                    value.getJSONObject("body").keys().forEach { field -> current.put(field, value.getJSONObject("body").get(field)) }
                    write(owner, "book:$book", current)
                }
            }
            dao.operations(owner).filter { it.book == book && it.kind == kind && it.id !in sending }.asReversed().forEach { old ->
                val previous = JSONObject(old.json)
                if (kind == "download" || kind == "command" && value.text("method") == "PATCH" && previous.text("method") == "PATCH" && previous.text("path") == value.text("path")) {
                    if (kind == "command") {
                        val fields = previous.getJSONObject("body")
                        val latest = value.getJSONObject("body")
                        fields.keys().forEach { field -> if (!latest.has(field)) latest.put(field, fields.get(field)) }
                    }
                    dao.acknowledge(owner, old.id)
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
        saveMutation(owner, book, mutation)
        refresh(); enqueue(owner, refresh = false)
    }
    internal fun saveMutation(owner: String, id: String, mutation: JSONObject) {
        val book = remoteId(owner, id)
        require(mutation.text("version").length <= 100) { "Invalid reading version" }
        if (mutation.text("kind") != "progress") {
            require(mutation.text("text").length <= 20000) { "Notes and highlights must be at most 20,000 characters" }
            require(mutation.text("target").length in 1..200) { "Invalid passage" }
        }
        database.runInTransaction {
            val next = LibraryModel.apply(state(owner, book), mutation)
            val queued = JSONObject(mutation.toString())
            val previous = dao.operations(owner).filter { operation ->
                if (operation.book != book || operation.kind != "mutation" || operation.id in sending) false
                else JSONObject(operation.json).let { old -> old.text("kind") == mutation.text("kind") && old.text("version") == mutation.text("version") &&
                    (mutation.text("kind") == "progress" || old.text("annotationId") == mutation.text("annotationId")) }
            }
            if (mutation.text("kind") == "progress") {
                val position = next.getJSONObject("progress").getJSONObject(mutation.text("version"))
                listOf("epoch", "completed", "furthest", "location", "finished").forEach { queued.put(it, position.get(it)) }
                queued.put("at", position.getString("locationAt"))
                queued.put("reset", mutation.optBoolean("reset") || previous.any { JSONObject(it.json).let { old -> old.optBoolean("reset") && old.text("epoch") == position.text("epoch") } })
            } else if (previous.isNotEmpty()) queued.put("baseRevision", JSONObject(previous.first().json).optInt("baseRevision"))
            previous.forEach { dao.acknowledge(owner, it.id) }
            write(owner, "state:$book", next)
            dao.queue(LibraryDatabase.Operation().apply {
                this.owner = owner; this.id = mutation.getString("id"); this.book = book; kind = "mutation"; json = queued.toString(); created = System.currentTimeMillis()
            })
        }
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
    fun import(uri: Uri, allowSimilar: Boolean = false) {
        val owner = account().scope
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: error("Could not read the selected file name")
        stageImport(owner, name, allowSimilar = allowSimilar) { context.contentResolver.openInputStream(uri) ?: error("Cannot open book") }
        refresh(); enqueue(owner, refresh = false)
    }
    private val importLock = Any()
    internal fun stageImport(owner: String, name: String, expectedHash: String? = null, allowSimilar: Boolean = false, input: () -> java.io.InputStream): String = synchronized(importLock) {
        val format = name.substringAfterLast('.').lowercase(java.util.Locale.ROOT)
        require(format in listOf("pdf", "epub", "mobi")) { "Choose a PDF, EPUB or MOBI book" }
        val id = UUID.randomUUID().toString()
        val file = File(directory(owner), "$id.original")
        val part = File(file.path + ".part")
        try {
            require(directory(owner).usableSpace > 108_003_328) { "Free at least 103 MiB before importing" }
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            input().use { source -> part.outputStream().use { output ->
                val bytes = ByteArray(65536)
                while (true) {
                    val count = source.read(bytes); if (count < 0) break
                    size += count; require(size <= 104857600) { "Books must be at most 100 MiB" }
                    output.write(bytes, 0, count); digest.update(bytes, 0, count)
                }; output.fd.sync()
            } }
            require(size > 0) { "This file is empty" }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!expectedHash.isNullOrBlank() && hash != expectedHash) throw ChangedEdition()
            val existing = dao.records(owner).firstOrNull {
                (it.id.startsWith("book:") || it.id.startsWith("local-book:")) && JSONObject(it.json).text("hash") == hash
            }
            if (existing != null) {
                val book = JSONObject(existing.json)
                // A rediscovered original makes an existing server book available without extraction/download.
                val destination = original(owner, book.text("id"))
                if (!destination.isFile) check(part.renameTo(destination)) { "Cannot save original" }
                return@synchronized book.text("id")
            }
            var title = name.substringBeforeLast('.'); var author = ""
            if (format == "epub") LibraryEpub(part).use { epub -> title = epub.title.ifBlank { title }; author = epub.author }
            if (format == "pdf") android.os.ParcelFileDescriptor.open(part, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                android.graphics.pdf.PdfRenderer(descriptor).use { require(it.pageCount in 1..5000) { "PDF must have 1–5000 pages" } }
            }
            if (format == "mobi") java.io.RandomAccessFile(part, "r").use {
                require(it.length() >= 78) { "Invalid MOBI file" }; it.seek(60)
                val signature = ByteArray(8); it.readFully(signature)
                require(String(signature, Charsets.US_ASCII) in listOf("BOOKMOBI", "TEXtREAd")) { "Invalid MOBI file" }
            }
            if (!allowSimilar) {
                val similar = dao.records(owner).asSequence()
                    .filter { it.id.startsWith("book:") || it.id.startsWith("local-book:") }
                    .map { JSONObject(it.json) }
                    .firstOrNull { librarySimilarTitle(title, it.text("title")) }
                if (similar != null) throw SimilarBook(similar.text("title"))
            }
            check(part.renameTo(file)) { "Could not save book" }
            val book = JSONObject().put("id", id).put("title", title).put("author", author)
                .put("format", format).put("size", size).put("hash", hash).put("_local", true).put("status", "Waiting to upload")
                .put("createdAt", java.time.Instant.now().toString()).put("categories", JSONArray())
            val body = JSONObject().put("name", name).put("size", size).put("hash", hash).put("file", file.name).put("localId", id)
            database.runInTransaction {
                write(owner, "local-book:$id", book)
                dao.queue(LibraryDatabase.Operation().apply {
                    this.owner = owner; this.id = UUID.randomUUID().toString(); this.book = id; kind = "import"; json = body.toString(); created = System.currentTimeMillis()
                })
            }
            id
        } catch (e: Exception) {
            if (read(owner, "local-book:$id") == null) file.delete()
            throw e
        } finally { part.delete() }
    }
    internal fun completeImport(owner: String, localId: String, remote: JSONObject) {
        val id = remote.getString("id")
        if (localId.isNotBlank() && id != localId) {
            val source = original(owner, localId); val destination = original(owner, id)
            if (!destination.isFile) {
                // Hard links keep an open local reader valid without storing a second original.
                try { android.system.Os.link(source.path, destination.path) }
                catch (_: android.system.ErrnoException) {
                    val part = File(destination.path + ".part")
                    try {
                        source.inputStream().use { input -> part.outputStream().use { output -> input.copyTo(output); output.fd.sync() } }
                        check(part.renameTo(destination)) { "Cannot retain uploaded original" }
                    } finally { part.delete() }
                }
            }
        }
        database.runInTransaction {
            if (localId.isNotBlank()) {
                val local = read(owner, "local-book:$localId")?.let(::JSONObject) ?: error("Local book is missing")
                local.put("remoteId", id); write(owner, "local-book:$localId", local)
                dao.operations(owner).filter { it.kind == "mutation" && it.book == localId }.forEach { operation ->
                    operation.book = id; dao.queue(operation)
                }
            }
            write(owner, "book:$id", pendingMetadata(owner, id, remote))
            var state = remote.optJSONObject("state") ?: emptyReadingState()
            dao.operations(owner).filter { it.kind == "mutation" && it.book == id }.forEach { state = LibraryModel.apply(state, JSONObject(it.json)) }
            write(owner, "state:$id", state)
        }
    }
    fun cancelOperation(id: String) {
        val owner = account().scope
        val operation = dao.operations(owner).firstOrNull { it.id == id } ?: return
        require(operation.kind != "mutation") { "Saved reading changes are retained until they sync" }
        dao.acknowledge(owner, id)
        if (operation.kind == "import") {
            val body = JSONObject(operation.json)
            if (body.text("localId").isBlank()) File(directory(owner), body.getString("file")).delete()
            else read(owner, "local-book:${body.text("localId")}")?.let(::JSONObject)?.let {
                write(owner, "local-book:${body.text("localId")}", it.put("status", "Local only"))
            }
        }
        refresh(); enqueue(owner)
    }
    fun uploadLocal(id: String) {
        val owner = account().scope
        val book = read(owner, "local-book:$id")?.let(::JSONObject) ?: return
        if (book.text("remoteId").isNotBlank() || dao.operations(owner).any { it.kind == "import" && it.book == id }) return
        val body = JSONObject().put("name", book.text("title") + "." + book.text("format")).put("size", book.getLong("size"))
            .put("hash", book.text("hash")).put("file", "$id.original").put("localId", id)
        queue("import", id, body)
        write(owner, "local-book:$id", book.put("status", "Waiting to upload")); refresh()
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
        if (LibraryFolder(this).config(owner).optBoolean("wifiOnly", true) && dao.operations(owner).any { it.kind == "import" && it.error.isBlank() }) {
            val upload = OneTimeWorkRequestBuilder<LibraryWorker>().setInputData(workDataOf("owner" to owner, "refresh" to false))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).addTag("library:$owner").build()
            WorkManager.getInstance(context).enqueueUniqueWork("library-upload:$owner", ExistingWorkPolicy.KEEP, upload)
        }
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
