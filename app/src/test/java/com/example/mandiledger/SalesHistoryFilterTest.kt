package com.example.mandiledger

import com.example.mandiledger.core.db.PartyOutstandingBalance
import com.example.mandiledger.core.db.PartyType
import com.example.mandiledger.core.db.ProductName
import com.example.mandiledger.core.db.SaleListItem
import com.example.mandiledger.events.LedgerListUiState
import com.example.mandiledger.events.PartyLedgerRow
import com.example.mandiledger.sales.SalesHistoryUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class SalesHistoryFilterTest {
    @Test
    fun historyFiltersInclusiveDatesCustomersAndPaiseAmountBounds() {
        val state = SalesHistoryUiState(
            sales = listOf(
                sale(id = 1, date = 10, partyId = 4, totalPaise = 5_000),
                sale(id = 2, date = 11, partyId = 4, totalPaise = 10_000),
                sale(id = 3, date = 11, partyId = 8, totalPaise = 15_000),
                sale(id = 4, date = 12, partyId = 4, totalPaise = 10_000)
            ),
            selectedCustomerId = 4,
            startEpochDay = 10,
            endEpochDay = 11,
            minimumAmountRupees = "50",
            maximumAmountRupees = "100"
        )

        assertEquals(listOf(1L, 2L), state.filteredSales.map { it.id })
    }

    @Test
    fun ledgerFiltersBalancesByInclusiveAmountBounds() {
        val state = LedgerListUiState(
            rows = listOf(
                ledgerRow(1, 4_999),
                ledgerRow(2, 5_000),
                ledgerRow(3, 10_000),
                ledgerRow(4, 10_001)
            ),
            minimumAmountRupees = "50",
            maximumAmountRupees = "100"
        )

        assertEquals(listOf(2L, 3L), state.filteredRows.map { it.party.partyId })
    }

    @Test
    fun ledgerSearchFiltersPartyNameAndBlankAmountBoundsStayOptional() {
        val state = LedgerListUiState(
            rows = listOf(
                ledgerRow(1, 4_999),
                ledgerRow(2, 5_000)
            ),
            searchQuery = "party 2"
        )

        assertEquals(listOf(2L), state.filteredRows.map { it.party.partyId })
    }

    private fun sale(id: Long, date: Int, partyId: Long, totalPaise: Long) = SaleListItem(
        id = id,
        date = date,
        partyId = partyId,
        partyName = "Customer $partyId",
        productName = ProductName.ONION,
        variantName = null,
        qtyBags = 1,
        qtyKg = 0,
        soldInKg = false,
        ratePerBagPaise = totalPaise,
        totalPaise = totalPaise,
        notes = null,
        editHistoryNote = null
    )

    private fun ledgerRow(id: Long, balancePaise: Long) = PartyLedgerRow(
        party = PartyOutstandingBalance(
            partyId = id,
            name = "Party $id",
            type = PartyType.CUSTOMER,
            outstandingPaise = balancePaise,
            oldestUnpaidDate = null
        ),
        daysOverdue = null
    )
}
