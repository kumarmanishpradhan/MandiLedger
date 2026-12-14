package com.example.mandiledger

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.mandiledger.core.db.MandiLedgerDatabase
import com.example.mandiledger.core.db.ExpenseCategory
import com.example.mandiledger.core.db.ExpenseEntity
import com.example.mandiledger.core.db.EventEntity
import com.example.mandiledger.core.db.EventType
import com.example.mandiledger.core.db.PartyEntity
import com.example.mandiledger.core.db.PartySegment
import com.example.mandiledger.core.db.PartyType
import com.example.mandiledger.core.db.PaymentDirection
import com.example.mandiledger.core.db.PaymentEntity
import com.example.mandiledger.core.db.PaymentMode
import com.example.mandiledger.core.db.ProductEntity
import com.example.mandiledger.core.db.ProductName
import com.example.mandiledger.core.db.PurchaseEntity
import com.example.mandiledger.core.db.SaleEntity
import com.example.mandiledger.sales.RoomCreditScorer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerDaoTest {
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
    fun outstandingBalancesIncludeUnpaidRecordsAndPaymentsOnly() = runBlocking {
        val customerId = database.partyDao().insert(party("Customer", PartyType.CUSTOMER))
        val supplierId = database.partyDao().insert(party("Supplier", PartyType.SUPPLIER))
        val productId = database.productDao().insert(
            ProductEntity(name = ProductName.POTATO, bagWeightKg = 50)
        )

        database.saleDao().insert(
            sale(date = 10, partyId = customerId, productId = productId, total = 10_000, paid = 3_000)
        )
        database.saleDao().insert(
            sale(
                date = 11,
                partyId = customerId,
                productId = productId,
                total = 99_000,
                paid = 0,
                isDeleted = true
            )
        )
        database.purchaseDao().insert(
            PurchaseEntity(
                date = 10,
                supplierId = supplierId,
                productId = productId,
                qtyBags = 1,
                ratePerBagPaise = 20_000,
                totalPaise = 20_000,
                paidPaise = 5_000,
                notes = null
            )
        )
        database.paymentDao().insert(
            payment(customerId, amount = 2_000, direction = PaymentDirection.RECEIVED)
        )
        database.paymentDao().insert(
            payment(supplierId, amount = 4_000, direction = PaymentDirection.PAID)
        )

        val balances = database.partyDao().observeOutstandingBalances().first()
            .associate { it.partyId to it.outstandingPaise }

        assertEquals(5_000L, balances[customerId])
        assertEquals(11_000L, balances[supplierId])
    }

    @Test
    fun purchasesAndSalesUpdateStockUsingPurchaseAverageBagWeight() = runBlocking {
        val supplierId = database.partyDao().insert(party("Supplier", PartyType.SUPPLIER))
        val customerId = database.partyDao().insert(party("Customer", PartyType.CUSTOMER))
        val productId = database.productDao().insert(
            ProductEntity(
                name = ProductName.ONION,
                variantName = "Mixed onion",
                bagWeightKg = 0,
                defaultSoldInKg = true
            )
        )
        database.purchaseDao().insertPurchaseWithBagWeights(
            PurchaseEntity(
                date = 1,
                supplierId = supplierId,
                productId = productId,
                qtyBags = 3,
                totalWeightGrams = 136_000,
                ratePerBagPaise = 10_000,
                totalPaise = 30_000,
                paidPaise = 30_000,
                notes = null
            ),
            bagWeightsGrams = listOf(45_000, 46_000, 45_000)
        )

        val initial = database.stockDao().observeAll().first().single { it.productId == productId }
        assertEquals(136_000L, initial.availableWeightGrams)
        assertEquals(3_000L, initial.availableBagEquivalentMilli)
        assertEquals(listOf(45_000L, 46_000L, 45_000L), initial.recordedBagWeightsGrams)
        assertEquals(1_102L, initial.bagEquivalentForKilograms(50))

        database.saleDao().insertSaleLines(
            listOf(
                SaleEntity(
                    date = 2,
                    partyId = customerId,
                    productId = productId,
                    qtyBags = 1,
                    ratePerBagPaise = 10_000,
                    totalPaise = 10_000,
                    paidPaise = 0,
                    paymentMode = PaymentMode.CREDIT,
                    notes = null
                )
            ),
            paidPaise = 0
        )
        val bagSale = database.saleDao().observeAll().first().single()
        assertEquals(45_333L, bagSale.stockWeightGrams)

        database.saleDao().insertSaleLines(
            listOf(
                SaleEntity(
                    date = 3,
                    partyId = customerId,
                    productId = productId,
                    qtyBags = 0,
                    qtyKg = 20,
                    soldInKg = true,
                    ratePerBagPaise = 1_000,
                    totalPaise = 20_000,
                    paidPaise = 0,
                    paymentMode = PaymentMode.CREDIT,
                    notes = null
                )
            ),
            paidPaise = 0
        )
        val remaining = database.stockDao().observeAll().first()
            .single { it.productId == productId }
        assertEquals(70_667L, remaining.availableWeightGrams)

        try {
            database.saleDao().insertSaleLines(
                listOf(
                    SaleEntity(
                        date = 4,
                        partyId = customerId,
                        productId = productId,
                        qtyBags = 0,
                        qtyKg = 71,
                        soldInKg = true,
                        ratePerBagPaise = 1_000,
                        totalPaise = 71_000,
                        paidPaise = 0,
                        paymentMode = PaymentMode.CREDIT,
                        notes = null
                    )
                ),
                paidPaise = 0
            )
            throw AssertionError("Overselling stock should be rejected.")
        } catch (expected: IllegalArgumentException) {
            assertEquals("Sale quantity exceeds available stock.", expected.message)
        }
        assertEquals(2, database.saleDao().observeAll().first().size)
    }

    @Test
    fun oldestUnpaidSaleDateIgnoresPaidAndDeletedSales() = runBlocking {
        val partyId = database.partyDao().insert(party("Customer", PartyType.CUSTOMER))
        val productId = database.productDao().insert(
            ProductEntity(name = ProductName.ONION, bagWeightKg = 40)
        )
        database.saleDao().insert(
            sale(date = 4, partyId = partyId, productId = productId, total = 1_000, paid = 1_000)
        )
        database.saleDao().insert(
            sale(date = 8, partyId = partyId, productId = productId, total = 1_000, paid = 0)
        )
        database.saleDao().insert(
            sale(
                date = 2,
                partyId = partyId,
                productId = productId,
                total = 1_000,
                paid = 0,
                isDeleted = true
            )
        )
        database.saleDao().insert(
            sale(date = 6, partyId = partyId, productId = productId, total = 1_000, paid = 0)
        )

        assertEquals(6, database.partyDao().oldestUnpaidSaleDate(partyId))
    }

    @Test
    fun softDeletedPaymentRestoresInvoiceBalanceAndCanBeUndone() = runBlocking {
        val partyId = database.partyDao().insert(party("Customer", PartyType.CUSTOMER))
        val productId = database.productDao().insert(
            ProductEntity(name = ProductName.POTATO, bagWeightKg = 50)
        )
        database.saleDao().insert(
            sale(date = 10, partyId = partyId, productId = productId, total = 1_000, paid = 0)
        )
        val paymentId = database.paymentDao().recordPaymentFifo(
            payment(partyId, amount = 400, direction = PaymentDirection.RECEIVED)
        )

        assertEquals(600L, database.partyDao().observeOutstandingBalances().first()
            .single { it.partyId == partyId }.outstandingPaise)
        assertEquals(1, database.paymentDao().softDelete(paymentId))
        assertEquals(
            1_000L,
            database.paymentDao().unpaidSalesFifo(partyId).single().remainingPaise
        )
        assertEquals(1, database.paymentDao().undoSoftDelete(paymentId))
        assertEquals(600L, database.partyDao().observeOutstandingBalances().first()
            .single { it.partyId == partyId }.outstandingPaise)
        assertTrue(
            database.paymentDao().paymentById(paymentId)?.editHistoryNote.orEmpty()
                .contains("Marked as deleted")
        )
        assertTrue(
            database.paymentDao().paymentById(paymentId)?.editHistoryNote.orEmpty()
                .contains("Restored from deleted items")
        )
    }

    @Test
    fun fifoPaymentAndSaleDiscountCanSettleSeveralInvoicesWithoutOverpayment() = runBlocking {
        val partyId = database.partyDao().insert(party("Customer", PartyType.CUSTOMER))
        val productId = database.productDao().insert(
            ProductEntity(name = ProductName.POTATO, bagWeightKg = 50)
        )
        val firstSale = database.saleDao().insert(
            sale(date = 10, partyId = partyId, productId = productId, total = 1_900, paid = 0)
        )
        val secondSale = database.saleDao().insert(
            sale(date = 11, partyId = partyId, productId = productId, total = 500, paid = 0)
        )
        val finalSale = database.saleDao().insert(
            sale(date = 12, partyId = partyId, productId = productId, total = 1_600, paid = 0)
        )

        database.paymentDao().recordPaymentFifo(
            payment(partyId, amount = 3_900, direction = PaymentDirection.RECEIVED)
        )
        val beforeWriteOff = database.saleDao().observeSaleList().first()
            .associateBy { it.id }
        assertEquals(0L, beforeWriteOff.getValue(firstSale).remainingPaise)
        assertEquals(0L, beforeWriteOff.getValue(secondSale).remainingPaise)
        assertEquals(100L, beforeWriteOff.getValue(finalSale).remainingPaise)
        assertEquals(
            100L,
            database.partyDao().observeOutstandingBalances().first()
                .single { it.partyId == partyId }.outstandingPaise
        )

        database.saleDao().applyDiscount(finalSale, 100, 20_000, "2026-12-14")

        assertEquals(
            0L,
            database.partyDao().observeOutstandingBalances().first()
                .single { it.partyId == partyId }.outstandingPaise
        )
        val settledSales = database.saleDao().observeSaleList().first().associateBy { it.id }
        assertEquals(100L, settledSales.getValue(finalSale).discountPaise)
        assertEquals(0L, settledSales.getValue(finalSale).remainingPaise)
    }

    @Test
    fun settlingSaleRecordsActualPaymentAndRemainingDiscountSeparately() = runBlocking {
        val partyId = database.partyDao().insert(party("Customer", PartyType.CUSTOMER))
        val productId = database.productDao().insert(
            ProductEntity(name = ProductName.ONION, bagWeightKg = 40)
        )
        val saleId = database.saleDao().insert(
            sale(date = 10, partyId = partyId, productId = productId, total = 2_000, paid = 0)
        )

        database.paymentDao().settleSale(
            saleId = saleId,
            paymentPaise = 1_500,
            mode = PaymentMode.UPI,
            date = 20,
            changedAt = "2026-12-14"
        )

        val sale = database.saleDao().observeSaleList().first().single()
        val payment = database.paymentDao().observeForParty(partyId).first().single()
        assertEquals(1_500L, payment.amountPaise)
        assertEquals(500L, sale.discountPaise)
        assertEquals(0L, sale.remainingPaise)
        assertEquals(
            0L,
            database.partyDao().observeOutstandingBalances().first()
                .single { it.partyId == partyId }.outstandingPaise
        )
    }

    @Test
    fun noteUpdatesAppendEditHistoryForSalesAndPayments() = runBlocking {
        val partyId = database.partyDao().insert(party("Customer", PartyType.CUSTOMER))
        val productId = database.productDao().insert(
            ProductEntity(name = ProductName.ONION, bagWeightKg = 40)
        )
        val saleId = database.saleDao().insert(
            sale(date = 10, partyId = partyId, productId = productId, total = 1_000, paid = 0)
                .copy(notes = "Original")
        )
        val paymentId = database.paymentDao().insert(
            payment(partyId, amount = 100, direction = PaymentDirection.RECEIVED)
                .copy(notes = "Cash")
        )

        database.saleDao().updateNotesWithHistory(saleId, "Corrected", "2026-12-10")
        database.paymentDao().updateNotesWithHistory(paymentId, "UPI transfer", "2026-12-10")

        assertEquals("Corrected", database.saleDao().saleById(saleId)?.notes)
        assertTrue(database.saleDao().saleById(saleId)?.editHistoryNote.orEmpty()
            .contains("Original to Corrected"))
        assertEquals("UPI transfer", database.paymentDao().paymentById(paymentId)?.notes)
        assertTrue(database.paymentDao().paymentById(paymentId)?.editHistoryNote.orEmpty()
            .contains("Cash to UPI transfer"))
    }

    @Test
    fun creditScorerIncludesNewSaleCreditInLimitCheck() = runBlocking {
        val partyId = database.partyDao().insert(
            party("Customer", PartyType.CUSTOMER).copy(creditLimitPaise = 1_000)
        )
        val productId = database.productDao().insert(
            ProductEntity(name = ProductName.POTATO, bagWeightKg = 50)
        )
        database.saleDao().insertSale(
            sale(date = 10, partyId = partyId, productId = productId, total = 900, paid = 0)
        )

        val assessment = RoomCreditScorer(database.partyDao()).assess(partyId, 200)

        assertEquals(900L, assessment?.outstandingPaise)
        assertEquals(1_100L, assessment?.projectedOutstandingPaise)
        assertTrue(assessment?.exceedsLimit == true)
    }

    @Test
    fun dailySummarySeparatesCashAndCreditAndExcludesDeletedRows() = runBlocking {
        val customerId = database.partyDao().insert(party("Customer", PartyType.CUSTOMER))
        val supplierId = database.partyDao().insert(party("Supplier", PartyType.SUPPLIER))
        val productId = database.productDao().insert(
            ProductEntity(name = ProductName.POTATO, bagWeightKg = 50)
        )
        database.saleDao().insert(
            sale(date = 20, partyId = customerId, productId = productId, total = 1_000, paid = 400)
                .copy(paymentMode = PaymentMode.CASH, qtyBags = 2)
        )
        database.saleDao().insert(
            sale(date = 20, partyId = customerId, productId = productId, total = 500, paid = 100)
                .copy(paymentMode = PaymentMode.UPI)
        )
        database.saleDao().insert(
            sale(
                date = 20,
                partyId = customerId,
                productId = productId,
                total = 9_000,
                paid = 0,
                isDeleted = true
            )
        )
        database.purchaseDao().insert(
            PurchaseEntity(
                date = 20,
                supplierId = supplierId,
                productId = productId,
                qtyBags = 1,
                ratePerBagPaise = 700,
                totalPaise = 700,
                paidPaise = 700,
                notes = null
            )
        )
        database.paymentDao().insert(
            payment(customerId, 300, PaymentDirection.RECEIVED).copy(date = 20)
        )
        database.paymentDao().insert(
            payment(customerId, 200, PaymentDirection.RECEIVED)
                .copy(date = 20, mode = PaymentMode.UPI)
        )
        database.expenseDao().insert(
            ExpenseEntity(
                date = 20,
                category = ExpenseCategory.TRANSPORT,
                amountPaise = 200,
                notes = null
            )
        )

        val summary = database.ledgerTotalsDao().observeDailySummary(20).first()

        assertEquals(3, summary.bagsSold)
        assertEquals(1_500L, summary.revenuePaise)
        assertEquals(700L, summary.cashReceivedPaise)
        assertEquals(1_000L, summary.creditGivenPaise)
        assertEquals(500L, summary.creditCollectedPaise)
        assertEquals(700L, summary.purchasesPaise)
        assertEquals(200L, summary.expensesPaise)
        assertEquals(600L, summary.estimatedNetProfitPaise)
    }

    @Test
    fun eventDaoPersistsAndUpdatesYearlyRepeat() = runBlocking {
        val eventDao = database.eventDao()
        val eventId = eventDao.insert(
            EventEntity(
                date = 20,
                name = "Festival",
                type = EventType.FESTIVAL,
                impactNote = null,
                repeatsYearly = true
            )
        )

        assertTrue(eventDao.observeAll().first().single().repeatsYearly)

        eventDao.save(
            EventEntity(
                id = eventId,
                date = 21,
                name = "Rain",
                type = EventType.WEATHER,
                impactNote = "Heavy rain",
                repeatsYearly = false
            )
        )
        val updated = eventDao.observeAll().first().single()

        assertEquals(21, updated.date)
        assertEquals("Rain", updated.name)
        assertFalse(updated.repeatsYearly)
    }

    @Test
    fun migrationFromVersionOnePreservesExistingPartyData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "migration-test.db"
        context.deleteDatabase(databaseName)

        val legacyDatabase = context.openOrCreateDatabase(
            databaseName,
            Context.MODE_PRIVATE,
            null
        )
        legacyDatabase.execSQL(
            """
            CREATE TABLE parties (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                phone TEXT,
                openingBalancePaise INTEGER NOT NULL,
                createdEpochDay INTEGER NOT NULL
            )
            """.trimIndent()
        )
        legacyDatabase.execSQL(
            """
            INSERT INTO parties (id, name, phone, openingBalancePaise, createdEpochDay)
            VALUES (7, 'Legacy customer', '123', 2500, 9000)
            """.trimIndent()
        )
        legacyDatabase.version = 1
        legacyDatabase.close()

        val migratedDatabase = Room.databaseBuilder(
            context,
            MandiLedgerDatabase::class.java,
            databaseName
        ).addMigrations(
            MandiLedgerDatabase.MIGRATION_1_2,
            MandiLedgerDatabase.MIGRATION_2_3,
            MandiLedgerDatabase.MIGRATION_3_4,
            MandiLedgerDatabase.MIGRATION_4_5,
            MandiLedgerDatabase.MIGRATION_5_6,
            MandiLedgerDatabase.MIGRATION_6_7,
            MandiLedgerDatabase.MIGRATION_7_8,
            MandiLedgerDatabase.MIGRATION_8_9,
            MandiLedgerDatabase.MIGRATION_9_10,
            MandiLedgerDatabase.MIGRATION_10_11,
            MandiLedgerDatabase.MIGRATION_11_12,
            MandiLedgerDatabase.MIGRATION_12_13,
            MandiLedgerDatabase.MIGRATION_13_14
        ).build()

        try {
            migratedDatabase.openHelper.writableDatabase
            val migratedParty = migratedDatabase.partyDao().observeAll().first().single()

            assertEquals(7L, migratedParty.id)
            assertEquals("Legacy customer", migratedParty.name)
            assertEquals(2_500L, migratedParty.openingBalancePaise)
            assertEquals(9_000, migratedParty.createdAt)
            assertEquals(PartyType.CUSTOMER, migratedParty.type)
            assertNull(migratedParty.photoUri)
        } finally {
            migratedDatabase.close()
            context.deleteDatabase(databaseName)
        }
    }

    private fun party(name: String, type: PartyType) = PartyEntity(
        name = name,
        phone = null,
        type = type,
        segment = PartySegment.B2B,
        creditLimitPaise = 0,
        isTrusted = false,
        createdAt = 1
    )

    private fun sale(
        date: Int,
        partyId: Long,
        productId: Long,
        total: Long,
        paid: Long,
        isDeleted: Boolean = false
    ) = SaleEntity(
        date = date,
        partyId = partyId,
        productId = productId,
        qtyBags = 1,
        ratePerBagPaise = total,
        totalPaise = total,
        paidPaise = paid,
        paymentMode = PaymentMode.CREDIT,
        notes = null,
        isDeleted = isDeleted
    )

    private fun payment(
        partyId: Long,
        amount: Long,
        direction: PaymentDirection
    ) = PaymentEntity(
        date = 12,
        partyId = partyId,
        amountPaise = amount,
        direction = direction,
        mode = PaymentMode.CASH,
        notes = null
    )
}
