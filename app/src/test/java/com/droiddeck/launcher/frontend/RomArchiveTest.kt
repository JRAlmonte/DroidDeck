package com.droiddeck.launcher.frontend

import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RomArchiveTest {
    @get:Rule val tmp = TemporaryFolder()

    private val set = listOf(
        "48-in-1 - Mario Kart Super Circuit + 47 NES [p1].gba",
        "Mario Kart Advance (J) [!].gba",
        "Mario Kart Advance + 49 NES [p1].gba",
        "Mario Kart Super Circuit (E) [!].gba",
        "Mario Kart Super Circuit (E) [b1].gba",
        "Mario Kart Super Circuit (U) [!].gba",
        "Mario Kart Super Circuit (U) [T+Chi20040905].gba",
        "Mario Kart Super Circuit (U) [t1].gba",
        "Mario Kart Super Circuit Intro by Eurasia (PD).gba",
    )

    private fun sevenZip(name: String, vararg files: String): File = File(tmp.root, name).also { archive ->
        SevenZOutputFile(archive).use { out ->
            for (file in files) {
                out.putArchiveEntry(out.createArchiveEntry(tmp.newFile(), file))
                out.write(byteArrayOf(1, 2, 3))
                out.closeArchiveEntry()
            }
        }
    }

    private fun zip(name: String, vararg files: String): File = File(tmp.root, name).also { archive ->
        ZipOutputStream(archive.outputStream()).use { out ->
            for (file in files) {
                out.putNextEntry(ZipEntry(file))
                out.write(1)
                out.closeEntry()
            }
        }
    }

    @Test fun theVerifiedDumpOfTheGameItselfIsPickedOverMulticartsAndHacks() {
        assertEquals("Mario Kart Super Circuit (U) [!].gba", RomArchive.best("Mario Kart Super Circuit", set))
        assertEquals("Mario Kart Super Circuit (E) [!].gba", RomArchive.best("Mario Kart Super Circuit", set.filter { "(U) [!]" !in it }))
        assertEquals("Game (USA, Europe).md", RomArchive.best("Game", listOf("Game (Japan).md", "Game (USA, Europe).md", "Game (Europe) (Beta).md")))
        assertEquals("Other (J) [!].gba", RomArchive.best("Game", listOf("Other (J) [h1].gba", "Other (J) [!].gba")))
    }

    @Test fun anArchiveOfSeveralDumpsNamesTheOneToLoad() {
        val archive = sevenZip("Mario Kart Super Circuit.7z", *set.toTypedArray(), "readme.txt")
        assertEquals("Mario Kart Super Circuit (U) [!].gba", RomArchive.member(archive, setOf("gba", "zip", "7z")))
        assertEquals("Game (U).md", RomArchive.member(zip("Game.zip", "Game (E).md", "Game (U).md"), setOf("md", "zip")))
    }

    @Test fun anArchiveOfOneGameOrOneThatCannotBeReadIsLeftToRetroArch() {
        assertNull(RomArchive.member(sevenZip("One.7z", "One (U).gba", "notes.txt"), setOf("gba")))
        assertNull(RomArchive.member(zip("One.zip", "One.gba"), setOf("gba")))
        assertNull(RomArchive.member(tmp.newFile("broken.7z").apply { writeText("not an archive") }, setOf("gba")))
        assertNull(RomArchive.member(File(tmp.root, "missing.zip"), setOf("gba")))
    }

    @Test fun aLaunchOfOneFileOfAnArchiveKeepsTheArchivesSettings() {
        val archive = sevenZip("Mario Kart Super Circuit.7z", *set.toTypedArray())
        val guest = "/root/ROMs/gba/Mario Kart Super Circuit.7z"
        val content = RetroArchCores.contentPath(archive, guest, "mgba")
        assertEquals("$guest#Mario Kart Super Circuit (U) [!].gba", content)
        assertEquals(guest, RomArchive.withoutMember(content))
        assertEquals(RomScope.forGame(guest), RomScope.of("/usr/bin/retroarch", Library.launchArgs("retroarch", content, "mgba")))
        assertEquals("/root/ROMs/gba/Game #1.gba", RomArchive.withoutMember("/root/ROMs/gba/Game #1.gba"))
        assertEquals(guest, RetroArchCores.contentPath(archive, guest, null))
        assertEquals("/root/ROMs/gba/Game.gba", RetroArchCores.contentPath(File(tmp.root, "Game.gba"), "/root/ROMs/gba/Game.gba", "mgba"))
    }
}
