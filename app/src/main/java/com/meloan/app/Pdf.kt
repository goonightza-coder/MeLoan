package com.meloan.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import java.math.BigDecimal

/** วาด PDF ด้วย PdfDocument (A4 595x842) ฟอนต์ใช้ของระบบ Android ซึ่งรองรับภาษาไทย */
class PdfBuilder(private val title: String) {
    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private var canvas: Canvas? = null
    private var pageNo = 0
    private var y = 0f
    private val left = 40f
    private val right = 555f
    private val bottom = 800f
    private val normal = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = 0xFF1D2B22.toInt(); typeface = Typeface.DEFAULT }
    private val bold = Paint(normal).apply { typeface = Typeface.DEFAULT_BOLD }
    private val big = Paint(bold).apply { textSize = 20f; color = 0xFF0B5E34.toInt() }
    private val grey = Paint(normal).apply { color = 0xFF5A6B60.toInt(); textSize = 10f }
    private val rule = Paint().apply { color = 0xFFD5DFEE.toInt(); strokeWidth = 0.8f }

    init { newPage() }

    private fun newPage() {
        page?.let { footer(); doc.finishPage(it) }
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create())
        canvas = page!!.canvas
        y = 50f
    }
    private fun footer() { canvas?.drawText("MeLoan · $title · ${t("หน้า", "page")} $pageNo", left, 828f, grey) }
    private fun need(h: Float) { if (y + h > bottom) newPage() }

    fun heading(text: String) { need(34f); canvas!!.drawText(text, left, y + 16f, big); y += 30f }
    fun sub(text: String) { need(20f); canvas!!.drawText(text, left, y + 10f, grey); y += 18f }
    fun gap(h: Float = 10f) { y += h }
    fun line() { need(8f); canvas!!.drawLine(left, y, right, y, rule); y += 8f }
    fun section(text: String) { need(26f); y += 6f; canvas!!.drawText(text, left, y + 12f, bold); y += 20f }

    fun kv(label: String, value: String, strong: Boolean = false) {
        need(18f)
        canvas!!.drawText(label, left, y + 12f, grey.apply { textSize = 11f })
        val p = if (strong) bold else normal
        val w = p.measureText(value)
        canvas!!.drawText(value, right - w, y + 12f, p)
        y += 18f
    }

    /** ย่อหน้าข้อความยาว ตัดบรรทัดตามความกว้าง (ภาษาไทยไม่มีช่องว่าง จึงตัดตามตัวอักษร) */
    fun para(text: String) {
        var rest = text
        while (rest.isNotEmpty()) {
            need(16f)
            val n = normal.breakText(rest, true, right - left, null).coerceAtLeast(1)
            canvas!!.drawText(rest.substring(0, n), left, y + 12f, normal)
            rest = rest.substring(n); y += 16f
        }
    }

    /** แถวตาราง: cols เป็นข้อความ ใช้ weights กำหนดสัดส่วนความกว้าง คอลัมน์ที่ isRight จัดชิดขวา */
    fun row(cols: List<String>, weights: List<Float>, header: Boolean = false, rightFrom: Int = 99) {
        need(20f)
        val total = weights.sum(); var x = left
        val p = if (header) bold else normal
        cols.forEachIndexed { i, c ->
            val w = (right - left) * weights[i] / total
            var s = c
            while (s.length > 1 && p.measureText(s) > w - 6f) s = s.dropLast(1)
            if (i >= rightFrom) canvas!!.drawText(s, x + w - 4f - p.measureText(s), y + 13f, p) else canvas!!.drawText(s, x + 2f, y + 13f, p)
            x += w
        }
        y += 20f; canvas!!.drawLine(left, y - 3f, right, y - 3f, rule)
    }

    fun finish(): ByteArray {
        page?.let { footer(); doc.finishPage(it) }; page = null
        val out = ByteArrayOutputStream(); doc.writeTo(out); doc.close(); return out.toByteArray()
    }
}

/** ตัวสร้างเอกสารแต่ละชนิด ทุกตัวเลขมาจาก Calc (BigDecimal) */
object Docs {
    fun m(b: BigDecimal): String = Fmt.money(b)

    fun contract(loan: Loan, debtor: Debtor): ByteArray {
        val pdf = PdfBuilder(t("สัญญาเงินกู้", "Loan contract"))
        val sum = Calc.summary(loan, Store.payments)
        pdf.heading(t("สัญญาเงินกู้", "Loan contract"))
        if (App.prefs.company.value.isNotBlank()) pdf.sub(App.prefs.company.value)
        pdf.sub(t("เลขที่ ", "No. ") + loan.id.uppercase())
        pdf.line()
        pdf.kv(t("ผู้กู้", "Borrower"), debtor.name)
        pdf.kv(t("ที่อยู่", "Address"), debtor.address.take(60))
        pdf.kv(t("เงินต้น", "Principal"), m(loan.principal) + t(" บาท", " THB"))
        pdf.kv(t("ดอกเบี้ย", "Interest"), Fmt.monthRate(loan) + " (" + Fmt.methodOf(loan) + ")")
        pdf.kv(t("จำนวนงวด", "Installments"), if (loan.openEnded) t("ไม่กำหนด (จ่ายดอก", "Open-ended (interest ") + Fmt.freqName(loan.freq) + t(" จนกว่าจะคืนต้น)", " until principal returned)") else "${loan.periods} " + Fmt.freqName(loan.freq))
        if (loan.method == 2 && loan.upfront) pdf.kv(t("หักดอกล่วงหน้า / ยอดที่ได้รับจริง", "Deducted / net paid out"), Fmt.money(Calc.upfrontInterest(loan)) + " / " + Fmt.money(Calc.netDisbursed(loan)))
        pdf.kv(t("เริ่มสัญญา", "Start date"), Fmt.date(loan.startDay))
        if (!loan.openEnded) pdf.kv(t("ครบกำหนดงวดสุดท้าย", "Last due date"), Fmt.date(sum.states.last().inst.due))
        pdf.kv(t("ค่าธรรมเนียม", "Fee"), m(loan.fee) + t(" บาท", " THB"))
        if (loan.openEnded) pdf.kv(t("ต้นคงเหลือ", "Principal left"), m(sum.principalOutstanding) + t(" บาท", " THB"), true) else pdf.kv(t("ยอดที่ต้องได้รับทั้งหมด", "Total receivable"), m(sum.total) + t(" บาท", " THB"), true)
        Store.collaterals.filter { it.loanId == loan.id }.forEach { pdf.kv(t("หลักประกัน", "Collateral"), "${Fmt.collType(it.type)} ${it.desc} ${it.regNo}".trim().take(60)) }
        pdf.section(t("ตารางชำระ", "Schedule"))
        val w = listOf(1f, 2.2f, 2f, 2f, 2.2f)
        pdf.row(listOf(t("งวด", "No."), t("ครบกำหนด", "Due"), t("เงินต้น", "Principal"), t("ดอกเบี้ย", "Interest"), t("รวม", "Amount")), w, true, 2)
        sum.states.forEach { s -> pdf.row(listOf(Fmt.inst(s.inst.no), Fmt.date(s.inst.due), m(s.inst.principal), m(s.inst.interest), m(s.inst.amount)), w, false, 2) }
        if (loan.note.isNotBlank()) { pdf.section(t("หมายเหตุ", "Notes")); pdf.para(loan.note) }
        pdf.gap(40f)
        pdf.row(listOf(t("ลงชื่อ ผู้ให้กู้", "Lender signature") + " ____________", t("ลงชื่อ ผู้กู้", "Borrower signature") + " ____________"), listOf(1f, 1f))
        return pdf.finish()
    }

    fun receipt(p: Payment, debtor: Debtor?, loan: Loan?): ByteArray {
        val pdf = PdfBuilder(t("ใบเสร็จรับเงิน", "Receipt"))
        pdf.heading(t("ใบเสร็จรับเงิน", "Receipt"))
        if (App.prefs.company.value.isNotBlank()) pdf.sub(App.prefs.company.value)
        pdf.sub(t("เลขที่ ", "No. ") + p.receiptNo + if (p.voided) t("  (ยกเลิกแล้ว)", "  (VOID)") else "")
        pdf.line()
        pdf.kv(t("ได้รับเงินจาก", "Received from"), debtor?.name ?: "-")
        pdf.kv(t("สัญญา", "Contract"), loan?.id?.uppercase() ?: "-")
        pdf.kv(t("งวดที่", "Installment"), if (p.principalPay) t("คืนต้น", "Principal returned") else Fmt.inst(p.instNo))
        pdf.kv(t("วันที่ เวลา", "Date / time"), Fmt.dateTime(p.at))
        pdf.kv(t("ช่องทาง", "Channel"), p.channel)
        pdf.kv(t("เป็นค่างวด", "Installment part"), m(p.amount - p.penaltyPart) + t(" บาท", " THB"))
        if (p.penaltyPart.signum() > 0) pdf.kv(t("เป็นค่าปรับ", "Penalty part"), m(p.penaltyPart) + t(" บาท", " THB"))
        pdf.kv(t("จำนวนเงินที่รับ", "Amount received"), m(p.amount) + t(" บาท", " THB"), true)
        if (loan != null) {
            val s = Calc.summary(loan, Store.payments)
            pdf.kv(t("ยอดค้างคงเหลือของสัญญา", "Contract balance"), m(s.outstanding) + t(" บาท", " THB"))
        }
        if (p.note.isNotBlank()) pdf.kv(t("หมายเหตุ", "Note"), p.note.take(60))
        pdf.kv(t("ผู้บันทึก", "Recorded by"), p.by)
        return pdf.finish()
    }

    /** ใบเสร็จเป็นรูป (ส่งให้ลูกหนี้) group = ใบเสร็จทุกใบที่รับพร้อมกันครั้งนี้ */
    fun receiptImage(title: String, rows: List<Pair<String, String>>, total: String, after: List<Pair<String, String>>,
                     heading: String = t("ใบเสร็จรับเงิน", "Receipt"), totalLabel: String = t("ยอดรับ", "Received")): android.graphics.Bitmap {
        val w = 1080; val pad = 80f
        val company = App.prefs.company.value
        val h = 470 + rows.size * 74 + 190 + after.size * 74 + 90
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(0xFFFFFFFF.toInt())
        fun paint(size: Float, col: Long, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; color = col.toInt(); textAlign = align; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
        fun fit(s: String, p: Paint, max: Float): Paint { while (p.measureText(s) > max && p.textSize > 20f) p.textSize -= 1f; return p }
        c.drawRect(0f, 0f, w.toFloat(), 250f, Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, w.toFloat(), 0f, 0xFF10C6B8.toInt(), 0xFF1456D8.toInt(), android.graphics.Shader.TileMode.CLAMP) })
        c.drawText(heading, w / 2f, if (company.isBlank()) 145f else 120f, paint(62f, 0xFFFFFFFF, true, Paint.Align.CENTER))
        if (company.isNotBlank()) c.drawText(company, w / 2f, 190f, fit(company, paint(36f, 0xFFFFFFFF, false, Paint.Align.CENTER), w - 2 * pad))
        var y = 335f
        c.drawText(title, pad, y, fit(title, paint(38f, 0xFF12233F, true), w - 2 * pad))
        val rule = Paint().apply { color = 0xFFE3ECF8.toInt(); strokeWidth = 3f }
        y += 40f; c.drawLine(pad, y, w - pad, y, rule); y += 70f
        fun kv(k: String, v: String) {
            c.drawText(k, pad, y, paint(36f, 0xFF6B7A93)); c.drawText(v, w - pad, y, fit(v, paint(38f, 0xFF12233F, true, Paint.Align.RIGHT), 600f)); y += 74f
        }
        rows.forEach { kv(it.first, it.second) }
        c.drawLine(pad, y - 30f, w - pad, y - 30f, rule); y += 60f
        c.drawText(totalLabel, pad, y, paint(44f, 0xFF12233F, true)); c.drawText(total, w - pad, y, fit(total, paint(72f, 0xFF0E9A55, true, Paint.Align.RIGHT), 640f)); y += 100f
        after.forEach { kv(it.first, it.second) }
        return bmp
    }

    /** ใบแจ้งหนี้ ตรงกับหน้าตัวอย่างในแอป */
    fun invoice(no: String, day: Long, debtor: Debtor, loanLabel: String, items: List<Calc.InstState>, bank: Wallet?, note: String): ByteArray {
        val pdf = PdfBuilder(t("ใบแจ้งหนี้", "Invoice"))
        pdf.heading(t("ใบแจ้งหนี้", "Payment notice"))
        if (App.prefs.company.value.isNotBlank()) pdf.sub(App.prefs.company.value)
        pdf.sub(t("เลขที่ ", "No. ") + no + "   " + t("วันที่ ", "Date ") + Fmt.date(day))
        pdf.line()
        pdf.kv(t("เรียน", "To"), debtor.name)
        if (debtor.phone.isNotBlank()) pdf.kv(t("โทร", "Phone"), debtor.phone)
        pdf.kv(t("สัญญา", "Contract"), loanLabel)
        pdf.section(t("รายการที่ถึงกำหนดชำระ", "Amounts due"))
        val w = listOf(1.4f, 2.4f, 2.4f)
        pdf.row(listOf(t("งวด", "No."), t("ครบกำหนด", "Due"), t("จำนวนเงิน", "Amount")), w, true, 1)
        items.forEach { pdf.row(listOf(Fmt.inst(it.inst.no), Fmt.date(it.inst.due), m(it.unpaid + it.penaltyDue)), w, false, 1) }
        pdf.gap(6f)
        pdf.kv(t("รวมที่ต้องชำระ", "Total due"), m(items.fold(Calc.ZERO) { a, s -> a + s.unpaid + s.penaltyDue }) + t(" บาท", " THB"), true)
        if (bank != null) {
            pdf.section(t("ช่องทางชำระเงิน", "Pay to"))
            pdf.kv(bank.bank.ifBlank { t("บัญชี", "Account") }, bank.accNo.ifBlank { "-" })
            pdf.kv(t("ชื่อบัญชี", "Account name"), bank.name)
        }
        if (note.isNotBlank()) { pdf.gap(8f); pdf.para(note) }
        return pdf.finish()
    }

    fun report(title: String, from: Long, to: Long): ByteArray {
        val pdf = PdfBuilder(title)
        val st = Calc.stats(Store.loans.toList(), Store.payments.toList())
        pdf.heading(title)
        if (App.prefs.company.value.isNotBlank()) pdf.sub(App.prefs.company.value)
        pdf.sub(Fmt.date(from) + " – " + Fmt.date(to))
        pdf.line()
        pdf.section(t("สรุปภาพรวม", "Overview"))
        pdf.kv(t("เงินที่ปล่อยทั้งหมด", "Total lent"), m(st.lent))
        pdf.kv(t("เงินต้นคงเหลือ", "Principal outstanding"), m(st.principalLeft))
        pdf.kv(t("ดอกเบี้ยที่ต้องได้รับ", "Interest expected"), m(st.interestExpected))
        pdf.kv(t("ยอดที่ต้องได้รับทั้งหมด", "Total receivable"), m(st.total))
        pdf.kv(t("ได้รับแล้ว", "Received"), m(st.received))
        pdf.kv(t("ยังไม่ได้รับ", "Outstanding"), m(st.outstanding))
        pdf.kv(t("เกินกำหนด", "Overdue"), m(st.overdue))
        if (st.penaltyReceived.signum() > 0) pdf.kv(t("ค่าปรับที่ได้รับ (รายการเก่า)", "Penalty received (old)"), m(st.penaltyReceived))
        pdf.section(t("รายคน", "By debtor"))
        val wd = listOf(3f, 1.8f, 1.4f, 1.6f, 2f)
        pdf.row(listOf(t("ลูกหนี้", "Debtor"), t("ต้น", "Principal"), t("ดอก/เดือน", "Rate/mo"), t("งวด (ค้าง)", "Inst. (late)"), t("คงค้าง", "Left")), wd, true, 1)
        Store.debtorRows().forEach { d -> pdf.row(listOf(d.debtor.name, m(d.principal), d.rate, "${d.paidInst}/${d.totalInst} (${d.overdueInst})", m(d.outstanding)), wd, false, 1) }
        pdf.section(t("รายการรับเงินในช่วงนี้", "Payments in range"))
        val w = listOf(2.2f, 3f, 1f, 2f, 2f)
        pdf.row(listOf(t("วันที่", "Date"), t("ลูกหนี้", "Debtor"), t("งวด", "No."), t("ช่องทาง", "Channel"), t("จำนวน", "Amount")), w, true, 4)
        Store.payments.filter { !it.voided && Calc.dayOf(it.at) in from..to }.sortedBy { it.at }.forEach { p ->
            val name = Store.loan(p.loanId)?.let { Store.debtor(it.debtorId)?.name } ?: "-"
            pdf.row(listOf(Fmt.date(Calc.dayOf(p.at)), name, if (p.principalPay) t("คืนต้น", "Ret.") else Fmt.inst(p.instNo), p.channel, m(p.amount)), w, false, 4)
        }
        pdf.section(t("ลูกหนี้ค้างชำระ", "Overdue debtors"))
        val w2 = listOf(3f, 2f, 2f, 1.4f)
        pdf.row(listOf(t("ลูกหนี้", "Debtor"), t("ยอดค้าง", "Outstanding"), t("เกินกำหนด", "Overdue"), t("วัน", "Days")), w2, true, 1)
        Store.views().filter { it.overdue.signum() > 0 }.sortedByDescending { it.maxDays }.forEach { v ->
            pdf.row(listOf(v.debtor.name, m(v.outstanding), m(v.overdue), "${v.maxDays}"), w2, false, 1)
        }
        pdf.section(t("หลักประกัน", "Collateral"))
        val w3 = listOf(2.4f, 3f, 2f, 1.6f)
        pdf.row(listOf(t("ประเภท", "Type"), t("รายละเอียด", "Description"), t("มูลค่า", "Value"), t("สถานะ", "Status")), w3, true, 2)
        Store.collaterals.forEach { c -> pdf.row(listOf(Fmt.collType(c.type), c.desc, m(c.value), Fmt.collStatus(c.status)), w3, false, 2) }
        return pdf.finish()
    }

    fun history(title: String, from: Long, to: Long, rows: List<Triple<String, String, String>>, inSum: BigDecimal, outSum: BigDecimal): ByteArray {
        val pdf = PdfBuilder(title)
        pdf.heading(title)
        if (App.prefs.company.value.isNotBlank()) pdf.sub(App.prefs.company.value)
        pdf.sub(Fmt.date(from) + " – " + Fmt.date(to))
        pdf.line()
        pdf.kv(t("เงินเข้า", "Money in"), m(inSum)); pdf.kv(t("เงินออก", "Money out"), m(outSum)); pdf.kv(t("สุทธิ", "Net"), m(inSum - outSum), true)
        pdf.section(t("รายการ", "Items"))
        val w = listOf(2.2f, 6f, 2.2f)
        pdf.row(listOf(t("วันที่", "Date"), t("รายการ", "Item"), t("จำนวน", "Amount")), w, true, 2)
        rows.forEach { pdf.row(listOf(it.first, it.second, it.third), w, false, 2) }
        return pdf.finish()
    }
}
