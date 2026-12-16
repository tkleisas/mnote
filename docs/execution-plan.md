# Pending work execution plan

Date: 2026-12-16
Baseline: `0.20.0-beta3` (versionCode 38), tablet schema v3, archive v5.

This plan turns the pending backlog in `PLAN.md` into ordered execution phases.
Each phase is complete only when its acceptance checks and tests pass.

## Phase 0 — baseline hygiene

- [x] Reconcile `PLAN.md` with implemented work (group archive/migration,
      archive v5, plot stale detection).
- [x] Keep the physical tablet database backed up before destructive schema or
      import/export verification.
- [x] Keep CI green and deploy each testable milestone.

## Phase 1 — finish plot lifecycle

- [x] First-class 2D/3D `PlotBlock`, persistence, archive v5, vector renderer.
- [x] Pointer/lasso/group transforms, style/color editing, camera, duplicate,
      front/back z-order.
- [x] Local expression creation and formula-linked plot creation.
- [x] Stale badge when a linked source formula changes or disappears.
- [x] Recompute a stale plot from its current source formula while preserving
      placement, style, camera, and undo history.
- [x] Improve plot accessibility labels (title/expression) and add explicit
      sampling/triangle budget tests.
- [x] Kernel-result plot creation from math blocks through the optional kernel
      and shared `KernelPlotSampler`, with linked plot provenance, stale rules,
      undo/redo, and editor dialog.

## Phase 2 — object and group interaction

- [x] Tap a persistent group with the select tool, show one group frame, and
      provide a drill-in path to individual members. Grouped math, image, plot,
      and geometry members drill into individual selection; grouped ink taps
      select the group and drill-in clears the frame for lasso work.
- [x] Shared selection/context toolbar for delete, duplicate, lock, visibility,
      and opacity across object kinds.
- [x] Mixed-selection resize and uniform group scaling through the shared lasso/group frame.
- [x] Extract shared transform frame, rotation helpers, and rotation/resize
      handle composables for object overlays.
- [x] Atomic repository transaction for mixed-kind transforms.
- [x] Undoable deletion of derived formulas in mixed selections
      (reveal/re-hide source).
- [x] Persistent common object metadata for lock, visibility, and opacity,
      with archive v6 round-trip and tablet schema v4 migration.
- [x] Page-object envelope adapters for common bounds/transform payloads,
      selection corners, capabilities, provenance, and canonical mixed transforms.

## Phase 3 — non-destructive formula actions

- [x] Reveal-source action and explicit delete-with-source action for derived formulas.
- [x] Re-recognize context action for derived formulas; recognizes transformed
      hidden source ink, opens the result for correction, preserves placement,
      and is undoable via `PageEdit.MathUpdated`.
- [x] Edit-before-approve flow for formula-assist ghosts with edited draft
      approval and undo/redo; recognition work runs off the UI thread.
- [ ] Device tuning from real handwriting samples (requires opt-in sample
      capture on the tablet).

## Phase 4 — math kernel and symbolic operations

- [x] Expand the shared LaTeX/operation corpus (46 labelled cases), including
      2D/3D plot sampling and explicit malformed/unsupported cases.
- [x] Expression/AST round-trip layer in `core:kernel` with explicit
      unsupported-syntax errors, shared sampler, and Symja/mock corpus coverage.
- [x] Measure Symja APK size, cold start, latency, and memory on the tablet
      (`docs/math-kernel-benchmark.md`: +6.10 MiB APK, 1.23 s cold total,
      9.6 ms warm median, ~28 MB PSS, 46-case corpus run).
- [x] Decide whether to ship Symja or move to Giac/Qalculate: select Symja as
      the optional on-device kernel; retain Giac as fallback and Qalculate as a
      secondary numeric/units option.
- [x] Kernel settings, consent, diagnostics, and offline behavior: opt-in
      default-off DataStore settings, explicit consent dialog, lazy on-device
      service, diagnostic report, and unavailable/no-construction checks.
- [x] Symbolic operations and derived result blocks with revision/stale rules:
      simplify/expand/factor/solve/differentiate/integrate/evaluate actions,
      persisted source provenance, stale badges/recompute, and undo/redo.

## Phase 5 — release readiness

- [x] Production signing key in `~/.mnote/` and verified signed release build.
- [x] R8 minification/resource shrinking, 16 KB zip/ELF alignment, and signed
      APK/AAB release verification for Play Store publishing.
- [x] Automated device matrix and smoke checks (physical Android 16 tablet
      and Android 10 API 29 emulator: 114/114 device tests each), schema
      migration tests v1/v2/v3 -> v4, third-party notices/Symja licence audit,
      and release-readiness documentation (`docs/release-readiness.md`).
- [ ] Manual 1.0 field sign-off: real-handwriting sample tuning (blocked on
      opt-in samples on the tablet), live PC/browser presentation field session,
      manual stylus/long-duration field session, OEM/min-API device expansion.
