package com.droiddeck.launcher.stores.romm

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RommSavesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun layout(path: String, emulator: String, rootfs: File = File("/rootfs"), roms: File? = File("/roms")) =
        RommSaves.layout(rootfs, roms, RommInstalls.Entry("1", path, emulator))

    private fun duckStation(home: String, cards: String?): File {
        val rootfs = tmp.newFolder()
        File(rootfs, home).mkdirs()
        File(rootfs, "$home/settings.ini").writeText("[Main]\nCard1Type = PerGameFileTitle\n\n" + (cards?.let { "[MemoryCards]\nCard1Type = $it\nCard2Type = None\n\n" } ?: "") + "[GPU]\nRenderer = Vulkan\n")
        return rootfs
    }

    @Test fun aRetroArchGamesSavesAreTheFilesNamedAfterIt() {
        val game = layout("snes/Game.sfc", "retroarch")!!
        assertEquals(File("/rootfs/root/.config/retroarch"), game.root)
        assertEquals(listOf("saves", "states"), game.folders)
        assertEquals("retroarch", game.emulator)
        for (name in listOf("saves/Game.srm", "saves/Game.rtc")) assertEquals(name, "saves", game.kind(name))
        for (name in listOf("states/Game.state", "states/Game.state3", "states/Game.state.auto")) assertEquals(name, "states", game.kind(name))
        assertEquals("states/Game.state3", game.local("states", "Game.state3"))
    }

    @Test fun retroArchWithItsSavesMovedElsewhereIsNotSynced() {
        fun with(cfg: String): File = tmp.newFolder().also { File(it, "root/.config/retroarch").mkdirs(); File(it, "root/.config/retroarch/retroarch.cfg").writeText(cfg) }
        val kept = "savefile_directory = \"~/.config/retroarch/saves\"\nsavestate_directory = \"default\"\nsort_savefiles_enable = \"false\"\n"
        assertEquals(listOf("saves", "states"), layout("snes/Game.sfc", "retroarch", with(kept))!!.folders)
        assertNull(layout("snes/Game.sfc", "retroarch", with("savefile_directory = \"/root/ROMs/saves\"\n")))
        assertNull(layout("snes/Game.sfc", "retroarch", with(kept + "savefiles_in_content_dir = \"true\"\n")))
        assertNull(layout("snes/Game.sfc", "retroarch", with(kept + "sort_savestates_by_content_enable = \"true\"\n")))
    }

    @Test fun anotherGamesFilesAreLeftAlone() {
        val game = layout("snes/Game.sfc", "retroarch")!!
        val others = listOf(
            "saves/Game 2.srm", "saves/Game.v2.srm", "saves/Gamer.srm", "saves/sub/Game.srm", "states/Game.state.png", "states/Game.srm",
            "thumbnails/Game.srm", "saves/Game.", "saves/Game", "Game.srm",
        )
        for (name in others) assertNull(name, game.kind(name))
    }

    @Test fun theNameComesFromTheFileTheEmulatorOpens() {
        assertEquals("Game (USA)", RommSaves.base(RommInstalls.Entry("1", "snes/Game (USA).zip", "retroarch")))
        assertEquals("Game", RommSaves.base(RommInstalls.Entry("1", "psx/Game/Game.m3u", "retroarch", "psx/Game")))
        assertEquals("saves", layout("snes/Game (USA).zip", "retroarch")!!.kind("saves/Game (USA).srm"))
    }

    @Test fun duckStationKeepsACardPerGameFileOnceItIsSetTo() {
        val rootfs = duckStation("root/.config/duckstation", "PerGameFileTitle")
        val game = layout("psx/Game (USA).chd", "duckstation", rootfs)!!
        assertEquals(File(rootfs, "root/.config/duckstation"), game.root)
        assertEquals(listOf("memcards"), game.folders)
        assertEquals(listOf("saves"), game.kinds)
        assertEquals("saves", game.kind("memcards/Game (USA)_1.mcd"))
        assertEquals("saves", game.kind("memcards/Game (USA)_2.mcd"))
        assertEquals("memcards/Game (USA)_1.mcd", game.local("saves", "Game (USA)_1.mcd"))
        for (name in listOf("memcards/shared_card_1.mcd", "memcards/Game (USA) 2_1.mcd", "memcards/Game (USA)_3.mcd", "savestates/Game (USA)_1.sav", "Game (USA)_1.mcd")) {
            assertNull(name, game.kind(name))
        }
        val legacy = duckStation("root/.local/share/duckstation", "PerGameFileTitle")
        assertEquals(File(legacy, "root/.local/share/duckstation"), layout("psx/Game.chd", "duckstation", legacy)!!.root)
    }

    private fun psx(serial: String?) = RommInstalls.Entry(
        "1", "psx/Game (USA).chd", "duckstation",
        item = com.droiddeck.launcher.stores.CatalogItem(com.droiddeck.launcher.stores.Store.ROMM, "1", "Game", null,
            extra = serial?.let { mapOf(RommCatalog.TITLE_ID to it) }.orEmpty()),
    )

    @Test fun duckStationStatesAreNamedByTheDiscsSerial() {
        val rootfs = duckStation("root/.config/duckstation", "PerGameFileTitle")
        val game = RommSaves.layout(rootfs, File("/roms"), psx("SCUS-94163"))!!
        assertEquals(listOf("memcards", "savestates"), game.folders)
        assertEquals(listOf("saves", "states"), game.kinds)
        assertEquals("saves", game.kind("memcards/Game (USA)_1.mcd"))
        for (name in listOf("savestates/SCUS-94163_1.sav", "savestates/SCUS-94163_10.sav", "savestates/SCUS-94163_resume.sav")) {
            assertEquals(name, "states", game.kind(name))
        }
        for (name in listOf("savestates/SCUS-94163_11.sav", "savestates/SCUS-94164_1.sav", "savestates/Game (USA)_1.sav", "savestates/resume.sav",
            "savestates/savestate_1.sav", "memcards/SCUS-94163_1.sav")) assertNull(name, game.kind(name))
        assertEquals("savestates/SCUS-94163_2.sav", game.local("states", "SCUS-94163_2.sav"))
        assertEquals(listOf("saves"), RommSaves.layout(rootfs, File("/roms"), psx(null))!!.kinds)
        assertEquals(listOf("saves"), RommSaves.layout(rootfs, File("/roms"), psx("SCUS94163"))!!.kinds)
    }

    @Test fun duckStationOnASharedCardStillSyncsItsStates() {
        val game = RommSaves.layout(duckStation("root/.config/duckstation", "Shared"), File("/roms"), psx("scus-94163"))!!
        assertEquals(listOf("savestates"), game.folders)
        assertEquals(listOf("states"), game.kinds)
        assertNull(game.kind("memcards/shared_card_1.mcd"))
        assertEquals("states", game.kind("savestates/SCUS-94163_1.sav"))
    }

    @Test fun duckStationOnASharedCardOrNotSetUpYetIsNotSynced() {
        assertNull(layout("psx/Game.chd", "duckstation", duckStation("root/.config/duckstation", "Shared")))
        assertNull(layout("psx/Game.chd", "duckstation", duckStation("root/.config/duckstation", "PerGameTitle")))
        assertNull(layout("psx/Game.chd", "duckstation", duckStation("root/.config/duckstation", null)))
        assertNull(layout("psx/Game.chd", "duckstation", tmp.newFolder()))
    }

    @Test fun melonDsKeepsSavesAndStatesBesideTheGame() {
        val game = layout("nds/Europe/Game.nds", "melonds")!!
        assertEquals(File("/roms/nds/Europe"), game.root)
        assertNull(game.folders)
        assertEquals("melonds", game.emulator)
        assertEquals("saves", game.kind("Game.sav"))
        assertEquals("states", game.kind("Game.ml1"))
        assertEquals("states", game.kind("Game.ml8"))
        assertEquals("Game.ml3", game.local("states", "Game.ml3"))
        for (name in listOf("Game.nds", "Game.ml9", "Game 2.sav", "Other/Game.sav", "Game.sav.bak")) assertNull(name, game.kind(name))
        assertNull(layout("nds/Game.nds", "melonds", roms = null))
    }

    private fun psp(extra: Map<String, String>) = RommSaves.layout(
        File("/rootfs"), File("/roms"),
        RommInstalls.Entry("1", "psp/Game.iso", "ppsspp", item = com.droiddeck.launcher.stores.CatalogItem(com.droiddeck.launcher.stores.Store.ROMM, "1", "Game", null, extra = extra)),
    )

    @Test fun ppssppKeepsASaveFolderPerSaveNamedByTheGamesId() {
        val game = psp(mapOf(RommCatalog.TITLE_ID to "ULUS-10336"))!!
        assertEquals(File("/rootfs/root/.config/ppsspp/PSP"), game.root)
        assertEquals(listOf(".droiddeck-saves", "PPSSPP_STATE"), game.folders)
        assertEquals("ppsspp", game.emulator)
        assertEquals(File("/rootfs/root/.config/ppsspp/PSP/SAVEDATA"), game.packed!!.source)
        assertEquals("ULUS10336", game.packed!!.prefix)
        for (name in listOf(".droiddeck-saves/ULUS10336DATA00.zip", ".droiddeck-saves/ULUS10336.zip")) assertEquals(name, "saves", game.kind(name))
        assertEquals("states", game.kind("PPSSPP_STATE/ULUS10336_1.00_0.ppst"))
        for (name in listOf(".droiddeck-saves/ULES00151DATA00.zip", "SAVEDATA/ULUS10336DATA00/PARAM.SFO", "PPSSPP_STATE/ULUS10336_1.00_0.jpg", "PPSSPP_STATE/ULES00151_1.00_0.ppst"))
            assertNull(name, game.kind(name))
        assertEquals(".droiddeck-saves/ULUS10336DATA00.zip", game.local("saves", "ULUS10336DATA00.zip"))
    }

    @Test fun ppssppSavesGoByTheNameRommGivesThemWhenItKnowsOne() {
        val named = psp(mapOf(RommCatalog.TITLE_ID to "NPUH10047", RommCatalog.SAVE_TARGET to "ULUS10041", RommCatalog.SAVE_LAYOUT to "folder-prefix"))!!
        assertEquals("saves", named.kind(".droiddeck-saves/ULUS10041SLOT1.zip"))
        assertNull(named.kind(".droiddeck-saves/NPUH10047SLOT1.zip"))
        assertEquals("states", named.kind("PPSSPP_STATE/NPUH10047_1.00_0.ppst"))
        val other = psp(mapOf(RommCatalog.TITLE_ID to "NPUH10047", RommCatalog.SAVE_TARGET to "something.bin", RommCatalog.SAVE_LAYOUT to "file-exact"))!!
        assertEquals("NPUH10047", other.packed!!.prefix)
        assertNull(psp(emptyMap()))
        assertNull(psp(mapOf(RommCatalog.TITLE_ID to "12")))
    }

    private fun ryujinxLink(appKey: String) = com.droiddeck.launcher.frontend.EmulatorLinks.Link(
        "ryujinx", "Ryujinx", "Switch", listOf("switch"), setOf("nsp", "xci"), appKey, "/usr/local/bin/droiddeck-flatpak-run",
        emptyList(), listOf("--fullscreen"), null, config = "Ryujinx",
    )

    @After fun unlink() = com.droiddeck.launcher.frontend.EmulatorLinks.replace(emptyList())

    private fun switchEntry(extra: Map<String, String>) =
        RommInstalls.Entry("1", "switch/Game.xci", "ryujinx", item = com.droiddeck.launcher.stores.CatalogItem(com.droiddeck.launcher.stores.Store.ROMM, "1", "Game", null, extra = extra))

    private fun switch(rootfs: File, extra: Map<String, String>) =
        RommSaves.layout(rootfs, File("/roms"), switchEntry(extra), config = { RommSaves.configFolder(rootfs, it) })

    @Test fun ryujinxSyncsAZipPerSaveNamedByTheGamesTitleIdInTheFolderItsInstallUses() {
        val rootfs = tmp.newFolder()
        val id = mapOf(RommCatalog.TITLE_ID to "0100f2c0115b6000")
        assertNull(switch(rootfs, id))
        com.droiddeck.launcher.frontend.EmulatorLinks.replace(listOf(ryujinxLink("flatpak:io.github.ryubing.Ryujinx")))
        val flatpak = File(rootfs, "root/.var/app/io.github.ryubing.Ryujinx/config/Ryujinx")
        val game = switch(rootfs, id)!!
        assertEquals("ryujinx", game.emulator)
        assertEquals(File(flatpak, "bis/user"), game.root)
        assertEquals(listOf(".droiddeck-saves"), game.folders)
        assertEquals(listOf("saves"), game.kinds)
        assertEquals(File(flatpak, "bis/user/save"), game.packed!!.source)
        assertEquals("0100F2C0115B6000", game.packed!!.prefix)
        for (name in listOf(".droiddeck-saves/0100F2C0115B6000-account.zip", ".droiddeck-saves/0100F2C0115B6000-device.zip")) assertEquals(name, "saves", game.kind(name))
        for (name in listOf(".droiddeck-saves/0100F2C0115B6000.zip", ".droiddeck-saves/01006F8002326000-account.zip", "save/0000000000000001/0/progress.bin"))
            assertNull(name, game.kind(name))

        com.droiddeck.launcher.frontend.EmulatorLinks.replace(listOf(ryujinxLink("appimage:ryujinx")))
        assertEquals(File(rootfs, "root/.config/Ryujinx/bis/user"), switch(rootfs, id)!!.root)
    }

    @Test fun ryujinxNeedsTheTitleIdRommReadFromTheGame() {
        com.droiddeck.launcher.frontend.EmulatorLinks.replace(listOf(ryujinxLink("appimage:ryujinx")))
        val rootfs = tmp.newFolder()
        for (extra in listOf(emptyMap(), mapOf(RommCatalog.TITLE_ID to "ULUS10336"), mapOf(RommCatalog.TITLE_ID to "0100F2C0115B60"))) {
            assertNull(extra.toString(), switch(rootfs, extra))
            assertTrue(extra.toString(), RommSaves.lacksTitleId(switchEntry(extra)))
        }
        assertFalse(RommSaves.lacksTitleId(switchEntry(mapOf(RommCatalog.TITLE_ID to "0100F2C0115B6000"))))
        assertFalse(RommSaves.lacksTitleId(RommInstalls.Entry("1", "nds/Game.nds", "melonds")))
    }

    @Test fun aGameForALinkedEmulatorWaitsUntilTheInstalledAppsAreRead() {
        com.droiddeck.launcher.frontend.EmulatorLinks.loaded = false
        assertTrue(RommSaves.linkUnknown(switchEntry(emptyMap())))
        assertFalse(RommSaves.linkUnknown(RommInstalls.Entry("1", "psp/Game.iso", "ppsspp")))
        com.droiddeck.launcher.frontend.EmulatorLinks.replace(emptyList())
        assertFalse(RommSaves.linkUnknown(switchEntry(emptyMap())))
    }

    private fun rpcs3Link(appKey: String) = com.droiddeck.launcher.frontend.EmulatorLinks.Link(
        com.droiddeck.launcher.frontend.EmulatorProfiles.RPCS3, "RPCS3", "PS3", listOf("ps3"), setOf("iso"), appKey, "/usr/local/bin/droiddeck-flatpak-run",
        emptyList(), listOf("--no-gui"), null, config = "rpcs3",
    )

    private fun ps3Entry(runner: String, extra: Map<String, String> = mapOf(RommCatalog.TITLE_ID to "BLUS30443")) =
        RommInstalls.Entry("1", "ps3/Game.iso", runner, item = com.droiddeck.launcher.stores.CatalogItem(com.droiddeck.launcher.stores.Store.ROMM, "1", "Game", null, extra = extra))

    private fun ps3(rootfs: File, runner: String, extra: Map<String, String> = mapOf(RommCatalog.TITLE_ID to "BLUS30443")) =
        RommSaves.layout(rootfs, File("/roms"), ps3Entry(runner, extra), config = { RommSaves.configFolder(rootfs, it) })

    @Test fun rpcs3SyncsTheGamesSaveFoldersAsZipsAndItsStatesInTheFolderEachInstallUses() {
        val rootfs = tmp.newFolder()
        val bundled = File(rootfs, "root/.config/rpcs3")
        val game = ps3(rootfs, "rpcs3")!!
        assertEquals("rpcs3", game.emulator)
        assertEquals(bundled, game.root)
        assertEquals(listOf("dev_hdd0/home/00000001/.droiddeck-saves", "savestates/BLUS30443"), game.folders)
        assertEquals(listOf("saves", "states"), game.kinds)
        assertEquals(File(bundled, "dev_hdd0/home/00000001/savedata"), game.packed!!.source)
        assertEquals("BLUS30443", game.packed!!.prefix)
        for (name in listOf("BLUS30443-AUTOSAVE.zip", "BLUS30443GAMEDATA.zip", "BLUS30443_SAVE01.zip")) assertEquals(name, "saves", game.kind("dev_hdd0/home/00000001/.droiddeck-saves/$name"))
        for (name in listOf("BLUS30443_1_0.SAVESTAT", "BLUS30443_1_3.SAVESTAT.zst", "BLUS30443_2_12.SAVESTAT.gz")) assertEquals(name, "states", game.kind("savestates/BLUS30443/$name"))
        for (name in listOf(
            "dev_hdd0/home/00000001/.droiddeck-saves/BLES00229-AUTOSAVE.zip", "dev_hdd0/home/00000001/savedata/BLUS30443-AUTOSAVE/PARAM.SFO",
            "savestates/BLUS30443/used_BLUS30443_1_0.SAVESTAT", "savestates/BLUS30443/BLUS30443_1_0.SAVESTAT.png", "savestates/BLES00229/BLES00229_1_0.SAVESTAT",
        )) assertNull(name, game.kind(name))

        assertEquals("with no link the bundled RPCS3 plays the game", bundled, ps3(rootfs, com.droiddeck.launcher.frontend.EmulatorProfiles.RPCS3)!!.root)
        com.droiddeck.launcher.frontend.EmulatorLinks.replace(listOf(rpcs3Link("flatpak:net.rpcs3.RPCS3")))
        val flatpak = File(rootfs, "root/.var/app/net.rpcs3.RPCS3/config/rpcs3")
        val linked = ps3(rootfs, com.droiddeck.launcher.frontend.EmulatorProfiles.RPCS3)!!
        assertEquals("rpcs3", linked.emulator)
        assertEquals(flatpak, linked.root)
        assertEquals(File(flatpak, "dev_hdd0/home/00000001/savedata"), linked.packed!!.source)
        com.droiddeck.launcher.frontend.EmulatorLinks.replace(listOf(rpcs3Link("appimage:rpcs3")))
        assertEquals(bundled, ps3(rootfs, com.droiddeck.launcher.frontend.EmulatorProfiles.RPCS3)!!.root)
    }

    @Test fun rpcs3SavesAreTheActiveUsersWhereverVfsPutsDevHdd0() {
        val rootfs = tmp.newFolder()
        val config = File(rootfs, "root/.config/rpcs3").apply { mkdirs() }
        File(config, "GuiConfigs").mkdirs()
        File(config, "GuiConfigs/persistent_settings.dat").writeText("[SaveData]\nnotes=@Variant(x)\n\n[Users]\nactive_user=00000002\n")
        assertEquals(listOf("dev_hdd0/home/00000002/.droiddeck-saves", "savestates/BLUS30443"), ps3(rootfs, "rpcs3")!!.folders)

        File(config, "vfs.yml").writeText("\$(EmulatorDir): \"\"\n/dev_hdd0/: /root/ps3/\n/games/: /root/ROMs/ps3/\n/dev_usb***:\n  /dev_usb000:\n    Path: \"\"\n")
        val moved = ps3(rootfs, "rpcs3")!!
        assertEquals(File(rootfs, "root"), moved.root)
        assertEquals(listOf("ps3/home/00000002/.droiddeck-saves", ".config/rpcs3/savestates/BLUS30443"), moved.folders)
        assertEquals(File(rootfs, "root/ps3/home/00000002/savedata"), moved.packed!!.source)

        File(config, "vfs.yml").writeText("\$(EmulatorDir): /root/emu/\n/dev_hdd0/: \$(EmulatorDir)dev_hdd0/\n")
        assertEquals(File(rootfs, "root/emu/dev_hdd0/home/00000002/savedata"), ps3(rootfs, "rpcs3")!!.packed!!.source)
        File(config, "vfs.yml").writeText("/dev_hdd0/: hdd0/\n")
        assertNull("a path RPCS3 reads from where it was started is not synced", ps3(rootfs, "rpcs3"))

        File(config, "vfs.yml").delete()
        for (user in listOf("2", "0000000A", "00000000", "")) {
            File(config, "GuiConfigs/persistent_settings.dat").writeText("[Users]\nactive_user=$user\n")
            assertEquals(user, File(config, "dev_hdd0/home/00000001/savedata"), ps3(rootfs, "rpcs3")!!.packed!!.source)
        }
    }

    @Test fun rpcs3NeedsTheSerialRommReadFromTheGame() {
        val rootfs = tmp.newFolder()
        for (extra in listOf(emptyMap(), mapOf(RommCatalog.TITLE_ID to "BLUS3044"), mapOf(RommCatalog.TITLE_ID to "0100F2C0115B6000"))) {
            assertNull(extra.toString(), ps3(rootfs, "rpcs3", extra))
            assertTrue(extra.toString(), RommSaves.lacksTitleId(ps3Entry("rpcs3", extra)))
        }
        assertEquals("the server's serial with a dash is the same id", "BLUS30443", ps3(rootfs, "rpcs3", mapOf(RommCatalog.TITLE_ID to "blus-30443"))!!.packed!!.prefix)
        assertFalse(RommSaves.lacksTitleId(ps3Entry("rpcs3")))
    }

    @Test fun otherEmulatorsAreNotSynced() {
        for (emulator in listOf("dolphin", "armsx2", "ppsspp", "cemu", "rpcs3")) assertNull(emulator, layout("x/Game.iso", emulator))
    }
}
