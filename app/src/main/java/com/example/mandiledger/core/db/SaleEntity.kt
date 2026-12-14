package com.example.mandiledger.core.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sales",
    foreignKeys = [
        ForeignKey(
            entity = PartyEntity::class,
            parentColumns = ["id"],
            childColumns = ["partyId"],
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
        Index(value = ["partyId"]),
        Index(value = ["productId"])
    ]
)
data class SaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Int,
    val partyId: Long,
    val productId: Long,
    val qtyBags: Int,
    val qtyKg: Int = 0,
    val stockWeightGrams: Long = 0,
    val soldInKg: Boolean = false,
    val ratePerBagPaise: Long,
    val totalPaise: Long,
    val paidPaise: Long,
    val paymentMode: PaymentMode,
    val notes: String?,
    val isDeleted: Boolean = false,
    val editHistoryNote: String? = null,
    val discountPaise: Long = 0,
    val discountDate: Int? = null
)