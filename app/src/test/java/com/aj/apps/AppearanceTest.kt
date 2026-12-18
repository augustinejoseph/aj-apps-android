package com.aj.apps

import com.aj.apps.shared.Appearance
import org.junit.Assert.*
import org.junit.Test

class AppearanceTest {
    @Test fun explicitAppearanceOverridesSystem() {
        for (systemDark in listOf(false, true)) {
            assertFalse(Appearance.Light.isDark(systemDark))
            assertTrue(Appearance.Dark.isDark(systemDark))
            assertEquals(systemDark, Appearance.System.isDark(systemDark))
        }
    }
    @Test fun unknownPreferenceFallsBackToSystem() {
        assertEquals(Appearance.System, Appearance.restore(null))
        assertEquals(Appearance.System, Appearance.restore("future"))
        Appearance.entries.forEach { assertEquals(it, Appearance.restore(it.name)) }
    }
    @Test fun onlyJournalIsAvailableUntilOtherBackendsAreIntegrated() {
        assertEquals(4, AppModule.entries.size)
        assertEquals(listOf(AppModule.Journal), AppModule.entries.filter { it.available })
    }
}
