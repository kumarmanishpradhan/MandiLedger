package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class SalesRunningTotals(
    val bags: Int,
    val revenuePaise: Long,
    val creditGivenPaise: Long
)

data class SaleListItem(
    val id: Long,
    val date: Int,
    val partyId: Long,
    val partyName: String,
    val partyPhotoUri: String? = null,
    val productName: ProductName,
    val variantName: String?,
    val qtyBags: Int,
    val qtyKg: Int,
    val soldInKg: Boolean,
    val ratePerBagPaise: Long,
    val totalPaise: Long,
    val notes: String?,
    val editHistoryNote: String?,
    val paidPaise: Long = 0,
    val discountPaise: Long = 0,
    val allocatedPaise: Long = 0,
    val remainingPaise: Long = 0
)

data class FrequentlyUsedProduct(
    val productId: Long,
    val saleCount: Int
)

@Dao
interface SaleDao {
    @Query("SELECT * FROM sales WHERE isDeleted = 0 ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<SaleEntity>>

    @Query(
        """
        SELECT sales.id, sales.date, sales.partyId, parties.name AS partyName,
            parties.photoUri AS partyPhotoUri,
            products.name AS productName, products.variantName,
            sales.qtyBags, sales.qtyKg, sales.soldInKg,
            sales.ratePerBagPaise, sales.totalPaise,
            sales.notes, sales.editHistoryNote, sales.paidPaise, sales.discountPaise,
            COALESCE((
                SELECT SUM(a.amountPaise)
                FROM payment_allocations a
                JOIN payments pay ON pay.id = a.paymentId
                WHERE a.saleId = sales.id AND pay.isDeleted = 0
            ), 0) AS allocatedPaise,
            MAX(0, sales.totalPaise - sales.paidPaise - sales.discountPaise - COALESCE((
                SELECT SUM(a.amountPaise)
                FROM payment_allocations a
                JOIN payments pay ON pay.id = a.paymentId
                WHERE a.saleId = sales.id AND pay.isDeleted = 0
            ), 0)) AS remainingPaise
        FROM sales
        JOIN parties ON parties.id = sales.partyId
        JOIN products ON products.id = sales.productId
        WHERE sales.isDeleted = 0
        ORDER BY sales.date DESC, sales.id DESC
        """
    )
    fun observeSaleList(): Flow<List<SaleListItem>>

    @Query(
        "SELECT * FROM sales WHERE partyId = :partyId AND isDeleted = 0 ORDER BY date, id"
    )
    fun observeForParty(partyId: Long): Flow<List<SaleEntity>>

    @Query(
        """
        SELECT
            COALESCE(SUM(qtyBags), 0) AS bags,
            COALESCE(SUM(totalPaise), 0) AS revenuePaise,
            COALESCE(SUM(totalPaise - paidPaise - discountPaise), 0) AS creditGivenPaise
        FROM sales
        WHERE date = :epochDay AND isDeleted = 0
        """
    )
    fun observeRunningTotals(epochDay: Int): Flow<SalesRunningTotals>

    @Query(
        """
        SELECT productId, COUNT(*) as saleCount
        FROM sales
        WHERE isDeleted = 0
        GROUP BY productId
        ORDER BY MAX(date) DESC, MAX(id) DESC
        LIMIT 4
        """
    )
    fun observeTopProducts(): Flow<List<FrequentlyUsedProduct>>

    @Transaction
    suspend fun insertSale(sale: SaleEntity): Long = insert(sale)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(sale: SaleEntity): Long

    @Query("SELECT * FROM sales WHERE id = :saleId")
    suspend fun saleById(saleId: Long): SaleEntity?

    @Query(
        """
        SELECT COALESCE(SUM(a.amountPaise), 0)
        FROM payment_allocations a
        JOIN payments pay ON pay.id = a.paymentId
        WHERE a.saleId = :saleId AND pay.isDeleted = 0
        """
    )
    suspend fun allocatedPaymentsForSale(saleId: Long): Long

    @Update
    suspend fun update(sale: SaleEntity)

    @Transaction
    suspend fun applyDiscount(
        saleId: Long,
        amountPaise: Long,
        discountDate: Int,
        changedAt: String
    ) {
        require(amountPaise > 0) { "Discount must be greater than zero." }
        val sale = saleById(saleId) ?: throw IllegalArgumentException("Sale does not exist.")
        require(!sale.isDeleted) { "Deleted sales cannot be settled." }
        val remaining = sale.totalPaise - sale.paidPaise - sale.discountPaise -
            allocatedPaymentsForSale(saleId)
        require(amountPaise <= remaining) { "Discount exceeds the remaining due." }
        update(
            sale.copy(
                discountPaise = Math.addExact(sale.discountPaise, amountPaise),
                discountDate = discountDate,
                editHistoryNote = appendEditHistory(
                    sale.editHistoryNote,
                    "$changedAt: Less/discount of $amountPaise paise applied"
                )
            )
        )
    }

    @Transaction
    suspend fun updateNotesWithHistory(
        saleId: Long,
        notes: String?,
        changedAt: String
    ): Boolean {
        val sale = saleById(saleId) ?: return false
        if (sale.notes == notes) return false
        val entry = "$changedAt: Notes changed from ${sale.notes.orEmpty()} to ${notes.orEmpty()}"
        val history = appendEditHistory(sale.editHistoryNote, entry)
        update(sale.copy(notes = notes, editHistoryNote = history))
        return true
    }

    @Transaction
    suspend fun insertSaleLines(lines: List<SaleEntity>, paidPaise: Long): List<Long> {
        require(lines.isNotEmpty())
        require(lines.all { line ->
            line.totalPaise >= 0 && if (line.soldInKg) {
                line.qtyKg > 0 && line.qtyBags == 0
            } else {
                line.qtyBags > 0 && line.qtyKg == 0
            }
        }) { "Sale quantities must be positive and use one stock unit." }
        val total = lines.sumOf { it.totalPaise }
        require(paidPaise in 0..total)
        val requestedByProduct = lines.groupBy { it.productId }.mapValues { (_, productLines) ->
            productLines.sumOf { line ->
                if (line.soldInKg) {
                    Math.multiplyExact(line.qtyKg.toLong(), 1_000L)
                } else {
                    val stock = inventoryForProduct(line.productId)
                    require(
                        stock.purchasedBags > 0 &&
                            stock.purchasedWeightGrams / stock.purchasedBags > 0
                    ) {
                        "This product has no available stock."
                    }
                    Math.multiplyExact(
                        line.qtyBags.toLong(),
                        stock.purchasedWeightGrams / stock.purchasedBags
                    )
                }
            }
        }
        requestedByProduct.forEach { (productId, requestedGrams) ->
            val stock = inventoryForProduct(productId)
            require(requestedGrams <= stock.availableWeightGrams) {
                "Sale quantity exceeds available stock."
            }
        }
        var remainingPaid = paidPaise
        return lines.map { line ->
            val linePaid = remainingPaid.coerceAtMost(line.totalPaise).coerceAtLeast(0)
            remainingPaid -= linePaid
            val stock = inventoryForProduct(line.productId)
            val stockWeightGrams = if (line.soldInKg) {
                Math.multiplyExact(line.qtyKg.toLong(), 1_000L)
            } else {
                Math.multiplyExact(
                    line.qtyBags.toLong(),
                    stock.purchasedWeightGrams / stock.purchasedBags
                )
            }
            insert(line.copy(paidPaise = linePaid, stockWeightGrams = stockWeightGrams))
        }
    }

    @Query(
        """
        SELECT
            COALESCE((SELECT SUM(qtyBags) FROM purchases
                WHERE productId = :productId AND isDeleted = 0), 0) AS purchasedBags,
            COALESCE((SELECT SUM(totalWeightGrams) FROM purchases
                WHERE productId = :productId AND isDeleted = 0), 0) AS purchasedWeightGrams,
            MAX(0,
                COALESCE((SELECT SUM(totalWeightGrams) FROM purchases
                    WHERE productId = :productId AND isDeleted = 0), 0)
                - COALESCE((SELECT SUM(stockWeightGrams) FROM sales
                    WHERE productId = :productId AND isDeleted = 0), 0)
            ) AS availableWeightGrams
        """
    )
    suspend fun inventoryForProduct(productId: Long): ProductInventoryBalance
}

data class ProductInventoryBalance(
    val purchasedBags: Long,
    val purchasedWeightGrams: Long,
    val availableWeightGrams: Long
)
