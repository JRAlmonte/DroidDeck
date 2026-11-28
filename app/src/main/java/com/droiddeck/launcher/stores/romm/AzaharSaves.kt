package com.droiddeck.launcher.stores.romm

import java.io.File

/**
 * Where Azahar keeps a 3DS game's save and states, in its data folder. The save is the folder
 * `sdmc/Nintendo 3DS/<zeros>/<zeros>/title/<high>/<low>/data` (the save, `00000001`, and its format, `00000001.metadata`);
 * states are `states/<title id>.<slot>.cst`.
 */
internal object AzaharSaves {
    private const val ZEROS = "00000000000000000000000000000000"
    private val TITLE_ID = Regex("[0-9A-F]{16}")

    fun validTitleId(id: String): Boolean = TITLE_ID.matches(id)

    fun saveFolder(data: File, titleId: String): File =
        File(data, "sdmc/Nintendo 3DS/$ZEROS/$ZEROS/title/${titleId.take(8).lowercase()}/${titleId.takeLast(8).lowercase()}/data")

    fun layout(data: File, titleId: String): RommSaves.Layout? {
        if (!validTitleId(titleId)) return null
        val dirs = mapOf(RommSaves.SAVES to RommSaves.PACKED_DIR, RommSaves.STATES to "states")
        return RommSaves.Layout(
            "azahar", data, dirs.values.toList(), titleId, dirs,
            mapOf(RommSaves.SAVES to Regex("\\.zip"), RommSaves.STATES to Regex("\\.(0[0-9]|10)\\.cst")),
            RommPacked(File(data, "sdmc"), File(data, RommSaves.PACKED_DIR), titleId) { mapOf(titleId to saveFolder(data, titleId)) },
        )
    }
}
