# Plot objects: 2D and 3D

Status: implemented slice. `PlotBlock`, persistence, archive v5 (current archive v6), 2D vector
rendering, projected 3D surface rendering, pointer/lasso/group manipulation,
local expression creation, per-series color/style editing, 3D camera controls,
duplication, front/back z-order actions, formula-linked creation, and stale
source detection are implemented. Recompute and kernel-result creation are next.

## Decision

A plot is a first-class page object (`PlotBlock`), not a painted image and not a
special mode of a math block. This lets plots use the same selection, grouping,
z-order, undo, export, and accessibility rules as ink, formulas, images, and
geometry.

The kernel returns sampled curve/surface data. The app owns the page object,
style, camera, rendering, and interaction. A kernel adapter must not depend on
Symja's Java2D renderer, gnuplot, or any other plotting backend.

## Object envelope

`PlotBlock` uses the common page-object fields:

- identity: `id`, `z`, `kind = plot`
- placement: page-space `x`, `y`, `width`, `height`, `rotationDegrees`
- presentation: `visible`, `locked`, `opacity`
- grouping: `groupId`
- provenance: source math block, source revision, derived/stale state
- audit: `createdAt`, `updatedAt`

The payload stores the plot specification, sampled data, style, and optional 3D
camera.

## Plot specification

### 2D

- Cartesian functions, parametric curves, and polar curves.
- Sampled polyline points with explicit x/y bounds.
- Axes, grid, labels, legend, and units.
- Per-series style: color, width, dash pattern, markers, fill/opacity.
- Plot-level style: background, axis/grid color, font scale, padding.

### 3D

- Regular `z = f(x, y)` surfaces with a sampled grid and null holes.
- Parametric surfaces and 3D curves.
- Bounds and axis/grid/labels.
- Camera: yaw, pitch, orthographic/perspective, zoom, optional roll.
- Surface style: base color or colormap, opacity, wireframe overlay, lighting.
- Per-curve style: color, width, dash pattern.

The page transform moves, resizes, and rotates the plot as a page object. The 3D
camera is separate and is manipulated with an explicit orbit/zoom gesture or
controls; it does not change the page placement.

## Manipulation and style controls

- Select, move, resize, rotate, duplicate, delete, and group plots through the
  shared object layer.
- Use the lasso/group transforms like any other page object.
- Plot style is editable through a plot style panel:
  - select a series from the legend or canvas,
  - choose its color from the palette or custom picker,
  - adjust width, dash, opacity, and surface/colormap options,
  - edit axis/grid/label/background settings,
  - reset the 3D camera or apply a standard view.
- Style changes are undoable and persisted, not only visual overrides.
- Series-level selection is explicit; selecting the plot frame manipulates the
  whole plot.

## Rendering and export

- 2D: vector polylines and fills for screen, PDF, PNG, and presentation.
- 3D: software 3D-to-2D projection into vector polygons with z-sorting/culling;
  a cached raster may be used for editing performance, but PDF output must
  remain vector.
- Presentation can use a fixed camera snapshot or optional live orbit without a
  companion app or WebView.
- Sampling resolution and triangle counts are bounded by the plot payload and
  renderer budget. Dense plots degrade gracefully rather than freezing.
- Undefined samples become holes, not zero values.

## Kernel boundary

The kernel returns sampled data plus suggested style defaults. Applying a
result creates a `PlotBlock` linked to the source math block. Editing the source
marks the plot stale and offers recompute; it never silently rewrites the plot.

## Persistence and archives

A new `plot` page-item kind stores the payload. When plots ship, the archive
format gains an optional plot collection and is versioned (v5), while v4 and
earlier archives remain readable without plots. Group membership reuses the
existing `groupId` metadata.

## Deferred

- symbolic 3D geometry and intersection analysis,
- animation and parameter sliders,
- exporting interactive 3D scenes,
- contour bands and advanced colormaps.


## Kernel-result plots

Math blocks with the optional on-device kernel enabled can create 2D curves or
3D surfaces through the kernel plot dialog. The request uses explicit ranges and
the shared `KernelPlotSampler`; the returned sampled data becomes a normal
linked `PlotBlock` (`sourceMathId`/`sourceRevision`) with undo/redo and existing
stale/recompute handling.
