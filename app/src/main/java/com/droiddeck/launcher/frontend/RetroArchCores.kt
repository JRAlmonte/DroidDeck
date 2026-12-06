package com.droiddeck.launcher.frontend

object RetroArchCores {
    class System(val name: String, val folders: List<String>, val exts: Set<String>, val core: String, val covers: String? = null,
        val hidden: Set<String> = emptySet(), val arcadeNames: Boolean = false)

    const val CORES_DIR = "/usr/lib/aarch64-linux-gnu/libretro"
    private const val SUFFIX = "_libretro.so"
    const val CHOICE = "retroarch:"
    const val SYSTEM_DIR = "root/.config/retroarch/system"

    // FBNeo's BIOS sets (isbios in its arcade DAT); they sit beside the games and are not games.
    private val FBNEO_BIOS = setOf("atarisy1", "bubsys", "cchip", "decocass", "isgsm", "midssio", "namcoc69", "namcoc70", "namcoc75",
        "system22", "neogeo", "neocdz", "nmk004", "pgm", "model1io2", "model1io", "skns", "systemy2", "konamigx", "ym2608")

    // Only systems whose cores droiddeck-emulators installs.
    val systems = listOf(
        System("NES", listOf("nes", "famicom"), setOf("nes", "fds", "unf", "unif", "zip", "7z"), "nestopia", "Nintendo_-_Nintendo_Entertainment_System"),
        System("SNES", listOf("snes", "sfc"), setOf("sfc", "smc", "fig", "swc", "zip", "7z"), "snes9x", "Nintendo_-_Super_Nintendo_Entertainment_System"),
        System("Game Boy", listOf("gb"), setOf("gb", "zip", "7z"), "gambatte", "Nintendo_-_Game_Boy"),
        System("Game Boy Color", listOf("gbc"), setOf("gbc", "gb", "zip", "7z"), "gambatte", "Nintendo_-_Game_Boy_Color"),
        System("Game Boy Advance", listOf("gba"), setOf("gba", "zip", "7z"), "mgba", "Nintendo_-_Game_Boy_Advance"),
        System("Genesis", listOf("genesis", "megadrive", "md"), setOf("md", "gen", "smd", "bin", "zip", "7z"), "genesis_plus_gx", "Sega_-_Mega_Drive_-_Genesis"),
        System("Master System", listOf("mastersystem", "sms"), setOf("sms", "zip", "7z"), "genesis_plus_gx", "Sega_-_Master_System_-_Mark_III"),
        System("Game Gear", listOf("gamegear", "gg"), setOf("gg", "zip", "7z"), "genesis_plus_gx", "Sega_-_Game_Gear"),
        System("SG-1000", listOf("sg1000"), setOf("sg", "zip", "7z"), "genesis_plus_gx", "Sega_-_SG-1000"),
        System("PC Engine", listOf("pcengine", "pce", "tg16"), setOf("pce", "zip", "7z"), "mednafen_pce_fast", "NEC_-_PC_Engine_-_TurboGrafx_16"),
        System("Sega CD", listOf("segacd", "megacd"), setOf("cue", "chd", "iso", "m3u"), "genesis_plus_gx", "Sega_-_Mega-CD_-_Sega_CD"),
        System("PC Engine CD", listOf("pcenginecd", "pcecd", "tgcd"), setOf("cue", "chd", "ccd", "m3u"), "mednafen_pce_fast", "NEC_-_PC_Engine_CD_-_TurboGrafx-CD"),
        System("Virtual Boy", listOf("virtualboy", "vb"), setOf("vb", "vboy", "zip", "7z"), "mednafen_vb", "Nintendo_-_Virtual_Boy"),
        System("WonderSwan", listOf("wonderswan", "wswan"), setOf("ws", "zip", "7z"), "mednafen_wswan", "Bandai_-_WonderSwan"),
        System("WonderSwan Color", listOf("wonderswancolor", "wsc"), setOf("wsc", "zip", "7z"), "mednafen_wswan", "Bandai_-_WonderSwan_Color"),
        System("Arcade", listOf("arcade", "fbneo"), setOf("zip", "7z"), "fbneo", "FBNeo_-_Arcade_Games", FBNEO_BIOS, arcadeNames = true),
        System("Neo Geo", listOf("neogeomvs", "neogeoaes", "neogeo"), setOf("zip", "7z"), "fbneo", "FBNeo_-_Arcade_Games", FBNEO_BIOS, arcadeNames = true),
        System("Atari 2600", listOf("atari2600"), setOf("a26", "bin", "zip", "7z"), "stella", "Atari_-_2600"),
        System("Atari 5200", listOf("atari5200"), setOf("a52", "bin", "zip", "7z"), "atari800", "Atari_-_5200"),
        System("Atari 7800", listOf("atari7800"), setOf("a78", "bin", "zip", "7z"), "prosystem", "Atari_-_7800"),
        System("Jaguar", listOf("jaguar", "atarijaguar"), setOf("j64", "jag", "rom", "abs", "cof", "prg", "zip", "7z"), "virtualjaguar", "Atari_-_Jaguar"),
        System("Saturn", listOf("saturn"), setOf("cue", "ccd", "chd", "iso", "mds", "m3u"), "yabasanshiro", "Sega_-_Saturn"),
    )

    val alternatives = listOf(
        System("Game Boy", listOf("gb"), setOf("gb"), "sameboy"),
        System("Game Boy Color", listOf("gbc"), setOf("gbc", "gb"), "sameboy"),
        System("DS", listOf("ds", "nds"), setOf("nds"), "desmume", "Nintendo_-_Nintendo_DS"),
        System("PS1", listOf("ps1", "psx"), setOf("cue", "chd", "m3u", "pbp", "ccd"), "mednafen_psx", "Sony_-_PlayStation"),
        System("Saturn", listOf("saturn"), setOf("cue", "ccd", "chd", "toc", "m3u"), "mednafen_saturn", "Sega_-_Saturn"),
    )

    val folders: Set<String> = systems.flatMap { it.folders }.toSet()

    private val firmware = mapOf(
        "Sega CD" to listOf("bios_CD_U.bin", "bios_CD_E.bin", "bios_CD_J.bin"),
        "PC Engine CD" to listOf("syscard3.pce"),
        "Atari 5200" to listOf("5200.rom"),
    )

    private val coreFirmware = mapOf(
        "mednafen_psx" to listOf("scph5501.bin", "scph5500.bin", "scph5502.bin"),
        "yabasanshiro" to listOf("saturn_bios.bin"),
        "mednafen_saturn" to listOf("mpr-17933.bin", "sega_101.bin"),
    )

    // Saturn BIOS dumps keep many names, so a held file counts by its MD5 too (as droiddeck-pad-defaults copies them).
    private const val SATURN_US = "3240872c70984b6cbfda1586cab68dbe"
    private val firmwareSums = mapOf(
        "saturn_bios.bin" to setOf("af5828fdff51384f99b3c4926be27762", SATURN_US),
        "mpr-17933.bin" to setOf(SATURN_US),
        "sega_101.bin" to setOf("85ec9ca47d8f6807718151cbcca8b964"),
    )

    fun heldAs(dir: java.io.File, name: String, table: Map<String, Set<String>> = firmwareSums): Boolean {
        val sums = table[name] ?: return false
        return dir.listFiles { f -> f.isFile && f.length() in 1..(4L shl 20) }.orEmpty().any { md5(it) in sums }
    }

    private fun md5(file: java.io.File): String {
        val digest = java.security.MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun firmware(system: System): List<String>? = coreFirmware[system.core] ?: firmware[system.name]

    fun forFolder(folder: String): System? = folder.lowercase().let { name -> systems.firstOrNull { name in it.folders } }

    fun listed(folder: String): System? = forFolder(folder) ?: folder.lowercase().let { name -> alternatives.firstOrNull { name in it.folders } }

    fun chosen(folder: String, choice: String?): System? =
        choice?.takeIf { it.startsWith(CHOICE) }?.removePrefix(CHOICE)?.let { core ->
            val name = folder.lowercase()
            (systems + alternatives).firstOrNull { it.core == core && name in it.folders }
        }

    fun corePath(core: String): String = "$CORES_DIR/$core$SUFFIX"

    fun contentPath(rom: java.io.File, guestPath: String, core: String?): String {
        if (core == null || !RomArchive.isArchive(rom.name)) return guestPath
        val folder = guestPath.removePrefix(RomScope.ROMS).substringBefore('/')
        val system = (systems + alternatives).firstOrNull { it.core == core && folder.lowercase() in it.folders } ?: return guestPath
        return RomArchive.member(rom, system.exts)?.let { "$guestPath#$it" } ?: guestPath
    }

    fun launchArgs(guestPath: String, core: String?): List<String> =
        core?.let { listOf("-f", "-L", corePath(it), guestPath) } ?: listOf(guestPath)
}
