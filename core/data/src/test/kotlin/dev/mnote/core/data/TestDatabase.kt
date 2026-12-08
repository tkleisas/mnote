package dev.mnote.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mnote.core.data.db.MnoteDatabase
import java.nio.file.Path

internal class TestDatabase(private val driver: SqlDriver, createSchema: Boolean) : AutoCloseable {
    val database: MnoteDatabase

    init {
        driver.execute(identifier = null, sql = "PRAGMA foreign_keys = ON", parameters = 0)
        if (createSchema) {
            MnoteDatabase.Schema.create(driver)
        }
        database = MnoteDatabase(driver)
    }

    override fun close() {
        driver.close()
    }
}

internal fun inMemoryDatabase(): TestDatabase =
    TestDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY), createSchema = true)

internal fun fileDatabase(path: Path, createSchema: Boolean): TestDatabase = TestDatabase(
    JdbcSqliteDriver("jdbc:sqlite:${path.toAbsolutePath()}"),
    createSchema = createSchema
)

internal class SequenceIdGenerator(vararg ids: String) : dev.mnote.core.model.IdGenerator {
    private val values = ids.toList()
    private var index = 0

    override fun newId(): String = values[index++]
}
