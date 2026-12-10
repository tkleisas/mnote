# Architecture

## Shape

mnote is a single Android application with a pure-Kotlin core and a bundled web
viewer. Everything is local to the tablet; the only network service is the
presentation server on the LAN.

```text
Tablet (Android 16)                              PC (Windows/Linux)
┌───────────────────────────────────────┐        ┌─────────────────────────┐
│ Compose UI: library, editor, present  │        │ Browser                 │
│  ├─ Ink: wet ink + dry strokes        │  Wi-Fi │  clean slide viewer     │
│  ├─ Page renderer (Android Canvas)    │◄──────►│  live ink + laser       │
│  ├─ Document model + commands         │ HTTP/WS│  fullscreen, no install │
│  ├─ Math + geometry tools             │        │                         │
│  ├─ PDF export/import                 │        │                         │
│  └─ Ktor server + QR pairing          │        │                         │
│      SQLite (SQLDelight) + assets     │        └─────────────────────────┘
└───────────────────────────────────────┘
```

## Modules

| Module | Responsibility |
|---|---|
| `:app` | Android application, navigation, DI wiring, Compose theme |
| `:core:model` | Pure Kotlin domain: notebooks, pages, items, page specs, commands, undo, repository interfaces |
| `:core:data` | SQLDelight schema, repositories, SQLite mappings, assets, import/export |
| `:feature:library` | Notebook library and creation flow |
| `:feature:editor` | Page canvas, tools, math and geometry UI |
| `:feature:present` | Presenter view, session controls, speaker notes |
| `:render` | One Canvas-based page renderer used by screen, thumbnails, PDF, and presentation snapshots |
| `:math` | LaTeX model, parser, layout, renderer adapter, symbol palette |
| `:geometry` | Shape model, snapping, measurements, recognition |
| `:present:server` | Ktor CIO server, token routes, WebSocket refresh events, bundled viewer |
| `:viewer` | Bundled TypeScript/Canvas2D browser viewer; currently inside `:present:server` for the PoC |

Features never depend on each other. They depend on `core` and the domain
libraries. `:app` wires everything together. `:core:model` has no Android types.

The first vertical slice implements only `:app`, `:core:model`, and `:core:data`.
The remaining modules are introduced as their features begin, not as empty
scaffolding. This keeps the build fast and the boundaries honest.

## Domain model

- `Notebook` — title, timestamps, default page specification.
- `Page` — notebook, ordered position, size in PDF points, background/template,
  presenter notes.
- `PageItem` — ordered by `z`. v1 item kinds: ink stroke, shape, math block,
  image, label. Images are content-addressed PNG files referenced by SHA-256;
  imported PDF pages use one full-page image.
- `InkStroke` — opaque Ink `StrokeInputBatch` bytes in page coordinates, brush
  metadata (colour, size, epsilon, family), timestamps, bounds.
- `PageSpec` — width/height in points plus template. A4 portrait is the default
  (595 × 842 pt); A4 landscape, 16:10, 16:9, and custom sizes are supported.
  Nothing in the renderer hardcodes A4.
- `PageSetup` — format plus orientation. Settings persist the default for new
  notebooks; each notebook keeps its own physical page setup.
- `Command` — a domain operation with an undo inverse. Commands are the only
  mutation path for document state.

Coordinates are page points, never screen pixels. The viewport maps page points
to screen pixels; the same coordinates are used by PDF export and the audience
snapshot.

## Persistence

SQLite is the source of truth. See [ADR 0002](adr/0002-sqlite-sqldelight.md).

Tables:

- `notebook`
- `page`
- `page_item` (kind, CBOR payload, optional asset, bounds)
- `asset` (content-addressed file metadata)
- later: tags, FTS index, presentation sessions

Strokes are serialised as Ink `StrokeInputBatch` bytes plus brush metadata,
never as bitmaps. A page is loaded with one ordered query. Writes happen per
command in a transaction; no per-point database writes. WAL mode and foreign
keys are enabled. Migrations are versioned and tested.

PNG images are stored once under `files/images/assets/<prefix>/<sha256>.png`
and indexed by the `asset` table. Image page-item payloads store placement plus
the SHA-256 hash, not the bytes. Inline version-1 payloads remain readable and
are migrated on library load; deleting pages/notebooks removes unreferenced
asset rows and files. Page thumbnails are cache files keyed by page version.

`.mnote` is the portable export format: a versioned ZIP containing
`manifest.json`, notebook metadata, one JSON entry per page, and binary
`assets/<sha256>.png` image entries. Version 3 writes and reads one page at a
time, deduplicates images by content hash, and spools assets to a temporary
directory during import; the repository inserts all pages in one transaction.
Peak memory is bounded by the largest page rather than the notebook. Versions 1
and 2 remain readable. The SQLite file itself is an implementation detail. See
[ADR 0011](adr/0011-backup-and-pdf-import.md).

## Ink and rendering

- Wet ink: `InProgressStrokes` composable from `androidx.ink`, with a
  `pointerEventToWorldTransform` mapping screen pixels to page points, so finished
  strokes are already in page coordinates.
- Dry ink: `CanvasStrokeRenderer` drawing the saved `Stroke` objects. The
  page-to-screen transform is applied to the canvas as well as passed to the
  renderer; wet and finished strokes must have identical geometry.
- Other content: shapes, math, text, images, and backgrounds share a page painter
  whose input is an Android `Canvas`. The screen, thumbnails, PDF export, and
  presentation snapshots call the same painter.
- Performance: dry content is cached per page/viewport. During pinch/zoom the
  cache may be scaled; at gesture end it is re-rendered at the new scale. Wet ink
  is never rasterised or persisted.

## Presentation

See [ADR 0005](adr/0005-presentation.md).

- Tablet runs a Ktor CIO server and shows a tokenised LAN URL with QR pairing
  and an explicit accept prompt.
- Viewer is a small bundled web app; no PC installation.
- The tablet renders the current page to a 2× WebP snapshot using the same
  painter as PDF export. The snapshot route is token-protected and `no-store`.
- A WebSocket sends `refresh` after page selection, page addition, ink save,
  and erase. Live ink deltas, laser pointer, blank/black/white modes, and
  reconnect/resync are implemented; the audience view is read-only.
- Live annotations are vector overlays on top of the snapshot; the snapshot is
  refreshed after committed edits.
- Presenter view on the tablet shows current page, next page, speaker notes,
  timer, pen/laser controls. The audience sees only the clean page.
- PoC details and limitations are recorded in
  [ADR 0008](adr/0008-presentation-snapshot-poc.md).
- This is not screen mirroring: no presenter chrome leaks, no video codec
  artifacts, and the audience view can be preloaded.
- Fallbacks: tablet hotspot, USB tethering, then PDF export. HDMI output is only
  a bonus if the device supports it.
- If vector-perfect zoom is needed later, the same protocol can serve one-page
  PDFs and render them with PDF.js.

## Math and geometry

Typed LaTeX blocks are the v1 authoring path. `huarangmeng/latex` 1.7.6 (MIT,
Compose-native KMP) won the M0 bake-off on coverage, Greek support, tablet
performance, and path-based SVG export. Math items store LaTeX source, never a
renderer-specific layout. The screen renderer shares a parser and layout with
the SVG exporter; PDF export will translate that vector output into the page
canvas rather than rasterise it. See [ADR 0004](adr/0004-math-rendering.md) and
[ADR 0007](adr/0007-toolchain-agp9.md).

Page items keep one global z-order across images, ink, geometry, and math. The
shared page painter used by thumbnails, PDF export, presentation snapshots, and
the interactive editor's content cache renders that interleaved order. Geometry
and math composables are interaction overlays; their content is drawn by the
cache. Active drag previews float above the cached page and then return to their
global z when committed. Editor mutations and undo/redo are page-scoped: a
completion for a page that is no longer displayed cannot change the current
page's UI or history. Composite undo restores ink and geometry in one repository
transaction. See [ADR 0016](adr/0016-page-mutations-and-z-order.md).

Math blocks now also have a native visual editor. It owns the Compose palette,
templates, slot navigation, and responsive half-screen dialog while reusing the
renderer's MIT parser, source mapping, layout map, and cursor primitives. The
editor is side-by-side in landscape and stacked in portrait, with a compact
preview while the IME is visible. The LaTeX tab is always available, and
formulas with blocking parser diagnostics open there. The AST and layout map are
transient; the stored string and cached vector SVG stay unchanged. See
[ADR 0014](adr/0014-visual-math-editor.md).

Handwriting-to-typeset math is behind a `MathRecognitionService` interface. The
first implementation is an optional, on-device Pix2Text-MFR int8 ONNX model:
the user downloads the ~41 MB weights explicitly, the app verifies pinned
checksums, and recognition runs locally with ONNX Runtime. The recognized LaTeX
opens in the visual editor for correction before insertion. Model weights are
not committed or bundled in the core APK. No proprietary recogniser enters the
core build. See [ADR 0015](adr/0015-image-to-latex.md).

Geometry v1 is static construction plus snapping and measurement: line/arrow,
rectangle, ellipse/circle, polygon, arc, angle, point, label; grid/point/
intersection/H-V/angle snapping; derived measurements; selection move, uniform
scale, rotation, duplication, and delete; and shared vector rendering in the
editor, PDF, and presentation. Shapes are persisted page items and share the ink
undo/redo history. Editor-only ruler/protractor guides and conservative
single-stroke line/rectangle/ellipse recognition complete the authoring loop.
An explicit edit-points tool exposes defining points for direct vertex/arm
adjustment, and the eraser removes whole geometry items. Dynamic constraints
remain post-v1. See [ADR 0010](adr/0010-geometry-model.md),
[ADR 0012](adr/0012-geometry-polish.md), and
[ADR 0013](adr/0013-geometry-point-editing.md).

## Localisation

English is the default locale; Greek is supported from the first screen. All UI
text is in resources, dates/numbers/measurements use the active locale, and Greek
font coverage is part of rendering and PDF tests. LaTeX source is locale-neutral.
See [localization.md](localization.md).

## Security and privacy

- No accounts, analytics, telemetry, or cloud calls by default.
- Presentation is LAN-only, protected by a random session token and an explicit
  accept prompt on the tablet.
- The viewer is read-only and cannot modify notes.
- No secrets in the repository. Release signing material stays outside version
  control.
- Dependencies are licence-checked; no proprietary code in the core build.
