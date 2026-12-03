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

    @Test fun emulatorsThatAreNoFlatpakNameNone() {
        assertNull(Library.bundledFlatpak("retroarch"))
        assertNull(Library.bundledFlatpak("duckstation"))
        assertNull(Library.bundledFlatpak("unknown"))
    }
}
