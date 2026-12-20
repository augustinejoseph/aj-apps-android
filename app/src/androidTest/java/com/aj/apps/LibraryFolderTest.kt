package com.aj.apps

import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.test.platform.app.InstrumentationRegistry
import com.aj.apps.library.*
import com.aj.apps.shared.NativeCredentials
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal fun fixtureEpub(text: String = "Original chapter text"): ByteArray {
    val output = ByteArrayOutputStream()
    ZipOutputStream(output).use { zip ->
        fun entry(name: String, content: String) { zip.putNextEntry(ZipEntry(name).apply { time = 0L }); zip.write(content.toByteArray()); zip.closeEntry() }
        entry("mimetype", "application/epub+zip")
        entry("META-INF/container.xml", """<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/book.opf"/></rootfiles></container>""")
        entry("OEBPS/book.opf", """<package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Folder fixture</dc:title><dc:creator>Fixture author</dc:creator></metadata><manifest><item id="one" href="one.xhtml" media-type="application/xhtml+xml"/><item id="two" href="two.xhtml" media-type="application/xhtml+xml"/><item id="nav" href="nav.xhtml" properties="nav" media-type="application/xhtml+xml"/><item id="image" href="image.png" media-type="image/png"/></manifest><spine><itemref idref="one"/><itemref idref="two"/></spine></package>""")
        entry("OEBPS/nav.xhtml", """<html xmlns="http://www.w3.org/1999/xhtml"><body><nav><a href="one.xhtml">First chapter</a><a href="two.xhtml">Second chapter</a></nav></body></html>""")
        entry("OEBPS/one.xhtml", """<!DOCTYPE html><html xmlns="http://www.w3.org/1999/xhtml"><head><title>First</title><script>window.publisherScriptRan=true</script></head><body><h1>Original heading</h1><p>$text</p><img id="local" src="image.png"/><img id="remote" src="https://example.com/tracking.png"/><img id="private" src="file:///data/data/com.aj.apps.dev/files/secret"/><a href="two.xhtml">Next chapter link</a></body></html>""")
        entry("OEBPS/two.xhtml", """<html xmlns="http://www.w3.org/1999/xhtml"><head><title>Second</title></head><body><p>Second chapter body</p></body></html>""")
        zip.putNextEntry(ZipEntry("OEBPS/image.png").apply { time = 0L }); zip.write(android.util.Base64.decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVQIHWP4z8DwHwAFgAI/ScLbtAAAAABJRU5ErkJggg==", android.util.Base64.DEFAULT)); zip.closeEntry()
    }
    return output.toByteArray()
}
internal fun fixturePdf(pages: Int = 2): ByteArray {
    val output = ByteArrayOutputStream()
    val pdf = android.graphics.pdf.PdfDocument()
    try {
        repeat(pages) { index -> val page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(400, 600, index + 1).create()); page.canvas.drawText("Fixture page ${index + 1}", 20f, 30f, android.graphics.Paint()); pdf.finishPage(page) }
        pdf.writeTo(output)
    } finally { pdf.close() }
    return output.toByteArray()
}

class LibraryFolderTest {
    @Test fun scansProviderDeduplicatesRenamesAndReviewsChangedEditionsWithoutDeletingBooks() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val store = LibraryStore.get(instrumentation.targetContext)
        val owner = "folder-test-${UUID.randomUUID()}"
        val authority = instrumentation.context.packageName + ".fixture"
        val provider = Uri.parse("content://$authority")
        val tree = DocumentsContract.buildTreeDocumentUri(authority, "root")
        val resolver = instrumentation.targetContext.contentResolver
        fun put(name: String, bytes: ByteArray) { resolver.call(provider, "fixture-put", name, Bundle().apply { putByteArray("bytes", bytes) }) }
        fun locals() = store.dao.records(owner).filter { it.id.startsWith("local-book:") }
        try {
            resolver.call(provider, "fixture-clear", null, null)
            put("book.epub", fixtureEpub()); put("nested/book.pdf", fixturePdf()); put("ignored.txt", byteArrayOf(1))
            store.write(owner, "folder", JSONObject().put("uri", tree.toString()))
            LibraryFolder(store).scanFiles(owner)
            assertEquals(2, locals().size); assertEquals(2, store.dao.operations(owner).size)
            assertTrue(store.dao.records("another-account").isEmpty())
            put("renamed.epub", fixtureEpub())
            LibraryFolder(store).scanFiles(owner)
            assertEquals(2, locals().size); assertEquals(2, store.dao.operations(owner).size)
            put("book.epub", fixtureEpub("Changed edition with different text"))
            LibraryFolder(store).scanFiles(owner)
            assertEquals(2, locals().size); assertEquals(1, LibraryFolder(store).config(owner).optInt("changed"))
            LibraryFolder(store).scanFiles(owner, acceptChanged = true)
            assertEquals(3, locals().size)
            put("similar.epub", fixtureEpub("A distinct copy with the same title"))
            LibraryFolder(store).scanFiles(owner)
            assertEquals(3, locals().size)
            val pending = store.dao.records(owner).first { it.id.startsWith("folder-file:") && JSONObject(it.json).text("similar").isNotBlank() }
            LibraryFolder(store).scanFiles(owner, approvedKey = pending.id)
            assertEquals(4, locals().size)
            LibraryFolder(store).scanFiles(owner)
            assertEquals(4, locals().size)
            resolver.call(provider, "fixture-delete", "book.epub", null)
            LibraryFolder(store).scanFiles(owner)
            assertEquals(4, locals().size)
            locals().forEach { assertTrue(store.original(owner, JSONObject(it.json).text("id")).isFile) }
        } finally {
            resolver.call(provider, "fixture-clear", null, null)
            store.dao.discardOperations(owner); store.dao.discardRecords(owner); store.directory(owner).deleteRecursively()
        }
    }
    @Test fun offlineMutationsFollowUploadIdentityAndOriginalRemainsAvailable() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val owner = "upload-test-${UUID.randomUUID()}"
        try {
            val id = store.stageImport(owner, "book.epub") { fixtureEpub().inputStream() }
            val mutation = LibraryModel.progress(emptyReadingState(), "file", "epub:1:0.3", .65)
            store.saveMutation(owner, id, mutation)
            val remoteId = UUID.randomUUID().toString()
            store.completeImport(owner, id, JSONObject().put("id", remoteId).put("format", "epub").put("state", emptyReadingState()))
            assertEquals(remoteId, store.remoteId(owner, id))
            assertEquals("epub:1:0.3", store.state(owner, remoteId).getJSONObject("progress").getJSONObject("file").text("location"))
            assertEquals(remoteId, store.dao.operations(owner).first { it.kind == "mutation" }.book)
            assertTrue(store.original(owner, remoteId).isFile)
            assertArrayEquals(store.original(owner, id).readBytes(), store.original(owner, remoteId).readBytes())
            store.completeImport(owner, id, JSONObject().put("id", remoteId).put("format", "epub").put("state", emptyReadingState()))
            assertEquals(2, store.dao.operations(owner).size)
        } finally { store.dao.discardOperations(owner); store.dao.discardRecords(owner); store.directory(owner).deleteRecursively() }
    }
    @Test fun invalidBooksLeaveNoOutboxOrOriginalAndEpubPathsCannotEscapeArchive() {
        val store = LibraryStore.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val owner = "invalid-test-${UUID.randomUUID()}"
        try {
            assertThrows(Exception::class.java) { store.stageImport(owner, "broken.epub") { "invalid".byteInputStream() } }
            assertTrue(store.dao.operations(owner).isEmpty()); assertTrue(store.dao.records(owner).isEmpty())
            assertTrue(store.directory(owner).listFiles()!!.isEmpty())
            assertEquals("OEBPS/chapter.xhtml", libraryEpubPath("OEBPS/book.opf", "chapter.xhtml#p1"))
            assertThrows(IllegalArgumentException::class.java) { libraryEpubPath("OEBPS/book.opf", "../../private") }
            assertThrows(IllegalArgumentException::class.java) { libraryEpubPath("OEBPS/book.opf", "https://example.com/book") }
            assertThrows(IllegalArgumentException::class.java) { libraryEpubPath("OEBPS/book.opf", "%2e%2e/%2e%2e/private") }
        } finally { store.dao.discardOperations(owner); store.dao.discardRecords(owner); store.directory(owner).deleteRecursively() }
    }
}
