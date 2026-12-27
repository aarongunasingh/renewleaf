package com.bignumbersclone.domain

import com.bignumbersclone.data.Cadence
import com.bignumbersclone.data.Subscription
import com.bignumbersclone.data.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** One renewal of one subscription on one day. */
data class Charge(
    val subscription: Subscription,
    val date: LocalDate,
    /** The bank transaction this renewal was matched to, if any. */
    val transaction: Transaction?,
    val paid: Boolean,
) {
    val amountCents: Long get() = transaction?.amountCents ?: subscription.amountCents
}

data class MonthSummary(
    val month: YearMonth,
    val totalCents: Long,
    val caption: Caption,
    val upcoming: List<Charge>,
    val paid: List<Charge>,
) {
    enum class Caption { REMAINING, DUE, PAID }

    val byDate: Map<LocalDate, List<Charge>> = (paid + upcoming).groupBy { it.date }
}

private fun Subscription.occurrence(n: Long): LocalDate = when (cadence) {
    Cadence.WEEKLY -> anchor.plusWeeks(n)
    Cadence.MONTHLY -> anchor.plusMonths(n)
    Cadence.QUARTERLY -> anchor.plusMonths(3 * n)
    Cadence.YEARLY -> anchor.plusYears(n)
}

/** Renewal dates between [from] and [to], both inclusive. Nothing is billed before the anchor. */
fun Subscription.renewals(from: LocalDate, to: LocalDate): List<LocalDate> {
    val elapsed = when (cadence) {
        Cadence.WEEKLY -> ChronoUnit.WEEKS.between(anchor, from)
        Cadence.MONTHLY -> ChronoUnit.MONTHS.between(anchor, from)
        Cadence.QUARTERLY -> ChronoUnit.MONTHS.between(anchor, from) / 3
        Cadence.YEARLY -> ChronoUnit.YEARS.between(anchor, from)
    }
    return generateSequence(maxOf(0L, elapsed - 1)) { it + 1 }
        .map(::occurrence).takeWhile { it <= to }.filter { it >= from }.toList()
}

fun Subscription.nextRenewal(onOrAfter: LocalDate): LocalDate =
    renewals(onOrAfter, maxOf(anchor, onOrAfter).plusYears(1).plusDays(1)).first()

/** Matches the bank's wording ("NETFLIX.COM 8662") to a tracked name, close in price and date. */
private fun Subscription.matches(t: Transaction, date: LocalDate): Boolean =
    abs(ChronoUnit.DAYS.between(date, t.date)) <= 3 &&
        abs(t.amountCents - amountCents) * 4 <= amountCents &&
        sameMerchant(name, t.merchant)

/** Pairs every renewal in the window with at most one transaction. */
fun charges(
    subscriptions: List<Subscription>, transactions: List<Transaction>,
    from: LocalDate, to: LocalDate, today: LocalDate,
): List<Charge> {
    val pool = transactions.filter { it.date >= from.minusDays(3) && it.date <= to.plusDays(3) }.toMutableList()
    return subscriptions.filterNot { it.hidden }
        .flatMap { sub -> sub.renewals(from, to).map { sub to it } }
        .sortedBy { it.second }
        .map { (sub, date) ->
            val match = pool.filter { sub.matches(it, date) }.minByOrNull { abs(ChronoUnit.DAYS.between(date, it.date)) }
            match?.let(pool::remove)
            Charge(sub, date, match, paid = match != null || date < today)
        }
}

fun monthSummary(
    month: YearMonth, subscriptions: List<Subscription>, transactions: List<Transaction>, today: LocalDate,
): MonthSummary {
    val (paid, upcoming) = charges(subscriptions, transactions, month.atDay(1), month.atEndOfMonth(), today).partition { it.paid }
    val now = YearMonth.from(today)
    return MonthSummary(
        month = month,
        totalCents = (if (month < now) paid else upcoming).sumOf { it.amountCents },
        caption = when {
            month == now -> MonthSummary.Caption.REMAINING
            month > now -> MonthSummary.Caption.DUE
            else -> MonthSummary.Caption.PAID
        },
        upcoming = upcoming,
        paid = paid.sortedByDescending { it.date },
    )
}

/** Weeks shown on a calendar page: whole weeks, starting on [firstDay]. */
fun calendarDays(month: YearMonth, firstDay: java.time.DayOfWeek): List<LocalDate> {
    val first = month.atDay(1)
    val lead = (first.dayOfWeek.value - firstDay.value + 7) % 7
    val weeks = (lead + month.lengthOfMonth() + 6) / 7
    return List(weeks * 7) { first.plusDays((it - lead).toLong()) }
}
