# Keep JNI entry points: native methods are looked up by name from C++.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Room entities and DAOs are read reflectively by generated code.
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}

# Kotlin metadata keeps enum and data-class behavior intact for reflection-free builds.
-keepattributes *Annotation*, InnerClasses, Signature
