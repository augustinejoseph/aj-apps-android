package com.aj.apps.library

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

class LibraryWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) { connectionLock.withLock {
        val store = LibraryStore.get(applicationContext)
        val initial = store.credentials.account() ?: return@withLock Result.success()
        val owner = initial.scope
        if (owner != inputData.getString("owner")) return@withLock Result.success()
        // Appended wakeups coalesce once earlier work has drained the durable queue.
        if (!inputData.getBoolean("refresh", true) && store.dao.operations(owner).none { it.error.isBlank() }) return@withLock Result.success()
        var account = initial
        var http = LibraryHttp(account)
        fun current() {
            if (isStopped) throw CancellationException("Sync stopped")
            check(store.credentials.account()?.token == account.token) { "Account connection changed" }
        }
        try {
            store.syncing.value = true; store.status.value = "Syncing Library"
            if (account.expiresAt.isNotBlank() && Instant.parse(account.expiresAt) < Instant.now().plusSeconds(7 * 86400)) {
                account = store.credentials.rotated(account, http.json("POST", "rotate", JSONObject())); http = LibraryHttp(account)
            }
            for (operation in store.dao.operations(owner)) {
                if (operation.error.isNotBlank()) continue
                if (operation.kind == "import" && LibraryFolder(store).config(owner).optBoolean("wifiOnly", true) &&
                    (applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).isActiveNetworkMetered) continue
                var claimed = false
                store.database.runInTransaction {
                    if (store.dao.operations(owner).any { it.id == operation.id }) { store.sending.add(operation.id); claimed = true }
                }
                if (!claimed) continue
                try {
                    current(); ensureActive()
                    val body = JSONObject(operation.json)
                    store.status.value = when (operation.kind) { "import" -> "Uploading book"; "download" -> "Saving book offline"; else -> "Syncing saved changes" }
                    when (operation.kind) {
                        "mutation" -> {
                            val target = store.remoteId(owner, operation.book)
                            if (store.read(owner, "local-book:$target")?.let(::JSONObject)?.text("remoteId")?.isBlank() == true) continue
                            val remote = http.json("POST", "books/$target/sync", JSONArray().put(body))
                            store.database.runInTransaction {
                                store.dao.acknowledge(owner, operation.id)
                                var merged = remote
                                store.dao.operations(owner).filter { it.kind == "mutation" && store.remoteId(owner, it.book) == target }.forEach { merged = LibraryModel.apply(merged, JSONObject(it.json)) }
                                store.write(owner, "state:${store.remoteId(owner, operation.book)}", merged)
                            }
                        }
                        "import" -> {
                            val file = File(store.directory(owner), body.getString("file"))
                            check(file.isFile) { "The saved upload file is missing" }
                            val response = http.json("POST", "books", body)
                            val book = response.getJSONObject("book"); val id = book.getString("id")
                            if (response.has("uploadUrl")) {
                                http.upload(response.getString("uploadUrl"), file, response.getString("mime")); current()
                                http.json("POST", "books/$id/finalize", JSONObject())
                            }
                            store.completeImport(owner, body.text("localId"), book)
                            // Keep the upload file until the queue receipt commits; a retry deduplicates by hash.
                            store.dao.acknowledge(owner, operation.id)
                            if (body.text("localId").isBlank()) { if (!store.original(owner, id).isFile) check(file.renameTo(store.original(owner, id))) else file.delete() }
                        }
                        "download" -> {
                            val book = http.json("GET", "books/${operation.book}")
                            val id = operation.book
                            if (!store.original(owner, id).isFile) {
                                val url = http.json("GET", "books/$id/file").getString("url")
                                http.download(url, store.original(owner, id), book.getLong("size"), book.getLong("size"), book.getString("hash"))
                            }
                            if (book.text("format") == "mobi" && !store.converted(owner, id).isFile) {
                                val url = http.json("GET", "books/$id/file?kind=converted").getString("url")
                                http.download(url, store.converted(owner, id), 104857600)
                            }
                            val source = if (book.text("sourceVersion").isNotBlank()) http.json("GET", "books/$id/source") else null
                            val version = book.text("activeVersion")
                            if (version.isNotEmpty()) store.write(owner, "cards:$id:$version", http.call("GET", "books/$id/runs/$version/cards"))
                            if (source != null) store.write(owner, "source:$id", source)
                            store.write(owner, "book:$id", store.pendingMetadata(owner, id, book))
                            store.write(owner, "offline:$id", JSONObject().put("sourceVersion", source?.text("version") ?: "").put("cardsVersion", version))
                        }
                        "command" -> {
                            try { http.call(body.getString("method"), body.getString("path"), body.getJSONObject("body")) }
                            catch (e: LibraryHttp.Failure) { if (e.status != 404 || body.text("method") != "DELETE") throw e }
                            if (body.text("method") == "DELETE") {
                                store.removeAssets(owner, operation.book)
                                store.database.runInTransaction {
                                    store.dao.discardBookOperations(owner, operation.book)
                                    listOf("book:", "source:", "state:", "offline:").forEach { store.dao.remove(owner, "$it${operation.book}") }
                                    store.dao.records(owner).filter { it.id.startsWith("cards:${operation.book}:") }.forEach { store.dao.remove(owner, it.id) }
                                }
                                store.original(owner, operation.book).delete(); store.converted(owner, operation.book).delete()
                                store.dao.records(owner).filter { it.id.startsWith("local-book:") && JSONObject(it.json).text("remoteId") == operation.book }.forEach { store.dao.remove(owner, it.id) }
                            }
                        }
                    }
                    store.dao.acknowledge(owner, operation.id); store.refresh()
                } catch (e: LibraryHttp.Failure) {
                    if (e.status == 401 || e.status == 429 || e.status >= 500) throw e
                    store.dao.error(owner, operation.id, e.message ?: "Request failed")
                    // Invalid operations stay visible for explicit retry; unrelated books can still sync.
                } catch (e: IllegalArgumentException) {
                    store.dao.error(owner, operation.id, e.message ?: "Action needs attention")
                } catch (e: IllegalStateException) {
                    store.dao.error(owner, operation.id, e.message ?: "Action needs attention")
                } finally { store.sending.remove(operation.id) }
            }
            current()
            val remoteBooks = JSONArray(http.call("GET", "books"))
            val ids = remoteBooks.objects().map { it.getString("id") }.toSet()
            store.database.runInTransaction {
                remoteBooks.objects().forEach { book ->
                    val id = book.getString("id")
                    store.write(owner, "book:$id", store.pendingMetadata(owner, id, book))
                    var state = book.optJSONObject("state") ?: emptyReadingState()
                    store.dao.operations(owner).filter { it.book == id && it.kind == "mutation" }.forEach { state = LibraryModel.apply(state, JSONObject(it.json)) }
                    store.write(owner, "state:$id", state)
                }
                // A complete owner snapshot establishes deletions. Pending work is retained visibly.
                store.dao.records(owner).filter { it.id.startsWith("book:") && it.id.removePrefix("book:") !in ids }.forEach { row ->
                    val id = row.id.removePrefix("book:")
                    if (store.dao.operations(owner).none { it.book == id }) {
                        store.removeAssets(owner, id)
                        store.dao.remove(owner, row.id); store.dao.remove(owner, "offline:$id"); store.dao.remove(owner, "source:$id"); store.dao.remove(owner, "state:$id")
                        store.dao.records(owner).filter { it.id.startsWith("cards:$id:") }.forEach { store.dao.remove(owner, it.id) }
                        store.original(owner, id).delete(); store.converted(owner, id).delete()
                    }
                }
            }
            store.rememberServerResume(owner, remoteBooks.objects())
            remoteBooks.objects().forEach { book ->
                current(); ensureActive()
                val id = book.getString("id")
                store.write(owner, "runs:$id", http.call("GET", "books/$id/runs"))
            }
            store.write(owner, "settings", http.json("GET", "settings"))
            store.status.value = if (store.dao.operations(owner).isEmpty()) "" else "Some changes need attention in Settings → Sync queue"
            Result.success()
        } catch (e: CancellationException) { throw e }
        catch (e: LibraryHttp.Failure) {
            store.status.value = if (e.status == 401) "Sign in again to sync. Saved books and changes are retained." else e.message ?: "Sync failed"
            if (e.status == 429 || e.status >= 500) Result.retry() else Result.failure()
        } catch (e: Exception) { store.status.value = e.message ?: "Offline. Saved work is retained."; Result.retry() }
        finally { store.syncing.value = false; store.refresh() }
    } }
    companion object { val connectionLock = Mutex() }
}
