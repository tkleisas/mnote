# Open-source math kernel candidates

Status: research note for ADR 0018. A Symja evaluation module exists in
`core:kernel-symja`; it is not an app dependency yet. See
[math-kernel-spike.md](math-kernel-spike.md).
Every candidate must pass the licence and round-trip checks before adoption.

The app is GPL-3.0-or-later, offline-first, and Android-only. A kernel should be
usable without a companion app, run off the UI thread, and be optional.

## Comparison

| Candidate | Licence | Android fit | Strengths | Main gaps |
|---|---|---|---|---|
| **Symja** | LGPL-3.0 (`core`, `parser`, `external` modules) | Pure Java, Android library, Java 11+ | Solve, calculus, simplify, matrices, arbitrary precision, plotting APIs, expression AST | Large dependency; LaTeX input needs a bridge; APK delta measured at +6.10 MiB |
| **Giac / Xcas** | GPL-3.0 | C++; Android/iOS ports exist, used on calculators | Very broad CAS, solve/calculus/geometry/plotting, mature | NDK build/size; no simple Maven Android artifact; integration and process isolation |
| **Qalculate / libqalculate** | GPL-2.0-or-later upstream; verify Android port metadata | C++ with an Android Maven port (`com.jherkenhoff:libqalculate`) | Arbitrary precision, units, equations, integrals, practical calculator features | Less general symbolic manipulation; plotting depends on gnuplot; licence of port must be confirmed |
| **SymEngine** | MIT / BSD-3-Clause | C++ with possible Android native builds | Fast symbolic core, arbitrary precision, differentiation/expansion | Not a complete CAS; limited solve/plot; needs a parser and high-level algorithms |
| **SymPy** | BSD-3-Clause | Python embedding is heavy and not a normal Android dependency | Very broad CAS, calculus, solve, plotting | Startup/size, Python runtime, packaging; better as remote/sidecar |
| **SageMath** | GPL-3.0 | Not practically embeddable | Huge integrated mathematics stack | Size/runtime; remote/desktop only |
| **Maxima** | GPL-2.0-or-later (verify) | Lisp runtime; difficult Android packaging | Mature symbolic CAS | Integration, size, plotting |
| **Mathics** | GPL-3.0 | Python; not Android-friendly | Mathematica-like language | Packaging, performance |
| **Yacas** | GPL-2.0 (verify) | Small C++ | Lightweight symbolic rules | Narrower algorithm coverage |
| **Math.NET Symbolics** | MIT | .NET-centric; not a natural Android JVM dependency | Clean C# symbolic API | Limited CAS/plotting; runtime mismatch |

## Recommended shortlist

### 1. Symja — first spike

Best first candidate because it is designed as a pure-Java Android library and
already covers symbolic simplification, algebra, calculus, equation solving,
matrices, arbitrary precision, and plotting. It also has an expression/AST
model that fits the kernel boundary.

Questions for the spike:

- Can we depend on the LGPL parser/core modules without pulling in unnecessary
  GPL modules, and do the features we need remain available?
- What is the APK size and cold-start cost on the tablet?
- How do we translate between our LaTeX parser AST and Symja expressions?
- Are solve/calculus/plot outputs good enough for school-level algebra?
- Does it stay responsive for large expressions and several parallel requests?

### 2. Giac / Xcas — second spike

Giac is the strongest general CAS on the list and is GPL-3.0. It already runs on
Android in Xcas/KhiCAS-derived projects, but there is no simple, maintained
Android Maven artifact. Treat it as an NDK integration project, not a drop-in
dependency.

Questions:

- Build size and ABI constraints (the app currently ships ARM only).
- Can it parse our LaTeX or do we need an AST translation layer?
- Process isolation: a native crash must not take down the notebook process.
- Plot output: can we extract vector series rather than embedding a bitmap?
- Is the Android port current and buildable with our NDK/API level?

### 3. Qalculate — focused numeric/units option

Qalculate is excellent for numeric evaluation, units, constants, and practical
calculator behavior. It is less suitable as the sole symbolic kernel. The
Android port is attractive, but its licence metadata must be reconciled with
the upstream “GPL-2.0-or-later” claim before use in a GPL-3.0 app.

Use it only if units/arbitrary-precision evaluation become a priority, or as a
secondary evaluator alongside a symbolic kernel.

### Not first

- **SymEngine** is a strong performance core, but it is not a complete CAS.
- **SymPy/SageMath/Maxima/Mathics** are better as optional remote or desktop
  sidecars than as embedded Android dependencies.
- **Math.NET Symbolics** and **Yacas** do not justify a runtime/integration
  change for the feature set we need.

## Required evaluation

Before selecting a kernel, run the same corpus through each candidate:

1. LaTeX round-trip: fractions, roots, Greek, powers, matrices, integrals,
   piecewise expressions, and malformed input.
2. Simplify, expand, factor, solve (linear/quadratic/systems), differentiate,
   integrate, and evaluate numerically.
3. Vector plot series for a function and a parametric curve.
4. Startup, first-result latency, repeated-result latency, memory, and APK size
   on the tablet.
5. Licence audit of the exact modules/artifacts shipped.
6. Crash isolation and cancellation behavior.

## Recommendation

The contract, local mock, shared 46-case corpus/AST layer, and tablet benchmark
are complete. **Symja is selected as the first optional on-device kernel**:
on the Lenovo TB361FU it added 6.10 MiB (+9.39%) to the R8 release APK, took
1.23 s for cold construct + first result, had 9.6 ms median warm latency, and
passed all 46 corpus cases (`docs/math-kernel-benchmark.md`). Ship it only
behind opt-in settings/consent, with **Giac** retained as the high-power
fallback and **Qalculate** as a possible numeric/units companion. Do not make
any kernel mandatory for notebook editing, export, or presentation.

This keeps the app offline-first and avoids committing the page model to a
particular CAS runtime.
