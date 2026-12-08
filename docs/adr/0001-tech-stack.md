# ADR 0001 — Technology stack

- Status: Accepted; toolchain versions amended by ADR 0007
- Date: 2026-12-08 (amended 2026-12-09)

## Context

mnote needs low-latency stylus ink, fast local persistence, a tablet-first UI,
and a zero-install presentation path to Windows and Linux PCs. The team is
comfortable with Kotlin and Jetpack Compose.

## Decision

- Kotlin 2.3.20, AGP 8.12.3, Gradle 8.13, JDK 17+ (JBR 21 locally).
  Current versions after ADR 0007: Kotlin 2.4.21, AGP 9.3.1, Gradle 9.7.0,
  Compose BOM 2026.09.00, compileSdk 37.
- Jetpack Compose with Material 3
- Jetpack Ink 1.0.0 for wet/dry ink, brushes, eraser geometry, and stroke storage
- SQLite through SQLDelight 2.4.1 for persistence and indexes
- Ktor embedded server plus a bundled TypeScript/Canvas2D viewer for presentation
- `minSdk 26`, `compileSdk`/`targetSdk 36`
- English (default) and Greek (el) locales

Jetpack Ink is stable and Compose-native. It eliminates the need to build a
custom low-latency ink engine and provides a serialised stroke format. The
Android SDK on the development machine supports API 36.

## Consequences

- Ink requires `minSdk 26`, which excludes Android 7 and older.
- Ink's stroke format is a dependency format; storage versioning and migration
  tests are required.
- The PC viewer is deliberately browser-based; a native companion can reuse the
  same protocol later.
- SQLDelight keeps repositories testable on the JVM without Robolectric.

## Alternatives considered

- Custom ink engine: rejected; high risk, months of work, no product advantage.
- Room: viable, but SQLDelight gives explicit SQL and JVM-driver tests.
- Compose Multiplatform desktop app as the presentation target: deferred;
  browser is zero-install and sufficient.
- WebRTC screen mirroring: rejected for v1; raster artefacts, no presenter view,
  and unnecessary complexity.
