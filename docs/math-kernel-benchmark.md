# Math kernel tablet benchmark and selection

Date: 2026-12-16
Device: Lenovo TB361FU (`HA2G9C5R`), Android 16 (API 36), arm64-v8a/armeabi-v7a
App baseline: `0.20.0-beta11` (versionCode 46), commit `62b2497`
Build: production-signed release with R8 minification/resource shrinking and
16 KB page alignment.

## Method

- **Runtime/memory** (`SymjaTabletBenchmarkTest`): freshly instantiated
  `SymjaMathKernel` on the tablet, measured constructor and first-result latency,
  then 5 repeated samples for 13 representative corpus cases (65 warm samples),
  followed by a full 46-case corpus pass and PSS/heap readings. Success cases
  were asserted to return `KernelResult.Success`.
- **APK/AAB size**: temporary worktree built with `:core:kernel-symja` and a kept
  `SymjaProbe` entry point that constructs `SymjaMathKernel` and calls `execute`
  for one simplify request. Built with the same R8 configuration, production
  signer, and packaging rules as the baseline release.

## Results

| Metric | Baseline | With Symja | Delta |
|---|---:|---:|---:|
| Release APK bytes | 68,175,420 | 74,576,220 | +6,400,800 (+6.10 MiB, +9.39%) |
| Release AAB bytes | 35,606,510 | 50,833,876 | +15,227,366 (+14.52 MiB, +42.77%) |

| Tablet runtime metric | Result |
|---|---:|
| Kernel constructor (cold) | 887.9 ms |
| First result after construction | 344.9 ms |
| Total construct + first result | 1,232.8 ms |
| Warm samples | 65 across 13 cases |
| Warm mean | 35.1 ms |
| Warm median | 9.6 ms |
| Warm p95 | 133.2 ms |
| Warm max | 902.0 ms |
| Full 46-case corpus after warm-up | 662.4 ms |
| PSS before → after cold result | 223,511 KB → 251,766 KB (+28,255 KB) |
| PSS before → after corpus | 223,511 KB → 252,586 KB (+29,075 KB) |
| Java heap before → after cold result | 3,341 KB → 27,712 KB (+24,371 KB) |
| Java heap after corpus | 24,757 KB |

Representative per-case warm averages (ms):

| Case | Avg ms |
|---|---:|
| fraction-simplify-rational | 134.6 |
| power-expand-binomial | 11.8 |
| power-factor-difference | 23.8 |
| power-solve-quadratic | 26.6 |
| power-differentiate-cubic | 8.7 |
| power-integrate-quadratic | 186.9 |
| numeric-pi-half | 7.7 |
| plot2d-parabola | 3.5 |
| plot3d-paraboloid | 9.3 |
| matrix-simplify-pmatrix | 7.3 |
| piecewise-cases | 5.8 |
| calculus-integral-notation | 11.6 |
| greek-solve-linear | 19.1 |

All 46 shared corpus cases run on the tablet: every success case returns the
expected result/plot, and malformed/unsupported cases execute without crashing.
Exact failure-kind assertions are covered by the JVM `SymjaMathKernelTest`.

## Decision

**Select Symja as the first optional on-device math kernel**, behind explicit
opt-in settings/consent and default-off behavior. Its measured APK delta
(+6.10 MiB, +9.39%) and warm latency are acceptable, and it passed the shared
corpus including matrices, piecewise expressions, integrals, and sampled 2D/3D
plots.

- Keep notebook editing/export/presentation fully functional without a kernel.
- Keep **Giac/Xcas** as the high-power fallback if Symja misses algebra/plotting
  requirements or licensing/size constraints; keep **Qalculate** as a possible
  secondary numeric/units companion.
- Complete the licence/notices audit and kernel settings/consent/diagnostics
  before exposing the adapter in the app.
- The benchmark probe is not an app dependency; the production app remains
  kernel-free until the settings and derived-result flows are implemented.
