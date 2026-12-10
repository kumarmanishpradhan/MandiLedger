package com.example.mandiledger.core.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "products",
    indices = [Index(value = ["name"], unique = true)]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: ProductName,
    val bagWeightKg: Int
)

enum class ProductName {
    POTATO,
    ONION
}
