package com.example.mandiledger.core.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "parties")
data class PartyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String?,
    val type: PartyType,
    val segment: PartySegment,
    val creditLimitPaise: Long,
    val isTrusted: Boolean,
    val openingBalancePaise: Long = 0,
    val createdAt: Int,
    val address: String? = null,
    val email: String? = null,
    val photoUri: String? = null
)

enum class PartyType {
    CUSTOMER,
    SUPPLIER
}

enum class PartySegment {
    B2B,
    B2C
}
