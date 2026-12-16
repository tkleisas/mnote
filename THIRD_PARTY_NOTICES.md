# Third-party notices

mnote is licensed under GPL-3.0-or-later. The following components are used in
the current default build. All runtime licences in the resolved release
dependency graph are compatible with GPL-3.0-or-later; exact versions and the
complete transitive set are in `gradle/libs.versions.toml` and
`./gradlew :app:dependencies --configuration releaseRuntimeClasspath`.

## Runtime and UI

| Component | Licence | Use |
|---|---|---|
| AndroidX / Jetpack Compose | Apache-2.0 | UI, lifecycle, foundation, preferences |
| Jetpack Ink (`androidx.ink`) | Apache-2.0 | stylus ink, brushes, stroke storage |
| Kotlin, kotlinx.coroutines, kotlinx.serialization | Apache-2.0 | language/runtime, concurrency, CBOR and JSON |
| SQLDelight | Apache-2.0 | SQLite access and schema |
| Ktor | Apache-2.0 | embedded presentation server |
| SLF4J NOP | MIT | no-op logging binding for Ktor |
| ZXing core | Apache-2.0 | QR code generation |
| huarangmeng/latex | MIT | LaTeX parsing, AST/source mapping, layout map, cursor/slot primitives, live preview, SVG export |
| KaTeX fonts (`latex-fonts-katex`) | SIL OFL 1.1 | math glyphs bundled with the renderer |
| ONNX Runtime | MIT | on-device inference runtime for optional image-to-LaTeX |
| Pix2Text-MFR int8 ONNX model | MIT | optional downloaded formula image recognition (Breezedeus; TrOCR initial weights, Microsoft; int8 export by allahurodrigues) |

## Optional math kernel

| Component | Licence | Use |
|---|---|---|
| Symja (`org.matheclipse:matheclipse-core`, `matheclipse-parser`, `matheclipse-external` 3.2.0) | LGPL-3.0 | optional on-device symbolic math kernel; default off, explicit consent required |
| Symja transitive runtime libraries | Apache-2.0, MIT, BSD-2/3, LGPL-2.1, EPL-2.0 / GPL-2.0-with-Classpath-exception (dual-licensed options) | algebra, numeric, parsing, graph, logic, serialization, and utility support |

The Symja transitive graph includes: Hipparchus and Apache Commons/Log4j/Jackson
(Apache-2.0), Guava/failureaccess (Apache-2.0), Apfloat (MIT), Choco solver,
ANTLR, Janino, Kryo/ReflectASM/Minlog and Pebble (BSD), JGraphT
(EPL-2.0/LGPL-2.1; LGPL-2.1 option), Trove4j (LGPL-2.1), Jakarta Annotation
(EPL-2.0/GPL-2.0-with-Classpath-exception), Paguro (Apache-2.0 option),
JHeaps/LogicNG/fastutil/jhtml/javapoet/Unbescape/Typesafe Config/ascii-table
(Apache-2.0 or MIT as declared by upstream). The optional Symja code is not
loaded or invoked unless the user enables the kernel in Settings; the app
remains fully usable offline without it.

## Test and build tooling (not shipped)

| Component | Licence | Use |
|---|---|---|
| JUnit 5 | EPL-2.0 | tests |
| JUnit 4 | EPL-1.0 | Android tests |
| Kotest | Apache-2.0 | assertions/property tests |
| Turbine | Apache-2.0 | Flow tests |
| Detekt, ktlint, Spotless, Kover, Konsist | Apache-2.0 / MPL-2.0 | build quality tooling |

## Model weights and privacy

No proprietary SDK is part of the default build. The Pix2Text-MFR ONNX weights
are not stored in this repository. The app downloads the pinned files from
Hugging Face only after explicit user consent and verifies their SHA-256
checksums. The vocabulary and MIT licence text are bundled as small assets.
Image recognition runs entirely on the device.

This file is a summary, not legal advice. The authoritative licence text for
each dependency is distributed with that dependency.
