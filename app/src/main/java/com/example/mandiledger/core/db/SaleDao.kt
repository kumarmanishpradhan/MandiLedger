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
    val partyName: String,
    val productName: ProductName,
    val qtyBags: Int,
    val ratePerBagPaise: Long,
    val totalPaise: Long,
    val notes: String?,
    val editHistoryNote: String?
)

@Dao
interface SaleDao {
    @Query("SELECT * FROM sales WHERE isDeleted = 0 ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<SaleEntity>>

    @Query(
        """
        SELECT sales.id, sales.date, parties.name AS partyName, products.name AS productName,
            sales.qtyBags, sales.ratePerBagPaise, sales.totalPaise,
            sales.notes, sales.editHistoryNote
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
            COALESCE(SUM(totalPaise - paidPaise), 0) AS creditGivenPaise
        FROM sales
        WHERE date = :epochDay AND isDeleted = 0
        """
    )
    fun observeRunningTotals(epochDay: Int): Flow<SalesRunningTotals>

    @Transaction
    suspend fun insertSale(sale: SaleEntity): Long = insert(sale)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(sale: SaleEntity): Long

    @Query("SELECT * FROM sales WHERE id = :saleId")
    suspend fun saleById(saleId: Long): SaleEntity?

    @Update
    suspend fun update(sale: SaleEntity)

    @Transaction
    suspend fun softDelete(saleId: Long): Int {
        val sale = saleById(saleId) ?: return 0
        if (sale.isDeleted) return 0
        update(
            sale.copy(
                isDeleted = true,
                editHistoryNote = appendEditHistory(
                    sale.editHistoryNote,
                    "${java.time.LocalDateTime.now()}: Marked as deleted"
                )
            )
        )
        return 1
    }

    @Transaction
    suspend fun undoSoftDelete(saleId: Long): Int {
        val sale = saleById(saleId) ?: return 0
        if (!sale.isDeleted) return 0
        update(
            sale.copy(
                isDeleted = false,
                editHistoryNote = appendEditHistory(
                    sale.editHistoryNote,
                    "${java.time.LocalDateTime.now()}: Restored from deleted items"
                )
            )
        )
        return 1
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
}
