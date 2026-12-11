# ADR 0017 — Unified page objects, derivation, and non-destructive conversion

- Status: Accepted; implementation in progress
- Date: 2026-12-11

## Context

Page content currently has four domain kinds — ink strokes, math blocks,
geometry shapes, and images — with different fields, gestures, hit-testing, and
edit paths. Geometry has handles and rotation; math can be moved and edited;
images are mostly inert; ink is manipulated per stroke through the lasso.
Formula assist currently deletes the selected ink when a formula is approved.

We want consistent manipulation across object kinds, and we want conversion to
preserve the source. A recognized formula should replace the ink visually while
keeping the original strokes available for correction, re-recognition, or
reversion. Future math-kernel results will create further derived objects
(simplified forms, solutions, plots), so provenance must be first-class.

## Decision

### 1. Common object envelope

Introduce a page-object envelope with fields shared by every kind:

- identity: `id`, `kind`, `z`
- placement: page-space bounds and transform
- presentation: `visible`, `locked`, `opacity`
- provenance: `sourceIds`, `derivation`, `revision`
- audit: `createdAt`, `updatedAt`

The envelope is exposed through a `PageObject`/`ObjectRef` adapter rather than
rewriting every domain class at once. Existing `InkStroke`, `MathBlock`,
`GeometryShape`, and `ImageBlock` remain the payloads; adapters provide common
bounds, hit-testing, transform, and capabilities. `PageRenderItem` becomes a
projection over the envelope so rendering, thumbnails, PDF, and presentation
share the same visibility and z-order rules.

### 2. Common manipulation contract

One selection model owns a set of object IDs. A shared interaction layer
provides move, resize, rotate, duplicate, delete, lock, visibility, opacity, and
z-order for every kind. The canonical transform is translation, rotation around
the object center, then local scaling; renderers, hit-testing, export, and
source-ink transforms must use the same order. Capabilities decide which handles and context actions a
selection exposes.

Ink remains stroke-based in storage. A lasso selection is a temporary object
group; group transforms are baked into stroke coordinates on commit. Persistent
groups are membership records, not containers with child-relative geometry:
members keep their own transforms and provenance, group transforms are baked
into members and recorded as one composite edit, and ungrouping only removes the
membership. Start with one-level groups and uniform group scaling; defer nested
groups.

### 3. Derived objects and non-destructive conversion

Conversion creates a derived object instead of deleting the source:

- Approving formula recognition creates a math block whose `sourceIds` point to
  the selected ink strokes.
- The source strokes remain persisted with `visible = false`.
- Rendering, hit-testing, PDF export, and presentation skip hidden objects.
- Context actions include **Reveal source**, **Revert to ink**, **Re-recognize**,
  and **Delete with source**.
- Deleting a derived object reveals its source by default; deleting the whole
  derivation removes both. The distinction is explicit in the UI.
- Undo/redo treats hide-source + add-derived as one atomic operation.

The same model will support ink→shape recognition, math-kernel results, and
future image/OCR conversions.

### 4. Persistence and compatibility

Common metadata should live in the `pageItem` table (for example `visible`,
`locked`, `opacity`, `groupId`, `derivedFrom`, `revision`) rather than being
duplicated in every payload. A schema migration supplies defaults that match
current behavior: every existing item is visible, unlocked, opaque, and has no
source.

The `.mnote` format must carry the same metadata. Introduce archive version 4
as the current format. Pre-0.16 notebooks and archives do **not** need a
compatibility path; the current tablet database is backed up and becomes the
baseline. Backups include hidden source objects so a restored notebook can
still be edited non-destructively.

## Consequences

- Conversion becomes reversible and auditable; users do not lose handwriting
  when they accept a recognition result.
- One interaction layer replaces per-kind selection gestures. The editor gains
  consistent delete, resize, rotation, visibility, and z-order behavior.
- Hidden source objects increase storage; they are retained deliberately until
  the user deletes the derivation or clears sources.
- One transition migration is required for the baseline tablet database. After
  that, legacy notebook/archive formats may be dropped rather than maintained.
- Ink groups need a defined transform model; baking coordinates is simpler but
  changes source strokes, while storing a group transform preserves originals
  and complicates hit-testing.
- Math-kernel results can reuse the same provenance model without special
  cases in the editor.

## Open questions

- Should hidden source ink remain editable in place, or only through
  “Reveal source”?
- Does deleting a derived formula reveal ink by default, or prompt?
- Do ink group transforms bake coordinates at commit or persist a group matrix?
- Should `groupId` group unrelated objects (for example a formula and its
  annotation), or is provenance only for derivations?
- How should overlapping derived objects choose z when the source spans several
  z values?
