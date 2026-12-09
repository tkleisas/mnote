# Third-party notices

mnote is licensed under GPL-3.0-or-later. The following components are used or
planned for the core build. Licences must be reviewed before adding a release.

| Component | Licence | Use |
|---|---|---|
| AndroidX / Jetpack Compose | Apache-2.0 | UI, lifecycle, foundation |
| Jetpack Ink (`androidx.ink`) | Apache-2.0 | stylus ink, brushes, stroke storage |
| Kotlin, kotlinx.coroutines, kotlinx.serialization | Apache-2.0 | language/runtime, concurrency, CBOR and JSON |
| SQLDelight | Apache-2.0 | SQLite access and schema |
| Ktor | Apache-2.0 | embedded presentation server |
| JUnit 5 | EPL-2.0 | tests |
| Kotest | Apache-2.0 | assertions/property tests |
| Turbine | Apache-2.0 | Flow tests |
| Detekt, ktlint, Spotless, Kover, Konsist | Apache-2.0 / MPL-2.0 | build quality tooling |
| huarangmeng/latex | MIT | LaTeX parsing, AST/source mapping, layout map, cursor/slot primitives, live preview, SVG export |
| KaTeX fonts (`latex-fonts-katex`) | SIL OFL 1.1 | math glyphs bundled with the renderer |
| ONNX Runtime | MIT | on-device inference runtime for optional image-to-LaTeX |
| Pix2Text-MFR int8 ONNX model | MIT | optional downloaded formula image recognition (Breezedeus; TrOCR initial weights, Microsoft; int8 export by allahurodrigues) |

No proprietary SDK is part of the default build. Any optional proprietary
handwriting-recognition integration must remain outside the core open-source
build and requires a licence review.

The Pix2Text-MFR ONNX weights are not stored in this repository. The app
downloads the pinned files from Hugging Face only after explicit user consent
and verifies their SHA-256 checksums. The vocabulary and MIT licence text are
bundled as small assets. Image recognition runs entirely on the device.

This file is a summary, not legal advice. The authoritative licence text for
each dependency is distributed with that dependency.
