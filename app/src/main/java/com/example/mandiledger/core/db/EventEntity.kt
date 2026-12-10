package com.example.mandiledger.core.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "events",
    indices = [Index(value = ["date"])]
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Int,
    val name: String,
    val type: EventType,
    val impactNote: String?,
    val repeatsYearly: Boolean = false
)

enum class EventType {
    FESTIVAL,
    WEATHER,
    STRIKE,
    WEDDING_SEASON,
    OTHER
}
