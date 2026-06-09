package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(entities = [VoiceTrigger::class, HandsFreeLog::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun handsFreeDao(): HandsFreeDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context, scope: CoroutineScope): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "hands_free_db"
                )
                .addCallback(DatabaseCallback(scope))
                .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class DatabaseCallback(
        private val scope: CoroutineScope
    ) : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            INSTANCE?.let { database ->
                scope.launch(Dispatchers.IO) {
                    val dao = database.handsFreeDao()
                    // Populate default triggers
                    dao.insertVoiceTrigger(VoiceTrigger(phrase = "scroll down", mappedAction = "SCROLL_DOWN", isCustom = false))
                    dao.insertVoiceTrigger(VoiceTrigger(phrase = "scroll up", mappedAction = "SCROLL_UP", isCustom = false))
                    dao.insertVoiceTrigger(VoiceTrigger(phrase = "next", mappedAction = "NAV_NEXT", isCustom = false))
                    dao.insertVoiceTrigger(VoiceTrigger(phrase = "back", mappedAction = "BACK", isCustom = false))
                    dao.insertVoiceTrigger(VoiceTrigger(phrase = "flashlight", mappedAction = "TOGGLE_FLASHLIGHT", isCustom = false))
                    dao.insertVoiceTrigger(VoiceTrigger(phrase = "details", mappedAction = "OPEN_DETAILS", isCustom = false))
                    dao.insertVoiceTrigger(VoiceTrigger(phrase = "home", mappedAction = "GO_HOME", isCustom = false))

                    dao.insertLog(HandsFreeLog(type = "SYSTEM", message = "Hands-Free system initialized with defaults."))
                }
            }
        }
    }
}
