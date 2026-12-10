package com.example.mandiledger.core.ui

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

fun formatPaise(paise: Long): String =
    NumberFormat.getCurrencyInstance(
        Locale.Builder().setLanguage("en").setRegion("IN").build()
    ).format(BigDecimal.valueOf(paise, 2))

fun parseRupeesToPaise(value: String): Long? {
    if (value.isBlank()) return null
    return try {
        BigDecimal(value)
            .movePointRight(2)
            .setScale(0, RoundingMode.UNNECESSARY)
            .longValueExact()
            .takeIf { it >= 0 }
    } catch (_: NumberFormatException) {
        null
    } catch (_: ArithmeticException) {
        null
    }
}

fun String.asMoneyInput(): String =
    filter { it.isDigit() || it == '.' }.let { input ->
        val dot = input.indexOf('.')
        if (dot < 0) input else input.take(dot + 1) + input.drop(dot + 1).replace(".", "").take(2)
    }

fun paiseAsInput(paise: Long): String =
    BigDecimal.valueOf(paise, 2).stripTrailingZeros().toPlainString()
