package com.example.mandiledger.core.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "products",
    indices = [Index(value = ["name", "variantName"], unique = true)]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: ProductName,
    val bagWeightKg: Int,
    val variantName: String? = null,
    val defaultRatePaise: Long = 0,
    val defaultSoldInKg: Boolean = false,
    val isDeleted: Boolean = false
)

enum class ProductName {
    POTATO,
    ONION,
    GINGER,
    GARLIC
}