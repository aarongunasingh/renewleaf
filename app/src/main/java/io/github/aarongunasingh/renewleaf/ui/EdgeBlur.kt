package io.github.aarongunasingh.renewleaf.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/**
 * Content melts into the background under the title bar and the tab bar: the closer to the edge, the blurrier.
 * Until something has [scrolled] under the title bar there is nothing to blur there, so that half is skipped.
 */
@Composable
fun EdgeBlur(top: Dp, bottom: Dp, scrolled: () -> Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val background = LocalPalette.current.background
    // Offscreen, so the five uses below share one drawing of the screen.
    val whole = rememberGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen }
    val soft = List(2) { rememberGraphicsLayer() }
    val strong = List(2) { rememberGraphicsLayer() }
    Box(
        modifier.drawWithContent {
            whole.record { this@drawWithContent.drawContent() }
            drawLayer(whole)
            if (scrolled()) edge(whole, soft[0], strong[0], top.toPx(), atTop = true, background)
            edge(whole, soft[1], strong[1], bottom.toPx(), atTop = false, background)
        },
    ) { content() }
}

private fun ContentDrawScope.edge(whole: GraphicsLayer, soft: GraphicsLayer, strong: GraphicsLayer, extent: Float, atTop: Boolean, background: Color) {
    val y = if (atTop) 0f else size.height - extent
    val area = Rect(0f, y, size.width, y + extent)
    val pad = 20.dp.toPx()
    // Two strengths, each masked by a gradient, read as one continuous ramp.
    for ((layer, radius, start) in listOf(Triple(soft, 2.5.dp.toPx(), 0f), Triple(strong, 7.dp.toPx(), .35f))) {
        layer.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        layer.record(size = IntSize(ceil(size.width).toInt(), ceil(extent + pad).toInt())) {
            translate(0f, if (atTop) 0f else pad - y) { drawLayer(whole) }
        }
        drawIntoCanvas { it.saveLayer(area, Paint()) }
        clipRect(area.left, area.top, area.right, area.bottom) {
            translate(0f, if (atTop) 0f else y - pad) { drawLayer(layer) }
            val solid = 1f - start
            drawRect(
                if (atTop) Brush.verticalGradient(0f to Color.Black, solid * .55f to Color.Black, solid to Color.Transparent, startY = y, endY = y + extent)
                else Brush.verticalGradient(start to Color.Transparent, start + solid * .45f to Color.Black, 1f to Color.Black, startY = y, endY = y + extent),
                Offset(0f, y), Size(size.width, extent), blendMode = BlendMode.DstIn,
            )
        }
        drawIntoCanvas { it.restore() }
    }
    drawRect(
        if (atTop) Brush.verticalGradient(0f to background, .45f to background.copy(alpha = .82f), 1f to background.copy(alpha = 0f), startY = y, endY = y + extent)
        else Brush.verticalGradient(0f to background.copy(alpha = 0f), .55f to background.copy(alpha = .55f), 1f to background.copy(alpha = .92f), startY = y, endY = y + extent),
        Offset(0f, y), Size(size.width, extent),
    )
}
