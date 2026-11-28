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

/** Azahar, Flycast and the mupen64plus emulators, each linked from the Linux store as a Flatpak. */
class LinkedEmulatorSavesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun link(id: String, flatpak: String, folders: List<String>, config: String?, data: String) = EmulatorLinks.Link(
        id, id, "x", folders, setOf("x"), "flatpak:$flatpak", "/usr/local/bin/droiddeck-flatpak-run", listOf(flatpak), emptyList(), null,
        config = config, data = data,
    )

    @After fun clear() = EmulatorLinks.replace(emptyList())

    private fun entry(path: String, runner: String, extra: Map<String, String>) =
        RommInstalls.Entry("1", path, runner, item = CatalogItem(Store.ROMM, "1", "Game", null, extra = extra))

    private fun layout(rootfs: File, entry: RommInstalls.Entry) =
        RommSaves.layout(rootfs, File("/roms"), entry, { RommSaves.configFolder(rootfs, it) }, { RommSaves.dataFolder(rootfs, it) })

    @Test fun azaharSyncsTheGamesSaveFolderAndItsStates() {
        EmulatorLinks.replace(listOf(link("azahar", "org.azahar_emu.Azahar", listOf("3ds"), null, "azahar-emu")))
        val rootfs = tmp.newFolder()
        val data = File(rootfs, "root/.var/app/org.azahar_emu.Azahar/data/azahar-emu")
        val game = layout(rootfs, entry("3ds/Game.3ds", "azahar", mapOf(RommCatalog.TITLE_ID to "0004000000055D00")))!!
        assertEquals(data, game.root)
        assertEquals("azahar", game.emulator)
        assertEquals(listOf(".droiddeck-saves", "states"), game.folders)
        assertEquals("saves", game.kind(".droiddeck-saves/0004000000055D00.zip"))
        for (name in listOf("states/0004000000055D00.00.cst", "states/0004000000055D00.10.cst")) assertEquals(name, "states", game.kind(name))
        for (name in listOf("states/0004000000055D00.11.cst", "states/0004000000055E00.01.cst", "states/0004000000055D00.movie0000000000000001.01.cst")) {
            assertNull(name, game.kind(name))
        }
        val zeros = "00000000000000000000000000000000"
        assertEquals(
            mapOf("0004000000055D00" to File(data, "sdmc/Nintendo 3DS/$zeros/$zeros/title/00040000/00055d00/data")),
            game.packed!!.pick!!(),
        )
        assertTrue(RommSaves.lacksTitleId(entry("3ds/Game.3ds", "azahar", emptyMap())))
        assertNull(layout(rootfs, entry("3ds/Game.3ds", "azahar", mapOf(RommCatalog.TITLE_ID to "AXXE"))))
    }

    private fun flycast(rootfs: File, cfg: String? = null): File {
        EmulatorLinks.replace(listOf(link("flycast", "org.flycast.Flycast", listOf("dc"), "flycast", "flycast")))
        if (cfg != null) File(rootfs, "root/.var/app/org.flycast.Flycast/config/flycast/emu.cfg").apply { parentFile!!.mkdirs() }.writeText(cfg)
        return File(rootfs, "root/.var/app/org.flycast.Flycast/data/flycast")
    }

    @Test fun flycastSyncsTheGamesOwnVmuAndItsStates() {
        val rootfs = tmp.newFolder()
        val data = flycast(rootfs)
        val game = layout(rootfs, entry("dc/Sonic Adventure.chd", "flycast", mapOf(RommCatalog.TITLE_ID to "MK-51000")))!!
        assertEquals(data, game.root)
        assertNull(game.folders)
        assertEquals("saves", game.kind("MK-51000_vmu_save_A1.bin"))
        for (name in listOf("Sonic Adventure.state", "Sonic Adventure_1.state", "Sonic Adventure_99.state")) assertEquals(name, "states", game.kind(name))
        for (name in listOf("vmu_save_A1.bin", "MK-51000_vmu_save_B1.bin", "Sonic Adventure_100.state", "Sonic Adventure 2.state",
            "Sonic Adventure.state.net", "textures/Sonic Adventure.state")) assertNull(name, game.kind(name))
        assertEquals("a space in the product number is a _ in the name", "saves",
            layout(rootfs, entry("dc/Game.chd", "flycast", mapOf(RommCatalog.TITLE_ID to "T 8111N")))!!.kind("T_8111N_vmu_save_A1.bin"))
        val noId = layout(rootfs, entry("dc/Sonic Adventure.chd", "flycast", emptyMap()))!!
        assertEquals(listOf("states"), noId.kinds)
        assertFalse(RommSaves.lacksTitleId(entry("dc/Sonic Adventure.chd", "flycast", emptyMap())))
    }

    @Test fun flycastWithOneVmuForEveryGameOrFoldersOfItsOwnSyncsLess() {
        val rootfs = tmp.newFolder()
        flycast(rootfs, "[config]\nPerGameVmu = no\n")
        val game = entry("dc/Sonic Adventure.chd", "flycast", mapOf(RommCatalog.TITLE_ID to "MK-51000"))
        assertEquals(listOf("states"), layout(rootfs, game)!!.kinds)
        flycast(rootfs, "[config]\nDreamcast.SavestatePath = /root/ROMs/dc/states\n")
        assertEquals(listOf("saves"), layout(rootfs, game)!!.kinds)
        flycast(rootfs, "[config]\nDreamcast.VMUPath = /root/vmu\nDreamcast.SavestatePath = /root/states\n")
        assertNull(layout(rootfs, game))
    }

    private fun n64(md5: String? = "ff2b5a632623028b1a1a5a7e0e8ca9a5", path: String = "n64/Mario.z64", file: String = "Mario.z64", single: String = "1") =
        entry(path, "rmg", listOfNotNull(md5?.let { RommCatalog.MD5 to it }, RommCatalog.FILE to file, RommCatalog.SINGLE to single).toMap())

    @Test fun rosaliesMupenGuiSyncsTheFilesNamedWithTheRomsMd5() {
        EmulatorLinks.replace(listOf(link("rmg", "com.github.Rosalie241.RMG", listOf("n64"), "RMG", "RMG")))
        val rootfs = tmp.newFolder()
        val game = layout(rootfs, n64())!!
        assertEquals(File(rootfs, "root/.var/app/com.github.Rosalie241.RMG/data/RMG/Save"), game.root)
        assertEquals(listOf("Game", "State"), game.folders)
        assertEquals("rmg", game.emulator)
        for (name in listOf("Game/SUPER MARIO 64-FF2B5A63.eep", "Game/Mario-FF2B5A63.sra", "Game/x-FF2B5A63.fla", "Game/x-FF2B5A63.mpk")) assertEquals(name, "saves", game.kind(name))
        assertEquals("states", game.kind("State/SUPER MARIO 64-FF2B5A63.st3"))
        for (name in listOf("Game/SUPER MARIO 64-FF2B5A64.eep", "Game/SUPER MARIO 64.eep", "State/SUPER MARIO 64-FF2B5A63.eep", "Game/SUPER MARIO 64-FF2B5A63.st0")) {
            assertNull(name, game.kind(name))
        }
        for (other in listOf(n64(null), n64(path = "n64/Mario.n64"), n64(file = "Mario.zip"), n64(single = "0"))) assertNull(layout(rootfs, other))
        assertFalse(RommSaves.lacksTitleId(n64(null)))
    }

    @Test fun theFoldersAndNamesMupen64plusIsSetToAreFollowed() {
        EmulatorLinks.replace(listOf(link("simple64", "io.github.simple64.simple64", listOf("n64"), "mupen64plus", "mupen64plus")))
        val rootfs = tmp.newFolder()
        val simple = entry("n64/Mario.z64", "simple64", mapOf(RommCatalog.MD5 to "FF2B5A632623028B1A1A5A7E0E8CA9A5", RommCatalog.FILE to "Mario.z64", RommCatalog.SINGLE to "1"))
        val game = layout(rootfs, simple)!!
        assertEquals(File(rootfs, "root/.var/app/io.github.simple64.simple64/data/mupen64plus"), game.root)
        assertEquals(listOf("save"), game.folders)
        assertEquals("saves", game.kind("save/SUPER MARIO 64-FF2B5A63.eep"))
        assertEquals("states", game.kind("save/SUPER MARIO 64-FF2B5A63.st0"))
        val cfg = File(rootfs, "root/.var/app/io.github.simple64.simple64/config/mupen64plus/mupen64plus.cfg").apply { parentFile!!.mkdirs() }
        cfg.writeText("[Core]\nSaveSRAMPath = \"/root/n64/saves\"\nSaveStatePath = \"/root/n64/states\"\n")
        val moved = layout(rootfs, simple)!!
        assertEquals(File(rootfs, "root/n64"), moved.root)
        assertEquals(listOf("saves", "states"), moved.folders)
        cfg.writeText("[Core]\nSaveFilenameFormat = 0\n")
        assertNull(layout(rootfs, simple))
    }
}
