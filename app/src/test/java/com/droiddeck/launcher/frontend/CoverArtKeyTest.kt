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
        assertEquals(listOf("Nintendo_-_Nintendo_DS"), CoverArt.collectionsOf(rom("/root/ROMs/nds/Game.nds")))
        assertEquals(emptyList<String>(), CoverArt.collectionsOf(rom("/root/ROMs/misc/Game.sfc")))
    }

    @Test fun aGameOfAnEmulatorAddedAsAnAppLooksInItsSystemsCovers() {
        fun rom(path: String) = Library.Rom("Game", File(path), path, Library.appEmulatorId("flatpak:org.azahar_emu.Azahar"))
        assertEquals(listOf("Nintendo_-_Nintendo_3DS"), CoverArt.collectionsOf(rom("/root/ROMs/3ds/Game.3ds")))
        assertEquals(listOf("Sega_-_Dreamcast"), CoverArt.collectionsOf(rom("/root/ROMs/dc/Game.chd")))
        assertEquals(listOf("Microsoft_-_Xbox"), CoverArt.collectionsOf(rom("/root/ROMs/xbox/Game.iso")))
        assertEquals(emptyList<String>(), CoverArt.collectionsOf(rom("/root/ROMs/switch/Game.nsp")))
    }

    @Test fun arcadeAndAtariGamesLookInTheirOwnCovers() {
        fun rom(path: String) = Library.Rom("Game", File(path), path, "retroarch", core = "fbneo")
        assertEquals(listOf("FBNeo_-_Arcade_Games"), CoverArt.collectionsOf(rom("/root/ROMs/arcade/mslug.zip")))
        assertEquals(listOf("FBNeo_-_Arcade_Games"), CoverArt.collectionsOf(rom("/root/ROMs/neogeomvs/mslug.zip")))
        assertEquals(listOf("Atari_-_2600"), CoverArt.collectionsOf(rom("/root/ROMs/atari2600/Pitfall!.a26")))
        assertEquals(listOf("Atari_-_5200"), CoverArt.collectionsOf(rom("/root/ROMs/atari5200/Pac-Man.a52")))
        assertEquals(listOf("Atari_-_7800"), CoverArt.collectionsOf(rom("/root/ROMs/atari7800/Galaga.a78")))
        assertEquals(listOf("Atari_-_Jaguar"), CoverArt.collectionsOf(rom("/root/ROMs/jaguar/Tempest 2000.jag")))
        assertEquals(listOf("Sega_-_Saturn"), CoverArt.collectionsOf(rom("/root/ROMs/saturn/Nights.cue")))
    }

    @Test fun anArcadeSetNameReadsAsTheTitleItsCoverIsNamedBy() {
        val dat = """
            |	<game name="mslug" romof="neogeo" sourcefile="neogeo/d_neogeo.cpp">
            |		<description>Metal Slug - Super Vehicle-001</description>
            |		<year>1996</year>
            |	</game>
            |	<game name="Pacman" cloneof="puckman" romof="puckman">
            |		<description>Pac-Man (Midway)</description>
            |	</game>
            |	<game name="bbros">
            |		<description>Buster Bros. &amp; Pang (USA)</description>
            |	</game>
        """.trimMargin().lineSequence()
        assertEquals(mapOf("mslug" to "Metal Slug - Super Vehicle-001", "pacman" to "Pac-Man (Midway)", "bbros" to "Buster Bros. & Pang (USA)"),
            CoverArt.arcadeTitles(dat))
    }
}
