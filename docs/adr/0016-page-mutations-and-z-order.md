# ADR 0016 — Page-scoped mutations, atomic composites, and global z-order

- Status: Accepted
- Date: 2026-12-09

## Context

A review found four correctness risks in the editor:

1. `saveStrokes` and `eraseStrokes` captured page A but applied their completion
   to whatever page was current. Switching to page B while the repository call
   was suspended could add A's strokes to B's UI and B's undo history.
2. Composite undo applied child repository operations one by one, so a failure
   could leave a partially restored page.
3. Page selection had the same stale-completion shape: an older page load could
   finish after a newer selection and overwrite it.
4. The page painter drew images, ink, geometry, and math in fixed type groups
   even though stored `z` values are global across kinds.

## Decision

- Treat every editor mutation and history stack as page-scoped.
  - `saveStrokes` and `eraseStrokes` only update UI state and record history
    when the captured `PageId` is still current.
  - `undo`/`redo` re-check the current page before taking an edit and again
    before updating the UI or history.
  - All page-changing commands (load, select, add, delete, duplicate, move) run
    through one FIFO page-command mutex. Their results apply in command order,
    so an add/delete/duplicate completion cannot overwrite a newer selection,
    and an older load cannot replace a newer page.
- Apply composite undo/redo through a new repository operation,
  `replacePageInkAndShapes`, inside one SQLDelight transaction. Granular edits
  keep their existing operations.
- Render page items in one interleaved sequence sorted by the stored global
  `z` in the shared page painter used by thumbnails, PDF export, and
  presentation snapshots.
- The interactive editor now draws persisted content through the same
  z-interleaved renderer into a page-content cache. Geometry and math
  composables no longer draw their content; they provide hit-testing,
  selection, drafts, and drag previews above the cached page. During an active
  geometry/math drag, the original item is excluded from the cache and the
  moving preview floats above other content, then returns to its global z when
  the edit commits. Lasso dragging switches the content canvas to a live
  z-interleaved draw so selected strokes can be offset.
- Add regression coverage with controllable repository gates that suspend a
  save/erase, switch pages, then complete the operation.
- Bound archive and PDF import work:
  - archive v3 writes and reads one page entry at a time, spooling image assets
    to a temporary directory during import;
  - the repository imports streamed pages inside one transaction;
  - PDF imports render, insert, and release one page at a time, and cap total
    rendered pixels and PNG bytes.
- Inject `MathRecognitionService` from `AppContainer`; the process-wide
  `MathRecognitionProvider` service locator is removed.

## Consequences

- Switching pages during a save no longer corrupts the visible page or its
  undo history. The database write still lands on the page that initiated it,
  which is correct.
- Composite undo is all-or-nothing at the repository boundary.
- Page rendering now honours cross-type layering. A page can put math above ink,
  or an image above a shape, without special cases.
- The page painter builds and sorts one small list per snapshot/export; live ink
  still uses the separate low-latency path.
- Archive ZIP entries and image assets stream end to end at the page level.
  Import still holds one page and its referenced images in memory, and database
  images remain inline; content-addressed database assets remain a follow-up.
  PDF import is likewise page-streamed inside one transaction.
- `EditorViewModel` drops below the 1,000-line ceiling by moving edit
  application into `PageEditApplier`.
- `PageContentCache` replaces the ink-only cache and includes geometry and math;
  a content signature rebuilds it when non-ink items change.

## Follow-ups

- Serialize all editor mutations through one command queue if profiling shows
  more races between page operations and other commands.
- Move images out of inline page payloads into the planned content-addressed
  asset store.
- Add golden-image, browser smoke, and device performance regression jobs.
