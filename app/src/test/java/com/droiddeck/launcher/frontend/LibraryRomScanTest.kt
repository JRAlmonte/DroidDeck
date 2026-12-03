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

    private fun games(emulator: String) = Library.emulators(app) { true }.first { it.id == emulator }.games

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

    @Test fun aPs3GameFolderIsOneGame() {
        File(roms, "ps3/Demon's Souls/PS3_GAME").mkdirs()
        assertEquals(listOf("/root/ROMs/ps3/Demon's Souls"), games("rpcs3").map { it.guestPath })
    }
}
