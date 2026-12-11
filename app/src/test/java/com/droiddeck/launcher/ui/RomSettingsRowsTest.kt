package com.droiddeck.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import com.droiddeck.launcher.R
import com.droiddeck.launcher.frontend.Library
import com.droiddeck.launcher.frontend.RomPrefs
import com.droiddeck.launcher.frontend.RomPrefs.Setting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w1000dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RomSettingsRowsTest {
    @get:Rule val compose = createRobolectricComposeRule()
    private val context get() = RuntimeEnvironment.getApplication()
    private val game = "rom:gc/Melee.iso"
    private val system = "system:gc"

    private val actions = FrontEndActions(
        onPlay = {}, onPlayDesktopUi = {}, onSteamGame = {}, onDesktop = {}, onEmulator = {},
        onRom = {}, onResume = {}, onSteamSettings = {}, onDesktopSettings = {},
        onInstallPackage = {}, onRemovePackage = {}, onRuntime = {}, onFrameGenPick = {},
        onProtons = {}, onComponents = {}, onPerformance = {},
        onRoms = {}, onFiles = {}, onLogs = {},
        onSetPhantomProcessLimit = { _, _ -> },
    )

    private fun emulator(id: String, program: String) = Library.Emulator(id, id, "", program, true, emptyList())

    @Before fun reset() {
        RomPrefs.resetAll(context)
    }

    private fun gamePage(e: Library.Emulator, path: String) = compose.setContent { DroidDeckTheme {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            RomSettingsGroup(e, Library.Rom("game", File("/tmp/game"), path, e.id), actions)
        }
    } }

    private fun pick(tag: String, label: String) {
        compose.onNodeWithTag("setting-$tag").performScrollTo().performClick()
        compose.onNodeWithText(label, substring = false).performClick()
    }

    @Test fun aGamesResolutionIsItsOwnAndInheritsItsSystemsUntilPicked() {
        RomPrefs.set(context, Setting.RESOLUTION, system, "2")
        gamePage(emulator("dolphin", "/opt/appimages/dolphin.AppImage"), "/root/ROMs/gc/Melee.iso")
        val twice = context.getString(R.string.rom_screen_times, 2)
        compose.onNodeWithText(context.getString(R.string.input_quick_inherit, twice), substring = false).performScrollTo().assertExists()
        pick("rom-resolution-$game", context.getString(R.string.rom_screen_times, 3))
        compose.runOnIdle {
            assertEquals("3", RomPrefs.get(context, Setting.RESOLUTION, game))
            assertEquals("2", RomPrefs.get(context, Setting.RESOLUTION, system))
        }
    }

    @Test fun aCoreThatStepsByDoublingIsOfferedOnlyItsSteps() {
        gamePage(emulator("retroarch", "/usr/bin/retroarch"), "/root/ROMs/n64/Mario.z64")
        compose.onNodeWithTag("setting-rom-resolution-rom:n64/Mario.z64").performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.rom_screen_times, 4), substring = false).assertExists()
        compose.onAllNodesWithText(context.getString(R.string.rom_screen_times, 3), substring = false).assertCountEquals(0)
    }

    @Test fun theFrameRateIsShownForOneGameOnly() {
        gamePage(emulator("dolphin", "/opt/appimages/dolphin.AppImage"), "/root/ROMs/gc/Melee.iso")
        pick("rom-showFps-$game", context.getString(R.string.rom_screen_on))
        compose.runOnIdle {
            assertEquals("true", RomPrefs.get(context, Setting.SHOW_FPS, game))
            assertNull(RomPrefs.get(context, Setting.SHOW_FPS, system))
        }
    }

    @Test fun duckStationsWidescreenIsAThirdAspectRatioNotARowOfItsOwn() {
        gamePage(emulator("duckstation", "/opt/appimages/duckstation.AppImage"), "/root/ROMs/psx/Doom.chd")
        pick("rom-ps1Aspect-rom:psx/Doom.chd", context.getString(R.string.rom_screen_wide_hack))
        compose.onAllNodesWithTag("setting-rom-widescreen-rom:psx/Doom.chd").assertCountEquals(0)
        compose.runOnIdle { assertEquals("widescreen", RomPrefs.get(context, Setting.PS1_ASPECT, "rom:psx/Doom.chd")) }
    }

    @Test fun aSwitchSystemPlaysHandheldFromItsEmulatorPage() {
        compose.setContent { DroidDeckTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                EmulatorSettingsGroup(Library.Emulator("eden", "Eden", "Switch", "", true, emptyList(), plays = listOf(Library.SystemPlay("switch", "Switch", emptyList(), "eden"))), actions)
            }
        } }
        pick("rom-consoleMode-system:switch", context.getString(R.string.rom_controls_handheld))
        compose.runOnIdle { assertEquals("handheld", RomPrefs.get(context, Setting.CONSOLE_MODE, "system:switch")) }
    }

    @Test fun aSystemWhoseCoreHasNoResolutionShowsNoRow() {
        gamePage(emulator("retroarch", "/usr/bin/retroarch"), "/root/ROMs/snes/Mario.sfc")
        compose.onAllNodesWithTag("setting-rom-resolution-rom:snes/Mario.sfc").assertCountEquals(0)
        assertNull(RomPrefs.get(context, Setting.RESOLUTION, "system:snes"))
    }
}
