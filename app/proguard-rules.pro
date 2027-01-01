# CryptoDiv Pro R8 / ProGuard rules

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.cryptodivpro.**$$serializer { *; }
-keepclassmembers class com.cryptodivpro.** {
    *** Companion;
}
-keepclasseswithmembers class com.cryptodivpro.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit / OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# WebView JS Bridge
-keepclassmembers class com.cryptodivpro.app.ui.chart.** {
    @android.webkit.JavascriptInterface <methods>;
}
