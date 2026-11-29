package com.meloan.app

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/** รูปแบบแสดงผล: วันที่ใช้ปี พ.ศ. (ภาษาไทย) หรือ ค.ศ. (อังกฤษ) ตัวเงินคั่นหลักพัน */
object Fmt {
    fun money(b: BigDecimal): String {
        val f = DecimalFormat(if (b.stripTrailingZeros().scale() <= 0) "#,##0" else "#,##0.00")
        return f.format(b)
    }
    private fun yr(y: Int) = if (App.prefs.lang.value == "en") y else y + 543
    fun date(day: Long): String {
        val d = LocalDate.ofEpochDay(day)
        return "%02d/%02d/%d".format(d.dayOfMonth, d.monthValue, yr(d.year))
    }
    fun dateTime(millis: Long): String {
        val d = Date(millis)
        val day = SimpleDateFormat("dd/MM", Locale.US).format(d)
        val y = SimpleDateFormat("yyyy", Locale.US).format(d).toInt()
        return "$day/${yr(y)} " + SimpleDateFormat("HH:mm", Locale.US).format(d)
    }
    fun monthRate(l: Loan) = Calc.monthlyRate(l.ratePct, l.freq).toPlainString() + "% " + t("ต่อเดือน", "per month")
    fun perPeriod(freq: Int) = when (freq) { 2 -> t("ต่อวัน", "per day"); 1 -> t("ต่อสัปดาห์", "per week"); else -> t("ต่อเดือน", "per month") }
    fun freqName(freq: Int) = when (freq) { 2 -> t("งวด (รายวัน)", "daily installments"); 1 -> t("งวด (รายสัปดาห์)", "weekly installments"); else -> t("งวด (รายเดือน)", "monthly installments") }
    /** เลขงวดสำหรับแสดง (งวดปิดสัญญาแสดงเป็นคำ) */
    fun inst(no: Int) = if (no == Calc.CLOSE_NO) t("ปิดสัญญา", "Close") else "$no"
    fun methodOf(l: Loan) = if (l.openEnded) t("จ่ายแต่ดอก ไม่กำหนดงวด", "interest only, open-ended") else method(l.method)
    fun method(m: Int) = when (m) { 2 -> t("จ่ายแต่ดอก คืนต้นท้ายสัญญา", "interest only, principal at end"); 1 -> t("ลดต้นลดดอก", "reducing balance"); else -> t("ดอกคงที่", "flat") }
    val collTypes = listOf("car", "moto", "land", "gold", "other")
    fun collType(code: String) = when (code) { "car" -> t("รถยนต์", "Car"); "moto" -> t("รถจักรยานยนต์", "Motorcycle"); "land" -> t("ที่ดิน/อสังหาริมทรัพย์", "Land / property"); "gold" -> t("ทองหรือทรัพย์สิน", "Gold / assets"); else -> t("เอกสาร/อื่นๆ", "Documents / other") }
    fun collStatus(s: String) = when (s) { "returned" -> t("คืนแล้ว", "Returned"); "seized" -> t("ยึดแล้ว", "Seized"); else -> t("ถือไว้", "Held") }
    fun riskName(r: Int) = when (r) { 0 -> t("ปกติ", "Normal"); 1 -> t("เฝ้าระวัง", "Watch"); 2 -> t("ค้างนาน", "Long overdue"); else -> t("เสี่ยงสูง", "High risk") }
}
