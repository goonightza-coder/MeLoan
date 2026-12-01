package com.meloan.app

import java.math.BigDecimal

/**
 * นำเข้าข้อมูลจากไฟล์ Excel (ImportData) ครั้งเดียวตอนเปิดแอปรุ่น 2.14: ลบข้อมูลสมมุติก่อน แล้วใส่ลูกหนี้ สัญญา ใบเสร็จ เงินทุน
 * รหัสขึ้นต้น imp-  รุ่นถัดไปลบโค้ดส่วนนี้ออก (ข้อมูลที่นำเข้าแล้วอยู่ในเครื่องต่อไป)
 */
object Importer {
    class Result(val debtors: List<Debtor>, val loans: List<Loan>, val payments: List<Payment>, val capital: List<CapitalEntry>)

    private fun ms(day: Long): Long = java.time.LocalDate.ofEpochDay(day).atTime(10, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun rows(s: String) = s.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { it.split("|") }

    /** สร้างข้อมูลจาก ImportData (ไม่แตะเครื่อง ทดสอบได้) */
    fun build(now: Long = System.currentTimeMillis()): Result {
        val ds = rows(ImportData.debtors).map { Debtor(it[0], it[1], "", "", "", "", "", "", "นำเข้าจากไฟล์ Excel", "", now) }
        val ls = rows(ImportData.loans).map { c ->
            Loan(c[0], c[1], BigDecimal(c[2]), BigDecimal(c[3]), 2, 1, 0, c[5].toLong(), BigDecimal.ZERO, BigDecimal.ZERO, c[6], now,
                upfront = c[4] == "1", openEnded = true)
        }
        var n = 0
        val ps = rows(ImportData.payments).map { c ->
            n++
            Payment("imp-P$n", c[0], c[1].toInt(), BigDecimal(c[2]), BigDecimal.ZERO, ms(c[3].toLong()), "cash",
                if (c[4] == "1") "ปรับยอดค้างดอกให้ตรงไฟล์ Excel" else "นำเข้าจากไฟล์ Excel", "นำเข้า", "IM-" + n.toString().padStart(4, '0'))
        }
        val cap = listOf(CapitalEntry("imp-K1", ms(java.time.LocalDate.of(2025, 4, 1).toEpochDay()), BigDecimal(ImportData.CAPITAL), ImportData.CAPITAL_NOTE, 0))
        return Result(ds, ls, ps, cap)
    }

    fun runOnce() {
        if (App.prefs.importedExcel) return
        if (Store.debtors.any { it.id.startsWith("imp-") }) { App.prefs.importedExcel = true; return }
        if (Store.hasDemo()) Store.removeDemo()
        val r = build()
        Store.importBulk(r.debtors, r.loans, r.payments, r.capital)
        App.prefs.importedExcel = true
    }
}
