package com.droiddeck.launcher.frontend

import android.content.Context
import android.util.Log
import com.droiddeck.launcher.input.GameInput
import com.droiddeck.launcher.input.InputAction
import com.droiddeck.launcher.input.InputLibraries
import com.droiddeck.launcher.input.InputLibrary
import com.droiddeck.launcher.input.InputPart
import com.droiddeck.launcher.input.InputRole
import com.droiddeck.launcher.input.SavedInputProfile
import com.droiddeck.launcher.input.inputName
import com.droiddeck.launcher.input.newInputId
import com.droiddeck.launcher.session.SessionPrefs
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

// A ROM and its system each keep their controls as one of the library's games, under the scope's key.
// The first of them that has an entry governs the ROM whole; with none, the ROM plays as every game does.

internal const val MAX_INPUT_SCOPES = 512
private const val MAX_KEY_LENGTH = 128
private const val MAX_BINDINGS = 512
private const val MAX_LAYOUTS = 256

internal class InputScopeLimit : IllegalArgumentException()

internal fun inputScopeKey(scope: String): String {
    if (scope.length <= MAX_KEY_LENGTH) return scope
    val digest = MessageDigest.getInstance("SHA-256").digest(scope.toByteArray(Charsets.UTF_8))
    return "rom-sha256:" + digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

internal fun inputScopeName(scope: String): String {
    val name = if (RomScope.isSystem(scope)) scope.removePrefix(RomScope.SYSTEM).let { Library.systemName(it) ?: it.uppercase() }
        else scope.substringAfterLast('/').substringBeforeLast('.')
    return name.trim().take(80).ifEmpty { scope.take(80) }
}

internal fun InputLibrary.governing(chain: List<String>): String? = chain.map(::inputScopeKey).firstOrNull { it in games }

private fun InputLibrary.withRoomFor(key: String): InputLibrary {
    if (key !in games && games.size >= MAX_INPUT_SCOPES) throw InputScopeLimit()
    return this
}

private fun InputLibrary.ownedCopy(part: InputPart, bindingsId: String = newInputId(), layoutId: String = newInputId()): Pair<InputLibrary, InputPart> {
    val source = preset(part.bindings)
    val layout = part.layout?.let { id -> layouts.first { it.id == id } }?.takeIf { it.editable }?.let { it.derived(layoutId, it.name) }
    val copied = source.copy(id = bindingsId, layoutId = layout?.id ?: source.layoutId)
    return (if (layout == null) this else withLayout(layout)).withPreset(copied) to InputPart(copied.id, layout?.id ?: part.layout)
}

internal fun InputLibrary.withScopeProfile(scope: String, profile: String?): InputLibrary {
    val key = inputScopeKey(scope)
    val cleared = resetGame(key)
    return if (profile == null) cleared else cleared.withRoomFor(key).withGameProfile(key, inputScopeName(scope), profile)
}

internal fun InputLibrary.adoptScope(scope: String, inherited: List<String>): InputLibrary {
    val key = inputScopeKey(scope)
    if (key in games) return this
    val source = governing(inherited)?.let(games::getValue) ?: return this
    var result = withRoomFor(key)
    var entry = source.copy(name = inputScopeName(scope), parts = emptyMap())
    for ((role, part) in source.parts) {
        val (next, copy) = result.ownedCopy(part)
        result = next
        entry = entry.copy(parts = entry.parts + (role to copy))
    }
    return result.copy(games = result.games + (key to entry))
}

internal fun InputLibrary.withScopePart(scope: String, inherited: List<String>, role: InputRole, bindingsId: String): InputLibrary {
    val key = inputScopeKey(scope)
    if (games[key]?.parts?.get(role)?.bindings == bindingsId) return this
    require(!isGameOwnedBindings(bindingsId)) { "Game-owned mappings cannot be used as shared mappings" }
    val cleared = withRoomFor(key).adoptScope(scope, inherited).resetGame(key, role)
    if (cleared.activePart(false, role, key).bindings == bindingsId) return cleared
    val picked = cleared.preset(bindingsId)
    if (role == InputRole.PHYSICAL) {
        require(picked.physical)
        val base = cleared.preset(cleared.activePart(false, role, key).bindings).controls
        val controls = (picked.controls.keys + base.keys).filter { (picked.controls[it] ?: InputAction.Native()) != (base[it] ?: InputAction.Native()) }
            .associateWith { picked.controls[it] ?: InputAction.Native() }
        val entry = (cleared.games[key] ?: GameInput(inputScopeName(scope))).copy(controls = controls)
        return cleared.copy(games = if (entry.empty) cleared.games - key else cleared.games + (key to entry))
    }
    val (result, part) = cleared.ownedCopy(InputPart(picked.id, picked.layoutId))
    val entry = result.games[key] ?: GameInput(inputScopeName(scope))
    return result.copy(games = result.games + (key to entry.copy(parts = entry.parts + (role to part))))
}

internal fun InputLibrary.saveScopeCombination(scope: String, inherited: List<String>, name: String, id: String = newInputId()): InputLibrary {
    val key = inputScopeKey(scope)
    val adopted = withRoomFor(key).adoptScope(scope, inherited)
    val base = adopted.profile(adopted.activeId(false, key)).base
    val own = adopted.games[key]?.controls.orEmpty()
    val buttons = if (own.isEmpty()) null else adopted.activeBindings(false, InputRole.PHYSICAL, key).copy(id = newInputId(), name = inputName(name))
    val parts = InputRole.entries.associateWith { role ->
        if (role == InputRole.PHYSICAL && buttons != null) InputPart(buttons.id) else adopted.activePart(false, role, key)
    }
    var result = (if (buttons == null) adopted else adopted.withPreset(buttons)).withProfile(SavedInputProfile(id, inputName(name), base, parts))
    for (role in InputRole.entries) if (role != InputRole.PHYSICAL || buttons == null) result = result.usePart(id, role, id, shared = false)
    return result.resetGame(key).withGameProfile(key, inputScopeName(scope), id)
}

// Controls of a ROM that is gone are dropped only to make room for another's, and only when the folder it was in is
// still there: a card that is out or a renamed folder takes its games away without their controls being lost.
internal fun InputLibrary.withoutGoneRoms(roms: File): InputLibrary {
    var result = this
    for (key in games.keys) {
        val path = key.removePrefix(RomScope.ROM)
        if (path == key || path.startsWith("/")) continue
        val file = File(roms, path)
        if (file.parentFile?.isDirectory == true && !file.exists()) result = result.resetGame(key)
    }
    return result
}

internal fun updateInputScopes(context: Context, change: (InputLibrary) -> InputLibrary): InputLibrary = try {
    InputLibraries.update(context, change)
} catch (full: InputScopeLimit) {
    val roms = SessionPrefs.romsDir(context).takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.isDirectory } ?: throw full
    InputLibraries.update(context) { change(it.withoutGoneRoms(roms)) }
}

// The per-game editor copies a part from what the game's own entry uses, so a scope still inheriting from its system is
// given that first. The second value is the library as adopted, or null when nothing had to be.
internal fun adoptForEdit(context: Context, chain: List<String>): Pair<InputLibrary, InputLibrary?> {
    val scope = chain.first()
    val before = InputLibraries.read(context)
    if (inputScopeKey(scope) in before.games || before.governing(chain.drop(1)) == null) return before to null
    return updateInputScopes(context) { it.adoptScope(scope, chain.drop(1)) }.let { it to it }
}

// An editor closed with nothing changed leaves the scope inheriting as it did before it opened.
internal fun closeScopeEdit(context: Context, scope: String, role: InputRole, wasInherited: Boolean, adopted: InputLibrary?): InputLibrary {
    val key = inputScopeKey(scope)
    return InputLibraries.update(context) { saved ->
        val kept = if (wasInherited && saved.games[key]?.parts?.containsKey(role) == true && saved.gameChanges(false, key, role) == 0)
            saved.resetGame(key, role) else saved
        adopted?.let { kept.dropUnchangedAdoption(scope, it) } ?: kept
    }
}

// An editor's close is written down when it opens, so one whose process was killed is closed when a game page next opens.
internal object ScopeEditJournal {
    private val process = UUID.randomUUID().toString()

    private fun dir(context: Context) = File(context.filesDir, "input-scope-edits")

    private fun file(context: Context, scope: String, role: InputRole) =
        File(dir(context), UUID.nameUUIDFromBytes("$scope\n${role.name}".toByteArray(Charsets.UTF_8)).toString() + ".json")

    // Without the entry only a killed editor misses its close, so an editor still opens when it cannot be written.
    fun opened(context: Context, scope: String, role: InputRole, wasInherited: Boolean, adopted: InputLibrary?) {
        val doc = JSONObject().put("process", process).put("scope", scope).put("role", role.name).put("wasInherited", wasInherited)
        adopted?.let { doc.put("adopted", InputLibraries.encode(it)) }
        val target = file(context, scope, role)
        val temp = File(target.path + ".tmp")
        runCatching {
            target.parentFile?.mkdirs()
            temp.writeText(doc.toString())
            if (!temp.renameTo(target)) temp.delete()
        }.onFailure { Log.w("ScopeEditJournal", "$scope: not written: $it"); temp.delete() }
    }

    fun closed(context: Context, scope: String, role: InputRole) {
        file(context, scope, role).delete()
    }

    fun finishInterrupted(context: Context, current: String = process): Boolean {
        var finished = false
        for (entry in dir(context).listFiles { f -> f.name.endsWith(".json") }.orEmpty()) {
            val doc = runCatching { JSONObject(entry.readText()) }.getOrNull()
            if (doc?.optString("process") == current) continue
            if (doc != null) runCatching {
                val adopted = doc.optString("adopted").takeIf { it.isNotEmpty() }?.let { InputLibraries.decode(it) ?: return@runCatching }
                closeScopeEdit(context, doc.getString("scope"), InputRole.valueOf(doc.getString("role")), doc.getBoolean("wasInherited"), adopted)
                finished = true
            }
            entry.delete()
        }
        return finished
    }
}

internal fun InputLibrary.dropUnchangedAdoption(scope: String, adopted: InputLibrary): InputLibrary {
    val key = inputScopeKey(scope)
    val entry = games[key] ?: return this
    if (entry != adopted.games[key]) return this
    val same = entry.parts.values.all { part ->
        bindings.firstOrNull { it.id == part.bindings } == adopted.bindings.firstOrNull { it.id == part.bindings } &&
            layouts.firstOrNull { it.id == part.layout } == adopted.layouts.firstOrNull { it.id == part.layout }
    }
    return if (same) resetGame(key) else this
}

object InputScopes {
    private var stored: String? = null
    private var keys: Set<String> = emptySet()

    @Synchronized
    fun sessionKey(context: Context, chain: List<String>, saved: String? = null): String? {
        if (chain.isEmpty()) return null
        val prefs = context.getSharedPreferences("input-profiles", Context.MODE_PRIVATE)
        if (stored == null || prefs.getString("library", null) !== stored) {
            stored = prefs.getString("library", null)
            keys = InputLibraries.read(context).games.keys
        }
        return chain.map(::inputScopeKey).firstOrNull { it in keys } ?: saved?.takeIf { it in keys }
    }
}

// Libraries saved before scopes became games keep them under "scoped": a profile, and picks of shared mappings.
internal object LegacyInputScopes {
    const val BACKUP = "library-before-scope-merge"
    private const val AUTO = "auto"

    fun into(doc: JSONObject, library: InputLibrary, context: Context?): InputLibrary {
        val saved = doc.optJSONObject("scoped")?.takeIf { it.length() > 0 } ?: return library
        if (context != null) context.getSharedPreferences("input-profiles", Context.MODE_PRIVATE).let { prefs ->
            if (!prefs.contains(BACKUP)) prefs.edit().putString(BACKUP, doc.toString()).apply()
        }
        var result = library
        val scopes = saved.keys().asSequence().filter(RomScope::valid).sorted().sortedByDescending(RomScope::isSystem)
        for (scope in scopes) {
            val key = inputScopeKey(scope)
            if (key in result.games || result.games.size >= MAX_INPUT_SCOPES) continue
            val value = saved.optJSONObject(scope) ?: continue
            val picks = value.optJSONObject("parts")
            val chosen = value.optString("profile", AUTO).takeIf { id -> result.profiles.any { it.id == id } }
            var entry = GameInput(inputScopeName(scope), chosen)
            for (role in InputRole.entries) {
                val picked = picks?.optString(role.name, "").orEmpty()
                val (next, part) = result.pickedCopy(scope, role, picked) ?: continue
                result = next
                entry = entry.copy(parts = entry.parts + (role to part))
            }
            if (entry.profile == null && entry.parts.isNotEmpty()) entry = entry.copy(profile = systemOf(scope)?.let { result.games[it]?.profile })
            if (entry.profile != null || entry.parts.isNotEmpty()) result = result.copy(games = result.games + (key to entry))
        }
        return result.withGameControlOverrides()
    }

    private fun systemOf(scope: String): String? {
        val path = scope.removePrefix(RomScope.ROM)
        return if (!scope.startsWith(RomScope.ROM) || path.startsWith("/")) null else RomScope.forGame(RomScope.ROMS + path).system
    }

    private fun InputLibrary.pickedCopy(scope: String, role: InputRole, bindingsId: String): Pair<InputLibrary, InputPart>? {
        val picked = bindings.firstOrNull { it.id == bindingsId } ?: return null
        val layout = picked.layoutId?.let { id -> layouts.firstOrNull { it.id == id } ?: return null }
        if (picked.physical != (role == InputRole.PHYSICAL) || !picked.compatible(layout) || layout?.supports(role) == false) return null
        if (bindings.size >= MAX_BINDINGS || (layout?.editable == true && layouts.size >= MAX_LAYOUTS)) return null
        fun id(kind: String) = "scope." + UUID.nameUUIDFromBytes("$scope\n${role.name}\n$kind".toByteArray(Charsets.UTF_8))
        return ownedCopy(InputPart(picked.id, picked.layoutId), id("bindings"), id("layout"))
    }
}
