package com.example.mandiledger

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.mandiledger.core.db.EventEntity
import com.example.mandiledger.core.db.EventType
import com.example.mandiledger.core.db.ExpenseCategory
import com.example.mandiledger.core.db.ExpenseEntity
import com.example.mandiledger.core.db.MandiLedgerDatabase
import com.example.mandiledger.core.db.PartyEntity
import com.example.mandiledger.core.db.PartySegment
import com.example.mandiledger.core.db.PartyType
import com.example.mandiledger.core.db.PaymentMode
import com.example.mandiledger.core.db.ProductEntity
import com.example.mandiledger.core.db.ProductName
import com.example.mandiledger.core.db.PurchaseEntity
import com.example.mandiledger.core.db.SaleEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReportDaoTest {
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
    fun reportAggregatesRangeGroupingSegmentsTopCustomersRatesAndOutstandingInSql() = runBlocking {
        val b2b = database.partyDao().insert(party("Wholesale", PartySegment.B2B))
        val b2c = database.partyDao().insert(party("Retail", PartySegment.B2C))
        val supplier = database.partyDao().insert(
            PartyEntity(
                name = "Supplier",
                phone = null,
                type = PartyType.SUPPLIER,
                segment = PartySegment.B2B,
                creditLimitPaise = 0,
                isTrusted = false,
                createdAt = 1
            )
        )
        val potatoId = database.productDao().insert(
            ProductEntity(name = ProductName.POTATO, bagWeightKg = 50)
        )
        val onionId = database.productDao().insert(
            ProductEntity(name = ProductName.ONION, bagWeightKg = 40)
        )
        database.saleDao().insert(sale(10, b2b, potatoId, bags = 2, rate = 1_000, paid = 200))
        database.saleDao().insert(sale(10, b2b, onionId, bags = 1, rate = 2_000, paid = 0))
        database.saleDao().insert(sale(12, b2c, potatoId, bags = 3, rate = 1_500, paid = 0))
        database.purchaseDao().insert(
            PurchaseEntity(
                date = 10,
                supplierId = supplier,
                productId = potatoId,
                qtyBags = 1,
                ratePerBagPaise = 500,
                totalPaise = 500,
                paidPaise = 100,
                notes = null
            )
        )
        database.expenseDao().insert(
            ExpenseEntity(
                date = 10,
                category = ExpenseCategory.TRANSPORT,
                amountPaise = 100,
                notes = null
            )
        )
        database.eventDao().insert(
            EventEntity(
                date = 10,
                name = "Festival",
                type = EventType.FESTIVAL,
                impactNote = null,
                repeatsYearly = false
            )
        )

        val reportDao = database.reportDao()
        val daily = reportDao.observePeriods(10, 12, "DAY").first()
        assertEquals(3, daily.size)
        assertEquals(listOf(3L, 0L, 3L), daily.map { it.bagsSold })
        assertEquals(4_000L, daily[0].revenuePaise)
        assertEquals(500L, daily[0].purchasesPaise)
        assertEquals(100L, daily[0].expensesPaise)
        assertEquals(3_400L, daily[0].profitPaise)

        val weekly = reportDao.observePeriods(10, 12, "WEEK").first()
        assertEquals(1, weekly.size)
        assertEquals(6L, weekly.single().bagsSold)

        val monthly = reportDao.observePeriods(10, 12, "MONTH").first()
        assertEquals(1, monthly.size)
        assertEquals(6L, monthly.single().bagsSold)

        val segments = reportDao.observeCustomerSegmentTotals(10, 12).first()
            .associateBy { it.segment }
        assertEquals(4_000L, segments[PartySegment.B2B]?.revenuePaise)
        assertEquals(4_500L, segments[PartySegment.B2C]?.revenuePaise)

        val top = reportDao.observeTopCustomers(10, 12).first()
        assertEquals("Retail", top.first().customerName)
        assertEquals(4_500L, top.first().revenuePaise)

        val rates = reportDao.observeProductRateTrend(10, 12, "MONTH").first()
        assertEquals(1_300L, rates.first { it.productName == ProductName.POTATO }.ratePerBagPaise)

        val comparison = reportDao.observeEventDayComparison(10, 12).first()
        assertEquals(1, comparison.eventDaysWithSales)
        assertEquals(3.0, comparison.eventAverageBagsPerDay!!, 0.0)
        assertEquals(1, comparison.normalDaysWithSales)

        val outstanding = reportDao.observeOutstandingTotals().first()
        assertEquals(8_300L, outstanding.receivablePaise)
        assertEquals(400L, outstanding.payablePaise)
    }

    private fun party(name: String, segment: PartySegment) = PartyEntity(
        name = name,
        phone = null,
        type = PartyType.CUSTOMER,
        segment = segment,
        creditLimitPaise = 0,
        isTrusted = false,
        createdAt = 1
    )

    private fun sale(
        date: Int,
        partyId: Long,
        productId: Long,
        bags: Int,
        rate: Long,
        paid: Long
    ) = SaleEntity(
        date = date,
        partyId = partyId,
        productId = productId,
        qtyBags = bags,
        ratePerBagPaise = rate,
        totalPaise = bags * rate,
        paidPaise = paid,
        paymentMode = PaymentMode.CREDIT,
        notes = null
    )
}
