package dev.mnote.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mnote.core.data.db.MnoteDatabase
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.PageId
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class SchemaMigrationTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-08T10:15:30Z"), ZoneOffset.UTC)

    @Test
    fun `current schema version is four`() {
        assertEquals(4L, MnoteDatabase.Schema.version)
    }

    @Test
    fun `migrates version 1 database preserving visible ink and adding defaults`() = runTest {
        val driver = legacyDriver(version = 1)
        migrate(driver, oldVersion = 1)
        TestDatabase(driver, createSchema = false).use { testDb ->
            val page = requireNotNull(repository(testDb.database).getPage(PageId("page-1")))
            assertEquals(listOf(ItemId("stroke-1")), page.inkStrokes.map { it.id })
            assertTrue(page.hiddenInkStrokes.isEmpty())
            assertTrue(page.groupIds.isEmpty())
            assertTrue(page.lockedIds.isEmpty())
            assertTrue(page.hiddenIds.isEmpty())
            assertTrue(page.opacities.isEmpty())
        }
    }

    @Test
    fun `migrates version 2 database preserving hidden source ink and defaults`() = runTest {
        val driver = legacyDriver(version = 2)
        migrate(driver, oldVersion = 2)
        TestDatabase(driver, createSchema = false).use { testDb ->
            val page = requireNotNull(repository(testDb.database).getPage(PageId("page-1")))
            assertTrue(page.inkStrokes.isEmpty())
            assertEquals(listOf(ItemId("stroke-hidden")), page.hiddenInkStrokes.map { it.id })
            assertTrue(page.groupIds.isEmpty())
            assertTrue(page.lockedIds.isEmpty())
            assertTrue(page.hiddenIds.isEmpty())
            assertTrue(page.opacities.isEmpty())
        }
    }

    @Test
    fun `migrates version 3 database preserving groups and adding metadata defaults`() = runTest {
        val driver = legacyDriver(version = 3)
        migrate(driver, oldVersion = 3)
        TestDatabase(driver, createSchema = false).use { testDb ->
            val page = requireNotNull(repository(testDb.database).getPage(PageId("page-1")))
            val stroke = page.inkStrokes.single()
            assertEquals(ItemId("stroke-1"), stroke.id)
            assertEquals("group-1", page.groupIds[stroke.id])
            assertTrue(page.lockedIds.isEmpty())
            assertTrue(page.hiddenIds.isEmpty())
            assertTrue(page.opacities.isEmpty())
        }
    }

    private fun migrate(driver: SqlDriver, oldVersion: Long) {
        driver.execute(null, "PRAGMA user_version = $oldVersion", 0)
        MnoteDatabase.Schema.migrate(driver, oldVersion, MnoteDatabase.Schema.version).value
    }

    private fun repository(database: MnoteDatabase): SqlDelightNotebookRepository = SqlDelightNotebookRepository(
        database = database,
        idGenerator = SequenceIdGenerator("unused"),
        clock = clock,
        dispatcher = Dispatchers.Unconfined,
        imageAssets = InMemoryImageAssetStore()
    )

    @Suppress("LongMethod")
    private fun legacyDriver(version: Int): JdbcSqliteDriver {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        driver.exec(
            """
            CREATE TABLE notebook (
                id TEXT NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                defaultPageWidth REAL NOT NULL,
                defaultPageHeight REAL NOT NULL,
                defaultTemplate TEXT NOT NULL
            )
            """.trimIndent()
        )
        driver.exec(
            """
            CREATE TABLE page (
                id TEXT NOT NULL PRIMARY KEY,
                notebookId TEXT NOT NULL REFERENCES notebook(id) ON DELETE CASCADE,
                position INTEGER NOT NULL,
                width REAL NOT NULL,
                height REAL NOT NULL,
                background TEXT NOT NULL,
                notes TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                UNIQUE (notebookId, position)
            )
            """.trimIndent()
        )
        driver.exec(
            """
            CREATE TABLE asset (
                id TEXT NOT NULL PRIMARY KEY,
                sha256 TEXT NOT NULL UNIQUE,
                mime TEXT NOT NULL,
                byteSize INTEGER NOT NULL,
                relativePath TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        val itemColumns = buildString {
            append(
                """
                id TEXT NOT NULL PRIMARY KEY,
                pageId TEXT NOT NULL REFERENCES page(id) ON DELETE CASCADE,
                z INTEGER NOT NULL,
                kind TEXT NOT NULL,
                payload BLOB NOT NULL,
                minX REAL, minY REAL, maxX REAL, maxY REAL,
                createdAt INTEGER NOT NULL
                """.trimIndent()
            )
            if (version >= 2) {
                append(", visible INTEGER NOT NULL DEFAULT 1, sourceIds TEXT")
            }
            if (version >= 3) append(", groupId TEXT")
        }
        driver.exec("CREATE TABLE pageItem ($itemColumns)")

        driver.bind(
            "INSERT INTO notebook VALUES (?, ?, 0, 0, 595, 842, 'BLANK')",
            listOf("notebook-1", "Legacy")
        )
        driver.bind(
            "INSERT INTO page VALUES ('page-1', 'notebook-1', 0, 595, 842, 'BLANK', '', 0, 0)",
            emptyList()
        )
        val payload = InkPayloadCodec.encode(
            NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec())
        )
        when (version) {
            1 -> {
                driver.bind(
                    "INSERT INTO pageItem(id, pageId, z, kind, payload, createdAt) " +
                        "VALUES (?, 'page-1', 0, 'ink', ?, 0)",
                    listOf("stroke-1", payload)
                )
            }

            2 -> {
                driver.bind(
                    "INSERT INTO pageItem(id, pageId, z, kind, payload, createdAt, visible) " +
                        "VALUES (?, 'page-1', 0, 'ink', ?, 0, 0)",
                    listOf("stroke-hidden", payload)
                )
            }

            else -> {
                driver.bind(
                    "INSERT INTO pageItem(id, pageId, z, kind, payload, createdAt, visible, groupId) " +
                        "VALUES (?, 'page-1', 0, 'ink', ?, 0, 1, 'group-1')",
                    listOf("stroke-1", payload)
                )
            }
        }
        return driver
    }

    private fun SqlDriver.exec(sql: String) {
        execute(null, sql, 0)
    }

    private fun SqlDriver.bind(sql: String, values: List<Any>) {
        execute(null, sql, values.size) {
            values.forEachIndexed { index, value ->
                when (value) {
                    is String -> bindString(index, value)
                    is ByteArray -> bindBytes(index, value)
                    is Long -> bindLong(index, value)
                    else -> error("Unsupported migration bind type")
                }
            }
        }
    }
}
