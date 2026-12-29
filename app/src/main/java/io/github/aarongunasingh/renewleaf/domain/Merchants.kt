package io.github.aarongunasingh.renewleaf.domain

import io.github.aarongunasingh.renewleaf.data.Cadence
import io.github.aarongunasingh.renewleaf.data.Subscription
import io.github.aarongunasingh.renewleaf.data.Transaction
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private val NOISE = setOf(
    "com", "www", "inc", "llc", "ltd", "the", "usa", "payment", "recurring", "subscription",
    "purchase", "pos", "debit", "card", "bill", "autopay", "web", "help",
)

/** Payment firms that put their own name in front of the shop's: "PAYPAL *SPOTIFY", "TST* CAFE". */
private val MIDDLEMAN = Regex("""^\s*(paypal|pp|sq|sp|tst)\s*\*""")

/** Names a bank only ever shows under the seller's name. */
private val BILLED_AS = mapOf("icloud" to "apple")

/** "NETFLIX.COM 866-579-7172 CA" and "Netflix" both become "netflix". */
fun merchantKey(name: String): String = name.lowercase()
    .replace(MIDDLEMAN, "").replace("'", "").replace("+", " plus ")
    .split(Regex("[^\\p{L}\\p{N}]+"))
    .filter(String::isNotEmpty)
    // Reference numbers go, but a name that starts with a digit in it ("1Password") stays.
    .filterIndexed { i, w -> (w.length > 2 || w == "tv") && w !in NOISE && (w.none(Char::isDigit) || i == 0 && w.count(Char::isDigit) * 3 < w.count(Char::isLetter)) }
    .distinct().take(2).joinToString(" ")
    .ifEmpty { name.lowercase().trim() }

/** Statement text like "HULU 877-8244858 CA" becomes "Hulu". A name that already reads well is kept. */
fun displayName(merchant: String): String =
    if (merchant.any(Char::isLowerCase) && merchant.none { it.isDigit() || it == '*' }) merchant.trim()
    else merchantKey(merchant).split(" ").joinToString(" ") { it.replaceFirstChar(Char::uppercase) }

fun sameMerchant(a: String, b: String): Boolean {
    fun same(x: String, y: String) = x.replace(" ", "") == y.replace(" ", "") || x.startsWith("$y ") || y.startsWith("$x ")
    val x = merchantKey(a)
    val y = merchantKey(b)
    // Google puts its own name first: "GOOGLE *YOUTUBEPREMIUM".
    return same(x, y) || same(x.removePrefix("google "), y.removePrefix("google ")) || BILLED_AS[x.substringBefore(' ')] == y || BILLED_AS[y.substringBefore(' ')] == x
}

/** A repeating charge found in the transaction history that is not tracked yet. */
data class Suggestion(val merchant: String, val amountCents: Long, val cadence: Cadence, val lastCharge: LocalDate, val count: Int)

private fun cadenceFor(gapDays: Long): Cadence? = when (gapDays) {
    in 6..8 -> Cadence.WEEKLY
    in 26..35 -> Cadence.MONTHLY
    in 85..97 -> Cadence.QUARTERLY
    in 355..375 -> Cadence.YEARLY
    else -> null
}

/**
 * Same merchant, similar price, evenly spaced. Three charges are needed, except for quarterly and
 * yearly plans, where waiting for a third would take too long to be useful.
 */
fun findRepeating(transactions: List<Transaction>, tracked: List<Subscription>, today: LocalDate): List<Suggestion> =
    transactions.filterNot { it.hidden }.groupBy { merchantKey(it.merchant) }.values.mapNotNull { group ->
        val charges = group.sortedBy { it.date }
        val latest = charges.last()
        val gaps = charges.zipWithNext { a, b -> ChronoUnit.DAYS.between(a.date, b.date) }
        val cadence = gaps.firstOrNull()?.let(::cadenceFor) ?: return@mapNotNull null
        val needed = if (cadence == Cadence.WEEKLY || cadence == Cadence.MONTHLY) 3 else 2
        val steady = gaps.all { cadenceFor(it) == cadence } &&
            charges.all { abs(it.amountCents - latest.amountCents) * 5 <= latest.amountCents }
        val current = ChronoUnit.DAYS.between(latest.date, today) <= gaps.max() * 3 / 2
        if (charges.size < needed || !steady || !current || tracked.any { sameMerchant(it.name, latest.merchant) }) return@mapNotNull null
        Suggestion(displayName(latest.merchant), latest.amountCents, cadence, latest.date, charges.size)
    }.sortedByDescending { it.amountCents }
