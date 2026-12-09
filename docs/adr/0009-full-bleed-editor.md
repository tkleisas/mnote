# ADR 0009 — Full-bleed editor with floating chrome

- Status: Experimental
- Date: 2026-12-09

## Context

The editor used a fixed top app bar, a bottom tool strip, and page padding. On
a tablet in landscape this permanently spent a large share of the display on
chrome, leaving the A4 page and 16:10 pages noticeably smaller than the screen.
The writing experience depends on the page occupying as much of the display as
possible.

## Decision

- Make the editor canvas full-bleed. The page fits the real window; the reserved
  chrome height is gone.
- Replace the fixed bars with two independent floating elements:
  - a notebook chip for back, title, pages, presentation, export, and focus;
  - a tool palette for tool, colour, size, and collapse/expand.
- Add an experimental settings section with three palette placements:
  - **Edge snap** (default): drag by a grip, release, and snap to the nearest
    left or right edge while keeping the vertical position.
  - **Free-floating**: keep the dragged horizontal and vertical position.
  - **Docked side rail**: reserve a 60 dp side strip for a slim tool rail; the
    expanded palette overlays the page from that rail.
- Persist the palette side, vertical edge position, free position, chip mode,
  and system-bar preference in DataStore. Positions are normalised fractions
  of the available area so they survive rotation and window changes.
- Add a compact notebook chip mode (default) that expands on tap and collapses
  after an action. An expanded mode keeps the actions visible.
- Add focus mode: hide the chip, palette, presenter bar, and page-area debug
  badge, leaving a small side handle to restore them. Back exits focus mode
  before leaving the editor.
- Hide the Android status and navigation bars while editing by default, using
  transient bars revealed by an edge swipe. When the preference is off, the
  page is inset by the system bars instead.
- Overlay the presenter bar at the bottom of the editor instead of reserving
  page height. Its timer, navigation, laser, screen modes, focus, and stop
  actions remain available during a presentation.
- Show tool glyphs (pen, highlighter, eraser) with accessibility descriptions
  rather than full text labels in the compact palette. Size chips use S/M/L.
- Add a debug-only page-area readout: the page viewport as a percentage of the
  usable editor area, for comparing placement modes.
- Keep placement maths in pure functions under `ChromePlacement`, covered by
  unit tests: clamping, side snapping, edge fractions, and free fractions.

## Evidence

- Edge-snap palette dragged from the right edge to the left; the side and
  vertical position persisted across a process restart.
- Free-floating palette dragged to the middle of the page and persisted across
  a process restart.
- Docked rail expanded and collapsed without creating or losing ink strokes;
  drawing immediately beside and beneath the rail worked.
- Notebook chip expanded, compacted, and auto-collapsed after opening the page
  manager. Focus mode hid all chrome and restored it from the side handle.
- Page-area readout on a 2560 × 1600 tablet: edge/free layout 90% with a 16:9
  page, docked rail 86%, focus mode 90%. The readout is debug-only.
- Rotating to portrait and back preserved the normalised palette position.
- With system bars visible, the page was inset and the chip sat below the
  status bar; with bars hidden, the page returned to the full window.
- The presenter bar rendered as a bottom overlay with timer, page position,
  previous/next, laser, Show/Blank/Black, focus, and stop.
- Unit tests cover the placement maths; Detekt, lint, debug and release builds
  pass.

## Consequences

- Edge snap is the default because it preserves most of the page while keeping
  the palette predictable. Free-floating is retained for the experiment.
- Docked mode deliberately trades page area for a permanent, non-overlapping
  tool rail, so it measures lower than the overlay modes.
- The palette is not auto-hidden mid-stroke; hidden controls would cause
  flicker and accidental input. Collapse and focus mode are explicit actions.
- A stylus or finger can operate the palette; moving it requires a deliberate
  drag on the grip, which avoids palm or quick-tap displacement.
- The settings are marked experimental and may be simplified after device
  testing. Per-orientation positions are represented by normalised fractions
  rather than separate saved locations.
