# Add project specific ProGuard rules here.

# Strip Log.v / Log.d / Log.i in Release builds so node IDs, display names,
# and message payloads don't leak via logcat.
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
}
