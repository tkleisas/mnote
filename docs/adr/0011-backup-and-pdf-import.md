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

- A `.mnote` file is a ZIP with UTF-8 JSON entries plus optional binary assets:
  - `manifest.json` — format identifier, version, export timestamp, title, page
    count.
  - `notebook.json` — notebook metadata only.
  - `pages/000000.json`, `pages/000001.json`, … — one entry per page, with item
    metadata and image asset references.
  - `assets/<sha256>.png` — PNG image payloads, deduplicated by content hash and
    written before the page entry that first references them.
- Format version 3 is the current writer. Version 1 (inline image byte arrays)
  and version 2 (single notebook JSON plus assets) remain readable and are
  imported through the same transactional path.
- Encoding asks the repository for one page at a time and writes each page entry
  before loading the next, so export peak memory is bounded by the largest page,
  not the notebook. Decoding spools assets to a temporary directory and hands
  pages to the repository one at a time; the repository inserts all pages in one
  transaction. The whole archive and all page objects are never materialised
  together.
- Manifest, notebook, and page JSON entries have a separate 64 MiB metadata
  ceiling. Image assets stream to disk under the general entry limit. Total
  expansion, archive size, asset count, and page count are also bounded before
  use.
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
- Import is capped at 100 pages to bound work and archive size. Each page is
  rendered, inserted, and released before the next page is rendered; page
  bitmaps are recycled after PNG compression. The whole import remains one
  database transaction.
- Database images are content-addressed: the PNG lives at
  `files/images/assets/<prefix>/<sha256>.png`, the `asset` table indexes it, and
  the image page-item payload stores only placement plus the hash. Identical
  images share one file. Legacy inline payloads are migrated on library load;
  deleting pages or notebooks removes unreferenced asset rows/files.

### PNG export

- The current page is rendered through the shared `PageCanvasPainter` at 2× and
  written as PNG. Screen, PDF, PNG, and presentation snapshots therefore agree.

## Consequences

- Image bytes no longer live in `pageItem`; payloads reference content-addressed
  files. The database fell from about 134 MB to under 1 MB on the real tablet,
  with about 71 MB of shared PNG files. Archive export/import still streams
  page-by-page, and one image-heavy page is materialised in memory while it is
  rendered or imported.
- Imported PDFs are not searchable or vector-scalable beyond their rendered
  resolution. A future vector import path would need a PDF parser and a new
  page-item kind rather than silently changing image semantics.
- `.mnote` import is intentionally all-or-nothing. A malformed archive must not
  leave a partially created notebook.
- The format must remain versioned; changing item DTOs requires a new version
  and a migration path. Version 3 is the current writer; versions 1 and 2 are
  read-only compatibility.

## Alternatives considered

- **Copy the SQLite file** — fast, but couples backups to schema versions and
  cannot be inspected or migrated safely.
- **Store images in the app's asset directory** — originally deferred because
  it needs orphan cleanup and backup handling. Adopted later with a SHA-256
  asset table, a migration from inline payloads, and orphan cleanup; `.mnote`
  backups still embed the bytes and remain self-contained.
- **PDF.js in a WebView for import** — would add a browser dependency and still
  require rasterising or building a vector scene; not worth it for v1.
