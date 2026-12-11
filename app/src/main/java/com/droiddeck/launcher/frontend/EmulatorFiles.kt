package com.droiddeck.launcher.frontend

import java.io.File

object EmulatorFiles {
    class Need(
        val name: String?, val folders: List<String>, val files: List<String>, val target: String, val firmware: Boolean = false, val inApp: Boolean = false,
        val bios: Boolean = false, val xemuKey: String? = null, val installedAs: String? = null,
        val match: ((File) -> Boolean)? = null, val inGames: Boolean = false,
    ) {
        val id: String get() = listOf(name, xemuKey, target, firmware, folders.joinToString("/"), files.joinToString("/")).joinToString("\n")
    }

    class Status(val need: Need, val found: Boolean, val installed: Boolean, val folder: String) {
        val missing: Boolean get() = !installed && !need.inApp && !found
    }

    private val biosNames = setOf("bios", "firmware")
    private val forks = Regex(EmulatorCatalog.EDEN_FORKS)
    private val switch = listOf("switch")
    private val keys = listOf("prod.keys", "title.keys")
    private val xbox = listOf("xbox")

    /** Which of xemu's file settings [f] fits, by the rules droiddeck-pad-defaults fills them with (xemu_bios). */
    fun xemuKey(f: File): String? {
        val low = f.name.lowercase()
        return when {
            low.startsWith("mcpx") && low.endsWith(".bin") -> "bootrom_path"
            low.endsWith(".qcow2") -> "hdd_path"
            low.endsWith(".bin") && f.length() in FLASH_SIZES -> FLASH
            else -> null
        }
    }

    private fun xemuSetting(toml: File, key: String): String? {
        var inFiles = false
        toml.takeIf { it.isFile }?.readLines()?.forEach { line ->
            val t = line.trim()
            if (t.startsWith("[")) inFiles = t == "[sys.files]"
            else if (inFiles && t.substringBefore('=').trim() == key) return t.substringAfter('=').trim().trim('"', '\'').takeIf { it.isNotEmpty() }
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
                    Need(null, xbox, listOf("Complex_4627.bin"), toml, xemuKey = FLASH),
                    Need(null, xbox, listOf("mcpx_1.0.bin"), toml, xemuKey = "bootrom_path"),
                    Need(null, xbox, listOf("xbox_hdd.qcow2"), toml, xemuKey = "hdd_path"),
                )
            }
            "duckstation" -> listOf(Need("PS1", listOf("psx", "ps1"), emptyList(), "", bios = true, match = { it.length() == 512L shl 10 }))
            "armsx2" -> listOf(Need("PS2", listOf("ps2"), emptyList(), "", bios = true, match = { it.length() in (4L shl 20)..(8L shl 20) }))
            "cemu" -> listOf(Need("keys.txt", listOf("wiiu", "wii u"), listOf("keys.txt"), "root/.local/share/Cemu"))
            "rpcs3", "rpcs3-flatpak" -> listOf(
                Need(null, listOf("ps3"), listOf("PS3UPDAT.PUP"), "${config("rpcs3")}/dev_flash/vsh/etc", inApp = e.id != "rpcs3", installedAs = "version.txt"),
            )
            "retroarch" -> e.plays.flatMap { play ->
                val core = play.runners.firstOrNull { it.key == play.chosen }?.core ?: return@flatMap emptyList()
                val system = RetroArchCores.chosen(play.key, RetroArchCores.CHOICE + core) ?: return@flatMap emptyList()
                val folders = Library.systemFor(play.key)?.folders ?: listOf(play.key)
                if (system.core == "fbneo") return@flatMap listOf(Need(play.name, folders, listOf(NEOGEO), "", bios = true, inGames = true))
                RetroArchCores.firmwareEach(system)?.let { each ->
                    return@flatMap each.map { Need(play.name, folders, listOf(it), RetroArchCores.SYSTEM_DIR, bios = true) }
                }
                listOfNotNull(RetroArchCores.firmware(system)?.let { Need(play.name, folders, it, RetroArchCores.SYSTEM_DIR, bios = true) })
            }
            else -> emptyList()
        }
    }

    private fun held(romsRoot: File?, folders: List<String>): List<File> =
        romsRoot?.listFiles { f -> f.isDirectory && f.name.lowercase() in folders }.orEmpty().sortedBy { it.name.lowercase() }
            .flatMap { dir -> dir.listFiles { f -> f.isDirectory && f.name.lowercase() in biosNames }.orEmpty().sortedBy { it.name.lowercase() } }

    fun status(rootfs: File, romsRoot: File?, e: Library.Emulator): List<Status> = needs(e).map { need ->
        val systems = romsRoot?.list()?.sorted()?.filter { it.lowercase() in need.folders }.orEmpty()
        val system = systems.firstOrNull() ?: need.folders.first()
        val held = if (need.inGames) systems.map { File(romsRoot, it) }.filter { it.isDirectory } else held(romsRoot, need.folders)
        val holding = if (need.inGames) held.firstOrNull { dir -> need.files.any { File(dir, it).isFile } } else held.firstOrNull()
        val folder = holding?.relativeTo(romsRoot!!)?.path ?: if (need.inGames) system else "$system/bios"
        val target = File(rootfs, need.target)
        need.xemuKey?.let { key ->
            val found = held.any { dir -> dir.listFiles().orEmpty().any { it.isFile && xemuKey(it) == key } }
            val set = xemuSetting(target, key)?.let { p ->
                if (romsRoot != null && p.startsWith(RomScope.ROMS)) File(romsRoot, p.removePrefix(RomScope.ROMS)) else File(rootfs, p.removePrefix("/"))
            }
            return@map Status(need, found, set?.isFile == true, folder)
        }
        if (need.target.isEmpty()) {
            val found = held.any { dir -> dir.listFiles().orEmpty().any { f -> f.isFile && (need.match?.invoke(f) ?: need.files.any { it.equals(f.name, ignoreCase = true) }) } }
            return@map Status(need, found, false, folder)
        }
        val found = if (need.firmware) held.any { dir -> dir.listFiles { f -> f.isFile && f.name.lowercase().endsWith(".zip") }.orEmpty().isNotEmpty() }
            else held.any { dir -> required(need).any { File(dir, it).isFile || need.bios && RetroArchCores.heldAs(dir, it) } }
        val installed = if (need.firmware) !target.list().isNullOrEmpty() else (need.installedAs?.let(::listOf) ?: required(need)).any { File(target, it).isFile }
        Status(need, found && !need.inApp, installed, folder)
    }

    // A BIOS is any one of its names; other needs list the file itself first and then what may come with it (title.keys).
    private fun required(need: Need) = if (need.bios) need.files else need.files.take(1)

    // One copy at a time: two of the same file would write the same part file and each remove the other's.
    @Synchronized fun place(romsRoot: File, st: Status, picked: File): File {
        val dir = File(romsRoot, st.folder).apply { mkdirs() }
        if (picked.length() > limit(st.need)) throw Unfit(tooLarge = true)
        if (!fits(st.need, picked)) throw Unfit(tooLarge = false)
        val name = named(st.need, picked) ?: throw Unfit(tooLarge = false)
        val out = File(dir, name)
        val part = File(dir, ".$name.part")
        (st.need.files + name).forEach { File(dir, ".$it.part").delete() }
        try {
            picked.inputStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            check(part.renameTo(out)) { "could not move $part" }
        } finally {
            part.delete()
        }
        return out
    }

    class Unfit(val tooLarge: Boolean) : IllegalArgumentException()

    // A folder picked for several files at once gives each missing one the file it holds under that file's own name.
    fun placeFrom(romsRoot: File, statuses: List<Status>, dir: File): Int {
        val files = dir.walkTopDown().maxDepth(3).filter { it.isFile }.take(4096).toList()
        return statuses.filter { it.missing }.count { st ->
            val picked = files.firstOrNull { f ->
                f.length() <= limit(st.need) && (named(st.need, f, byName = true) != null ||
                    st.need.bios && st.need.files.size > 1 && RetroArchCores.namedBySum(f, st.need.files) != null)
            } ?: return@count false
            runCatching { place(romsRoot, st, picked) }.isSuccess
        }
    }

    private val copyMark = Regex(" ?\\(\\d+\\)(?=\\.[^.]*$)")

    // A BIOS with several names has one per region: a file under another name is saved only as the region its MD5 proves.
    private fun named(need: Need, picked: File, byName: Boolean = false): String? {
        val own = setOf(picked.name, picked.name.replace(copyMark, ""))
        need.files.firstOrNull { listed -> own.any { it.equals(listed, ignoreCase = true) } }?.let { return it }
        if (byName) return null
        if (need.bios && need.files.size > 1) return RetroArchCores.namedBySum(picked, need.files)
        return need.files.firstOrNull()?.takeIf { !need.firmware } ?: picked.name
    }

    private fun fits(need: Need, picked: File): Boolean = when {
        need.match != null -> need.match.invoke(picked)
        need.xemuKey == FLASH -> picked.length() in FLASH_SIZES
        need.xemuKey == "hdd_path" -> starts(picked, QCOW2)
        need.xemuKey != null -> picked.length() > 0
        need.firmware || need.files.any { it.endsWith(".zip", ignoreCase = true) } -> starts(picked, ZIP)
        need.installedAs != null -> starts(picked, PUP)
        !need.bios -> text(picked)
        else -> picked.length() > 0
    }

    private fun head(file: File, size: Int): ByteArray = file.inputStream().use { input -> ByteArray(size).let { it.copyOf(maxOf(0, input.read(it))) } }

    private fun starts(file: File, magic: ByteArray) = head(file, magic.size).contentEquals(magic)

    // Key files are lines of text.
    private fun text(file: File) = head(file, 4096).let { it.isNotEmpty() && it.none { b -> b == 0.toByte() } }

    private fun limit(need: Need): Long = when {
        need.xemuKey == "hdd_path" -> 16L shl 30
        need.firmware || need.installedAs != null -> 2L shl 30
        else -> 256L shl 20
    }

    private const val FLASH = "flashrom_path"
    private val FLASH_SIZES = setOf(262144L, 1048576L)

    private const val NEOGEO = "neogeo.zip"
    private val ZIP = byteArrayOf(0x50, 0x4b, 0x03, 0x04)
    private val PUP = "SCEUF".toByteArray()
    private val QCOW2 = byteArrayOf(0x51, 0x46, 0x49, 0xfb.toByte())
}
