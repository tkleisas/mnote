# ADR 0013 — Geometry point editing and shape erasing

- Status: Accepted
- Date: 2026-12-09

## Context

Selection could move, scale, rotate, duplicate, and delete a whole geometry
item, but the defining points were opaque. Users could not adjust one polygon
vertex or move an angle arm without deleting and redrawing. The eraser also only
removed ink, so geometry had to be deleted through the selection controls.

## Decision

- Add an explicit **Edit points** tool. It selects a shape and renders its
  defining points as screen-sized circular handles.
- Dragging a handle replaces that point in the shape and validates the result
  through the normal `GeometryShape` constructor. Invalid intermediate positions
  are ignored instead of corrupting the shape.
- Point handles cover line/arrow endpoints, polygon vertices, all three points of
  an angle, arc center/start/end, circle center/edge, point anchors, and label
  anchors. Rectangles and ellipses expose their two defining corners while
  unrotated; rotated boxes are edited with resize and rotate instead.
- Point changes are saved as one `ShapeUpdated` edit and are undoable.
- The eraser now removes geometry shapes whose outline (or filled interior) is
  within the eraser radius. Erasing several shapes in one gesture records one
  composite undo edit and uses one batched database transaction.
- Selection and point editing remain separate tools: selection keeps
  move/scale/rotate/delete/duplicate handles; point editing avoids conflicting
  corner handles.

## Consequences

- Rotated rectangles and ellipses cannot have individual vertex handles yet;
  their box and rotation controls remain the supported editing path.
- Erasing a shape is all-or-nothing, not partial path erasure.
- Label text is still edited through the label dialog; its point handle can move
  the anchor.
- Invalid drags may appear to pause at the last valid position; this is
  deliberate validation feedback rather than an error dialog.

## Alternatives considered

- **Always show point handles in Select mode** — conflicts with delete,
  duplicate, and resize handles at the same corners; an explicit tool is clearer.
- **Partial erasing of vector shapes** — would fragment shapes into paths and
  break their measurement semantics. Whole-shape deletion keeps the model
  coherent.
- **Rotated rectangle vertex handles** — requires a local-space inverse
  transform and a moving rotation pivot; deferred until there is a stronger
  interaction design.
