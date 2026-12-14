package com.example.mandiledger.core.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "purchases",
    foreignKeys = [
        ForeignKey(
            entity = PartyEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["date"]),
        Index(value = ["supplierId"]),
        Index(value = ["productId"])
    ]
)
data class PurchaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Int,
    val supplierId: Long,
    val productId: Long,
    val qtyBags: Int,
    val totalWeightGrams: Long = 0,
    val ratePerBagPaise: Long,
    val totalPaise: Long,
    val paidPaise: Long,
    val notes: String?,
    val isDeleted: Boolean = false
)
