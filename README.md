# mnote

mnote is a local-first Android tablet app for writing, organising, and presenting
mathematical and geometric notes. It is stylus-first, supports typed LaTeX math
authoring, and is designed to present notes to a Windows or Linux PC through a
browser on the local network — no cloud account and no companion app required.

**Status:** debug/release beta (`0.20.0-beta13`). Notebooks, pages,
pen/highlighter/eraser, lasso selection with move/delete, undo/redo, page
zoom/pan, page add/duplicate/delete/reorder with thumbnails, notebook
rename/delete, page-background templates, a first-run welcome state, a fit-scale
dry-ink cache, a debug 1,000-stroke render benchmark, and vector PDF export are
in place. Math blocks have a native visual editor — fractions, roots, scripts,
sums/products/integrals/limits, delimiters, accents, matrices, cases, aligned
environments, `\text{}`, Greek letters, operators, relations, arrows, sets,
logic, and functions — plus a LaTeX tab and a Settings default. An always-visible
number strip and a quick-expression row keep numeric entry, common variables,
and basic operators off the Android keyboard. The visual editor also accepts a
formula image; an optional on-device Pix2Text-MFR model converts printed or
handwritten formulas to LaTeX for correction before insertion. The model runs
locally after an explicit one-time download and the image never leaves the
tablet. The visual editor shares a half-screen dialog with a live preview:
side-by-side in landscape, stacked in portrait, and keyboard-aware. LaTeX
remains the stored source of truth, with vector rendering in the editor, PDF,
and presentation, using `huarangmeng/latex` 1.7.6 and ONNX Runtime for optional
recognition. Geometry construction covers line/arrow,
rectangle, ellipse/circle, polygon, arc, angle, point, and label, with grid,
point, intersection, horizontal/vertical, and angle snapping; live measurements;
move, uniform scale, rotation, duplication, and delete with undo/redo;
editor-only ruler/protractor guides; label editing; measurement visibility; and
conservative single-stroke line/rectangle/ellipse recognition. Geometry items
also expose point handles for editing individual vertices, angle arms, and
control points, and the eraser removes geometry as well as ink. Notebooks can be
backed up and restored as versioned `.mnote` files,
the current page can be exported as PNG, and existing PDFs can be imported as
annotatable raster page backgrounds. A token-protected browser
viewer now serves live page snapshots, vector live ink, a laser pointer, QR
pairing, explicit tablet approval, and reconnect/resync from the tablet, with a
presenter bar for timing, navigation, speaker notes, and blank/black screens,
plus a next-page preview card. The presentation address can be refreshed after
a network change; venue fallback testing remains. The audience viewer preloads
the next page snapshot for immediate page changes.
The editor uses a full-bleed page
with floating, movable chrome: a compact notebook chip, a bottom page navigator
with previous/next/add, and a collapsible tool palette with experimental
edge-snap, free-floating, and docked placements, plus focus mode and optional
immersive system bars.

## Stack

- Kotlin, Jetpack Compose, Material 3
- Jetpack Ink (`androidx.ink`) for low-latency wet ink and vector dry strokes
- SQLite through SQLDelight as the source of truth
- `huarangmeng/latex` (MIT) for typed math and path-based vector export
- ONNX Runtime (MIT) with an optional Pix2Text-MFR int8 model (MIT) for
  on-device image-to-LaTeX
- Ktor embedded server and a bundled TypeScript browser viewer for presentations
- Optional on-device Symja symbolic kernel behind default-off settings/consent
- English (default) and Greek localisation
- Kotlin 2.4.21, AGP 9.3.1, Compose 1.12.1; `minSdk 26`, `compileSdk 37`,
  targeting Android 16 / API 36

## Build and test

The project is expected to build with JDK 17+; Android Studio's JBR 21 is fine.

```bash
export JAVA_HOME="$HOME/Apps/android-studio/jbr"
./gradlew check
./gradlew :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest   # with a device/emulator attached
```

Install on a connected tablet:

```bash
./gradlew :app:installDebug
```

`local.properties` must point at the Android SDK (`sdk.dir=...`) and is not
committed.

## Project documents

- [Product plan](PLAN.md)
- [Architecture](docs/architecture.md)
- [Engineering baselines](docs/engineering-baselines.md)
- [Testing strategy](docs/testing.md)
- [Release readiness](docs/release-readiness.md)
- [Releases and signing](docs/releasing.md)
- [Third-party notices](THIRD_PARTY_NOTICES.md)
- [Localisation](docs/localization.md)
- [Architecture decision records](docs/adr)

## Credits

- Software engineer: DeepSeek V4.1 Flash (AI agent)
- Project manager, designer, QA: Tasos Kleisas
- Image recognition model: Pix2Text-MFR by Breezedeus (MIT); int8 ONNX
  export by allahurodrigues; TrOCR initial weights by Microsoft

## Contributing

Contributions are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md),
the engineering baselines, and the Code of Conduct before opening a pull request.
This project uses the Developer Certificate of Origin (DCO), not a CLA.

## Licence

mnote is free software: you can redistribute it and/or modify it under the terms
of the GNU General Public License as published by the Free Software Foundation,
either version 3 of the License, or (at your option) any later version.

mnote is distributed in the hope that it will be useful, but **without any
warranty**; without even the implied warranty of merchantability or fitness for a
particular purpose. See [LICENSE](LICENSE) for the full text.

SPDX-License-Identifier: GPL-3.0-or-later
