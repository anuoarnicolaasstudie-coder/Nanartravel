# Keep Gson-serialized DTOs and stored Room JSON codecs intact under R8 minification.
-keep class nl.nanartravel.app.data.remote.** { *; }
-keep class nl.nanartravel.app.data.local.** { *; }
-keep class nl.nanartravel.app.data.repository.SavedPlace { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Keep generic type signatures for Retrofit and Gson reflection.
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn kotlin.Unit
