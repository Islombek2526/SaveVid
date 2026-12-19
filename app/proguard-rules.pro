# Yuklovchi kutubxonalar reflection ishlatadi — ularni to'liq saqlaymiz.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.io.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**
-dontwarn java.beans.**
-dontwarn org.w3c.dom.bootstrap.**

# Ilovaning o'z kodi chalkashtiriladi (nomlar a, b, c ... ga aylanadi)
-repackageclasses 'o'
-allowaccessmodification

# Log chaqiruvlarini olib tashlash
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
