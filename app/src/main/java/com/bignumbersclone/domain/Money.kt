package com.bignumbersclone.domain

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

/** Typed amounts: "12", "12.5", "12,50". Null when empty, zero, negative, too precise or absurdly large. */
fun parseTypedAmount(text: String): Long? {
    val value = runCatching { BigDecimal(text.trim().replace(',', '.')) }.getOrNull() ?: return null
    val cents = runCatching { value.movePointRight(2).longValueExact() }.getOrNull() ?: return null
    return cents.takeIf { it in 1..99_999_999 }
}
