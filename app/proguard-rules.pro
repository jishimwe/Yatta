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

# Preserve line number information for readable release stack traces (deobfuscated via the
# matching R8 mapping.txt — see docs/features/ship-to-device/ship-to-device-design.md).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# commons-compress references these as optional codec/logging backends it never loads on Android:
# zstd-jni (Zstandard 7z compression — CB7 support here is LZMA2/Deflate/stored only, no Zstd) and
# an SLF4J binding (none is on the classpath; commons-compress falls back to its NOP logger).
# Identified from a real assembleRelease R8 run's generated missing_rules.txt, per the plan's
# "don't pre-guess keep rules" approach.
-dontwarn com.github.luben.zstd.ZstdInputStream
-dontwarn org.slf4j.impl.StaticLoggerBinder