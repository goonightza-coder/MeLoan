package com.meloan.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import java.time.LocalDate
import java.time.YearMonth

// ================================================================ รายจ่ายของกิจการ
private val Border = Color(0xFFE3ECF8)
private val Divider = Color(0xFFE3ECF8)

@Composable
fun MonthSwitcher(ym: YearMonth, onChange: (YearMonth) -> Unit) {
    val year = if (App.prefs.lang.value == "en") ym.year else ym.year + 543
    var dlg by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt("‹", 30, true, P.dark, Modifier.clickable { onChange(ym.minusMonths(1)) }.padding(horizontal = 16.dp), TextAlign.Center)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(24.dp)).background(P.light).clickable { dlg = true }.padding(horizontal = 18.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(monthFull(ym.monthValue) + " " + year, 18, true, maxLines = 1)
                Txt("  ▼", 11, true, P.dark)
            }
        }
        Txt("›", 30, true, P.dark, Modifier.clickable { onChange(ym.plusMonths(1)) }.padding(horizontal = 16.dp), TextAlign.Center)
    }
    if (dlg) MonthPickerDialog(ym, { onChange(it); dlg = false }, { dlg = false })
}

/** เลือกเดือนแบบกว้าง: ตาราง 12 เดือน + เปลี่ยนปีได้ */
@Composable
fun MonthPickerDialog(current: YearMonth, onPick: (YearMonth) -> Unit, onDismiss: () -> Unit) {
    var year by remember { mutableStateOf(current.year) }
    var sel by remember { mutableStateOf(current) }
    val en = App.prefs.lang.value == "en"
    val names = if (en) listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        else listOf("ม.ค.", "ก.พ.", "มี.ค.", "เม.ย.", "พ.ค.", "มิ.ย.", "ก.ค.", "ส.ค.", "ก.ย.", "ต.ค.", "พ.ย.", "ธ.ค.")
    val now = YearMonth.now()
    AlertDialog(onDismissRequest = onDismiss, title = null,
        text = {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Txt("‹", 30, true, P.dark, Modifier.clickable { year-- }.padding(horizontal = 18.dp, vertical = 4.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt(if (en) "$year" else "${year + 543}", 24, true)
                        if (!en) Txt("(ค.ศ. $year)", 12, false, P.text2)
                    }
                    Txt("›", 30, true, P.dark, Modifier.clickable { year++ }.padding(horizontal = 18.dp, vertical = 4.dp))
                }
                Gap(10)
                for (row in 0 until 4) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0 until 3) {
                            val m = row * 3 + c + 1
                            val ym = YearMonth.of(year, m)
                            val on = ym == sel
                            Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp)).background(if (on) P.dark else Color.White)
                                .border(1.dp, if (on) P.dark else if (ym == now) P.blue else Border, RoundedCornerShape(16.dp)).clickable { sel = ym }, contentAlignment = Alignment.Center) {
                                Txt(names[m - 1], 16, true, if (on) Color.White else if (ym == now) P.blue else P.text)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(sel) }) { Text(t("ตกลง", "OK")) } },
        dismissButton = { Row { TextButton(onClick = { year = now.year; sel = now }) { Text(t("เดือนนี้", "This month")) }; TextButton(onClick = onDismiss) { Text(t("ยกเลิก", "Cancel")) } } })
}

fun monthFull(m: Int): String = if (App.prefs.lang.value == "en") java.time.Month.of(m).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
else listOf("มกราคม", "กุมภาพันธ์", "มีนาคม", "เมษายน", "พฤษภาคม", "มิถุนายน", "กรกฎาคม", "สิงหาคม", "กันยายน", "ตุลาคม", "พฤศจิกายน", "ธันวาคม")[m - 1]

/** การ์ดขาวขอบบาง มุมโค้ง ใช้ทั้งหน้าหลักและหน้ารายจ่าย */
fun Modifier.softCard(): Modifier = this.fillMaxWidth().soft().border(1.dp, Border, RoundedCornerShape(18.dp))

@Composable
fun SplitRow(l1: String, v1: String, c1: Color, l2: String, v2: String, c2: Color, labelColor: Color = P.text2, line: Color = Divider, compact: Boolean = false) {
    val ls = if (compact) 12 else 13; val vs = if (compact) 16 else 17
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Txt(l1, ls, false, labelColor, maxLines = 1); Gap(if (compact) 0 else 2); Txt(v1, vs, true, c1, maxLines = 1) }
        Box(Modifier.width(1.dp).background(line).height(if (compact) 34.dp else 40.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp)) { Txt(l2, ls, false, labelColor, maxLines = 1); Gap(if (compact) 0 else 2); Txt(v2, vs, true, c2, maxLines = 1) }
    }
}

@Composable
fun ExpensesScreen() {
    var ym by remember { mutableStateOf(YearMonth.now()) }
    var cat by remember { mutableStateOf(0) }
    var voidId by remember { mutableStateOf<String?>(null) }
    val cats = Store.expenseCats.toList()
    val all = Store.expenses.toList().filter { YearMonth.from(LocalDate.ofEpochDay(Calc.dayOf(it.at))) == ym }
    val live = all.filter { !it.voided }
    val spent = Calc.expenseSum(live)
    val profit = Calc.profitOfMonth(Store.loans.toList(), Store.payments.toList(), ym)
    val net = profit - spent
    val usedCats = (cats + all.map { it.cat }).distinct()
    val chips = listOf(t("ทั้งหมด", "All")) + usedCats
    val catSel = if (cat in chips.indices) cat else 0
    val shown = all.filter { catSel == 0 || it.cat == chips[catSel] }.sortedByDescending { it.at }

    val prevSpent = Calc.expenseSum(Calc.expensesOfMonth(Store.expenses.toList(), ym.minusMonths(1)))
    Page(t("รายจ่าย", "Expenses"), bottom = {
        Box(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 10.dp)) { EBtn(t("+ บันทึกรายจ่าย", "+ Add expense"), { Nav.push(Screen.ExpenseForm()) }, Modifier.fillMaxWidth(), kind = 1, height = 48) }
    }) {
        MonthSwitcher(ym) { ym = it; cat = 0 }
        Column(Modifier.softCard().padding(18.dp)) {
            Txt(t("รายจ่ายเดือนนี้", "Spent this month"), 14, false, P.text2)
            FitTxt("฿ " + Fmt.money(spent), 27, true, P.orange)
            Txt("${live.size} " + t("รายการ · เดือนก่อน ฿", "items · last month ฿") + Fmt.money(prevSpent), 12, false, P.text2, maxLines = 1)
            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp).height(1.dp).background(Divider))
            SplitRow(t("กำไรเดือนนี้ (ก่อนหัก)", "Profit (before)"), "฿ " + Fmt.money(profit), P.text,
                t("กำไรสุทธิ", "Net profit"), (if (net.signum() < 0) "-฿ " else "฿ ") + Fmt.money(net.abs()), if (net.signum() < 0) P.red else P.green)
        }
        Gap(12)
        Chips(chips, catSel) { cat = it }
        if (shown.isEmpty()) Txt(t("ยังไม่มีรายจ่ายในเดือนนี้ กดปุ่มด้านล่างเพื่อบันทึก", "No expenses this month. Tap + to add."), 14, false, P.text2, Modifier.padding(vertical = 20.dp))
        shown.groupBy { Calc.dayOf(it.at) }.forEach { (day, items) ->
            Txt(Fmt.date(day), 14, true, P.text2, Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp))
            Column(Modifier.softCard()) {
                items.forEachIndexed { k, e ->
                    if (k > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Divider))
                    Row(Modifier.fillMaxWidth().clickable(enabled = canEditRec(e.at)) { Nav.push(Screen.ExpenseForm(e.id)) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt(e.note.ifBlank { e.cat } + if (e.voided) t(" (ยกเลิก)", " (void)") else "", 16, true, if (e.voided) P.grey else P.text, maxLines = 1)
                            Txt(e.cat + " · " + (if (e.from == 0) t("หักจากกำไร", "from profit") else t("หักจากเงินทุน", "from capital")), 12, false, P.text2, maxLines = 1)
                        }
                        Txt("฿ " + Fmt.money(e.amount), 16, true, if (e.voided) P.grey else P.orange)
                    }
                }
            }
            Gap(6)
        }
        Gap(6)
        Txt(t("แตะรายการเพื่อแก้ไขหรือลบ · กำไรนับเฉพาะดอกเบี้ยที่เก็บได้ในเดือนนั้น", "Tap an item to edit or delete · profit counts interest collected in that month"), 11, false, P.text2)
    }
    voidId?.let { id ->
        ConfirmReason(t("ยกเลิกรายจ่ายนี้?", "Void this expense?"), t("รายการจะถูกทำเครื่องหมายยกเลิกและไม่นับยอด (ไม่ลบทิ้ง)", "It will be marked void and not counted."), t("ยกเลิกรายการ", "Void"),
            { r -> Store.voidExpense(id, r); voidId = null }, { voidId = null })
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ExpenseFormScreen(id: String? = null) {
    val old = remember(id) { id?.let { i -> Store.expenses.firstOrNull { it.id == i } } }
    var wallet by remember { mutableStateOf(old?.wallet ?: defaultWallet()) }
    var amt by remember { mutableStateOf(old?.amount?.toPlainString() ?: "") }
    var cat by remember { mutableStateOf(old?.cat ?: Store.expenseCats.firstOrNull() ?: "อื่นๆ") }
    var day by remember { mutableStateOf(old?.let { Calc.dayOf(it.at) } ?: Calc.today()) }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var from by remember { mutableStateOf(old?.from ?: 0) }
    var ask by remember { mutableStateOf<Expense?>(null) }
    var askDel by remember { mutableStateOf(false) }
    var addDlg by remember { mutableStateOf(false) }
    var delCat by remember { mutableStateOf<String?>(null) }
    val loans = Store.loans.toList(); val pays = Store.payments.toList(); val caps = Store.capital.toList(); val exps = Store.expenses.toList()
    val profLeft = Calc.profitRemaining(loans, pays, caps, exps)
    val capLeft = Calc.available(Calc.capitalTotal(caps, exps), Calc.stats(loans, pays).principalLeft)

    Page(if (old != null) t("แก้ไขรายจ่าย", "Edit expense") else t("เพิ่มรายจ่าย", "Add expense"), bell = false) {
        if (old?.voided == true) WarnBox(t("รายการนี้ถูกยกเลิกไว้แล้ว ไม่นับในยอด", "This expense is voided and not counted."))
        DateField(t("วันที่", "Date"), day, { day = it })
        Txt(t("หมวด", "Category"), 14, false, P.text2, Modifier.padding(start = 4.dp, bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Store.expenseCats.forEach { c ->
                val on = c == cat
                Txt(c, 15, true, if (on) Color.White else P.text2,
                    Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) P.green else Color.White).border(1.dp, if (on) P.green else Border, RoundedCornerShape(20.dp))
                        .combinedClickable(onClick = { cat = c }, onLongClick = { if (c !in Store.DEFAULT_CATS && Cloud.canManage) delCat = c })
                        .padding(horizontal = 16.dp, vertical = 9.dp), maxLines = 1)
            }
            Txt(t("+ เพิ่มหมวด", "+ Category"), 15, true, P.green,
                Modifier.soft().border(1.dp, P.green, RoundedCornerShape(20.dp)).clickable { addDlg = true }
                    .padding(horizontal = 16.dp, vertical = 9.dp), maxLines = 1)
        }
        Gap(14)
        Field(t("หมายเหตุ", "Note"), note, { note = it })
        Field(t("จำนวนเงิน (บาท)", "Amount (THB)"), amt, { amt = it }, KeyboardType.Decimal)
        WalletPicker(t("จ่ายจากกระเป๋า", "From wallet"), wallet) { wallet = it }
        Txt(t("หักจาก", "Pay from"), 14, false, P.text2, Modifier.padding(start = 4.dp, bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(t("กำไรคงเหลือ", "Profit left") to profLeft, t("เงินทุน", "Capital") to capLeft).forEachIndexed { i, (lab, v) ->
                val on = from == i
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) P.light else Color.White)
                    .border(if (on) 1.5.dp else 1.dp, if (on) P.green else Border, RoundedCornerShape(18.dp)).clickable { from = i }.padding(14.dp)) {
                    Txt(lab, 15, true, if (on) P.dark else P.text, maxLines = 1); Gap(4)
                    Txt("฿ " + Fmt.money(v), 13, false, P.text2, maxLines = 1)
                }
            }
        }
        Gap(18)
        PBtn(if (old != null) t("บันทึกการแก้ไข", "Save changes") else t("บันทึกรายจ่าย", "Save expense"), {
            val v = Calc.parseMoney(amt)
            if (v == null || v.signum() <= 0) toast(t("จำนวนเงินไม่ถูกต้อง", "Invalid amount"))
            else if (day > Calc.today()) toast(t("วันที่อยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
            else if (old != null) ask = old.copy(amount = v, cat = cat, note = note.trim(), from = from, wallet = wallet, at = if (day == Calc.dayOf(old.at)) old.at else atOnDay(day, old.at))
            else {
                val atMs = LocalDate.ofEpochDay(day).atTime(java.time.LocalTime.now()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                Store.addExpense(Expense(Store.id(), atMs, v, cat, note.trim(), from, wallet = wallet))
                val left = if (from == 0) profLeft else capLeft
                if (left - v < Calc.ZERO) toast(if (from == 0) t("บันทึกแล้ว · เตือน: กำไรคงเหลือติดลบ", "Saved · profit left is negative") else t("บันทึกแล้ว · เตือน: เงินทุนคงเหลือติดลบ", "Saved · capital left is negative"))
                else toast(t("บันทึกรายจ่ายแล้ว", "Expense saved"))
                Nav.pop()
            }
        }, Modifier.fillMaxWidth())
        if (old != null && Cloud.canManage) DeleteBtn(t("ลบรายจ่ายนี้", "Delete this expense")) { askDel = true }
        Gap(8)
        Txt(t("กดค้างที่หมวดที่เพิ่มเองเพื่อลบหมวด", "Long-press a custom category to remove it"), 11, false, P.text2)
    }
    if (old != null) ask?.let { upd ->
        val rows = Store.diffOf(Store.expFields(old), Store.expFields(upd))
        DiffConfirm(t("ยืนยันการแก้ไข", "Confirm changes"), rows, onOk = { ask = null; if (rows.isNotEmpty()) { Store.updateExpense(upd); toast(t("แก้ไขแล้ว", "Updated")) }; Nav.pop() }, onCancel = { ask = null })
    }
    if (old != null && askDel) Confirm(t("ลบรายจ่ายนี้?", "Delete this expense?"), t("ยอด ฿", "Amount ฿") + Fmt.money(old.amount) + t(" ย้ายไปถังขยะ กู้คืนได้", " moves to Trash and can be restored."),
        t("ลบ", "Delete"), { askDel = false; Store.deleteExpense(old.id); toast(t("ลบแล้ว", "Deleted")); Nav.pop() }, { askDel = false })
    if (addDlg) {
        var name by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { addDlg = false }, title = { Text(t("เพิ่มหมวดใหม่", "New category")) },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(30) }, singleLine = true, label = { Text(t("ชื่อหมวด", "Name")) }, modifier = Modifier.fillMaxWidth())
                    Gap(6); Txt(t("หมวดที่เพิ่มเองใช้ได้ทั้งตอนบันทึกและกรองรายการ", "Usable when adding and filtering"), 12, false, P.text2)
                }
            },
            confirmButton = { TextButton(onClick = { Store.addExpenseCat(name)?.let { cat = it; addDlg = false } ?: toast(t("ใส่ชื่อหมวด", "Enter a name")) }) { Text(t("เพิ่ม", "Add")) } },
            dismissButton = { TextButton(onClick = { addDlg = false }) { Text(t("ยกเลิก", "Cancel")) } })
    }
    delCat?.let { c ->
        Confirm(t("ลบหมวด \"$c\"?", "Remove \"$c\"?"), t("รายจ่ายเดิมในหมวดนี้ยังอยู่ครบ หมวดจะย้ายไปถังขยะ กู้คืนได้", "Existing expenses keep this category. It moves to Trash and can be restored."), t("ลบหมวด", "Remove"),
            { Store.removeExpenseCat(c); if (cat == c) cat = Store.expenseCats.firstOrNull() ?: "อื่นๆ"; delCat = null }, { delCat = null })
    }
}

// ================================================================ คืนต้น (สัญญาไม่กำหนดงวด)
@Composable
fun ReturnPrincipalScreen(loanId: String) {
    val loan = Store.loan(loanId)
    val debtor = loan?.let { Store.debtor(it.debtorId) }
    if (loan == null || debtor == null || !loan.openEnded) { Page(t("คืนต้น", "Return principal")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val left = Calc.openLeft(loan, Store.payments.toList())
    var payDay by remember { mutableStateOf(Calc.today()) }
    var amountText by remember { mutableStateOf(left.toPlainString()) }
    var channel by remember { mutableStateOf(0) }
    var wallet by remember { mutableStateOf(walletForChannel(0, defaultWallet())) }
    var note by remember { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    val channels = payChannels()
    val amt = Calc.parseMoney(amountText)
    val after = if (amt != null) (left - amt).max(Calc.ZERO) else left

    Page(t("คืนต้น", "Return principal"), bottom = {
        Box(Modifier.padding(12.dp)) {
            PBtn(t("บันทึกคืนต้น และออกใบเสร็จ", "Save and issue receipt"), {
                if (done) return@PBtn
                when {
                    amt == null || amt.signum() <= 0 -> toast(t("ใส่จำนวนเงินให้ถูกต้อง", "Enter a valid amount"))
                    amt > left -> toast(t("เกินต้นคงเหลือ (${Fmt.money(left)})", "More than principal left (${Fmt.money(left)})"))
                    payDay > Calc.today() -> toast(t("วันที่อยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                    payDay < loan.startDay -> toast(t("วันที่ก่อนวันเริ่มสัญญาไม่ได้", "Date is before the loan start"))
                    else -> {
                        done = true
                        val at = LocalDate.ofEpochDay(payDay).atTime(java.time.LocalTime.now()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        val pay = Payment(Store.id(), loan.id, 0, amt, Calc.ZERO, at, channels[channel], note.trim(), App.prefs.ownerName.value, Store.nextReceiptNo(payDay), principalPay = true, wallet = wallet)
                        Store.addPayment(pay); Nav.replace(Screen.Receipt(pay.id))
                    }
                }
            }, Modifier.fillMaxWidth(), enabled = !done)
        }
    }) {
        BorrowerCard(debtor, t("สัญญาที่ ", "Loan ") + loanNo(loan)); Gap(10)
        Column(Modifier.card()) {
            Txt(t("คืนต้น", "Return principal"), 16, true)
            KV(t("ต้นที่ปล่อย", "Principal lent"), Fmt.money(loan.principal))
            KV(t("ต้นคงเหลือ", "Principal left"), Fmt.money(left), P.dark)
            KV(t("ต้นคงเหลือหลังคืน", "Left after this"), Fmt.money(after), if (after.signum() == 0) P.green else P.text)
        }
        Gap(8)
        Txt(if (after.signum() == 0) t("คืนครบ สัญญาจะปิด (ดอกงวดที่ค้างอยู่ยังต้องจ่ายตามปกติ)", "Fully returned: the loan will close once all interest is paid")
            else t("ดอกงวดถัดไปจะคิดจากต้นที่เหลือ", "Next interest is calculated on the remaining principal"), 12, false, P.text2)
        Gap(10)
        DateField(t("วันที่คืนต้น", "Date"), payDay, { payDay = it })
        Field(t("จำนวนต้นที่คืน (บาท)", "Principal returned (THB)"), amountText, { amountText = it }, KeyboardType.Decimal)
        Txt(t("ช่องทางการจ่าย", "Channel"), 13, false, P.text2); Chips(channels, channel) { channel = it; wallet = walletForChannel(it, wallet) }
        WalletPicker(t("เงินเข้ากระเป๋า", "Into wallet"), wallet, channel) { wallet = it }
        Field(t("หมายเหตุ", "Notes"), note, { note = it }, singleLine = false)
    }
}
