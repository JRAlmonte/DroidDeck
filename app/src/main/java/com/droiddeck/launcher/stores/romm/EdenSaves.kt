package com.droiddeck.launcher.stores.romm

import java.io.File

/**
 * Where Eden and the emulators it shares its code with (yuzu, Citron, Sudachi, Suyu) keep a Switch game's saves, in the NAND
 * folder of their data folder. A game's account save is `user/save/0000000000000000/<user>/<title id>` and its device save
 * the same with the user all zeros, or the newer `user/save/account/<uuid>/<title id>/0` and `user/save/device/<title id>/0`
 * when the emulator already made those. The saves are zipped under the names Ryujinx's go by, so the two meet on the server.
 */
internal object EdenSaves {
    const val PROFILES = "nand/system/save/8000000000000010/su/avators/profiles.dat"
    private const val SAVES = "nand/user/save"
    private const val HEADER = 0x10
    private const val ENTRY = 0xC8
    private const val USERS = 8
    private const val NO_USER = "00000000000000000000000000000000"
    private const val MOST_BYTES = 1024 * 1024L
    private val CURRENT = Regex("^current_user\\s*=\\s*(\\d+)\\s*$")

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }

    /** The profiles' uuids as stored, in file order, leaving out empty entries; none when the file is not whole. */
    fun profiles(data: File): List<ByteArray> {
        val file = File(data, PROFILES)
        if (file.length() != (HEADER + USERS * ENTRY).toLong()) return emptyList()
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return emptyList()
        return (0 until USERS).map { bytes.copyOfRange(HEADER + it * ENTRY, HEADER + it * ENTRY + 16) }.filter { uuid -> uuid.any { it != 0.toByte() } }
    }

    /** The profile the emulator opens: `[System] current_user` of its settings, an index into the profiles, else the first. */
    fun user(config: File?, data: File): ByteArray? {
        val users = profiles(data)
        val text = config?.let { runCatching { File(it, "qt-config.ini").takeIf { f -> f.length() in 1..MOST_BYTES }?.readText() }.getOrNull() }.orEmpty()
        var inSystem = false
        var index = 0
        for (line in text.lines()) {
            val t = line.trim()
            if (t.startsWith("[")) inSystem = t == "[System]"
            else if (inSystem) CURRENT.find(t)?.let { index = it.groupValues[1].toIntOrNull() ?: 0 }
        }
        return users.getOrNull(index) ?: users.firstOrNull()
    }

    /**
     * The game's account save for the emulator's profile and its device save, by the names Ryujinx's zips go by. A save
     * folder is named after the profile's uuid with its bytes reversed, in capitals; the newer layout writes it as stored.
     */
    fun folders(config: File?, data: File, titleId: String): Map<String, File> {
        if (!RyujinxSaves.validTitleId(titleId)) return emptyMap()
        val saves = File(data, SAVES)
        val base = "%016X".format(java.lang.Long.parseUnsignedLong(titleId, 16) and 0xFFL.inv())
        fun newer(path: String) = File(saves, path).takeIf { it.isDirectory }
        val found = LinkedHashMap<String, File>()
        user(config, data)?.let { uuid ->
            found["$titleId-account"] = newer("account/${hex(uuid)}/$base/0")
                ?: File(saves, "0000000000000000/${hex(uuid.reversedArray()).uppercase()}/$titleId")
        }
        found["$titleId-device"] = newer("device/$base/0") ?: File(saves, "0000000000000000/$NO_USER/$titleId")
        return found
    }

    private val packed = mapOf(RommSaves.SAVES to Regex("-(account|device)\\.zip"))

    /** [data] is the emulator's data folder and [config] its settings folder, where `qt-config.ini` is. */
    fun layout(config: File?, data: File, titleId: String): RommSaves.Layout? {
        if (!RyujinxSaves.validTitleId(titleId)) return null
        val nand = File(data, "nand")
        return RommSaves.Layout(
            "ryujinx", nand, listOf(RommSaves.PACKED_DIR), titleId, mapOf(RommSaves.SAVES to RommSaves.PACKED_DIR), packed,
            RommPacked(File(nand, "user/save"), File(nand, RommSaves.PACKED_DIR), titleId) { folders(config, data, titleId) },
        )
    }
}
