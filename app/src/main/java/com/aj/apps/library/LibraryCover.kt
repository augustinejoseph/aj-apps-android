package com.aj.apps.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.aj.apps.shared.NativeCredentials
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import java.io.File

@Composable
fun LibraryCover(store: LibraryStore, account: NativeCredentials.Account, id: String, title: String) {
    var bitmap by remember(id) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(id) { mutableStateOf(true) }
    LaunchedEffect(id) {
        try {
            bitmap = withContext(Dispatchers.IO) { LibraryWorker.connectionLock.withLock {
                check(store.account().scope == account.scope)
                val file = File(store.directory(account.scope), "$id.cover")
                if (!file.isFile) {
                    val current = store.account()
                    check(current.scope == account.scope)
                    val http = LibraryHttp(current)
                    http.download(http.json("GET", "books/$id/file?kind=cover").getString("url"), file, 8L * 1024 * 1024)
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                val options = BitmapFactory.Options().apply { while (bounds.outWidth / inSampleSize > 400 || bounds.outHeight / inSampleSize > 600) inSampleSize *= 2 }
                BitmapFactory.decodeFile(file.path, options)
            } }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { /* A book without a cover remains readable. */ }
        finally { loading = false }
    }
    Surface(Modifier.width(76.dp).height(108.dp), color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
        val image = bitmap
        if (image != null) Image(image.asImageBitmap(), "Cover of $title", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.padding(8.dp)) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Text(title, style = MaterialTheme.typography.labelSmall, maxLines = 5, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}
