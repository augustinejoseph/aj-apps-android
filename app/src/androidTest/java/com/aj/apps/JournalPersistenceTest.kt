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
