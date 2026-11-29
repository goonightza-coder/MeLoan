package com.meloan.app

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * ระบบวินิจฉัย: เก็บเฉพาะ "ตัวเลขและลักษณะ" ห้ามมีชื่อลูกหนี้ เบอร์ เลขบัตร ที่อยู่ ยอดเงิน
 * ผู้ใช้คัดลอกรายงานแล้วส่งให้ AI เอง แอปไม่ส่งข้อมูลออกนอกเครื่อง
 */
object Diag {
    private val counters = ConcurrentHashMap<String, AtomicInteger>()
    private val notes = ConcurrentHashMap<String, String>()

    fun count(key: String) { counters.getOrPut(key) { AtomicInteger() }.incrementAndGet() }
    fun note(key: String, text: String) { notes[key] = scrub(text) }

    private val digits = Regex("""\d{9,}""")                  // เบอร์ / เลขบัตร / เลขบัญชี
    private val pathRx = Regex("""(?:/storage|/sdcard|/data/user|/data/data|/mnt|/document|/tree)/[^:\n"']*""")
    private val urlRx = Regex("""(?i)\b[a-z][a-z0-9+.-]{1,15}://\S+""")

    /** ลบเลขยาว (เบอร์ เลขบัตร) พาธไฟล์ และลิงก์ออกจากข้อความก่อนแสดง */
    fun scrub(s: String): String = s.replace(urlRx, "<link>").replace(pathRx, "<file>").replace(digits, "<num>")

    fun fullReport(): String {
        val sb = StringBuilder()
        sb.append("MeLoan ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n")
        sb.append("Android ${android.os.Build.VERSION.RELEASE} / API ${android.os.Build.VERSION.SDK_INT} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n")
        sb.append("lang=${App.prefs.lang.value} notifyHour=${App.prefs.notifyHour.value} pin=${App.prefs.hasPin}\n")
        sb.append("records: debtors=${Store.debtors.size} loans=${Store.loans.size} payments=${Store.payments.size} ")
        sb.append("collaterals=${Store.collaterals.size} contacts=${Store.contacts.size} audit=${Store.audit.size} trash=${Store.trash.size}\n")
        sb.append("storage: ${Storage.report()}\n")
        if (counters.isNotEmpty()) { sb.append("--- counters ---\n"); counters.toSortedMap().forEach { (k, v) -> sb.append("$k=${v.get()}\n") } }
        if (notes.isNotEmpty()) { sb.append("--- notes ---\n"); notes.toSortedMap().forEach { (k, v) -> sb.append("$k: $v\n") } }
        sb.append("--- errors (last 10) ---\n").append(CrashLog.historyText())
        return sb.toString()
    }
}
