package com.aj.apps.library

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.Closeable
import java.io.File
import java.net.URI
import java.util.zip.ZipFile

internal fun libraryEpubPath(base: String, href: String): String {
    val target = URI(href.replace(" ", "%20"))
    require(!target.isAbsolute && target.rawAuthority == null) { "External EPUB resource" }
    val relative = target.path ?: ""
    if (relative.isBlank()) { require(base.isNotBlank()) { "Empty EPUB path" }; return base }
    val segments = if (relative.startsWith('/')) mutableListOf() else base.substringBeforeLast('/', "").split('/').filter { it.isNotBlank() }.toMutableList()
    relative.split('/').forEach { part ->
        when (part) {
            "", "." -> Unit
            ".." -> { require(segments.isNotEmpty()) { "EPUB path escapes archive" }; segments.removeAt(segments.lastIndex) }
            else -> { require(!part.contains('\\') && !part.contains('\u0000')) { "Invalid EPUB path" }; segments.add(part) }
        }
    }
    return segments.joinToString("/").also { require(it.isNotBlank()) { "Empty EPUB path" } }
}

internal class LibraryEpub(file: File) : Closeable {
    private val zip = ZipFile(file)
    data class Chapter(val path: String, val title: String)
    val chapters: List<Chapter>
    val title: String
    val author: String
    private val mime = mutableMapOf<String, String>()
    init {
        try {
            val entries = zip.entries().asSequence().toList()
            require(entries.size <= 20000 && entries.all { it.size in 0..(32L * 1024 * 1024) } && entries.sumOf { it.size } <= 512L * 1024 * 1024) { "EPUB is too large to render safely" }
            require(String(bytes("mimetype"), Charsets.UTF_8).trim() == "application/epub+zip") { "Invalid EPUB" }
            require(zip.getEntry("META-INF/encryption.xml") == null) { "Encrypted EPUB resources are not supported" }
            var packagePath = ""
            xml(bytes("META-INF/container.xml")) { parser ->
                if (parser.eventType == XmlPullParser.START_TAG && parser.name == "rootfile" && packagePath.isBlank()) packagePath = parser.getAttributeValue(null, "full-path") ?: ""
            }
            packagePath = libraryEpubPath("", packagePath)
            val manifest = mutableMapOf<String, String>(); val spine = mutableListOf<String>()
            var foundTitle = ""; var foundAuthor = ""; var field = ""; var navigation = ""; var ncx = ""
            xml(bytes(packagePath)) { parser ->
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "title", "creator" -> field = parser.name
                        "item" -> {
                            val id = parser.getAttributeValue(null, "id") ?: ""
                            val path = libraryEpubPath(packagePath, parser.getAttributeValue(null, "href") ?: "")
                            manifest[id] = path
                            mime[path] = parser.getAttributeValue(null, "media-type") ?: "application/octet-stream"
                            if ((parser.getAttributeValue(null, "properties") ?: "").split(' ').contains("nav")) navigation = path
                            if (mime[path] == "application/x-dtbncx+xml") ncx = path
                        }
                        "itemref" -> if (parser.getAttributeValue(null, "linear") != "no") spine.add(parser.getAttributeValue(null, "idref") ?: "")
                    }
                    XmlPullParser.TEXT -> when (field) { "title" -> foundTitle += parser.text; "creator" -> foundAuthor += parser.text }
                    XmlPullParser.END_TAG -> field = ""
                }
            }
            require(spine.size in 1..5000) { "EPUB has no readable chapters or too many chapters" }
            val labels = mutableMapOf<String, String>()
            if (navigation.isNotBlank()) runCatching {
                var href: String? = null; var label = ""
                xml(bytes(navigation)) { parser ->
                    if (parser.eventType == XmlPullParser.START_TAG && parser.name == "a") {
                        href = parser.getAttributeValue(null, "href"); label = ""
                    } else if (parser.eventType == XmlPullParser.TEXT && href != null) label += parser.text
                    else if (parser.eventType == XmlPullParser.END_TAG && parser.name == "a" && href != null) {
                        val path = libraryEpubPath(navigation, href!!)
                        if (label.isNotBlank()) labels.putIfAbsent(path, label.trim()); href = null
                    }
                }
            }
            if (ncx.isNotBlank()) runCatching {
                var label = ""; var inText = false
                xml(bytes(ncx)) { parser ->
                    if (parser.eventType == XmlPullParser.START_TAG && parser.name == "text") { inText = true; label = "" }
                    if (parser.eventType == XmlPullParser.TEXT && inText) label += parser.text
                    if (parser.eventType == XmlPullParser.END_TAG && parser.name == "text") inText = false
                    if (parser.eventType == XmlPullParser.START_TAG && parser.name == "content") {
                        val src = parser.getAttributeValue(null, "src") ?: ""
                        if (label.isNotBlank()) labels.putIfAbsent(libraryEpubPath(ncx, src), label.trim())
                    }
                }
            }
            chapters = spine.mapIndexed { index, id ->
                val path = manifest[id] ?: error("EPUB chapter is missing")
                require(mime[path] in listOf("application/xhtml+xml", "text/html")) { "Unsupported EPUB chapter type" }
                require(zip.getEntry(path) != null) { "EPUB chapter is missing" }
                Chapter(path, labels[path] ?: "Chapter ${index + 1}")
            }
            title = foundTitle.trim(); author = foundAuthor.trim()
        } catch (e: Exception) { zip.close(); throw e }
    }
    fun bytes(path: String): ByteArray {
        val entry = zip.getEntry(path) ?: error("EPUB resource is missing")
        require(entry.size in 0..(32L * 1024 * 1024)) { "EPUB resource is too large" }
        return zip.getInputStream(entry).use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer); if (count < 0) break
                require(output.size().toLong() + count <= 32L * 1024 * 1024) { "EPUB resource is too large" }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }
    fun mime(path: String) = mime[path] ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(path.substringAfterLast('.')) ?: "application/octet-stream"
    private fun xml(bytes: ByteArray, visit: (XmlPullParser) -> Unit) {
        require(bytes.size <= 2 * 1024 * 1024) { "EPUB metadata is too large" }
        val parser = Xml.newPullParser().apply { setInput(bytes.inputStream(), null) }
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            require(parser.eventType != XmlPullParser.DOCDECL) { "EPUB metadata DTD is not supported" }
            visit(parser); parser.nextToken()
        }
    }
    override fun close() = zip.close()
}
