# Strong R8 obfuscation & hardening rules for Telefam release builds
-optimizationpasses 5
-allowaccessmodification
-repackageclasses 'tf'
-overloadaggressively
-mergeinterfacesaggressively

# Strip source file & line metadata to impede reverse engineering
-renamesourcefileattribute T
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations

# Strip verbose debug logging in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}

# Keep JNI native bridge methods intact
-keepclasseswithmembernames class com.developersforrum.company.app.nativecore.NativeAuthEngine {
    native <methods>;
}

# Keep Moshi JSON DTO models
-keepclassmembers class com.developersforrum.company.app.data.remote.** {
    <fields>;
    <init>(...);
}
-keep @com.squareup.moshi.JsonClass class * { *; }
