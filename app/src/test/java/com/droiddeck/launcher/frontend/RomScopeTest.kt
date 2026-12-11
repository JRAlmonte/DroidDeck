package com.droiddeck.launcher.frontend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RomScopeTest {
    @Test fun aGameIsKnownByItsPathAndItsSystemByTheFirstNameOfItsFolder() {
        val scope = RomScope.forGame("/root/ROMs/psx/Final Fantasy VII (USA).m3u")
        assertEquals("rom:psx/Final Fantasy VII (USA).m3u", scope.game)
        assertEquals("system:ps1", scope.system)
        assertEquals(listOf("rom:psx/Final Fantasy VII (USA).m3u", "system:ps1"), scope.keys)
        assertEquals("system:ps1", RomScope.forGame("/root/ROMs/PS1/Doom/Doom.chd").system)
        assertEquals("system:homebrew", RomScope.forGame("/root/ROMs/Homebrew/Game.bin").system)
    }

    @Test fun aLaunchIsReadFromTheProgramAndItsArguments() {
        val args = Library.launchArgs("duckstation", "/root/ROMs/psx/Doom.chd")
        assertEquals(RomScope("rom:psx/Doom.chd", "system:ps1"), RomScope.of("/opt/appimages/duckstation.AppImage", args))
        val dolphin = Library.launchArgs("dolphin", "/root/ROMs/wii/Game.rvz")
        assertEquals("system:wii", RomScope.of("/opt/appimages/dolphin.AppImage", dolphin)?.system)
        assertEquals("system:gc", RomScope.forGame("/root/ROMs/ngc/Game.rvz").system)
    }

    @Test fun aGameInAFolderThatNamesNoSystemTakesItsEmulatorsSystem() {
        assertEquals("system:ds", RomScope.forGame("/root/ROMs/MyGames/Mario.nds", "ds").system)
        assertEquals("system:ds", RomScope.forGame("/root/ROMs/Mario.nds", "ds").system)
        assertEquals("system:ps1", RomScope.forGame("/root/ROMs/psx/Doom.chd", "ds").system)
    }

    @Test fun aGameOutsideTheRomFoldersTakesItsEmulatorsSystem() {
        val eboot = "/root/.config/rpcs3/dev_hdd0/game/NPUB30001/USRDIR/EBOOT.BIN"
        val scope = RomScope.of("/opt/appimages/rpcs3.AppImage", listOf("--no-gui", eboot))
        assertEquals("rom:$eboot", scope?.game)
        assertEquals("system:ps3", scope?.system)
    }

    @Test fun aProgramThatPlaysNoRomHasNoScope() {
        assertNull(RomScope.of("/usr/bin/firefox", listOf("/root/Downloads/page.html")))
        assertNull(RomScope.of("/opt/appimages/dolphin.AppImage", emptyList()))
    }

    @Test fun aPathTooLongToKeepHasNoGameScope() {
        val scope = RomScope.forGame("/root/ROMs/psx/" + "a".repeat(600) + ".chd")
        assertNull(scope.game)
        assertEquals(listOf("system:ps1"), scope.keys)
    }

    @Test fun aNameWithALineBreakHasNoGameScope() {
        for (odd in listOf("\r", "\n", "\u0085", " ", " ")) {
            assertEquals(listOf("system:ps1"), RomScope.forGame("/root/ROMs/psx/Odd${odd}Name.chd").keys)
        }
        assertEquals("rom:psx/Pokémon (日本).chd", RomScope.forGame("/root/ROMs/psx/Pokémon (日本).chd").game)
    }

    @Test fun aGameInItsOwnFolderBelongsToTheFolderUnderRoms() {
        assertEquals("psx", RomScope.folderOf("/root/ROMs/psx/The Legend of Dragoon (USA) (Disc 1)/Legend of Dragoon, The (USA) (Disc 1).cue"))
        assertEquals("saturn", RomScope.folderOf("/root/ROMs/saturn/NiGHTS Into Dreams/NiGHTS.cue"))
        assertEquals("snes", RomScope.folderOf("/root/ROMs/snes/Super Mario World.smc"))
        assertNull(RomScope.folderOf("/root/ROMs/loose.iso"))
        assertNull(RomScope.folderOf("/sdcard/Games/psx/a.cue"))
    }
}
