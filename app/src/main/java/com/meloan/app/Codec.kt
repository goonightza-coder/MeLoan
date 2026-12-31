package com.meloan.app

import org.json.JSONArray
import org.json.JSONObject

/** แปลง JSON ของแอป ↔ Map ของ Firestore และสร้างข้อความมาตรฐาน (เรียงคีย์) ไว้เทียบว่าข้อมูลเปลี่ยนไหม  ไม่แตะ Firebase ทดสอบได้ */
object Codec {
    fun toMap(o: JSONObject): Map<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        val it = o.keys(); while (it.hasNext()) { val k = it.next(); m[k] = plain(o.opt(k)) }
        return m
    }
    private fun plain(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is JSONObject -> toMap(v)
        is JSONArray -> (0 until v.length()).map { plain(v.opt(it)) }
        is Int -> v.toLong()
        is Short -> v.toLong()
        is Float -> v.toDouble()
        is java.math.BigDecimal -> v.toPlainString()
        else -> v
    }
    fun toJson(m: Map<String, Any?>): JSONObject { val o = JSONObject(); m.forEach { (k, v) -> o.put(k, wrap(v)) }; return o }
    private fun wrap(v: Any?): Any? = when (v) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject().also { o -> v.forEach { (k, x) -> o.put(k.toString(), wrap(x)) } }
        is List<*> -> JSONArray().also { a -> v.forEach { a.put(wrap(it)) } }
        else -> v
    }
    /** ข้อความมาตรฐาน: คีย์เรียงตามตัวอักษร ตัวเลขจำนวนเต็มไม่สนชนิด */
    fun canon(v: Any?): String = when (v) {
        null, JSONObject.NULL -> "null"
        is JSONObject -> v.keys().asSequence().toList().sorted().joinToString(",", "{", "}") { JSONObject.quote(it) + ":" + canon(v.opt(it)) }
        is JSONArray -> (0 until v.length()).joinToString(",", "[", "]") { canon(v.opt(it)) }
        is String -> JSONObject.quote(v)
        is Double, is Float -> v.toString()
        is Number -> v.toLong().toString()
        else -> v.toString()
    }
    /** รหัสเอกสารของประวัติการแก้ไข (รายการไม่มี id ของตัวเอง) */
    fun auditId(a: AuditEntry): String = "a" + a.at + "-" + Integer.toHexString((a.who + "|" + a.action + "|" + a.ref).hashCode())

    private const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    fun newInviteCode(rnd: java.util.Random = java.security.SecureRandom()): String = (1..8).map { CODE_CHARS[rnd.nextInt(CODE_CHARS.length)] }.joinToString("")
    /** โค้ดที่ผู้ใช้พิมพ์ (ตัวเล็ก ขีด เว้นวรรค) → รูปแบบที่เก็บ */
    fun normCode(s: String): String = s.uppercase().filter { it in CODE_CHARS }
    fun showCode(c: String): String = if (c.length == 8) c.take(4) + "-" + c.drop(4) else c

    /** เลขใบเสร็จถัดไป = เลขมากสุดของปีนั้น + 1 (ไม่ใช้การนับ เพราะหลายเครื่องอาจลบ/ยกเลิกต่างกัน) */
    /** เลขใบเสร็จที่ซ้ำกัน (เกิดได้เมื่อสองเครื่องออกใบเสร็จตอนออฟไลน์พร้อมกัน) เรียงตามเลข */
    fun duplicateReceipts(nos: List<String>): List<String> =
        nos.filter { it.isNotBlank() }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.sorted()

    /** suffix: รหัสเครื่อง ใช้เมื่อออกใบเสร็จตอนไม่มีเน็ต กันเลขซ้ำกับเครื่องอื่น */
    fun nextReceipt(existing: List<String>, yearBE: Int, suffix: String = ""): String {
        val pre = "RC-$yearBE-"
        val max = existing.filter { it.startsWith(pre) }.mapNotNull { it.removePrefix(pre).substringBefore("-").toIntOrNull() }.maxOrNull() ?: 0
        return pre + (max + 1).toString().padStart(4, '0') + if (suffix.isEmpty()) "" else "-$suffix"
    }
}
