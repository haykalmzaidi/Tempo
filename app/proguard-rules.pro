# Keep source file and line numbers for readable release crash traces (no method names leaked).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room entities/DAOs are kept by Room's consumer rules, plus guard AppDatabase constructor.
-keep class com.example.data.TempoDatabase { *; }

# Keep Glance widget classes instantiated by RemoteViews / WorkManager.
-keep class com.example.widget.** { *; }

# Keep notification listener and foreground service entry points.
-keep class com.example.sleep.SleepTrackingService { *; }
-keep class com.example.media.MediaNotificationListenerService { *; }

# Ignore harmless missing-class warnings for optional compile-only platform stubs.
-dontwarn java.lang.invoke.**
