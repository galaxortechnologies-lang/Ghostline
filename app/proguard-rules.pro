# Keep source file and line numbers for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Firestore data models & property annotations
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses
-keepclassmembers class com.example.data.model.** {
    public <init>(...);
    public <methods>;
    public <fields>;
}

# Room entities and generated implementations
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class com.example.data.local.** { *; }

# AndroidX Credentials / Google Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
