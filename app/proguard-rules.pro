# LiteRT-LM is called back from native code by class and method name.
-keep class com.google.ai.edge.litertlm.** { *; }

# Charms (the vector database) and the JNA library it calls through reach native code by class, field and method name.
-keep class uniffi.charms_mobile.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn java.awt.**

# sherpa-onnx: the native library finds these classes, fields and methods by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# The web tools' JNI bridge: libaura_web.so finds these methods by class and name.
-keep class com.aura.app.tools.MaraudersNative { *; }
