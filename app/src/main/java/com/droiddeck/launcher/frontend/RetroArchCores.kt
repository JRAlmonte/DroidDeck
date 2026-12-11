package com.droiddeck.launcher.frontend

object RetroArchCores {
    class System(val name: String, val folders: List<String>, val exts: Set<String>, val core: String, val covers: String? = null,
        val hidden: Set<String> = emptySet(), val arcadeNames: Boolean = false)

    private const val CORES_DIR = "/usr/lib/aarch64-linux-gnu/libretro"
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
        System("N64", listOf("n64"), setOf("z64", "n64", "v64", "zip", "7z"), "mupen64plus_next", "Nintendo_-_Nintendo_64"),
        System("Saturn", listOf("saturn"), setOf("cue", "ccd", "chd", "toc", "m3u"), "mednafen_saturn", "Sega_-_Saturn"),
        System("32X", listOf("sega32x", "32x", "sega32"), setOf("32x", "bin", "zip", "7z"), "picodrive", "Sega_-_32X"),
        System("Lynx", listOf("atarilynx", "lynx"), setOf("lnx", "lyx", "zip", "7z"), "handy", "Atari_-_Lynx"),
        System("MSX", listOf("msx", "msx1", "msx2"), setOf("rom", "mx1", "mx2", "dsk", "zip", "7z"), "fmsx", "Microsoft_-_MSX"),
    )

    val alternatives = listOf(
        System("Game Boy", listOf("gb"), setOf("gb", "zip", "7z"), "sameboy"),
        System("Game Boy Color", listOf("gbc"), setOf("gbc", "gb", "zip", "7z"), "sameboy"),
        System("DS", listOf("ds", "nds"), setOf("nds"), "melondsds", "Nintendo_-_Nintendo_DS"),
        System("PS1", listOf("ps1", "psx"), setOf("cue", "chd", "m3u", "pbp", "ccd"), "mednafen_psx", "Sony_-_PlayStation"),
    )

    val folders: Set<String> = systems.flatMap { it.folders }.toSet()

    private val coreNames = mapOf(
        "nestopia" to "Nestopia UE", "snes9x" to "Snes9x", "gambatte" to "Gambatte", "mgba" to "mGBA", "genesis_plus_gx" to "Genesis Plus GX",
        "mednafen_pce_fast" to "Beetle PCE Fast", "mednafen_vb" to "Beetle VB", "mednafen_wswan" to "Beetle Cygne", "fbneo" to "FinalBurn Neo",
        "stella" to "Stella", "atari800" to "Atari800", "prosystem" to "ProSystem", "virtualjaguar" to "Virtual Jaguar",
        "mupen64plus_next" to "Mupen64Plus-Next", "mednafen_saturn" to "Beetle Saturn", "picodrive" to "PicoDrive", "handy" to "Handy",
        "fmsx" to "fMSX", "sameboy" to "SameBoy", "melondsds" to "melonDS DS", "mednafen_psx" to "Beetle PSX",
    )

    fun coreName(core: String): String = coreNames[core] ?: core

    private val firmware = mapOf(
        "Sega CD" to listOf("bios_CD_U.bin", "bios_CD_E.bin", "bios_CD_J.bin"),
        "PC Engine CD" to listOf("syscard3.pce"),
        "Atari 5200" to listOf("5200.rom"),
    )

    private val coreFirmware = mapOf(
        "mednafen_psx" to listOf("scph5501.bin", "scph5500.bin", "scph5502.bin"),
        "mednafen_saturn" to listOf("mpr-17933.bin", "sega_101.bin"),
    )

    // Saturn BIOS dumps keep many names, so a held file counts by its MD5 too (as droiddeck-pad-defaults copies them).
    private val firmwareSums = mapOf(
        "mpr-17933.bin" to setOf("3240872c70984b6cbfda1586cab68dbe"),
        "sega_101.bin" to setOf("85ec9ca47d8f6807718151cbcca8b964"),
    )

    fun heldAs(dir: java.io.File, name: String, table: Map<String, Set<String>> = firmwareSums): Boolean {
        val sums = table[name] ?: return false
        return dir.listFiles { f -> f.isFile && f.length() in 1..(4L shl 20) }.orEmpty()
            .any { runCatching { com.droiddeck.launcher.core.Hashes.md5(it) }.getOrNull() in sums }
    }

    fun namedBySum(file: java.io.File, names: List<String>): String? {
        if (file.length() !in 1..(4L shl 20)) return null
        val sum = runCatching { com.droiddeck.launcher.core.Hashes.md5(file) }.getOrNull() ?: return null
        return names.firstOrNull { sum in firmwareSums[it].orEmpty() }
    }

    // droiddeck-pad-defaults starts fMSX as an MSX2 (retroarch_msx), which needs both files; without them it shows nothing.
    private val coreFirmwareEach = mapOf("fmsx" to listOf("MSX2.ROM", "MSX2EXT.ROM"))

    fun firmware(system: System): List<String>? = coreFirmware[system.core] ?: firmware[system.name]

    fun firmwareEach(system: System): List<String>? = coreFirmwareEach[system.core]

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
        val system = chosen(guestPath.removePrefix(RomScope.ROMS).substringBefore('/'), CHOICE + core) ?: return guestPath
        return RomArchive.member(rom, system.exts)?.let { "$guestPath#$it" } ?: guestPath
    }

    fun launchArgs(guestPath: String, core: String?): List<String> =
        core?.let { listOf("-f", "-L", corePath(it), guestPath) } ?: listOf(guestPath)
}
