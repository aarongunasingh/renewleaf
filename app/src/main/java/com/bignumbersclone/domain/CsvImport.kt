package com.bignumbersclone.domain

import com.bignumbersclone.data.Transaction
import java.math.BigDecimal
import java.time.DateTimeException
import java.time.LocalDate

class CsvException(message: String) : Exception(message)

data class CsvResult(val transactions: List<Transaction>, val skippedRows: Int)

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
            c == '"' -> quoted = !quoted
            quoted -> field.append(c)
            c == separator -> endField()
            c == '\n' -> endRow()
            c != '\r' && c != '\uFEFF' -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

/** Reads "$1,234.56", "(12.00)", "-12" and "1.234,56" as cents. Null when it is not an amount. */
fun parseCents(raw: String): Long? {
    val s = raw.trim()
    if (s.none(Char::isDigit)) return null
    val negative = s.startsWith("(") || '-' in s || '−' in s
    var digits = s.filter { it.isDigit() || it == '.' || it == ',' }
    val decimal = maxOf(digits.lastIndexOf('.'), digits.lastIndexOf(','))
    // A final separator followed by one or two digits is the decimal point; anything else groups thousands.
    digits = if (decimal >= 0 && digits.length - decimal - 1 in 1..2) {
        digits.take(decimal).filter(Char::isDigit) + "." + digits.drop(decimal + 1)
    } else digits.filter(Char::isDigit)
    val cents = runCatching { BigDecimal(digits).movePointRight(2).longValueExact() }.getOrNull() ?: return null
    return if (negative) -cents else cents
}

private fun parseDates(raw: List<String>): List<LocalDate?> {
    val parts = raw.map { s -> s.take(10).split('/', '-', '.', ' ').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 3 } }
    // 03/04 is ambiguous, so let the whole column decide: a first number above 12 can only be a day.
    val dayFirst = parts.any { p -> p != null && p[0] in 13..31 }
    return parts.map { p ->
        if (p == null) return@map null
        val (a, b, c) = p
        try {
            when {
                a > 31 -> LocalDate.of(a, b, c)
                dayFirst -> LocalDate.of(if (c < 100) 2000 + c else c, b, a)
                else -> LocalDate.of(if (c < 100) 2000 + c else c, a, b)
            }
        } catch (_: DateTimeException) { null }
    }
}

/** Turns a bank's CSV export into spending transactions. Money coming in (refunds, salary) is left out. */
fun importCsv(text: String, accountId: Long?): CsvResult {
    val rows = parseCsv(text)
    val headerIndex = rows.indexOfFirst { r -> r.any { "date" in it.lowercase() } && r.size >= 3 }
    if (headerIndex < 0) throw CsvException("No date column found. Choose a CSV file exported from your bank.")
    val header = rows[headerIndex].map { it.lowercase() }
    fun column(vararg names: String) = names.firstNotNullOfOrNull { n -> header.indexOfFirst { n in it }.takeIf { it >= 0 } }

    val date = column("transaction date", "date")!!
    val merchant = column("merchant", "description", "payee", "name", "details", "memo")
        ?: throw CsvException("No description column found in this file.")
    val debit = column("debit", "withdrawal", "money out", "paid out")
    val amount = debit ?: column("amount", "value") ?: throw CsvException("No amount column found in this file.")

    val body = rows.drop(headerIndex + 1)
    val dates = parseDates(body.map { it.getOrElse(date) { "" } })
    val cents = body.map { parseCents(it.getOrElse(amount) { "" }) }
    // Banks disagree on the sign of a purchase. The more common sign in the file is the spending.
    val spendingIsNegative = debit == null && cents.count { it != null && it < 0 } > cents.count { it != null && it > 0 }

    val seen = mutableMapOf<String, Int>()
    var skipped = 0
    val result = body.indices.mapNotNull { i ->
        val name = body[i].getOrElse(merchant) { "" }.replace(Regex("\\s+"), " ").take(80)
        val value = cents[i]?.let { if (spendingIsNegative) -it else it }?.let { if (debit != null) kotlin.math.abs(it) else it }
        val day = dates[i]
        if (day == null || value == null || value <= 0 || name.isEmpty()) { skipped++; return@mapNotNull null }
        // Two identical coffees on one day are both real, so number repeats within the file.
        val base = "$accountId|$day|$name|$value"
        val n = seen.merge(base, 1, Int::plus)
        Transaction(merchant = name, amountCents = value, date = day, accountId = accountId, importKey = "$base|$n")
    }
    if (result.isEmpty()) throw CsvException("No purchases found in this file.")
    return CsvResult(result, skipped)
}
