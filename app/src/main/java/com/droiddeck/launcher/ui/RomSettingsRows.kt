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
import com.droiddeck.launcher.input.InputSelection
import com.droiddeck.launcher.input.SavedInputLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private fun emulatorOf(e: Library.Emulator) = e.catalog ?: e.id

@Composable
internal fun EmulatorSettingsGroup(e: Library.Emulator, a: FrontEndActions) {
    val scopes = e.plays.mapNotNull { play -> RomScope.system(play.key)?.let { it to play.name } }
    if (scopes.isEmpty()) return
    val host = rememberMenuHost()
    var scope by remember(e.id, scopes) { mutableStateOf(scopes.first().first) }
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (scopes.size > 1) SettingsGroup(stringResource(R.string.emu_settings_scope)) {
            ChoiceRow(host, "emu-settings-scope-${e.id}", stringResource(R.string.emu_settings_scope_rows), null, scopes, scope) { scope = it }
        }
        RomSettingsRows(host, emulatorOf(e), listOf(scope), a)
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
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!com.droiddeck.launcher.frontend.ConsolePresets.ready) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.droiddeck.launcher.frontend.ConsolePresets.ensure(context) }
            presets++
        }
    }
    var saved by remember { mutableIntStateOf(0) }
    val key = chain.first()
    androidx.compose.runtime.key(chain, presets) {
        SettingsGroup(stringResource(R.string.drawer_page_controller)) {
            InputQuickSettings(host, desktop = false, onEdit = null, scope = chain, fixedScope = true)
            RomMappingRow(chain, a.controller?.onMappingFor)
            RomButtonsRow(chain)
        }
    }
    val inherited = chain.drop(1)
    for (screen in listOf(false, true)) {
        val settings = RomPrefs.settings(emulator).filter { it.screen == screen }
        if (settings.isEmpty() && !screen) continue
        SettingsGroup(stringResource(if (screen) R.string.rom_controls_screen else R.string.rom_controls_emulator)) {
            if (screen) RomPicturePositionRow(host, chain, chain.first(), chain) {}
            for (setting in settings.filter { it.hasChooser }) {
                val chosen = remember(saved, key, setting) { RomPrefs.get(context, setting, key).orEmpty() }
                val parent = remember(saved, inherited, setting, LocalConfiguration.current.smallestScreenWidthDp) {
                    RomPrefs.resolve(context, setting, inherited) ?: RomPrefs.unchosen(context, setting, chain)
                }
                val arranged = remember(saved, chain) { chain.any { ScreenRects.parse(RomPrefs.get(context, Setting.N3DS_SCREENS, it)) != null } }
                val labels = setting.values.associateWith { stringResource(valueLabel(setting, it)) }
                val unset = "" to (parent?.let { stringResource(R.string.input_quick_inherit, labels[it] ?: it) } ?: stringResource(R.string.rom_controls_unset))
                val options = listOf(unset) + setting.values.filter { it != ScreenRects.LAYOUT || setting != Setting.N3DS_LAYOUT || arranged }
                    .map { it to labels.getValue(it) }
                ChoiceRow(host, "rom-${setting.key}-$key", stringResource(settingLabel(setting)), null, options, chosen) { value ->
                    RomPrefs.set(context, setting, key, value.ifEmpty { null })
                    saved++
                }
            }
            if (Setting.N3DS_SCREENS in settings) RomScreenArrangeRow(chain) { saved++ }
            if (settings.isNotEmpty()) Text(stringResource(R.string.rom_controls_hint), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

@Composable
internal fun RunPicturePositionRows(host: MenuHost, scopes: List<String>, track: (String) -> Modifier, onChanged: () -> Unit) {
    val context = LocalContext.current
    var target by remember(scopes) { mutableStateOf(scopes.firstOrNull { RomPrefs.get(context, RomPrefs.PICTURE, it) != null }) }
    if (scopes.isNotEmpty()) ScopeRow(host, "picture-scope", scopes, target, track("picture-scope")) { target = it }
    RomPicturePositionRow(host, target?.let { scopes.drop(scopes.indexOf(it)) }.orEmpty(), target, scopes, track("picture-position"), onChanged)
}

@Composable
private fun RomPicturePositionRow(host: MenuHost, chain: List<String>, target: String?, shapeOf: List<String>, modifier: Modifier = Modifier,
    onChanged: () -> Unit) {
    val context = LocalContext.current
    var saved by remember { mutableIntStateOf(0) }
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
        onChanged()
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
        val buttons = remember(chain) { runCatching { InputLibraries.read(context).forScope(chain).activeLayout(false, InputRole.PRIMARY) }.getOrNull() }
        val (w, h) = remember { InputLibraries.primaryDisplay(context).second.let { max(it.widthPixels, it.heightPixels) to minOf(it.widthPixels, it.heightPixels) } }
        ScreenArrangeDialog(start ?: ScreenRects.default(w, h), buttons, onDismiss = { arranging = false }) { rects ->
            RomPrefs.set(context, Setting.N3DS_SCREENS, key, rects.format())
            RomPrefs.set(context, Setting.N3DS_LAYOUT, key, ScreenRects.LAYOUT)
            arranging = false
            revision++
            onSaved()
        }
    }
}

private class ScopedCopy(val key: String, val id: String, val previous: InputSelection?) {
    val made get() = previous?.profile != id

    fun discard(context: Context) {
        if (made) runCatching { InputLibraries.update(context) { it.discardScopedProfile(key, id, previous) } }
    }
}

private fun ownProfile(context: Context, chain: List<String>, name: String): Result<ScopedCopy> = runCatching {
    val key = chain.first()
    val previous = InputLibraries.read(context).scoped[key]
    var id = ""
    InputLibraries.update(context) { latest -> latest.ownScopedProfile(key, chain.drop(1), name).also { id = it.second }.first }
    ScopedCopy(key, id, previous)
}

@Composable
private fun scopedProfileName(key: String) = stringResource(R.string.rom_buttons_profile, scopeName(key))

@Composable
private fun RomButtonsRow(chain: List<String>) {
    val key = chain.firstOrNull() ?: return
    val context = LocalContext.current
    var editing by remember { mutableStateOf<ScopedCopy?>(null) }
    var changed by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val name = scopedProfileName(key)
    ActionRow(stringResource(R.string.rom_buttons_title), stringResource(R.string.rom_buttons_hint), stringResource(R.string.ctrl_edit), onClick = {
        ownProfile(context, chain, name).onSuccess { copy ->
            if (InputLibraries.read(context).layout(copy.id, InputRole.PRIMARY)?.editable == true) {
                changed = false
                editing = copy
            } else {
                copy.discard(context)
                problem = context.getString(R.string.rom_buttons_none)
            }
        }.onFailure { problem = it.inputFailure(context) }
    }, modifier = Modifier.testTag("rom-buttons-$key"))
    editing?.let { copy ->
        InputSurfaceDialog(copy.id, role = InputRole.PRIMARY, onChanged = { changed = true }, onDismiss = {
            if (!changed) copy.discard(context)
            editing = null
        })
    }
    problem?.let { message -> RomProblem(R.string.rom_buttons_title, message) { problem = null } }
}

@Composable
private fun RomMappingRow(chain: List<String>, open: ((String, (Boolean) -> Unit) -> Unit)?) {
    val key = chain.firstOrNull() ?: return
    if (open == null) return
    val context = LocalContext.current
    var problem by remember { mutableStateOf<String?>(null) }
    val name = scopedProfileName(key)
    ActionRow(stringResource(R.string.rom_mapping_title), stringResource(R.string.rom_mapping_hint), stringResource(R.string.ctrl_edit), onClick = {
        ownProfile(context, chain, name).onSuccess { copy -> open(copy.id) { changed -> if (!changed) copy.discard(context) } }
            .onFailure { problem = it.inputFailure(context) }
    }, modifier = Modifier.testTag("rom-mapping-$key"))
    problem?.let { message -> RomProblem(R.string.rom_mapping_title, message) { problem = null } }
}

@Composable
private fun RomProblem(title: Int, message: String, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(title)) }, text = { Text(message) },
        confirmButton = { PadTextButton(onClick = onDismiss) { Text(stringResource(R.string.common_ok)) } })
}

private fun scopeName(key: String) = if (key.startsWith("system:")) key.removePrefix("system:").let { Library.systemName(it) ?: it.uppercase() }
    else key.substringAfterLast('/').substringBeforeLast('.').take(60)

private fun settingLabel(setting: Setting): Int = when (setting) {
    Setting.PS1_PAD -> R.string.rom_controls_ps1_pad
    Setting.ANALOG_DPAD -> R.string.rom_controls_analog_dpad
    Setting.DS_LAYOUT, Setting.N3DS_LAYOUT -> R.string.rom_screen_layout
    Setting.DS_SIZING -> R.string.rom_screen_sizing
    Setting.DS_SWAP, Setting.N3DS_SWAP -> R.string.rom_screen_swap
    Setting.PS1_ASPECT -> R.string.rom_screen_aspect
    Setting.RA_INTEGER -> R.string.rom_screen_integer
    Setting.N3DS_SCREENS -> R.string.rom_screen_arrange
}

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
    Setting.PS1_ASPECT -> if (value == "16:9") R.string.rom_screen_wide else R.string.rom_screen_four_three
    Setting.N3DS_SCREENS -> R.string.rom_screen_custom
    Setting.DS_SWAP, Setting.N3DS_SWAP, Setting.RA_INTEGER -> if (value == "true") R.string.rom_screen_on else R.string.rom_screen_off
}

@Composable
private fun ScreenArrangeDialog(initial: ScreenRects, buttons: SavedInputLayout?, onDismiss: () -> Unit, onSave: (ScreenRects) -> Unit) {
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
