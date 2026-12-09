# ADR 0005 — Presentation architecture

- Status: Accepted; snapshot PoC implemented in ADR 0008
- Date: 2026-12-08

## Context

The tablet must present notes to a Windows or Linux PC, ideally with no software
installation on the PC and with a presenter view that the audience cannot see.
Screen mirroring (Miracast, WebRTC capture) is unreliable across venues, blurs
text, and leaks presenter chrome.

## Decision

- The tablet hosts a Ktor server on the LAN.
- A small bundled web viewer is served from the tablet; the PC only needs a
  browser.
- Pairing uses a random session token in the URL plus an explicit accept prompt
  on the tablet. A QR code and displayed IP URL make connection easy.
- The tablet renders the current page to a high-resolution snapshot (WebP) and
  serves it over HTTP, with cache headers and next-page preloading.
- A WebSocket carries page changes, live ink deltas, laser pointer, blank/black/
  white, and reconnect/resync state.
- Live annotations are vector overlays; the page snapshot is refreshed after
  committed edits.
- Presenter view on the tablet shows current page, next page, speaker notes,
  timer, and tools. The audience view is the clean page only.
- Fallbacks: tablet hotspot, USB tethering, then PDF export. HDMI is optional and
  must be verified per device.
- If true vector zoom is needed later, the protocol can serve one-page PDFs and
  render them with PDF.js.

## Consequences

- No PC installation and no cloud dependency.
- Text and math are rendered by the tablet, guaranteeing WYSIWYG and avoiding a
  second math renderer in the browser.
- Page snapshots use more bandwidth than vector diffs but are predictable on a
  LAN and avoid reimplementing Ink brush meshing in JavaScript.
- Venue Wi-Fi client isolation must be handled with documented fallbacks and
  field testing.
- The viewer is read-only; remote control is a future feature.

## Alternatives considered

- WebRTC screen capture: rejected for v1; raster, latency, codec artefacts.
- Native Windows/Linux companion: deferred; browser is zero-install. The protocol
  is reusable if a native client is added.
- Vector scene streaming with a JavaScript Ink renderer: deferred; visual parity
  and complexity costs are high. PDF.js is the preferred future upgrade path.
