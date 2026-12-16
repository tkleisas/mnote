# ADR 0018 — Math kernel boundary and derived results

- Status: Accepted; contract and optional on-device Symja runtime implemented
- Date: 2026-12-11

## Context

Notebook math is currently authored as LaTeX and rendered to SVG. The next
feature family is symbolic computation: simplify, expand, factor, solve,
differentiate, integrate, evaluate numerically, show steps, and plot.

The app is offline-first and the math kernel may be local, an optional service
on the same device, or a user-provided network endpoint. Kernel availability,
latency, failures, and trust boundaries must not leak into the editor UI or the
page model.

## Decision

### 1. A transport-independent kernel contract

Define a `MathKernel` boundary in the app/domain layer, not in Compose:

- capability discovery (supported operations and limits)
- requests carrying LaTeX plus a parsed expression when available
- results carrying LaTeX, an optional expression/AST, steps, numeric results,
  and plot series
- explicit errors for unsupported syntax, timeout, unavailable kernel, and
  invalid results
- cancellation and request IDs

The kernel interface is optional. When no kernel is configured, math authoring,
formula recognition, PDF export, and presentation continue to work unchanged.

### 2. LaTeX remains the notebook source of truth

A math object stores its authored LaTeX and cached SVG. Kernel requests are
explicit user actions; kernel results never silently rewrite the authored
LaTeX. Applying a result creates a derived object linked to the source and
carries the kernel’s output LaTeX/AST for display.

An expression/AST layer is needed for reliable round-tripping and operations.
It must preserve unsupported or unrecognized constructs or reject the operation
with a clear message rather than dropping semantics.

### 3. Background job coordination

Kernel work runs through a single serialized worker with:

- one in-flight request per kernel
- conflated/latest-request semantics where appropriate
- stable request IDs so stale results cannot mutate a different revision
- timeout, cancellation, and retry policy
- progress/status UI that does not block ink or navigation

The Formula Assist worker is the reference pattern; the two should share a
small generic job coordinator rather than duplicate cancellation logic.

### 4. Derived results and graph objects

Kernel results become ordinary page objects using the provenance model from
ADR 0017:

- simplified/expanded/factored forms become derived math blocks
- solutions become result blocks or grouped result sets
- plots become first-class `PlotBlock` objects for 2D and 3D, rendered from
  sampled curve/surface data with per-series style and a separate 3D camera;
  they participate in selection, grouping, color/style editing, undo, and
  vector PDF/presentation output. See [plot objects](../plot-objects.md).
- editing the source expression marks dependent results stale and offers
  recompute; it does not silently delete them

Plot objects need their own payload: expression/source, viewport, axes,
sampling parameters, series, and a cached vector representation.

### 5. Transport adapters and trust

Possible adapters:

1. Local stub/mock for tests and offline demos.
2. A local sidecar or browser-hosted kernel reached over loopback/WebSocket.
3. A user-configured remote endpoint.

Transport details stay outside the page model. Remote use is opt-in, requires an
explicit endpoint, shows what will be sent, and never uploads a notebook
automatically. The app remains usable offline with the kernel disabled.

## Consequences

- Kernel integration can be built and tested before choosing a runtime or
  deployment model.
- Results are non-destructive and auditable through the same derivation model
  as handwriting conversion.
- New object kinds (plots, result sets) must participate in selection,
  export, backup, and z-order.
- AST round-tripping and unsupported-syntax handling are the highest technical
  risks; they need a labelled corpus and golden tests.
- A remote kernel introduces security, privacy, latency, and availability
  concerns that must be visible in settings and error states.

## Candidate research

See [open-source math kernel candidates](../math-kernels.md) for the current
shortlist and evaluation plan. Symja is the first on-device spike; Giac is the
high-power fallback; Qalculate is a possible numeric/units companion.

## Open questions

- Which expression representation should be canonical for the kernel boundary:
  a library AST, MathML, or a kernel-native form?
- Is the first runtime a local JVM/Python sidecar, a browser-hosted kernel, or a
  mock with a remote adapter?
- Should derived results be independent objects or children of a math object
  with a collapsed/expanded result panel?
- How should multi-step solutions be persisted and presented: one result block,
  a sequence of blocks, or a scrollable result card?
- What is the offline story for graphing if no kernel is available?
