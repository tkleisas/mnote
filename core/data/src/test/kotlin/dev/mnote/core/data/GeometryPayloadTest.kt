package dev.mnote.core.data

import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.ShapePoint
import java.time.Instant
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class GeometryPayloadTest {
    private val style = GeometryStyle(
        strokeColorArgb = 0xFF1565C0.toInt(),
        strokeWidthPt = 2.5f,
        fillColorArgb = 0x221565C0
    )

    @Test
    fun `geometry payload round-trips points style and label text`() {
        val newShape = NewGeometryShape(
            kind = GeometryKind.LABEL,
            points = listOf(ShapePoint(12.5f, 20f)),
            style = style,
            text = "A"
        )

        val decoded = GeometryPayloadCodec.decode(GeometryPayloadCodec.encode(newShape)).shape

        assertEquals(GeometryKind.LABEL, decoded.kind)
        assertEquals(newShape.points, decoded.points)
        assertEquals(style, decoded.style)
        assertEquals("A", decoded.text)
    }

    @Test
    fun `stored geometry shapes encode with the same payload`() {
        val shape = GeometryShape(
            id = ItemId("shape-1"),
            z = 3,
            kind = GeometryKind.POLYGON,
            points = listOf(
                ShapePoint(0f, 0f),
                ShapePoint(10f, 0f),
                ShapePoint(0f, 10f)
            ),
            style = style,
            createdAt = Instant.EPOCH,
            rotationDegrees = 45f
        )

        val decoded = GeometryPayloadCodec.decode(GeometryPayloadCodec.encode(shape)).shape

        assertEquals(shape.kind, decoded.kind)
        assertEquals(shape.points, decoded.points)
        assertEquals(shape.style, decoded.style)
        assertEquals(45f, decoded.rotationDegrees)
    }
}
