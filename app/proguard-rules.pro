# Keep generic type signatures and annotations for Gson
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Keep all persisted / API-serialized models & enums
-keep class com.mangalens.app.data.model.** { *; }
-keep class com.mangalens.app.data.router.ModelConfig { *; }
-keep class com.mangalens.app.data.router.ModelRuntimeState { *; }
-keep class com.mangalens.app.data.api.DiscoveredModel { *; }
-keepclassmembers enum com.mangalens.app.** { *; }

# OkHttp / Okio optional runtime references
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
