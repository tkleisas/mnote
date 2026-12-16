@file:Suppress("MagicNumber")

package dev.mnote.core.model

import io.kotest.assertions.throwables.shouldThrow
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PageObjectEnvelopeTest {
    private val now: Instant = Instant.parse("2026-12-16T10:00:00Z")

    @Test
    fun `bounds validate ordering and provide common geometry operations`() {
        val bounds = PageObjectBounds(10f, 20f, 50f, 60f)
        assertEquals(40f, bounds.width)
        assertEquals(40f, bounds.height)
        assertEquals(30f, bounds.centerX)
        assertEquals(40f, bounds.centerY)
        assertTrue(bounds.contains(ShapePoint(10f, 20f)))
        assertTrue(bounds.contains(ShapePoint(5f, 20f), margin = 5f))
        assertFalse(bounds.contains(ShapePoint(5f, 20f)))
        assertEquals(PageObjectBounds(15f, 25f, 55f, 65f), bounds.translated(5f, 5f))
        assertEquals(
            PageObjectBounds(0f, 10f, 50f, 60f),
            bounds.union(PageObjectBounds(0f, 10f, 20f, 30f))
        )
        assertEquals(
            listOf(
                ShapePoint(10f, 20f),
                ShapePoint(50f, 20f),
                ShapePoint(50f, 60f),
                ShapePoint(10f, 60f)
            ),
            bounds.corners()
        )
        assertEquals(ShapeBounds(10f, 20f, 50f, 60f), bounds.toShapeBounds())
        assertEquals(
            PageObjectBounds(5f, 6f, 25f, 26f),
            PageObjectBounds.fromBox(5f, 6f, 20f, 20f)
        )
        assertEquals(
            PageObjectBounds(1f, 2f, 10f, 12f),
            PageObjectBounds.fromShapeBounds(ShapeBounds(1f, 2f, 10f, 12f))
        )
        val points = listOf(ShapePoint(4f, 8f), ShapePoint(1f, 2f), ShapePoint(9f, 5f))
        assertEquals(PageObjectBounds(1f, 2f, 9f, 8f), PageObjectBounds.fromPoints(points))
        assertNull(PageObjectBounds.fromPoints(emptyList()))
        shouldThrow<IllegalArgumentException> {
            PageObjectBounds(10f, 0f, 5f, 10f)
        }
        shouldThrow<IllegalArgumentException> {
            PageObjectBounds(Float.NaN, 0f, 5f, 10f)
        }
        shouldThrow<IllegalArgumentException> {
            PageObjectBounds.fromBox(0f, 0f, -1f, 10f)
        }
    }

    @Test
    fun `transform applies local scale then rotation then translation around pivot`() {
        val transform = PageObjectTransform(
            translateX = 10f,
            translateY = 5f,
            rotationDegrees = 90f,
            scale = 2f
        )
        val point = transform.apply(ShapePoint(10f, 0f), ShapePoint(0f, 0f))
        assertEquals(10f, point.x, 0.001f)
        assertEquals(25f, point.y, 0.001f)
        val pivotPoint = transform.apply(ShapePoint(0f, 0f), ShapePoint(0f, 0f))
        assertEquals(10f, pivotPoint.x, 0.001f)
        assertEquals(5f, pivotPoint.y, 0.001f)
        assertTrue(PageObjectTransform().isIdentity)
        assertFalse(transform.isIdentity)
        shouldThrow<IllegalArgumentException> { PageObjectTransform(scale = 0f) }
        shouldThrow<IllegalArgumentException> { PageObjectTransform(rotationDegrees = Float.NaN) }
    }

    @Test
    fun `placement exposes rotated corners bounds and canonical transform`() {
        val placement = PageObjectPlacement.fromBox(0f, 0f, 40f, 20f, rotationDegrees = 90f)
        assertEquals(20f, placement.centerX)
        assertEquals(10f, placement.centerY)
        assertEquals(0f, placement.left)
        assertEquals(0f, placement.top)
        assertEquals(40f, placement.right)
        assertEquals(20f, placement.bottom)
        val bounds = placement.bounds()
        assertBounds(10f, -10f, 30f, 30f, bounds)
        val corners = placement.corners()
        assertEquals(4, corners.size)
        assertPoint(30f, -10f, corners[0])
        assertPoint(30f, 30f, corners[1])
        assertPoint(10f, 30f, corners[2])
        assertPoint(10f, -10f, corners[3])

        val transformed = placement.transformed(
            PageObjectTransform(translateX = 5f, rotationDegrees = 90f, scale = 2f),
            pivot = ShapePoint(0f, 0f)
        )
        assertEquals(-15f, transformed.centerX, 0.001f)
        assertEquals(40f, transformed.centerY, 0.001f)
        assertEquals(80f, transformed.width, 0.001f)
        assertEquals(40f, transformed.height, 0.001f)
        assertEquals(180f, transformed.rotationDegrees, 0.001f)

        val aroundOwnCenter = placement.transformed(PageObjectTransform(rotationDegrees = 270f))
        assertEquals(20f, aroundOwnCenter.centerX, 0.001f)
        assertEquals(10f, aroundOwnCenter.centerY, 0.001f)
        assertEquals(0f, aroundOwnCenter.rotationDegrees, 0.001f)
        assertEquals(
            PageObjectPlacement.fromBox(10f, 20f, 30f, 40f),
            PageObjectPlacement.fromBounds(PageObjectBounds(10f, 20f, 40f, 60f))
        )
        shouldThrow<IllegalArgumentException> {
            PageObjectPlacement(0f, 0f, -1f, 10f)
        }
    }

    @Test
    fun `provenance and payloads expose identity and derivation`() {
        val provenance = PageObjectProvenance()
        assertEquals(PageObjectDerivation.NONE, provenance.derivation)
        assertTrue(provenance.sourceIds.isEmpty())
        shouldThrow<IllegalArgumentException> {
            PageObjectProvenance(derivation = PageObjectDerivation.FORMULA_RECOGNITION)
        }

        val sample = samples()
        assertEquals(sample.ink.id, PageObjectPayload.Ink(sample.ink).id)
        assertEquals(PageObjectKind.INK, PageObjectPayload.Ink(sample.ink).kind)
        assertEquals(sample.math.id, PageObjectPayload.Math(sample.math).id)
        assertEquals(PageObjectKind.MATH, PageObjectPayload.Math(sample.math).kind)
        assertEquals(sample.image.id, PageObjectPayload.Image(sample.image).id)
        assertEquals(PageObjectKind.IMAGE, PageObjectPayload.Image(sample.image).kind)
        assertEquals(sample.shape.id, PageObjectPayload.Shape(sample.shape).id)
        assertEquals(PageObjectKind.SHAPE, PageObjectPayload.Shape(sample.shape).kind)
        assertEquals(sample.plot.id, PageObjectPayload.Plot(sample.plot).id)
        assertEquals(PageObjectKind.PLOT, PageObjectPayload.Plot(sample.plot).kind)
    }

    @Test
    fun `adapters project every object kind with bounds metadata and provenance`() {
        val sample = samples()
        val metadata = PageObjectMetadata(locked = true, hidden = true, opacity = 0.4f)
        val ink = PageObjectAdapters.envelope(
            sample.ink,
            PageObjectBounds(1f, 2f, 11f, 22f),
            metadata
        )
        assertEquals(PageObjectKind.INK, ink.kind)
        assertEquals(10f, ink.placement.width)
        assertEquals(22f, ink.bounds.bottom)
        assertEquals(metadata, ink.metadata)
        assertTrue(ink.capabilities.canMove)
        assertFalse(ink.capabilities.canEditContent)

        val math = PageObjectAdapters.envelope(sample.math, metadata)
        assertEquals(PageObjectKind.MATH, math.kind)
        assertEquals(PageObjectBounds(10f, 20f, 60f, 40f), math.bounds)
        assertEquals(sample.math.sourceIds, math.provenance.sourceIds)
        assertEquals(PageObjectDerivation.FORMULA_RECOGNITION, math.provenance.derivation)
        assertEquals("x^2", math.provenance.revision)
        assertTrue(math.capabilities.canEditContent)

        val plainMath = PageObjectAdapters.envelope(sample.math.copy(sourceIds = emptySet()))
        assertEquals(PageObjectDerivation.NONE, plainMath.provenance.derivation)
        assertTrue(plainMath.provenance.sourceIds.isEmpty())

        val kernelResult = PageObjectAdapters.envelope(
            sample.math.copy(
                sourceMathId = sample.math.id,
                sourceRevision = "x^2",
                kernelOperation = "SIMPLIFY"
            )
        )
        assertEquals(PageObjectDerivation.KERNEL_RESULT, kernelResult.provenance.derivation)
        assertEquals(setOf(sample.math.id), kernelResult.provenance.sourceIds)
        assertEquals("x^2", kernelResult.provenance.revision)

        val image = PageObjectAdapters.envelope(sample.image, metadata)
        assertEquals(PageObjectKind.IMAGE, image.kind)
        assertEquals(30f, image.placement.centerX)
        assertEquals(now, image.createdAt)

        val shape = PageObjectAdapters.envelope(sample.shape, metadata)
        assertEquals(PageObjectKind.SHAPE, shape.kind)
        assertTrue(shape.capabilities.canEditVertices)
        assertEquals(PageObjectBounds(0f, 0f, 20f, 10f), shape.bounds)

        val plot = PageObjectAdapters.envelope(sample.plot, metadata)
        assertEquals(PageObjectKind.PLOT, plot.kind)
        assertEquals(setOf(sample.math.id), plot.provenance.sourceIds)
        assertEquals(PageObjectDerivation.PLOT_FROM_FORMULA, plot.provenance.derivation)
        assertEquals("x^2", plot.provenance.revision)
        assertTrue(plot.capabilities.canEditContent)

        val plainPlot = PageObjectAdapters.envelope(sample.plot.copy(sourceMathId = null))
        assertEquals(PageObjectDerivation.NONE, plainPlot.provenance.derivation)
        assertTrue(plainPlot.provenance.sourceIds.isEmpty())
    }

    @Test
    fun `envelope transforms payloads with one canonical placement`() {
        val sample = samples()
        val transform = PageObjectTransform(translateX = 10f, translateY = 5f, rotationDegrees = 90f)
        val pivot = ShapePoint(0f, 0f)

        val math = PageObjectAdapters.envelope(sample.math)
        assertSame(math, math.transformed(PageObjectTransform()))
        val movedMath = math.transformed(transform, pivot)
        val mathPayload = (movedMath.payload as PageObjectPayload.Math).block
        assertEquals(movedMath.placement.left, mathPayload.x, 0.001f)
        assertEquals(movedMath.placement.top, mathPayload.y, 0.001f)
        assertEquals(90f, mathPayload.rotationDegrees, 0.001f)
        assertEquals(movedMath.placement.left, mathPayload.x, 0.001f)

        val image = PageObjectAdapters.envelope(sample.image)
        val movedImage = image.transformed(transform, pivot)
        val imagePayload = (movedImage.payload as PageObjectPayload.Image).block
        assertEquals(movedImage.placement.left, imagePayload.x, 0.001f)
        assertEquals(90f, imagePayload.rotationDegrees, 0.001f)

        val plot = PageObjectAdapters.envelope(sample.plot)
        val movedPlot = plot.transformed(transform, pivot)
        val plotPayload = (movedPlot.payload as PageObjectPayload.Plot).block
        assertEquals(movedPlot.placement.left, plotPayload.x, 0.001f)
        assertEquals(90f, plotPayload.rotationDegrees, 0.001f)

        val ink = PageObjectAdapters.envelope(
            sample.ink,
            PageObjectBounds(0f, 0f, 10f, 10f)
        )
        val movedInk = ink.transformed(transform, pivot)
        assertEquals(ink.payload, movedInk.payload)
        assertEquals(5f, movedInk.placement.centerX, 0.001f)
        assertEquals(10f, movedInk.placement.centerY, 0.001f)
    }

    @Test
    fun `shape transform respects box rotation and baked non-box geometry`() {
        val sample = samples()
        val identity = PageObjectTransform()
        val shape = sample.shape
        assertSame(shape, PageObjectAdapters.transformShape(shape, identity, ShapePoint(0f, 0f)))

        val boxEnvelope = PageObjectAdapters.envelope(shape)
        val boxTransform = PageObjectTransform(
            translateX = 5f,
            translateY = 5f,
            rotationDegrees = 90f,
            scale = 2f
        )
        val movedBox = boxEnvelope.transformed(boxTransform, ShapePoint(50f, 50f))
        val movedShape = (movedBox.payload as PageObjectPayload.Shape).shape
        assertEquals(90f, movedShape.rotationDegrees, 0.001f)
        assertEquals(40f, movedBox.placement.width, 0.001f)
        assertEquals(20f, movedBox.placement.height, 0.001f)
        assertEquals(movedBox.placement, PageObjectAdapters.placementForShape(movedShape))
        assertEquals(-40f, movedShape.points.first().x - movedShape.points.last().x, 0.001f)

        val polygon = shape.copy(
            id = ItemId("polygon"),
            kind = GeometryKind.POLYGON,
            points = listOf(
                ShapePoint(0f, 0f),
                ShapePoint(20f, 0f),
                ShapePoint(20f, 10f)
            )
        )
        val transformedPolygon = PageObjectAdapters.transformShape(
            polygon,
            PageObjectTransform(rotationDegrees = 90f, scale = 2f),
            ShapePoint(0f, 0f)
        )
        assertPoint(0f, 0f, transformedPolygon.points[0])
        assertPoint(0f, 40f, transformedPolygon.points[1])
        assertPoint(-20f, 40f, transformedPolygon.points[2])
        val polygonEnvelope = PageObjectAdapters.envelope(polygon)
        assertEquals(
            PageObjectAdapters.placementForShape(transformedPolygon),
            polygonEnvelope.transformed(
                PageObjectTransform(rotationDegrees = 90f, scale = 2f),
                ShapePoint(0f, 0f)
            ).placement
        )
    }

    @Test
    fun `page adapter collects all kinds with visibility and z ordering`() {
        val sample = samples()
        val page = Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = listOf(sample.ink.copy(z = 4)),
            mathBlocks = listOf(sample.math.copy(z = 2)),
            images = listOf(sample.image.copy(z = 1)),
            shapes = listOf(sample.shape.copy(z = 3)),
            plots = listOf(sample.plot.copy(z = 0)),
            hiddenInkStrokes = listOf(sample.ink.copy(id = ItemId("hidden-ink"), z = 5)),
            lockedIds = setOf(sample.math.id),
            hiddenIds = setOf(sample.image.id),
            opacities = mapOf(sample.shape.id to 0.5f)
        )

        val envelopes = PageObjectAdapters.envelopes(page) { stroke ->
            if (stroke.id == sample.ink.id) PageObjectBounds(0f, 0f, 5f, 5f) else null
        }
        assertEquals(listOf(0, 1, 2, 3, 4), envelopes.map { it.z })
        assertEquals(
            listOf(
                PageObjectKind.PLOT,
                PageObjectKind.IMAGE,
                PageObjectKind.MATH,
                PageObjectKind.SHAPE,
                PageObjectKind.INK
            ),
            envelopes.map { it.kind }
        )
        assertTrue(envelopes.first { it.id == sample.math.id }.metadata.locked)
        assertTrue(envelopes.first { it.id == sample.image.id }.metadata.hidden)
        assertEquals(0.5f, envelopes.first { it.id == sample.shape.id }.metadata.opacity)
        assertFalse(envelopes.first { it.id == sample.ink.id }.metadata.hidden)

        val withHiddenInk = PageObjectAdapters.envelopes(page) {
            PageObjectBounds(0f, 0f, 5f, 5f)
        }
        assertTrue(withHiddenInk.first { it.id == ItemId("hidden-ink") }.metadata.hidden)
        assertEquals(6, withHiddenInk.size)
        assertEquals(
            PageObjectMetadata(locked = true, hidden = true, opacity = 0.4f),
            PageObjectAdapters.metadata(
                page.copy(
                    lockedIds = setOf(sample.ink.id),
                    hiddenIds = setOf(sample.ink.id),
                    opacities = mapOf(sample.ink.id to 0.4f)
                ),
                sample.ink.id
            )
        )
    }

    @Test
    fun `envelope rejects invalid identity and placement mismatches`() {
        val math = PageObjectAdapters.envelope(samples().math)
        shouldThrow<IllegalArgumentException> {
            math.copy(z = -1)
        }
        shouldThrow<IllegalArgumentException> {
            math.copy(id = ItemId("other"))
        }
        shouldThrow<IllegalArgumentException> {
            math.copy(kind = PageObjectKind.IMAGE)
        }
    }

    private fun assertBounds(left: Float, top: Float, right: Float, bottom: Float, actual: PageObjectBounds) {
        assertEquals(left, actual.left, 0.001f)
        assertEquals(top, actual.top, 0.001f)
        assertEquals(right, actual.right, 0.001f)
        assertEquals(bottom, actual.bottom, 0.001f)
    }

    private fun assertPoint(x: Float, y: Float, point: ShapePoint) {
        assertEquals(x, point.x, 0.001f)
        assertEquals(y, point.y, 0.001f)
    }

    @Suppress("LongMethod")
    private fun samples(): Samples {
        val source = ItemId("source")
        val ink = InkStroke(
            id = ItemId("ink"),
            z = 0,
            input = byteArrayOf(1, 2, 3),
            brush = BrushSpec(),
            createdAt = now
        )
        val math = MathBlock(
            id = ItemId("math"),
            z = 1,
            x = 10f,
            y = 20f,
            width = 50f,
            height = 20f,
            latex = "x^2",
            svg = "<svg/>",
            svgWidth = 50f,
            svgHeight = 20f,
            createdAt = now,
            sourceIds = setOf(source)
        )
        val image = ImageBlock(
            id = ItemId("image"),
            z = 2,
            x = 20f,
            y = 30f,
            width = 20f,
            height = 10f,
            png = byteArrayOf(1),
            createdAt = now
        )
        val shape = GeometryShape(
            id = ItemId("shape"),
            z = 3,
            kind = GeometryKind.RECTANGLE,
            points = listOf(ShapePoint(0f, 0f), ShapePoint(20f, 10f)),
            style = GeometryStyle(0xFF000000.toInt(), 2f),
            createdAt = now
        )
        val plot = PlotBlock(
            id = ItemId("plot"),
            z = 4,
            x = 30f,
            y = 40f,
            width = 60f,
            height = 40f,
            spec = PlotSpec.Curve2D(
                expressionLatex = "x^2",
                xMin = 0.0,
                xMax = 1.0,
                series = listOf(
                    PlotCurve2D(
                        "x^2",
                        listOf(PlotPoint2D(0.0, 0.0), PlotPoint2D(1.0, 1.0))
                    )
                )
            ),
            style = PlotStyle(),
            createdAt = now,
            sourceMathId = math.id,
            sourceRevision = "x^2"
        )
        return Samples(ink, math, image, shape, plot)
    }

    private data class Samples(
        val ink: InkStroke,
        val math: MathBlock,
        val image: ImageBlock,
        val shape: GeometryShape,
        val plot: PlotBlock
    )
}
