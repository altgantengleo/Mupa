# Mupa R8 / ProGuard Release Rules (Tahap 5)

# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.xeno.mupa.**$$serializer { *; }
-keepclassmembers class com.xeno.mupa.** {
    *** Companion;
}
-keepclasseswithmembers class com.xeno.mupa.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Media3 Service & AudioProcessor entry points
-keep class com.xeno.mupa.playback.MupaPlaybackService { *; }
-keep class com.xeno.mupa.playback.MupaMediaSessionBridge { *; }
-keep class com.xeno.mupa.playback.MupaCrossfadeEngine { *; }
-keep class com.xeno.mupa.playback.MupaMixDspProcessor { *; }
-keep class com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor { *; }

# Keep Home Screen AppWidgets & Action Receiver
-keep class com.xeno.mupa.widget.** { *; }

# Keep WebView @JavascriptInterface bridge methods (Hubungkan Spotify)
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Strip Verbose/Debug/Info logs in release builds (v2.8 Opt)
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Keep ONLY YouTube NewPipeExtractor components so R8 strips unused SoundCloud/Bandcamp/PeerTube/MediaCCC services!
-keep class org.schabi.newpipe.extractor.NewPipe { *; }
-keep class org.schabi.newpipe.extractor.ServiceList { *; }
-keep class org.schabi.newpipe.extractor.services.youtube.** { *; }
-keep class org.schabi.newpipe.extractor.stream.** { *; }
-keep class org.schabi.newpipe.extractor.downloader.** { *; }
-keep class org.schabi.newpipe.extractor.exceptions.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.schabi.newpipe.**
-dontwarn kotlin.annotations.jvm.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# Optional RE2J regex engine referenced by Jsoup (transitive from NewPipeExtractor)
-dontwarn com.google.re2j.**
