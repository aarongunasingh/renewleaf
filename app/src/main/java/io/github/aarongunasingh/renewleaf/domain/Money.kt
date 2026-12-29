package io.github.aarongunasingh.renewleaf.domain

import java.math.BigDecimal
import java.util.Locale

/** Currencies offered in Settings. All of them use two decimal places. */
val CURRENCIES = linkedMapOf(
    "USD" to "$", "CAD" to "$", "AUD" to "$", "NZD" to "$", "SGD" to "$", "EUR" to "€", "GBP" to "£",
    "INR" to "₹", "LKR" to "Rs", "CHF" to "Fr", "SEK" to "kr", "BRL" to "R$", "MXN" to "$", "ZAR" to "R",
)

fun wholePart(cents: Long): String = String.format(Locale.US, "%,d", cents / 100)
fun centsPart(cents: Long): String = String.format(Locale.US, "%02d", cents % 100)
fun money(cents: Long, symbol: String): String = "$symbol${wholePart(cents)}.${centsPart(cents)}"

private val PLAIN = Regex("""\d+([.,]\d{0,2})?|[.,]\d{1,2}""")
private val GROUPED = Regex("""\d{1,3}(,\d{2,3})*,\d{3}(\.\d{1,2})?|\d{1,3}(\.\d{3})+,\d{1,2}""")

/** Typed amounts: "12", "12.5", "12,50", "1,200", "1.234,56". Null when empty, zero, negative, unclear or absurdly large. */
fun parseTypedAmount(text: String): Long? {
    val s = text.trim()
    val mark = s.lastIndexOfAny(charArrayOf('.', ','))
    val plain = when {
        PLAIN.matches(s) -> s.replace(',', '.')
        !GROUPED.matches(s) -> return null
        s.length - mark > 3 -> s.filter(Char::isDigit)
        else -> s.take(mark).filter(Char::isDigit) + "." + s.drop(mark + 1)
    }
    val cents = runCatching { BigDecimal(plain).movePointRight(2).longValueExact() }.getOrNull() ?: return null
    return cents.takeIf { it in 1..99_999_999 }
}
