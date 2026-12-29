package io.github.aarongunasingh.renewleaf.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.aarongunasingh.renewleaf.domain.centsPart
import io.github.aarongunasingh.renewleaf.domain.money
import io.github.aarongunasingh.renewleaf.domain.wholePart
import kotlin.math.roundToInt

private const val STAGGER_MS = 17
private const val ROLL_MS = 80

/**
 * The oversized total. When [centered], the whole-number digits sit on the centre line and the symbol
 * and cents hang off either side, as in the reference. When the whole or the cents change, all its digits
 * blur-roll from left to right, one frame apart, the unchanged ones too.
 */
@Composable
fun BigAmount(
    cents: Long, modifier: Modifier = Modifier, showCents: Boolean = true, centered: Boolean = true,
    color: Color = LocalPalette.current.ink, centsColor: Color = LocalPalette.current.cents,
) {
    val symbol = LocalCurrency.current
    var last by remember { mutableLongStateOf(cents) }
    var up by remember { mutableStateOf(true) }
    if (cents != last) { up = cents > last; last = cents }
    val shown = if (showCents) cents else (cents + 50) / 100 * 100
    val whole = wholePart(shown)

    Layout(
        content = {
            Text(symbol, style = Type.symbol, color = color, maxLines = 1)
            // Never placed. Rolling digits move their own baseline, so the layout takes it from these instead.
            Text("0", style = Type.digits)
            Text("0", style = Type.cents)
            Rolling(whole, Type.digits, color, up, firstDelay = 0)
            if (showCents) Rolling("." + centsPart(shown), Type.cents, centsColor, up, firstDelay = STAGGER_MS * whole.length)
        },
        modifier = modifier.clearAndSetSemantics { contentDescription = if (showCents) money(shown, symbol) else "$symbol$whole" },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity)
        val parts = measurables.map { it.measure(loose) }
        val (sign, digitsRef, centsRef, digits) = parts
        val change = parts.getOrNull(4)
        val gapSign = (-0.4).dp.roundToPx()
        val gapCents = (-2.1).dp.roundToPx()
        val left = sign.width + gapSign
        val right = change?.let { it.width + gapCents } ?: 0
        // Long totals and large text shrink to fit rather than clip.
        val natural = if (centered) digits.width + 2 * maxOf(left, right) else left + digits.width + right
        val available = if (constraints.hasBoundedWidth) constraints.maxWidth else natural
        val scale = minOf(1f, available / natural.toFloat())
        val width = if (centered && constraints.hasBoundedWidth) constraints.maxWidth else (natural * scale).roundToInt()
        layout(width, (digitsRef.height * scale).roundToInt()) {
            val x0 = if (centered) width / 2f - digits.width * scale / 2f else left * scale
            val base = digitsRef[FirstBaseline]
            fun place(p: androidx.compose.ui.layout.Placeable, x: Float, top: Int) = p.placeWithLayer(
                x.roundToInt(), (top * scale).roundToInt(),
            ) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f); clip = false }
            place(sign, x0 - left * scale, base - 22.3.dp.roundToPx() - sign[FirstBaseline])
            place(digits, x0, 0)
            change?.let { place(it, x0 + (digits.width + gapCents) * scale, base - centsRef[FirstBaseline]) }
        }
    }
}

@Composable
private fun Rolling(text: String, style: TextStyle, color: Color, up: Boolean, firstDelay: Int) {
    val sign = if (up) 1 else -1
    Row {
        text.forEachIndexed { i, char ->
            // Counting from the decimal point keeps units, tens and hundreds in their own slots.
            key(text.length - i) {
                AnimatedContent(
                    char to if (char.isDigit()) text else "", label = "digit",
                    transitionSpec = {
                        val delay = firstDelay + i * STAGGER_MS
                        (fadeIn(tween(ROLL_MS, delay)) + slideInVertically(tween(ROLL_MS, delay, FastOutSlowInEasing)) { sign * it * 2 / 5 }) togetherWith
                            (fadeOut(tween(ROLL_MS, delay)) + slideOutVertically(tween(ROLL_MS, delay, FastOutSlowInEasing)) { -sign * it * 2 / 5 }) using
                            SizeTransform(clip = false) { _, _ -> tween(ROLL_MS, delay) }
                    },
                ) { (c, _) ->
                    val haze by transition.animateDp({ tween(ROLL_MS, firstDelay + i * STAGGER_MS) }, label = "haze") { if (it == EnterExitState.Visible) 0.dp else 7.dp }
                    Text(c.toString(), Modifier.then(if (haze > 0.1.dp) Modifier.blur(haze, BlurredEdgeTreatment.Unbounded) else Modifier.graphicsLayer {}), color = color, style = style, maxLines = 1)
                }
            }
        }
    }
}
