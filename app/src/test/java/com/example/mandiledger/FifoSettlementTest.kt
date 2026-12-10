package com.example.mandiledger

import com.example.mandiledger.core.db.UnpaidInvoice
import com.example.mandiledger.core.db.allocatePaymentFifo
import org.junit.Assert.assertEquals
import org.junit.Test

class FifoSettlementTest {
    @Test
    fun paymentSettlesOldestInvoiceThenContinuesToNext() {
        val result = allocatePaymentFifo(
            amountPaise = 1_200,
            invoicesOldestFirst = listOf(
                UnpaidInvoice(invoiceId = 10, remainingPaise = 700),
                UnpaidInvoice(invoiceId = 11, remainingPaise = 800)
            )
        )

        assertEquals(
            listOf(
                com.example.mandiledger.core.db.InvoiceAllocation(10, 700),
                com.example.mandiledger.core.db.InvoiceAllocation(11, 500)
            ),
            result.allocations
        )
        assertEquals(0L, result.unallocatedPaise)
    }

    @Test
    fun amountBeyondInvoicesIsReportedForOpeningBalance() {
        val result = allocatePaymentFifo(
            amountPaise = 1_000,
            invoicesOldestFirst = listOf(UnpaidInvoice(invoiceId = 10, remainingPaise = 400))
        )

        assertEquals(400L, result.allocations.single().amountPaise)
        assertEquals(600L, result.unallocatedPaise)
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroPaymentIsRejected() {
        allocatePaymentFifo(0, emptyList())
    }
}
