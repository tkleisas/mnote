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

## Milestones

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

### M1 — editor core (3–4 weeks)

Library, notebooks, pages, templates, page cache, pen/highlighter/eraser, lasso,
undo/redo, pan/zoom, autosave, thumbnails, first-run flow. The editor already
uses a full-bleed page with a floating notebook chip and a movable, collapsible
tool palette (experimental edge-snap, free-floating, and docked placements),
focus mode, and optional immersive system bars.

### M2 — math and geometry (4–6 weeks)

Math blocks, editor, palette, text blocks, shape tools, snapping, measurements,
shape recognition, images, selection transforms, PDF backgrounds.

### M3 — presentation (2–3 weeks)

Ktor server, bundled viewer, QR/token pairing, presenter view with next-page
preview and speaker notes, live ink/laser, reconnect, hotspot/USB fallback.

### M4 — export and polish (2–3 weeks)

Vector PDF/PNG export, PDF import/merge, backup/share, performance, keyboard
shortcuts, settings, accessibility, field testing.

Roughly 13–18 weeks full-time for one experienced developer. Part-time is
approximately double. A usable MVP exists after M3 with basic math and shapes.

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
