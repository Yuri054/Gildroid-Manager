# The app has no reflection-based libraries; R8's defaults are enough.
# Strip verbose logging from release builds.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
