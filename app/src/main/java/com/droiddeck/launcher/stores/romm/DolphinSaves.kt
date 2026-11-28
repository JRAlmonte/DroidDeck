package com.droiddeck.launcher.stores.romm

import java.io.File

/**
 * Where Dolphin keeps a game's saves and states. A GameCube game's saves are files in the GCI folder of memory card slot A,
 * `GC/<region>/Card A/<maker>-<game code>-<name>.gci`; a Wii game's save is the folder `Wii/title/<high>/<low>/data` of the
 * emulated NAND. States are `StateSaves/<game id>.s01` to `.s10`. All of it is in Dolphin's user folder.
 */
internal object DolphinSaves {
    private const val MOST_BYTES = 1024 * 1024L
    private const val FOLDER_CARD = "8"
    private val CODE = Regex("[A-Z0-9]{4}")
    private val HEX8 = Regex("[0-9A-F]{8}")
    private val HEX16 = Regex("[0-9A-F]{16}")
    private const val DISC_TITLES = "00010000"

    /** Dolphin's user folder: `~/.dolphin-emu` when that is there (Dolphin still reads it), else the XDG data folder. */
    fun userFolder(rootfs: File): File = File(rootfs, "root/.dolphin-emu").takeIf { it.isDirectory } ?: File(rootfs, "root/.local/share/dolphin-emu")

    private fun settings(rootfs: File, user: File): File =
        if (user.name == ".dolphin-emu") File(user, "Config/Dolphin.ini") else File(rootfs, "root/.config/dolphin-emu/Dolphin.ini")

    /**
     * The game's four-character code from RomM's title id, which for a disc is that code's ASCII bytes in hex
     * (`475A4C45` for GZLE) and for a WiiWare title the 16-hex title id whose low half is the code.
     */
    fun gameCode(titleId: String): String? {
        val low = when {
            HEX8.matches(titleId) -> titleId
            HEX16.matches(titleId) -> titleId.takeLast(8)
            else -> return null
        }
        return low.chunked(2).map { it.toInt(16).toChar() }.joinToString("").takeIf { CODE.matches(it) }
    }

    /** The region folder Dolphin keeps a GameCube card in, from the game code's last letter (its country). */
    fun region(code: String): String = when (code.last()) {
        'E' -> "USA"
        'J', 'K', 'Q', 'T', 'W' -> "JAP"
        else -> "EUR"
    }

    private fun core(ini: File): Map<String, String> {
        val text = runCatching { ini.takeIf { it.length() in 1..MOST_BYTES }?.readText() }.getOrNull() ?: return emptyMap()
        var inCore = false
        val found = HashMap<String, String>()
        for (line in text.lines()) {
            val t = line.trim()
            if (t.startsWith("[")) inCore = t == "[Core]"
            else if (inCore && '=' in t) found[t.substringBefore('=').trim()] = t.substringAfter('=').trim()
        }
        return found
    }

    /** Whether slot A is a GCI folder where Dolphin puts it by default: its default device, and no folder of the user's own. */
    fun cardInPlace(rootfs: File, user: File): Boolean {
        val core = core(settings(rootfs, user))
        return core["SlotA"].orEmpty().let { it.isEmpty() || it == FOLDER_CARD } && core["GCIFolderAPath"].isNullOrEmpty()
    }

    private val states = Regex("([0-9A-Z]{2})?\\.s(0[1-9]|10)")

    /** [titleId] is RomM's, [wii] says whether the game is a Wii one. */
    fun layout(rootfs: File, titleId: String, wii: Boolean): RommSaves.Layout? {
        val code = gameCode(titleId) ?: return null
        val user = userFolder(rootfs)
        if (wii) {
            val high = if (HEX16.matches(titleId)) titleId.take(8).lowercase() else DISC_TITLES
            val low = titleId.takeLast(8).lowercase()
            val dirs = mapOf(RommSaves.SAVES to RommSaves.PACKED_DIR, RommSaves.STATES to "StateSaves")
            return RommSaves.Layout(
                "dolphin", user, dirs.values.toList(), titleId, dirs,
                mapOf(RommSaves.SAVES to Regex("\\.zip"), RommSaves.STATES to states),
                RommPacked(File(user, "Wii/title/$high"), File(user, RommSaves.PACKED_DIR), titleId) {
                    mapOf(titleId to File(user, "Wii/title/$high/$low/data"))
                },
                mapOf(RommSaves.STATES to code),
            )
        }
        val dirs = buildMap {
            if (cardInPlace(rootfs, user)) put(RommSaves.SAVES, "GC/${region(code)}/Card A")
            put(RommSaves.STATES, "StateSaves")
        }
        return RommSaves.Layout(
            "dolphin", user, dirs.values.toList(), "", dirs,
            mapOf(RommSaves.SAVES to Regex("[0-9A-Za-z]{2}-${code}-[^/]+\\.gci"), RommSaves.STATES to states),
            bases = mapOf(RommSaves.STATES to code),
        )
    }
}
