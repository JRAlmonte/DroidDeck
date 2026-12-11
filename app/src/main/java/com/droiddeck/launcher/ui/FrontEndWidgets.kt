package com.droiddeck.launcher.ui

import com.droiddeck.launcher.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale


internal val Shape14 = RoundedCornerShape(14.dp)

@Composable
internal fun headingUppercase(text: String): String =
    text.uppercase(LocalConfiguration.current.locales[0] ?: Locale.ROOT)

@Composable
internal fun Eyebrow(t: String) {
    val pal = LocalPalette.current
    val rule = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rule.animateTo(1f, Motion.tw(600, 120)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.width(18.dp).height(1.5.dp).graphicsLayer { scaleX = rule.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }.background(pal.signal))
        Text(headingUppercase(t), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = pal.signal)
    }
}

@Composable internal fun Title(t: String) = Text(t, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))

@Composable internal fun Lede(t: String) = Text(t, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))

@Composable
internal fun SectionTitle(t: String, detail: String?) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp)) {
        Text(headingUppercase(t), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = colors.onSurfaceVariant)
        if (detail != null) Text(detail, fontSize = 12.sp, color = colors.onBackground)
        Box(modifier = Modifier.weight(1f).height(1.dp).background(LocalPalette.current.line))
    }
}

@Composable internal fun Note(t: String) = Text(t, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().clip(Shape12).background(MaterialTheme.colorScheme.surface).border(1.dp, LocalPalette.current.line2, Shape12).padding(12.dp))

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Actions(content: @Composable () -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
) { content() }

@Composable
internal fun ActionChip(t: String, ok: Boolean, fraction: Float? = null, key: Any? = null, minWidth: androidx.compose.ui.unit.Dp = 0.dp) =
    Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = 44.dp)) { Chip(t, ok, fraction, key, minWidth) }

internal val Shape16 = RoundedCornerShape(16.dp)

@Composable
internal fun BackLink(label: String, compact: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pal = LocalPalette.current
    val src = remember { MutableInteractionSource() }
    val hot = rememberHot(src)
    val shape = RoundedCornerShape(22.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.paneItem("back:$label").heightIn(min = if (compact) 44.dp else 48.dp)
            .clip(shape)
            .background(if (hot) pal.signal.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
            .glideBorder(hot, shape, pal.signal)
            .hoverable(src).clickable(interactionSource = src, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .controllerConfirm(onClick = onClick)
            .padding(start = 8.dp, end = 16.dp),
    ) {
        Icon(Icons.Filled.ChevronLeft, contentDescription = null, tint = if (hot) pal.signal else colors.onBackground, modifier = Modifier.size(22.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun Chip(t: String, ok: Boolean, fraction: Float? = null, key: Any? = null, minWidth: androidx.compose.ui.unit.Dp = 0.dp) {
    val colors = MaterialTheme.colorScheme
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(99.dp)
    val ink = if (ok) pal.good else colors.onSurfaceVariant
    Box(Modifier.widthIn(min = minWidth).clip(shape).background(colors.surfaceVariant).border(1.dp, if (ok) pal.good.copy(alpha = 0.3f) else pal.line, shape), contentAlignment = Alignment.CenterStart) {
        if (fraction != null) ChipFill(fraction, key, pal.signal.copy(alpha = 0.3f))
        Text(
            t, fontSize = 12.sp, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.ChipFill(fraction: Float, key: Any?, color: Color) {
    androidx.compose.runtime.key(key) {
        val target = fraction.coerceIn(0f, 1f)
        val shown = remember { Animatable(target) }
        LaunchedEffect(target) { shown.animateTo(target, androidx.compose.animation.core.tween(250, easing = androidx.compose.animation.core.LinearEasing)) }
        Box(
            Modifier.matchParentSize().drawBehind {
                drawRect(color, size = androidx.compose.ui.geometry.Size(size.width * shown.value, size.height))
            },
        )
    }
}

@Composable
internal fun rememberHot(src: MutableInteractionSource): Boolean = src.collectIsFocusedAsState().value || src.collectIsHoveredAsState().value

@Composable
internal fun DialogToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val pal = LocalPalette.current
    val src = remember { MutableInteractionSource() }
    val hot = rememberHot(src)
    val flip = { onChange(!checked) }
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().clip(Shape12)
            .background(if (hot) pal.signal.copy(alpha = 0.12f) else Color.Transparent)
            .border(if (hot) 2.dp else 1.dp, if (hot) pal.signal else pal.line, Shape12)
            .hoverable(src)
            .clickable(interactionSource = src, indication = null, role = Role.Switch, onClick = flip)
            .controllerConfirm(onClick = flip)
            .padding(start = 14.dp, end = 4.dp),
    ) {
        Text(label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        ToggleSwitch(checked, label = label, modifier = Modifier.focusProperties { canFocus = false }) { onChange(it) }
    }
}

enum class ButtonLabels(val id: String) {
    WORDS("words"), NARROW("narrow"), ICONS("icons");

    companion object {
        fun of(id: String?): ButtonLabels = entries.firstOrNull { it.id == id } ?: NARROW
    }
}

internal val LocalButtonLabels = androidx.compose.runtime.compositionLocalOf { ButtonLabels.NARROW }

internal val LocalIconLabels = androidx.compose.runtime.compositionLocalOf { false }

/** Lets the buttons in [content] show their icons alone when the setting asks for it, or when [narrow] and it allows it. */
@Composable
internal fun IconLabels(narrow: Boolean, content: @Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(LocalIconLabels provides iconLabels(narrow), content = content)

@Composable
internal fun iconLabels(narrow: Boolean): Boolean = when (LocalButtonLabels.current) {
    ButtonLabels.WORDS -> false
    ButtonLabels.NARROW -> narrow
    ButtonLabels.ICONS -> true
}

@Composable
private fun rememberButtonTip(src: MutableInteractionSource, bare: Boolean): MutableState<Boolean> {
    val tip = remember { mutableStateOf(false) }
    val focused by src.collectIsFocusedAsState()
    val modes = LocalInputModeManager.current
    LaunchedEffect(focused, bare) { tip.value = bare && focused && modes.inputMode == InputMode.Keyboard }
    return tip
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ButtonTip(text: String, tip: MutableState<Boolean>) {
    if (!tip.value) return
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1500)
        tip.value = false
    }
    Popup(
        popupPositionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        onDismissRequest = { tip.value = false },
        properties = PopupProperties(focusable = false),
    ) {
        Text(
            text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground, maxLines = 2,
            modifier = Modifier.widthIn(max = 220.dp).clip(RoundedCornerShape(6.dp)).background(colors.surfaceVariant)
                .border(1.dp, LocalPalette.current.line2, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PrimaryButton(
    text: String,
    enabled: Boolean = true,
    main: Boolean = false,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    icon: ImageVector? = null,
    fill: Boolean = false,
    progress: Float? = null,
    iconOnly: Boolean = LocalIconLabels.current,
    short: String? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val pal = LocalPalette.current
    val shownProgress by animateFloatAsState(progress?.coerceIn(0f, 1f) ?: 0f, Motion.tw(300), label = "btnProgress")
    val pillMode = LocalPillButtons.current
    val bare = iconOnly && icon != null
    val btnShape = if (pillMode) CircleShape else Shape12
    val outlined = LocalGradientOutline.current && enabled
    val frontFocus = if (main) LocalFrontFocus.current else null
    if (frontFocus != null) DisposableEffect(Unit) {
        frontFocus.primaryAttached++
        onDispose { frontFocus.primaryAttached-- }
    }
    val track = (if (frontFocus == null) Modifier.paneItem("btn:$text") else Modifier).downToFirstTile()
    val src = remember { MutableInteractionSource() }
    val hot = rememberHot(src) && enabled
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.955f else if (hot) 1.02f else 1f, Motion.sp(0.5f, Spring.StiffnessMedium), label = "btnScale")
    val lift by animateFloatAsState(if (hot) 14f else 6f, Motion.tw(300), label = "btnLift")
    val placed = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val tip = rememberButtonTip(src, bare)
    val haptics = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (fill) Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(8.dp),
        modifier = modifier.then(track)
            .onGloballyPositioned { placed[0] = it }
            .heightIn(min = if (pillMode) 40.dp else if (compact) 44.dp else 48.dp)
            .then(if (frontFocus != null) Modifier.focusRequester(frontFocus.primary).onFocusChanged { if (it.isFocused) frontFocus.last = FrontFocus.PRIMARY } else Modifier)
            .graphicsLayer { alpha = if (LaunchOrigin.flooding === placed) 0f else 1f; scaleX = scale; scaleY = scale; shadowElevation = if (enabled) lift.dp.toPx() else 0f; shape = btnShape; clip = false; ambientShadowColor = pal.signal; spotShadowColor = pal.signal }
            .clip(btnShape)
            .background(if (enabled) Brush.linearGradient(listOf(colors.primary, pal.primary2)) else Brush.linearGradient(listOf(colors.surfaceVariant, colors.surfaceVariant)))
            .then(if (progress != null) Modifier.drawBehind {
                val done = size.width * shownProgress
                if (enabled) drawRect(Color.Black.copy(alpha = 0.32f), topLeft = androidx.compose.ui.geometry.Offset(done, 0f), size = androidx.compose.ui.geometry.Size(size.width - done, size.height))
                else drawRect(pal.signal.copy(alpha = 0.4f), size = androidx.compose.ui.geometry.Size(done, size.height))
            } else Modifier)
            .then(if (enabled) Modifier else Modifier.border(1.dp, pal.line2, btnShape))
            .then(if (outlined) Modifier.border(2.dp, Brush.linearGradient(listOf(pal.primary2, colors.primary)), btnShape) else Modifier)
            .glideBorder(hot, btnShape, pal.signal, hotFillAlpha = 0f)
            .hoverable(src).combinedClickable(
                role = Role.Button, interactionSource = src, indication = null, enabled = enabled,
                onLongClick = if (bare) ({ haptics.performHapticFeedback(HapticFeedbackType.LongPress); tip.value = true }) else null,
            ) {
                placed[0]?.takeIf { it.isAttached }?.let { LaunchOrigin.mark(it.boundsInRoot(), placed) }
                onClick()
            }
            .then(if (bare) Modifier.semantics { contentDescription = text } else Modifier)
            .padding(
                start = if (bare) (if (short != null) 14.dp else 20.dp) else if (fill) 12.dp else if (large) 20.dp else if (pillMode) 18.dp else if (compact) 10.dp else if (icon != null) 14.dp else 18.dp,
                end = if (bare) (if (short != null) 16.dp else 20.dp) else if (fill) 12.dp else if (large) 26.dp else if (pillMode) 20.dp else if (compact) 10.dp else 18.dp,
                top = if (large) 16.dp else if (pillMode) 8.dp else if (compact) 7.dp else 11.dp,
                bottom = if (large) 16.dp else if (pillMode) 8.dp else if (compact) 7.dp else 11.dp,
            ),
    ) {
        val fg = if (enabled) colors.onPrimary else colors.onSurfaceVariant
        if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(if (large || bare) 20.dp else 17.dp))
        val style = LocalTextStyle.current.merge(TextStyle(
            fontSize = if (large) 17.sp else if (compact) 12.sp else 15.sp,
            fontWeight = if (large) FontWeight.Bold else FontWeight.SemiBold, letterSpacing = 0.5.sp, color = fg,
        ))
        if (bare) {
            if (short != null) Text(short, style = style, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
            ButtonTip(text, tip)
        }
        else if (fill) FittedLabel(text, style, Modifier.weight(1f, fill = false))
        else Text(text, style = style, maxLines = 1)
    }
}

@Composable
private fun FittedLabel(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val max = constraints.maxWidth
        val size = remember(text, style, max) {
            var size = style.fontSize
            while (size.value > 10f && measurer.measure(text, style.copy(fontSize = size), maxLines = 1, softWrap = false).size.width > max) size = (size.value - 0.5f).sp
            size
        }
        Text(text, style = style.copy(fontSize = size), maxLines = 1, softWrap = false)
    }
}

@Composable
internal fun ProgressLabel(label: @Composable (Modifier) -> Unit, progress: Float?, fontSize: androidx.compose.ui.unit.TextUnit = 15.sp) {
    val pal = LocalPalette.current
    Box(contentAlignment = Alignment.Center) {
        label(Modifier.alpha(if (progress == null) 1f else 0f))
        if (progress != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (progress > 0f) CircularProgressIndicator(progress = { progress }, strokeWidth = 2.dp, color = pal.signal, trackColor = pal.signal.copy(alpha = 0.22f), modifier = Modifier.size(16.dp))
            else CircularProgressIndicator(strokeWidth = 2.dp, color = pal.signal, modifier = Modifier.size(16.dp))
            Text("${(progress * 100).toInt()}%", fontSize = fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1,
                color = MaterialTheme.colorScheme.onBackground)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SecondaryButton(
    text: String, enabled: Boolean = true, compact: Boolean = false, modifier: Modifier = Modifier, progress: Float? = null,
    fillLevel: Float? = null, icon: ImageVector? = null, short: String? = null, iconOnly: Boolean = LocalIconLabels.current, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // [fillLevel]: the button itself is the progress bar, filled from the left behind its text (0..1), gliding between values.
    val filled by animateFloatAsState((fillLevel ?: 0f).coerceIn(0f, 1f), Motion.tw(400), label = "secFillLevel")
    val pill = LocalPillButtons.current
    val shape = if (pill) CircleShape else Shape12
    val src = remember { MutableInteractionSource() }
    val hot = rememberHot(src) && enabled
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.955f else if (hot) 1.02f else 1f, Motion.sp(0.5f, Spring.StiffnessMedium), label = "secScale")
    val pal = LocalPalette.current
    val fill by animateColorAsState(if (hot) pal.signal.copy(alpha = 0.14f) else Color.White.copy(alpha = if (pill) 0.09f else 0.03f), Motion.tw(250), label = "secFill")
    val bare = iconOnly && icon != null
    val height = if (pill) 40.dp else if (compact) 44.dp else 48.dp
    val fontSize = if (compact || pill) 13.sp else 15.sp
    val tip = rememberButtonTip(src, bare)
    val haptics = LocalHapticFeedback.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.paneItem("btn:$text").downToFirstTile().heightIn(min = height).then(if (bare) Modifier.widthIn(min = height) else Modifier)
            .graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape).background(fill)
            .then(if (fillLevel == null) Modifier else Modifier.drawBehind {
                drawRect(pal.signal.copy(alpha = 0.42f), size = androidx.compose.ui.geometry.Size(size.width * filled, size.height))
            })
            .glideBorder(hot, shape, pal.signal, if (pill) Color.White.copy(alpha = 0.14f) else pal.line2)
            // The label always gets a layer of its own: sharing one with the fill and outline, they did not draw under the agent's latest reply.
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .hoverable(src).combinedClickable(
                role = Role.Button, interactionSource = src, indication = LocalIndication.current, enabled = enabled,
                onLongClick = if (bare) ({ haptics.performHapticFeedback(HapticFeedbackType.LongPress); tip.value = true }) else null,
                onClick = onClick,
            )
            .controllerConfirm(enabled = enabled, onClick = onClick)
            .then(if (bare) Modifier.semantics { contentDescription = text } else Modifier)
            .padding(
                horizontal = if (bare) (if (short != null) 12.dp else 0.dp) else if (pill) 16.dp else if (compact) 10.dp else 16.dp,
                vertical = if (pill) 8.dp else if (compact) 7.dp else 11.dp,
            ),
    ) {
        if (bare) {
            if (progress != null) CircularProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) }, strokeWidth = 2.dp, color = pal.signal, trackColor = pal.signal.copy(alpha = 0.22f), modifier = Modifier.size(18.dp),
            )
            else Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.clearAndSetSemantics {},
            ) {
                icon?.let { Icon(it, contentDescription = null, tint = colors.onBackground, modifier = Modifier.size(18.dp)) }
                if (short != null) Text(short, fontSize = fontSize, fontWeight = FontWeight.SemiBold, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp))
            }
            ButtonTip(text, tip)
        } else ProgressLabel({ m ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = m) {
                if (icon != null) Icon(icon, contentDescription = null, tint = colors.onBackground, modifier = Modifier.size(17.dp))
                Text(text, fontSize = fontSize, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp, color = colors.onBackground, maxLines = 1)
            }
        }, progress, fontSize = fontSize)
    }
}

