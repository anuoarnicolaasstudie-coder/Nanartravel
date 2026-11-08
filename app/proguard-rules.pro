# Keep Gson-serialized DTOs and stored Room JSON codecs intact under R8 minification.
-keep class nl.nanartravel.app.data.remote.** { *; }
-keep class nl.nanartravel.app.data.local.** { *; }

# Keep generic type signatures for Retrofit and Gson reflection.
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn kotlin.Unit
