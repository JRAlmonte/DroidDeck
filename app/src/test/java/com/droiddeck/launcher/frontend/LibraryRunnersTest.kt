package com.droiddeck.launcher.frontend

import com.droiddeck.launcher.runtime.UserApps
import com.droiddeck.launcher.session.SessionPrefs
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LibraryRunnersTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var roms: File

    @Before fun romsFolder() {
        roms = File(app.cacheDir, "roms-" + System.nanoTime()).apply { mkdirs() }
        SessionPrefs.setRomsDir(app, roms.path)
    }

    private fun put(path: String) = File(roms, path).apply { parentFile!!.mkdirs(); writeText("x") }

    private fun scan(apps: List<UserApps.App> = emptyList()) = Library.emulators(app, apps) { true }

    private fun paths(emulators: List<Library.Emulator>, id: String) = emulators.first { it.id == id }.games.map { it.guestPath }

    private val snesApp = UserApps.App("flatpak:org.example.Snes", UserApps.Kind.FLATPAK, "Snes", null, null,
        "/usr/local/bin/droiddeck-flatpak-run", listOf("org.example.Snes"), plays = "snes")

    @Test fun everythingInstalledThatPlaysAFolderCanBePickedAndTheInstalledEmulatorComesFirst() {
        put("psx/Game.chd")
        val play = scan().first { it.id == "duckstation" }.plays.single()
        assertEquals("ps1", play.key)
        assertEquals(listOf("duckstation", "retroarch:mednafen_psx"), play.runners.map { it.key })
        assertEquals("duckstation", play.chosen)
    }

    @Test fun aSystemPickMovesItsGames() {
        put("psx/Game.chd")
        Library.chooseForSystem(app, "ps1", "retroarch:mednafen_psx")
        val after = scan()
        assertEquals(emptyList<String>(), paths(after, "duckstation"))
        assertEquals(listOf("/root/ROMs/psx/Game.chd"), paths(after, "retroarch"))
        assertEquals("mednafen_psx", after.first { it.id == "retroarch" }.games.single().core)
        assertEquals(listOf("ps1"), after.first { it.id == "retroarch" }.plays.map { it.key })
    }

    @Test fun aGamePickMovesOnlyThatGameAndOnlyWhenItTakesTheFile() {
        put("gbc/A.gbc")
        put("gbc/B.zip")
        val gbcApp = UserApps.App("flatpak:org.example.Gbc", UserApps.Kind.FLATPAK, "Gbc", null, null,
            "/usr/local/bin/droiddeck-flatpak-run", listOf("org.example.Gbc"), plays = "gbc")
        val mine = listOf(gbcApp)
        val before = scan(mine)
        assertEquals(listOf("/root/ROMs/gbc/A.gbc", "/root/ROMs/gbc/B.zip"), paths(before, "retroarch"))
        val a = before.first { it.id == "retroarch" }.games.first()
        Library.chooseForGame(app, a, "retroarch:sameboy")
        val b = before.first { it.id == "retroarch" }.games.last()
        Library.chooseForGame(app, b, "retroarch:sameboy")
        val after = scan(mine)
        assertEquals(listOf("sameboy", "gambatte"), after.first { it.id == "retroarch" }.games.map { it.core })
        Library.chooseForGame(app, a, Library.appEmulatorId(gbcApp.key))
        assertEquals(listOf("/root/ROMs/gbc/A.gbc"), paths(scan(mine), Library.appEmulatorId(gbcApp.key)))
        Library.chooseForGame(app, a, null)
        assertEquals(emptyList<String>(), paths(scan(mine), Library.appEmulatorId(gbcApp.key)))
    }

    @Test fun aPickOfSomethingNoLongerInstalledFallsBackToTheDefault() {
        put("snes/A.sfc")
        Library.chooseForSystem(app, "snes", Library.appEmulatorId(snesApp.key))
        assertEquals(listOf("/root/ROMs/snes/A.sfc"), paths(scan(listOf(snesApp)), Library.appEmulatorId(snesApp.key)))
        assertEquals(listOf("/root/ROMs/snes/A.sfc"), paths(scan(), "retroarch"))
    }

    @Test fun withNothingInstalledTheGamesStayWithDroidDecksOwnEmulator() {
        put("psx/Game.chd")
        val none = Library.emulators(app) { false }
        assertEquals(listOf("/root/ROMs/psx/Game.chd"), paths(none, "duckstation"))
        assertEquals(emptyList<Library.Runner>(), none.first { it.id == "duckstation" }.plays.single().runners)
    }
}
