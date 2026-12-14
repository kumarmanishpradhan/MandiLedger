package com.example.mandiledger

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.mandiledger.core.db.EventEntity
import com.example.mandiledger.core.db.EventType
import com.example.mandiledger.core.db.MandiLedgerDatabase
import com.example.mandiledger.core.db.PartyEntity
import com.example.mandiledger.core.db.PartySegment
import com.example.mandiledger.core.db.PartyType
import com.example.mandiledger.core.db.PaymentAllocationEntity
import com.example.mandiledger.core.db.PaymentDirection
import com.example.mandiledger.core.db.PaymentEntity
import com.example.mandiledger.core.db.PaymentMode
import com.example.mandiledger.core.db.ProductEntity
import com.example.mandiledger.core.db.ProductName
import com.example.mandiledger.core.db.PurchaseEntity
import com.example.mandiledger.core.db.SaleEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class ExportDaoTest {
    private lateinit var database: MandiLedgerDatabase

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            MandiLedgerDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun mlDatasetIncludesSqlGeneratedPaymentHistoryAndRecurringEventFeatures() = runBlocking {
        val created = LocalDate.of(2025, 1, 1).toEpochDay().toInt()
        val januarySaleDate = LocalDate.of(2026, 1, 1).toEpochDay().toInt()
        val paymentDate = januarySaleDate + 35
        val marchSaleDate = LocalDate.of(2026, 3, 1).toEpochDay().toInt()
        val partyId = database.partyDao().insert(
            PartyEntity(
                name = "Customer, \"A\"",
                phone = null,
                type = PartyType.CUSTOMER,
                segment = PartySegment.B2B,
                creditLimitPaise = 0,
                isTrusted = false,
                openingBalancePaise = 300,
                createdAt = created
            )
        )
        val productId = database.productDao().insert(
            ProductEntity(name = ProductName.POTATO, bagWeightKg = 50)
        )
        val previousSaleId = database.saleDao().insert(
            SaleEntity(
                date = januarySaleDate,
                partyId = partyId,
                productId = productId,
                qtyBags = 2,
                ratePerBagPaise = 1_000,
                totalPaise = 2_000,
                paidPaise = 100,
                paymentMode = PaymentMode.CREDIT,
                notes = null
            )
        )
        val paymentId = database.paymentDao().insert(
            PaymentEntity(
                date = paymentDate,
                partyId = partyId,
                amountPaise = 1_900,
                direction = PaymentDirection.RECEIVED,
                mode = PaymentMode.CASH,
                notes = null
            )
        )
        database.paymentDao().insertAllocations(
            listOf(
                PaymentAllocationEntity(
                    paymentId = paymentId,
                    saleId = previousSaleId,
                    purchaseId = null,
                    amountPaise = 1_900
                )
            )
        )
        database.saleDao().insert(
            SaleEntity(
                date = marchSaleDate,
                partyId = partyId,
                productId = productId,
                qtyBags = 3,
                ratePerBagPaise = 1_200,
                totalPaise = 3_600,
                paidPaise = 0,
                paymentMode = PaymentMode.CREDIT,
                notes = null
            )
        )
        database.eventDao().insert(
            EventEntity(
                date = LocalDate.of(2024, 3, 1).toEpochDay().toInt(),
                name = "Annual festival",
                type = EventType.FESTIVAL,
                impactNote = null,
                repeatsYearly = true
            )
        )

        val row = database.exportDao().mlDataset(marchSaleDate, marchSaleDate).single()

        assertEquals("2026-03-01", row.date)
        assertTrue(row.isEvent)
        assertEquals("FESTIVAL", row.eventType)
        assertEquals(35, database.exportDao().mlDataset(januarySaleDate, januarySaleDate)
            .single().daysToFullPayment)
        assertEquals(300L, row.partyPriorOutstandingPaise)
        assertEquals(1, row.partyPriorLatePayments)
        assertEquals(2.0, row.partyAvgMonthlyBags!!, 0.0)
        assertEquals(marchSaleDate - created, row.partyAgeDays)
        assertNull(row.daysToFullPayment)
    }

    @Test
    fun weeklyReportReturnsPeriodSalesAndCurrentOutstandingParties() = runBlocking {
        val weekStart = LocalDate.of(2026, 4, 6).toEpochDay().toInt()
        val weekEnd = weekStart + 6
        val customerId = database.partyDao().insert(
            PartyEntity(
                name = "Customer with credit",
                phone = "111",
                type = PartyType.CUSTOMER,
                segment = PartySegment.B2B,
                creditLimitPaise = 0,
                isTrusted = false,
                createdAt = weekStart
            )
        )
        val supplierId = database.partyDao().insert(
            PartyEntity(
                name = "Supplier unpaid",
                phone = "222",
                type = PartyType.SUPPLIER,
                segment = PartySegment.B2B,
                creditLimitPaise = 0,
                isTrusted = false,
                createdAt = weekStart
            )
        )
        val productId = database.productDao().insert(
            ProductEntity(name = ProductName.ONION, bagWeightKg = 50)
        )
        database.saleDao().insert(
            SaleEntity(
                date = weekStart,
                partyId = customerId,
                productId = productId,
                qtyBags = 2,
                ratePerBagPaise = 10_000,
                totalPaise = 20_000,
                paidPaise = 1_000,
                discountPaise = 1_000,
                paymentMode = PaymentMode.CREDIT,
                notes = null
            )
        )
        database.saleDao().insert(
            SaleEntity(
                date = weekEnd + 1,
                partyId = customerId,
                productId = productId,
                qtyBags = 1,
                ratePerBagPaise = 5_000,
                totalPaise = 5_000,
                paidPaise = 0,
                paymentMode = PaymentMode.CREDIT,
                notes = null
            )
        )
        database.purchaseDao().insert(
            PurchaseEntity(
                date = weekStart,
                supplierId = supplierId,
                productId = productId,
                qtyBags = 3,
                totalWeightGrams = 150_000,
                ratePerBagPaise = 10_000,
                totalPaise = 30_000,
                paidPaise = 5_000,
                notes = null
            )
        )
        database.paymentDao().insert(
            PaymentEntity(
                date = weekEnd,
                partyId = customerId,
                amountPaise = 4_000,
                direction = PaymentDirection.RECEIVED,
                mode = PaymentMode.CASH,
                notes = null
            )
        )
        database.paymentDao().insert(
            PaymentEntity(
                date = weekEnd,
                partyId = supplierId,
                amountPaise = 7_000,
                direction = PaymentDirection.PAID,
                mode = PaymentMode.CASH,
                notes = null
            )
        )

        val summary = database.exportDao().salesSummary(weekStart, weekEnd)
        val customerCredit = database.exportDao().customersWithOutstandingCredit().single()
        val supplierPayable = database.exportDao().suppliersWithOutstandingPayables().single()

        assertEquals(1, summary.saleCount)
        assertEquals(20_000L, summary.totalSalesPaise)
        assertEquals(1_000L, summary.discountPaise)
        assertEquals(customerId, customerCredit.partyId)
        assertEquals(19_000L, customerCredit.outstandingPaise)
        assertEquals(supplierId, supplierPayable.partyId)
        assertEquals(18_000L, supplierPayable.outstandingPaise)
    }
}
