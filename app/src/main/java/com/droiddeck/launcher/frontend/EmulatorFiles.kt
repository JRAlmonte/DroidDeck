package com.droiddeck.launcher.frontend

import android.content.Context
import com.droiddeck.launcher.core.Hashes
import com.droiddeck.launcher.runtime.LinuxRuntime
import com.droiddeck.launcher.session.SessionPrefs
import java.io.File

/**
 * Puts what an emulator reads only from its own folders there from the BIOS folder of its system (`ROMs/<system>/bios`,
 * where RomM's BIOS files go): the Switch keys and firmware of Ryujinx and the yuzu family, and Cemu's `keys.txt`.
 */
object EmulatorFiles {
    /**
     * How installed Switch firmware is laid out: Ryujinx keeps each NCA as `<id>.nca/00` and drops `.cnmt` from the name
     * (Ryubing `ContentManager.InstallFromZip`), the yuzu family copies each `<id>.nca` as it is (Eden `InstallFirmware`).
     */
    enum class Layout { SPLIT, FLAT }

    /** A firmware zip and the folder its NCAs are unpacked into. */
    class Unpack(val zip: File, val to: File, val layout: Layout)

    private val NCA = Regex("(?i)[0-9a-f]{32}(\\.cnmt)?\\.nca")
    private val biosFolders = setOf("bios", "firmware")
    private const val CEMU = "cemu"
    private const val CEMU_DATA = "root/.local/share/Cemu"
    private const val CEMU_KEYS = "keys.txt"

    /** The BIOS folders of a system's ROM folders, whatever their case. */
    fun held(romsRoot: File?, folders: List<String>): List<File> =
        romsRoot?.listFiles { f -> f.isDirectory && f.name.lowercase() in folders }.orEmpty().sortedBy { it.name.lowercase() }
            .flatMap { dir -> dir.listFiles { f -> f.isDirectory && f.name.lowercase() in biosFolders }.orEmpty().sortedBy { it.name.lowercase() } }

    /** The folder [need] of [link] is about, as a path inside the runtime. */
    fun folder(link: EmulatorLinks.Link, need: EmulatorProfiles.Need): String? =
        (if (need.data) link.dataPath else link.configPath)?.let { "$it/${need.folder}" }

    /** The copies that would supply [need] from [held]: none unless its first file is there. */
    fun copies(need: EmulatorProfiles.Need, target: File, held: List<File>): List<Pair<File, File>> =
        need.files.mapNotNull { name -> held.map { File(it, name) }.firstOrNull { it.isFile }?.let { it to File(target, name) } }
            .takeIf { found -> found.any { it.second.name == need.files.firstOrNull() } }.orEmpty()

    /** The NCA a zip entry holds, by the name Ryujinx gives it: `<id>.nca` itself or the `00` part inside it. */
    internal fun ncaName(entry: String): String? {
        val parts = entry.trimEnd('/').split('/')
        val last = parts.last().takeIf { it != "00" || parts.size < 2 } ?: parts[parts.size - 2]
        return last.takeIf { NCA.matches(it) }
    }

    /** The first zip in [held] that holds an NCA, one named for firmware first. */
    fun firmwareZip(held: List<File>): File? =
        held.flatMap { dir -> dir.listFiles { f -> f.isFile && f.name.lowercase().endsWith(".zip") }.orEmpty().sortedBy { it.name.lowercase() } }
            .sortedBy { "firmware" !in it.name.lowercase() }
            .firstOrNull { zip -> runCatching { java.util.zip.ZipFile(zip).use { z -> z.entries().asSequence().any { ncaName(it.name) != null } } }.getOrDefault(false) }

    /** The firmware [need] would be unpacked from, while [target] holds nothing. */
    fun unpack(need: EmulatorProfiles.Need, target: File, held: List<File>): Unpack? {
        val layout = need.firmware ?: return null
        if (!target.list().isNullOrEmpty()) return null
        return firmwareZip(held)?.let { Unpack(it, target, layout) }
    }

    /**
     * Unpacks the NCAs of [u]'s zip into a hidden folder beside its target and puts that in the target's place, as Ryujinx
     * does, so an emulator never sees part of a firmware. Only while the target holds nothing; the number of NCAs unpacked.
     */
    fun unpack(u: Unpack): Int {
        if (!u.to.list().isNullOrEmpty()) return 0
        val parent = u.to.parentFile ?: return 0
        val temp = File(parent, ".${u.to.name}.droiddeck")
        try {
            temp.deleteRecursively()
            var count = 0
            java.util.zip.ZipFile(u.zip).use { zip ->
                for (entry in zip.entries()) {
                    if (entry.isDirectory) continue
                    val name = ncaName(entry.name) ?: continue
                    val out = when (u.layout) {
                        Layout.SPLIT -> File(temp, name.replace(".cnmt", "", ignoreCase = true) + "/00")
                        Layout.FLAT -> File(temp, name)
                    }
                    if (out.exists()) continue
                    out.parentFile!!.mkdirs()
                    zip.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
                    count++
                }
            }
            if (count == 0 || (u.to.exists() && !u.to.delete()) || !temp.renameTo(u.to)) return 0
            return count
        } catch (e: java.io.IOException) {
            return 0
        } finally {
            temp.deleteRecursively()
        }
    }

    private fun same(from: File, to: File): Boolean = to.isFile && from.length() == to.length() && Hashes.md5(from) == Hashes.md5(to)

    /** Copies each file that is not at its place already with the same bytes, through a part file; the names copied. */
    fun copy(copies: List<Pair<File, File>>): List<String> = copies.mapNotNull { (from, to) ->
        runCatching {
            if (same(from, to)) return@runCatching null
            val dir = to.parentFile!!
            if (!dir.isDirectory && !dir.mkdirs()) return@runCatching null
            val part = File(dir, ".${to.name}.part")
            from.copyTo(part, overwrite = true)
            if (part.renameTo(to)) to.name else { part.delete(); null }
        }.getOrNull()
    }

    /** Whether [emulatorId] reads files that [place] puts in place. */
    fun handles(emulatorId: String): Boolean =
        emulatorId == CEMU || EmulatorLinks.link(emulatorId)?.needs?.any { it.files.isNotEmpty() || it.firmware != null } == true

    /**
     * Puts in place what each of [links] (or the one [only] names) and, when [cemu] is installed, Cemu take from the BIOS
     * folders under [romsRoot]. A file is copied when it is missing or not the same, firmware only while the emulator has
     * none; what was put where, for the log.
     */
    fun place(rootfs: File, romsRoot: File?, links: List<EmulatorLinks.Link>, cemu: Boolean, only: String? = null): List<String> {
        val done = ArrayList<String>()
        for (link in links) {
            if (only != null && link.id != only) continue
            val held = held(romsRoot, link.folders)
            if (held.isEmpty()) continue
            val names = link.needs.flatMap { need ->
                val target = folder(link, need)?.let { File(rootfs, it) } ?: return@flatMap emptyList()
                copy(copies(need, target, held)) + listOfNotNull(unpack(need, target, held)?.let { unpack(it) }?.takeIf { it > 0 }?.let { "firmware ($it NCAs)" })
            }
            if (names.isNotEmpty()) done += "${link.name}: ${names.joinToString(", ")}"
        }
        if (cemu && (only == null || only == CEMU)) {
            val spec = Library.standalone().firstOrNull { it.id == CEMU }
            val from = spec?.let { held(romsRoot, it.folders) }.orEmpty().map { File(it, CEMU_KEYS) }.firstOrNull { it.isFile }
            if (from != null && copy(listOf(from to File(rootfs, "$CEMU_DATA/$CEMU_KEYS"))).isNotEmpty()) done += "Cemu: $CEMU_KEYS"
        }
        return done
    }

    /** [place] for this device. Copies into the runtime only once it is installed. Not for the main thread. */
    @Synchronized
    fun place(context: Context, only: String? = null): List<String> {
        val app = context.applicationContext
        if (!LinuxRuntime.isInstalled(app)) return emptyList()
        if (!EmulatorLinks.loaded) EmulatorLinks.refresh(app)
        val roms = SessionPrefs.romsDir(app).takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.isDirectory } ?: return emptyList()
        return place(LinuxRuntime.rootDir(app), roms, EmulatorLinks.links, Library.packageInstalled(CEMU), only)
    }
}
