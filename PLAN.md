# mnote — product plan

## Product

A tablet-first, local-first notes app for mathematics and geometry.

Primary users:

- people taking mathematical notes (students, researchers, teachers)
- people presenting notes or worked problems from a tablet to a projector or PC

Core promise: writing with a stylus should feel immediate; mathematical notation
should look typeset; geometry should be measurable and easy to construct; and
presenting should not require installing anything on the PC.

## MVP

1. Create a notebook and pages. A4 portrait is the baseline; 16:10 and 16:9 are
   first-class page sizes, and landscape is supported.
2. Write and draw with an active stylus at the tablet's native refresh rate,
   with pressure and tilt from the pen where available.
3. Pen, highlighter, eraser, lasso selection, undo/redo, pan and zoom.
4. Insert typed LaTeX math blocks using a live preview and a math symbol palette.
5. Draw geometry: line/arrow, rectangle, ellipse/circle, polygon, arc, angle,
   point, label; snap to grid, points, intersections, and horizontal/vertical;
   show measurements; ruler, protractor, compass; rough-shape recognition.
6. Present to a browser on the same LAN: clean audience page, presenter view on
   the tablet (current + next page, notes, timer), laser pointer and live ink.
7. Export a vector PDF. Import a PDF as page backgrounds later in the milestone.
8. English (default) and Greek UI.

Out of scope for v1:

- handwriting-to-typeset math (kept behind an interface; strong later candidate)
- dynamic-constraint geometry (GeoGebra-scale)
- cloud sync, accounts, real-time collaboration
- audio recording, OCR/search, smartphone UI
- infinite canvas as the primary page model

## Roadmap

Releases are cut at the end of each phase and tagged with semantic versions.
Patch releases carry fixes; minor releases add user-visible capabilities. The
remaining work is roughly 14–20 full-time weeks for one experienced developer;
part-time is approximately double.

### 0.1.x — first editor baseline

Completed. Notebooks, pages, ink tools, page management, vector PDF export, the
math-renderer decision, presentation snapshots, and the initial 0.1.x releases.

### 0.2.0 — presentation beta

Target: 1–2 weeks.

- [x] Speaker notes: edit per page, show in the presenter overlay, never send to
  the audience.
- [x] Keep the screen awake while presenting.
- [x] Recover from a tablet LAN-address change: regenerate the URL/QR and show
  reconnect guidance.
- [ ] Venue-fallback test deferred to the next real presentation session:
  exercise hotspot or USB tethering on the target PC. This does not block
  `v0.2.0`; automatic hotspot support can follow in `0.2.x`.
- [x] Record final presentation evidence and tag `v0.2.0`.

Per-client approval, hotspot automation, and USB fallback can ship in `0.2.x`.
Venue-fallback testing is explicitly postponed until the next opportunity; the
presentation dialog carries the manual guidance in the meantime.

### 0.3.0 — editor core

Completed. Undo/redo, lasso move/delete, zoom/pan, page management with
thumbnails, notebook rename, page templates, first-run welcome, the fit-scale
dry-ink cache, a 1,000-stroke benchmark, and initial Compose instrumentation
tests are in place. Chrome-mode review is deferred until after longer use.

- [x] Undo/redo for drawing and erasing, with a per-page session history and
  50-step limit.
- [x] Lasso selection with drag-to-move and delete; undo/redo covers moves.
  Copy comes later.
- [x] Pan/zoom with a page-fit control and a hand tool.
- [x] Page thumbnails in the page manager.
- [x] Dry-ink cache at fit scale with incremental stroke appends.
- [x] Benchmark page opening with 1,000 strokes: 825 ms total at 2× on the
  target tablet (514 ms decode + 311 ms cache build). Async page decoding/cache
  preparation is follow-up work.
- [x] Delete and duplicate pages, with page selection from the page manager.
- [x] Notebook rename.
- [x] Page-template selection for new notebooks: blank, dotted, grid, lined,
  axes.
- [x] First-run welcome state with a direct create-notebook action.
- [x] Initial Compose instrumentation tests for the page manager and notebook
  chip. Full navigation/drawing flow tests remain follow-up work.
- [ ] Chrome experiment review deferred until after a longer real-use period;
  keep the three palette modes for now.

### 0.4.0 — math

Completed. Math blocks are stored as page items with LaTeX source and a cached
path-based SVG, edited with live preview and a symbol palette, moved by drag,
and rendered through the shared page painter in the editor, PDF export, and
presentation snapshots. Greek symbols and Greek `\text{}` runs are covered by an
instrumented vector-export test. Standalone typed-text page items remain future
work; `\text{}` covers mixed text inside formulas for now.

- [x] Math page-item model and persistence.
- [x] Insert/edit LaTeX blocks with live preview.
- [x] Symbol palette and `\text{}` mixed text/math.
- [x] Render math in the editor, PDF, and presentation snapshots.
- [x] Verify Greek and mixed text/math coverage.

### 0.5.0 — geometry

Completed. Geometry is a static construction model persisted as page items:
line/arrow, rectangle, ellipse/circle, polygon, arc, angle, point, and label,
with grid, point, intersection, horizontal/vertical, and angle snapping; derived
millimetre/degree measurements; move, uniform scale, and delete with unified
ink/geometry undo/redo; and shared vector rendering in the editor, PDF, and
presentation. Dedicated instrument overlays and rough-shape recognition are
0.5.x follow-ups; dynamic constraints remain post-v1.

- [x] Line/arrow, rectangle, ellipse/circle, polygon, arc, angle, point, label.
- [x] Grid, point, intersection, horizontal/vertical, and angle snapping.
- [x] Measurements, with line/angle/circle tools covering the basic ruler,
  protractor, and compass workflows.
- [x] Selection move and uniform scale, plus delete, with undo/redo.
- [x] Rotation, duplication, and label editing completed in 0.7.0.
- [x] Editor ruler/protractor guides and compass live radius completed in 0.7.0.
- [x] Conservative single-stroke recognition for lines, rectangles, and ellipses
  completed in 0.7.0.

### 0.6.0 — export and interoperability

Completed. `.mnote` backups round-trip notebooks with ink, math, shapes, notes,
and images; current pages export as PNG; and PDFs import as raster page images
that can be annotated and re-exported. File encoding, PDF rendering, and image
decoding run off the main thread with image caching. The public GPL visibility
decision remains with the project owner.

- [x] PDF import as full-page image blocks; PDF export merges the same images.
  Imported PDFs are raster because `PdfRenderer` does not expose vector import.
- [x] PNG export of the current page through the shared page painter.
- [x] Versioned `.mnote` backup/share format with transactional restore.
- [x] Accessibility labels for the new actions and performance work for image
  rendering and archive I/O.
- [x] Public GPL release decision and repository visibility.

### 0.7.0 — geometry polish

Completed. Geometry selection gained rotation and duplication; labels can be
edited in place; the palette gained a measurement-visibility toggle and
editor-only ruler/protractor guides; circle/angle drafts show live readouts; and
a conservative single-stroke recognizer converts a lassoed line, rectangle, or
ellipse with one-step composite undo. Dedicated polygon/arc/angle recognition
remains out of scope.

- [x] Shape rotation for rectangles and ellipses, and point rotation for the
  other kinds.
- [x] Label editing, duplication, and measurement visibility.
- [x] Ruler and protractor guides, compass live radius readout.
- [x] Single-stroke line/rectangle/ellipse recognition with transactional replace
  and composite undo.

### 0.8.0 — geometry editing

Completed. Geometry items now expose an explicit edit-points tool for adjusting
individual vertices, angle arms, line endpoints, arc/circle controls, and label
anchors. The eraser removes geometry outlines/filled interiors and batches
multi-shape erases into one undoable edit.

- [x] Point handles and validated vertex dragging for geometry.
- [x] Angle arm, polygon vertex, line endpoint, arc, circle, point, and label
  editing.
- [x] Eraser support for geometry shapes with batch delete and composite undo.
- [x] Instrumented gesture and eraser coverage.

### 0.8.1 — geometry rotation fix

Completed. The rotation handle was outside the normal shape hit tolerance, so
dragging it cleared the selection. Rotation handles are now hit-tested first,
available in Select and Edit points, and show a live angle readout.

- [x] Rotation-handle hit testing and live angle feedback.
- [x] Rotation regression coverage.

### 0.9.0 — visual math editor

Completed. Math blocks have a native Compose visual editor with a half-screen
live preview, a LaTeX tab, and a Settings default. LaTeX remains the stored
source of truth; the AST/layout map are transient.

- [x] Native Compose visual editor with a live formula preview; no WebView and
  no MathLive.
- [x] LaTeX remains the stored source of truth; AST/layout are transient.
- [x] Visual/LaTeX toggle in the editor, plus a default-mode preference in
  Settings.
- [x] Structures: fractions, roots, scripts, sums/products/integrals/limits,
  delimiters, accents, matrices, cases, aligned environments, and `\text{}`.
- [x] Palettes: Greek, operators, relations, arrows, sets/logic, and functions.
- [x] Tap-to-place caret, template slots, Enter/Tab slot navigation, and native
  keyboard input.
- [x] Half-screen editor with live preview: side-by-side in landscape, stacked
  with a compact keyboard-aware preview in portrait.
- [x] Formulas with blocking parser diagnostics open in the LaTeX tab; the
  LaTeX tab is always available.
- [x] Unit and instrumentation coverage for templates, slot navigation,
  orientation layout, tap placement, and insertion.

### 0.9.1 — quick numeric entry

Completed. The visual editor has a permanent number strip so coefficients,
exponents, and decimal values do not require the Android keyboard or a palette
category switch.

- [x] Digits 0–9, decimal point, decimal comma, and minus.
- [x] Numeric insertion at the current visual-editor slot.
- [x] Instrumented numeric-entry coverage.

### 0.9.2 — common variables

Completed. A second quick-entry row adds `x`, `y`, `a`, `b`, and `n` to the
visual editor so basic expressions do not require the Android keyboard.

- [x] Common-variable quick-entry row.
- [x] Insertion at the current visual-editor slot.
- [x] Instrumented variable-entry coverage.

### 0.9.3 — quick operators

Completed. `+`, `−`, `=`, `(`, and `)` join the variable row so simple algebra
can be authored without the Android keyboard.

- [x] Common operator quick keys.
- [x] Grouped variable/operator row to preserve palette height in portrait.
- [x] Instrumented operator-entry coverage.

### 0.9.4 — about, version, and credits

Completed. Settings shows the installed app version, the GPL-3.0-or-later
licence, and project credits.

- [x] Version/build display in Settings.
- [x] GPL notice in the app.
- [x] Software-engineer and product/design/QA credits.

### 0.10.0 — image-to-LaTeX

Completed. Pix2Text-MFR int8 ONNX (MIT, ~41 MB) is integrated for on-device
formula image recognition. The model is downloaded on demand with checksum
verification; the core APK and repository do not carry the weights. Results open
in the visual editor for correction.

- [x] Evaluate open candidates; Pix2Text-MFR int8 selected over the much larger
  TexTeller 3 int8.
- [x] On-device ONNX Runtime pipeline with encoder, cached decoder, and
  byte-level tokenizer.
- [x] Optional model download, checksum verification, progress/error UI, and
  licence attribution.
- [x] Photo-picker entry point from the math editor.
- [x] Recognition result inserted into the visual editor for correction.
- [x] Printed and handwritten sample verification.
- [ ] Benchmark TexTeller 3 on the tablet if a larger optional model is
  justified later.
- [x] Add a Settings model-management/delete action.
- [ ] Build a labelled Greek/`\text{}`/matrix evaluation corpus.

### 0.11.0 — editor correctness and page navigation

Completed. Page navigation is now available from a floating bottom control, and
the editor mutation/history path is page-scoped. Composite undo uses one
repository transaction. Rendering follows the stored global z-order.

- [x] Previous/next/add page navigator with page position.
- [x] Page-switch guards for ink save/erase and a serialized page-command queue.
- [x] Page-race regression tests.
- [x] Atomic composite undo/redo repository transaction.
- [x] Interleaved global z-order in the shared page painter.
- [x] Archive entry bounds and PDF import pixel/PNG budgets.
- [x] Recognition service injected from `AppContainer`; no service locator.
- [x] CI release build, SDK/doc consistency pass.
- [x] Serialized page-command queue for load/select/add/delete/duplicate/move.
- [x] Preserve A→B→A reselection while a page load is pending.
- [x] Restore green CI with current Android/Gradle/JDK actions.
- [x] Boundary tests for archive expansion, PDF budgets, and atomic rollback.
- [x] Stream archive import/export with deduplicated binary PNG assets
  (format v2, version 1 still readable).
- [x] Split the large geometry, editor-screen, and repository files by responsibility.

### 0.12.0 — interactive z-order

Completed. The live editor uses the shared global z-interleaved renderer through
a page-content cache; geometry and math are interaction overlays.

- [x] Cache images, ink, geometry, and math in one z-sorted page bitmap.
- [x] Exclude dragged geometry/math from the cache and float the preview above.
- [x] Force a live z-interleaved draw during lasso dragging.
- [x] Keep wet ink above committed content.
- [x] Split `GeometryLayer`, `EditorScreen`, and repository row mappers into
  focused files.
- [x] Archive format v2: binary, deduplicated image assets and streaming I/O.

### 0.12.1 — archive memory

Completed. `.mnote` v2 streams ZIP entries and stores PNGs as deduplicated
binary assets; v1 remains readable.

- [x] Binary image assets keyed by SHA-256, one entry per unique PNG.
- [x] Streaming encode/decode with bounded archive, entry, total, and asset count.
- [x] Version 1 compatibility test with array-encoded images.
- [x] Device-level export/import round-trip through the Android store and an
  in-memory SQLDelight database, including duplicate image assets.
- [x] Real-device validation: a 199-page notebook exported as a 62 MB v2 ZIP
  with 199 unique assets from 205 image items.

### 0.12.2 — recognition model management

Completed. Settings shows the optional model state and can delete it.

- [x] Installed/missing status from the recognition service.
- [x] Confirmed delete that closes ONNX sessions and removes model files.
- [x] Downloads remain on demand through the math editor.

### 0.13.0 — page-streamed archives and lasso feedback

Completed. Archive v3 and PDF import stream page-by-page; lasso selection is
visible and pending-save ink stays on screen.

- [x] Per-page `.mnote` v3 entries with binary assets.
- [x] Repository streaming import inside one transaction.
- [x] PDF import renders and inserts one page at a time.
- [x] Pending-save strokes drawn during lasso live rendering.
- [x] Selection halo, tinted bounds, and handles for lasso-selected strokes.
- [x] Cache/painter parity tests for mixed z-order, zoom, erase, and undo.
- [x] Preview APK artifact verification in CI and the release procedure.
- [x] Move database images to content-addressed assets with orphan cleanup.

### 0.13.1 — metadata bounds

Completed. Page JSON is bounded separately from streamed assets.

- [x] 64 MiB manifest/notebook/page metadata ceiling.
- [x] Math drag-preview regression test above cached content.

### 0.13.2 — PDF and preview parity

Completed. PDF export is page-streamed and its raster output is compared with
the shared painter.

- [x] PDF export loads pages one at a time.
- [x] PDF-raster parity test with mixed content.
- [x] Geometry drag-preview z-order test.
- [x] Checked-in golden images for A4, 16:10, and 16:9.

### 0.14.0 — content-addressed image assets

Completed. Image bytes live once on disk, referenced by SHA-256.

- [x] File-backed asset store with prefix sharding and atomic writes.
- [x] Image payload v2 references a hash; version 1 remains readable.
- [x] One-time inline-image migration on library load.
- [x] Duplicate images share one file and asset row.
- [x] Orphan cleanup after page/notebook deletion.
- [x] Real-tablet migration: database 134 MB → under 1 MB, 205 shared PNG files.
- [x] Real v3 archive import and cleanup verification.

### 0.15.0 — formula assist (beta)

In progress. Opt-in Formula assist is available for device testing.

- [x] Palette toggle, default off.
- [x] Pen-burst grouping with idle debounce and size/stroke filters.
- [x] Ink-only candidate rasterizer at bounded resolution.
- [x] Serialized background recognition and LaTeX-to-SVG export.
- [x] Non-destructive ghost with approve, dismiss, and resize.
- [x] Atomic ink-to-math replacement and undo.
- [x] Debug-only sample capture and ZIP export.
- [ ] Device tuning from real handwriting samples.
- [x] Edit-before-approve flow.
- [x] Math-block resizing after approval (pointer overlay and shared transform handles).

### 0.15.1 — non-destructive formula conversion

Completed baseline. Conversion is a derived-object operation instead of
deleting ink. See
[ADR 0017](docs/adr/0017-unified-page-objects-and-derivation.md).

- [x] Persist source visibility/provenance metadata (visible/sourceIds columns).
- [x] Approving formula assist hides the source strokes instead of deleting them.
- [x] Delete derived math reveals source by default.
- [x] Undo/redo conversion as one atomic hide+add operation.
- [x] Baseline-tablet schema migration and archive round-trip tests.
- [x] Reveal-source action (deleting a derived formula reveals its ink).
- [x] Re-recognize context action (recognizes source ink, edits before applying, undoable).
- [x] Explicit delete-with-source action.

### 0.15.2 — formula object manipulation

Completed. Math blocks have pointer selection, resize, move-only mode, and
source-aligned transforms.

- [x] First tap selects a math block; second tap opens the LaTeX editor.
- [x] Pointer tool exposes move and resize; move/pan tool only moves.
- [x] Moving/resizing a derived formula transforms its hidden source ink.
- [x] Lasso can select and delete math blocks.
- [ ] Unified handles for images and geometry through the same selection model.

### 0.15.3 — formula rotation

Completed. Math blocks rotate around their center.

- [x] Persisted math rotation in payload and archive.
- [x] Center-based rendering in cache, PDF, PNG, and presentation.
- [x] Pointer-tool rotation handle with preview.
- [x] Hidden source ink rotates with the formula and participates in undo.

### 0.15.4 — rotation polish

Completed. Formula rotation now has a matching frame, live preview, and reset.

- [x] Rotated selection frame and handle positions.
- [x] Live rotation preview above cached content.
- [x] Reset-rotation control.
- [x] Local-frame hidden-ink scaling for resized rotated formulas.

### 0.15.5 — selected ink manipulation

Completed. Lasso selections rotate ink around the selection center.

- [x] Rotation handle on the lasso frame with live preview.
- [x] Commit on pointer release as an undoable stroke transform.
- [x] Selected-stroke preview rotates with the frame above cached content.
- [x] Generic stroke transform history shared by move and rotate.

### 0.16.0 — unified object manipulation

In progress. Images now have the first shared object-transform slice, while the
remaining object kinds still use their own overlays.

- [x] Image pointer selection, move, resize, rotate, and delete with undo.
- [x] Persisted image rotation across payload, archive, cache, PDF, PNG, and presentation.
- [x] Image previews above cached content and move-only pan behavior.
- [x] Full-page PDF background images excluded from manipulation.
- [x] Lasso selection across ink, math, images, and geometry with rotated bounds.
- [x] Ephemeral mixed-selection move/rotate with live preview and one undoable edit.
- [x] Group rotation keeps formula source ink aligned.
- [x] Shared selection model and context toolbar (delete, duplicate, lock, visibility).
- [x] Undoable math deletion in mixed lasso deletions (reveal/re-hide source).
- [x] Atomic repository transaction for mixed-kind transforms.
- [x] Shared transform frame, rotation helpers, and rotation/resize handles for
  math, image, and plot overlays (lasso frame remains specialized).
- [x] Shared selection/context toolbar: delete, duplicate, lock, visibility, and opacity.
- [x] Persistent object metadata (lock, hidden, opacity) with schema v4 migration
  and archive v6 metadata round-trip.
- [x] Mixed-selection resize and uniform group scaling.
- [x] Math and image resizing/rotation through the same pointer overlay.
- [ ] Consistent z-order and transform behavior.
- [ ] Accessibility and gesture-arbitration tests.

### 0.17.0 — object envelope, persistent groups, and archive v4

In progress. Grouping is a persistent selection relationship, not a container
that owns child geometry. Members keep their own transforms and provenance;
group transforms are baked into members on commit and recorded as one undoable
edit.

- [x] Page item `groupId` metadata with schema v3 migration.
- [x] Lasso **Group** / **Ungroup** actions; lassoing one member expands to the group.
- [x] Group move/rotate through the shared mixed-selection transform path.
- [x] Hidden formula source ink follows group transforms.
- [x] Archive group membership (v4, carried forward in v5); import remaps group and member IDs.
- [x] Group and ungroup undo/redo.
- [x] Tap a group with the select tool and drill into a member (object members
  select individually; ink members clear the frame for lasso work).
- [ ] Group duplicate, delete, and z-order actions.
- [ ] Uniform group resize.
- [x] Page-object envelope with common bounds, transform, visibility, lock,
  opacity, provenance, and per-kind capabilities.
- [x] Tablet schema v3 migration and archive group round-trip coverage.
- [ ] Nested groups deferred.

### 0.18.0 — math kernel boundary

In progress. See [ADR 0018](docs/adr/0018-math-kernel-boundary.md),
[kernel candidates](docs/math-kernels.md), and the
[Symja spike note](docs/math-kernel-spike.md).

- [x] `MathKernel` contract, capabilities, request IDs, errors, and result types.
- [x] Serialized background job coordinator with timeout and cancellation.
- [x] Local deterministic mock adapter.
- [x] Symja evaluation module with LaTeX input/output and operation corpus.
- [x] Shared 46-case LaTeX/operation corpus in `core:kernel`, including
  2D/3D plot sampling and malformed/unsupported syntax cases.
- [x] Measure Symja APK size, cold-start latency, and memory on tablet
  (`docs/math-kernel-benchmark.md`: +6.10 MiB APK, 1.23 s cold total, 9.6 ms
  warm median, ~28 MB PSS).
- [x] Decide whether to ship Symja or fall back to Giac/Qalculate: ship Symja
  as an optional local kernel; retain Giac fallback and Qalculate secondary.
- [x] Expression/AST round-trip layer with explicit unsupported-syntax errors.
- [x] Kernel settings, consent, and diagnostics; app remains fully offline-capable.

### 0.19.0 — symbolic operations

- [x] Simplify, expand, factor, solve, differentiate, integrate, evaluate.
- [x] Derived math result blocks linked to source revisions; stale-result handling.
- [ ] Optional step-by-step results and copy/export actions.
- [ ] Golden tests and a labelled expression corpus.

### 0.20.0 — plotting and graphs

Plots are first-class page objects for 2D and 3D, not flattened images. See
[plot objects](docs/plot-objects.md).

- [x] `PlotBlock` with source expression, 2D curves or 3D surfaces, viewport,
  axes, and camera.
- [x] Shared page transform, selection, group/lasso, delete, and undo.
- [x] Vector rendering for screen, PDF, PNG, and presentation with software 3D projection.
- [x] Archive v5 plot payloads and formula-linked stale detection.
- [x] Per-series and plot-level color/style editing UI with undo.
- [x] 3D camera yaw/pitch/zoom controls and reset, separate from page transform.
- [x] Plot creation from local expressions with live 2D/3D preview.
- [x] Sampling guards for empty/undefined ranges.
- [x] Shared kernel plot sampler for 2D curves and 3D surface grids.
- [x] Plot creation flow from kernel results in the editor UI (linked plots,
  shared sampler, stale detection, and undo/redo).
- [x] Duplicate plots with undo.
- [x] Bring-to-front/send-to-back z-order actions for plots.
- [x] Stale linked plots and recompute from the current source formula.
- [x] Sampling/triangle budget tests, cache integration, and accessibility labels.

### Cross-cutting roadmap

- Treat the current tablet database as the baseline; back it up before destructive schema work.
- Pre-0.16 notebook/archive compatibility is not required.
- Keep every page mutation undoable and transactional.
- Stream large content at page/object boundaries.
- Add checked-in golden images for every new object kind.
- Benchmark object selection, rendering, and kernel jobs on the tablet.
- Preserve offline-first behavior: no automatic uploads or kernel calls.

### 1.0.0 — stable release

Automated device matrix, migration tests, licence/notices and release
readiness are recorded in [docs/release-readiness.md](docs/release-readiness.md).
Production signing material lives in `~/.mnote/`; signed release builds are
verified with `scripts/verify-release-apk.sh`. Remaining before stable 1.0:
opt-in real-handwriting tuning, live PC/browser presentation field session,
manual stylus/long-duration field testing, and OEM/min-API device expansion.

A usable MVP lands after `0.5.0`; `1.0.0` is the stability and interoperability
milestone.

## Historical M0 record

### M0 — de-risking spikes (1–2 weeks)

- Ink on the Lenovo Tab Plus 12.1 with the Lenovo Tab Pen Plus: pressure, tilt,
  palm rejection, wet/dry handoff, latency measurements at 90 Hz.
- Math renderer bake-off: completed. `huarangmeng/latex` 1.7.6 (MIT,
  Compose-native, vector SVG path export) selected over RaTeX and JLaTeXMath.
  Criteria were coverage, quality, 100-formula page performance, vector PDF
  output, font/Greek coverage, and licence. See ADR 0004.
- Browser presentation PoC: Ktor server on the tablet, high-resolution page
  snapshot plus live ink and laser, two clients, reconnect, Windows/Linux.
  Snapshot viewer, page-change refresh, vector live ink, laser, QR pairing,
  explicit viewer approval, a two-viewer session, reconnect/resync, and a
  presenter bar with timer/navigation/blank controls, a next-page preview, and
  audience snapshot preloading are working; speaker notes and venue fallbacks
  remain.
- Vector PDF PoC: ink + math + Greek text, opened in Chrome, Acrobat, Evince.

Exit criteria: measured ink latency, chosen math renderer, a viewer working on
the target PC, and a PDF that is genuinely vector.



## Risks

- Venue Wi-Fi client isolation is the most likely presentation failure; hotspot
  and USB fallbacks must be tested, not assumed.
- The Lenovo pen's latency and palm rejection must be measured; if it disappoints,
  the app is portable to an S Pen tablet without architectural change.
- 2.5K/90 Hz plus many strokes needs page caching; the Dimensity 7400 is a
  mid-range SoC.
- Math renderer quality and font/licence coverage, especially Greek, must be
  settled before deep math UI work.
- Geometry can expand without bound; v1 stops at construction, snapping, and
  measurement, not a dynamic geometry engine.

## Product decisions

- Local-first, offline by default. No analytics, no account, no cloud dependency.
- Fixed pages, not an infinite canvas, because presentation, PDF, and printing
  all want discrete pages.
- Ink strokes remain vector data; no bitmap is the source of truth.
- Presentation uses page snapshots plus a live vector overlay, not screen
  mirroring. Audience view is independent of the tablet's presenter UI.
- The writing canvas is full-bleed; controls float above it and can be
  collapsed or hidden rather than permanently reducing the page area.
- Typed math is the v1 authoring path; handwriting recognition is an optional
  future module behind an interface.
- Open source under GPL-3.0-or-later; no proprietary dependency in the core.
