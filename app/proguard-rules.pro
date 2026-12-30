# Keep the WorkManager Worker class name and constructor across app updates so
# persisted periodic work can still be instantiated by WorkManager after R8 obfuscation.
-keep class io.github.mikan256.flaxiapulse.work.NotificationPollWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
    *;
}
