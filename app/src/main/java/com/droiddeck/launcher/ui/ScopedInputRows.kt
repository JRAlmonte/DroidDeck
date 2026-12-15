package com.droiddeck.launcher.ui

import kotlinx.coroutines.launch

import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.droiddeck.launcher.R
import com.droiddeck.launcher.frontend.InputScopeLimit
import com.droiddeck.launcher.frontend.MAX_INPUT_SCOPES
import com.droiddeck.launcher.frontend.governing
import com.droiddeck.launcher.frontend.inputScopeKey
import com.droiddeck.launcher.frontend.saveScopeCombination
import com.droiddeck.launcher.frontend.updateInputScopes
import com.droiddeck.launcher.frontend.withScopePart
import com.droiddeck.launcher.frontend.withScopeProfile
import com.droiddeck.launcher.input.*

private const val INHERIT = "inherit"
private const val GAME_BUTTONS = "game-buttons"

internal fun Throwable.inputFailure(context: Context): String =
    if (this is InputScopeLimit) context.getString(R.string.input_scope_limit, MAX_INPUT_SCOPES) else message ?: context.getString(R.string.input_save_failed)

@Composable
internal fun ScopeRow(host: MenuHost, tag: String, scopes: List<String>, target: String?, chipModifier: Modifier, onPick: (String?) -> Unit) {
    ChoiceRow(host, tag, stringResource(R.string.input_scope), null,
        listOf<Pair<String?, String>>(null to stringResource(R.string.input_scope_all)) + scopes.map { it to scopeLabel(it) }, target,
        chipModifier = chipModifier, onPick = onPick)
}

@Composable
internal fun scopeLabel(key: String): String =
    if (com.droiddeck.launcher.frontend.RomScope.isSystem(key)) key.removePrefix(com.droiddeck.launcher.frontend.RomScope.SYSTEM).let { folder ->
        stringResource(R.string.input_scope_system, com.droiddeck.launcher.frontend.Library.systemName(folder) ?: folder.uppercase())
    } else stringResource(R.string.input_scope_game)

@Composable
internal fun ScopedInputQuickSettings(host: MenuHost, scope: List<String>, fixedScope: Boolean = false, onChanged: (InputRole?) -> Unit = {},
    inWindow: Boolean = false, track: (String) -> Modifier = { Modifier }, selection: MutableState<String?>? = null) {
    val context = LocalContext.current
    val library by rememberInputLibrary()
    var failure by remember { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    val updates = androidx.compose.runtime.rememberCoroutineScope()
    fun update(role: InputRole?, change: (InputLibrary) -> InputLibrary) {
        updates.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { updateInputScopes(context, change) } }
                .onSuccess { onChanged(role) }.onFailure { failure = it.inputFailure(context) }
        }
    }
    val ownSelection = remember(scope) { mutableStateOf(scope.firstOrNull { inputScopeKey(it) in library.games }) }
    var picked by selection ?: ownSelection
    val target = if (fixedScope) scope.firstOrNull() else picked
    val inherited = target?.let { scope.drop(scope.indexOf(it) + 1) }.orEmpty()
    val viewKey = target?.let { library.governing(listOf(it) + inherited) }
    val own = target?.let { library.games[inputScopeKey(it)] }
    val active = profileLabel(context, library.profile(library.activeId(false, viewKey)))
    val mixedId = quickMixedChoiceId(library)
    val mixed = if (target == null) library.mixed(false) else own?.parts?.isNotEmpty() == true || own?.controls?.isNotEmpty() == true
    val first = if (target == null) InputProfiles.AUTO to stringResource(R.string.flow_default_profile, profileLabel(context, library.profile(library.defaultId(false))))
        else INHERIT to stringResource(R.string.input_quick_inherit, profileLabel(context, library.profile(library.activeId(false, library.governing(inherited)))))
    val profiles = listOf(first) + library.profiles.map { it.id to profileLabel(context, it) } +
        if (mixed) listOf(mixedId to stringResource(R.string.input_quick_mixed, active)) else emptyList()
    val selected = when {
        mixed -> mixedId
        target == null -> library.selection(false).profile
        else -> own?.profile ?: INHERIT
    }
    fun save(name: String) = update(null) { if (target == null) it.saveSelection(false, name) else it.saveScopeCombination(target, inherited, name) }

    if (scope.isNotEmpty() && !fixedScope) ScopeRow(host, "input-scope", scope, target, track("input-scope")) { picked = it }
    ChoiceRow(host, "input-profile", stringResource(R.string.input_profile), null, profiles, selected, chipModifier = track("input-profile")) { id ->
        if (id != mixedId) update(null) {
            if (target == null) it.selectProfile(false, id) else it.withScopeProfile(target, id.takeUnless { it == INHERIT })
        }
    }
    ActionRow(stringResource(R.string.input_quick_mix_parts), null, stringResource(if (expanded) R.string.common_hide else R.string.common_show),
        { expanded = !expanded }, modifier = track("input-profile-expand").testTag("input-profile-expand"))
    if (expanded) {
        for (role in InputRole.entries) {
            val tag = "input-part-${role.name}"
            val shared = quickRoleChoices(library, role)
            val buttons = if (role == InputRole.PHYSICAL) library.games[viewKey]?.controls.orEmpty() else emptyMap()
            val current = if (buttons.isEmpty()) library.activePart(false, role, viewKey).bindings else {
                val effective = library.activeBindings(false, role, viewKey).controls
                shared.firstOrNull { (id, _) -> library.preset(id).controls.let { c -> (c.keys + effective.keys).all {
                    (c[it] ?: InputAction.Native()) == (effective[it] ?: InputAction.Native()) } } }?.first ?: GAME_BUTTONS
            }
            val label = if (current == GAME_BUTTONS) stringResource(R.string.flow_game_changes, buttons.size) else library.bindings.firstOrNull { it.id == current }?.name
            val choices = if (shared.any { it.first == current }) shared else shared + (current to label.orEmpty())
            ChoiceRow(host, tag, roleLabel(role), null, choices, current, chipModifier = track(tag)) { id ->
                if (id != current && id != GAME_BUTTONS) update(role) { if (target == null) it.selectPart(false, role, id) else it.withScopePart(target, inherited, role, id) }
            }
        }
        if (mixed && !(inWindow && naming)) ActionRow(stringResource(R.string.input_save_combination), null, stringResource(R.string.gesture_save_changes),
            { naming = true }, modifier = track("input-save-combination").testTag("input-save-combination"))
        if (mixed && inWindow && naming) {
            var name by rememberSaveable { mutableStateOf("") }
            DrawerInputPrompt(stringResource(R.string.input_save_combination), stringResource(R.string.gesture_save_changes),
                onConfirm = { save(name); naming = false }, onCancel = { naming = false }, enabled = name.isNotBlank(),
                confirmModifier = track("input-save-combination-confirm").testTag("input-save-combination-confirm"),
                cancelModifier = track("input-save-combination-cancel").testTag("input-save-combination-cancel")) {
                OutlinedTextField(name, { name = it.take(80) }, singleLine = true, label = { Text(stringResource(R.string.input_name)) },
                    modifier = track("input-save-combination-name").testTag("input-save-combination-name"))
            }
        }
    }
    if (naming && !inWindow) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(onDismissRequest = { naming = false }, title = { Text(stringResource(R.string.input_save_combination)) },
            text = { OutlinedTextField(name, { name = it.take(80) }, singleLine = true, label = { Text(stringResource(R.string.input_name)) }) },
            confirmButton = { PadTextButton(enabled = name.isNotBlank(), onClick = { save(name); naming = false }) { Text(stringResource(R.string.gesture_save_changes)) } },
            dismissButton = { PadTextButton(onClick = { naming = false }) { Text(stringResource(R.string.common_cancel)) } })
    }
    failure?.let { message ->
        if (inWindow) DrawerInputPrompt(stringResource(R.string.input_save_failed), stringResource(R.string.common_ok),
            onConfirm = { failure = null }, confirmModifier = track("input-save-error-ok")) { Text(message) }
        else AlertDialog(onDismissRequest = { failure = null }, title = { Text(stringResource(R.string.input_save_failed)) },
            text = { Text(message) }, confirmButton = { PadTextButton(onClick = { failure = null }) { Text(stringResource(R.string.common_ok)) } })
    }
}

@Composable
internal fun RomControlsGroup(host: MenuHost, a: DrawerActions, scope: List<String>, track: (String) -> Modifier) {
    val context = LocalContext.current
    val library by rememberInputLibrary()
    val key = library.governing(scope)
    val active = profileLabel(context, library.profile(library.activeId(false, key)))
    val selection = remember(scope) {
        mutableStateOf(com.droiddeck.launcher.session.SessionState.inputRomScope.let { picked ->
            if (picked == "") null else picked?.takeIf { it in scope } ?: scope.firstOrNull { inputScopeKey(it) == key }
        })
    }
    LaunchedEffect(selection.value) { com.droiddeck.launcher.session.SessionState.inputRomScope = selection.value ?: "" }
    SettingsGroup(stringResource(R.string.flow_controls), key = "controller-input", detail = active) {
        ScopedInputQuickSettings(host, scope, onChanged = a.onInputSelection, inWindow = true, track = track, selection = selection)
        ActionRow(stringResource(R.string.flow_buttons), selection.value?.let { scopeLabel(it) } ?: active, stringResource(R.string.flow_remap), a.onEditButtons,
            modifier = track("input-buttons").testTag("input-edit-buttons"))
        a.onEditLayout?.let { edit ->
            val configuration = LocalConfiguration.current
            val layout = library.activeLayout(false, InputRole.PRIMARY, key)?.name?.let { name ->
                name + " · " + stringResource(if (configuration.screenHeightDp > configuration.screenWidthDp) R.string.flow_portrait else R.string.flow_landscape)
            }
            ActionRow(stringResource(R.string.flow_layout), layout, stringResource(R.string.touch_edit_layout), edit,
                modifier = track("input-layout").testTag("input-edit-layout"))
        }
        ActionRow(stringResource(R.string.flow_all_settings), null, stringResource(R.string.ctrl_edit), a.onInputSettings,
            modifier = track("input-settings").testTag("input-profile-edit"))
    }
}

internal fun InputLibrary.gamesWithOverrides() = games.filterKeys { !com.droiddeck.launcher.frontend.RomScope.isSystem(it) }

@Composable
internal fun InputSystemsGroup(host: MenuHost, library: InputLibrary, update: ((InputLibrary) -> InputLibrary) -> Boolean) {
    val context = LocalContext.current
    val systems = library.games.filterKeys(com.droiddeck.launcher.frontend.RomScope::isSystem).toSortedMap()
    if (systems.isEmpty()) return
    val mixedId = quickMixedChoiceId(library)
    SettingsGroup(stringResource(R.string.input_default_profiles)) {
        for ((key, chosen) in systems) {
            val mixed = chosen.parts.isNotEmpty() || chosen.controls.isNotEmpty()
            ChoiceRow(host, "auto-$key", scopeLabel(key), null,
                listOf("" to stringResource(R.string.input_quick_inherit, profileLabel(context, library.profile(library.activeId(false))))) +
                    library.profiles.map { it.id to profileLabel(context, it) } +
                    if (mixed) listOf(mixedId to stringResource(R.string.input_quick_mixed, profileLabel(context, library.profile(library.activeId(false, key))))) else emptyList(),
                if (mixed) mixedId else chosen.profile.orEmpty()) { id ->
                if (id != mixedId) update { it.withScopeProfile(key, id.ifEmpty { null }) }
            }
        }
    }
}
