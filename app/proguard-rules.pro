# Reglas R8 de Create (bloque I: endurecimiento).

# kotlinx.serialization: mantener serializers generados y nombres para los DTO.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.create.**$$serializer { *; }
-keepclassmembers class com.create.** { *** Companion; }
-keepclasseswithmembers class com.create.** { kotlinx.serialization.KSerializer serializer(...); }

# OkHttp / Okio / Conscrypt
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# JGit (usa reflexión en algunos almacenes)
-dontwarn org.eclipse.jgit.**
-keep class org.eclipse.jgit.** { *; }

# EdDSA (i2p)
-keep class net.i2p.crypto.eddsa.** { *; }

# Hilt / Dagger: el worker factory y las inyecciones se resuelven en compilación.
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# Room (validación de esquema en runtime)
-keep class androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.paging.**

# WebView del juego: puente por nombre
-keepclassmembers class com.create.game.GameActivity { *; }
