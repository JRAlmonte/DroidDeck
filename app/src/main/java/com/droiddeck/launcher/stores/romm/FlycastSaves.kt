package com.droiddeck.launcher.stores.romm

import java.io.File

/**
 * Where Flycast keeps a Dreamcast game's VMU and states: both in its data folder unless its settings name other folders.
 * With a VMU per game (`PerGameVmu`, on by default) port A1's is `<product number>_vmu_save_A1.bin`, the product number
 * from the disc's IP.BIN; states are named after the game's file, `<name>.state` and `<name>_<n>.state`.
 */
internal object FlycastSaves {
    private const val MOST_BYTES = 1024 * 1024L
    private const val INVALID = " /\\:*?|<>\""
    private val PRODUCT = Regex("[A-Za-z0-9][A-Za-z0-9 ._-]{0,9}")

    private fun config(folder: File?): Map<String, String> {
        val text = folder?.let { runCatching { File(it, "emu.cfg").takeIf { f -> f.length() in 1..MOST_BYTES }?.readText() }.getOrNull() }.orEmpty()
        var inConfig = false
        val found = HashMap<String, String>()
        for (line in text.lines()) {
            val t = line.trim()
            if (t.startsWith("[")) inConfig = t == "[config]"
            else if (inConfig && '=' in t) found[t.substringBefore('=').trim()] = t.substringAfter('=').trim()
        }
        return found
    }

    /** The name Flycast gives the game's own VMU, before `_vmu_save_A1.bin`: the product number with what a file name cannot hold as `_`. */
    fun vmuName(productNumber: String): String? =
        productNumber.trim().takeIf { PRODUCT.matches(it) }?.map { if (it in INVALID) '_' else it }?.joinToString("")

    private fun off(value: String?) = value?.lowercase() in setOf("no", "false", "0")

    /** [config] and [data] are Flycast's settings and data folders, [base] the game's file name without its extension. */
    fun layout(config: File?, data: File, base: String, productNumber: String?): RommSaves.Layout? {
        val settings = config(config)
        val vmu = productNumber?.let(::vmuName)?.takeIf { !off(settings["PerGameVmu"]) && settings["Dreamcast.VMUPath"].isNullOrEmpty() }
        val dirs = buildMap {
            if (vmu != null) put(RommSaves.SAVES, "")
            if (settings["Dreamcast.SavestatePath"].isNullOrEmpty()) put(RommSaves.STATES, "")
        }
        if (dirs.isEmpty()) return null
        return RommSaves.Layout(
            "flycast", data, null, base, dirs, mapOf(RommSaves.SAVES to VMU, RommSaves.STATES to STATES),
            bases = vmu?.let { mapOf(RommSaves.SAVES to it) }.orEmpty(),
        )
    }

    private val VMU = Regex("_vmu_save_A1\\.bin")
    private val STATES = Regex("(_[1-9][0-9]?)?\\.state")
}
