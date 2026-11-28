package com.meloan.app

import java.math.BigDecimal

/** ข้อมูลสมมุติสำหรับทดลองแอป ทุกรายการมีรหัสขึ้นต้น demo- เพื่อลบออกได้โดยไม่แตะข้อมูลจริง */
object Demo {
    private fun bd(s: String) = BigDecimal(s)
    private fun ms(day: Long): Long = java.time.LocalDate.ofEpochDay(day).atTime(10, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    class Data(val debtors: List<Debtor>, val loans: List<Loan>, val payments: List<Payment>, val collaterals: List<Collateral>, val capital: List<CapitalEntry>)

    /** สร้างชุดข้อมูลสมมุติโดยอ้างอิงวันนี้ (today = epoch day) ไม่เขียนลงเครื่อง */
    fun build(today: Long): Data {
        val tag = " (ตัวอย่าง)"
        val names = listOf("สมชาย ตัวอย่างดี", "มาลี สมมุติ", "วิชัย ทดลอง", "นภา ใจเย็น", "ประเสริฐ ตัวอย่าง", "อรทัย จำลอง")
        val ds = names.mapIndexed { i, n ->
            Debtor("demo-D${i + 1}", n + tag, "08${i}-000-000${i}", "ที่อยู่สมมุติ ${i + 1}", "", "อาชีพสมมุติ", "", "", "ข้อมูลสมมุติ ลบได้ในหน้าตั้งค่า", "", ms(today - 120))
        }
        fun loan(i: Int, p: String, monthly: String, method: Int, n: Int, freq: Int, startAgo: Long, up: Boolean = false, fee: String = "0") =
            Loan("demo-L$i", "demo-D$i", bd(p), Calc.periodRate(bd(monthly), freq), method, n, freq, today - startAgo, bd(fee), BigDecimal.ZERO, "ข้อมูลสมมุติ", ms(today - startAgo), up)
        val ls = listOf(
            loan(1, "20000", "3", 2, 12, 0, 75, up = true),          // จ่ายแต่ดอก หักดอกงวดแรก  ปกติ
            loan(2, "5000", "3", 2, 6, 0, 100, fee = "100"),         // จ่ายแต่ดอก ไม่หัก  เกินกำหนด
            loan(3, "30000", "3", 0, 12, 0, 140),                    // ดอกคงที่ รายเดือน  จ่ายตามกำหนด
            loan(4, "8000", "3", 1, 8, 1, 35),                       // ลดต้นลดดอก รายสัปดาห์  ครบวันนี้
            loan(5, "3000", "3", 2, 30, 2, 22),                      // รายวัน จ่ายแต่ดอก  จ่ายบางส่วน
            loan(6, "6000", "3", 0, 3, 0, 95)                        // ดอกคงที่ 3 งวด จ่ายครบ
        )
        val pays = ArrayList<Payment>(); var rc = 0
        fun pay(l: Loan, no: Int, amt: BigDecimal, day: Long) {
            if (amt.signum() <= 0) return
            rc++
            pays.add(Payment("demo-P$rc", l.id, no, amt, BigDecimal.ZERO, ms(day), "cash", "ข้อมูลสมมุติ", "demo", "DM-" + rc.toString().padStart(4, '0')))
        }
        /** จ่ายงวด 1..k เต็มจำนวนในวันครบกำหนด (ไม่เกินวันนี้) */
        fun payFirst(l: Loan, k: Int) = Calc.schedule(l).take(k).forEach { if (it.due <= today) pay(l, it.no, it.amount, it.due) }
        payFirst(ls[0], 2)   // งวด 1 = 0 บาท (หักดอกแล้ว) งวด 2 จ่าย
        payFirst(ls[1], 1)   // งวด 2+ ค้าง
        payFirst(ls[2], 4)
        payFirst(ls[3], 4)   // งวดสุดท้ายที่ครบกำหนดวันนี้ยังไม่จ่าย
        payFirst(ls[4], 12)
        run { val s = Calc.schedule(ls[4]).getOrNull(12); if (s != null && s.due <= today) pay(ls[4], s.no, (s.amount / BigDecimal(2)).setScale(2, java.math.RoundingMode.HALF_UP), s.due) }
        payFirst(ls[5], 3)
        val cols = listOf(
            Collateral("demo-C1", "demo-D1", "demo-L1", "car", "รถยนต์สมมุติ ปี 2018", "กข 1234", bd("250000"), "held", emptyList(), ms(today - 75)),
            Collateral("demo-C2", "demo-D3", "demo-L3", "land", "ที่ดินสมมุติ 1 ไร่", "โฉนด 0000", bd("500000"), "held", emptyList(), ms(today - 140)),
            Collateral("demo-C3", "demo-D6", "demo-L6", "gold", "ทองสมมุติ 2 บาท", "", bd("60000"), "returned", emptyList(), ms(today - 95))
        )
        val cap = listOf(
            CapitalEntry("demo-K1", ms(today - 150), bd("300000"), "เงินทุนตั้งต้น (สมมุติ)", 0),
            CapitalEntry("demo-K2", ms(today - 60), bd("100000"), "เพิ่มเงินทุน (สมมุติ)", 0),
            CapitalEntry("demo-K3", ms(today - 10), bd("-3000"), "ถอนกำไร (สมมุติ)", 1)
        )
        return Data(ds, ls, pays, cols, cap)
    }

    fun insert(): Boolean {
        if (Store.hasDemo()) return false
        val d = build(Calc.today())
        Store.addDemo(d.debtors, d.loans, d.payments, d.collaterals, d.capital)
        return true
    }

    fun remove() = Store.removeDemo()
}
