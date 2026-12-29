package io.github.aarongunasingh.renewleaf.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.aarongunasingh.renewleaf.Data
import io.github.aarongunasingh.renewleaf.domain.Charge
import io.github.aarongunasingh.renewleaf.domain.MonthSummary
import io.github.aarongunasingh.renewleaf.domain.money
import io.github.aarongunasingh.renewleaf.domain.monthSummary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateStyle

val BAR_HEIGHT = 44.dp

fun friendlyDate(date: LocalDate, today: LocalDate): String {
    val day = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("EEEE"))
    }
    return "$day, " + date.format(DateTimeFormatter.ofPattern(if (date.year == today.year || kotlin.math.abs(date.toEpochDay() - today.toEpochDay()) < 180) "MMM d" else "MMM d, yyyy"))
}

/** Title bar shared by the two tabs. The title crossfades when it changes. */
@Composable
fun TitleBar(title: String, onAdd: () -> Unit, addLabel: String, modifier: Modifier = Modifier) {
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    Box(modifier.padding(top = top).fillMaxWidth().height(BAR_HEIGHT).padding(horizontal = 19.5.dp)) {
        Crossfade(title, Modifier.align(Alignment.Center), tween(120), label = "title") {
            Text(it, style = Type.nav, color = LocalPalette.current.title, modifier = Modifier.semantics { heading() }, maxLines = 1)
        }
        // Turned on its side, a phone can have its navigation bar or camera on this edge.
        RoundButton(Glyphs.Plus, addLabel, Modifier.align(Alignment.CenterEnd).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End)), onClick = onAdd)
    }
}

/** Thin position marker that shows while scrolling and then fades. */
@Composable
fun Modifier.scrollMarker(state: ScrollState): Modifier {
    val color = LocalPalette.current.chevron
    val alpha by animateFloatAsState(if (state.isScrollInProgress) .55f else 0f, tween(if (state.isScrollInProgress) 80 else 500), label = "marker")
    return drawWithContent {
        drawContent()
        if (alpha > 0f && state.maxValue > 0) {
            val inset = 60.dp.toPx()
            val track = size.height - inset * 2
            val length = track * size.height / (size.height + state.maxValue)
            val y = inset + (track - length) * state.value / state.maxValue
            drawRoundRect(color, Offset(size.width - 5.5.dp.toPx(), y), Size(3.dp.toPx(), length), CornerRadius(1.5.dp.toPx()), alpha = alpha)
        }
    }
}

@Composable
fun SubscriptionsScreen(
    data: Data.Ready, month: YearMonth, sortByPrice: Boolean, firstDay: DayOfWeek, arrivals: Arrivals,
    onMonth: (YearMonth) -> Unit, onSort: (Boolean) -> Unit, onCharges: (List<Charge>) -> Unit, onAdd: () -> Unit, onSample: () -> Unit,
) {
    val summaries = remember(data) { HashMap<YearMonth, MonthSummary>() }
    fun summary(m: YearMonth) = summaries.getOrPut(m) { monthSummary(m, data.subscriptions, data.transactions, data.today) }
    val shown = summary(month)
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    // The month takes over the title once its own heading has slid under the bar.
    val passed by remember { derivedStateOf { scroll.value > with(density) { 169.dp.toPx() } } }
    val monthName = month.month.getDisplayName(DateStyle.FULL_STANDALONE, LocalConfiguration.current.locales[0])
    val background = LocalPalette.current.background

    Box(Modifier.fillMaxSize().scrollMarker(scroll)) {
        EdgeBlur(top = insets.calculateTopPadding() + BAR_HEIGHT + 16.dp, bottom = insets.calculateBottomPadding() + 104.dp, scrolled = { scroll.value > 0 }) {
            Box(Modifier.fillMaxSize().background(background).verticalScroll(scroll), Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
                    Spacer(Modifier.height(insets.calculateTopPadding() + BAR_HEIGHT))
                    Box(Modifier.fillMaxWidth()) {
                        BigAmount(shown.totalCents, Modifier.semantics { liveRegion = LiveRegionMode.Polite }.align(Alignment.TopCenter).offset(y = 12.dp).padding(horizontal = 20.dp))
                        // Heights are minimums, so a large font pushes the calendar down and nothing is cut off.
                        Box(Modifier.fillMaxWidth().padding(top = 93.4.dp, bottom = 27.4.dp).heightIn(min = 21.dp), Alignment.Center) {
                            val caption = when (shown.caption) {
                                MonthSummary.Caption.REMAINING -> "Remaining this month"
                                MonthSummary.Caption.DUE -> "Due in $monthName"
                                MonthSummary.Caption.PAID -> "Paid in $monthName"
                            }
                            // The old and new captions dissolve through each other just after the digits settle.
                            Crossfade(caption, animationSpec = tween(220, delayMillis = 120), label = "caption") {
                                Text(it, Modifier.fillMaxWidth(), style = Type.subtitle, color = LocalPalette.current.subtitle, textAlign = TextAlign.Center, maxLines = 1)
                            }
                        }
                    }
                    CalendarPad(month, data.today, firstDay, arrivals, ::summary, onMonth, onCharges)
                    if (data.subscriptions.isEmpty()) EmptyCalendar(onAdd, onSample) else ChargeLists(shown, data, sortByPrice, onSort, onCharges)
                    Spacer(Modifier.height(insets.calculateBottomPadding() + 110.dp))
                }
            }
        }
        TitleBar(if (passed) "$monthName ${month.year}" else "Subscriptions", onAdd, "Add subscription", Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun ChargeLists(shown: MonthSummary, data: Data.Ready, sortByPrice: Boolean, onSort: (Boolean) -> Unit, onCharges: (List<Charge>) -> Unit) {
    fun List<Charge>.sorted() = if (sortByPrice) sortedByDescending { it.amountCents } else this
    val upcoming = remember(shown, sortByPrice) { shown.upcoming.sorted() }
    val paid = remember(shown, sortByPrice) { shown.paid.sorted() }
    Column(Modifier.padding(horizontal = 23.5.dp)) {
        AnimatedContent(Triple(upcoming, paid, data.today), Modifier.fillMaxWidth(), { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "lists") { (due, done, today) ->
            Column {
                if (due.isNotEmpty() || done.isEmpty()) {
                    SectionRow("Upcoming") { SortChip(sortByPrice, onSort) }
                    if (due.isEmpty()) Text("Nothing due this month.", Modifier.padding(vertical = 10.dp), style = Type.rowDetail, color = LocalPalette.current.muted)
                    due.forEach { ChargeRow(it, today) { onCharges(listOf(it)) } }
                }
                if (done.isNotEmpty()) {
                    SectionRow("Charges", top = if (due.isEmpty()) 21.5.dp else 8.dp) { if (due.isEmpty()) SortChip(sortByPrice, onSort) }
                    done.forEach { ChargeRow(it, today) { onCharges(listOf(it)) } }
                }
            }
        }
    }
}

@Composable
private fun SectionRow(title: String, top: Dp = 21.5.dp, trailing: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(top = top, bottom = 9.dp).heightIn(min = 30.dp), Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    Text(title, style = Type.section, color = LocalPalette.current.ink, modifier = Modifier.semantics { heading() })
    trailing()
}

@Composable
private fun SortChip(byPrice: Boolean, onSort: (Boolean) -> Unit) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.pressable("Sort order") { open = true }.semantics { stateDescription = if (byPrice) "By price" else "By date" }
                .glass(CircleShape).heightIn(min = 30.dp).padding(start = 12.5.dp, end = 13.dp),
            Arrangement.spacedBy(4.6.dp), Alignment.CenterVertically,
        ) {
            Text(if (byPrice) "By price" else "By date", style = Type.chip, color = p.ink)
            GlyphIcon(Glyphs.Down, p.ink, 13.dp)
        }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp), containerColor = p.card, offset = androidx.compose.ui.unit.DpOffset(0.dp, 6.dp)) {
            listOf("By date" to false, "By price" to true).forEach { (label, value) ->
                DropdownMenuItem(
                    { Text(label, style = Type.body, color = p.ink) }, { open = false; onSort(value) },
                    Modifier.width(170.dp),
                    leadingIcon = { if (value == byPrice) GlyphIcon(Glyphs.Check, p.ink, 13.dp, weight = .7f) else Spacer(Modifier.width(13.dp)) },
                )
            }
        }
    }
}

@Composable
fun ChargeRow(charge: Charge, today: LocalDate, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 49.2.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { if (charge.paid) stateDescription = "Paid" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandTile(charge.subscription, 37.2.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.3.dp), Arrangement.spacedBy(1.dp)) {
            Text(charge.subscription.name, style = Type.rowTitle, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(friendlyDate(charge.date, today), style = Type.rowDetail, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(money(charge.amountCents, LocalCurrency.current), style = Type.price, color = if (charge.paid) p.muted else p.ink, maxLines = 1)
    }
}

@Composable
private fun EmptyCalendar(onAdd: () -> Unit, onSample: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 23.5.dp).padding(top = 28.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Text("No subscriptions yet", style = Type.section, color = p.ink)
        Text("See what's left to pay this month and what renews next.", style = Type.note, color = p.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        PrimaryButton("Add a subscription", onClick = onAdd)
        QuietButton("Try sample data", onClick = onSample)
    }
}
