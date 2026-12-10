package com.example.mandiledger

import com.example.mandiledger.sales.paiseToRupeesInput
import com.example.mandiledger.sales.parseRupeesToPaise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SalesMoneyTest {
    @Test
    fun rupeesConvertToPaiseWithoutFloatingPoint() {
        assertEquals(123_456L, parseRupeesToPaise("1234.56"))
        assertEquals(100L, parseRupeesToPaise("1"))
        assertEquals("1234.56", paiseToRupeesInput(123_456))
    }

    @Test
    fun invalidPrecisionAndOverflowAreRejected() {
        assertNull(parseRupeesToPaise("12.345"))
        assertNull(parseRupeesToPaise("-1"))
        assertNull(parseRupeesToPaise("999999999999999999999999"))
    }
}
