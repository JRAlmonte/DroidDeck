package com.droiddeck.launcher.frontend

import com.droiddeck.launcher.runtime.UserApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmulatorCatalogTest {
    private fun app(key: String, name: String, kind: UserApps.Kind = UserApps.Kind.FLATPAK, plays: String? = null) =
        UserApps.App(key, kind, name, null, null, "/usr/local/bin/droiddeck-flatpak-run", listOf(key.substringAfter(':')), plays = plays)

    @Test fun aKnownFlatpakPlaysItsSystem() {
        val found = Library.appEmulators(listOf(app("flatpak:io.github.ryubing.Ryujinx", "Ryujinx")))
        assertEquals(listOf("switch"), found.map { it.system.folders.first() })
        assertEquals(listOf("--fullscreen"), found.single().romArgs)
        assertEquals("eden", EmulatorCatalog.of(app("appimage:citron", "Citron", UserApps.Kind.APPIMAGE))?.id)
    }

    @Test fun aScriptIsNeverTakenForAnEmulatorByItsName() {
        assertNull(EmulatorCatalog.of(app("script:ryujinx", "Ryujinx", UserApps.Kind.SCRIPT)))
        assertEquals(emptyList<Library.AppEmulator>(), Library.appEmulators(listOf(app("script:ryujinx", "Ryujinx", UserApps.Kind.SCRIPT))))
    }

    @Test fun anAppSetToPlayASystemPlaysThatOneAndNothingStopsIt() {
        val manual = Library.appEmulators(listOf(app("script:retro", "My launcher", UserApps.Kind.SCRIPT, plays = "md")))
        assertEquals("Genesis", manual.single().system.name)
        assertEquals(emptyList<String>(), manual.single().romArgs)
        assertEquals(emptyList<Library.AppEmulator>(), Library.appEmulators(listOf(app("flatpak:org.azahar_emu.Azahar", "Azahar", plays = UserApps.PLAYS_NONE))))
        assertEquals(emptyList<Library.AppEmulator>(), Library.appEmulators(listOf(app("flatpak:org.example.App", "App", plays = "nothing-known"))))
    }

    @Test fun oneEmulatorIsTakenOnceWhenTwoAppsMatchIt() {
        val found = Library.appEmulators(listOf(app("flatpak:dev.eden_emu.eden", "Eden"), app("appimage:citron", "Citron", UserApps.Kind.APPIMAGE)))
        assertEquals(listOf("appimage:citron"), found.map { it.app.key })
    }

    @Test fun everyCatalogSystemHasAName() {
        for (entry in EmulatorCatalog.all) assertEquals(entry.folders.first(), RomScope.system(entry.folders.last())?.removePrefix("system:"))
    }

    @Test fun aLaterInstalledForkDoesNotTakeTheSystemFromRyujinx() {
        val found = Library.appEmulators(listOf(app("flatpak:dev.eden_emu.eden", "Eden"), app("flatpak:io.github.ryubing.Ryujinx", "Ryujinx")))
        assertEquals(listOf("ryujinx", "eden"), found.map { it.catalogId })
        assertEquals("app-flatpak-io.github.ryubing.Ryujinx", Library.runners("switch", found) { false }.first().emulatorId)
    }
}
