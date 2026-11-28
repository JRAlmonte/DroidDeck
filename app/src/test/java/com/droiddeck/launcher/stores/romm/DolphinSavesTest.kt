package com.droiddeck.launcher.stores.romm

import com.droiddeck.launcher.stores.CatalogItem
import com.droiddeck.launcher.stores.Store
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DolphinSavesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun entry(path: String, titleId: String?, platform: String? = null) = RommInstalls.Entry(
        "1", path, "dolphin",
        item = CatalogItem(Store.ROMM, "1", "Game", null, extra = listOfNotNull(
            titleId?.let { RommCatalog.TITLE_ID to it }, platform?.let { RommCatalog.PLATFORM to it },
        ).toMap()),
    )

    private fun layout(rootfs: File, path: String, titleId: String?, platform: String? = null) =
        RommSaves.layout(rootfs, File("/roms"), entry(path, titleId, platform))

    @Test fun theGameCodeIsReadFromTheHexTitleIdRommSends() {
        assertEquals("GZLE", DolphinSaves.gameCode("475A4C45"))
        assertEquals("RZTE", DolphinSaves.gameCode("525A5445"))
        assertEquals("WKTE", DolphinSaves.gameCode("00010001574B5445"))
        for (id in listOf("", "GZLE01", "475A4C4", "0000000A", "SLUS20675")) assertNull(id, DolphinSaves.gameCode(id))
        assertEquals("USA", DolphinSaves.region("GZLE"))
        assertEquals("JAP", DolphinSaves.region("GZLJ"))
        assertEquals("EUR", DolphinSaves.region("GZLP"))
    }

    @Test fun aGameCubeGamesSavesAreItsGciFilesOnTheFolderCard() {
        val rootfs = tmp.newFolder()
        val game = layout(rootfs, "gc/Zelda.rvz", "475A4C45", "ngc")!!
        assertEquals(File(rootfs, "root/.local/share/dolphin-emu"), game.root)
        assertEquals("dolphin", game.emulator)
        assertEquals(listOf("GC/USA/Card A", "StateSaves"), game.folders)
        assertNull(game.packed)
        for (name in listOf("GC/USA/Card A/01-GZLE-gczelda.gci", "GC/USA/Card A/8P-GZLE-Zelda__2f__Save.gci")) assertEquals(name, "saves", game.kind(name))
        for (name in listOf("StateSaves/GZLE01.s01", "StateSaves/GZLE01.s10")) assertEquals(name, "states", game.kind(name))
        for (name in listOf(
            "GC/USA/Card A/01-GALE-SuperSmashBros.gci", "GC/EUR/Card A/01-GZLE-gczelda.gci", "GC/USA/Card A/01-GZLE-.gci",
            "GC/USA/Card B/01-GZLE-gczelda.gci", "StateSaves/GZLE01.s11", "StateSaves/GALE01.s01", "StateSaves/GZLE01.s01.dtm",
        )) assertNull(name, game.kind(name))
        assertEquals("GC/USA/Card A/01-GZLE-gczelda.gci", game.local("saves", "01-GZLE-gczelda.gci"))
    }

    @Test fun aCardDolphinWasToldToKeepElsewhereIsNotSyncedButItsStatesAre() {
        val rootfs = tmp.newFolder()
        val ini = File(rootfs, "root/.config/dolphin-emu/Dolphin.ini").apply { parentFile!!.mkdirs() }
        ini.writeText("[Core]\nSlotA = 8\nSlotB = 255\n")
        assertEquals(listOf("saves", "states"), layout(rootfs, "gc/Zelda.rvz", "475A4C45")!!.kinds)
        ini.writeText("[Core]\nSlotA = 1\n")
        assertEquals(listOf("states"), layout(rootfs, "gc/Zelda.rvz", "475A4C45")!!.kinds)
        ini.writeText("[Core]\nGCIFolderAPath = /root/cards\n")
        assertEquals(listOf("states"), layout(rootfs, "gc/Zelda.rvz", "475A4C45")!!.kinds)
    }

    @Test fun aWiiGamesSaveIsItsNandFolderAsOneZip() {
        val rootfs = tmp.newFolder()
        val game = layout(rootfs, "wii/Mario Kart.wbfs", "524D4345", "wii")!!
        val user = File(rootfs, "root/.local/share/dolphin-emu")
        assertEquals(listOf(".droiddeck-saves", "StateSaves"), game.folders)
        assertEquals("saves", game.kind(".droiddeck-saves/524D4345.zip"))
        assertEquals("states", game.kind("StateSaves/RMCE01.s03"))
        assertNull(game.kind(".droiddeck-saves/524D4346.zip"))
        val packed = game.packed!!
        assertEquals(mapOf("524D4345" to File(user, "Wii/title/00010000/524d4345/data")), packed.pick!!())
        assertEquals("the folder needs no game start first", false, RommPack.waiting(packed))
        val ware = layout(rootfs, "wii/Game.wad", "00010001574B5445", "wii")!!
        assertEquals(mapOf("00010001574B5445" to File(user, "Wii/title/00010001/574b5445/data")), ware.packed!!.pick!!())
    }

    @Test fun aWiiSaveFromRommIsPutWhereDolphinReadsIt() {
        val rootfs = tmp.newFolder()
        val packed = layout(rootfs, "wii/Mario Kart.wbfs", "524D4345", "wii")!!.packed!!
        packed.staged.mkdirs()
        val zip = File(packed.staged, "524D4345.zip")
        java.util.zip.ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(java.util.zip.ZipEntry("524D4345/rksys.dat")); out.write("race".toByteArray()); out.closeEntry()
        }
        assertEquals(listOf("524D4345"), RommPack.unstage(packed, emptyMap()))
        assertEquals("race", File(rootfs, "root/.local/share/dolphin-emu/Wii/title/00010000/524d4345/data/rksys.dat").readText())
    }

    @Test fun theLegacyUserFolderIsUsedWhileItIsThere() {
        val rootfs = tmp.newFolder()
        File(rootfs, "root/.dolphin-emu/Config").mkdirs()
        File(rootfs, "root/.dolphin-emu/Config/Dolphin.ini").writeText("[Core]\nSlotA = 1\n")
        val game = layout(rootfs, "gc/Zelda.rvz", "475A4C45")!!
        assertEquals(File(rootfs, "root/.dolphin-emu"), game.root)
        assertEquals(listOf("states"), game.kinds)
    }

    @Test fun aGameWithoutATitleIdIsNotSyncedAndSaysSo() {
        val rootfs = tmp.newFolder()
        assertNull(layout(rootfs, "gc/Zelda.rvz", null))
        assertNull(layout(rootfs, "gc/Zelda.rvz", "GZLE01"))
        assertTrue(RommSaves.lacksTitleId(entry("gc/Zelda.rvz", null)))
        assertFalse(RommSaves.lacksTitleId(entry("gc/Zelda.rvz", "475A4C45")))
    }
}
