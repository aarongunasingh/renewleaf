package com.bignumbersclone.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.bignumbersclone.domain.Charge
import com.bignumbersclone.domain.MonthSummary
import com.bignumbersclone.domain.calendarDays
import com.bignumbersclone.domain.money
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateStyle
import kotlin.math.pow

/** Measured from the straight-on reference; see docs/ANALYSIS.md. */
object Pad {
    val height = 354.5.dp
    val sheets = 8.dp
    val margin = 18.6.dp
    val corner = 27.dp
    val headerCenter = 35.9.dp
    val weekdayCenter = 71.8.dp
    val gridTop = 84.2.dp
    val gridHeight = 260.dp
    val gridInset = 11.dp
    val tile = 31.dp
}

/** Alternates by date, never at random, so a tile keeps its angle every time it is drawn. */
private fun tilt(date: LocalDate) = if (date.dayOfMonth % 3 == 0) -7f else 7f

/** Icons flying in from the screen edges and landing on their dates. One clock drives all of them. */
class Arrivals {
    private var order by mutableStateOf<List<LocalDate>>(emptyList())
    private val clock = Animatable(0f)
    private var step = 0f

    val flying: List<LocalDate> get() = order
    private fun start(i: Int) = i * step
    private fun length(i: Int) = minOf(250f + 83f * i, 580f)

    /** 0 = waiting at the edge, 1 = landed. Dates that are not arriving are always landed. */
    fun flight(date: LocalDate): Float {
        val i = order.indexOf(date)
        return if (i < 0) 1f else ((clock.value - start(i)) / length(i)).coerceIn(0f, 1f)
    }

    /** After landing, a charge that is already paid fades and gets its tick. */
    fun settled(date: LocalDate): Float {
        val i = order.indexOf(date)
        return if (i < 0) 1f else ((clock.value - start(i) - length(i) - 40f) / 130f).coerceIn(0f, 1f)
    }

    suspend fun play(dates: List<LocalDate>, onLand: () -> Unit) {
        if (dates.isEmpty()) return
        step = minOf(167f, 1200f / dates.size)
        clock.snapTo(0f)
        order = dates
        val total = start(dates.lastIndex) + length(dates.lastIndex) + 200f
        var landed = 0
        try {
            clock.animateTo(total, tween(total.toInt(), easing = LinearEasing)) {
                while (landed < dates.size && value >= start(landed) + length(landed)) { landed++; onLand() }
            }
        } finally { order = emptyList() }
    }
}

@Composable
fun CalendarPad(
    month: YearMonth, today: LocalDate, firstDay: DayOfWeek, arrivals: Arrivals,
    summary: (YearMonth) -> MonthSummary, onMonth: (YearMonth) -> Unit, onCharges: (List<Charge>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val view = LocalView.current
    val flip = remember { FlipState(month) }
    // Offscreen: the page becomes one texture, which the curl then draws in strips. Replaying its text and shadows per strip is far too slow.
    val turningPage = rememberGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen }
    val navigate by rememberUpdatedState(onMonth)
    val shownMonth by rememberUpdatedState(month)
    LaunchedEffect(month) { flip.turnTo(month) }

    fun go(to: YearMonth) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); navigate(to) }

    val density = LocalDensity.current
    // The grid is a fixed size, so its digits grow only a little with the system text size.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
        BoxWithConstraints(
            modifier.fillMaxWidth().padding(horizontal = Pad.margin).height(Pad.height + Pad.sheets)
                .pointerInput(Unit) {
                    var dx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dx = 0f },
                        onDragEnd = { if (dx < -48.dp.toPx()) go(shownMonth.plusMonths(1)) else if (dx > 48.dp.toPx()) go(shownMonth.minusMonths(1)) },
                    ) { change, amount -> change.consume(); dx += amount }
                },
        ) {
            val cell = (maxWidth - Pad.gridInset * 2) / 7
            Sheets()
            // Keyed by month, so the page already on screen is kept when it starts to turn and only the new one is built.
            for (m in listOfNotNull(flip.base, flip.turning)) key(m) {
                val turning = m == flip.turning
                // The turning page is recorded, not drawn: the canvas below bends the recording.
                val recorded = Modifier.clearAndSetSemantics {}.drawWithContent { turningPage.record { this@drawWithContent.drawContent() } }
                Box(if (turning) recorded else Modifier) {
                    Page(m, today, firstDay, arrivals, summary(m), showHeader = !turning, onStep = { go(shownMonth.plusMonths(it)) }, onToday = { go(YearMonth.from(today)) }, onCharges = { if (!turning) onCharges(it) })
                }
            }
            if (flip.turning != null) Canvas(Modifier.fillMaxWidth().height(Pad.height)) { drawFlatPage(turningPage, flip.progress.value, Pad.corner.toPx(), p) }
            Rings(Modifier.fillMaxWidth())
            if (flip.turning != null) Canvas(Modifier.fillMaxWidth().height(Pad.height)) {
                drawRoll(flip.progress.value, Pad.corner.toPx(), p)
                if (flip.progress.value >= Curl.RODS_IN_FRONT) rings(p.isDark)
            }
            // Flights belong to the month on the pad; they are above everything, so they can start off-screen.
            if (flip.turning == null) {
                val days = calendarDays(flip.base, firstDay)
                val charges = summary(flip.base).byDate
                arrivals.flying.forEachIndexed { i, date ->
                    val index = days.indexOf(date)
                    val charge = charges[date]?.firstOrNull()
                    if (index >= 0 && charge != null) {
                        val rows = days.size / 7
                        Flight(
                            charge, date, arrivals, fromLeft = i % 2 == 1 || index % 7 == 0,
                            // Waiting icons line the edges from top to bottom in the order they leave.
                            startY = lerp(-150f, 254f, i / (arrivals.flying.size - 1).coerceAtLeast(1).toFloat()).dp,
                            x = Pad.gridInset + cell * (index % 7 + .5f), y = Pad.gridTop + Pad.gridHeight / rows * (index / 7 + .5f), width = maxWidth,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Flight(charge: Charge, date: LocalDate, arrivals: Arrivals, fromLeft: Boolean, startY: Dp, x: Dp, y: Dp, width: Dp) {
    BrandTile(
        charge.subscription, Pad.tile,
        Modifier.offset(x - Pad.tile / 2, y - Pad.tile / 2).clearAndSetSemantics {}.graphicsLayer {
            val t = arrivals.flight(date)
            alpha = if (t >= 1f) 0f else 1f
            val e = t * t * (3 - 2 * t)
            // Thrown from half behind the screen edge: sideways first, then it drops onto the date.
            val startX = (if (fromLeft) -Pad.margin else width + Pad.margin) - x
            translationX = startX.toPx() * (1 - e)
            translationY = (startY - y).toPx() * (1 - t.pow(2.2f)) - 12.dp.toPx() * 4 * t * (1 - t)
            val s = lerp(2.05f, 1f, e)
            scaleX = s; scaleY = s
            rotationZ = lerp(if (fromLeft) -16f else 14f, tilt(date), e)
        },
    )
}

/** The edges of the pages left on the pad, peeking out below the top one. */
@Composable
private fun Sheets() {
    val p = LocalPalette.current
    val shape = ContinuousShape(Pad.corner)
    val edge = p.shadow.copy(alpha = if (p.isDark) .5f else .09f)
    for (i in 2 downTo 1) {
        val drop = 4.1.dp * i
        Box(
            Modifier.padding(horizontal = 2.2.dp * i).offset(y = drop).fillMaxWidth().height(Pad.height)
                .then(if (i == 2) Modifier.dropShadow(shape, Shadow(radius = 16.dp, color = p.shadow, offset = DpOffset(0.dp, 5.dp), alpha = if (p.isDark) .5f else .10f)) else Modifier)
                .background(if (i == 2) p.sheetUnder else p.card, shape).border(0.6.dp, edge, shape),
        )
    }
}

@Composable
private fun Page(
    month: YearMonth, today: LocalDate, firstDay: DayOfWeek, arrivals: Arrivals, summary: MonthSummary, showHeader: Boolean,
    onStep: (Long) -> Unit, onToday: () -> Unit, onCharges: (List<Charge>) -> Unit,
) {
    val p = LocalPalette.current
    val locale = LocalConfiguration.current.locales[0]
    val shape = ContinuousShape(Pad.corner)
    Box(Modifier.fillMaxWidth().height(Pad.height).border(0.6.dp, p.shadow.copy(alpha = if (p.isDark) .5f else .08f), shape).background(p.card, shape)) {
        if (showHeader) {
            Row(
                Modifier.fillMaxWidth().offset(y = Pad.headerCenter - 22.dp).height(44.dp).padding(start = 20.dp, end = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f).shrinkToFit().semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(6.5.dp)) {
                    Text(month.month.getDisplayName(DateStyle.FULL_STANDALONE, locale), style = Type.month, color = p.ink, maxLines = 1)
                    Text(month.year.toString(), style = Type.year, color = p.year, maxLines = 1)
                }
                if (month != YearMonth.from(today)) {
                    Box(
                        Modifier.pressable("Go to today", onClick = onToday).background(p.background, CircleShape).padding(horizontal = 10.dp).height(26.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Today", style = Type.chip.copy(fontSize = Type.weekday.fontSize * 1.12f), color = p.ink) }
                }
                Chevron(Glyphs.Back, "Previous month") { onStep(-1) }
                Chevron(Glyphs.Forward, "Next month") { onStep(1) }
            }
        }
        val days = remember(month, firstDay) { calendarDays(month, firstDay) }
        Row(Modifier.fillMaxWidth().offset(y = Pad.weekdayCenter - 9.dp).height(18.dp).padding(horizontal = Pad.gridInset)) {
            days.take(7).forEach {
                Box(Modifier.weight(1f).semantics { hideFromAccessibility() }, Alignment.Center) {
                    Text(it.dayOfWeek.getDisplayName(DateStyle.SHORT, locale), style = Type.weekday, color = p.muted, maxLines = 1)
                }
            }
        }
        Column(Modifier.padding(horizontal = Pad.gridInset).offset(y = Pad.gridTop).height(Pad.gridHeight)) {
            days.chunked(7).forEach { week ->
                Row(Modifier.weight(1f)) {
                    week.forEach { date ->
                        Box(Modifier.weight(1f).fillMaxSize(), Alignment.Center) {
                            val charges = if (YearMonth.from(date) == month) summary.byDate[date].orEmpty() else emptyList()
                            Day(date, inMonth = YearMonth.from(date) == month, isToday = date == today, charges, arrivals, onCharges)
                        }
                    }
                }
            }
        }
    }
}

/** Scales a line down when a narrow phone or large text leaves too little room, so the year is never cut short. */
private fun Modifier.shrinkToFit() = layout { line, limits ->
    val placed = line.measure(Constraints(maxHeight = limits.maxHeight))
    val fit = (limits.maxWidth / placed.width.toFloat()).coerceAtMost(1f)
    layout(limits.maxWidth, placed.height) {
        placed.placeWithLayer(0, 0) { scaleX = fit; scaleY = fit; transformOrigin = TransformOrigin(0f, .5f) }
    }
}

@Composable
private fun Chevron(glyph: Glyph, label: String, onClick: () -> Unit) =
    Box(Modifier.size(45.dp, 44.dp).pressable(label, scale = .8f, onClick = onClick), Alignment.Center) {
        GlyphIcon(glyph, LocalPalette.current.chevron, 19.6.dp, weight = .88f)
    }

private val spokenDate = DateTimeFormatter.ofPattern("EEEE, MMMM d")

@Composable
private fun Day(date: LocalDate, inMonth: Boolean, isToday: Boolean, charges: List<Charge>, arrivals: Arrivals, onCharges: (List<Charge>) -> Unit) {
    val p = LocalPalette.current
    val currency = LocalCurrency.current
    if (charges.isEmpty()) { DayNumber(date, inMonth, isToday, spoken = true); return }

    val paid = charges.all { it.paid }
    val label = charges.joinToString(prefix = date.format(spokenDate.withLocale(LocalConfiguration.current.locales[0])) + ": ") {
        "${it.subscription.name}, ${money(it.amountCents, currency)}, ${if (it.paid) "paid" else "due"}"
    }
    // While its icon is still in the air the plain date shows.
    val landed = arrivals.flight(date) >= 1f
    if (!landed) DayNumber(date, true, isToday, spoken = false)
    Box(
        Modifier.size(44.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onCharges(charges) }
            .semantics(mergeDescendants = true) { contentDescription = label }.graphicsLayer { alpha = if (landed) 1f else 0f },
        Alignment.Center,
    ) {
        val settled = arrivals.settled(date)
        if (charges.size > 1) {
            BrandTile(charges[1].subscription, Pad.tile, Modifier.offset((-3.5).dp, (-3).dp).graphicsLayer { rotationZ = -tilt(date) }, paid = if (charges[1].paid) settled else 0f)
        }
        BrandTile(charges[0].subscription, Pad.tile, Modifier.graphicsLayer { rotationZ = tilt(date) }, paid = if (charges[0].paid) settled else 0f)
        // The badge hangs 19 dp right and 20 dp below the centre whatever its width.
        Box(Modifier.size(38.4.dp, 40.6.dp).graphicsLayer { val s = lerp(.6f, 1f, settled); alpha = settled; scaleX = s; scaleY = s }, Alignment.BottomEnd) {
            Row(
                Modifier.dropShadow(CircleShape, Shadow(radius = 4.dp, color = p.shadow, offset = DpOffset(0.dp, 1.dp), alpha = .16f))
                    .background(if (isToday) p.ink else p.card, CircleShape).height(14.4.dp).widthIn(min = 14.4.dp).padding(horizontal = 3.6.dp),
                Arrangement.spacedBy(0.5.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                if (paid) GlyphIcon(Glyphs.Check, p.check, 9.4.dp, weight = 1.15f)
                Text(date.dayOfMonth.toString(), style = Type.badge, color = if (isToday) p.card else p.ink, maxLines = 1)
            }
        }
    }
}

@Composable
private fun DayNumber(date: LocalDate, inMonth: Boolean, isToday: Boolean, spoken: Boolean) {
    val p = LocalPalette.current
    val label = date.format(spokenDate.withLocale(LocalConfiguration.current.locales[0])) + if (isToday) ", today" else ""
    Box(
        Modifier.size(32.6.dp).then(if (isToday && inMonth) Modifier.background(p.ink, CircleShape) else Modifier)
            .clearAndSetSemantics { if (spoken && inMonth) contentDescription = label },
        Alignment.Center,
    ) {
        Text(date.dayOfMonth.toString(), style = if (inMonth) Type.day else Type.day.copy(fontWeight = FontWeight.Medium), color = if (isToday && inMonth) p.card else if (inMonth) p.ink else p.faint, maxLines = 1)
    }
}

/** Thirteen steel loops through the top edge of the pad. */
@Composable
private fun Rings(modifier: Modifier) {
    val dark = LocalPalette.current.isDark
    Canvas(modifier.height(1.dp)) { rings(dark) }
}

private fun DrawScope.rings(dark: Boolean) {
    val inset = 35.4.dp.toPx()
    for (i in 0 until 13) ring(Offset(inset + (size.width - inset * 2) * i / 12f, 0f), dark)
}

private fun DrawScope.ring(at: Offset, dark: Boolean) {
    val hole = at + Offset(0f, 5.4.dp.toPx())
    drawCircle(Color(if (dark) 0xFF4A453F else 0xFF87827A), 5.1.dp.toPx(), hole)
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF38322B), Color(0xFF5A5349)), hole.y - 4.dp.toPx(), hole.y + 4.dp.toPx()), 4.1.dp.toPx(), hole)
    val rod = Size(5.dp.toPx(), 19.2.dp.toPx())
    val corner = at + Offset(-rod.width / 2, -10.5.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .10f), corner + Offset(1.dp.toPx(), 1.dp.toPx()), rod, CornerRadius(rod.width / 2))
    drawRoundRect(
        Brush.horizontalGradient(
            0f to Color(0xFF6F6A64), .20f to Color(0xFFA6A19B), .42f to Color.White, .56f to Color(0xFFEDE8E5), .82f to Color(0xFFB3A599), 1f to Color(0xFF7A6E64),
            startX = corner.x, endX = corner.x + rod.width,
        ), corner, rod, CornerRadius(rod.width / 2),
    )
    // Light catches the bend at the top and falls off into the hole.
    drawRoundRect(
        Brush.verticalGradient(0f to Color(0x55504A44), .18f to Color.Transparent, .75f to Color.Transparent, 1f to Color(0x66504A44), startY = corner.y, endY = corner.y + rod.height),
        corner, rod, CornerRadius(rod.width / 2),
    )
}
