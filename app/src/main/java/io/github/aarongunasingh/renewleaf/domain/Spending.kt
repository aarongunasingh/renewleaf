package io.github.aarongunasingh.renewleaf.domain

import io.github.aarongunasingh.renewleaf.data.Account
import io.github.aarongunasingh.renewleaf.data.Subscription
import io.github.aarongunasingh.renewleaf.data.Transaction
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

enum class Period(val label: String, val adjective: String) { MONTH("Month", "Monthly"), WEEK("Week", "Weekly"), DAY("Day", "Daily") }

data class DateSpan(val from: LocalDate, val to: LocalDate)

/** The period ending today. Rolling means the last 7 or 30 days; fixed means since the week or month began. */
fun Period.span(today: LocalDate, rolling: Boolean, firstDay: DayOfWeek): DateSpan = when (this) {
    Period.DAY -> DateSpan(today, today)
    Period.WEEK -> DateSpan(if (rolling) today.minusDays(6) else today.with(TemporalAdjusters.previousOrSame(firstDay)), today)
    Period.MONTH -> DateSpan(if (rolling) today.minusDays(29) else today.withDayOfMonth(1), today)
}

/** The stretch to compare against: same length for rolling, same point in the last period for fixed. */
fun Period.previous(span: DateSpan, rolling: Boolean): DateSpan {
    val days = ChronoUnit.DAYS.between(span.from, span.to) + 1
    return when {
        this == Period.MONTH && !rolling -> DateSpan(span.from.minusMonths(1), span.to.minusMonths(1))
        this == Period.WEEK && !rolling -> DateSpan(span.from.minusWeeks(1), span.to.minusWeeks(1))
        else -> DateSpan(span.from.minusDays(days), span.to.minusDays(days))
    }
}

/** A line in the spending list: a real transaction, or a renewal no transaction has been seen for. */
data class Spend(
    val merchant: String, val amountCents: Long, val date: LocalDate, val source: String,
    val transaction: Transaction?, val subscription: Subscription?,
)

data class PeriodTotal(val period: Period, val span: DateSpan, val totalCents: Long, val changePercent: Int?, val items: List<Spend>)

class SpendingRules(val weeklyRolling: Boolean = true, val monthlyRolling: Boolean = true, val firstDay: DayOfWeek = DayOfWeek.SUNDAY) {
    fun rolling(period: Period) = when (period) {
        Period.DAY -> true
        Period.WEEK -> weeklyRolling
        Period.MONTH -> monthlyRolling
    }
}

fun spendingTotals(
    subscriptions: List<Subscription>, transactions: List<Transaction>, accounts: List<Account>,
    today: LocalDate, rules: SpendingRules,
): List<PeriodTotal> {
    val byId = accounts.associateBy { it.id }
    // Two 31-day months back always covers the longest comparison.
    val earliest = today.minusDays(62)
    val estimated = charges(subscriptions, transactions, earliest, today, today)
        .filter { it.paid && it.transaction == null }
        .map { Spend(it.subscription.name, it.amountCents, it.date, "Subscription", null, it.subscription) }
    val recorded = transactions
        .filter { t -> t.date in earliest..today && t.accountId?.let { byId[it]?.included } != false }
        .map { Spend(it.merchant, it.amountCents, it.date, byId[it.accountId]?.name ?: "Cash", it, null) }
    val all = (recorded + estimated).sortedByDescending { it.date }
    fun total(span: DateSpan) = all.filter { it.date in span.from..span.to && it.transaction?.hidden != true }.sumOf { it.amountCents }

    return Period.entries.map { period ->
        val rolling = rules.rolling(period)
        val span = period.span(today, rolling, rules.firstDay)
        val now = total(span)
        val before = total(period.previous(span, rolling))
        PeriodTotal(
            period, span, now,
            changePercent = if (before > 0) ((now - before) * 100.0 / before).roundToInt() else null,
            items = all.filter { it.date in span.from..span.to },
        )
    }
}
