package com.aj.apps.library

import android.annotation.SuppressLint
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.webkit.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream

internal class LibraryBookWebView(context: android.content.Context) : WebView(context) {
    var selected: ((String, JSONObject) -> Unit)? = null
    var position: ((Double) -> Unit)? = null
    private var touched = false
    private val save = Runnable {
        val extent = contentHeight * resources.displayMetrics.density - height
        if (touched && extent > 0) position?.invoke((scrollY / extent).toDouble().coerceIn(0.0, 1.0))
    }
    override fun performClick(): Boolean = super.performClick()
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_MOVE) touched = true
        return super.onTouchEvent(event)
    }
    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (isAttachedToWindow) { removeCallbacks(save); postDelayed(save, 750) }
    }
    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? = super.startActionMode(object : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            val result = callback.onCreateActionMode(mode, menu)
            menu.add(0, 8101, 0, "Dictionary")
            menu.add(0, 8102, 1, "Highlight")
            menu.add(0, 8103, 2, "Note")
            return result
        }
        override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = callback.onPrepareActionMode(mode, menu)
        override fun onDestroyActionMode(mode: ActionMode) = callback.onDestroyActionMode(mode)
        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            if (item.itemId !in 8101..8103) return callback.onActionItemClicked(mode, item)
            evaluateJavascript("""(function(){var s=window.getSelection();if(!s.rangeCount)return null;var r=s.getRangeAt(0),p=r.cloneRange();p.selectNodeContents(document.body);p.setEnd(r.startContainer,r.startOffset);return JSON.stringify({text:s.toString(),start:p.toString().length,end:p.toString().length+s.toString().length});})()""") { value ->
                val raw = runCatching { JSONTokener(value).nextValue() as? String }.getOrNull()
                if (raw != null) {
                    val range = JSONObject(raw)
                    if (range.text("text").isNotBlank()) selected?.invoke(when (item.itemId) { 8101 -> "define"; 8102 -> "highlight"; else -> "note" }, range)
                }
                mode.finish()
            }
            return true
        }
    }, type)
    override fun onDetachedFromWindow() { removeCallbacks(save); super.onDetachedFromWindow() }
}

internal const val LIBRARY_BOOK_ORIGIN = "https://book.invalid"
internal const val LIBRARY_BOOK_CSP = "default-src 'none'; script-src 'none'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self' data:; base-uri 'none'; form-action 'none'; frame-src 'none'; object-src 'none'; connect-src 'none'"

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun LibraryEpubView(book: LibraryEpub, chapter: Int, font: String, size: Float, line: Float, paragraph: Float, letter: Float,
                             ink: String, paper: String, highlights: List<JSONObject>, initialScroll: Double, search: String,
                             modifier: Modifier, onChapter: (Int) -> Unit, onPosition: (Double) -> Unit,
                             onSelection: (String, JSONObject) -> Unit) {
    val context = LocalContext.current
    val latestChapter by rememberUpdatedState(onChapter)
    val latestSelection by rememberUpdatedState(onSelection)
    val latestPosition by rememberUpdatedState(onPosition)
    val styles = """
        @font-face{font-family:AJReader;src:url('$LIBRARY_BOOK_ORIGIN/_readerfonts/${android.net.Uri.encode(font)}.ttf')}
        html{background:$paper!important;color:$ink!important}body{margin:0!important;padding:20px 24px!important;background:$paper!important;color:$ink!important;overflow-wrap:break-word;line-height:$line!important;letter-spacing:${letter}em!important}
        body,p,div,span,li,blockquote{font-family:${if (font.startsWith("System")) if (font == "System sans") "sans-serif" else "serif" else "AJReader"}!important;font-size:${size}px!important;line-height:$line!important;letter-spacing:${letter}em!important}
        p{margin-top:0!important;margin-bottom:${paragraph}em!important}img,svg,video{max-width:100%!important;height:auto!important}pre,table{max-width:100%;overflow:auto}::highlight(aj){background:#ffe08a;color:#211b00}
    """.trimIndent()
    val ranges = JSONArray(highlights.mapNotNull { runCatching { JSONObject(it.text("text")) }.getOrNull() })
    val script = """
        (function(){var s=document.getElementById('aj-reader-style');if(!s){s=document.createElement('style');s.id='aj-reader-style';document.head.appendChild(s)}s.textContent=${JSONObject.quote(styles)};
        if(window.CSS&&CSS.highlights&&window.Highlight){var nodes=[],w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);while(w.nextNode())nodes.push(w.currentNode);var all=nodes.map(n=>n.textContent).join(''),ranges=[];
        ${ranges}.forEach(function(a){if(all.slice(a.start,a.end)!==a.text)return;var r=document.createRange(),offset=0,started=false;for(var n of nodes){var end=offset+n.length;if(!started&&a.start<end){r.setStart(n,a.start-offset);started=true}if(started&&a.end<=end){r.setEnd(n,a.end-offset);ranges.push(r);break}offset=end}});CSS.highlights.set('aj',new Highlight(...ranges))}})();
    """.trimIndent()
    val latestScript by rememberUpdatedState(script)
    val latestScroll by rememberUpdatedState(initialScroll)
    val latestIndex by rememberUpdatedState(chapter)
    val web = remember(book) { LibraryBookWebView(context).apply {
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false; settings.allowContentAccess = false
        settings.domStorageEnabled = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.setSupportMultipleWindows(false); settings.mediaPlaybackRequiresUserGesture = true
        settings.blockNetworkLoads = true
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                val uri = request.url
                fun denied() = WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                if (uri.scheme != "https" || uri.host != "book.invalid" || uri.port != -1) return denied()
                return try {
                    val path = uri.path!!.removePrefix("/")
                    val bytes: ByteArray
                    val mime: String
                    if (path.startsWith("_readerfonts/")) {
                        val name = path.removePrefix("_readerfonts/").removeSuffix(".ttf")
                        if (name !in libraryReadingFonts || name.startsWith("System")) return denied()
                        bytes = context.assets.open("fonts/$name.ttf").use { it.readBytes() }; mime = "font/ttf"
                    } else { bytes = book.bytes(path); mime = if (book.mime(path) == "application/xhtml+xml") "text/html" else book.mime(path) }
                    WebResourceResponse(mime, if (mime.startsWith("text/") || mime.contains("xml")) "UTF-8" else null, 200, "OK",
                        mapOf("Content-Security-Policy" to LIBRARY_BOOK_CSP, "X-Content-Type-Options" to "nosniff", "Cache-Control" to "no-store"), ByteArrayInputStream(bytes))
                } catch (_: Exception) { denied() }
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme != "https" || uri.host != "book.invalid") return true
                val index = book.chapters.indexOfFirst { it.path == uri.path?.removePrefix("/") }
                if (index < 0) return true
                if (index != latestIndex) { latestChapter(index); return true }
                return false
            }
            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript(latestScript, null)
                view.evaluateJavascript("requestAnimationFrame(()=>requestAnimationFrame(()=>window.scrollTo(0,Math.max(0,document.documentElement.scrollHeight-window.innerHeight)*${latestScroll.coerceIn(0.0, 1.0)})))", null)
            }
        }
    } }
    AndroidView(factory = { web }, modifier = modifier, onReset = null,
        onRelease = { view -> view.stopLoading(); view.destroy() }, update = { view ->
        view.selected = { kind, selection -> latestSelection(kind, selection) }
        view.position = { latestPosition(it) }
        val url = "$LIBRARY_BOOK_ORIGIN/" + book.chapters[chapter].path.split('/').joinToString("/") { android.net.Uri.encode(it) }
        if (view.tag != url) { view.tag = url; view.loadUrl(url) } else view.evaluateJavascript(script, null)
    })
    LaunchedEffect(search, chapter) { web.findAllAsync(search) }
}
