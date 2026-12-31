package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

// ================================================================ สร้างรายการปล่อยเงิน
/** ลำดับแสดงรูปแบบดอกเบี้ย: จ่ายแต่ดอก(2) ก่อน แล้วดอกคงที่(0) ลดต้นลดดอก(1) */
val methodOrder = listOf(2, 0, 1)

@Composable
fun LoanFormScreen(debtorId: String, editId: String? = null) {
    val d = Store.debtor(debtorId)
    val old = remember(editId) { editId?.let { Store.loan(it) } }
    var principal by remember { mutableStateOf(old?.principal?.toPlainString() ?: "") }
    var rate by remember { mutableStateOf(old?.let { Calc.monthlyRate(it.ratePct, it.freq).toPlainString() } ?: App.prefs.defaultRate.value) }
    var freq by remember { mutableStateOf(old?.freq ?: App.prefs.defaultFreq.value) }
    var method by remember { mutableStateOf(old?.method ?: App.prefs.defaultMethod.value) }
    var upfront by remember { mutableStateOf(old?.upfront ?: false) }
    var periods by remember { mutableStateOf(old?.periods?.toString() ?: App.prefs.defaultPeriods.value) }
    var openEnded by remember { mutableStateOf(old?.openEnded ?: false) }
    var start by remember { mutableStateOf(old?.startDay ?: Calc.today()) }
    var fee by remember { mutableStateOf(old?.fee?.toPlainString() ?: "0") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var saved by remember { mutableStateOf(false) }
    var wallet by remember { mutableStateOf(old?.wallet?.ifBlank { null } ?: defaultWallet()) }
    var askUpd by remember { mutableStateOf<Loan?>(null) }

    val p = Calc.parseMoney(principal)
    val r = rate.toBigDecimalOrNull()
    val n = periods.toIntOrNull()
    val feeV = Calc.parseMoney(fee) ?: Calc.ZERO
    val open = method == 2 && openEnded
    val valid = p != null && p.signum() > 0 && r != null && r.signum() >= 0 && (open || (n != null && n in 1..360))
    val draft: Loan? = if (valid) Loan("preview", debtorId, p!!, Calc.periodRate(r!!, freq), method, if (open) 1 else n!!, freq, start, feeV, Calc.ZERO, note, 0L, upfront, open) else null
    val preview = draft?.let { Calc.schedule(it) }

    // สัญญาใหม่ทำทีละขั้น: 1 เลือกลูกหนี้ (หน้าก่อน) -> 2 ยอดเงิน -> 3 ตรวจสอบ  ส่วนการแก้ไขแสดงทุกช่องในหน้าเดียว
    var step by remember { mutableStateOf(2) }
    val edit = old != null
    val amountPage = edit || step == 2
    val reviewPage = edit || step == 3
    fun ti(n: Int, s: String) = if (edit) "$n  $s" else s
    androidx.activity.compose.BackHandler(enabled = !edit && step == 3) { step = 2 }
    Page(if (old != null) t("แก้ไขสัญญา", "Edit loan") else t("ปล่อยกู้ใหม่", "New loan"), bell = false, onBack = if (!edit && step == 3) ({ step = 2 }) else null, bottom = {
        Box(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 10.dp)) {
            if (!edit && step == 2) EBtn(t("ถัดไป: ตรวจสอบ ›", "Next: review ›"), {
                if (draft == null) toast(if (p == null || p.signum() <= 0) t("ใส่ยอดเงินที่ให้ยืมก่อน", "Enter the amount first") else t("ใส่ดอกเบี้ยและจำนวนงวดให้ถูกต้อง", "Check the rate and installments")) else step = 3
            }, Modifier.fillMaxWidth(), kind = 1, height = 50, size = 16)
            else PBtn(if (old != null) t("บันทึกการแก้ไข", "Save changes") else t("ยืนยัน ปล่อยกู้", "Confirm loan") + (p?.let { " ฿" + Fmt.money(it) } ?: ""), {
                if (saved || draft == null) return@PBtn
                if (old != null) {
                    val upd = old.copy(principal = draft.principal, ratePct = draft.ratePct, method = draft.method, periods = draft.periods, freq = draft.freq,
                        startDay = draft.startDay, fee = draft.fee, note = draft.note, upfront = draft.upfront, openEnded = draft.openEnded, wallet = wallet)
                    if (Calc.hasLivePayments(old, Store.payments) || old.isClosed) { askUpd = upd; return@PBtn }
                    if (Store.updateLoan(upd, Cloud.canManage)) { saved = true; toast(t("แก้ไขสัญญาแล้ว", "Loan updated")); Nav.pop() }
                    else toast(t("แก้ไม่ได้ สัญญานี้มีการรับเงินแล้ว", "Cannot edit: payments exist"))
                    return@PBtn
                }
                saved = true
                val loan = draft.copy(id = Store.id(), createdAt = System.currentTimeMillis(), wallet = wallet)
                Store.addLoan(loan); toast(t("บันทึกสัญญาแล้ว ให้เงินลูกหนี้ ฿", "Saved. Hand over ฿") + Fmt.money(Calc.netDisbursed(loan))); Nav.replace(Screen.LoanDetail(loan.id))
            }, Modifier.fillMaxWidth(), enabled = valid && !saved)
        }
    }) {
        FixedFont { Column {
        // ลูกหนี้
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (d != null) Avatar(d.photo, d.name, 36); Spacer(Modifier.width(10.dp))
            Txt(d?.let { shortName(it.name) } ?: "-", 17, true, modifier = Modifier.weight(1f), maxLines = 1)
            if (old == null) Txt(t("เปลี่ยน", "Change"), 14, true, P.primary, Modifier.clickable { Nav.replace(Screen.Debtors(true)) }.padding(6.dp))
        }
        if (!edit) StepBar(step)
        // 1 ยอดเงิน
        if (amountPage) FormStep(ti(1, t("ยอดเงิน", "Amount"))) {
            if (edit) DateField(t("วันที่ปล่อย", "Loan date"), start, { start = it })
            Field(t("ยอดเงินที่ให้ยืม (บาท)", "Amount lent (THB)"), principal, { principal = it }, KeyboardType.Decimal)
            if (edit) WalletPicker(t("จ่ายเงินออกจากกระเป๋า", "Pay out from wallet"), wallet) { wallet = it }
        }
        // 2 ดอกเบี้ย
        if (amountPage) FormStep(ti(2, t("ดอกเบี้ย", "Interest"))) {
            Txt(t("จ่ายทุก", "Pay every"), 13, false, P.text2, Modifier.padding(start = 4.dp, bottom = 6.dp))
            SegBar(listOf(t("เดือน", "Month"), t("สัปดาห์", "Week"), t("วัน", "Day")), freq) { freq = it }
            Gap(10)
            PickRow(listOf("2", "3", "5", "10"), { "$it%" }, { x -> r != null && r.compareTo(x.toBigDecimal()) == 0 }) { rate = it }
            Gap(8)
            Field(t("อัตราดอกเบี้ย (% ต่อเดือน)", "Interest rate (% per month)"), rate, { rate = it }, KeyboardType.Decimal)
            if (r != null && r.signum() >= 0) {
                val pr = Calc.periodRate(r, freq).stripTrailingZeros().toPlainString()
                val yr = r.multiply(java.math.BigDecimal(12)).stripTrailingZeros().toPlainString()
                val per = draft?.let { if (it.openEnded) Calc.periodInterest(it) else preview?.maxOfOrNull { i -> i.interest } }
                Txt(when (freq) { 2 -> t("เท่ากับ $pr% ต่อวัน", "= $pr% per day"); 1 -> t("เท่ากับ $pr% ต่อสัปดาห์", "= $pr% per week"); else -> t("เท่ากับ $yr% ต่อปี", "= $yr% per year") } +
                    (per?.let { t(" · ดอก ฿ ${Fmt.money(it)} ต่องวด", " · ฿ ${Fmt.money(it)} per period") } ?: ""), 13, true, P.green, Modifier.padding(start = 4.dp))
            }
        }
        // 3 รูปแบบ
        if (amountPage) {
        Txt(ti(3, t("แบบการผ่อน", "Repayment type")), 14, true, P.text2, Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp))
        methodOrder.forEach { m ->
            MethodOption(Fmt.method(m), when (m) { 2 -> t("จ่ายดอกทุกงวด คืนต้นก้อนเดียวตอนจบ", "Interest each period, principal at the end"); 0 -> t("ดอกเท่ากันทุกงวด คิดจากต้นเดิม", "Same interest every period on the original principal")
                else -> t("ดอกลดลงตามต้นที่เหลือ", "Interest falls as principal is repaid") }, method == m) { method = m }
            Gap(8)
        }
        Gap(8)
        }
        // 4 จำนวนงวด
        if (amountPage) FormStep(ti(4, t("จำนวนงวด", "Installments"))) {
            if (method == 2) {
                SegBar(listOf(t("กำหนดจำนวนงวด", "Fixed"), t("ไม่กำหนดงวด", "Open-ended")), if (openEnded) 1 else 0) { openEnded = it == 1 }
                Gap(10)
            }
            if (open) Txt(t("จ่ายแต่ดอกไปเรื่อยๆ จนกว่าจะคืนต้น คืนต้นกี่ครั้งก็ได้ ดอกงวดถัดไปคิดจากต้นที่เหลือ", "Interest each period until the principal is returned (partial returns allowed)"), 13, false, P.text2)
            else {
                PickRow(listOf("3", "6", "10", "12"), { "$it " + t("งวด", "") }, { it == periods }) { periods = it }
                Gap(10)
                Stepper(n ?: 0, { periods = it.coerceIn(1, 360).toString() }) { periods = it }
            }
        }
        // ดอกงวดแรก: หักจากเงินที่ให้ หรือไม่หัก (ใช้ได้ทุกแบบการผ่อน)
        if (amountPage) FormStep(t("ดอกงวดแรก", "First interest")) {
            val sh = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
            val cutAmt = draft?.let { Calc.periodInterest(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple(false, t("ไม่หัก", "Do not deduct"), t("ให้เงินเต็มจำนวน", "Hand over in full")),
                    Triple(true, t("หักเลย", "Deduct now"), if (cutAmt != null) t("หัก ฿", "Deduct ฿") + Fmt.money(cutAmt) + t(" ตอนให้เงิน", "") else t("หักตอนให้เงิน", "At hand-over"))).forEach { (x, a, b) ->
                    val on = upfront == x
                    Column(Modifier.weight(1f).clip(sh).background(if (on) P.light else Color.White).border(2.dp, if (on) P.primary else Color(0xFFD5DEEC), sh).clickable { upfront = x }.padding(vertical = 9.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt(a, 15, true, if (on) P.primary else P.text, maxLines = 1); FitTxt(b, 12, false, if (on) P.primary else P.text2)
                    }
                }
            }
        }
        // สรุปสั้นในขั้นยอดเงิน
        if (!edit && step == 2 && draft != null && preview != null) {
            Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(P.light).padding(14.dp)) {
                Txt(t("สรุปให้เข้าใจง่าย", "In short"), 13, true, P.primary); Gap(4)
                SumLine(t("ให้เงินลูกหนี้จริง", "Hand over"), "฿ " + Fmt.money(Calc.netDisbursed(draft)), true)
                val firstPay = preview.firstOrNull { it.amount.signum() > 0 }
                if (method == 2) {
                    SumLine(t("ลูกหนี้จ่ายดอกงวดละ", "Interest each period"), "฿ " + Fmt.money(Calc.periodInterest(draft)))
                    SumLine(t("เริ่มจ่าย", "First payment"), Fmt.date(if (upfront) Calc.dueDay(draft, 2) else Calc.dueDay(draft, 1)))
                    SumLine(t("คืนต้น ฿", "Principal ฿") + Fmt.money(draft.principal), if (open) t("เมื่อไหร่ก็ได้", "any time") else t("งวดสุดท้าย", "last period"))
                } else if (firstPay != null) {
                    SumLine(t("งวดแรก ", "First ") + Fmt.date(firstPay.due), "฿ " + Fmt.money(firstPay.amount))
                    preview.getOrNull(1)?.let { SumLine(t("งวดต่อไป งวดละ", "Then each"), "฿ " + Fmt.money(it.amount)) }
                }
                if (!open) SumLine(t("ได้ดอกเบี้ยรวม", "Total interest"), "฿ " + Fmt.money(preview.fold(Calc.ZERO) { a, i -> a + i.interest } + Calc.upfrontInterest(draft)))
            }
            Gap(10)
        }
        // 5 อื่นๆ
        if (!edit && reviewPage) FormStep(t("วันที่และกระเป๋าเงิน", "Date and wallet")) {
            DateField(t("วันที่ปล่อย", "Loan date"), start, { start = it })
            WalletPicker(t("จ่ายเงินออกจากกระเป๋า", "Pay out from wallet"), wallet) { wallet = it }
        }
        if (reviewPage) FormStep(ti(5, t("อื่นๆ (ไม่ใส่ก็ได้)", "Other (optional)"))) {
            Field(t("ค่าธรรมเนียม (บาท, บวกในงวดที่ 1)", "Fee (THB, added to installment 1)"), fee, { fee = it }, KeyboardType.Decimal)
            Field(t("หมายเหตุ (ไม่บังคับ)", "Notes (optional)"), note, { note = it }, singleLine = false)
        }

        // สรุปก่อนบันทึก
        if (reviewPage && draft != null && preview != null) {
            Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(P.light).border(1.dp, P.green, androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).padding(16.dp)) {
                Txt(t("สรุปก่อนบันทึก", "Summary"), 15, true, P.dark); Gap(6)
                if (!edit) {
                    SumLine(t("ยอดที่ให้ยืม", "Amount"), "฿ " + Fmt.money(draft.principal), true)
                    SumLine(t("ดอกเบี้ย", "Interest"), rate + t("% ต่อเดือน", "% per month"))
                    SumLine(t("แบบ", "Type"), Fmt.methodOf(draft))
                    if (!open) SumLine(t("จำนวน", "Term"), "${draft.periods} " + Fmt.freqName(freq))
                }
                SumLine(t("เงินที่ลูกหนี้ได้รับจริง", "Net paid out"), "฿ " + Fmt.money(Calc.netDisbursed(draft)))
                SumLine(t("ดอกเบี้ยต่องวด", "Interest per period"), "฿ " + Fmt.money(if (draft.openEnded) Calc.periodInterest(draft) else preview.maxOf { it.interest }))
                if (draft.openEnded) {
                    SumLine(t("ครบกำหนดงวดแรก", "First due"), Fmt.date(Calc.dueDay(draft, 1)))
                    SumLine(t("คืนต้น", "Principal"), t("เมื่อไหร่ก็ได้", "any time"))
                } else {
                    SumLine(t("งวดแรก · งวดสุดท้าย", "First · last due"), Fmt.date(preview.first().due) + " · " + Fmt.date(preview.last().due))
                    SumLine(t("ดอกเบี้ยรวม", "Total interest"), "฿ " + Fmt.money(preview.fold(Calc.ZERO) { a, i -> a + i.interest } + Calc.upfrontInterest(draft)))
                    SumLine(t("ยอดรวมที่จะได้คืน", "Total receivable"), "฿ " + Fmt.money(preview.fold(Calc.ZERO) { a, i -> a + i.amount }), true)
                }
            }
            Gap(10)
        }

        val capNow = Calc.capitalTotal(Store.capital.toList(), Store.expenses.toList())
        if (reviewPage && Store.capital.isNotEmpty() && p != null) {
            val lns = Store.loans.toList(); val pys = Store.payments.toList()
            val avail = Calc.available(capNow, Calc.stats(lns, pys).principalLeft) + Calc.profitRemaining(lns, pys, Store.capital.toList(), Store.expenses.toList())
            Txt(t("วงเงินคงเหลือสำหรับปล่อย ฿ ", "Lending limit left ฿ ") + Fmt.money(avail) + if (p > avail) t(" · เงินต้นที่ใส่เกินวงเงิน (บันทึกได้ แต่ควรเพิ่มเงินทุน)", " · principal exceeds the limit (you can still save)") else "",
                13, true, if (p > avail) P.orange else P.dark); Gap(10)
        }
        if (reviewPage && r != null && r.multiply(java.math.BigDecimal(12)) > Calc.LEGAL_ANNUAL_CAP) {
            Txt(t("เตือน: อัตรานี้เทียบเป็น ${r.multiply(java.math.BigDecimal(12)).stripTrailingZeros().toPlainString()}% ต่อปี สูงกว่าเพดาน 15% ต่อปีที่กฎหมายกำหนดไว้ทั่วไปสำหรับผู้ให้กู้ที่ไม่ใช่สถาบันการเงิน ดอกเบี้ยส่วนที่เกินอาจเรียกคืนไม่ได้ ควรปรึกษาผู้เชี่ยวชาญด้านกฎหมายก่อน (แอปไม่ได้ห้ามการบันทึก)",
                "Warning: this equals ${r.multiply(java.math.BigDecimal(12)).stripTrailingZeros().toPlainString()}% per year, above the 15% yearly cap that generally applies to non-financial-institution lenders in Thailand. Excess interest may be unenforceable; consult a lawyer. The app does not block saving."),
                12, false, P.orange, Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(Color(0xFFFFF3E0)).padding(12.dp))
            Gap(10)
        }
        if (old != null && (Calc.hasLivePayments(old, Store.payments) || old.isClosed)) {
            WarnBox(if (Cloud.canManage) t("สัญญานี้รับเงินแล้ว แก้ได้ทุกช่อง ระบบจะคำนวณงวดและยอดค้างใหม่จากใบเสร็จเดิม", "This loan has payments. All fields can be changed; installments and balance are recalculated from existing receipts.")
                else t("สัญญานี้รับเงินแล้ว ผู้ช่วยทั่วไปแก้ได้เฉพาะหมายเหตุ ให้ผู้ดูแลแก้ส่วนอื่น", "This loan has payments. Helpers can change notes only."))
        }
        } }
    }
    val pend = askUpd
    if (old != null && pend != null) {
        val pays = Store.payments.toList()
        val a = Calc.summary(old, pays); val b = Calc.summary(pend, pays)
        val rows = Store.diffOf(Store.loanFields(old), Store.loanFields(pend)).toMutableList()
        listOf(Triple(t("ยอดค้างรวม", "Outstanding"), a.outstanding, b.outstanding), Triple(t("ต้นค้าง", "Principal left"), a.principalOutstanding, b.principalOutstanding),
            Triple(t("ค้างเลยกำหนด", "Overdue"), a.overdueAmount, b.overdueAmount), Triple(t("กำไรที่ได้", "Profit"), Calc.profitOfLoan(old, pays), Calc.profitOfLoan(pend, pays))).forEach { (l, x, y) ->
            if (x.compareTo(y) != 0) rows.add(AuditDetail(l, "฿ " + Fmt.money(x), "฿ " + Fmt.money(y)))
        }
        val orphan = if (pend.openEnded) 0 else pays.count { it.loanId == old.id && !it.voided && !it.principalPay && it.instNo != Calc.CLOSE_NO && it.instNo > pend.periods }
        DiffConfirm(t("ยืนยันแก้สัญญา", "Confirm loan changes"), rows,
            if (orphan > 0) t("มีใบเสร็จ $orphan ใบลงงวดเกินจำนวนงวดใหม่ ใบเหล่านี้จะไม่ถูกนับ ควรแก้เลขงวดในใบเสร็จด้วย", "$orphan receipt(s) are on installments beyond the new count and will not be counted.") else null,
            onOk = {
                askUpd = null
                if (Store.updateLoan(pend, Cloud.canManage)) { saved = true; toast(t("แก้ไขสัญญาแล้ว", "Loan updated")); Nav.pop() }
                else toast(t("แก้ไม่ได้ สัญญานี้มีการรับเงินแล้ว", "Cannot edit: payments exist"))
            }, onCancel = { askUpd = null })
    }
}

/** แถบบอกขั้น: ลูกหนี้ -> ยอดเงิน -> ตรวจสอบ */
@Composable
private fun StepBar(cur: Int) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        listOf(t("ลูกหนี้", "Debtor"), t("ยอดเงิน", "Amount"), t("ตรวจสอบ", "Review")).forEachIndexed { i, l ->
            val on = i + 1 <= cur
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) P.primary else Color(0xFFC9D4E6)), contentAlignment = Alignment.Center) { Txt("${i + 1}", 13, true, Color.White) }
                Txt(l, 12, true, if (on) P.primary else P.text2, maxLines = 1)
            }
        }
    }
}

/** ปุ่มเลือกค่าที่ใช้บ่อย */
@Composable
private fun PickRow(vals: List<String>, label: (String) -> String, on: (String) -> Boolean, pick: (String) -> Unit) {
    val sh = androidx.compose.foundation.shape.RoundedCornerShape(13.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        vals.forEach { x ->
            val o = on(x)
            Box(Modifier.weight(1f).clip(sh).background(if (o) P.light else Color.White).border(2.dp, if (o) P.primary else Color(0xFFD5DEEC), sh).clickable { pick(x) }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                Txt(label(x), 14, true, if (o) P.primary else P.text, maxLines = 1)
            }
        }
    }
}

@Composable
fun FormStep(title: String, content: @Composable ColumnScope.() -> Unit) {
    Txt(title, 14, true, P.text2, Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp))
    Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(Color.White).padding(14.dp), content = content)
    Gap(12)
}

/** แถบเลือกแบบแบ่งช่องเท่ากัน */
@Composable
fun SegBar(opts: List<String>, sel: Int, onSel: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(Color(0xFFE6EDF8)).padding(4.dp)) {
        opts.forEachIndexed { i, o ->
            Box(Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(if (i == sel) P.green else Color.Transparent).clickable { onSel(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center) { Txt(o, 14, true, if (i == sel) Color.White else P.text2, maxLines = 1) }
        }
    }
}

@Composable
fun MethodOption(title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    val sh = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().clip(sh).background(if (on) P.light else Color.White).border(if (on) 1.5.dp else 1.dp, if (on) P.green else P.line, sh)
        .clickable { onClick() }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (on) P.green else P.grey, CircleShape), contentAlignment = Alignment.Center) {
            if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(P.green))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, 15, true, if (on) P.dark else P.text, maxLines = 1)
            Txt(sub, 12, false, P.text2, maxLines = 2)
        }
    }
}

@Composable
fun Stepper(value: Int, onStep: (Int) -> Unit, onType: (String) -> Unit) {
    val sh = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(sh).border(1.dp, P.line, sh).clickable { onStep(value - 1) }, contentAlignment = Alignment.Center) { Txt("-", 22, true, P.green) }
        androidx.compose.material3.OutlinedTextField(value = if (value == 0) "" else "$value", onValueChange = { onType(it.filter { c -> c.isDigit() }.take(3)) },
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp), singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, textAlign = TextAlign.Center),
            suffix = { Txt(t("งวด", "inst."), 15, false, P.text2) },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
        Box(Modifier.size(48.dp).clip(sh).border(1.dp, P.line, sh).clickable { onStep(value + 1) }, contentAlignment = Alignment.Center) { Txt("+", 22, true, P.green) }
    }
}

@Composable
fun SumLine(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, 13, false, P.text2, Modifier.weight(1f), maxLines = 1)
        Txt(value, if (bold) 16 else 14, true, if (bold) P.dark else P.text, maxLines = 1)
    }
}

// ================================================================ สัญญา
@Composable
fun ContractScreen(loanId: String) {
    val loan = Store.loan(loanId)
    val debtor = loan?.let { Store.debtor(it.debtorId) }
    if (loan == null || debtor == null) { Page(t("สัญญา", "Contract")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val sum = Calc.summary(loan, Store.payments.toList())
    val savePdf = rememberPdfSaver()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Page(t("สัญญาเงินกู้", "Loan contract"), right = "PDF", onRight = { savePdf("contract-${loan.id}.pdf", Docs.contract(loan, debtor)) }, bottom = {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PBtn(t("บันทึก PDF", "Save PDF"), { savePdf("contract-${loan.id}.pdf", Docs.contract(loan, debtor)) }, Modifier.weight(1f), outline = true)
PBtn(t("ส่ง PDF", "Share PDF"), { sharePdf(ctx, "contract-${loan.id}.pdf", Docs.contract(loan, debtor)) }, Modifier.weight(1f))
        }
    }) {
        Column(Modifier.card()) {
            Txt(t("สัญญาเงินกู้", "Loan contract"), 20, true, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Txt(t("เลขที่ ", "No. ") + loan.id.uppercase(), 12, false, P.text2, Modifier.fillMaxWidth(), TextAlign.Center)
            Gap(8)
            KV(t("ผู้กู้", "Borrower"), debtor.name)
            KV(t("เงินต้น", "Principal"), Fmt.money(loan.principal) + t(" บาท", " THB"))
            KV(t("ดอกเบี้ย", "Interest"), "${Fmt.monthRate(loan)} (${Fmt.methodOf(loan)})")
            KV(t("จำนวนงวด", "Installments"), if (loan.openEnded) t("ไม่กำหนด (จ่ายดอกจนกว่าจะคืนต้น)", "Open-ended") else "${loan.periods}")
            if (loan.upfront) KV(t("หักดอกล่วงหน้า / ยอดที่ได้รับจริง", "Deducted / net paid out"), Fmt.money(Calc.upfrontInterest(loan)) + " / " + Fmt.money(Calc.netDisbursed(loan)))
            KV(t("เริ่มสัญญา", "Start"), Fmt.date(loan.startDay))
            if (!loan.openEnded) KV(t("ครบกำหนดสุดท้าย", "Last due"), Fmt.date(sum.states.last().inst.due))
            KV(t("ค่าธรรมเนียม", "Fee"), Fmt.money(loan.fee))
            Store.collaterals.filter { it.loanId == loan.id }.forEach { KV(t("หลักประกัน", "Collateral"), "${Fmt.collType(it.type)} ${it.regNo}".trim()) }
            if (loan.openEnded) KV(t("ต้นคงเหลือ", "Principal left"), Fmt.money(sum.principalOutstanding), P.dark) else KV(t("ยอดที่ต้องได้รับทั้งหมด", "Total receivable"), Fmt.money(sum.total), P.dark)
        }
        Gap(10)
        Txt(t("ผู้ให้กู้และผู้กู้ลงชื่อบนเอกสาร PDF ที่พิมพ์ออกมา", "Both parties sign the printed PDF"), 12, false, P.text2)
    }
}



// ================================================================ ใบเสร็จ
@Composable
fun ReceiptScreen(paymentId: String) {
    val p = Store.payments.firstOrNull { it.id == paymentId }
    if (p == null) { Page(t("ใบเสร็จ", "Receipt")) { Txt(t("ไม่พบรายการ", "Not found"), 16) }; return }
    val loan = Store.loan(p.loanId); val debtor = loan?.let { Store.debtor(it.debtorId) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val savePdf = rememberPdfSaver()
    // รับหลายงวดพร้อมกันจะได้ใบเสร็จหลายใบ แสดงรวมเป็นการรับครั้งเดียว
    val group = if (p.voided) listOf(p) else Store.payments.filter { it.loanId == p.loanId && it.at == p.at && !it.voided }.sortedBy { it.instNo }
    val total = group.fold(Calc.ZERO) { a, x -> a + x.amount }
    fun what(x: Payment) = if (x.principalPay) t("คืนต้น", "Principal returned") else if (x.instNo == Calc.CLOSE_NO) Fmt.inst(x.instNo) else t("งวด ", "#") + x.instNo
    val sum = loan?.let { Calc.summary(it, Store.payments.toList()) }
    val nos = if (group.size == 1) p.receiptNo else group.minOf { it.receiptNo } + " (" + group.size + t(" ใบ)", " receipts)")
    val rows = listOfNotNull(
        t("ผู้จ่าย", "From") to (debtor?.let { shortName(it.name) } ?: "-"),
        loan?.let { t("สัญญา", "Loan") to t("สัญญา ", "Loan ") + loanNo(it) + " · " + group.take(4).joinToString(", ") { x -> what(x) } + if (group.size > 4) " …" else "" },
        t("ช่องทาง", "Channel") to p.channel,
        t("วันที่ เวลา", "Date / time") to Fmt.dateTime(p.at))
    val after = if (sum == null || p.voided) emptyList() else listOfNotNull(
        t("เหลือค้างทั้งสัญญา", "Total left") to "฿ " + Fmt.money(sum.outstanding),
        if (sum.closed) null else sum.nextUnpaid?.let { t("งวดต่อไป", "Next") to Fmt.date(it.inst.due) + " · ฿" + Fmt.money(it.unpaid) })
    fun image() = Docs.receiptImage(t("เลขที่ ", "No. ") + nos, rows, "฿ " + Fmt.money(total), after)
    Page(t("ใบเสร็จ", "Receipt"), right = "PDF", bell = false, onRight = { savePdf("${p.receiptNo}.pdf", Docs.receipt(p, debtor, loan)) }, bottom = {
        Box(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 10.dp)) { EBtn(t("กลับไปเก็บเงินต่อ", "Back to collecting"), { Nav.tab(Screen.Home) }, Modifier.fillMaxWidth(), kind = 1) }
    }) {
        val col = if (p.voided) P.grey else P.green
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(60.dp).clip(CircleShape).background(col.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Txt(if (p.voided) "×" else "✓", 32, true, col) }
            Gap(6)
            Txt(if (p.voided) t("ยกเลิกรายการแล้ว", "Voided") else t("บันทึกรับเงินแล้ว", "Payment recorded"), 18, true, col)
        }
        Gap(8)
        Column(Modifier.card(16.dp)) {
            Txt(t("เลขที่ ", "No. ") + nos, 13, false, P.text2, maxLines = 1); Gap(4)
            rows.forEach { (k, x) -> KV(k, x) }
            Gap(6); HLine(); Gap(8)
            Row(verticalAlignment = Alignment.CenterVertically) { Txt(t("ยอดรับ", "Received"), 15, true, P.text, Modifier.width(80.dp)); FitTxt("฿ " + Fmt.money(total), 25, true, col, Modifier.weight(1f), TextAlign.End) }
            val pen = group.fold(Calc.ZERO) { a, x -> a + x.penaltyPart }
            if (pen.signum() > 0) KV(t("เป็นค่าปรับ", "of which penalty"), Fmt.money(pen), bold = false)
            after.forEach { (k, x) -> KV(k, x) }
            KV(t("ผู้บันทึก", "Recorded by"), p.by, bold = false)
            if (p.note.isNotBlank()) KV(t("หมายเหตุ", "Notes"), p.note, bold = false)
            if (p.voided && p.voidAt > 0) {
                KV(t("ยกเลิกโดย", "Voided by"), p.voidBy + " · " + Fmt.dateTime(p.voidAt), P.red)
                if (p.voidReason.isNotBlank()) KV(t("เหตุผลที่ยกเลิก", "Void reason"), p.voidReason, P.red, bold = false)
            }
        }
        if (!p.voided) {
            Gap(12)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EBtn(t("ส่งให้ลูกหนี้", "Send to debtor"), { shareImage(ctx, "${p.receiptNo}.png", image()) }, Modifier.weight(1f), kind = 2)
                EBtn(t("บันทึกรูป", "Save image"), { saveImage(ctx, "${p.receiptNo}.png", image()) }, Modifier.weight(1f), kind = 3)
            }
        }
        // เลิกทำ: ใบเสร็จที่เพิ่งบันทึกในแอปนี้ (ย้ายไปถังขยะ กู้คืนได้)
        val fresh = !p.voided && Cloud.canManage && group.all { it.id in Store.justPaid }
        if (fresh) {
            Gap(12)
            EBtn(t("กดผิด? เลิกทำ", "Mistake? Undo"), { group.forEach { Store.deletePayment(it.id) }; Store.justPaid.clear(); toast(t("เลิกทำแล้ว ยอดกลับเป็นเหมือนเดิม", "Undone")); Nav.pop() }, Modifier.fillMaxWidth(), kind = 3)
        }
        val editable = if (fresh) emptyList() else group.filter { canEditRec(it.at, it.by) }
        if (editable.isNotEmpty()) {
            Gap(14)
            Txt(t("บันทึกผิด? แตะเพื่อแก้ไขหรือลบ", "Wrong entry? Tap to edit or delete"), 13, false, P.text2, Modifier.fillMaxWidth(), TextAlign.Center)
            Gap(4)
            editable.forEach { x ->
                Txt((if (group.size > 1) what(x) + " · ฿" + Fmt.money(x.amount) + "  " else "") + t("แก้ไข / ลบ ›", "Edit / delete ›"), 14, true, P.primary,
                    Modifier.fillMaxWidth().clickable { Nav.push(Screen.PaymentEdit(x.id)) }.padding(vertical = 7.dp), TextAlign.Center)
            }
        }
    }
}
