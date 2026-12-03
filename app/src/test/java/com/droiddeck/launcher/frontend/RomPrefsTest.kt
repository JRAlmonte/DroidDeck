package com.droiddeck.launcher.frontend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RomPrefsTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val keys = listOf("rom:psx/Doom.chd", "system:ps1")

    @Test fun aGameSettingComesBeforeItsSystemsAndFallsBackToIt() {
        RomPrefs.set(app, "ps1Pad", "system:ps1", "DigitalController")
        assertEquals("DigitalController", RomPrefs.resolve(app, "ps1Pad", keys))
        RomPrefs.set(app, "ps1Pad", "rom:psx/Doom.chd", "AnalogController")
        assertEquals("AnalogController", RomPrefs.resolve(app, "ps1Pad", keys))
        RomPrefs.set(app, "ps1Pad", "rom:psx/Doom.chd", null)
        assertEquals("DigitalController", RomPrefs.resolve(app, "ps1Pad", keys))
    }

    @Test fun aValueTheSettingNoLongerTakesIsSkipped() {
        RomPrefs.set(app, "ps1Pad", "rom:psx/Doom.chd", "Gone")
        RomPrefs.set(app, "ps1Pad", "system:ps1", "DigitalController")
        assertEquals("DigitalController", RomPrefs.resolve(app, "ps1Pad", keys) { it.endsWith("Controller") })
    }

    @Test fun clearingAScopeLeavesTheOthers() {
        RomPrefs.set(app, "ps1Pad", "rom:psx/Doom.chd", "AnalogController")
        RomPrefs.set(app, "ps1Aspect", "rom:psx/Doom.chd", "16:9")
        RomPrefs.set(app, "ps1Pad", "system:ps1", "DigitalController")
        assertTrue(RomPrefs.has(app, "rom:psx/Doom.chd"))
        RomPrefs.clear(app, "rom:psx/Doom.chd")
        assertFalse(RomPrefs.has(app, "rom:psx/Doom.chd"))
        assertEquals("DigitalController", RomPrefs.get(app, "ps1Pad", "system:ps1"))
    }

    @Test fun resetForgetsEverything() {
        RomPrefs.set(app, "ps1Pad", "system:ps1", "DigitalController")
        RomPrefs.resetAll(app)
        assertNull(RomPrefs.resolve(app, "ps1Pad", keys))
    }
}
