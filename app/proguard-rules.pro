# InTouch v0.1 — no obfuscation is enabled, but keep the rules here for the
# moment R8 is switched on (v0.2). Serialization models are referenced by their
# generated serializers, so a blanket keep of the package is enough.
-keep class net.cculture.intouch.** { *; }
-keepclassmembers class kotlinx.serialization.json.** { *; }
