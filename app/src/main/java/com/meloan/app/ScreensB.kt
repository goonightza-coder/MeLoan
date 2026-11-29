package com.meloan.app

import androidx.compose.foundation.background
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
    var upfront by remember { mutableStateOf(old?.upfront ?: App.prefs.defaultUpfront.value) }
    var periods by remember { mutableStateOf(old?.periods?.toString() ?: App.prefs.defaultPeriods.value) }
    var openEnded by remember { mutableStateOf(old?.openEnded ?: false) }
    var start by remember { mutableStateOf(old?.startDay ?: Calc.today()) }
    var fee by remember { mutableStateOf(old?.fee?.toPlainString() ?: "0") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var saved by remember { mutableStateOf(false) }
    var wallet by remember { mutableStateOf(old?.wallet?.ifBlank { null } ?: defaultWallet()) }

    val p = Calc.parseMoney(principal)
    val r = rate.toBigDecimalOrNull()
    val n = periods.toIntOrNull()
    val feeV = Calc.parseMoney(fee) ?: Calc.ZERO
    val open = method == 2 && openEnded
    val valid = p != null && p.signum() > 0 && r != null && r.signum() >= 0 && (open || (n != null && n in 1..360))
    val draft: Loan? = if (valid) Loan("preview", debtorId, p!!, Calc.periodRate(r!!, freq), method, if (open) 1 else n!!, freq, start, feeV, Calc.ZERO, note, 0L, method == 2 && upfront, open) else null
    val preview = draft?.let { Calc.schedule(it) }

    Page(if (old != null) t("แก้ไขสัญญา", "Edit loan") else t("สร้างรายการปล่อยเงิน", "New loan"), bottom = {
        Box(Modifier.padding(12.dp)) {
            PBtn(if (old != null) t("บันทึกการแก้ไข", "Save changes") else t("บันทึก และดูสัญญา", "Save and view contract"), {
                if (saved || draft == null) return@PBtn
                if (old != null) {
                    val upd = old.copy(principal = draft.principal, ratePct = draft.ratePct, method = draft.method, periods = draft.periods, freq = draft.freq,
                        startDay = draft.startDay, fee = draft.fee, note = draft.note, upfront = draft.upfront, openEnded = draft.openEnded, wallet = wallet)
                    if (Store.updateLoan(upd)) { saved = true; toast(t("แก้ไขสัญญาแล้ว", "Loan updated")); Nav.pop() }
                    else toast(t("แก้ไม่ได้ สัญญานี้มีการรับเงินแล้ว", "Cannot edit: payments exist"))
                    return@PBtn
                }
                saved = true
                val loan = draft.copy(id = Store.id(), createdAt = System.currentTimeMillis(), wallet = wallet)
                Store.addLoan(loan); Nav.replace(Screen.Contract(loan.id))
            }, Modifier.fillMaxWidth(), enabled = valid && !saved)
        }
    }) {
        Txt(t("ลูกหนี้: ", "Debtor: ") + (d?.name ?: "-"), 16, true); Gap(10)
        Field(t("เงินต้น (บาท)", "Principal (THB)"), principal, { principal = it }, KeyboardType.Decimal)
        WalletPicker(t("จ่ายเงินออกจากกระเป๋า", "Pay out from wallet"), wallet) { wallet = it }
        Txt(t("ความถี่การชำระ", "Frequency"), 13, false, P.text2); Chips(listOf(t("รายเดือน", "Monthly"), t("รายสัปดาห์", "Weekly"), t("รายวัน", "Daily")), freq) { freq = it }
        Field(t("อัตราดอกเบี้ย (% ต่อเดือน)", "Interest rate (% per month)"), rate, { rate = it }, KeyboardType.Decimal)
        if (r != null && r.signum() >= 0) {
            val pr = Calc.periodRate(r, freq).stripTrailingZeros().toPlainString()
            Txt(when (freq) { 2 -> t("= $pr% ต่อวัน (1 เดือน = 30 วัน)", "= $pr% per day (1 month = 30 days)"); 1 -> t("= $pr% ต่อสัปดาห์", "= $pr% per week")
                else -> t("= ${r.multiply(java.math.BigDecimal(12)).stripTrailingZeros().toPlainString()}% ต่อปี", "= ${r.multiply(java.math.BigDecimal(12)).stripTrailingZeros().toPlainString()}% per year") }, 13, true, P.green, Modifier.padding(bottom = 8.dp))
        }
        Txt(t("รูปแบบดอกเบี้ย", "Interest type"), 13, false, P.text2); Chips(methodOrder.map { Fmt.method(it) }, methodOrder.indexOf(method)) { method = methodOrder[it] }
        if (method == 2) {
            Txt(t("การหักดอกเบี้ย", "Interest deduction"), 13, false, P.text2)
            Chips(listOf(t("หักดอกงวดแรกเลย", "Deduct first interest upfront"), t("ไม่หัก (จ่ายตามงวด)", "No deduction")), if (upfront) 0 else 1) { upfront = it == 0 }
            Txt(t("จำนวนงวด", "Installments"), 13, false, P.text2)
            Chips(listOf(t("กำหนดจำนวนงวด", "Fixed number"), t("ไม่กำหนดงวด", "Open-ended")), if (openEnded) 1 else 0) { openEnded = it == 1 }
            Txt(if (openEnded) t("จ่ายแต่ดอกไปเรื่อยๆ จนกว่าจะคืนต้น (คืนต้นกี่ครั้งก็ได้ ดอกงวดถัดไปคิดจากต้นที่เหลือ)", "Interest keeps coming each period until the principal is returned (partial returns allowed)")
                else t("จ่ายแต่ดอกทุกงวด แล้วคืนเงินต้นทั้งก้อนในงวดสุดท้าย (จำนวนงวด = ระยะเวลาสูงสุดที่ตกลงกัน)", "Pay interest each period; the whole principal is due in the last installment"), 12, false, P.text2)
            Gap(6)
        }
        if (!open) Field(t("จำนวนงวด", "Installments"), periods, { periods = it.filter { c -> c.isDigit() } }, KeyboardType.Number)
        DateField(t("วันเริ่มสัญญา", "Start date"), start, { start = it })
        Field(t("ค่าธรรมเนียม (บาท, บวกในงวดที่ 1)", "Fee (THB, added to installment 1)"), fee, { fee = it }, KeyboardType.Decimal)
        Field(t("หมายเหตุ", "Notes"), note, { note = it }, singleLine = false)

        val capNow = Calc.capitalTotal(Store.capital.toList(), Store.expenses.toList())
        if (Store.capital.isNotEmpty() && p != null) {
            val lns = Store.loans.toList(); val pys = Store.payments.toList()
            val avail = Calc.available(capNow, Calc.stats(lns, pys).principalLeft) + Calc.profitRemaining(lns, pys, Store.capital.toList(), Store.expenses.toList())
            Txt(t("วงเงินคงเหลือสำหรับปล่อย ฿ ", "Lending limit left ฿ ") + Fmt.money(avail) + if (p > avail) t(" · เงินต้นที่ใส่เกินวงเงิน (บันทึกได้ แต่ควรเพิ่มเงินทุน)", " · principal exceeds the limit (you can still save)") else "",
                13, true, if (p > avail) P.orange else P.dark); Gap(10)
        }
        if (r != null && r.multiply(java.math.BigDecimal(12)) > Calc.LEGAL_ANNUAL_CAP) {
            Txt(t("เตือน: อัตรานี้เทียบเป็น ${r.multiply(java.math.BigDecimal(12)).stripTrailingZeros().toPlainString()}% ต่อปี สูงกว่าเพดาน 15% ต่อปีที่กฎหมายกำหนดไว้ทั่วไปสำหรับผู้ให้กู้ที่ไม่ใช่สถาบันการเงิน ดอกเบี้ยส่วนที่เกินอาจเรียกคืนไม่ได้ ควรปรึกษาผู้เชี่ยวชาญด้านกฎหมายก่อน (แอปไม่ได้ห้ามการบันทึก)",
                "Warning: this equals ${r.multiply(java.math.BigDecimal(12)).stripTrailingZeros().toPlainString()}% per year, above the 15% yearly cap that generally applies to non-financial-institution lenders in Thailand. Excess interest may be unenforceable; consult a lawyer. The app does not block saving."),
                13, true, P.orange, Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(Color(0xFFFFF3E0)).padding(12.dp))
            Gap(10)
        }
        if (preview != null) {
            Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(P.light).padding(14.dp)) {
                Txt(t("ระบบคำนวณให้อัตโนมัติ", "Calculated"), 15, true, P.dark)
                if (draft != null && draft.openEnded) {
                    KV(t("ดอกเบี้ยทุกงวด", "Interest each period"), Fmt.money(Calc.periodInterest(draft)))
                    KV(t("ครบกำหนดงวดแรก", "First due date"), Fmt.date(Calc.dueDay(draft, 1)))
                    if (draft.upfront) { KV(t("หักดอกล่วงหน้า", "Interest deducted"), Fmt.money(Calc.upfrontInterest(draft))); KV(t("ยอดที่ลูกหนี้ได้รับจริง", "Net paid out"), Fmt.money(Calc.netDisbursed(draft))) }
                    Txt(t("คืนต้นเมื่อไหร่ก็ได้ ตอนรับเงินกด \"คืนต้น\" ในหน้าตารางชำระ", "Return principal any time from the schedule screen"), 12, false, P.text2)
                } else {
                KV(t("ยอดต่องวด (งวดที่ 1)", "Installment 1"), Fmt.money(preview.first().amount))
                if (draft != null && draft.method == 2 && draft.upfront) { KV(t("หักดอกล่วงหน้า", "Interest deducted"), Fmt.money(Calc.upfrontInterest(draft))); KV(t("ยอดที่ลูกหนี้ได้รับจริง", "Net paid out"), Fmt.money(Calc.netDisbursed(draft))) }
                KV(t("ดอกเบี้ยรวม", "Total interest"), Fmt.money(preview.fold(Calc.ZERO) { a, i -> a + i.interest }))
                KV(t("ครบกำหนดงวดสุดท้าย", "Last due date"), Fmt.date(preview.last().due))
                KV(t("ยอดที่ต้องได้รับทั้งหมด", "Total receivable"), Fmt.money(preview.fold(Calc.ZERO) { a, i -> a + i.amount }), P.dark)
                }
            }
        }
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
    Page(t("สัญญาเงินกู้", "Loan contract"), right = "PDF", onRight = { savePdf("contract-${loan.id}.pdf", Docs.contract(loan, debtor)) }, bottom = {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PBtn(t("บันทึก PDF", "Save PDF"), { savePdf("contract-${loan.id}.pdf", Docs.contract(loan, debtor)) }, Modifier.weight(1f), outline = true)
            PBtn(t("ตารางงวด", "Schedule"), { Nav.replace(Screen.Schedule(loan.id)) }, Modifier.weight(1f))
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
            if (loan.method == 2 && loan.upfront) KV(t("หักดอกล่วงหน้า / ยอดที่ได้รับจริง", "Deducted / net paid out"), Fmt.money(Calc.upfrontInterest(loan)) + " / " + Fmt.money(Calc.netDisbursed(loan)))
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

// ================================================================ ตารางชำระเงิน
@Composable
fun ScheduleScreen(loanId: String) {
    val loan = Store.loan(loanId)
    val debtor = loan?.let { Store.debtor(it.debtorId) }
    if (loan == null || debtor == null) { Page(t("ตารางชำระ", "Schedule")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val sum = Calc.summary(loan, Store.payments.toList())
    val savePdf = rememberPdfSaver()
    val next = sum.nextUnpaid
    Page(t("ตารางชำระเงิน", "Payment schedule"), right = "PDF", onRight = { savePdf("contract-${loan.id}.pdf", Docs.contract(loan, debtor)) }, bottom = {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (next != null) PBtn(t("รับเงินงวดที่ ${next.inst.no}", "Receive installment ${next.inst.no}"), { Nav.push(Screen.Receive(loan.id, next.inst.no)) }, Modifier.weight(1f))
            else if (!loan.openEnded || sum.closed) Txt(t("ชำระครบแล้ว", "Fully paid"), 16, true, P.blue, Modifier.weight(1f), TextAlign.Center)
            if (loan.openEnded && !sum.closed) PBtn(t("คืนต้น", "Return principal"), { Nav.push(Screen.ReturnPrincipal(loan.id)) }, Modifier.weight(1f), P.orange, outline = next != null)
        }
    }) {
        Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(P.light).padding(14.dp)) {
            Txt(debtor.name + " · " + loan.id.uppercase(), 15, true, P.dark)
            val paidCount = sum.states.count { it.isPaid }
            if (loan.openEnded) {
                Txt(t("ไม่กำหนดงวด · จ่ายดอกแล้ว $paidCount งวด", "Open-ended · $paidCount periods paid"), 13, false, P.dark)
                Txt(t("ต้นคงเหลือ ${Fmt.money(sum.principalOutstanding)} จาก ${Fmt.money(loan.principal)}", "Principal left ${Fmt.money(sum.principalOutstanding)} of ${Fmt.money(loan.principal)}"), 13, true, P.dark)
            } else
            Txt(t("ชำระแล้ว $paidCount/${loan.periods} งวด · คงค้าง ${Fmt.money(sum.outstanding)}", "Paid $paidCount/${loan.periods} · outstanding ${Fmt.money(sum.outstanding)}"), 13, false, P.dark)
        }
        Gap(10)
        sum.states.forEach { s ->
            val col = when (s.kind) { 0 -> P.green; 2 -> P.blue; 3 -> P.red; else -> P.grey }
            val label = when {
                s.isPaid -> t("จ่ายแล้ว", "Paid")
                s.partial && s.kind == 3 -> t("ค้าง ${s.daysOverdue} วัน (บางส่วน)", "${s.daysOverdue}d late (partial)")
                s.kind == 3 -> t("ค้าง ${s.daysOverdue} วัน", "${s.daysOverdue}d late")
                s.kind == 2 -> t("ครบกำหนดวันนี้", "Due today")
                s.partial -> t("จ่ายบางส่วน", "Partial")
                else -> t("ยังไม่ถึงกำหนด", "Upcoming")
            }
            Row(Modifier.card(12.dp).clickable { if (!s.isPaid || s.penaltyDue.signum() > 0) Nav.push(Screen.Receive(loan.id, s.inst.no)) }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(col), contentAlignment = Alignment.Center) { Txt(if (s.inst.no == Calc.CLOSE_NO) "✓" else "${s.inst.no}", 16, true, Color.White) }
                Box(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Txt(if (s.inst.no == Calc.CLOSE_NO) t("ปิดสัญญา — ${Fmt.money(s.inst.amount)} บาท", "Close — ${Fmt.money(s.inst.amount)} THB") else t("งวดที่ ${s.inst.no} — ${Fmt.money(s.inst.amount)} บาท", "#${s.inst.no} — ${Fmt.money(s.inst.amount)} THB"), 15, true)
                    Txt(t("ครบกำหนด ", "Due ") + Fmt.date(s.inst.due) + if (s.penaltyDue.signum() > 0) t(" · ค่าปรับ ", " · penalty ") + Fmt.money(s.penaltyDue) else "", 12, false, P.text2)
                    if (s.partial) Txt(t("คงเหลือ ", "Left ") + Fmt.money(s.unpaid), 12, true, P.orange)
                }
                Txt(label, 13, true, col)
            }
            Gap(8)
        }
    }
}

// ================================================================ รับเงิน
@Composable
fun ReceiveScreen(loanId: String, instNo: Int) {
    val loan = Store.loan(loanId)
    val debtor = loan?.let { Store.debtor(it.debtorId) }
    if (loan == null || debtor == null) { Page(t("รับเงิน", "Receive")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    var payDay by remember { mutableStateOf(Calc.today()) }
    val st = Calc.states(loan, Store.payments.toList(), payDay).firstOrNull { it.inst.no == instNo }
    if (st == null) { Page(t("รับเงิน", "Receive")) { Txt(t("ไม่พบงวด", "Installment not found"), 16) }; return }
    val dueNow = st.unpaid + st.penaltyDue
    var amountText by remember(payDay) { mutableStateOf(dueNow.toPlainString()) }
    var channel by remember { mutableStateOf(0) }
    var wallet by remember { mutableStateOf(walletForChannel(0, defaultWallet())) }
    var note by remember { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    val channels = listOf(t("เงินสด", "Cash"), t("โอนเงิน", "Transfer"), t("พร้อมเพย์", "PromptPay"), t("อื่นๆ", "Other"))

    Page(t("รับเงิน", "Receive payment"), bottom = {
        Box(Modifier.padding(12.dp)) {
            PBtn(t("บันทึกรับเงิน และออกใบเสร็จ", "Save and issue receipt"), {
                if (done) return@PBtn
                val amt = Calc.parseMoney(amountText)
                when {
                    amt == null || amt.signum() <= 0 -> toast(t("ใส่จำนวนเงินให้ถูกต้อง", "Enter a valid amount"))
                    amt > dueNow -> toast(t("เกินยอดที่ต้องชำระ (${Fmt.money(dueNow)})", "More than the amount due (${Fmt.money(dueNow)})"))
                    payDay > Calc.today() -> toast(t("วันที่รับเงินอยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                    else -> {
                        done = true
                        val penPart = amt.min(st.penaltyDue)
                        val at = LocalDate.ofEpochDay(payDay).atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        val pay = Payment(Store.id(), loan.id, instNo, amt, penPart, at, channels[channel], note.trim(), App.prefs.ownerName.value, Store.nextReceiptNo(payDay), wallet = wallet)
                        Store.addPayment(pay); Nav.replace(Screen.Receipt(pay.id))
                    }
                }
            }, Modifier.fillMaxWidth(), enabled = !done)
        }
    }) {
        Column(Modifier.card()) {
            Txt(t("งวดที่ $instNo — ", "Installment $instNo — ") + debtor.name, 16, true)
            KV(t("ค่างวดคงค้าง", "Installment due"), Fmt.money(st.unpaid))
            KV(t("รวมที่ต้องชำระ", "Total due"), Fmt.money(dueNow), P.green)
        }
        Gap(12)
        DateField(t("วันที่รับเงิน", "Payment date"), payDay, { payDay = it })
        Field(t("จำนวนเงินที่รับ (บาท)", "Amount received (THB)"), amountText, { amountText = it }, KeyboardType.Decimal)
        Txt(t("ช่องทางการจ่าย", "Channel"), 13, false, P.text2); Chips(channels, channel) { channel = it; wallet = walletForChannel(it, wallet) }
        WalletPicker(t("เงินเข้ากระเป๋า", "Into wallet"), wallet) { wallet = it }
        Field(t("หมายเหตุ", "Notes"), note, { note = it }, singleLine = false)
    }
}

// ================================================================ ใบเสร็จ
@Composable
fun ReceiptScreen(paymentId: String) {
    val p = Store.payments.firstOrNull { it.id == paymentId }
    if (p == null) { Page(t("ใบเสร็จ", "Receipt")) { Txt(t("ไม่พบรายการ", "Not found"), 16) }; return }
    val loan = Store.loan(p.loanId); val debtor = loan?.let { Store.debtor(it.debtorId) }
    val savePdf = rememberPdfSaver()
    var askVoid by remember { mutableStateOf(false) }
    Page(t("ใบเสร็จรับเงิน", "Receipt"), right = "PDF", onRight = { savePdf("${p.receiptNo}.pdf", Docs.receipt(p, debtor, loan)) }, bottom = {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PBtn(t("บันทึก PDF", "Save PDF"), { savePdf("${p.receiptNo}.pdf", Docs.receipt(p, debtor, loan)) }, Modifier.weight(1f))
            PBtn(t("กลับ", "Back"), { Nav.pop() }, Modifier.weight(1f), outline = true)
        }
    }) {
        Column(Modifier.card(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(if (p.voided) P.grey else P.green), contentAlignment = Alignment.Center) { Txt(if (p.voided) "×" else "✓", 32, true, Color.White) }
            Gap(8)
            Txt(if (p.voided) t("ยกเลิกรายการแล้ว", "Voided") else t("บันทึกรับเงินแล้ว", "Payment recorded"), 20, true, if (p.voided) P.grey else P.green)
            Txt(t("เลขที่ ", "No. ") + p.receiptNo, 12, false, P.text2); Gap(10)
            KV(t("ลูกหนี้", "Debtor"), debtor?.name ?: "-")
            if (p.principalPay) KV(t("รายการ", "Type"), t("คืนต้น", "Principal returned")) else
            KV(t("งวดที่", "Installment"), if (p.instNo == Calc.CLOSE_NO) Fmt.inst(p.instNo) else "${p.instNo}" + (loan?.let { if (it.openEnded) "" else " / ${it.periods}" } ?: ""))
            KV(t("จำนวนเงิน", "Amount"), Fmt.money(p.amount) + t(" บาท", " THB"), P.green)
            if (p.penaltyPart.signum() > 0) KV(t("  เป็นค่าปรับ", "  of which penalty"), Fmt.money(p.penaltyPart), bold = false)
            KV(t("วันที่ เวลา", "Date / time"), Fmt.dateTime(p.at))
            KV(t("ช่องทาง", "Channel"), p.channel)
            if (loan != null) KV(t("ยอดค้างคงเหลือของสัญญา", "Contract balance"), Fmt.money(Calc.summary(loan, Store.payments.toList()).outstanding))
            KV(t("ผู้บันทึก", "Recorded by"), p.by)
            if (p.note.isNotBlank()) KV(t("หมายเหตุ", "Notes"), p.note, bold = false)
        }
        if (!p.voided) { Gap(12); PBtn(t("ยกเลิกรายการนี้ (บันทึกผิด)", "Void this payment (entered by mistake)"), { askVoid = true }, Modifier.fillMaxWidth(), P.red, outline = true) }
    }
    if (askVoid) Confirm(t("ยกเลิกรายการรับเงิน?", "Void this payment?"), t("รายการจะไม่นับในยอด แต่ยังเก็บไว้ในประวัติและ Audit Log ไม่สามารถกู้คืนได้", "It will no longer count, but stays in the history and audit log. This cannot be undone."),
        t("ยกเลิกรายการ", "Void"), { askVoid = false; Store.voidPayment(p.id) }, { askVoid = false })
}
