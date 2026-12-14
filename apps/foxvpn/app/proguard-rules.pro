# Keep gomobile bindings for libv2ray (Xray core).
-keep class libv2ray.** { *; }
-keep class go.** { *; }
-keepclassmembers class * implements go.Seq.Proxy { *; }

# Gson reads/writes these via reflection, keep their field names.
-keep class com.fox.vpn.model.** { *; }
-keep class com.fox.vpn.store.** { *; }

-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-dontwarn com.google.gson.**
-dontwarn go.**
-dontwarn javax.naming.**
