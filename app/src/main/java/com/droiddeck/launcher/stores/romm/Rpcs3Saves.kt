package com.droiddeck.launcher.stores.romm

import java.io.File

/**
 * Where RPCS3 keeps a game's saves and states. Saves are folders named after the game's serial with a suffix of the
 * game's own, under `dev_hdd0/home/<user>/savedata`; `vfs.yml` can move `dev_hdd0`, and the user is the one RPCS3's
 * user manager made active. States are files under `savestates/<serial>` in the settings folder itself.
 */
internal object Rpcs3Saves {
    /** The settings folder of DroidDeck's own RPCS3 AppImage. */
    const val BUNDLED = "root/.config/rpcs3"
    const val DEFAULT_USER = "00000001"
    const val VFS = "vfs.yml"
    const val PERSISTENT = "GuiConfigs/persistent_settings.dat"
    private const val EMULATOR_DIR = "\$(EmulatorDir)"
    private const val HDD0 = "/dev_hdd0/"
    private const val MOST_BYTES = 1024 * 1024L
    private val SERIAL = Regex("[A-Z]{4}[0-9]{5}")
    private val USER = Regex("[0-9]{8}")

    fun validTitleId(id: String): Boolean = SERIAL.matches(id)

    private fun text(file: File): String? = runCatching { file.takeIf { it.length() in 1..MOST_BYTES }?.readText() }.getOrNull()

    /** The top-level `key: value` lines of `vfs.yml`. */
    private fun vfs(config: File): Map<String, String> = text(File(config, VFS)).orEmpty().lines()
        .filter { it.isNotEmpty() && !it[0].isWhitespace() && !it.startsWith("#") && ": " in "$it " }
        .associate { line ->
            val key = line.substringBefore(": ").trim().removeSurrounding("\"").removeSurrounding("'")
            key to line.substringAfter(": ", "").trim().removeSurrounding("\"").removeSurrounding("'")
        }

    private fun slashed(path: String) = if (path.endsWith("/")) path else "$path/"

    /** `dev_hdd0` as RPCS3 resolves it; null when `vfs.yml` puts it somewhere that is not a path in the runtime. */
    fun hdd0(rootfs: File, config: File): File? {
        val entries = vfs(config)
        val guestConfig = "/" + config.relativeTo(rootfs).invariantSeparatorsPath
        val emulatorDir = slashed(entries[EMULATOR_DIR].orEmpty().ifEmpty { guestConfig })
        val path = entries[HDD0].orEmpty().ifEmpty { "${EMULATOR_DIR}dev_hdd0/" }.replace(EMULATOR_DIR, emulatorDir)
        if (!path.startsWith("/") || path.split('/').any { it == ".." }) return null
        return File(rootfs, path.trimStart('/').trimEnd('/'))
    }

    /** The user RPCS3 starts as, from the `[Users]` group of its persistent settings. */
    fun user(config: File): String {
        var inUsers = false
        for (line in text(File(config, PERSISTENT)).orEmpty().lines()) {
            val t = line.trim()
            if (t.startsWith("[")) inUsers = t == "[Users]"
            else if (inUsers && t.substringBefore('=').trim() == "active_user") {
                val user = t.substringAfter('=').trim().removeSurrounding("\"")
                return user.takeIf { USER.matches(it) && it != "00000000" } ?: DEFAULT_USER
            }
        }
        return DEFAULT_USER
    }

    private fun relative(root: File, folder: File) = folder.relativeTo(root).invariantSeparatorsPath

    private fun common(a: File, b: File): File {
        val x = a.absoluteFile.invariantSeparatorsPath.split('/')
        val y = b.absoluteFile.invariantSeparatorsPath.split('/')
        val same = x.zip(y).takeWhile { (p, q) -> p == q }.size
        return File(x.take(same).joinToString("/").ifEmpty { "/" })
    }

    private val suffix = mapOf(
        RommSaves.SAVES to Regex("[A-Za-z0-9_-]*\\.zip"),
        RommSaves.STATES to Regex("_[0-9A-Za-z]_[0-9]+\\.SAVESTAT(\\.zst|\\.gz)?"),
    )

    /** [name] is what the game's save folders start with, [serial] the game's id, which its states are named by. */
    fun layout(rootfs: File, config: File, name: String, serial: String): RommSaves.Layout? {
        val hdd0 = hdd0(rootfs, config) ?: return null
        val home = File(hdd0, "home/${user(config)}")
        val staged = File(home, RommSaves.PACKED_DIR)
        val states = File(config, "savestates/$serial")
        val root = common(home, config)
        val dirs = mapOf(RommSaves.SAVES to relative(root, staged), RommSaves.STATES to relative(root, states))
        return RommSaves.Layout(
            "rpcs3", root, dirs.values.toList(), name, dirs, suffix,
            RommPacked(File(home, "savedata"), staged, name), mapOf(RommSaves.STATES to serial),
        )
    }
}
