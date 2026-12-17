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

    @Test fun aCoreNoLongerOfferedIsNotChosen() {
        assertNull(RetroArchCores.chosen("n64", "retroarch:mupen64plus_next"))
        assertNull(RetroArchCores.chosen("nds", "retroarch:melondsds"))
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
