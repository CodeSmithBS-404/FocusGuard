package com.focusguard.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.focusguard.app.data.local.dao.AppLimitDao
import com.focusguard.app.data.local.dao.EarHealthDao
import com.focusguard.app.data.local.dao.StudyNoteDao
import com.focusguard.app.data.local.dao.StudyTaskDao
import com.focusguard.app.data.local.dao.UsageLogDao
import com.focusguard.app.data.local.entity.AppLimitEntity
import com.focusguard.app.data.local.entity.ChecklistItem
import com.focusguard.app.data.local.entity.EarHealthSummaryEntity
import com.focusguard.app.data.local.entity.StudyNoteEntity
import com.focusguard.app.data.local.entity.StudyTaskEntity
import com.focusguard.app.data.local.entity.TaskPriority
import com.focusguard.app.data.local.entity.TaskRecurrence
import com.focusguard.app.data.local.entity.UsageLogEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        StudyTaskEntity::class,
        StudyNoteEntity::class,
        AppLimitEntity::class,
        UsageLogEntity::class,
        EarHealthSummaryEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class FocusGuardDatabase : RoomDatabase() {

    abstract fun studyTaskDao(): StudyTaskDao
    abstract fun studyNoteDao(): StudyNoteDao
    abstract fun appLimitDao(): AppLimitDao
    abstract fun usageLogDao(): UsageLogDao
    abstract fun earHealthDao(): EarHealthDao

    companion object {
        private const val DB_NAME = "focusguard.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ear_health_summaries` (
                        `dateKey` TEXT NOT NULL,
                        `safeSeconds` INTEGER NOT NULL,
                        `cautionSeconds` INTEGER NOT NULL,
                        `dangerSeconds` INTEGER NOT NULL,
                        `highVolumeAlertCount` INTEGER NOT NULL,
                        `longestContinuousSeconds` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`dateKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: FocusGuardDatabase? = null

        fun getInstance(context: Context): FocusGuardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FocusGuardDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(SeedCallback())
                    .build()
                    .also { INSTANCE = it }
            }
        }

        private class SeedCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                CoroutineScope(Dispatchers.IO).launch {
                    INSTANCE?.let { database ->
                        seedInitialData(database)
                    }
                }
            }
        }

        private suspend fun seedInitialData(database: FocusGuardDatabase) {
            val defaultApps = listOf(
                AppLimitEntity(
                    packageName = "com.instagram.android",
                    appName = "Instagram",
                    isDistractionApp = true,
                    softLimitMinutes = 10,
                    hardLimitMinutes = 15,
                    dailyCapMinutes = 30,
                    cooldownMinutes = 3,
                    isPreHighlighted = true
                ),
                AppLimitEntity(
                    packageName = "com.google.android.youtube",
                    appName = "YouTube",
                    isDistractionApp = true,
                    softLimitMinutes = 10,
                    hardLimitMinutes = 15,
                    dailyCapMinutes = 45,
                    cooldownMinutes = 3,
                    isPreHighlighted = true
                ),
                AppLimitEntity(
                    packageName = "com.snapchat.android",
                    appName = "Snapchat",
                    isDistractionApp = true,
                    softLimitMinutes = 10,
                    hardLimitMinutes = 15,
                    dailyCapMinutes = 25,
                    cooldownMinutes = 3,
                    isPreHighlighted = true
                ),
                AppLimitEntity(
                    packageName = "com.reddit.frontpage",
                    appName = "Reddit",
                    isDistractionApp = true,
                    softLimitMinutes = 10,
                    hardLimitMinutes = 15,
                    dailyCapMinutes = 30,
                    cooldownMinutes = 3,
                    isPreHighlighted = true
                ),
                AppLimitEntity(
                    packageName = "com.twitter.android",
                    appName = "X",
                    isDistractionApp = true,
                    softLimitMinutes = 10,
                    hardLimitMinutes = 15,
                    dailyCapMinutes = 25,
                    cooldownMinutes = 3,
                    isPreHighlighted = true
                ),
                AppLimitEntity(
                    packageName = "com.zhiliaoapp.musically",
                    appName = "TikTok",
                    isDistractionApp = true,
                    softLimitMinutes = 10,
                    hardLimitMinutes = 15,
                    dailyCapMinutes = 30,
                    cooldownMinutes = 3,
                    isPreHighlighted = true
                )
            )
            database.appLimitDao().insertAllIgnore(defaultApps)

            database.studyNoteDao().insertNote(
                StudyNoteEntity(
                    title = "Today's Study Focus",
                    content = "Pin any note here to see it automatically inside anti-doomscroll interventions.",
                    checklist = listOf(
                        ChecklistItem(id = "c1", text = "Finish core chapter review", isChecked = false),
                        ChecklistItem(id = "c2", text = "Complete one 25-min Pomodoro block", isChecked = false),
                        ChecklistItem(id = "c3", text = "Rest eyes every 20 minutes", isChecked = false)
                    ),
                    tag = "Focus",
                    isPinnedFocus = true
                )
            )

            val twoHoursLater = System.currentTimeMillis() + 2 * 60 * 60 * 1000L
            database.studyTaskDao().insertTask(
                StudyTaskEntity(
                    title = "Review key lecture notes",
                    subject = "Study",
                    dueAtMillis = twoHoursLater,
                    priority = TaskPriority.HIGH,
                    recurrence = TaskRecurrence.DAILY
                )
            )
        }
    }
}
