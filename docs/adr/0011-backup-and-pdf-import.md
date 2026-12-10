# ADR 0011 — `.mnote` backups and raster PDF import

- Status: Accepted
- Date: 2026-12-09

## Context

Notebooks are local-only, so a portable backup is the safety net for device loss
or migration. The app also needs image export and a way to bring existing PDF
handouts into a notebook for annotation. The current schema has no image item
kind, no asset-to-page link, and no migration history yet.

## Decision

### `.mnote` backup format

- A `.mnote` file is a ZIP with two UTF-8 JSON entries plus optional binary
  assets:
  - `manifest.json` — format identifier, version, export timestamp, title, page
    count.
  - `notebook.json` — notebook metadata, pages, and every item.
  - `assets/<sha256>.png` — PNG image payloads, deduplicated by content hash.
- Format version 2 stores PNG bytes as binary assets; ink input batches remain
  JSON byte arrays inside `notebook.json`. Version 1 archives (inline image byte
  arrays) remain readable and are imported through the same transactional path.
- Encoding writes entries directly to the destination stream and decoding reads
  them from the source stream, so the whole archive is not held in memory on
  either side. Entry sizes, total expansion, archive size, and asset count are
  bounded before use.
- The manifest format/version is explicitly validated. Unknown manifest fields
  are ignored for forward compatibility, but the format and a supported version
  must match.
- Import generates new notebook/page/item IDs, preserving page order, item
  z-order, notes, styles, LaTeX source, cached SVG, and timestamps. It is one
  database transaction; the SQLite file itself is never exported.
- The format is produced and consumed in `core:data`, so it is testable without
  Android file pickers.

### PDF import and merge

- A PDF is imported as a new notebook. Each PDF page is rendered with
  Android's `PdfRenderer` into a PNG at up to 2× scale, capped at 4096 px on the
  long edge, and stored as an `ImageBlock` covering that page.
- Pages are BLANK with a full-page image. Ink, math, and geometry annotations
  render above the image in the normal z/layer order.
- PDF export draws the same image block into the page, so re-exporting an
  imported notebook is the merge path. Imported PDF pages are **raster**, not
  vector: `PdfRenderer` does not expose a vector import path. App-authored
  content remains vector.
- Import is capped at 100 pages to bound memory and archive size. Rendering and
  database import run off the main thread; page bitmaps are recycled after PNG
  compression.

### PNG export

- The current page is rendered through the shared `PageCanvasPainter` at 2× and
  written as PNG. Screen, PDF, PNG, and presentation snapshots therefore agree.

## Consequences

- Image blocks live inline in the `pageItem` table as CBOR PNG payloads. This
  avoids a schema migration and keeps backups self-contained, at the cost of
  larger databases and archives for image-heavy notebooks. The existing
  `asset` table is reserved for a future content-addressed store.
- Imported PDFs are not searchable or vector-scalable beyond their rendered
  resolution. A future vector import path would need a PDF parser and a new
  page-item kind rather than silently changing image semantics.
- `.mnote` import is intentionally all-or-nothing. A malformed archive must not
  leave a partially created notebook.
- The format must remain versioned; changing item DTOs requires a new version
  and a migration path. Version 2 is the current writer; version 1 is read-only
  compatibility.

## Alternatives considered

- **Copy the SQLite file** — fast, but couples backups to schema versions and
  cannot be inspected or migrated safely.
- **Store images in the app's asset directory** — better for large PDFs, but
  needs schema changes, orphan cleanup, and asset handling in backups. Deferred
  because inline images are sufficient for the current 100-page cap.
- **PDF.js in a WebView for import** — would add a browser dependency and still
  require rasterising or building a vector scene; not worth it for v1.
