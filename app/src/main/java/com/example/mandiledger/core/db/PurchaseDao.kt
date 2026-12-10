package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PurchaseDao {
    @Query("SELECT * FROM purchases WHERE isDeleted = 0 ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<PurchaseEntity>>

    @Query(
        "SELECT * FROM purchases WHERE supplierId = :partyId AND isDeleted = 0 ORDER BY date, id"
    )
    fun observeForSupplier(partyId: Long): Flow<List<PurchaseEntity>>

    @Transaction
    suspend fun insertPurchase(purchase: PurchaseEntity): Long = insert(purchase)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(purchase: PurchaseEntity): Long
}
