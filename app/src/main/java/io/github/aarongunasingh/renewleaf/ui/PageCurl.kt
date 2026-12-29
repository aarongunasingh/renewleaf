package io.github.aarongunasingh.renewleaf.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import kotlin.math.asin
import kotlin.math.max
import kotlin.math.min

/** Which month is on the pad and which page, if any, is being turned. */
class FlipState(initial: YearMonth) {
    /** The page lying flat. */
    var base by mutableStateOf(initial); private set
    /** The page curling over the rings, forwards or backwards. */
    var turning by mutableStateOf<YearMonth?>(null); private set
    /** 0 = flat on the pad, 1 = gone over the top. */
    val progress = Animatable(0f)
    private var target = initial

    suspend fun turnTo(month: YearMonth) {
        if (month == target) { settle(); return }
        val forward = month > target
        val from = target
        target = month
        progress.snapTo(if (forward) 0f else 1f)
        base = if (forward) month else from
        turning = if (forward) from else month
        progress.animateTo(if (forward) 1f else 0f, tween(CURL_MS, easing = LinearEasing))
        settle()
    }

    private fun settle() { base = target; turning = null }
}

const val CURL_MS = 1017

/**
 * Curl shape tracked from the reference, frame by frame (60 fps, 61 frames from the tap). Heights are fractions of
 * the page: [lower] is the edge of the roll nearest the viewer, [band] how tall the roll looks.
 * The timing curve is baked into the numbers, so progress runs linearly.
 */
internal object Curl {
    private const val FRAMES = 61f

    /** Once the roll has cleared the holes it is behind the rings, so from here on they are drawn over it. */
    const val RODS_IN_FRONT = 45 / FRAMES

    private val lowerKeys = floatArrayOf(0f, 1f, 3f, .985f, 4f, .93f, 5f, .914f, 7f, .86f, 11f, .756f, 15f, .63f, 19f, .496f, 23f, .40f, 27f, .31f, 31f, .227f, 35f, .147f, 39f, .08f, 43f, .042f, 47f, .008f, 51f, 0f, 61f, -.008f)
    private val bandKeys = floatArrayOf(0f, 0f, 13f, 0f, 19f, .072f, 23f, .125f, 27f, .24f, 31f, .324f, 35f, .377f, 39f, .378f, 43f, .352f, 47f, .273f, 51f, .18f, 55f, .10f, 59f, .025f, 61f, 0f)
    private val tiltKeys = floatArrayOf(0f, 0f, 3f, .4f, 5f, 1.1f, 7f, 1.6f, 11f, 3.8f, 15f, 4.0f, 19f, 4.4f, 23f, 5.4f, 27f, 5f, 31f, 4.1f, 35f, 3.2f, 39f, 2.1f, 43f, 1.2f, 47f, .7f, 51f, 0f, 61f, 0f)

    fun lower(t: Float) = sample(lowerKeys, t)
    fun band(t: Float) = sample(bandKeys, t).coerceAtLeast(0f)
    fun tilt(t: Float) = sample(tiltKeys, t)

    /** Monotone cubic through (frame, value) pairs, so the motion has no corners and never overshoots. */
    private fun sample(keys: FloatArray, t: Float): Float {
        val x = t.coerceIn(0f, 1f) * FRAMES
        val n = keys.size / 2
        fun kx(i: Int) = keys[i * 2]
        fun ky(i: Int) = keys[i * 2 + 1]
        fun slope(i: Int) = (ky(i + 1) - ky(i)) / (kx(i + 1) - kx(i))
        fun tangent(i: Int): Float {
            if (i == 0) return slope(0)
            if (i == n - 1) return slope(n - 2)
            val a = slope(i - 1); val b = slope(i)
            return if (a * b <= 0f) 0f else 2 * a * b / (a + b)
        }
        val i = (0 until n - 2).firstOrNull { x < kx(it + 1) } ?: (n - 2)
        val h = kx(i + 1) - kx(i)
        val u = (x - kx(i)) / h
        val u2 = u * u; val u3 = u2 * u
        return (2 * u3 - 3 * u2 + 1) * ky(i) + (u3 - 2 * u2 + u) * h * tangent(i) + (3 * u2 - 2 * u3) * ky(i + 1) + (u3 - u2) * h * tangent(i + 1)
    }
}

private const val SQUASH_STRIPS = 10

/** The part of [page] still on the pad, part-way through a turn. The rings go on top of this. The receiver's size is the page size. */
fun DrawScope.drawFlatPage(page: GraphicsLayer, t: Float, corner: Float, palette: Palette) {
    if (t >= 1f) return
    if (t <= 0f) { drawLayer(page); return }
    val h = size.height
    val w = size.width
    val lower = Curl.lower(t) * h
    val tilt = -Curl.tilt(t)
    val pivot = Offset(w / 2, lower)
    val far = h * 2

    // Shadow the lifted page throws on the one beneath, kept inside the pad.
    val pad = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(corner))) }
    val reach = 30.dp.toPx()
    val cast = palette.shadow.copy(alpha = if (palette.isDark) .5f else .17f)
    val thin = palette.shadow.copy(alpha = .05f)
    val crease = palette.shadow.copy(alpha = .10f)
    clipPath(pad) {
        rotate(tilt, pivot) {
            drawRect(
                Brush.verticalGradient(
                    listOf(cast, thin, Color.Transparent),
                    startY = lower, endY = lower + reach,
                ), Offset(-w, lower - 1f), Size(3 * w, reach + 1f), alpha = min(1f, t * 12) * min(1f, (1 - t) * 4),
            )
        }
    }

    // The part still lying flat, then the last stretch bending up towards the viewer.
    val bend = min(.07f * h, lower.coerceAtLeast(0f))
    val flatTo = lower - bend
    if (lower > 0) {
        withTransform({ rotate(tilt, pivot); clipRect(-w, -far, 2 * w, flatTo + .75f); rotate(-tilt, pivot) }) { drawLayer(page) }
        for (i in 0 until SQUASH_STRIPS) {
            val a = i / SQUASH_STRIPS.toFloat()
            val b = (i + 1) / SQUASH_STRIPS.toFloat()
            // On a cylinder, screen height is the sine of the angle and paper length is the angle itself.
            val srcA = flatTo + bend * asin(a); val srcB = flatTo + bend * asin(b)
            val dstA = flatTo + bend * a; val dstB = flatTo + bend * b
            val squash = (dstB - dstA) / (srcB - srcA)
            withTransform({
                rotate(tilt, pivot)
                clipRect(-w, dstA, 2 * w, dstB + .75f)
                translate(0f, dstA - srcA * squash)
                scale(1f, squash, Offset.Zero)
                rotate(-tilt, pivot)
            }) { drawLayer(page) }
        }
        clipPath(pad) {
            rotate(tilt, pivot) {
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, crease), flatTo, lower), Offset(-w, flatTo), Size(3 * w, bend))
                drawRect(palette.paper, Offset(-w, lower - 1.3.dp.toPx()), Size(3 * w, 1.3.dp.toPx()))
            }
        }
    }
}

/** The back of the page, rolled into a cylinder that comes slightly closer than the pad. */
fun DrawScope.drawRoll(t: Float, corner: Float, palette: Palette) {
    val h = size.height
    val w = size.width
    val lower = Curl.lower(t) * h
    val band = Curl.band(t) * h
    val tilt = -Curl.tilt(t)
    val pivot = Offset(w / 2, lower)
    if (band < 1f) return
    val bulge = w * .021f * (band / (.378f * h))
    val top = lower - band
    // Only the height is limited by the roll, so its ends taper to a point as it thins out.
    val head = CornerRadius(corner * .62f, min(corner * .6f, band / 2))
    val foot = CornerRadius(corner * .62f, min(corner * .5f, band / 2))
    val roll = Path().apply { addRoundRect(RoundRect(-bulge, top, w + bulge, lower, head, head, foot, foot)) }
    rotate(tilt, pivot) {
        // The page's own edge, showing as two small tips where the roll rounds away.
        if (t < Curl.RODS_IN_FRONT) drawRect(palette.card, Offset(0f, lower - 3.dp.toPx()), Size(w, 3.dp.toPx()))
        drawIntoCanvas {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.paper.toArgb()
                setShadowLayer(12.dp.toPx(), 0f, 3.dp.toPx(), palette.shadow.copy(alpha = if (palette.isDark) .6f else .16f).toArgb())
            }
            it.nativeCanvas.drawPath(roll.asAndroidPath(), paint)
        }
        drawPath(
            roll,
            Brush.verticalGradient(
                0f to lerp(palette.paper, palette.paperShade, .22f), .10f to palette.paper, .42f to palette.paper,
                .68f to lerp(palette.paper, palette.paperShade, .22f), .86f to lerp(palette.paper, palette.paperShade, .62f), 1f to palette.paperShade,
                startY = top, endY = max(lower, top + 1f),
            ),
        )
    }
}
