package com.example.mandiledger.core.db

data class UnpaidInvoice(
    val invoiceId: Long,
    val remainingPaise: Long
)

data class InvoiceAllocation(
    val invoiceId: Long,
    val amountPaise: Long
)

data class FifoSettlement(
    val allocations: List<InvoiceAllocation>,
    val unallocatedPaise: Long
)

fun allocatePaymentFifo(
    amountPaise: Long,
    invoicesOldestFirst: List<UnpaidInvoice>
): FifoSettlement {
    require(amountPaise > 0) { "Payment must be greater than zero." }
    require(invoicesOldestFirst.all { it.remainingPaise > 0 }) {
        "Only invoices with an outstanding balance can be settled."
    }

    var remainingPayment = amountPaise
    val allocations = buildList {
        for (invoice in invoicesOldestFirst) {
            if (remainingPayment == 0L) break
            val allocated = minOf(remainingPayment, invoice.remainingPaise)
            add(InvoiceAllocation(invoice.invoiceId, allocated))
            remainingPayment -= allocated
        }
    }
    return FifoSettlement(allocations, remainingPayment)
}
