package io.github.aarongunasingh.renewleaf.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.aarongunasingh.renewleaf.BuildConfig
import io.github.aarongunasingh.renewleaf.Data
import io.github.aarongunasingh.renewleaf.data.Account
import io.github.aarongunasingh.renewleaf.data.Appearance
import io.github.aarongunasingh.renewleaf.data.Settings
import io.github.aarongunasingh.renewleaf.data.Subscription
import io.github.aarongunasingh.renewleaf.domain.CURRENCIES
import io.github.aarongunasingh.renewleaf.domain.money

class SettingsActions(
    val update: ((Settings) -> Settings) -> Unit,
    val reminders: (Boolean) -> Unit, val appLock: (Boolean) -> Unit,
    val addAccount: () -> Unit, val editAccount: (Account) -> Unit, val include: (Account, Boolean) -> Unit, val deleteAccount: (Account) -> Unit,
    val import: () -> Unit, val hidden: () -> Unit, val licenses: () -> Unit,
    val loadSample: () -> Unit, val removeSample: () -> Unit, val deleteAll: () -> Unit,
)

@Composable
fun SettingsBody(settings: Settings, data: Data.Ready, actions: SettingsActions) {
    val p = LocalPalette.current
    var confirm by rememberSaveable { mutableStateOf(false) }
    SheetBody {
        GroupLabel("Accounts", trailing = if (data.accounts.isEmpty()) null else "${data.accounts.count { it.included }}/${data.accounts.size} in totals", modifier = Modifier.padding(top = 0.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            data.accounts.forEach { AccountCard(it, actions) }
            QuietButton("Add account", onClick = actions.addAccount)
        }

        GroupLabel("Spending")
        Panel {
            PanelRow("Time Period Calculation", Glyphs.Calendar)
            Hairline()
            Column(Modifier.padding(horizontal = 18.dp).padding(top = 14.dp, bottom = 18.dp)) {
                PeriodChoice("Weekly", settings.weeklyRolling, "Last 7 days", "Since the start of the week") { on -> actions.update { it.copy(weeklyRolling = on) } }
                PeriodChoice("Monthly", settings.monthlyRolling, "Last 30 days", "Since the 1st of the month", Modifier.padding(top = 18.dp)) { on -> actions.update { it.copy(monthlyRolling = on) } }
            }
        }

        GroupLabel("Preferences")
        Panel {
            ChoiceRow("Appearance", Glyphs.Moon, Appearance.entries, settings.appearance, { it.label }) { v -> actions.update { it.copy(appearance = v) } }
            Hairline()
            ChoiceRow("Currency", Glyphs.Coin, CURRENCIES.keys.toList(), settings.currency, { "$it  ${CURRENCIES[it]}" }) { v -> actions.update { it.copy(currency = v) } }
            Hairline()
            ToggleRow("Renewal reminders", settings.reminders, Glyphs.Bell, "A notification the morning before", actions.reminders)
            Hairline()
            ToggleRow("App lock", settings.appLock, Glyphs.Lock, "Ask for your fingerprint, face or PIN", actions.appLock)
        }

        GroupLabel("Data")
        Panel {
            PanelRow("Import from a bank file", Glyphs.File, onClick = actions.import)
            val hidden = data.subscriptions.count { it.hidden }
            if (hidden > 0) { Hairline(); PanelRow("Hidden subscriptions", Glyphs.Eye, onClick = actions.hidden) { Text("$hidden", style = Type.body, color = p.muted) } }
            Hairline()
            if (data.hasSample) PanelRow("Remove sample data", Glyphs.Sparkle, onClick = actions.removeSample)
            else PanelRow("Try sample data", Glyphs.Sparkle, "Adds examples you can remove later", onClick = actions.loadSample)
            if (!data.isEmpty) { Hairline(); PanelRow("Delete everything", Glyphs.Trash, color = p.danger, onClick = { confirm = true }) }
        }

        GroupLabel("About")
        Panel {
            PanelRow("Version") { Text(BuildConfig.VERSION_NAME, style = Type.body, color = p.muted) }
            Hairline()
            PanelRow("Licenses", onClick = actions.licenses) { GlyphIcon(Glyphs.Forward, p.chevron, 15.dp) }
        }
        Text("Your data stays on this phone. If phone backup is on, it keeps an encrypted copy.", Modifier.fillMaxWidth().padding(top = 16.dp), style = Type.note, color = p.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
    if (confirm) Confirm("Delete everything?", "All subscriptions, transactions and accounts on this phone will be deleted. This can't be undone.", "Delete everything", { confirm = false }, onConfirm = actions.deleteAll)
}

@Composable
private fun PeriodChoice(title: String, rolling: Boolean, rollingNote: String, fixedNote: String, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Column(modifier) {
        Text(title, style = Type.rowTitle, color = p.ink, modifier = Modifier.padding(bottom = 8.dp))
        Segmented(listOf(true, false), rolling, { if (it) "Rolling" else "Fixed" }, onSelect = onChange)
        Text(if (rolling) rollingNote else fixedNote, style = Type.note, color = p.muted, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun <T> ChoiceRow(title: String, glyph: Glyph, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        PanelRow(title, glyph, onClick = { open = true }) {
            Text(label(selected), style = Type.body, color = p.muted)
            GlyphIcon(Glyphs.Down, p.chevron, 13.dp)
        }
        Box(Modifier.align(Alignment.TopEnd)) {
            DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp), containerColor = p.card) {
                options.forEach { o ->
                    DropdownMenuItem(
                        { Text(label(o), style = Type.body, color = p.ink) }, { open = false; onSelect(o) },
                        leadingIcon = { if (o == selected) GlyphIcon(Glyphs.Check, p.ink, 13.dp, weight = .7f) else Box(Modifier.size(13.dp)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountCard(account: Account, actions: SettingsActions) {
    val p = LocalPalette.current
    var open by rememberSaveable(account.id) { mutableStateOf(false) }
    var deleting by rememberSaveable(account.id) { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    val tint = accountColors[account.color.coerceIn(accountColors.indices)]
    Panel {
        Row(
            Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { open = !open }
                .semantics(mergeDescendants = true) { stateDescription = if (open) "Expanded" else "Collapsed" }
                .heightIn(min = 66.dp).padding(horizontal = 18.dp, vertical = 10.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Box(Modifier.size(37.dp).background(tint.copy(alpha = .17f), CircleShape), Alignment.Center) { GlyphIcon(Glyphs.Card, tint, 18.dp) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(account.name, style = Type.rowTitle, color = p.ink)
                val detail = listOfNotNull(account.institution.ifEmpty { null }, account.last4.ifEmpty { null }?.let { "•••• $it" }).joinToString(" · ")
                if (detail.isNotEmpty() || !account.included) Text(if (account.included) detail else "Not in totals", style = Type.rowDetail, color = p.muted)
            }
            GlyphIcon(Glyphs.Down, p.chevron, 15.dp, Modifier.graphicsLayer { rotationZ = turn })
        }
        AnimatedVisibility(open) {
            Column {
                Hairline()
                ToggleRow("Include in totals", account.included) { actions.include(account, it) }
                Hairline()
                PanelRow("Edit account", onClick = { actions.editAccount(account) })
                Hairline()
                PanelRow("Delete account", color = p.danger, onClick = { deleting = true })
            }
        }
    }
    if (deleting) Confirm("Delete ${account.name}?", "The account and all of its transactions will be deleted. This can't be undone.", "Delete", { deleting = false }) { actions.deleteAccount(account) }
}

@Composable
fun HiddenSubscriptions(items: List<Subscription>, onShow: (Subscription) -> Unit) {
    val p = LocalPalette.current
    val currency = LocalCurrency.current
    SheetBody {
        if (items.isEmpty()) Text("Nothing is hidden.", Modifier.fillMaxWidth().padding(vertical = 40.dp), style = Type.body, color = p.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        else Panel {
            items.forEachIndexed { i, s ->
                if (i > 0) Hairline()
                PanelRow(s.name, detail = "${money(s.amountCents, currency)} a ${s.cadence.per}") {
                    Box(Modifier.pressable("Show ${s.name}") { onShow(s) }.heightIn(min = 44.dp).padding(horizontal = 8.dp), Alignment.Center) { Text("Show", style = Type.chip, color = p.ink) }
                }
            }
        }
    }
}

@Composable
fun Licenses() {
    val p = LocalPalette.current
    SheetBody {
        listOf(
            "Open Runde" to "Rounded typeface by Laurids Kern, based on Inter. SIL Open Font License 1.1.",
            "Inter" to "Typeface by The Inter Project Authors. SIL Open Font License 1.1.",
            "Simple Icons" to "Brand glyphs, CC0 1.0. The names and logos belong to their owners and are shown only to identify each service.",
            "AndroidX and Kotlin" to "Apache License 2.0.",
        ).forEach { (name, text) ->
            Text(name, style = Type.rowTitle, color = p.ink, modifier = Modifier.padding(top = 14.dp))
            Text(text, style = Type.note, color = p.muted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
