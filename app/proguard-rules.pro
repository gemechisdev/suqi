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
#-renamesourcefileattribute SourceFile

# Moshi codegen adapters and Retrofit interfaces are found by name/reflection
-keep class et.suqi.app.data.model.** { *; }
-keep class et.suqi.app.data.api.*Dto { *; }
-keepclassmembers class et.suqi.app.data.api.** { @com.squareup.moshi.* <fields>; }
-keep,allowobfuscation interface et.suqi.app.data.api.SuqiApiService
-keep,allowobfuscation interface et.suqi.app.data.api.AuthApi
-keepattributes Signature, RuntimeVisibleAnnotations, AnnotationDefault
# Room entities
-keep class et.suqi.app.data.local.** { *; }
