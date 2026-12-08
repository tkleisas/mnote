# Localisation

## Supported locales

| Locale | Role |
|---|---|
| `en` | Default and source language |
| `el` | Greek, first-class from the first screen |

There is no pseudo-locale in release builds; Android's pseudo-locale tooling may
be used in debug verification.

## Rules

- All user-facing strings live in `app/src/main/res/values/strings.xml` and
  `values-el/strings.xml`. No hardcoded user-facing strings in Compose.
- Use `stringResource(R.string...)`, `pluralStringResource`, and
  `stringResource` with arguments; do not concatenate translated fragments.
- Use `<plurals>` for counts. Greek plural categories are handled by Android.
- Dates, times, numbers, and measurements use `Locale.getDefault()` through
  `DateTimeFormatter` / `NumberFormat`; never `String.format` without a locale
  for user-facing values.
- Geometry measurements (mm, cm, degrees) format through the active locale.
  Numeric input fields accept both comma and dot as decimal separators and
  normalise to a canonical value.
- LaTeX source, math semantics, and page coordinates are locale-neutral. Never
  translate or rewrite formula content.
- Avoid all-caps strings and fixed-width labels; Greek text is often longer.
  Layouts must not clip or ellipsise essential controls.
- Use ICU/Android case conversion (`uppercase(locale)`), not the default locale.
- Content descriptions, accessibility labels, notifications, and error messages
  are localised too.

## Android configuration

- `res/xml/locales_config.xml` declares `en` and `el`.
- `AndroidManifest.xml` references `android:localeConfig`.
- Android 13+ per-app language selection works through the system UI.
- An in-app language picker arrives with settings; it should use the platform
  locale APIs, not a custom preference.
- `androidResources.localeFilters` limits packaged locales to `en` and `el` once
  the resource set is stable.

## Greek specifics

- Greek uses a comma decimal separator; do not leak `1.5` into a Greek geometry
  measurement when the locale is `el`.
- Final sigma, tonos, and uppercasing are handled by the platform; do not
  implement custom Greek casing.
- Search normalisation (later) must handle Greek accents and final sigma.
- Fonts must cover Greek in UI, text blocks, math labels, and PDF export. Test
  `Καλημέρα`, `α → β`, `π`, `Σ`, `Ω`, and `μέτρο` in editor and PDF.
- The math renderer must support Greek letters in math mode and Greek text in
  `\text{...}`. This is a mandatory M0 bake-off criterion.

## Testing checklist

- lint: `MissingTranslation` and `ExtraTranslation` are errors
- screenshot/golden tests in `en` and `el`
- JVM tests for date/number/measurement formatting in both locales
- PDF export with Greek text and math symbols
- no truncation at 200% font scale
- RTL is not targeted yet, but layouts avoid hard-coded left/right assumptions
  where practical

## Translation workflow

English is the source of truth. Greek translations are reviewed by a native
speaker before release. Weblate or a similar platform can be added when external
contributors join; until then translations live in the repository and every
string addition includes both locales.
