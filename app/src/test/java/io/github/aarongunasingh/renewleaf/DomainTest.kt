package io.github.aarongunasingh.renewleaf

import io.github.aarongunasingh.renewleaf.data.Account
import io.github.aarongunasingh.renewleaf.data.Cadence
import io.github.aarongunasingh.renewleaf.data.Subscription
import io.github.aarongunasingh.renewleaf.data.Transaction
import io.github.aarongunasingh.renewleaf.data.sampleData
import io.github.aarongunasingh.renewleaf.domain.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

private fun d(s: String) = LocalDate.parse(s)
private fun sub(name: String, cents: Long, anchor: String, cadence: Cadence = Cadence.MONTHLY, id: Long = 1) =
    Subscription(id = id, name = name, amountCents = cents, cadence = cadence, anchor = d(anchor))
private fun tx(name: String, cents: Long, date: String, account: Long? = null) =
    Transaction(merchant = name, amountCents = cents, date = d(date), accountId = account)

class BillingTest {
    private val today = d("2026-12-24")
    private val sample = sampleData(today).subscriptions

    @Test fun `December matches the reference video`() {
        val s = monthSummary(YearMonth.of(2026, 12), sample, emptyList(), today)
        assertEquals(3198, s.totalCents)
        assertEquals(MonthSummary.Caption.REMAINING, s.caption)
        assertEquals(listOf("Dropbox", "Netflix"), s.upcoming.map { it.subscription.name })
        assertEquals(listOf(21, 18, 6, 2), s.paid.map { it.date.dayOfMonth })
    }

    @Test fun `January matches the reference video`() {
        val s = monthSummary(YearMonth.of(2027, 1), sample, emptyList(), today)
        assertEquals(7896, s.totalCents)
        assertEquals(MonthSummary.Caption.DUE, s.caption)
        assertEquals(listOf("Notion", "Google One", "Spotify", "Figma", "Dropbox", "Netflix"), s.upcoming.map { it.subscription.name })
        assertTrue(s.paid.isEmpty())
    }

    @Test fun `past month totals what was paid`() {
        val s = monthSummary(YearMonth.of(2026, 11), sample, emptyList(), today)
        assertEquals(7896, s.totalCents)
        assertEquals(MonthSummary.Caption.PAID, s.caption)
    }

    @Test fun `a plan billed on the 31st returns to the 31st after February`() {
        val dates = sub("Gym", 100, "2026-12-31").renewals(d("2027-01-01"), d("2027-05-31"))
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30", "2027-05-31"), dates.map { it.toString() })
    }

    @Test fun `leap day yearly plan`() {
        assertEquals(listOf(d("2029-02-28")), sub("X", 1, "2028-02-29", Cadence.YEARLY).renewals(d("2029-01-01"), d("2029-12-31")))
        assertEquals(listOf(d("2032-02-29")), sub("X", 1, "2028-02-29", Cadence.YEARLY).renewals(d("2032-01-01"), d("2032-12-31")))
    }

    @Test fun `weekly quarterly and pre-anchor`() {
        assertEquals(5, sub("W", 1, "2026-12-02", Cadence.WEEKLY).renewals(d("2026-12-01"), d("2026-12-31")).size)
        assertEquals(listOf(d("2027-02-28")), sub("Q", 1, "2026-11-30", Cadence.QUARTERLY).renewals(d("2027-01-01"), d("2027-03-31")))
        assertTrue(sub("Later", 1, "2027-03-05").renewals(d("2026-12-01"), d("2027-02-28")).isEmpty())
    }

    @Test fun `every renewal is found from any starting month`() {
        for (day in 1..31) for (cadence in listOf(Cadence.MONTHLY, Cadence.QUARTERLY)) {
            val s = sub("S", 1, "2026-01-%02d".format(day), cadence)
            val whole = s.renewals(d("2026-01-01"), d("2028-12-31"))
            val byMonth = (0L..35).flatMap { YearMonth.of(2026, 1).plusMonths(it).let { m -> s.renewals(m.atDay(1), m.atEndOfMonth()) } }
            assertEquals("$cadence from day $day", whole, byMonth)
        }
    }

    @Test fun `next renewal`() {
        assertEquals(d("2027-01-21"), sub("F", 1, "2026-09-21").nextRenewal(today))
        assertEquals(today, sub("F", 1, "2026-09-24").nextRenewal(today))
        assertEquals(d("2030-06-01"), sub("F", 1, "2030-06-01", Cadence.YEARLY).nextRenewal(today))
    }

    @Test fun `a matching bank transaction marks today as paid and supplies the real price`() {
        val s = monthSummary(YearMonth.of(2026, 12), sample, listOf(tx("DROPBOX*7GH2", 1299, "2026-12-23")), today)
        val dropbox = s.paid.single { it.subscription.name == "Dropbox" }
        assertEquals(1299, dropbox.amountCents)
        assertEquals(1999, s.totalCents)
    }

    @Test fun `one transaction cannot pay two renewals`() {
        val twins = listOf(sub("Netflix", 1000, "2026-12-24", id = 1), sub("Netflix", 1000, "2026-12-24", id = 2))
        val c = charges(twins, listOf(tx("Netflix", 1000, "2026-12-24")), today, today, today)
        assertEquals(1, c.count { it.paid })
    }

    @Test fun `a price rise or a late posting still pays the renewal`() {
        val s = listOf(sub("Netflix", 799, "2026-12-04"))
        fun month(t: Transaction) = charges(s, listOf(t), d("2026-12-01"), d("2026-12-31"), today).single()
        assertEquals(1099, month(tx("NETFLIX.COM", 1099, "2026-12-04")).amountCents)
        assertNotNull(month(tx("NETFLIX.COM", 799, "2026-12-09")).transaction)
        assertNull("a different purchase", month(tx("NETFLIX.COM", 9900, "2026-12-04")).transaction)
        val prime = charges(listOf(sub("Amazon Prime", 1499, "2026-12-05")), listOf(tx("AMAZON.COM*2K4TG81A3", 2750, "2026-12-02")), d("2026-12-01"), d("2026-12-31"), d("2026-12-03")).single()
        assertNull("shopping is not the membership", prime.transaction)
    }

    @Test fun `two plans from one biller each get their own transaction`() {
        val apple = listOf(sub("Apple Music", 1099, "2026-12-05", id = 1), sub("Apple TV", 1299, "2026-12-05", id = 2))
        fun paid(vararg cents: Long) = charges(apple, cents.map { tx("APPLE.COM/BILL", it, "2026-12-05") }, d("2026-12-05"), d("2026-12-05"), d("2026-12-05"))
            .filter { it.paid }.associate { it.subscription.name to it.amountCents }
        assertEquals(mapOf("Apple Music" to 1099L, "Apple TV" to 1299L), paid(1299, 1099))
        assertEquals(mapOf("Apple TV" to 1299L), paid(1299))
    }

    @Test fun `hidden subscriptions leave the calendar and the total`() {
        val s = monthSummary(YearMonth.of(2027, 1), sample.map { if (it.name == "Figma") it.copy(hidden = true) else it }, emptyList(), today)
        assertEquals(5896, s.totalCents)
        assertFalse(s.byDate.containsKey(d("2027-01-21")))
    }

    @Test fun `calendar grid matches the reference`() {
        val dec = calendarDays(YearMonth.of(2026, 12), DayOfWeek.SUNDAY)
        assertEquals(35, dec.size); assertEquals(d("2026-11-29"), dec.first()); assertEquals(d("2027-01-02"), dec.last())
        val jan = calendarDays(YearMonth.of(2027, 1), DayOfWeek.SUNDAY)
        assertEquals(42, jan.size); assertEquals(d("2026-12-27"), jan.first()); assertEquals(d("2027-02-06"), jan.last())
        assertEquals(28, calendarDays(YearMonth.of(2027, 2), DayOfWeek.MONDAY).size)
    }
}

class SpendingTest {
    private val today = d("2026-12-25")

    @Test fun `sample data reproduces the store screenshot totals`() {
        val s = sampleData(today)
        val accounts = s.accounts.mapIndexed { i, a -> a.copy(id = i.toLong()) }
        val totals = spendingTotals(s.subscriptions, s.transactions, accounts, today, SpendingRules())
        assertEquals(listOf(1248L, 286L, 58L), totals.map { (it.totalCents + 50) / 100 })
        assertTrue(totals.all { it.changePercent != null })
    }

    @Test fun `fixed periods start with the week and month`() {
        assertEquals(DateSpan(d("2026-12-20"), today), Period.WEEK.span(today, false, DayOfWeek.SUNDAY))
        assertEquals(DateSpan(d("2026-12-21"), today), Period.WEEK.span(today, false, DayOfWeek.MONDAY))
        val month = Period.MONTH.span(today, false, DayOfWeek.SUNDAY)
        assertEquals(DateSpan(d("2026-12-01"), today), month)
        assertEquals(DateSpan(d("2026-11-01"), d("2026-11-25")), Period.MONTH.previous(month, false))
    }

    @Test fun `rolling week compares with the seven days before it`() {
        val span = Period.WEEK.span(today, true, DayOfWeek.SUNDAY)
        assertEquals(DateSpan(d("2026-12-19"), today), span)
        assertEquals(DateSpan(d("2026-12-12"), d("2026-12-18")), Period.WEEK.previous(span, true))
    }

    @Test fun `hidden rows and excluded accounts are not counted`() {
        val accounts = listOf(Account(id = 1, name = "A"), Account(id = 2, name = "B", included = false))
        val t = listOf(tx("a", 100, "2026-12-25", 1), tx("b", 1000, "2026-12-25", 2), tx("c", 10000, "2026-12-25", 1).copy(hidden = true), tx("d", 5, "2026-12-25"))
        val day = spendingTotals(emptyList(), t, accounts, today, SpendingRules()).last()
        assertEquals(105, day.totalCents)
        assertEquals("hidden rows stay in the list so they can be shown again", 3, day.items.size)
        assertNull(day.changePercent)
    }

    @Test fun `a renewal is not counted twice once its transaction arrives`() {
        val s = listOf(sub("Netflix", 1999, "2026-12-20"))
        fun week(t: List<Transaction>) = spendingTotals(s, t, emptyList(), today, SpendingRules())[1].totalCents
        assertEquals(1999, week(emptyList()))
        assertEquals(1999, week(listOf(tx("NETFLIX.COM", 1999, "2026-12-21"))))
    }
}

class MerchantTest {
    private val today = d("2026-12-24")

    @Test fun `bank wording is recognised`() {
        assertTrue(sameMerchant("Netflix", "NETFLIX.COM 866-579-7172 CA"))
        assertTrue(sameMerchant("Spotify", "SPOTIFY P1A2B3C4"))
        assertTrue(sameMerchant("Notion", "NOTION LABS, INC."))
        assertTrue(sameMerchant("Spotify", "PAYPAL *SPOTIFY"))
        assertTrue(sameMerchant("YouTube Premium", "GOOGLE *YOUTUBEPREMIUM"))
        assertTrue(sameMerchant("Google One", "GOOGLE *Google One"))
        assertTrue(sameMerchant("Disney+", "DISNEYPLUS"))
        assertTrue(sameMerchant("Disney+", "DISNEY PLUS 888-9057888"))
        assertTrue(sameMerchant("HBO Max", "HBOMAX.COM"))
        assertTrue(sameMerchant("iCloud+", "APPLE.COM/BILL 866-712-7753 CA"))
        assertTrue(sameMerchant("1Password", "1PASSWORD TORONTO"))
        assertFalse(sameMerchant("Apple TV", "Apple Music"))
        assertFalse(sameMerchant("iCloud", "Apple Music"))
        assertFalse(sameMerchant("Google One", "Google YouTube"))
        assertFalse(sameMerchant("Apple Music", "Applebees"))
        assertFalse(sameMerchant("X", "Xfinity"))
    }

    @Test fun `finds a monthly charge and ignores groceries`() {
        val t = listOf(tx("HULU 877", 1799, "2026-10-12"), tx("HULU 878", 1799, "2026-11-12"), tx("HULU 879", 1899, "2026-12-12"),
            tx("Aldi", 4000, "2026-10-02"), tx("Aldi", 9000, "2026-11-01"), tx("Aldi", 2500, "2026-12-01"),
            tx("Cafe", 500, "2026-12-01"), tx("Cafe", 500, "2026-12-03"), tx("Cafe", 500, "2026-12-20"))
        val found = findRepeating(t, emptyList(), today).single()
        assertEquals(Cadence.MONTHLY, found.cadence); assertEquals(1899, found.amountCents); assertEquals(d("2026-12-12"), found.lastCharge)
        assertTrue(findRepeating(t, listOf(sub("Hulu", 1799, "2026-10-12")), today).isEmpty())
        val codes = listOf(tx("DROPBOX*6TQ2HBLKVRWX", 1199, "2026-10-12"), tx("DROPBOX*7GH2K9L4P1QX", 1199, "2026-11-12"), tx("DROPBOX*3M8N5T1V9KQ2", 1199, "2026-12-12"))
        assertEquals("a new code every month", "Dropbox", findRepeating(codes, emptyList(), today).single().merchant)
    }

    @Test fun `a cancelled plan is not suggested`() {
        val t = listOf(tx("Hulu", 1799, "2026-06-12"), tx("Hulu", 1799, "2026-07-12"), tx("Hulu", 1799, "2026-08-12"))
        assertTrue(findRepeating(t, emptyList(), today).isEmpty())
    }
}

class CsvTest {
    @Test fun `credit card export with positive purchases`() {
        val r = importCsv("Transaction Date,Description,Amount\n12/24/2026,\"TRADER JOE'S, #552\",34.00\n12/23/2026,PAYMENT THANK YOU,-250.00\n", 7)
        assertEquals(1, r.transactions.size); assertEquals(1, r.moneyIn); assertEquals(0, r.unreadable)
        with(r.transactions.single()) { assertEquals(3400, amountCents); assertEquals(d("2026-12-24"), date); assertEquals(7L, accountId); assertEquals("TRADER JOE'S, #552", merchant) }
    }

    @Test fun `bank export with negative purchases and a preamble`() {
        val r = importCsv("Account 123\n\nDate,Name,Amount\n2026-12-01,Rent,\"-1,200.00\"\n2026-12-02,Cafe,-4.5\n2026-12-03,Salary,3000\n", null)
        assertEquals(listOf(120000L, 450L), r.transactions.map { it.amountCents })
    }

    @Test fun `separate debit column and European format`() {
        with(importCsv("Date,Description,Debit,Credit\n2026-12-01,Spotify,9.99,\n2026-12-02,Refund,,5.00\n", null)) {
            assertEquals(listOf(999L), transactions.map { it.amountCents }); assertEquals(1, moneyIn); assertEquals(0, unreadable)
        }
        val eu = importCsv("Date;Payee;Amount\n24.12.2026;Rewe;-1.234,56\n03.12.2026;Bahn;-9,90\n", null).transactions
        assertEquals(listOf(123456L, 990L), eu.map { it.amountCents }); assertEquals(d("2026-12-03"), eu[1].date)
    }

    @Test fun `identical purchases get distinct stable keys`() {
        val csv = "Date,Description,Amount\n2026-12-01,Cafe,4.50\n2026-12-01,Cafe,4.50\n"
        val a = importCsv(csv, 1).transactions.map { it.importKey }
        assertEquals(2, a.toSet().size); assertEquals(a, importCsv(csv, 1).transactions.map { it.importKey })
    }

    private fun rows(csv: String) = importCsv(csv, null).transactions.map { it.merchant to it.amountCents }

    @Test fun `income is never taken for spending`() {
        assertEquals("tie", listOf("Rent" to 120000L), rows("Date,Description,Amount\n2026-12-01,Rent,-1200\n2026-12-02,Salary,3000\n"))
        assertEquals("mostly income", listOf("Cafe" to 450L), rows("Date,Description,Amount\n2026-12-01,Cafe,-4.50\n2026-12-02,MOBILE DEPOSIT,200\n2026-12-03,Interest paid,0.12\n"))
        assertEquals("interest charged on a card", 4, rows("Date,Description,Amount\n" + "2026-12-01,Cafe,4.50\n".repeat(3) + "2026-12-02,INTEREST CHARGE ON PURCHASES,9.00\n").size)
        assertEquals("Indian banks", listOf("Cafe" to 120000L), rows("Date,Description,Amount\n01-12-2026,Cafe,\"1,200.00 Dr\"\n02-12-2026,Acme,\"3,000.00 Cr\"\n"))
        assertEquals("a card", listOf("Cafe" to 450L), rows("Date,Description,Amount\n2026-12-01,Cafe,4.50\n2026-12-02,PAYMENT THANK YOU,-200\n2026-12-03,Refund,-9.00\n"))
    }

    @Test fun `short files are read the right way round`() {
        assertEquals("a pension paid into", listOf("TESCO" to 2000L, "AVIVA PENSION" to 15000L), rows("Date,Description,Amount\n2026-12-01,TESCO,-20.00\n2026-12-02,AVIVA PENSION,-150.00\n2026-12-03,J SMITH,40.00\n"))
        assertEquals("a deposit paid", listOf("SECURITY DEPOSIT FLAT 4" to 50000L), rows("Date,Description,Amount\n2026-12-01,SECURITY DEPOSIT FLAT 4,-500.00\n"))
        assertEquals("cash back at a till", listOf("PURCHASE WITH CASH BACK" to 6000L), rows("Date,Description,Amount\n2026-12-01,PURCHASE WITH CASH BACK,-60.00\n2026-12-02,J SMITH,40.00\n"))
        assertEquals("a card payment", listOf("TRADER JOE'S" to 3400L), rows("Date,Description,Amount\n12/24/2026,TRADER JOE'S,34.00\n12/20/2026,DIRECTPAY FULL BALANCE,-250.00\n"))
    }

    @Test fun `a file of only money in has no purchases`() {
        val e = assertThrows(CsvException::class.java) { importCsv("Transaction Date,Transaction Type,Transaction Description,Debit Amount,Credit Amount,Balance\n03/12/2026,FPI,J SMITH,,50.00,1050.00\n", null) }
        assertEquals("No purchases found in this file.", e.message)
    }

    @Test fun `a debit or credit word decides the direction`() {
        val want = listOf("Cafe" to 450L)
        assertEquals(want, rows("Posting Date,Transaction Date,Amount,Credit Debit Indicator,Description\n12/02/2026,12/01/2026,4.50,Debit,Cafe\n12/02/2026,12/01/2026,3000.00,Credit,PAYROLL\n"))
        assertEquals(want, rows("Date,Description,Amount,Transaction Type\n12/14/2026,Cafe,4.50,DEBIT\n12/14/2026,Acme Corp,3000.00,CREDIT\n12/15/2026,Acme Corp,3000.00,CREDIT\n"))
    }

    @Test fun `dates in the ways banks write them`() {
        fun dates(vararg cells: String) = importCsv("Date;Description;Amount\n" + cells.joinToString("") { "$it;x;1.00\n" }, null).transactions.map { it.date.toString() }
        assertEquals("day first, all below 13", listOf("2026-12-03", "2026-12-04", "2026-12-12"), dates("03/12/2026", "04/12/2026", "12/12/2026"))
        assertEquals("month first, all below 13", listOf("2026-12-03", "2026-12-04", "2026-12-12"), dates("12/03/2026", "12/04/2026", "12/12/2026"))
        assertEquals("the 5th of every month", listOf("2026-10-05", "2026-11-05", "2026-12-05"), dates("10/05/2026", "11/05/2026", "12/05/2026"))
        assertEquals("two charges every month", listOf("2026-10-05", "2026-10-06", "2026-11-05", "2026-11-06"), dates("10/05/2026", "10/06/2026", "11/05/2026", "11/06/2026"))
        assertEquals("dots are day first", listOf("2026-10-05", "2026-11-05", "2026-12-05"), dates("05.10.2026", "05.11.2026", "05.12.2026"))
        assertEquals(listOf("2026-12-01", "2026-12-01", "2026-12-01", "2026-12-01", "2026-12-01"), dates("01 Dec 2026", "01-Dec-26", "Dec 1, 2026", "Tue, 1 December 2026", "20261201"))
        assertEquals("with a time", listOf("2026-01-05", "2026-01-15"), dates("1/5/2026 10:30", "1/15/2026 10:30"))
        assertEquals(listOf("2026-12-01"), dates("2026-12-01T10:30:00Z"))
    }

    @Test fun `a stray quote mark does not swallow the file`() {
        assertEquals(listOf("SUBWAY 6\" SUB" to 850L, "Cafe" to 450L), rows("Date,Description,Amount\n12/14/2026,SUBWAY 6\" SUB,8.50\n12/15/2026,Cafe,4.50\n"))
    }

    @Test fun `long decimals are not thousands`() {
        assertEquals(listOf("a" to 499L, "b" to 3400L), rows("Date,Description,Amount\n12/14/2026,a,4.99000\n12/15/2026,b,34.0000\n"))
        assertEquals("one clear value settles the column", listOf("a" to 499L, "b" to 100L), rows("Date,Description,Amount\n12/14/2026,a,4.99\n12/15/2026,b,1.000\n"))
        assertEquals(-12345600L, parseCents("-1,23,456")); assertEquals(50L, parseCents("0.500")); assertEquals(123450L, parseCents("1'234.50"))
    }

    @Test fun `paying off a card is listed but not counted twice`() {
        val t = importCsv("Date,Description,Amount\n12/20/2026,CHASE CREDIT CRD AUTOPAY,-500.00\n12/20/2026,AMEX EPAYMENT,-80.00\n12/20/2026,CHASE MORTGAGE PAYMENT,-900.00\n12/20/2026,Debit card purchase Cafe,-4.50\n", null).transactions
        assertEquals(listOf(true, true, false, false), t.map { it.hidden })
    }

    @Test fun `files in other encodings keep their accents`() {
        assertEquals("Café Müller", decodeText("Café Müller".toByteArray(charset("windows-1252"))))
        assertEquals("Café Müller", decodeText("Café Müller".toByteArray()))
        assertEquals("Café Müller", decodeText(byteArrayOf(-1, -2) + "Café Müller".toByteArray(Charsets.UTF_16LE)))
    }

    @Test fun `unusable files explain themselves`() {
        for (bad in listOf("", "hello", "a,b,c\n1,2,3", "Date,Description,Amount\n", "Date,Description,Balance\n2026-01-01,x,1", "Date,Description,Amount\nnope,x,abc"))
            assertThrows(bad, CsvException::class.java) { importCsv(bad, null) }
        assertThrows(CsvException::class.java) { importCsv("Date,Description,Amount\n2026-12-01,Cafe,1\n2026-12-02,\"Bar,2\n2026-12-03,Pub,3\n", null) }
    }

    @Test fun `amounts`() {
        assertEquals(123456L, parseCents("$1,234.56")); assertEquals(-1200L, parseCents("(12.00)")); assertEquals(100000L, parseCents("1,000"))
        assertEquals(1250L, parseCents("12.5")); assertNull(parseCents("n/a"))
        assertEquals(120000L, parseCents("Rs. 1,200")); assertEquals(50L, parseCents("$.50")); assertEquals(5000L, parseCents("Rs.50")); assertEquals(123456L, parseCents("1 234,56 €"))
        assertEquals(1250L, parseTypedAmount("12,5")); assertNull(parseTypedAmount("0")); assertNull(parseTypedAmount("-3"))
        for ((typed, want) in mapOf("1,200" to 120000L, "2,500" to 250000L, "1,234.56" to 123456L, "1.234,56" to 123456L, "1200" to 120000L, "12." to 1200L, ".5" to 50L, "999,999.99" to 99999999L))
            assertEquals(typed, want, parseTypedAmount(typed))
        for (bad in listOf("1,20,0", "12,3456", "1.2.3", "1,2345", "1000000", ",", ".")) assertNull(bad, parseTypedAmount(bad))
        assertNull(parseTypedAmount("1.234")); assertNull(parseTypedAmount("1e9")); assertNull(parseTypedAmount(""))
        assertEquals("$1,248.05", money(124805, "$"))
    }

    @Test fun statementTextBecomesAReadableName() {
        assertEquals("Hulu", displayName("HULU 877-8244858 CA"))
        assertEquals("Corner Bakery", displayName("SQ *CORNER BAKERY, LLC"))
        assertEquals("Trader Joe's", displayName("Trader Joe's"))
    }
}
