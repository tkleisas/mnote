# ADR 0010 — Static geometry model and authoring

- Status: Accepted
- Date: 2026-12-09

## Context

Geometry v1 is static construction, not a constraint solver. Users need to draw
measurable lines, arrows, rectangles, ellipses, circles, polygons, arcs, angles,
points, and labels; snap constructions to a grid and to existing geometry; see
measurements; and move or resize what they have drawn. Dynamic constraints and
GeoGebra-scale behaviour are explicitly post-v1.

## Decision

- A geometry item is one `GeometryShape` page item with an id, z-order, kind,
  ordered `ShapePoint`s, `GeometryStyle`, optional label text, and creation time.
  The possible kinds are `LINE`, `ARROW`, `RECTANGLE`, `ELLIPSE`, `CIRCLE`,
  `POLYGON`, `ARC`, `ANGLE`, `POINT`, and `LABEL`.
- Shape semantics are encoded in the point list rather than in renderer-specific
  objects: a line uses two endpoints; a rectangle or ellipse uses opposite
  corners; a circle uses its center and an edge point; a polygon uses its
  vertices; an arc uses center, start, and end; an angle uses two arm points and
  a vertex; a point and a label use one anchor.
- LaTeX-style external geometry formats are not used. Shapes are page content and
  are persisted with CBOR payloads in the existing `pageItem` table.
- `GeometryMath` owns pure bounds, hit testing, segment intersection, angle,
  measurement, and transform calculations. `GeometrySnapping` owns candidate
  points and grid/point/intersection/angle snapping. Both are unit-tested without
  Android.
- Measurements are derived from geometry on demand and are not persisted. The
  renderer formats lengths in millimetres and angles in degrees with the active
  locale.
- `GeometryRenderer` draws the same vector representation for the editor, PDF
  export, and presentation snapshots. Labels and measurements use AndroidPaint
  text; no raster images are embedded in PDFs.
- The editor reuses the ink colour and size palette for geometry stroke styles.
  A session-level fill toggle fills closed shapes and a snap toggle controls the
  snapping engine. These view options are not persisted in the notebook.
- Selection supports moving and uniform scaling of shapes, plus deletion. Ink and
  shape edits share one `PageEdit` undo/redo chronology.
- Dedicated ruler, protractor, and compass overlays are not separate items. The
  line tool with grid and angle snapping, the angle tool with degree
  measurements, and the circle tool provide the same basic construction
  operations. Rough-shape recognition is deferred.

## Consequences

- Rectangles and ellipses gained an explicit rotation field and selection
  rotation in 0.7.0; see [ADR 0012](0012-geometry-polish.md). Their persisted
  corner points remain the unrotated box.
- There is no dynamic constraint graph. Moving one shape does not update related
  shapes, and intersection snap points are candidates, not persistent
  constraints.
- A future dynamic-geometry engine must not change the persisted LaTeX/source
  authoring rule for math, and must migrate shapes rather than silently
  reinterpret them.
- The renderer is shared with PDF and presentation, so any new shape kind needs
  vector coverage in all three outputs before release.

## Alternatives considered

- **One Kotlin class per shape kind** — stronger type safety, but much more
  persistence, selection, and renderer plumbing for v1. The kind plus point-list
  model keeps the item table uniform.
- **A third-party geometry engine** — would bring a dynamic constraint model and
  a large dependency surface that is out of scope for static notes.
- **Rasterised shape previews** — rejected because geometry is part of the vector
  PDF requirement.
