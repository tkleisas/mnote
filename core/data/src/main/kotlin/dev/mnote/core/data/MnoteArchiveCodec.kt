@file:Suppress(
    "CyclomaticComplexMethod",
    "InstanceOfCheckForException",
    "LongMethod",
    "LongParameterList",
    "NestedBlockDepth",
    "ThrowsCount",
    "TooGenericExceptionCaught",
    "TooManyFunctions"
)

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
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCamera3D
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotDash
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSeriesStyle
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import dev.mnote.core.model.PlotSurfaceStyle
import dev.mnote.core.model.ShapePoint
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MnoteArchiveReader internal constructor(
    val notebook: Notebook,
    val pageCount: Int,
    private val nextPage: () -> Page?,
    private val closeAction: () -> Unit
) : Closeable {
    private var closed = false

    fun readNextPage(): Page? = if (closed) null else nextPage()

    override fun close() {
        if (!closed) {
            closed = true
            closeAction()
        }
    }
}

object MnoteArchiveCodec {
    const val FORMAT: String = "mnote"
    const val VERSION: Int = 6
    private const val LEGACY_VERSION: Int = 1
    private const val V2_VERSION: Int = 2
    private const val V3_VERSION: Int = 3
    private const val V4_VERSION: Int = 4
    private const val V5_VERSION: Int = 5
    private const val MANIFEST_ENTRY = "manifest.json"
    private const val NOTEBOOK_ENTRY = "notebook.json"
    private const val PAGES_DIR = "pages/"
    private const val ASSET_DIR = "assets/"
    private const val ASSET_SUFFIX = ".png"
    private val ASSET_NAME = Regex("^assets/[0-9a-f]{64}\\.png$")
    private val PAGE_NAME = Regex("^pages/[0-9]{6}\\.json$")
    const val MAX_ARCHIVE_BYTES = 512L * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 512L * 1024 * 1024
    private const val MAX_METADATA_ENTRY_BYTES = 64L * 1024 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 512L * 1024 * 1024
    private const val COPY_BUFFER_BYTES = 64 * 1024
    private const val ZIP_MAGIC_LENGTH = 4
    private const val HEX_DIGITS_PER_BYTE = 2
    private const val HEX_DIGIT_BITS = 4
    private const val LOW_NIBBLE_MASK = 0x0F
    private const val BYTE_MASK = 0xFF
    private const val PAGE_DIGITS = 6

    internal data class ArchiveLimits(
        val maxArchiveBytes: Long = MAX_ARCHIVE_BYTES,
        val maxEntryBytes: Long = MAX_ENTRY_BYTES,
        val maxMetadataEntryBytes: Long = MAX_METADATA_ENTRY_BYTES,
        val maxTotalUncompressedBytes: Long = MAX_TOTAL_UNCOMPRESSED_BYTES,
        val maxAssetCount: Int = 4096,
        val maxPageCount: Int = 10_000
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
        val pages = archive.pages.sortedBy { it.position }
        ZipOutputStream(output).use { zip ->
            writeHeader(zip, archive.notebook, pages.size, exportedAt)
            val assets = HashSet<String>()
            pages.forEachIndexed { index, page ->
                writePage(zip, page, index, assets)
            }
        }
    }

    suspend fun encodeToStreaming(
        notebook: Notebook,
        pageCount: Int,
        pageProvider: suspend (Int) -> Page,
        output: OutputStream,
        exportedAt: Instant = Instant.now()
    ) {
        require(pageCount > 0) { "A notebook archive must contain at least one page" }
        ZipOutputStream(output).use { zip ->
            writeHeader(zip, notebook, pageCount, exportedAt)
            val assets = HashSet<String>()
            repeat(pageCount) { index ->
                writePage(zip, pageProvider(index), index, assets)
            }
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
        val tempRoot = File(System.getProperty("java.io.tmpdir") ?: ".")
        return open(input, tempRoot, limits).use { reader ->
            val pages = ArrayList<Page>(reader.pageCount)
            while (true) {
                pages += reader.readNextPage() ?: break
            }
            require(pages.size == reader.pageCount) { "Notebook archive is missing pages" }
            NotebookArchive(reader.notebook, pages)
        }
    }

    fun open(input: InputStream, tempRoot: File): MnoteArchiveReader = open(input, tempRoot, ArchiveLimits())

    internal fun open(input: InputStream, tempRoot: File, limits: ArchiveLimits): MnoteArchiveReader {
        val tempDir = File(tempRoot, "mnote-import-${UUID.randomUUID()}")
        require(tempDir.mkdirs() || tempDir.isDirectory) {
            "Could not create a temporary directory for the archive"
        }
        val zip = ZipInputStream(BoundedInputStream(input, limits.maxArchiveBytes))
        val assets = LinkedHashMap<String, File>()
        var totalBytes = 0L
        var manifest: ManifestDto? = null
        var notebookDto: NotebookDto? = null
        var legacyDto: ArchiveDto? = null

        fun account(bytes: Long) {
            totalBytes += bytes
            require(totalBytes <= limits.maxTotalUncompressedBytes) {
                "Notebook archive expands to too much data"
            }
        }

        try {
            while (notebookDto == null) {
                val entry = zip.nextEntry
                    ?: error("Notebook archive is missing $NOTEBOOK_ENTRY")
                if (!entry.isDirectory) {
                    when {
                        entry.name == MANIFEST_ENTRY -> {
                            require(manifest == null) {
                                "Duplicate notebook archive entry: ${entry.name}"
                            }
                            val data = zip.readBounded(limits.maxMetadataEntryBytes)
                            account(data.size.toLong())
                            val parsed = json.decodeFromString<ManifestDto>(
                                data.toString(Charsets.UTF_8)
                            )
                            require(parsed.format == FORMAT) {
                                "Unsupported notebook archive format: ${parsed.format}"
                            }
                            require(
                                parsed.version == VERSION ||
                                    parsed.version == V5_VERSION ||
                                    parsed.version == V4_VERSION ||
                                    parsed.version == V3_VERSION ||
                                    parsed.version == V2_VERSION ||
                                    parsed.version == LEGACY_VERSION
                            ) {
                                "Unsupported notebook archive version: ${parsed.version}"
                            }
                            require(parsed.pageCount in 1..limits.maxPageCount) {
                                "Notebook archive page count is out of range"
                            }
                            manifest = parsed
                        }

                        entry.name == NOTEBOOK_ENTRY -> {
                            val currentManifest = manifest
                                ?: error("Notebook archive is missing $MANIFEST_ENTRY")
                            val data = zip.readBounded(limits.maxMetadataEntryBytes)
                            account(data.size.toLong())
                            if (currentManifest.version >= V3_VERSION) {
                                val dto = json.decodeFromString<NotebookEntryDto>(
                                    data.toString(Charsets.UTF_8)
                                )
                                require(dto.format == FORMAT) {
                                    "Unsupported notebook archive format"
                                }
                                require(dto.version == currentManifest.version) {
                                    "Notebook archive version mismatch"
                                }
                                notebookDto = dto.notebook
                            } else {
                                val dto = json.decodeFromString<ArchiveDto>(
                                    data.toString(Charsets.UTF_8)
                                )
                                require(dto.format == FORMAT) {
                                    "Unsupported notebook archive format"
                                }
                                require(dto.version == currentManifest.version) {
                                    "Notebook archive version mismatch"
                                }
                                notebookDto = dto.notebook
                                legacyDto = dto
                            }
                        }

                        ASSET_NAME.matches(entry.name) -> {
                            account(spoolAsset(zip, entry.name, assets, tempDir, limits))
                        }

                        PAGE_NAME.matches(entry.name) -> {
                            require(false) {
                                "Notebook archive has a page before $NOTEBOOK_ENTRY"
                            }
                        }

                        else -> require(false) {
                            "Unexpected notebook archive entry: ${entry.name}"
                        }
                    }
                }
                zip.closeEntry()
            }

            val currentManifest = manifest ?: error("Notebook archive is missing $MANIFEST_ENTRY")
            val sourceNotebook = notebookDto.toDomain()
            if (currentManifest.version >= V3_VERSION) {
                var pageIndex = 0
                return MnoteArchiveReader(
                    notebook = sourceNotebook,
                    pageCount = currentManifest.pageCount,
                    nextPage = {
                        readV3Page(
                            zip = zip,
                            notebook = sourceNotebook,
                            assets = assets,
                            tempDir = tempDir,
                            pageIndex = pageIndex,
                            pageCount = currentManifest.pageCount,
                            limits = limits,
                            account = ::account
                        ).also { page ->
                            if (page != null) pageIndex++
                        }
                    },
                    closeAction = {
                        zip.close()
                        tempDir.deleteRecursively()
                    }
                )
            }

            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    if (ASSET_NAME.matches(entry.name)) {
                        account(spoolAsset(zip, entry.name, assets, tempDir, limits))
                    } else {
                        require(false) {
                            "Unexpected notebook archive entry: ${entry.name}"
                        }
                    }
                }
                zip.closeEntry()
            }
            val dto = legacyDto
                ?: error("Notebook archive is missing $NOTEBOOK_ENTRY")
            val legacyAssets = assets.mapValues { (_, file) -> file.readBytes() }
            val archive = NotebookArchive(
                notebook = dto.notebook.toDomain(),
                pages = dto.pages
                    .map { page ->
                        page.toDomain(dto.notebook.id) { name ->
                            requireNotNull(legacyAssets[name]) {
                                "Notebook archive is missing image asset: $name"
                            }
                        }
                    }
                    .sortedBy { it.position }
            )
            zip.close()
            var pageIndex = 0
            return MnoteArchiveReader(
                notebook = archive.notebook,
                pageCount = archive.pages.size,
                nextPage = { archive.pages.getOrNull(pageIndex++) },
                closeAction = { tempDir.deleteRecursively() }
            )
        } catch (error: Throwable) {
            zip.close()
            tempDir.deleteRecursively()
            if (error is IllegalArgumentException || error is IllegalStateException) throw error
            throw IllegalArgumentException("Invalid notebook archive", error)
        }
    }

    private fun writeHeader(zip: ZipOutputStream, notebook: Notebook, pageCount: Int, exportedAt: Instant) {
        require(pageCount > 0) { "A notebook archive must contain at least one page" }
        val manifest = ManifestDto(
            format = FORMAT,
            version = VERSION,
            exportedAt = exportedAt.toString(),
            notebookTitle = notebook.title,
            pageCount = pageCount
        )
        zip.writeEntry(MANIFEST_ENTRY, json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
        val entry = NotebookEntryDto(
            format = FORMAT,
            version = VERSION,
            notebook = notebook.toDto()
        )
        zip.writeEntry(NOTEBOOK_ENTRY, json.encodeToString(entry).toByteArray(Charsets.UTF_8))
    }

    private fun writePage(zip: ZipOutputStream, page: Page, index: Int, assets: MutableSet<String>) {
        val dto = page.toDto { name, bytes ->
            if (assets.add(name)) {
                zip.writeEntry(name, bytes)
            }
        }
        zip.writeEntry(
            pageEntryName(index),
            json.encodeToString(dto).toByteArray(Charsets.UTF_8)
        )
    }

    private fun readV3Page(
        zip: ZipInputStream,
        notebook: Notebook,
        assets: MutableMap<String, File>,
        tempDir: File,
        pageIndex: Int,
        pageCount: Int,
        limits: ArchiveLimits,
        account: (Long) -> Unit
    ): Page? {
        while (true) {
            val entry = zip.nextEntry
            if (entry == null) {
                require(pageIndex == pageCount) {
                    "Notebook archive is missing pages"
                }
                return null
            }
            if (!entry.isDirectory) {
                when {
                    entry.name == pageEntryName(pageIndex) -> {
                        val data = zip.readBounded(limits.maxMetadataEntryBytes)
                        account(data.size.toLong())
                        val page = json.decodeFromString<PageDto>(
                            data.toString(Charsets.UTF_8)
                        ).toDomain(notebook.id.value) { name ->
                            requireNotNull(assets[name]?.readBytes()) {
                                "Notebook archive is missing image asset: $name"
                            }
                        }
                        zip.closeEntry()
                        return page
                    }

                    ASSET_NAME.matches(entry.name) -> {
                        account(spoolAsset(zip, entry.name, assets, tempDir, limits))
                    }

                    entry.name == MANIFEST_ENTRY || entry.name == NOTEBOOK_ENTRY -> {
                        require(false) {
                            "Duplicate notebook archive entry: ${entry.name}"
                        }
                    }

                    PAGE_NAME.matches(entry.name) -> {
                        require(false) {
                            "Unexpected notebook archive entry: ${entry.name}"
                        }
                    }

                    else -> require(false) {
                        "Unexpected notebook archive entry: ${entry.name}"
                    }
                }
            }
            zip.closeEntry()
        }
    }

    private fun spoolAsset(
        zip: ZipInputStream,
        name: String,
        assets: MutableMap<String, File>,
        tempDir: File,
        limits: ArchiveLimits
    ): Long {
        require(assets.size < limits.maxAssetCount) {
            "Notebook archive contains too many assets"
        }
        require(!assets.containsKey(name)) {
            "Duplicate notebook archive entry: $name"
        }
        val file = File(tempDir, name.substringAfterLast('/'))
        val bytes = FileOutputStream(file).use { output ->
            zip.copyBounded(limits.maxEntryBytes, output)
        }
        assets[name] = file
        return bytes
    }

    private fun ZipOutputStream.writeEntry(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(bytes)
        closeEntry()
    }

    private fun ZipInputStream.readBounded(limit: Long): ByteArray = ByteArrayOutputStream().use { output ->
        copyBounded(limit, output)
        output.toByteArray()
    }

    private fun ZipInputStream.copyBounded(limit: Long, output: OutputStream): Long {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0L
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            total += read
            require(total <= limit) { "Notebook archive entry is too large" }
            output.write(buffer, 0, read)
        }
        return total
    }

    private fun pageEntryName(index: Int): String = PAGES_DIR + index.toString().padStart(PAGE_DIGITS, '0') + ".json"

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

    private fun Page.toDto(onAsset: (String, ByteArray) -> Unit) = PageDto(
        id = id.value,
        position = position,
        widthPt = spec.widthPt,
        heightPt = spec.heightPt,
        background = background.name,
        notes = notes,
        ink = inkStrokes.map { it.toDto(hidden = false) } +
            hiddenInkStrokes.map { it.toDto(hidden = true) },
        math = mathBlocks.map { it.toDto() },
        shapes = shapes.map { it.toDto() },
        images = images.map { it.toDto(onAsset) },
        plots = plots.map { it.toDto() },
        groups = groupIds.entries.groupBy({ it.value }, { it.key.value }).map { (groupId, members) ->
            GroupDto(id = groupId, members = members)
        },
        metadata = (lockedIds + hiddenIds + opacities.keys).map { id ->
            ObjectMetadataDto(
                id = id.value,
                locked = id in lockedIds,
                hidden = id in hiddenIds,
                opacity = opacities[id] ?: 1f
            )
        }
    )

    private fun PageDto.toDomain(notebookId: String, asset: (String) -> ByteArray) = Page(
        id = PageId(id),
        notebookId = NotebookId(notebookId),
        position = position,
        spec = PageSpec(widthPt, heightPt),
        background = PageTemplate.valueOf(background),
        notes = notes,
        inkStrokes = ink.filterNot { it.hidden }.map { it.toDomain() },
        hiddenInkStrokes = ink.filter { it.hidden }.map { it.toDomain() },
        mathBlocks = math.map { it.toDomain() },
        shapes = shapes.map { it.toDomain() },
        images = images.map { it.toDomain(asset) },
        plots = plots.map { it.toDomain() },
        groupIds = groups.flatMap { group ->
            group.members.map { ItemId(it) to group.id }
        }.toMap(),
        lockedIds = metadata.filter { it.locked }.map { ItemId(it.id) }.toSet(),
        hiddenIds = metadata.filter { it.hidden }.map { ItemId(it.id) }.toSet(),
        opacities = metadata.filter { it.opacity < 1f }.associate { ItemId(it.id) to it.opacity }
    )

    private fun InkStroke.toDto(hidden: Boolean) = InkDto(
        id = id.value,
        z = z,
        input = input,
        colorArgb = brush.colorArgb,
        sizePt = brush.sizePt,
        epsilon = brush.epsilon,
        family = brush.family.name,
        createdAt = createdAt.toString(),
        hidden = hidden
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
        createdAt = createdAt.toString(),
        sourceIds = sourceIds.map { it.value },
        rotationDegrees = rotationDegrees,
        sourceMathId = sourceMathId?.value,
        sourceRevision = sourceRevision,
        kernelOperation = kernelOperation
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
        createdAt = Instant.parse(createdAt),
        sourceIds = sourceIds.map(::ItemId).toSet(),
        rotationDegrees = rotationDegrees,
        sourceMathId = sourceMathId?.let(::ItemId),
        sourceRevision = sourceRevision,
        kernelOperation = kernelOperation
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

    private fun PlotBlock.toDto() = PlotDto(
        id = id.value,
        z = z,
        x = x,
        y = y,
        width = width,
        height = height,
        rotationDegrees = rotationDegrees,
        expressionLatex = spec.expressionLatex,
        kind = when (spec) {
            is PlotSpec.Curve2D -> "curve2d"
            is PlotSpec.Surface3D -> "surface3d"
        },
        xMin = (spec as? PlotSpec.Curve2D)?.xMin ?: 0.0,
        xMax = (spec as? PlotSpec.Curve2D)?.xMax ?: 1.0,
        yMin = (spec as? PlotSpec.Curve2D)?.yMin,
        yMax = (spec as? PlotSpec.Curve2D)?.yMax,
        series = (spec as? PlotSpec.Curve2D)?.series.orEmpty().map { series ->
            PlotSeriesDto(
                label = series.label,
                points = series.points.map { PlotPointDto(it.x, it.y) },
                colorArgb = series.style.colorArgb,
                widthPt = series.style.widthPt,
                dash = series.style.dash.name,
                opacity = series.style.opacity,
                showMarkers = series.style.showMarkers
            )
        },
        xValues = (spec as? PlotSpec.Surface3D)?.xValues.orEmpty(),
        yValues = (spec as? PlotSpec.Surface3D)?.yValues.orEmpty(),
        zValues = (spec as? PlotSpec.Surface3D)?.zValues.orEmpty(),
        camera = PlotCameraDto(
            yawDegrees = (spec as? PlotSpec.Surface3D)?.camera?.yawDegrees ?: 35f,
            pitchDegrees = (spec as? PlotSpec.Surface3D)?.camera?.pitchDegrees ?: 25f,
            zoom = (spec as? PlotSpec.Surface3D)?.camera?.zoom ?: 1f,
            orthographic = (spec as? PlotSpec.Surface3D)?.camera?.orthographic ?: true
        ),
        surfaceColorArgb = (spec as? PlotSpec.Surface3D)?.surfaceStyle?.colorArgb
            ?: 0xFF2E7D32.toInt(),
        surfaceOpacity = (spec as? PlotSpec.Surface3D)?.surfaceStyle?.opacity ?: 0.85f,
        wireframe = (spec as? PlotSpec.Surface3D)?.surfaceStyle?.wireframe ?: false,
        surfaceAxes = (spec as? PlotSpec.Surface3D)?.surfaceStyle?.showAxes ?: true,
        style = PlotStyleDto(
            backgroundColorArgb = style.backgroundColorArgb,
            axisColorArgb = style.axisColorArgb,
            gridColorArgb = style.gridColorArgb,
            showAxes = style.showAxes,
            showGrid = style.showGrid,
            title = style.title,
            xLabel = style.xLabel,
            yLabel = style.yLabel,
            zLabel = style.zLabel
        ),
        sourceMathId = sourceMathId?.value,
        sourceRevision = sourceRevision,
        createdAt = createdAt.toString()
    )

    private fun PlotDto.toDomain(): PlotBlock {
        val spec = when (kind) {
            "curve2d" -> PlotSpec.Curve2D(
                expressionLatex = expressionLatex,
                xMin = xMin,
                xMax = xMax,
                yMin = yMin,
                yMax = yMax,
                series = series.map { series ->
                    PlotCurve2D(
                        label = series.label,
                        points = series.points.map { PlotPoint2D(it.x, it.y) },
                        style = PlotSeriesStyle(
                            colorArgb = series.colorArgb,
                            widthPt = series.widthPt,
                            dash = PlotDash.valueOf(series.dash),
                            opacity = series.opacity,
                            showMarkers = series.showMarkers
                        )
                    )
                }
            )

            "surface3d" -> PlotSpec.Surface3D(
                expressionLatex = expressionLatex,
                xValues = xValues,
                yValues = yValues,
                zValues = zValues,
                camera = PlotCamera3D(
                    yawDegrees = camera.yawDegrees,
                    pitchDegrees = camera.pitchDegrees,
                    zoom = camera.zoom,
                    orthographic = camera.orthographic
                ),
                surfaceStyle = PlotSurfaceStyle(
                    colorArgb = surfaceColorArgb,
                    opacity = surfaceOpacity,
                    wireframe = wireframe,
                    showAxes = surfaceAxes
                )
            )

            else -> error("Unsupported plot kind $kind")
        }
        return PlotBlock(
            id = ItemId(id),
            z = z,
            x = x,
            y = y,
            width = width,
            height = height,
            spec = spec,
            style = PlotStyle(
                backgroundColorArgb = style.backgroundColorArgb,
                axisColorArgb = style.axisColorArgb,
                gridColorArgb = style.gridColorArgb,
                showAxes = style.showAxes,
                showGrid = style.showGrid,
                title = style.title,
                xLabel = style.xLabel,
                yLabel = style.yLabel,
                zLabel = style.zLabel
            ),
            createdAt = Instant.parse(createdAt),
            rotationDegrees = rotationDegrees,
            sourceMathId = sourceMathId?.let(::ItemId),
            sourceRevision = sourceRevision
        )
    }

    private fun ImageBlock.toDto(onAsset: (String, ByteArray) -> Unit) = ImageDto(
        id = id.value,
        z = z,
        x = x,
        y = y,
        width = width,
        height = height,
        asset = assetName().also { name -> onAsset(name, png) },
        createdAt = createdAt.toString(),
        rotationDegrees = rotationDegrees
    )

    private fun ImageDto.toDomain(asset: (String) -> ByteArray): ImageBlock {
        val bytes = png ?: run {
            val name = this.asset ?: error("Notebook archive image is missing an asset")
            asset(name)
        }
        return ImageBlock(
            id = ItemId(id),
            z = z,
            x = x,
            y = y,
            width = width,
            height = height,
            png = bytes,
            createdAt = Instant.parse(createdAt),
            rotationDegrees = rotationDegrees
        )
    }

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
    private data class NotebookEntryDto(val format: String, val version: Int, val notebook: NotebookDto)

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
        val images: List<ImageDto> = emptyList(),
        val plots: List<PlotDto> = emptyList(),
        val groups: List<GroupDto> = emptyList(),
        val metadata: List<ObjectMetadataDto> = emptyList()
    )

    @Serializable
    private data class GroupDto(val id: String, val members: List<String>)

    @Serializable
    private data class ObjectMetadataDto(
        val id: String,
        val locked: Boolean = false,
        val hidden: Boolean = false,
        val opacity: Float = 1f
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
        val createdAt: String,
        val hidden: Boolean = false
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
        val createdAt: String,
        val sourceIds: List<String> = emptyList(),
        val rotationDegrees: Float = 0f,
        val sourceMathId: String? = null,
        val sourceRevision: String? = null,
        val kernelOperation: String? = null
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
    private data class PlotDto(
        val id: String,
        val z: Int,
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
        val rotationDegrees: Float = 0f,
        val expressionLatex: String,
        val kind: String,
        val xMin: Double = 0.0,
        val xMax: Double = 1.0,
        val yMin: Double? = null,
        val yMax: Double? = null,
        val series: List<PlotSeriesDto> = emptyList(),
        val xValues: List<Double> = emptyList(),
        val yValues: List<Double> = emptyList(),
        val zValues: List<List<Double?>> = emptyList(),
        val camera: PlotCameraDto = PlotCameraDto(),
        val surfaceColorArgb: Int = 0xFF2E7D32.toInt(),
        val surfaceOpacity: Float = 0.85f,
        val wireframe: Boolean = false,
        val surfaceAxes: Boolean = true,
        val style: PlotStyleDto = PlotStyleDto(),
        val sourceMathId: String? = null,
        val sourceRevision: String? = null,
        val createdAt: String
    )

    @Serializable
    private data class PlotSeriesDto(
        val label: String,
        val points: List<PlotPointDto>,
        val colorArgb: Int,
        val widthPt: Float,
        val dash: String,
        val opacity: Float,
        val showMarkers: Boolean
    )

    @Serializable
    private data class PlotCameraDto(
        val yawDegrees: Float = 35f,
        val pitchDegrees: Float = 25f,
        val zoom: Float = 1f,
        val orthographic: Boolean = true
    )

    @Serializable
    private data class PlotPointDto(val x: Double, val y: Double)

    @Serializable
    private data class PlotStyleDto(
        val backgroundColorArgb: Int? = null,
        val axisColorArgb: Int = 0xFF424242.toInt(),
        val gridColorArgb: Int = 0x33424242,
        val showAxes: Boolean = true,
        val showGrid: Boolean = true,
        val title: String? = null,
        val xLabel: String = "x",
        val yLabel: String = "y",
        val zLabel: String = "z"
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
        val createdAt: String,
        val rotationDegrees: Float = 0f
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
