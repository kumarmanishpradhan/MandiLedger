package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name, variantName")
    fun observeActive(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY name")
    fun observeAll(): Flow<List<ProductEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(product: ProductEntity): Long

    @Query("SELECT COUNT(*) FROM products WHERE name = :name AND variantName IS NULL")
    suspend fun countBaseForName(name: ProductName): Int

    @Query("UPDATE products SET isDeleted = 1 WHERE id = :productId")
    suspend fun softDelete(productId: Long): Int
}