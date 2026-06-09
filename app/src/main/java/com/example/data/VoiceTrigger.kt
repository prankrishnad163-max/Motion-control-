package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "voice_triggers")
data class VoiceTrigger(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phrase: String,       // e.g. "scroll down"
    val mappedAction: String, // e.g. "SCROLL_DOWN", "SCROLL_UP", "NAV_NEXT", "BACK", "TOGGLE_FLASHLIGHT", "OPEN_DETAILS", "GO_HOME"
    val isCustom: Boolean = true
)

@Entity(tableName = "hands_free_logs")
data class HandsFreeLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,          // "VOICE", "GESTURE", "SYSTEM"
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)
