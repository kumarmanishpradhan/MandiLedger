package com.example.mandiledger.core.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = PartyEntity::class,
            parentColumns = ["id"],
            childColumns = ["partyId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["date"]),
        Index(value = ["partyId"])
    ]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Int,
    val partyId: Long,
    val amountPaise: Long,
    val direction: PaymentDirection,
    val mode: PaymentMode,
    val notes: String?,
    val isDeleted: Boolean = false,
    val editHistoryNote: String? = null
)

enum class PaymentDirection {
    RECEIVED,
    PAID
}

enum class PaymentMode {
    CASH,
    UPI,
    CREDIT
}
