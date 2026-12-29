package io.github.aarongunasingh.renewleaf.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.aarongunasingh.renewleaf.data.Subscription
import io.github.aarongunasingh.renewleaf.domain.merchantKey
import org.json.JSONArray

class Brand(
    val key: String, val name: String, val background: List<Color>,
    val glyphSize: Float, val width: Float, val height: Float, layers: List<Pair<Color, String>>,
) {
    val layers: List<Pair<Color, Path>> by lazy { layers.map { (c, d) -> c to PathParser().parsePathString(d).toPath() } }
}

class Brands(val all: List<Brand>) {
    private val byKey = all.associateBy { it.key }
    private val byMerchant = all.associateBy { merchantKey(it.name) }

    fun find(key: String?): Brand? = byKey[key]
    fun forName(name: String): Brand? = byMerchant[merchantKey(name)]
    fun search(text: String): List<Brand> =
        text.trim().let { q -> if (q.isEmpty()) emptyList() else all.filter { b -> b.name.split(' ').any { it.startsWith(q, true) } || b.name.startsWith(q, true) } }

    companion object {
        fun load(context: Context): Brands {
            val json = JSONArray(context.assets.open("brands.json").bufferedReader().use { it.readText() })
            fun color(s: String) = Color(android.graphics.Color.parseColor(s))
            return Brands(List(json.length()) { i ->
                val o = json.getJSONObject(i)
                val bg = o.getJSONArray("bg")
                val layers = o.getJSONArray("layers")
                Brand(
                    o.getString("key"), o.getString("name"), List(bg.length()) { color(bg.getString(it)) },
                    o.getDouble("size").toFloat(), o.getDouble("w").toFloat(), o.getDouble("h").toFloat(),
                    List(layers.length()) { n -> layers.getJSONArray(n).let { color(it.getString(0)) to it.getString(1) } },
                )
            })
        }
    }
}

val LocalBrands = compositionLocalOf { Brands(emptyList()) }

private val letterColors = listOf(0xFF8E6FB5, 0xFFD0783E, 0xFF4B6CB7, 0xFF3D8B64, 0xFFB4574A, 0xFF5B7F8C, 0xFFA0793D).map(::Color)

/** App-icon style tile. [paid] runs 0..1 and fades the tile once its charge has gone through. */
@Composable
fun BrandTile(subscription: Subscription, size: Dp, modifier: Modifier = Modifier, paid: Float = 0f) {
    val brand = LocalBrands.current.find(subscription.brand)
    val base = letterColors[Math.floorMod(merchantKey(subscription.name).hashCode(), letterColors.size)]
    val colors = brand?.background ?: listOf(lerp(base, Color.White, .18f), base)
    val shape = remember(size) { ContinuousShape(size * .235f) }
    val card = LocalPalette.current.card
    val edge = if (LocalPalette.current.isDark) Color.White.copy(alpha = .13f) else Color.Black.copy(alpha = .07f)
    Box(
        modifier.size(size).dropShadow(shape, Shadow(radius = size * .09f, color = Color.Black, offset = DpOffset(0.dp, size * .035f), alpha = .16f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) { drawTile(brand, colors, paid, card, edge, shape) }
        if (brand == null) {
            Text(
                subscription.name.trim().take(1).uppercase(), color = Color.White.copy(alpha = 1f - .25f * paid),
                style = Type.price.copy(fontSize = (size.value * .5f).sp, letterSpacing = 0.em),
            )
        }
    }
}

private fun DrawScope.drawTile(brand: Brand?, colors: List<Color>, paid: Float, card: Color, edge: Color, shape: ContinuousShape) {
    fun Color.settled() = mix(this, mix(muted(this), card, .34f), paid)
    val outline = shape.createOutline(size, layoutDirection, this)
    drawOutline(outline, Brush.verticalGradient(colors.map { it.settled() }))
    // Hairline so white tiles keep an edge on the white card, and black ones on the dark card.
    drawOutline(outline, edge, style = androidx.compose.ui.graphics.drawscope.Stroke(size.width * .012f))
    brand ?: return
    val scale = size.width * brand.glyphSize / maxOf(brand.width, brand.height)
    withTransform({
        translate((size.width - brand.width * scale) / 2, (size.height - brand.height * scale) / 2)
        scale(scale, scale, Offset.Zero)
    }) { brand.layers.forEach { (color, path) -> drawPath(path, color.settled()) } }
}

/** Plain sRGB mix, which is how the reference blends; Compose's own lerp works in Oklab and comes out darker. */
private fun mix(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t)

/** Pulls a colour most of the way to grey, as the reference does for charges that are already paid. */
private fun muted(c: Color): Color {
    val grey = c.red * .299f + c.green * .587f + c.blue * .114f
    return mix(c, Color(grey, grey, grey), .45f)
}
