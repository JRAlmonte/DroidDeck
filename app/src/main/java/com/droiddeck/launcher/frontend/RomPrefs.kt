package com.droiddeck.launcher.frontend

import android.content.Context
import com.droiddeck.launcher.session.SessionDisplay
import com.droiddeck.launcher.session.SessionPrefs

object RomPrefs {
    // Values are the ones each emulator keeps in its own settings file; droiddeck-pad-defaults writes them there for one game.
    enum class Setting(val key: String, val env: String, val values: List<String>, val emulator: String, val screen: Boolean = false,
        val pattern: Regex? = null) {
        PS1_PAD("ps1Pad", "DROIDDECK_PS1_PAD", listOf("AnalogController", "DigitalController"), "duckstation"),
        ANALOG_DPAD("analogDpad", "DROIDDECK_RA_ANALOG_DPAD", listOf("0", "1", "2"), "retroarch"),
        DS_LAYOUT("dsLayout", "DROIDDECK_DS_LAYOUT", listOf("0", "1", "2", "3"), "melonds", true),
        DS_SIZING("dsSizing", "DROIDDECK_DS_SIZING", listOf("0", "1", "2", "4", "5"), "melonds", true),
        DS_SWAP("dsSwap", "DROIDDECK_DS_SWAP", listOf("false", "true"), "melonds", true),
        N3DS_LAYOUT("3dsLayout", "DROIDDECK_3DS_LAYOUT", listOf("0", "1", "2", "3", "5", ScreenRects.LAYOUT), "azahar", true),
        N3DS_SWAP("3dsSwap", "DROIDDECK_3DS_SWAP", listOf("false", "true"), "azahar", true),
        N3DS_SCREENS("3dsScreens", "DROIDDECK_3DS_CUSTOM", emptyList(), "azahar", true, ScreenRects.PATTERN),
        PS1_ASPECT("ps1Aspect", "DROIDDECK_PS1_ASPECT", listOf("4:3", "16:9"), "duckstation", true),
        RA_INTEGER("raInteger", "DROIDDECK_RA_INTEGER", listOf("false", "true"), "retroarch", true);

        fun accepts(value: String) = pattern?.matches(value) ?: (value in values)
        val hasChooser get() = pattern == null
    }

    const val PICTURE = "picturePosition"

    // A one-screen system's picture goes to the top of an unfolded screen, above the controls, until a position is chosen.
    fun picturePosition(context: Context, keys: List<String>, shapeOf: List<String> = keys): String =
        resolve(context, PICTURE, keys) { it in SessionPrefs.picturePositions }
            ?: SessionPrefs.runPicturePosition(context, defaultPicturePosition(shapeOf))

    fun defaultPicturePosition(scope: List<String>) = if (SessionDisplay.gameSize(scope) != null) "top" else "center"

    fun settings(emulator: String): List<Setting> = Setting.entries.filter { it.emulator == emulator }

    fun env(lookup: (String) -> String?, keys: List<String>): List<String> = Setting.entries.mapNotNull { setting ->
        keys.firstNotNullOfOrNull { lookup(name(setting.key, it))?.takeIf(setting::accepts) }?.let { "${setting.env}=$it" }
    }

    fun env(context: Context, keys: List<String>): List<String> = prefs(context).let { saved -> env({ saved.getString(it, null) }, keys) }

    fun get(context: Context, setting: Setting, scope: String) = get(context, setting.key, scope)

    fun resolve(context: Context, setting: Setting, keys: List<String>) = resolve(context, setting.key, keys, setting::accepts)

    fun set(context: Context, setting: Setting, scope: String, value: String?) = set(context, setting.key, scope, value)

    private fun prefs(context: Context) = context.getSharedPreferences("roms", Context.MODE_PRIVATE)

    private fun name(setting: String, scope: String) = "$setting.$scope"

    fun get(context: Context, setting: String, scope: String): String? = prefs(context).getString(name(setting, scope), null)

    fun resolve(context: Context, setting: String, keys: List<String>, accepts: (String) -> Boolean = { true }): String? =
        keys.firstNotNullOfOrNull { get(context, setting, it)?.takeIf(accepts) }

    fun set(context: Context, setting: String, scope: String, value: String?) {
        val edit = prefs(context).edit()
        if (value == null) edit.remove(name(setting, scope)) else edit.putString(name(setting, scope), value)
        edit.apply()
    }

    fun has(context: Context, scope: String): Boolean = prefs(context).all.keys.any { it.endsWith(".$scope") }

    fun clear(context: Context, scope: String) {
        val saved = prefs(context)
        saved.edit().apply { saved.all.keys.filter { it.endsWith(".$scope") }.forEach { remove(it) } }.apply()
    }

    fun resetAll(context: Context) {
        prefs(context).edit().clear().commit()
    }
}
