package com.droiddeck.launcher.frontend

import android.content.Context
import com.droiddeck.launcher.input.GameInput
import com.droiddeck.launcher.input.InputLibraries
import com.droiddeck.launcher.input.InputRole
import com.droiddeck.launcher.input.InputStockLayouts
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
class LegacyInputScopesTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("input-profiles", Context.MODE_PRIVATE)
    private val long = "rom:psx/" + "a".repeat(300) + ".chd"

    @Before fun reset() {
        for (name in listOf("input-profiles", "input-surfaces", "controller", "session")) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun choice(profile: String, vararg parts: Pair<InputRole, String>) = JSONObject().put("profile", profile)
        .put("parts", JSONObject().also { saved -> parts.forEach { (role, id) -> saved.put(role.name, id) } }).put("profileSelected", profile != "auto")

    // A library as the app stored it while scopes had a table of their own, beside a game's controls in upstream's.
    private fun stored(): String {
        val library = InputLibraries.read(context).duplicateProfile("game", "PlayStation", "ps")
            .withGameProfile("game:620", "Portal 2", "desktop")
        val physical = library.profile("game").binding(InputRole.PHYSICAL)
        return JSONObject(InputLibraries.encode(library)).put("scoped", JSONObject()
            .put("system:ps1", choice("ps"))
            .put("rom:psx/Doom.chd", choice("desktop"))
            .put("rom:psx/Quake.chd", choice("auto", InputRole.SECONDARY to InputStockLayouts.TRACKPAD))
            .put("rom:snes/Zelda.sfc", choice("ps", InputRole.PHYSICAL to physical, InputRole.SECONDARY to InputStockLayouts.TRACKPAD))
            .put("rom:psx/Idle.chd", choice("auto"))
            .put(long, choice("ps"))).toString()
    }

    @Test fun aStoredLibraryWithScopedChoicesKeepsEveryOneAsAGame() {
        val raw = stored()
        val library = InputLibraries.decode(raw)!!
        assertEquals(library, InputLibraries.decode(raw))

        assertEquals(GameInput("Portal 2", "desktop"), library.games["game:620"])
        assertEquals("ps", library.games.getValue("system:ps1").profile)
        assertEquals(Library.systemName("ps1"), library.games.getValue("system:ps1").name)
        assertEquals(GameInput("Doom", "desktop"), library.games["rom:psx/Doom.chd"])
        assertNull(library.games["rom:psx/Idle.chd"])
        assertEquals("ps", library.games.getValue(inputScopeKey(long)).profile)
        assertEquals(6, library.games.size)

        val quake = library.games.getValue("rom:psx/Quake.chd")
        assertEquals("ps", quake.profile)
        assertEquals(setOf(InputRole.SECONDARY), quake.parts.keys)
        val zelda = library.games.getValue("rom:snes/Zelda.sfc")
        assertEquals("ps", zelda.profile)
        assertEquals(setOf(InputRole.PHYSICAL, InputRole.SECONDARY), zelda.parts.keys)
        assertNotEquals(quake.parts.getValue(InputRole.SECONDARY), zelda.parts.getValue(InputRole.SECONDARY))
        for (game in listOf("rom:psx/Quake.chd", "rom:snes/Zelda.sfc")) {
            val part = library.activePart(false, InputRole.SECONDARY, game)
            assertTrue(library.isGameOwnedBindings(part.bindings))
            assertEquals(library.preset(InputStockLayouts.TRACKPAD).elements, library.preset(part.bindings).elements)
            assertEquals(InputLibraries.TRACKPAD, library.activeLayout(false, InputRole.SECONDARY, game)!!.let { it.origin ?: it.id })
        }
        val physical = library.preset(library.activePart(false, InputRole.PHYSICAL, "rom:snes/Zelda.sfc").bindings)
        assertEquals(library.preset(library.profile("game").binding(InputRole.PHYSICAL)).copy(id = physical.id), physical)
        assertEquals("ps", library.activeId(false, library.governing(listOf("rom:psx/Wipeout.chd", "system:ps1"))))

        val saved = InputLibraries.encode(library)
        assertFalse(JSONObject(saved).has("scoped"))
        assertEquals(library, InputLibraries.decode(saved))
    }

    @Test fun thePhonesStoredLibraryIsKeptAsItWasAndSavedWithoutScopedChoices() {
        val raw = stored()
        prefs.edit().putString("library", raw).commit()
        val expected = InputLibraries.decode(raw)!!

        assertEquals(expected, InputLibraries.read(context))
        assertEquals(expected, InputLibraries.read(context))
        assertEquals(JSONObject(raw).toString(), prefs.getString(LegacyInputScopes.BACKUP, null))

        val updated = InputLibraries.update(context) { it.withScopeProfile("rom:psx/Doom.chd", null) }
        assertEquals(expected.games - "rom:psx/Doom.chd", updated.games)
        assertFalse(JSONObject(prefs.getString("library", null)!!).has("scoped"))
        assertEquals(updated, InputLibraries.read(context))
        assertEquals(JSONObject(raw).toString(), prefs.getString(LegacyInputScopes.BACKUP, null))
    }

    @Test fun aScopedChoiceThatNoLongerFitsIsLeftOutWithoutLosingTheLibrary() {
        val broken = JSONObject(stored()).apply {
            getJSONObject("scoped").put("system:nes", choice("gone")).put("psx/Doom.chd", choice("ps"))
                .put("rom:nes/Contra.nes", choice("ps", InputRole.PRIMARY to InputStockLayouts.TRACKPAD, InputRole.SECONDARY to "gone"))
        }.toString()
        val library = InputLibraries.decode(broken)!!
        assertNull(library.games["system:nes"])
        assertNull(library.games["psx/Doom.chd"])
        assertEquals(GameInput("Contra", "ps"), library.games["rom:nes/Contra.nes"])
        assertEquals(InputLibraries.decode(stored())!!.games, library.games - "rom:nes/Contra.nes")
    }
}
