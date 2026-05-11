# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Strip Log.v / Log.d / Log.i in Release builds (health data privacy).
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
}

# Room generated classes — Room normally ships its own consumer rules, but
# keep this as defense in depth for the DAO/Database surface area we use.
-keep class * extends androidx.room.RoomDatabase
-keepclassmembers class * {
    @androidx.room.* <methods>;
}

# Wearable: Listener-Service is resolved by name from the framework via the
# manifest; AGP keeps registered components, but the entry-point methods need
# to survive shrinking.
-keepclassmembers class com.chaosenze.fluidtrack.WearListenerService {
    public *;
}

# FluidConverters uses EntryType.valueOf(String) — preserve enum metadata.
-keepclassmembers enum com.chaosenze.fluidtrack.data.EntryType {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
