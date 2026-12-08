# ADR 0003 — Project licence and dependency policy

- Status: Accepted
- Date: 2026-12-08

## Context

mnote is an open-source end-user application. Math rendering may use GPL
components, while the Android/Compose ecosystem is largely Apache-2.0 and some
math renderers are MIT. The project should be usable, modifiable, and
redistributable by anyone, including on F-Droid.

## Decision

- The application is licensed **GPL-3.0-or-later**.
- Permitted dependency licences: Apache-2.0, MIT, BSD-2/3, ISC, OFL, and GPL
  components compatible with GPL-3.0-or-later.
- No proprietary SDK in the core or default build. Optional proprietary
  integrations, if ever added, live outside the default FOSS build behind an
  interface and require a licence review.
- New dependencies require a reason, a version-catalog entry, and a licence
  check.
- Maintain `THIRD_PARTY_NOTICES.md`; add automated licence scanning to CI.
- Contributions use DCO sign-off, not a CLA.

## Consequences

- GPL math renderers such as JLaTeXMath are permitted, subject to font-licence
  review; bundled GPL fonts may need replacement with OFL fonts.
- MyScript handwriting recognition cannot ship in the GPL core. If pursued, it
  must be a separate optional module/flavour with a clear licence boundary, or
  replaced by an open-source on-device model.
- F-Droid compatibility is a design constraint for the default build.

## Alternatives considered

- Apache-2.0: more permissive, but would exclude GPL math renderers and require a
  KaTeX-based or commercial renderer. Kept as the fallback if the project later
  decides permissive reuse matters more.
- Dual licensing: rejected for now; requires copyright-holder infrastructure.
