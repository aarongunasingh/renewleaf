package io.github.aarongunasingh.renewleaf.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings as SystemSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aarongunasingh.renewleaf.Data
import io.github.aarongunasingh.renewleaf.MainViewModel
import io.github.aarongunasingh.renewleaf.data.Transaction
import io.github.aarongunasingh.renewleaf.domain.Period
import io.github.aarongunasingh.renewleaf.domain.SpendingRules
import io.github.aarongunasingh.renewleaf.domain.charges
import io.github.aarongunasingh.renewleaf.domain.findRepeating
import io.github.aarongunasingh.renewleaf.domain.monthSummary
import io.github.aarongunasingh.renewleaf.domain.nextRenewal
import io.github.aarongunasingh.renewleaf.domain.renewals
import io.github.aarongunasingh.renewleaf.domain.spendingTotals
import io.github.aarongunasingh.renewleaf.notify.Reminders
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Tab { SPENDING, SUBSCRIPTIONS }

private enum class Kind { EDIT_SUBSCRIPTION, CHARGE, DAY, TRANSACTIONS, EDIT_TRANSACTION, EDIT_ACCOUNT, IMPORT, SETTINGS, HIDDEN, LICENSES }

/**
 * An open sheet. It names what it shows by [id] (a row, or a [Period]) and [day], and looks it up each time it is drawn,
 * so it is never out of date and can be restored after Android has closed the app.
 */
private data class Screen(val kind: Kind, val id: Long? = null, val day: Long? = null) {
    /** The same text every time the app runs. Saved forms are found again by it. */
    val key get() = "${kind.name},${id ?: ""},${day ?: ""}"
}

private val screenSaver = listSaver<SnapshotStateList<Screen>, String>(
    save = { open -> open.map { it.key } },
    restore = { saved -> saved.map { it.split(',') }.map { (kind, id, day) -> Screen(Kind.valueOf(kind), id.toLongOrNull(), day.toLongOrNull()) }.toMutableStateList() },
)

/** The current [value], or the last one while the sheet of something just deleted or hidden slides away. */
@Composable
private fun <T : Any> latest(value: T?): T? {
    val last = remember { mutableStateOf(value) }
    if (value != null) last.value = value
    return value ?: last.value
}

@Composable
fun AppRoot(model: MainViewModel, onAppLock: (Boolean) -> Unit) {
    val data by model.data.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    val context = LocalContext.current
    // Toasts sit above open sheets, which are windows of their own, and TalkBack reads them out.
    LaunchedEffect(Unit) { model.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() } }
    Box(Modifier.fillMaxSize().background(p.background)) {
        when (val d = data) {
            // The database opens in a few frames, so a skeleton here would only flash.
            Data.Loading -> Unit
            Data.Failed -> Problem(model::retry)
            is Data.Ready -> Main(d, model, onAppLock)
        }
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
    val screens = rememberSaveable(saver = screenSaver) { mutableStateListOf() }
    val arrivals = remember { Arrivals() }
    var greeted by rememberSaveable { mutableStateOf(false) }
    val firstDay = WeekFields.of(LocalConfiguration.current.locales[0]).firstDayOfWeek
    val tick = { view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); Unit }

    // A quick double tap asks for the same sheet twice.
    fun open(kind: Kind, id: Long? = null, day: Long? = null) { Screen(kind, id, day).let { if (it !in screens) screens.add(it) } }

    /** Someone looking at the current month still is after the 1st, or after days away from the app. */
    var current by rememberSaveable { mutableStateOf(monthText) }
    LaunchedEffect(data.today) {
        val now = YearMonth.from(data.today).toString()
        if (monthText == current) monthText = now
        current = now
    }

    /** Icons land on every date in the month: once per launch, and again when sample data is added. */
    LaunchedEffect(data.subscriptions.isEmpty()) {
        if (!greeted && data.subscriptions.isNotEmpty()) {
            greeted = true
            val dates = charges(data.subscriptions, emptyList(), month.atDay(1), month.atEndOfMonth(), data.today).map { it.date }.distinct()
            arrivals.play(dates, tick)
        } else if (data.subscriptions.isEmpty()) greeted = false
    }

    var importInto by rememberSaveable { mutableStateOf<Long?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) model.read(uri, importInto) }
    var explain by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted && Reminders.allowed(context)) model.setReminders(true) else explain = true }
    // Notifications can be blocked in the phone's settings at any time, and the switch must not claim otherwise.
    var allowed by remember { mutableStateOf(Reminders.allowed(context)) }
    LifecycleResumeEffect(Unit) { allowed = Reminders.allowed(context); onPauseOrDispose {} }
    val found by model.found.collectAsStateWithLifecycle()
    val rules = SpendingRules(settings.weeklyRolling, settings.monthlyRolling, firstDay)

    Crossfade(tab, animationSpec = tween(180), label = "tab") { t ->
        when (t) {
            Tab.SUBSCRIPTIONS -> SubscriptionsScreen(
                data, month, settings.sortByPrice, firstDay, arrivals, onMonth = { monthText = it.toString() },
                onSort = { v -> model.update { it.copy(sortByPrice = v) } },
                onCharges = { if (it.size == 1) open(Kind.CHARGE, it[0].subscription.id, it[0].date.toEpochDay()) else open(Kind.DAY, day = it[0].date.toEpochDay()) },
                onAdd = { open(Kind.EDIT_SUBSCRIPTION) }, onSample = model::loadSample,
            )
            Tab.SPENDING -> {
                val totals = remember(data, settings) { spendingTotals(data.subscriptions, data.transactions, data.accounts, data.today, rules) }
                SpendingScreen(data, totals, { open(Kind.TRANSACTIONS, it.ordinal.toLong()) }, { open(Kind.EDIT_TRANSACTION) }, model::loadSample, { open(Kind.IMPORT) })
            }
        }
    }
    TabBar(tab, { tab = it }, { open(Kind.SETTINGS) })

    screens.toList().forEach { screen ->
        androidx.compose.runtime.key(screen.key) {
            val dismiss: () -> Unit = { screens.remove(screen) }
            fun chargesOn(day: Long) = LocalDate.ofEpochDay(day).let { d -> monthSummary(YearMonth.from(d), data.subscriptions, data.transactions, data.today).byDate[d] }
            when (screen.kind) {
                Kind.EDIT_SUBSCRIPTION -> Sheet(if (screen.id == null) "Add Subscription" else "Edit Subscription", dismiss) { close ->
                    val item = latest(data.subscriptions.firstOrNull { it.id == screen.id })
                    val repeating = remember(data) { if (screen.id == null) findRepeating(data.transactions, data.subscriptions, data.today) else emptyList() }
                    SubscriptionEditor(item, data.today, repeating, onSave = { sub ->
                        model.save(sub)
                        close()
                        // Go to the month where the change shows, then let a new icon fly to its date.
                        val next = sub.renewals(month.atDay(1), month.atEndOfMonth()).firstOrNull()
                        if (next == null) monthText = YearMonth.from(sub.nextRenewal(data.today)).toString()
                        else if (screen.id == null && data.subscriptions.isNotEmpty()) scope.launch { delay(350); arrivals.play(listOf(next), tick) }
                    }, onDelete = { item?.let(model::delete); close() })
                }
                Kind.CHARGE -> latest(chargesOn(screen.day!!)?.firstOrNull { it.subscription.id == screen.id })?.let { charge ->
                    Sheet(charge.subscription.name, dismiss) { close ->
                        ChargeDetail(charge, data.today, data.accounts, onEdit = { close(); open(Kind.EDIT_SUBSCRIPTION, screen.id) }, onHide = { model.setHidden(charge.subscription, true); close() })
                    }
                }
                Kind.DAY -> latest(chargesOn(screen.day!!))?.let { charges ->
                    Sheet(friendlyDate(charges[0].date, data.today), dismiss) { close ->
                        SheetBody { charges.forEach { c -> ChargeRow(c, data.today) { close(); open(Kind.CHARGE, c.subscription.id, screen.day) } } }
                    }
                }
                Kind.TRANSACTIONS -> {
                    val period = Period.entries[screen.id!!.toInt()]
                    Sheet("${period.adjective} Transactions", dismiss, full = true) {
                        val totals = remember(data, settings) { spendingTotals(data.subscriptions, data.transactions, data.accounts, data.today, rules) }
                        var deleting by remember { mutableStateOf<Transaction?>(null) }
                        TransactionList(totals.first { it.period == period }, data.today, model::setHidden, { open(Kind.EDIT_TRANSACTION, it.id) }, { deleting = it })
                        deleting?.let { t -> Confirm("Delete this transaction?", "${t.merchant} will be removed from your totals. This can't be undone.", "Delete", { deleting = null }) { model.delete(t) } }
                    }
                }
                Kind.EDIT_TRANSACTION -> Sheet(if (screen.id == null) "Add Transaction" else "Edit Transaction", dismiss) { close ->
                    TransactionEditor(latest(data.transactions.firstOrNull { it.id == screen.id }), data.today, data.accounts, onImport = { close(); open(Kind.IMPORT) }, onSave = { model.save(it); close() })
                }
                Kind.EDIT_ACCOUNT -> Sheet(if (screen.id == null) "Add Account" else "Edit Account", dismiss) { close ->
                    AccountEditor(latest(data.accounts.firstOrNull { it.id == screen.id })) { model.save(it); close() }
                }
                Kind.IMPORT -> Sheet("Import Transactions", dismiss) { close ->
                    ImportOptions(data.accounts) { account -> importInto = account; picker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")); close() }
                }
                Kind.SETTINGS -> Sheet("Settings", dismiss, full = true) {
                    SettingsBody(settings.copy(reminders = settings.reminders && allowed), data, SettingsActions(
                        update = model::update,
                        reminders = { on ->
                            when {
                                !on || Reminders.allowed(context) -> model.setReminders(on)
                                Build.VERSION.SDK_INT >= 33 -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else -> explain = true
                            }
                        },
                        appLock = onAppLock,
                        addAccount = { open(Kind.EDIT_ACCOUNT) }, editAccount = { open(Kind.EDIT_ACCOUNT, it.id) }, include = model::setIncluded, deleteAccount = model::delete,
                        import = { open(Kind.IMPORT) }, hidden = { open(Kind.HIDDEN) }, licenses = { open(Kind.LICENSES) },
                        loadSample = model::loadSample, removeSample = model::removeSample, deleteAll = model::deleteEverything,
                    ))
                }
                Kind.HIDDEN -> Sheet("Hidden Subscriptions", dismiss) { HiddenSubscriptions(data.subscriptions.filter { it.hidden }) { model.setHidden(it, false) } }
                Kind.LICENSES -> Sheet("Licenses", dismiss) { Licenses() }
            }
        }
    }

    found?.let { file ->
        val n = file.transactions.size
        Confirm(if (n == 1) "Add 1 transaction?" else "Add $n transactions?", file.summary(settings.symbol), "Add", { model.found.value = null }, destructive = false) { model.import(file) }
    }
    if (explain) Confirm(
        "Notifications are off", "To get renewal reminders, allow notifications for Renewleaf in your phone's settings.", "Open settings", { explain = false }, destructive = false,
    ) { context.startActivity(Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName)) }
}

/** Two-tab pill centred on screen with the round settings button beside it. */
@Composable
private fun TabBar(tab: Tab, onTab: (Tab) -> Unit, onSettings: () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val bottom = maxOf(WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() + 4.dp, 21.5.dp)
    // The pill sits in the middle, but on a narrow phone it moves over so the settings button keeps clear of the edge.
    val half = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } / 2
    Box(Modifier.fillMaxSize().padding(bottom = bottom).offset(x = minOf(0.dp, half - 172.dp)), Alignment.BottomCenter) {
        Box(Modifier.size(183.dp, 60.dp).glass(CircleShape, p.glass.copy(alpha = .86f)).padding(4.dp)) {
            val x by animateDpAsState(if (tab == Tab.SPENDING) 0.dp else 84.4.dp, spring(dampingRatio = .78f, stiffness = 420f), label = "tab")
            Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.size(90.6.dp, 52.dp).background(p.selected.copy(alpha = .8f), CircleShape))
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
