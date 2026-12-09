# Engineering baselines

These are project rules, not aspirations. The build and review process enforce
them. When a rule is genuinely impractical, document the exception in an ADR or
a code comment and raise it in review.

## 1. Test-driven development

Default loop: failing test → minimal implementation → refactor.

- No production behaviour without a test that justifies it.
- Exceptions: generated code, dependency-injection wiring, and declarative
  Compose layout. These are covered by integration or UI tests instead.
- Tests describe behaviour, not getters or implementation details.
- One behaviour per test; arrange/act/assert or given/when/then.
- Prefer fakes over mocks. Mock only platform boundaries that cannot be faked
  cheaply.
- Tests must be deterministic: inject `Clock` and `IdGenerator`, use
  `kotlinx-coroutines-test`, never sleep, never depend on wall-clock time,
  network, or execution order.
- Bug fixes start with a regression test.

## 2. Size and complexity guardrails

Hard limits are enforced by Detekt. The target is smaller than the ceiling.

| Guardrail | Rule |
|---|---|
| Class | **Hard fail at 1,000 LOC**; warning at 500; target 200–400 |
| File | Hard fail at 1,000 LOC (generated code excluded); warning at 500 |
| Function | Hard fail at 60 LOC; target ≤ 40 |
| Composable | ≤ 100 LOC |
| Cyclomatic complexity | ≤ 15 |
| Nested block depth | ≤ 4 |
| Parameters | ≤ 7 for composables, ≤ 6 otherwise |

A 3,000-line god class is an automatic review rejection. A 1,000-line class is a
ceiling, not permission to write a monolith: split by responsibility. The editor
and presentation layers are decomposed from the start into small collaborators
(state holders, controllers, renderers, repositories, protocol handlers).

Additional rules:

- One class has one reason to change. Composition over inheritance.
- Constructor injection; no mutable global state, service locator, or
  `GlobalScope`.
- No Android or Compose types in `core:model`.
- Features do not depend on other features.
- UI does not import data-layer implementations.
- Domain gateways are interfaces; data implements them.
- Public APIs in library modules use explicit API mode.
- No `Thread.sleep`, main-thread disk/network I/O, swallowed exceptions, or
  secrets in logs.

## 3. Architecture tests

Konsist tests currently enforce:

- `core:model` has no Android imports.
- Production Kotlin files stay below the 1,000-line ceiling.

Feature isolation, dependency direction, cycle checks, and naming rules are added
as those modules appear. The architecture-test module is part of `check`.

## 4. Testing and coverage

The test pyramid is weighted toward fast JVM tests:

- unit tests for domain commands, undo/redo, geometry, math, serialization,
  protocol codecs
- repository tests against in-memory SQLite, plus a file-backed reload test
- migration tests from every released schema version
- Compose UI tests for critical flows
- golden-image tests for page rendering and PDF output
- Ktor `testApplication` and WebSocket contract tests
- a small browser smoke test for the viewer

Coverage is a floor, not a target to game:

- `core:model` and domain logic: ≥ 90% line, branch coverage tracked
- `core:data`, render, math, geometry: ≥ 90% line (generated SQL excluded)
- critical command and serialization paths: full branch coverage over time
- app/UI coverage is tracked separately and must not lower the core gates

Exclude generated code, Compose previews, DI wiring, and trivial platform glue.
Kover enforces the gates in CI. Mutation testing is a post-v1 option.

Performance budgets are set from M0 measurements and enforced by benchmarks:
page open, ink input-to-frame, PDF export, and presentation page switch. A
regression beyond the agreed threshold fails the benchmark run.

## 5. Persistence rules

- SQLite is the live source of truth. `.mnote` is the portable export/import
  format, not the working store.
- SQLDelight, explicit SQL, generated typesafe queries.
- One database; WAL mode; foreign keys enabled; writes on the IO dispatcher.
- One transaction per user command. Commit on stroke/gesture end, never per input
  point.
- No destructive migrations. Every migration has a test from the previous schema.
- Large immutable assets are content-addressed files referenced by the database.
- Strokes are stored as vector data, never as bitmaps.
- Page loads are bounded queries; library lists use Flows; indices are explicit.
- Export a backup before a schema upgrade.

## 6. Localisation

- English is the default; Greek is a first-class locale from day one.
- All user-facing text lives in `values/strings.xml` and `values-el/strings.xml`.
- No hardcoded user-facing strings in Compose or Kotlin.
- Use plurals and locale-aware date/number/measurement formatting.
- LaTeX source is locale-neutral and is never localised.
- Greek font coverage and shaping must be tested in the editor and in PDF export.
- Missing translations fail lint.

See [localization.md](localization.md).

## 7. Licences and dependencies

- Project licence: GPL-3.0-or-later.
- Allowed dependency licences: Apache-2.0, MIT, BSD-2/3, ISC, OFL, and GPL
  components compatible with GPL-3.0-or-later.
- No proprietary SDKs in the core or default build.
- New dependencies require a reason, a licence check, and a version catalog entry.
- No dynamic versions.
- Maintain `THIRD_PARTY_NOTICES.md`. New dependencies require a manual licence
  review until an automated scanner is added to CI.

## 8. CI and Definition of Done

Every pull request runs:

- compilation and JVM tests
- Android lint
- Detekt
- ktlint/Spotless
- Kover verification (once the coverage gate is active)
- Konsist architecture tests
- release build

Definition of Done:

- tests written first and passing
- all quality gates green; no new warnings
- docs/ADR updated for architectural changes
- accessibility checked (content descriptions, contrast, dynamic type)
- performance considered
- dependency licence checked
- UI changes include before/after screenshots
- changelog entry for user-visible changes

Pull requests should be small enough to review properly. Prefer splitting over
adding a 1,000-line class. Use conventional commits and sign off commits under
the Developer Certificate of Origin.
