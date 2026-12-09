# Keep Android Media3, WorkManager, and widget entry points
-keep class com.prathyushin.musicgallery.playback.MusicPlaybackService { *; }
-keep class com.prathyushin.musicgallery.radio.LibraryIndexWorker { *; }
-keep class com.prathyushin.musicgallery.widget.** { *; }

# Keep enum valueOf() / values() used by SessionStore & BackupManager
-keepclassmembers enum com.prathyushin.musicgallery.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Remove verbose debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
