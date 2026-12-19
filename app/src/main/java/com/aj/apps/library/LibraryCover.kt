package com.aj.apps.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aj.apps.shared.NativeCredentials
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import java.io.File

internal fun decodeLibraryCover(file: File): Bitmap? {
    if (!file.isFile) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = 1
        while (bounds.outWidth / inSampleSize > 400 || bounds.outHeight / inSampleSize > 600) inSampleSize *= 2
    }
    return BitmapFactory.decodeFile(file.path, options)
}

@Composable
fun LibraryCover(store: LibraryStore, account: NativeCredentials.Account, id: String, title: String, revision: Long,
                 modifier: Modifier = Modifier.width(76.dp).height(108.dp)) {
    var bitmap by remember(account.scope, id) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(account.scope, id) { mutableStateOf(true) }
    var retry by remember(account.scope, id) { mutableIntStateOf(0) }
    LaunchedEffect(account.scope, id, revision, retry) {
        if (bitmap != null) return@LaunchedEffect
        loading = true
        try {
            bitmap = withContext(Dispatchers.IO) {
                val file = File(store.directory(account.scope), "$id.cover")
                // Cached covers remain available while the sync worker owns the connection lock.
                decodeLibraryCover(file) ?: LibraryWorker.connectionLock.withLock {
                    if (store.read(account.scope, "local-book:$id")?.let { org.json.JSONObject(it) }?.text("remoteId")?.isBlank() == true) return@withLock null
                    val current = store.account()
                    check(current.scope == account.scope)
                    decodeLibraryCover(file) ?: run {
                        file.delete()
                        val http = LibraryHttp(current)
                        http.download(http.json("GET", "books/$id/file?kind=cover").getString("url"), file, 8L * 1024 * 1024)
                        decodeLibraryCover(file) ?: run { file.delete(); error("Cover unavailable") }
                    }
                }
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            // Retry a transient failure once; sync completion and the retry button can try again.
            if (retry == 0) { delay(1500); retry++ }
        } finally { loading = false }
    }
    Surface(modifier, color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
        val image = bitmap
        if (image != null) Image(image.asImageBitmap(), "Cover of $title", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else Box(Modifier.fillMaxSize().padding(8.dp)) {
            Text(title, Modifier.align(Alignment.Center), style = MaterialTheme.typography.labelSmall, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onPrimaryContainer)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            else IconButton(onClick = { retry++ }, modifier = Modifier.align(Alignment.BottomEnd).size(48.dp)) {
                Icon(Icons.Outlined.Refresh, "Retry cover for $title", Modifier.size(18.dp))
            }
        }
    }
}
