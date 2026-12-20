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
    var readerStyle = ""
    var selected: ((String, JSONObject) -> Unit)? = null
    var position: ((Double) -> Unit)? = null
    var pagination: ((Int, Int) -> Unit)? = null
    var boundary: ((Int) -> Unit)? = null
    var tapped: (() -> Unit)? = null
    private var mode: ActionMode? = null
    private var visiblePage = 0
    private var pageCount = 1
    private var pageAnimator: android.animation.ValueAnimator? = null
    private var turning = false
    private var turnVersion = 0
    internal val isPageTurning get() = turning || chapterSnapshot != null
    private var visualScroll = 0f
    private var dragStartX = 0
    private var flipDisplacement = 0f
    private var chapterSnapshot: android.graphics.Bitmap? = null
    private var chapterDirection = 1
    private var multiple = false
    private var ignoreGesture = false
    var canTurnBoundary: (Int) -> Boolean = { false }
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var dragging = false
    private var touching = false
    private var lastSelection = ""
    private var offset = 0.0
    private var restoring = false
    private var layoutVersion = 0
    private var layoutWidth = 0
    private var layoutHeight = 0
    private val relayout = object : Runnable {
        override fun run() {
            if (isPageTurning || touching) { postDelayed(this, 250); return }
            if (width != layoutWidth || height != layoutHeight) {
                layoutWidth = width; layoutHeight = height
                restoreAnchor()
            }
        }
    }
    fun pageInfo() {
        val version = turnVersion
        evaluateJavascript("JSON.stringify({page:Math.round(window.scrollX/window.innerWidth),count:Math.max(1,Math.ceil((document.documentElement.scrollWidth-1)/window.innerWidth))})") { value ->
            if (turning || version != turnVersion) return@evaluateJavascript
            val info = decode(value) ?: return@evaluateJavascript
            visiblePage = info.optInt("page")
            visualScroll = visiblePage * width.toFloat()
            pageCount = info.optInt("count", 1)
            pagination?.invoke(visiblePage, pageCount)
        }
    }
    fun restorePage(fraction: Double) {
        turnVersion++
        pageAnimator?.cancel()
        turning = false
        flipDisplacement = 0f
        offset = fraction
        layoutWidth = width; layoutHeight = height
        restoring = true
        val version = ++layoutVersion
        evaluateJavascript("""(function(){if(window.__ajReaderLayout)window.__ajReaderLayout();var count=Math.max(1,Math.ceil((document.documentElement.scrollWidth-1)/innerWidth));var page=Math.round((count-1)*${fraction.coerceIn(0.0, 1.0)});window.scrollTo(page*innerWidth,0);return JSON.stringify({page:page,count:count})})()""") { value ->
            if (version == layoutVersion) {
                val info = decode(value)
                visiblePage = info?.optInt("page") ?: 0
                pageCount = info?.optInt("count", 1) ?: 1
                visualScroll = visiblePage * width.toFloat()
                pagination?.invoke(visiblePage, pageCount)
                restoring = false; captureAnchor(); finishChapterFlip()
            }
        }
    }
    fun turnPage(direction: Int, feedback: Boolean = false) {
        if (restoring || isPageTurning || direction !in listOf(-1, 1)) return
        val next = visiblePage + direction
        if (next !in 0 until pageCount) {
            setPageScroll(visiblePage * width)
            flipDisplacement = 0f
            invalidate()
            if (canTurnBoundary(direction)) {
                if (width > 0 && height > 0) {
                    chapterSnapshot = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888).also { draw(android.graphics.Canvas(it)) }
                    chapterDirection = direction
                }
                boundary?.invoke(direction)
                if (feedback) com.aj.apps.shared.AppHaptics.perform(this)
            }
        } else settlePage(next, save = true, feedback = feedback)
    }
    private fun setPageScroll(pixels: Int) {
        visualScroll = pixels.toFloat()
        if (width > 0) evaluateJavascript("window.scrollTo(innerWidth*${pixels.toDouble() / width},0)", null)
    }
    private fun settlePage(target: Int, save: Boolean, feedback: Boolean = false) {
        val from = visualScroll.toInt()
        val previous = visiblePage
        pageAnimator?.cancel()
        val version = ++turnVersion
        turning = true
        pageAnimator = android.animation.ValueAnimator.ofInt(from, target * width).apply {
            duration = 220
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { setPageScroll(it.animatedValue as Int); flipDisplacement = previous * width - visualScroll; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: android.animation.Animator) { cancelled = true }
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    flipDisplacement = 0f
                    invalidate()
                    if (cancelled) { if (version == turnVersion) turning = false; return }
                    // A native animator can finish before Chromium applies its last queued scroll.
                    evaluateJavascript("window.scrollTo(innerWidth*$target,0)") {
                        if (version != turnVersion) return@evaluateJavascript
                        visiblePage = target
                        visualScroll = target * width.toFloat()
                        if (save && target != previous) {
                            offset = if (pageCount > 1) target.toDouble() / (pageCount - 1) else 0.0
                            pagination?.invoke(target, pageCount)
                            position?.invoke(offset)
                            if (feedback) com.aj.apps.shared.AppHaptics.perform(this@LibraryBookWebView)
                        }
                        turning = false
                        captureAnchor()
                    }
                }
            })
            start()
        }
    }
    private fun finishChapterFlip() {
        if (chapterSnapshot == null) return
        turning = true
        pageAnimator = android.animation.ValueAnimator.ofFloat(0f, -chapterDirection * width.toFloat()).apply {
            duration = 220
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { flipDisplacement = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) { chapterSnapshot = null; turning = false; flipDisplacement = 0f; invalidate() }
            })
            start()
        }
    }
    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val checkpoint = canvas.save()
        canvas.translate(scrollX.toFloat(), scrollY.toFloat())
        chapterSnapshot?.let { canvas.drawBitmap(it, flipDisplacement, 0f, null) }
        drawLibraryPageShadow(canvas, width.toFloat(), height.toFloat(), flipDisplacement)
        canvas.restoreToCount(checkpoint)
    }
    private fun decode(value: String): JSONObject? = runCatching { (JSONTokener(value).nextValue() as? String)?.let(::JSONObject) }.getOrNull()
    fun readSelection(kind: String = "define") {
        evaluateJavascript("""(function(){var s=window.getSelection();if(!s||!s.rangeCount||s.isCollapsed)return null;var r=s.getRangeAt(0),p=r.cloneRange();p.selectNodeContents(document.body);p.setEnd(r.startContainer,r.startOffset);return JSON.stringify({text:s.toString(),start:p.toString().length,end:p.toString().length+s.toString().length})})()""") { value ->
            val range = decode(value) ?: return@evaluateJavascript
            if (range.text("text").isNotBlank() && range.text("text").length <= 20000 && range.toString() != lastSelection) {
                lastSelection = range.toString()
                selected?.invoke(kind, range)
                mode?.finish()
            }
        }
    }
    private val selection = object : Runnable {
        override fun run() { if (touching) postDelayed(this, 100) else readSelection() }
    }
    override fun performClick(): Boolean { super.performClick(); tapped?.invoke(); return true }
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) ignoreGesture = isPageTurning
        if (ignoreGesture || isPageTurning) {
            if (event.actionMasked == android.view.MotionEvent.ACTION_UP || event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) { touching = false; ignoreGesture = false }
            return true
        }
        val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { downX = event.x; downY = event.y; downAt = event.eventTime; dragStartX = visiblePage * width; multiple = false; lastSelection = ""; dragging = false; touching = true }
            android.view.MotionEvent.ACTION_POINTER_DOWN -> { multiple = true; if (dragging) settlePage(visiblePage, save = false) }
            android.view.MotionEvent.ACTION_MOVE -> if (mode == null && !restoring && !multiple) {
                if (!dragging && (kotlin.math.abs(event.x - downX) > slop || kotlin.math.abs(event.y - downY) > slop)) {
                    dragging = true; cancelLongPress()
                    val cancel = android.view.MotionEvent.obtain(event).apply { action = android.view.MotionEvent.ACTION_CANCEL }
                    super.onTouchEvent(cancel); cancel.recycle()
                }
                if (dragging && kotlin.math.abs(event.x - downX) > kotlin.math.abs(event.y - downY)) {
                    setPageScroll((dragStartX - (event.x - downX)).toInt().coerceIn(0, (pageCount - 1) * width))
                    flipDisplacement = dragStartX - visualScroll
                    invalidate()
                }
                return true
            }
            android.view.MotionEvent.ACTION_CANCEL -> { touching = false; if (dragging) settlePage(visiblePage, save = false) }
            android.view.MotionEvent.ACTION_UP -> {
                touching = false
                val dx = event.x - downX; val dy = event.y - downY
                val long = event.eventTime - downAt >= android.view.ViewConfiguration.getLongPressTimeout()
                if (multiple) { if (dragging) settlePage(visiblePage, save = false); return true }
                if (mode != null) { removeCallbacks(selection); postDelayed(selection, 250) }
                else if (dragging) {
                    if (kotlin.math.abs(dx) > 48 * resources.displayMetrics.density && kotlin.math.abs(dx) > kotlin.math.abs(dy)) turnPage(if (dx < 0) 1 else -1, feedback = true)
                    else settlePage(visiblePage, save = false)
                    return true
                } else if (long) { removeCallbacks(selection); postDelayed(selection, 250) }
                else if (kotlin.math.abs(dx) < slop && kotlin.math.abs(dy) < slop) { performClick() }

            }
        }
        return super.onTouchEvent(event)
    }
    override fun startActionMode(callback: ActionMode.Callback): ActionMode? = startActionMode(callback, ActionMode.TYPE_FLOATING)
    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? = super.startActionMode(object : ActionMode.Callback {
        override fun onCreateActionMode(created: ActionMode, menu: Menu): Boolean {
            callback.onCreateActionMode(created, menu)
            mode = created
            menu.add(0, 8101, 0, "Dictionary")
            menu.add(0, 8102, 1, "Highlight")
            menu.add(0, 8103, 2, "Note")
            removeCallbacks(selection); postDelayed(selection, 500)
            return true
        }
        override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = callback.onPrepareActionMode(mode, menu)
        override fun onDestroyActionMode(finished: ActionMode) { mode = null; callback.onDestroyActionMode(finished) }
        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            if (item.itemId !in 8101..8103) return callback.onActionItemClicked(mode, item)
            lastSelection = ""
            readSelection(when (item.itemId) { 8101 -> "define"; 8102 -> "highlight"; else -> "note" })
            return true
        }
    }, type)
    private fun captureAnchor() {
        evaluateJavascript("window.__ajCaptureAnchor && window.__ajCaptureAnchor()", null)
    }
    private fun restoreAnchor() {
        restoring = true
        val version = ++layoutVersion
        evaluateJavascript("""(function(){if(!window.__ajReaderLayout)return;window.__ajReaderLayout();var a=window.__ajReaderAnchor;if(a&&a.startContainer.isConnected){var x=a.getBoundingClientRect().left+scrollX;scrollTo(Math.max(0,Math.floor((x+1)/innerWidth))*innerWidth,0);var count=Math.max(1,Math.ceil((document.documentElement.scrollWidth-1)/innerWidth));return JSON.stringify({offset:count>1?Math.round(scrollX/innerWidth)/(count-1):0})}})()""") {
            if (version == layoutVersion) {
                restoring = false
                pageInfo()
                val next = decode(it)?.optDouble("offset")
                if (next != null && next != offset) { offset = next; position?.invoke(next) }
            }
        }
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            if (layoutWidth == 0 || layoutHeight == 0) { layoutWidth = w; layoutHeight = h }
            removeCallbacks(relayout)
            postDelayed(relayout, 250)
        }
    }
    override fun onDetachedFromWindow() { pageAnimator?.cancel(); chapterSnapshot = null; removeCallbacks(relayout); removeCallbacks(selection); super.onDetachedFromWindow() }

}

internal const val LIBRARY_BOOK_ORIGIN = "https://book.invalid"
internal const val LIBRARY_BOOK_CSP = "default-src 'none'; script-src 'none'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self' data:; base-uri 'none'; form-action 'none'; frame-src 'none'; object-src 'none'; connect-src 'none'"

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun LibraryEpubView(book: LibraryEpub, chapter: Int, font: String, size: Float, line: Float, paragraph: Float, letter: Float,
                             ink: String, paper: String, highlights: List<JSONObject>, initialScroll: Double, search: String,
                             modifier: Modifier, onChapter: (Int) -> Unit, onPosition: (Double) -> Unit,
                             onSelection: (String, JSONObject) -> Unit, onTap: () -> Unit = {}, onPagination: (Int, Int) -> Unit = { _, _ -> },
                             onBoundary: (Int) -> Unit = {}, onTurnReady: ((Int) -> Unit) -> Unit = {}) {
    val context = LocalContext.current
    val latestChapter by rememberUpdatedState(onChapter)
    val latestSelection by rememberUpdatedState(onSelection)
    val latestPosition by rememberUpdatedState(onPosition)
    val styles = """
        @font-face{font-family:AJReader;src:url('$LIBRARY_BOOK_ORIGIN/_readerfonts/${android.net.Uri.encode(font)}.ttf')}
        body *{-webkit-user-select:text!important;user-select:text!important}html{margin:0!important;padding:0!important;min-width:0!important;background:$paper!important;color:$ink!important;width:var(--aj-viewport-width)!important;height:var(--aj-viewport-height)!important;overflow:hidden!important;direction:ltr!important}
        body{margin:0!important;padding:8px 12px!important;width:var(--aj-viewport-width)!important;max-width:none!important;height:var(--aj-viewport-height)!important;min-height:0!important;box-sizing:border-box!important;display:block!important;columns:auto!important;background:$paper!important;color:$ink!important;overflow-wrap:break-word;line-height:$line!important;letter-spacing:${letter}em!important}
        #aj-reader-content{margin:0!important;padding:0!important;border:0!important;width:var(--aj-page-width)!important;height:var(--aj-page-height)!important;max-height:none!important;min-height:0!important;box-sizing:border-box!important;display:block!important;position:relative!important;column-width:var(--aj-page-width)!important;column-gap:24px!important;column-count:auto!important;column-fill:auto!important;overflow:visible!important}
        #aj-reader-content div,#aj-reader-content section,#aj-reader-content article,#aj-reader-content main{height:auto!important;min-height:0!important;max-height:none!important;position:static!important}

        body,p,div,span,li,blockquote{font-family:${if (font.startsWith("System")) if (font == "System sans") "sans-serif" else "serif" else "AJReader"}!important;font-size:${size}px!important;line-height:$line!important;letter-spacing:${letter}em!important}
        div,section,article,main,blockquote,p,h1,h2,h3,h4,h5,h6{margin-left:0!important;margin-right:0!important;padding-left:0!important;padding-right:0!important;max-width:none!important;width:auto!important;min-width:0!important}
        #aj-reader-content p,#aj-reader-content li,#aj-reader-content blockquote,#aj-reader-content h1,#aj-reader-content h2,#aj-reader-content h3,#aj-reader-content h4,#aj-reader-content h5,#aj-reader-content h6{height:auto!important;min-height:0!important;max-height:none!important;position:static!important;transform:none!important;float:none!important;line-height:$line!important}
        h1,h2,h3,h4,h5,h6{font-family:inherit!important;margin-top:.6em!important;margin-bottom:.4em!important;padding-top:0!important;padding-bottom:0!important;break-after:avoid}small,sup,sub{line-height:inherit!important}
        p{margin-top:0!important;margin-bottom:${paragraph}em!important}img,svg,video{max-width:100%!important;max-height:var(--aj-page-height)!important;height:auto!important;object-fit:contain}pre,table{max-width:100%;white-space:pre-wrap;overflow-wrap:anywhere}h1,h2,h3{break-after:avoid}::highlight(aj){background:#ffe08a;color:#211b00}

    """.trimIndent()
    val ranges = JSONArray(highlights.mapNotNull { runCatching { JSONObject(it.text("text")) }.getOrNull() })
    val script = """
        (function(){var content=document.getElementById('aj-reader-content');if(!content){content=document.createElement('div');content.id='aj-reader-content';while(document.body.firstChild)content.appendChild(document.body.firstChild);document.body.appendChild(content)}
        window.__ajCaptureAnchor=function(){var walker=document.createTreeWalker(content,NodeFilter.SHOW_TEXT);while(walker.nextNode()){var n=walker.currentNode;if(!n.textContent.trim()||/^(SCRIPT|STYLE)$/.test(n.parentElement.tagName))continue;var whole=document.createRange();whole.selectNodeContents(n);if(!Array.from(whole.getClientRects()).some(b=>b.right>0&&b.left<innerWidth&&b.bottom>0&&b.top<innerHeight))continue;for(var i=0;i<n.length;i++){var r=document.createRange();r.setStart(n,i);r.setEnd(n,i+1);var b=r.getBoundingClientRect();if(b.width>0&&b.left>=0&&b.left<innerWidth&&b.top>=0&&b.top<innerHeight){window.__ajReaderAnchor=r;return}}}};
        window.__ajReaderLayout=function(){var root=document.documentElement,w=innerWidth,h=innerHeight;root.style.setProperty('--aj-viewport-width',w+'px','important');root.style.setProperty('--aj-viewport-height',h+'px','important');root.style.setProperty('--aj-page-width',Math.max(1,w-24)+'px','important');root.style.setProperty('--aj-page-height',Math.max(1,h-16)+'px','important');document.body.style.setProperty('columns','auto','important')};window.__ajReaderLayout();
        var v=document.querySelector('meta[name=viewport]');if(!v){v=document.createElement('meta');v.name='viewport';document.head.appendChild(v)}v.content='width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=1, user-scalable=no';var s=document.getElementById('aj-reader-style');if(!s){s=document.createElement('style');s.id='aj-reader-style';document.head.appendChild(s)}s.textContent=${JSONObject.quote(styles)};
        if(window.CSS&&CSS.highlights&&window.Highlight){var nodes=[],w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);while(w.nextNode())nodes.push(w.currentNode);var all=nodes.map(n=>n.textContent).join(''),ranges=[];
        ${ranges}.forEach(function(a){if(all.slice(a.start,a.end)!==a.text)return;var r=document.createRange(),offset=0,started=false;for(var n of nodes){var end=offset+n.length;if(!started&&a.start<end){r.setStart(n,a.start-offset);started=true}if(started&&a.end<=end){r.setEnd(n,a.end-offset);ranges.push(r);break}offset=end}});CSS.highlights.set('aj',new Highlight(...ranges))}})();
    """.trimIndent()
    val latestScript by rememberUpdatedState(script)
    val latestScroll by rememberUpdatedState(initialScroll)
    val latestIndex by rememberUpdatedState(chapter)
    val latestTap by rememberUpdatedState(onTap)
    val latestPagination by rememberUpdatedState(onPagination)
    val latestBoundary by rememberUpdatedState(onBoundary)
    val web = remember(book) { LibraryBookWebView(context).apply {
        settings.javaScriptEnabled = true
        settings.useWideViewPort = true; settings.loadWithOverviewMode = false
        settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
        settings.textZoom = 100
        settings.setSupportZoom(false)
        settings.allowFileAccess = false; settings.allowContentAccess = false
        settings.domStorageEnabled = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.setSupportMultipleWindows(false); settings.mediaPlaybackRequiresUserGesture = true
        settings.blockNetworkLoads = true
        isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
        overScrollMode = android.view.View.OVER_SCROLL_NEVER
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
                    } else {
                        mime = if (book.mime(path) == "application/xhtml+xml") "text/html" else book.mime(path)
                        val original = book.bytes(path)
                        bytes = if (mime == "text/html") {
                            val html = String(original, Charsets.UTF_8)
                            val viewport = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=1, user-scalable=no\"/>"
                            val closing = Regex("</head\\s*>", RegexOption.IGNORE_CASE)
                            (if (closing.containsMatchIn(html)) closing.replaceFirst(html, viewport + "</head>") else viewport + html).toByteArray(Charsets.UTF_8)
                        } else original
                    }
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
                view.evaluateJavascript(latestScript) { (view as LibraryBookWebView).postOnAnimation { view.restorePage(latestScroll) } }
            }
        }
    } }
    AndroidView(factory = { web }, modifier = modifier, onReset = null,
        onRelease = { view -> view.stopLoading(); view.destroy() }, update = { view ->
        view.selected = { kind, selection -> latestSelection(kind, selection) }
        view.position = { latestPosition(it) }
        view.canTurnBoundary = { direction -> latestIndex + direction in book.chapters.indices }
        view.tapped = { latestTap() }; view.pagination = { page, count -> latestPagination(page, count) }; view.boundary = { latestBoundary(it) }
        val url = "$LIBRARY_BOOK_ORIGIN/" + book.chapters[chapter].path.split('/').joinToString("/") { android.net.Uri.encode(it) }
        if (view.tag != url) { view.tag = url; view.readerStyle = script; view.loadUrl(url) } else if (view.readerStyle != script) {
            view.readerStyle = script
            view.evaluateJavascript(script) { view.postOnAnimation { view.restorePage(latestScroll) } }
        }
    })
    DisposableEffect(web) { onTurnReady { web.turnPage(it) }; onDispose { } }
    LaunchedEffect(size, line, paragraph, letter, font, chapter) { web.postDelayed({ if (!web.isPageTurning) web.restorePage(latestScroll) }, 150) }
    LaunchedEffect(search, chapter) { web.findAllAsync(search) }
}
