package io.github.aarongunasingh.renewleaf.domain

import io.github.aarongunasingh.renewleaf.data.Transaction
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.time.LocalDate
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

class CsvException(message: String) : Exception(message)

data class CsvResult(val transactions: List<Transaction>, val moneyIn: Int, val unreadable: Int) {
    /** What was understood from the file, so a wrong guess about dates or signs shows before anything is saved. */
    fun summary(symbol: String): String {
        val days = DateTimeFormatter.ofPattern("MMM d, yyyy")
        val counted = transactions.filterNot { it.hidden }.ifEmpty { transactions }
        val largest = counted.maxBy { it.amountCents }
        val bills = transactions.count { it.hidden }
        fun rows(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
        return listOfNotNull(
            transactions.minOf { it.date }.format(days) + " to " + transactions.maxOf { it.date }.format(days) + ".",
            "${money(counted.sumOf { it.amountCents }, symbol)} in total. The largest is ${largest.merchant} at ${money(largest.amountCents, symbol)}.",
            if (bills > 0) rows(bills, "card payment", "card payments") + " will be hidden, so what you bought with the card isn't counted twice." else null,
            if (moneyIn > 0) rows(moneyIn, "row of money coming in is", "rows of money coming in are") + " left out." else null,
            if (unreadable > 0) rows(unreadable, "row", "rows") + " couldn't be read." else null,
        ).joinToString("\n\n")
    }
}

/** Bank files are UTF-8, or UTF-16 with a byte order mark (Excel), or else the old Windows encoding. */
fun decodeText(bytes: ByteArray): String {
    val mark = bytes.take(2).map { it.toInt() and 0xFF }
    if (mark == listOf(0xFF, 0xFE) || mark == listOf(0xFE, 0xFF)) return bytes.toString(Charsets.UTF_16)
    return try { Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString() } catch (_: CharacterCodingException) { bytes.toString(charset("windows-1252")) }
}

/** Splits CSV text into rows, honouring quoted fields, doubled quotes and line breaks inside quotes. */
fun parseCsv(text: String): List<List<String>> {
    // European exports separate with ';' because their decimals use a comma.
    val head = text.lineSequence().take(5).joinToString("\n")
    val separator = listOf(',', ';', '\t').maxBy { d -> head.count { it == d } }
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var i = 0
    fun endField() { row.add(field.toString().trim()); field.clear() }
    fun endRow() { endField(); if (row.any { it.isNotEmpty() }) rows.add(row); row = mutableListOf() }
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
            quoted && c == '"' -> quoted = false
            quoted -> field.append(c)
            // Only a quote that opens a field counts. Anywhere else it is an inch mark.
            c == '"' && field.isBlank() -> quoted = true
            c == separator -> endField()
            c == '\n' -> endRow()
            c != '\r' && c != '\uFEFF' -> field.append(c)
        }
        i++
    }
    if (quoted) throw CsvException("This file is damaged or incomplete: a quote mark is never closed.")
    if (field.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

private val NUMBER = Regex("""(?<!\p{L})[.,]\d+|\d[\d.,]*""")
private fun numberIn(raw: String): String? = NUMBER.find(raw.filterNot { it.isWhitespace() || it == '\'' || it == '’' })?.value?.trimEnd('.', ',')

/** The decimal mark a number gives away, or null for "12" and for "1,234", which could be read either way. */
private fun decimalMark(number: String): Char? {
    val marks = number.filterNot(Char::isDigit)
    val last = marks.lastOrNull() ?: return null
    return when {
        marks.toSet().size > 1 -> last
        marks.length > 1 -> if (last == ',') '.' else ','
        number.length - number.indexOf(last) != 4 || number.startsWith("0") -> last
        else -> null
    }
}

/** Reads "$1,234.56", "(12.00)", "-12" and "1.234,56" as cents. Null when it is not an amount. [columnMark] settles "1.234". */
fun parseCents(raw: String, columnMark: Char? = null): Long? {
    val number = numberIn(raw) ?: return null
    val cut = (decimalMark(number) ?: columnMark)?.let(number::lastIndexOf)?.takeIf { it >= 0 } ?: number.length
    val plain = number.take(cut).filter(Char::isDigit).ifEmpty { "0" } + "." + number.drop(cut + 1).ifEmpty { "0" }
    val cents = runCatching { BigDecimal(plain).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact() }.getOrNull() ?: return null
    return if ('(' in raw || '-' in raw || '−' in raw) -cents else cents
}

// ponytail: English month names only; add the phone's language when someone needs a file written that way.
private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
private val DIGITS = Regex("\\d+")
private val WORDS = Regex("\\p{L}+")

private fun parseDate(raw: String, dayFirst: Boolean): LocalDate? {
    val s = raw.trim()
    fun date(year: Int, month: Int, day: Int) = runCatching { LocalDate.of(if (year < 100) 2000 + year else year, month, day) }.getOrNull()
    if (s.length == 8 && s.all(Char::isDigit)) return date(s.take(4).toInt(), s.substring(4, 6).toInt(), s.drop(6).toInt())
    val n = DIGITS.findAll(s).mapNotNull { it.value.toIntOrNull() }.toList()
    val month = WORDS.findAll(s.lowercase()).map { MONTHS.indexOf(it.value.take(3)) + 1 }.firstOrNull { it > 0 }
    return when {
        month != null && n.size >= 2 -> if (n[0] > 31) date(n[0], month, n[1]) else date(n[1], month, n[0])
        n.size < 3 -> null
        n[0] > 31 -> date(n[0], n[1], n[2])
        dayFirst -> date(n[2], n[1], n[0])
        else -> date(n[2], n[0], n[1])
    }
}

/** The same day of the month at uneven gaps, such as 12 March, 12 April and 12 December: the sign of days and months swapped. */
private fun looksSwapped(dates: List<LocalDate?>): Boolean {
    val days = dates.filterNotNull().distinct().sorted()
    return days.distinctBy { it.dayOfMonth }.size == 1 && days.zipWithNext { a, b -> ChronoUnit.MONTHS.between(a, b) }.distinct().size > 1
}

/**
 * 03/04 could be either way round, so the whole column decides: the order that makes more rows real dates, then day
 * first when written with dots, then the order this phone uses unless that looks wrong.
 */
private fun parseDates(raw: List<String>): List<LocalDate?> {
    val dots = raw.any { it.count { c -> c == '.' } == 2 }
    val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, Locale.getDefault())
    val dayFirst = dots || pattern.indexOf('d') < pattern.indexOf('M')
    val usual = raw.map { parseDate(it, dayFirst) }
    val other = raw.map { parseDate(it, !dayFirst) }
    val worse = compareValues(usual.count { it == null }, other.count { it == null })
    return if (worse > 0 || worse == 0 && !dots && looksSwapped(usual)) other else usual
}

private val OUT = setOf("debit", "dr", "db", "d", "check", "withdrawal")
private val IN = setOf("credit", "cr", "c", "deposit", "dslip")
/** Money in, whichever sign the bank gives it. "Directpay" is Discover's word for paying the card. */
private val REFUND = Regex("""\b(refund|reversal|(?<!purchase.{0,20})cash ?back|payment received|thank you|directpay)\b""", RegexOption.IGNORE_CASE)
/** Money in when positive. A negative one is a payment out, such as a pension contribution. */
private val PAY = Regex("""\b(salary|wages|payroll|pension|deposit|dividend|interest (paid|earned|payment|credit))\b""", RegexOption.IGNORE_CASE)
private val CARD_BILL = Regex("""\b(credit (card|crd)|cardmember|amex|american express|discover|barclaycard|capital one(?! auto)|citi ?card)\b(?!.*purchase).*(pay|pmt|pymt)""", RegexOption.IGNORE_CASE)

/** Turns a bank's CSV export into spending transactions. Money coming in (refunds, salary) is left out. */
fun importCsv(text: String, accountId: Long?): CsvResult {
    val rows = parseCsv(text)
    val headerIndex = rows.indexOfFirst { r -> r.any { "date" in it.lowercase() } && r.size >= 3 }
    if (headerIndex < 0) throw CsvException("No date column found. Choose a CSV file exported from your bank.")
    val header = rows[headerIndex].map { it.lowercase() }
    val body = rows.drop(headerIndex + 1).ifEmpty { throw CsvException("No purchases found in this file.") }
    fun cells(column: Int) = body.map { it.getOrElse(column) { "" } }
    fun column(vararg names: String, ok: (Int) -> Boolean = { true }) =
        names.firstNotNullOfOrNull { n -> header.indices.filter { n in header[it] && ok(it) }.minByOrNull { header[it] != n } }
    val holdsAmounts = { c: Int -> "date" !in header[c] && "card" !in header[c] && cells(c).any { numberIn(it) != null } }

    val date = column("transaction date", "date")!!
    val merchant = column("merchant", "description", "payee", "name", "details", "memo")
        ?: throw CsvException("No description column found in this file.")
    fun named(column: Int, vararg words: String) = words.any { it in header[column] }
    val debit = column("debit", "withdrawal", "money out", "paid out") { holdsAmounts(it) && !named(it, "credit") }
    val amount = debit ?: column("amount", "value") { holdsAmounts(it) && (named(it, "debit") || !named(it, "credit", "deposit", "money in", "paid in")) }
        ?: throw CsvException(if (header.indices.any { named(it, "debit", "withdrawal", "money out", "paid out") }) "No purchases found in this file." else "No amount column found in this file.")

    val dates = parseDates(cells(date))
    if (dates.all { it == null }) throw CsvException("The dates in this file couldn't be read.")
    val names = cells(merchant).map { it.replace(Regex("\\s+"), " ").take(80) }
    val columnMark = cells(amount).firstNotNullOfOrNull { cell -> numberIn(cell)?.let(::decimalMark) }
    // In a debit column an empty cell means the money came in.
    val cents = cells(amount).map { if (debit != null && it.isBlank()) 0 else parseCents(it, columnMark) }

    // Some banks write Debit or Credit beside the amount, or "Dr" and "Cr" after it.
    val wordColumn = header.indices.firstOrNull { c ->
        val words = cells(c).map(String::lowercase).filter(String::isNotEmpty)
        words.isNotEmpty() && words.all { it in OUT || it in IN } && ("debit" in header[c] || "credit" in header[c] || words.any { it.startsWith("debit") || it.startsWith("credit") || it == "dr" || it == "cr" })
    }
    val words = wordColumn?.let(::cells) ?: cells(amount).map { cell -> cell.takeLastWhile(Char::isLetter).takeIf { it.length == 2 }.orEmpty() }
    // Otherwise the sign tells, and banks disagree on it. Rows that are clearly income count for more than the majority.
    val spendingIsNegative = body.indices.sumOf { i ->
        val sign = cents[i]?.compareTo(0) ?: 0
        sign * (if (REFUND.containsMatchIn(names[i]) || sign > 0 && PAY.containsMatchIn(names[i])) 3 else -1)
    } >= 0

    val seen = mutableMapOf<String, Int>()
    var moneyIn = 0
    var unreadable = 0
    val result = body.indices.mapNotNull { i ->
        val word = words[i].lowercase()
        val value = cents[i]?.let { if (debit != null || word in OUT) abs(it) else if (word in IN) 0 else if (spendingIsNegative) -it else it }
        val day = dates[i]
        if (day == null || value == null || names[i].isEmpty()) { unreadable++; return@mapNotNull null }
        if (value <= 0) { moneyIn++; return@mapNotNull null }
        // Two identical coffees on one day are both real, so number repeats within the file.
        val base = "$accountId|$day|${names[i]}|$value"
        val n = seen.merge(base, 1, Int::plus)
        // Paying a card bill is not spending again: the purchases are in the card's own file.
        Transaction(merchant = names[i], amountCents = value, date = day, accountId = accountId, importKey = "$base|$n", hidden = CARD_BILL.containsMatchIn(names[i]))
    }
    if (result.isEmpty()) throw CsvException("No purchases found in this file.")
    return CsvResult(result, moneyIn, unreadable)
}
