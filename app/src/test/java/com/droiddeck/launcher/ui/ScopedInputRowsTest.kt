package com.droiddeck.launcher.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import com.droiddeck.launcher.R
import com.droiddeck.launcher.frontend.Library
import com.droiddeck.launcher.frontend.governing
import com.droiddeck.launcher.frontend.withScopeProfile
import com.droiddeck.launcher.gpu.FrameGen
import com.droiddeck.launcher.gpu.Lossless
import com.droiddeck.launcher.input.DeckPanel
import com.droiddeck.launcher.input.InputLibraries
import com.droiddeck.launcher.input.InputStockLayouts
import com.droiddeck.launcher.input.InputProfile
import com.droiddeck.launcher.input.InputRole
import com.droiddeck.launcher.input.SecondScreenMode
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w1000dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScopedInputRowsTest {
    @get:Rule val compose = createRobolectricComposeRule()
    private val context get() = RuntimeEnvironment.getApplication()
    private val game = "rom:snes/Chrono Trigger.sfc"
    private val system = "system:snes"
    private val desktop get() = InputLibraries.read(context).let { profileLabel(context, it.profile(InputProfile.DESKTOP)) }

    @Before fun reset() {
        context.getSharedPreferences("input-profiles", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("input-surfaces", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("controller", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun aRomsControlsSectionPicksAProfileForItsSystemAndOpensTheEditors() {
        val before = InputLibraries.read(context)
        val picked = desktop
        val changes = mutableListOf<InputRole?>()
        var buttons = 0
        var layouts = 0
        var settings = 0
        compose.setContent { DroidDeckTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RomControlsGroup(rememberMenuHost(), actions({ changes += it }, { buttons++ }, { layouts++ }, { settings++ }), listOf(game, system)) { Modifier }
            }
        } }
        compose.onNodeWithTag("setting-input-scope").performClick()
        compose.onNodeWithText(context.getString(R.string.input_scope_system, Library.systemName("snes")), substring = false).performClick()
        compose.onNodeWithTag("setting-input-profile").performClick()
        compose.onNodeWithText(picked, substring = false).performClick()
        compose.runOnIdle {
            val changed = InputLibraries.read(context)
            assertEquals(InputProfile.DESKTOP, changed.games[system]?.profile)
            assertEquals(before.games.keys + system, changed.games.keys)
            assertEquals(before.selections, changed.selections)
            assertEquals(InputProfile.DESKTOP, changed.activeId(false, changed.governing(listOf(game, system))))
            assertEquals(listOf<InputRole?>(null), changes)
        }
        compose.onNodeWithTag("setting-input-scope").performClick()
        compose.onNodeWithText(context.getString(R.string.input_scope_game), substring = false).performClick()
        compose.onNodeWithText(context.getString(R.string.input_quick_inherit, picked), substring = false).assertExists()
        compose.onNodeWithTag("input-edit-buttons").performScrollTo().performClick()
        compose.onNodeWithTag("input-edit-layout").performScrollTo().performClick()
        compose.onNodeWithTag("input-profile-edit").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(1, 1, 1), listOf(buttons, layouts, settings)) }
    }

    @Test fun aGamePagesMixedPartIsTheGamesOwnAndInheritClearsIt() {
        InputLibraries.update(context) { it.withScopeProfile(system, InputProfile.DESKTOP) }
        val trackpad = InputLibraries.read(context).preset(InputStockLayouts.TRACKPAD)
        val gamepad = InputLibraries.read(context).preset(DeckPanel.GAMEPAD.bindings)
        compose.setContent { DroidDeckTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) { ScopedInputQuickSettings(rememberMenuHost(), listOf(game, system), fixedScope = true) }
        } }
        compose.onNodeWithTag("input-profile-expand").performClick()
        compose.onNodeWithTag("setting-input-part-SECONDARY").performScrollTo().performClick()
        compose.onNodeWithText(gamepad.name, substring = false).performClick()
        compose.runOnIdle {
            val changed = InputLibraries.read(context)
            val own = changed.games.getValue(game)
            assertEquals(InputProfile.DESKTOP, own.profile)
            assertEquals(gamepad.elements, changed.preset(own.parts.getValue(InputRole.SECONDARY).bindings).elements)
            assertEquals(trackpad, changed.preset(InputStockLayouts.TRACKPAD))
            assertEquals(setOf(InputRole.SECONDARY), own.parts.keys)
        }
        compose.onNodeWithTag("input-save-combination").assertExists()
        compose.onNodeWithTag("setting-input-profile").performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.input_quick_inherit, desktop), substring = false).performClick()
        compose.runOnIdle { assertEquals(setOf(system), InputLibraries.read(context).games.keys) }
    }

    @Test fun aSystemsProfileIsListedOnTheControllerSettingsHomePageUntilItInheritsAgain() {
        InputLibraries.update(context) { it.withScopeProfile(system, InputProfile.DESKTOP).withScopeProfile(game, InputProfile.DESKTOP) }
        val inherited = InputLibraries.read(context).let { profileLabel(context, it.profile(it.activeId(false))) }
        compose.setContent { DroidDeckTheme { InputSettingsPage({}) } }
        compose.onNodeWithTag("input-game-$game").assertExists()
        compose.onNodeWithTag("input-game-$system").assertDoesNotExist()
        compose.onNodeWithTag("setting-auto-$system").performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.input_quick_inherit, inherited), substring = false).performClick()
        compose.runOnIdle { assertEquals(setOf(game), InputLibraries.read(context).games.keys) }
        compose.onNodeWithTag("setting-auto-$system").assertDoesNotExist()
    }

    @Test fun aGamePageLeftWithItsEditorOpenAndNothingChangedInheritsAgain() {
        InputLibraries.update(context) { it.withScopeProfile(system, InputProfile.DESKTOP) }
        val shown = androidx.compose.runtime.mutableStateOf(true)
        compose.setContent { DroidDeckTheme { if (shown.value) RomEditorRow(listOf(game, system), InputRole.PHYSICAL) } }
        compose.onNodeWithTag("rom-mapping-$game").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("input-buttons-done").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(setOf(game, system), InputLibraries.read(context).games.keys)
        shown.value = false
        compose.waitForIdle()
        compose.waitUntil(10_000) { game !in InputLibraries.read(context).games }
        assertEquals(setOf(system), InputLibraries.read(context).games.keys)
    }

    private fun actions(onInputSelection: (InputRole?) -> Unit, onEditButtons: () -> Unit, onEditLayout: () -> Unit, onInputSettings: () -> Unit) =
        DrawerActions(steam = false, desktop = false, onInputSelection = onInputSelection, onEditButtons = onEditButtons,
            onEditLayout = onEditLayout, onInputSettings = onInputSettings,
            isHomeApp = false, androidApps = emptyList(), hudOn = false,
            frameGen = FrameGen.Mode.OFF, lossless = Lossless.State.NONE, oscMode = "never",
            suspendPolicy = "auto", backActionsInverted = false,
            touchMode = "auto", touchAuto = "trackpad", fexPreset = "default",
            secondScreenMode = SecondScreenMode.NONE, secondScreenDisplays = emptyList(), selectedSecondScreenDisplay = 1,
            onHud = {}, onFrameGenPick = {}, onKeyboard = {}, onHardwareKeyboard = {},
            onSteamMenu = null, onQam = null, onOsc = {}, onSuspendPolicy = {}, onBackActionsInverted = {},
            onTouch = {}, onFexPreset = {}, onSecondScreenMode = {}, onSecondScreenDisplay = {},
            onLaunchAndroidApp = { _, _ -> }, onBackground = {}, onShareLogs = {}, onStop = {}, onClose = {})
}
