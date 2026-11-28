package com.droiddeck.launcher.stores.romm

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Where Ryujinx keeps a game's saves. Each save is a numbered folder under `bis/user/save`, and Ryujinx's save index
 * (LibHac's key-value archive of save attributes) says which game, user and kind of save each number is.
 */
internal object RyujinxSaves {
    const val ACCOUNT = 1
    const val DEVICE = 3
    const val INDEX = "bis/system/save/8000000000000000/0/imkvdb.arc"
    private const val SAVES = "bis/user/save"
    private const val PROFILES = "system/Profiles.json"
    const val DEFAULT_USER = "00000000000000010000000000000000"
    private const val IMKV = 0x564B4D49
    private const val IMEN = 0x4E454D49
    private const val KEY_TYPE = 0x20
    private const val MOST_BYTES = 4L * 1024 * 1024
    private val LAST_OPENED = Regex("\"last_opened\"\\s*:\\s*\"([0-9A-Fa-f]{32})\"")
    private val TITLE_ID = Regex("[0-9A-F]{16}")

    class Save(val programId: Long, val user: String, val type: Int, val saveId: Long)

    private fun hex(value: Long): String = "%016x".format(value)

    /** The saves the index lists; an index that is not whole is read as listing none. */
    fun index(file: File): List<Save> {
        if (!file.isFile || file.length() !in 12..MOST_BYTES) return emptyList()
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return emptyList()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.int != IMKV) return emptyList()
        buf.int
        val count = buf.int
        if (count < 0 || count > bytes.size / 12) return emptyList()
        val saves = ArrayList<Save>(count)
        for (i in 0 until count) {
            if (buf.remaining() < 12 || buf.int != IMEN) return emptyList()
            val keySize = buf.int
            val valueSize = buf.int
            if (keySize <= KEY_TYPE || valueSize < 8 || keySize.toLong() + valueSize > buf.remaining()) return emptyList()
            val key = buf.position()
            saves += Save(buf.getLong(key), hex(buf.getLong(key + 8)) + hex(buf.getLong(key + 16)), bytes[key + KEY_TYPE].toInt() and 0xff, buf.getLong(key + keySize))
            buf.position(key + keySize + valueSize)
        }
        return saves
    }

    /** The profile Ryujinx opened last, whose saves are the ones synced. */
    fun user(config: File): String =
        runCatching { File(config, PROFILES).takeIf { it.length() in 1..MOST_BYTES }?.readText() }.getOrNull()
            ?.let { LAST_OPENED.find(it)?.groupValues?.get(1)?.lowercase() } ?: DEFAULT_USER

    fun validTitleId(id: String): Boolean = TITLE_ID.matches(id)

    /**
     * The game's account save for the last profile and its device save, each by the name its zip goes by
     * (`<title id>-account`, `<title id>-device`), so the same name finds the save under another number on another device.
     * A save is its committed copy, folder `0`, which Ryujinx copies over its working copy when it opens the save.
     */
    fun folders(config: File, titleId: String): Map<String, File> {
        if (!validTitleId(titleId)) return emptyMap()
        val program = java.lang.Long.parseUnsignedLong(titleId, 16)
        val saves = index(File(config, INDEX)).filter { it.programId == program }
        if (saves.isEmpty()) return emptyMap()
        val user = user(config)
        val numbered = File(config, SAVES).listFiles().orEmpty().filter { it.isDirectory }.associateBy { it.name.lowercase() }
        fun committed(save: Save?): File? = save?.let { numbered[hex(it.saveId)] }?.let { File(it, "0") }?.takeIf { it.isDirectory }
        val found = LinkedHashMap<String, File>()
        committed(saves.firstOrNull { it.type == ACCOUNT && it.user == user })?.let { found["$titleId-account"] = it }
        committed(saves.firstOrNull { it.type == DEVICE })?.let { found["$titleId-device"] = it }
        return found
    }
}
