# ADR 0006 — English and Greek localisation

- Status: Accepted
- Date: 2026-12-08

## Context

The initial audience is bilingual English/Greek. Retrofitting localisation after
UI and PDF code exist is expensive, and Greek has specific font, casing, and
decimal-separator requirements.

## Decision

- English (`en`) is the default and source locale.
- Greek (`el`) is first-class from the first screen, not a later translation.
- All UI strings are Android resources; no hardcoded user-facing strings.
- `locales_config.xml` declares both locales; Android per-app language selection
  is supported.
- Dates, numbers, and measurements are formatted with the active locale.
- LaTeX content is locale-neutral.
- Greek glyph coverage and shaping are mandatory acceptance criteria for the math
  renderer, the editor, and PDF export.
- Missing translations are a lint error.
- Translations live in the repository until a translation platform is added.

## Consequences

- Every new string ships with English and Greek values in the same pull request.
- Layouts must tolerate longer Greek labels and large font scales.
- Font/licence choices must include Greek coverage.
- Tests include Greek screenshots and a Greek PDF export smoke test.
