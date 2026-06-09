package com.example.data

import kotlinx.coroutines.flow.Flow

class HandsFreeRepository(private val dao: HandsFreeDao) {
    val allVoiceTriggers: Flow<List<VoiceTrigger>> = dao.getAllVoiceTriggers()
    val recentLogs: Flow<List<HandsFreeLog>> = dao.getRecentLogs()

    suspend fun insertVoiceTrigger(trigger: VoiceTrigger) {
        dao.insertVoiceTrigger(trigger)
    }

    suspend fun deleteVoiceTrigger(id: Long) {
        dao.deleteVoiceTrigger(id)
    }

    suspend fun insertLog(log: HandsFreeLog) {
        dao.insertLog(log)
    }

    suspend fun clearLogs() {
        dao.clearLogs()
    }
}
