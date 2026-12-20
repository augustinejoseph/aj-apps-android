package com.aj.apps.journal

import com.aj.apps.shared.NativeCredentials
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.util.UUID

class JournalWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) { connectionLock.withLock {
        val credentials = NativeCredentials(applicationContext)
        val initial = try { credentials.account() } catch (_: Exception) { return@withLock Result.failure() }
        if (initial == null || initial.scope != inputData.getString("owner")) return@withLock Result.success()
        var account: NativeCredentials.Account = initial
        val store = JournalStore.get(applicationContext)
        var http = JournalHttp(account)
        fun current() {
            check(!isStopped) { "Sync stopped" }
            check(credentials.account()?.let { it.scope == account.scope && it.token == account.token } == true) { "Account changed" }
        }
        try {
            current()
            store.syncing.value = true
            if (account.expiresAt.isNotBlank() && java.time.Instant.parse(account.expiresAt).isBefore(java.time.Instant.now().plusSeconds(7 * 24 * 60 * 60))) {
                account = credentials.rotated(account, http.json("POST", "rotate", JSONObject()))
                http = JournalHttp(account)
            }
            store.status.value = "Synchronizing tags"
            for (tag in store.dao.tags(account.scope).filter { it.pending }) {
                current(); ensureActive()
                val result = http.json("POST", "tags", JSONObject().put("name", tag.name))
                current()
                store.dao.acknowledgeTag(account.scope, tag.key, result.getString("name"))
            }
            store.status.value = "Uploading saved changes"
            for (mutation in store.dao.mutations(account.scope)) {
                if (mutation.kind == "draft") continue
                current(); ensureActive()
                var editAttempt = mutation.kind == "delete"
                val entry = JSONObject(mutation.json)
                store.dao.status(account.scope, mutation.entryId, "Uploading")
                try {
                    if (mutation.kind == "delete") {
                        try { http.json("DELETE", "entries/${mutation.entryId}", JSONObject().put("baseVersion", entry.optInt("nativeVersion"))) }
                        catch (e: JournalHttp.Failure) { if (e.status != 404) throw e }
                        entry.put("deleted", true).put("remote", true)
                    } else {
                        if (!entry.optBoolean("remote")) {
                            http.json("POST", "entries", JSONObject().put("id", mutation.entryId).put("createdAt", entry.getString("createdAt"))
                                .put("kind", entry.getString("kind")).put("title", entry.optString("title")).put("body", entry.optString("body")))
                        }
                        val media = entry.getJSONArray("media")
                        repeat(media.length()) { index ->
                            current(); ensureActive()
                            val item = media.getJSONObject(index)
                            val file = store.mediaFile(account.scope, item.getString("id"))
                            val response = http.json("POST", "entries/${mutation.entryId}/media", item)
                            if (!response.optBoolean("uploaded")) {
                                check(file.isFile && file.length() == item.getLong("size")) { "Original media is missing from this device" }
                                http.upload(response.getString("url"), file, item.getString("mime"))
                                current()
                                http.json("POST", "entries/${mutation.entryId}/media/${item.getString("id")}", JSONObject())
                            }
                        }
                        current()
                        when (entry.getString("kind")) {
                            "audio" -> http.json("POST", "entries/${mutation.entryId}/seal", JSONObject().put("count", (0 until media.length()).count { media.getJSONObject(it).optString("kind") == "audio" }))
                            "photo" -> http.json("POST", "entries/${mutation.entryId}/photos-complete", JSONObject().put("count", (0 until media.length()).count { media.getJSONObject(it).optString("kind") == "photo" }))
                        }
                        editAttempt = true
                        val result = http.json("PATCH", "entries/${mutation.entryId}", JSONObject().put("baseVersion", entry.optInt("nativeVersion"))
                            .put("title", entry.optString("title")).put("body", entry.optString("body")).put("tags", entry.getJSONArray("tags")).put("photoOrder", entry.optJSONArray("photoOrder") ?: org.json.JSONArray()))
                        entry.put("nativeVersion", result.optInt("nativeVersion")).put("remote", true)
                    }
                    store.database.runInTransaction {
                        if (store.dao.mutation(account.scope, mutation.entryId)?.operationId == mutation.operationId) {
                            store.dao.putRecord(JournalDatabase.Record().apply { owner = account.scope; id = mutation.entryId; json = entry.toString(); status = "Synchronized" })
                            store.dao.acknowledge(account.scope, mutation.entryId, mutation.operationId)
                        } else {
                            // Rebase edits saved during this upload onto our acknowledged version, preserving their contents.
                            store.dao.mutation(account.scope, mutation.entryId)?.let { newer ->
                                val value = JSONObject(newer.json).put("nativeVersion", entry.optInt("nativeVersion")).put("remote", true)
                                newer.json = value.toString()
                                store.dao.putMutation(newer)
                                store.dao.record(account.scope, mutation.entryId)?.let { local -> local.json = value.toString(); store.dao.putRecord(local) }
                            }
                        }
                    }
                } catch (e: JournalHttp.Failure) {
                    if ((e.status == 409 && editAttempt) || e.status == 410 || (e.status == 404 && editAttempt)) {
                        if (mutation.kind == "save") preserveConflict(store, account, http, entry, mutation.operationId, ::current)
                        store.database.runInTransaction {
                            if (store.dao.mutation(account.scope, mutation.entryId)?.operationId == mutation.operationId) {
                                store.dao.acknowledge(account.scope, mutation.entryId, mutation.operationId)
                                store.dao.status(account.scope, mutation.entryId, "Conflict retained; original will refresh")
                            }
                        }
                    } else throw e
                }
            }
            store.status.value = "Downloading Journal metadata"
            var cursor: String? = null
            do {
                current(); ensureActive()
                val page = http.json("GET", "snapshot${cursor?.let { "?after=$it" } ?: ""}")
                val entries = page.getJSONArray("entries")
                repeat(entries.length()) { index ->
                    val entry = entries.getJSONObject(index)
                    val id = entry.getString("id")
                    if (!entry.has("media")) entry.put("media", org.json.JSONArray())
                    entry.put("remote", true)
                    store.database.runInTransaction {
                        if (entry.optBoolean("deleted")) {
                            store.dao.record(account.scope, id)?.let { previous ->
                                val retained = JSONObject(previous.json)
                                listOf("title", "body", "tags", "media", "photoOrder").forEach { key -> if (retained.has(key)) entry.put(key, retained.get(key)) }
                            }
                        }
                        if (store.dao.mutation(account.scope, id) == null) store.dao.putRecord(JournalDatabase.Record().apply {
                            owner = account.scope; this.id = id; json = entry.toString(); status = when {
                                entry.optBoolean("deleted") -> "Synchronized"
                                !entry.isNull("error") && entry.optString("error").isNotBlank() -> "Failed: ${entry.optString("error") }"
                                entry.optString("upload") != "complete" -> "Server upload: ${entry.optString("upload") }"
                                entry.optString("writing") == "processing" || entry.optString("transcription") == "processing" -> "Processing on web"
                                else -> "Synchronized"
                            }
                        })
                    }
                }
                cursor = if (page.isNull("next")) null else page.getString("next")
            } while (cursor != null)
            current()
            val tags = org.json.JSONArray(http.call("GET", "tags"))
            current()
            repeat(tags.length()) { index ->
                val name = tags.getString(index)
                store.dao.insertTag(JournalDatabase.Tag().apply { owner = account.scope; key = journalTagKey(name); this.name = name; pending = false })
            }
            inputData.getString("download")?.let { id ->
                current()
                val record = store.dao.record(account.scope, id) ?: error("Entry is unavailable")
                val entry = JSONObject(record.json)
                check(!entry.optBoolean("deleted")) { "Entry was deleted" }
                val media = entry.getJSONArray("media")
                repeat(media.length()) { index ->
                    current(); ensureActive()
                    val item = media.getJSONObject(index)
                    val file = store.mediaFile(account.scope, item.getString("id"))
                    val size = item.getLong("size")
                    if (!file.isFile || file.length() != size) {
                        check(file.parentFile!!.usableSpace > size + 2_000_000) { "Not enough free storage" }
                        val url = http.json("GET", "entries/$id/media/${item.getString("id")}").getString("url")
                        http.download(url, file, size)
                    }
                }
                store.dao.status(account.scope, id, "Available offline")
            }
            store.status.value = "Synchronized"
            store.refresh()
            Result.success()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            val failure = e as? JournalHttp.Failure
            val blocked = failure?.status in listOf(400, 401, 403, 404, 409, 410, 413, 422) || e is IllegalStateException || e is IllegalArgumentException
            val label = if (failure?.status in listOf(401, 403)) "Sign in again; local changes are retained" else if (blocked) "Failed: ${e.message}" else "Waiting to upload: ${e.message}"
            store.status.value = label
            store.dao.mutations(account.scope).filter { it.kind != "draft" }.forEach { store.dao.status(account.scope, it.entryId, label) }
            store.refresh()
            if (blocked) Result.failure() else Result.retry()
        } finally { store.syncing.value = false }
    } }
    private fun preserveConflict(store: JournalStore, account: NativeCredentials.Account, http: JournalHttp, entry: JSONObject, operation: String, current: () -> Unit) {
        val copy = JSONObject(entry.toString())
        val id = UUID.nameUUIDFromBytes("conflict:$operation".toByteArray()).toString()
        if (store.dao.record(account.scope, id) != null) return
        copy.put("id", id).put("remote", false).put("nativeVersion", 0).put("deleted", false)
            .put("title", (entry.optString("title").take(180) + " (conflict copy)"))
        val media = copy.getJSONArray("media")
        val restoredIds = mutableMapOf<String, String>()
        repeat(media.length()) { index ->
            val item = media.getJSONObject(index)
            val old = store.mediaFile(account.scope, item.getString("id"))
            current()
            if (!old.isFile || old.length() != item.getLong("size")) {
                check(old.parentFile!!.usableSpace > item.getLong("size") + 2_000_000) { "Not enough storage to retain conflict media" }
                val url = http.json("GET", "entries/${entry.getString("id")}/media/${item.getString("id")}").getString("url")
                http.download(url, old, item.getLong("size"))
            }
            val mediaId = UUID.nameUUIDFromBytes("$id:${item.getString("id")}".toByteArray()).toString()
            val target = store.mediaFile(account.scope, mediaId)
            check(target.parentFile!!.usableSpace > old.length() + 2_000_000) { "Not enough storage to retain conflict media" }
            val part = File(target.path + ".part")
            old.inputStream().use { input -> part.outputStream().use { output -> input.copyTo(output); output.fd.sync() } }
            check(part.renameTo(target)) { "Could not retain conflict media" }
            restoredIds[item.getString("id")] = mediaId
            item.put("id", mediaId)
        }
        copy.optJSONArray("photoOrder")?.let { order -> copy.put("photoOrder", org.json.JSONArray((0 until order.length()).mapNotNull { restoredIds[order.getString(it)] })) }
        store.save(copy)
    }
    companion object { val connectionLock = Mutex() }
}
