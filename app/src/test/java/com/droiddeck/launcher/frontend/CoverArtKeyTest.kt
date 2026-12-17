package com.droiddeck.launcher.frontend

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CoverArtKeyTest {
    @Test fun gamesOfTwoRetroArchSystemsWithOneFileNameKeepTheirOwnCovers() {
        val genesis = CoverArt.keyOf("retroarch", "/root/ROMs/MegaDrive/Sonic (USA).zip", "Sonic (USA).zip")
        val gameGear = CoverArt.keyOf("retroarch", "/root/ROMs/gamegear/Sonic (USA).zip", "Sonic (USA).zip")
        assertNotEquals(genesis, gameGear)
        assertEquals("genesis~Sonic (USA).zip", genesis)
    }

    @Test fun anEmulatorOfOneSystemKeepsTheKeyItHad() {
        assertEquals("Game_ Part 2.chd", CoverArt.keyOf("duckstation", "/root/ROMs/psx/Game: Part 2.chd", "Game: Part 2.chd"))
    }

    @Test fun aRetroArchGameLooksInItsSystemsCovers() {
        fun rom(path: String) = Library.Rom("Game", File(path), path, "retroarch", core = "snes9x")
        assertEquals(listOf("Nintendo_-_Super_Nintendo_Entertainment_System"), CoverArt.collectionsOf(rom("/root/ROMs/sfc/Game.sfc")))
        assertEquals(listOf("Sony_-_PlayStation"), CoverArt.collectionsOf(rom("/root/ROMs/psx/Game.chd")))
        assertEquals(emptyList<String>(), CoverArt.collectionsOf(rom("/root/ROMs/misc/Game.sfc")))
    }

    @Test fun aGameOfAnEmulatorAddedAsAnAppLooksInItsSystemsCovers() {
        fun rom(path: String) = Library.Rom("Game", File(path), path, Library.appEmulatorId("flatpak:org.azahar_emu.Azahar"))
        assertEquals(listOf("Nintendo_-_Nintendo_3DS"), CoverArt.collectionsOf(rom("/root/ROMs/3ds/Game.3ds")))
        assertEquals(listOf("Sega_-_Dreamcast"), CoverArt.collectionsOf(rom("/root/ROMs/dc/Game.chd")))
        assertEquals(listOf("Microsoft_-_Xbox"), CoverArt.collectionsOf(rom("/root/ROMs/xbox/Game.iso")))
        assertEquals(emptyList<String>(), CoverArt.collectionsOf(rom("/root/ROMs/switch/Game.nsp")))
    }
}
