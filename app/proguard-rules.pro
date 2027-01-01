# CryptoDiv Pro R8 / ProGuard rules

-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# Kotlinx Serialization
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

# Keep all network, updater, chart bridge, and quant models for R8 full mode
-keep class com.cryptodivpro.app.data.remote.** { *; }
-keep class com.cryptodivpro.app.updater.ReleaseMetadata { *; }
-keep class com.cryptodivpro.app.ui.chart.Chart* { *; }
-keep class com.cryptodivpro.quant.** { *; }

# Retrofit / OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# WebView JS Bridge
-keep class com.cryptodivpro.app.ui.chart.ChartJsBridge { *; }
-keepclassmembers class com.cryptodivpro.app.ui.chart.** {
    @android.webkit.JavascriptInterface <methods>;
}
