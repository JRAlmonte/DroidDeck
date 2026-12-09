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

    @Test fun everyInstalledEmulatorListsTheGamesItCanPlay() {
        put("psx/Game.chd")
        put("psx/Other.pbp")
        val found = scan()
        assertEquals(listOf("/root/ROMs/psx/Game.chd", "/root/ROMs/psx/Other.pbp"), paths(found, "duckstation"))
        assertEquals(listOf("/root/ROMs/psx/Game.chd", "/root/ROMs/psx/Other.pbp"), paths(found, "retroarch"))
        assertEquals(listOf("mednafen_psx", "mednafen_psx"), found.first { it.id == "retroarch" }.games.map { it.core })
        assertEquals(listOf("duckstation"), found.first { it.id == "duckstation" }.plays.single().runners.map { it.key })
        assertEquals(listOf("retroarch:mednafen_psx"), found.first { it.id == "retroarch" }.plays.single().runners.map { it.key })
    }

    @Test fun anAppListsTheGamesOfItsSystemBesideRetroArch() {
        put("snes/A.sfc")
        put("snes/B.zip")
        val found = scan(listOf(snesApp))
        assertEquals(listOf("/root/ROMs/snes/A.sfc", "/root/ROMs/snes/B.zip"), paths(found, "retroarch"))
        assertEquals(paths(found, "retroarch"), paths(found, Library.appEmulatorId(snesApp.key)))
        assertEquals(listOf(Library.appEmulatorId(snesApp.key)), found.first { it.appKey == snesApp.key }.games.map { it.emulatorId }.distinct())
    }

    @Test fun retroArchsCoreIsPickedPerSystemAndNothingElseIs() {
        put("gbc/A.gbc")
        val play = scan().first { it.id == "retroarch" }.plays.single()
        assertEquals(listOf("retroarch:gambatte", "retroarch:sameboy"), play.runners.map { it.key })
        assertEquals("retroarch:gambatte", play.chosen)
        Library.chooseForSystem(app, "gbc", "retroarch:sameboy")
        assertEquals(listOf("sameboy"), scan().first { it.id == "retroarch" }.games.map { it.core })
        Library.chooseForSystem(app, "gbc", "duckstation")
        assertEquals(listOf("gambatte"), scan().first { it.id == "retroarch" }.games.map { it.core })
    }

    @Test fun withNothingInstalledTheGamesStayWithDroidDecksOwnEmulator() {
        put("psx/Game.chd")
        val none = Library.emulators(app) { false }
        assertEquals(listOf("/root/ROMs/psx/Game.chd"), paths(none, "duckstation"))
        assertEquals(emptyList<String>(), paths(none, "retroarch"))
    }

    @Test fun dolphinKeepsSettingsForGameCubeAndForWii() {
        put("wii/Sports.wbfs")
        assertEquals(listOf("wii"), scan().first { it.id == "dolphin" }.plays.single().scopes)
        put("gc/Melee.iso")
        assertEquals(listOf("gc", "wii"), scan().first { it.id == "dolphin" }.plays.single().scopes)
    }

    @Test fun aFlatpakStartedThroughEnvIsNamedByItsAppNotItsOption() {
        val state = com.droiddeck.launcher.session.SessionState
        val before = state.programArgs
        try {
            state.programArgs = listOf("--command=env", "io.github.ryubing.Ryujinx", "DDNATV_BECOME=app", "ryujinx.sh")
            assertEquals("Ryujinx", Library.nameForProgram(com.droiddeck.launcher.runtime.FlatpakManager.LAUNCHER))
        } finally {
            state.programArgs = before
        }
    }

    @Test fun onlyAStandaloneDsEmulatorGetsAnOutputShapedForTwoScreens() {
        val ds = listOf("rom:ds/Game.nds", RomPrefs.DS_SYSTEM)
        RomPrefs.set(app, RomPrefs.Setting.DS_LAYOUT, RomPrefs.DS_SYSTEM, "1")
        assertEquals(com.droiddeck.launcher.session.SessionDisplay.DsPair.STACKED, RomPrefs.dsPair(app, ds, "/opt/appimages/melonds.AppImage"))
        assertEquals(null, RomPrefs.dsPair(app, ds, "/usr/bin/retroarch"))
    }
}
