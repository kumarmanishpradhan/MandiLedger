package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class LedgerPeriodTotals(
    val salesTotalPaise: Long,
    val purchasesTotalPaise: Long,
    val paymentsReceivedPaise: Long,
    val paymentsPaidPaise: Long,
    val expensesTotalPaise: Long
)

data class DailyShopSummary(
    val bagsSold: Int,
    val revenuePaise: Long,
    val cashReceivedPaise: Long,
    val creditGivenPaise: Long,
    val creditCollectedPaise: Long,
    val purchasesPaise: Long,
    val expensesPaise: Long
) {
    val estimatedNetProfitPaise: Long
        get() = revenuePaise - purchasesPaise - expensesPaise

    companion object {
        val Empty = DailyShopSummary(0, 0, 0, 0, 0, 0, 0)
    }
}

@Dao
interface LedgerTotalsDao {
    @Transaction
    @Query(
        """
        SELECT
            COALESCE((
                SELECT SUM(qtyBags) FROM sales
                WHERE date = :epochDay AND isDeleted = 0
            ), 0) AS bagsSold,
            COALESCE((
                SELECT SUM(totalPaise) FROM sales
                WHERE date = :epochDay AND isDeleted = 0
            ), 0) AS revenuePaise,
            COALESCE((
                SELECT SUM(paidPaise) FROM sales
                WHERE date = :epochDay AND paymentMode = 'CASH' AND isDeleted = 0
            ), 0) + COALESCE((
                SELECT SUM(amountPaise) FROM payments
                WHERE date = :epochDay AND direction = 'RECEIVED'
                    AND mode = 'CASH' AND isDeleted = 0
            ), 0) AS cashReceivedPaise,
            COALESCE((
                SELECT SUM(totalPaise - paidPaise - discountPaise) FROM sales
                WHERE date = :epochDay AND isDeleted = 0
            ), 0) AS creditGivenPaise,
            COALESCE((
                SELECT SUM(amountPaise) FROM payments
                WHERE date = :epochDay AND direction = 'RECEIVED' AND isDeleted = 0
            ), 0) AS creditCollectedPaise,
            COALESCE((
                SELECT SUM(totalPaise) FROM purchases
                WHERE date = :epochDay AND isDeleted = 0
            ), 0) AS purchasesPaise,
            COALESCE((
                SELECT SUM(amountPaise) FROM expenses
                WHERE date = :epochDay AND isDeleted = 0
            ), 0) AS expensesPaise
        """
    )
    fun observeDailySummary(epochDay: Int): Flow<DailyShopSummary>

    @Transaction
    @Query(
        """
        SELECT
            COALESCE((
                SELECT SUM(totalPaise) FROM sales
                WHERE date BETWEEN :startEpochDay AND :endEpochDay AND isDeleted = 0
            ), 0) AS salesTotalPaise,
            COALESCE((
                SELECT SUM(totalPaise) FROM purchases
                WHERE date BETWEEN :startEpochDay AND :endEpochDay AND isDeleted = 0
            ), 0) AS purchasesTotalPaise,
            COALESCE((
                SELECT SUM(amountPaise) FROM payments
                WHERE date BETWEEN :startEpochDay AND :endEpochDay
                    AND direction = 'RECEIVED' AND isDeleted = 0
            ), 0) AS paymentsReceivedPaise,
            COALESCE((
                SELECT SUM(amountPaise) FROM payments
                WHERE date BETWEEN :startEpochDay AND :endEpochDay
                    AND direction = 'PAID' AND isDeleted = 0
            ), 0) AS paymentsPaidPaise,
            COALESCE((
                SELECT SUM(amountPaise) FROM expenses
                WHERE date BETWEEN :startEpochDay AND :endEpochDay AND isDeleted = 0
            ), 0) AS expensesTotalPaise
        """
    )
    suspend fun totalsBetween(
        startEpochDay: Int,
        endEpochDay: Int
    ): LedgerPeriodTotals
}

suspend fun LedgerTotalsDao.dailyTotals(epochDay: Int): LedgerPeriodTotals =
    totalsBetween(epochDay, epochDay)

suspend fun LedgerTotalsDao.weeklyTotals(weekStartEpochDay: Int): LedgerPeriodTotals =
    totalsBetween(weekStartEpochDay, weekStartEpochDay + 6)

suspend fun LedgerTotalsDao.monthlyTotals(
    monthStartEpochDay: Int,
    monthEndEpochDay: Int
): LedgerPeriodTotals = totalsBetween(monthStartEpochDay, monthEndEpochDay)
