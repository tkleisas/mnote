package dev.mnote.app.ui.editor.ink

import androidx.ink.brush.InputToolType
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.StrokeInputBatch
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class InkTransformTest {
    @Test
    fun rotationTurnsPointsAroundTheSelectionCenter() {
        val batch = MutableStrokeInputBatch()
        batch.add(InputToolType.STYLUS, 10f, 0f, 0L)
        batch.add(InputToolType.STYLUS, 20f, 0f, 1L)
        val output = ByteArrayOutputStream()
        batch.encode(output)

        val rotated = rotateEncodedInput(output.toByteArray(), 0f, 0f, 90f)
        requireNotNull(rotated)
        val decoded = StrokeInputBatch.decode(ByteArrayInputStream(rotated))

        assertEquals(0f, decoded[0].x, 0.01f)
        assertEquals(10f, decoded[0].y, 0.01f)
        assertEquals(0f, decoded[1].x, 0.01f)
        assertEquals(20f, decoded[1].y, 0.01f)
    }
}
