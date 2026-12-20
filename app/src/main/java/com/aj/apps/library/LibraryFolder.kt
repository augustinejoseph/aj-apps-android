package com.aj.apps.library

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** The selected directory is an inbox. Missing files never delete a Library book. */
class LibraryFolder(private val store: LibraryStore) {
    fun config(owner: String) = store.read(owner, "folder")?.let(::JSONObject) ?: JSONObject().put("wifiOnly", true)
    fun choose(owner: String, uri: Uri) {
        store.context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val previous = config(owner)
        store.write(owner, "folder", JSONObject().put("uri", uri.toString()).put("wifiOnly", previous.optBoolean("wifiOnly", true)))
        schedule(owner); scan(owner)
    }
    fun schedule(owner: String) {
        if (config(owner).text("uri").isBlank()) return
        val work = PeriodicWorkRequestBuilder<LibraryFolderWorker>(1, TimeUnit.HOURS)
            .setInputData(workDataOf("owner" to owner)).addTag("library:$owner").build()
        WorkManager.getInstance(store.context).enqueueUniquePeriodicWork("library-folder:$owner", ExistingPeriodicWorkPolicy.KEEP, work)
    }
    fun stop(owner: String) {
        // Keep URI receipts and originals so reconnecting a folder cannot duplicate or delete books.
        store.write(owner, "folder", config(owner).put("uri", ""))
        WorkManager.getInstance(store.context).cancelUniqueWork("library-folder:$owner")
        store.refresh()
    }
    fun wifiOnly(owner: String, value: Boolean) {
        store.write(owner, "folder", config(owner).put("wifiOnly", value))
        WorkManager.getInstance(store.context).cancelUniqueWork("library-upload:$owner")
        store.enqueue(owner)
    }
    fun scan(owner: String, acceptChanged: Boolean = false, approvedKey: String? = null) {
        scanFiles(owner, acceptChanged, approvedKey) { check(store.credentials.account()?.scope == owner) { "Account changed" } }
        store.refresh(); store.enqueue(owner, refresh = false)
    }
    internal fun scanFiles(owner: String, acceptChanged: Boolean = false, approvedKey: String? = null, current: () -> Unit = {}) = synchronized(scanLock) {
        val config = config(owner)
        if (config.text("uri").isBlank()) return@synchronized
        val tree = Uri.parse(config.getString("uri"))
        val resolver = store.context.contentResolver
        val queue = java.util.ArrayDeque<String>().apply { add(DocumentsContract.getTreeDocumentId(tree)) }
        val visited = mutableSetOf<String>()
        var count = 0; var changed = 0; var failures = 0; var firstError = ""
        try {
            while (queue.isNotEmpty()) {
                current()
                val parent = queue.removeFirst()
                if (!visited.add(parent)) continue
                require(visited.size <= 10000) { "Folder has too many subfolders" }
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
                resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        current()
                        require(++count <= 20000) { "Folder has too many entries" }
                        val document = cursor.getString(0); val name = cursor.getString(1) ?: continue
                        if (cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) { queue.add(document); continue }
                        if (name.startsWith('.') || name.substringAfterLast('.').lowercase(java.util.Locale.ROOT) !in listOf("epub", "pdf", "mobi")) continue
                        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, document)
                        val key = "folder-file:" + com.aj.apps.shared.NativeCredentials.hash(uri.toString())
                        val previous = store.read(owner, key)?.let(::JSONObject)
                        val size = if (cursor.isNull(3)) 0 else cursor.getLong(3)
                        val modified = if (cursor.isNull(4)) 0 else cursor.getLong(4)
                        if (previous != null && size > 0 && modified > 0 && previous.optLong("size") == size && previous.optLong("modified") == modified && !previous.optBoolean("changed") && previous.text("similar").isBlank()) continue
                        try {
                            val id = store.stageImport(owner, name, if (acceptChanged || approvedKey == key) null else previous?.text("hash"), allowSimilar = (acceptChanged && previous?.optBoolean("changed") == true) || approvedKey == key) {
                                resolver.openInputStream(uri) ?: error("Cannot read $name")
                            }
                            val book = store.book(owner, id) ?: error("Imported book is missing")
                            store.write(owner, key, JSONObject().put("id", id).put("name", name).put("size", size).put("modified", modified).put("hash", book.text("hash")))
                        } catch (e: SimilarBook) {
                            store.write(owner, key, JSONObject().put("name", name).put("size", size).put("modified", modified).put("similar", e.title))
                        } catch (_: ChangedEdition) {
                            changed++
                            store.write(owner, key, JSONObject(previous.toString()).put("changed", true))
                        } catch (e: Exception) {
                            current(); failures++
                            if (firstError.isBlank()) firstError = "$name: ${e.message ?: "Could not import"}"
                        }
                    }
                } ?: error("Cannot list the books folder. Choose it again in Settings.")
            }
            current()
            store.write(owner, "folder", config(owner).put("lastScan", java.time.Instant.now().toString()).put("changed", changed).put("failures", failures).put("error", firstError))
        } catch (e: Exception) {
            current()
            store.write(owner, "folder", config(owner).put("error", e.message ?: "Cannot scan folder. Choose it again in Settings."))
            throw e
        }
    }
    fun dismissSimilar(owner: String, key: String) {
        val receipt = store.read(owner, key)?.let(::JSONObject) ?: return
        receipt.remove("similar")
        store.write(owner, key, receipt)
        store.refresh()
    }
    companion object { private val scanLock = Any() }
}

internal class ChangedEdition : IllegalArgumentException("File changed; review it as a new edition")

class LibraryFolderWorker(context: android.content.Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork() = withContext(Dispatchers.IO) {
        val store = LibraryStore.get(applicationContext)
        val owner = inputData.getString("owner") ?: return@withContext Result.failure()
        if (store.credentials.account()?.scope != owner) return@withContext Result.success()
        try { LibraryFolder(store).scan(owner); Result.success() }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: SecurityException) { store.refresh(); Result.failure() }
        catch (_: Exception) { store.refresh(); Result.retry() }
    }
}
