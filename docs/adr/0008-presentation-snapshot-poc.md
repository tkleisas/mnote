# ADR 0008 — Presentation snapshot PoC

- Status: Accepted for the M0 spike
- Date: 2026-12-09

## Context

ADR 0005 defines the presentation architecture: the tablet hosts a Ktor server,
the PC runs a bundled browser viewer, and page snapshots are refreshed after
committed edits. The first M0 question is whether the server can run on the
tablet and serve a real page to a PC browser without installing anything there.

## Decision

- Add a pure-JVM `:present:server` module using Ktor CIO.
- Start the server from the editor's **Present** dialog; it binds port 8080 and
  stops when the editor is left or the ViewModel is cleared.
- Generate a random session token for every run. All viewer, snapshot, and
  WebSocket routes are under `/s/{token}/`; an invalid token returns 404.
- Render the current page to a 2× WebP snapshot using the same
  `PageCanvasPainter` as PDF export. The snapshot is served with `no-store`.
- Serve the viewer as bundled HTML from the server module. It reconnects with
  exponential backoff and refetches the snapshot when the page changes.
- Send a WebSocket `refresh` event after page selection, page addition, ink
  save, and erase.
- Observe the page pointer stream without consuming it and send normalised,
  vector live-ink points to the viewer. The committed snapshot replaces the
  overlay after the save round trip.
- Add a presenter laser mode. Pressing and holding on the page moves a red dot
  in the viewer; it stays until pointer-up, socket loss, or page refresh rather
  than fading on an idle timer.
- Show the LAN URL and a QR code in the tablet dialog. The QR code opens the
  same tokenised address.
- Require explicit session approval. A new browser gets a waiting page, the
  tablet shows an Allow/Deny prompt, and only after Allow are the viewer,
  snapshot, and WebSocket routes released. Deny ends the session. Approval is
  session-wide, so additional viewers can join after the first grant.
- Keep a persistent reconnecting indicator while the socket is down. The
  viewer reconnects with exponential backoff and reloads the current snapshot
  on success, which doubles as the resync path after a network gap.
- Add a presenter bar while the session is live: elapsed timer, page position,
  previous/next page, laser toggle, and Show/Blank/Black audience modes. The
  screen mode is stored server-side and re-sent to a reconnecting viewer.
- Publish a `page` WebSocket event with the current and next page IDs, and
  re-send the current page state to a reconnecting viewer.
- Serve the next page from `/next.webp` on demand. The viewer preloads it into
  a hidden image layer. On a page-change event it swaps the preloaded layer in
  immediately when the page ID matches, then preloads the following page; if
  the preloaded image is not ready it falls back to the current-page snapshot.
- Add a next-page preview card to the presenter overlay. It shows the rendered
  next page and advances when tapped. It appears only while presenting and is
  hidden with the rest of the chrome in focus mode.
- Keep content refreshes separate from page changes: ink saves and erases send
  `refresh`, while page selection, addition, and reordering send `page` with
  the new current/next IDs.
- Drop the tool palette above the presenter bar while a presentation is live so
  the two overlays cannot cover each other.
- Store speaker notes on the page and show them in a presenter-only card below
  the notebook chip. Notes can be edited from the notebook chip or presenter
  bar, and are not included in snapshots or WebSocket events.
- Keep the screen awake while a presentation is running, restoring the previous
  keep-screen-on state when it stops or the editor closes.
- Allow the LAN address to be refreshed without restarting the session. The
  presentation dialog refreshes automatically when it opens and offers an
  explicit button; the same token and server socket are reused, and the URL/QR
  are regenerated around the current LAN IPv4 address.
- Show hotspot/USB-tethering fallback guidance in the presentation dialog.
  Automatic hotspot setup remains future work.

## Evidence

- Lenovo Tab Plus on Wi-Fi, viewer opened from a Linux PC.
- `GET /` returns 404; a wrong token returns 404.
- The real token returned the viewer HTML and a 2560 × 1440 WebP snapshot
  (146,912 bytes for the test page).
- The in-app browser loaded the snapshot, reported **Connected**, and refreshed
  after switching pages on the tablet.
- Ktor test-host tests cover viewer routing, token rejection, snapshot content,
  and the WebSocket hello, refresh, live-ink, and laser sequence.
- Live ink points arrived as JSON at pointer rate during a tablet stroke; the
  laser dot was visible in the viewer while the pointer was held.
- Two browser tabs stayed connected simultaneously and switched pages in
  lockstep with the tablet.
- The approval flow was exercised end to end: waiting page, tablet prompt,
  Allow, viewer loaded; a second viewer joined without another prompt.
- With the tablet Wi-Fi disabled, the viewer showed a persistent
  **Reconnecting…** state. A different page was selected while offline; after
  Wi-Fi returned the viewer reconnected in about 11 seconds and loaded the new
  page snapshot.
- The presenter bar timer advanced during the session, Next moved the viewer to
  the next page, and Blank/Black/Show switched the audience screen between
  white, black, and the live page.
- The viewer requested `/next.webp` for the preloaded page immediately after
  loading the current snapshot. Advancing with Next or the tablet preview card
  swapped the visible image layer without a new snapshot request. A content
  refresh on the current page still fetched a fresh current snapshot.
- The next-page preview card updated after editing the next page, and tapping
  it advanced the audience view.
- Speaker notes persisted across a process restart, appeared in the presenter
  card, and updated while the presentation was live. Notes were never part of
  the viewer HTML, snapshots, or WebSocket events.
- The window reported `KEEP_SCREEN_ON` while presenting and released it after
  stopping.
- Toggling Wi-Fi off and on left the server running; reopening the presentation
  dialog refreshed the address without restarting the session. A server test
  with a changing LAN address verifies that the token path and port are kept
  while the host is replaced.
- The page painter is shared with PDF export; the snapshot and PDF now use the
  same background and vector-ink drawing code.

## Consequences

- The server foundation is portable JVM code; only the app provides the Android
  snapshot source and UI.
- The snapshot path is raster and predictable on a LAN. It does not attempt to
  reimplement Ink meshing in JavaScript.
- A token is not a substitute for the planned explicit accept prompt. The
  current PoC is suitable for a trusted LAN only.
- Port 8080 is fixed for now; a configurable port and collision handling are
  follow-up work.
- The viewer is still bundled with the server. The separate `:viewer`
  TypeScript/Canvas2D module remains the production plan.

## Deferred

- A larger presenter view with note navigation and formatting.
- Per-client identity rather than session-wide approval, and automatic
  network-change detection beyond the manual/on-open address refresh.
- Hotspot/USB fallbacks and venue-Wi-Fi testing.
- Pressure/tilt-accurate live ink; the PoC overlay uses a nominal stroke width
  until the committed snapshot replaces it.
