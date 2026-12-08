# ADR 0007 — Toolchain upgrade to AGP 9 and Compose 1.12

- Status: Accepted
- Date: 2026-12-09

## Context

The M0 math bake-off selected `huarangmeng/latex` 1.7.6. That release depends on
Compose Multiplatform 1.12.2, which maps to Jetpack Compose 1.12 and requires
`compileSdk 37` plus Android Gradle Plugin 9. The project was on Kotlin 2.3.20,
AGP 8.12.3, Gradle 8.13, Compose 1.9.4, and `compileSdk 36`.

API 37 is available in the installed SDK, and the target device runs Android 16
(API 36). The upgrade was done in a separate worktree and verified before
merging so the working editor build stayed available.

## Decision

- Kotlin 2.4.21, AGP 9.3.1, Gradle 9.7.0.
- Compose BOM 2026.09.00 (Compose UI 1.12.1, Material 3 1.4.0).
- `compileSdk 37`, `targetSdk 36`, `minSdk 26`.
- Use AGP 9 built-in Kotlin for `:app`; remove the
  `org.jetbrains.kotlin.android` plugin. Keep `org.jetbrains.kotlin.jvm` 2.4.21
  for the JVM modules.
- CI installs `platforms;android-37.0` and `build-tools;37.0.0`.

`compileSdk` is raised only because Compose 1.12 requires it. `targetSdk` stays
at 36 so the app does not opt into untested Android 17 behaviour changes.

## Evidence

- `./gradlew check` passes, including Detekt, ktlint, Android lint, Kover,
  Konsist, and all unit/repository tests.
- Debug and release APKs assemble.
- On the tablet: library, editor, pen colour change, ink save/reload, page add,
  page reorder, and a three-page vector PDF export were verified after the
  upgrade.
- The math lab on 1.7.6 renders the corpus, fixes `cases` column order, and
  still produces path-only SVG that Chrome renders correctly.
- The 100-formula lab measures 1326 ms cold and 1 ms warm on the tablet.

## Consequences

- Do not re-add `org.jetbrains.kotlin.android` to `:app`; AGP 9 provides the
  Kotlin extension.
- A developer machine and CI need SDK Platform 37. The app still runs on the
  Android 16 tablet.
- Compose 1.12 is the floor for the selected math renderer. Future Compose or
  renderer upgrades must be checked against API 37/AGP 9 requirements.
- The debug-only math lab remains out of release builds.
- The Gradle wrapper moves to 9.7; Gradle 10 is not yet supported by the
  current plugin set.
