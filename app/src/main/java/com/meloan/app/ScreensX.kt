package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// ================================================================ แก้ไข / ลบ ได้ทุกส่วน (รุ่น 3.4)

/** แก้รายการเงินได้ไหม: เจ้าของ/ผู้ดูแลได้ทั้งหมด  ผู้ช่วยทั่วไปแก้ได้เฉพาะรายการภายใน 7 วัน (ใบเสร็จต้องเป็นของตัวเอง)  ลบได้เฉพาะเจ้าของ/ผู้ดูแล */
fun canEditRec(at: Long, by: String? = null): Boolean =
    Cloud.canManage || ((by == null || by == App.prefs.ownerName.value) && System.currentTimeMillis() - at < 7L * 86_400_000L)

/** วันที่ใหม่ แต่คงเวลาเดิมของรายการไว้ */
fun atOnDay(day: Long, oldAt: Long): Long {
    val z = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(oldAt).atZone(z).toLocalTime()
    return LocalDate.ofEpochDay(day).atTime(time).atZone(z).toInstant().toEpochMilli()
}

private val WarnInk = Color(0xFF8A5A00)

@Composable
fun WarnBox(text: String) {
    Txt(text, 13, false, WarnInk, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFF4E5)).padding(12.dp))
    Gap(10)
}

/** กล่องยืนยันก่อนบันทึกการแก้ไข: แสดงค่าเดิม → ค่าใหม่ */
@Composable
fun DiffConfirm(title: String, rows: List<AuditDetail>, warn: String? = null, ok: String = t("ยืนยันแก้ไข", "Confirm"), onOk: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(onDismissRequest = onCancel, title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (rows.isEmpty()) Txt(t("ไม่มีอะไรเปลี่ยน", "Nothing changed"), 14, false, P.text2)
                rows.forEach { d ->
                    Txt(d.label, 13, false, P.text2)
                    if (d.after != null) Row {
                        Txt(d.value.ifBlank { "-" }, 14, false, P.text2, Modifier.weight(1f))
                        Txt("→ " + d.after.ifBlank { "-" }, 14, true, P.red, Modifier.weight(1f))
                    } else Txt(d.value, 14, true)
                    Gap(6)
                }
                if (warn != null) { Gap(4); Txt(warn, 13, false, WarnInk) }
            }
        },
        confirmButton = { TextButton(onClick = onOk) { Text(ok) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(t("ยกเลิก", "Cancel")) } })
}

@Composable
fun DeleteBtn(label: String, onClick: () -> Unit) {
    Gap(12); PBtn(label, onClick, Modifier.fillMaxWidth(), P.red, outline = true)
}

private fun moneyRow(label: String, a: java.math.BigDecimal, b: java.math.BigDecimal) =
    if (a.compareTo(b) == 0) null else AuditDetail(label, "฿ " + Fmt.money(a), "฿ " + Fmt.money(b))

// ---------------------------------------------------------------- แก้ใบเสร็จ
/** true = ใส่ยอดนี้ไม่ได้ (บอกเหตุผลให้แล้ว) */
private fun overRoom(l: Loan, p: Payment, no: Int, v: java.math.BigDecimal): Boolean {
    val room = Calc.roomFor(l, Store.payments.toList(), p, no)
    if (room != null && v <= room) return false
    toast(if (room == null) t("ไม่มีงวดที่ $no ในสัญญานี้", "No installment $no in this loan")
        else t("ใส่ได้ไม่เกิน ฿${Fmt.money(room)} ส่วนที่เกินให้กดรับเงินเพิ่มอีกรายการ", "At most ${Fmt.money(room)}. Record the rest as another payment"))
    return true
}

@Composable
fun PaymentEditScreen(id: String) {
    val p = remember(id) { Store.payments.firstOrNull { it.id == id } }
    if (p == null) { Page(t("แก้ไขการรับเงิน", "Edit payment")) { Txt(t("ไม่พบรายการ", "Not found"), 16) }; return }
    val loan = Store.loan(p.loanId) ?: Store.voidedLoans.firstOrNull { it.id == p.loanId }
    val debtor = loan?.let { Store.debtor(it.debtorId) }
    val channels = payChannels()
    val ch0 = if (isCashChannel(p.channel)) 0 else 1
    var amt by remember { mutableStateOf(p.amount.toPlainString()) }
    var day by remember { mutableStateOf(Calc.dayOf(p.at)) }
    var inst by remember { mutableStateOf(p.instNo.toString()) }
    var channel by remember { mutableStateOf(ch0) }
    var wallet by remember { mutableStateOf(p.wallet) }
    var note by remember { mutableStateOf(p.note) }
    var ask by remember { mutableStateOf<Payment?>(null) }
    var askDel by remember { mutableStateOf(false) }
    val showInst = !p.principalPay && p.instNo != Calc.CLOSE_NO
    fun build(): Payment? {
        val v = Calc.parseMoney(amt); val n = inst.toIntOrNull()
        return when {
            v == null || v.signum() <= 0 -> { toast(t("ใส่จำนวนเงินให้ถูกต้อง", "Enter a valid amount")); null }
            day > Calc.today() -> { toast(t("วันที่อยู่ในอนาคตไม่ได้", "Date cannot be in the future")); null }
            showInst && (n == null || n < 1 || (loan != null && !loan.openEnded && n > loan.periods)) -> { toast(t("เลขงวดไม่ถูกต้อง", "Invalid installment")); null }
            // กันยอดเกินงวด: ส่วนเกินจะไม่ไปตัดงวดอื่น (รายการเดิมที่ไม่ได้เพิ่มยอดหรือย้ายงวดยังแก้อย่างอื่นได้)
            loan != null && !p.voided && !loan.voided && (v > p.amount || (showInst && n != p.instNo)) && overRoom(loan, p, if (showInst) n!! else p.instNo, v) -> null
            else -> p.copy(amount = v, penaltyPart = p.penaltyPart.min(v), at = if (day == Calc.dayOf(p.at)) p.at else atOnDay(day, p.at),
                instNo = if (showInst) n!! else p.instNo, channel = if (channel == ch0) p.channel else channels[channel], wallet = wallet, note = note.trim())
        }
    }
    Page(t("แก้ไขการรับเงิน", "Edit payment"), bell = false, bottom = {
        Box(Modifier.padding(12.dp)) { PBtn(t("บันทึกการแก้ไข", "Save changes"), { build()?.let { ask = it } }, Modifier.fillMaxWidth()) }
    }) {
        Column(Modifier.card(14.dp)) {
            Txt(t("ใบเสร็จ ", "Receipt ") + p.receiptNo + (debtor?.let { " · " + shortName(it.name) } ?: ""), 15, true, P.dark)
            if (loan != null && !loan.voided) Txt(t("สัญญาที่ ", "Loan ") + loanNo(loan) + if (p.principalPay) t(" · คืนต้น", " · principal") else "", 13, false, P.text2)
        }
        Gap(10)
        WarnBox(t("แก้ย้อนหลังทำให้ยอดค้าง กำไร และเงินในกระเป๋าเปลี่ยน ระบบคำนวณใหม่ให้ทั้งหมด", "Editing changes balances, profit and wallets. Everything is recalculated."))
        Field(t("ยอดรับ (บาท)", "Amount (THB)"), amt, { amt = it }, KeyboardType.Decimal)
        DateField(t("วันที่รับ", "Date"), day, { day = it })
        if (showInst) Field(t("งวดที่", "Installment no."), inst, { inst = it.filter { c -> c.isDigit() }.take(4) }, KeyboardType.Number)
        Txt(t("ช่องทาง", "Channel"), 13, false, P.text2); Chips(channels, channel) { channel = it; wallet = walletForChannel(it, wallet) }
        WalletPicker(t("เงินเข้ากระเป๋า", "Into wallet"), wallet, channel) { wallet = it }
        Field(t("หมายเหตุ", "Notes"), note, { note = it }, singleLine = false)
        if (Cloud.canManage) DeleteBtn(t("ลบใบเสร็จนี้", "Delete this receipt")) { askDel = true }
        Gap(20)
    }
    ask?.let { upd ->
        val pays = Store.payments.toList()
        val rows = Store.diffOf(Store.payFields(p), Store.payFields(upd)).toMutableList()
        if (loan != null) {
            val a = Calc.summary(loan, pays).outstanding; val b = Calc.summary(loan, pays.map { if (it.id == p.id) upd else it }).outstanding
            moneyRow(t("ยอดค้างของสัญญา", "Loan balance"), a, b)?.let { rows.add(it) }
        }
        DiffConfirm(t("ยืนยันการแก้ไข", "Confirm changes"), rows, onOk = {
            ask = null; if (rows.isEmpty()) Nav.pop() else if (Store.updatePayment(upd)) { toast(t("แก้ไขแล้ว", "Updated")); Nav.pop() }
        }, onCancel = { ask = null })
    }
    if (askDel) Confirm(t("ลบใบเสร็จ ${p.receiptNo}?", "Delete receipt ${p.receiptNo}?"), t("ยอด ฿", "Amount ฿") + Fmt.money(p.amount) + t(" จะไม่นับในยอดใดๆ รายการย้ายไปถังขยะ กู้คืนได้", " will no longer count. It moves to Trash and can be restored."),
        t("ลบ", "Delete"), { askDel = false; if (Store.deletePayment(p.id)) { toast(t("ลบแล้ว", "Deleted")); Nav.pop(); if (Nav.stack.lastOrNull() is Screen.Receipt) Nav.pop() } }, { askDel = false })
}

// ---------------------------------------------------------------- แก้รายการเงินทุน
@Composable
fun CapitalEditScreen(id: String) {
    val c = remember(id) { Store.capital.firstOrNull { it.id == id } }
    if (c == null) { Page(t("แก้ไขรายการเงินทุน", "Edit capital entry")) { Txt(t("ไม่พบรายการ", "Not found"), 16) }; return }
    val k0 = when { c.kind == 1 -> 2; c.amount.signum() >= 0 -> 0; else -> 1 }
    var kind by remember { mutableStateOf(k0) }
    var amt by remember { mutableStateOf(c.amount.abs().toPlainString()) }
    var day by remember { mutableStateOf(Calc.dayOf(c.at)) }
    var wallet by remember { mutableStateOf(c.wallet) }
    var note by remember { mutableStateOf(c.note) }
    var ask by remember { mutableStateOf<CapitalEntry?>(null) }
    var askDel by remember { mutableStateOf(false) }
    Page(t("แก้ไขรายการเงินทุน", "Edit capital entry"), bell = false, bottom = {
        Box(Modifier.padding(12.dp)) {
            PBtn(t("บันทึกการแก้ไข", "Save changes"), {
                val v = Calc.parseMoney(amt)
                when {
                    v == null || v.signum() <= 0 -> toast(t("ใส่จำนวนเงินให้ถูกต้อง", "Enter a valid amount"))
                    day > Calc.today() -> toast(t("วันที่อยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                    else -> ask = c.copy(amount = if (kind == 0) v else v.negate(), kind = if (kind == 2) 1 else 0,
                        at = if (day == Calc.dayOf(c.at)) c.at else atOnDay(day, c.at), wallet = wallet, note = note.trim())
                }
            }, Modifier.fillMaxWidth())
        }
    }) {
        WarnBox(t("แก้ย้อนหลังทำให้เงินทุน กำไรคงเหลือ และเงินในกระเป๋าเปลี่ยน", "Editing changes capital, profit left and wallet balances."))
        Txt(t("รายการ", "Type"), 13, false, P.text2)
        Chips(listOf(t("ใส่เงินทุน", "Add capital"), t("ถอนเงินทุน", "Withdraw capital"), t("ถอนกำไร", "Withdraw profit")), kind) { kind = it }
        Field(t("จำนวนเงิน (บาท)", "Amount (THB)"), amt, { amt = it }, KeyboardType.Decimal)
        DateField(t("วันที่", "Date"), day, { day = it })
        WalletPicker(if (kind == 0) t("เข้ากระเป๋า", "Into wallet") else t("ออกจากกระเป๋า", "From wallet"), wallet) { wallet = it }
        Field(t("หมายเหตุ", "Note"), note, { note = it })
        if (Cloud.canManage) DeleteBtn(t("ลบรายการนี้", "Delete this entry")) { askDel = true }
        Gap(20)
    }
    ask?.let { upd ->
        val rows = Store.diffOf(Store.capFields(c), Store.capFields(upd))
        DiffConfirm(t("ยืนยันการแก้ไข", "Confirm changes"), rows, onOk = { ask = null; if (rows.isNotEmpty()) { Store.updateCapital(upd); toast(t("แก้ไขแล้ว", "Updated")) }; Nav.pop() }, onCancel = { ask = null })
    }
    if (askDel) Confirm(t("ลบรายการเงินทุน?", "Delete this entry?"), t("ยอด ฿", "Amount ฿") + Fmt.money(c.amount.abs()) + t(" ย้ายไปถังขยะ กู้คืนได้", " moves to Trash and can be restored."),
        t("ลบ", "Delete"), { askDel = false; Store.deleteCapital(c.id); toast(t("ลบแล้ว", "Deleted")); Nav.pop() }, { askDel = false })
}

// ---------------------------------------------------------------- แก้การโอนระหว่างกระเป๋า
@Composable
fun TransferEditScreen(id: String) {
    val x = remember(id) { Store.transfers.firstOrNull { it.id == id } }
    if (x == null) { Page(t("แก้ไขการโอน", "Edit transfer")) { Txt(t("ไม่พบรายการ", "Not found"), 16) }; return }
    var from by remember { mutableStateOf(x.from) }
    var to by remember { mutableStateOf(x.to) }
    var amt by remember { mutableStateOf(x.amount.toPlainString()) }
    var day by remember { mutableStateOf(Calc.dayOf(x.at)) }
    var note by remember { mutableStateOf(x.note) }
    var ask by remember { mutableStateOf<Transfer?>(null) }
    var askDel by remember { mutableStateOf(false) }
    Page(t("แก้ไขการโอน", "Edit transfer"), bell = false, bottom = {
        Box(Modifier.padding(12.dp)) {
            PBtn(t("บันทึกการแก้ไข", "Save changes"), {
                val v = Calc.parseMoney(amt)
                when {
                    Calc.walletKey(Store.wallets, from) == Calc.walletKey(Store.wallets, to) -> toast(t("เลือกกระเป๋าต้นทางและปลายทางให้ต่างกัน", "Pick two different wallets"))
                    v == null || v.signum() <= 0 -> toast(t("ใส่จำนวนเงินให้ถูกต้อง", "Enter a valid amount"))
                    day > Calc.today() -> toast(t("วันที่อยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                    else -> ask = x.copy(from = from, to = to, amount = v, at = if (day == Calc.dayOf(x.at)) x.at else atOnDay(day, x.at), note = note.trim())
                }
            }, Modifier.fillMaxWidth())
        }
    }) {
        if (x.voided) WarnBox(t("รายการนี้ถูกยกเลิกไว้แล้ว ไม่นับในยอด", "This transfer is voided and not counted."))
        WalletPicker(t("จาก", "From"), from) { from = it }
        WalletPicker(t("ไป", "To"), to) { to = it }
        Field(t("จำนวนเงิน (บาท)", "Amount (THB)"), amt, { amt = it }, KeyboardType.Decimal)
        DateField(t("วันที่", "Date"), day, { day = it })
        Field(t("หมายเหตุ", "Note"), note, { note = it })
        if (Cloud.canManage) DeleteBtn(t("ลบการโอนนี้", "Delete this transfer")) { askDel = true }
        Gap(20)
    }
    ask?.let { upd ->
        val rows = Store.diffOf(Store.trFields(x), Store.trFields(upd))
        DiffConfirm(t("ยืนยันการแก้ไข", "Confirm changes"), rows, onOk = { ask = null; if (rows.isNotEmpty()) { Store.updateTransfer(upd); toast(t("แก้ไขแล้ว", "Updated")) }; Nav.pop() }, onCancel = { ask = null })
    }
    if (askDel) Confirm(t("ลบการโอนนี้?", "Delete this transfer?"), t("ยอดในกระเป๋าจะกลับเป็นเหมือนก่อนโอน รายการย้ายไปถังขยะ กู้คืนได้", "Balances go back to before the transfer. It moves to Trash."),
        t("ลบ", "Delete"), { askDel = false; Store.deleteTransfer(x.id); toast(t("ลบแล้ว", "Deleted")); Nav.pop() }, { askDel = false })
}
