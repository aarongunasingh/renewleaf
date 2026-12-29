package io.github.aarongunasingh.renewleaf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.aarongunasingh.renewleaf.data.Account
import io.github.aarongunasingh.renewleaf.data.Cadence
import io.github.aarongunasingh.renewleaf.data.Subscription
import io.github.aarongunasingh.renewleaf.data.Transaction
import io.github.aarongunasingh.renewleaf.domain.Charge
import io.github.aarongunasingh.renewleaf.domain.Suggestion
import io.github.aarongunasingh.renewleaf.domain.centsPart
import io.github.aarongunasingh.renewleaf.domain.money
import io.github.aarongunasingh.renewleaf.domain.nextRenewal
import io.github.aarongunasingh.renewleaf.domain.parseTypedAmount
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val moneyKeys = KeyboardOptions(keyboardType = KeyboardType.Decimal)
private val nameKeys = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
private fun typed(cents: Long?) = cents?.let { "${it / 100}.${centsPart(it)}" }.orEmpty()

val accountColors = listOf(0xFFD0783E, 0xFF7E5A9B, 0xFF4B5AA8, 0xFF3D8B64, 0xFFB4574A, 0xFF5B7F8C).map { androidx.compose.ui.graphics.Color(it) }

@Composable
fun Confirm(title: String, text: String, action: String, onDismiss: () -> Unit, destructive: Boolean = true, onConfirm: () -> Unit) {
    val p = LocalPalette.current
    AlertDialog(
        onDismiss, containerColor = p.card, shape = RoundedCornerShape(28.dp),
        title = { Text(title, style = Type.month, color = p.ink) }, text = { Text(text, Modifier.verticalScroll(rememberScrollState()), style = Type.body, color = p.muted) },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(action, style = Type.button, color = if (destructive) p.danger else p.ink) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", style = Type.button, color = p.ink) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, date: LocalDate, latest: LocalDate? = null, onChange: (LocalDate) -> Unit) {
    val p = LocalPalette.current
    var picking by rememberSaveable { mutableStateOf(false) }
    val shown = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Text(label, style = Type.label, color = p.muted, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).pressable("$label, $shown", scale = .985f) { picking = true }
                .glass(RoundedCornerShape(16.dp), elevated = false).padding(horizontal = 16.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            Text(shown, style = Type.body, color = p.ink)
            GlyphIcon(Glyphs.Calendar, p.chevron, 18.dp)
        }
    }
    if (picking) {
        fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            date.millis(),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = latest == null || utcTimeMillis <= latest.millis()
            },
        )
        DatePickerDialog(
            { picking = false }, colors = DatePickerDefaults.colors(containerColor = p.card),
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    picking = false
                }) { Text("Done", style = Type.button, color = p.ink) }
            },
            dismissButton = { TextButton({ picking = false }) { Text("Cancel", style = Type.button, color = p.ink) } },
        ) { DatePicker(state, Modifier.verticalScroll(rememberScrollState()), colors = DatePickerDefaults.colors(containerColor = p.card)) }
    }
}

@Composable
fun SubscriptionEditor(existing: Subscription?, today: LocalDate, suggestions: List<Suggestion>, onSave: (Subscription) -> Unit, onDelete: () -> Unit) {
    val p = LocalPalette.current
    val brands = LocalBrands.current
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var price by rememberSaveable { mutableStateOf(typed(existing?.amountCents)) }
    var cadence by rememberSaveable { mutableStateOf(existing?.cadence ?: Cadence.MONTHLY) }
    var day by rememberSaveable { mutableLongStateOf((existing?.anchor ?: today).toEpochDay()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val cents = parseTypedAmount(price)
    val brand = brands.forName(name)

    SheetBody {
        if (existing == null && suggestions.isNotEmpty() && name.isEmpty()) {
            GroupLabel("Found in your transactions", modifier = Modifier.padding(bottom = 0.dp))
            Panel {
                suggestions.take(5).forEachIndexed { i, s ->
                    if (i > 0) Hairline()
                    // Statement text often runs on into a city name, so the first word alone is worth a try.
                    val known = brands.forName(s.merchant) ?: brands.forName(s.merchant.substringBefore(' '))
                    val title = known?.name ?: s.merchant
                    PanelRow(title, detail = "${money(s.amountCents, LocalCurrency.current)} ${s.cadence.label.lowercase()}, seen ${s.count} times", onClick = {
                        onSave(Subscription(name = title, brand = known?.key, amountCents = s.amountCents, cadence = s.cadence, anchor = s.lastCharge))
                    }) { GlyphIcon(Glyphs.Plus, p.chevron, 18.dp) }
                }
            }
        }
        Field("Name", name, { name = it.take(40) }, placeholder = "Netflix", keyboard = nameKeys, problem = if (tried && name.isBlank()) "Enter a name." else null)
        val matches = if (brand != null) emptyList() else brands.search(name).take(8)
        if (matches.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                matches.forEach { b ->
                    Row(
                        Modifier.pressable(null) { name = b.name }.glass(CircleShape, elevated = false).heightIn(min = 44.dp).padding(start = 8.dp, end = 14.dp),
                        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                    ) {
                        BrandTile(Subscription(name = b.name, brand = b.key, amountCents = 0, anchor = today), 28.dp)
                        Text(b.name, style = Type.chip, color = p.ink)
                    }
                }
            }
        }
        Field("Price", price, { price = it.take(12) }, placeholder = "0.00", prefix = LocalCurrency.current, keyboard = moneyKeys, problem = if (tried && cents == null) "Enter a price, like 9.99." else null)
        Text("Repeats", style = Type.label, color = p.muted, modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp))
        Segmented(Cadence.entries, cadence, { it.label }) { cadence = it }
        DateField(if (existing == null) "First charge" else "Billed from", LocalDate.ofEpochDay(day)) { day = it.toEpochDay() }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(if (existing == null) "Add subscription" else "Save changes") {
            tried = true
            if (name.isNotBlank() && cents != null) {
                onSave((existing ?: Subscription(name = "", amountCents = 0, anchor = today)).copy(name = name.trim(), brand = brand?.key, amountCents = cents, cadence = cadence, anchor = LocalDate.ofEpochDay(day)))
            }
        }
        if (existing != null) {
            Spacer(Modifier.height(10.dp))
            QuietButton("Delete subscription", color = p.danger) { deleting = true }
        }
    }
    if (deleting) Confirm("Delete ${existing?.name}?", "It will be removed from every month, past and future. This can't be undone.", "Delete", { deleting = false }, onConfirm = onDelete)
}

/** What a tap on a renewal shows: the charge, where the figure came from, and what can be done about it. */
@Composable
fun ChargeDetail(charge: Charge, today: LocalDate, accounts: List<Account>, onEdit: () -> Unit, onHide: () -> Unit) {
    val p = LocalPalette.current
    val currency = LocalCurrency.current
    val sub = charge.subscription
    val long = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
    SheetBody {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            BrandTile(sub, 64.dp)
            Spacer(Modifier.height(4.dp))
            BigAmount(charge.amountCents, Modifier.padding(horizontal = 12.dp))
            val date = friendlyDate(charge.date, today)
            val near = charge.date.toEpochDay() - today.toEpochDay() in -1..1 // "today", not a weekday name
            Text((if (charge.paid) "Paid " else "Due ") + if (near) date.replaceFirstChar { it.lowercase() } else date, style = Type.subtitle, color = p.subtitle)
        }
        Panel {
            PanelRow("Repeats") { Text(sub.cadence.label, style = Type.body, color = p.muted) }
            Hairline()
            PanelRow("Next renewal") { Text(sub.nextRenewal(if (charge.paid) maxOf(today, charge.date.plusDays(1)) else today).format(long), Modifier.weight(1.4f), style = Type.body, color = p.muted, textAlign = TextAlign.End) }
        }
        val t = charge.transaction
        GroupLabel(if (t != null) "Bank transaction" else "Estimate")
        Panel {
            if (t != null) {
                PanelRow(t.merchant, detail = listOfNotNull(accounts.firstOrNull { it.id == t.accountId }?.name, t.date.format(long)).joinToString(" · ")) { Text(money(t.amountCents, currency), style = Type.body, color = p.ink) }
            } else {
                PanelRow("No matching transaction", detail = if (charge.paid) "Counted as paid because the date has passed." else "The date and price come from the subscription.")
            }
        }
        Spacer(Modifier.height(22.dp))
        PrimaryButton("Edit subscription", onClick = onEdit)
        Spacer(Modifier.height(10.dp))
        QuietButton("Hide from calendar", onClick = onHide)
        Text("You can bring it back from Settings.", Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), style = Type.note, color = p.muted, textAlign = TextAlign.Center)
    }
}

/** The account new rows go to unless another is picked. Never a sample one: those are there to be removed. */
private fun List<Account>.usual(): Long? = firstOrNull { !it.sample }?.id

@Composable
private fun AccountPicker(accounts: List<Account>, selected: Long?, onSelect: (Long?) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Text("Account", style = Type.label, color = p.muted, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            (accounts.map { it.id to it.name } + (null to "Cash")).forEach { (id, name) ->
                val on = id == selected
                Box(
                    Modifier.selectable(on, role = Role.RadioButton) { onSelect(id) }.glass(CircleShape, if (on) p.ink else p.glass, elevated = false).heightIn(min = 44.dp).padding(horizontal = 16.dp),
                    Alignment.Center,
                ) { Text(name, style = Type.chip, color = if (on) p.card else p.ink) }
            }
        }
    }
}

@Composable
fun TransactionEditor(existing: Transaction?, today: LocalDate, accounts: List<Account>, onImport: () -> Unit, onSave: (Transaction) -> Unit) {
    var merchant by rememberSaveable { mutableStateOf(existing?.merchant.orEmpty()) }
    var price by rememberSaveable { mutableStateOf(typed(existing?.amountCents)) }
    var day by rememberSaveable { mutableLongStateOf((existing?.date ?: today).toEpochDay()) }
    var account by rememberSaveable { mutableStateOf(if (existing != null) existing.accountId else accounts.usual()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val cents = parseTypedAmount(price)
    SheetBody {
        Field("Merchant", merchant, { merchant = it.take(80) }, placeholder = "Trader Joe's", keyboard = nameKeys, problem = if (tried && merchant.isBlank()) "Enter a merchant." else null)
        Field("Amount", price, { price = it.take(12) }, placeholder = "0.00", prefix = LocalCurrency.current, keyboard = moneyKeys, problem = if (tried && cents == null) "Enter an amount, like 12.50." else null)
        DateField("Date", LocalDate.ofEpochDay(day), latest = today) { day = it.toEpochDay() }
        AccountPicker(accounts, account) { account = it }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(if (existing == null) "Add transaction" else "Save changes") {
            tried = true
            if (merchant.isNotBlank() && cents != null) {
                onSave((existing ?: Transaction(merchant = "", amountCents = 0, date = today)).copy(merchant = merchant.trim(), amountCents = cents, date = LocalDate.ofEpochDay(day), accountId = account))
            }
        }
        if (existing == null) {
            Spacer(Modifier.height(10.dp))
            QuietButton("Import from a bank file", onClick = onImport)
        }
    }
}

@Composable
fun ImportOptions(accounts: List<Account>, onChoose: (Long?) -> Unit) {
    val p = LocalPalette.current
    var account by rememberSaveable { mutableStateOf(accounts.usual()) }
    SheetBody {
        Text(
            "Download your transactions as a CSV file from your bank's website, then choose it here. The file is read on this phone and is not uploaded anywhere. Importing the same file twice won't add duplicates.",
            style = Type.note, color = p.muted, modifier = Modifier.padding(horizontal = 4.dp),
        )
        AccountPicker(accounts, account) { account = it }
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Choose a CSV file") { onChoose(account) }
    }
}

@Composable
fun AccountEditor(existing: Account?, onSave: (Account) -> Unit) {
    val p = LocalPalette.current
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var bank by rememberSaveable { mutableStateOf(existing?.institution.orEmpty()) }
    var last4 by rememberSaveable { mutableStateOf(existing?.last4.orEmpty()) }
    var color by rememberSaveable { mutableIntStateOf(existing?.color ?: 0) }
    var tried by rememberSaveable { mutableStateOf(false) }
    SheetBody {
        Field("Name", name, { name = it.take(40) }, placeholder = "Everyday Checking", keyboard = nameKeys, problem = if (tried && name.isBlank()) "Enter a name." else null)
        Field("Bank (optional)", bank, { bank = it.take(40) }, placeholder = "Chase", keyboard = nameKeys)
        Field("Last 4 digits (optional)", last4, { last4 = it.filter(Char::isDigit).take(4) }, placeholder = "1234", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
        Text("Color", style = Type.label, color = p.muted, modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            accountColors.forEachIndexed { i, c ->
                Box(
                    Modifier.size(48.dp).selectable(i == color, role = Role.RadioButton) { color = i }.semantics { contentDescription = "Color ${i + 1}" }
                        .then(if (i == color) Modifier.border(2.dp, c, CircleShape) else Modifier).padding(6.dp).background(c, CircleShape),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(if (existing == null) "Add account" else "Save changes") {
            tried = true
            if (name.isNotBlank()) onSave((existing ?: Account(name = "")).copy(name = name.trim(), institution = bank.trim(), last4 = last4, color = color))
        }
    }
}
