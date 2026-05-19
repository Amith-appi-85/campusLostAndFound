# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in the Android SDK tools.

# Keep Firebase classes
-keepattributes Signature
-keepattributes *Annotation*

# Keep data classes
-keep class com.campus.lostandfound.models.** { *; }
