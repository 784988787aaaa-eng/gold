# Room entities, DAOs, and Database
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep interface * {
    @androidx.room.Dao *;
}
-keepclassmembers class * {
    @androidx.room.Database *;
}
-keep class com.smartledger.activator.data.local.** { *; }
-keep class com.smartledger.activator.core.** { *; }

# Compose & Annotations
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# ZXing embedded scanner
-keep class com.journeyapps.barcodescanner.** { *; }
-dontwarn com.google.zxing.**
-dontwarn com.google.crypto.tink.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
