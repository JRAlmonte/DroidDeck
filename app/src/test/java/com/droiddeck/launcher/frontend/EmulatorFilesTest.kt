package com.droiddeck.launcher.frontend

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorFilesTest {
    private val rootfs = Files.createTempDirectory("rootfs").toFile()
    private val roms = Files.createTempDirectory("roms").toFile()

    private fun put(base: File, path: String) = File(base, path).apply { parentFile!!.mkdirs(); writeText("x") }

    private fun ryujinx(flatpak: Boolean) = Library.Emulator(
        "app-x", "Ryujinx", "Switch", "", true, emptyList(),
        appKey = if (flatpak) "flatpak:io.github.ryubing.Ryujinx" else "appimage:ryujinx", catalog = "ryujinx",
    )

    private fun states(e: Library.Emulator): List<Triple<String?, Boolean, Boolean>> = EmulatorFiles.status(rootfs, roms, e).map { Triple(it.need.name, it.found, it.installed) }

    @Test fun aSwitchEmulatorShowsWhatTheBiosFolderHoldsAndWhatItHasAlready() {
        assertEquals(listOf(Triple("prod.keys", false, false), Triple(null, false, false)), states(ryujinx(true)))
        put(roms, "Switch/BIOS/prod.keys")
        put(roms, "switch/bios/Firmware.zip")
        assertEquals(listOf(Triple("prod.keys", true, false), Triple(null, true, false)), states(ryujinx(true)))
        put(rootfs, "root/.var/app/io.github.ryubing.Ryujinx/config/Ryujinx/system/prod.keys")
        put(rootfs, "root/.config/Ryujinx/bis/system/Contents/registered/a.nca/00")
        assertEquals(listOf(Triple("prod.keys", true, true), Triple(null, true, false)), states(ryujinx(true)))
        assertEquals(listOf(Triple("prod.keys", true, false), Triple(null, true, true)), states(ryujinx(false)))
    }

    @Test fun xemuListsItsBiosBootRomAndDiskAndWhichOnesItIsSetTo() {
        val xemu = Library.Emulator("app-x", "xemu", "Xbox", "", true, emptyList(), appKey = "flatpak:app.xemu.xemu", catalog = "xemu")
        fun xemuStates() = EmulatorFiles.status(rootfs, roms, xemu).map { Triple(it.need.xemuKey, it.found, it.installed) }
        assertEquals(listOf(Triple("flashrom_path", false, false), Triple("bootrom_path", false, false), Triple("hdd_path", false, false)), xemuStates())
        File(roms, "xbox/bios").mkdirs()
        File(roms, "xbox/bios/Complex_4627.bin").writeBytes(ByteArray(1048576))
        put(roms, "xbox/bios/notes.bin")
        put(rootfs, "root/.var/app/app.xemu.xemu/data/xemu/xemu/xemu.toml").writeText(
            "[general]\nflashrom_path = \"/nowhere\"\n\n[sys.files]\nflashrom_path = \"/root/ROMs/xbox/bios/Complex_4627.bin\"\nhdd_path = \"/root/gone.qcow2\"\n",
        )
        assertEquals(listOf(Triple("flashrom_path", true, true), Triple("bootrom_path", false, false), Triple("hdd_path", false, false)), xemuStates())
    }

    @Test fun aForkOfEdenKeepsItsFilesUnderItsOwnName() {
        val citron = Library.Emulator("app-c", "Citron", "Switch", "", true, emptyList(), appKey = "appimage:citron", catalog = "eden")
        assertEquals("root/.local/share/citron/keys", EmulatorFiles.needs(citron).first().target)
    }

    @Test fun rpcs3sFirmwareFileGoesInWhenAGameStartsAndAStoreRpcs3InstallsItsOwn() {
        val rpcs3 = Library.Emulator("rpcs3", "RPCS3", "PS3", "", true, emptyList())
        val store = Library.Emulator("app-x", "RPCS3", "PS3", "", true, emptyList(), appKey = "flatpak:net.rpcs3.RPCS3", catalog = "rpcs3-flatpak")
        assertEquals(listOf(Triple(null, false, false)), states(rpcs3))
        put(roms, "ps3/bios/PS3UPDAT.PUP")
        assertEquals(listOf(Triple(null, true, false)), states(rpcs3))
        assertEquals(listOf(Triple(null, false, false)), states(store))
        assertEquals(listOf(false, true), listOf(rpcs3, store).map { EmulatorFiles.needs(it).single().inApp })
        put(rootfs, "root/.config/rpcs3/dev_flash/vsh/etc/version.txt")
        assertEquals(listOf(Triple(null, true, true)), states(rpcs3))
    }

    @Test fun retroArchNeedsTheBiosOfTheSystemsItPlays() {
        val play = Library.SystemPlay("segacd", "Sega CD", listOf(Library.Runner("retroarch:genesis_plus_gx", "retroarch", "RetroArch", setOf("cue"), "genesis_plus_gx")), "retroarch:genesis_plus_gx")
        val snes = Library.SystemPlay("snes", "SNES", listOf(Library.Runner("retroarch:snes9x", "retroarch", "RetroArch", setOf("sfc"), "snes9x")), "retroarch:snes9x")
        val e = Library.Emulator("retroarch", "RetroArch", "many systems", "", true, emptyList(), plays = listOf(snes, play))
        put(roms, "megacd/bios/bios_CD_E.bin")
        assertEquals(listOf(Triple("Sega CD", true, false)), states(e))
        assertEquals("megacd", EmulatorFiles.status(rootfs, roms, e).single().folder)
    }

    @Test fun aSaturnBiosUnderAnyNameIsFoundByItsChecksum() {
        fun saturn(core: String) = Library.Emulator("retroarch", "RetroArch", "many systems", "", true, emptyList(), plays = listOf(
            Library.SystemPlay("saturn", "Saturn", listOf(Library.Runner("retroarch:$core", "retroarch", "RetroArch", setOf("cue"), core)), "retroarch:$core")))
        File(roms, "saturn/bios").mkdirs()
        File(roms, "saturn/bios/Sega Saturn BIOS (EUR).bin").writeBytes(ByteArray(512))
        assertEquals(listOf(Triple("Saturn", false, false)), states(saturn("yabasanshiro")))
        assertEquals(listOf("saturn_bios.bin"), EmulatorFiles.status(rootfs, roms, saturn("yabasanshiro")).single().need.files)
        assertEquals(listOf("mpr-17933.bin", "sega_101.bin"), EmulatorFiles.status(rootfs, roms, saturn("mednafen_saturn")).single().need.files)
        val zeros = "bf619eac0cdf3f68d496ea9344137e8b"
        assertTrue(RetroArchCores.heldAs(File(roms, "saturn/bios"), "mpr-17933.bin", mapOf("mpr-17933.bin" to setOf(zeros))))
        assertFalse(RetroArchCores.heldAs(File(roms, "saturn/bios"), "sega_101.bin", mapOf("mpr-17933.bin" to setOf(zeros))))
    }
}
