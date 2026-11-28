package com.meloan.app

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** เก็บ stack trace ของ crash ไว้แสดง (และคัดลอก) ตอนเปิดแอปครั้งถัดไป ไม่เก็บชื่อลูกหนี้หรือยอดเงิน */
object CrashLog {
    private lateinit var file: File
    private lateinit var history: File
    var lastCrash by mutableStateOf<String?>(null)

    fun install(ctx: Context) {
        file = File(ctx.filesDir, "last_crash.txt")
        history = File(ctx.filesDir, "crash_history.txt")
        if (file.exists()) { lastCrash = runCatching { file.readText() }.getOrNull(); file.delete() }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e ->
            runCatching { val d = describe(e, th.name); file.writeText(d); addHistory("CRASH", d) }
            previous?.uncaughtException(th, e)
        }
    }

    private var lastSig = ""
    private var lastSigAt = 0L
    /** บันทึกข้อผิดพลาดที่จับได้โดยไม่ปิดแอป (ข้อผิดพลาดเดิมซ้ำใน 1 นาทีบันทึกครั้งเดียว) */
    fun record(e: Throwable) {
        runCatching {
            if (!::file.isInitialized) return
            val d = describe(e, Thread.currentThread().name)
            if (!file.exists()) file.writeText(d + "\n(caught, app kept running)")
            val sig = e.javaClass.name + (e.stackTrace.firstOrNull()?.toString() ?: "")
            val now = System.currentTimeMillis()
            synchronized(this) { if (sig == lastSig && now - lastSigAt < 60_000) return; lastSig = sig; lastSigAt = now }
            addHistory("caught", d)
        }
    }

    private const val SEP = "\n=====\n"
    private fun addHistory(kind: String, d: String) {
        runCatching {
            val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())
            val old = if (history.exists()) history.readText().split(SEP).filter { it.isNotBlank() } else emptyList()
            history.writeText((old + "$stamp · $kind\n" + d.take(3000)).takeLast(10).joinToString(SEP))
        }
    }
    fun historyText(): String = runCatching { if (::history.isInitialized && history.exists()) history.readText().ifBlank { null } else null }.getOrNull() ?: "(none)"
    fun clearHistory() { runCatching { if (::history.isInitialized) history.delete() } }

    private fun describe(e: Throwable, thread: String) =
        "MeLoan ${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            "thread: $thread\n" + Diag.scrub(e.stackTraceToString().take(6000))
}
