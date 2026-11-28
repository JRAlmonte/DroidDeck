package com.droiddeck.launcher.frontend

import com.droiddeck.launcher.runtime.AppImageManager
import com.droiddeck.launcher.runtime.FlatpakManager
import com.droiddeck.launcher.runtime.UserApps
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorLinksTest {
    private fun flatpak(id: String, name: String, arch: String? = null) = UserApps.App(
        "flatpak:$id", UserApps.Kind.FLATPAK, name, null, null, FlatpakManager.LAUNCHER,
        if (arch == null) listOf(id) else listOf("--arch=$arch", id),
    )

    private fun appImage(id: String, name: String) =
        UserApps.App("appimage:$id", UserApps.Kind.APPIMAGE, name, null, null, AppImageManager.LAUNCHER, listOf("${AppImageManager.GUEST_DIR}/$id"))

    @After fun clear() {
        EmulatorLinks.replace(emptyList())
        Library.packages = null
    }

    @Test fun anEmulatorFromTheLinuxStoreIsLinkedToItsSystem() {
        val links = EmulatorLinks.match(listOf(flatpak("org.mozilla.firefox", "Firefox"), flatpak("io.github.ryubing.Ryujinx", "Ryujinx")))
        assertEquals(listOf("ryujinx"), links.map { it.id })
        assertEquals(listOf("switch"), links.single().folders)
        assertEquals(FlatpakManager.LAUNCHER, links.single().program)
        assertEquals(
            listOf("io.github.ryubing.Ryujinx", "--fullscreen", "/root/ROMs/switch/Game.nsp"),
            links.single().launchArgs("/root/ROMs/switch/Game.nsp"),
        )
    }

    @Test fun aLinkKnowsItsSettingsAndDataFoldersAndEachEdenForkKeepsItsOwnName() {
        val eden = EmulatorLinks.match(listOf(flatpak("dev.eden_emu.eden", "Eden"))).single()
        assertEquals("root/.var/app/dev.eden_emu.eden/config/eden", eden.configPath)
        assertEquals("root/.var/app/dev.eden_emu.eden/data/eden", eden.dataPath)
        val yuzu = EmulatorLinks.match(listOf(appImage("yuzu-ea-4176", "yuzu"))).single()
        assertEquals("eden", yuzu.id)
        assertEquals("root/.config/yuzu", yuzu.configPath)
        assertEquals("root/.local/share/yuzu", yuzu.dataPath)
        assertEquals("root/.var/app/org.azahar_emu.Azahar/data/azahar-emu", EmulatorLinks.match(listOf(flatpak("org.azahar_emu.Azahar", "Azahar"))).single().dataPath)
        assertNull(EmulatorLinks.match(listOf(flatpak("app.xemu.xemu", "xemu"))).single().dataPath)
    }

    @Test fun anImportedAppImageIsKnownByItsName() {
        val link = EmulatorLinks.match(listOf(appImage("eden-v0-0-3", "Eden"))).single()
        assertEquals("eden", link.id)
        assertEquals(listOf("/opt/appimages/user/eden-v0-0-3", "-f", "-g", "/root/ROMs/switch/Game.xci"), link.launchArgs("/root/ROMs/switch/Game.xci"))
    }

    @Test fun anX86FlatpakKeepsItsArchitectureArgument() {
        val link = EmulatorLinks.match(listOf(flatpak("org.flycast.Flycast", "Flycast", "x86_64"))).single()
        assertEquals(listOf("--arch=x86_64", "org.flycast.Flycast", "/root/ROMs/dc/Game.chd"), link.launchArgs("/root/ROMs/dc/Game.chd"))
    }

    @Test fun aLinkTheUserTurnedOffIsLeftOut() {
        assertEquals(emptyList<String>(), EmulatorLinks.match(listOf(flatpak("app.xemu.xemu", "xemu")), setOf("xemu")).map { it.id })
    }

    @Test fun aScriptIsNeverTakenForAnEmulator() {
        val script = UserApps.App("script:ryujinx", UserApps.Kind.SCRIPT, "Ryujinx", null, null, UserApps.SCRIPT_LAUNCHER, listOf("/opt/droiddeck-apps/ryujinx"))
        assertEquals(emptyList<String>(), EmulatorLinks.match(listOf(script)).map { it.id })
    }

    @Test fun anAppTheUserAssignedPlaysThatSystemWithTheGamePathAlone() {
        val apps = listOf(flatpak("org.example.Saturn", "Some Emulator"), flatpak("io.github.ryubing.Ryujinx", "Ryujinx"))
        val links = EmulatorLinks.match(apps, assigned = mapOf("flatpak:org.example.Saturn" to "psx", "flatpak:gone.App" to "psx", "flatpak:io.github.ryubing.Ryujinx" to "nowhere"))
        assertEquals(listOf("app-flatpak-org.example.Saturn"), links.map { it.id })
        val link = links.single()
        assertEquals("PS1", link.system)
        assertEquals(listOf("ps1", "psx"), link.folders)
        assertTrue("chd" in link.exts)
        assertEquals(listOf("org.example.Saturn", "/root/ROMs/psx/Game.chd"), link.launchArgs("/root/ROMs/psx/Game.chd"))
    }

    @Test fun aKnownEmulatorAssignedElsewhereIsNotAlsoLinkedByName() {
        val links = EmulatorLinks.match(listOf(flatpak("io.github.ryubing.Ryujinx", "Ryujinx")), assigned = mapOf("flatpak:io.github.ryubing.Ryujinx" to "n64"))
        assertEquals(listOf("app-flatpak-io.github.ryubing.Ryujinx"), links.map { it.id })
        assertEquals("N64", links.single().system)
    }

    @Test fun aLinkedEmulatorMakesItsSystemPlayable() {
        assertTrue(Library.romSystems().none { "switch" in it.folders })
        EmulatorLinks.replace(EmulatorLinks.match(listOf(flatpak("io.github.ryubing.Ryujinx", "Ryujinx"))))
        assertEquals("ryujinx", Library.romSystems().first { "switch" in it.folders }.emulatorId)
        assertEquals(
            listOf("io.github.ryubing.Ryujinx", "--fullscreen", "/root/ROMs/switch/Game.nsp"),
            Library.launchArgs("ryujinx", "/root/ROMs/switch/Game.nsp"),
        )
        assertNull(Library.packageId("ryujinx"))
    }

    @Test fun aLinuxStoreEmulatorPlaysASystemWhosePackageIsNotInstalled() {
        EmulatorLinks.replace(EmulatorLinks.match(listOf(flatpak("net.rpcs3.RPCS3", "RPCS3"))))
        fun ps3() = Library.romSystems().first { "ps3" in it.folders }.emulatorId
        assertEquals("rpcs3", ps3())
        Library.packages = setOf("emulators")
        assertEquals(EmulatorProfiles.RPCS3, ps3())
        assertEquals(listOf(EmulatorProfiles.RPCS3, "rpcs3"), Library.runners("ps3").map { it.emulatorId })
        assertEquals("duckstation", Library.romSystems().first { "psx" in it.folders }.emulatorId)
        Library.packages = setOf("emulators", "rpcs3")
        assertEquals("rpcs3", ps3())
        assertEquals(listOf("rpcs3", EmulatorProfiles.RPCS3), Library.runners("ps3").map { it.emulatorId })
    }

    @Test fun theEmulatorTheUserPickedComesFirstForItsFolder() {
        EmulatorLinks.replace(
            EmulatorLinks.match(listOf(flatpak("io.github.ryubing.Ryujinx", "Ryujinx"), flatpak("dev.eden_emu.eden", "Eden"))),
            mapOf("switch" to "eden"),
        )
        assertEquals("eden", Library.romSystems().first { "switch" in it.folders }.emulatorId)
    }

    @Test fun aFlatpakIsAllowedToReadTheRomsFolderOnce() {
        assertEquals("[Context]\nfilesystems=/root/ROMs;\n", EmulatorLinks.withFilesystem("", "/root/ROMs"))
        assertEquals(
            "[Context]\nsockets=x11;\nfilesystems=home;/root/ROMs;\n\n[Environment]\nA=b\n",
            EmulatorLinks.withFilesystem("[Context]\nsockets=x11;\nfilesystems=home;\n\n[Environment]\nA=b\n", "/root/ROMs"),
        )
        assertEquals(
            "[Environment]\nA=b\n\n[Context]\nfilesystems=/root/ROMs;\n",
            EmulatorLinks.withFilesystem("[Environment]\nA=b\n", "/root/ROMs"),
        )
        assertNull(EmulatorLinks.withFilesystem("[Context]\nfilesystems=/root/ROMs:ro;\n", "/root/ROMs"))
    }
}
