package com.meloan.app

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

data class Debtor(
    val id: String, val name: String, val phone: String, val address: String, val idCard: String,
    val job: String, val income: String, val emergency: String, val note: String, val photo: String, val createdAt: Long
)

/** method: 0 = ดอกคงที่, 1 = ลดต้นลดดอก, 2 = จ่ายแต่ดอก คืนต้นงวดสุดท้าย  freq: 0 = รายเดือน, 1 = รายสัปดาห์, 2 = รายวัน  ratePct = % ต่องวด
 *  upfront (ใช้กับ method 2): หักดอกงวดแรกจากยอดที่ให้ยืมตั้งแต่วันปล่อย */
data class Loan(
    val id: String, val debtorId: String, val principal: BigDecimal, val ratePct: BigDecimal, val method: Int,
    val periods: Int, val freq: Int, val startDay: Long, val fee: BigDecimal, val penaltyPct: BigDecimal,
    val note: String, val createdAt: Long, val upfront: Boolean = false,
    /** สัญญาจ่ายแต่ดอกไม่กำหนดงวด (method 2): มีงวดดอกขึ้นเรื่อยๆ จนกว่าจะคืนต้นครบ  periods ไม่ใช้ */
    val openEnded: Boolean = false,
    /** กระเป๋าที่จ่ายเงินออก ("" = กระเป๋าหลัก) */
    val wallet: String = "",
    /** วันที่ปิดสัญญา (-1 = ยังไม่ปิด) งวดที่ครบหลังวันนี้ถูกตัดทิ้ง ยอดที่ยังค้างหลังปิดถือว่ายกให้ */
    val closedDay: Long = -1L,
    /** 0 = รับเงินปิดครบ  1 = ลดยอด / ยกหนี้ */
    val closeMode: Int = 0,
    val closeNote: String = "",
    /** ยกเลิกสัญญา (บันทึกผิด) ไม่นับในยอดใดๆ */
    val voided: Boolean = false,
    val voidBy: String = "", val voidAt: Long = 0L, val voidReason: String = "",
    /** พักชำระ (เก็บทุกครั้ง รวมที่ยกเลิกแล้ว) */
    val pauses: List<LoanPause> = emptyList(),
    /** นัดวันจ่าย (-1 = ไม่มีนัด) และเวลาที่จด  เมื่อมีการรับเงินหลังจากจด ถือว่านัดจบแล้ว */
    val promiseDay: Long = -1L, val promiseAt: Long = 0L
) {
    val isClosed: Boolean get() = closedDay >= 0
    val activePauses: List<LoanPause> get() = pauses.filter { !it.cancelled }
}

/** พักชำระงวด from .. from+count-1  withInterest = true: ดอก (และต้น) ของงวดที่พักไปรวมจ่ายที่งวด from+count
 *  false: ดอกของงวดที่พักยกเว้น (ต้นของงวดนั้นถ้ามีไปรวมที่งวด from+count)  วันครบกำหนดและเงินต้นรวมไม่เปลี่ยน */
data class LoanPause(val id: String, val from: Int, val count: Int, val withInterest: Boolean, val reason: String, val at: Long, val by: String,
                     val cancelled: Boolean = false, val cancelBy: String = "", val cancelAt: Long = 0L) {
    val to: Int get() = from + count - 1
    fun covers(no: Int) = no in from..to
}

/** เงินทุนของบริษัท: amount เป็นบวก = ใส่เพิ่ม, ลบ = ถอนออก (เพิ่มอย่างเดียว ถ้าผิดให้บันทึกรายการกลับ) */
/** kind: 0 = เงินทุน, 1 = กำไร (ถอนกำไรออก) */
data class CapitalEntry(val id: String, val at: Long, val amount: BigDecimal, val note: String, val kind: Int = 0, val wallet: String = "")

/** กระเป๋าเงิน/บัญชี  type: 0 เงินสด 1 บัญชีธนาคาร 2 อื่นๆ */
data class Wallet(val id: String, val name: String, val type: Int, val bank: String, val accNo: String, val createdAt: Long)

/** โอนเงินระหว่างกระเป๋า (ไม่กระทบเงินรวม/ทุน/กำไร)  เพิ่มอย่างเดียว ผิดให้ voided */
data class Transfer(val id: String, val at: Long, val from: String, val to: String, val amount: BigDecimal, val note: String, val voided: Boolean = false,
                    val voidBy: String = "", val voidAt: Long = 0L, val voidReason: String = "")

/** รายการรับเงินเป็นแบบ "เพิ่มอย่างเดียว" ไม่เขียนทับ ถ้าผิดให้ voided = true (ไม่นับในยอด) แล้วบันทึกใหม่ */
data class Payment(
    val id: String, val loanId: String, val instNo: Int, val amount: BigDecimal, val penaltyPart: BigDecimal,
    val at: Long, val channel: String, val note: String, val by: String, val receiptNo: String, val voided: Boolean = false,
    /** true = คืนต้น (สัญญาไม่กำหนดงวด) instNo = 0, amount = ต้นที่คืน */
    val principalPay: Boolean = false,
    /** กระเป๋าที่เงินเข้า ("" = กระเป๋าหลัก) */
    val wallet: String = "",
    /** ใครยกเลิก เมื่อไร เพราะอะไร */
    val voidBy: String = "", val voidAt: Long = 0L, val voidReason: String = ""
)

/** status: held / returned / seized */
data class Collateral(
    val id: String, val debtorId: String, val loanId: String, val type: String, val desc: String, val regNo: String,
    val value: BigDecimal, val status: String, val photos: List<String>, val createdAt: Long
)

/** รายจ่ายของกิจการ: amount เป็นบวกเสมอ  from: 0 = หักจากกำไร, 1 = หักจากเงินทุน  (เพิ่มอย่างเดียว ถ้าผิดให้ voided = true) */
data class Expense(val id: String, val at: Long, val amount: BigDecimal, val cat: String, val note: String, val from: Int = 0, val voided: Boolean = false, val wallet: String = "",
                   val voidBy: String = "", val voidAt: Long = 0L, val voidReason: String = "")

data class ContactLog(val id: String, val debtorId: String, val at: Long, val kind: String, val note: String)
/** รายละเอียดในประวัติ: after = null คือค่าเดียว (เช่น ยอด ใบเสร็จ)  after != null คือแก้จาก value เป็น after */
data class AuditDetail(val label: String, val value: String, val after: String? = null)
/** ประวัติการแก้ไข  cat = ประเภทข้อมูล (Audit.CATS)  act = add/edit/void/del/restore  ref = รหัสรายการที่เกี่ยวข้อง
 *  รายการเก่า (ก่อน 2.14) ไม่มี cat/act ใช้ Audit.classify เดาจากข้อความ */
data class AuditEntry(val at: Long, val who: String, val action: String, val cat: String = "", val act: String = "",
                      val details: List<AuditDetail> = emptyList(), val ref: String = "")
/** ถังขยะ: รายการที่ถูกลบ เก็บไว้ตลอด กู้คืนได้  kind = debtor / cat  data = ข้อมูลเดิม (JSON หรือข้อความ) */
data class TrashItem(val id: String, val kind: String, val at: Long, val who: String, val title: String, val sub: String, val data: String)

object Json {
    private fun bd(o: JSONObject, k: String): BigDecimal = runCatching { BigDecimal(o.optString(k, "0")) }.getOrDefault(BigDecimal.ZERO)

    fun debtor(d: Debtor) = JSONObject().put("id", d.id).put("name", d.name).put("phone", d.phone).put("address", d.address)
        .put("idCard", d.idCard).put("job", d.job).put("income", d.income).put("emergency", d.emergency)
        .put("note", d.note).put("photo", d.photo).put("createdAt", d.createdAt)
    fun debtorOf(o: JSONObject) = Debtor(o.getString("id"), o.optString("name"), o.optString("phone"), o.optString("address"),
        o.optString("idCard"), o.optString("job"), o.optString("income"), o.optString("emergency"), o.optString("note"),
        o.optString("photo"), o.optLong("createdAt"))

    fun loan(l: Loan) = JSONObject().put("id", l.id).put("debtorId", l.debtorId).put("principal", l.principal.toPlainString())
        .put("ratePct", l.ratePct.toPlainString()).put("method", l.method).put("periods", l.periods).put("freq", l.freq)
        .put("startDay", l.startDay).put("fee", l.fee.toPlainString()).put("penaltyPct", l.penaltyPct.toPlainString())
        .put("note", l.note).put("createdAt", l.createdAt).put("upfront", l.upfront).put("openEnded", l.openEnded).put("wallet", l.wallet)
        .put("closedDay", l.closedDay).put("closeMode", l.closeMode).put("closeNote", l.closeNote).put("voided", l.voided).put("voidBy", l.voidBy).put("voidAt", l.voidAt).put("voidReason", l.voidReason)
        .also { o -> if (l.promiseAt > 0) o.put("promiseDay", l.promiseDay).put("promiseAt", l.promiseAt) }
        .also { o -> if (l.pauses.isNotEmpty()) o.put("pauses", JSONArray().also { a -> l.pauses.forEach { a.put(pause(it)) } }) }
    fun loanOf(o: JSONObject) = Loan(o.getString("id"), o.getString("debtorId"), bd(o, "principal"), bd(o, "ratePct"),
        o.optInt("method"), o.optInt("periods", 1), o.optInt("freq"), o.optLong("startDay"), bd(o, "fee"), bd(o, "penaltyPct"),
        o.optString("note"), o.optLong("createdAt"), o.optBoolean("upfront", false), o.optBoolean("openEnded", false), o.optString("wallet"),
        o.optLong("closedDay", -1L), o.optInt("closeMode", 0), o.optString("closeNote"), o.optBoolean("voided", false), o.optString("voidBy"), o.optLong("voidAt"), o.optString("voidReason"),
        o.optJSONArray("pauses")?.let { a -> (0 until a.length()).map { pauseOf(a.getJSONObject(it)) } } ?: emptyList(), o.optLong("promiseDay", -1L), o.optLong("promiseAt", 0L))
    fun pause(p: LoanPause) = JSONObject().put("id", p.id).put("from", p.from).put("count", p.count).put("wi", p.withInterest).put("reason", p.reason)
        .put("at", p.at).put("by", p.by).put("cancelled", p.cancelled).put("cancelBy", p.cancelBy).put("cancelAt", p.cancelAt)
    fun pauseOf(o: JSONObject) = LoanPause(o.optString("id"), o.optInt("from", 1), o.optInt("count", 1), o.optBoolean("wi", true), o.optString("reason"),
        o.optLong("at"), o.optString("by"), o.optBoolean("cancelled"), o.optString("cancelBy"), o.optLong("cancelAt"))

    fun capital(c: CapitalEntry) = JSONObject().put("id", c.id).put("at", c.at).put("amount", c.amount.toPlainString()).put("note", c.note).put("kind", c.kind).put("wallet", c.wallet)
    fun capitalOf(o: JSONObject) = CapitalEntry(o.getString("id"), o.optLong("at"), bd(o, "amount"), o.optString("note"), o.optInt("kind", 0), o.optString("wallet"))

    fun wallet(w: Wallet) = JSONObject().put("id", w.id).put("name", w.name).put("type", w.type).put("bank", w.bank).put("accNo", w.accNo).put("createdAt", w.createdAt)
    fun walletOf(o: JSONObject) = Wallet(o.getString("id"), o.optString("name"), o.optInt("type"), o.optString("bank"), o.optString("accNo"), o.optLong("createdAt"))
    fun transfer(x: Transfer) = JSONObject().put("id", x.id).put("at", x.at).put("from", x.from).put("to", x.to).put("amount", x.amount.toPlainString()).put("note", x.note).put("voided", x.voided).put("voidBy", x.voidBy).put("voidAt", x.voidAt).put("voidReason", x.voidReason)
    fun transferOf(o: JSONObject) = Transfer(o.getString("id"), o.optLong("at"), o.optString("from"), o.optString("to"), bd(o, "amount"), o.optString("note"), o.optBoolean("voided"), o.optString("voidBy"), o.optLong("voidAt"), o.optString("voidReason"))

    fun expense(e: Expense) = JSONObject().put("id", e.id).put("at", e.at).put("amount", e.amount.toPlainString()).put("cat", e.cat)
        .put("note", e.note).put("from", e.from).put("voided", e.voided).put("wallet", e.wallet).put("voidBy", e.voidBy).put("voidAt", e.voidAt).put("voidReason", e.voidReason)
    fun expenseOf(o: JSONObject) = Expense(o.getString("id"), o.optLong("at"), bd(o, "amount"), o.optString("cat"), o.optString("note"),
        o.optInt("from", 0), o.optBoolean("voided"), o.optString("wallet"), o.optString("voidBy"), o.optLong("voidAt"), o.optString("voidReason"))

    fun payment(p: Payment) = JSONObject().put("id", p.id).put("loanId", p.loanId).put("instNo", p.instNo)
        .put("amount", p.amount.toPlainString()).put("penaltyPart", p.penaltyPart.toPlainString()).put("at", p.at)
        .put("channel", p.channel).put("note", p.note).put("by", p.by).put("receiptNo", p.receiptNo).put("voided", p.voided).put("principalPay", p.principalPay).put("wallet", p.wallet).put("voidBy", p.voidBy).put("voidAt", p.voidAt).put("voidReason", p.voidReason)
    fun paymentOf(o: JSONObject) = Payment(o.getString("id"), o.getString("loanId"), o.optInt("instNo"), bd(o, "amount"),
        bd(o, "penaltyPart"), o.optLong("at"), o.optString("channel"), o.optString("note"), o.optString("by"),
        o.optString("receiptNo"), o.optBoolean("voided"), o.optBoolean("principalPay", false), o.optString("wallet"), o.optString("voidBy"), o.optLong("voidAt"), o.optString("voidReason"))

    fun collateral(c: Collateral) = JSONObject().put("id", c.id).put("debtorId", c.debtorId).put("loanId", c.loanId)
        .put("type", c.type).put("desc", c.desc).put("regNo", c.regNo).put("value", c.value.toPlainString())
        .put("status", c.status).put("photos", JSONArray(c.photos)).put("createdAt", c.createdAt)
    fun collateralOf(o: JSONObject): Collateral {
        val arr = o.optJSONArray("photos")
        val photos = if (arr == null) emptyList() else (0 until arr.length()).map { arr.getString(it) }
        return Collateral(o.getString("id"), o.optString("debtorId"), o.optString("loanId"), o.optString("type"),
            o.optString("desc"), o.optString("regNo"), bd(o, "value"), o.optString("status", "held"), photos, o.optLong("createdAt"))
    }

    fun contact(c: ContactLog) = JSONObject().put("id", c.id).put("debtorId", c.debtorId).put("at", c.at).put("kind", c.kind).put("note", c.note)
    fun contactOf(o: JSONObject) = ContactLog(o.getString("id"), o.optString("debtorId"), o.optLong("at"), o.optString("kind"), o.optString("note"))

    fun audit(a: AuditEntry): JSONObject {
        val o = JSONObject().put("at", a.at).put("who", a.who).put("action", a.action)
        if (a.cat.isNotEmpty()) o.put("cat", a.cat)
        if (a.act.isNotEmpty()) o.put("act", a.act)
        if (a.ref.isNotEmpty()) o.put("ref", a.ref)
        if (a.details.isNotEmpty()) o.put("d", JSONArray().also { arr -> a.details.forEach { x -> arr.put(JSONObject().put("l", x.label).put("v", x.value).also { if (x.after != null) it.put("a", x.after) }) } })
        return o
    }
    fun auditOf(o: JSONObject): AuditEntry {
        val arr = o.optJSONArray("d")
        val ds = if (arr == null) emptyList() else (0 until arr.length()).map { i -> val x = arr.getJSONObject(i); AuditDetail(x.optString("l"), x.optString("v"), if (x.has("a")) x.optString("a") else null) }
        return AuditEntry(o.optLong("at"), o.optString("who"), o.optString("action"), o.optString("cat"), o.optString("act"), ds, o.optString("ref"))
    }
    fun trash(x: TrashItem) = JSONObject().put("id", x.id).put("kind", x.kind).put("at", x.at).put("who", x.who).put("title", x.title).put("sub", x.sub).put("data", x.data)
    fun trashOf(o: JSONObject) = TrashItem(o.getString("id"), o.optString("kind"), o.optLong("at"), o.optString("who"), o.optString("title"), o.optString("sub"), o.optString("data"))

    fun <T> arr(list: List<T>, f: (T) -> JSONObject): String { val a = JSONArray(); list.forEach { a.put(f(it)) }; return a.toString() }
    fun <T> parse(text: String, f: (JSONObject) -> T): List<T> { val a = JSONArray(text); return (0 until a.length()).map { f(a.getJSONObject(it)) } }
}
