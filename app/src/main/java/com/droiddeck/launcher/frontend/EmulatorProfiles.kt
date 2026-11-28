package com.droiddeck.launcher.frontend

/** Emulators that are no package of DroidDeck's own, known when one is installed as a Flatpak or an AppImage. */
object EmulatorProfiles {
    /**
     * Something the emulator cannot play without, in [folder] of its settings folder, or of its data folder when [data] is
     * set: the first of [files], or anything at all when there are none. [inApp] marks what only the emulator itself can put there,
     * unless [firmware] says how a firmware zip in the system's BIOS folder is unpacked into [folder].
     */
    class Need(
        val name: String, val folder: String, val files: List<String> = emptyList(), val inApp: Boolean = false, val data: Boolean = false,
        val firmware: EmulatorFiles.Layout? = null,
    )

    class Profile(
        val id: String, val name: String, val system: String, val folders: List<String>, val exts: Set<String>,
        val flatpak: String, private val match: Regex, val romArgs: List<String> = emptyList(),
        val config: String? = null, val needs: List<Need> = emptyList(), val data: String? = null,
    ) {
        fun matches(appId: String, appName: String): Boolean = match.containsMatchIn(appId) || match.containsMatchIn(appName)
    }

    private val EDEN_FORKS = Regex("citron|sudachi|suyu|yuzu")

    /** The folder name the matched app keeps its settings and data under: each of Eden's forks keeps its own name. */
    fun folderName(profile: Profile, appId: String, appName: String): String? =
        if (profile.id == "eden") EDEN_FORKS.find("$appId $appName".lowercase())?.value ?: "eden" else null

    private val SWITCH = setOf("nsp", "xci", "nca", "nro", "nso")

    /** RPCS3 from the Linux store; `rpcs3` is DroidDeck's own AppImage package. */
    const val RPCS3 = "rpcs3-app"

    val all = listOf(
        Profile("ryujinx", "Ryujinx", "Switch", listOf("switch"), SWITCH, "io.github.ryubing.Ryujinx",
            Regex("(?i)ryujinx|ryubing"), listOf("--fullscreen"), "Ryujinx",
            listOf(Need("prod.keys", "system", listOf("prod.keys", "title.keys")), Need("firmware", "bis/system/Contents/registered", inApp = true, firmware = EmulatorFiles.Layout.SPLIT))),
        Profile("eden", "Eden", "Switch", listOf("switch"), SWITCH, "dev.eden_emu.eden",
            Regex("(?i)\\beden\\b|eden_emu|citron|sudachi|suyu|yuzu"), listOf("-f", "-g"), config = "eden", data = "eden",
            needs = listOf(
                Need("prod.keys", "keys", listOf("prod.keys", "title.keys"), data = true),
                Need("firmware", "nand/system/Contents/registered", inApp = true, data = true, firmware = EmulatorFiles.Layout.FLAT),
            )),
        Profile("azahar", "Azahar", "3DS", listOf("3ds", "n3ds", "new-nintendo-3ds"),
            setOf("3ds", "3dsx", "app", "axf", "cci", "cxi", "elf", "z3dsx", "zcci", "zcxi"), "org.azahar_emu.Azahar", Regex("(?i)azahar"),
            data = "azahar-emu"),
        Profile("flycast", "Flycast", "Dreamcast", listOf("dreamcast", "dc"), setOf("cdi", "chd", "cue", "gdi", "m3u"),
            "org.flycast.Flycast", Regex("(?i)flycast"), config = "flycast", data = "flycast"),
        Profile("rmg", "Rosalie's Mupen GUI", "N64", listOf("n64"), setOf("z64", "n64", "v64", "ndd"),
            "com.github.Rosalie241.RMG", Regex("(?i)\\bRMG\\b|rosalie"), listOf("--nogui", "-q"), config = "RMG", data = "RMG"),
        Profile("simple64", "simple64", "N64", listOf("n64"), setOf("z64", "n64", "v64"),
            "io.github.simple64.simple64", Regex("(?i)simple64"), listOf("--nogui"), config = "mupen64plus", data = "mupen64plus"),
        Profile(RPCS3, "RPCS3", "PS3", listOf("ps3"), setOf("iso"), "net.rpcs3.RPCS3", Regex("(?i)rpcs3"), listOf("--no-gui"), "rpcs3",
            listOf(Need("firmware", "dev_flash/vsh/etc", listOf("version.txt"), inApp = true))),
        Profile("xemu", "xemu", "Xbox", listOf("xbox"), setOf("iso", "xiso"), "app.xemu.xemu", Regex("(?i)xemu"), listOf("-dvd_path")),
    )

    fun of(id: String): Profile? = all.firstOrNull { it.id == id }

    fun forFolder(folder: String): List<Profile> = folder.lowercase().let { name -> all.filter { name in it.folders } }
}
