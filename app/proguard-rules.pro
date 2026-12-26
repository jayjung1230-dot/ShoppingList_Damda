# Damda R8 / ProGuard Rules

# Keep WorkManager Workers instantiated via reflection
-keep class com.damda.feature.sync.PeriodicPriceSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.damda.feature.sync.DeliberationReminderWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep AppWidgetProvider & Application / Activities referenced by AndroidManifest
-keep class com.damda.app.widget.DamdaPriceDropWidgetProvider { *; }
-keep class com.damda.app.DamdaApplication { *; }

# Keep enums used with valueOf() in Room, DataStore, and JSON backup/restore
-keepclassmembers enum com.damda.core.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers enum com.damda.core.currency.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Room database & entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# Suppress optional desktop/JVM warnings from Jsoup / OkHttp
-dontwarn org.jsoup.**
-dontwarn okhttp3.**
-dontwarn okio.**
