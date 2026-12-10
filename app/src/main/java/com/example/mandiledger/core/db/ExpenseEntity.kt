package com.example.mandiledger.core.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "expenses",
    indices = [Index(value = ["date"])]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Int,
    val category: ExpenseCategory,
    val amountPaise: Long,
    val notes: String?,
    val isDeleted: Boolean = false
)

enum class ExpenseCategory {
    TRANSPORT,
    LABOUR,
    RENT,
    ELECTRICITY,
    OTHER
}
