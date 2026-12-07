package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UsServerDao {
    @Query("SELECT * FROM us_servers ORDER BY isBuiltIn ASC, CASE WHEN lastLatencyMs IS NULL THEN 1 ELSE 0 END, lastLatencyMs ASC, createdAt DESC")
    fun observeAllServers(): Flow<List<UsServerEntity>>

    @Query("SELECT * FROM us_servers")
    suspend fun getAllServersOnce(): List<UsServerEntity>

    @Query("SELECT * FROM us_servers WHERE id = :id LIMIT 1")
    suspend fun getServerById(id: Long): UsServerEntity?

    @Query("SELECT COUNT(*) FROM us_servers")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(server: UsServerEntity): Long

    @Query("UPDATE us_servers SET lastLatencyMs = :latencyMs WHERE id = :id")
    suspend fun updateLatency(id: Long, latencyMs: Int?)

    @Query("DELETE FROM us_servers WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: Long)
}
