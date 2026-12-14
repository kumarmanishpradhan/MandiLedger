package com.example.mandiledger

import com.example.mandiledger.purchases.PurchaseEntryUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PurchasePricingTest {
    @Test
    fun equalWeightBagsUsePerBagRate() {
        val state = PurchaseEntryUiState(
            quantityBags = "2",
            bagWeightsKg = listOf("50", "50.0"),
            ratePerBagRupees = "1000"
        )

        assertFalse(state.usesPerKgPricing)
        assertEquals(200_000L, state.totalPaise)
    }

    @Test
    fun differentWeightBagsUseCombinedWeightAndPerKgRate() {
        val state = PurchaseEntryUiState(
            quantityBags = "2",
            bagWeightsKg = listOf("40.5", "50"),
            usesPerKgPricing = true,
            ratePerBagRupees = "20"
        )

        assertTrue(state.usesPerKgPricing)
        assertEquals(181_000L, state.totalPaise)
    }

    @Test
    fun perKgTotalRoundsFractionalPaiseHalfUp() {
        val state = PurchaseEntryUiState(
            quantityBags = "2",
            bagWeightsKg = listOf("0.5", "1"),
            usesPerKgPricing = true,
            ratePerBagRupees = "0.01"
        )

        assertEquals(2L, state.totalPaise)
    }
}
