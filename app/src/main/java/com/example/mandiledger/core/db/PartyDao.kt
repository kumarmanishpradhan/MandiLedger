package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class PartyOutstandingBalance(
    val partyId: Long,
    val name: String,
    val type: PartyType,
    val outstandingPaise: Long,
    val oldestUnpaidDate: Int?,
    val lastActivityDate: Int? = null,
    val phone: String? = null,
    val photoUri: String? = null
)

@Dao
interface PartyDao {
    @Query("SELECT * FROM parties ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<PartyEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(party: PartyEntity): Long

    @Update
    suspend fun update(party: PartyEntity)

    @Query("SELECT * FROM parties WHERE id = :partyId")
    suspend fun getById(partyId: Long): PartyEntity?

    @Query(
        """
        SELECT
            p.openingBalancePaise +
            CASE p.type
                WHEN 'CUSTOMER' THEN
                    COALESCE((
                        SELECT SUM(s.totalPaise - s.paidPaise - s.discountPaise)
                        FROM sales s
                        WHERE s.partyId = p.id AND s.isDeleted = 0
                    ), 0) - COALESCE((
                        SELECT SUM(pay.amountPaise)
                        FROM payments pay
                        WHERE pay.partyId = p.id
                            AND pay.direction = 'RECEIVED'
                            AND pay.isDeleted = 0
                    ), 0)
                WHEN 'SUPPLIER' THEN
                    COALESCE((
                        SELECT SUM(pu.totalPaise - pu.paidPaise)
                        FROM purchases pu
                        WHERE pu.supplierId = p.id AND pu.isDeleted = 0
                    ), 0) - COALESCE((
                        SELECT SUM(pay.amountPaise)
                        FROM payments pay
                        WHERE pay.partyId = p.id
                            AND pay.direction = 'PAID'
                            AND pay.isDeleted = 0
                    ), 0)
                ELSE 0
            END
        FROM parties p
        WHERE p.id = :partyId
        """
    )
    suspend fun outstandingBalancePaise(partyId: Long): Long?

    @Transaction
    @Query(
        """
        SELECT
            p.id AS partyId,
            p.name AS name,
            p.phone AS phone,
            p.photoUri AS photoUri,
            p.type AS type,
            CASE p.type
                WHEN 'CUSTOMER' THEN
                    p.openingBalancePaise + COALESCE((
                        SELECT SUM(s.totalPaise - s.paidPaise - s.discountPaise)
                        FROM sales s
                        WHERE s.partyId = p.id AND s.isDeleted = 0
                    ), 0) - COALESCE((
                        SELECT SUM(pay.amountPaise)
                        FROM payments pay
                        WHERE pay.partyId = p.id
                            AND pay.direction = 'RECEIVED'
                            AND pay.isDeleted = 0
                    ), 0)
                WHEN 'SUPPLIER' THEN
                    p.openingBalancePaise + COALESCE((
                        SELECT SUM(pu.totalPaise - pu.paidPaise)
                        FROM purchases pu
                        WHERE pu.supplierId = p.id AND pu.isDeleted = 0
                    ), 0) - COALESCE((
                        SELECT SUM(pay.amountPaise)
                        FROM payments pay
                        WHERE pay.partyId = p.id
                            AND pay.direction = 'PAID'
                            AND pay.isDeleted = 0
                    ), 0)
                ELSE 0
            END AS outstandingPaise,
            CASE p.type
                WHEN 'CUSTOMER' THEN (
                    SELECT MIN(s.date)
                    FROM sales s
                    WHERE s.partyId = p.id AND s.isDeleted = 0
                        AND s.totalPaise - s.paidPaise - s.discountPaise - COALESCE((
                            SELECT SUM(a.amountPaise)
                            FROM payment_allocations a
                            JOIN payments pay ON pay.id = a.paymentId
                            WHERE a.saleId = s.id AND pay.isDeleted = 0
                        ), 0) > 0
                )
                WHEN 'SUPPLIER' THEN (
                    SELECT MIN(pu.date)
                    FROM purchases pu
                    WHERE pu.supplierId = p.id AND pu.isDeleted = 0
                        AND pu.totalPaise - pu.paidPaise - COALESCE((
                            SELECT SUM(a.amountPaise)
                            FROM payment_allocations a
                            JOIN payments pay ON pay.id = a.paymentId
                            WHERE a.purchaseId = pu.id AND pay.isDeleted = 0
                        ), 0) > 0
                )
                ELSE NULL
            END AS oldestUnpaidDate,
            CASE p.type
                WHEN 'CUSTOMER' THEN (
                    SELECT MAX(date) FROM (
                        SELECT s.date AS date FROM sales s
                        WHERE s.partyId = p.id AND s.isDeleted = 0
                        UNION ALL
                        SELECT pay.date AS date FROM payments pay
                        WHERE pay.partyId = p.id AND pay.isDeleted = 0
                    )
                )
                WHEN 'SUPPLIER' THEN (
                    SELECT MAX(date) FROM (
                        SELECT pu.date AS date FROM purchases pu
                        WHERE pu.supplierId = p.id AND pu.isDeleted = 0
                        UNION ALL
                        SELECT pay.date AS date FROM payments pay
                        WHERE pay.partyId = p.id AND pay.isDeleted = 0
                    )
                )
                ELSE NULL
            END AS lastActivityDate
        FROM parties p
        ORDER BY p.name COLLATE NOCASE
        """
    )
    fun observeOutstandingBalances(): Flow<List<PartyOutstandingBalance>>

    @Query(
        """
        SELECT partyId FROM sales
        WHERE date BETWEEN :startEpochDay AND :endEpochDay AND isDeleted = 0
        UNION
        SELECT supplierId FROM purchases
        WHERE date BETWEEN :startEpochDay AND :endEpochDay AND isDeleted = 0
        UNION
        SELECT partyId FROM payments
        WHERE date BETWEEN :startEpochDay AND :endEpochDay AND isDeleted = 0
        """
    )
    fun observePartyIdsWithActivityBetween(
        startEpochDay: Int,
        endEpochDay: Int
    ): Flow<List<Long>>

    @Query(
        """
        SELECT MIN(date) FROM sales
        WHERE partyId = :partyId
            AND isDeleted = 0
            AND totalPaise - paidPaise - discountPaise - COALESCE((
                SELECT SUM(a.amountPaise)
                FROM payment_allocations a
                JOIN payments pay ON pay.id = a.paymentId
                WHERE a.saleId = sales.id AND pay.isDeleted = 0
            ), 0) > 0
        """
    )
    suspend fun oldestUnpaidSaleDate(partyId: Long): Int?

    @Query(
        """
        SELECT MIN(pu.date) FROM purchases pu
        WHERE pu.supplierId = :partyId
            AND pu.isDeleted = 0
            AND pu.totalPaise - pu.paidPaise - COALESCE((
                SELECT SUM(a.amountPaise)
                FROM payment_allocations a
                JOIN payments pay ON pay.id = a.paymentId
                WHERE a.purchaseId = pu.id AND pay.isDeleted = 0
            ), 0) > 0
        """
    )
    suspend fun oldestUnpaidPurchaseDate(partyId: Long): Int?

    @Query("SELECT COUNT(*) FROM parties WHERE type = 'CUSTOMER' AND lower(trim(name)) = lower(trim(:name))")
    suspend fun countCustomersNamed(name: String): Int
}