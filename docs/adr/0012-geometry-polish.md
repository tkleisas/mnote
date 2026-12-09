# ADR 0012 — Geometry polish and single-stroke recognition

- Status: Accepted
- Date: 2026-12-09

## Context

The 0.5.0 geometry release deliberately stopped at construction, snapping,
measurement, and move/scale. The remaining polish items were rotation,
dedicated instrument guidance, label editing, duplication, a measurement
visibility control, and rough-shape recognition.

## Decision

- **Rotation** is stored as `rotationDegrees` on a geometry item. It is only
  meaningful for rectangles and ellipses, which remain represented by their
  unrotated opposite corners; rendering rotates the canvas around the shape
  centre, and bounds, hit testing, fill tests, and snapping vertices use the
  rotated box. Other kinds rotate their stored points directly. Points and
  labels are left upright.
- **Guides** are editor-only construction aids, not page items and not exported.
  The ruler draws millimetre ticks along the page's top and left edges. The
  protractor appears around the current angle vertex with 15° ticks. The circle
  draft shows its centre, radius line, and live radius label, covering the
  compass workflow.
- **Live draft measurements** are rendered from the same measurement code as
  committed shapes, so the ruler/protractor readouts agree with final output.
- **Measurement visibility** is a session toggle. It is passed through the
  editor, PDF export, PNG export, thumbnails, and presentation snapshots rather
  than persisted per shape.
- **Label editing**: with the label tool active, tapping an existing label opens
  the label dialog prefilled; creating, updating, and deleting labels share the
  normal shape history.
- **Duplication**: lasso selections duplicate their ink strokes with a 10 pt
  offset; selected geometry duplicates from the selection's top-left handle.
  Both are undoable.
- **Recognition** is conservative and single-stroke. It recognizes lines
  (including near-horizontal/vertical snapping), rectangle outlines, and ellipse
  outlines. It is offered only when exactly one lasso-selected ink stroke is
  active. Recognition replaces the stroke and shape atomically through one
  repository transaction, and records a composite undo edit so one undo restores
  the original ink. Polygons, arcs, and angles remain manual constructions.

## Consequences

- Rotated rectangles/ellipses keep an axis-aligned selection frame around their
  rotated bounds; the exact rotated outline is rendered, but selection handles
  stay screen-aligned.
- Guides are intentionally not part of the document. A reader of the PDF or a
  presentation viewer never sees a ruler or protractor unless the content was
  drawn with it.
- Recognition is deliberately narrow. A doubtful scribble produces an error
  message instead of a wrong shape.
- Schema and `.mnote` payloads gained an optional `rotationDegrees` field while
  retaining format version 1 compatibility through defaults.

## Alternatives considered

- **Polygonize rotated rectangles** — would lose rectangle semantics and
  measurement behaviour. A rotation field is smaller and keeps rectangle
  editing intact.
- **Persist guide visibility** — guides are instruments, not content; adding
  them to the document would complicate exports and backups.
- **Aggressive recognition** — fitting polygons or arcs from noisy strokes
  produced false positives during prototyping and would make undo/redo harder to
  reason about. The conservative three-shape version is the release boundary.
