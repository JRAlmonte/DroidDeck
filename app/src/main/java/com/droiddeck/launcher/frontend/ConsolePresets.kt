package com.droiddeck.launcher.frontend

import android.content.Context
import android.util.Log
import com.droiddeck.launcher.input.InputButtonImages
import com.droiddeck.launcher.input.InputLibraries
import com.droiddeck.launcher.input.InputLibrary
import com.droiddeck.launcher.input.InputProfile
import com.droiddeck.launcher.input.InputRole
import com.droiddeck.launcher.input.InputSelection
import com.droiddeck.launcher.input.MAX_SCOPES
import java.io.File

// The on-screen controls of each console, written by tools/console-presets/generate.py into assets/console-presets.
object ConsolePresets {
    private const val TAG = "ConsolePresets"
    private const val DIR = "console-presets"
    private const val PREFIX = "console."
    private const val REVISION = "consolePresets"
    private const val OFFERED = "consolePresetsOffered"
    private const val RECOVERED = "consolePresetsRecovered"
    private const val LIBRARY = "library"
    private const val MAX_PROFILES = 64
    private const val MAX_LAYOUTS = 256
    private const val MAX_BINDINGS = 512

    @Volatile private var current = false

    fun library(context: Context, romScope: List<String>): InputLibrary {
        if (romScope.isNotEmpty()) ensure(context)
        return InputLibraries.read(context)
    }

    fun ensure(context: Context) {
        if (current) return
        synchronized(this) {
            if (current) return
            runCatching { install(context.applicationContext) }.onFailure { Log.w(TAG, "console presets not added", it) }
            current = true
        }
    }

    internal fun forget() { current = false }

    private fun asset(context: Context, name: String) = context.assets.open("$DIR/$name").bufferedReader().use { it.readText() }

    private fun install(context: Context) {
        val prefs = context.getSharedPreferences("input-profiles", Context.MODE_PRIVATE)
        val revision = asset(context, "revision").trim()
        val recovered = InputLibraries.hasLibraryRecovery(context)
        val replaced = recovered && !prefs.getBoolean(RECOVERED, false)
        if (!replaced && prefs.getString(REVISION, null) == revision) return
        // InputLibraries.update replaces a library it cannot read: that is left to an edit the user makes.
        if (prefs.getString(LIBRARY, null)?.let { InputLibraries.decode(it, context) == null } == true) return
        val shipped = checkNotNull(InputLibraries.decode(asset(context, "presets.json"))) { "presets.json does not decode" }
        copyPictures(context)
        var offered = if (replaced) emptySet() else prefs.getStringSet(OFFERED, null).orEmpty().toSet()
        InputLibraries.update(context) { library -> merge(library, shipped, offered).also { offered = it.second }.first }
        prefs.edit().putString(REVISION, revision).putStringSet(OFFERED, offered).putBoolean(RECOVERED, recovered).apply()
    }

    private fun copyPictures(context: Context) {
        val folder = File(context.filesDir, InputButtonImages.DIR).apply { mkdirs() }
        for (name in context.assets.list("$DIR/keys").orEmpty()) {
            val target = File(folder, name)
            if (target.exists()) continue
            val part = File(folder, "$name.part")
            context.assets.open("$DIR/keys/$name").use { input -> part.outputStream().use { input.copyTo(it) } }
            check(part.renameTo(target)) { "could not write $target" }
        }
    }

    // A preset or a console's choice of it is offered once: what the user then edits, removes or picks instead stays theirs.
    internal fun merge(library: InputLibrary, shipped: InputLibrary, offered: Set<String>): Pair<InputLibrary, Set<String>> {
        val own = library.profile(InputProfile.GAME).parts
        val seen = offered.toMutableSet()
        var result = library
        for (profile in shipped.profiles.filter { it.id.startsWith(PREFIX) }) {
            val part = profile.parts.getValue(InputRole.PRIMARY)
            val layout = shipped.layouts.first { it.id == part.layout }
            val bindings = shipped.preset(part.bindings)
            if (profile.id !in seen) {
                val taken = result.profiles.any { it.id == profile.id } || result.layouts.any { it.id == layout.id } ||
                    result.bindings.any { it.id == bindings.id }
                val room = result.profiles.size < MAX_PROFILES && result.layouts.size < MAX_LAYOUTS && result.bindings.size < MAX_BINDINGS
                if (!taken && !room) continue
                seen += profile.id
                if (!taken) result = result.copy(profiles = result.profiles + profile.copy(parts = own + (InputRole.PRIMARY to part)),
                    layouts = result.layouts + layout, bindings = result.bindings + bindings)
            }
            if (result.profiles.none { it.id == profile.id }) continue
            for (key in shipped.scoped.filterValues { it.profile == profile.id }.keys) {
                if (!seen.add(key) || key in result.scoped || result.scoped.size >= MAX_SCOPES) continue
                result = result.copy(scoped = result.scoped + (key to InputSelection(profile.id, profileSelected = true)))
            }
        }
        return result to seen
    }
}
