@file:Suppress("NestedBlockDepth", "TooManyFunctions")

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
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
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
    const val VERSION: Int = 2
    private const val LEGACY_VERSION: Int = 1
    private const val MANIFEST_ENTRY = "manifest.json"
    private const val NOTEBOOK_ENTRY = "notebook.json"
    private const val ASSET_DIR = "assets/"
    private const val ASSET_SUFFIX = ".png"
    private val ASSET_NAME = Regex("^assets/[0-9a-f]{64}\\.png$")
    const val MAX_ARCHIVE_BYTES = 512L * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 512L * 1024 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 512L * 1024 * 1024
    private const val COPY_BUFFER_BYTES = 64 * 1024
    private const val ZIP_MAGIC_LENGTH = 4
    private const val HEX_DIGITS_PER_BYTE = 2
    private const val HEX_DIGIT_BITS = 4
    private const val LOW_NIBBLE_MASK = 0x0F
    private const val BYTE_MASK = 0xFF

    internal data class ArchiveLimits(
        val maxArchiveBytes: Long = MAX_ARCHIVE_BYTES,
        val maxEntryBytes: Long = MAX_ENTRY_BYTES,
        val maxTotalUncompressedBytes: Long = MAX_TOTAL_UNCOMPRESSED_BYTES,
        val maxAssetCount: Int = 4096
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encode(archive: NotebookArchive, exportedAt: Instant = Instant.now()): ByteArray {
        val output = ByteArrayOutputStream()
        encodeTo(archive, output, exportedAt)
        return output.toByteArray()
    }

    fun encodeTo(archive: NotebookArchive, output: OutputStream, exportedAt: Instant = Instant.now()) {
        val assets = LinkedHashMap<String, ByteArray>()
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
            pages = archive.pages.sortedBy { it.position }.map { it.toDto(assets) }
        )
        ZipOutputStream(output).use { zip ->
            zip.writeEntry(MANIFEST_ENTRY, json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            zip.writeEntry(NOTEBOOK_ENTRY, json.encodeToString(notebook).toByteArray(Charsets.UTF_8))
            assets.forEach { (name, bytes) -> zip.writeEntry(name, bytes) }
        }
    }

    fun decode(bytes: ByteArray): NotebookArchive = decode(bytes, ArchiveLimits())

    internal fun decode(bytes: ByteArray, limits: ArchiveLimits): NotebookArchive {
        require(bytes.size <= limits.maxArchiveBytes) { "Notebook archive is too large" }
        require(
            bytes.size >= ZIP_MAGIC_LENGTH &&
                bytes[0] == 'P'.code.toByte() &&
                bytes[1] == 'K'.code.toByte()
        ) { "Invalid notebook archive" }
        return decodeFrom(ByteArrayInputStream(bytes), limits)
    }

    fun decodeFrom(input: InputStream): NotebookArchive = decodeFrom(input, ArchiveLimits())

    internal fun decodeFrom(input: InputStream, limits: ArchiveLimits): NotebookArchive {
        val entries = runCatching {
            readEntries(BoundedInputStream(input, limits.maxArchiveBytes), limits)
        }.getOrElse {
            if (it is IllegalArgumentException || it is IllegalStateException) throw it
            throw IllegalArgumentException("Invalid notebook archive", it)
        }
        val manifest = json.decodeFromString<ManifestDto>(
            entries.manifest.toString(Charsets.UTF_8)
        )
        require(manifest.format == FORMAT) {
            "Unsupported notebook archive format: ${manifest.format}"
        }
        require(manifest.version == VERSION || manifest.version == LEGACY_VERSION) {
            "Unsupported notebook archive version: ${manifest.version}"
        }
        val notebook = entries.notebook
            ?: error("Notebook archive is missing $NOTEBOOK_ENTRY")
        val dto = json.decodeFromString<ArchiveDto>(
            notebook.toString(Charsets.UTF_8)
        )
        require(dto.format == FORMAT) { "Unsupported notebook archive format" }
        require(dto.version == manifest.version) { "Notebook archive version mismatch" }
        return NotebookArchive(
            notebook = dto.notebook.toDomain(),
            pages = dto.pages
                .map { it.toDomain(dto.notebook.id, entries.assets) }
                .sortedBy { it.position }
        )
    }

    private data class DecodedEntries(
        val manifest: ByteArray,
        val notebook: ByteArray?,
        val assets: Map<String, ByteArray>
    )

    private fun readEntries(input: InputStream, limits: ArchiveLimits): DecodedEntries {
        var manifest: ByteArray? = null
        var notebook: ByteArray? = null
        val assets = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    val data = zip.readBounded(limits.maxEntryBytes)
                    totalBytes += data.size
                    require(totalBytes <= limits.maxTotalUncompressedBytes) {
                        "Notebook archive expands to too much data"
                    }
                    when {
                        entry.name == MANIFEST_ENTRY -> {
                            require(manifest == null) { "Duplicate notebook archive entry: ${entry.name}" }
                            manifest = data
                        }

                        entry.name == NOTEBOOK_ENTRY -> {
                            require(notebook == null) { "Duplicate notebook archive entry: ${entry.name}" }
                            notebook = data
                        }

                        ASSET_NAME.matches(entry.name) -> {
                            require(assets.size < limits.maxAssetCount) {
                                "Notebook archive contains too many assets"
                            }
                            require(assets.put(entry.name, data) == null) {
                                "Duplicate notebook archive entry: ${entry.name}"
                            }
                        }

                        else -> throw IllegalArgumentException(
                            "Unexpected notebook archive entry: ${entry.name}"
                        )
                    }
                }
                zip.closeEntry()
            }
        }
        return DecodedEntries(
            manifest = manifest ?: error("Notebook archive is missing $MANIFEST_ENTRY"),
            notebook = notebook,
            assets = assets
        )
    }

    private fun ZipOutputStream.writeEntry(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(bytes)
        closeEntry()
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

    private fun Page.toDto(assets: MutableMap<String, ByteArray>) = PageDto(
        id = id.value,
        position = position,
        widthPt = spec.widthPt,
        heightPt = spec.heightPt,
        background = background.name,
        notes = notes,
        ink = inkStrokes.map { it.toDto() },
        math = mathBlocks.map { it.toDto() },
        shapes = shapes.map { it.toDto() },
        images = images.map { it.toDto(assets) }
    )

    private fun PageDto.toDomain(notebookId: String, assets: Map<String, ByteArray>) = Page(
        id = PageId(id),
        notebookId = NotebookId(notebookId),
        position = position,
        spec = PageSpec(widthPt, heightPt),
        background = PageTemplate.valueOf(background),
        notes = notes,
        inkStrokes = ink.map { it.toDomain() },
        mathBlocks = math.map { it.toDomain() },
        shapes = shapes.map { it.toDomain() },
        images = images.map { it.toDomain(assets) }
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

    private fun ImageBlock.toDto(assets: MutableMap<String, ByteArray>) = ImageDto(
        id = id.value,
        z = z,
        x = x,
        y = y,
        width = width,
        height = height,
        asset = assetName().also { name ->
            val existing = assets.putIfAbsent(name, png)
            require(existing == null || existing.contentEquals(png)) {
                "Image asset hash collision: $name"
            }
        },
        createdAt = createdAt.toString()
    )

    private fun ImageDto.toDomain(assets: Map<String, ByteArray>) = ImageBlock(
        id = ItemId(id),
        z = z,
        x = x,
        y = y,
        width = width,
        height = height,
        png = png ?: asset?.let { assets[it] }
            ?: error("Notebook archive is missing image asset: $asset"),
        createdAt = Instant.parse(createdAt)
    )

    private fun ImageBlock.assetName(): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(png)
        val hex = CharArray(digest.size * HEX_DIGITS_PER_BYTE)
        val digits = "0123456789abcdef"
        digest.forEachIndexed { index, byte ->
            val value = byte.toInt() and BYTE_MASK
            hex[index * HEX_DIGITS_PER_BYTE] = digits[value ushr HEX_DIGIT_BITS]
            hex[index * HEX_DIGITS_PER_BYTE + 1] = digits[value and LOW_NIBBLE_MASK]
        }
        return ASSET_DIR + String(hex) + ASSET_SUFFIX
    }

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
        val png: ByteArray? = null,
        val asset: String? = null,
        val createdAt: String
    )

    @Serializable
    private data class PointDto(val x: Float, val y: Float)

    private class BoundedInputStream(private val delegate: InputStream, private val limit: Long) : InputStream() {
        private var total = 0L

        override fun read(): Int {
            val value = delegate.read()
            if (value >= 0) account(1)
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val read = delegate.read(buffer, offset, length)
            if (read > 0) account(read)
            return read
        }

        override fun skip(count: Long): Long = delegate.skip(count).also {
            if (it > 0) account(it.toInt())
        }

        override fun available(): Int = delegate.available()

        override fun close() = delegate.close()

        private fun account(bytes: Int) {
            total += bytes
            require(total <= limit) { "Notebook archive is too large" }
        }
    }
}
