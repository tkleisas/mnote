# ADR 0004 — Math authoring and rendering

- Status: Proposed; decision after M0 bake-off
- Date: 2026-12-08

## Context

Math is a core product feature. The app needs high-quality typeset formulas,
fast editing, vector PDF output, Greek glyph coverage, and a licence compatible
with GPL-3.0-or-later. Handwriting-to-math is a strong want but not a v1
requirement.

## Decision

- v1 authoring is typed LaTeX with live preview and a symbol palette.
- Math blocks are separate page items; inline math within text is post-v1.
- The renderer will be selected in M0 after a bake-off:
  - KaTeX-based KMP (`ratex` / `katex-core-android`) — MIT-family, web-quality
    typesetting, Android/Compose integration
  - `huarangmeng/latex` — KMP Compose renderer, evaluate maturity and PDF path
  - JLaTeXMath — mature, Canvas-capable, GPL-2.0-or-later with Classpath
    Exception; bundled fonts need licence review/replacement
- Criteria: formula coverage, visual quality, 100-formula page performance,
  vector PDF output, font embedding, Greek coverage, API stability, licence.
- Handwriting recognition sits behind a `MathRecognitionService` interface and is
  not part of v1. No proprietary recogniser in the core build.

## Consequences

- The project must not commit to a renderer-specific document format. Math items
  store LaTeX source, not rendered output.
- PDF export must remain vector; a renderer that can only produce screen pixels
  is not acceptable without a fallback plan.
- Greek math symbols and Greek text inside formulas are mandatory test cases.
- If no acceptable open renderer passes, the fallback is to invest in a native
  typesetting path rather than ship rasterised math.

## Open questions

- Quality and maintenance of the KMP LaTeX renderers in late 2026.
- JLaTeXMath font licensing under GPL-3.0-or-later.
- Whether handwriting recognition can be delivered later with an open model of
  sufficient accuracy on the target tablet.
