package io.github.aarongunasingh.renewleaf.data

import java.time.LocalDate
import java.time.YearMonth

/** Transactions refer to an account by its index in [accounts] until they are saved. */
data class SampleData(
    val subscriptions: List<Subscription>,
    val accounts: List<Account>,
    val transactions: List<Transaction>,
)

/** The subscriptions and prices shown in the reference video, on the same days of the month. */
fun sampleData(today: LocalDate): SampleData {
    val start = YearMonth.from(today).minusMonths(3)
    fun sub(name: String, brand: String, day: Int, cents: Long) =
        Subscription(name = name, brand = brand, amountCents = cents, anchor = start.atDay(day), sample = true)

    fun tx(merchant: String, cents: Long, daysAgo: Long, account: Long = 0) =
        Transaction(merchant = merchant, amountCents = cents, date = today.minusDays(daysAgo), accountId = account, sample = true)

    return SampleData(
        subscriptions = listOf(
            sub("Notion", "notion", 2, 1200),
            sub("Google One", "googleone", 6, 199),
            sub("Spotify", "spotify", 18, 1299),
            sub("Figma", "figma", 21, 2000),
            sub("Dropbox", "dropbox", 24, 1199),
            sub("Netflix", "netflix", 28, 1999),
        ),
        accounts = listOf(
            Account(name = "Sapphire Reserve", institution = "Chase", last4 = "4829", color = 0, sample = true),
            Account(name = "Everyday Checking", institution = "Bank of America", last4 = "6325", color = 1, sample = true),
            Account(name = "Gold Card", institution = "American Express", last4 = "1028", color = 2, sample = true),
        ),
        transactions = listOf(
            tx("Trader Joe's", 3400, 0), tx("Sweetgreen", 1650, 0), tx("Blue Bottle Coffee", 750, 0),
            tx("Uniqlo", 4800, 1), tx("Chipotle", 2400, 1),
            tx("Whole Foods Market", 8600, 2), tx("Uber", 2400, 2),
            tx("Farmers Market", 1441, 5, 1),
            tx("Trader Joe's", 6218, 8), tx("Shell", 4870, 9, 1), tx("Bookshop", 3425, 11, 2),
            tx("Whole Foods Market", 11240, 12), tx("Lyft", 1860, 13), tx("Target", 9415, 15),
            tx("Delta Air Lines", 37800, 18, 2), tx("Sweetgreen", 1725, 20), tx("CVS Pharmacy", 2236, 22, 1),
            tx("Con Edison", 11873, 25, 1), tx("Blue Bottle Coffee", 825, 27),
            tx("Trader Joe's", 7120, 31), tx("Best Buy", 21999, 34, 2), tx("Uniqlo", 8990, 38),
            tx("Whole Foods Market", 13280, 41), tx("Shell", 5210, 44, 1), tx("Nobu", 24650, 47, 2),
            tx("Target", 8840, 50), tx("Con Edison", 10922, 55, 1), tx("Uber", 3140, 57),
        ),
    )
}
