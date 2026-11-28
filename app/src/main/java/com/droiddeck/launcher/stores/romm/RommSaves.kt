package com.droiddeck.launcher.stores.romm

import android.content.Context
import com.droiddeck.launcher.frontend.EmulatorLinks
import com.droiddeck.launcher.frontend.EmulatorProfiles
import com.droiddeck.launcher.runtime.LinuxRuntime
import java.io.File

internal object RommSaves {
    const val EMULATOR = "retroarch"
    const val SAVES = "saves"
    const val STATES = "states"
    val KINDS = listOf(SAVES, STATES)

    /**
     * One game's files in one emulator. They sit under [root], in the sub-folder [dirs] names for each kind RomM keeps
     * (`saves`, `states`), and are named [base] followed by what [suffix] allows for that kind. [folders] limits what is
     * looked through under [root]; null looks through all of it. [emulator] is the name the files carry on the server.
     * [packed] is set when the emulator keeps a save as a folder: the saves synced are then zips of those folders.
     * [bases] names a kind's files when they do not start with [base].
     */
    class Layout(
        val emulator: String, val root: File, val folders: List<String>?, private val base: String,
        private val dirs: Map<String, String>, private val suffix: Map<String, Regex>,
        val packed: RommPacked? = null, private val bases: Map<String, String> = emptyMap(),
    ) {
        val kinds: List<String> get() = KINDS.filter { it in dirs }

        fun kind(name: String): String? {
            val dir = name.substringBeforeLast('/', "")
            val file = name.substringAfterLast('/')
            return kinds.firstOrNull { kind ->
                val start = bases[kind] ?: base
                dirs[kind] == dir && file.startsWith(start) && file.length > start.length && suffix.getValue(kind).matches(file.substring(start.length))
            }
        }

        fun local(kind: String, file: String): String = dirs[kind].orEmpty().let { if (it.isEmpty()) file else "$it/$file" }
    }

    /** The name emulators give a game's saves: the file they open, without its extension. */
    fun base(entry: RommInstalls.Entry): String? = entry.path.substringAfterLast('/').substringBeforeLast('.').ifEmpty { null }

    private val retroArch = mapOf(SAVES to Regex("\\.[^.]+"), STATES to Regex("\\.state(\\d+|\\.auto)?"))
    private val duckStation = mapOf(SAVES to Regex("_[12]\\.mcd"), STATES to Regex("_([1-9]|10|resume)\\.sav"))
    private val DISC_SERIAL = Regex("[A-Z]{4}-[0-9]{5}")
    private val PS2_SAVE_TARGET = Regex("B[AEI][A-Z]{4}-[0-9]{5}")

    /** A PlayStation disc's serial as DuckStation and ARMSX2 name a game's files by it (`SCUS-94163`), from RomM's title id. */
    fun discSerial(entry: RommInstalls.Entry): String? =
        entry.item?.extra?.get(RommCatalog.TITLE_ID)?.trim()?.uppercase()?.takeIf { DISC_SERIAL.matches(it) }

    private fun slug(entry: RommInstalls.Entry): String =
        (entry.item?.extra?.get(RommCatalog.PLATFORM)?.takeIf { it.isNotEmpty() } ?: entry.path.substringBefore('/')).lowercase()
    private val melonDs = mapOf(SAVES to Regex("\\.sav"), STATES to Regex("\\.ml[1-8]"))
    private val ppsspp = mapOf(SAVES to Regex("[A-Za-z0-9_-]*\\.zip"), STATES to Regex("_[^/]*\\.ppst"))
    private val ryujinx = mapOf(SAVES to Regex("-(account|device)\\.zip"))

    /** Where the zips of PPSSPP's save folders are kept, beside the folders; PPSSPP leaves a folder it does not know alone. */
    const val PACKED_DIR = ".droiddeck-saves"
    private val FOLDER_LAYOUTS = setOf("folder-prefix", "folder-exact")

    private fun code(text: String?): String = text.orEmpty().filter { it.isLetterOrDigit() }.uppercase()

    /** The id PPSSPP names a game's states by, as RomM read it from the game; empty when it read none. */
    fun titleId(entry: RommInstalls.Entry): String = code(entry.item?.extra?.get(RommCatalog.TITLE_ID))

    /** Whether the game's emulator finds its saves by a title id that RomM did not read. */
    fun lacksTitleId(entry: RommInstalls.Entry): Boolean = when (entry.runner) {
        "ppsspp" -> titleId(entry).isEmpty()
        "dolphin" -> DolphinSaves.gameCode(titleId(entry)) == null
        "armsx2" -> discSerial(entry) == null
        "cemu" -> CemuSaves.low(titleId(entry)) == null
        "ryujinx", "eden" -> !RyujinxSaves.validTitleId(titleId(entry))
        "azahar" -> !AzaharSaves.validTitleId(titleId(entry))
        "rpcs3", EmulatorProfiles.RPCS3 -> !Rpcs3Saves.validTitleId(titleId(entry))
        else -> false
    }

    /** What a game's save folders start with: the name RomM says its saves go by when it knows one, else its title id. */
    private fun saveName(entry: RommInstalls.Entry): String =
        code(entry.item?.extra?.get(RommCatalog.SAVE_TARGET)?.takeIf { entry.item.extra[RommCatalog.SAVE_LAYOUT] in FOLDER_LAYOUTS }).ifEmpty { titleId(entry) }

    /** DuckStation names a memory card after the game's file only with this card type, which droiddeck-pad-defaults sets. */
    private fun cardPerFile(settings: File): Boolean {
        var inCards = false
        for (line in runCatching { settings.readLines() }.getOrNull() ?: return false) {
            val text = line.trim()
            if (text.startsWith("[")) inCards = text == "[MemoryCards]"
            else if (inCards && text.substringBefore('=').trim() == "Card1Type") return text.substringAfter('=').trim() == "PerGameFileTitle"
        }
        return false
    }

    private val retroArchFolders = mapOf("savefile_directory" to SAVES, "savestate_directory" to STATES)
    private val retroArchElsewhere = listOf(
        "savefiles_in_content_dir", "savestates_in_content_dir", "sort_savefiles_enable", "sort_savestates_enable",
        "sort_savefiles_by_content_enable", "sort_savestates_by_content_enable",
    )

    /** Whether RetroArch keeps saves and states where droiddeck-pad-defaults first puts them; a user who moved them is not synced. */
    private fun retroArchInPlace(cfg: File): Boolean {
        for (line in runCatching { cfg.readLines() }.getOrNull() ?: return true) {
            val key = line.substringBefore('=').trim()
            val value = line.substringAfter('=', "").trim().trim('"')
            val folder = retroArchFolders[key]
            if (folder != null && value != "default" && value.trimEnd('/') !in listOf("~/.config/retroarch/$folder", "/root/.config/retroarch/$folder")) return false
            if (key in retroArchElsewhere && value == "true") return false
        }
        return true
    }

    /** [config] and [data] are the settings and data folders of a linked emulator, by its id. */
    fun layout(
        rootfs: File, romsRoot: File?, entry: RommInstalls.Entry, config: (String) -> File? = { null }, data: (String) -> File? = { null },
    ): Layout? {
        val base = base(entry) ?: return null
        return when (entry.runner) {
            EMULATOR -> File(rootfs, "root/.config/retroarch").takeIf { retroArchInPlace(File(it, "retroarch.cfg")) }
                ?.let { Layout(EMULATOR, it, KINDS, base, mapOf(SAVES to SAVES, STATES to STATES), retroArch) }
            "duckstation" -> {
                val home = listOf("root/.config/duckstation", "root/.local/share/duckstation").map { File(rootfs, it) }
                    .firstOrNull { File(it, "settings.ini").isFile } ?: return null
                val serial = discSerial(entry)
                val dirs = buildMap {
                    if (cardPerFile(File(home, "settings.ini"))) put(SAVES, "memcards")
                    if (serial != null) put(STATES, "savestates")
                }
                if (dirs.isEmpty()) return null
                Layout("duckstation", home, dirs.values.toList(), base, dirs, duckStation, bases = serial?.let { mapOf(STATES to it) }.orEmpty())
            }
            "ppsspp" -> {
                val id = titleId(entry)
                if (id.length < 8) return null
                val home = File(rootfs, "root/.config/ppsspp/PSP")
                val name = saveName(entry)
                Layout(
                    "ppsspp", home, listOf(PACKED_DIR, "PPSSPP_STATE"), name, mapOf(SAVES to PACKED_DIR, STATES to "PPSSPP_STATE"), ppsspp,
                    RommPacked(File(home, "SAVEDATA"), File(home, PACKED_DIR), name), mapOf(STATES to id),
                )
            }
            "ryujinx" -> {
                val id = titleId(entry)
                if (!RyujinxSaves.validTitleId(id)) return null
                val home = config(entry.runner) ?: return null
                val user = File(home, "bis/user")
                Layout(
                    "ryujinx", user, listOf(PACKED_DIR), id, mapOf(SAVES to PACKED_DIR), ryujinx,
                    RommPacked(File(user, "save"), File(user, PACKED_DIR), id) { RyujinxSaves.folders(home, id) },
                )
            }
            "eden" -> EdenSaves.layout(config(entry.runner), data(entry.runner) ?: return null, titleId(entry))
            "azahar" -> AzaharSaves.layout(data(entry.runner) ?: return null, titleId(entry))
            "rmg", "simple64" -> Mupen64Saves.layout(rootfs, entry.runner, config(entry.runner), data(entry.runner) ?: return null, Mupen64Saves.hash(entry) ?: return null)
            "flycast" -> FlycastSaves.layout(config(entry.runner), data(entry.runner) ?: return null, base, entry.item?.extra?.get(RommCatalog.TITLE_ID))
            "rpcs3", EmulatorProfiles.RPCS3 -> {
                val id = titleId(entry)
                if (!Rpcs3Saves.validTitleId(id)) return null
                val home = if (entry.runner == "rpcs3") File(rootfs, Rpcs3Saves.BUNDLED) else config(entry.runner) ?: return null
                Rpcs3Saves.layout(rootfs, home, saveName(entry), id)
            }
            "dolphin" -> DolphinSaves.layout(rootfs, titleId(entry), slug(entry) == "wii")
            "armsx2" -> {
                val serial = discSerial(entry) ?: return null
                val target = entry.item?.extra?.get(RommCatalog.SAVE_TARGET)?.trim()?.uppercase()
                    ?.takeIf { PS2_SAVE_TARGET.matches(it) && entry.item.extra[RommCatalog.SAVE_LAYOUT] in FOLDER_LAYOUTS }
                Armsx2Saves.layout(rootfs, serial, target ?: Armsx2Saves.savePrefix(serial))
            }
            "cemu" -> CemuSaves.layout(rootfs, titleId(entry))
            "melonds" -> {
                val dir = romsRoot?.let { File(it, entry.path).parentFile } ?: return null
                Layout("melonds", dir, null, base, mapOf(SAVES to "", STATES to ""), melonDs)
            }
            else -> null
        }
    }

    fun layout(context: Context, entry: RommInstalls.Entry): Layout? {
        val rootfs = LinuxRuntime.rootDir(context)
        return layout(rootfs, RommInstalls.romsRoot(context), entry, { configFolder(rootfs, it) }, { dataFolder(rootfs, it) })
    }

    /** A linked emulator's settings folder, where its link says: a Flatpak keeps its own. */
    fun configFolder(rootfs: File, id: String): File? = EmulatorLinks.link(id)?.configPath?.let { File(rootfs, it) }

    /** A linked emulator's data folder, where its link says. */
    fun dataFolder(rootfs: File, id: String): File? = EmulatorLinks.link(id)?.dataPath?.let { File(rootfs, it) }

    /** Whether the game was installed for a linked emulator while the installed apps are not read yet, so what runs it is not known. */
    fun linkUnknown(entry: RommInstalls.Entry): Boolean = !EmulatorLinks.loaded && EmulatorProfiles.of(entry.emulatorId) != null
}
