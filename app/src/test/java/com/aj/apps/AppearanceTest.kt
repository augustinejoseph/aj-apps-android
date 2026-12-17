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
    @Test fun navigationScopeIsFourAppsWithFourDestinations() {
        assertEquals(4, Module.entries.size)
        Module.entries.forEach { assertEquals(4, it.destinations.size); assertEquals("More", it.destinations.last()) }
    }
}
