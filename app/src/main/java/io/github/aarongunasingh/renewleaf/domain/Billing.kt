package io.github.aarongunasingh.renewleaf.domain

import io.github.aarongunasingh.renewleaf.data.Cadence
import io.github.aarongunasingh.renewleaf.data.Subscription
import io.github.aarongunasingh.renewleaf.data.Transaction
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

private const val EARLY_DAYS = 3L
private const val LATE_DAYS = 6L

/**
 * Matches the bank's wording ("NETFLIX.COM 8662") to a tracked name. Prices rise and banks post late, so both get some
 * room. A name that only half matches gets less, or shopping at Amazon would pay for Amazon Prime.
 */
private fun Subscription.matches(t: Transaction, date: LocalDate): Boolean =
    ChronoUnit.DAYS.between(date, t.date) in -EARLY_DAYS..(if (cadence == Cadence.WEEKLY) EARLY_DAYS else LATE_DAYS) &&
        t.amountCents in amountCents / 2..amountCents * 2 &&
        sameMerchant(name, t.merchant) &&
        (abs(t.amountCents - amountCents) * 4 <= amountCents || merchantKey(name) == merchantKey(t.merchant))

/** Pairs every renewal in the window with at most one transaction. */
fun charges(
    subscriptions: List<Subscription>, transactions: List<Transaction>,
    from: LocalDate, to: LocalDate, today: LocalDate,
): List<Charge> {
    val pool = transactions.filter { it.date in from.minusDays(EARLY_DAYS)..to.plusDays(LATE_DAYS) }
    val due = subscriptions.filterNot { it.hidden }
        .flatMap { sub -> sub.renewals(from, to).map { sub to it } }
        .sortedBy { it.second }
    // The closest prices pair up first, so two plans from one biller each get their own transaction.
    val matched = mutableMapOf<Int, Int>()
    val used = mutableSetOf<Int>()
    due.flatMapIndexed { i, (sub, date) -> pool.indices.filter { sub.matches(pool[it], date) }.map { i to it } }
        .sortedWith(compareBy({ (i, t) -> abs(pool[t].amountCents - due[i].first.amountCents) }, { (i, t) -> abs(ChronoUnit.DAYS.between(due[i].second, pool[t].date)) }))
        .forEach { (i, t) -> if (i !in matched && used.add(t)) matched[i] = t }
    return due.mapIndexed { i, (sub, date) ->
        val match = matched[i]?.let(pool::get)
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
