package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface HandsFreeDao {
    @Query("SELECT * FROM voice_triggers ORDER BY phrase ASC")
    fun getAllVoiceTriggers(): Flow<List<VoiceTrigger>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVoiceTrigger(trigger: VoiceTrigger)

    @Query("DELETE FROM voice_triggers WHERE id = :id")
    suspend fun deleteVoiceTrigger(id: Long)

    @Query("SELECT * FROM hands_free_logs ORDER BY timestamp DESC LIMIT 50")
    fun getRecentLogs(): Flow<List<HandsFreeLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: HandsFreeLog)

    @Query("DELETE FROM hands_free_logs")
    suspend fun clearLogs()
}
