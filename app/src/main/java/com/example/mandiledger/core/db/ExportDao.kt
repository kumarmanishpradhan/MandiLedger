package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction

data class ExportSaleRow(
    val id: Long,
    val date: String,
    val partyId: Long,
    val partyName: String,
    val segment: PartySegment,
    val product: ProductName,
    val qtyBags: Int,
    val ratePerBagPaise: Long,
    val totalPaise: Long,
    val paidPaise: Long,
    val paymentMode: PaymentMode,
    val notes: String?,
    val isDeleted: Boolean,
    val editHistoryNote: String?
)

data class ExportPurchaseRow(
    val id: Long,
    val date: String,
    val supplierId: Long,
    val supplierName: String,
    val product: ProductName,
    val qtyBags: Int,
    val ratePerBagPaise: Long,
    val totalPaise: Long,
    val paidPaise: Long,
    val notes: String?,
    val isDeleted: Boolean
)

data class ExportPaymentRow(
    val id: Long,
    val date: String,
    val partyId: Long,
    val partyName: String,
    val amountPaise: Long,
    val direction: PaymentDirection,
    val mode: PaymentMode,
    val notes: String?,
    val isDeleted: Boolean,
    val editHistoryNote: String?
)

data class ExportExpenseRow(
    val id: Long,
    val date: String,
    val category: ExpenseCategory,
    val amountPaise: Long,
    val notes: String?,
    val isDeleted: Boolean
)

data class ExportEventRow(
    val id: Long,
    val date: String,
    val name: String,
    val type: EventType,
    val impactNote: String?,
    val repeatsYearly: Boolean
)

data class ExportPartyRow(
    val id: Long,
    val name: String,
    val phone: String?,
    val type: PartyType,
    val segment: PartySegment,
    val creditLimitPaise: Long,
    val isTrusted: Boolean,
    val openingBalancePaise: Long,
    val createdAt: String
)

data class MlDatasetRow(
    val date: String,
    val dayOfWeek: Int,
    val month: Int,
    val isEvent: Boolean,
    val eventType: String?,
    val partyId: Long,
    val segment: PartySegment,
    val product: ProductName,
    val qtyBags: Int,
    val ratePaise: Long,
    val totalPaise: Long,
    val paidPaise: Long,
    val creditGivenPaise: Long,
    val daysToFullPayment: Int?,
    val partyPriorOutstandingPaise: Long,
    val partyPriorLatePayments: Int,
    val partyAvgMonthlyBags: Double?,
    val partyAgeDays: Int
)

@Dao
interface ExportDao {
    @Transaction
    @Query(
        """
        SELECT s.id, date(s.date * 86400, 'unixepoch') AS date,
            p.id AS partyId, p.name AS partyName, p.segment AS segment,
            pr.name AS product, s.qtyBags, s.ratePerBagPaise, s.totalPaise,
            s.paidPaise, s.paymentMode, s.notes, s.isDeleted, s.editHistoryNote
        FROM sales s
        JOIN parties p ON p.id = s.partyId
        JOIN products pr ON pr.id = s.productId
        WHERE s.date BETWEEN :startEpochDay AND :endEpochDay
        ORDER BY s.date, s.id
        """
    )
    suspend fun sales(startEpochDay: Int, endEpochDay: Int): List<ExportSaleRow>

    @Transaction
    @Query(
        """
        SELECT pu.id, date(pu.date * 86400, 'unixepoch') AS date,
            p.id AS supplierId, p.name AS supplierName, pr.name AS product,
            pu.qtyBags, pu.ratePerBagPaise, pu.totalPaise, pu.paidPaise,
            pu.notes, pu.isDeleted
        FROM purchases pu
        JOIN parties p ON p.id = pu.supplierId
        JOIN products pr ON pr.id = pu.productId
        WHERE pu.date BETWEEN :startEpochDay AND :endEpochDay
        ORDER BY pu.date, pu.id
        """
    )
    suspend fun purchases(startEpochDay: Int, endEpochDay: Int): List<ExportPurchaseRow>

    @Transaction
    @Query(
        """
        SELECT pay.id, date(pay.date * 86400, 'unixepoch') AS date,
            p.id AS partyId, p.name AS partyName, pay.amountPaise,
            pay.direction, pay.mode, pay.notes, pay.isDeleted, pay.editHistoryNote
        FROM payments pay
        JOIN parties p ON p.id = pay.partyId
        WHERE pay.date BETWEEN :startEpochDay AND :endEpochDay
        ORDER BY pay.date, pay.id
        """
    )
    suspend fun payments(startEpochDay: Int, endEpochDay: Int): List<ExportPaymentRow>

    @Transaction
    @Query(
        """
        SELECT id, date(date * 86400, 'unixepoch') AS date, category,
            amountPaise, notes, isDeleted
        FROM expenses
        WHERE date BETWEEN :startEpochDay AND :endEpochDay
        ORDER BY date, id
        """
    )
    suspend fun expenses(startEpochDay: Int, endEpochDay: Int): List<ExportExpenseRow>

    @Transaction
    @Query(
        """
        SELECT id, date(date * 86400, 'unixepoch') AS date, name, type,
            impactNote, repeatsYearly
        FROM events
        WHERE date BETWEEN :startEpochDay AND :endEpochDay
        ORDER BY date, id
        """
    )
    suspend fun events(startEpochDay: Int, endEpochDay: Int): List<ExportEventRow>

    @Transaction
    @Query(
        """
        SELECT id, name, phone, type, segment, creditLimitPaise, isTrusted,
            openingBalancePaise, date(createdAt * 86400, 'unixepoch') AS createdAt
        FROM parties
        ORDER BY id
        """
    )
    suspend fun parties(): List<ExportPartyRow>

    @Transaction
    @Query(
        """
        WITH allocation_by_payment AS (
            SELECT a.saleId, pay.date, pay.id AS paymentId,
                SUM(a.amountPaise) AS allocatedPaise
            FROM payment_allocations a
            JOIN payments pay ON pay.id = a.paymentId
            WHERE a.saleId IS NOT NULL AND pay.isDeleted = 0
            GROUP BY a.saleId, pay.date, pay.id
        ),
        running_allocations AS (
            SELECT saleId, date, paymentId,
                SUM(allocatedPaise) OVER (
                    PARTITION BY saleId
                    ORDER BY date, paymentId
                    ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW
                ) AS allocatedToDatePaise
            FROM allocation_by_payment
        ),
        fully_paid AS (
            SELECT s.id AS saleId, s.date AS saleDate,
                CASE
                    WHEN s.paidPaise >= s.totalPaise THEN s.date
                    ELSE (
                        SELECT MIN(r.date)
                        FROM running_allocations r
                        WHERE r.saleId = s.id
                            AND s.paidPaise + r.allocatedToDatePaise >= s.totalPaise
                    )
                END AS fullPaymentDate
            FROM sales s
            WHERE s.isDeleted = 0
        )
        SELECT date(s.date * 86400, 'unixepoch') AS date,
            ((CAST(strftime('%w', s.date * 86400, 'unixepoch') AS INTEGER) + 6) % 7) + 1
                AS dayOfWeek,
            CAST(strftime('%m', s.date * 86400, 'unixepoch') AS INTEGER) AS month,
            CASE WHEN EXISTS (
                SELECT 1 FROM events e
                WHERE e.date = s.date OR (
                    e.repeatsYearly = 1 AND
                    strftime('%m-%d', e.date * 86400, 'unixepoch') =
                    strftime('%m-%d', s.date * 86400, 'unixepoch')
                )
            ) THEN 1 ELSE 0 END AS isEvent,
            (
                SELECT GROUP_CONCAT(DISTINCT e.type)
                FROM events e
                WHERE e.date = s.date OR (
                    e.repeatsYearly = 1 AND
                    strftime('%m-%d', e.date * 86400, 'unixepoch') =
                    strftime('%m-%d', s.date * 86400, 'unixepoch')
                )
            ) AS eventType,
            p.id AS partyId, p.segment AS segment, pr.name AS product,
            s.qtyBags, s.ratePerBagPaise AS ratePaise, s.totalPaise, s.paidPaise,
            s.totalPaise - s.paidPaise AS creditGivenPaise,
            CASE WHEN fully_paid.fullPaymentDate IS NULL THEN NULL
                ELSE fully_paid.fullPaymentDate - s.date END AS daysToFullPayment,
            MAX(0, p.openingBalancePaise +
                COALESCE((
                    SELECT SUM(prior.totalPaise - prior.paidPaise)
                    FROM sales prior
                    WHERE prior.partyId = p.id AND prior.isDeleted = 0
                        AND (prior.date < s.date OR (prior.date = s.date AND prior.id < s.id))
                ), 0) -
                COALESCE((
                    SELECT SUM(pay.amountPaise)
                    FROM payments pay
                    WHERE pay.partyId = p.id AND pay.direction = 'RECEIVED'
                        AND pay.isDeleted = 0 AND pay.date < s.date
                ), 0)
            ) AS partyPriorOutstandingPaise,
            (
                SELECT COUNT(*)
                FROM sales prior
                JOIN fully_paid prior_paid ON prior_paid.saleId = prior.id
                WHERE prior.partyId = p.id AND prior.isDeleted = 0
                    AND prior_paid.fullPaymentDate IS NOT NULL
                    AND prior_paid.fullPaymentDate - prior.date > 30
                    AND prior_paid.fullPaymentDate <= s.date
                    AND (prior.date < s.date OR (prior.date = s.date AND prior.id < s.id))
            ) AS partyPriorLatePayments,
            (
                SELECT AVG(monthly.bags)
                FROM (
                    SELECT strftime('%Y-%m', prior.date * 86400, 'unixepoch') AS month,
                        SUM(prior.qtyBags) AS bags
                    FROM sales prior
                    WHERE prior.partyId = p.id AND prior.isDeleted = 0
                        AND (prior.date < s.date OR (prior.date = s.date AND prior.id < s.id))
                    GROUP BY strftime('%Y-%m', prior.date * 86400, 'unixepoch')
                ) monthly
            ) AS partyAvgMonthlyBags,
            s.date - p.createdAt AS partyAgeDays
        FROM sales s
        JOIN fully_paid ON fully_paid.saleId = s.id
        JOIN parties p ON p.id = s.partyId
        JOIN products pr ON pr.id = s.productId
        WHERE s.date BETWEEN :startEpochDay AND :endEpochDay AND s.isDeleted = 0
        ORDER BY s.date, s.id
        """
    )
    suspend fun mlDataset(startEpochDay: Int, endEpochDay: Int): List<MlDatasetRow>
}
