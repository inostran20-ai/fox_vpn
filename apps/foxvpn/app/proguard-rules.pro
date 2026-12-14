# Keep gomobile bindings for libv2ray (Xray core).
-keep class libv2ray.** { *; }
-keep class go.** { *; }
-keepclassmembers class * implements go.Seq.Proxy { *; }
