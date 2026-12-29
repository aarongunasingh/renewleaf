package io.github.aarongunasingh.renewleaf.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aarongunasingh.renewleaf.Data
import io.github.aarongunasingh.renewleaf.data.Transaction
import io.github.aarongunasingh.renewleaf.domain.Period
import io.github.aarongunasingh.renewleaf.domain.PeriodTotal
import io.github.aarongunasingh.renewleaf.domain.Spend
import io.github.aarongunasingh.renewleaf.domain.money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@Composable
fun SpendingScreen(data: Data.Ready, totals: List<PeriodTotal>, onPeriod: (Period) -> Unit, onAdd: () -> Unit, onSample: () -> Unit, onImport: () -> Unit) {
    val p = LocalPalette.current
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        EdgeBlur(top = insets.calculateTopPadding() + BAR_HEIGHT + 16.dp, bottom = insets.calculateBottomPadding() + 104.dp, scrolled = { scroll.value > 0 }) {
            Box(Modifier.fillMaxSize().background(p.background).verticalScroll(scroll), Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 27.dp)) {
                    Spacer(Modifier.height(insets.calculateTopPadding() + BAR_HEIGHT + 14.dp))
                    totals.forEachIndexed { i, total ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 14.dp).height(0.7.dp).background(p.hairline))
                        PeriodBlock(total, listOf(p.ink, p.ink2, p.ink3)[i]) { onPeriod(total.period) }
                    }
                    if (data.transactions.isEmpty()) NoTransactions(onAdd, onImport, if (data.isEmpty) onSample else null)
                    Spacer(Modifier.height(insets.calculateBottomPadding() + 110.dp))
                }
            }
        }
        TitleBar("Spending", onAdd, "Add transaction", Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun PeriodBlock(total: PeriodTotal, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val p = LocalPalette.current
    val currency = LocalCurrency.current
    val change = total.changePercent
    val spoken = buildString {
        append("${total.period.label}, ${money(total.totalCents, currency)}")
        if (change != null) append(", ${if (change > 0) "up $change percent" else if (change < 0) "down ${-change} percent" else "no change"} on the ${total.period.label.lowercase()} before")
    }
    Column(
        Modifier.fillMaxWidth().pressable(null, scale = .985f, onClick = onClick).clearAndSetSemantics {
            contentDescription = spoken
            role = Role.Button
            onClick(label = "Show transactions") { onClick(); true }
        },
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(total.period.label, style = Type.button.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, fontSize = 16.5.sp), color = p.ink2)
                GlyphIcon(Glyphs.Forward, p.chevron, 14.dp, weight = 1.1f)
            }
            if (change != null && change != 0) {
                Row(
                    Modifier.background(if (change > 0) p.upBg else p.downBg, CircleShape).heightIn(min = 25.dp).padding(horizontal = 9.dp),
                    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                ) {
                    GlyphIcon(if (change > 0) Glyphs.ArrowUp else Glyphs.ArrowDown, if (change > 0) p.up else p.down, 12.dp)
                    Text("${abs(change)}%", style = Type.chip, color = if (change > 0) p.up else p.down)
                }
            }
        }
        BigAmount(total.totalCents, showCents = false, centered = false, color = color)
    }
}

@Composable
private fun NoTransactions(onAdd: () -> Unit, onImport: () -> Unit, onSample: (() -> Unit)?) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 30.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Text("Add a purchase, or import a CSV file downloaded from your bank.", style = Type.note, color = p.muted, textAlign = TextAlign.Center)
        PrimaryButton("Import from a bank file", onClick = onImport)
        QuietButton("Add a transaction", onClick = onAdd)
        if (onSample != null) QuietButton("Try sample data", onClick = onSample)
    }
}

private fun groupLabel(date: LocalDate, today: LocalDate) = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
}

/** Everything behind one of the three totals, newest first. Tap a row for its actions. */
@Composable
fun TransactionList(total: PeriodTotal, today: LocalDate, onHide: (Transaction, Boolean) -> Unit, onEdit: (Transaction) -> Unit, onDelete: (Transaction) -> Unit) {
    val p = LocalPalette.current
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    val groups = remember(total) { total.items.groupBy { it.date } }
    if (groups.isEmpty()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 260.dp), Alignment.Center) { Text("Nothing spent in this period.", style = Type.body, color = p.muted) }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 19.dp, end = 19.dp, bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        groups.forEach { (date, items) ->
            item(key = date.toEpochDay()) {
                Text(groupLabel(date, today).uppercase(), Modifier.padding(start = 4.dp, top = 14.dp).semantics { heading() }.animateItem(), style = Type.label, color = p.muted)
            }
            items(items, key = { it.transaction?.let { t -> "t${t.id}" } ?: "s${it.subscription?.id}-${it.date}" }) { spend ->
                val t = spend.transaction
                SpendCard(
                    spend, open = t != null && t.id == open, modifier = Modifier.animateItem(),
                    onClick = if (t == null) null else ({ open = if (open == t.id) null else t.id }),
                    onHide = { t?.let { onHide(it, !it.hidden) } }, onEdit = { t?.let(onEdit) }, onDelete = { t?.let(onDelete) },
                )
            }
        }
    }
}

@Composable
private fun SpendCard(spend: Spend, open: Boolean, modifier: Modifier, onClick: (() -> Unit)?, onHide: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val p = LocalPalette.current
    val hidden = spend.transaction?.hidden == true
    val shape = RoundedCornerShape(19.dp)
    val strike = if (hidden) TextDecoration.LineThrough else null
    Column(modifier.fillMaxWidth().glass(shape, elevated = false)) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = if (open) "Close actions" else "Show actions", onClick = onClick) else Modifier)
                .semantics(mergeDescendants = true) { if (onClick != null) stateDescription = if (open) "Expanded" else "Collapsed" }
                .heightIn(min = 70.dp).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp), Arrangement.spacedBy(3.dp)) {
                Text(spend.merchant, style = Type.rowTitle, color = if (hidden) p.muted else p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (hidden) "Hidden from totals" else spend.source, style = Type.rowDetail, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(money(spend.amountCents, LocalCurrency.current), style = Type.price.copy(fontSize = 15.5.sp, textDecoration = strike), color = if (hidden) p.muted else p.ink)
                Text(spend.date.format(DateTimeFormatter.ofPattern("MMM d")), style = Type.rowDetail, color = p.muted)
            }
        }
        AnimatedVisibility(open) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                CardAction(if (hidden) "Show" else "Hide", p.ink, onHide)
                CardAction("Edit", p.ink, onEdit)
                CardAction("Delete", p.danger, onDelete)
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.CardAction(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) = Box(
    Modifier.weight(1f).heightIn(min = 44.dp).pressable(null, onClick = onClick).background(LocalPalette.current.selected.copy(alpha = .7f), CircleShape), Alignment.Center,
) { Text(text, style = Type.chip, color = color) }
