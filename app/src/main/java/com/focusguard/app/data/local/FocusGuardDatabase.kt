package com.focusguard.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.focusguard.app.data.local.dao.AppLimitDao
import com.focusguard.app.data.local.dao.CachedDailyUsageDao
import com.focusguard.app.data.local.dao.EarHealthDao
import com.focusguard.app.data.local.dao.FocusSessionDao
import com.focusguard.app.data.local.dao.PomodoroPresetDao
import com.focusguard.app.data.local.dao.ScheduledRoutineDao
import com.focusguard.app.data.local.dao.StudyNoteDao
import com.focusguard.app.data.local.dao.StudyTaskDao
import com.focusguard.app.data.local.dao.UsageLogDao
import com.focusguard.app.data.local.entity.AppLimitEntity
import com.focusguard.app.data.local.entity.CachedDailyUsageEntity
import com.focusguard.app.data.local.entity.ChecklistItem
import com.focusguard.app.data.local.entity.EarHealthSummaryEntity
import com.focusguard.app.data.local.entity.FocusSessionEntity
import com.focusguard.app.data.local.entity.PomodoroPresetEntity
import com.focusguard.app.data.local.entity.ScheduledRoutineEntity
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
        EarHealthSummaryEntity::class,
        PomodoroPresetEntity::class,
        FocusSessionEntity::class,
        ScheduledRoutineEntity::class,
        CachedDailyUsageEntity::class
    ],
    version = 5,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class FocusGuardDatabase : RoomDatabase() {

    abstract fun studyTaskDao(): StudyTaskDao
    abstract fun studyNoteDao(): StudyNoteDao
    abstract fun appLimitDao(): AppLimitDao
    abstract fun usageLogDao(): UsageLogDao
    abstract fun earHealthDao(): EarHealthDao
    abstract fun pomodoroPresetDao(): PomodoroPresetDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun scheduledRoutineDao(): ScheduledRoutineDao
    abstract fun cachedDailyUsageDao(): CachedDailyUsageDao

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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `study_tasks` ADD COLUMN `targetPomodoros` INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE `study_tasks` ADD COLUMN `completedPomodoros` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pomodoro_presets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `focusMinutes` INTEGER NOT NULL,
                        `shortBreakMinutes` INTEGER NOT NULL,
                        `longBreakMinutes` INTEGER NOT NULL,
                        `roundsBeforeLongBreak` INTEGER NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `focus_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dateKey` TEXT NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `qualityRating` TEXT NOT NULL,
                        `urgesDefeated` INTEGER NOT NULL,
                        `linkedTaskId` INTEGER,
                        `completedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `pomodoro_presets` (`name`, `focusMinutes`, `shortBreakMinutes`, `longBreakMinutes`, `roundsBeforeLongBreak`, `isBuiltIn`, `createdAtMillis`)
                    VALUES
                        ('25/5 Classic', 25, 5, 15, 4, 1, 1),
                        ('50/10 Deep', 50, 10, 20, 4, 1, 2),
                        ('15/3 Quick Sprint', 15, 3, 10, 4, 1, 3)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scheduled_routines` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `startHour` INTEGER NOT NULL,
                        `startMinute` INTEGER NOT NULL,
                        `endHour` INTEGER NOT NULL,
                        `endMinute` INTEGER NOT NULL,
                        `daysMask` INTEGER NOT NULL,
                        `actionType` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_daily_usage` (
                        `dateKey` TEXT NOT NULL,
                        `totalScreenSeconds` INTEGER NOT NULL,
                        `distractionSeconds` INTEGER NOT NULL,
                        `perAppDistractionJson` TEXT NOT NULL,
                        `hourlyDistractionJson` TEXT NOT NULL,
                        `hourlyTotalJson` TEXT NOT NULL,
                        `cachedAtMillis` INTEGER NOT NULL,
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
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
                    recurrence = TaskRecurrence.DAILY,
                    targetPomodoros = 2,
                    completedPomodoros = 0
                )
            )

            database.pomodoroPresetDao().insertAllIgnore(
                com.focusguard.app.data.repository.PomodoroPresetRepository.builtInPresets()
            )
        }
    }
}
