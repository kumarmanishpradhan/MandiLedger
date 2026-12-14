package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

enum class ReportGrouping(val queryValue: String) {
    DAY("DAY"),
    WEEK("WEEK"),
    MONTH("MONTH")
}

data class ReportPeriod(
    val periodStartEpochDay: Int,
    val bagsSold: Long,
    val revenuePaise: Long,
    val purchasesPaise: Long,
    val expensesPaise: Long,
    val profitPaise: Long
)

data class ReportProductRate(
    val periodStartEpochDay: Int,
    val productName: ProductName,
    val ratePerBagPaise: Long
)

data class ReportSegmentTotal(
    val segment: PartySegment,
    val revenuePaise: Long,
    val bagsSold: Long
)

data class ReportTopCustomer(
    val partyId: Long,
    val customerName: String,
    val segment: PartySegment,
    val revenuePaise: Long,
    val bagsSold: Long
)

data class ReportOutstandingTotals(
    val receivablePaise: Long,
    val payablePaise: Long
)

data class ReportEventComparison(
    val eventDaysWithSales: Int,
    val eventAverageBagsPerDay: Double?,
    val eventAverageRatePaise: Long?,
    val normalDaysWithSales: Int,
    val normalAverageBagsPerDay: Double?,
    val normalAverageRatePaise: Long?
) {
    companion object {
        val Empty = ReportEventComparison(0, null, null, 0, null, null)
    }
}

@Dao
interface ReportDao {
    @Transaction
    @Query(
        """
        WITH RECURSIVE calendar(day) AS (
            SELECT :startEpochDay
            UNION ALL
            SELECT day + 1 FROM calendar WHERE day < :endEpochDay
        ),
        bucket_map(day, bucket) AS (
            SELECT day,
                CASE :grouping
                    WHEN 'WEEK' THEN day - (((day + 3) % 7 + 7) % 7)
                    WHEN 'MONTH' THEN CAST(
                        strftime(
                            '%s',
                            date(day * 86400, 'unixepoch', 'start of month')
                        ) / 86400 AS INTEGER
                    )
                    ELSE day
                END
            FROM calendar
        ),
        sales_totals AS (
            SELECT bucket_map.bucket,
                SUM(sales.qtyBags) AS bagsSold,
                SUM(sales.totalPaise) AS revenuePaise
            FROM sales
            JOIN bucket_map ON bucket_map.day = sales.date
            WHERE sales.isDeleted = 0
            GROUP BY bucket_map.bucket
        ),
        purchase_totals AS (
            SELECT bucket_map.bucket, SUM(purchases.totalPaise) AS purchasesPaise
            FROM purchases
            JOIN bucket_map ON bucket_map.day = purchases.date
            WHERE purchases.isDeleted = 0
            GROUP BY bucket_map.bucket
        ),
        expense_totals AS (
            SELECT bucket_map.bucket, SUM(expenses.amountPaise) AS expensesPaise
            FROM expenses
            JOIN bucket_map ON bucket_map.day = expenses.date
            WHERE expenses.isDeleted = 0
            GROUP BY bucket_map.bucket
        ),
        periods AS (
            SELECT DISTINCT bucket FROM bucket_map
        )
        SELECT periods.bucket AS periodStartEpochDay,
            COALESCE(sales_totals.bagsSold, 0) AS bagsSold,
            COALESCE(sales_totals.revenuePaise, 0) AS revenuePaise,
            COALESCE(purchase_totals.purchasesPaise, 0) AS purchasesPaise,
            COALESCE(expense_totals.expensesPaise, 0) AS expensesPaise,
            COALESCE(sales_totals.revenuePaise, 0) -
                COALESCE(purchase_totals.purchasesPaise, 0) -
                COALESCE(expense_totals.expensesPaise, 0) AS profitPaise
        FROM periods
        LEFT JOIN sales_totals ON sales_totals.bucket = periods.bucket
        LEFT JOIN purchase_totals ON purchase_totals.bucket = periods.bucket
        LEFT JOIN expense_totals ON expense_totals.bucket = periods.bucket
        ORDER BY periods.bucket
        """
    )
    fun observePeriods(
        startEpochDay: Int,
        endEpochDay: Int,
        grouping: String
    ): Flow<List<ReportPeriod>>

    @Transaction
    @Query(
        """
        WITH RECURSIVE calendar(day) AS (
            SELECT :startEpochDay
            UNION ALL
            SELECT day + 1 FROM calendar WHERE day < :endEpochDay
        ),
        bucket_map(day, bucket) AS (
            SELECT day,
                CASE :grouping
                    WHEN 'WEEK' THEN day - (((day + 3) % 7 + 7) % 7)
                    WHEN 'MONTH' THEN CAST(
                        strftime(
                            '%s',
                            date(day * 86400, 'unixepoch', 'start of month')
                        ) / 86400 AS INTEGER
                    )
                    ELSE day
                END
            FROM calendar
        )
        SELECT bucket_map.bucket AS periodStartEpochDay,
            products.name AS productName,
            (SUM(sales.totalPaise) + SUM(sales.qtyBags) / 2) /
                SUM(sales.qtyBags) AS ratePerBagPaise
        FROM sales
        JOIN products ON products.id = sales.productId
        JOIN bucket_map ON bucket_map.day = sales.date
        WHERE sales.isDeleted = 0
        GROUP BY bucket_map.bucket, products.name
        ORDER BY bucket_map.bucket, products.name
        """
    )
    fun observeProductRateTrend(
        startEpochDay: Int,
        endEpochDay: Int,
        grouping: String
    ): Flow<List<ReportProductRate>>

    @Transaction
    @Query(
        """
        SELECT parties.segment AS segment,
            COALESCE(SUM(sales.totalPaise), 0) AS revenuePaise,
            COALESCE(SUM(sales.qtyBags), 0) AS bagsSold
        FROM parties
        LEFT JOIN sales ON sales.partyId = parties.id AND sales.isDeleted = 0
            AND sales.date BETWEEN :startEpochDay AND :endEpochDay
        WHERE parties.type = 'CUSTOMER'
        GROUP BY parties.segment
        ORDER BY parties.segment
        """
    )
    fun observeCustomerSegmentTotals(
        startEpochDay: Int,
        endEpochDay: Int
    ): Flow<List<ReportSegmentTotal>>

    @Transaction
    @Query(
        """
        SELECT parties.id AS partyId,
            parties.name AS customerName,
            parties.segment AS segment,
            SUM(sales.totalPaise) AS revenuePaise,
            SUM(sales.qtyBags) AS bagsSold
        FROM sales
        JOIN parties ON parties.id = sales.partyId
        WHERE parties.type = 'CUSTOMER'
            AND sales.isDeleted = 0
            AND sales.date BETWEEN :startEpochDay AND :endEpochDay
        GROUP BY parties.id, parties.name, parties.segment
        ORDER BY revenuePaise DESC, customerName COLLATE NOCASE
        LIMIT 10
        """
    )
    fun observeTopCustomers(
        startEpochDay: Int,
        endEpochDay: Int
    ): Flow<List<ReportTopCustomer>>

    @Transaction
    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN parties.type = 'CUSTOMER' THEN
                MAX(0, parties.openingBalancePaise +
                    COALESCE((SELECT SUM(s.totalPaise - s.paidPaise - s.discountPaise)
                        FROM sales s
                        WHERE s.partyId = parties.id AND s.isDeleted = 0), 0) -
                    COALESCE((SELECT SUM(pay.amountPaise)
                        FROM payments pay
                        WHERE pay.partyId = parties.id
                            AND pay.direction = 'RECEIVED' AND pay.isDeleted = 0), 0))
                ELSE 0 END), 0) AS receivablePaise,
            COALESCE(SUM(CASE WHEN parties.type = 'SUPPLIER' THEN
                MAX(0, parties.openingBalancePaise +
                    COALESCE((SELECT SUM(p.totalPaise - p.paidPaise)
                        FROM purchases p
                        WHERE p.supplierId = parties.id AND p.isDeleted = 0), 0) -
                    COALESCE((SELECT SUM(pay.amountPaise)
                        FROM payments pay
                        WHERE pay.partyId = parties.id
                            AND pay.direction = 'PAID' AND pay.isDeleted = 0), 0))
                ELSE 0 END), 0) AS payablePaise
        FROM parties
        """
    )
    fun observeOutstandingTotals(): Flow<ReportOutstandingTotals>

    @Transaction
    @Query(
        """
        WITH daily_sales AS (
            SELECT date, SUM(qtyBags) AS bagsSold, SUM(totalPaise) AS revenuePaise
            FROM sales
            WHERE isDeleted = 0 AND date BETWEEN :startEpochDay AND :endEpochDay
            GROUP BY date
        ),
        classified_days AS (
            SELECT daily_sales.*,
                CASE WHEN EXISTS (
                    SELECT 1 FROM events
                    WHERE events.date = daily_sales.date
                        OR (events.repeatsYearly = 1 AND
                            strftime('%m-%d', events.date * 86400, 'unixepoch') =
                            strftime('%m-%d', daily_sales.date * 86400, 'unixepoch'))
                ) THEN 1 ELSE 0 END AS isEventDay
            FROM daily_sales
        )
        SELECT
            COALESCE(SUM(CASE WHEN isEventDay = 1 THEN 1 ELSE 0 END), 0)
                AS eventDaysWithSales,
            AVG(CASE WHEN isEventDay = 1 THEN bagsSold END)
                AS eventAverageBagsPerDay,
            CASE WHEN SUM(CASE WHEN isEventDay = 1 THEN bagsSold ELSE 0 END) > 0
                THEN (SUM(CASE WHEN isEventDay = 1 THEN revenuePaise ELSE 0 END) +
                    SUM(CASE WHEN isEventDay = 1 THEN bagsSold ELSE 0 END) / 2) /
                    SUM(CASE WHEN isEventDay = 1 THEN bagsSold ELSE 0 END)
                ELSE NULL END AS eventAverageRatePaise,
            COALESCE(SUM(CASE WHEN isEventDay = 0 THEN 1 ELSE 0 END), 0)
                AS normalDaysWithSales,
            AVG(CASE WHEN isEventDay = 0 THEN bagsSold END)
                AS normalAverageBagsPerDay,
            CASE WHEN SUM(CASE WHEN isEventDay = 0 THEN bagsSold ELSE 0 END) > 0
                THEN (SUM(CASE WHEN isEventDay = 0 THEN revenuePaise ELSE 0 END) +
                    SUM(CASE WHEN isEventDay = 0 THEN bagsSold ELSE 0 END) / 2) /
                    SUM(CASE WHEN isEventDay = 0 THEN bagsSold ELSE 0 END)
                ELSE NULL END AS normalAverageRatePaise
        FROM classified_days
        """
    )
    fun observeEventDayComparison(
        startEpochDay: Int,
        endEpochDay: Int
    ): Flow<ReportEventComparison>
}
