package com.droiddeck.launcher.frontend

import com.droiddeck.launcher.runtime.UserApps

object EmulatorCatalog {
    class Entry(
        val id: String, val name: String, val system: String, val folders: List<String>, val exts: Set<String>,
        val flatpak: String, private val match: Regex, val romArgs: List<String> = emptyList(), val userCommand: String? = null,
        val offered: Boolean = true, val covers: List<String> = emptyList(),
    ) {
        fun matches(appId: String, appName: String): Boolean = match.containsMatchIn(appId) || match.containsMatchIn(appName)
    }

    const val EDEN_FORKS = "citron|sudachi|suyu|yuzu"

    private val SWITCH = setOf("nsp", "xci", "nca", "nro", "nso")

    // simple64 is end-of-life on Flathub and its source is gone: an installed one still plays, no new installs.
    val all = listOf(
        Entry("ryujinx", "Ryujinx", "Switch", listOf("switch"), SWITCH, "io.github.ryubing.Ryujinx", Regex("(?i)ryujinx|ryubing"), listOf("--fullscreen"),
            userCommand = "ryujinx-wrapper"),
        Entry("eden", "Eden", "Switch", listOf("switch"), SWITCH, "dev.eden_emu.eden", Regex("(?i)\\beden\\b|eden_emu|$EDEN_FORKS"), listOf("-f", "-g")),
        Entry("azahar", "Azahar", "3DS", listOf("3ds", "n3ds", "new-nintendo-3ds"),
            setOf("3ds", "3dsx", "app", "axf", "cci", "cia", "cxi", "elf", "z3dsx", "zcci", "zcxi"), "org.azahar_emu.Azahar", Regex("(?i)azahar"),
            covers = listOf("Nintendo_-_Nintendo_3DS")),
        Entry("flycast", "Flycast", "Dreamcast", listOf("dreamcast", "dc"), setOf("cdi", "chd", "cue", "gdi", "m3u"), "org.flycast.Flycast", Regex("(?i)flycast"),
            covers = listOf("Sega_-_Dreamcast")),
        Entry("rmg", "Rosalie's Mupen GUI", "N64", listOf("n64"), setOf("z64", "n64", "v64", "ndd", "zip", "7z"), "com.github.Rosalie241.RMG",
            Regex("(?i)\\bRMG\\b|rosalie"), listOf("--nogui", "-q"), covers = listOf("Nintendo_-_Nintendo_64")),
        Entry("simple64", "simple64", "N64", listOf("n64"), setOf("z64", "n64", "v64"), "io.github.simple64.simple64", Regex("(?i)simple64"), listOf("--nogui"),
            offered = false, covers = listOf("Nintendo_-_Nintendo_64")),
        Entry("rpcs3-flatpak", "RPCS3", "PS3", listOf("ps3"), setOf("iso"), "net.rpcs3.RPCS3", Regex("(?i)rpcs3"), listOf("--no-gui"),
            covers = listOf("Sony_-_PlayStation_3")),
        Entry("ppsspp-flatpak", "PPSSPP", "PSP", listOf("psp"), setOf("iso", "cso", "pbp", "chd"), "org.ppsspp.PPSSPP", Regex("(?i)ppsspp"),
            covers = listOf("Sony_-_PlayStation_Portable")),
        Entry("xemu", "xemu", "Xbox", listOf("xbox"), setOf("iso", "xiso"), "app.xemu.xemu", Regex("(?i)xemu"), listOf("-dvd_path"),
            covers = listOf("Microsoft_-_Xbox")),
    )

    fun of(app: UserApps.App): Entry? =
        if (app.kind == UserApps.Kind.SCRIPT) null else all.firstOrNull { it.matches(app.key.substringAfter(':'), app.name) }
}
