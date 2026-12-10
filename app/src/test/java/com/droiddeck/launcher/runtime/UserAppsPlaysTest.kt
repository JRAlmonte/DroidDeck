package com.droiddeck.launcher.runtime

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class UserAppsPlaysTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Test fun whatAScriptPlaysIsKeptBesideIt() {
        val dir = File(LinuxRuntime.rootDir(app), UserApps.GUEST_DIR.substring(1) + "/launcher").apply { mkdirs() }
        File(dir, "entry").writeText("run.sh")
        fun listed() = UserApps.list(app).single { it.key == "script:launcher" }
        assertNull(listed().plays)
        assertTrue(UserApps.setPlays(app, listed(), "GBA"))
        assertEquals("gba", listed().plays)
        assertEquals("gba", File(dir, "plays").readText())
        assertTrue(UserApps.setPlays(app, listed(), UserApps.PLAYS_NONE))
        assertEquals(UserApps.PLAYS_NONE, listed().plays)
    }
}
