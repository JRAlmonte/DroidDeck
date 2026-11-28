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

class Armsx2SavesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun entry(extra: Map<String, String>) =
        RommInstalls.Entry("1", "ps2/Game.iso", "armsx2", item = CatalogItem(Store.ROMM, "1", "Game", null, extra = extra))

    private fun rootfs(ini: String = "", folderCard: Boolean = true): File {
        val rootfs = tmp.newFolder()
        val home = File(rootfs, Armsx2Saves.HOME)
        File(home, "inis").mkdirs()
        File(home, Armsx2Saves.INI).writeText("[UI]\nSettingsVersion = 1\n\n$ini")
        val card = File(home, "memcards/Mcd001.ps2")
        if (folderCard) card.mkdirs() else card.apply { parentFile!!.mkdirs(); writeText("card") }
        return rootfs
    }

    private fun layout(rootfs: File, extra: Map<String, String> = mapOf(RommCatalog.TITLE_ID to "SLUS-20675")) =
        RommSaves.layout(rootfs, File("/roms"), entry(extra))

    @Test fun aGamesSaveFoldersOnTheFolderCardAreZippedAndItsStatesAreSynced() {
        val rootfs = rootfs()
        val home = File(rootfs, Armsx2Saves.HOME)
        val game = layout(rootfs)!!
        assertEquals(home, game.root)
        assertEquals("armsx2", game.emulator)
        assertEquals(listOf(".droiddeck-saves", "sstates"), game.folders)
        val packed = game.packed!!
        assertEquals(File(home, "memcards/Mcd001.ps2"), packed.source)
        assertEquals("BASLUS-20675", packed.prefix)
        assertEquals("saves", game.kind(".droiddeck-saves/BASLUS-20675.zip"))
        assertEquals("saves", game.kind(".droiddeck-saves/BASLUS-20675KH2.zip"))
        for (name in listOf("sstates/SLUS-20675 (5DEB1D0C).01.p2s", "sstates/SLUS-20675 (5DEB1D0C).10.p2s",
            "sstates/SLUS-20675 (5DEB1D0C).resume.p2s", "sstates/SLUS-20675 (5DEB1D0C).autosave.p2s")) assertEquals(name, "states", game.kind(name))
        for (name in listOf(".droiddeck-saves/BASLUS-20676.zip", ".droiddeck-saves/BESLES-20675.zip", "sstates/SLUS-20675 (5DEB1D0C).01.p2s.backup",
            "sstates/SLUS-20676 (5DEB1D0C).01.p2s", "sstates/SLUS-20675.01.p2s", "memcards/Mcd001.ps2/BASLUS-20675/icon.sys")) assertNull(name, game.kind(name))
    }

    @Test fun theSaveTargetRommReadsIsThePrefixAndOtherwiseTheRegionGivesIt() {
        val rootfs = rootfs()
        assertEquals("BESLES-50330", layout(rootfs, mapOf(RommCatalog.TITLE_ID to "SLES-50330"))!!.packed!!.prefix)
        assertEquals("BISLPS-25050", layout(rootfs, mapOf(RommCatalog.TITLE_ID to "SLPS-25050"))!!.packed!!.prefix)
        val target = mapOf(RommCatalog.TITLE_ID to "SLUS-20675", RommCatalog.SAVE_TARGET to "BASLUS-20675", RommCatalog.SAVE_LAYOUT to "folder-prefix")
        assertEquals("BASLUS-20675", layout(rootfs, target)!!.packed!!.prefix)
    }

    @Test fun aSaveFromRommBecomesAFolderOnTheCard() {
        val rootfs = rootfs()
        val packed = layout(rootfs)!!.packed!!
        packed.staged.mkdirs()
        java.util.zip.ZipOutputStream(File(packed.staged, "BASLUS-20675KH2.zip").outputStream()).use { out ->
            out.putNextEntry(java.util.zip.ZipEntry("BASLUS-20675KH2/save.bin")); out.write("ok".toByteArray()); out.closeEntry()
        }
        assertEquals(listOf("BASLUS-20675KH2"), RommPack.unstage(packed, emptyMap()))
        assertEquals("ok", File(rootfs, "${Armsx2Saves.HOME}/memcards/Mcd001.ps2/BASLUS-20675KH2/save.bin").readText())
    }

    @Test fun aCardThatIsOneFileIsSharedAndOnlyStatesAreSynced() {
        val game = layout(rootfs(folderCard = false))!!
        assertNull(game.packed)
        assertEquals(listOf("states"), game.kinds)
        assertEquals(listOf("states"), layout(rootfs("[MemoryCards]\nSlot1_Enable = false\n"))!!.kinds)
    }

    @Test fun cardsAndStatesTheSettingsKeepOutsideTheSettingsFolderAreNotSynced() {
        assertNull(layout(rootfs("[Folders]\nMemoryCards = /root/ROMs/ps2/cards\nSavestates = /root/ROMs/ps2/states\n")))
        assertEquals(listOf("sstates2"), layout(rootfs("[Folders]\nSavestates = sstates2\n"))!!.folders!!.filter { it != ".droiddeck-saves" })
    }

    @Test fun aGameWithoutASerialIsNotSyncedAndSaysSo() {
        val rootfs = rootfs()
        assertNull(layout(rootfs, emptyMap()))
        assertNull(layout(rootfs, mapOf(RommCatalog.TITLE_ID to "SLUS20675")))
        assertTrue(RommSaves.lacksTitleId(entry(emptyMap())))
        assertFalse(RommSaves.lacksTitleId(entry(mapOf(RommCatalog.TITLE_ID to "SLUS-20675"))))
        assertNull("not set up yet", RommSaves.layout(tmp.newFolder(), File("/roms"), entry(mapOf(RommCatalog.TITLE_ID to "SLUS-20675"))))
    }
}
