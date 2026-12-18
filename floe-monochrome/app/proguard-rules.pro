# The app has no reflection-based libraries; R8's defaults are enough, except the methods
# Monochrome's Turnstile WebView calls through its JavaScript bridge.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
# Strip verbose logging from release builds.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
