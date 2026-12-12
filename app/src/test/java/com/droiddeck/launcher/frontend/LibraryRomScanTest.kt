package com.droiddeck.launcher.frontend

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
class LibraryRomScanTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var roms: File

    @Before fun romsFolder() {
        roms = File(app.cacheDir, "roms-" + System.nanoTime()).apply { mkdirs() }
        SessionPrefs.setRomsDir(app, roms.path)
    }

    private fun put(path: String) = File(roms, path).apply { parentFile!!.mkdirs(); writeText("x") }

    private fun games(emulator: String, apps: List<com.droiddeck.launcher.runtime.UserApps.App> = emptyList(), installed: Boolean = true) =
        Library.emulators(app, apps) { installed }.first { it.id == emulator }.games

    private fun flatpak(id: String, name: String, plays: String? = null) = com.droiddeck.launcher.runtime.UserApps.App(
        "flatpak:$id", com.droiddeck.launcher.runtime.UserApps.Kind.FLATPAK, name, null, null, "/usr/local/bin/droiddeck-flatpak-run", listOf(id), plays = plays)

    @Test fun aWiiUGameInFoldersIsNamedByItsFolder() {
        put("wiiu/8Bit Hero [BH8E01]/code/Unity-master.rpx")
        put("wiiu/8Bit Hero [BH8E01]/meta/meta.xml")
        put("wiiu/Loose Game.wua")
        assertEquals(listOf("8Bit Hero", "Loose Game"), games("cemu").map { it.name }.sorted())
    }

    @Test fun aSystemFolderListsItsGamesAndSkipsBiosFolders() {
        put("psx/Game A (USA).chd")
        put("psx/Europe/Game B.cue")
        put("psx/Europe/Game B.bin")
        put("psx/bios/scph1001.bin")
        assertEquals(listOf("/root/ROMs/psx/Game A (USA).chd", "/root/ROMs/psx/Europe/Game B.cue"), games("duckstation").map { it.guestPath })
        assertEquals(listOf("Game A", "Game B"), games("duckstation").map { it.name })
    }

    @Test fun looseFilesGoToEveryEmulatorThatTakesTheirType() {
        put("Game.iso")
        put("misc/Other.chd")
        assertEquals(listOf("/root/ROMs/Game.iso"), games("rpcs3").map { it.guestPath })
        assertEquals(listOf("/root/ROMs/Game.iso", "/root/ROMs/misc/Other.chd"), games("armsx2").map { it.guestPath })
    }

    @Test fun dolphinListsRommsGameCubeFolderAsGameCube() {
        put("ngc/Super Smash Bros. Melee (USA).rvz")
        assertEquals(listOf("/root/ROMs/ngc/Super Smash Bros. Melee (USA).rvz"), games("dolphin").map { it.guestPath })
        assertEquals("system:gc", RomScope.forGame("/root/ROMs/ngc/Super Smash Bros. Melee (USA).rvz").system)
    }

    @Test fun aPs3GameFolderIsOneGame() {
        File(roms, "ps3/Demon's Souls/PS3_GAME").mkdirs()
        assertEquals(listOf("/root/ROMs/ps3/Demon's Souls"), games("rpcs3").map { it.guestPath })
    }

    @Test fun retroArchListsGamesFromItsSystemFoldersWithTheirCores() {
        put("snes/Game A (USA).sfc")
        put("GBA/Game B.zip")
        put("genesis/Europe/Game C.md")
        put("snes/notes.txt")
        val games = games("retroarch")
        assertEquals(listOf("/root/ROMs/GBA/Game B.zip", "/root/ROMs/genesis/Europe/Game C.md", "/root/ROMs/snes/Game A (USA).sfc"), games.map { it.guestPath })
        assertEquals(listOf("mgba", "genesis_plus_gx", "snes9x"), games.map { it.core })
    }

    @Test fun retroArchListsArcadeAndAtariGamesWithTheirCoresButNotArcadeBiosSets() {
        put("arcade/mslug.zip")
        put("arcade/neogeo.zip")
        put("arcade/PGM.zip")
        put("neogeomvs/kof98.zip")
        put("neogeomvs/neogeo.zip")
        put("atari2600/Pitfall! (USA).a26")
        put("atari5200/Pac-Man (USA).a52")
        put("atari7800/Galaga (USA).a78")
        put("jaguar/Tempest 2000 (1994).jag")
        put("saturn/Nights into Dreams (USA).cue")
        put("saturn/Nights into Dreams (USA).bin")
        val games = games("retroarch")
        assertEquals(listOf("/root/ROMs/arcade/mslug.zip", "/root/ROMs/atari2600/Pitfall! (USA).a26", "/root/ROMs/atari5200/Pac-Man (USA).a52",
            "/root/ROMs/atari7800/Galaga (USA).a78", "/root/ROMs/jaguar/Tempest 2000 (1994).jag", "/root/ROMs/neogeomvs/kof98.zip",
            "/root/ROMs/saturn/Nights into Dreams (USA).cue"), games.map { it.guestPath })
        assertEquals(listOf("fbneo", "stella", "atari800", "prosystem", "virtualjaguar", "fbneo", "mednafen_saturn"), games.map { it.core })
        assertEquals("system:neogeomvs", RomScope.forGame("/root/ROMs/neogeomvs/kof98.zip").system)
    }

    @Test fun anArcadeGameIsNamedByTheTitleTheCoverPassKept() {
        put("arcade/mslug.zip")
        put("arcade/sf2.zip")
        put("arcade/unknownset.zip")
        File(app.filesDir, "covers").mkdirs()
        File(app.filesDir, "covers/index-fbneo-titles.txt")
            .writeText("mslug\tMetal Slug - Super Vehicle-001\nsf2\tStreet Fighter II: The World Warrior (World 910522)")
        assertEquals(listOf("Metal Slug - Super Vehicle-001", "Street Fighter II: The World Warrior", "unknownset"),
            games("retroarch").map { it.name })
    }

    @Test fun retroArchListsA7zWhereItListsAZip() {
        put("gba/Game A.7z")
        put("genesis/Game B.7z")
        put("segacd/Game C.7z")
        assertEquals(listOf("/root/ROMs/gba/Game A.7z", "/root/ROMs/genesis/Game B.7z"), games("retroarch").map { it.guestPath })
    }

    @Test fun retroArchIgnoresLooseFilesAndOtherFolders() {
        put("Game.zip")
        put("misc/Game.sfc")
        put("psx/Game.zip")
        put("snes/Game.iso")
        assertEquals(emptyList<String>(), games("retroarch").map { it.guestPath })
        assertEquals(emptyList<String>(), games("armsx2").map { it.guestPath }.filter { "snes" in it })
    }

    @Test fun aCorePickedForASystemPlaysItsGames() {
        put("gb/Game.gb")
        RomPrefs.set(app, Library.EMULATOR_CHOICE, "system:gb", "retroarch:sameboy")
        assertEquals(listOf("sameboy"), games("retroarch").map { it.core })
    }

    // Azahar offers to install a .cia it is started with; the installed game then plays from its own list.
    @Test fun azaharListsInstallableCiaFilesBesideCartridgeDumps() {
        put("3ds/Pokemon Ultra Sun (USA).3ds")
        put("3ds/Digimon World Re-Digitize Decode.cia")
        val azahar = listOf(flatpak("org.azahar_emu.Azahar", "Azahar"))
        assertEquals(listOf("/root/ROMs/3ds/Digimon World Re-Digitize Decode.cia", "/root/ROMs/3ds/Pokemon Ultra Sun (USA).3ds"),
            games(Library.appEmulatorId("flatpak:org.azahar_emu.Azahar"), azahar).map { it.guestPath }.sorted())
    }

    @Test fun aLinkedAppListsTheGamesOfItsSystemFolder() {
        put("switch/Game A [0100000000010000].nsp")
        put("switch/updates/Game B.xci")
        put("switch/notes.txt")
        put("misc/Loose.nsp")
        val ryujinx = listOf(flatpak("io.github.ryubing.Ryujinx", "Ryujinx"))
        assertEquals(listOf("/root/ROMs/switch/Game A [0100000000010000].nsp", "/root/ROMs/switch/updates/Game B.xci"),
            games(Library.appEmulatorId("flatpak:io.github.ryubing.Ryujinx"), ryujinx).map { it.guestPath })
        val e = Library.emulators(app, ryujinx) { true }.first { it.appKey != null }
        assertEquals(listOf("io.github.ryubing.Ryujinx"), e.args)
        assertEquals(listOf("--fullscreen"), e.romArgs)
    }

    @Test fun aLinkedAppListsTheSystemsGamesBesideDroidDecksEmulator() {
        put("ps3/Game.iso")
        val rpcs3 = listOf(flatpak("net.rpcs3.RPCS3", "RPCS3"))
        assertEquals(listOf("/root/ROMs/ps3/Game.iso"), games("rpcs3", rpcs3).map { it.guestPath })
        assertEquals(listOf("/root/ROMs/ps3/Game.iso"), games(Library.appEmulatorId("flatpak:net.rpcs3.RPCS3"), rpcs3).map { it.guestPath })
        assertEquals(listOf("/root/ROMs/ps3/Game.iso"), games(Library.appEmulatorId("flatpak:net.rpcs3.RPCS3"), rpcs3, installed = false).map { it.guestPath })
    }

    @Test fun anAppSetToPlayARetroArchSystemTakesItWhileTheEmulatorsAreNotInstalled() {
        put("snes/Game.sfc")
        val mine = listOf(flatpak("org.example.Snes", "Snes", plays = "snes"))
        assertEquals(listOf("/root/ROMs/snes/Game.sfc"), games("retroarch", mine).map { it.guestPath })
        assertEquals(listOf("/root/ROMs/snes/Game.sfc"), games(Library.appEmulatorId("flatpak:org.example.Snes"), mine, installed = false).map { it.guestPath })
    }

    @Test fun flathubEmulatorsNotInstalledAreOfferedOnce() {
        val offers = Library.emulators(app) { true }.filter { it.flatpak != null }
        assertEquals(listOf("Ryujinx", "Eden", "Azahar", "Flycast", "Rosalie's Mupen GUI", "xemu"), offers.map { it.name })
        assertEquals(listOf(false), offers.map { it.installed }.distinct())
        val withAzahar = Library.emulators(app, listOf(flatpak("org.azahar_emu.Azahar", "Azahar"))) { true }
        assertEquals(listOf(true), withAzahar.filter { it.name == "Azahar" }.map { it.installed })
    }
}
