# Code shrinking rules for the release build.

# Our own data classes are (de)serialized by name; keep them as-is.
-keep class com.splitworse.app.data.** { *; }
-keep class com.splitworse.app.domain.** { *; }

# kotlinx.serialization: keep generated serializers.
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * { kotlinx.serialization.KSerializer serializer(...); }

# Argon2 (native code calls back into these classes).
-keep class com.lambdapioneer.argon2kt.** { *; }

# Google sign-in via Credential Manager.
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# QR scanner
-keep class com.journeyapps.barcodescanner.** { *; }
