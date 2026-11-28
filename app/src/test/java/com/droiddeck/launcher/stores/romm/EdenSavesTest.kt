package com.droiddeck.launcher.stores.romm

import com.droiddeck.launcher.frontend.EmulatorLinks
import com.droiddeck.launcher.stores.CatalogItem
import com.droiddeck.launcher.stores.Store
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EdenSavesTest {
    @get:Rule val tmp = TemporaryFolder()

    private val tid = "0100F2C0115B6000"
    private val first = ByteArray(16) { (it + 1).toByte() }
    private val second = ByteArray(16) { (0xA0 + it).toByte() }

    private fun profiles(data: File, vararg users: ByteArray) {
        val bytes = ByteArray(0x650)
        users.forEachIndexed { i, uuid -> uuid.copyInto(bytes, 0x10 + i * 0xC8) }
        File(data, EdenSaves.PROFILES).apply { parentFile!!.mkdirs() }.writeBytes(bytes)
    }

    private fun config(current: Int?): File = tmp.newFolder().also { dir ->
        File(dir, "qt-config.ini").writeText("[UI]\ntheme=default\n\n[System]\ncurrent_user\\default=false\n" + (current?.let { "current_user=$it\n" } ?: "") + "\n[Data%20Storage]\nuse_virtual_sd=true\n")
    }

    @After fun clear() = EmulatorLinks.replace(emptyList())

    @Test fun theAccountSaveIsTheCurrentProfilesWithItsUuidReversed() {
        val data = tmp.newFolder()
        profiles(data, first, second)
        val saves = File(data, "nand/user/save/0000000000000000")
        assertEquals(
            mapOf(
                "$tid-account" to File(saves, "100F0E0D0C0B0A090807060504030201/$tid"),
                "$tid-device" to File(saves, "00000000000000000000000000000000/$tid"),
            ),
            EdenSaves.folders(config(null), data, tid),
        )
        assertEquals(File(saves, "AFAEADACABAAA9A8A7A6A5A4A3A2A1A0/$tid"), EdenSaves.folders(config(1), data, tid)["$tid-account"])
        assertEquals("an index past the profiles opens the first", File(saves, "100F0E0D0C0B0A090807060504030201/$tid"), EdenSaves.folders(config(5), data, tid)["$tid-account"])
    }

    @Test fun theNewerLayoutIsUsedOnceTheEmulatorMadeIt() {
        val data = tmp.newFolder()
        profiles(data, first)
        val account = File(data, "nand/user/save/account/0102030405060708090a0b0c0d0e0f10/$tid/0").apply { mkdirs() }
        val device = File(data, "nand/user/save/device/$tid/0").apply { mkdirs() }
        assertEquals(mapOf("$tid-account" to account, "$tid-device" to device), EdenSaves.folders(null, data, tid))
    }

    @Test fun withNoProfileYetOnlyTheDeviceSaveHasAPlaceAndTheAccountSaveWaits() {
        val data = tmp.newFolder()
        assertEquals(setOf("$tid-device"), EdenSaves.folders(null, data, tid).keys)
        val packed = EdenSaves.layout(null, data, tid)!!.packed!!
        packed.staged.mkdirs()
        java.util.zip.ZipOutputStream(File(packed.staged, "$tid-account.zip").outputStream()).use { out ->
            out.putNextEntry(java.util.zip.ZipEntry("$tid-account/save.dat")); out.write("from ryujinx".toByteArray()); out.closeEntry()
        }
        assertEquals(emptyList<String>(), RommPack.unstage(packed, emptyMap()))
        assertTrue(RommPack.waiting(packed))
        profiles(data, first)
        RommPack.stage(packed)
        assertEquals("from ryujinx", File(data, "nand/user/save/0000000000000000/100F0E0D0C0B0A090807060504030201/$tid/save.dat").readText())
        assertFalse(RommPack.waiting(packed))
    }

    @Test fun edenSavesGoUpUnderRyujinxsNameSoTheTwoMeet() {
        val data = tmp.newFolder()
        val game = EdenSaves.layout(null, data, tid)!!
        assertEquals("ryujinx", game.emulator)
        assertEquals(File(data, "nand"), game.root)
        assertEquals("saves", game.kind(".droiddeck-saves/$tid-account.zip"))
        assertEquals("saves", game.kind(".droiddeck-saves/$tid-device.zip"))
        assertNull(game.kind(".droiddeck-saves/0100F2C0115B7000-account.zip"))
        assertNull(EdenSaves.layout(null, data, "0100F2C0115B600"))
    }

    @Test fun aLinkedEdenSyncsFromItsDataFolder() {
        val rootfs = tmp.newFolder()
        val link = EmulatorLinks.Link("eden", "Eden", "Switch", listOf("switch"), setOf("xci"), "flatpak:dev.eden_emu.eden",
            "/usr/local/bin/droiddeck-flatpak-run", listOf("dev.eden_emu.eden"), listOf("-f", "-g"), null, config = "eden", data = "eden")
        EmulatorLinks.replace(listOf(link))
        val entry = RommInstalls.Entry("1", "switch/Game.xci", "eden", item = CatalogItem(Store.ROMM, "1", "Game", null, extra = mapOf(RommCatalog.TITLE_ID to tid)))
        val game = RommSaves.layout(rootfs, File("/roms"), entry, { RommSaves.configFolder(rootfs, it) }, { RommSaves.dataFolder(rootfs, it) })!!
        assertEquals(File(rootfs, "root/.var/app/dev.eden_emu.eden/data/eden/nand"), game.root)
        assertFalse(RommSaves.lacksTitleId(entry))
        assertTrue(RommSaves.lacksTitleId(RommInstalls.Entry("2", "switch/Game.xci", "eden")))
    }
}
