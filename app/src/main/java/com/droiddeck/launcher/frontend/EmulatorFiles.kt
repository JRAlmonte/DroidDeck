package com.droiddeck.launcher.frontend

import java.io.File

object EmulatorFiles {
    class Need(
        val name: String?, val folders: List<String>, val files: List<String>, val target: String, val firmware: Boolean = false, val inApp: Boolean = false,
        val bios: Boolean = false, val xemuKey: String? = null, val installedAs: String? = null,
    )

    class Status(val need: Need, val found: Boolean, val installed: Boolean, val folder: String)

    private val biosNames = setOf("bios", "firmware")
    private val forks = Regex("citron|sudachi|suyu|yuzu")
    private val switch = listOf("switch")
    private val keys = listOf("prod.keys", "title.keys")
    private val xbox = listOf("xbox")

    /** Which of xemu's file settings [f] fits, by the rules droiddeck-pad-defaults fills them with (xemu_bios). */
    fun xemuKey(f: File): String? {
        val low = f.name.lowercase()
        return when {
            low.startsWith("mcpx") && low.endsWith(".bin") -> "bootrom_path"
            low.endsWith(".qcow2") -> "hdd_path"
            low.endsWith(".bin") && f.length() in setOf(262144L, 1048576L) -> "flashrom_path"
            else -> null
        }
    }

    private fun xemuSetting(toml: File, key: String): String? {
        var inFiles = false
        toml.takeIf { it.isFile }?.readLines()?.forEach { line ->
            val t = line.trim()
            if (t.startsWith("[")) inFiles = t == "[sys.files]"
            else if (inFiles && t.substringBefore('=').trim() == key) return t.substringAfter('=').trim().trim('"').takeIf { it.isNotEmpty() }
        }
        return null
    }

    fun needs(e: Library.Emulator): List<Need> {
        val flatpak = e.appKey?.takeIf { it.startsWith("flatpak:") }?.removePrefix("flatpak:")
        fun config(name: String) = if (flatpak != null) "root/.var/app/$flatpak/config/$name" else "root/.config/$name"
        fun data(name: String) = if (flatpak != null) "root/.var/app/$flatpak/data/$name" else "root/.local/share/$name"
        return when (e.catalog ?: e.id) {
            "ryujinx" -> listOf(
                Need("prod.keys", switch, keys, "${config("Ryujinx")}/system"),
                Need(null, switch, emptyList(), "${config("Ryujinx")}/bis/system/Contents/registered", firmware = true),
            )
            "eden" -> {
                val name = forks.find("${e.appKey} ${e.name}".lowercase())?.value ?: "eden"
                listOf(
                    Need("prod.keys", switch, keys, "${data(name)}/keys"),
                    Need(null, switch, emptyList(), "${data(name)}/nand/system/Contents/registered", firmware = true),
                )
            }
            "xemu" -> {
                val toml = "${data("xemu/xemu")}/xemu.toml"
                listOf(
                    Need(null, xbox, listOf("Complex_4627.bin"), toml, xemuKey = "flashrom_path"),
                    Need(null, xbox, listOf("mcpx_1.0.bin"), toml, xemuKey = "bootrom_path"),
                    Need(null, xbox, listOf("xbox_hdd.qcow2"), toml, xemuKey = "hdd_path"),
                )
            }
            "cemu" -> listOf(Need("keys.txt", listOf("wiiu", "wii u"), listOf("keys.txt"), "root/.local/share/Cemu"))
            "rpcs3", "rpcs3-flatpak" -> listOf(
                Need(null, listOf("ps3"), listOf("PS3UPDAT.PUP"), "${config("rpcs3")}/dev_flash/vsh/etc", inApp = flatpak != null || e.id != "rpcs3", installedAs = "version.txt"),
            )
            "retroarch" -> e.plays.mapNotNull { play ->
                val core = play.runners.firstOrNull { it.key == play.chosen }?.core ?: return@mapNotNull null
                val system = RetroArchCores.chosen(play.key, RetroArchCores.CHOICE + core) ?: return@mapNotNull null
                val files = RetroArchCores.firmware(system) ?: return@mapNotNull null
                Need(play.name, Library.systemFor(play.key)?.folders ?: listOf(play.key), files, RetroArchCores.SYSTEM_DIR, bios = true)
            }
            else -> emptyList()
        }
    }

    fun held(romsRoot: File?, folders: List<String>): List<File> =
        romsRoot?.listFiles { f -> f.isDirectory && f.name.lowercase() in folders }.orEmpty().sortedBy { it.name.lowercase() }
            .flatMap { dir -> dir.listFiles { f -> f.isDirectory && f.name.lowercase() in biosNames }.orEmpty().sortedBy { it.name.lowercase() } }

    fun status(rootfs: File, romsRoot: File?, e: Library.Emulator): List<Status> = needs(e).map { need ->
        val held = held(romsRoot, need.folders)
        val target = File(rootfs, need.target)
        val folder = romsRoot?.list()?.sorted()?.firstOrNull { it.lowercase() in need.folders } ?: need.folders.first()
        need.xemuKey?.let { key ->
            val found = held.any { dir -> dir.listFiles().orEmpty().any { it.isFile && xemuKey(it) == key } }
            val set = xemuSetting(target, key)?.let { p ->
                if (romsRoot != null && p.startsWith(RomScope.ROMS)) File(romsRoot, p.removePrefix(RomScope.ROMS)) else File(rootfs, p.removePrefix("/"))
            }
            return@map Status(need, found, set?.isFile == true, folder)
        }
        val found = if (need.firmware) held.any { dir -> dir.listFiles { f -> f.isFile && f.name.lowercase().endsWith(".zip") }.orEmpty().isNotEmpty() }
            else held.any { dir -> need.files.any { File(dir, it).isFile || need.bios && RetroArchCores.heldAs(dir, it) } }
        val installed = if (need.firmware) !target.list().isNullOrEmpty() else (need.installedAs?.let(::listOf) ?: need.files).any { File(target, it).isFile }
        Status(need, found && !need.inApp, installed, folder)
    }
}
