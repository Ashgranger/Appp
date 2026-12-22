# ProGuard / R8 rules for Google Play Store release optimization

# Preserve annotations, generic signatures, and WebView JS interfaces
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve @Keep annotated classes and members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}

# Preserve stack trace line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room entities, DAOs, and generated database implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Firebase Firestore serialization & annotations
-keepclassmembers class * {
    @com.google.firebase.firestore.* <fields>;
    @com.google.firebase.firestore.* <methods>;
}
-dontwarn com.google.firebase.**

# Firebase Analytics / AppMeasurement (protects release builds if minification is enabled)
-keep public class com.google.android.gms.measurement.AppMeasurement { *; }
-keep public class com.google.android.gms.measurement.AppMeasurementService { *; }
-keep public class com.google.android.gms.measurement.AppMeasurementReceiver { *; }
-keep public class com.google.android.gms.measurement.AppMeasurementJobService { *; }
-keep class com.google.android.gms.internal.measurement.** { *; }
-keep class com.google.firebase.analytics.** { *; }
-dontwarn com.google.android.gms.measurement.**

# AndroidX Security Crypto / Google Tink keyset protobufs
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite {
    <fields>;
}
-dontwarn com.google.crypto.tink.**

# OkHttp & Okio optional platform warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**

# Kotlin Coroutines
-dontwarn kotlinx.coroutines.debug.**
