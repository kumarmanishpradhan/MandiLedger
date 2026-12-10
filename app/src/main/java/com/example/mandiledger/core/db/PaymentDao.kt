package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments WHERE isDeleted = 0 ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<PaymentEntity>>

    @Query(
        "SELECT * FROM payments WHERE partyId = :partyId AND isDeleted = 0 ORDER BY date, id"
    )
    fun observeForParty(partyId: Long): Flow<List<PaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(payment: PaymentEntity): Long

    @Query("SELECT * FROM payments WHERE id = :paymentId")
    suspend fun paymentById(paymentId: Long): PaymentEntity?

    @Update
    suspend fun update(payment: PaymentEntity)

    @Transaction
    suspend fun softDelete(paymentId: Long): Int {
        val payment = paymentById(paymentId) ?: return 0
        if (payment.isDeleted) return 0
        update(
            payment.copy(
                isDeleted = true,
                editHistoryNote = appendEditHistory(
                    payment.editHistoryNote,
                    "${java.time.LocalDateTime.now()}: Marked as deleted"
                )
            )
        )
        return 1
    }

    @Transaction
    suspend fun undoSoftDelete(paymentId: Long): Int {
        val payment = paymentById(paymentId) ?: return 0
        if (!payment.isDeleted) return 0
        update(
            payment.copy(
                isDeleted = false,
                editHistoryNote = appendEditHistory(
                    payment.editHistoryNote,
                    "${java.time.LocalDateTime.now()}: Restored from deleted items"
                )
            )
        )
        return 1
    }

    @Transaction
    suspend fun updateNotesWithHistory(
        paymentId: Long,
        notes: String?,
        changedAt: String
    ): Boolean {
        val payment = paymentById(paymentId) ?: return false
        if (payment.notes == notes) return false
        val entry =
            "$changedAt: Notes changed from ${payment.notes.orEmpty()} to ${notes.orEmpty()}"
        val history = appendEditHistory(payment.editHistoryNote, entry)
        update(payment.copy(notes = notes, editHistoryNote = history))
        return true
    }

    @Query(
        """
        SELECT
            s.id AS invoiceId,
            s.totalPaise - s.paidPaise - COALESCE((
                SELECT SUM(a.amountPaise)
                FROM payment_allocations a
                JOIN payments pay ON pay.id = a.paymentId
                WHERE a.saleId = s.id AND pay.isDeleted = 0
            ), 0) AS remainingPaise
        FROM sales s
        WHERE s.partyId = :partyId
            AND s.isDeleted = 0
            AND s.totalPaise - s.paidPaise - COALESCE((
                SELECT SUM(a.amountPaise)
                FROM payment_allocations a
                JOIN payments pay ON pay.id = a.paymentId
                WHERE a.saleId = s.id AND pay.isDeleted = 0
            ), 0) > 0
        ORDER BY s.date, s.id
        """
    )
    suspend fun unpaidSalesFifo(partyId: Long): List<UnpaidInvoice>

    @Query(
        """
        SELECT
            pu.id AS invoiceId,
            pu.totalPaise - pu.paidPaise - COALESCE((
                SELECT SUM(a.amountPaise)
                FROM payment_allocations a
                JOIN payments pay ON pay.id = a.paymentId
                WHERE a.purchaseId = pu.id AND pay.isDeleted = 0
            ), 0) AS remainingPaise
        FROM purchases pu
        WHERE pu.supplierId = :partyId
            AND pu.isDeleted = 0
            AND pu.totalPaise - pu.paidPaise - COALESCE((
                SELECT SUM(a.amountPaise)
                FROM payment_allocations a
                JOIN payments pay ON pay.id = a.paymentId
                WHERE a.purchaseId = pu.id AND pay.isDeleted = 0
            ), 0) > 0
        ORDER BY pu.date, pu.id
        """
    )
    suspend fun unpaidPurchasesFifo(partyId: Long): List<UnpaidInvoice>

    @Query(
        """
        SELECT
            p.openingBalancePaise +
            CASE :direction
                WHEN 'RECEIVED' THEN
                    COALESCE((
                        SELECT SUM(s.totalPaise - s.paidPaise)
                        FROM sales s
                        WHERE s.partyId = p.id AND s.isDeleted = 0
                    ), 0) - COALESCE((
                        SELECT SUM(pay.amountPaise)
                        FROM payments pay
                        WHERE pay.partyId = p.id
                            AND pay.direction = 'RECEIVED' AND pay.isDeleted = 0
                    ), 0)
                ELSE
                    COALESCE((
                        SELECT SUM(pu.totalPaise - pu.paidPaise)
                        FROM purchases pu
                        WHERE pu.supplierId = p.id AND pu.isDeleted = 0
                    ), 0) - COALESCE((
                        SELECT SUM(pay.amountPaise)
                        FROM payments pay
                        WHERE pay.partyId = p.id
                            AND pay.direction = 'PAID' AND pay.isDeleted = 0
                    ), 0)
            END
        FROM parties p
        WHERE p.id = :partyId
        """
    )
    suspend fun outstandingForPayment(partyId: Long, direction: String): Long?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllocations(allocations: List<PaymentAllocationEntity>)

    @Transaction
    suspend fun recordPaymentFifo(payment: PaymentEntity): Long {
        require(payment.amountPaise > 0) { "Payment must be greater than zero." }
        val outstanding = outstandingForPayment(payment.partyId, payment.direction.name)
            ?: throw IllegalArgumentException("Party does not exist.")
        require(payment.amountPaise <= outstanding) {
            "Payment exceeds this party's outstanding balance."
        }

        val invoices = when (payment.direction) {
            PaymentDirection.RECEIVED -> unpaidSalesFifo(payment.partyId)
            PaymentDirection.PAID -> unpaidPurchasesFifo(payment.partyId)
        }

        val settlement = allocatePaymentFifo(payment.amountPaise, invoices)

        val paymentId = insert(payment)
        val allocations = settlement.allocations.map { allocation ->
            PaymentAllocationEntity(
                paymentId = paymentId,
                saleId = if (payment.direction == PaymentDirection.RECEIVED) {
                    allocation.invoiceId
                } else null,
                purchaseId = if (payment.direction == PaymentDirection.PAID) {
                    allocation.invoiceId
                } else null,
                amountPaise = allocation.amountPaise
            )
        }.toMutableList()
        if (settlement.unallocatedPaise > 0) {
            allocations += PaymentAllocationEntity(
                paymentId = paymentId,
                saleId = null,
                purchaseId = null,
                amountPaise = settlement.unallocatedPaise
            )
        }
        if (allocations.isNotEmpty()) insertAllocations(allocations)
        return paymentId
    }
}

internal fun appendEditHistory(existing: String?, entry: String): String =
    listOfNotNull(existing, entry).joinToString("\n")
