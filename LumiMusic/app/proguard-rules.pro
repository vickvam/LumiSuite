# NewPipeExtractor runs YouTube's player code through Rhino, which loads classes by reflection
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
-keep class org.schabi.newpipe.extractor.services.youtube.protos.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.**

-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }

# Compose asks a class for this field. R8 once took it out of Reels.Slot while a page still read it (2.0.1 and 2.0.2), and
# Shorts died with NoSuchFieldError. tools/cek-apk.py looks for the same in every APK that is built.
-keepclassmembers class com.vickvam.** { public static final int $stable; }
