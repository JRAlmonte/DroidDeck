package com.droiddeck.launcher.frontend

import android.content.Context
import android.util.Log
import com.droiddeck.launcher.input.InputButtonImages
import com.droiddeck.launcher.input.InputLibraries
import com.droiddeck.launcher.input.InputLibrary
import com.droiddeck.launcher.input.InputProfile
import com.droiddeck.launcher.input.InputRole
import com.droiddeck.launcher.input.SavedInputLayout
import com.droiddeck.launcher.input.GameInput
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

object ConsolePresets {
    private const val TAG = "ConsolePresets"
    private const val DIR = "console-presets"
    private const val PREFIX = "console."
    private const val REVISION = "consolePresets"
    private const val OFFERED = "consolePresetsOffered"
    private const val RECOVERED = "consolePresetsRecovered"
    private const val LIBRARY = "library"
    private const val SHIPPED = "consolePresetsShipped"
    private const val CHECKED = "consolePresetsChecked"
    private const val EVERY = "*"
    private const val MAX_PROFILES = 64
    private const val MAX_LAYOUTS = 256
    private const val MAX_BINDINGS = 512

    private const val MAX_ATTEMPTS = 3

    @Volatile private var settled: Set<String> = emptySet()
    private val attempts = HashMap<Set<String>, Int>()
    private var waiting = false

    val ready: Boolean get() = EVERY in settled

    fun ready(systems: Collection<String>): Boolean = settled.let { EVERY in it || it.containsAll(systems) }

    // The install holds a lock of its own, so a caller on the main thread never waits behind it.
    private val installing = Any()
    private val flags = Any()

    private val pending = mutableListOf<Pair<Set<String>, () -> Unit>>()

    fun ensureThen(context: Context, systems: Collection<String>, installed: () -> Unit) {
        val wanted = systems.toSet()
        synchronized(flags) {
            if (ready(wanted)) return
            pending += wanted to installed
            if (waiting) return
            waiting = true
        }
        val app = context.applicationContext
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        Thread({
            while (true) {
                val next = synchronized(flags) { pending.firstOrNull()?.first.also { if (it == null) waiting = false } } ?: break
                // ensure settles a set after MAX_ATTEMPTS failures, so this ends.
                while (!ready(next)) ensure(app, next)
                val done = synchronized(flags) { pending.filter { ready(it.first) }.also { pending.removeAll(it) } }
                done.forEach { main.post(it.second) }
            }
        }, "console-presets").start()
    }

    fun ensure(context: Context, systems: Collection<String>? = null) {
        val wanted = systems?.toSet()
        if (ready(wanted ?: setOf(EVERY))) return
        synchronized(installing) {
            if (ready(wanted ?: setOf(EVERY))) return
            val added = runCatching { install(context.applicationContext, wanted) }.onFailure { Log.w(TAG, "console presets not added", it) }.isSuccess
            val key = wanted ?: setOf(EVERY)
            val failures = if (added) 0 else (attempts[key] ?: 0) + 1
            if (added) attempts.remove(key) else attempts[key] = failures
            if (added || failures >= MAX_ATTEMPTS) settled = settled + key
        }
    }

    internal fun forget() = synchronized(installing) { settled = emptySet(); attempts.clear() }

    private fun asset(context: Context, name: String) = context.assets.open("$DIR/$name").bufferedReader().use { it.readText() }

    private fun install(context: Context, wanted: Set<String>?) {
        val prefs = context.getSharedPreferences("input-profiles", Context.MODE_PRIVATE)
        val revision = asset(context, "revision").trim()
        val recovered = InputLibraries.hasLibraryRecovery(context)
        val replaced = recovered && !prefs.getBoolean(RECOVERED, false)
        val known = !replaced && prefs.getString(REVISION, null) == revision && prefs.contains(SHIPPED)
        val checked = if (known) prefs.getStringSet(CHECKED, null).orEmpty().toSet() else emptySet()
        if (known && (EVERY in checked || wanted != null && checked.containsAll(wanted))) return
        // InputLibraries.update replaces a library it cannot read: that is left to an edit the user makes.
        if (prefs.getString(LIBRARY, null)?.let { InputLibraries.decode(it, context) == null } == true) return
        val shipped = checkNotNull(InputLibraries.decode(asset(context, "presets.json"))) { "presets.json does not decode" }
        val records = records(prefs.getStringSet(SHIPPED, null).orEmpty())
        val pictures = copyPictures(context, records)
        var offered = if (replaced) emptySet() else prefs.getStringSet(OFFERED, null).orEmpty().toSet()
        var complete = true
        val stored = InputLibraries.update(context) { library ->
            merge(library, shipped, offered, wanted).let { merged -> offered = merged.offered; complete = merged.complete; refresh(merged.library, shipped, records) }
        }
        val ours = presetIds(stored).filter { asShipped(stored, shipped, it) }.mapNotNull { id -> fingerprint(stored, id)?.let { "preset:$id=$it" } }
        prefs.edit().putString(REVISION, revision).putStringSet(OFFERED, offered).putBoolean(RECOVERED, recovered)
            .putStringSet(CHECKED, if (complete) checked + (wanted ?: setOf(EVERY)) else checked)
            .putStringSet(SHIPPED, (ours + pictures.map { (name, hash) -> "picture:$name=$hash" }).toSet()).apply()
    }

    private fun asShipped(library: InputLibrary, shipped: InputLibrary, id: String): Boolean {
        val part = shipped.profiles.firstOrNull { it.id == id }?.parts?.get(InputRole.PRIMARY) ?: return false
        if (library.profiles.firstOrNull { it.id == id }?.parts?.get(InputRole.PRIMARY) != part) return false
        val layout = shipped.layouts.first { it.id == part.layout }
        return library.layouts.firstOrNull { it.id == layout.id }?.copy(screen = layout.screen) == layout &&
            library.bindings.firstOrNull { it.id == part.bindings } == shipped.preset(part.bindings)
    }

    @Volatile private var shippedLayouts: List<SavedInputLayout>? = null

    // Copies of a preset carry the gamepad's origin, so a copy is known by the preset's own tint and buttons, or, once its
    // colour was changed, by buttons and pictures that only one preset has.
    fun shippedLayout(context: Context, layout: SavedInputLayout): SavedInputLayout? {
        val layouts = shippedLayouts ?: runCatching { InputLibraries.decode(asset(context, "presets.json"))?.layouts }.getOrNull()
            ?.filter { it.id.startsWith(PREFIX) }?.also { shippedLayouts = it } ?: return null
        val ids = layout.elements.map { it.id }.toSet()
        val art = layout.elements.map { it.id to it.image }.toSet()
        return layouts.firstOrNull { it.id == layout.id }
            ?: layouts.firstOrNull { it.style.tint == layout.style.tint && it.elements.map { e -> e.id }.toSet() == ids }
            ?: layouts.singleOrNull { it.elements.map { e -> e.id to e.image }.toSet() == art }
    }

    private fun records(saved: Set<String>) = saved.associate { it.substringBeforeLast('=') to it.substringAfterLast('=') }

    private fun presetIds(library: InputLibrary) = library.profiles.map { it.id }.filter { it.startsWith(PREFIX) }.toSet()

    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }.take(32)

    internal fun fingerprint(library: InputLibrary, id: String): String? {
        val part = library.profiles.firstOrNull { it.id == id }?.parts?.get(InputRole.PRIMARY) ?: return null
        val layout = library.layouts.firstOrNull { it.id == part.layout } ?: return null
        val bindings = library.bindings.firstOrNull { it.id == part.bindings } ?: return null
        val encoded = JSONObject(InputLibraries.encode(InputLibrary(emptyList(), listOf(layout), listOf(bindings))))
        return hash((canonical(encoded.getJSONArray("layouts")) + canonical(encoded.getJSONArray("bindings"))).toByteArray())
    }

    // A field the library format gains later is written at its default, so values that are off, empty or zero are left
    // out: otherwise every preset would read as changed by the user after such an update and stop taking new revisions.
    internal fun canonical(value: Any?): String = when (value) {
        is JSONObject -> value.keys().asSequence().sorted().filterNot { idle(value.opt(it)) }
            .joinToString(",", "{", "}") { JSONObject.quote(it) + ":" + canonical(value.opt(it)) }
        is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { canonical(value.opt(it)) }
        is String -> JSONObject.quote(value)
        else -> value.toString()
    }

    private fun idle(value: Any?) = value == null || value == JSONObject.NULL || value == false || value == "" ||
        value is Number && value.toDouble() == 0.0 || value is JSONObject && value.length() == 0 || value is JSONArray && value.length() == 0

    // A preset still as the app last wrote it takes the new revision's layout and buttons; one the user changed stays theirs.
    private fun refresh(library: InputLibrary, shipped: InputLibrary, records: Map<String, String>): InputLibrary {
        var result = library
        for (profile in shipped.profiles.filter { it.id.startsWith(PREFIX) }) {
            val recorded = records["preset:${profile.id}"] ?: continue
            if (fingerprint(result, profile.id) != recorded || asShipped(result, shipped, profile.id)) continue
            val part = profile.parts.getValue(InputRole.PRIMARY)
            if (result.profile(profile.id).parts[InputRole.PRIMARY] != part) continue
            val bindings = shipped.preset(part.bindings)
            val layout = shipped.layouts.first { it.id == part.layout }
            result = result.copy(layouts = result.layouts.map { if (it.id == layout.id) layout.copy(screen = it.screen) else it },
                bindings = result.bindings.map { if (it.id == bindings.id) bindings else it })
        }
        return result
    }

    // A picture still as the app last wrote it is replaced by the new one; one the user put under that name stays.
    private fun copyPictures(context: Context, records: Map<String, String>): Map<String, String> {
        val folder = File(context.filesDir, InputButtonImages.DIR).apply { mkdirs() }
        val ours = mutableMapOf<String, String>()
        for (name in context.assets.list("$DIR/keys").orEmpty()) {
            val bytes = context.assets.open("$DIR/keys/$name").use { it.readBytes() }
            val target = File(folder, name)
            val fresh = hash(bytes)
            if (target.exists()) {
                val current = hash(target.readBytes())
                if (current == fresh) ours[name] = fresh
                if (current == fresh || current != records["picture:$name"]) continue
            }
            val part = File(folder, "$name.part")
            part.writeBytes(bytes)
            check(part.renameTo(target)) { "could not write $target" }
            ours[name] = fresh
        }
        return ours
    }

    internal class Merged(val library: InputLibrary, val offered: Set<String>, val complete: Boolean)

    // A preset or a console's choice of it is offered once: what the user then edits, removes or picks instead stays theirs.
    // One a full library had no room for is not counted as offered, so it comes once there is room.
    internal fun merge(library: InputLibrary, shipped: InputLibrary, offered: Set<String>, wanted: Set<String>?): Merged {
        val own = library.profile(InputProfile.GAME).parts
        val seen = offered.toMutableSet()
        var complete = true
        var result = library
        for (profile in shipped.profiles.filter { it.id.startsWith(PREFIX) }) {
            val systems = shipped.games.filterValues { it.profile == profile.id }.keys.filter { wanted == null || it in wanted }
            if (systems.isEmpty()) continue
            val part = profile.parts.getValue(InputRole.PRIMARY)
            val layout = shipped.layouts.first { it.id == part.layout }
            val bindings = shipped.preset(part.bindings)
            if (profile.id !in seen) {
                val taken = result.profiles.any { it.id == profile.id } || result.layouts.any { it.id == layout.id } ||
                    result.bindings.any { it.id == bindings.id }
                val room = result.profiles.size < MAX_PROFILES && result.layouts.size < MAX_LAYOUTS && result.bindings.size < MAX_BINDINGS
                if (!taken && !room) { complete = false; continue }
                seen += profile.id
                if (!taken) result = result.copy(profiles = result.profiles + profile.copy(parts = own + (InputRole.PRIMARY to part)),
                    layouts = result.layouts + layout, bindings = result.bindings + bindings)
            }
            if (result.profiles.none { it.id == profile.id }) continue
            for (key in systems) {
                if (key in seen) continue
                if (key !in result.games && result.games.size >= MAX_INPUT_SCOPES) { complete = false; continue }
                seen += key
                if (key !in result.games) result = result.copy(games = result.games + (key to GameInput(inputScopeName(key), profile.id)))
            }
        }
        return Merged(result, seen, complete)
    }
}
