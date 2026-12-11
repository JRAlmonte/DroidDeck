package com.droiddeck.launcher.frontend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroArchCoresTest {
    private val snes9x = "/usr/lib/aarch64-linux-gnu/libretro/snes9x_libretro.so"

    @Test fun aFolderWithoutAFirstCoreHasNoSystem() {
        for (folder in listOf("dc", "psx")) assertNull(folder, RetroArchCores.forFolder(folder))
    }

    @Test fun arcadeAndAtariFoldersPickTheirBuildbotCores() {
        for ((folder, core) in listOf("arcade" to "fbneo", "neogeomvs" to "fbneo", "neogeo" to "fbneo", "atari2600" to "stella",
                "atari5200" to "atari800", "atari7800" to "prosystem", "jaguar" to "virtualjaguar", "saturn" to "mednafen_saturn", "n64" to "mupen64plus_next",
                "sega32x" to "picodrive", "sega32" to "picodrive", "atarilynx" to "handy", "lynx" to "handy", "msx" to "fmsx"))
            assertEquals(folder, core, RetroArchCores.forFolder(folder)?.core)
        assertEquals("mednafen_saturn", RetroArchCores.chosen("saturn", "retroarch:mednafen_saturn")?.core)
        assertNull(RetroArchCores.chosen("saturn", "retroarch:yabasanshiro"))
        assertEquals(listOf("mpr-17933.bin", "sega_101.bin"), RetroArchCores.firmware(RetroArchCores.forFolder("saturn")!!))
        assertEquals(listOf("5200.rom"), RetroArchCores.firmware(RetroArchCores.forFolder("atari5200")!!))
    }

    @Test fun aSystemFolderPicksItsCore() {
        assertEquals("snes9x", RetroArchCores.forFolder("snes")?.core)
        assertEquals("mgba", RetroArchCores.forFolder("GBA")?.core)
        assertEquals("genesis_plus_gx", RetroArchCores.forFolder("megadrive")?.core)
        assertEquals("genesis_plus_gx", RetroArchCores.forFolder("segacd")?.core)
        assertTrue("cue" in RetroArchCores.forFolder("megacd")!!.exts)
    }

    @Test fun aGameStartsFullScreenInItsCore() {
        assertEquals(listOf("-f", "-L", snes9x, "/root/ROMs/snes/USA/Game.sfc"), Library.launchArgs("retroarch", "/root/ROMs/snes/USA/Game.sfc", "snes9x"))
        assertEquals(listOf("/root/ROMs/misc/Game.bin"), Library.launchArgs("retroarch", "/root/ROMs/misc/Game.bin"))
    }

    @Test fun aPickedCoreMustPlayTheFolder() {
        assertEquals("sameboy", RetroArchCores.chosen("gb", "retroarch:sameboy")?.core)
        assertEquals("mednafen_psx", RetroArchCores.chosen("PSX", "retroarch:mednafen_psx")?.core)
        assertNull(RetroArchCores.chosen("gba", "retroarch:sameboy"))
        assertNull(RetroArchCores.chosen("gb", "duckstation"))
    }

    @Test fun aSystemNamesTheBiosItsGamesNeed() {
        assertEquals(listOf("bios_CD_U.bin", "bios_CD_E.bin", "bios_CD_J.bin"), RetroArchCores.forFolder("SegaCD")?.let(RetroArchCores::firmware))
        assertEquals(listOf("scph5501.bin", "scph5500.bin", "scph5502.bin"), RetroArchCores.chosen("psx", "retroarch:mednafen_psx")?.let(RetroArchCores::firmware))
        assertNull(RetroArchCores.forFolder("snes")?.let(RetroArchCores::firmware))
    }

    @Test fun noFolderNameIsClaimedTwice() {
        val names = Library.systems.flatMap { it.folders }
        assertEquals(names.size, names.toSet().size)
        assertEquals("system:genesis", RomScope.system("MD"))
    }
}
