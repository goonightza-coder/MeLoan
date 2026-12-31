package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

// ================================================================ กระเป๋าเงิน / บัญชี

private val walletColors = listOf(Color(0xFF2E7D32), Color(0xFF1E6BE6), Color(0xFF6A1B9A), Color(0xFFF07C16), Color(0xFF00838F), Color(0xFFAD1457))
fun walletColor(w: Wallet): Color = walletColors[(Store.wallets.indexOfFirst { it.id == w.id }.coerceAtLeast(0)) % walletColors.size]
fun walletTypeName(type: Int) = when (type) { 1 -> t("บัญชีธนาคาร", "Bank"); 2 -> t("อื่นๆ", "Other"); else -> t("เงินสด", "Cash") }

/** ช่องทางรับเงิน: 0 เงินสด  1 โอนเงิน (รายการเก่าที่เป็นพร้อมเพย์/อื่นๆ นับเป็นโอน) */
fun payChannels() = listOf(t("เงินสด", "Cash"), t("โอนเงิน", "Transfer"))
fun isCashChannel(ch: String) = ch == "เงินสด" || ch == "Cash"

/** กระเป๋าที่ใช้กับช่องทางนี้ได้: เงินสด -> กระเป๋าเงินสด  โอน -> บัญชีธนาคาร/อื่นๆ */
fun walletFits(w: Wallet, channel: Int) = if (channel == 0) w.type == 0 else w.type != 0

/** เลือกกระเป๋าให้ตรงช่องทาง: ถ้ากระเป๋าเดิมตรงอยู่แล้วใช้ต่อ ไม่งั้นใช้ตัวแรกที่ตรง */
fun walletForChannel(channel: Int, current: String): String {
    val ws = Store.wallets
    val cur = ws.firstOrNull { it.id == Calc.walletKey(ws, current) }
    if (cur != null && walletFits(cur, channel)) return cur.id
    return ws.firstOrNull { walletFits(it, channel) }?.id ?: current
}

/** ชื่อกระเป๋าพร้อมธนาคาร/เลขบัญชี เช่น "ภิรญา · กสิกร 123-4-5" */
fun walletLabel(id: String): String {
    val ws = Store.wallets
    val w = ws.firstOrNull { it.id == Calc.walletKey(ws, id) } ?: return Store.walletName(id)
    return w.name + listOf(w.bank, w.accNo).filter { it.isNotBlank() }.joinToString(" ").let { if (it.isBlank()) "" else " · $it" }
}
fun walletIsCash(id: String): Boolean { val ws = Store.wallets; return (ws.firstOrNull { it.id == Calc.walletKey(ws, id) }?.type ?: 0) == 0 }

/** ป้าย เงินสด (ส้ม) / โอน (ฟ้า) */
@Composable
fun KindTag(cash: Boolean) {
    Txt(if (cash) t("เงินสด", "Cash") else t("โอน", "Transfer"), 11, true, if (cash) Color(0xFFB26A00) else P.blue,
        Modifier.clip(RoundedCornerShape(10.dp)).background(if (cash) Color(0xFFFFF1D6) else Color(0xFFE3EEFB)).padding(horizontal = 8.dp, vertical = 2.dp), maxLines = 1)
}

/** บรรทัด "รับด้วยอะไร เข้ากระเป๋าไหน" ของใบเสร็จ */
@Composable
fun PayVia(p: Payment) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        KindTag(isCashChannel(p.channel)); Spacer(Modifier.width(6.dp))
        Txt(walletLabel(p.wallet), 12, false, P.text, maxLines = 1)
    }
}

fun defaultWallet(): String = Store.wallets.firstOrNull()?.id ?: Store.MAIN_WALLET

@Composable
fun WalletPicker(label: String, selected: String, channel: Int = -1, onSelect: (String) -> Unit) {
    val all = Store.wallets.toList()
    val ws = if (channel < 0) all else all.filter { walletFits(it, channel) }.ifEmpty { all }
    val bal = Store.walletBalances()
    Txt(label, 13, false, P.text2)
    Chips(ws.map { it.name + "  ฿" + Fmt.money(bal[it.id] ?: Calc.ZERO) }, ws.indexOfFirst { it.id == Calc.walletKey(ws, selected) }.coerceAtLeast(0)) { onSelect(ws[it].id) }
}


private class MRow(val at: Long, val title: String, val sub: String, val amount: BigDecimal, val group: Int, val voided: Boolean, val col: Color, val open: (() -> Unit)?)

/** เมนู 3: เงิน  ยอดทุกกระเป๋าและทุกรายการเข้า-ออกอยู่หน้าเดียว */
@Composable
fun WalletsScreen() {
    val loans = Store.loans.toList(); val pays = Store.payments.toList(); val caps = Store.capital.toList(); val exps = Store.expenses.toList()
    val ws = Store.wallets.toList(); val bal = Store.walletBalances()
    val total = bal.values.fold(Calc.ZERO) { a, b -> a + b }
    val capLeft = Calc.available(Calc.capitalTotal(caps, exps), Calc.stats(loans, pays).principalLeft)
    val profLeft = Calc.profitRemaining(loans, pays, caps, exps)
    var ym by remember { mutableStateOf(java.time.YearMonth.now()) }
    var f by remember { mutableStateOf(0) }     // 0 ทั้งหมด 1 รับ 2 รายจ่าย 3 ปล่อยกู้ 4 ทุน 5 โอน
    var q by remember { mutableStateOf("") }
    var find by remember { mutableStateOf(false) }
    fun wn(id: String) = Store.walletName(Calc.walletKey(ws, id))
    val rows = (Calc.ledger(loans, pays, caps, exps).map { i ->
        val who = i.loanId?.let { lid -> Store.loan(lid)?.let { l -> Store.debtor(l.debtorId)?.name?.let { shortName(it) } } } ?: ""
        val (name, g) = when (i.kind) { 0 -> t("รับเงิน ", "Received ") + who to 1; 1 -> t("ใส่ทุน", "Capital in") to 4; 2 -> t("ปล่อยกู้ ", "Loan to ") + who to 3; 3 -> t("ถอนทุน", "Capital out") to 4; 4 -> t("ถอนกำไร", "Profit out") to 4; else -> t("รายจ่าย ", "Expense ") + i.note to 2 }
        val col = if (i.voided) P.grey else when (g) { 1 -> P.green; 2 -> P.orange; 3 -> P.blue; else -> P.purple }
        val go: (() -> Unit)? = when (i.kind) {
            0 -> i.payId?.let { id -> { Nav.push(Screen.Receipt(id)) } }
            2 -> i.loanId?.let { id -> { Nav.push(Screen.LoanDetail(id)) } }
            5 -> if (canEditRec(i.at)) ({ Nav.push(Screen.ExpenseForm(i.ref)) }) else null
            else -> if (Cloud.canManage) ({ Nav.push(Screen.CapitalEdit(i.ref)) }) else null
        }
        val extra = if (i.kind == 0) i.ref else if (i.kind == 5) "" else i.note
        MRow(i.at, name, listOf(wn(i.wallet), extra).filter { it.isNotBlank() }.joinToString(" · "), i.amount, g, i.voided, col, go)
    } + Store.transfers.toList().map { x -> MRow(x.at, t("โอน ", "Transfer ") + wn(x.from) + " → " + wn(x.to), x.note, x.amount, 5, x.voided, if (x.voided) P.grey else P.text2, if (canEditRec(x.at)) ({ Nav.push(Screen.TransferEdit(x.id)) }) else null) })
        .filter { java.time.YearMonth.from(LocalDate.ofEpochDay(Calc.dayOf(it.at))) == ym }.sortedByDescending { it.at }
    val inSum = rows.filter { !it.voided && it.group != 5 && it.amount.signum() > 0 }.fold(Calc.ZERO) { a, r -> a + r.amount }
    val outSum = rows.filter { !it.voided && it.group != 5 && it.amount.signum() < 0 }.fold(Calc.ZERO) { a, r -> a - r.amount }
    val shown = rows.filter { (f == 0 || it.group == f) && (q.isBlank() || it.title.contains(q.trim(), true) || it.sub.contains(q.trim(), true)) }
    Page(t("เงิน", "Money"), back = false, nav = 2, bottom = {
        Box(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 8.dp)) { EBtn(t("+ บันทึกเงินเข้า-ออก", "+ Record money in / out"), { Nav.push(Screen.ExpenseForm()) }, Modifier.fillMaxWidth(), kind = 1, height = 48) }
    }) {
        FixedFont { Column {
            Column(Modifier.fillMaxWidth().soft(20.dp, Color.Transparent).background(P.hero).padding(horizontal = 16.dp, vertical = 13.dp)) {
                Txt(t("เงินรวมทั้งหมด", "All money"), 13, false, P.soft)
                FitTxt((if (total.signum() < 0) "-฿ " else "฿ ") + Fmt.money(total.abs()), 26, true, Color.White)
                FitTxt(t("ต้นทุน ฿", "Capital ฿") + money0(capLeft) + t(" · กำไร ฿", " · Profit ฿") + money0(profLeft), 12, false, Color.White)
            }
            Gap(10)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ws.forEach { w ->
                    val b = bal[w.id] ?: Calc.ZERO
                    Column(Modifier.widthIn(min = 112.dp).soft(16.dp).clickable { Nav.push(Screen.WalletDetail(w.id)) }.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(9.dp).clip(CircleShape).background(walletColor(w))); Spacer(Modifier.width(6.dp)); Txt(w.name, 13, false, P.text2, maxLines = 1) }
                        Txt("฿" + money0(b), 16, true, if (b.signum() < 0) P.red else P.text, maxLines = 1)
                    }
                }
                if (Cloud.canManage) Box(Modifier.fillMaxHeight().clip(RoundedCornerShape(16.dp)).border(2.dp, Color(0xFFC9D4E6), RoundedCornerShape(16.dp)).clickable { Nav.push(Screen.WalletForm(null)) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Txt(t("+ กระเป๋า", "+ Wallet"), 13, true, P.primary, maxLines = 1) }
            }
            Gap(12)
            MonthSwitcher(ym) { ym = it }
            Row(Modifier.fillMaxWidth().soft(16.dp).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Txt(t("เงินเข้า", "In"), 12, false, P.text2); FitTxt("฿" + money0(inSum), 16, true, P.green) }
                Column(Modifier.weight(1f)) { Txt(t("เงินออก", "Out"), 12, false, P.text2); FitTxt("฿" + money0(outSum), 16, true, P.orange) }
                Txt(if (find) t("ปิดค้นหา", "Close") else t("ค้นหา", "Find"), 13, true, P.primary, Modifier.clickable { find = !find; if (!find) q = "" }.padding(6.dp))
            }
            Gap(8)
            if (find) Field(t("ค้นหาชื่อ รายการ หรือเลขใบเสร็จ", "Search name, item or receipt"), q, { q = it })
            SegTabs(listOf(t("ทั้งหมด", "All"), t("รับ", "In"), t("จ่าย", "Exp."), t("ปล่อยกู้", "Loans"), t("ทุน", "Capital"), t("โอน", "Move")), f) { f = it }
            Gap(8)
            if (shown.isEmpty()) Txt(t("ไม่มีรายการ", "Nothing here"), 14, false, P.text2, Modifier.fillMaxWidth().padding(22.dp), TextAlign.Center)
            else {
                if (f != 0) Txt(t("รวม ${shown.count { !it.voided }} รายการ ฿", "${shown.count { !it.voided }} items ฿") + Fmt.money(shown.filter { !it.voided }.fold(Calc.ZERO) { a, r -> a + r.amount }.abs()), 13, true, P.text2, Modifier.padding(start = 4.dp, bottom = 6.dp))
                Column(Modifier.fillMaxWidth().soft(18.dp)) {
                    shown.forEachIndexed { k, r ->
                        if (k > 0) HLine()
                        Row(Modifier.fillMaxWidth().clickable(enabled = r.open != null) { r.open?.invoke() }.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Txt(r.title + if (r.voided) t(" (ยกเลิก)", " (void)") else "", 14, true, if (r.voided) P.grey else P.text)
                                Txt(Fmt.date(Calc.dayOf(r.at)) + if (r.sub.isNotBlank()) " · " + r.sub else "", 12, false, P.text2)
                            }
                            Txt((if (r.group == 5) "" else if (r.amount.signum() >= 0) "+" else "-") + "฿" + Fmt.money(r.amount.abs()), 14, true, r.col, maxLines = 1)
                        }
                    }
                }
                Txt(t("แตะรายการเพื่อดู แก้ไข หรือลบ", "Tap an item to view, edit or delete"), 12, false, P.text2, Modifier.fillMaxWidth().padding(8.dp), TextAlign.Center)
            }
        } }
    }
}

/** เลือกว่าจะบันทึกอะไร ใช้ร่วมกันทุกฟอร์มของหน้าเงิน */
@Composable
fun EntryTypes(cur: Int) {
    Txt(t("ทำรายการอะไร", "What is this?"), 14, true, P.text, Modifier.padding(start = 2.dp, bottom = 6.dp))
    val opts = listOf(t("รายจ่าย", "Expense"), t("โอนกระเป๋า", "Transfer")) + if (Cloud.canManage) listOf(t("ใส่ทุน", "Capital in"), t("ถอนทุน", "Capital out"), t("ถอนกำไร", "Profit out")) else emptyList()
    opts.withIndex().toList().let { listOf(it.take(2), it.drop(2)) }.filter { it.isNotEmpty() }.forEach { row ->
        Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { (i, o) ->
                val on = i == cur
                Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(if (on) P.light else Color.White).border(2.dp, if (on) P.primary else Color(0xFFD5DEEC), RoundedCornerShape(13.dp))
                    .clickable { if (!on) Nav.replace(when (i) { 0 -> Screen.ExpenseForm(); 1 -> Screen.WalletTransfer; else -> Screen.CapitalForm(i) }) }, contentAlignment = Alignment.Center) { Txt(o, 14, true, if (on) P.primary else P.text, maxLines = 1) }
            }
        }
    }
    Gap(8)
}

@Composable
fun CapitalFormScreen(mode: Int) {
    val loans = Store.loans.toList(); val pays = Store.payments.toList(); val caps = Store.capital.toList(); val exps = Store.expenses.toList()
    val capLeft = Calc.available(Calc.capitalTotal(caps, exps), Calc.stats(loans, pays).principalLeft)
    val profLeft = Calc.profitRemaining(loans, pays, caps, exps)
    var amt by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(Calc.today()) }; var wallet by remember { mutableStateOf(defaultWallet()) }
    var done by remember { mutableStateOf(false) }
    val v = Calc.parseMoney(amt)
    Page(t("บันทึกเงินเข้า-ออก", "Record money"), bottom = {
        Box(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 10.dp)) {
            EBtn(t("บันทึก", "Save") + if (v != null && v.signum() > 0) " ฿" + Fmt.money(v) else "", {
                if (done) return@EBtn
                when {
                    v == null || v.signum() <= 0 -> toast(t("ใส่จำนวนเงินให้ถูกต้อง", "Enter a valid amount"))
                    day > Calc.today() -> toast(t("วันที่อยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                    else -> {
                        done = true
                        val at = LocalDate.ofEpochDay(day).atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        Store.addCapital(if (mode == 2) v else v.negate(), note.trim(), if (mode == 4) 1 else 0, at, wallet)
                        val left = if (mode == 4) profLeft - v else capLeft - v
                        toast(if (mode != 2 && left.signum() < 0) t("บันทึกแล้ว · เตือน: ถอนเกินยอดที่มี", "Saved · more than available") else t("บันทึกแล้ว", "Saved"))
                        Nav.pop()
                    }
                }
            }, Modifier.fillMaxWidth(), kind = 1, height = 50, size = 16)
        }
    }) {
        EntryTypes(mode)
        Field(t("จำนวนเงิน (บาท)", "Amount (THB)"), amt, { amt = it }, KeyboardType.Decimal)
        if (mode != 2) { Txt(if (mode == 4) t("กำไรที่ถอนได้ ฿", "Profit available ฿") + Fmt.money(profLeft) else t("ทุนที่ถอนได้ ฿", "Capital available ฿") + Fmt.money(capLeft), 13, true, P.text2, Modifier.padding(start = 4.dp)); Gap(8) }
        WalletPicker(if (mode == 2) t("เงินเข้ากระเป๋า", "Into wallet") else t("ถอนจากกระเป๋า", "From wallet"), wallet) { wallet = it }
        Gap(4)
        DateField(t("วันที่", "Date"), day, { day = it })
        Field(t("หมายเหตุ (ไม่ใส่ก็ได้)", "Note (optional)"), note, { note = it })
    }
}

@Composable
fun WalletFormScreen(id: String?) {
    val old = remember(id) { id?.let { i -> Store.wallets.firstOrNull { it.id == i } } }
    var type by remember { mutableStateOf(old?.type ?: 1) }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var bank by remember { mutableStateOf(old?.bank ?: "") }
    var acc by remember { mutableStateOf(old?.accNo ?: "") }
    var opening by remember { mutableStateOf("") }
    var from by remember { mutableStateOf(defaultWallet()) }
    var done by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf(false) }
    val bal = Store.walletBalances()
    Page(if (old == null) t("เพิ่มบัญชี", "Add wallet") else t("แก้บัญชี", "Edit wallet"), bottom = {
        Box(Modifier.padding(12.dp)) {
            PBtn(t("บันทึก", "Save"), {
                if (done) return@PBtn
                val op = if (opening.isBlank()) Calc.ZERO else Calc.parseMoney(opening)
                when {
                    name.isBlank() -> toast(t("ใส่ชื่อบัญชี", "Enter a name"))
                    Store.wallets.any { it.name == name.trim() && it.id != old?.id } -> toast(t("มีชื่อนี้แล้ว", "Name already used"))
                    op == null || op.signum() < 0 -> toast(t("ยอดเงินไม่ถูกต้อง", "Invalid amount"))
                    else -> {
                        done = true
                        if (old == null) Store.addWallet(Wallet(Store.id(), name.trim(), type, bank.trim(), acc.trim(), System.currentTimeMillis()), op, from)
                        else Store.updateWallet(old.copy(name = name.trim(), type = type, bank = bank.trim(), accNo = acc.trim()))
                        Nav.pop()
                    }
                }
            }, Modifier.fillMaxWidth(), enabled = !done)
        }
    }) {
        Txt(t("ประเภท", "Type"), 13, false, P.text2)
        Chips(listOf(walletTypeName(0), walletTypeName(1), walletTypeName(2)), type) { type = it }
        Field(t("ชื่อที่แสดง", "Display name"), name, { name = it })
        if (type == 1) Field(t("ธนาคาร", "Bank"), bank, { bank = it })
        if (type != 0) Field(t("เลขบัญชี / เบอร์ (ไม่บังคับ)", "Account no. (optional)"), acc, { acc = it })
        if (old == null && Store.wallets.isNotEmpty()) {
            Field(t("ยอดเงินที่อยู่ในบัญชีนี้ตอนนี้ (บาท)", "Money in it now (THB)"), opening, { opening = it }, KeyboardType.Decimal)
            WalletPicker(t("ย้ายมาจาก", "Moved from"), from) { from = it }
            Txt(t("เงินรวมไม่เปลี่ยน แค่แบ่งไปอยู่บัญชีนี้ ถ้าเป็นเงินใหม่ให้บันทึกเป็น \"ใส่เงินทุน\"", "Total does not change; money is moved here. New money = add capital."), 12, false, P.orange)
            Txt(t("คงเหลือใน ", "Left in ") + Store.walletName(from) + ": ฿" + Fmt.money((bal[Calc.walletKey(Store.wallets, from)] ?: Calc.ZERO) - (Calc.parseMoney(opening) ?: Calc.ZERO)), 12, false, P.text2)
        }
        if (old != null && old.id != Store.MAIN_WALLET && Cloud.canManage) DeleteBtn(t("ลบกระเป๋านี้", "Delete this wallet")) { askDel = true }
    }
    if (old != null && askDel) {
        val used = Store.walletInUse(old.id)
        if (used > 0) Confirm(t("ลบกระเป๋าไม่ได้", "Cannot delete"), t("มี $used รายการใช้กระเป๋านี้อยู่ แก้รายการเหล่านั้นให้ไปกระเป๋าอื่นก่อน", "$used record(s) use this wallet. Move them to another wallet first."),
            t("ตกลง", "OK"), { askDel = false }, { askDel = false })
        else Confirm(t("ลบกระเป๋า ${old.name}?", "Delete ${old.name}?"), t("ย้ายไปถังขยะ กู้คืนได้", "Moves to Trash and can be restored."), t("ลบ", "Delete"),
            { askDel = false; if (Store.deleteWallet(old.id)) { toast(t("ลบแล้ว", "Deleted")); Nav.pop(); if (Nav.stack.lastOrNull() is Screen.WalletDetail) Nav.pop() } }, { askDel = false })
    }
}

@Composable
fun WalletTransferScreen() {
    val ws = Store.wallets.toList()
    var from by remember { mutableStateOf(ws.firstOrNull()?.id ?: "") }
    var to by remember { mutableStateOf(ws.getOrNull(1)?.id ?: "") }
    var amount by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(Calc.today()) }
    var note by remember { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    Page(t("บันทึกเงินเข้า-ออก", "Record money"), bottom = {
        Box(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 10.dp)) {
            PBtn(t("บันทึกการโอน", "Save transfer"), {
                if (done) return@PBtn
                val v = Calc.parseMoney(amount)
                when {
                    from == to -> toast(t("เลือกกระเป๋าต้นทางและปลายทางให้ต่างกัน", "Pick two different wallets"))
                    v == null || v.signum() <= 0 -> toast(t("ใส่จำนวนเงินให้ถูกต้อง", "Enter a valid amount"))
                    day > Calc.today() -> toast(t("วันที่อยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                    else -> {
                        done = true
                        val at = LocalDate.ofEpochDay(day).atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        Store.addTransfer(Transfer(Store.id(), at, from, to, v, note.trim()))
                        toast(t("บันทึกการโอนแล้ว", "Transfer saved")); Nav.pop()
                    }
                }
            }, Modifier.fillMaxWidth(), enabled = !done)
        }
    }) {
        EntryTypes(1)
        WalletPicker(t("จาก", "From"), from) { from = it }
        WalletPicker(t("ไป", "To"), to) { to = it }
        Field(t("จำนวนเงิน (บาท)", "Amount (THB)"), amount, { amount = it }, KeyboardType.Decimal)
        DateField(t("วันที่", "Date"), day, { day = it })
        Field(t("หมายเหตุ", "Note"), note, { note = it })
        Txt(t("ไม่กระทบเงินรวม กำไร หรือทุน แค่ย้ายที่อยู่ของเงิน", "Does not change totals, profit or capital."), 12, false, P.text2)
    }
}

private class WMove(val at: Long, val label: String, val sub: String, val amount: BigDecimal, val voided: Boolean, val transferId: String?, val otherCash: Boolean? = null)

@Composable
fun WalletDetailScreen(id: String) {
    val w = Store.wallets.firstOrNull { it.id == id }
    if (w == null) { Page(t("กระเป๋าเงิน", "Wallet")) { Txt(t("ไม่พบ", "Not found"), 16) }; return }
    val ws = Store.wallets.toList()
    val bal = Store.walletBalances()[w.id] ?: Calc.ZERO
    var voidId by remember { mutableStateOf<String?>(null) }
    val led = Calc.ledger(Store.loans.toList(), Store.payments.toList(), Store.capital.toList(), Store.expenses.toList())
    val moves = ArrayList<WMove>()
    led.filter { Calc.walletKey(ws, it.wallet) == w.id }.forEach { i ->
        val label = when (i.kind) { 0 -> t("รับเงิน", "Received"); 1 -> t("ใส่เงินทุน", "Capital in"); 2 -> t("ปล่อยกู้", "Loan out"); 3 -> t("ถอนเงินทุน", "Capital out"); 4 -> t("ถอนกำไร", "Profit out"); else -> t("รายจ่าย", "Expense") }
        val who = i.loanId?.let { lid -> Store.loans.firstOrNull { it.id == lid }?.let { l -> Store.debtor(l.debtorId)?.name?.let { shortName(it) } } }
        moves.add(WMove(i.at, label, listOfNotNull(who, i.note.takeIf { it.isNotBlank() }).joinToString(" · "), i.amount, i.voided, null))
    }
    Store.transfers.forEach { x ->
        val f = Calc.walletKey(ws, x.from); val to = Calc.walletKey(ws, x.to)
        if (f == w.id) moves.add(WMove(x.at, t("โอนไป ", "To ") + walletLabel(to), x.note, x.amount.negate(), x.voided, x.id, walletIsCash(to)))
        if (to == w.id) moves.add(WMove(x.at, t("โอนจาก ", "From ") + walletLabel(f), x.note, x.amount, x.voided, x.id, walletIsCash(f)))
    }
    Page(w.name, right = if (Cloud.canManage) t("แก้", "Edit") else null, onRight = { Nav.push(Screen.WalletForm(w.id)) }) {
        Column(Modifier.card()) {
            Txt(walletTypeName(w.type) + (if (w.bank.isNotBlank()) " · " + w.bank else "") + (if (w.accNo.isNotBlank()) " · " + w.accNo else ""), 13, false, P.text2)
            Txt("฿ " + Fmt.money(bal), 26, true, if (bal.signum() < 0) P.red else P.text)
        }
        Gap(12)
        Txt(t("รายการเข้า-ออก", "Movements"), 16, true); Gap(6)
        if (moves.isEmpty()) Txt(t("ยังไม่มีรายการ", "Nothing yet"), 14, false, P.text2)
        moves.sortedByDescending { it.at }.forEach { m ->
            Row(Modifier.fillMaxWidth().card(12.dp).clickable(enabled = m.transferId != null && canEditRec(m.at)) { m.transferId?.let { Nav.push(Screen.TransferEdit(it)) } }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (m.otherCash != null) { KindTag(m.otherCash); Spacer(Modifier.width(6.dp)) }
                        Txt(m.label + if (m.voided) t(" (ยกเลิก)", " (void)") else "", 15, true, if (m.voided) P.text2 else P.text)
                    }
                    Txt(Fmt.dateTime(m.at) + if (m.sub.isNotBlank()) " · " + m.sub else "", 12, false, P.text2)
                }
                Txt((if (m.amount.signum() >= 0) "+ ฿ " else "- ฿ ") + Fmt.money(m.amount.abs()), 15, true, if (m.voided) P.text2 else if (m.amount.signum() >= 0) P.green else P.red)
            }
            Gap(6)
        }
        Txt(t("แตะรายการโอนเพื่อแก้ไขหรือลบ", "Tap a transfer to edit or delete"), 12, false, P.text2)
    }
    voidId?.let { vid -> ConfirmReason(t("ยกเลิกการโอนนี้?", "Void this transfer?"), t("ยอดในกระเป๋าจะกลับเป็นเหมือนก่อนโอน", "Balances go back to before the transfer."),
        t("ยกเลิกการโอน", "Void"), { r -> Store.voidTransfer(vid, r); voidId = null }, { voidId = null }) }
}

// ================================================================ รับเงินยอดค้าง (ทยอยจ่ายได้ ตัดงวดที่ค้างนานสุดก่อน)
@Composable
fun ReceiveDueScreen(loanId: String) {
    val loan = Store.loan(loanId); val debtor = loan?.let { Store.debtor(it.debtorId) }
    if (loan == null || debtor == null) { Page(t("รับเงิน", "Receive")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    var payDay by remember { mutableStateOf(Calc.today()) }
    val pays = Store.payments.toList()
    val near = Calc.states(loan, pays, payDay).filter { !it.isPaid }
    // สัญญาไม่กำหนดงวดสร้างตารางถึงงวดถัดไปเท่านั้น จึงมองไปข้างหน้าอีก 12 งวดเพื่อให้จ่ายล่วงหน้าได้
    val states = (if (loan.openEnded && near.isNotEmpty() && near.last().inst.no != Calc.CLOSE_NO) Calc.states(loan, pays, maxOf(payDay, Calc.dueDay(loan, near.last().inst.no + 11))) else near).filter { !it.isPaid }
    // งวดที่ถึงกำหนดแล้ว ถ้าไม่มีให้ใช้งวดถัดไป  กด + เพื่อจ่ายล่วงหน้าหลายงวด
    val dueCount = states.count { it.inst.due <= payDay }.coerceAtLeast(minOf(1, states.size))
    var picked by remember(payDay) { mutableStateOf(dueCount) }
    fun sumOf(k: Int) = states.take(k).fold(Calc.ZERO) { a, s -> a + s.unpaid + s.penaltyDue }
    val targets = states.take(maxOf(picked, dueCount))
    val dueNow = sumOf(targets.size)
    var amountText by remember(payDay) { mutableStateOf(sumOf(dueCount).toPlainString()) }
    fun choose(k: Int) { picked = k.coerceIn(1, states.size.coerceAtLeast(1)); amountText = sumOf(picked).toPlainString() }
    var channel by remember { mutableStateOf(0) }
    var wallet by remember { mutableStateOf(walletForChannel(0, defaultWallet())) }
    var note by remember { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    val channels = payChannels()
    val amt = Calc.parseMoney(amountText)
    // แบ่งเงินลงแต่ละงวด เรียงจากงวดที่ครบก่อน
    fun allocate(total: BigDecimal): List<Pair<Calc.InstState, BigDecimal>> {
        var left = total; val out = ArrayList<Pair<Calc.InstState, BigDecimal>>()
        for (s in targets) { if (left.signum() <= 0) break; val part = left.min(s.unpaid + s.penaltyDue); if (part.signum() > 0) { out.add(s to part); left -= part } }
        return out
    }
    Page(t("รับเงิน", "Receive payment"), bell = false, bottom = {
        Box(Modifier.background(P.bg).padding(horizontal = 16.dp, vertical = 10.dp)) {
            EBtn(if (amt != null && amt.signum() > 0) t("ยืนยัน รับเงิน ฿ ", "Confirm ฿ ") + Fmt.money(amt) else t("ใส่จำนวนเงินก่อน", "Enter an amount"), {
                if (done) return@EBtn
                when {
                    amt == null || amt.signum() <= 0 -> toast(t("ใส่จำนวนเงินให้ถูกต้อง", "Enter a valid amount"))
                    amt > dueNow -> toast(t("เกินยอด ${targets.size} งวด (฿${Fmt.money(dueNow)}) ถ้าจ่ายล่วงหน้า กด + เพิ่มงวด", "More than ${targets.size} installments (${Fmt.money(dueNow)}). Tap + to pay ahead"))
                    payDay > Calc.today() -> toast(t("วันที่รับเงินอยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                    else -> {
                        done = true; Store.justPaid.clear()
                        val at = LocalDate.ofEpochDay(payDay).atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        val saved = allocate(amt).map { (s, part) ->
                            Payment(Store.id(), loan.id, s.inst.no, part, part.min(s.penaltyDue), at, channels[channel], note.trim(), App.prefs.ownerName.value, Store.nextReceiptNo(payDay), wallet = wallet)
                                .also { Store.addPayment(it); Store.justPaid.add(it.id) }
                        }
                        if (saved.size > 1) toast(t("บันทึกรับเงิน ${saved.size} งวด", "Recorded ${saved.size} installments"))
                        Nav.replace(Screen.Receipt(saved.last().id))
                    }
                }
            }, Modifier.fillMaxWidth(), kind = 0, height = 52, size = 17)
        }
    }) {
        val over = targets.filter { it.inst.due < payDay }
        val owed = sumOf(dueCount)
        Row(Modifier.card(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(debtor.photo, debtor.name, 44); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Txt(t("จาก ", "From ") + shortName(debtor.name), 16, true)
                Txt(when {
                    over.isNotEmpty() -> t("ค้างอยู่ ฿", "Owes ฿") + Fmt.money(owed) + t(" ($dueCount งวด)", " ($dueCount)")
                    targets.firstOrNull()?.inst?.due == payDay -> t("ครบวันนี้ ฿", "Due today ฿") + Fmt.money(owed)
                    else -> t("จ่ายล่วงหน้า งวดที่ ", "Early, installment ") + (targets.firstOrNull()?.inst?.no ?: "") + " · ฿" + Fmt.money(owed)
                }, 13, true, if (over.isNotEmpty()) P.red else P.green, maxLines = 2)
            }
        }
        Gap(12)
        StepHead(1, t("ได้รับเงินเท่าไร", "How much did you get?"))
        OutlinedTextField(value = amountText, onValueChange = { amountText = it }, singleLine = true, shape = RoundedCornerShape(20.dp), colors = fieldColors(),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = P.text),
            prefix = { Txt("฿ ", 22, true, P.text2) },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
        Gap(8)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            QuickAmt(t("1 งวด ", "1 inst. ") + money0(sumOf(1)), picked == 1, Modifier.weight(1f)) { choose(1) }
            if (dueCount > 1) QuickAmt(t("ที่ค้าง $dueCount งวด", "All $dueCount due"), picked == dueCount, Modifier.weight(1f)) { choose(dueCount) }
            Row(Modifier.weight(1.1f), verticalAlignment = Alignment.CenterVertically) {
                listOf("−" to -1, "+" to 1).forEachIndexed { i, (sign, d) ->
                    if (i == 1) FitTxt("$picked " + t("งวด", "inst."), 14, true, P.text, Modifier.weight(1f), TextAlign.Center)
                    Box(Modifier.size(38.dp).clip(CircleShape).background(P.light).clickable { choose(picked + d) }, contentAlignment = Alignment.Center) { Txt(sign, 20, true, P.primary) }
                }
            }
        }
        Gap(10)
        if (amt != null && amt.signum() > 0) {
            val left = (owed - amt).max(Calc.ZERO)
            val ok = left.signum() == 0
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (ok) Color(0xFFE4F7EE) else Color(0xFFFFF1E0)).padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(t("รับแล้วจะเหลือค้าง", "Left after this"), 13, false, if (ok) P.green else P.orange, Modifier.weight(1f))
                    Txt(if (ok) t("฿ 0  ไม่มีค้าง", "฿ 0  nothing left") else "฿ " + Fmt.money(left), 15, true, if (ok) P.green else P.orange)
                }
            }
        }
        Gap(12)
        StepHead(2, t("รับเป็น", "Received as"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            channels.forEachIndexed { i, c ->
                val on = channel == i
                Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Color(0xFFE4F7EE) else Color.White)
                    .border(if (on) 3.dp else 2.dp, if (on) P.green else Color(0xFFD5DEEC), RoundedCornerShape(16.dp))
                    .clickable { channel = i; wallet = walletForChannel(i, wallet) }, contentAlignment = Alignment.Center) {
                    Txt(c, 14, true, if (on) P.green else P.text, maxLines = 1)
                }
            }
        }
        Gap(6)
        WalletPicker(t("เงินเข้ากระเป๋า", "Into wallet"), wallet, channel) { wallet = it }
        Gap(10)
        StepHead(3, t("วันที่รับเงิน", "Date received"))
        DateField(t("วันที่", "Date"), payDay, { payDay = it })
        Field(t("หมายเหตุ (ไม่ต้องใส่ก็ได้)", "Notes (optional)"), note, { note = it })
    }
}

@Composable
private fun StepHead(n: Int, title: String) {
    Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(P.primary), contentAlignment = Alignment.Center) { Txt("$n", 13, true, Color.White) }
        Spacer(Modifier.width(8.dp)); Txt(title, 15, true, P.text)
    }
}

@Composable
private fun QuickAmt(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(40.dp).clip(RoundedCornerShape(14.dp)).background(if (on) P.primary else Color.White)
        .border(2.dp, if (on) P.primary else Color(0xFFD5DEEC), RoundedCornerShape(16.dp)).clickable { onClick() }.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        FitTxt(text, 13, true, if (on) Color.White else P.text)
    }
}

@Composable
private fun DueLine(label: String, value: String, color: Color, bold: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, 14, false, P.text2, Modifier.weight(1f), maxLines = 1)
        Txt("฿ " + value, if (bold) 17 else 15, true, color, maxLines = 1)
    }
}
