# Keep debug metadata and reflection attributes needed by Firestore, Kotlin, Room, and Media3
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*,InnerClasses,EnclosingMethod,Exceptions
-renamesourcefileattribute SourceFile

# Standard @Keep annotations
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
-keep @com.google.android.gms.common.annotation.KeepName class * { *; }
-keepnames class * {
    @com.google.android.gms.common.annotation.KeepName *;
}

# Preserve app data models & Firestore POJOs/data classes (toObject / toObjects / @PropertyName / @DocumentId / @ServerTimestamp)
-keep class com.example.data.** { *; }
-keepclassmembers class com.example.data.** { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.DocumentId <methods>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.ServerTimestamp <methods>;
    @com.google.firebase.firestore.Exclude <fields>;
    @com.google.firebase.firestore.Exclude <methods>;
}
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }

# Firebase SDKs (Auth, Firestore, AppCheck, Firebase AI)
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
-keep class com.google.firestore.** { *; }
-dontwarn com.google.firestore.**

# Room offline cache database, entities, DAOs, and generated _Impl classes
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class com.example.data.cache.** { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep @androidx.room.Dao class * { *; }
-dontwarn androidx.room.paging.**

# Coil & OkHttp / Okio networking
-keep class coil.** { *; }
-keep interface coil.** { *; }
-dontwarn coil.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement

# Media3 / ExoPlayer / Transformer / Effect
-keep class androidx.media3.** { *; }
-keep interface androidx.media3.** { *; }
-dontwarn androidx.media3.**

# WebRTC (io.getstream:stream-webrtc-android & org.webrtc JNI callbacks)
-keep class org.webrtc.** { *; }
-keep interface org.webrtc.** { *; }
-keep class io.getstream.webrtc.** { *; }
-keep class com.example.calls.** { *; }
-dontwarn org.webrtc.**
-dontwarn io.getstream.**

# Google Mobile Ads (AdMob)
-keep class com.google.android.gms.ads.** { *; }
-keep interface com.google.android.gms.ads.** { *; }
-keep class com.google.ads.** { *; }
-dontwarn com.google.android.gms.ads.**
-dontwarn com.google.ads.**

# Google Sign-In / Credential Manager / Play Services
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.gms.auth.** { *; }
-keep class com.google.android.gms.common.** { *; }

# CameraX, ML Kit Face Detection, WorkManager, ProfileInstaller
-keep class androidx.camera.** { *; }
-keep class com.google.mlkit.** { *; }
-keep class androidx.work.** { *; }
-keep class androidx.profileinstaller.** { *; }

# Kotlin Coroutines & Reflection safety
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlin.reflect.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
