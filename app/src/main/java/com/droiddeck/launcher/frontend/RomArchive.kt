package com.droiddeck.launcher.frontend

import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.util.zip.ZipFile

object RomArchive {
    private val EXTS = setOf("zip", "7z")
    private val MEMBER = Regex("(?i)\\.(?:7z|zip)#")
    // GoodTools codes: bad dump, hack, pirate, trained, fixed, overdump, alternate, translation.
    private val FLAWED = Regex("\\[(?:[bhptfoa]|T[+-])[^\\]]*\\]|\\((?:PD|Hack|Unl|Beta|Proto|Demo|Sample)[^)]*\\)")
    private const val VERIFIED = "[!]"
    private val HOME = Regex("\\((?:[^)]*\\b(?:U|USA|UE|JU|JUE|W|World)\\b[^)]*)\\)")
    private val EUROPE = Regex("\\((?:[^)]*\\b(?:E|Europe)\\b[^)]*)\\)")
    private val JAPAN = Regex("\\((?:J|Japan)\\)")

    fun isArchive(name: String) = name.substringAfterLast('.', "").lowercase() in EXTS

    fun withoutMember(path: String): String = MEMBER.find(path)?.let { path.substring(0, it.range.last) } ?: path

    // RetroArch loads an archive's first file by name; a set that packs every dump of a game in one archive puts a
    // multicart or a hack first.
    fun member(archive: File, exts: Set<String>): String? {
        val games = try {
            names(archive).filter { it.substringAfterLast('.', "").lowercase() in exts - EXTS }
        } catch (e: Exception) {
            android.util.Log.w("RomArchive", "$archive: $e")
            return null
        }
        return if (games.size < 2) null else best(archive.nameWithoutExtension, games)
    }

    fun best(title: String, names: List<String>): String = names.minWith(
        compareBy<String>({ !it.substringAfterLast('/').startsWith(title, ignoreCase = true) }, { FLAWED.findAll(it).count() },
            { VERIFIED !in it }, ::region, { it.length }, { it }),
    )

    private fun region(name: String) = when {
        HOME.containsMatchIn(name) -> 0
        EUROPE.containsMatchIn(name) -> 1
        JAPAN.containsMatchIn(name) -> 3
        else -> 2
    }

    private fun names(archive: File): List<String> =
        if (archive.extension.equals("7z", ignoreCase = true)) {
            SevenZFile.builder().setFile(archive).get().use { seven -> seven.entries.filter { !it.isDirectory }.map { it.name } }
        } else {
            ZipFile(archive).use { zip -> zip.entries().asSequence().filter { !it.isDirectory }.map { it.name }.toList() }
        }
}
