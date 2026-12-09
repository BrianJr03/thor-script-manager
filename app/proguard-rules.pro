# Hidden ServiceManager is reached by reflection (VendorRootShell).
-keepclassmembers class android.os.ServiceManager { *; }

# WorkManager's Room database is created by reflection through its no-arg constructor, which R8 otherwise removes
# (the app crashes at startup in WorkManagerInitializer).
-keep class * extends androidx.room.RoomDatabase { <init>(); }
