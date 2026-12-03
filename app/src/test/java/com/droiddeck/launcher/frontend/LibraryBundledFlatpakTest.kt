package com.droiddeck.launcher.frontend

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryBundledFlatpakTest {
    @Test fun ppssppNamesTheFlatpakTheEmulatorsPackageInstalls() {
        val id = Library.bundledFlatpak("ppsspp")
        assertEquals("org.ppsspp.PPSSPP", id)
        val installer = listOf("tools", "../tools").map { File(it, "linuxfs/overlay/usr/local/bin/droiddeck-emulators") }.first { it.isFile }
        assertTrue(installer.readText().contains("droiddeck-flatpak install $id"))
    }

    private fun app(key: String, name: String) =
        com.droiddeck.launcher.runtime.UserApps.App(key, com.droiddeck.launcher.runtime.UserApps.Kind.FLATPAK, name, null, null, "", emptyList())

    @Test fun theBundledFlatpakIsNoSecondCardBesideTheInstalledEmulator() {
        val apps = listOf(app("flatpak:org.ppsspp.PPSSPP", "PPSSPP"))
        assertEquals(emptyList<Library.AppEmulator>(), Library.appEmulators(apps) { it == "ppsspp" })
        val linked = Library.appEmulators(apps) { false }
        assertEquals("ppsspp-flatpak", linked.single().catalogId)
        assertEquals(setOf("ppsspp"), Library.replacedBuiltIns(linked) { false })
    }

    @Test fun aFlathubCopyOfABuiltInReplacesItsGetCard() {
        val linked = Library.appEmulators(listOf(app("flatpak:net.rpcs3.RPCS3", "RPCS3"))) { false }
        assertEquals(setOf("rpcs3"), Library.replacedBuiltIns(linked) { false })
        assertEquals(emptySet<String>(), Library.replacedBuiltIns(linked) { true })
    }

    @Test fun emulatorsThatAreNoFlatpakNameNone() {
        assertNull(Library.bundledFlatpak("retroarch"))
        assertNull(Library.bundledFlatpak("duckstation"))
        assertNull(Library.bundledFlatpak("unknown"))
    }
}
