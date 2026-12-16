# Math kernel contract and Symja spike

Status: foundation implemented; Symja selected as the first optional on-device
kernel after tablet measurement (`docs/math-kernel-benchmark.md`); no runtime is
shipped in the app yet.

## Modules

- `core:kernel` defines the transport-independent `MathKernel` boundary,
  request/result types, capabilities, explicit error kinds, a serialized job
  coordinator, a deterministic mock kernel, a shared LaTeX AST parser/renderer,
  a shared 46-case evaluation corpus, and a 2D/3D plot sampler.
- `core:kernel-symja` is an evaluation-only JVM module. It is intentionally not
  a dependency of `:app` while the runtime and licence/size trade-offs are
  evaluated.

## Contract

- LaTeX remains the notebook source of truth. Requests carry LaTeX plus the
  operation and variable.
- Results can carry LaTeX, a numeric value, steps, plot series, and an adapter
  AST string. Errors distinguish unsupported syntax, invalid input, timeouts,
  cancellation, unavailable kernels, and internal failures.
- `KernelLatexParser` and `KernelLatexRenderer` round-trip the supported LaTeX
  subset (fractions, roots, Greek, powers, relations, matrices, piecewise
  expressions, and integrals), rejecting malformed syntax with `INVALID_INPUT`
  and unsupported constructs with `UNSUPPORTED`.
- `KernelCorpus` labels 46 cases across symbolic, malformed, unsupported, and
  plot-sampling categories and is run by both the mock and Symja test suites.
- `KernelJobCoordinator` serializes requests, applies a timeout, propagates
  caller cancellation, and converts kernel exceptions into explicit failures.
  This matches the intended single-worker background model from ADR 0018.

## Symja spike

The spike uses `org.matheclipse:matheclipse-core:3.2.0` and covers:

- LaTeX input through Symja's `TeXParser`.
- Simplify, expand, factor, solve, differentiate, integrate, and numeric
  evaluation.
- LaTeX output through `TeXUtilities`.
- Explicit invalid-input handling.

Observed strengths:

- Pure JVM, no NDK or companion app.
- LaTeX-to-expression bridge is available in the core artifact.
- Symbolic operations return useful results for the initial school-level corpus.
- The evaluator is stateful, so the serialized coordinator is required.

Observed risks:

- The dependency tree is large (Symja core plus Hipparchus, Guava, Commons,
  graphing, and related modules). APK size and startup must be measured before
  shipping.
- Symja's TeX parser is permissive; incomplete input can produce placeholder
  expressions instead of a parser error. The adapter currently rejects
  `Null` placeholders and must expand this validation with a labelled corpus.
- Result quality and LaTeX round-trip need broader coverage before choosing
  Symja over Giac.
- Steps are not exposed by this adapter yet. Plotting now uses the shared
  `KernelPlotSampler` to produce `KernelPlot2D`/`KernelPlot3D` sampled data for
  our own renderer instead of Symja's Java2D output; this is covered by the
  shared 2D/3D plot-sampling corpus cases.

## Tablet measurement and selection

On the Lenovo TB361FU (Android 16 / API 36), an R8 release probe with Symja added
6.10 MiB (+9.39%) to the production APK and 14.52 MiB to the AAB. The evaluator
took 1.23 s for construction plus first result, 9.6 ms median warm latency
across 65 repeated samples, and ~28 MB additional PSS; all 46 corpus cases
passed. Symja is selected as the first optional on-device kernel, while keeping
Giac as fallback. See [math-kernel-benchmark.md](math-kernel-benchmark.md).

## Next evaluation steps

1. Add editor-facing kernel settings/consent/diagnostics and derived-result
   actions before any kernel is included as an app dependency.
2. Complete the licence/notices audit for the exact Symja transitive modules.
3. Keep Giac as the fallback if Symja misses the algebra or plotting bar.
