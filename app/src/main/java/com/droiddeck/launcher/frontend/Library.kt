package com.droiddeck.launcher.frontend

import android.content.Context
import com.droiddeck.launcher.R
import com.droiddeck.launcher.runtime.LinuxRuntime
import com.droiddeck.launcher.session.GameStorage
import com.droiddeck.launcher.session.SessionPrefs
import com.droiddeck.launcher.session.SteamLibraries
import com.droiddeck.launcher.stores.steam.SteamClient
import com.droiddeck.launcher.session.SecondaryLibrary
import java.io.File

object Library {
    class SteamGame(
        val appId: Int, val name: String, val art: File?, val library: String, val gameId: Long = appId.toLong(),
        val hero: File? = null, val lastPlayed: Long = 0L,
        val gameFiles: File? = null, val protonPrefix: File? = null,
        val icon: File? = null,
        val source: String = SOURCE_STEAM,
        val storeId: String? = null,
        val logo: File? = null,
        val installedAt: Long = 0L,
        val soundtrack: Boolean = false,
        internal val addedShortcutOrigin: String? = null,
    ) {
        fun withArt(art: File?, hero: File?, icon: File?, logo: File? = this.logo) =
            SteamGame(appId, name, art, library, gameId, hero, lastPlayed, gameFiles, protonPrefix, icon, source, storeId, logo, installedAt, soundtrack, addedShortcutOrigin)

        val gameIdString: String get() = java.lang.Long.toUnsignedString(gameId)
        val launchKey: String get() = if (storeId != null) "$source:$storeId" else gameIdString
        val profileKey: String get() = when {
            source == com.droiddeck.launcher.stores.Store.BATTLENET.id -> com.droiddeck.launcher.runtime.BattleNet.APP_ID.toString()
            library == ADDED -> java.lang.Integer.toUnsignedString(appId)
            else -> appId.toString()
        }
    }
    const val ADDED = "added"
    private const val PLAYED = "added_games_played"
    const val EPIC_LAUNCHER = "epic-launcher"
    const val EPIC_LAUNCHER_NAME = "Epic Games Launcher"
    const val BATTLENET_LAUNCHER = "battlenet-launcher"
    const val XBOX_CLOUD = "xbox-cloud"
    const val SOURCE_STEAM = "steam"
    const val SOURCE_COLLECTION = "collection"

    class Rom(val name: String, val hostPath: File, val guestPath: String, val emulatorId: String, val art: File? = null)
    class Emulator(
        val id: String, val name: String, val system: String, val program: String, val installed: Boolean, val games: List<Rom>,
        val args: List<String> = emptyList(), val icon: Any? = null, val appKey: String? = null,
    ) {
        val linked: Boolean get() = appKey != null
        val art: Any get() = icon ?: iconRes
        val tileIcon: Int? get() = iconRes.takeIf { !linked }
        val systemRes: Int get() = if (id == "retroarch") R.string.content_system_many else 0
        val iconRes: Int get() = when (id) {
            "rpcs3" -> R.drawable.emu_rpcs3; "armsx2" -> R.drawable.emu_pcsx2; "dolphin" -> R.drawable.emu_dolphin
            "duckstation" -> R.drawable.emu_duckstation; "melonds" -> R.drawable.emu_melonds; "cemu" -> R.drawable.emu_cemu
            "ppsspp" -> R.drawable.emu_ppsspp; else -> R.drawable.emu_retroarch
        }
    }

    private val NOT_GAMES = setOf(
        858280,
        961940,
        993090,
        1054830,
        1070560,
        1113280,
        1161040,
        1245040,
        1391110,
        1420170,
        1493710,
        1580130,
        1628350,
        1826330,
        1887720,
        2180100,
        228980,
        2348590,
        2805730,
        3029110,
        3127680,
        3658110,
        4183110,
        4185400,
        4427310,
        4628710,
        4628740,
        4690330,
    )
    private val STEAM_CAPSULES = listOf("library_capsule.jpg", "library_600x900.jpg")
    private val STEAM_HEROES = listOf("library_hero.jpg")
    internal val STEAM_LOGOS = listOf("logo.png")
    private val STEAM_ICON = Regex("[a-fA-F0-9]{40}\\.(jpg|png)")
    private val NAME = Regex("^\\s*\"name\"\\s*\"([^\"]*)\"", RegexOption.MULTILINE)
    private val STATE = Regex("^\\s*\"StateFlags\"\\s*\"(\\d+)\"", RegexOption.MULTILINE)
    private val LAST_PLAYED = Regex("^\\s*\"LastPlayed\"\\s*\"(\\d+)\"", RegexOption.MULTILINE)
    private val PRIVATE_APPS = Regex("\"PrivateApps_\\d+\"\\s*\"\\[([^\\]]*)\\]\"")
    private val INSTALL_DIR = Regex("^\\s*\"installdir\"\\s*\"([^\"]*)\"", RegexOption.MULTILINE)

    internal fun steamLibraries(context: Context, arch: String = SessionPrefs.activeSteamClientArch(context)): List<Pair<File, String>> {
        val root = SessionPrefs.steamRoot(context, arch)
        val card = GameStorage.effective(context)
        val added = SteamLibraries.list(context).filter { it.host.isDirectory }
        val configured = if (arch == SteamClient.X86_64) {
            listOfNotNull(root to "internal", card?.let { File(it.path, GameStorage.X64_CARD_DIR) to it.label }) +
                added.map { it.x64Host to it.label }
        } else {
            listOfNotNull(root to "internal", card?.let { File(it.path) to it.label }) +
                added.map { it.host to it.label } + GameStorage.gamesFolderLibraries(context).map { it.host to it.label }
        }
        // Include folders created in Steam Storage itself. Shared games are read from the owning
        // client below, rather than treating the synthetic symlink view as the source of truth.
        val registered = SteamClient.libraries(context, arch).filter { !it.sharedView && it.host.isDirectory }
            .map { it.host to it.label.ifBlank { File(it.guest).name } }
        return (configured + registered).distinctBy { SteamLibraries.canonical(it.first) }
    }

    fun protonPrefix(
        context: Context, appId: Long, preferredLibrary: File? = null,
        libraries: List<File> = steamLibraries(context).map { it.first },
    ): File? {
        val ids = listOf(appId.toString(), java.lang.Integer.toString(appId.toInt())).distinct()
        return prefixRoots(context, libraries, preferredLibrary).asSequence()
            .flatMap { root -> ids.asSequence().map { id -> File(root, "steamapps/compatdata/$id/pfx") } }
            .firstOrNull { it.isDirectory }
    }

    fun compatdataDirs(context: Context, libraries: List<File> = steamLibraries(context).map { it.first }): List<File> =
        prefixRoots(context, libraries).map { File(it, "steamapps/compatdata") }.filter { it.isDirectory }

    private fun prefixRoots(context: Context, libraries: List<File>, preferredLibrary: File? = null): List<File> {
        val secondary = libraries.drop(1).mapNotNull { runCatching { it.canonicalPath }.getOrNull() }.toSet()
        fun prefixRoot(root: File): File = if (runCatching { root.canonicalPath }.getOrNull() in secondary)
            SecondaryLibrary.privateRoot(context.filesDir, root).takeIf { File(it, "steamapps/compatdata").isDirectory } ?: root
            else root
        return (listOfNotNull(preferredLibrary) + libraries).map(::prefixRoot)
            .distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
    }

    fun soundtracks(context: Context, arch: String = SessionPrefs.activeSteamClientArch(context)): List<SteamGame> =
        steamGames(context, arch = arch, withShared = false, soundtracks = true, soundtracksOnly = true)

    fun steamGames(
        context: Context, strictRead: Boolean = false, arch: String = SessionPrefs.activeSteamClientArch(context),
        withShared: Boolean = true, soundtracks: Boolean = false, soundtracksOnly: Boolean = false,
        onlyAppIds: Set<Int>? = null,
    ): List<SteamGame> {
        val root = SessionPrefs.steamRoot(context, arch)
        val cache = File(root, "appcache/librarycache")
        val libraries = steamLibraries(context, arch)
        val roots = libraries.map { it.first }
        val out = LinkedHashMap<Int, SteamGame>()
        val seededOrigins by lazy(LazyThreadSafetyMode.NONE) { AddedGames.seededShortcutOrigins(context) }
        for ((library, label) in libraries) {
            val steamapps = File(library, "steamapps")
            val manifests = steamapps.listFiles { f -> f.isFile && f.name.startsWith("appmanifest_") && f.name.endsWith(".acf") }
            if (strictRead && steamapps.isDirectory) check(manifests != null) { context.getString(R.string.game_sync_err_manifests) }
            manifests?.sortedBy { it.name }?.forEach { manifest ->
                    val appId = manifest.name.removePrefix("appmanifest_").removeSuffix(".acf").toIntOrNull() ?: return@forEach
                    if (appId in NOT_GAMES || out.containsKey(appId) ||
                        (onlyAppIds != null && appId !in onlyAppIds)
                    ) return@forEach
                    val text = try { manifest.readText() } catch (e: Exception) { if (strictRead) throw e; return@forEach }
                    val name = NAME.find(text)?.groupValues?.get(1)?.trim().orEmpty()
                    val flags = STATE.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    if (name.isEmpty() || flags and 4 == 0) return@forEach
                    val installDir = INSTALL_DIR.find(text)?.groupValues?.get(1)?.trim()
                        ?.takeIf { it.isNotEmpty() && it != "." && it != ".." && '/' !in it && '\\' !in it }
                    val gameFiles = installDir?.let { File(steamapps, "common/$it").takeIf(File::isDirectory) }
                    // A seeded install can use a guest symlink that Android cannot follow.
                    val addedOrigin = if (installDir == "DroidDeck-$appId") runCatching {
                        java.nio.file.Files.readSymbolicLink(File(steamapps, "common/$installDir").toPath()).toString()
                    }.getOrNull()?.let { seededOrigins[it] } else null
                    val musicFiles = if (gameFiles == null) installDir?.let { File(steamapps, "music/$it").takeIf(File::isDirectory) } else null
                    if (musicFiles != null && !soundtracks) return@forEach
                    if (soundtracksOnly && musicFiles == null) return@forEach
                    val images = SteamCacheImages(File(cache, appId.toString()))
                    val art = images.find(STEAM_CAPSULES)
                    val hero = images.find(STEAM_HEROES)
                    val lastPlayed = LAST_PLAYED.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    out[appId] = SteamGameArt.withOverrides(context, SteamGame(
                        appId, name, art ?: musicFiles?.let { Soundtrack.firstCover(context, it) }, label, hero = hero, lastPlayed = lastPlayed,
                        gameFiles = gameFiles ?: musicFiles, soundtrack = musicFiles != null,
                        protonPrefix = protonPrefix(context, appId.toLong(), library, roots),
                        icon = images.icon(),
                        logo = images.find(STEAM_LOGOS),
                        addedShortcutOrigin = addedOrigin,
                    ))
                }
        }
        if (withShared) {
            val other = if (arch == "x86_64") "arm64" else "x86_64"
            val shared = try {
                sharedApps(context, arch) - out.keys
            } catch (e: IllegalStateException) {
                if (strictRead) throw e
                emptySet()
            }
            if (shared.isNotEmpty()) {
                val otherGames = try {
                    steamGames(
                        context,
                        strictRead = strictRead,
                        arch = other,
                        withShared = false,
                        soundtracks = soundtracks,
                        onlyAppIds = shared,
                    )
                } catch (e: Exception) {
                    if (strictRead) throw e
                    emptyList()
                }
                otherGames.forEach { out[it.appId] = it }
            }
        }
        return out.values.toList()
    }

    internal fun sharedApps(context: Context, arch: String): Set<Int> {
        val view = File(LinuxRuntime.rootDir(context), "root/.droiddeck-x64/shared/${if (arch == "x86_64") "arm64" else "x86-64"}/steamapps")
        val entries = view.list()
        if (entries == null) {
            if (!view.exists()) return emptySet()
            throw IllegalStateException("Unable to read the shared Steam library.")
        }
        return entries.mapNotNull {
            Regex("appmanifest_(\\d+)\\.acf").matchEntire(it)?.groupValues?.get(1)?.toIntOrNull()
        }.toSet()
    }

    fun steamLibraryArt(context: Context): List<Pair<Int, File>> {
        val root = SessionPrefs.activeSteamRoot(context)
        val cache = File(root, "appcache/librarycache")
        val concealed = concealedSteamApps(root)
        return cache.listFiles().orEmpty().mapNotNull { dir ->
            val appId = dir.name.toIntOrNull()?.takeIf { it !in NOT_GAMES && it.toLong() !in concealed } ?: return@mapNotNull null
            steamCacheImage(cache, appId, STEAM_CAPSULES)?.let { appId to it }
        }
    }

    internal fun concealedSteamApps(root: File): Set<Long> {
        val config = AddedGames.accountConfig(root) ?: return emptySet()
        val hidden = SteamHidden.read(root)
        val private = runCatching {
            PRIVATE_APPS.find(File(config, "localconfig.vdf").readText())?.groupValues?.get(1)
                ?.split(',')?.mapNotNull { it.trim().toLongOrNull() }?.toSet()
        }.getOrNull().orEmpty()
        return hidden + private
    }

    fun fromSteamClient(g: SteamGame): Boolean = g.library != ADDED && g.source == SOURCE_STEAM

    fun launchableGames(
        context: Context, strictRead: Boolean = false, added: List<AddedGames.Game>? = null,
        arch: String = SessionPrefs.activeSteamClientArch(context),
    ): List<SteamGame> {
        val roots = steamLibraries(context, arch).map { it.first }
        val list = added ?: AddedGames.scan(context)
        var steam = steamGames(context, strictRead, arch)
        val targets = steam.filter(::fromSteamClient).map { SteamGrid.target(it, context) } + list.map { SteamGrid.target(it, context) }
        if (runCatching { SteamGrid.sync(context, targets) }.getOrDefault(false)) steam = steamGames(context, strictRead, arch)
        val claimed = claimedFolders(steam)
        val own = list.filter { g ->
            g.steamAppId != null || claimed.isEmpty() ||
                (runCatching { g.folder.canonicalPath }.getOrDefault(g.folder.absolutePath) !in claimed &&
                    AddedGames.guestPath(context, g.folder).let { it == null || it !in claimed })
        }
        val played = shortcutsLastPlayed(SessionPrefs.steamRoot(context, arch))
        return (steam + own.map { g -> addedGame(context, g, roots, played[g.appId] ?: 0L) }).distinctBy { it.gameId }
    }

    fun recordPlayed(context: Context, game: SteamGame) {
        if (game.library == ADDED) recordPlayed(context, game.gameIdString)
    }

    fun recordPlayed(context: Context, gameId: String) {
        context.getSharedPreferences(PLAYED, Context.MODE_PRIVATE).edit()
            .putLong(gameId, System.currentTimeMillis() / 1000).apply()
    }

    internal fun recordedPlay(context: Context, gameId: Long): Long =
        context.getSharedPreferences(PLAYED, Context.MODE_PRIVATE).getLong(java.lang.Long.toUnsignedString(gameId), 0L)

    internal fun shortcutsLastPlayed(root: File): Map<Long, Long> = runCatching {
        val config = AddedGames.accountConfig(root) ?: return emptyMap()
        val bytes = File(config, "shortcuts.vdf").takeIf { it.isFile }?.readBytes() ?: return emptyMap()
        val vdf = SteamAppInfo.readMap(java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN), null)
        (vdf["shortcuts"] as? Map<*, *>)?.values?.filterIsInstance<Map<*, *>>()?.mapNotNull { s ->
            fun int(key: String) = s.entries.firstOrNull { (it.key as? String).equals(key, ignoreCase = true) }
                ?.let { (it.value as? String)?.toLongOrNull() }?.and(0xFFFFFFFFL)
            val id = int("appid") ?: return@mapNotNull null
            val time = int("LastPlayTime")?.takeIf { it > 0L } ?: return@mapNotNull null
            id to time
        }?.toMap()
    }.getOrNull().orEmpty()

    fun claimedFolders(steam: List<SteamGame>): Set<String> = steam.filter(::fromSteamClient).flatMap { g ->
        val dir = g.gameFiles ?: return@flatMap emptyList()
        listOfNotNull(
            runCatching { dir.canonicalPath }.getOrNull(),
            runCatching { java.nio.file.Files.readSymbolicLink(dir.toPath()).toString() }.getOrNull(),
        )
    }.toSet()

    fun addedGame(
        context: Context, g: AddedGames.Game, roots: List<File> = steamLibraries(context).map { it.first },
        lastPlayed: Long = 0L,
    ): SteamGame =
        AddedGameArt.resolve(context, g).let { art ->
            SteamGame(
                g.steamAppId ?: g.appId.toInt(), g.name, art.portrait ?: art.header, ADDED, g.gameId,
                hero = art.hero ?: art.header, lastPlayed = maxOf(lastPlayed, recordedPlay(context, g.gameId)), gameFiles = g.folder,
                protonPrefix = if (g.source == com.droiddeck.launcher.stores.Store.BATTLENET.id) File(com.droiddeck.launcher.runtime.BattleNet.prefix(context), "pfx").takeIf { it.isDirectory }
                    else if (g.source == com.droiddeck.launcher.stores.Store.UBISOFT.id) File(com.droiddeck.launcher.stores.ubisoft.UbisoftConnect.prefix(context), "pfx").takeIf { it.isDirectory }
                    else protonPrefix(context, g.steamAppId?.toLong() ?: g.appId, libraries = roots),
                icon = art.icon?.takeIf { it.extension.lowercase() != "ico" },
                source = g.source, storeId = g.storeId,
                logo = art.logo,
                installedAt = g.folder.lastModified(),
            )
        }

    internal fun steamCacheImage(cache: File, appId: Int, names: List<String>): File? =
        SteamCacheImages(File(cache, appId.toString())).find(names)

    internal class SteamCacheImages(appDir: File) {
        private val entries = appDir.listFiles().orEmpty()
        private val dirs = listOf(appDir) + entries.filter { it.isDirectory }.sortedBy { it.name }

        fun find(names: List<String>): File? = names.asSequence()
            .flatMap { name -> dirs.asSequence().map { File(it, name) } }
            .firstOrNull { it.isFile && it.length() > 0L }

        fun icon(): File? = find(listOf("icon.jpg", "icon.png"))
            ?: entries.firstOrNull { it.isFile && STEAM_ICON.matches(it.name) }
    }

    private class Spec(val id: String, val name: String, val system: String, val program: String, val folders: List<String>, val exts: Set<String>, val atPanel: Boolean = false)
    private val specs = listOf(
        Spec("rpcs3", "RPCS3", "PS3", "/opt/appimages/rpcs3.AppImage", listOf("ps3"), setOf("iso")),
        Spec("armsx2", "ARMSX2", "PS2", "/opt/appimages/armsx2.AppImage", listOf("ps2"), setOf("iso", "chd", "cso", "gz")),
        Spec("dolphin", "Dolphin", "GameCube / Wii", "/opt/appimages/dolphin.AppImage", listOf("gc", "gamecube", "wii"), setOf("iso", "rvz", "gcz", "wbfs", "ciso")),
        Spec("duckstation", "DuckStation", "PS1", "/opt/appimages/duckstation.AppImage", listOf("ps1", "psx"), setOf("cue", "chd", "pbp", "iso", "bin", "img", "ecm", "m3u")),
        Spec("melonds", "melonDS", "DS", "/opt/appimages/melonds.AppImage", listOf("ds", "nds"), setOf("nds", "dsi"), atPanel = true),
        Spec("cemu", "Cemu", "Wii U", "/opt/appimages/cemu.AppImage", listOf("wiiu", "wii u"), setOf("wua", "wud", "wux", "rpx")),
        Spec("ppsspp", "PPSSPP", "PSP", "/usr/local/bin/PPSSPPSDL", listOf("psp"), setOf("iso", "cso", "pbp", "chd")),
        Spec("retroarch", "RetroArch", "many systems", "/usr/bin/retroarch", emptyList(), emptySet()),
    )
    private fun displayTitle(name: String): String =
        name.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "").trim().ifEmpty { name }

    private val specFolders: Set<String> = specs.flatMap { it.folders }.toSet()
    private val installedIds = mapOf(
        "rpcs3" to "rpcs3", "armsx2" to "armsx2", "dolphin" to "dolphin", "duckstation" to "duckstation",
        "melonds" to "melonds", "cemu" to "cemu", "ppsspp" to "emulators", "retroarch" to "emulators",
    )

    fun nameForProgram(program: String?): String? =
        if (program == com.droiddeck.launcher.runtime.FlatpakManager.LAUNCHER || program == com.droiddeck.launcher.runtime.AppImageManager.LAUNCHER ||
            program == com.droiddeck.launcher.runtime.UserApps.SCRIPT_LAUNCHER) {
            com.droiddeck.launcher.session.SessionState.programArgs.firstOrNull()?.let { flatpakNames[it] ?: it.substringAfterLast('.') }
        } else com.droiddeck.launcher.session.NoSteamLaunch.nameFor(program, com.droiddeck.launcher.session.SessionState.programArgs)
            ?: specs.firstOrNull { it.program == program }?.name

    val flatpakNames = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun drawsAtPanel(program: String?): Boolean = specs.any { it.program == program && it.atPanel }

    fun packageId(emulatorId: String): String? = installedIds[emulatorId]

    /** The DroidDeck packages installed when the emulators were last listed; null until then, when every one counts as installed. */
    @Volatile var packages: Set<String>? = null

    /** Whether [emulatorId] is no DroidDeck package or one that is installed. */
    fun packageInstalled(emulatorId: String): Boolean {
        val known = packages ?: return true
        return installedIds[emulatorId]?.let { it in known } ?: true
    }

    fun emulators(context: Context, installedPackage: (String) -> Boolean): List<Emulator> {
        packages = installedIds.values.toSet().filter(installedPackage).toSet()
        val romsRoot = SessionPrefs.romsDir(context).takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.isDirectory }
        val links = EmulatorLinks.links
        val systems = romSystems()
        val known = specFolders + RetroArchCores.folders + links.flatMap { it.folders }
        fun owned(id: String, folders: Collection<String>) = folders.filter { folder -> systems.firstOrNull { folder in it.folders }?.emulatorId == id }
        fun systemDirs(folders: Collection<String>) =
            romsRoot?.listFiles { f -> f.isDirectory && f.name.lowercase() in folders }.orEmpty().sortedBy { it.name.lowercase() }
        fun below(top: File) = top.walkTopDown().maxDepth(3).onEnter { it.name.lowercase() !in firmwareFolders }.filter { it.isDirectory }
        fun withArt(games: List<Rom>) =
            games.map { g -> if (g.art != null) g else CoverArt.cached(context, g)?.let { Rom(g.name, g.hostPath, g.guestPath, g.emulatorId, it) } ?: g }
        val listed = LinkedHashMap<String, MutableList<Rom>>()
        specs.forEach { spec ->
            val games = ArrayList<Rom>()
            val retroArch = spec.id == "retroarch"
            if (romsRoot != null && (retroArch || spec.exts.isNotEmpty())) {
                val dirs = LinkedHashMap<File, Set<String>>()
                for (top in systemDirs(owned(spec.id, if (retroArch) RetroArchCores.folders else spec.folders))) {
                    val exts = if (retroArch) RetroArchCores.forFolder(top.name)?.exts ?: continue else spec.exts
                    below(top).forEach { dirs[it] = exts }
                }
                if (!retroArch) {
                    dirs[romsRoot] = spec.exts
                    romsRoot.listFiles { f -> f.isDirectory && f.name.lowercase() !in known }?.forEach { dirs[it] = spec.exts }
                }
                games.addAll(scan(romsRoot, spec.id, dirs))
            }
            if (spec.id == "rpcs3") games.addAll(rpcs3Installed(context))
            listed[spec.id] = games
        }
        links.forEach { link ->
            val dirs = LinkedHashMap<File, Set<String>>()
            if (romsRoot != null) for (top in systemDirs(owned(link.id, link.folders))) below(top).forEach { dirs[it] = link.exts }
            listed[link.id] = romsRoot?.let { scan(it, link.id, dirs) }.orEmpty().toMutableList()
        }
        if (EmulatorLinks.gameChoices.isNotEmpty()) for ((id, games) in listed) {
            val moved = games.filter { rom ->
                val to = rom.guestPath.takeIf { it.startsWith(ROMS_PREFIX) }?.let { gamePick(it.removePrefix(ROMS_PREFIX)) }?.emulatorId
                if (to == null || to == id || to !in listed) return@filter false
                listed.getValue(to).add(Rom(rom.name, rom.hostPath, rom.guestPath, to, rom.art))
                true
            }
            games.removeAll(moved)
        }
        return specs.map { spec ->
            Emulator(spec.id, spec.name, spec.system, spec.program, installedPackage(installedIds.getValue(spec.id)), withArt(listed.getValue(spec.id)))
        } + links.map { link ->
            Emulator(link.id, link.name, link.system, link.program, true, withArt(listed.getValue(link.id)), link.baseArgs, link.icon, link.appKey)
        }
    }

    private const val ROMS_PREFIX = "/root/ROMs/"

    private fun scan(romsRoot: File, emulatorId: String, dirs: Map<File, Set<String>>): List<Rom> {
        val games = ArrayList<Rom>()
        for ((dir, exts) in dirs) {
            if ((emulatorId == "rpcs3" || emulatorId == EmulatorProfiles.RPCS3) && File(dir, "PS3_GAME").isDirectory) {
                val rel = dir.relativeTo(romsRoot).path
                games.add(Rom(displayTitle(dir.name), dir, "/root/ROMs/$rel", emulatorId,
                    art = File(dir, "PS3_GAME/ICON0.PNG").takeIf { it.isFile }))
                continue
            }
            val files = dir.listFiles()?.sortedBy { it.name.lowercase() }.orEmpty()
            val parts = files.filter { it.isFile && it.extension.lowercase() in sheetExts }.flatMap(::sheetParts).toSet()
            files.forEach { f ->
                val ext = f.extension.lowercase()
                if (f.isFile && ext in exts && f.name.lowercase() !in parts &&
                    !(ext == "bin" && File(dir, f.nameWithoutExtension + ".cue").isFile)) {
                    val rel = f.relativeTo(romsRoot).path
                    games.add(Rom(displayTitle(f.nameWithoutExtension.removeSuffix(".dec")), f, "/root/ROMs/$rel", emulatorId))
                }
            }
        }
        return games
    }

    private val firmwareFolders = setOf("bios", "firmware")
    private val sheetExts = setOf("cue", "gdi", "m3u")

    private fun sheetParts(sheet: File): List<String> = runCatching {
        if (sheet.length() > 64 * 1024) return emptyList()
        sheet.readLines().mapNotNull { line ->
            val t = line.trim()
            when (sheet.extension.lowercase()) {
                "cue" -> Regex("^FILE\\s+\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)
                    ?: Regex("^FILE\\s+(\\S+)", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)
                "gdi" -> Regex("\"([^\"]+)\"").find(t)?.groupValues?.get(1) ?: t.split(Regex("\\s+")).getOrNull(4)
                else -> t.takeIf { it.isNotEmpty() && !it.startsWith("#") }
            }
        }.map { File(it.replace('\\', '/')).name.lowercase() }
    }.getOrDefault(emptyList())

    private fun rpcs3Installed(context: Context): List<Rom> {
        val hdd = File(LinuxRuntime.rootDir(context), "root/.config/rpcs3/dev_hdd0/game")
        return hdd.listFiles { f -> f.isDirectory }?.sortedBy { it.name }?.mapNotNull { dir ->
            val eboot = File(dir, "USRDIR/EBOOT.BIN")
            val sfo = File(dir, "PARAM.SFO")
            if (!eboot.isFile || !sfo.isFile) return@mapNotNull null
            val fields = readSfo(sfo)
            if (fields["CATEGORY"]?.let { it == "HG" || it == "DG" || it == "GD" } == false) return@mapNotNull null
            val title = fields["TITLE"]?.trim()?.takeIf { it.isNotEmpty() } ?: dir.name
            Rom(title, eboot, "/root/.config/rpcs3/dev_hdd0/game/${dir.name}/USRDIR/EBOOT.BIN", "rpcs3",
                art = File(dir, "ICON0.PNG").takeIf { it.isFile })
        } ?: emptyList()
    }

    private fun readSfo(file: File): Map<String, String> {
        val out = HashMap<String, String>()
        try {
            val b = file.readBytes()
            if (b.size < 20 || b[0] != 0.toByte() || b[1] != 'P'.code.toByte()) return out
            fun u32(at: Int) = (b[at].toInt() and 0xff) or ((b[at + 1].toInt() and 0xff) shl 8) or ((b[at + 2].toInt() and 0xff) shl 16) or ((b[at + 3].toInt() and 0xff) shl 24)
            fun u16(at: Int) = (b[at].toInt() and 0xff) or ((b[at + 1].toInt() and 0xff) shl 8)
            val keys = u32(8); val data = u32(12); val count = u32(16)
            for (i in 0 until count) {
                val e = 20 + i * 16
                if (e + 16 > b.size) break
                val keyOff = u16(e); val fmt = u16(e + 2); val len = u32(e + 4); val dataOff = u32(e + 12)
                val keyStart = keys + keyOff
                var keyEnd = keyStart
                while (keyEnd < b.size && b[keyEnd] != 0.toByte()) keyEnd++
                val key = String(b, keyStart, keyEnd - keyStart, Charsets.US_ASCII)
                if (fmt == 0x0204 || fmt == 0x0004) {
                    val start = data + dataOff
                    val end = minOf(b.size, start + len)
                    var stop = start
                    while (stop < end && b[stop] != 0.toByte()) stop++
                    out[key] = String(b, start, stop - start, Charsets.UTF_8)
                }
            }
        } catch (e: Exception) {
        }
        return out
    }

    /** [picked] marks the entry a user's pick of an emulator for one folder puts in front; it names that folder alone. */
    class RomSystem(val emulatorId: String, val folders: List<String>, val exts: Set<String>, val picked: Boolean = false)

    /**
     * Every system something plays; where the user picked an emulator for a folder, that one comes first. A Linux-store emulator
     * comes before a DroidDeck package for the same system that is not installed.
     */
    fun romSystems(): List<RomSystem> {
        val linked = EmulatorLinks.links.map { RomSystem(it.id, it.folders, it.exts) }
        val standalone = specs.filter { it.exts.isNotEmpty() }.flatMap { spec ->
            val own = RomSystem(spec.id, spec.folders, spec.exts)
            if (packageInstalled(spec.id)) listOf(own) else linked.filter { l -> l.folders.any { it in spec.folders } } + own
        }
        val all = (standalone + RetroArchCores.systems.map { RomSystem("retroarch", it.folders, it.exts) } + linked).distinct()
        val picked = EmulatorLinks.choices.mapNotNull { (folder, id) ->
            RetroArchCores.chosen(folder, id)?.let { RomSystem("retroarch", listOf(folder), it.exts, picked = true) }
                ?: all.firstOrNull { it.emulatorId == id && folder in it.folders }?.let { RomSystem(id, listOf(folder), it.exts, picked = true) }
        }
        return picked + all
    }

    /** One thing that can play a folder's games; [key] is how a pick of it is stored, and [core] is set for a RetroArch core. */
    class Runner(val key: String, val emulatorId: String, val name: String, val exts: Set<String>, val core: String? = null)

    /** Everything that can play [folder]'s games, in the order they are tried when nothing is picked. */
    fun runners(folder: String): List<Runner> {
        val name = folder.lowercase()
        val (ready, absent) = specs.filter { it.exts.isNotEmpty() && name in it.folders }.map { Runner(it.id, it.id, it.name, it.exts) }
            .partition { packageInstalled(it.emulatorId) }
        val linked = EmulatorLinks.links.filter { name in it.folders }.map { Runner(it.id, it.id, it.name, it.exts) }
        val ahead = if (absent.isEmpty()) emptyList() else linked
        return ready + ahead + absent + (RetroArchCores.systems + RetroArchCores.alternatives).filter { name in it.folders }
            .map { Runner(RetroArchCores.CHOICE + it.core, "retroarch", "RetroArch · ${it.core}", it.exts, it.core) } + (linked - ahead.toSet())
    }

    /** What plays the folder of the game at [path] (below the ROMs folder) when the game has no pick of its own. */
    fun folderRunner(path: String): Runner? {
        val folder = path.substringBefore('/').lowercase()
        val all = runners(folder)
        val owner = romSystems().firstOrNull { folder in it.folders }?.emulatorId ?: return null
        val core = if (owner == "retroarch") RetroArchCores.forFolder(folder)?.core else null
        return all.firstOrNull { it.emulatorId == owner && it.core == core }
    }

    /** The emulator picked for the one game at [path], when it still exists and takes the file. */
    fun gamePick(path: String): Runner? {
        val key = EmulatorLinks.gameChoices[path] ?: return null
        val ext = path.substringAfterLast('.', "").lowercase()
        return runners(path.substringBefore('/')).firstOrNull { it.key == key && ext in it.exts }
    }

    class Standalone(val id: String, val name: String, val system: String, val folders: List<String>, val exts: Set<String>)

    fun standalone(): List<Standalone> = specs.filter { it.exts.isNotEmpty() }.map { Standalone(it.id, it.name, it.system, it.folders, it.exts) }

    fun runs(emulatorId: String): Boolean = program(emulatorId) != null

    private fun program(emulatorId: String): String? = specs.firstOrNull { it.id == emulatorId }?.program ?: EmulatorLinks.link(emulatorId)?.program

    fun launchRom(context: Context, emulatorId: String, guestPath: String) {
        val program = program(emulatorId) ?: return
        EmulatorLinks.link(emulatorId)?.let { link -> link.baseArgs.firstOrNull()?.let { flatpakNames[it] = link.name } }
        com.droiddeck.launcher.stores.romm.RommSync.beforeLaunch(context, emulatorId, guestPath) {
            if (!SessionPrefs.soundtracksIngame(context)) com.droiddeck.launcher.playback.SoundtrackController.pause(context)
            context.startActivity(android.content.Intent(context, com.droiddeck.launcher.SessionActivity::class.java)
                .putExtra(com.droiddeck.launcher.session.SessionService.EXTRA_MODE, com.droiddeck.launcher.session.SessionService.MODE_RUN)
                .putExtra(com.droiddeck.launcher.session.SessionService.EXTRA_PROGRAM, program)
                .putExtra(com.droiddeck.launcher.session.SessionService.EXTRA_PROGRAM_ARGS, launchArgs(emulatorId, guestPath).toTypedArray())
                .putExtra(com.droiddeck.launcher.session.SessionService.EXTRA_ROM_SCOPE, RomScope.of(emulatorId, guestPath).keys.toTypedArray()))
        }
    }

    fun launchArgs(emulatorId: String, guestPath: String): List<String> = when (emulatorId) {
        "rpcs3" -> listOf("--no-gui", guestPath)
        "armsx2" -> listOf("-batch", "-bigpicture", "-fullscreen", "--", guestPath)
        "duckstation" -> listOf("-batch", "-bigpicture", "-fullscreen", "--", guestPath)
        "dolphin" -> listOf(
            "-C", "Dolphin.Display.Fullscreen=True", "-C", "Dolphin.Display.RenderToMain=True",
            "-C", "Dolphin.Interface.ConfirmStop=False", "-C", "Dolphin.Interface.UsePanicHandlers=False",
            "-C", "Dolphin.General.HotkeysRequireFocus=False", "-C", "Dolphin.Input.BackgroundInput=True",
            "-e", guestPath,
        )
        "cemu" -> listOf("-f", "-g", guestPath)
        "melonds" -> listOf("-f", guestPath)
        "retroarch" -> RetroArchCores.launchArgs(guestPath)
        else -> EmulatorLinks.link(emulatorId)?.launchArgs(guestPath) ?: listOf(guestPath)
    }
}
