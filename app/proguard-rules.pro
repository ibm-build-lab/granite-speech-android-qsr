# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Keep llama.cpp JNI classes
-keep class io.github.ljcamargo.llamacpp.** { *; }
-keepclassmembers class io.github.ljcamargo.llamacpp.** { *; }

# Keep native methods
-keepclasseswithmembernames class * {
    native <methods>;
}
