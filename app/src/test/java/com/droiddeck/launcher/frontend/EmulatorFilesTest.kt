package com.droiddeck.launcher.frontend

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        val play = Library.SystemPlay("segacd", "Sega CD", listOf(Library.Runner("retroarch:genesis_plus_gx", "retroarch", setOf("cue"), "genesis_plus_gx")), "retroarch:genesis_plus_gx")
        val snes = Library.SystemPlay("snes", "SNES", listOf(Library.Runner("retroarch:snes9x", "retroarch", setOf("sfc"), "snes9x")), "retroarch:snes9x")
        val e = Library.Emulator("retroarch", "RetroArch", "many systems", "", true, emptyList(), plays = listOf(snes, play))
        put(roms, "megacd/bios/bios_CD_E.bin")
        assertEquals(listOf(Triple("Sega CD", true, false)), states(e))
        assertEquals("megacd/bios", EmulatorFiles.status(rootfs, roms, e).single().folder)
    }

    @Test fun aSaturnBiosUnderAnyNameIsFoundByItsChecksum() {
        fun saturn(core: String) = Library.Emulator("retroarch", "RetroArch", "many systems", "", true, emptyList(), plays = listOf(
            Library.SystemPlay("saturn", "Saturn", listOf(Library.Runner("retroarch:$core", "retroarch", setOf("cue"), core)), "retroarch:$core")))
        File(roms, "saturn/bios").mkdirs()
        File(roms, "saturn/bios/Sega Saturn BIOS (EUR).bin").writeBytes(ByteArray(512))
        assertEquals(listOf(Triple("Saturn", false, false)), states(saturn("mednafen_saturn")))
        assertEquals(listOf("mpr-17933.bin", "sega_101.bin"), EmulatorFiles.status(rootfs, roms, saturn("mednafen_saturn")).single().need.files)
        val zeros = "bf619eac0cdf3f68d496ea9344137e8b"
        assertTrue(RetroArchCores.heldAs(File(roms, "saturn/bios"), "mpr-17933.bin", mapOf("mpr-17933.bin" to setOf(zeros))))
        assertFalse(RetroArchCores.heldAs(File(roms, "saturn/bios"), "sega_101.bin", mapOf("mpr-17933.bin" to setOf(zeros))))
    }

    @Test fun duckStationAndArmsx2FindTheirBiosByItsSizeInTheBiosFolder() {
        val duck = Library.Emulator("duckstation", "DuckStation", "PS1", "", true, emptyList())
        val armsx2 = Library.Emulator("armsx2", "ARMSX2", "PS2", "", true, emptyList())
        assertEquals(listOf(Triple("PS1", false, false)), states(duck))
        put(roms, "psx/bios/readme.txt")
        File(roms, "psx/bios/whatever.bin").writeBytes(ByteArray(512 shl 10))
        assertEquals(listOf(Triple("PS1", true, false)), states(duck))
        assertEquals("psx/bios", EmulatorFiles.status(rootfs, roms, duck).single().folder)
        File(roms, "ps2/bios").mkdirs()
        File(roms, "ps2/bios/small.bin").writeBytes(ByteArray(512 shl 10))
        assertEquals(listOf(Triple("PS2", false, false)), states(armsx2))
        File(roms, "ps2/bios/scph39001.bin").writeBytes(ByteArray(4 shl 20))
        assertEquals(listOf(Triple("PS2", true, false)), states(armsx2))
    }

    @Test fun fmsxNeedsEachOfItsTwoFilesAndAPickedOneTakesItsName() {
        val msx = Library.SystemPlay("msx", "MSX", listOf(Library.Runner("retroarch:fmsx", "retroarch", setOf("rom"), "fmsx")), "retroarch:fmsx")
        val e = Library.Emulator("retroarch", "RetroArch", "many systems", "", true, emptyList(), plays = listOf(msx))
        assertEquals(listOf(listOf("MSX2.ROM"), listOf("MSX2EXT.ROM")), EmulatorFiles.needs(e).map { it.files })
        put(roms, "msx/bios/MSX2.ROM")
        assertEquals(listOf(Triple("MSX", true, false), Triple("MSX", false, false)), states(e))
        val ext = EmulatorFiles.status(rootfs, roms, e)[1]
        val picked = File(Files.createTempDirectory("pick").toFile(), "8235-20ext.rom").apply { writeBytes(ByteArray(16 shl 10)) }
        assertEquals("MSX2EXT.ROM", EmulatorFiles.place(roms, ext, picked).name)
        assertEquals(listOf(true, true), EmulatorFiles.status(rootfs, roms, e).map { it.found })
    }

    @Test fun fbneoLooksForNeoGeoZipBesideTheGames() {
        val neo = Library.SystemPlay("neogeomvs", "Neo Geo", listOf(Library.Runner("retroarch:fbneo", "retroarch", setOf("zip"), "fbneo")), "retroarch:fbneo")
        val e = Library.Emulator("retroarch", "RetroArch", "many systems", "", true, emptyList(), plays = listOf(neo))
        File(roms, "neogeomvs").mkdirs()
        val st = EmulatorFiles.status(rootfs, roms, e).single()
        assertEquals(listOf("neogeomvs", "false"), listOf(st.folder, st.found.toString()))
        put(roms, "neogeomvs/NeoGeo.zip")
        assertTrue(EmulatorFiles.status(rootfs, roms, e).single().found)
    }

    @Test fun neoGeoZipCountsInWhicheverOfTheSystemsFoldersHoldsIt() {
        val arcade = Library.SystemPlay("arcade", "Arcade", listOf(Library.Runner("retroarch:fbneo", "retroarch", setOf("zip"), "fbneo")), "retroarch:fbneo")
        val e = Library.Emulator("retroarch", "RetroArch", "many systems", "", true, emptyList(), plays = listOf(arcade))
        File(roms, "arcade").mkdirs()
        put(roms, "fbneo/neogeo.zip")
        val st = EmulatorFiles.status(rootfs, roms, e).single()
        assertEquals(listOf("fbneo", "true"), listOf(st.folder, st.found.toString()))
    }

    @Test fun aFolderPickedForSeveralFilesGivesEachMissingOneItsOwnByName() {
        val play = Library.SystemPlay("segacd", "Sega CD", listOf(Library.Runner("retroarch:genesis_plus_gx", "retroarch", setOf("cue"), "genesis_plus_gx")), "retroarch:genesis_plus_gx")
        val msx = Library.SystemPlay("msx", "MSX", listOf(Library.Runner("retroarch:fmsx", "retroarch", setOf("rom"), "fmsx")), "retroarch:fmsx")
        val e = Library.Emulator("retroarch", "RetroArch", "many systems", "", true, emptyList(), plays = listOf(play, msx))
        val pack = Files.createTempDirectory("pack").toFile()
        File(pack, "Sega/bios_CD_U.bin").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64)) }
        File(pack, "MSX2.ROM").writeBytes(ByteArray(32))
        File(pack, "unrelated.bin").writeBytes(ByteArray(32))
        assertEquals(2, EmulatorFiles.placeFrom(roms, EmulatorFiles.status(rootfs, roms, e), pack))
        assertTrue(File(roms, "segacd/bios/bios_CD_U.bin").isFile)
        assertTrue(File(roms, "msx/bios/MSX2.ROM").isFile)
        assertEquals(listOf(true, true, false), EmulatorFiles.status(rootfs, roms, e).map { it.found })
    }

    @Test fun aPickedFileLandsWhereTheEmulatorLooksUnderTheNameItWants() {
        val cemu = Library.Emulator("cemu", "Cemu", "Wii U", "", true, emptyList())
        val picked = File(Files.createTempDirectory("dl").toFile(), "wiiu keys (1).txt").apply { writeText("k") }
        val out = EmulatorFiles.place(roms, EmulatorFiles.status(rootfs, roms, cemu).single(), picked)
        assertEquals(File(roms, "wiiu/bios/keys.txt"), out)
        assertTrue(EmulatorFiles.status(rootfs, roms, cemu).single().found)
        val duck = Library.Emulator("duckstation", "DuckStation", "PS1", "", true, emptyList())
        val bios = File(picked.parentFile, "SCPH-1001.BIN").apply { writeBytes(ByteArray(512 shl 10)) }
        assertEquals(File(roms, "psx/bios/SCPH-1001.BIN"), EmulatorFiles.place(roms, EmulatorFiles.status(rootfs, roms, duck).single(), bios))
        assertFalse(File(roms, "psx/bios/.SCPH-1001.BIN.part").exists())
        val keys = File(picked.parentFile, "switch-keys.txt").apply { writeText("k") }
        assertEquals(File(roms, "switch/bios/prod.keys"), EmulatorFiles.place(roms, EmulatorFiles.status(rootfs, roms, ryujinx(true)).first(), keys))
        val title = File(picked.parentFile, "title.keys").apply { writeText("k") }
        assertEquals(File(roms, "switch/bios/title.keys"), EmulatorFiles.place(roms, EmulatorFiles.status(rootfs, roms, ryujinx(true)).first(), title))
    }

    @Test fun titleKeysAloneAreNotTheKeysASwitchEmulatorNeeds() {
        put(roms, "switch/bios/title.keys")
        assertEquals(Triple("prod.keys", false, false), states(ryujinx(true)).first())
    }

    @Test fun aPickedFileThatCannotBeTheNeededOneIsRefusedAndLeavesNothingBehind() {
        val duck = Library.Emulator("duckstation", "DuckStation", "PS1", "", true, emptyList())
        val wrong = File(Files.createTempDirectory("dl").toFile(), "holiday.bin").apply { writeBytes(ByteArray(100)) }
        val refused = runCatching { EmulatorFiles.place(roms, EmulatorFiles.status(rootfs, roms, duck).single(), wrong) }.exceptionOrNull()
        assertEquals(false, (refused as? EmulatorFiles.Unfit)?.tooLarge)
        val cemu = Library.Emulator("cemu", "Cemu", "Wii U", "", true, emptyList())
        val huge = File(wrong.parentFile, "keys.txt").apply { java.io.RandomAccessFile(this, "rw").use { it.setLength((256L shl 20) + 1) } }
        val large = runCatching { EmulatorFiles.place(roms, EmulatorFiles.status(rootfs, roms, cemu).single(), huge) }.exceptionOrNull()
        assertEquals(true, (large as? EmulatorFiles.Unfit)?.tooLarge)
        assertTrue(File(roms, "psx/bios").list().isNullOrEmpty() && File(roms, "wiiu/bios").list().isNullOrEmpty())
    }

    @Test fun aBiosWithANamePerRegionIsNotSavedUnderARegionItMayNotBe() {
        val play = Library.SystemPlay("segacd", "Sega CD", listOf(Library.Runner("retroarch:genesis_plus_gx", "retroarch", setOf("cue"), "genesis_plus_gx")), "retroarch:genesis_plus_gx")
        val e = Library.Emulator("retroarch", "RetroArch", "many systems", "", true, emptyList(), plays = listOf(play))
        val downloads = Files.createTempDirectory("dl").toFile()
        fun status() = EmulatorFiles.status(rootfs, roms, e).single()
        val other = File(downloads, "eu_mcd1_9210.bin").apply { writeBytes(ByteArray(64)) }
        assertEquals(false, (runCatching { EmulatorFiles.place(roms, status(), other) }.exceptionOrNull() as? EmulatorFiles.Unfit)?.tooLarge)
        assertTrue(File(roms, "segacd/bios").list().isNullOrEmpty())
        val copy = File(downloads, "BIOS_CD_E (1).bin").apply { writeBytes(ByteArray(64)) }
        assertEquals(File(roms, "segacd/bios/bios_CD_E.bin"), EmulatorFiles.place(roms, status(), copy))
    }

    @Test fun aDumpWhoseChecksumIsNotKnownIsGivenNoRegionsName() {
        val downloads = Files.createTempDirectory("dl").toFile()
        val dump = File(downloads, "Sega Saturn BIOS (USA).bin").apply { writeBytes(ByteArray(16)) }
        assertNull(RetroArchCores.namedBySum(dump, listOf("mpr-17933.bin", "sega_101.bin")))
        assertNull(RetroArchCores.namedBySum(File(downloads, "none.bin"), listOf("mpr-17933.bin")))
    }

    @Test fun aPickedFileOfAnotherKindIsRefusedForKeysFirmwareAndDisks() {
        val downloads = Files.createTempDirectory("dl").toFile()
        fun refused(e: Library.Emulator, pick: (List<EmulatorFiles.Status>) -> EmulatorFiles.Status, file: File) =
            (runCatching { EmulatorFiles.place(roms, pick(EmulatorFiles.status(rootfs, roms, e)), file) }.exceptionOrNull() as? EmulatorFiles.Unfit)?.tooLarge
        val photo = File(downloads, "photo.bin").apply { writeBytes(ByteArray(64)) }
        assertEquals(false, refused(ryujinx(true), { it.first() }, photo))
        assertEquals(false, refused(ryujinx(true), { it.first { st -> st.need.firmware } }, photo))
        val xemu = Library.Emulator("app-x", "xemu", "Xbox", "", true, emptyList(), appKey = "flatpak:app.xemu.xemu", catalog = "xemu")
        assertEquals(false, refused(xemu, { it.first { st -> st.need.xemuKey == "hdd_path" } }, photo))
        val rpcs3 = Library.Emulator("rpcs3", "RPCS3", "PS3", "", true, emptyList())
        assertEquals(false, refused(rpcs3, { it.single() }, photo))
        val firmware = File(downloads, "Firmware 19.zip").apply { writeBytes(byteArrayOf(0x50, 0x4b, 0x03, 0x04, 0, 0)) }
        assertEquals(File(roms, "switch/bios/Firmware 19.zip"), EmulatorFiles.place(roms, EmulatorFiles.status(rootfs, roms, ryujinx(true)).first { it.need.firmware }, firmware))
        val pup = File(downloads, "ps3.pup").apply { writeBytes("SCEUF\u0000\u0000".toByteArray()) }
        assertEquals(File(roms, "ps3/bios/PS3UPDAT.PUP"), EmulatorFiles.place(roms, EmulatorFiles.status(rootfs, roms, rpcs3).single(), pup))
    }

    @Test fun aPartFileLeftByACopyThatWasCutOffGoesWithTheNextCopy() {
        val cemu = Library.Emulator("cemu", "Cemu", "Wii U", "", true, emptyList())
        val stale = put(roms, "wiiu/bios/.keys.txt.part")
        val picked = File(Files.createTempDirectory("dl").toFile(), "other name.txt").apply { writeText("k") }
        EmulatorFiles.place(roms, EmulatorFiles.status(rootfs, roms, cemu).single(), picked)
        assertFalse(stale.exists())
        assertEquals(listOf("keys.txt"), File(roms, "wiiu/bios").list()!!.toList())
    }

    @Test fun xemuIsSetToAPathItWroteInSingleQuotes() {
        val xemu = Library.Emulator("app-x", "xemu", "Xbox", "", true, emptyList(), appKey = "flatpak:app.xemu.xemu", catalog = "xemu")
        put(rootfs, "root/bios/mcpx.bin")
        File(rootfs, "root/.var/app/app.xemu.xemu/data/xemu/xemu/xemu.toml").apply { parentFile!!.mkdirs() }.writeText("[sys.files]\nbootrom_path = '/root/bios/mcpx.bin'\n")
        assertTrue(EmulatorFiles.status(rootfs, roms, xemu).first { it.need.xemuKey == "bootrom_path" }.installed)
    }
}
