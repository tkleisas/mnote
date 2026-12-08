package dev.mnote.app

import android.app.Application
import dev.mnote.app.data.AppContainer

class MnoteApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
