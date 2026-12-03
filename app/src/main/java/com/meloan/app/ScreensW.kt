package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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

/** แถบเล็กในหน้าหลัก: เงินอยู่ที่ไหน */
@Composable
fun HomeWalletStrip() {
    val bal = Store.walletBalances()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Store.wallets.forEach { w ->
            Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).clickable { Nav.push(Screen.WalletDetail(w.id)) }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(walletColor(w)))
                Txt("  " + w.name + "  ", 12, false, P.text2, maxLines = 1)
                Txt("฿" + Fmt.money(bal[w.id] ?: Calc.ZERO), 13, true, maxLines = 1)
            }
        }
    }
}

@Composable
fun WalletsScreen() {
    val bal = Store.walletBalances()
    val total = bal.values.fold(Calc.ZERO) { a, b -> a + b }
    Page(t("กระเป๋าเงิน", "Wallets")) {
        Column(Modifier.fillMaxWidth().soft(24.dp, Color.Transparent).background(P.hero).padding(horizontal = 18.dp, vertical = 14.dp)) {
            Txt(t("เงินรวมทุกกระเป๋า", "All wallets"), 13, false, Color(0xFFBCD8FF))
            Txt("฿ " + Fmt.money(total), 28, true, Color.White, maxLines = 1)
        }
        Gap(12)
        Column(Modifier.fillMaxWidth().soft()) {
            Store.wallets.forEachIndexed { k, w ->
                if (k > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Color(0xFFE3ECF8)))
                Row(Modifier.fillMaxWidth().clickable { Nav.push(Screen.WalletDetail(w.id)) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(walletColor(w)), contentAlignment = Alignment.Center) {
                        Txt(if (w.type == 0) "฿" else w.name.take(1), 15, true, Color.White)
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Txt(w.name, 15, true, maxLines = 1)
                        Txt(walletTypeName(w.type) + (if (w.accNo.isNotBlank()) " · " + w.accNo else ""), 12, false, P.text2, maxLines = 1)
                    }
                    val b = bal[w.id] ?: Calc.ZERO
                    Txt("฿ " + Fmt.money(b), 15, true, if (b.signum() < 0) P.red else P.text, maxLines = 1)
                    Txt("  ›", 15, true, P.text2)
                }
            }
        }
        Gap(14)
        if (Cloud.canManage) { PBtn(t("+ เพิ่มบัญชี / กระเป๋า", "+ Add wallet"), { Nav.push(Screen.WalletForm(null)) }, Modifier.fillMaxWidth(), outline = true); Gap(8) }
        PBtn(t("โอนระหว่างกระเป๋า", "Transfer between wallets"), { Nav.push(Screen.WalletTransfer) }, Modifier.fillMaxWidth(), enabled = Store.wallets.size > 1)
        Gap(8)
        Txt(t("กดที่กระเป๋าเพื่อดูรายการเข้า-ออก หรือแก้ชื่อ · ยอดติดลบสีแดง = บันทึกกระเป๋าไม่ตรงกับเงินจริง ให้โอนปรับ", "Tap a wallet for its history or to rename. Red = negative; transfer to fix."), 12, false, P.text2)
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
    Page(t("โอนระหว่างกระเป๋า", "Transfer"), bottom = {
        Box(Modifier.padding(12.dp)) {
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
                        Txt(m.label + if (m.voided) t(" (ยกเลิก)", " (void)") else "", 15, true, if (m.voided) P.text2 else P.text, maxLines = 1)
                    }
                    Txt(Fmt.dateTime(m.at) + if (m.sub.isNotBlank()) " · " + m.sub else "", 12, false, P.text2, maxLines = 1)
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
    val states = Calc.states(loan, Store.payments.toList(), payDay).filter { !it.isPaid }
    // งวดที่ถึงกำหนดแล้ว ถ้าไม่มีให้ใช้งวดถัดไป (จ่ายล่วงหน้า)
    val targets = states.filter { it.inst.due <= payDay }.ifEmpty { states.take(1) }
    val dueNow = targets.fold(Calc.ZERO) { a, s -> a + s.unpaid + s.penaltyDue }
    var amountText by remember(payDay) { mutableStateOf(dueNow.toPlainString()) }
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
    Page(t("รับเงิน", "Receive payment"), bottom = {
        Box(Modifier.padding(12.dp)) {
            PBtn(t("บันทึกรับเงิน และออกใบเสร็จ", "Save and issue receipt"), {
                if (done) return@PBtn
                when {
                    amt == null || amt.signum() <= 0 -> toast(t("ใส่จำนวนเงินให้ถูกต้อง", "Enter a valid amount"))
                    amt > dueNow -> toast(t("เกินยอดที่ต้องชำระ (${Fmt.money(dueNow)})", "More than the amount due (${Fmt.money(dueNow)})"))
                    payDay > Calc.today() -> toast(t("วันที่รับเงินอยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                    else -> {
                        done = true
                        val at = LocalDate.ofEpochDay(payDay).atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        val saved = allocate(amt).map { (s, part) ->
                            Payment(Store.id(), loan.id, s.inst.no, part, part.min(s.penaltyDue), at, channels[channel], note.trim(), App.prefs.ownerName.value, Store.nextReceiptNo(payDay), wallet = wallet)
                                .also { Store.addPayment(it) }
                        }
                        if (saved.size > 1) toast(t("บันทึกรับเงิน ${saved.size} งวด", "Recorded ${saved.size} installments"))
                        Nav.replace(Screen.Receipt(saved.last().id))
                    }
                }
            }, Modifier.fillMaxWidth(), enabled = !done)
        }
    }) {
        // พอดีจอเดียว: ชื่อ + ยอดค้างในการ์ดเดียว วันที่กับยอดรับอยู่แถวเดียวกัน
        Column(Modifier.card(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(debtor.photo, debtor.name, 42); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Txt(shortName(debtor.name), 16, true, maxLines = 1)
                    Txt((debtor.phone.ifBlank { t("ไม่มีเบอร์", "No phone") }) + t(" · สัญญาที่ ", " · loan ") + loanNo(loan), 12, false, P.text2, maxLines = 1)
                }
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Color(0xFFE3ECF8)))
            val over = targets.filter { it.kind == 3 }
            val head = when {
                over.isNotEmpty() -> t("ค้างรวม ${targets.size} งวด · เกินนานสุด ${over.maxOf { it.daysOverdue }} วัน", "${targets.size} due · up to ${over.maxOf { it.daysOverdue }}d late")
                targets.firstOrNull()?.kind == 2 -> t("ครบกำหนดวันนี้ · งวด ${targets.first().inst.no}", "Due today · #${targets.first().inst.no}")
                else -> t("จ่ายล่วงหน้า · งวด ${targets.firstOrNull()?.inst?.no ?: ""}", "Early · #${targets.firstOrNull()?.inst?.no ?: ""}")
            }
            Txt(head, 13, false, P.text2, maxLines = 1)
            DueLine(t("ยอดค้าง", "Amount due"), Fmt.money(dueNow), if (over.isNotEmpty()) P.red else P.green, true)
        }
        Gap(10)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DateField(t("วันที่รับเงิน", "Payment date"), payDay, { payDay = it }, Modifier.weight(1f))
            Field(t("ยอดรับ (บาท)", "Amount (THB)"), amountText, { amountText = it }, KeyboardType.Decimal, modifier = Modifier.weight(1f))
        }
        if (amt != null && amt.signum() > 0 && amt < dueNow) Txt(t("ค้างต่อ ฿ ", "Still due ฿ ") + Fmt.money(dueNow - amt), 13, true, P.red, maxLines = 1)
        else Txt(t("จ่ายทีละส่วนได้ ระบบตัดงวดที่ค้างนานสุดก่อน", "Partial payments OK; oldest installment is paid first"), 12, false, P.text2, maxLines = 1)
        Gap(8)
        Txt(t("ช่องทางการจ่าย", "Channel"), 13, false, P.text2); Chips(channels, channel) { channel = it; wallet = walletForChannel(it, wallet) }
        WalletPicker(t("เงินเข้ากระเป๋า", "Into wallet"), wallet, channel) { wallet = it }
        Field(t("หมายเหตุ", "Notes"), note, { note = it })
    }
}

@Composable
private fun DueLine(label: String, value: String, color: Color, bold: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, 14, false, P.text2, Modifier.weight(1f), maxLines = 1)
        Txt("฿ " + value, if (bold) 17 else 15, true, color, maxLines = 1)
    }
}
