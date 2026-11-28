package com.droiddeck.launcher.stores.romm

import com.droiddeck.launcher.core.Hashes
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Saves an emulator keeps as a folder each. RomM holds a save as one file, so every folder under [source] whose name
 * starts with [prefix] is kept as a zip named after it under [staged], and the zips are what is synced. [pick], when
 * set, names the folders instead, each by the name its zip goes by, for an emulator whose folder names are not the game's.
 */
internal class RommPacked(val source: File, val staged: File, val prefix: String, val pick: (() -> Map<String, File>)? = null)

internal object RommPack {
    private const val MOST_BYTES = 256L * 1024 * 1024
    private val NAME = Regex("[A-Za-z0-9._ -]{1,96}")

    private fun md5(bytes: ByteArray): String = Hashes.hex(MessageDigest.getInstance("MD5").digest(bytes))

    private fun md5(input: java.io.InputStream): String {
        val digest = MessageDigest.getInstance("MD5")
        val buffer = ByteArray(64 * 1024)
        while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        return Hashes.hex(digest.digest())
    }

    // RomM's own hash of a zipped save: the MD5 of "name:md5" lines, one per file, sorted by name.
    private fun combined(parts: Map<String, String>): String = md5(parts.toSortedMap().map { "${it.key}:${it.value}" }.joinToString("\n").toByteArray())

    private fun files(folder: File): Map<String, File> =
        folder.walkTopDown().filter { it.isFile }.associateBy { it.relativeTo(folder).path.replace(File.separatorChar, '/') }

    /** What RomM would call the content hash of [folder] zipped under [name]. */
    fun folderHash(folder: File, name: String = folder.name): String = combined(files(folder).map { (path, file) -> "$name/$path" to Hashes.md5(file) }.toMap())

    fun zipHash(zip: File): String? = runCatching {
        ZipFile(zip).use { z -> combined(z.entries().asSequence().filter { !it.name.endsWith("/") }.associate { e -> e.name to z.getInputStream(e).use(::md5) }) }
    }.getOrNull()

    private fun mine(p: RommPacked, name: String): Boolean = name.startsWith(p.prefix) && NAME.matches(name)

    private const val PENDING = ".pending"

    private fun folders(p: RommPacked): Map<String, File> =
        (p.pick?.invoke() ?: p.source.listFiles().orEmpty().filter { it.isDirectory }.associateBy { it.name }).filterKeys { mine(p, it) }

    private fun pending(p: RommPacked, name: String) = File(p.staged, "$name.zip$PENDING")

    /** Whether a save came from RomM for a folder the emulator has not made yet; it is put in place once the folder is there. */
    fun waiting(p: RommPacked): Boolean =
        p.staged.listFiles().orEmpty().any { it.name.endsWith(".zip$PENDING") && mine(p, it.name.removeSuffix(".zip$PENDING")) }

    private fun write(folder: File, zip: File, under: String) {
        val tmp = File(zip.path + ".tmp")
        ZipOutputStream(tmp.outputStream().buffered()).use { out ->
            for ((name, file) in files(folder).toSortedMap()) {
                out.putNextEntry(ZipEntry("$under/$name").apply { time = file.lastModified() })
                file.inputStream().use { it.copyTo(out) }
                out.closeEntry()
            }
        }
        zip.delete()
        if (!tmp.renameTo(zip)) throw java.io.IOException("could not keep ${zip.name}")
    }

    /**
     * Brings the zips in line with the save folders and returns each zip's MD5 as it then stands. A zip is written again
     * only when its folder's content changed, so an unchanged save keeps the same bytes and is not sent again. A zip that
     * came from RomM before its folder existed is put into the folder instead, once the folder is there.
     */
    fun stage(p: RommPacked): Map<String, String> {
        val folders = folders(p)
        if (folders.isNotEmpty()) p.staged.mkdirs()
        for ((name, folder) in folders) {
            val zip = File(p.staged, "$name.zip")
            val waiting = pending(p, name)
            if (waiting.isFile) {
                try { if (zip.isFile) { unpack(zip, folder, name); continue } } finally { waiting.delete() }
            }
            val kept = files(folder)
            if (kept.isEmpty() || kept.values.sumOf { it.length() } > MOST_BYTES) continue
            if (!zip.isFile || zipHash(zip) != folderHash(folder, name)) write(folder, zip, name)
        }
        return p.staged.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".zip") && mine(p, it.name.removeSuffix(".zip")) }
            .associate { it.name to Hashes.md5(it) }
    }

    private fun safe(name: String): Boolean = name.isNotEmpty() && !name.startsWith("/") && '\\' !in name && name.split('/').none { it.isEmpty() || it == "." || it == ".." }

    private fun unpack(zip: File, folder: File, name: String) {
        val work = File(folder.parentFile, ".romm-${folder.name}.tmp")
        work.deleteRecursively()
        try {
            ZipFile(zip).use { z ->
                val entries = z.entries().asSequence().filter { !it.name.endsWith("/") }.toList()
                if (entries.isEmpty() || entries.any { !safe(it.name) } || entries.sumOf { it.size.coerceAtLeast(0) } > MOST_BYTES) throw java.io.IOException("${zip.name} is not a save RomM can hand back")
                val under = "$name/"
                val nested = entries.all { it.name.startsWith(under) }
                var left = MOST_BYTES
                val buffer = ByteArray(64 * 1024)
                for (e in entries) {
                    val out = File(work, if (nested) e.name.removePrefix(under) else e.name)
                    out.parentFile?.mkdirs()
                    // The sizes a zip lists are its own claim; what it unpacks to is counted as it comes.
                    z.getInputStream(e).use { input -> out.outputStream().use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            left -= read
                            if (left < 0) throw java.io.IOException("${zip.name} unpacks to more than a save may hold")
                            output.write(buffer, 0, read)
                        }
                    } }
                    if (e.time > 0) out.setLastModified(e.time)
                }
            }
            folder.deleteRecursively()
            folder.parentFile?.mkdirs()
            if (!work.renameTo(folder)) throw java.io.IOException("could not put ${folder.name} back")
        } finally {
            work.deleteRecursively()
        }
    }

    /**
     * Puts back the saves whose zip changed since [before] was read, which is what a download did. A zip left as it was is
     * never unpacked, so a save the emulator wrote meanwhile is not replaced by an older copy of itself. A zip whose folder
     * the emulator has not made is kept as pending for [stage].
     */
    fun unstage(p: RommPacked, before: Map<String, String>): List<String> {
        val put = ArrayList<String>()
        val picked = p.pick?.let { folders(p) }
        for (zip in p.staged.listFiles().orEmpty()) {
            val name = zip.name.removeSuffix(".zip")
            if (!zip.isFile || name == zip.name || !mine(p, name)) continue
            if (Hashes.md5(zip) == before[zip.name]) continue
            val folder = if (picked == null) File(p.source, name) else picked[name]
            if (folder == null) { pending(p, name).writeText(""); continue }
            unpack(zip, folder, name)
            put += name
        }
        return put
    }
}
