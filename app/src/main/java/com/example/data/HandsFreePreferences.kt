package com.example.data

import android.content.Context
import android.content.SharedPreferences

class HandsFreePreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("hands_free_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_GESTURE_SENSITIVITY = "gesture_sensitivity"
        private const val KEY_VOICE_SENSITIVITY = "voice_sensitivity"
        private const val KEY_IS_ACTIVE = "is_hands_free_active"
    }

    var gestureSensitivity: Float
        get() = prefs.getFloat(KEY_GESTURE_SENSITIVITY, 50.0f)
        set(value) = prefs.edit().putFloat(KEY_GESTURE_SENSITIVITY, value).apply()

    var voiceSensitivity: Float
        get() = prefs.getFloat(KEY_VOICE_SENSITIVITY, 75.0f)
        set(value) = prefs.edit().putFloat(KEY_VOICE_SENSITIVITY, value).apply()

    var isHandsFreeActive: Boolean
        get() = prefs.getBoolean(KEY_IS_ACTIVE, true)
        set(value) = prefs.edit().putBoolean(KEY_IS_ACTIVE, value).apply()
}
