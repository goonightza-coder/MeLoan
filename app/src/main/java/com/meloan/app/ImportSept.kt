package com.meloan.app

import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

/**
 * นำเข้ารายจ่ายจากไฟล์ Excel (ตาราง "สรุปค่าใช้จ่าย ก.ย." 15 รายการ รวม 24,543 บาท จ่ายโดยแม่) ครั้งเดียวในรุ่น 3.1
 * ทำบนเครื่องเจ้าของ หลังได้ข้อมูลรายจ่ายล่าสุดจากระบบแล้ว (รหัส imp-E ไม่ซ้ำ จึงไม่นำเข้าซ้ำแม้มีหลายเครื่อง)
 * ลงวันที่ 1 ก.ย. 2569 หักจากกำไร เข้ากระเป๋าหลัก  รุ่นถัดไปลบไฟล์นี้ออก
 */
object ImportSept {
    val rows = listOf(
        "รายสัปดาห์แม่" to 1800, "ดอกป้าตุ่ม" to 1500, "A4" to 260, "แก๊ส" to 480, "พี่เอก" to 200,
        "รายสัปดาห์แม่" to 1800, "เงินกู้เกด" to 4400, "ค่าน้ำมันโดม" to 900, "ค่ากินลุงเก่ง" to 803, "รายสัปดาห์แม่" to 1800,
        "ค่ากับข้าว" to 1000, "รายสัปดาห์แม่" to 1800, "ดอกเบี้ยพี่ปู" to 4000, "ค่าบัตรเครดิตป้าตุ่ม" to 2600,
        "ค่าดอกเบี้ยออมสินแม่ (13,000)" to 1200)

    fun catOf(item: String): String = when {
        item.startsWith("รายสัปดาห์") -> "รายสัปดาห์แม่"
        item.contains("ดอก") -> "ดอกเบี้ยจ่าย"
        item.contains("บัตรเครดิต") || item.startsWith("เงินกู้") -> "หนี้สิน"
        item.contains("น้ำมัน") -> "ค่าน้ำมัน"
        item.contains("กิน") || item.contains("กับข้าว") -> "ค่าอาหาร"
        else -> "อื่นๆ"
    }

    fun build(): List<Expense> {
        val base = LocalDate.of(2026, 9, 1).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return rows.mapIndexed { i, (item, amt) ->
            Expense("imp-E${i + 1}", base + i * 60_000L, BigDecimal(amt).setScale(2), catOf(item),
                "$item · จ่ายโดยแม่ · นำเข้าจากไฟล์ Excel (สรุปค่าใช้จ่าย ก.ย.)", from = 0, wallet = "")
        }
    }

    private var checked = false

    /** Sync เรียกเมื่อได้รายจ่ายจากระบบ (ไม่ใช่จากแคช) */
    fun runOnce() {
        if (checked || !Cloud.isOwner || !Sync.active) return
        checked = true
        if (Store.expenses.any { it.id.startsWith("imp-E") }) return
        Store.importExpenses(build())
    }
}
