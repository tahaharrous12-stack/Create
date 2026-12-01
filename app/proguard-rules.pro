# Reglas R8 de Create (bloque I + paso 2 del release).

# ── kotlinx.serialization: adaptadores de IA y DTO (chats, jobs, toolchains) ──
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.create.**$$serializer { *; }
-keepclassmembers class com.create.** { *** Companion; }
-keepclasseswithmembers class com.create.** { kotlinx.serialization.KSerializer serializer(...); }

# ── OkHttp / Okio / Conscrypt ──
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ── JGit (checkpoints; usa reflexión en algunos almacenes) ──
-dontwarn org.eclipse.jgit.**
-keep class org.eclipse.jgit.** { *; }

# ── EdDSA (i2p: fallback Ed25519 en Android 26–32) ──
-keep class net.i2p.crypto.eddsa.** { *; }

# ── Hilt / Dagger / WorkManager-Hilt ──
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# ── Room (validación de esquema en runtime) ──
-keep class androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.paging.**

# ── Chaquopy (Python): integración futura del bloque F ──
-keep class com.chaquo.python.** { *; }
-keep class com.chaquo.python.android.** { *; }
-dontwarn com.chaquo.python.**

# ── JNI: preservar nombres de métodos nativos (Godot/toolchains futuras) ──
-keepclasseswithmembernames class * { native <methods>; }

# ── API de plugins declarativos (carga por reflexión) ──
-keep class com.create.agent.plugins.** { *; }
-keepclassmembers class com.create.core.ai.PromptEntry { *; }

# ── WebView del juego: puente por nombre ──
-keepclassmembers class com.create.game.GameActivity { *; }

# ── Modelos de dominio usados por nombres en reglas/JSONL ──
-keep class com.create.core.model.** { *; }

