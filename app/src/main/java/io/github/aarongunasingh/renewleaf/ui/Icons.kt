package io.github.aarongunasingh.renewleaf.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Glyphs on a 24x24 grid. [stroke] is null for filled shapes. */
class Glyph(data: String, val stroke: Float? = null) {
    val path: Path = PathParser().parsePathString(data).toPath().apply { fillType = PathFillType.EvenOdd }
}

object Glyphs {
    val Plus = Glyph("M12 3.6V20.4M3.6 12H20.4", 2.1f)
    val Close = Glyph("M5 5L19 19M19 5L5 19", 2.1f)
    val Back = Glyph("M15.5 4.5L8 12L15.5 19.5", 2.6f)
    val Forward = Glyph("M8.5 4.5L16 12L8.5 19.5", 2.6f)
    val Down = Glyph("M4.5 8.5L12 16L19.5 8.5", 2.8f)
    val Check = Glyph("M4 13.2L9.3 18.6L20 5", 4.2f)
    val ArrowUp = Glyph("M6 18L18 6M8 6H18V16", 2.6f)
    val ArrowDown = Glyph("M6 6L18 18M18 8V18H8", 2.6f)
    val Card = Glyph("M4.4 4H19.6A3 3 0 0 1 22.6 7V8.1H1.4V7A3 3 0 0 1 4.4 4zM1.4 10.9H22.6V17A3 3 0 0 1 19.6 20H4.4A3 3 0 0 1 1.4 17zM4.6 14V16.2A.7 .7 0 0 0 5.3 16.9H7.7A.7 .7 0 0 0 8.4 16.2V14A.7 .7 0 0 0 7.7 13.3H5.3A.7 .7 0 0 0 4.6 14z")
    val Calendar = Glyph(
        "M5.6 2.6H18.4A3.6 3.6 0 0 1 22 6.2V17.8A3.6 3.6 0 0 1 18.4 21.4H5.6A3.6 3.6 0 0 1 2 17.8V6.2A3.6 3.6 0 0 1 5.6 2.6z" +
            "M3.7 8V17.6A2.1 2.1 0 0 0 5.8 19.7H18.2A2.1 2.1 0 0 0 20.3 17.6V8z" +
            buildString { for (y in 0..2) for (x in 0..3) if (!(y == 0 && x == 0) && !(y == 2 && x == 3)) append("M${5.9 + x * 3.4} ${9.9 + y * 3}h1.8v1.6h-1.8z") },
    )
    val Gear = Glyph(gear())
    val Bell = Glyph("M12 3A6 6 0 0 0 6 9V13L4 16.5H20L18 13V9A6 6 0 0 0 12 3M9.5 19.5A2.6 2.6 0 0 0 14.5 19.5", 1.9f)
    val Lock = Glyph("M6.5 10.5H17.5A1.5 1.5 0 0 1 19 12V19A1.5 1.5 0 0 1 17.5 20.5H6.5A1.5 1.5 0 0 1 5 19V12A1.5 1.5 0 0 1 6.5 10.5M8 10.5V7.5A4 4 0 0 1 16 7.5V10.5", 1.9f)
    val Moon = Glyph("M20 14.2A8.2 8.2 0 1 1 9.8 4A6.6 6.6 0 0 0 20 14.2z", 1.9f)
    val Coin = Glyph("M12 3A9 9 0 1 0 12 21A9 9 0 1 0 12 3M14.8 9.2C14.3 8.2 13.3 7.8 12 7.8C10.3 7.8 9.2 8.6 9.2 9.9C9.2 12.8 14.9 11.2 14.9 14.1C14.9 15.4 13.7 16.2 12 16.2C10.5 16.2 9.4 15.6 9 14.6M12 6V18", 1.7f)
    val File = Glyph("M12 3.5V14.5M7.5 10.5L12 15L16.5 10.5M4 17V19A1.5 1.5 0 0 0 5.5 20.5H18.5A1.5 1.5 0 0 0 20 19V17", 1.9f)
    val Eye = Glyph("M2.5 12C5 7.5 8.3 5.5 12 5.5C15.7 5.5 19 7.5 21.5 12C19 16.5 15.7 18.5 12 18.5C8.3 18.5 5 16.5 2.5 12zM12 9A3 3 0 1 0 12 15A3 3 0 1 0 12 9", 1.8f)
    val Sparkle = Glyph("M12 2.5C12.8 8.4 15.6 11.2 21.5 12C15.6 12.8 12.8 15.6 12 21.5C11.2 15.6 8.4 12.8 2.5 12C8.4 11.2 11.2 8.4 12 2.5z")
    val Trash = Glyph("M4.5 6.5H19.5M9 6.5V4.5A1 1 0 0 1 10 3.5H14A1 1 0 0 1 15 4.5V6.5M6.5 6.5L7.4 19A1.5 1.5 0 0 0 8.9 20.5H15.1A1.5 1.5 0 0 0 16.6 19L17.5 6.5", 1.8f)

    /** Eight-tooth gear with a round hole. */
    private fun gear() = buildString {
        fun point(r: Double, a: Double) = "%.2f %.2f".format(java.util.Locale.US, 12 + r * cos(a), 12 + r * sin(a))
        val step = PI / 4
        for (i in 0 until 8) {
            val a = i * step - PI / 2
            append(if (i == 0) "M" else "L").append(point(8.1, a - step * .34))
            append("L").append(point(9.8, a - step * .26)).append("Q").append(point(10.9, a - step * .24)).append(" ").append(point(10.9, a - step * .09))
            append("L").append(point(10.9, a + step * .09)).append("Q").append(point(10.9, a + step * .24)).append(" ").append(point(9.8, a + step * .26))
            append("L").append(point(8.1, a + step * .34))
        }
        append("zM12 8.4A3.6 3.6 0 1 0 12 15.6A3.6 3.6 0 1 0 12 8.4z")
    }
}

@Composable
fun GlyphIcon(glyph: Glyph, color: Color, size: Dp = 24.dp, modifier: Modifier = Modifier, weight: Float = 1f) {
    val style = remember(glyph, weight) {
        glyph.stroke?.let { Stroke(it * weight, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (style != null) drawPath(glyph.path, color, style = style) else drawPath(glyph.path, color)
        }
    }
}
