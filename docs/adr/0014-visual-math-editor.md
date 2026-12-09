# ADR 0014 — Native visual math editor

- Status: Accepted
- Date: 2026-12-09

## Context

Math blocks are authored as LaTeX source with a live preview and a flat symbol
palette. That is accurate but not approachable on a tablet: users must remember
commands for fractions, roots, scripts, matrices, cases, and aligned
environments. A visual editor should let them build the same LaTeX by tapping
structures and slots while keeping the LaTeX string as the document source of
truth.

The renderer dependency already contains MIT-licensed parser, AST, source
mapping, layout mapping, and cursor/slot primitives. Its experimental editor UI
is not adopted as-is, but those primitives fit the required architecture.

## Decision

- Add a native Compose **visual math editor** for math blocks. No MathLive, no
  WebView, and no HTML-based editor stack.
- Keep the LaTeX string authoritative. The parsed AST and `LayoutMap` are
  transient editing data and are never persisted. Existing SVG export and the
  page model stay unchanged.
- Reuse the MIT parser/AST/source-mapping/layout/cursor primitives from
  `huarangmeng/latex`; own the editor state, palette, templates, dialog layout,
  and interaction in mnote. Adapted scaffolding retains its MIT notice.
- Expose the editor mode in two places:
  - a default **Visual / LaTeX** preference in Settings;
  - a **Visual / LaTeX** toggle inside the math editor for the current block.
- Default to **Visual** for new and existing blocks. If the parser's diagnostics
  report structural errors (for example missing braces), open the block in the
  LaTeX tab instead of hiding the problem. Unknown-but-well-formed commands stay
  in the source and remain editable through the explicit LaTeX toggle.
- The first release must cover fractions, roots, superscripts/subscripts,
  sums/products/integrals/limits, delimiters, accents, matrices, cases, aligned
  environments, `\text{}`, Greek letters, operators, relations, arrows, sets,
  logic, and common functions.
- Palette insertion places the caret in the first empty slot. Enter/Tab moves to
  the next slot; backspace and delete work through a hidden native text field;
  tapping the formula places the caret using the rendered layout.
- A permanent number strip (0–9, decimal point, decimal comma, minus) and a
  quick-expression row (`x`, `y`, `a`, `b`, `n`, `+`, `−`, `=`, `(`, `)`) insert
  at the caret without opening the system keyboard or switching palette
  category. The combined row preserves palette height in portrait.
- The dialog uses the **B** layout requested by the project owner: the editor
  occupies roughly half of the display and the live formula preview stays
  visible in the other half for context.
- Layout is responsive:
  - **Landscape:** side-by-side split; preview on the left, editor on the right.
  - **Portrait:** stacked split; preview on top, editor below. When the IME is
    visible, the preview collapses to a compact strip and the editor uses the
    remaining height.
  - The editor is keyboard-aware and scrollable so portrait, landscape, and
    split-screen tablet windows all keep the canvas and actions reachable.
- Unsupported or unparsable commands remain editable through the LaTeX tab;
  the visual canvas never becomes a one-way door.
- Handwriting recognition is out of scope here and remains the `0.10.0`
  milestone behind `MathRecognitionService`; its output will open in this editor
  for correction before insertion.

## Consequences

- The math block storage format does not change. A formula written visually is
  still ordinary LaTeX in SQLite, backups, export, and presentation.
- The editor depends on the renderer's source-range and layout map. Renderer
  upgrades must re-run visual-editor tests for caret placement and slot
  navigation.
- The visual editor is a Compose surface with a hidden native text field; it
  does not replace the system keyboard, IME, accessibility text input, or
  clipboard support.
- The dialog needs orientation-aware UI tests and on-device verification on the
  target tablet in both orientations.
- New palette structures are data, not one-off screens. Adding a structure is a
  template plus tests, which keeps the editor extensible.
- If the parser cannot represent a command, the user can still edit and save the
  LaTeX source directly.

## Alternatives considered

- **MathLive in a WebView** — mature visual editing, but adds a second UI stack,
  a web runtime, and a bridge for a native-only document pipeline. Rejected.
- **Adopt the renderer's experimental editor dialog unchanged** — would couple
  mnote's UX and localization to an unstable upstream UI. Rejected; primitives
  are reused instead.
- **Keep the source-only dialog** — simplest, but does not solve the tablet
  authoring problem.
- **Persist the AST** — would make the renderer an irreversible document
  format. Rejected; LaTeX remains the source of truth.
- **Full-screen editor** — loses page context. Rejected in favour of the
  owner-selected half-screen layout.

## Follow-ups

- Palette completeness review with real mathematical notes.
- Scroll-to-caret when a formula is wider or taller than the visible canvas.
- Selection ranges inside the visual editor.
- Handwriting recognition into the visual editor as `0.10.0`.
