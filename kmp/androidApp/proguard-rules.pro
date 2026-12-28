# The speech engine's native library finds these by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }
# Only the desktop app uses Vosk.
-dontwarn org.vosk.**
