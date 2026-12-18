package com.aj.apps

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class SignInCallbackTest {
    @Test fun browserReturnIntentResolvesToMainActivity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent.parseUri(
            "intent://journal/native/callback?code=${"c".repeat(43)}&state=${"s".repeat(43)}#Intent;scheme=ajjournal;end",
            Intent.URI_INTENT_SCHEME,
        ).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.packageName)
        assertEquals("ajjournal", intent.data?.scheme)
        assertEquals("journal", intent.data?.host)
        assertEquals("/native/callback", intent.data?.path)
        assertEquals(
            MainActivity::class.java.name,
            context.packageManager.resolveActivity(intent, 0)?.activityInfo?.name,
        )
    }
}
