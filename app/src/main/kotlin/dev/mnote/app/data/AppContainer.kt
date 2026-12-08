package dev.mnote.app.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dev.mnote.app.export.AndroidNotebookPdfExporter
import dev.mnote.app.export.NotebookPdfExporter
import dev.mnote.app.settings.DataStoreSettingsRepository
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.app.settings.settingsDataStore
import dev.mnote.core.data.SqlDelightNotebookRepository
import dev.mnote.core.data.db.MnoteDatabase
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.UuidIdGenerator
import java.time.Clock

class AppContainer(context: Context) {
    private val database: MnoteDatabase = MnoteDatabase(
        AndroidSqliteDriver(
            schema = MnoteDatabase.Schema,
            context = context.applicationContext,
            name = DATABASE_NAME,
            callback = object : AndroidSqliteDriver.Callback(MnoteDatabase.Schema) {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    db.setForeignKeyConstraintsEnabled(true)
                    db.enableWriteAheadLogging()
                }
            }
        )
    )

    val notebookRepository: NotebookRepository = SqlDelightNotebookRepository(
        database = database,
        idGenerator = UuidIdGenerator(),
        clock = Clock.systemUTC()
    )

    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(
        dataStore = context.applicationContext.settingsDataStore
    )

    val pdfExporter: NotebookPdfExporter = AndroidNotebookPdfExporter(
        context = context.applicationContext,
        repository = notebookRepository
    )

    private companion object {
        const val DATABASE_NAME = "mnote.db"
    }
}
