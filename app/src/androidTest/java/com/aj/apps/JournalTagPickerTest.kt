package com.aj.apps

import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.aj.apps.journal.*
import com.aj.apps.shared.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class JournalTagPickerTest {
    @get:Rule val rule = createComposeRule()

    @Test fun dropdownSelectsFuzzyMatchesAndCreatesAndRemovesTags() {
        val created = mutableListOf<String>()
        rule.setContent {
            var selected by remember { mutableStateOf(emptyList<String>()) }
            AJTheme(Appearance.Light) {
                JournalTagPicker(selected, listOf("Travel", "Work"), "Travel to the mountains", true,
                    { selected = it }, { created.add(it); it })
            }
        }
        rule.onNodeWithText("Tags").performClick()
        rule.onNodeWithText("+ New tag").assertExists()
        rule.onNodeWithText("Tags").performTextInput("trvel")
        rule.onNodeWithText("Travel").assertExists().performClick()
        rule.onNodeWithContentDescription("Remove tag Travel").assertExists()
        rule.onNodeWithText("Tags").performClick().performTextInput("Family")
        rule.onNodeWithText("+ New tag “Family”").performClick()
        rule.onNodeWithContentDescription("Remove tag Family").assertExists()
        rule.onNodeWithContentDescription("Remove tag Travel").performClick()
        rule.onNodeWithContentDescription("Remove tag Travel").assertDoesNotExist()
        rule.runOnIdle { assertEquals(listOf("Family"), created) }
    }

    @Test fun databaseUpgradePreservesEntriesMutationsAndUnusedTagsAcrossReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "journal-tags-test-${UUID.randomUUID()}.db"
        val path = context.getDatabasePath(name)
        path.parentFile!!.mkdirs()
        try {
            SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
                db.execSQL("CREATE TABLE records (owner TEXT NOT NULL, id TEXT NOT NULL, json TEXT NOT NULL, status TEXT NOT NULL, PRIMARY KEY(owner, id))")
                db.execSQL("CREATE TABLE mutations (owner TEXT NOT NULL, entryId TEXT NOT NULL, operationId TEXT NOT NULL, json TEXT NOT NULL, kind TEXT NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(owner, entryId))")
                db.execSQL("INSERT INTO records VALUES ('owner','entry','{}','Saved locally')")
                db.execSQL("INSERT INTO mutations VALUES ('owner','entry','operation','{}','save',1)")
                db.version = 1
            }
            fun open() = Room.databaseBuilder(context, JournalDatabase::class.java, name).addMigrations(JournalStore.TAG_MIGRATION).build()
            val upgraded = open()
            try {
                val dao = upgraded.journal()
                assertEquals("entry", dao.records("owner").single().id)
                assertEquals("operation", dao.mutations("owner").single().operationId)
                dao.insertTag(JournalDatabase.Tag().apply { owner = "owner"; key = "travel"; this.name = "Travel"; pending = true })
                dao.insertTag(JournalDatabase.Tag().apply { owner = "owner"; key = "travel"; this.name = "travel"; pending = false })
                assertTrue(dao.tags("owner").single().pending)
                dao.acknowledgeTag("owner", "travel", "Travel")
                dao.discardRecords("owner"); dao.discardMutations("owner")
            } finally { upgraded.close() }
            val reopened = open()
            try {
                assertEquals("Travel", reopened.journal().tags("owner").single().name)
                assertFalse(reopened.journal().tags("owner").single().pending)
                assertTrue(reopened.journal().tags("other").isEmpty())
            } finally { reopened.close() }
        } finally { context.deleteDatabase(name) }
    }
}
