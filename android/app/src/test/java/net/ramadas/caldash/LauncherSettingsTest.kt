package net.ramadas.caldash

import net.ramadas.caldash.data.settings.Settings
import org.junit.Assert.assertEquals
import org.junit.Test

class LauncherSettingsTest {
    @Test
    fun launcherStartsWithNoAppsSelected() {
        assertEquals(emptySet<String>(), Settings().selectedLauncherApps)
    }

    @Test
    fun unavailableAppsAreRemovedWithoutSelectingNewApps() {
        val keep = "com.example.keep/.MainActivity"
        val removed = "com.example.removed/.MainActivity"
        val newApp = "com.example.new/.MainActivity"
        val settings = Settings(selectedLauncherApps = setOf(keep, removed), autoHideControls = true)

        assertEquals(settings.copy(selectedLauncherApps = setOf(keep)), settings.withAvailableLauncherApps(setOf(keep, newApp)))
    }
}
