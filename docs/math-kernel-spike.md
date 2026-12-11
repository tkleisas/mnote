# Math kernel contract and Symja spike

Status: foundation implemented; no runtime is shipped in the app yet.

## Modules

- `core:kernel` defines the transport-independent `MathKernel` boundary,
  request/result types, capabilities, explicit error kinds, a serialized job
  coordinator, and a deterministic mock kernel.
- `core:kernel-symja` is an evaluation-only JVM module. It is intentionally not
  a dependency of `:app` while the runtime and licence/size trade-offs are
  evaluated.

## Contract

- LaTeX remains the notebook source of truth. Requests carry LaTeX plus the
  operation and variable.
- Results can carry LaTeX, a numeric value, steps, plot series, and an adapter
  AST string. Errors distinguish unsupported syntax, invalid input, timeouts,
  cancellation, unavailable kernels, and internal failures.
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
- Steps and vector plotting are not exposed by this adapter yet. Symja has
  `Plot`/`Plot3D` builtins, but the adapter must extract sampled data for our
  own 2D/3D `PlotBlock` renderer rather than relying on its Java2D output.

## Next evaluation steps

1. Expand the shared corpus: fractions, roots, Greek, powers, matrices,
   piecewise expressions, malformed input.
2. Measure cold start, first-result latency, memory, and final APK delta on the
   tablet with Symja included.
3. Decide whether to ship the core modules or isolate the kernel behind an
   optional feature module.
4. Add a settings/consent surface and a derived-result action before any kernel
   is exposed to notebook users.
5. Keep Giac as the fallback if Symja misses the algebra or plotting bar.
