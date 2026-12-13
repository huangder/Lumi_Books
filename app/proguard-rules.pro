# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renameSourcefileattribute SourceFile

# Keep Hilt classes
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper { *; }

# Keep Room classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep EPUB library classes
-keep class nl.siegmann.epublib.** { *; }
-dontwarn nl.siegmann.epublib.**

# PDFBox can use this optional JPEG2000 decoder when an app supplies it.
-dontwarn com.gemalto.jp2.JP2Decoder

# The Word converter uses HWPF's HTML output. POI's desktop drawing and Log4j's
# optional OSGi integration are not used on Android.
-dontwarn org.apache.poi.java.awt.**
-dontwarn org.apache.poi.javax.imageio.**
-dontwarn aQute.bnd.annotation.spi.**
-dontwarn org.osgi.framework.**
-dontwarn org.jspecify.annotations.NullMarked

# Keep data classes
-keep class com.huangder.lumibooks.data.** { *; }
-keep class com.huangder.lumibooks.domain.** { *; }

# Android Editor reaches this bridge through the hidden virtual
# getOffsetAtCoordinate(float, float) callback while dragging selection handles.
-keep class android.widget.ReaderGeometryTextView { *; }

# Detailed reader diagnostics must not build strings on release/benchmark hot paths.
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
}

# Kotlin 2.3 Compose generates very large default-argument bridges in the
# reader. R8's aggressive optimization can emit invalid dex for these methods
# (ART reports VerifyError: Float unexpected as arg to if-eqz/if-nez).
# Keep shrinking/resource shrinking enabled, but disable the optimizer so the
# release artifact remains verifiable on Android 16/API 36.
-dontoptimize


# Native bindings look up these types and members by name.
-keep class ai.onnxruntime.** { *; }
