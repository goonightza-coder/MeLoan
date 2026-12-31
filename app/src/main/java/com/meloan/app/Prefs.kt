package com.meloan.app

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import java.security.MessageDigest
import java.security.SecureRandom

/** ค่าตั้งของแอป เป็น state ที่เก็บใน SharedPreferences (ธง migratedVn ไว้ย้ายค่าเก่าเมื่อความหมายเปลี่ยน) */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("meloan_prefs", Context.MODE_PRIVATE)
    val lang: MutableState<String> = mutableStateOf(sp.getString("lang", "th") ?: "th")
    val notifyHour: MutableState<Int> = mutableStateOf(sp.getInt("notifyHour", 9))
    val showNamesInNotice: MutableState<Boolean> = mutableStateOf(sp.getBoolean("showNames", false))
    val defaultRate: MutableState<String> = mutableStateOf(sp.getString("defRate", "5") ?: "5")
    val defaultPenalty: MutableState<String> = mutableStateOf(sp.getString("defPen", "2") ?: "2")
    val company: MutableState<String> = mutableStateOf(sp.getString("company", "") ?: "")
    val ownerName: MutableState<String> = mutableStateOf(sp.getString("owner", "เจ้าของ") ?: "เจ้าของ")
    val secure: MutableState<Boolean> = mutableStateOf(sp.getBoolean("secure", true))
    fun setSecure(v: Boolean) { secure.value = v; sp.edit().putBoolean("secure", v).apply() }
    val defaultPeriods: MutableState<String> = mutableStateOf(sp.getString("defPeriods", "12") ?: "12")
    val defaultFreq: MutableState<Int> = mutableStateOf(sp.getInt("defFreq", 0))
    val defaultMethod: MutableState<Int> = mutableStateOf(sp.getInt("defMethod", 2))
    val defaultUpfront: MutableState<Boolean> = mutableStateOf(sp.getBoolean("defUpfront", true))
    /** ล็อกแอปด้วยลายนิ้วมือ ใบหน้า หรือ PIN ของเครื่อง */
    val appLock: MutableState<Boolean> = mutableStateOf(sp.getBoolean("appLock", true))
    fun setAppLock(v: Boolean) { appLock.value = v; sp.edit().putBoolean("appLock", v).apply() }
    /** รหัสเครื่อง 3 ตัว ต่อท้ายเลขใบเสร็จที่ออกตอนไม่มีเน็ต */
    val deviceCode: String get() = sp.getString("devCode", null) ?: Codec.newInviteCode().take(3).also { sp.edit().putString("devCode", it).apply() }
    val lastBackup: MutableState<Long> = mutableStateOf(sp.getLong("lastBackup", 0L))
    fun setLastBackup(v: Long) { lastBackup.value = v; sp.edit().putLong("lastBackup", v).apply() }
    val biometric: MutableState<Boolean> = mutableStateOf(sp.getBoolean("biometric", false))
    fun setBiometric(v: Boolean) { biometric.value = v; sp.edit().putBoolean("biometric", v).apply() }
    fun setLoanDefaults(periods: String, freq: Int, method: Int, upfront: Boolean) {
        defaultPeriods.value = periods; defaultFreq.value = freq; defaultMethod.value = method; defaultUpfront.value = upfront
        sp.edit().putString("defPeriods", periods).putInt("defFreq", freq).putInt("defMethod", method).putBoolean("defUpfront", upfront).apply()
    }
    /** บัญชีออนไลน์ที่เครื่องนี้ซิงค์ล่าสุด (เปลี่ยนบัญชี = สำรองข้อมูลแล้วรับจากระบบใหม่) */
    var cloudUid: String
        get() = sp.getString("cloudUid", "") ?: ""
        set(v) { sp.edit().putString("cloudUid", v).apply() }
    var lastNotifiedDay: Long
        get() = sp.getLong("lastNotifiedDay", -1L)
        set(v) { sp.edit().putLong("lastNotifiedDay", v).apply() }

    /** เลขใบแจ้งหนี้ INV-ปีพ.ศ.-nnnn  peek ไม่ใช้เลข  commit ใช้เลขไปแล้ว */
    fun peekInvoiceNo(day: Long): String { val y = java.time.LocalDate.ofEpochDay(day).year + 543; return "INV-$y-" + (sp.getInt("inv$y", 0) + 1).toString().padStart(4, '0') }
    fun commitInvoiceNo(no: String) {
        val y = no.split("-").getOrNull(1) ?: return; val n = no.substringAfterLast("-").toIntOrNull() ?: return
        if (sp.getInt("inv$y", 0) < n) sp.edit().putInt("inv$y", n).apply()
    }

    /** เครื่องอื่นใช้เลขใบแจ้งหนี้ถึง n แล้ว (ปี พ.ศ. y) */
    fun invoiceCount(y: Int): Int = sp.getInt("inv$y", 0)
    fun bumpInvoice(y: Int, n: Int) { if (sp.getInt("inv$y", 0) < n) sp.edit().putInt("inv$y", n).apply() }

    fun setLang(v: String) { lang.value = v; sp.edit().putString("lang", v).apply() }
    fun setNotifyHour(v: Int) { notifyHour.value = v; sp.edit().putInt("notifyHour", v).apply() }
    fun setShowNames(v: Boolean) { showNamesInNotice.value = v; sp.edit().putBoolean("showNames", v).apply() }
    fun setDefaults(rate: String, pen: String) {
        defaultRate.value = rate; defaultPenalty.value = pen
        sp.edit().putString("defRate", rate).putString("defPen", pen).apply()
    }
    fun setCompany(c: String, o: String) {
        company.value = c; ownerName.value = o
        sp.edit().putString("company", c).putString("owner", o).apply()
    }

    // ---- PIN: เก็บเฉพาะค่าแฮชพร้อม salt ไม่เก็บ PIN จริง ----
    val hasPin: Boolean get() = sp.getString("pinHash", null) != null
    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp.edit().putString("pinSalt", hex(salt)).putString("pinHash", hash(salt, pin)).apply()
    }
    fun clearPin() { setBiometric(false); sp.edit().remove("pinSalt").remove("pinHash").apply() }
    fun checkPin(pin: String): Boolean {
        val salt = sp.getString("pinSalt", null) ?: return false
        val h = sp.getString("pinHash", null) ?: return false
        return MessageDigest.isEqual(h.toByteArray(), hash(unhex(salt), pin).toByteArray())
    }
    private fun hash(salt: ByteArray, pin: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var d = salt + pin.toByteArray()
        repeat(5000) { d = md.digest(d) }   // ทำซ้ำเพื่อให้เดา PIN ช้าลง
        return hex(d)
    }
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
