package com.lensai.app.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EditDao {
    @Query("SELECT * FROM edits ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<EditRecord>>

    @Query("SELECT * FROM edits WHERE id = :id")
    suspend fun byId(id: Long): EditRecord?

    @Insert
    suspend fun insert(record: EditRecord): Long

    @Query("DELETE FROM edits WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM edits")
    suspend fun clear()
}
