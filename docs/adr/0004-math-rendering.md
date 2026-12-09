# ADR 0004 — Math authoring and rendering

- Status: Accepted
- Date: 2026-12-08 (bake-off completed 2026-12-09)

## Context

Math is a core product feature. The app needs high-quality typeset formulas,
fast editing, vector PDF output, Greek glyph coverage, and a licence compatible
with GPL-3.0-or-later. Handwriting-to-math is a strong want but not a v1
requirement.

The candidates were a KaTeX-based KMP renderer (RaTeX), `huarangmeng/latex`, and
JLaTeXMath. A debug-only lab on the target tablet rendered a representative
corpus, measured 100 distinct formulas, and exported path-based SVG.

## Decision

- v1 authoring is typed LaTeX with live preview and a symbol palette.
- Math blocks are separate page items; inline math within text is post-v1.
- Adopt `huarangmeng/latex` 1.7.6 (MIT) with its `latex-fonts-katex` module
  (KaTeX fonts, SIL OFL 1.1). It is Compose-native, runs on the tablet, covers
  the required Greek and environment cases, and exports real vector paths.
- Math items store LaTeX source, never a parser tree, display list, or bitmap.
- The live preview uses the renderer directly. Insert and update run
  `SvgTextMode.PATH` export off the main thread and cache the resulting SVG with
  the block, so screen, PDF, and presentation rendering all share one vector
  representation. Exporting a rasterised formula is not acceptable.
- Cached SVG is drawing data, not the document source of truth: the LaTeX string
  is authoritative and can regenerate the SVG after a renderer upgrade.
- Screen rendering parses `<path>` and `<line>` SVG elements into Android paths
  behind a thin `MathBlockRenderer` boundary so the library can be upgraded or
  replaced without changing the page model or storage.
- Parse/measure work for large pages runs off the main thread; parsed blocks are
  cached, and pages are fully laid out before presentation or export.
- Handwriting recognition sits behind a `MathRecognitionService` interface and is
  not part of v1. No proprietary recogniser enters the core build.

## Bake-off evidence

Device: Lenovo Tab Plus 12.1 (TB361FU), Android 16, Lenovo Tab Pen Plus.

- 100 distinct formulas with fractions, roots, scripts, and Greek letters:
  cold 1326 ms total (13.26 ms/formula), warm 1 ms from the measurement cache.
  A 100-formula page therefore needs caching/pre-layout, not per-frame layout.
- SVG export: the quadratic formula produced 11 `<path>` and 2 `<line>`
  elements (655 × 227, ~10.8 kB); Greek text plus math produced 6 `<path>`
  elements (826 × 124, ~10.8 kB). No `<text>` or raster image was emitted, and
  Chrome rendered both correctly.
- Quality checks passed for fractions, roots, matrices, `cases`, `aligned`,
  sums/integrals, chemistry, `\mathbb`/`\mathcal`/`\mathfrak`, Greek symbols,
  and Greek words in `\text{}`.
- `cases` column order and missing-environment coverage were broken in 1.6.3
  and fixed in 1.7.6. Version 1.7.6 requires Compose 1.12, hence
  [ADR 0007](0007-toolchain-agp9.md).

### Known issues

- Operator superscripts such as `\sin^2 x` render with an extra gap before the
  superscript. The math is correct, but the spacing is not yet publication
  quality; track and fix upstream.
- A `\text{}` run made only of isolated accented Greek letters separated by
  spaces can misplace the tonos. Greek words render correctly. This needs a
  text-font/fallback check before the Greek locale is declared complete.
- First layout of a very dense page is too slow for a frame; caching and
  background pre-layout are mandatory.

## Consequences

- The project must not commit to a renderer-specific document format. Math items
  store LaTeX source, not rendered output.
- PDF export must remain vector; a renderer that can only produce screen pixels
  is not acceptable without a fallback plan.
- Greek math symbols and Greek text inside formulas are mandatory test cases.
- A renderer upgrade is a toolchain-level change; keep the version pinned and
  re-run the lab.
- If no acceptable open renderer passes later, the fallback is to invest in a
  native typesetting path rather than ship rasterised math.

## Alternatives considered

- **RaTeX-CMP** — MIT and Compose-native, but the core is Rust/JNI, the API does
  not expose a vector export path, and the project is young.
- **RaTeX-KMP** — promising pure-Kotlin port, but no published artifact and too
  little independent usage to depend on for a core feature.
- **JLaTeXMath** — mature and GPL-compatible, but AWT-oriented, the Android port
  is stale, and its vector/font path would need more custom work.
- **KaTeX in a WebView** — excellent web typesetting, but screen pixels do not
  satisfy the vector-PDF requirement and it adds a WebView dependency to the
  editor hot path.

## Open questions

- Which upstream fixes for operator-superscript spacing and Greek text runs
  land in the next compatible release.
- Whether handwriting recognition can be delivered later with an open model of
  sufficient accuracy on the target tablet.
- Whether inline math within text blocks should arrive before or after the
  geometry release.
