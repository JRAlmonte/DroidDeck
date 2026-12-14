package com.droiddeck.launcher.frontend

import android.content.Context
import com.droiddeck.launcher.session.SessionDisplay
import com.droiddeck.launcher.session.SessionPrefs

object RomPrefs {
    // Values are the ones each emulator keeps in its own settings file; droiddeck-pad-defaults writes them there for one game.
    enum class Setting(val key: String, val env: String, val values: List<String>, val emulators: Set<String>, val screen: Boolean = false,
        val pattern: Regex? = null) {
        PS1_PAD("ps1Pad", "DROIDDECK_PS1_PAD", listOf("AnalogController", "DigitalController"), setOf("duckstation")),
        ANALOG_DPAD("analogDpad", "DROIDDECK_RA_ANALOG_DPAD", listOf("0", "1", "2"), setOf(RETROARCH)),
        DS_LAYOUT("dsLayout", "DROIDDECK_DS_LAYOUT", listOf("0", "1", "2", "3"), setOf("melonds"), true),
        DS_SIZING("dsSizing", "DROIDDECK_DS_SIZING", listOf("0", "1", "2", "4", "5"), setOf("melonds"), true),
        DS_SWAP("dsSwap", "DROIDDECK_DS_SWAP", listOf("false", "true"), setOf("melonds"), true),
        N3DS_LAYOUT("3dsLayout", "DROIDDECK_3DS_LAYOUT", listOf("0", "1", "2", "3", "5", ScreenRects.LAYOUT), setOf("azahar"), true),
        N3DS_SWAP("3dsSwap", "DROIDDECK_3DS_SWAP", listOf("false", "true"), setOf("azahar"), true),
        N3DS_SCREENS("3dsScreens", "DROIDDECK_3DS_CUSTOM", emptyList(), setOf("azahar"), true, ScreenRects.PATTERN),
        PS1_ASPECT("ps1Aspect", "DROIDDECK_PS1_ASPECT", listOf("4:3", "16:9", "widescreen"), setOf("duckstation"), true),
        RA_INTEGER("raInteger", "DROIDDECK_RA_INTEGER", listOf("false", "true"), setOf(RETROARCH), true),
        // Times the console's own picture; droiddeck-pad-defaults turns it into each emulator's own steps.
        RESOLUTION("resolution", "DROIDDECK_RESOLUTION", listOf("1", "2", "3", "4"), setOf("duckstation", "armsx2", "ppsspp", "ppsspp-flatpak",
            "flycast", "dolphin", "rpcs3", "rpcs3-flatpak", "xemu", "azahar", "ryujinx", "eden", EDEN_FORK, "simple64", RETROARCH), true),
        SHOW_FPS("showFps", "DROIDDECK_SHOW_FPS", listOf("false", "true"), setOf("duckstation", "armsx2", "ppsspp", "ppsspp-flatpak", "flycast",
            "dolphin", "rpcs3", "rpcs3-flatpak", "cemu", "eden", "rmg", RETROARCH), true),
        WIDESCREEN("widescreen", "DROIDDECK_WIDESCREEN", listOf("false", "true"), setOf("armsx2", "flycast", "dolphin", "rmg", RETROARCH), true),
        CONSOLE_MODE("consoleMode", "DROIDDECK_CONSOLE_MODE", listOf("docked", "handheld"), setOf("ryujinx", "eden", EDEN_FORK));

        fun accepts(value: String) = value == OWN || (pattern?.matches(value) ?: (value in values))
        val hasChooser get() = pattern == null
    }

    const val PICTURE = "picturePosition"
    // Chosen for a game to leave the emulator's own setting alone where its system has a value.
    const val OWN = "own"
    const val EDEN_FORK = "eden-fork"
    private const val DS_STACKED = "1"
    private const val DS_BESIDE = "2"
    private const val DS_EVEN = "0"
    const val DS_SYSTEM = "system:ds"
    private val PS1_WIDE = setOf("16:9", "widescreen")

    fun picturePosition(context: Context, keys: List<String>, shapeOf: List<String> = keys): String =
        resolve(context, PICTURE, keys) { it in SessionPrefs.picturePositions }
            ?: SessionPrefs.runPicturePosition(context, defaultPicturePosition(shapeOf, dsPair(context, shapeOf)))

    fun defaultPicturePosition(scope: List<String>, ds: SessionDisplay.DsPair? = null) =
        if (SessionDisplay.gameSize(scope, ds) != null) "top" else "center"

    // A phone fits two DS screens clear of its controls only one above the other: upright above them, sideways between them.
    // An unfolded screen fits them side by side above the controls.
    fun default(context: Context, setting: Setting, keys: List<String>): String? = when {
        setting != Setting.DS_LAYOUT || DS_SYSTEM !in keys -> null
        context.resources.configuration.smallestScreenWidthDp >= SessionDisplay.UNFOLDED_MIN_DP -> DS_BESIDE.takeIf { SessionDisplay.foldable(context) }
        else -> DS_STACKED
    }

    fun unchosen(context: Context, setting: Setting, keys: List<String>): String? =
        default(context, setting, keys) ?: DS_EVEN.takeIf { setting == Setting.DS_SIZING && dsPair(context, keys) != null }

    fun dsPair(context: Context, keys: List<String>): SessionDisplay.DsPair? =
        prefs(context).let { saved -> dsPair({ saved.getString(it, null) }, keys) { default(context, it, keys) } }

    // RetroArch's DS core arranges its screens by its own options, so only a standalone emulator gets an output shaped for a pair.
    fun dsPair(context: Context, keys: List<String>, program: String?): SessionDisplay.DsPair? =
        if (Library.isRetroArch(program)) null else dsPair(context, keys)

    // The picture is as wide as the emulator playing the game was told to draw it: DuckStation by its aspect setting.
    fun wide(context: Context, keys: List<String>, program: String?, args: List<String>): Boolean =
        when (val emulator = Library.emulatorOfLaunch(program, args)) {
            null -> false
            "duckstation" -> resolve(context, Setting.PS1_ASPECT, keys) in PS1_WIDE
            else -> values(Setting.WIDESCREEN, emulator, keys).isNotEmpty() && resolve(context, Setting.WIDESCREEN, keys) == "true"
        }

    @Volatile private var started: Pair<List<String>, SessionDisplay.DsPair?>? = null

    // melonDS keeps the arrangement it started with, so a fold or a turn during a game must not reshape the output.
    fun startedWith(keys: List<String>?, pair: SessionDisplay.DsPair?) {
        started = keys?.let { it to pair }
    }

    fun sessionDsPair(context: Context, keys: List<String>, program: String?, running: Boolean): SessionDisplay.DsPair? {
        started?.takeIf { running && it.first == keys }?.let { return it.second }
        return dsPair(context, keys, program)
    }

    fun keptDsPair(context: Context, keys: List<String>, program: String?, running: Boolean): SessionDisplay.DsPair? =
        sessionDsPair(context, keys, program, running)?.takeIf { it != dsPair(context, keys, program) }

    private fun chosen(lookup: (String) -> String?, setting: Setting, keys: List<String>, default: (Setting) -> String?) =
        keys.firstNotNullOfOrNull { lookup(name(setting.key, it))?.takeIf(setting::accepts) } ?: default(setting)

    private fun dsPair(lookup: (String) -> String?, keys: List<String>, default: (Setting) -> String?): SessionDisplay.DsPair? =
        if ((chosen(lookup, Setting.DS_SIZING, keys, default) ?: DS_EVEN) != DS_EVEN) null
        else when (chosen(lookup, Setting.DS_LAYOUT, keys, default)) {
            DS_STACKED -> SessionDisplay.DsPair.STACKED
            DS_BESIDE -> SessionDisplay.DsPair.BESIDE
            else -> null
        }

    private const val RETROARCH = "retroarch"
    // RetroArch has these only through the cores that have their option.
    private val RETROARCH_SYSTEMS = mapOf(Setting.RESOLUTION to setOf("system:ps1", "system:n64"), Setting.WIDESCREEN to setOf("system:ps1"))
    private val DOUBLING = listOf("1", "2", "4")

    fun values(setting: Setting, emulator: String, keys: List<String>): List<String> = when {
        emulator !in setting.emulators -> emptyList()
        emulator == RETROARCH && RETROARCH_SYSTEMS[setting]?.let { systems -> keys.none { it in systems } } == true -> emptyList()
        setting == Setting.RESOLUTION && (emulator == RETROARCH || emulator == "simple64") -> DOUBLING
        else -> setting.values
    }

    // A system's value is shared by its emulators; one without that step gets the nearest lower one.
    fun applied(setting: Setting, emulator: String, keys: List<String>, value: String): String {
        val offered = values(setting, emulator, keys)
        if (value == OWN || value in offered || setting != Setting.RESOLUTION) return value
        return offered.lastOrNull { it.toInt() <= value.toInt() } ?: value
    }

    fun settings(emulator: String, keys: List<String> = emptyList()): List<Setting> =
        Setting.entries.filter { emulator in it.emulators && (!it.hasChooser || values(it, emulator, keys).isNotEmpty()) }

    // "Top above bottom" and "Side by side" mean two equal screens until sizes are chosen; melonDS keeps whatever sizing it last had.
    fun env(lookup: (String) -> String?, keys: List<String>, default: (Setting) -> String? = { null }): List<String> =
        Setting.entries.mapNotNull { setting ->
            (chosen(lookup, setting, keys, default) ?: DS_EVEN.takeIf { setting == Setting.DS_SIZING && dsPair(lookup, keys, default) != null })
                ?.takeIf { it != OWN }?.let { "${setting.env}=$it" }
        }

    fun env(context: Context, keys: List<String>): List<String> =
        prefs(context).let { saved -> env({ saved.getString(it, null) }, keys) { default(context, it, keys) } }

    class Launch(val keys: List<String>, val env: List<String>)

    fun launch(context: Context, run: Boolean, program: String?, args: List<String>): Launch {
        val keys = if (run) RomScope.of(program, args)?.keys.orEmpty() else emptyList()
        return Launch(keys, env(context, keys))
    }

    fun get(context: Context, setting: Setting, scope: String) = get(context, setting.key, scope)

    fun resolve(context: Context, setting: Setting, keys: List<String>) = resolve(context, setting.key, keys, setting::accepts)

    fun set(context: Context, setting: Setting, scope: String, value: String?) = set(context, setting.key, scope, value)

    private fun prefs(context: Context) = context.getSharedPreferences("roms", Context.MODE_PRIVATE)

    fun store(context: Context): android.content.SharedPreferences = prefs(context)

    private fun name(setting: String, scope: String) = "$setting.$scope"

    fun get(context: Context, setting: String, scope: String): String? = prefs(context).getString(name(setting, scope), null)

    fun resolve(context: Context, setting: String, keys: List<String>, accepts: (String) -> Boolean = { true }): String? =
        keys.firstNotNullOfOrNull { get(context, setting, it)?.takeIf(accepts) }

    fun set(context: Context, setting: String, scope: String, value: String?) {
        val edit = prefs(context).edit()
        if (value == null) edit.remove(name(setting, scope)) else edit.putString(name(setting, scope), value)
        edit.apply()
    }

    fun resetAll(context: Context): Boolean = prefs(context).edit().clear().commit()
}
