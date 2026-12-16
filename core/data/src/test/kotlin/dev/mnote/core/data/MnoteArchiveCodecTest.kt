package dev.mnote.core.data

import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.ShapePoint
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

class MnoteArchiveCodecTest {
    private val now = Instant.parse("2026-12-09T18:00:00Z")

    @Suppress("LongMethod")
    private fun archive(): NotebookArchive {
        val notebook = Notebook(
            id = NotebookId("notebook-1"),
            title = "Geometry",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.DOTTED,
            createdAt = now,
            updatedAt = now
        )
        val ink = InkStroke(
            id = ItemId("ink-1"),
            z = 0,
            input = byteArrayOf(1, 2, 3),
            brush = BrushSpec(colorArgb = 0xFF1565C0.toInt(), sizePt = 2.5f),
            createdAt = now
        )
        val math = MathBlock(
            id = ItemId("math-1"),
            z = 1,
            x = 10f,
            y = 20f,
            width = 120f,
            height = 60f,
            latex = "x^2",
            svg = "<svg width=\"120\" height=\"60\"></svg>",
            svgWidth = 120f,
            svgHeight = 60f,
            createdAt = now
        )
        val shape = GeometryShape(
            id = ItemId("shape-1"),
            z = 2,
            kind = GeometryKind.RECTANGLE,
            points = listOf(ShapePoint(10f, 10f), ShapePoint(90f, 60f)),
            style = GeometryStyle(
                strokeColorArgb = 0xFF1A1A1A.toInt(),
                strokeWidthPt = 2f,
                fillColorArgb = 0x221A1A1A
            ),
            createdAt = now,
            rotationDegrees = 30f
        )
        val image = ImageBlock(
            id = ItemId("image-1"),
            z = 3,
            x = 0f,
            y = 0f,
            width = 120f,
            height = 60f,
            png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47),
            createdAt = now,
            rotationDegrees = 15f
        )
        val plot = dev.mnote.core.model.PlotBlock(
            id = ItemId("plot-1"),
            z = 4,
            x = 10f,
            y = 20f,
            width = 180f,
            height = 100f,
            spec = dev.mnote.core.model.PlotSpec.Curve2D(
                expressionLatex = "x^2",
                xMin = 0.0,
                xMax = 2.0,
                series = listOf(
                    dev.mnote.core.model.PlotCurve2D(
                        label = "x^2",
                        points = listOf(
                            dev.mnote.core.model.PlotPoint2D(0.0, 0.0),
                            dev.mnote.core.model.PlotPoint2D(2.0, 4.0)
                        )
                    )
                )
            ),
            style = dev.mnote.core.model.PlotStyle(title = "Parabola"),
            createdAt = now
        )
        val page = Page(
            id = PageId("page-1"),
            notebookId = notebook.id,
            position = 0,
            spec = notebook.pageSpec,
            background = PageTemplate.GRID,
            notes = "Speaker notes",
            inkStrokes = listOf(ink),
            mathBlocks = listOf(math),
            shapes = listOf(shape),
            images = listOf(image),
            plots = listOf(plot),
            groupIds = mapOf(ink.id to "group-1", image.id to "group-1"),
            lockedIds = setOf(ink.id),
            hiddenIds = setOf(math.id),
            opacities = mapOf(image.id to 0.5f)
        )
        return NotebookArchive(notebook, listOf(page))
    }

    @Test
    fun `archive round-trips notebook pages and all item kinds`() {
        val encoded = MnoteArchiveCodec.encode(archive(), exportedAt = now)
        val decoded = MnoteArchiveCodec.decode(encoded)

        assertEquals("notebook-1", decoded.notebook.id.value)
        assertEquals("Geometry", decoded.notebook.title)
        assertEquals(PageSpec.A4_PORTRAIT, decoded.notebook.pageSpec)
        assertEquals(1, decoded.pages.size)
        val page = decoded.pages.single()
        assertEquals(PageTemplate.GRID, page.background)
        assertEquals("Speaker notes", page.notes)
        assertEquals("ink-1", page.inkStrokes.single().id.value)
        assertEquals(0xFF1565C0.toInt(), page.inkStrokes.single().brush.colorArgb)
        assertEquals("x^2", page.mathBlocks.single().latex)
        assertEquals(GeometryKind.RECTANGLE, page.shapes.single().kind)
        assertEquals(0x221A1A1A, page.shapes.single().style.fillColorArgb)
        assertEquals(90f, page.shapes.single().points.last().x)
        assertEquals(30f, page.shapes.single().rotationDegrees)
        assertEquals("image-1", page.images.single().id.value)
        assertEquals(120f, page.images.single().width)
        assertEquals(15f, page.images.single().rotationDegrees)
        assertEquals("group-1", page.groupIds[ItemId("ink-1")])
        assertEquals("group-1", page.groupIds[ItemId("image-1")])
        assertEquals(setOf(ItemId("ink-1")), page.lockedIds)
        assertEquals(setOf(ItemId("math-1")), page.hiddenIds)
        assertEquals(0.5f, page.opacities[ItemId("image-1")])
        assertEquals("x^2", page.plots.single().spec.expressionLatex)
        assertEquals("Parabola", page.plots.single().style.title)
    }

    @Test
    fun `archive stores images as binary assets instead of base64`() {
        val encoded = MnoteArchiveCodec.encode(archive(), exportedAt = now)
        val entries = unzip(encoded)
        val assetNames = entries.keys.filter { it.startsWith("assets/") }

        assertEquals(1, assetNames.size)
        assertTrue(assetNames.single().matches(Regex("^assets/[0-9a-f]{64}\\.png$")))
        assertContentEquals(
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47),
            entries.getValue(assetNames.single())
        )
        val pageJson = entries.getValue("pages/000000.json").toString(Charsets.UTF_8)
        assertFalse(pageJson.contains("\"png\""))
        assertTrue(pageJson.contains("\"asset\""))
        assertTrue(
            entries.getValue("manifest.json").toString(Charsets.UTF_8).contains("\"version\":6")
        )

        val decoded = MnoteArchiveCodec.decodeFrom(ByteArrayInputStream(encoded))
        assertContentEquals(
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47),
            decoded.pages.single().images.single().png
        )
    }

    @Test
    fun `duplicate image bytes share one archive asset`() {
        val source = archive()
        val page = source.pages.single()
        val image = page.images.single()
        val duplicated = source.copy(
            pages = listOf(
                page.copy(
                    images = listOf(
                        image,
                        image.copy(id = ItemId("image-2"), z = 4)
                    )
                )
            )
        )

        val entries = unzip(MnoteArchiveCodec.encode(duplicated, exportedAt = now))

        assertEquals(1, entries.keys.count { it.startsWith("assets/") })
    }

    @Test
    fun `legacy version 1 archive still decodes array-encoded images`() {
        val legacyNotebook = """
            {
              "format":"mnote",
              "version":1,
              "notebook":{
                "id":"notebook-1",
                "title":"Legacy",
                "widthPt":595.0,
                "heightPt":842.0,
                "template":"DOTTED",
                "createdAt":"$now",
                "updatedAt":"$now"
              },
              "pages":[{
                "id":"page-1",
                "position":0,
                "widthPt":595.0,
                "heightPt":842.0,
                "background":"DOTTED",
                "notes":"",
                "ink":[],
                "math":[],
                "shapes":[],
                "images":[{
                  "id":"image-1",
                  "z":0,
                  "x":0.0,
                  "y":0.0,
                  "width":10.0,
                  "height":10.0,
                  "png":[-119,80,78,71],
                  "createdAt":"$now"
                }]
              }]
            }
        """.trimIndent()
        val bytes = zip(
            "manifest.json" to """
                {"format":"mnote","version":1,"exportedAt":"$now","notebookTitle":"Legacy","pageCount":1}
            """.trimIndent(),
            "notebook.json" to legacyNotebook
        )

        val decoded = MnoteArchiveCodec.decode(bytes)

        assertEquals("Legacy", decoded.notebook.title)
        assertContentEquals(
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47),
            decoded.pages.single().images.single().png
        )
    }

    @Test
    fun `archive with no notebook entry is rejected`() {
        val bytes = zip(
            "manifest.json" to """
                {"format":"mnote","version":1,"exportedAt":"$now","notebookTitle":"x","pageCount":1}
            """.trimIndent()
        )

        val error = assertFailsWith<IllegalStateException> {
            MnoteArchiveCodec.decode(bytes)
        }
        assertTrue(error.message.orEmpty().contains("notebook.json"))
    }

    @Test
    fun `archive with an unsupported version is rejected`() {
        val bytes = zip(
            "manifest.json" to """
                {"format":"mnote","version":99,"exportedAt":"$now","notebookTitle":"x","pageCount":1}
            """.trimIndent()
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(bytes)
        }
    }

    @Test
    fun `archive with an unsupported format is rejected`() {
        val bytes = zip(
            "manifest.json" to """
                {"format":"other","version":1,"exportedAt":"$now","notebookTitle":"x","pageCount":1}
            """.trimIndent()
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(bytes)
        }
    }

    @Test
    fun `non-zip input is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(byteArrayOf(1, 2, 3))
        }
    }

    @Test
    fun `unexpected archive entry is rejected`() {
        val bytes = zip(
            "manifest.json" to "{}",
            "extra.txt" to "not part of the format"
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(bytes)
        }
    }

    @Test
    fun `archive entry expansion limit is enforced`() {
        val bytes = zip(
            "manifest.json" to "1234567890",
            "notebook.json" to "{}"
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(
                bytes,
                MnoteArchiveCodec.ArchiveLimits(maxMetadataEntryBytes = 4)
            )
        }
    }

    @Test
    fun `archive total expansion limit is enforced`() {
        val bytes = zip(
            "manifest.json" to "1234",
            "notebook.json" to "5678"
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(
                bytes,
                MnoteArchiveCodec.ArchiveLimits(
                    maxEntryBytes = 100,
                    maxTotalUncompressedBytes = 7
                )
            )
        }
    }

    @Test
    fun `streaming writer and reader round trip pages`() = runBlocking {
        val source = archive()
        val secondPage = source.pages.single().copy(
            id = PageId("page-2"),
            position = 1,
            notes = "Second"
        )
        val output = ByteArrayOutputStream()
        MnoteArchiveCodec.encodeToStreaming(
            notebook = source.notebook,
            pageCount = 2,
            pageProvider = { index -> if (index == 0) source.pages.single() else secondPage },
            output = output,
            exportedAt = now
        )

        val reader = MnoteArchiveCodec.open(
            ByteArrayInputStream(output.toByteArray()),
            createTempDirectory().toFile()
        )
        reader.use {
            assertEquals(2, it.pageCount)
            assertEquals("page-1", it.readNextPage()?.id?.value)
            assertEquals("page-2", it.readNextPage()?.id?.value)
            assertEquals(null, it.readNextPage())
        }
    }

    @Test
    fun `archive preserves hidden source ink and math provenance`() {
        val source = archive()
        val page = source.pages.single()
        val hidden = page.inkStrokes.single().copy(id = ItemId("hidden-ink"))
        val math = page.mathBlocks.single().copy(
            id = ItemId("derived-math"),
            sourceIds = setOf(hidden.id),
            rotationDegrees = 30f,
            sourceMathId = ItemId("source-math"),
            sourceRevision = "x^2-1",
            kernelOperation = "FACTOR"
        )
        val withSource = source.copy(
            pages = listOf(
                page.copy(
                    inkStrokes = emptyList(),
                    hiddenInkStrokes = listOf(hidden),
                    mathBlocks = listOf(math),
                    shapes = emptyList(),
                    images = emptyList()
                )
            )
        )

        val decoded = MnoteArchiveCodec.decode(
            MnoteArchiveCodec.encode(withSource, exportedAt = now)
        )

        val importedPage = decoded.pages.single()
        assertEquals(listOf(hidden.id), importedPage.hiddenInkStrokes.map { it.id })
        assertEquals(emptyList(), importedPage.inkStrokes)
        assertEquals(setOf(hidden.id), importedPage.mathBlocks.single().sourceIds)
        assertEquals(30f, importedPage.mathBlocks.single().rotationDegrees)
        assertEquals(ItemId("source-math"), importedPage.mathBlocks.single().sourceMathId)
        assertEquals("x^2-1", importedPage.mathBlocks.single().sourceRevision)
        assertEquals("FACTOR", importedPage.mathBlocks.single().kernelOperation)
    }

    @Test
    fun `missing referenced image asset is rejected`() {
        val encoded = MnoteArchiveCodec.encode(archive(), exportedAt = now)
        val entries = unzip(encoded)
        val assetName = entries.keys.first { it.startsWith("assets/") }
        val bytes = zipBytes(
            "manifest.json" to entries.getValue("manifest.json"),
            "notebook.json" to entries.getValue("notebook.json"),
            "pages/000000.json" to entries.getValue("pages/000000.json")
        )

        val error = assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(bytes)
        }
        assertTrue(error.message.orEmpty().contains(assetName))
    }

    @Test
    fun `duplicate manifest notebook and asset entries are rejected`() {
        val encoded = MnoteArchiveCodec.encode(archive(), exportedAt = now)
        val entries = unzip(encoded)
        val assetName = entries.keys.first { it.startsWith("assets/") }
        val manifest = entries.getValue("manifest.json")
        val notebook = entries.getValue("notebook.json")
        val page = entries.getValue("pages/000000.json")
        val asset = entries.getValue(assetName)

        val duplicateManifest = rawZip(
            "manifest.json" to manifest,
            "manifest.json" to manifest,
            "notebook.json" to notebook,
            assetName to asset,
            "pages/000000.json" to page
        )
        val duplicateNotebook = rawZip(
            "manifest.json" to manifest,
            "notebook.json" to notebook,
            "notebook.json" to notebook,
            assetName to asset,
            "pages/000000.json" to page
        )
        val duplicateAsset = rawZip(
            "manifest.json" to manifest,
            "notebook.json" to notebook,
            assetName to asset,
            assetName to asset,
            "pages/000000.json" to page
        )

        listOf(duplicateManifest, duplicateNotebook, duplicateAsset).forEach { bytes ->
            assertFailsWith<IllegalArgumentException> {
                MnoteArchiveCodec.decode(bytes)
            }
        }
    }

    @Test
    fun `asset count limit is enforced`() {
        val encoded = MnoteArchiveCodec.encode(archive(), exportedAt = now)
        val entries = unzip(encoded)
        val assetName = entries.keys.first { it.startsWith("assets/") }
        val extraAsset = "assets/" + "b".repeat(64) + ".png"
        val bytes = zipBytes(
            "manifest.json" to entries.getValue("manifest.json"),
            "notebook.json" to entries.getValue("notebook.json"),
            assetName to entries.getValue(assetName),
            extraAsset to byteArrayOf(1, 2, 3),
            "pages/000000.json" to entries.getValue("pages/000000.json")
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(
                bytes,
                MnoteArchiveCodec.ArchiveLimits(maxAssetCount = 1)
            )
        }
    }

    @Test
    fun `compressed and expanded size boundaries are exact`() {
        val encoded = MnoteArchiveCodec.encode(archive(), exportedAt = now)
        val expanded = unzip(encoded).values.sumOf { it.size.toLong() }

        MnoteArchiveCodec.decode(
            encoded,
            MnoteArchiveCodec.ArchiveLimits(
                maxArchiveBytes = encoded.size.toLong(),
                maxTotalUncompressedBytes = expanded
            )
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(
                encoded,
                MnoteArchiveCodec.ArchiveLimits(maxArchiveBytes = encoded.size - 1L)
            )
        }
        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(
                encoded,
                MnoteArchiveCodec.ArchiveLimits(
                    maxTotalUncompressedBytes = expanded - 1
                )
            )
        }
    }

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun zipBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun rawZip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        val central = ByteArrayOutputStream()
        entries.forEach { (name, data) ->
            val nameBytes = name.toByteArray()
            val crc = CRC32().apply { update(data) }.value
            val offset = output.size()
            output.writeInt(0x04034b50)
            output.writeShort(20)
            output.writeShort(0)
            output.writeShort(0)
            output.writeShort(0)
            output.writeShort(0)
            output.writeInt(crc.toInt())
            output.writeInt(data.size)
            output.writeInt(data.size)
            output.writeShort(nameBytes.size)
            output.writeShort(0)
            output.write(nameBytes)
            output.write(data)

            central.writeInt(0x02014b50)
            central.writeShort(20)
            central.writeShort(20)
            central.writeShort(0)
            central.writeShort(0)
            central.writeShort(0)
            central.writeShort(0)
            central.writeInt(crc.toInt())
            central.writeInt(data.size)
            central.writeInt(data.size)
            central.writeShort(nameBytes.size)
            central.writeShort(0)
            central.writeShort(0)
            central.writeShort(0)
            central.writeShort(0)
            central.writeInt(0)
            central.writeInt(offset)
            central.write(nameBytes)
        }
        val centralOffset = output.size()
        output.write(central.toByteArray())
        output.writeInt(0x06054b50)
        output.writeShort(0)
        output.writeShort(0)
        output.writeShort(entries.size)
        output.writeShort(entries.size)
        output.writeInt(central.size())
        output.writeInt(centralOffset)
        output.writeShort(0)
        return output.toByteArray()
    }

    private fun ByteArrayOutputStream.writeShort(value: Int) {
        write(value and 0xFF)
        write((value ushr 8) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeInt(value: Int) {
        write(value and 0xFF)
        write((value ushr 8) and 0xFF)
        write((value ushr 16) and 0xFF)
        write((value ushr 24) and 0xFF)
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
                zip.closeEntry()
            }
        }
        return entries
    }
}
