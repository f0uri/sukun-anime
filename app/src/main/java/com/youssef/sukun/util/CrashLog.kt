package com.youssef.sukun.util

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * A single bad item must not take the app down silently. The default handler writes the
 * stack trace to the app's own storage, so it can be read back from Settings and sent on
 * instead of guessed at.
 */
object CrashLog {

    private const val FILE = "last-crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun file(context: Context): File = File(context.filesDir, FILE)

    fun read(context: Context): String =
        runCatching { file(context).takeIf { it.exists() }?.readText().orEmpty() }
            .getOrDefault("")

    private fun write(context: Context, thread: Thread, error: Throwable) {
        val trace = StringWriter().also { writer ->
            PrintWriter(writer).use { error.printStackTrace(it) }
        }.toString()
        val text = buildString {
            appendLine("thread: ${thread.name}")
            appendLine("time: ${System.currentTimeMillis()}")
            appendLine("version: ${com.youssef.sukun.BuildConfig.VERSION_NAME}")
            appendLine(trace)
        }
        runCatching { file(context).writeText(text) }
    }
}
