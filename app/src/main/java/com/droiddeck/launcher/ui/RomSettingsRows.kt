package com.droiddeck.launcher.ui

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.droiddeck.launcher.R
import com.droiddeck.launcher.frontend.Library
import com.droiddeck.launcher.frontend.adoptForEdit
import com.droiddeck.launcher.frontend.closeScopeEdit
import com.droiddeck.launcher.frontend.ScopeEditJournal
import com.droiddeck.launcher.frontend.governing
import com.droiddeck.launcher.frontend.inputScopeKey
import com.droiddeck.launcher.frontend.inputScopeName
import com.droiddeck.launcher.frontend.RomPrefs
import com.droiddeck.launcher.frontend.RomPrefs.Setting
import com.droiddeck.launcher.frontend.RomScope
import com.droiddeck.launcher.frontend.ScreenRects
import com.droiddeck.launcher.frontend.ScreenRects.Screen
import android.content.Context
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.viewinterop.AndroidView
import com.droiddeck.launcher.input.InputLibraries
import com.droiddeck.launcher.session.SessionPrefs
import com.droiddeck.launcher.input.InputRole
import com.droiddeck.launcher.input.InputLibrary
import com.droiddeck.launcher.input.SavedInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

// Eden's forks keep its files and its other settings but have no frame-rate overlay.
private fun emulatorOf(e: Library.Emulator) =
    if (e.catalog == "eden" && Regex(com.droiddeck.launcher.frontend.EmulatorCatalog.EDEN_FORKS).containsMatchIn("${e.appKey} ${e.name}".lowercase())) RomPrefs.EDEN_FORK
    else e.catalog ?: e.id

@Composable
internal fun EmulatorSettingsGroup(e: Library.Emulator, a: FrontEndActions) {
    val scopes = e.plays.flatMap { play -> play.scopes.mapNotNull { key -> RomScope.system(key)?.let { it to if (play.scopes.size > 1) Library.systemName(key) ?: play.name else play.name } } }
    if (scopes.isEmpty()) return
    val host = rememberMenuHost()
    var scope by remember(e.id, scopes) { mutableStateOf(scopes.first().first) }
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (scopes.size > 1) SettingsGroup(stringResource(R.string.emu_settings_scope)) {
            ChoiceRow(host, "emu-settings-scope-${e.id}", stringResource(R.string.emu_settings_scope_rows), null, scopes, scope) { scope = it }
        }
        RomSettingsRows(host, emulatorOf(e), listOf(scope), a)
        Note(stringResource(R.string.emu_settings_shared, scopes.first { it.first == scope }.second))
    }
}

@Composable
internal fun RomSettingsGroup(e: Library.Emulator, g: Library.Rom, a: FrontEndActions) {
    val chain = remember(e.id, g.guestPath) { RomScope.forGame(g.guestPath, Library.systemOfProgram(e.program)).keys }
    if (chain.isEmpty()) return
    val host = rememberMenuHost()
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RomSettingsRows(host, emulatorOf(e), chain, a)
    }
}

@Composable
private fun RomSettingsRows(host: MenuHost, emulator: String, chain: List<String>, a: FrontEndActions) {
    val context = LocalContext.current
    var presets by remember { mutableIntStateOf(0) }
    val systems = chain.filter(RomScope::isSystem)
    androidx.compose.runtime.LaunchedEffect(systems) {
        if (!com.droiddeck.launcher.frontend.ConsolePresets.ready(systems)) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.droiddeck.launcher.frontend.ConsolePresets.ensure(context, systems) }
            presets++
        }
    }
    var saved by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (kotlinx.coroutines.withContext(scopeEditDispatcher) { ScopeEditJournal.finishInterrupted(context.applicationContext) }) saved++
    }
    val key = chain.first()
    androidx.compose.runtime.key(chain, presets) {
        SettingsGroup(stringResource(R.string.drawer_page_controller)) {
            ScopedInputQuickSettings(host, chain, fixedScope = true)
            RomEditorRow(chain, InputRole.PHYSICAL)
            RomEditorRow(chain, InputRole.PRIMARY)
        }
    }
    val inherited = chain.drop(1)
    for (screen in listOf(false, true)) {
        val settings = RomPrefs.settings(emulator, chain).filter { it.screen == screen }
        if (settings.isEmpty() && !screen) continue
        SettingsGroup(stringResource(if (screen) R.string.rom_controls_screen else R.string.rom_controls_emulator)) {
            if (screen) RomPicturePositionRow(host, chain, chain.first(), chain)
            for (setting in settings.filter { it.hasChooser }) {
                val chosen = remember(saved, key, setting) { RomPrefs.get(context, setting, key)?.let { RomPrefs.applied(setting, emulator, chain, it) }.orEmpty() }
                val parent = remember(saved, inherited, setting, LocalConfiguration.current.smallestScreenWidthDp) {
                    (RomPrefs.resolve(context, setting, inherited) ?: RomPrefs.unchosen(context, setting, chain))?.let { RomPrefs.applied(setting, emulator, chain, it) }
                }
                val arranged = remember(saved, chain) { chain.any { ScreenRects.parse(RomPrefs.get(context, Setting.N3DS_SCREENS, it)) != null } }
                val own = stringResource(R.string.rom_controls_own)
                val labels = setting.values.associateWith { valueText(setting, it) } + (RomPrefs.OWN to own)
                val unset = "" to (parent?.let { stringResource(R.string.input_quick_inherit, labels[it] ?: it) } ?: stringResource(R.string.rom_controls_unset))
                val options = listOf(unset) + listOfNotNull((RomPrefs.OWN to own).takeIf { parent != null && parent != RomPrefs.OWN || chosen == RomPrefs.OWN }) +
                    RomPrefs.values(setting, emulator, chain).filter { it != ScreenRects.LAYOUT || setting != Setting.N3DS_LAYOUT || arranged }
                    .map { it to labels.getValue(it) }
                val note = if (setting == Setting.SHOW_FPS && emulator == "eden") stringResource(R.string.rom_screen_show_fps_window) else null
                ChoiceRow(host, "rom-${setting.key}-$key", stringResource(settingLabel(setting)), note, options, chosen) { value ->
                    RomPrefs.set(context, setting, key, value.ifEmpty { null })
                    saved++
                }
            }
            if (Setting.N3DS_SCREENS in settings) RomScreenArrangeRow(chain) { saved++ }
            if (settings.isNotEmpty()) Text(stringResource(R.string.rom_controls_hint) + " " + stringResource(R.string.rom_controls_put_back), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

@Composable
internal fun RunPicturePositionRows(host: MenuHost, scopes: List<String>, track: (String) -> Modifier) {
    val context = LocalContext.current
    var target by remember(scopes) { mutableStateOf(scopes.firstOrNull { RomPrefs.get(context, RomPrefs.PICTURE, it) != null }) }
    if (scopes.isNotEmpty()) ScopeRow(host, "picture-scope", scopes, target, track("picture-scope")) { target = it }
    RomPicturePositionRow(host, target?.let { scopes.drop(scopes.indexOf(it)) }.orEmpty(), target, scopes, track("picture-position"))
}

@Composable
private fun RomPicturePositionRow(host: MenuHost, chain: List<String>, target: String?, shapeOf: List<String>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var saved by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> saved++ }
        RomPrefs.store(context).registerOnSharedPreferenceChangeListener(listener)
        onDispose { RomPrefs.store(context).unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val labels = listOf("center" to R.string.display_position_center, "top" to R.string.display_position_top, "bottom" to R.string.display_position_bottom,
        "left" to R.string.display_position_left, "right" to R.string.display_position_right).map { (v, l) -> v to stringResource(l) }
    val chosen = remember(saved, target) {
        if (target == null) SessionPrefs.runPicturePosition(context, RomPrefs.defaultPicturePosition(shapeOf, RomPrefs.dsPair(context, shapeOf)))
        else RomPrefs.get(context, RomPrefs.PICTURE, target).orEmpty()
    }
    val options = if (target == null) labels else {
        val parent = remember(saved, chain) { RomPrefs.picturePosition(context, chain.drop(1), chain) }
        val parentLabel = labels.firstOrNull { it.first == parent }?.second ?: parent
        listOf("" to stringResource(R.string.input_quick_inherit, parentLabel)) + labels
    }
    ChoiceRow(host, "picture-position-${target.orEmpty()}", stringResource(R.string.display_picture_position), null, options, chosen,
        chipModifier = modifier) { value ->
        if (target == null) SessionPrefs.setRunPicturePosition(context, value)
        else RomPrefs.set(context, RomPrefs.PICTURE, target, value.ifEmpty { null })
        saved++
    }
}

@Composable
private fun RomScreenArrangeRow(chain: List<String>, onSaved: () -> Unit) {
    val key = chain.first()
    val context = LocalContext.current
    var arranging by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val start = remember(revision, chain) { chain.firstNotNullOfOrNull { ScreenRects.parse(RomPrefs.get(context, Setting.N3DS_SCREENS, it)) } }
    val inUse = start != null && RomPrefs.resolve(context, Setting.N3DS_LAYOUT, chain) == ScreenRects.LAYOUT
    ActionRow(stringResource(R.string.rom_screen_arrange), stringResource(if (inUse) R.string.rom_screen_arrange_in_use else R.string.rom_screen_arrange_hint),
        stringResource(R.string.rom_screen_arrange_button), onClick = { arranging = true }, modifier = Modifier.testTag("rom-arrange-$key"))
    if (arranging) {
        val buttons by produceState<Result<SavedInputLayout?>?>(null, chain) {
            value = withContext(Dispatchers.IO) { runCatching { InputLibraries.read(context).let { it.activeLayout(false, InputRole.PRIMARY, it.governing(chain)) } } }
        }
        val (w, h) = remember { InputLibraries.primaryDisplay(context).second.let { max(it.widthPixels, it.heightPixels) to minOf(it.widthPixels, it.heightPixels) } }
        val loaded = buttons
        if (loaded != null) ScreenArrangeDialog(start ?: ScreenRects.default(w, h), loaded.getOrNull(), onDismiss = { arranging = false }) { rects ->
            RomPrefs.set(context, Setting.N3DS_SCREENS, key, rects.format())
            RomPrefs.set(context, Setting.N3DS_LAYOUT, key, ScreenRects.LAYOUT)
            arranging = false
            revision++
            onSaved()
        }
    }
}

// Opening and closing an editor each read and write the controls library. One thread keeps them off the main one and in
// the order they were asked for, so a close never lands after the next open.
private val scopeEdits = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "scope-edit").apply { isDaemon = true } }
private val scopeEditDispatcher = scopeEdits.asCoroutineDispatcher()

private class ScopeEdit(val scope: String, val target: InputEditorTarget, val adopted: InputLibrary?)

// The per-game editor copies a part from what the game's own entry uses, so a scope still inheriting from its system is given that first.
private fun openScopeEdit(context: Context, chain: List<String>, role: InputRole): Result<ScopeEdit?> = runCatching {
    val scope = chain.first()
    val key = inputScopeKey(scope)
    val (library, adopted) = adoptForEdit(context, chain)
    try {
        val part = library.activePart(false, role, key)
        val name = inputScopeName(scope)
        val edit = ScopeEdit(scope, InputEditorTarget(role, library.activeId(false, key), part.bindings, part.layout, name,
            GameInputEdit(false, key, name, role), wasInherited = library.games[key]?.parts?.containsKey(role) != true), adopted)
        ScopeEditJournal.opened(context, scope, role, edit.target.wasInherited, adopted)
        if (role == InputRole.PHYSICAL || library.layouts.firstOrNull { it.id == part.layout }?.editable == true) edit else null.also { edit.close(context) }
    } catch (e: Exception) {
        if (adopted != null) runCatching { closeScopeEdit(context, scope, role, false, adopted) }
        throw e
    }
}

private fun ScopeEdit.close(context: Context) {
    runCatching { closeScopeEdit(context, scope, target.role, target.wasInherited, adopted) }
    ScopeEditJournal.closed(context, scope, target.role)
}

private fun ScopeEdit.closeLater(context: Context) = scopeEdits.execute { close(context) }

@Composable
internal fun RomEditorRow(chain: List<String>, role: InputRole) {
    val key = chain.firstOrNull() ?: return
    val context = LocalContext.current.applicationContext
    var editing by remember { mutableStateOf<ScopeEdit?>(null) }
    var opening by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val buttons = role == InputRole.PRIMARY
    val title = if (buttons) R.string.rom_buttons_title else R.string.rom_mapping_title
    ActionRow(stringResource(title), stringResource(if (buttons) R.string.rom_buttons_hint else R.string.rom_mapping_hint), stringResource(R.string.ctrl_edit), onClick = {
        if (!opening && editing == null) {
            opening = true
            scope.launch {
                var opened: ScopeEdit? = null
                var shown = false
                try {
                    val result = withContext(scopeEditDispatcher + NonCancellable) { openScopeEdit(context, chain, role).onSuccess { opened = it } }
                    opening = false
                    result.onSuccess { edit -> if (edit == null) problem = context.getString(R.string.rom_buttons_none) else { editing = edit; shown = true } }
                        .onFailure { problem = it.inputFailure(context) }
                } finally {
                    if (!shown) opened?.closeLater(context)
                }
            }
        }
    }, modifier = Modifier.testTag((if (buttons) "rom-buttons-" else "rom-mapping-") + key))
    editing?.let { edit -> SolidSurfaces { InputEditorWindow(edit.target, onDismiss = { editing = null; edit.closeLater(context) }, onChanged = {}) } }
    // A page left while its editor is open takes the editor away without a dismissal.
    val open = androidx.compose.runtime.rememberUpdatedState(editing)
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { open.value?.closeLater(context) } }
    problem?.let { message -> RomProblem(title, message) { problem = null } }
}

@Composable
private fun RomProblem(title: Int, message: String, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(title)) }, text = { Text(message) },
        confirmButton = { PadTextButton(onClick = onDismiss) { Text(stringResource(R.string.common_ok)) } })
}


private fun settingLabel(setting: Setting): Int = when (setting) {
    Setting.PS1_PAD -> R.string.rom_controls_ps1_pad
    Setting.ANALOG_DPAD -> R.string.rom_controls_analog_dpad
    Setting.DS_LAYOUT, Setting.N3DS_LAYOUT -> R.string.rom_screen_layout
    Setting.DS_SIZING -> R.string.rom_screen_sizing
    Setting.DS_SWAP, Setting.N3DS_SWAP -> R.string.rom_screen_swap
    Setting.PS1_ASPECT -> R.string.rom_screen_aspect
    Setting.RA_INTEGER -> R.string.rom_screen_integer
    Setting.N3DS_SCREENS -> R.string.rom_screen_arrange
    Setting.RESOLUTION -> R.string.rom_screen_resolution
    Setting.SHOW_FPS -> R.string.rom_screen_show_fps
    Setting.WIDESCREEN -> R.string.rom_screen_widescreen
    Setting.CONSOLE_MODE -> R.string.rom_controls_console_mode
}

@Composable
private fun valueText(setting: Setting, value: String): String =
    if (setting == Setting.RESOLUTION) stringResource(R.string.rom_screen_times, value.toInt()) else stringResource(valueLabel(setting, value))

private fun valueLabel(setting: Setting, value: String): Int = when (setting) {
    Setting.PS1_PAD -> if (value == "DigitalController") R.string.rom_controls_ps1_digital else R.string.rom_controls_ps1_analog
    Setting.ANALOG_DPAD -> when (value) {
        "1" -> R.string.rom_controls_dpad_left
        "2" -> R.string.rom_controls_dpad_right
        else -> R.string.rom_controls_dpad_off
    }
    Setting.DS_LAYOUT -> when (value) {
        "1" -> R.string.rom_screen_stacked
        "2" -> R.string.rom_screen_side_by_side
        "3" -> R.string.rom_screen_hybrid
        else -> R.string.rom_screen_natural
    }
    Setting.DS_SIZING -> when (value) {
        "1" -> R.string.rom_screen_big_top
        "2" -> R.string.rom_screen_big_bottom
        "4" -> R.string.rom_screen_top_only
        "5" -> R.string.rom_screen_bottom_only
        else -> R.string.rom_screen_even
    }
    Setting.N3DS_LAYOUT -> when (value) {
        "1" -> R.string.rom_screen_single
        "2" -> R.string.rom_screen_large
        "3" -> R.string.rom_screen_side_by_side
        "5" -> R.string.rom_screen_hybrid
        ScreenRects.LAYOUT -> R.string.rom_screen_custom
        else -> R.string.rom_screen_stacked
    }
    Setting.PS1_ASPECT -> when (value) {
        "16:9" -> R.string.rom_screen_wide
        "widescreen" -> R.string.rom_screen_wide_hack
        else -> R.string.rom_screen_four_three
    }
    Setting.N3DS_SCREENS -> R.string.rom_screen_custom
    Setting.DS_SWAP, Setting.N3DS_SWAP, Setting.RA_INTEGER, Setting.SHOW_FPS, Setting.WIDESCREEN ->
        if (value == "true") R.string.rom_screen_on else R.string.rom_screen_off
    Setting.CONSOLE_MODE -> if (value == "handheld") R.string.rom_controls_handheld else R.string.rom_controls_docked
    Setting.RESOLUTION -> R.string.rom_screen_resolution
}

@Composable
private fun ScreenArrangeDialog(initial: ScreenRects, buttons: SavedInputLayout?, onDismiss: () -> Unit, onSave: (ScreenRects) -> Unit) =
    SolidSurfaces { ScreenArrangeWindow(initial, buttons, onDismiss, onSave) }

@Composable
private fun ScreenArrangeWindow(initial: ScreenRects, buttons: SavedInputLayout?, onDismiss: () -> Unit, onSave: (ScreenRects) -> Unit) {
    val p = LocalPalette.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().systemBarsPadding().padding(10.dp), contentAlignment = Alignment.Center) {
            Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(20.dp), color = p.background, contentColor = p.onBackground,
                border = BorderStroke(1.dp, p.line2)) {
                ScreenArrangeContent(initial, buttons, onDismiss, onSave)
            }
        }
    }
}

@Composable
private fun ScreenArrangeContent(initial: ScreenRects, buttons: SavedInputLayout?, onDismiss: () -> Unit, onSave: (ScreenRects) -> Unit) {
    val p = LocalPalette.current
    var rects by remember { mutableStateOf(initial) }
    var picked by remember { mutableStateOf(Screen.BOTTOM) }
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.rom_screen_arrange_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = p.onBackground)
        Text(stringResource(R.string.rom_screen_arrange_help) + if (buttons != null) " " + stringResource(R.string.rom_screen_arrange_buttons) else "",
            fontSize = 12.sp, color = p.onSurfaceVariant)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val ratio = rects.width / rects.height.toFloat()
            val wide = maxWidth / maxHeight > ratio
            Box(Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = wide)
                .clip(RoundedCornerShape(6.dp)).background(Color.Black)
                .border(if (focused) 2.dp else 1.dp, if (focused) p.signal else p.line2, RoundedCornerShape(6.dp))
                .testTag("screen-arrange-canvas")) {
                ScreenArrangeCanvas(rects, picked, buttons, ratio, onFocus = { focused = it }, onPick = { picked = it }) { rects = it }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            for (screen in Screen.entries) {
                val label = stringResource(if (screen == Screen.TOP) R.string.rom_screen_top else R.string.rom_screen_bottom)
                SecondaryButton((if (picked == screen) "● " else "") + label, compact = true, modifier = Modifier.testTag("screen-pick-${screen.name.lowercase()}")) { picked = screen }
            }
            SecondaryButton(stringResource(R.string.rom_screen_smaller), compact = true) { rects = rects.scaled(picked, .9f) }
            SecondaryButton(stringResource(R.string.rom_screen_bigger), compact = true) { rects = rects.scaled(picked, 1.1f) }
            Text(stringResource(R.string.rom_screen_start_from), fontSize = 12.sp, color = p.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            for ((preset, label) in listOf(ScreenRects.Preset.SIDE_BY_SIDE to R.string.rom_screen_side_by_side,
                ScreenRects.Preset.STACKED to R.string.rom_screen_stacked, ScreenRects.Preset.LARGE_TOP to R.string.rom_screen_large)) {
                SecondaryButton(stringResource(label), compact = true, modifier = Modifier.testTag("screen-preset-${preset.name.lowercase()}")) {
                    rects = ScreenRects.preset(rects.width, rects.height, preset)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            PadTextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
            PrimaryButton(stringResource(R.string.rom_screen_arrange_save), main = true, modifier = Modifier.testTag("screen-arrange-save")) { onSave(rects) }
        }
    }
}

@Composable
private fun ScreenArrangeCanvas(rects: ScreenRects, picked: Screen, buttons: SavedInputLayout?, ratio: Float,
    onFocus: (Boolean) -> Unit, onPick: (Screen) -> Unit, onChange: (ScreenRects) -> Unit) {
    val density = LocalDensity.current
    val signal = LocalPalette.current.signal
    var size by remember { mutableStateOf(IntSize.Zero) }
    val current by rememberUpdatedState(rects)
    val currentPick by rememberUpdatedState(picked)
    val handle = with(density) { 28.dp.toPx() }
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }
        .onFocusChanged { onFocus(it.isFocused) }
        .onPreviewKeyEvent { event ->
            val key = event.nativeKeyEvent
            if (key.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
            val step = max(4, current.width / 100)
            val box = current.box(currentPick)
            when (key.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { onChange(current.moved(currentPick, -step, 0)); box.x > 0 }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { onChange(current.moved(currentPick, step, 0)); box.x + box.w < current.width }
                KeyEvent.KEYCODE_DPAD_UP -> { onChange(current.moved(currentPick, 0, -step)); box.y > 0 }
                KeyEvent.KEYCODE_DPAD_DOWN -> { onChange(current.moved(currentPick, 0, step)); box.y + box.h < current.height }
                KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_MINUS -> { onChange(current.scaled(currentPick, .95f)); true }
                KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_PLUS, KeyEvent.KEYCODE_EQUALS -> { onChange(current.scaled(currentPick, 1.05f)); true }
                KeyEvent.KEYCODE_BUTTON_Y -> { onPick(if (currentPick == Screen.TOP) Screen.BOTTOM else Screen.TOP); true }
                else -> false
            }
        }
        .focusable()
        .pointerInput(Unit) {
            detectTapGestures { at -> hit(current, currentPick, at, size, 0f)?.let { onPick(it.first) } }
        }
        .pointerInput(Unit) {
            var start = current
            var mode: Pair<Screen, Boolean>? = null
            var moved = Offset.Zero
            detectDragGestures(
                onDragStart = { at ->
                    start = current
                    moved = Offset.Zero
                    mode = hit(current, currentPick, at, size, handle)?.also { onPick(it.first) }
                },
                onDragEnd = { mode = null },
                onDragCancel = { mode = null },
            ) { change, amount ->
                val (screen, resize) = mode ?: return@detectDragGestures
                change.consume()
                moved += amount
                val scale = size.width / start.width.toFloat()
                val dx = (moved.x / scale).roundToInt()
                val dy = (moved.y / scale).roundToInt()
                onChange(if (resize) {
                    val across = (dy * screen.aspect).roundToInt()
                    start.resized(screen, start.box(screen).w + if (abs(dx) >= abs(across)) dx else across)
                } else start.moved(screen, dx, dy))
            }
        }) {
        if (buttons != null) AndroidView(factory = { InputLayoutPreviewView(it) }, modifier = Modifier.matchParentSize().alpha(.5f),
            update = { it.update(buttons, InputRole.PRIMARY, ratio) })
        if (size.width > 0) {
            val scale = size.width / rects.width.toFloat()
            for (screen in listOf(Screen.TOP, Screen.BOTTOM).sortedBy { it == picked }) {
                val box = rects.box(screen)
                val chosen = screen == picked
                val shape = RoundedCornerShape(3.dp)
                Box(Modifier.offset { IntOffset((box.x * scale).roundToInt(), (box.y * scale).roundToInt()) }
                    .size(with(density) { (box.w * scale).toDp() }, with(density) { (box.h * scale).toDp() })
                    .background((if (screen == Screen.TOP) Color(0xFF3B6EA8) else Color(0xFF5A8F5A)).copy(alpha = if (chosen) .8f else .55f), shape)
                    .border(if (chosen) 2.dp else 1.dp, if (chosen) signal else Color.White.copy(alpha = .5f), shape)
                    .testTag("screen-box-${screen.name.lowercase()}"),
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(if (screen == Screen.TOP) R.string.rom_screen_top else R.string.rom_screen_bottom),
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    if (chosen) Box(Modifier.align(Alignment.BottomEnd).padding(3.dp).size(14.dp).background(signal, CircleShape))
                }
            }
        }
    }
}

private fun hit(rects: ScreenRects, picked: Screen, at: Offset, size: IntSize, corner: Float): Pair<Screen, Boolean>? {
    if (size.width <= 0) return null
    val scale = size.width / rects.width.toFloat()
    val order = listOf(picked, if (picked == Screen.TOP) Screen.BOTTOM else Screen.TOP)
    for (screen in order) {
        val b = rects.box(screen)
        val right = (b.x + b.w) * scale
        val bottom = (b.y + b.h) * scale
        if (corner > 0f && abs(at.x - right) <= corner && abs(at.y - bottom) <= corner) return screen to true
    }
    for (screen in order) {
        val b = rects.box(screen)
        if (at.x >= b.x * scale && at.x <= (b.x + b.w) * scale && at.y >= b.y * scale && at.y <= (b.y + b.h) * scale) return screen to false
    }
    return null
}
