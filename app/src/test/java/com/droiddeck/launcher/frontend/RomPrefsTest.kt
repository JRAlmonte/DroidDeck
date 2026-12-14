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


    @Test fun resetForgetsEverything() {
        RomPrefs.set(app, "ps1Pad", "system:ps1", "DigitalController")
        RomPrefs.resetAll(app)
        assertNull(RomPrefs.resolve(app, "ps1Pad", keys))
    }

    @Test fun aGamesSettingComesBeforeItsSystemsAndReachesTheEmulator() {
        val saved = mapOf("ps1Pad.system:ps1" to "DigitalController", "ps1Pad.rom:psx/Doom.chd" to "AnalogController", "analogDpad.system:ps1" to "7")
        assertEquals(listOf("DROIDDECK_PS1_PAD=AnalogController"), RomPrefs.env(saved::get, keys))
        assertEquals(listOf("DROIDDECK_PS1_PAD=DigitalController"), RomPrefs.env(saved::get, listOf("rom:psx/Quake.chd", "system:ps1")))
        assertTrue(RomPrefs.env(saved::get, emptyList()).isEmpty())
    }

    @Test fun aRunSessionOfARomGetsItsSettingsAndOtherSessionsDoNot() {
        RomPrefs.set(app, "ps1Pad", "system:ps1", "DigitalController")
        RomPrefs.set(app, "ps1Aspect", "rom:psx/Doom.chd", "16:9")
        val args = listOf("-batch", "/root/ROMs/psx/Doom.chd")
        val run = RomPrefs.launch(app, run = true, program = "/usr/bin/duckstation-qt", args = args)
        assertEquals(keys, run.keys)
        assertEquals(listOf("DROIDDECK_PS1_PAD=DigitalController", "DROIDDECK_PS1_ASPECT=16:9"), run.env)
        assertTrue(RomPrefs.launch(app, run = false, program = "/usr/bin/duckstation-qt", args = args).env.isEmpty())
        assertTrue(RomPrefs.launch(app, run = true, program = "/usr/bin/duckstation-qt", args = listOf("-batch")).env.isEmpty())
    }

    @Test fun eachEmulatorIsOfferedItsOwnSettings() {
        assertEquals(listOf(RomPrefs.Setting.PS1_PAD, RomPrefs.Setting.PS1_ASPECT, RomPrefs.Setting.RESOLUTION, RomPrefs.Setting.SHOW_FPS),
            RomPrefs.settings("duckstation"))
        assertEquals(listOf(RomPrefs.Setting.N3DS_LAYOUT, RomPrefs.Setting.N3DS_SWAP, RomPrefs.Setting.N3DS_SCREENS, RomPrefs.Setting.RESOLUTION),
            RomPrefs.settings("azahar"))
        assertEquals(listOf(RomPrefs.Setting.RESOLUTION, RomPrefs.Setting.SHOW_FPS, RomPrefs.Setting.WIDESCREEN), RomPrefs.settings("dolphin"))
        assertTrue(RomPrefs.settings("melonds").none { it == RomPrefs.Setting.RESOLUTION || it == RomPrefs.Setting.SHOW_FPS })
        assertEquals(listOf(RomPrefs.Setting.SHOW_FPS), RomPrefs.settings("cemu"))
        assertEquals(listOf(RomPrefs.Setting.RESOLUTION), RomPrefs.settings("simple64"))
        assertTrue(RomPrefs.Setting.SHOW_FPS in RomPrefs.settings("retroarch", listOf("system:snes")))
        assertTrue(RomPrefs.Setting.WIDESCREEN !in RomPrefs.settings("retroarch", listOf("system:snes")))
        assertTrue(RomPrefs.Setting.WIDESCREEN in RomPrefs.settings("retroarch", listOf("system:ps1")))
        assertTrue(RomPrefs.Setting.WIDESCREEN !in RomPrefs.settings("duckstation"))
        assertEquals(listOf(RomPrefs.Setting.RESOLUTION, RomPrefs.Setting.CONSOLE_MODE), RomPrefs.settings("ryujinx"))
        assertEquals(listOf(RomPrefs.Setting.RESOLUTION, RomPrefs.Setting.SHOW_FPS, RomPrefs.Setting.CONSOLE_MODE), RomPrefs.settings("eden"))
        assertFalse(RomPrefs.Setting.CONSOLE_MODE.screen)
    }

    @Test fun retroArchOffersAResolutionOnlyForTheCoresThatHaveOneInTheirOwnSteps() {
        val resolution = RomPrefs.Setting.RESOLUTION
        assertEquals(listOf("1", "2", "4"), RomPrefs.values(resolution, "retroarch", listOf("rom:psx/Doom.chd", "system:ps1")))
        assertEquals(listOf("1", "2", "4"), RomPrefs.values(resolution, "retroarch", listOf("system:n64")))
        assertTrue(RomPrefs.values(resolution, "retroarch", listOf("system:snes")).isEmpty())
        assertTrue(resolution !in RomPrefs.settings("retroarch", listOf("system:snes")))
        assertEquals(listOf("1", "2", "4"), RomPrefs.values(resolution, "simple64", listOf("system:n64")))
        assertTrue(RomPrefs.values(resolution, "rmg", listOf("system:n64")).isEmpty())
    }

    @Test fun aSharedSystemStepRetroArchLacksShowsAsTheStepBelowIt() {
        val resolution = RomPrefs.Setting.RESOLUTION
        assertEquals("2", RomPrefs.applied(resolution, "retroarch", listOf("system:ps1"), "3"))
        assertEquals("4", RomPrefs.applied(resolution, "retroarch", listOf("system:ps1"), "4"))
        assertEquals("3", RomPrefs.applied(resolution, "duckstation", listOf("system:ps1"), "3"))
        assertEquals(RomPrefs.OWN, RomPrefs.applied(resolution, "retroarch", listOf("system:ps1"), RomPrefs.OWN))
    }

    @Test fun aGameLeftToTheEmulatorsOwnSettingSendsNothingAndHidesItsSystemsValue() {
        val saved = mapOf("resolution.system:ps1" to "2", "resolution.rom:psx/Doom.chd" to RomPrefs.OWN, "widescreen.rom:psx/Doom.chd" to RomPrefs.OWN,
            "widescreen.system:ps1" to "true")
        assertEquals(emptyList<String>(), RomPrefs.env(saved::get, keys))
        assertEquals(listOf("DROIDDECK_RESOLUTION=2", "DROIDDECK_WIDESCREEN=true"), RomPrefs.env(saved::get, listOf("rom:psx/Quake.chd", "system:ps1")))
        RomPrefs.set(app, RomPrefs.Setting.WIDESCREEN, "system:ps1", "true")
        RomPrefs.set(app, RomPrefs.Setting.WIDESCREEN, "rom:psx/Doom.chd", RomPrefs.OWN)
        assertFalse(RomPrefs.wide(app, keys, "/usr/bin/retroarch", emptyList()))
    }

    @Test fun anAppImageEmulatorAddedAsAnAppGetsAWideOutputToo() {
        val n64 = listOf("rom:n64/Mario.z64", "system:n64")
        RomPrefs.set(app, RomPrefs.Setting.WIDESCREEN, "system:n64", "true")
        assertTrue(RomPrefs.wide(app, n64, "/root/Applications/RMG-Portable.AppImage", listOf("--nogui", "-q", "/root/ROMs/n64/Mario.z64")))
        assertFalse(RomPrefs.wide(app, n64, "/root/Applications/Tool.AppImage", listOf("/root/ROMs/n64/RMG Mario.z64")))
    }

    @Test fun aGamesResolutionReachesItsEmulatorAndItsSystemsIsTheFallback() {
        val saved = mapOf("resolution.system:ps1" to "2", "resolution.rom:psx/Doom.chd" to "4", "resolution.rom:psx/Quake.chd" to "8")
        assertEquals(listOf("DROIDDECK_RESOLUTION=4"), RomPrefs.env(saved::get, keys))
        assertEquals(listOf("DROIDDECK_RESOLUTION=2"), RomPrefs.env(saved::get, listOf("rom:psx/Quake.chd", "system:ps1")))
    }

    @Test fun arrangedScreensReachAzaharOnlyInTheirOwnShape() {
        val keys = listOf("rom:3ds/Zelda.3ds", "system:3ds")
        val rects = "2400,1080,0,0,1500,900,1600,540,720,540"
        val saved = mapOf("3dsLayout.system:3ds" to "6", "3dsScreens.system:3ds" to rects, "3dsScreens.rom:3ds/Zelda.3ds" to "1,2,3")
        assertEquals(listOf("DROIDDECK_3DS_LAYOUT=6", "DROIDDECK_3DS_CUSTOM=$rects"), RomPrefs.env(saved::get, keys))
        assertFalse(RomPrefs.Setting.N3DS_SCREENS.hasChooser)
    }

    @Test fun aWidePs1PictureGetsAWideOutputFromDuckStationsAspectSetting() {
        val display = com.droiddeck.launcher.session.SessionDisplay
        val duck = "/opt/appimages/duckstation.AppImage"
        assertEquals(1440 to 1080, display.gameSize(keys, null, RomPrefs.wide(app, keys, duck, emptyList())))
        RomPrefs.set(app, RomPrefs.Setting.PS1_ASPECT, "system:ps1", "16:9")
        assertEquals(1920 to 1080, display.gameSize(keys, null, RomPrefs.wide(app, keys, duck, emptyList())))
        assertEquals(1440 to 1080, display.gameSize(keys, null, RomPrefs.wide(app, keys, "/usr/bin/retroarch", emptyList())))
        RomPrefs.set(app, RomPrefs.Setting.PS1_ASPECT, "rom:psx/Doom.chd", "widescreen")
        assertEquals(1920 to 1080, display.gameSize(keys, null, RomPrefs.wide(app, keys, duck, emptyList())))
        RomPrefs.set(app, RomPrefs.Setting.PS1_ASPECT, "rom:psx/Doom.chd", "4:3")
        assertEquals(1440 to 1080, display.gameSize(keys, null, RomPrefs.wide(app, keys, duck, emptyList())))
    }

    @Test fun aWidescreenGameGetsAWideOutputOnlyFromAnEmulatorThatDrawsItWide() {
        val display = com.droiddeck.launcher.session.SessionDisplay
        val n64 = listOf("rom:n64/Mario.z64", "system:n64")
        val flatpak = com.droiddeck.launcher.runtime.FlatpakManager.LAUNCHER
        val rmg = listOf("com.github.Rosalie241.RMG", "--nogui", "-q", "/root/ROMs/n64/Mario.z64")
        val simple64 = listOf("io.github.simple64.simple64", "--nogui", "/root/ROMs/n64/Mario.z64")
        RomPrefs.set(app, RomPrefs.Setting.WIDESCREEN, "system:n64", "true")
        assertEquals(1920 to 1080, display.gameSize(n64, null, RomPrefs.wide(app, n64, flatpak, rmg)))
        assertEquals(1440 to 1080, display.gameSize(n64, null, RomPrefs.wide(app, n64, flatpak, simple64)))
        assertEquals(1440 to 1080, display.gameSize(n64, null, RomPrefs.wide(app, n64, "/usr/bin/retroarch", emptyList())))
        RomPrefs.set(app, RomPrefs.Setting.WIDESCREEN, "system:ps1", "true")
        assertTrue(RomPrefs.wide(app, keys, "/usr/bin/retroarch", emptyList()))
        assertFalse(RomPrefs.wide(app, keys, "/opt/appimages/duckstation.AppImage", emptyList()))
        RomPrefs.set(app, RomPrefs.Setting.WIDESCREEN, "system:wii", "true")
        assertEquals(1920 to 1080, display.gameSize(listOf("system:wii"), null, true))
        assertEquals(1620 to 1080, display.gameSize(listOf("system:gba"), null, true))
    }

    @Test fun twoDsScreensAreEvenUnlessSizesAreChosen() {
        val keys = listOf("rom:nds/Mario.nds", "system:ds")
        assertEquals(listOf("DROIDDECK_DS_LAYOUT=1", "DROIDDECK_DS_SIZING=0"), RomPrefs.env(mapOf("dsLayout.system:ds" to "1")::get, keys))
        assertEquals(listOf("DROIDDECK_DS_LAYOUT=1", "DROIDDECK_DS_SIZING=2"),
            RomPrefs.env(mapOf("dsLayout.system:ds" to "1", "dsSizing.rom:nds/Mario.nds" to "2")::get, keys))
        assertEquals(listOf("DROIDDECK_DS_LAYOUT=2", "DROIDDECK_DS_SIZING=0"), RomPrefs.env(mapOf("dsLayout.system:ds" to "2")::get, keys))
        assertEquals(listOf("DROIDDECK_DS_LAYOUT=3"), RomPrefs.env(mapOf("dsLayout.system:ds" to "3")::get, keys))
        RomPrefs.set(app, RomPrefs.Setting.DS_LAYOUT, "system:ds", "3")
        assertNull(RomPrefs.dsPair(app, keys))
        RomPrefs.set(app, RomPrefs.Setting.DS_LAYOUT, "system:ds", "1")
        assertEquals(com.droiddeck.launcher.session.SessionDisplay.DsPair.STACKED, RomPrefs.dsPair(app, keys))
        assertEquals("top", RomPrefs.picturePosition(app, keys))
        RomPrefs.set(app, RomPrefs.Setting.DS_LAYOUT, "system:ds", "2")
        assertEquals(com.droiddeck.launcher.session.SessionDisplay.DsPair.BESIDE, RomPrefs.dsPair(app, keys))
        assertEquals("top", RomPrefs.picturePosition(app, keys))
        RomPrefs.set(app, RomPrefs.Setting.DS_SIZING, "rom:nds/Mario.nds", "4")
        assertNull(RomPrefs.dsPair(app, keys))
    }

    @Test fun aRunningDsGameKeepsThePairItStartedWithAndARelaunchTakesTheNewOne() {
        val keys = listOf("rom:nds/Mario.nds", "system:ds")
        RomPrefs.set(app, RomPrefs.Setting.DS_LAYOUT, "system:ds", "1")
        RomPrefs.startedWith(keys, RomPrefs.dsPair(app, keys))
        RomPrefs.set(app, RomPrefs.Setting.DS_LAYOUT, "system:ds", "2")
        assertEquals(com.droiddeck.launcher.session.SessionDisplay.DsPair.STACKED, RomPrefs.sessionDsPair(app, keys, null, running = true))
        assertEquals(com.droiddeck.launcher.session.SessionDisplay.DsPair.STACKED, RomPrefs.keptDsPair(app, keys, null, running = true))
        RomPrefs.startedWith(null, null)
        assertEquals(com.droiddeck.launcher.session.SessionDisplay.DsPair.BESIDE, RomPrefs.sessionDsPair(app, keys, null, running = true))
        assertNull(RomPrefs.keptDsPair(app, keys, null, running = true))
        RomPrefs.startedWith(keys, RomPrefs.dsPair(app, keys))
        assertNull(RomPrefs.keptDsPair(app, keys, null, running = true))
    }

    // Sideways the stacked pair sits between the left and right controls; side by side it would run under them.
    @Test fun aPhoneStacksDsScreensUntilALayoutIsChosen() {
        val keys = listOf("rom:nds/Mario.nds", "system:ds")
        assertEquals(listOf("DROIDDECK_DS_LAYOUT=1", "DROIDDECK_DS_SIZING=0"), RomPrefs.env(app, keys))
        com.droiddeck.launcher.session.SessionPrefs.setOrientation(app, "steam", android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        assertEquals(listOf("DROIDDECK_DS_LAYOUT=1", "DROIDDECK_DS_SIZING=0"), RomPrefs.env(app, keys))
        assertEquals(com.droiddeck.launcher.session.SessionDisplay.DsPair.STACKED, RomPrefs.dsPair(app, keys))
        assertEquals("1", RomPrefs.default(app, RomPrefs.Setting.DS_LAYOUT, keys))
        assertNull(RomPrefs.default(app, RomPrefs.Setting.DS_SIZING, keys))
        assertEquals("0", RomPrefs.unchosen(app, RomPrefs.Setting.DS_SIZING, keys))
        assertEquals("1", RomPrefs.unchosen(app, RomPrefs.Setting.DS_LAYOUT, keys))
        assertEquals(emptyList<String>(), RomPrefs.env(app, this.keys))
        RomPrefs.set(app, RomPrefs.Setting.DS_LAYOUT, "system:ds", "3")
        assertEquals(listOf("DROIDDECK_DS_LAYOUT=3"), RomPrefs.env(app, keys))
        assertNull(RomPrefs.dsPair(app, keys))
        assertNull(RomPrefs.unchosen(app, RomPrefs.Setting.DS_SIZING, keys))
    }

    @Config(sdk = [33], qualifiers = "sw600dp")
    @Test fun anUnfoldedScreenPutsDsScreensSideBySideUntilALayoutIsChosen() {
        val keys = listOf("rom:nds/Mario.nds", "system:ds")
        org.robolectric.Shadows.shadowOf(app.packageManager).setSystemFeature("android.hardware.sensor.hinge_angle", true)
        assertEquals(listOf("DROIDDECK_DS_LAYOUT=2", "DROIDDECK_DS_SIZING=0"), RomPrefs.env(app, keys))
        assertEquals(com.droiddeck.launcher.session.SessionDisplay.DsPair.BESIDE, RomPrefs.dsPair(app, keys))
        assertEquals("2", RomPrefs.default(app, RomPrefs.Setting.DS_LAYOUT, keys))
        assertEquals("top", RomPrefs.picturePosition(app, keys))
        assertEquals(emptyList<String>(), RomPrefs.env(app, this.keys))
        RomPrefs.set(app, RomPrefs.Setting.DS_LAYOUT, "system:ds", "1")
        assertEquals(com.droiddeck.launcher.session.SessionDisplay.DsPair.STACKED, RomPrefs.dsPair(app, keys))
        RomPrefs.set(app, RomPrefs.Setting.DS_SIZING, "system:ds", "1")
        assertEquals(listOf("DROIDDECK_DS_LAYOUT=1", "DROIDDECK_DS_SIZING=1"), RomPrefs.env(app, keys))
        assertNull(RomPrefs.dsPair(app, keys))
    }

    @Config(sdk = [33], qualifiers = "sw600dp")
    @Test fun aWideScreenKeepsTheEmulatorsOwnDsLayout() {
        com.droiddeck.launcher.session.SessionPrefs.setOrientation(app, "steam", android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        assertEquals(emptyList<String>(), RomPrefs.env(app, listOf("rom:nds/Mario.nds", "system:ds")))
    }

    @Test fun aGamesPicturePositionComesBeforeItsSystemsAndTheRunDefault() {
        assertEquals("top", RomPrefs.picturePosition(app, keys))
        assertEquals("center", RomPrefs.picturePosition(app, listOf("rom:nds/Mario.nds", "system:nds")))
        assertEquals("top", RomPrefs.picturePosition(app, emptyList(), listOf("system:ps1")))
        com.droiddeck.launcher.session.SessionPrefs.setRunPicturePosition(app, "left")
        assertEquals("center", com.droiddeck.launcher.session.SessionPrefs.picturePosition(app, portrait = false))
        assertEquals("left", RomPrefs.picturePosition(app, keys))
        RomPrefs.set(app, RomPrefs.PICTURE, "system:ps1", "top")
        assertEquals("top", RomPrefs.picturePosition(app, keys))
        RomPrefs.set(app, RomPrefs.PICTURE, "rom:psx/Doom.chd", "bottom")
        assertEquals("bottom", RomPrefs.picturePosition(app, keys))
        RomPrefs.set(app, RomPrefs.PICTURE, "rom:psx/Doom.chd", "sideways")
        assertEquals("top", RomPrefs.picturePosition(app, keys))
    }
}
