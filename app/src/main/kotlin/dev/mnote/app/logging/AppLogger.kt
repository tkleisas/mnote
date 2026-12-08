package dev.mnote.app.logging

import android.util.Log

fun interface AppLogger {
    fun error(message: String, throwable: Throwable)

    companion object {
        val None: AppLogger = AppLogger { _, _ -> }
    }
}

object AndroidAppLogger : AppLogger {
    override fun error(message: String, throwable: Throwable) {
        Log.e("mnote", message, throwable)
    }
}
