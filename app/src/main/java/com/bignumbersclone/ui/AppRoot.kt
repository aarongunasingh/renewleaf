package com.bignumbersclone.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bignumbersclone.Data
import com.bignumbersclone.MainViewModel
import com.bignumbersclone.data.Account
import com.bignumbersclone.data.Subscription
import com.bignumbersclone.data.Transaction
import com.bignumbersclone.domain.Charge
import com.bignumbersclone.domain.Period
import com.bignumbersclone.domain.SpendingRules
import com.bignumbersclone.domain.charges
import com.bignumbersclone.domain.findRepeating
import com.bignumbersclone.domain.renewals
import com.bignumbersclone.domain.spendingTotals
import com.bignumbersclone.notify.Reminders
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Tab { SPENDING, SUBSCRIPTIONS }

/** Sheets are kept as a stack so an editor can open over the list it came from. */
private sealed interface Screen {
    data class EditSubscription(val item: Subscription?) : Screen
    data class ChargeInfo(val charge: Charge) : Screen
    data class DayInfo(val charges: List<Charge>) : Screen
    data class Transactions(val period: Period) : Screen
    data class EditTransaction(val item: Transaction?) : Screen
    data class EditAccount(val item: Account?) : Screen
    data object Import : Screen
    data object Settings : Screen
    data object Hidden : Screen
    data object Licenses : Screen
}

@Composable
fun AppRoot(model: MainViewModel, onAppLock: (Boolean) -> Unit) {
    val data by model.data.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    Box(Modifier.fillMaxSize().background(p.background)) {
        when (val d = data) {
            // The database opens in a few frames, so a skeleton here would only flash.
            Data.Loading -> Unit
            Data.Failed -> Problem(model::retry)
            is Data.Ready -> Main(d, model, onAppLock)
        }
        Messages(model)
    }
}

@Composable
private fun Main(data: Data.Ready, model: MainViewModel, onAppLock: (Boolean) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings by model.settings.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.SUBSCRIPTIONS) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(data.today).toString()) }
    val month = YearMonth.parse(monthText)
    val screens = remember { mutableStateListOf<Screen>() }
    val arrivals = remember { Arrivals() }
    var greeted by rememberSaveable { mutableStateOf(false) }
    val firstDay = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    val tick = { view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); Unit }

    fun open(s: Screen) { screens.add(s) }
    fun closeTop() { screens.removeLastOrNull() }

    /** Icons land on every date in the month: once per launch, and again when sample data is added. */
    LaunchedEffect(data.subscriptions.isEmpty()) {
        if (!greeted && data.subscriptions.isNotEmpty()) {
            greeted = true
            val dates = charges(data.subscriptions, emptyList(), month.atDay(1), month.atEndOfMonth(), data.today).map { it.date }.distinct()
            arrivals.play(dates, tick)
        } else if (data.subscriptions.isEmpty()) greeted = false
    }

    var importInto by rememberSaveable { mutableStateOf<Long?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) model.import(uri, importInto) }
    var explain by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) model.setReminders(true) else explain = true }

    Crossfade(tab, animationSpec = tween(180), label = "tab") { t ->
        when (t) {
            Tab.SUBSCRIPTIONS -> SubscriptionsScreen(
                data, month, settings.sortByPrice, firstDay, arrivals, onMonth = { monthText = it.toString() },
                onSort = { v -> model.update { it.copy(sortByPrice = v) } },
                onCharges = { if (it.size == 1) open(Screen.ChargeInfo(it[0])) else open(Screen.DayInfo(it)) },
                onAdd = { open(Screen.EditSubscription(null)) }, onSample = model::loadSample,
            )
            Tab.SPENDING -> {
                val totals = remember(data, settings) { spendingTotals(data.subscriptions, data.transactions, data.accounts, data.today, SpendingRules(settings.weeklyRolling, settings.monthlyRolling, firstDay)) }
                SpendingScreen(data, totals, { open(Screen.Transactions(it)) }, { open(Screen.EditTransaction(null)) }, model::loadSample, { open(Screen.Import) })
            }
        }
    }
    TabBar(tab, { tab = it }, { open(Screen.Settings) })

    screens.toList().forEach { screen ->
        androidx.compose.runtime.key(screen) {
            val dismiss: () -> Unit = { screens.remove(screen) }
            when (screen) {
                is Screen.EditSubscription -> Sheet(if (screen.item == null) "Add Subscription" else "Edit Subscription", dismiss) { close ->
                    val found = remember(data) { if (screen.item == null) findRepeating(data.transactions, data.subscriptions, data.today) else emptyList() }
                    SubscriptionEditor(screen.item, data.today, found, onSave = { sub ->
                        model.save(sub)
                        close()
                        // Go to the month where the change shows, then let a new icon fly to its date.
                        val next = sub.renewals(month.atDay(1), month.atEndOfMonth()).firstOrNull()
                        if (next == null) monthText = YearMonth.from(sub.anchor).toString()
                        else if (screen.item == null && data.subscriptions.isNotEmpty()) scope.launch { delay(350); arrivals.play(listOf(next), tick) }
                    }, onDelete = { model.delete(screen.item!!); close() })
                }
                is Screen.ChargeInfo -> Sheet(screen.charge.subscription.name, dismiss) { close ->
                    ChargeDetail(screen.charge, data.today, data.accounts, onEdit = { close(); open(Screen.EditSubscription(screen.charge.subscription)) }, onHide = { model.setHidden(screen.charge.subscription, true); close() })
                }
                is Screen.DayInfo -> Sheet(friendlyDate(screen.charges[0].date, data.today), dismiss) { close ->
                    SheetBody { screen.charges.forEach { c -> ChargeRow(c, data.today) { close(); open(Screen.ChargeInfo(c)) } } }
                }
                is Screen.Transactions -> Sheet("${screen.period.adjective} Transactions", dismiss, full = true) {
                    val totals = remember(data, settings) { spendingTotals(data.subscriptions, data.transactions, data.accounts, data.today, SpendingRules(settings.weeklyRolling, settings.monthlyRolling, firstDay)) }
                    var deleting by remember { mutableStateOf<Transaction?>(null) }
                    TransactionList(totals.first { it.period == screen.period }, data.today, model::setHidden, { open(Screen.EditTransaction(it)) }, { deleting = it })
                    deleting?.let { t -> Confirm("Delete this transaction?", "${t.merchant} will be removed from your totals. This can't be undone.", "Delete", { deleting = null }) { model.delete(t) } }
                }
                is Screen.EditTransaction -> Sheet(if (screen.item == null) "Add Transaction" else "Edit Transaction", dismiss) { close ->
                    TransactionEditor(screen.item, data.today, data.accounts, onImport = { close(); open(Screen.Import) }, onSave = { model.save(it); close() })
                }
                is Screen.EditAccount -> Sheet(if (screen.item == null) "Add Account" else "Edit Account", dismiss) { close -> AccountEditor(screen.item) { model.save(it); close() } }
                Screen.Import -> Sheet("Import Transactions", dismiss) { close ->
                    ImportOptions(data.accounts) { account -> importInto = account; picker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")); close() }
                }
                Screen.Settings -> Sheet("Settings", dismiss, full = true) {
                    SettingsBody(settings, data, SettingsActions(
                        update = model::update,
                        reminders = { on ->
                            when {
                                !on || Reminders.allowed(context) -> model.setReminders(on)
                                Build.VERSION.SDK_INT >= 33 -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else -> explain = true
                            }
                        },
                        appLock = onAppLock,
                        addAccount = { open(Screen.EditAccount(null)) }, editAccount = { open(Screen.EditAccount(it)) }, saveAccount = model::save, deleteAccount = model::delete,
                        import = { open(Screen.Import) }, hidden = { open(Screen.Hidden) }, licenses = { open(Screen.Licenses) },
                        loadSample = model::loadSample, removeSample = model::removeSample, deleteAll = model::deleteEverything,
                    ))
                }
                Screen.Hidden -> Sheet("Hidden Subscriptions", dismiss) { HiddenSubscriptions(data.subscriptions.filter { it.hidden }) { model.setHidden(it, false) } }
                Screen.Licenses -> Sheet("Licenses", dismiss) { Licenses() }
            }
        }
    }

    if (explain) Confirm(
        "Notifications are off", "To get renewal reminders, allow notifications for Big Numbers in your phone's settings.", "Open settings", { explain = false },
    ) { context.startActivity(Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName)) }
}

/** Two-tab pill centred on screen with the round settings button beside it. */
@Composable
private fun TabBar(tab: Tab, onTab: (Tab) -> Unit, onSettings: () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val bottom = maxOf(WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() + 4.dp, 21.5.dp)
    Box(Modifier.fillMaxSize().padding(bottom = bottom), Alignment.BottomCenter) {
        Box(Modifier.size(183.dp, 60.dp).glass(CircleShape, p.glass.copy(alpha = .86f)).padding(4.dp)) {
            val x by animateDpAsState(if (tab == Tab.SPENDING) 0.dp else 84.4.dp, spring(dampingRatio = .78f, stiffness = 420f), label = "tab")
            Box(Modifier.offset(x = x).size(90.6.dp, 52.dp).background(p.selected.copy(alpha = .8f), CircleShape))
            Row(Modifier.selectableGroup()) {
                TabItem(Glyphs.Card, 29.dp, "Spending", tab == Tab.SPENDING) { if (tab != Tab.SPENDING) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); onTab(Tab.SPENDING) }
                TabItem(Glyphs.Calendar, 27.dp, "Subscriptions", tab == Tab.SUBSCRIPTIONS) { if (tab != Tab.SUBSCRIPTIONS) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); onTab(Tab.SUBSCRIPTIONS) }
            }
        }
        // Half the pill, the gap, then half of itself.
        Box(Modifier.offset(x = (91.5 + 8.7 + 30).dp).size(60.dp).pressable("Settings", onClick = onSettings).glass(CircleShape, p.glass.copy(alpha = .86f)), Alignment.Center) {
            GlyphIcon(Glyphs.Gear, p.title, 26.dp)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TabItem(glyph: Glyph, size: Dp, label: String, selected: Boolean, onClick: () -> Unit) = Box(
    Modifier.weight(1f).fillMaxSize().selectable(selected, role = Role.Tab, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
        .semantics { contentDescription = label }, Alignment.Center,
) { GlyphIcon(glyph, LocalPalette.current.title.copy(alpha = if (selected) .8f else 1f), size) }

@Composable
private fun Problem(onRetry: () -> Unit) = Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Text("Couldn't open your data", style = Type.section, color = LocalPalette.current.ink)
    Text("Nothing has been deleted. Try again, and restart your phone if it keeps happening.", style = Type.note, color = LocalPalette.current.muted, textAlign = TextAlign.Center)
    PrimaryButton("Try again", Modifier.widthIn(max = 260.dp), onClick = onRetry)
}

/** Short results such as "Added 42 transactions." slide in under the status bar. */
@Composable
private fun Messages(model: MainViewModel) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { model.messages.collect { text = it; visible = true; delay(3200); visible = false; delay(250) } }
    Box(Modifier.fillMaxWidth().padding(WindowInsets.safeDrawing.asPaddingValues()).padding(horizontal = 24.dp), Alignment.TopCenter) {
        AnimatedVisibility(visible, enter = slideInVertically { -it * 2 } + fadeIn(), exit = slideOutVertically { -it * 2 } + fadeOut()) {
            Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }.glass(RoundedCornerShape(22.dp)).padding(horizontal = 18.dp, vertical = 12.dp), style = Type.note, color = p.ink, textAlign = TextAlign.Center)
        }
    }
}
