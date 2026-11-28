package com.droiddeck.launcher.stores.romm

import java.io.File

/**
 * Where ARMSX2 (PCSX2's layout, settings folder `~/.config/ARMSX2`) keeps a game's saves and states. Saves are synced only
 * from a folder memory card in slot 1: a folder whose save folders are named after the game's serial
 * (`BASLUS-20675…`), which PCSX2 shows to the game whose serial the name holds. A card that is one file is shared by every
 * game and is left alone. States are `sstates/<serial> (<CRC>).<slot>.p2s`.
 */
internal object Armsx2Saves {
    const val HOME = "root/.config/ARMSX2"
    const val INI = "inis/PCSX2.ini"
    private const val MOST_BYTES = 1024 * 1024L

    private fun ini(home: File): Map<String, Map<String, String>> {
        val text = runCatching { File(home, INI).takeIf { it.length() in 1..MOST_BYTES }?.readText() }.getOrNull() ?: return emptyMap()
        val found = HashMap<String, HashMap<String, String>>()
        var section = ""
        for (line in text.lines()) {
            val t = line.trim()
            if (t.startsWith("[") && t.endsWith("]")) section = t.substring(1, t.length - 1)
            else if ('=' in t) found.getOrPut(section) { HashMap() }[t.substringBefore('=').trim()] = t.substringAfter('=').trim()
        }
        return found
    }

    /** A folder the settings name, as PCSX2 resolves it: relative to the settings folder unless it is a whole path. */
    private fun folder(rootfs: File, home: File, value: String?, default: String): File? {
        val path = value.orEmpty().ifEmpty { default }
        if (path.split('/').any { it == ".." }) return null
        return if (path.startsWith("/")) File(rootfs, path.trimStart('/')) else File(home, path)
    }

    /** The prefix a game's save folders on a PS2 card start with: the region's `BA`, `BE` or `BI`, then the serial. */
    fun savePrefix(serial: String): String = "B" + when (serial.getOrNull(2)) {
        'U' -> 'A'
        'E' -> 'E'
        else -> 'I'
    } + serial

    private val packed = Regex("[A-Za-z0-9._ -]*\\.zip")
    private val states = Regex("[0-9A-F]{8}\\)\\.([0-9]{2}|resume|autosave)\\.p2s")

    /** [serial] is the disc's (`SLUS-20675`); [prefix] what its save folders start with, RomM's save target when it gave one. */
    fun layout(rootfs: File, serial: String, prefix: String): RommSaves.Layout? {
        val home = File(rootfs, HOME)
        if (!File(home, INI).isFile) return null
        val settings = ini(home)
        val folders = settings["Folders"].orEmpty()
        val cards = settings["MemoryCards"].orEmpty()
        val card = folder(rootfs, home, folders["MemoryCards"], "memcards")
            ?.let { File(it, cards["Slot1_Filename"].orEmpty().ifEmpty { "Mcd001.ps2" }) }
            ?.takeIf { it.isDirectory && cards["Slot1_Enable"] != "false" && it.canonicalPath.startsWith(home.canonicalPath + "/") }
        val stateDir = folder(rootfs, home, folders["Savestates"], "sstates")?.takeIf { it.canonicalPath.startsWith(home.canonicalPath + "/") }
        val dirs = buildMap {
            if (card != null) put(RommSaves.SAVES, RommSaves.PACKED_DIR)
            if (stateDir != null) put(RommSaves.STATES, stateDir.relativeTo(home).invariantSeparatorsPath)
        }
        if (dirs.isEmpty()) return null
        return RommSaves.Layout(
            "armsx2", home, dirs.values.toList(), prefix, dirs, mapOf(RommSaves.SAVES to packed, RommSaves.STATES to states),
            card?.let { RommPacked(it, File(home, RommSaves.PACKED_DIR), prefix) }, mapOf(RommSaves.STATES to "$serial ("),
        )
    }
}
