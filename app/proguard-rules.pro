# Project-specific R8 rules.
# Jetpack Ink, SQLDelight, ONNX Runtime, Compose, and latex-renderer ship their
# own consumer rules. Ktor's optional IntelliJ debugger detector references JVM
# management APIs that are unavailable on Android.
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean

# Optional on-device Symja kernel references desktop-only / optional JVM APIs.
-dontwarn aQute.bnd.annotation.spi.ServiceConsumer
-dontwarn aQute.bnd.annotation.spi.ServiceProvider
-dontwarn edu.umd.cs.findbugs.annotations.NonNull
-dontwarn java.awt.**
-dontwarn java.lang.management.MemoryMXBean
-dontwarn java.lang.management.MemoryUsage
-dontwarn java.lang.management.ThreadMXBean
-dontwarn javax.annotation.concurrent.NotThreadSafe
-dontwarn javax.imageio.ImageIO
-dontwarn javax.lang.model.**
-dontwarn org.osgi.framework.**
