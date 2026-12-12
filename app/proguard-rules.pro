# Room
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# WorkManager
-keepclassmembers class * extends androidx.work.InputMerger { <init>(); }

# Firebase components (if used transitively)
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

# NewPipe Extractor (if used)
-keep class org.schabi.newpipe.extractor.** { *; }

# Kotlin serialization
-keep class kotlinx.serialization.** { *; }

# OkHttp
-keep class okhttp3.** { *; }

# Coil
-keep class coil3.** { *; }

# WorkManager workers are instantiated by reflection via WorkerFactory
-keep class * extends androidx.work.ListenableWorker { <init>(...); }

# App @Serializable models (AniList/Jikan) — keep fields + generated serializers
-keep class com.youssef.sukun.data.api.** { *; }

# Room entities and DAOs
-keep class com.youssef.sukun.data.db.** { *; }

# ML Kit on-device translation API surface (Translator, options, model manager)
-keep class com.google.mlkit.nl.translate.** { *; }

# Media3 PlayerView is instantiated from res/layout/view_trailer_player.xml
-keep class androidx.media3.ui.PlayerView { *; }

# Prevent removal of classes used via reflection for JSON parsing
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod