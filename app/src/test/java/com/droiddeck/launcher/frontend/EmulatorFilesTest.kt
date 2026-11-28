package com.droiddeck.launcher.frontend

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorFilesTest {
    private val rootfs: File = Files.createTempDirectory("files-rootfs").toFile()
    private val roms: File = Files.createTempDirectory("files-roms").toFile()

    private fun link(id: String, appKey: String, own: String? = null): EmulatorLinks.Link {
        val profile = EmulatorProfiles.of(id)!!
        return EmulatorLinks.Link(id, profile.name, profile.system, profile.folders, profile.exts, appKey, "/usr/local/bin/droiddeck-flatpak-run",
            listOf(appKey.substringAfter(':')), profile.romArgs, null, own ?: profile.config, profile.needs, own ?: profile.data)
    }

    private val ryujinx = link("ryujinx", "flatpak:io.github.ryubing.Ryujinx")
    private val eden = link("eden", "flatpak:dev.eden_emu.eden")
    private val ryujinxSystem = "root/.var/app/io.github.ryubing.Ryujinx/config/Ryujinx/system"
    private val edenKeys = "root/.var/app/dev.eden_emu.eden/data/eden/keys"

    private fun bios(folder: String, name: String, text: String) = File(roms, "$folder/$name").apply { parentFile!!.mkdirs(); writeText(text) }

    @Test fun switchKeysGoWhereRyujinxAndEdenReadThem() {
        bios("Switch/bios", "prod.keys", "prod")
        bios("Switch/bios", "title.keys", "title")
        val done = EmulatorFiles.place(rootfs, roms, listOf(ryujinx, eden), cemu = false)
        assertEquals(listOf("Ryujinx: prod.keys, title.keys", "Eden: prod.keys, title.keys"), done)
        assertEquals("prod", File(rootfs, "$ryujinxSystem/prod.keys").readText())
        assertEquals("title", File(rootfs, "$edenKeys/title.keys").readText())
        assertEquals(listOf("prod.keys", "title.keys"), File(rootfs, edenKeys).list()!!.sorted())
    }

    @Test fun keysThatAreTheSameAreLeftAndOnesThatDifferAreReplaced() {
        bios("switch/bios", "prod.keys", "prod")
        EmulatorFiles.place(rootfs, roms, listOf(ryujinx), cemu = false)
        val placed = File(rootfs, "$ryujinxSystem/prod.keys")
        placed.setLastModified(1_000_000_000_000)
        assertEquals(emptyList<String>(), EmulatorFiles.place(rootfs, roms, listOf(ryujinx), cemu = false))
        assertEquals(1_000_000_000_000, placed.lastModified())

        bios("switch/bios", "prod.keys", "newer")
        assertEquals(listOf("Ryujinx: prod.keys"), EmulatorFiles.place(rootfs, roms, listOf(ryujinx), cemu = false))
        assertEquals("newer", placed.readText())
    }

    @Test fun titleKeysAloneAreNotPlaced() {
        bios("switch/bios", "title.keys", "title")
        assertEquals(emptyList<String>(), EmulatorFiles.place(rootfs, roms, listOf(ryujinx), cemu = false))
        assertFalse(File(rootfs, ryujinxSystem).exists())
    }

    @Test fun eachForkOfEdenGetsItsOwnFolderAndOnlyTheEmulatorAskedForIsServed() {
        bios("switch/bios", "prod.keys", "prod")
        val citron = link("eden", "flatpak:org.citron_emu.citron", own = "citron")
        assertEquals(listOf("Eden: prod.keys"), EmulatorFiles.place(rootfs, roms, listOf(ryujinx, citron), cemu = false, only = "eden"))
        assertTrue(File(rootfs, "root/.var/app/org.citron_emu.citron/data/citron/keys/prod.keys").isFile)
        assertFalse(File(rootfs, ryujinxSystem).exists())
    }

    @Test fun cemuTakesItsKeysTxtOnceItIsInstalled() {
        bios("wiiu/bios", "keys.txt", "abc # game")
        assertEquals(emptyList<String>(), EmulatorFiles.place(rootfs, roms, emptyList(), cemu = false))
        assertEquals(listOf("Cemu: keys.txt"), EmulatorFiles.place(rootfs, roms, emptyList(), cemu = true))
        assertEquals("abc # game", File(rootfs, "root/.local/share/Cemu/keys.txt").readText())
    }

    private val ryujinxFirmware = "root/.var/app/io.github.ryubing.Ryujinx/config/Ryujinx/bis/system/Contents/registered"
    private val edenFirmware = "root/.var/app/dev.eden_emu.eden/data/eden/nand/system/Contents/registered"
    private val nca = "0123456789abcdef0123456789abcdef"
    private val meta = "fedcba9876543210fedcba9876543210"

    private fun zip(file: File, vararg entries: Pair<String, String>) {
        file.parentFile!!.mkdirs()
        java.util.zip.ZipOutputStream(file.outputStream()).use { z ->
            entries.forEach { (name, text) -> z.putNextEntry(java.util.zip.ZipEntry(name)); z.write(text.toByteArray()); z.closeEntry() }
        }
    }

    @Test fun firmwareIsUnpackedTheWayEachEmulatorKeepsIt() {
        bios("switch/bios", "prod.keys", "prod")
        zip(File(roms, "switch/bios/Switch Firmware.zip"), "$nca.nca" to "a", "$meta.cnmt.nca" to "m", "sub/../evil.nca" to "x", "readme.txt" to "r")
        File(rootfs, ryujinxFirmware).mkdirs()
        val done = EmulatorFiles.place(rootfs, roms, listOf(ryujinx, eden), cemu = false)
        assertEquals(listOf("Ryujinx: prod.keys, firmware (2 NCAs)", "Eden: prod.keys, firmware (2 NCAs)"), done)
        assertEquals("a", File(rootfs, "$ryujinxFirmware/$nca.nca/00").readText())
        assertEquals("m", File(rootfs, "$ryujinxFirmware/$meta.nca/00").readText())
        assertEquals(listOf("$nca.nca", "$meta.cnmt.nca"), File(rootfs, edenFirmware).list()!!.sorted())
        assertEquals("a", File(rootfs, "$edenFirmware/$nca.nca").readText())
        assertEquals(listOf("registered"), File(rootfs, "$ryujinxFirmware/..").list()!!.toList())
    }

    @Test fun firmwareAlreadyInstalledIsLeftAlone() {
        zip(File(roms, "switch/bios/Switch Firmware.zip"), "$nca.nca" to "a")
        File(rootfs, "$ryujinxFirmware/old.nca/00").apply { parentFile!!.mkdirs(); writeText("old") }
        assertEquals(emptyList<String>(), EmulatorFiles.place(rootfs, roms, listOf(ryujinx), cemu = false))
        assertEquals(listOf("old.nca"), File(rootfs, ryujinxFirmware).list()!!.toList())
    }

    @Test fun onlyAZipThatHoldsAnNcaIsFirmware() {
        zip(File(roms, "switch/bios/a.zip"), "readme.txt" to "r")
        assertNull(EmulatorFiles.firmwareZip(EmulatorFiles.held(roms, listOf("switch"))))
        zip(File(roms, "switch/bios/b.zip"), "fw/$nca.nca/00" to "a")
        assertEquals("b.zip", EmulatorFiles.firmwareZip(EmulatorFiles.held(roms, listOf("switch")))?.name)
        zip(File(roms, "switch/bios/c firmware.zip"), "$nca.nca" to "a")
        assertEquals("c firmware.zip", EmulatorFiles.firmwareZip(EmulatorFiles.held(roms, listOf("switch")))?.name)
        assertEquals("$nca.nca", EmulatorFiles.ncaName("fw/$nca.nca/00"))
        assertEquals("$meta.cnmt.nca", EmulatorFiles.ncaName("$meta.cnmt.nca"))
        assertNull(EmulatorFiles.ncaName("00"))
        assertNull(EmulatorFiles.ncaName("../x.nca"))
    }

    @Test fun whatReadsItsOwnFoldersIsKnown() {
        assertTrue(EmulatorFiles.handles("cemu"))
        assertFalse(EmulatorFiles.handles("duckstation"))
    }
}
