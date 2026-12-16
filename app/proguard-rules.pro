# Project-specific R8 rules.
# Jetpack Ink, SQLDelight, ONNX Runtime, Compose, and latex-renderer ship their
# own consumer rules. Ktor's optional IntelliJ debugger detector references JVM
# management APIs that are unavailable on Android.
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean
