# Production ProGuard / R8 Rules for Smart Shop ERP

# Preserve readable stack traces for Play Console crash diagnostics
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Keep all Firestore data models and their fields/constructors for reflection deserialization
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** { *; }

# Keep domain enums serialized by name in Firestore
-keepclassmembers enum com.example.domain.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep @androidx.annotation.Keep annotated classes/members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
