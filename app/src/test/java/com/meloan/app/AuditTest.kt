package com.meloan.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class AuditTest {
    private fun e(action: String, cat: String = "", act: String = "", who: String = "ภิรญา", d: List<AuditDetail> = emptyList()) =
        AuditEntry(1L, who, action, cat, act, d)

    @Test fun legacyEntriesAreClassified() {
        assertEquals("pay" to "void", Audit.classify("ยกเลิกรายการรับเงิน RC-2569-0011"))
        assertEquals("pay" to "add", Audit.classify("รับเงิน RC-2569-0001 สัญญา x งวด 2 (ย้อนหลัง)"))
        assertEquals("pay" to "add", Audit.classify("คืนต้น RC-1 สัญญา x"))
        assertEquals("exp" to "del", Audit.classify("ลบหมวดรายจ่าย ค่าน้ำมัน"))
        assertEquals("exp" to "void", Audit.classify("ยกเลิกรายจ่าย e1"))
        assertEquals("wallet" to "void", Audit.classify("ยกเลิกการโอน t1"))
        assertEquals("wallet" to "add", Audit.classify("โอนระหว่างกระเป๋า t1"))
        assertEquals("cap" to "add", Audit.classify("ถอนกำไร"))
        assertEquals("loan" to "void", Audit.classify("ยกเลิกสัญญา L1"))
        assertEquals("loan" to "edit", Audit.classify("ปิดสัญญา L1 (ลดยอด/ยกหนี้)"))
        assertEquals("loan" to "add", Audit.classify("สร้างสัญญา L1 ของลูกหนี้ D1"))
        assertEquals("debtor" to "del", Audit.classify("ลบลูกหนี้ D1"))
        assertEquals("debtor" to "edit", Audit.classify("แก้ข้อมูลลูกหนี้ D1"))
        assertEquals("coll" to "edit", Audit.classify("แก้หลักประกัน C1"))
        assertEquals("set" to "edit", Audit.classify("อะไรก็ไม่รู้"))
    }

    @Test fun newEntriesUseStoredCategory() {
        val a = e("รับเงิน · มาลี", "pay", "add")
        assertEquals("pay", Audit.catOf(a)); assertEquals("add", Audit.actOf(a))
        val old = e("ยกเลิกสัญญา L1")
        assertEquals("loan", Audit.catOf(old)); assertEquals("void", Audit.actOf(old))
    }

    @Test fun diffKeepsOnlyChangedFields() {
        val d = Audit.diff(Triple("ดอกเบี้ย", "3%", "5%"), Triple("ชื่อ", "มาลี", "มาลี "), Triple("หมายเหตุ", "", "โทรวันที่ 5"))
        assertEquals(2, d.size)
        assertEquals(AuditDetail("ดอกเบี้ย", "3%", "5%"), d[0])
        assertEquals(AuditDetail("หมายเหตุ", "-", "โทรวันที่ 5"), d[1])
    }

    @Test fun filtersByActionGroupCategoryPersonAndSearch() {
        val list = listOf(
            e("ยกเลิกใบเสร็จ RC-2569-0011 · วิชัย", "pay", "void", "นภธร", listOf(AuditDetail("ยอด", "฿ 12,400"))),
            e("ลบลูกหนี้ · สมศักดิ์", "debtor", "del", "นภธร"),
            e("รับเงิน · มาลี", "pay", "add", "ภิรญา", listOf(AuditDetail("ใบเสร็จ", "RC-2569-0014"))),
            e("แก้เงื่อนไขสัญญา · วิชัย", "loan", "edit", "นภธร", listOf(AuditDetail("ดอกเบี้ย", "3%", "5%"))))
        fun n(act: String = "", cat: String = "", who: String = "", q: String = "") = list.count { Audit.matches(it, act, cat, who, q) }
        assertEquals(4, n())
        assertEquals(2, n(act = "del"))              // void + del รวมกัน
        assertEquals(1, n(act = "del", cat = "pay"))
        assertEquals(3, n(who = "นภธร"))
        assertEquals(1, n(q = "RC-2569-0014"))       // ค้นในรายละเอียด
        assertEquals(2, n(q = "วิชัย"))
        assertEquals(1, n(q = "5%"))                 // ค้นค่าหลังแก้
        assertEquals(0, n(act = "restore"))
        val byAct = Audit.countBy(list) { Audit.actGroup(Audit.actOf(it)) }
        assertEquals(2, byAct["del"]); assertEquals(1, byAct["add"]); assertEquals(1, byAct["edit"])
    }

    @Test fun auditJsonRoundTripAndOldFormat() {
        val a = AuditEntry(99L, "นภธร", "แก้เบอร์ · สมชาย", "debtor", "edit", listOf(AuditDetail("เบอร์โทร", "081", "082"), AuditDetail("ยอด", "฿ 1")), "D1")
        val b = Json.auditOf(JSONObject(Json.audit(a).toString()))
        assertEquals(a, b)
        assertNull(b.details[1].after)
        val old = Json.auditOf(JSONObject("{\"at\":5,\"who\":\"x\",\"action\":\"ลบลูกหนี้ D1\"}"))
        assertEquals("", old.cat); assertTrue(old.details.isEmpty()); assertEquals("debtor", Audit.catOf(old))
    }

    @Test fun voidInfoSurvivesJson() {
        val p = Payment("P1", "L1", 1, BigDecimal("100"), BigDecimal.ZERO, 1L, "cash", "", "a", "RC-1", true, voidBy = "นภธร", voidAt = 7L, voidReason = "กรอกผิด")
        assertEquals(p, Json.paymentOf(JSONObject(Json.payment(p).toString())))
        val old = Json.paymentOf(JSONObject("{\"id\":\"P2\",\"loanId\":\"L1\",\"amount\":\"5\"}"))
        assertEquals("", old.voidBy); assertEquals(0L, old.voidAt); assertFalse(old.voided)
        val x = TrashItem("t1", "debtor", 3L, "นภธร", "ลูกหนี้ · สมศักดิ์", "ไม่มีสัญญา", "{\"id\":\"D9\"}")
        assertEquals(x, Json.trashOf(JSONObject(Json.trash(x).toString())))
    }
}
