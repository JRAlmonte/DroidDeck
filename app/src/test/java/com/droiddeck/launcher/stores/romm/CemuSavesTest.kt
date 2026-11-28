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

class CemuSavesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun entry(titleId: String?) = RommInstalls.Entry(
        "1", "wiiu/Zelda.wua", "cemu",
        item = CatalogItem(Store.ROMM, "1", "Game", null, extra = titleId?.let { mapOf(RommCatalog.TITLE_ID to it) }.orEmpty()),
    )

    private fun layout(rootfs: File, titleId: String? = "10143500") = RommSaves.layout(rootfs, File("/roms"), entry(titleId))

    @Test fun aGamesSaveFolderIsOneZipNamedByItsTitleId() {
        val rootfs = tmp.newFolder()
        val mlc = File(rootfs, "root/.local/share/Cemu/mlc01")
        val game = layout(rootfs)!!
        assertEquals(mlc, game.root)
        assertEquals("cemu", game.emulator)
        assertEquals(listOf("saves"), game.kinds)
        assertEquals("saves", game.kind(".droiddeck-saves/10143500.zip"))
        for (name in listOf(".droiddeck-saves/10143600.zip", ".droiddeck-saves/10143500-x.zip", "usr/save/00050000/10143500/user/80000001/game.dat")) {
            assertNull(name, game.kind(name))
        }
        assertEquals(mapOf("10143500" to File(mlc, "usr/save/00050000/10143500")), game.packed!!.pick!!())
        assertEquals("a whole title id is the same game", "10143500", layout(rootfs, "0005000010143500")!!.packed!!.prefix)
    }

    @Test fun aSaveFromRommIsPutWhereCemuReadsItWithEveryAccount() {
        val rootfs = tmp.newFolder()
        val packed = layout(rootfs)!!.packed!!
        val folder = File(rootfs, "root/.local/share/Cemu/mlc01/usr/save/00050000/10143500")
        File(folder, "user/80000001").mkdirs()
        File(folder, "user/80000001/game.dat").writeText("mine")
        File(folder, "meta").mkdirs()
        File(folder, "meta/saveinfo.xml").writeText("<info/>")
        val before = RommPack.stage(packed)
        val zip = File(packed.staged, "10143500.zip")
        assertTrue(zip.isFile)
        java.util.zip.ZipFile(zip).use { z ->
            assertEquals(setOf("10143500/meta/saveinfo.xml", "10143500/user/80000001/game.dat"), z.entries().asSequence().map { it.name }.toSet())
        }
        java.util.zip.ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(java.util.zip.ZipEntry("10143500/user/80000001/game.dat")); out.write("theirs".toByteArray()); out.closeEntry()
        }
        assertEquals(listOf("10143500"), RommPack.unstage(packed, before))
        assertEquals("theirs", File(folder, "user/80000001/game.dat").readText())
    }

    @Test fun theMlcCemusSettingsNameIsUsed() {
        val rootfs = tmp.newFolder()
        val settings = File(rootfs, CemuSaves.SETTINGS).apply { parentFile!!.mkdirs() }
        settings.writeText("<?xml version=\"1.0\"?>\n<content>\n  <mlc_path>/root/ROMs/wiiu/mlc</mlc_path>\n</content>\n")
        assertEquals(File(rootfs, "root/ROMs/wiiu/mlc"), layout(rootfs)!!.root)
        settings.writeText("<content>\n  <mlc_path></mlc_path>\n</content>\n")
        assertEquals(File(rootfs, "root/.local/share/Cemu/mlc01"), layout(rootfs)!!.root)
        settings.writeText("<content><mlc_path>mlc</mlc_path></content>")
        assertNull(layout(rootfs))
    }

    @Test fun aGameWithoutATitleIdIsNotSyncedAndSaysSo() {
        val rootfs = tmp.newFolder()
        assertNull(layout(rootfs, null))
        assertNull(layout(rootfs, "1014350"))
        assertTrue(RommSaves.lacksTitleId(entry(null)))
        assertFalse(RommSaves.lacksTitleId(entry("10143500")))
    }
}
