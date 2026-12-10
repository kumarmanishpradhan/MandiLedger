package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Query("SELECT * FROM events ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<EventEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: EventEntity): Long

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun update(event: EventEntity)

    @Query("DELETE FROM events WHERE id = :eventId")
    suspend fun delete(eventId: Long)

    @Transaction
    suspend fun save(event: EventEntity) {
        if (event.id == 0L) insert(event) else update(event)
    }
}
