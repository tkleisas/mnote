# ADR 0015 — On-device image-to-LaTeX

- Status: Accepted
- Date: 2026-12-09

## Context

Users take photos and screenshots of printed and handwritten formulas and want
the LaTeX in the notes app without retyping it. A cloud recognition service
would conflict with the local-first promise, and proprietary SDKs conflict with
the GPL core. The recognizer must run on the tablet, be optional, and produce
LaTeX that opens in the visual editor for correction.

The candidates were TexTeller 3 and Pix2Text-MFR, both open models with
compatible licences.

## Decision

- Use **Pix2Text-MFR int8 ONNX** as the first image-to-LaTeX recognizer.
  - Encoder 23.9 MB, first decoder 9.3 MB, decoder-with-past 8.0 MB;
    41.2 MB total.
  - MIT licence; model by Breezedeus, starting from Microsoft TrOCR weights.
    The int8 cache export is by allahurodrigues.
- Keep the model **out of the repository and out of the core APK**. The app
  downloads the three pinned ONNX files from Hugging Face only after explicit
  user consent, stores them in app-private storage, and verifies SHA-256
  checksums. The vocabulary and MIT licence text are bundled as small assets.
- Use **ONNX Runtime** (MIT) for inference. The pipeline is:
  1. load and downsample the selected image;
  2. crop to the non-white formula content with a safety margin;
  3. resize to 384×384, normalize to `[-1, 1]`, and build NCHW input;
  4. run the DeiT encoder;
  5. greedy-decode with the cached decoder until EOS or a token limit;
  6. decode the byte-level BPE vocabulary (1,200 tokens) to a UTF-8 LaTeX
     string.
- Put recognition behind `MathRecognitionService`. The UI opens the photo
  picker from the math editor, shows model-download/recognition status, and
  places the result in the visual editor with the caret at the end. The user
  reviews and edits before saving.
- Keep everything on-device. No image, crop, or recognized text is uploaded.

## Evidence

- Local Linux x86 prototype (ONNX Runtime CPU) recognized printed and
  handwritten examples correctly; typical decode was about 0.2 s per formula
  after session load. The handwritten sample
  `S₂ − S₁ = ∫_{t₁}^{t₂} v dt` and printed fraction/limit samples matched.
- On the target tablet, the instrumentation test loaded three sessions and
  recognized two sample images in about 2.5 s total. The first interaction
  includes session load; subsequent recognitions reuse the sessions.
- The model's own card reports 176 ms per formula on an Apple M1 Max with int8
  and a 118 MB peak, versus 648 ms for fp32, on a synthetic printed test set.
- TexTeller 3 int8 ONNX is roughly 300 MB before tokenizer/runtime overhead.
  That is too large for a one-time optional model on a tablet and was not
  selected for this milestone. It remains a candidate if a larger optional
  recognizer becomes worthwhile.

## Consequences

- The APK gains ONNX Runtime but not the weights; the optional download is
  about 41 MB. Recognition is unavailable until the user downloads the model.
- The model expects a formula crop, not a whole page. The in-app crop is
  conservative and works best on light backgrounds. Full-page formula
  detection, perspective correction, and multi-formula segmentation are later
  work.
- Greedy decoding favours predictable latency over the highest possible
  accuracy; the user can correct the result in the visual editor.
- The model vocabulary and LaTeX quality for Greek symbols still need a
  dedicated evaluation corpus. `\text{}` and language coverage are not assumed.
- Model updates are a deliberate change: URLs and checksums are pinned in
  `Pix2TextModel`, and notices must be updated with the model.
- A recognizer swap remains possible behind `MathRecognitionService`.

## Alternatives considered

- **TexTeller 3 int8 ONNX** — strong general formula model, but ~300 MB makes
  the optional download and memory cost much higher. Deferred.
- **Cloud OCR or a hosted inference API** — rejected: violates local-first,
  introduces accounts/network dependencies, and weakens privacy.
- **ML Kit / proprietary SDK** — rejected for the GPL core.
- **Bundle the 41 MB model in the APK** — makes offline first-run simpler, but
  increases every install and makes the core less modular. Rejected for now;
  the download flow can be revisited after field data.
- **Return the image as a note background only** — does not solve the authoring
  problem.

## Follow-ups

- Benchmark TexTeller 3 or other open recognizers on the tablet if a larger
  optional model is acceptable.
- Add a Settings entry to show/delete the downloaded model.
- Evaluate Greek symbols, `\text{}`, matrices, and multi-line formulas with a
  labelled corpus.
- Add page-level formula detection, crop handles, and deskew before recognition.
