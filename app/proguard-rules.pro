-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
-dontwarn javax.annotation.**

-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**

-keep class com.github.catvod.** { *; }
-dontwarn com.github.catvod.**

# Keep host compatibility classes for dynamic TVBox type=3 spider.jar plugins
-keep class com.github.catvod.crawler.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class com.google.gson.** { *; }
-keep class org.jsoup.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**

-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**
-dontwarn org.jetbrains.annotations.NotNull

-keep class com.dokar.quickjs.** { *; }
-dontwarn com.dokar.quickjs.**
