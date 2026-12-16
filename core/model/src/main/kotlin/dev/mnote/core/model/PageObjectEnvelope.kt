@file:Suppress("MagicNumber")

package dev.mnote.core.model

import java.time.Instant
import kotlin.math.cos
import kotlin.math.sin

enum class PageObjectKind { INK, MATH, IMAGE, SHAPE, PLOT }

enum class PageObjectDerivation { NONE, FORMULA_RECOGNITION, PLOT_FROM_FORMULA, KERNEL_RESULT }

data class PageObjectBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    init {
        require(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite()) {
            "Page object bounds must be finite"
        }
        require(right >= left && bottom >= top) {
            "Page object bounds must be ordered"
        }
    }

    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun contains(point: ShapePoint, margin: Float = 0f): Boolean =
        point.x >= left - margin && point.x <= right + margin &&
            point.y >= top - margin && point.y <= bottom + margin

    fun translated(dx: Float, dy: Float): PageObjectBounds =
        PageObjectBounds(left + dx, top + dy, right + dx, bottom + dy)

    fun union(other: PageObjectBounds): PageObjectBounds = PageObjectBounds(
        left = minOf(left, other.left),
        top = minOf(top, other.top),
        right = maxOf(right, other.right),
        bottom = maxOf(bottom, other.bottom)
    )

    fun corners(): List<ShapePoint> = listOf(
        ShapePoint(left, top),
        ShapePoint(right, top),
        ShapePoint(right, bottom),
        ShapePoint(left, bottom)
    )

    fun toShapeBounds(): ShapeBounds = ShapeBounds(left, top, right, bottom)

    companion object {
        fun fromBox(x: Float, y: Float, width: Float, height: Float): PageObjectBounds {
            require(x.isFinite() && y.isFinite()) { "Page object origin must be finite" }
            require(width.isFinite() && height.isFinite() && width >= 0f && height >= 0f) {
                "Page object size must be finite and non-negative"
            }
            return PageObjectBounds(x, y, x + width, y + height)
        }

        fun fromPoints(points: Iterable<ShapePoint>): PageObjectBounds? {
            val values = points.toList()
            if (values.isEmpty()) return null
            return PageObjectBounds(
                left = values.minOf { it.x },
                top = values.minOf { it.y },
                right = values.maxOf { it.x },
                bottom = values.maxOf { it.y }
            )
        }

        fun fromShapeBounds(bounds: ShapeBounds): PageObjectBounds =
            PageObjectBounds(bounds.left, bounds.top, bounds.right, bounds.bottom)
    }
}

/**
 * Canonical page-space transform: local scale, rotation around [pivot], then
 * translation. The ordering is shared by envelope payloads, hit-testing, and
 * source-ink transforms.
 */
data class PageObjectTransform(
    val translateX: Float = 0f,
    val translateY: Float = 0f,
    val rotationDegrees: Float = 0f,
    val scale: Float = 1f
) {
    init {
        require(
            translateX.isFinite() && translateY.isFinite() &&
                rotationDegrees.isFinite() && scale.isFinite()
        ) { "Page object transform must be finite" }
        require(scale > 0f) { "Page object transform scale must be positive" }
    }

    val isIdentity: Boolean
        get() = translateX == 0f && translateY == 0f &&
            rotationDegrees == 0f && scale == 1f

    fun apply(point: ShapePoint, pivot: ShapePoint): ShapePoint {
        val radians = Math.toRadians(rotationDegrees.toDouble())
        val cosValue = cos(radians).toFloat()
        val sinValue = sin(radians).toFloat()
        val localX = (point.x - pivot.x) * scale
        val localY = (point.y - pivot.y) * scale
        return ShapePoint(
            x = pivot.x + localX * cosValue - localY * sinValue + translateX,
            y = pivot.y + localX * sinValue + localY * cosValue + translateY
        )
    }
}

data class PageObjectPlacement(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val rotationDegrees: Float = 0f
) {
    init {
        require(centerX.isFinite() && centerY.isFinite()) {
            "Page object center must be finite"
        }
        require(width.isFinite() && height.isFinite() && width >= 0f && height >= 0f) {
            "Page object placement size must be finite and non-negative"
        }
        require(rotationDegrees.isFinite()) { "Page object rotation must be finite" }
    }

    val left: Float get() = centerX - width / 2f
    val top: Float get() = centerY - height / 2f
    val right: Float get() = centerX + width / 2f
    val bottom: Float get() = centerY + height / 2f

    fun corners(): List<ShapePoint> {
        val radians = Math.toRadians(rotationDegrees.toDouble())
        val cosValue = cos(radians).toFloat()
        val sinValue = sin(radians).toFloat()
        val halfWidth = width / 2f
        val halfHeight = height / 2f
        return listOf(
            localCorner(-halfWidth, -halfHeight, cosValue, sinValue),
            localCorner(halfWidth, -halfHeight, cosValue, sinValue),
            localCorner(halfWidth, halfHeight, cosValue, sinValue),
            localCorner(-halfWidth, halfHeight, cosValue, sinValue)
        )
    }

    fun bounds(): PageObjectBounds = PageObjectBounds.fromPoints(corners())
        ?: PageObjectBounds(centerX, centerY, centerX, centerY)

    fun transformed(
        transform: PageObjectTransform,
        pivot: ShapePoint = ShapePoint(centerX, centerY)
    ): PageObjectPlacement {
        val center = transform.apply(ShapePoint(centerX, centerY), pivot)
        return PageObjectPlacement(
            centerX = center.x,
            centerY = center.y,
            width = width * transform.scale,
            height = height * transform.scale,
            rotationDegrees = normalizePageRotation(rotationDegrees + transform.rotationDegrees)
        )
    }

    private fun localCorner(localX: Float, localY: Float, cosValue: Float, sinValue: Float): ShapePoint = ShapePoint(
        x = centerX + localX * cosValue - localY * sinValue,
        y = centerY + localX * sinValue + localY * cosValue
    )

    companion object {
        fun fromBox(x: Float, y: Float, width: Float, height: Float, rotationDegrees: Float = 0f): PageObjectPlacement =
            PageObjectPlacement(
                centerX = x + width / 2f,
                centerY = y + height / 2f,
                width = width,
                height = height,
                rotationDegrees = rotationDegrees
            )

        fun fromBounds(bounds: PageObjectBounds, rotationDegrees: Float = 0f): PageObjectPlacement =
            PageObjectPlacement(
                centerX = bounds.centerX,
                centerY = bounds.centerY,
                width = bounds.width,
                height = bounds.height,
                rotationDegrees = rotationDegrees
            )
    }
}

data class PageObjectProvenance(
    val sourceIds: Set<ItemId> = emptySet(),
    val derivation: PageObjectDerivation = PageObjectDerivation.NONE,
    val revision: String? = null
) {
    init {
        require(derivation == PageObjectDerivation.NONE || sourceIds.isNotEmpty()) {
            "Derived page objects must retain their source ids"
        }
    }
}

data class PageObjectCapabilities(
    val canMove: Boolean = true,
    val canResize: Boolean = true,
    val canRotate: Boolean = true,
    val canDuplicate: Boolean = true,
    val canDelete: Boolean = true,
    val canLock: Boolean = true,
    val canHide: Boolean = true,
    val canSetOpacity: Boolean = true,
    val canEditContent: Boolean = false,
    val canEditVertices: Boolean = false
)

sealed interface PageObjectPayload {
    val id: ItemId
    val kind: PageObjectKind

    data class Ink(val stroke: InkStroke) : PageObjectPayload {
        override val id: ItemId get() = stroke.id
        override val kind: PageObjectKind get() = PageObjectKind.INK
    }

    data class Math(val block: MathBlock) : PageObjectPayload {
        override val id: ItemId get() = block.id
        override val kind: PageObjectKind get() = PageObjectKind.MATH
    }

    data class Image(val block: ImageBlock) : PageObjectPayload {
        override val id: ItemId get() = block.id
        override val kind: PageObjectKind get() = PageObjectKind.IMAGE
    }

    data class Shape(val shape: GeometryShape) : PageObjectPayload {
        override val id: ItemId get() = shape.id
        override val kind: PageObjectKind get() = PageObjectKind.SHAPE
    }

    data class Plot(val block: PlotBlock) : PageObjectPayload {
        override val id: ItemId get() = block.id
        override val kind: PageObjectKind get() = PageObjectKind.PLOT
    }
}

data class PageObjectEnvelope(
    val id: ItemId,
    val kind: PageObjectKind,
    val z: Int,
    val placement: PageObjectPlacement,
    val metadata: PageObjectMetadata = PageObjectMetadata(),
    val provenance: PageObjectProvenance = PageObjectProvenance(),
    val capabilities: PageObjectCapabilities = PageObjectCapabilities(),
    val createdAt: Instant,
    val payload: PageObjectPayload
) {
    init {
        require(z >= 0) { "Page object z-index must not be negative" }
        require(id == payload.id && kind == payload.kind) {
            "Page object envelope identity must match its payload"
        }
    }

    val bounds: PageObjectBounds get() = placement.bounds()

    fun transformed(
        transform: PageObjectTransform,
        pivot: ShapePoint = ShapePoint(placement.centerX, placement.centerY)
    ): PageObjectEnvelope {
        if (transform.isIdentity) return this
        return when (val value = payload) {
            is PageObjectPayload.Math -> {
                val next = placement.transformed(transform, pivot)
                copy(
                    placement = next,
                    payload = PageObjectPayload.Math(value.block.withPlacement(next))
                )
            }

            is PageObjectPayload.Image -> {
                val next = placement.transformed(transform, pivot)
                copy(
                    placement = next,
                    payload = PageObjectPayload.Image(value.block.withPlacement(next))
                )
            }

            is PageObjectPayload.Plot -> {
                val next = placement.transformed(transform, pivot)
                copy(
                    placement = next,
                    payload = PageObjectPayload.Plot(value.block.withPlacement(next))
                )
            }

            is PageObjectPayload.Shape -> {
                val shape = PageObjectAdapters.transformShape(value.shape, transform, pivot)
                copy(
                    placement = PageObjectAdapters.placementForShape(shape),
                    payload = PageObjectPayload.Shape(shape)
                )
            }

            is PageObjectPayload.Ink -> copy(
                placement = placement.transformed(transform, pivot)
            )
        }
    }
}

@Suppress("TooManyFunctions")
object PageObjectAdapters {
    private val InkCapabilities = PageObjectCapabilities()
    private val MathCapabilities = PageObjectCapabilities(canEditContent = true)
    private val ImageCapabilities = PageObjectCapabilities()
    private val ShapeCapabilities = PageObjectCapabilities(canEditVertices = true)
    private val PlotCapabilities = PageObjectCapabilities(canEditContent = true)

    fun metadata(page: Page, id: ItemId): PageObjectMetadata = PageObjectMetadata(
        locked = id in page.lockedIds,
        hidden = id in page.hiddenIds,
        opacity = page.opacities[id] ?: 1f
    )

    fun envelope(
        stroke: InkStroke,
        bounds: PageObjectBounds,
        metadata: PageObjectMetadata = PageObjectMetadata()
    ): PageObjectEnvelope = PageObjectEnvelope(
        id = stroke.id,
        kind = PageObjectKind.INK,
        z = stroke.z,
        placement = PageObjectPlacement.fromBounds(bounds),
        metadata = metadata,
        capabilities = InkCapabilities,
        createdAt = stroke.createdAt,
        payload = PageObjectPayload.Ink(stroke)
    )

    fun envelope(block: MathBlock, metadata: PageObjectMetadata = PageObjectMetadata()): PageObjectEnvelope =
        PageObjectEnvelope(
            id = block.id,
            kind = PageObjectKind.MATH,
            z = block.z,
            placement = PageObjectPlacement.fromBox(
                block.x,
                block.y,
                block.width,
                block.height,
                block.rotationDegrees
            ),
            metadata = metadata,
            provenance = when {
                block.sourceMathId != null -> PageObjectProvenance(
                    sourceIds = setOf(block.sourceMathId),
                    derivation = PageObjectDerivation.KERNEL_RESULT,
                    revision = block.sourceRevision
                )

                block.sourceIds.isEmpty() -> PageObjectProvenance(revision = block.latex)

                else -> PageObjectProvenance(
                    sourceIds = block.sourceIds,
                    derivation = PageObjectDerivation.FORMULA_RECOGNITION,
                    revision = block.latex
                )
            },
            capabilities = MathCapabilities,
            createdAt = block.createdAt,
            payload = PageObjectPayload.Math(block)
        )

    fun envelope(block: ImageBlock, metadata: PageObjectMetadata = PageObjectMetadata()): PageObjectEnvelope =
        PageObjectEnvelope(
            id = block.id,
            kind = PageObjectKind.IMAGE,
            z = block.z,
            placement = PageObjectPlacement.fromBox(
                block.x,
                block.y,
                block.width,
                block.height,
                block.rotationDegrees
            ),
            metadata = metadata,
            capabilities = ImageCapabilities,
            createdAt = block.createdAt,
            payload = PageObjectPayload.Image(block)
        )

    fun envelope(shape: GeometryShape, metadata: PageObjectMetadata = PageObjectMetadata()): PageObjectEnvelope =
        PageObjectEnvelope(
            id = shape.id,
            kind = PageObjectKind.SHAPE,
            z = shape.z,
            placement = placementForShape(shape),
            metadata = metadata,
            capabilities = ShapeCapabilities,
            createdAt = shape.createdAt,
            payload = PageObjectPayload.Shape(shape)
        )

    fun envelope(block: PlotBlock, metadata: PageObjectMetadata = PageObjectMetadata()): PageObjectEnvelope =
        PageObjectEnvelope(
            id = block.id,
            kind = PageObjectKind.PLOT,
            z = block.z,
            placement = PageObjectPlacement.fromBox(
                block.x,
                block.y,
                block.width,
                block.height,
                block.rotationDegrees
            ),
            metadata = metadata,
            provenance = block.sourceMathId?.let { sourceId ->
                PageObjectProvenance(
                    sourceIds = setOf(sourceId),
                    derivation = PageObjectDerivation.PLOT_FROM_FORMULA,
                    revision = block.sourceRevision
                )
            } ?: PageObjectProvenance(),
            capabilities = PlotCapabilities,
            createdAt = block.createdAt,
            payload = PageObjectPayload.Plot(block)
        )

    fun envelopes(page: Page, inkBounds: (InkStroke) -> PageObjectBounds?): List<PageObjectEnvelope> = buildList {
        page.inkStrokes.forEach { stroke ->
            inkBounds(stroke)?.let { bounds ->
                add(envelope(stroke, bounds, metadata(page, stroke.id)))
            }
        }
        page.hiddenInkStrokes.forEach { stroke ->
            inkBounds(stroke)?.let { bounds ->
                add(
                    envelope(
                        stroke,
                        bounds,
                        metadata(page, stroke.id).copy(hidden = true)
                    )
                )
            }
        }
        page.mathBlocks.forEach { add(envelope(it, metadata(page, it.id))) }
        page.images.forEach { add(envelope(it, metadata(page, it.id))) }
        page.shapes.forEach { add(envelope(it, metadata(page, it.id))) }
        page.plots.forEach { add(envelope(it, metadata(page, it.id))) }
    }.sortedBy { it.z }

    fun placementForShape(shape: GeometryShape): PageObjectPlacement =
        if (shape.kind == GeometryKind.RECTANGLE || shape.kind == GeometryKind.ELLIPSE) {
            val local = GeometryMath.bounds(shape.kind, shape.points, shape.text, rotationDegrees = 0f)
            PageObjectPlacement(
                centerX = local.centerX,
                centerY = local.centerY,
                width = local.width,
                height = local.height,
                rotationDegrees = shape.rotationDegrees
            )
        } else {
            PageObjectPlacement.fromBounds(
                PageObjectBounds.fromShapeBounds(GeometryMath.bounds(shape))
            )
        }

    @Suppress("ReturnCount")
    fun transformShape(shape: GeometryShape, transform: PageObjectTransform, pivot: ShapePoint): GeometryShape {
        if (transform.isIdentity) return shape
        if (shape.kind != GeometryKind.RECTANGLE && shape.kind != GeometryKind.ELLIPSE) {
            return shape.copy(points = shape.points.map { transform.apply(it, pivot) })
        }
        val local = GeometryMath.bounds(shape.kind, shape.points, shape.text, rotationDegrees = 0f)
        val oldCenter = ShapePoint(local.centerX, local.centerY)
        val newCenter = transform.apply(oldCenter, pivot)
        val deltaX = newCenter.x - oldCenter.x
        val deltaY = newCenter.y - oldCenter.y
        return shape.copy(
            points = shape.points.map { point ->
                ShapePoint(
                    x = oldCenter.x + (point.x - oldCenter.x) * transform.scale + deltaX,
                    y = oldCenter.y + (point.y - oldCenter.y) * transform.scale + deltaY
                )
            },
            rotationDegrees = normalizePageRotation(
                shape.rotationDegrees + transform.rotationDegrees
            )
        )
    }
}

private fun MathBlock.withPlacement(placement: PageObjectPlacement): MathBlock = copy(
    x = placement.left,
    y = placement.top,
    width = placement.width,
    height = placement.height,
    rotationDegrees = placement.rotationDegrees
)

private fun ImageBlock.withPlacement(placement: PageObjectPlacement): ImageBlock = copy(
    x = placement.left,
    y = placement.top,
    width = placement.width,
    height = placement.height,
    rotationDegrees = placement.rotationDegrees
)

private fun PlotBlock.withPlacement(placement: PageObjectPlacement): PlotBlock = copy(
    x = placement.left,
    y = placement.top,
    width = placement.width,
    height = placement.height,
    rotationDegrees = placement.rotationDegrees
)

internal fun normalizePageRotation(degrees: Float): Float {
    var value = degrees % 360f
    if (value < 0f) value += 360f
    return value
}
