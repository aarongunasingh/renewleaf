package io.github.aarongunasingh.renewleaf.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** The pale raised surface used by round buttons, chips and the tab bar. */
/** iOS corners: curvature eases in instead of jumping, so the bend starts about 1.5 radii from the corner. */
class ContinuousShape(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = minOf(with(density) { radius.toPx() }, minOf(size.width, size.height) / 2 / 1.5287f)
        val w = size.width; val h = size.height
        return Outline.Generic(Path().apply {
            // One corner in its own axes, mirrored into all four: (x, y) are distances from the corner.
            fun corner(sx: Float, sy: Float, ox: Float, oy: Float, swap: Boolean) {
                fun x(a: Float, b: Float) = ox + sx * r * if (swap) b else a
                fun y(a: Float, b: Float) = oy + sy * r * if (swap) a else b
                val line = 1.5287f; val c1 = 1.0885f; val c2 = .8684f; val m = .6315f; val n = .0749f; val i = .3728f; val j = .1691f
                if (isEmpty) moveTo(x(line, 0f), y(line, 0f)) else lineTo(x(line, 0f), y(line, 0f))
                cubicTo(x(c1, 0f), y(c1, 0f), x(c2, 0f), y(c2, 0f), x(m, n), y(m, n))
                cubicTo(x(i, j), y(i, j), x(j, i), y(j, i), x(n, m), y(n, m))
                cubicTo(x(0f, c2), y(0f, c2), x(0f, c1), y(0f, c1), x(0f, line), y(0f, line))
            }
            corner(-1f, 1f, w, 0f, false); corner(-1f, -1f, w, h, true); corner(1f, -1f, 0f, h, false); corner(1f, 1f, 0f, 0f, true)
            close()
        })
    }
}

@Composable
fun Modifier.glass(shape: Shape, fill: Color = LocalPalette.current.glass, elevated: Boolean = true): Modifier {
    val p = LocalPalette.current
    return this
        .then(if (elevated) Modifier.dropShadow(shape, Shadow(radius = 14.dp, color = p.shadow, offset = DpOffset(0.dp, 4.dp), alpha = .07f)) else Modifier)
        .background(fill, shape)
        .innerShadow(shape, Shadow(radius = 5.dp, color = p.glassRim, alpha = .9f))
        .border(0.6.dp, p.glassEdge, shape)
}

/** Shrinks slightly while held, with a soft spring back. */
@Composable
fun Modifier.pressable(label: String?, role: Role = Role.Button, enabled: Boolean = true, scale: Float = .94f, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) scale else 1f, spring(dampingRatio = .6f, stiffness = 600f), label = "press")
    return this
        .graphicsLayer { scaleX = s; scaleY = s; alpha = if (enabled) 1f else .4f }
        .clickable(source, indication = null, enabled = enabled, onClickLabel = null, role = role, onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
}

@Composable
fun RoundButton(glyph: Glyph, label: String, modifier: Modifier = Modifier, size: Dp = 44.dp, glyphSize: Dp = 21.dp, color: Color = LocalPalette.current.ink, onClick: () -> Unit) {
    Box(modifier.size(size).pressable(label, onClick = onClick).glass(CircleShape), contentAlignment = Alignment.Center) {
        GlyphIcon(glyph, color, glyphSize)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier.fillMaxWidth().heightIn(min = 50.dp).pressable(null, enabled = enabled, scale = .98f, onClick = onClick)
            .background(if (danger) p.danger else p.ink, RoundedCornerShape(25.dp)).padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.button, color = p.card) }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, color: Color = LocalPalette.current.ink, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().heightIn(min = 50.dp).pressable(null, scale = .98f, onClick = onClick)
            .glass(RoundedCornerShape(25.dp), elevated = false).padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.button, color = color) }
}

/** Bottom sheet with the reference's grab handle, centred title and round close button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, onDismiss: () -> Unit, full: Boolean = false, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val p = LocalPalette.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 8.dp
    // A sheet is a window of its own, closed before the screen under it. This keeps a half-filled form with the screen, through the app lock and restarts.
    val kept = rememberSaveableStateHolder()
    ModalBottomSheet(
        onDismissRequest = onDismiss, modifier = Modifier.padding(top = top).windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)), sheetState = state, containerColor = p.background, contentColor = p.ink,
        shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp), scrimColor = Color.Black.copy(alpha = if (p.isDark) .5f else .2f),
        dragHandle = { Box(Modifier.semantics { contentDescription = "Drag handle" }.padding(top = 6.dp).size(58.dp, 4.dp).background(p.chevron.copy(alpha = .5f), CircleShape)) },
        contentWindowInsets = { WindowInsets(0) },
        // Follows the app's own theme, which can differ from the phone's.
        properties = ModalBottomSheetProperties(isAppearanceLightStatusBars = !p.isDark, isAppearanceLightNavigationBars = !p.isDark, securePolicy = if (LocalSecure.current) SecureFlagPolicy.SecureOn else SecureFlagPolicy.SecureOff),
    ) {
        kept.SaveableStateProvider("sheet") { Column(if (full) Modifier.fillMaxHeight() else Modifier) {
            Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 19.dp), contentAlignment = Alignment.Center) {
                Text(title, style = Type.sheetTitle, color = p.ink, modifier = Modifier.padding(horizontal = 52.dp).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                RoundButton(Glyphs.Close, "Close", Modifier.align(Alignment.CenterEnd), glyphSize = 19.dp, color = p.chevron, onClick = close)
            }
            content(close)
        } }
    }
}

@Composable
fun SheetBody(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.imePadding().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)).padding(horizontal = 19.dp).padding(top = 8.dp, bottom = 24.dp),
    content = content,
)

@Composable
fun GroupLabel(text: String, trailing: String? = null, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 22.dp, bottom = 10.dp), Arrangement.SpaceBetween) {
        Text(text.uppercase(), style = Type.label, color = p.muted, modifier = Modifier.semantics { heading() })
        if (trailing != null) Text(trailing, style = Type.label, color = p.muted)
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp), elevated = false).clip(RoundedCornerShape(20.dp)), content = content)

@Composable
fun Hairline(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().padding(horizontal = 18.dp).height(0.7.dp).background(LocalPalette.current.hairline))

/** A settings-style line: icon, title, optional detail and whatever sits at the end. */
@Composable
fun PanelRow(title: String, glyph: Glyph? = null, detail: String? = null, color: Color = LocalPalette.current.ink, onClick: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (glyph != null) GlyphIcon(glyph, if (color == p.ink) p.chevron else color, 19.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.rowTitle, color = color)
            if (detail != null) Text(detail, style = Type.note, color = p.muted)
        }
        trailing()
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, glyph: Glyph? = null, detail: String? = null, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    // The whole row is the switch, so it is one large target and one TalkBack stop.
    Box(Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange)) {
        PanelRow(title, glyph, detail) {
            Switch(
                checked, null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = p.check, checkedThumbColor = Color.White, uncheckedTrackColor = p.selected,
                    uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
                ),
            )
        }
    }
}

/** Scales a line down when a narrow phone or large text leaves too little room, so it is never cut short. */
fun Modifier.shrinkToFit(align: Alignment.Horizontal = Alignment.Start) = layout { line, limits ->
    val placed = line.measure(Constraints(maxHeight = limits.maxHeight))
    val fit = (limits.maxWidth / placed.width.toFloat()).coerceAtMost(1f)
    layout(limits.maxWidth, placed.height) {
        placed.placeWithLayer(align.align((placed.width * fit).roundToInt(), limits.maxWidth, layoutDirection), 0) { scaleX = fit; scaleY = fit; transformOrigin = TransformOrigin(0f, .5f) }
    }
}

/** Two or more equal choices with a sliding white thumb. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = 34.dp).background(p.selected.copy(alpha = .7f), CircleShape).padding(2.dp)) {
        val each = maxWidth / options.size
        val x by animateDpAsState(each * options.indexOf(selected).coerceAtLeast(0), spring(dampingRatio = .82f, stiffness = 500f), label = "segment")
        Box(Modifier.matchParentSize()) { Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(each).fillMaxHeight().background(if (p.isDark) p.chevron.copy(alpha = .45f) else Color.White, CircleShape)) }
        Row(Modifier.selectableGroup()) {
            options.forEach { o ->
                Box(
                    Modifier.weight(1f).heightIn(min = 30.dp).clip(CircleShape)
                        .selectable(o == selected, role = Role.RadioButton, interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(o) },
                    contentAlignment = Alignment.Center,
                ) { Text(label(o), Modifier.shrinkToFit(Alignment.CenterHorizontally).padding(horizontal = 4.dp), style = Type.chip, color = p.title, maxLines = 1) }
            }
        }
    }
}

@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "", problem: String? = null,
    prefix: String? = null, keyboard: KeyboardOptions = KeyboardOptions.Default,
) {
    val p = LocalPalette.current
    // The label sits inside the field, so TalkBack reads it along with what has been typed.
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().padding(top = 14.dp).semantics { if (problem != null) error(problem) },
        textStyle = Type.body.copy(color = p.ink), singleLine = true, cursorBrush = SolidColor(p.ink), keyboardOptions = keyboard,
        decorationBox = { inner ->
            Column {
                Text(label, style = Type.label, color = p.muted, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 50.dp).glass(RoundedCornerShape(16.dp), elevated = false)
                        .then(if (problem != null) Modifier.border(BorderStroke(1.2.dp, p.danger), RoundedCornerShape(16.dp)) else Modifier)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (prefix != null) Text(prefix, style = Type.body, color = p.muted, modifier = Modifier.padding(end = 4.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { if (value.isEmpty()) Text(placeholder, style = Type.body, color = p.faint); inner() }
                }
                // Spoken as the field's error, so not again as text.
                if (problem != null) Text(problem, style = Type.note, color = p.danger, modifier = Modifier.padding(start = 4.dp, top = 5.dp).clearAndSetSemantics {})
            }
        },
    )
}
