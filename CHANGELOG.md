# Changelog

All notable changes to this project will be documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- Schema migration tests from every released schema version (v1/v2/v3 → v4).
- Release readiness record with dual-device matrix, migration verification,
  field-smoke evidence, and remaining manual 1.0 gates.
- Third-party notices update for Symja and its transitive runtime libraries.

## [0.20.0-beta13] - 2026-12-16

### Added

- Kernel-result plot creation in the editor: 2D/3D kernel plot actions on math
  blocks, range dialog, shared `KernelPlotSampler` data conversion to linked
  `PlotBlock`s, persistence, stale detection, and undo/redo.
- Kernel plot operation buttons and device UI coverage for range confirmation,
  3D switching, and invalid-range validation.

## [0.20.0-beta12] - 2026-12-16

### Added

- Opt-in math kernel settings with default-off storage, explicit consent dialog,
  offline-only messaging, lazy on-device `KernelService`, and diagnostic report
  (adapter, operations, latency, sample result, errors). Disabled or
  unconsented kernel calls fail with `UNAVAILABLE` without constructing Symja.
- Derived symbolic result blocks: simplify, expand, factor, solve,
  differentiate, integrate, and evaluate actions on math blocks create linked
  results with `sourceMathId`, `sourceRevision`, and `kernelOperation`.
- Math payload v2 and archive persistence for result provenance, import ID
  remapping, stale-result detection/recompute, stale badge, and undoable result
  insertion/recompute.

## [0.20.0-beta11] - 2026-12-16

### Added

- Tablet benchmark and selection decision for Symja (`docs/math-kernel-benchmark.md`):
  +6.10 MiB APK delta, 1.23 s cold total, 9.6 ms warm median, ~28 MB PSS,
  and 46/46 corpus cases; Symja selected as the optional on-device kernel with
  Giac retained as fallback.

- Shared LaTeX expression/AST layer in `core:kernel` with round-trip rendering
  and explicit invalid-input/unsupported-syntax errors.
- Shared 46-case labelled evaluation corpus including 2D/3D plot sampling,
  fractions, roots, Greek, powers, matrices, piecewise expressions, calculus,
  malformed input, and unsupported constructs.
- Shared 2D/3D kernel plot sampler; both the deterministic mock and Symja spike
  run the corpus, including plot cases.
- Production release signing support reading credentials from
  `~/.mnote/release.properties`, plus `scripts/verify-release-apk.sh` and a
  signed production release build.
- R8 code minification and resource shrinking for release builds, with AAB
  (`bundleRelease`) output and 16 KB native-library/page alignment checks.

## [0.20.0-beta11] - 2026-12-16

### Added

- **Re-recognize** action for derived formulas. It renders the hidden source ink
  through the shared rasterizer, runs on-device recognition, prefills the math
  editor for correction, preserves the formula center/rotation/source links when
  applied, and is undoable as `PageEdit.MathUpdated`.
- Formula-assist ghost **Edit** action opens the math editor before approval;
  edited LaTeX/SVG is applied on confirmation and recorded as an undoable
  derived-formula edit.

### Changed

- Image and source-ink recognition run off the main thread.
- Regular math edits now record `PageEdit.MathUpdated` history for undo/redo.
- Formula undo/redo preserves rotation when restoring an approved math block.

## [0.20.0-beta10] - 2026-12-16

### Added

- Shared page-object envelope in `core:model` with common bounds, placement,
  canonical transform, metadata, provenance, capabilities, and adapters for
  ink, math, images, geometry, and plots.
- Selection corners for lasso/group selection are projected through the shared
  placement adapter, removing duplicated rotated-rectangle math.

### Changed

- Mixed-selection move/rotate/scale uses one `PageObjectTransform` payload for
  math, image, plot, geometry, and formula-source ink transforms.
- Rotated rectangle/ellipse geometry transforms now preserve local geometry
  orientation and update `rotationDegrees` consistently instead of rotating
  raw corner pairs.

## [0.20.0-beta9] - 2026-12-16

### Added

- Shared selection toolbar for lasso and group selections: duplicate, lock/
  unlock, hide, opacity, group/ungroup, and delete.
- Persistent object metadata for lock, visibility, and opacity across all page
  object kinds, with schema v4 migration and archive v6 metadata round-trip.
- Generic selection duplication for ink, formulas, images, geometry, and plots,
  undoable as one composite edit.
- Hidden objects are omitted from rendering and selection; a Show hidden button
  restores them. Opacity is rendered through the shared page painter.
- Locked objects are protected from transforms, deletion, and pointer editing.

### Changed

- Selection action bars stay to one horizontally scrollable row.

## [0.20.0-beta8] - 2026-12-16

### Added

- `PageObjectUpdates` batch repository API updates ink, source ink, math,
  images, shapes, and plots for one page in a single transaction.
- Mixed-selection transforms now commit atomically instead of writing each
  object kind separately.

### Changed

- Extracted the shared transform frame, rotation helpers, and rotation/resize
  handle composables used by math, image, and plot overlays.

## [0.20.0-beta7] - 2026-12-16

### Added

- Lasso and group selection frames now have a corner resize handle for uniform
  scaling around the selection center with live preview.
- Uniform scaling transforms ink, formulas and hidden source ink, images, plots,
  and geometry as one undoable edit.
- Selection action bars scroll horizontally instead of wrapping into tall
  overlays that can cover the page.

## [0.20.0-beta6] - 2026-12-16

### Added

- Select-tool tapping on a grouped object now selects the whole persistent
  group with one transform frame.
- Tapping a member inside the group frame drills into individual selection for
  math, images, plots, and geometry. Tapping outside clears the group frame.
- Grouped ink strokes participate in select-tool group taps.

## [0.20.0-beta5] - 2026-12-16

### Added

- Derived formula deletion is undoable: undo restores the math block and hides
  the revealed source ink again.
- Formula editor shows **Reveal source** for derived formulas and an explicit
  **Delete with source** action.
- Math blocks are included in undoable mixed lasso deletion.

### Fixed

- Deleting math blocks from a mixed lasso selection now participates in
  composite undo/redo.

## [0.20.0-beta4] - 2026-12-16

### Added

- Linked plot style panel can recompute a stale plot from its current source
  formula while preserving placement, style, camera, identity, and undo.
- Plot accessibility labels use the plot title or source expression.

### Changed

- Added explicit sampling/triangle budget coverage for local plot creation.

## [0.20.0-beta3] - 2026-12-12

### Added

- Edited formula blocks expose a **Plot** action. Common LaTeX constructs are
  normalized into a plot expression, and the resulting plot records its source
  formula and source revision.
- Plots linked to a changed or missing source formula show a stale badge.
- Plot-from-formula creation is undoable and uses the existing plot object
  lifecycle.

### Changed

- The plot style panel includes front/back z-order controls and camera reset.

## [0.20.0-beta2] - 2026-12-11

### Added

- Plot creation from a local safe expression evaluator. The editor dialog
  supports 2D curves and 3D surfaces, live preview, ranges, sampling, and
  optional titles.
- Plot style editor with per-series colors and line width, axes/grid toggles,
  surface color/opacity/wireframe, and 3D camera yaw/pitch/zoom with reset.
- Plot insertion, duplication, style changes, and z-order changes are undoable.
- Plots can be brought to the front or sent to the back from the style panel.

## [0.20.0-beta1] - 2026-12-11

### Added

- First-class `PlotBlock` page objects for 2D curve plots and sampled 3D
  surfaces. Plots persist with placement, rotation, style, source/provenance,
  and optional 3D camera.
- Shared vector plot renderer for screen, PDF, PNG, and presentation: 2D curves
  with axes/grid/labels and projected 3D surface cells.
- Select-tool plot manipulation: move, resize, rotate, delete, reset rotation,
  and undo/redo, with live previews above cached content.
- Lasso selection, mixed selection transforms, and groups now include plots.
- Archive v5 carries plot payloads.

### Added

- Transport-independent math-kernel contract with capabilities, request/result
  types, explicit error kinds, a serialized timeout/cancellation coordinator,
  and a deterministic mock adapter.
- Evaluation-only Symja module covering LaTeX input, symbolic operations,
  LaTeX output, and invalid-input handling. It is not an app dependency yet.
- Kernel plot data for 2D curves and sampled 3D surfaces; plots are designed as
  first-class page objects with color/style selection, grouping, and vector
  export rather than flattened images.

## [0.17.0-beta1] - 2026-12-11

### Added

- Persistent one-level groups. Grouping is stored as shared `groupId` metadata
  on page items; members keep their own transforms and provenance.
- Lasso selections expose **Group** and **Ungroup**, and lassoing one member
  expands the selection to the whole group.
- Grouped mixed selections move and rotate through the existing shared
  transform path, including hidden formula source ink, and group changes are
  undoable.
- Page schema v3 adds `groupId` to page items, with a migration for the current
  database.
- Archive format v4 carries group membership. The reader still accepts v1-v3
  archives without groups.

## [0.16.0-beta2] - 2026-12-11

### Added

- Lasso selections now include images and geometry shapes alongside ink and
  formulas. Selection bounds account for rotated objects.
- The lasso can move or rotate a mixed selection around one center. Ink, math,
  images, and shapes preview together and commit as one undoable edit; derived
  formula source ink follows the group rotation.
- Lasso deletion now covers images and shapes as well as ink and formulas.

### Changed

- Formula pointer handles are active only with the select and pan tools, so
  lasso and drawing tools are not intercepted by formula hit targets.

## [0.16.0-beta1] - 2026-12-11

### Added

- Images can be selected with the select tool, moved, resized, rotated, and
  deleted, with undo/redo. The pan tool moves images without exposing handles.
- Image rotation is persisted in the image payload and `.mnote` archive and is
  used by screen rendering, cached content, PDF, PNG, and presentation output.
- Image previews draw above cached page content during move, resize, and rotate.
- Full-page PDF background images are excluded from object manipulation so
  annotations cannot be detached from the imported page.

### Changed

- Image resize and rotation preserve aspect ratio and use the image center as
  the rotation pivot.

## [0.15.5] - 2026-12-11

### Added

- Lasso selections can be rotated with a handle on the selection frame; the
  angle previews live and commits when the pointer is released.
- Selected ink rotates above cached content during the preview, and the
  rotated frame and handles follow the same angle.

### Changed

- Moving and rotating ink now share a generic stroke-transform history entry,
  so both are undoable and redoable through the same path.

## [0.15.4] - 2026-12-11

### Added

- A reset-rotation control appears below a rotated formula selection.

### Fixed

- The formula selection frame and its handles now rotate with the formula, so
  the bounding rectangle matches the rendered content during and after
  rotation.
- Rotating a formula shows a live preview even when cached page content is
  suppressed; the rotation is committed when the pointer is released.
- Resizing a rotated derived formula now scales its hidden source ink in the
  formula's local rotated frame, keeping re-recognition aligned.

## [0.15.3] - 2026-12-11

### Added

- Math blocks can be rotated with a rotation handle. Rotation is stored with
  the math payload and used by screen, cache, PDF, PNG, and presentation
  rendering.
- Rotating a derived formula rotates its hidden source ink around the same
  center and is undoable with the rest of the transform.

### Changed

- Math blocks can be selected with the pointer tool and resized with a handle;
  a second tap opens the LaTeX editor. The move/pan tool now only moves math
  blocks instead of opening the editor.
- Moving, resizing, or rotating a derived formula transforms its hidden source
  ink in the same transaction, keeping future editing and re-recognition aligned.
- Lasso selections can include math blocks and delete them directly.

## [0.15.1] - 2026-12-11

### Changed

- Formula approval no longer deletes source ink. The math block records its
  source stroke IDs, source strokes stay persisted but hidden, and deleting the
  derived math block reveals them again.
- Page-item metadata now includes visibility and source IDs, with a schema
  migration for the baseline tablet database.

### Added

- Archive export/import preserves hidden source ink and math provenance.

## [0.15.0] - 2026-12-10

### Added

- Experimental opt-in Formula assist: compact pen bursts are recognized after a
  pause and offered as a non-destructive ghost with approve/dismiss/resize
  controls. Approval replaces the ink with a math block atomically.
- Debug-only, opt-in recognition sample capture and ZIP export for regression
  testing and future model evaluation. Samples never leave the device unless
  explicitly exported.

## [0.14.0] - 2026-12-10

### Changed

- PNG images are now stored once on disk under
  `files/images/assets/<prefix>/<sha256>.png` and referenced by hash from image
  page-item payloads. Duplicate images share one file.
- Existing inline images migrate automatically when the library loads. Deleted
  pages and notebooks remove unreferenced asset rows and files.
- On the real tablet this reduced the database from 134 MB to under 1 MB while
  keeping about 71 MB of shared PNG files; archive export/import still embeds
  image bytes and remains self-contained.

### Added

- Checked-in golden page images for A4, 16:10, and 16:9.

## [0.13.2] - 2026-12-10

### Changed

- PDF export loads and draws one page at a time from the repository instead of
  materialising the whole notebook first.
- Added PDF-raster parity and geometry drag-preview regression tests.

## [0.13.1] - 2026-12-10

### Changed

- Manifest, notebook, and page JSON entries now have a separate 64 MiB
  metadata ceiling; image assets continue to stream to disk under the general
  entry limit.
- Added a drag-preview regression test confirming the math overlay draws above
  cached content.

## [0.13.0] - 2026-12-10

### Changed

- `.mnote` format version 3 writes one page entry at a time and imports pages
  through one repository transaction, so export/import peak memory is bounded
  by the largest page instead of the whole notebook. Versions 1 and 2 remain
  readable.
- PDF import renders, inserts, and releases one page at a time inside the same
  transaction instead of retaining every rendered page.
- Strokes awaiting a repository save stay visible while a lasso drag switches
  the editor to live rendering.

### Added

- Lasso-selected strokes now get a translucent accent halo, a tinted bounds
  fill, dashed outline, and corner handles.
- Cache/painter parity tests cover mixed image/ink/geometry/math z-order, zoom
  changes, erase, and undo.
- A preview-APK verification script checks the release variant, ARM-only ABIs,
  signing certificate, absent model weights/tooling, and size in CI.

### Fixed

- Preview releases now publish `app-release.apk` built with preview signing
  instead of the larger debug APK.

## [0.12.2] - 2026-12-10

### Added

- Settings reports whether the optional Pix2Text-MFR recognition model is
  installed and can delete it, freeing disk space and its ONNX sessions. The
  model downloads again on demand.

## [0.12.1] - 2026-12-10

### Changed

- `.mnote` format version 2 stores PNG images as binary, content-hash-named
  assets and deduplicates identical images. Export and import stream the ZIP
  instead of buffering the entire archive; version 1 archives remain readable.

## [0.12.0] - 2026-12-10

### Changed

- The interactive editor now draws persisted page content through the same
  global z-interleaved renderer as PDF/presentation. The page-content cache
  includes images, ink, geometry, and math; geometry/math layers are interaction
  overlays, and drag previews float above until committed.
- `PageContentCache` replaces the ink-only dry-ink cache and rebuilds on
  non-ink content changes. Lasso dragging switches to a live z-interleaved draw
  so selected strokes can be offset.
- Geometry drawing/helpers, editor chrome/body/overlays, and repository row
  mappers are split into focused files to keep the codebase below its file-size
  budget.

### Notes

- Drag previews are intentionally above the cached page while moving; they
  return to the stored z-order on commit.

## [0.11.2] - 2026-12-10

### Fixed

- A→B→A page reselection is no longer lost when B is still loading. The
  `selectPage` fast path now only suppresses redundant selections inside the
  serialized command queue, so the newest request is always processed.

### Changed

- CI now uses current action releases (`checkout` v7, `setup-java` v6,
  `setup-android` v4, `setup-gradle` v6) and avoids the removed SDK `tools`
  package during Android SDK setup.

### Notes

- The live editor still uses type-layered rendering while the shared painter
  uses global z-order; this remains a documented preview limitation.

## [0.11.1] - 2026-12-10

### Fixed

- Page-changing operations are now serialized through one FIFO command queue.
  Add, delete, duplicate, load, select, and move completions apply in order, so
  an older page operation cannot replace a newer selection.
- Documented that the interactive editor still uses type-layered composables
  while the shared page painter uses global z-order; the editor divergence is
  now explicit rather than claimed as fixed.

### Added

- Shared-painter z-order regression test with interleaved image, ink, geometry,
  and math items.
- Archive expansion-limit tests for unexpected entries, per-entry limits, and
  total-expansion limits.
- PDF import pixel/PNG budget tests.
- Failure-injection test proving `replacePageInkAndShapes` rolls back the
  original ink and geometry when restoration fails.

### Notes

- Archive and PDF imports remain in-memory but bounded; full streaming and a
  content-addressed image store remain scalability follow-ups.

## [0.11.0] - 2026-12-09

### Added

- Floating page navigator in the editor with previous/next page and a one-tap
  add-page action, showing the current page position.
- Page-switch race regression tests and an atomic composite undo/redo path.
- Bounded notebook archive entry reads and PDF import pixel/PNG budgets.
- Global z-order rendering across images, ink, geometry, and math in the shared
  page painter.

### Fixed

- Late ink save/erase completions can no longer update a different page's UI or
  enter that page's undo history. Page selection requests are generation-guarded
  so an older load cannot overwrite a newer page choice.
- Composite undo/redo now restores ink and geometry in one repository
  transaction, avoiding partially applied composites.
- The About/recognition service is injected from `AppContainer` instead of a
  process-wide service locator.

### Changed

- Extracted undo/redo application from `EditorViewModel` into
  `PageEditApplier`.
- CI now assembles the release build; documentation and SDK references were
  corrected.

## [0.10.0] - 2026-12-09

### Added

- **Image to LaTeX** in the visual math editor. Pick a formula image and the
  recognized LaTeX opens in the editor for correction before insertion.
- On-device recognition with the MIT-licensed Pix2Text-MFR int8 ONNX model.
  Printed and handwritten formula samples are supported.
- Optional one-time 41 MB model download from a pinned, checksummed model
  source. The image never leaves the tablet; the model files are not bundled in
  the repository or core APK.
- Model download progress/error UI and recognition status in the math editor.
- Recognition model attribution and licence notices.
- ONNX Runtime for on-device encoder/decoder inference.

## [0.9.4] - 2026-12-09

### Added

- **About** section in Settings with the installed version/build number and
  GPL-3.0-or-later licence notice.
- Project credits: DeepSeek V4.1 Flash as software engineer and Tasos Kleisas as
  project manager, designer, and QA.

## [0.9.3] - 2026-12-09

### Added

- Common operator keys in the visual math editor: `+`, `−`, `=`, `(`, and `)`.
  They share the quick-expression row with the variables, so simple algebra
  needs no Android keyboard and the palette keeps usable height in portrait.
- Instrumented coverage for operator-key expression entry.

### Changed

- Portrait canvas height is slightly reduced to keep palette rows reachable with
  the two quick-entry strips.

## [0.9.2] - 2026-12-09

### Added

- Common-variable row in the visual math editor: `x`, `y`, `a`, `b`, and `n`
  insert at the current slot without opening the Android keyboard. Together
  with the number strip this covers most coefficients, exponents, and simple
  expressions.
- Instrumented coverage for variable insertion without the keyboard.

## [0.9.1] - 2026-12-09

### Added

- Always-visible number strip in the visual math editor: digits 0–9, decimal
  point, decimal comma, and minus. Numeric coefficients and exponents can now be
  entered without opening the Android keyboard or leaving the current palette
  category.
- Instrumented coverage for numeric entry without the keyboard.

## [0.9.0] - 2026-12-09

### Added

- Native visual math editor for math blocks. Build fractions, roots, scripts,
  sums, products, integrals, limits, delimiters, accents, matrices, cases,
  aligned/split/array environments, and `\text{}` by tapping structures and
  filling slots; no WebView or MathLive.
- Palettes for structures, accents, Greek letters, operators, relations,
  arrows, sets/logic, functions, and environments.
- Visual/LaTeX toggle inside the math editor and a default-editor preference in
  Settings.
- Half-screen math editor with live preview: side-by-side in landscape, stacked
  in portrait, with a compact preview while the keyboard is visible.
- Tap-to-place caret, Enter/Tab slot navigation, backspace/next-slot controls,
  and native keyboard input for the visual editor.
- Visual-editor tests for slot navigation, template carets, environment cells,
  orientation policy, tap placement, palette insertion, and mode switching.

### Changed

- Math blocks continue to store LaTeX as the source of truth; the visual
  editor's AST and layout map are transient.
- Formulas with blocking parser diagnostics open in the LaTeX tab by default.
  The LaTeX tab remains available for every formula.

## [0.8.1] - 2026-12-09

### Fixed

- Geometry rotation is now usable. The rotation handle sits outside the
  shape's normal hit tolerance, so it could previously be treated as an empty
  tap and clear the selection instead of starting a rotation. Rotation handles
  are now hit-tested with priority, available in both Select and Edit points,
  and show a live angle readout while dragging. The geometry hint now mentions
  rotation and point editing.

## [0.8.0] - 2026-12-09

### Added

- Geometry **Edit points** tool. Selecting a shape reveals its defining point
  handles; drag line/arrow endpoints, polygon vertices, angle arms, arc
  center/start/end, circle center/edge, point anchors, or label anchors.
  Invalid intermediate positions are rejected, and each edit is one undoable
  shape update.
- Geometry eraser support: the eraser now removes a shape when it touches its
  outline or filled interior. Multiple shapes erased in one gesture are deleted
  in a batch and restored by one undo.
- Unrotated rectangles and ellipses expose their two defining corners in point
  editing; rotated boxes remain editable through resize/rotate.
- Instrumented coverage for point dragging, shape erasing, and the new handles.

## [0.7.0] - 2026-12-09

### Added

- Geometry rotation: selected shapes have a rotation handle. Rectangles and
  ellipses store an explicit rotation angle; other kinds rotate their points.
  Rotated bounds and hit testing follow the rendered shape.
- Ruler and protractor guides, enabled from the geometry palette. The ruler shows
  millimetre ticks along the page edges; the protractor appears around the active
  angle vertex with 15° ticks. Circle and angle drafts show live measurements,
  including the compass radius.
- Label editing: tapping an existing label with the label tool opens the label
  dialog prefilled, with update and delete actions.
- Duplicate actions for ink lasso selections and selected geometry, both
  undoable.
- Measurement visibility toggle for geometry. The choice applies consistently to
  the editor, thumbnails, PDF, PNG, and presentation snapshots.
- Conservative single-stroke recognition for lines, rectangles, and ellipses.
  A one-stroke lasso selection can be replaced atomically, and a single undo
  restores the original ink through a composite edit.
- Tests for rotated bounds/hit testing, recognition, payload/archive rotation,
  transactional replacement, label/duplicate gestures, and geometry toggles.

### Notes

- Recognition deliberately handles only line, rectangle, and ellipse. Polygons,
  arcs, and angles remain manual tools.
- Guides are editor-only instruments and are never included in PDF, PNG, or
  presentation output.

## [0.6.0] - 2026-12-09

### Added

- `.mnote` backup format: a versioned ZIP with `manifest.json` and
  `notebook.json`, covering notebook metadata, pages, speaker notes, ink,
  math blocks with cached SVG, geometry shapes, and image pages. Backups restore
  transactionally with new IDs and preserve page/item ordering.
- Backup import and per-notebook backup export from the library, using the
  system file picker. Backup import opens the restored notebook.
- PNG export of the current page at 2× through the shared page painter.
- PDF import from the library: each PDF page is rendered into a PNG image block
  covering a new notebook page, ready for ink, math, and geometry annotations.
  PDF export merges those image pages back into the document.
- Shared page rendering for raster image blocks in the editor, PDF, PNG, and
  presentation snapshots. Images are decoded lazily and cached.
- JVM tests for archive round-trips and transactional image/notebook restore,
  plus instrumentation coverage for PNG output and image page rendering.

### Notes

- Imported PDF pages are raster images, not vector content; `PdfRenderer` has no
  vector import path. PDF import is capped at 100 pages to bound memory.
- Image pages are currently stored inline as PNG payloads in the page item. The
  asset table remains reserved for a future content-addressed store.

## [0.5.0] - 2026-12-09

### Added

- Static geometry as first-class page items: line, arrow, rectangle, ellipse,
  circle, polygon, arc, angle, point, and label, with stroke colour and width
  from the ink palette.
- Geometry toolbar for selecting and constructing shapes. Drag to draw lines,
  arrows, boxes, ellipses, and circles; tap successive points for polygons,
  arcs, and angles; tap to place points or open the label dialog.
- Snapping engine covering the 5 mm grid, existing vertices, line-segment
  intersections, horizontal/vertical directions, and 15° angle steps. A palette
  toggle enables or disables snapping for the session.
- Derived measurements in millimetres and degrees for lines, arrows, rectangles,
  ellipses, circles, polygons, arcs, and angles, rendered alongside the shape.
  A Fill toggle fills closed shapes.
- Selection tool with tap-to-select, drag-to-move, uniform scale from the
  bottom-right handle, and delete from the top-right handle.
- Unified ink and geometry undo/redo. Shape insertion, moves, resizes, and
  deletions are restored with their original IDs, z-order, and creation time.
- Vector geometry rendering in the editor, PDF export, and presentation
  snapshots, including measurement text. PDF exports contain no raster shape
  images.
- SQLite persistence for geometry items with CBOR payloads, repository append,
  update, delete, and restore operations, and payload, repository, ViewModel,
  undo/redo, renderer, and selection-gesture tests.

### Deferred

- Dedicated ruler, protractor, and compass overlays. The line, angle, and circle
  tools already provide their basic snapping and measurement workflows.
- Shape rotation and rough-shape recognition. Rectangles and ellipses remain
  axis-aligned in this release.

## [0.4.0] - 2026-12-09

### Added

- Typed LaTeX math blocks as first-class page items. Each block keeps its LaTeX
  source as the authoritative data and caches the renderer's path-based SVG for
  screen, PDF, and presentation rendering.
- Math insertion and editing dialog with live preview, a Greek and algebra
  symbol palette, render-error feedback, and delete support. `\text{}` covers
  mixed text and math inside a formula.
- Drag-to-move math blocks on the page, with page-bound clamping and automatic
  thumbnail and presentation refresh after insert, update, move, or delete.
- Vector math rendering in the editor, PDF export, and presentation snapshots
  through the shared page painter. Exported PDFs contain no rasterised formula
  images.
- SQLite persistence for math items with CBOR payloads, repository append,
  update, and delete operations, and payload/repository/ViewModel tests.
- Instrumentation coverage for SVG path and line rendering, page-position
  scaling and clipping, math block tap-to-edit and drag-to-move, and Greek text
  plus Greek-symbol vector export.

## [0.3.0] - 2026-12-09

### Added

- Undo and redo for ink strokes and eraser actions, with a per-page session
  history, a 50-step limit, and undo/redo controls in the floating tool palette.
  Saved strokes are restored with their original IDs, z-order, brush, and
  timestamp.
- Lasso selection with drag-to-move and delete, including undo/redo for moves.
  Moved strokes are re-encoded in place and preserve their brush, z-order, and
  identity.
- Page zoom from 100% to 400% with 25% steps, a fit-page action, and a hand tool
  for panning a zoomed page. The page is laid out at the zoomed size so vector
  ink stays crisp, and panning is clamped to the page bounds.
- Duplicate and delete pages from a per-page menu. Duplicates insert after the
  source and copy notes and ink; deleting the current page selects a neighbour,
  renumbers remaining pages, and refuses to delete the last page.
- Page thumbnails in the page manager, rendered on demand and invalidated after
  drawing, erasing, moving, undo/redo, or page deletion.
- Notebook rename from the library menu.
- Page-background selection for new notebooks: blank, dotted, grid, lined, or
  axes. Existing notebooks keep their template.
- First-run welcome state with a short workflow summary and a direct
  create-notebook action when the library is empty.
- Dry-ink page cache at fit scale: committed page content is rendered once and
  newly saved strokes are appended incrementally. Undo/redo, erase, moves, page
  changes, and scale changes rebuild or bypass the cache. Cache rebuilds reuse
  already-decoded strokes and log stroke count and duration.
- Debug-only 1,000-stroke page benchmark in Settings. Current Lenovo Tab Plus
  baseline at 2× scale: 514 ms decode + 311 ms cache build = 825 ms total.
- Initial Compose instrumentation test suite for the page manager and notebook
  chip, including last-page delete protection, duplicate/delete callbacks, and
  compact/expanded chip actions.

## [0.2.0] - 2026-12-09

### Added

- Token-protected Ktor presentation server on the tablet, serving a 2× WebP
  snapshot of the current page and a bundled browser viewer.
- WebSocket refresh events after page selection, page addition, ink save, and
  erase. The viewer reconnects with backoff and refetches the snapshot.
- Vector live ink and a presenter laser pointer over the same WebSocket; the
  viewer overlays them on the page until the committed snapshot refreshes.
- Present dialog with start/stop controls, the tablet's LAN address, and a QR
  code for opening the viewer, in English and Greek, plus a laser toggle while
  presenting.
- Multiple browser viewers receive page refreshes simultaneously.
- Explicit tablet approval for presentation viewers, with a waiting page until
  the session is accepted and denial ending the session.
- Persistent reconnecting state and snapshot resync after a network gap; the
  viewer reloads the current page when the socket returns.
- Presenter bar with an elapsed timer, previous/next page navigation, laser
  toggle, and Show/Blank/Black audience screen modes.
- Full-bleed editor with a floating notebook chip and collapsible tool palette.
  The palette supports edge-snapping, free-floating, and docked-rail placements,
  with a configurable side, compact or expanded chip, and persisted position.
- Focus mode that hides all editor chrome behind a side reveal handle, and an
  option to hide the system bars while editing.
- Debug-only page-area readout for comparing the chrome layouts.
- Next-page preview card during presentation, and browser preloading of the
  next page snapshot. Page changes swap the preloaded image without another
  snapshot request; content changes still refresh the current snapshot.
- WebSocket page-state events carrying current and next page IDs, with the
  state re-sent to reconnecting viewers.
- Per-page speaker notes, editable from the notebook menu and the presenter
  bar, with a presenter-only notes card. Notes are stored locally and never
  sent to the audience viewer.
- The screen stays awake while a presentation is running.
- The presentation address can be refreshed after a network change, both
  automatically when the presentation dialog opens and from a button. The
  dialog also explains hotspot and USB-tethering fallbacks.

### Changed

- PDF export and presentation snapshots share one `PageCanvasPainter`; the
  painter now accepts an output scale.
- The presenter bar overlays the page instead of consuming editor height, and
  the editor page now fits the whole window rather than a padded content area.

## [0.1.1] - 2026-12-09

### Fixed

- Tool and colour changes now apply to the next stroke immediately. The Ink
  authoring surface kept the brush captured by its pointer handler, so later
  selections were silently ignored until the page was recreated.
- Choosing a colour or size while the eraser is active returns to the last
  drawing tool instead of leaving the eraser selected.
- Colour swatches have 48 dp touch targets and expose their selected state to
  accessibility services.

## [0.1.0] - 2026-12-09

### Added

- Initial project baseline: engineering rules, architecture, testing and
  localisation documents.
- Gradle scaffold for `:app`, `:core:model`, and `:core:data`.
- SQLite persistence through SQLDelight.
- First TDD vertical slice: create notebook → page → ink stroke → reload.
- Minimal editor using Jetpack Ink, with English and Greek UI.
- Page setup settings: A4, 16:10, or 16:9, in portrait or landscape. Settings
  persist through DataStore and apply to new notebooks.
- Atomic batch persistence for multi-stroke ink callbacks, serialized by a
  write mutex; a concurrency regression test covers it.
- Correct page-to-screen transform for dry ink rendering, so wet and finished
  strokes keep the same position and size.
- Keep the editor chrome height constant during saves. A save progress bar
  resized the Ink authoring surface and caused subsequent strokes to be lost;
  the regression is covered by the device ink checklist.
- Delete notebooks and all their pages, with confirmation.
- Add and reorder pages from the editor page manager.
- Pen, highlighter, and stroke eraser tools with colour and size selection.
- Export all notebook pages to a vector PDF through the Android document picker.
- Automated quality gates: Detekt, ktlint/Spotless, Android lint, Kover,
  Konsist architecture tests, and GitHub Actions CI.
- Debug-only math renderer lab with a representative formula set, 100-formula
  measurement, and path-based SVG export.
- M0 math renderer decision: `huarangmeng/latex` 1.7.6 (MIT), with Greek,
  aligned/cases, chemistry, and vector SVG coverage verified on the tablet.

### Changed

- Toolchain upgraded to Kotlin 2.4.21, AGP 9.3.1, Gradle 9.7.0, Compose 1.12.1,
  and compileSdk 37, using AGP built-in Kotlin. See ADR 0007.
