package com.droiddeck.launcher.stores.romm

import java.io.File

/**
 * Where the emulators built on mupen64plus (Rosalie's Mupen GUI, simple64) keep an N64 game's saves and states. By default
 * (`SaveFilenameFormat` 1) both are named `<good name>-<first 8 of the ROM's MD5>`: saves `.eep`, `.sra`, `.fla`, `.mpk`,
 * states `.st0` to `.st9`. The MD5 is of the ROM in the N64's own byte order, the order of a `.z64` file, so the one RomM
 * keeps of a `.z64` is the same and the name before it is left to the emulator.
 */
internal object Mupen64Saves {
    private const val MOST_BYTES = 1024 * 1024L
    private val MD5 = Regex("[0-9a-fA-F]{32}")

    /** The default save and state folders, inside the data folder, of each emulator. */
    private val defaults = mapOf("rmg" to ("Save/Game" to "Save/State"), "simple64" to ("save" to "save"))

    private fun core(config: File?): Map<String, String> {
        val text = config?.let { runCatching { File(it, "mupen64plus.cfg").takeIf { f -> f.length() in 1..MOST_BYTES }?.readText() }.getOrNull() }.orEmpty()
        var inCore = false
        val found = HashMap<String, String>()
        for (line in text.lines()) {
            val t = line.trim()
            if (t.startsWith("[")) inCore = t == "[Core]"
            else if (inCore && '=' in t) found[t.substringBefore('=').trim()] = t.substringAfter('=').trim().removeSurrounding("\"")
        }
        return found
    }

    /** The part of the names RomM's MD5 gives, for a game whose installed file is one `.z64` as the server holds it. */
    fun hash(entry: RommInstalls.Entry): String? {
        val extra = entry.item?.extra ?: return null
        val z64 = entry.path.endsWith(".z64", ignoreCase = true) && extra[RommCatalog.FILE].orEmpty().endsWith(".z64", ignoreCase = true)
        return extra[RommCatalog.MD5]?.takeIf { z64 && extra[RommCatalog.SINGLE] == "1" && MD5.matches(it) }?.take(8)?.uppercase()
    }

    private fun folder(rootfs: File, data: File, value: String?, default: String): File? = when {
        value.isNullOrEmpty() -> File(data, default)
        value.startsWith("/") && value.split('/').none { it == ".." } -> File(rootfs, value.trimStart('/').trimEnd('/'))
        else -> null
    }

    private fun common(a: File, b: File): File {
        val x = a.absoluteFile.invariantSeparatorsPath.split('/')
        val y = b.absoluteFile.invariantSeparatorsPath.split('/')
        return File(x.zip(y).takeWhile { (p, q) -> p == q }.joinToString("/") { it.first }.ifEmpty { "/" })
    }

    /** [emulator] is `rmg` or `simple64`; [config] and [data] its settings and data folders. */
    fun layout(rootfs: File, emulator: String, config: File?, data: File, hash: String): RommSaves.Layout? {
        val (saves, states) = defaults[emulator] ?: return null
        val core = core(config)
        if (core["SaveFilenameFormat"].let { it != null && it != "1" }) return null
        val saveDir = folder(rootfs, data, core["SaveSRAMPath"], saves) ?: return null
        val stateDir = folder(rootfs, data, core["SaveStatePath"], states) ?: return null
        val root = common(saveDir.parentFile ?: return null, stateDir.parentFile ?: return null)
        val dirs = mapOf(RommSaves.SAVES to saveDir.relativeTo(root).invariantSeparatorsPath, RommSaves.STATES to stateDir.relativeTo(root).invariantSeparatorsPath)
        return RommSaves.Layout(
            emulator, root, dirs.values.distinct(), "", dirs,
            mapOf(RommSaves.SAVES to Regex("[^/]*-$hash\\.(eep|sra|fla|mpk)"), RommSaves.STATES to Regex("[^/]*-$hash\\.st[0-9]")),
        )
    }
}
