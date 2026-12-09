@file:Suppress("TooManyFunctions")

package dev.mnote.core.data

import dev.mnote.core.model.BrushFamilyId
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
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object MnoteArchiveCodec {
    const val FORMAT: String = "mnote"
    const val VERSION: Int = 1
    private const val MANIFEST_ENTRY = "manifest.json"
    private const val NOTEBOOK_ENTRY = "notebook.json"
    const val MAX_ARCHIVE_BYTES = 512L * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 512L * 1024 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 512L * 1024 * 1024
    private const val COPY_BUFFER_BYTES = 64 * 1024
    private const val ZIP_MAGIC_LENGTH = 4

    internal data class ArchiveLimits(
        val maxArchiveBytes: Long = MAX_ARCHIVE_BYTES,
        val maxEntryBytes: Long = MAX_ENTRY_BYTES,
        val maxTotalUncompressedBytes: Long = MAX_TOTAL_UNCOMPRESSED_BYTES
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(archive: NotebookArchive, exportedAt: Instant = Instant.now()): ByteArray {
        val manifest = ManifestDto(
            format = FORMAT,
            version = VERSION,
            exportedAt = exportedAt.toString(),
            notebookTitle = archive.notebook.title,
            pageCount = archive.pages.size
        )
        val notebook = ArchiveDto(
            format = FORMAT,
            version = VERSION,
            notebook = archive.notebook.toDto(),
            pages = archive.pages.sortedBy { it.position }.map { it.toDto() }
        )
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(NOTEBOOK_ENTRY))
            zip.write(json.encodeToString(notebook).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return output.toByteArray()
    }

    fun decode(bytes: ByteArray): NotebookArchive = decode(bytes, ArchiveLimits())

    internal fun decode(bytes: ByteArray, limits: ArchiveLimits): NotebookArchive {
        require(bytes.size <= limits.maxArchiveBytes) { "Notebook archive is too large" }
        require(
            bytes.size >= ZIP_MAGIC_LENGTH &&
                bytes[0] == 'P'.code.toByte() &&
                bytes[1] == 'K'.code.toByte()
        ) { "Invalid notebook archive" }
        val entries = runCatching { readEntries(bytes, limits) }.getOrElse {
            throw IllegalArgumentException("Invalid notebook archive", it)
        }
        val manifestBytes = entries[MANIFEST_ENTRY]
            ?: error("Notebook archive is missing $MANIFEST_ENTRY")
        val manifest = json.decodeFromString<ManifestDto>(
            manifestBytes.toString(Charsets.UTF_8)
        )
        require(manifest.format == FORMAT) {
            "Unsupported notebook archive format: ${manifest.format}"
        }
        require(manifest.version == VERSION) {
            "Unsupported notebook archive version: ${manifest.version}"
        }
        val notebookBytes = entries[NOTEBOOK_ENTRY]
            ?: error("Notebook archive is missing $NOTEBOOK_ENTRY")
        val dto = json.decodeFromString<ArchiveDto>(
            notebookBytes.toString(Charsets.UTF_8)
        )
        require(dto.format == FORMAT) { "Unsupported notebook archive format" }
        require(dto.version == VERSION) { "Unsupported notebook archive version" }
        return NotebookArchive(
            notebook = dto.notebook.toDomain(),
            pages = dto.pages.map { it.toDomain(dto.notebook.id) }.sortedBy { it.position }
        )
    }

    private fun readEntries(bytes: ByteArray, limits: ArchiveLimits): Map<String, ByteArray> {
        val entries = mutableMapOf<String, ByteArray>()
        var totalBytes = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    require(entry.name == MANIFEST_ENTRY || entry.name == NOTEBOOK_ENTRY) {
                        "Unexpected notebook archive entry: ${entry.name}"
                    }
                    val data = zip.readBounded(limits.maxEntryBytes)
                    totalBytes += data.size
                    require(totalBytes <= limits.maxTotalUncompressedBytes) {
                        "Notebook archive expands to too much data"
                    }
                    require(entries.put(entry.name, data) == null) {
                        "Duplicate notebook archive entry: ${entry.name}"
                    }
                }
                zip.closeEntry()
            }
        }
        return entries
    }

    private fun ZipInputStream.readBounded(limit: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0L
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            total += read
            require(total <= limit) { "Notebook archive entry is too large" }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun Notebook.toDto() = NotebookDto(
        id = id.value,
        title = title,
        widthPt = pageSpec.widthPt,
        heightPt = pageSpec.heightPt,
        template = defaultTemplate.name,
        createdAt = createdAt.toString(),
        updatedAt = updatedAt.toString()
    )

    private fun NotebookDto.toDomain() = Notebook(
        id = NotebookId(id),
        title = title,
        pageSpec = PageSpec(widthPt, heightPt),
        defaultTemplate = PageTemplate.valueOf(template),
        createdAt = Instant.parse(createdAt),
        updatedAt = Instant.parse(updatedAt)
    )

    private fun Page.toDto() = PageDto(
        id = id.value,
        position = position,
        widthPt = spec.widthPt,
        heightPt = spec.heightPt,
        background = background.name,
        notes = notes,
        ink = inkStrokes.map { it.toDto() },
        math = mathBlocks.map { it.toDto() },
        shapes = shapes.map { it.toDto() },
        images = images.map { it.toDto() }
    )

    private fun PageDto.toDomain(notebookId: String) = Page(
        id = PageId(id),
        notebookId = NotebookId(notebookId),
        position = position,
        spec = PageSpec(widthPt, heightPt),
        background = PageTemplate.valueOf(background),
        notes = notes,
        inkStrokes = ink.map { it.toDomain() },
        mathBlocks = math.map { it.toDomain() },
        shapes = shapes.map { it.toDomain() },
        images = images.map { it.toDomain() }
    )

    private fun InkStroke.toDto() = InkDto(
        id = id.value,
        z = z,
        input = input,
        colorArgb = brush.colorArgb,
        sizePt = brush.sizePt,
        epsilon = brush.epsilon,
        family = brush.family.name,
        createdAt = createdAt.toString()
    )

    private fun InkDto.toDomain() = InkStroke(
        id = ItemId(id),
        z = z,
        input = input,
        brush = BrushSpec(
            colorArgb = colorArgb,
            sizePt = sizePt,
            epsilon = epsilon,
            family = BrushFamilyId.valueOf(family)
        ),
        createdAt = Instant.parse(createdAt)
    )

    private fun MathBlock.toDto() = MathDto(
        id = id.value,
        z = z,
        x = x,
        y = y,
        width = width,
        height = height,
        latex = latex,
        svg = svg,
        svgWidth = svgWidth,
        svgHeight = svgHeight,
        createdAt = createdAt.toString()
    )

    private fun MathDto.toDomain() = MathBlock(
        id = ItemId(id),
        z = z,
        x = x,
        y = y,
        width = width,
        height = height,
        latex = latex,
        svg = svg,
        svgWidth = svgWidth,
        svgHeight = svgHeight,
        createdAt = Instant.parse(createdAt)
    )

    private fun GeometryShape.toDto() = ShapeDto(
        id = id.value,
        z = z,
        kind = kind.name,
        points = points.map { PointDto(it.x, it.y) },
        strokeColorArgb = style.strokeColorArgb,
        strokeWidthPt = style.strokeWidthPt,
        fillColorArgb = style.fillColorArgb,
        text = text,
        createdAt = createdAt.toString(),
        rotationDegrees = rotationDegrees
    )

    private fun ImageBlock.toDto() = ImageDto(
        id = id.value,
        z = z,
        x = x,
        y = y,
        width = width,
        height = height,
        png = png,
        createdAt = createdAt.toString()
    )

    private fun ImageDto.toDomain() = ImageBlock(
        id = ItemId(id),
        z = z,
        x = x,
        y = y,
        width = width,
        height = height,
        png = png,
        createdAt = Instant.parse(createdAt)
    )

    private fun ShapeDto.toDomain() = GeometryShape(
        id = ItemId(id),
        z = z,
        kind = GeometryKind.valueOf(kind),
        points = points.map { ShapePoint(it.x, it.y) },
        style = GeometryStyle(
            strokeColorArgb = strokeColorArgb,
            strokeWidthPt = strokeWidthPt,
            fillColorArgb = fillColorArgb
        ),
        text = text,
        createdAt = Instant.parse(createdAt),
        rotationDegrees = rotationDegrees
    )

    @Serializable
    private data class ManifestDto(
        val format: String,
        val version: Int,
        val exportedAt: String,
        val notebookTitle: String,
        val pageCount: Int
    )

    @Serializable
    private data class ArchiveDto(
        val format: String,
        val version: Int,
        val notebook: NotebookDto,
        val pages: List<PageDto>
    )

    @Serializable
    private data class NotebookDto(
        val id: String,
        val title: String,
        val widthPt: Float,
        val heightPt: Float,
        val template: String,
        val createdAt: String,
        val updatedAt: String
    )

    @Serializable
    private data class PageDto(
        val id: String,
        val position: Int,
        val widthPt: Float,
        val heightPt: Float,
        val background: String,
        val notes: String,
        val ink: List<InkDto>,
        val math: List<MathDto>,
        val shapes: List<ShapeDto>,
        val images: List<ImageDto> = emptyList()
    )

    @Serializable
    private data class InkDto(
        val id: String,
        val z: Int,
        val input: ByteArray,
        val colorArgb: Int,
        val sizePt: Float,
        val epsilon: Float,
        val family: String,
        val createdAt: String
    )

    @Serializable
    private data class MathDto(
        val id: String,
        val z: Int,
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
        val latex: String,
        val svg: String,
        val svgWidth: Float,
        val svgHeight: Float,
        val createdAt: String
    )

    @Serializable
    private data class ShapeDto(
        val id: String,
        val z: Int,
        val kind: String,
        val points: List<PointDto>,
        val strokeColorArgb: Int,
        val strokeWidthPt: Float,
        val fillColorArgb: Int?,
        val text: String?,
        val createdAt: String,
        val rotationDegrees: Float = 0f
    )

    @Serializable
    private data class ImageDto(
        val id: String,
        val z: Int,
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
        val png: ByteArray,
        val createdAt: String
    )

    @Serializable
    private data class PointDto(val x: Float, val y: Float)
}
