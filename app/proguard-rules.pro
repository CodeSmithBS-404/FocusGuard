# FocusGuard ProGuard / R8 Rules

# Keep Room entities, DAOs, and TypeConverters
-keep class com.focusguard.app.data.local.entity.** { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Keep BroadcastReceivers, Services, TileService, AccessibilityService, DeviceAdminReceiver, Widget
-keep class com.focusguard.app.domain.alarm.** { *; }
-keep class com.focusguard.app.service.** { *; }
-keep class com.focusguard.app.admin.** { *; }
-keep class com.focusguard.app.tile.** { *; }
-keep class com.focusguard.app.widget.** { *; }

# Keep WorkManager Workers
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Strip verbose/debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
