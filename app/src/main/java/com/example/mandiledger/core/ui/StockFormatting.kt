package com.example.mandiledger.core.ui

import java.math.BigDecimal

fun formatStockGrams(grams: Long): String =
    BigDecimal.valueOf(grams).movePointLeft(3).stripTrailingZeros().toPlainString()

fun formatQuantityMilli(quantityMilli: Long): String =
    BigDecimal.valueOf(quantityMilli).movePointLeft(3).stripTrailingZeros().toPlainString()
