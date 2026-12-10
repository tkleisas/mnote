# Testing strategy

The goal is confidence per minute, not a coverage number. Tests are small,
deterministic, and close to the behaviour they describe.

## Test levels

### Unit tests (JVM, fast)

- domain entities, page geometry, `PageSpec` and viewport transforms
- commands, undo/redo inverses, selection arithmetic
- serialization round-trips and schema-version compatibility, including archive
  v1/v2 compatibility and v3 streaming boundaries
- math parsing/layout models
- geometry snapping and measurement
- protocol codecs and session state machines

### Data tests (JVM + SQLite)

SQLDelight repositories are tested against in-memory SQLite using the JDBC
driver. No emulator is required.

Required cases:

- create notebook and first page in one transaction
- ordered page loading and z-ordered item loading
- append stroke, close driver, reopen file-backed database, verify content
- cascade delete and foreign-key enforcement
- unique `(notebook_id, position)` constraint
- rollback on failed transaction
- migration from every released schema version
- indices used by the hot queries (query-plan checks where practical)
- streamed archive import inserts pages in order and rolls back if a page
  loader fails
- content-addressed image migration, duplicate-image deduplication, and orphan
  cleanup after notebook deletion

### Ink regression checklist (device)

Before a release, verify on the target tablet:

1. Draw at least five strokes quickly, including pen-up/pen-down gaps.
2. Confirm each stroke finalises without the ink surface resizing.
3. Force-stop the app, reopen the notebook, and verify every stroke, position,
   and size.
4. Repeat with the page in landscape and at 16:10/16:9.

Never put a save progress bar or other layout-changing chrome in the editor
while the Ink surface is active; resizing the authoring surface can cancel
strokes. Use a non-resizing status indicator instead.

### UI tests

Run the connected Compose tests on a device or emulator:

```bash
./gradlew :app:connectedDebugAndroidTest
```

The suite covers the page-manager safety rules, notebook-chip actions, math SVG
rendering and gesture handling, Greek math vector export, geometry shape
rendering, selection/rotation/duplication/label gestures, geometry point
dragging and shape erasing, and PNG/image page rendering. It also covers the
page-content cache against the shared painter at multiple zooms, mixed
image/ink/geometry/math z-order, cache rebuilds after erase/undo, pending-save
ink during a lasso drag, and visible lasso selection feedback. The Android
archive store is exercised end to end against an in-memory database. Archive
and PDF-import codecs, repository restoration, geometry recognition, and
undo/redo have JVM coverage. Full navigation and drawing-flow tests are
follow-up work.

> **Warning:** `connectedDebugAndroidTest` installs and then uninstalls the app
> under test, which deletes its local database on that device. Back up any real
> notebooks first, or run the suite on a dedicated test device/profile.

Compose tests cover critical flows only:

- library → create notebook → editor
- draw a stroke, undo/redo, leave and reopen
- insert a math block and edit it
- start a presentation session and return

Cache/painter parity tests render pages with ink, math, shapes, images, and
mixed z-order. A PDF-raster test renders an exported page back to a bitmap and
compares it with the shared painter using a mean-channel tolerance. Checked-in
golden images cover A4, 16:10, and 16:9 pages with ink, math, geometry, Greek
text, and an image.

### Server and viewer

- Ktor `testApplication` tests for session creation, token validation, page
  manifest, and WebSocket messages.
- Reconnect/resync test.
- Viewer unit tests with Vitest for message handling and overlay state.
- One Playwright smoke test loads a deck and follows a page change.

## Test doubles

- `FakeClock`, `FakeIdGenerator`, in-memory repositories, temp directories.
- MockK only for platform boundaries that cannot be faked cleanly.
- No shared mutable fixtures between tests.

## Determinism

- Use `runTest` and injected dispatchers.
- Never use `Thread.sleep`, real network, or current time in tests.
- Prefer `Turbine` for `Flow` assertions.
- Property-based tests (Kotest) for undo inverses, geometry invariants, and
  serialization round-trips.

## Coverage

Kover gates (enforced by `check`):

- `core:model` ≥ 90% line; branch coverage is tracked
- `core:data` ≥ 90% line, with the generated SQLDelight package excluded
- render/math/geometry will use the same ≥ 90% line gate when they exist
- app/UI coverage is tracked separately and must not lower the core gate

Generated code, Compose previews, DI wiring, and trivial glue are excluded.
Coverage is reviewed, not gamed. A missed branch in error handling is worth more
than a tested getter.

## Performance

Benchmarks are established from M0 measurements and run on the target tablet:

- ink input-to-photon latency
- page open with 1,000 strokes
- PDF export of a 10-page notebook
- presentation page-switch time
- cold start

Budgets are recorded in the repository and regressions beyond the agreed margin
fail the benchmark job. Macrobenchmark/baseline profiles arrive with M1.

The debug Settings screen exposes a synthetic 1,000-stroke page benchmark at 2×
scale. Initial Lenovo Tab Plus baseline (2026-12-09): 514 ms stroke decoding plus
311 ms dry-ink cache build, 825 ms total. This is a one-off page-open cost; the
cache then appends new saves incrementally.

## CI

Every pull request:

```bash
./gradlew check :app:assembleDebug
```

Nightly/on-device:

- instrumented Compose tests
- macrobenchmarks
- PDF rendering comparison
- presentation smoke test against a real browser if available

Localisation checks:

- `MissingTranslation` is a lint error
- Greek smoke test of the editor and PDF export
- locale-specific date/number formatting tests
