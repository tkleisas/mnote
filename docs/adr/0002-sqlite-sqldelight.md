# ADR 0002 — SQLite via SQLDelight as the source of truth

- Status: Accepted
- Date: 2026-12-08

## Context

Notes consist of structured metadata, ordered pages, z-ordered items, and vector
ink data. The library needs indexes, reliable transactions, crash safety, and
portable backups. It must be testable without an emulator.

## Decision

- One SQLite database per app installation, managed through SQLDelight.
- SQLite is the live source of truth for notebooks, pages, items, and indexes.
- Large binaries (images, imported PDFs) live in a content-addressed file store
  referenced by the `asset` table.
- `.mnote` is a versioned zip export/import format, not the working store.
- Ink is stored as `StrokeInputBatch` bytes plus brush metadata; no bitmaps.
- WAL mode, foreign keys, one writer, writes on the IO dispatcher.
- One transaction per command; commit on gesture end, never per input point.
- Indices: `page(notebook_id, position)`, `page_item(page_id, z)`,
  `notebook(updated_at)`, `asset(sha256)`.
- All migrations are versioned and tested from every released schema.

## Consequences

- Repositories are fast to test with the SQLDelight JDBC SQLite driver.
- The schema is explicit SQL and reviewable.
- Large asset files must remain consistent with the database; orphan cleanup is
  a maintenance job.
- Export/import must be maintained alongside schema migrations.

## Alternatives considered

- Room: good Android integration, but JVM tests need Robolectric and the SQL is
  less explicit. SQLDelight wins on TDD ergonomics and future portability.
- File-per-notebook JSON/binary: rejected as the source of truth; harder to
  index, transactionally update, and query.
- Storing everything, including images, as SQLite BLOBs: rejected; bloats the DB
  and complicates backup/streaming.
