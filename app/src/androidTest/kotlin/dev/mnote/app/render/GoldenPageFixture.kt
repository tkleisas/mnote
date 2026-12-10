package dev.mnote.app.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.ink.brush.InputToolType
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.ShapePoint
import java.io.ByteArrayOutputStream
import java.time.Instant

internal object GoldenPageFixture {
    fun page(spec: PageSpec): Page {
        val now = Instant.EPOCH
        val width = spec.widthPt
        val height = spec.heightPt
        val mathWidth = width * 0.3f
        val mathHeight = height * 0.12f
        return Page(
            id = PageId("golden-page"),
            notebookId = NotebookId("golden-notebook"),
            position = 0,
            spec = spec,
            background = PageTemplate.DOTTED,
            notes = "",
            inkStrokes = listOf(
                InkStroke(
                    id = ItemId("golden-ink"),
                    z = 1,
                    input = encodedLine(width, height),
                    brush = BrushSpec(
                        colorArgb = Color.BLUE,
                        sizePt = 4f,
                        epsilon = 0.1f
                    ),
                    createdAt = now
                )
            ),
            mathBlocks = listOf(
                MathBlock(
                    id = ItemId("golden-math"),
                    z = 3,
                    x = width * 0.58f,
                    y = height * 0.08f,
                    width = mathWidth,
                    height = mathHeight,
                    latex = "\\alpha + \\beta",
                    svg = "<svg width=\"$mathWidth\" height=\"$mathHeight\">" +
                        "<rect width=\"$mathWidth\" height=\"$mathHeight\" fill=\"#1565c0\"/></svg>",
                    svgWidth = mathWidth,
                    svgHeight = mathHeight,
                    createdAt = now
                )
            ),
            shapes = listOf(
                GeometryShape(
                    id = ItemId("golden-shape"),
                    z = 2,
                    kind = GeometryKind.RECTANGLE,
                    points = listOf(
                        ShapePoint(width * 0.08f, height * 0.12f),
                        ShapePoint(width * 0.35f, height * 0.28f)
                    ),
                    style = GeometryStyle(
                        strokeColorArgb = Color.RED,
                        strokeWidthPt = 3f
                    ),
                    createdAt = now
                ),
                GeometryShape(
                    id = ItemId("golden-label"),
                    z = 4,
                    kind = GeometryKind.LABEL,
                    points = listOf(ShapePoint(width * 0.08f, height * 0.9f)),
                    style = GeometryStyle(
                        strokeColorArgb = Color.BLACK,
                        strokeWidthPt = 2f
                    ),
                    text = "α + β",
                    createdAt = now
                )
            ),
            images = listOf(
                ImageBlock(
                    id = ItemId("golden-image"),
                    z = 0,
                    x = width * 0.4f,
                    y = height * 0.42f,
                    width = width * 0.2f,
                    height = height * 0.2f,
                    png = png(),
                    createdAt = now
                )
            )
        )
    }

    private fun encodedLine(width: Float, height: Float): ByteArray {
        val batch = MutableStrokeInputBatch()
        listOf(0.1f, 0.25f, 0.4f, 0.55f).forEachIndexed { index, fraction ->
            batch.add(
                InputToolType.STYLUS,
                width * fraction,
                height * 0.68f + index * height * 0.01f,
                index.toLong()
            )
        }
        return ByteArrayOutputStream().use { output ->
            batch.encode(output)
            output.toByteArray()
        }
    }

    fun png(): ByteArray {
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).drawColor(Color.GREEN)
            return ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
