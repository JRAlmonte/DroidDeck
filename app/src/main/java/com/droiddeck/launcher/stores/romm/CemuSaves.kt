package com.droiddeck.launcher.stores.romm

import java.io.File

/**
 * Where Cemu keeps a Wii U game's save: the folder `usr/save/00050000/<low half of the title id>` of its MLC, which holds
 * every account's save (`user/<persistent id>`), the shared one (`user/common`) and `meta`. Cemu has no save states.
 */
internal object CemuSaves {
    const val SETTINGS = "root/.config/Cemu/settings.xml"
    private const val DATA = "root/.local/share/Cemu"
    private const val GAMES = "00050000"
    private const val MOST_BYTES = 1024 * 1024L
    private val LOW = Regex("(00050000)?([0-9A-F]{8})")
    private val MLC = Regex("<mlc_path>([^<]*)</mlc_path>")

    /** The low half of the title id, as RomM sends it (`10143500`) or whole (`0005000010143500`). */
    fun low(titleId: String): String? = LOW.matchEntire(titleId)?.groupValues?.get(2)

    /** Cemu's MLC: `<mlc_path>` in its settings when that is a whole path, else `mlc01` in its data folder. */
    fun mlc(rootfs: File): File? {
        val text = runCatching { File(rootfs, SETTINGS).takeIf { it.length() in 1..MOST_BYTES }?.readText() }.getOrNull().orEmpty()
        val set = MLC.find(text)?.groupValues?.get(1)?.trim().orEmpty()
        if (set.isEmpty()) return File(rootfs, "$DATA/mlc01")
        if (!set.startsWith("/") || set.split('/').any { it == ".." }) return null
        return File(rootfs, set.trimStart('/').trimEnd('/'))
    }

    fun layout(rootfs: File, titleId: String): RommSaves.Layout? {
        val low = low(titleId) ?: return null
        val mlc = mlc(rootfs) ?: return null
        val staged = File(mlc, RommSaves.PACKED_DIR)
        return RommSaves.Layout(
            "cemu", mlc, listOf(RommSaves.PACKED_DIR), low, mapOf(RommSaves.SAVES to RommSaves.PACKED_DIR),
            mapOf(RommSaves.SAVES to Regex("\\.zip")),
            RommPacked(File(mlc, "usr/save/$GAMES"), staged, low) { mapOf(low to File(mlc, "usr/save/$GAMES/${low.lowercase()}")) },
        )
    }
}
