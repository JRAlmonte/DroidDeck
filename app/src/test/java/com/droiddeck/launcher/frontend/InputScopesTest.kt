package com.droiddeck.launcher.frontend

import android.content.Context
import com.droiddeck.launcher.input.GameInput
import com.droiddeck.launcher.input.InputAction
import com.droiddeck.launcher.input.InputControl
import com.droiddeck.launcher.input.InputLibraries
import com.droiddeck.launcher.input.InputLibrary
import com.droiddeck.launcher.input.InputRole
import com.droiddeck.launcher.input.InputStockLayouts
import com.droiddeck.launcher.ui.inputFailure
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InputScopesTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val doom = "rom:psx/Doom.chd"
    private val psx = "system:ps1"

    @Before fun reset() {
        for (name in listOf("input-profiles", "input-surfaces", "controller", "session")) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun InputLibrary.profileFor(chain: List<String>) = activeId(false, governing(chain))
    private fun InputLibrary.ids() = bindings.map { it.id }.toSet() to layouts.map { it.id }.toSet()

    @Test fun aGameUsesItsOwnProfileThenItsSystemsThenTheGameModeOne() {
        val library = InputLibraries.read(context).duplicateProfile("game", "Shooter", "shooter").duplicateProfile("game", "PlayStation", "ps")
            .withScopeProfile(doom, "shooter").withScopeProfile(psx, "ps").validate()
        assertEquals("shooter", library.profileFor(listOf(doom, psx)))
        assertEquals("ps", library.profileFor(listOf("rom:psx/Wipeout.chd", psx)))
        assertEquals("game", library.profileFor(listOf("rom:snes/Zelda.sfc", "system:snes")))
        assertEquals("game", library.activeId(false))
        assertEquals(GameInput("Doom", "shooter"), library.games[doom])
        val raw = InputLibraries.encode(library)
        assertFalse(JSONObject(raw).has("scoped"))
        assertEquals(library, InputLibraries.decode(raw))
        assertEquals("game", library.withScopeProfile(doom, null).withScopeProfile(psx, null).profileFor(listOf(doom, psx)))
    }

    @Test fun anEditorOpenedAndClosedWithNothingChangedLeavesTheGameInheritingFromItsSystem() {
        val before = InputLibraries.update(context) { it.duplicateProfile("game", "PlayStation", "ps").withScopeProfile(psx, "ps") }
        val (opened, adopted) = adoptForEdit(context, listOf(doom, psx))
        assertEquals(doom, opened.governing(listOf(doom, psx)))
        assertSame(opened, adopted)
        assertEquals(before, closeScopeEdit(context, doom, InputRole.PRIMARY, wasInherited = true, adopted = adopted))
        assertEquals(before, InputLibraries.read(context))
        assertNull(adoptForEdit(context, listOf("rom:snes/Zelda.sfc", "system:snes")).second)
    }

    @Test fun anEditorOpenedInGameForARomStillOnItsSystemsControlsStartsFromThem() {
        val before = InputLibraries.update(context) { it.withScopePart(psx, emptyList(), InputRole.SECONDARY, InputStockLayouts.TRACKPAD) }
        val system = before.activePart(false, InputRole.SECONDARY, inputScopeKey(psx))
        assertNotEquals(system, before.activePart(false, InputRole.SECONDARY, inputScopeKey(doom)))
        val (opened, _) = adoptForEdit(context, listOf(doom, psx))
        val part = opened.activePart(false, InputRole.SECONDARY, inputScopeKey(doom))
        assertEquals(before.preset(system.bindings).elements, opened.preset(part.bindings).elements)
        assertEquals(before.activeLayout(false, InputRole.SECONDARY, psx)?.let { it.origin ?: it.id },
            opened.activeLayout(false, InputRole.SECONDARY, doom)?.let { it.origin ?: it.id })
    }

    @Test fun anEditorWhoseProcessWasKilledIsClosedWhenAGamePageNextOpens() {
        val before = InputLibraries.update(context) { it.duplicateProfile("game", "PlayStation", "ps").withScopeProfile(psx, "ps") }
        val (_, adopted) = adoptForEdit(context, listOf(doom, psx))
        ScopeEditJournal.opened(context, doom, InputRole.PRIMARY, wasInherited = false, adopted = adopted)
        assertFalse(ScopeEditJournal.finishInterrupted(context))
        assertEquals(doom, InputLibraries.read(context).governing(listOf(doom, psx)))
        assertTrue(ScopeEditJournal.finishInterrupted(context, current = "a later process"))
        assertEquals(before, InputLibraries.read(context))
        assertFalse(ScopeEditJournal.finishInterrupted(context, current = "a later process"))
    }

    @Test fun aPartChosenForOneGameIsItsOwnCopyAndStartsFromWhatTheGameInherited() {
        val library = InputLibraries.read(context).duplicateProfile("game", "PlayStation", "ps").withScopeProfile(psx, "ps")
        val mixed = library.withScopePart(doom, listOf(psx), InputRole.SECONDARY, InputStockLayouts.TRACKPAD).validate()
        assertEquals(doom, mixed.governing(listOf(doom, psx)))
        assertEquals("ps", mixed.profileFor(listOf(doom, psx)))
        val part = mixed.activePart(false, InputRole.SECONDARY, doom)
        assertTrue(mixed.isGameOwnedBindings(part.bindings))
        assertFalse(mixed.isGameOwnedBindings(InputStockLayouts.TRACKPAD))
        assertEquals(mixed.preset(InputStockLayouts.TRACKPAD).elements, mixed.preset(part.bindings).elements)
        assertEquals(mixed.preset(InputStockLayouts.TRACKPAD).name, mixed.preset(part.bindings).name)
        assertEquals(InputLibraries.TRACKPAD, mixed.activeLayout(false, InputRole.SECONDARY, doom)!!.let { it.origin ?: it.id })
        assertEquals(library.activeLayout(false, InputRole.SECONDARY, psx), mixed.activeLayout(false, InputRole.SECONDARY, psx))
        assertSame(mixed, mixed.withScopePart(doom, listOf(psx), InputRole.SECONDARY, part.bindings))

        val back = mixed.withScopePart(doom, listOf(psx), InputRole.SECONDARY, library.profile("ps").binding(InputRole.SECONDARY)).validate()
        assertEquals(GameInput("Doom", "ps"), back.games[doom])
        assertEquals(library.ids(), back.ids())
    }

    @Test fun aCombinationSavedForOneGameBecomesThatGamesProfileOnly() {
        val library = InputLibraries.read(context)
        val saved = library.withScopePart(doom, listOf(psx), InputRole.SECONDARY, InputStockLayouts.TRACKPAD)
            .saveScopeCombination(doom, listOf(psx), "Doom mix", "doom").validate()
        assertEquals(mapOf(doom to GameInput("Doom", "doom")), saved.games)
        assertEquals(library.selections, saved.selections)
        assertEquals("game", saved.activeId(false))
        assertEquals("Doom mix", saved.profile("doom").name)
        assertEquals(InputLibraries.TRACKPAD, saved.layout("doom", InputRole.SECONDARY)!!.let { it.origin ?: it.id })
        assertEquals(listOf("doom"), saved.usersOfBindings(saved.profile("doom").binding(InputRole.SECONDARY)).map { it.id })
    }

    @Test fun aControllerMappingPickedForAScopeIsKeptAsItsButtonChanges() {
        val library = InputLibraries.read(context)
        val base = library.preset(library.profile("game").binding(InputRole.PHYSICAL))
        val swapped = base.copy(id = "swapped", name = "Swapped", controls = base.controls + (InputControl.A to InputAction.Keys(listOf(18))))
        val withMapping = library.withPreset(swapped)

        val picked = withMapping.withScopePart(psx, emptyList(), InputRole.PHYSICAL, "swapped").validate()
        assertEquals(mapOf(InputControl.A to InputAction.Keys(listOf(18))), picked.games.getValue(psx).controls)
        assertEquals(emptySet<InputRole>(), picked.games.getValue(psx).parts.keys)
        assertEquals(swapped.controls, picked.activeBindings(false, InputRole.PHYSICAL, psx).controls)
        assertEquals(withMapping.bindings, picked.bindings)
        assertEquals(withMapping.games, picked.withScopePart(psx, emptyList(), InputRole.PHYSICAL, base.id).validate().games)

        val saved = picked.saveScopeCombination(doom, listOf(psx), "Doom mix", "doom").validate()
        assertEquals(GameInput("Doom", "doom"), saved.games[doom])
        assertEquals(swapped.controls, saved.preset(saved.profile("doom").binding(InputRole.PHYSICAL)).controls)
        assertEquals(listOf("doom"), saved.usersOfBindings(saved.profile("doom").binding(InputRole.PHYSICAL)).map { it.id })
    }

    @Test fun aGameEditedFromItsPageStartsFromItsSystemsControlsAndAnUntouchedCopyIsDropped() {
        val library = InputLibraries.read(context).duplicateProfile("game", "Handheld", "handheld").withScopeProfile(psx, "handheld")
            .withGameControl(false, psx, "PlayStation", InputControl.A, InputAction.Keys(listOf(18))).validate()
        assertSame(library, library.adoptScope(doom, emptyList()))
        assertSame(library, library.adoptScope(psx, emptyList()))

        val adopted = library.adoptScope(doom, listOf(psx)).validate()
        val own = adopted.games.getValue(doom)
        val system = adopted.games.getValue(psx)
        assertEquals("handheld", own.profile)
        assertEquals(emptySet<InputRole>(), own.parts.keys)
        assertEquals(system.controls, own.controls)
        assertEquals(adopted.compileActive(false, game = psx).bindings, adopted.compileActive(false, game = doom).bindings)
        assertEquals(library.games.getValue(psx), system)

        val dropped = adopted.dropUnchangedAdoption(doom, adopted).validate()
        assertEquals(library.games, dropped.games)
        assertEquals(library.ids(), dropped.ids())

        val changed = adopted.withGameControl(false, doom, "Doom", InputControl.B, InputAction.Keys(listOf(19)))
        assertSame(changed, changed.dropUnchangedAdoption(doom, adopted))
        val pinned = adopted.withGameProfile(doom, "Doom", "game")
        assertSame(pinned, pinned.dropUnchangedAdoption(doom, adopted))
    }

    @Test fun removingAProfileLetsItsGamesInheritAgain() {
        val quake = "rom:psx/Quake.chd"
        val library = InputLibraries.read(context).duplicateProfile("game", "Shooter", "shooter")
            .withScopeProfile(doom, "shooter").withScopeProfile(quake, "shooter").withScopePart(quake, emptyList(), InputRole.SECONDARY, InputStockLayouts.TRACKPAD)
        val removed = library.removeProfile("shooter").validate()
        assertEquals(setOf(quake), removed.games.keys)
        assertNull(removed.games.getValue(quake).profile)
        assertEquals(removed.activeId(false), removed.profileFor(listOf(quake, psx)))
    }

    @Test fun aPathTooLongForAKeyIsKeptUnderItsHash() {
        val scope = "rom:psx/" + "a".repeat(300) + ".chd"
        assertTrue(RomScope.valid(scope))
        val library = InputLibraries.read(context).withScopeProfile(scope, "desktop").validate()
        val key = library.games.keys.single()
        assertTrue(key, key.startsWith("rom-sha256:") && key.length <= 128)
        assertEquals(key, library.governing(listOf(scope, psx)))
        assertEquals(80, library.games.getValue(key).name.length)
        assertTrue(library.withScopeProfile(scope, null).games.isEmpty())
    }

    @Test fun oneGameTooManyIsRefusedWithAMessageThatSaysSo() {
        var library = InputLibraries.read(context)
        for (n in 1..MAX_INPUT_SCOPES) library = library.withScopeProfile("rom:psx/$n.chd", "game")
        library.validate()
        val error = assertThrows(InputScopeLimit::class.java) { library.withScopeProfile("rom:psx/more.chd", "game") }
        assertThrows(InputScopeLimit::class.java) { library.withScopePart("rom:psx/more.chd", emptyList(), InputRole.SECONDARY, InputStockLayouts.TRACKPAD) }
        assertTrue(error.inputFailure(context).contains(MAX_INPUT_SCOPES.toString()))
        assertEquals(context.getString(com.droiddeck.launcher.R.string.input_save_failed), IllegalArgumentException().inputFailure(context))
        assertEquals("desktop", library.withScopeProfile("rom:psx/1.chd", "desktop").validate().games.getValue("rom:psx/1.chd").profile)
    }

    @Test fun aFullLibraryMakesRoomByDroppingGamesThatAreGoneFromFoldersStillThere() {
        val roms = java.io.File(context.cacheDir, "roms").apply { deleteRecursively(); java.io.File(this, "psx").mkdirs() }
        com.droiddeck.launcher.session.SessionPrefs.setRomsDir(context, roms.path)
        for (name in listOf("kept", "new")) java.io.File(roms, "psx/$name.chd").writeText("")
        val filler = (1..MAX_INPUT_SCOPES - 5).map { "rom:card/$it.chd" }
        val held = listOf("rom:psx/kept.chd", "rom:/root/Games/elsewhere.iso", "rom:" + "x".repeat(200), psx)
        InputLibraries.update(context) { start -> (filler + held + "rom:psx/gone.chd").fold(start) { library, scope -> library.withScopeProfile(scope, "game") } }
        assertThrows(InputScopeLimit::class.java) { InputLibraries.update(context) { it.withScopeProfile("rom:psx/new.chd", "game") } }
        val after = updateInputScopes(context) { it.withScopeProfile("rom:psx/new.chd", "game") }
        assertEquals(MAX_INPUT_SCOPES, after.games.size)
        assertFalse("rom:psx/gone.chd" in after.games)
        assertTrue(after.games.keys.containsAll((filler + held + "rom:psx/new.chd").map(::inputScopeKey)))
        assertThrows(InputScopeLimit::class.java) { updateInputScopes(context) { it.withScopeProfile("rom:psx/another.chd", "game") } }
    }

    @Test fun aRunningRomReadsTheKeyOfWhicheverOfItsGameAndSystemHasControls() {
        val chain = listOf(doom, psx)
        assertNull(InputScopes.sessionKey(context, chain))
        InputLibraries.update(context) { it.withScopeProfile(psx, "desktop") }
        assertEquals(psx, InputScopes.sessionKey(context, chain))
        assertEquals(psx, InputScopes.sessionKey(context, chain))
        InputLibraries.update(context) { it.withScopeProfile(doom, "game") }
        assertEquals(doom, InputScopes.sessionKey(context, chain))
        InputLibraries.update(context) { it.withScopeProfile(doom, null).withScopeProfile(psx, null) }
        assertNull(InputScopes.sessionKey(context, chain))
        assertNull(InputScopes.sessionKey(context, emptyList()))
    }

    @Test fun aRomWithoutControlsOfItsOwnKeepsControlsSavedForItsEmulator() {
        val chain = listOf(doom, psx)
        val emulator = "program:/usr/bin/duckstation"
        assertNull(InputScopes.sessionKey(context, chain, saved = emulator))
        InputLibraries.update(context) { it.withGameDeadZone(emulator, "DuckStation", 20) }
        assertEquals(emulator, InputScopes.sessionKey(context, chain, saved = emulator))
        InputLibraries.update(context) { it.withScopeProfile(psx, "desktop") }
        assertEquals(psx, InputScopes.sessionKey(context, chain, saved = emulator))
        assertNull(InputScopes.sessionKey(context, emptyList(), saved = emulator))
    }
}
