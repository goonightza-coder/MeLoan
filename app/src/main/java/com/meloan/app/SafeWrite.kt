package com.meloan.app

import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Saves the app's own data files one at a time and never half-written (item 69):
 * the text goes to a temporary file first, then replaces the old file in one step.
 * Several saves of the same file in a row are merged into one (only the newest text is written).
 */
object SafeWrite {
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "meloan-save").apply { isDaemon = true } }
    private val pending = ConcurrentHashMap<String, () -> String>()

    /** Saves in the background. [produce] runs on the save thread, so heavy work (building JSON) stays off the screen thread. */
    fun later(f: File, keepBackup: Boolean = false, produce: () -> String) {
        pending[f.path] = produce
        exec.execute {
            val p = pending.remove(f.path) ?: return@execute
            runCatching { now(f, p(), keepBackup) }.onFailure { CrashLog.record(it) }
        }
    }

    /** Saves right away on the calling thread. */
    fun now(f: File, text: String, keepBackup: Boolean = false) {
        f.parentFile?.mkdirs()
        val tmp = File(f.path + ".tmp")
        FileOutputStream(tmp).use { it.write(text.toByteArray()); runCatching { it.fd.sync() } }
        if (keepBackup && f.exists() && f.length() > 0) runCatching { f.copyTo(File(f.path + ".bak"), overwrite = true) }
        if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) error("save failed: ${f.name}") }
    }

    /** Waits (up to 3 s) until every save asked for so far is on disk: before the app restarts itself. */
    fun flush() { runCatching { exec.submit {}.get(3, TimeUnit.SECONDS) } }

    /** Reads a data file; if it is damaged ([parse] fails), the copy kept before the last save is used instead. */
    fun <T> read(f: File, parse: (String) -> T): T? =
        (if (f.exists()) runCatching { parse(f.readText()) }.getOrNull() else null)
            ?: File(f.path + ".bak").takeIf { it.exists() }?.let { b -> runCatching { parse(b.readText()) }.getOrNull() }
}
