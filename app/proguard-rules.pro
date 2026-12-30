-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.example.browser.PRBrowserJsBridge { *; }
-keep class com.example.data.** { *; }
