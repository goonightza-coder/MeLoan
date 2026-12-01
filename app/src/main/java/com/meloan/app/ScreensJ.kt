package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// ================================================================ พักชำระ (2.16)
@Composable
fun LoanPauseScreen(loanId: String) {
    val loan = Store.loan(loanId)
    if (loan == null) { Page(t("พักชำระ", "Pause")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val pays = Store.payments.toList()
    val live = pays.filter { it.loanId == loan.id && !it.voided && !it.principalPay }
    val first = remember(loanId) {
        val st = Calc.states(loan, pays)
        (st.firstOrNull { s -> !s.isPaid && s.inst.no != Calc.CLOSE_NO && live.none { it.instNo == s.inst.no } }?.inst?.no ?: ((st.lastOrNull()?.inst?.no ?: 0) + 1)).coerceAtLeast(1)
    }
    val maxFrom = if (loan.openEnded) first + 120 else (loan.periods - 1).coerceAtLeast(1)
    var from by remember { mutableStateOf(first) }
    var count by remember { mutableStateOf(1) }
    var withInt by remember { mutableStateOf(true) }
    var reason by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val err = Calc.pauseError(loan, pays, from, count)
    val preview = loan.copy(pauses = loan.pauses + LoanPause("preview", from, count, withInt, "", 0L, ""))
    val before = Calc.schedule(loan, pays); val after = if (err == null) Calc.schedule(preview, pays) else before
    val inRange = before.filter { it.no in from until from + count }
    val intIn = inRange.fold(Calc.ZERO) { a, i -> a + i.interest }
    val target = from + count
    val tBefore = before.firstOrNull { it.no == target }?.amount; val tAfter = after.firstOrNull { it.no == target }?.amount
    val d = Store.debtor(loan.debtorId)
    FixedFont {
        Page(t("พักชำระ", "Pause payments"), bell = false, bottom = {
            Box(Modifier.fillMaxWidth().background(P.bg).padding(12.dp)) {
                PBtn(t("บันทึกพักชำระ", "Save pause"), {
                    if (saved) return@PBtn
                    if (reason.isBlank()) { toast(t("ใส่เหตุผลก่อน", "Enter a reason")); return@PBtn }
                    val e = Store.addPause(loan.id, from, count, withInt, reason)
                    if (e == null) { saved = true; toast(t("บันทึกพักชำระแล้ว", "Pause saved")); Nav.pop() } else toast(e)
                }, Modifier.fillMaxWidth(), enabled = err == null)
            }
        }) {
            Column(Modifier.card(14.dp)) {
                Txt((d?.let { shortName(it.name) } ?: "") + " · " + t("สัญญาที่ ", "Loan ") + loanNo(loan), 16, true)
                Txt("฿ " + Fmt.money(loan.principal) + " · " + Fmt.monthRate(loan) + " · " + Fmt.methodOf(loan), 12, false, P.text2)
            }
            Gap(12)
            FormStep(t("พักตั้งแต่งวดที่", "From installment")) {
                Stepper(from, { from = it.coerceIn(1, maxFrom) }, { from = (it.toIntOrNull() ?: 1).coerceIn(1, maxFrom) })
                Gap(6); Txt(t("ครบกำหนด ", "Due ") + Fmt.date(Calc.dueDay(loan, from)), 13, false, P.text2)
            }
            FormStep(t("พักกี่งวด", "How many")) {
                Stepper(count, { count = it.coerceIn(1, 24) }, { count = (it.toIntOrNull() ?: 1).coerceIn(1, 24) })
            }
            FormStep(t("แบบพักชำระ", "Type")) {
                MethodOption(t("พักแบบคิดดอก", "Pause with interest"), t("ดอกช่วงพักยังนับ ไปจ่ายรวมที่งวดแรกหลังพัก", "Interest still counts, paid with the first installment after"), withInt) { withInt = true }
                Gap(8)
                MethodOption(t("พักแบบไม่คิดดอก", "Pause without interest"), t("ดอกช่วงพักยกเว้น ไม่ต้องจ่าย", "Interest for the paused installments is waived"), !withInt) { withInt = false }
            }
            FormStep(t("เหตุผล", "Reason")) { Field(t("เช่น ร้านปิดซ่อม", "e.g. shop closed for repairs"), reason, { reason = it.take(120) }) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFF8E1)).padding(14.dp)) {
                Txt(t("สรุปก่อนบันทึก", "Summary"), 14, true, Color(0xFF8A6D00))
                if (err != null) { Gap(4); Txt(err, 14, true, P.red) }
                else {
                    SumLine(t("งวดที่พัก", "Paused"), (if (count == 1) "$from" else "$from-${from + count - 1}") + "  (" + Fmt.date(Calc.dueDay(loan, from)) + " - " + Fmt.date(Calc.dueDay(loan, from + count - 1)) + ")")
                    SumLine(if (withInt) t("ดอกที่พักไว้", "Interest deferred") else t("ดอกที่ยกเว้น", "Interest waived"), "฿ " + Fmt.money(intIn), true)
                    if (tBefore != null && tAfter != null) SumLine(t("งวดที่ $target (", "Inst. $target (") + Fmt.date(Calc.dueDay(loan, target)) + ")", "฿ " + Fmt.money(tBefore) + "  ›  ฿ " + Fmt.money(tAfter), true)
                    Txt(t("เงินต้นรวมและวันครบสัญญาเดิมไม่เปลี่ยน", "Total principal and end date stay the same"), 12, false, P.text2)
                }
            }
            Gap(16)
        }
    }
}

/** แถบบอกการพักชำระบนการ์ดสัญญาและตารางงวด */
@Composable
fun PauseBand(l: Loan, p: LoanPause) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF1E0)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Txt((if (p.withInterest) t("พักชำระแบบคิดดอก", "Paused with interest") else t("พักชำระแบบไม่คิดดอก", "Paused, no interest")) +
            t(" · งวด ", " · inst. ") + (if (p.count == 1) "${p.from}" else "${p.from}-${p.to}") + t(" ถึง ", " until ") + Fmt.date(Calc.dueDay(l, p.to)), 13, true, P.orange)
        Txt(t("จ่ายต่อที่งวด ${p.to + 1} (", "Resume at inst. ${p.to + 1} (") + Fmt.date(Calc.dueDay(l, p.to + 1)) + ")" + if (p.reason.isNotBlank()) " · " + p.reason else "", 12, false, P.text2)
    }
}
