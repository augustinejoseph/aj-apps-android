package com.aj.apps

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.aj.apps.journal.JournalDatabase
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class JournalPersistenceTest {
    @Test fun cameraPhotoOrientationIsRespected() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = java.io.File.createTempFile("journal-photo-test-", ".jpg", context.cacheDir)
        try {
            val original = android.graphics.Bitmap.createBitmap(4, 2, android.graphics.Bitmap.Config.ARGB_8888)
            file.outputStream().use { original.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
            original.recycle()
            android.media.ExifInterface(file.path).apply { setAttribute(android.media.ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() }
            val decoded = checkNotNull(com.aj.apps.journal.loadJournalPhoto(file))
            assertEquals(2, decoded.width)
            assertEquals(4, decoded.height)
            decoded.recycle()
        } finally { file.delete() }
    }

    @Test fun selectedPhotoPreviewRespectsAllExifOrientations() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = java.io.File(context.cacheDir, "journal-camera").apply { mkdirs() }
        val file = java.io.File.createTempFile("orientation-test-", ".jpg", directory)
        try {
            val original = android.graphics.Bitmap.createBitmap(40, 20, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(original)
            val paint = android.graphics.Paint()
            listOf(android.graphics.Color.RED, android.graphics.Color.GREEN, android.graphics.Color.BLUE, android.graphics.Color.YELLOW).forEachIndexed { index, color ->
                paint.color = color
                val left = (index % 2) * 20f
                val top = (index / 2) * 10f
                canvas.drawRect(left, top, left + 20f, top + 10f, paint)
            }
            file.outputStream().use { original.compress(android.graphics.Bitmap.CompressFormat.JPEG, 100, it) }
            original.recycle()
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.journal.files", file)
            val expectedCorners = listOf(android.graphics.Color.RED, android.graphics.Color.GREEN, android.graphics.Color.YELLOW, android.graphics.Color.BLUE,
                android.graphics.Color.RED, android.graphics.Color.BLUE, android.graphics.Color.YELLOW, android.graphics.Color.GREEN)
            (1..8).forEach { orientation ->
                android.media.ExifInterface(file.path).apply { setAttribute(android.media.ExifInterface.TAG_ORIENTATION, orientation.toString()); saveAttributes() }
                val decoded = checkNotNull(com.aj.apps.journal.loadSelectedJournalPhoto(context.contentResolver, uri))
                assertEquals(if (orientation >= 5) 20 else 40, decoded.width)
                assertEquals(if (orientation >= 5) 40 else 20, decoded.height)
                val actual = decoded.getPixel(3, 3)
                val expected = expectedCorners[orientation - 1]
                assertTrue(kotlin.math.abs(android.graphics.Color.red(actual) - android.graphics.Color.red(expected)) < 40)
                assertTrue(kotlin.math.abs(android.graphics.Color.green(actual) - android.graphics.Color.green(expected)) < 40)
                assertTrue(kotlin.math.abs(android.graphics.Color.blue(actual) - android.graphics.Color.blue(expected)) < 40)
                decoded.recycle()
            }
        } finally { file.delete() }
    }

    @Test fun accountPartitionsAndPendingChangesSurviveDatabaseReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "journal-test-${UUID.randomUUID()}.db"
        var database = Room.databaseBuilder(context, JournalDatabase::class.java, name).build()
        try {
            database.runInTransaction {
                database.journal().putRecord(JournalDatabase.Record().apply { owner = "server-A:owner"; id = "same-id"; json = "{\"body\":\"private A\"}" })
                database.journal().putRecord(JournalDatabase.Record().apply { owner = "server-B:owner"; id = "same-id"; json = "{\"body\":\"private B\"}" })
                database.journal().putMutation(JournalDatabase.Mutation().apply { owner = "server-A:owner"; entryId = "same-id"; operationId = "newer-edit" })
            }
            database.close()
            database = Room.databaseBuilder(context, JournalDatabase::class.java, name).build()
            assertEquals(1, database.journal().records("server-A:owner").size)
            assertTrue(database.journal().record("server-A:owner", "same-id").json.contains("private A"))
            assertTrue(database.journal().record("server-B:owner", "same-id").json.contains("private B"))
            // A response to an older upload must never remove a newer pending edit.
            database.journal().acknowledge("server-A:owner", "same-id", "older-edit")
            assertEquals("newer-edit", database.journal().mutation("server-A:owner", "same-id").operationId)
            database.journal().acknowledge("server-A:owner", "same-id", "newer-edit")
            assertNull(database.journal().mutation("server-A:owner", "same-id"))
            assertEquals(1, database.journal().records("server-B:owner").size)
        } finally { database.close(); context.deleteDatabase(name) }
    }
}
