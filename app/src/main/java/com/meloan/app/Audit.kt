package com.meloan.app

/**
 * หมวดหมู่และตัวกรองของประวัติการแก้ไข (ไม่แตะ Android ทดสอบได้)
 * ประเภทข้อมูล (cat): pay เงินรับ · exp รายจ่าย · wallet กระเป๋า/โอน · cap เงินทุน · loan สัญญา · debtor ลูกหนี้ · coll หลักประกัน · set ตั้งค่า
 * การกระทำ (act): add เพิ่ม · edit แก้ไข · void ยกเลิก · del ลบ · restore กู้คืน
 */
object Audit {
    val CATS = listOf("pay", "exp", "wallet", "cap", "loan", "debtor", "coll", "set")
    /** กลุ่มการกระทำในตัวกรอง: ลบ/ยกเลิก รวม void กับ del */
    val ACT_GROUPS = listOf("add", "edit", "del", "restore")

    fun actGroup(act: String): String = if (act == "void") "del" else act

    /** หมวด/การกระทำของรายการ (รายการเก่าที่ไม่มี cat ใช้เดาจากข้อความ) */
    fun catOf(a: AuditEntry): String = a.cat.ifEmpty { classify(a.action).first }
    fun actOf(a: AuditEntry): String = a.act.ifEmpty { classify(a.action).second }

    /** เดาหมวดจากข้อความของรายการก่อนรุ่น 2.14 */
    fun classify(action: String): Pair<String, String> {
        val s = action.trim()
        fun p(vararg k: String) = k.any { s.startsWith(it) }
        return when {
            p("ยกเลิกรายการรับเงิน") -> "pay" to "void"
            p("รับเงิน", "คืนต้น") -> "pay" to "add"
            p("ยกเลิกรายจ่าย") -> "exp" to "void"
            p("ลบหมวดรายจ่าย") -> "exp" to "del"
            p("บันทึกรายจ่าย", "เพิ่มหมวดรายจ่าย") -> "exp" to "add"
            p("ยกเลิกการโอน") -> "wallet" to "void"
            p("แก้กระเป๋า") -> "wallet" to "edit"
            p("โอนระหว่างกระเป๋า", "เพิ่มกระเป๋า") -> "wallet" to "add"
            p("ใส่เงินทุน", "ถอนเงินทุน", "ถอนกำไร") -> "cap" to "add"
            p("ยกเลิกสัญญา") -> "loan" to "void"
            p("สร้างสัญญา") -> "loan" to "add"
            p("แก้สัญญา", "ปิดสัญญา", "เปิดสัญญา") -> "loan" to "edit"
            p("ลบลูกหนี้") -> "debtor" to "del"
            p("แก้ข้อมูลลูกหนี้") -> "debtor" to "edit"
            p("เพิ่มลูกหนี้", "บันทึกการติดต่อ") -> "debtor" to "add"
            p("แก้หลักประกัน") -> "coll" to "edit"
            p("เพิ่มหลักประกัน") -> "coll" to "add"
            p("ลบข้อมูลสมมุติ") -> "set" to "del"
            p("ใส่ข้อมูลสมมุติ") -> "set" to "add"
            else -> "set" to "edit"
        }
    }

    /** เทียบค่าเก่า/ใหม่ เก็บเฉพาะช่องที่เปลี่ยน  ค่าว่างแสดงเป็น "-" */
    fun diff(vararg fields: Triple<String, String, String>): List<AuditDetail> =
        fields.filter { it.second.trim() != it.third.trim() }.map { AuditDetail(it.first, it.second.trim().ifEmpty { "-" }, it.third.trim().ifEmpty { "-" }) }

    /** กรอง: act = "" หรือกลุ่มการกระทำ, cat = "" หรือประเภท, who = "" หรือชื่อ, q = คำค้น (ชื่อ เลขใบเสร็จ ฯลฯ) */
    fun matches(a: AuditEntry, act: String, cat: String, who: String, q: String): Boolean {
        if (act.isNotEmpty() && actGroup(actOf(a)) != act) return false
        if (cat.isNotEmpty() && catOf(a) != cat) return false
        if (who.isNotEmpty() && a.who != who) return false
        val k = q.trim()
        if (k.isEmpty()) return true
        return a.action.contains(k, true) || a.who.contains(k, true) || a.details.any { it.value.contains(k, true) || (it.after?.contains(k, true) ?: false) }
    }

    /** จำนวนรายการต่อค่า (ใช้แสดงตัวเลขบนปุ่มกรอง) */
    fun countBy(list: List<AuditEntry>, key: (AuditEntry) -> String): Map<String, Int> = list.groupingBy(key).eachCount()
}
