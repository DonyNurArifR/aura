# LiteRT-LM is called back from native code by class and method name.
-keep class com.google.ai.edge.litertlm.** { *; }

# Charms (the vector database) and the JNA library it calls through reach native code by class, field and method name.
-keep class uniffi.charms_mobile.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn java.awt.**
