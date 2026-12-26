# Keep Android entry points (Activity, Service, WorkManager, Widgets, ViewModels)
-keep class com.prathyushin.musicgallery.MainActivity { *; }
-keep class com.prathyushin.musicgallery.playback.MusicPlaybackService { *; }
-keep class com.prathyushin.musicgallery.playback.BluetoothPlaybackReceiver { *; }
-keep class com.prathyushin.musicgallery.data.ListeningReminderReceiver { *; }
-keep class com.prathyushin.musicgallery.radio.LibraryIndexWorker { *; }
-keep class com.prathyushin.musicgallery.library.RealLibraryViewModel { *; }
-keep class com.prathyushin.musicgallery.widget.** { *; }
-keep class com.prathyushin.musicgallery.aod.** { *; }
-keep class com.prathyushin.musicgallery.ui.lockscreen.** { *; }

# Keep ViewModel & AndroidViewModel subclasses and constructors (reflection by ViewModelProvider)
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}

# Keep WorkManager Workers and Initializers
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * implements androidx.startup.Initializer {
    <init>();
}

# Keep Media3 / ExoPlayer, DataSource, Extractor & MediaSessionService reflection targets
-keep class androidx.media3.session.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.datasource.** { *; }
-keep class androidx.media3.extractor.** { *; }
-keep class androidx.media3.common.** { *; }

# Keep Kotlin Coroutines MainDispatcherFactory & ServiceLoader entries
-keepnames class kotlinx.coroutines.android.AndroidDispatcherFactory
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory
-keep class * implements kotlinx.coroutines.internal.MainDispatcherFactory { *; }

# Keep all app enums & their values()/valueOf() used by SessionStore & BackupManager
-keep enum com.prathyushin.musicgallery.** { *; }
-keepclassmembers enum com.prathyushin.musicgallery.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Remove verbose debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
