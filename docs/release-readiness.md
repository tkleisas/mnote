# Release readiness — 0.20.0-beta13 (versionCode 48)

Date: 2026-12-16
Release artifacts: `~/.mnote/releases/mnote-0.20.0-beta13.{apk,aab}`
Signing certificate SHA-256: `6A:53:B4:83:6E:8A:F3:24:CD:BC:E2:B1:83:BF:3E:C7:4C:64:82:A8:55:C2:C4:62:A6:C9:34:7D:B1:C6:6A:17`

## Automated verification

- `./gradlew check`: **passed** — JVM/unit tests, Kover core coverage gates,
  Detekt, ktlint/Spotless, Android lint, architecture tests.
- Production APK verification (`scripts/verify-release-apk.sh`): **passed** —
  package/version, arm64-v8a + armeabi-v7a only, no bundled model weights or
  Compose debug tooling, production certificate, `zipalign -P 16`, and ELF
  `0x4000` load alignment.
- Production AAB built and signed with the same production certificate.
- R8 minification and resource shrinking enabled; mapping file generated at
  `app/build/outputs/mapping/release/mapping.txt`.
- Shared math kernel corpus: 46/46 cases pass on JVM adapapters and tablet run.
- Tablet Symja benchmark: +6.10 MiB APK delta, 1.23 s cold total, 9.6 ms warm
  median, ~28 MB PSS (`docs/math-kernel-benchmark.md`).

## Device matrix

| Device | OS / API | ABI | Configuration | Result |
|---|---|---|---|---|
| Lenovo TB361FU (`HA2G9C5R`) physical tablet | Android 16 / API 36 | arm64-v8a, armeabi-v7a | 1600×2560, density 320; portrait + landscape tests | **114/114 device tests passed**; library smoke shows all 5 notebooks; schema v4 data preserved |
| Android SDK emulator (`emulator-5554`) | Android 10 / API 29 | x86_64 | 1600×2560 override, density 320 | **114/114 device tests passed** |
| Untested hardware | — | — | OEM Android skins, Android 8/9 minimum API 26, S Pen devices | Manual field matrix pending before 1.0 |

Device-suite coverage includes archive round-trip, golden A4/16:10/16:9 page
rendering, PDF raster parity, Greek math vector export, formula assist, kernel
settings/diagnostics/benchmark, geometry/image/math/plot gestures, group/lasso
selection, settings consent, and kernel plot dialog flows.

## Migration verification

- `SchemaMigrationTest` covers every released schema version:
  - v1 → v4: visible ink preserved, v4 metadata/group columns default safely.
  - v2 → v4: hidden source ink preserved, metadata defaults added.
  - v3 → v4: group membership preserved, lock/hidden/opacity defaults added.
- Current schema version asserted as 4.
- Physical tablet migration from baseline schema v3 to v4 was previously
  applied and re-verified after test runs: schema 4, 210 pages, 500 items,
  2 plots, 5 notebooks preserved.
- Tablet database backup before each destructive/device-suite run:
  `/tmp/mnote-tablet-backup-20261216-beta13`.

## Field testing and smoke checks

- Physical tablet library launch smoke: all five existing notebooks render in
  the Greek UI; no fatal exceptions; app process stays alive; existing data
  preserved.
- Physical tablet device suite (114 tests) passes with production-like R8 code
  paths covered by unit/lint checks; debug build shares the same app code.
- Presentation protocol/snapshot tests are covered by server and instrumentation
  tests; a live PC browser/venue LAN field session remains a manual sign-off.
- Manual stylus latency/edge-case session and long-duration editing field test
  remain manual sign-off items.
- Formula-assist real-handwriting tuning is **blocked on user-provided opt-in
  samples**: the tablet has no `files/recognition-samples` directory and capture
  is disabled by default. Enable debug Settings → Capture recognition samples,
  write real formulas with the pen, approve/correct ghosts, then export samples.

## Documentation and notices

- `THIRD_PARTY_NOTICES.md` updated for Symja and its transitive runtime
  libraries, optional-model privacy, and test/build tooling.
- `docs/releasing.md` documents production signing, R8, 16 KB alignment, AAB,
  and verification.
- `docs/math-kernel-benchmark.md` records the Symja tablet benchmark and
  runtime decision.
- Remaining 1.0 manual gates: real-handwriting sample tuning, PC/browser
  presentation field session, manual stylus field session, licence sign-off,
  and field device-matrix expansion.
