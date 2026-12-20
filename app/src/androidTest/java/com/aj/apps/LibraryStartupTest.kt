package com.aj.apps

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import com.aj.apps.library.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class LibraryStartupTest {
    @get:Rule val rule = createEmptyComposeRule()
    @Test fun cacheFailureKeepsSavedAccountAndDoesNotAskForSignIn() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "com.aj.apps.librarytest") { "Use the isolated test package" }
        val store = LibraryStore.get(context)
        assertNull(store.credentials.account())
        store.credentials.save("https://offline.invalid", JSONObject().put("audience", "aj-library").put("token", "synthetic-unused")
            .put("email", "fixture@example.com").put("accountId", "startup-${UUID.randomUUID()}").put("expiresAt", "2027-01-01T00:00:00.000Z"))
        val owner = store.account().scope
        store.dao.put(LibraryDatabase.Record().apply { this.owner = owner; id = "book:${UUID.randomUUID()}"; json = "invalid fixture JSON" })
        try {
            ActivityScenario.launch(LibraryActivity::class.java).use {
                rule.waitUntil(10000) { rule.onAllNodesWithText("Could not load saved books. Your sign-in is kept. Use Sync to retry.").fetchSemanticsNodes().isNotEmpty() }
                rule.onNodeWithText("Your library, with you.").assertDoesNotExist()
                assertEquals(owner, store.credentials.account()!!.scope)
            }
        } finally {
            WorkManager.getInstance(context).cancelAllWorkByTag("library:$owner").result.get()
            store.credentials.clear(); store.dao.discardOperations(owner); store.dao.discardRecords(owner); store.directory(owner).deleteRecursively()
        }
    }
}
