package com.droiddeck.launcher.frontend

import android.content.Context

object RomPrefs {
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
