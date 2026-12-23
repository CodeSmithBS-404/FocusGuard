# FocusGuard ProGuard / R8 Rules (Release Optimization)

# Keep Room database, entities, DAOs, TypeConverters, and migrations
-keep class com.focusguard.app.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.paging.**

# Keep BroadcastReceivers, Services, Activities, Admin, TileService, and Widget
-keep class com.focusguard.app.MainActivity { *; }
-keep class com.focusguard.app.FocusClockActivity { *; }
-keep class com.focusguard.app.FocusGuardApplication { *; }
-keep class com.focusguard.app.domain.alarm.** { *; }
-keep class com.focusguard.app.domain.timer.PomodoroActionReceiver { *; }
-keep class com.focusguard.app.domain.routine.RoutineAlarmReceiver { *; }
-keep class com.focusguard.app.service.** { *; }
-keep class com.focusguard.app.admin.** { *; }
-keep class com.focusguard.app.tile.** { *; }
-keep class com.focusguard.app.widget.** { *; }

# Keep Backup models & serializer
-keep class com.focusguard.app.core.backup.** { *; }

# Keep AI Planner DTOs & Neural Adaptive Engine state models
-keep class com.focusguard.app.domain.ai.** { *; }
-keep class com.focusguard.app.domain.neural.** { *; }
-keep class com.focusguard.app.domain.habits.** { *; }

# Keep enum names persisted in DataStore / Room
-keepclassmembers enum com.focusguard.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep WorkManager Workers
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Android 16+ Live Updates reflection target
-keepclassmembers class android.app.Notification$Builder {
    public android.app.Notification$Builder setRequestPromotedOngoing(boolean);
}

# Strip verbose/debug/info logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
