# Contributing to mnote

Thanks for wanting to help. mnote is a small, quality-focused open-source
project. Please read the engineering baselines before opening a pull request.

## Ground rules

- Be respectful. The [Code of Conduct](CODE_OF_CONDUCT.md) applies.
- Work test-first. A behaviour change needs a failing test and a commit that
  makes it pass.
- Keep pull requests small and focused. Prefer several reviews over one giant
  change.
- No 3,000-line god classes. Classes must stay under 1,000 lines; the target is
  200–400. Split by responsibility.
- Sign off your commits under the Developer Certificate of Origin:

  ```bash
  git commit -s
  ```

  The sign-off certifies that you wrote the change or have the right to submit
  it under the project licence. There is no CLA.

## Development setup

Requirements:

- JDK 17 or newer (Android Studio's JBR 21 is fine)
- Android SDK with platform 36
- A connected Android tablet for real ink testing

```bash
export JAVA_HOME="$HOME/Apps/android-studio/jbr"   # adjust to your install
./gradlew check
./gradlew :app:assembleDebug
```

`local.properties` must contain `sdk.dir=/path/to/Android/Sdk` and is not
committed.

## What to test

- Domain logic: JVM unit tests (JUnit + Kotest assertions).
- SQLite repositories: in-memory SQLDelight JDBC tests, plus file-backed reload
  tests for persistence changes.
- Critical UI flows: Compose tests.
- Rendering: golden/screenshot tests for pages and PDF.
- Presentation: Ktor/WebSocket tests and a viewer smoke test.

Tests must be deterministic. Inject `Clock` and `IdGenerator`; use
`kotlinx-coroutines-test`; never sleep or use the real network.

## Code rules

- Kotlin official style, 4-space indent, 120-column soft limit.
- Constructor injection; no mutable globals; no service locator.
- `core:model` has no Android or Compose imports.
- Features do not depend on features.
- Public library APIs use explicit API mode.
- No main-thread I/O; use the injected IO dispatcher.
- No swallowed exceptions; model errors explicitly.
- Detekt, ktlint, Android lint, and the architecture tests must pass.
- New dependencies need a reason, a licence check, and a version-catalog entry.

## Localisation

English is the source locale; Greek is first-class. Every user-facing string
must be added to both `values/strings.xml` and `values-el/strings.xml` in the
same change. Use locale-aware formatting for dates, numbers, and measurements.
LaTeX is never localised. See [docs/localization.md](docs/localization.md).

## Dependency and licence policy

- Project licence: GPL-3.0-or-later.
- Allowed: Apache-2.0, MIT, BSD, ISC, OFL, and compatible GPL components.
- No proprietary SDK in the default build.
- Add new dependencies to `gradle/libs.versions.toml`; no dynamic versions.
- Update `THIRD_PARTY_NOTICES.md` when adding a dependency.

## Pull request checklist

- [ ] The change is small and has one purpose.
- [ ] A failing test was added first; all tests pass.
- [ ] Detekt, ktlint, Android lint, and architecture tests pass.
- [ ] No class or file is close to the 1,000-line ceiling without justification.
- [ ] New UI strings exist in English and Greek.
- [ ] Accessibility was considered (semantics, contrast, font scaling).
- [ ] Performance was considered for ink, page loading, or presentation paths.
- [ ] Docs/ADR updated where behaviour or architecture changed.
- [ ] Commits are signed off (`git commit -s`).

## Reporting bugs

Use the issue templates and include:

- tablet model, Android version, pen model
- exact steps to reproduce
- expected vs actual behaviour
- logs or screenshots if possible

Please do not attach confidential notes. A minimal synthetic notebook is ideal.
