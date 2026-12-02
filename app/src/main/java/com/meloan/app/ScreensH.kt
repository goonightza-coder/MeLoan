package com.meloan.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.File
import java.math.BigDecimal

private val Line = Color(0xFFE8EEEA)
private val Amber = Color(0xFF8A6D00)

/** ลำดับสัญญาของลูกหนี้คนนั้น เรียงตามวันเริ่ม (สัญญาที่ 1, 2, ...) */
fun loanNo(l: Loan): Int = Store.loansOf(l.debtorId).sortedWith(compareBy({ it.startDay }, { it.createdAt })).indexOfFirst { it.id == l.id } + 1

fun loanStatus(s: Calc.LoanSummary): Pair<String, Color> = when {
    s.loan.isClosed -> (if (s.loan.closeMode == 1) t("ปิด · ลดยอด", "Closed · written down") else t("ปิดแล้ว", "Closed")) to P.grey
    s.closed -> t("จ่ายครบ", "Paid off") to P.grey
    s.maxDaysOverdue > 0 -> t("เกิน ${s.maxDaysOverdue} วัน", "${s.maxDaysOverdue}d late") to P.red
    s.states.any { it.kind == 2 } -> t("ครบวันนี้", "Due today") to P.blue
    else -> t("ปกติ", "Normal") to P.green
}

private fun signed(x: BigDecimal): String = (if (x.signum() < 0) "-฿ " else "+฿ ") + money0(x.abs())

fun sharePdf(ctx: Context, name: String, bytes: ByteArray) {
    try {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, name); f.writeBytes(bytes)
        val uri: Uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, t("แชร์ไฟล์", "Share file")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Throwable) { CrashLog.record(e); toast(t("แชร์ไม่สำเร็จ", "Could not share")) }
}

@Composable
private fun MiniBtn(text: String, filled: Boolean, onClick: () -> Unit) {
    Txt(text, 13, true, if (filled) Color.White else P.green,
        Modifier.clip(RoundedCornerShape(16.dp)).background(if (filled) P.green else Color.White).border(1.dp, P.green, RoundedCornerShape(16.dp))
            .clickable { onClick() }.padding(horizontal = 18.dp, vertical = 5.dp), maxLines = 1)
}

@Composable
private fun CardBtn(text: String, filled: Boolean, modifier: Modifier, color: Color = P.green, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(22.dp)).background(if (filled) color else Color.White).border(1.dp, color, RoundedCornerShape(22.dp))
        .clickable { onClick() }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Txt(text, 14, true, if (filled) Color.White else color, maxLines = 1)
    }
}

@Composable
private fun SecHead(title: String, right: String? = null, rightColor: Color = P.text2, onRight: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, 14, true, P.text2, Modifier.weight(1f), maxLines = 1)
        if (right != null) Txt(right, 13, onRight != null, rightColor, if (onRight != null) Modifier.clickable { onRight() } else Modifier, maxLines = 1)
    }
}

@Composable
private fun HLine() { Box(Modifier.fillMaxWidth().height(1.dp).background(Line)) }

@Composable
private fun InfoRow(label: String, value: String, color: Color = P.text, first: Boolean = false) {
    if (!first) HLine()
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, 14, false, P.text2, Modifier.width(120.dp), maxLines = 1)
        Txt(value, 14, true, color, Modifier.weight(1f), TextAlign.End)
    }
}

// ================================================================ รายละเอียดลูกหนี้ (4 แท็บ)
@Composable
fun DebtorDetailScreen(id: String, startTab: Int) {
    val d = Store.debtor(id)
    if (d == null) { Page(t("ไม่พบลูกหนี้", "Not found")) { Txt(t("ลูกหนี้นี้ถูกลบแล้ว", "This debtor was deleted"), 16) }; return }
    var tab by remember { mutableStateOf(startTab) }
    val v = Store.view(d)
    val ctx = LocalContext.current
    val (stTxt, stCol) = statusOf(v)
    FixedFont {
        Page(shortName(d.name), bottom = {
            if (tab == 0) Box(Modifier.fillMaxWidth().background(P.bg).padding(12.dp)) { PBtn(t("+ ปล่อยเงินใหม่ให้คนนี้", "+ New loan for this debtor"), { Nav.push(Screen.LoanForm(d.id)) }, Modifier.fillMaxWidth(), outline = true) }
        }) {
            Row(Modifier.card(14.dp)) {
                Avatar(d.photo, d.name, 56); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(shortName(d.name), 17, true, maxLines = 1); Gap(4)
                    Txt(d.phone.ifBlank { t("ไม่มีเบอร์", "No phone") }, 14, false, P.text2, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    SoftPill(stTxt, stCol)
                    if (d.phone.isNotBlank()) { Gap(8); MiniBtn(t("โทร", "Call"), true) { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d.phone)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                }
            }
            Gap(10)
            Chips(listOf(t("สัญญา", "Loans"), t("หลักประกัน", "Collateral"), t("ประวัติ", "History"), t("ข้อมูล", "Info")), tab) { tab = it }
            when (tab) {
                0 -> TabLoans(d, v) { tab = 1 }
                1 -> TabCollateral(d, v)
                2 -> TabHistory(d, v)
                else -> TabInfo(d)
            }
        }
    }
}

@Composable
private fun TabLoans(d: Debtor, v: Store.DebtorView, toCollateral: () -> Unit) {
    val pays = Store.payments.toList()
    var manage by remember { mutableStateOf<String?>(null) }
    var askVoid by remember { mutableStateOf<String?>(null) }
    var askReopen by remember { mutableStateOf<String?>(null) }
    var showMonths by remember { mutableStateOf(false) }
    val open = remember { mutableStateListOf<String>() }
    if (v.sums.isEmpty()) { Txt(t("ยังไม่มีสัญญา กด \"ปล่อยเงินใหม่\" ด้านล่าง", "No loans yet. Tap \"New loan\" below."), 14, false, P.text2, Modifier.card()); return }
    val received = v.sums.fold(Calc.ZERO) { a, s -> a + s.received + s.penaltyReceived }
    Row(Modifier.card(12.dp).height(IntrinsicSize.Min)) {
        listOf(Triple(t("คงค้างรวม", "Outstanding"), "฿ " + money0(v.outstanding), if (v.overdue.signum() > 0) P.red else P.text),
            Triple(t("ได้รับแล้ว", "Received"), "฿ " + money0(received), P.text),
            Triple(t("กำไรที่ได้", "Profit"), signed(v.profit), if (v.profit.signum() < 0) P.red else P.green)).forEachIndexed { i, (l, x, c) ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Line))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(l, 12, false, P.text2, maxLines = 1); Gap(2); FitTxt(x, 17, true, c)
            }
        }
    }
    Gap(10)
    val colls = Store.collaterals.toList()
    // สัญญาที่ยังเดินอยู่ (ใหม่ไปเก่า) แล้วค่อยสัญญาที่ปิดแล้ว (ใหม่ไปเก่า) อยู่ล่างสุด
    val newest = compareByDescending<Calc.LoanSummary> { it.loan.startDay }.thenByDescending { it.loan.createdAt }
    val live = v.sums.filter { !it.closed }.sortedWith(newest)
    val done = v.sums.filter { it.closed }.sortedWith(newest)
    if (live.isNotEmpty()) SecHead(t("สัญญาที่ยังเดินอยู่ (${live.size})", "Active loans (${live.size})"))
    live.forEach { s ->
        LoanCard(s, loanNo(s.loan), colls.filter { it.loanId == s.loan.id }, toCollateral) { manage = s.loan.id }
        Gap(10)
    }
    if (done.isNotEmpty()) {
        SecHead(t("สัญญาที่ปิดแล้ว (${done.size})", "Closed loans (${done.size})"))
        done.forEach { s ->
            if (s.loan.id in open) LoanCard(s, loanNo(s.loan), colls.filter { it.loanId == s.loan.id }, toCollateral) { manage = s.loan.id }
            else ClosedCard(s, pays) { open.add(s.loan.id) }
            Gap(10)
        }
    }
    val events = v.sums.flatMap { Calc.profitEvents(it.loan, pays) }
    if (events.isNotEmpty()) {
        Txt(if (showMonths) t("ซ่อนกำไรรายเดือน", "Hide profit by month") else t("ดูกำไรรายเดือน ›", "Profit by month ›"), 14, true, P.green,
            Modifier.fillMaxWidth().clickable { showMonths = !showMonths }.padding(vertical = 6.dp), TextAlign.Center)
        if (showMonths) Column(Modifier.card()) {
            events.groupBy { java.time.YearMonth.from(java.time.LocalDate.ofEpochDay(it.day)) }.toSortedMap(compareByDescending<java.time.YearMonth> { it }).forEach { (m, list) ->
                val sum = list.fold(Calc.ZERO) { a, e -> a + e.amount }
                Row(Modifier.padding(vertical = 5.dp)) {
                    Txt(monthName(m.monthValue) + " " + (if (App.prefs.lang.value == "en") m.year else m.year + 543), 14, false, P.text2, Modifier.weight(1f))
                    Txt(signed(sum), 14, true, if (sum.signum() < 0) P.red else P.green)
                }
            }
        }
    }
    Gap(28)   // เว้นที่ด้านล่างไม่ให้ชิดปุ่ม "ปล่อยเงินใหม่"
    manage?.let { lid -> v.sums.firstOrNull { it.loan.id == lid }?.let { s ->
        ManageSheet(s, shortName(d.name), pays, { manage = null }, { manage = null; askVoid = lid }, { manage = null; askReopen = lid })
    } }
    askVoid?.let { lid ->
        ConfirmReason(t("ยกเลิกสัญญานี้?", "Void this loan?"), t("ใช้กับสัญญาที่บันทึกผิด สัญญาจะไม่นับในยอดใดๆ และเงินที่ปล่อยจะกลับเข้ากระเป๋าเดิม", "For loans entered by mistake. It no longer counts anywhere and the money goes back to its wallet."),
            t("ยกเลิกสัญญา", "Void loan"), { r -> askVoid = null; if (Store.voidLoan(lid, r)) toast(t("ยกเลิกสัญญาแล้ว", "Loan voided")) else toast(t("ยกเลิกไม่ได้ มีการรับเงินแล้ว", "Cannot void: payments exist")) }, { askVoid = null })
    }
    askReopen?.let { lid ->
        Confirm(t("เปิดสัญญาอีกครั้ง?", "Reopen this loan?"), t("ใบเสร็จที่ออกตอนปิดสัญญาจะถูกยกเลิก และงวดที่เหลือกลับมาเหมือนเดิม", "Receipts issued at closing are voided and the remaining installments come back."),
            t("เปิดอีกครั้ง", "Reopen"), { askReopen = null; Store.reopenLoan(lid); toast(t("เปิดสัญญาแล้ว", "Loan reopened")) }, { askReopen = null })
    }
}

@Composable
private fun LoanCard(s: Calc.LoanSummary, no: Int, colls: List<Collateral>, toCollateral: () -> Unit, onManage: () -> Unit) {
    val l = s.loan
    val (st, sc) = loanStatus(s)
    val bar = if (s.closed) P.grey else sc
    val paidN = s.states.count { it.isPaid && it.paidInst.signum() > 0 }
    val end = when { l.isClosed -> t("ปิด ", "closed ") + Fmt.date(l.closedDay); l.openEnded -> t("ไม่กำหนดวันครบ", "no end date"); else -> t("ครบ ", "ends ") + Fmt.date(Calc.dueDay(l, l.periods)) }
    val perInst = if (l.openEnded) Calc.periodInterest(l) else Calc.schedule(l).firstOrNull { it.interest.signum() > 0 }?.interest ?: Calc.ZERO
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(18.dp)).background(Color.White)) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(bar))
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(t("สัญญาที่ $no", "Loan $no"), 17, true, modifier = Modifier.weight(1f), maxLines = 1); SoftPill(st, sc)
            }
            Gap(2)
            Txt(Fmt.methodOf(l), 12, false, P.text2, maxLines = 1)
            Txt(t("เริ่ม ", "start ") + Fmt.date(l.startDay) + "  ·  " + end, 13, true, P.text, maxLines = 1)
            if (!l.isClosed) l.activePauses.filter { p -> s.states.none { it.inst.no == p.to + 1 && it.isPaid && it.paidInst.signum() > 0 } && Calc.dueDay(l, p.to + 1) >= Calc.today() }
                .forEach { p -> Gap(6); PauseBand(l, p) }
            Gap(8); HLine(); Gap(8)
            Row {
                listOf(t("ต้น", "Principal") to "฿ " + money0(l.principal), t("ดอกเบี้ย", "Rate") to Calc.monthlyRate(l.ratePct, l.freq).toPlainString() + t("%/เดือน", "%/mo"),
                    t("ดอก/งวด", "Int./period") to "฿ " + Fmt.money(perInst)).forEach { (a, b) ->
                    Column(Modifier.weight(1f)) { Txt(a, 12, false, P.text2, maxLines = 1); FitTxt(b, 15, true) }
                }
            }
            Gap(10)
            val prinFrac = if (l.principal.signum() > 0) (Calc.r2(l.principal) - s.principalOutstanding).toFloat() / Calc.r2(l.principal).toFloat() else 0f
            ProgressBar(if (l.openEnded || s.closed) (if (s.closed) 1f else prinFrac) else if (s.states.isEmpty()) 0f else paidN.toFloat() / s.states.size, bar)
            Gap(6)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val left = if (l.openEnded) t("จ่ายดอกแล้ว $paidN งวด · ต้นเหลือ ฿", "$paidN paid · principal ฿") + money0(s.principalOutstanding)
                    else t("งวด $paidN/${l.periods} ชำระแล้ว", "$paidN/${l.periods} paid")
                Txt(if (l.isClosed) t("ได้รับ ฿", "Received ฿") + money0(s.received) else left, 12, false, P.text2, Modifier.weight(1f), maxLines = 1)
                val nx = s.nextUnpaid
                if (nx != null) Txt(if (nx.kind == 3) t("ค้างตั้งแต่ ", "late since ") + Fmt.date(nx.inst.due) else t("งวดถัดไป ", "next ") + Fmt.date(nx.inst.due), 12, true,
                    when (nx.kind) { 3 -> P.red; 2 -> P.blue; else -> P.text2 }, maxLines = 1)
            }
            if (colls.isNotEmpty()) {
                Gap(8)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.bg).clickable { toCollateral() }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(t("หลักประกัน", "Collateral"), 12, false, P.text2); Spacer(Modifier.width(12.dp))
                    Txt(colls.joinToString(", ") { (it.desc.ifBlank { Fmt.collType(it.type) }) + " · " + Fmt.collStatus(it.status) }, 13, true, P.text, Modifier.weight(1f), maxLines = 1)
                    Txt("›", 16, true, P.text2)
                }
            }
            if (!s.closed) {
                Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CardBtn(t("รับเงิน", "Receive"), true, Modifier.weight(1f)) { Nav.push(Screen.ReceiveDue(l.id)) }
                    CardBtn(t("ใบแจ้งหนี้", "Invoice"), false, Modifier.weight(1f)) { Nav.push(Screen.Invoice(l.id)) }
                }
            }
            Gap(6)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(t("ตารางงวด ›", "Schedule ›"), 13, true, P.green, Modifier.clickable { Nav.push(Screen.Schedule(l.id)) }.padding(vertical = 6.dp))
                Spacer(Modifier.weight(1f))
                Txt(t("จัดการ ›", "Manage ›"), 13, true, P.green, Modifier.clickable { onManage() }.padding(vertical = 6.dp))
            }
        }
    }
}

/** การ์ดย่อของสัญญาที่ปิดแล้ว แตะเพื่อขยายเป็นการ์ดเต็ม */
@Composable
private fun ClosedCard(s: Calc.LoanSummary, pays: List<Payment>, onOpen: () -> Unit) {
    val l = s.loan
    val (st, sc) = loanStatus(s)
    val endDay = if (l.isClosed) l.closedDay else pays.filter { it.loanId == l.id && !it.voided }.maxOfOrNull { Calc.dayOf(it.at) } ?: l.startDay
    val pr = Calc.profitOfLoan(l, pays)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(18.dp)).background(Color(0xFFFAFBFA)).border(1.dp, Line, RoundedCornerShape(18.dp)).clickable { onOpen() }) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(P.grey))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(t("สัญญาที่ ${loanNo(l)}", "Loan ${loanNo(l)}"), 16, true, P.text2, Modifier.weight(1f), maxLines = 1); SoftPill(st, if (l.closeMode == 1 && l.isClosed) P.orange else sc)
            }
            Txt(t("เริ่ม ", "start ") + Fmt.date(l.startDay) + t("  ·  ปิด ", "  ·  closed ") + Fmt.date(endDay), 13, false, P.text2, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(t("ต้น ฿", "฿") + money0(l.principal) + t(" · ได้รับ ฿", " · got ฿") + money0(s.received + s.penaltyReceived) + t(" · กำไร ", " · profit ") + signed(pr),
                    13, false, P.text2, Modifier.weight(1f), maxLines = 1)
                Txt("›", 18, true, P.text2)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageSheet(s: Calc.LoanSummary, name: String, pays: List<Payment>, onDismiss: () -> Unit, onVoid: () -> Unit, onReopen: () -> Unit) {
    val l = s.loan
    val canVoid = !Calc.hasLivePayments(l, pays)
    val locked = l.isClosed || !canVoid
    fun go(sc: Screen) { onDismiss(); Nav.push(sc) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        FixedFont {
            Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 28.dp)) {
                Txt(t("สัญญาที่ ${loanNo(l)}", "Loan ${loanNo(l)}") + " · " + name, 17, true, maxLines = 1); Gap(8)
                SheetItem(t("ตารางงวด", "Schedule")) { go(Screen.Schedule(l.id)) }
                SheetItem(t("ดูสัญญา / PDF", "Contract / PDF")) { go(Screen.Contract(l.id)) }
                if (!s.closed) SheetItem(t("ใบแจ้งหนี้", "Invoice")) { go(Screen.Invoice(l.id)) }
                if (l.openEnded && !s.closed) SheetItem(t("คืนต้น", "Return principal"), sub = t("คืนเงินต้นบางส่วนหรือทั้งหมด", "Partly or fully")) { go(Screen.ReturnPrincipal(l.id)) }
                SheetItem(t("แก้ไขสัญญา", "Edit loan"), sub = if (locked) t("รับเงินแล้ว · แก้ได้เฉพาะหมายเหตุ", "Has payments · notes only") else t("แก้เงื่อนไข วันเริ่ม หมายเหตุ", "Terms, start date, notes")) { go(Screen.LoanEdit(l.id)) }
                if (!l.isClosed) SheetItem(t("พักชำระ", "Pause payments"), P.orange, t("พักแบบคิดดอก หรือไม่คิดดอก", "With or without interest")) { go(Screen.LoanPause(l.id)) }
                if (!s.closed) SheetItem(t("ปิดสัญญา", "Close loan"), P.green, t("ชำระครบ หรือปิดก่อนกำหนด", "Pay off or close early")) { go(Screen.LoanClose(l.id)) }
                if (l.isClosed && Cloud.isOwner) SheetItem(t("เปิดสัญญาอีกครั้ง", "Reopen loan"), P.orange, t("ปิดผิด · ยกเลิกใบเสร็จที่ออกตอนปิด", "Closed by mistake · voids the closing receipts")) { onReopen() }
                if (Cloud.isOwner) SheetItem(t("ยกเลิกสัญญา", "Void loan"), if (canVoid) P.red else P.grey,
                    if (canVoid) t("บันทึกผิด · เงินกลับเข้ากระเป๋าเดิม", "Entered by mistake · money returns to its wallet") else t("ทำไม่ได้ · มีการรับเงินแล้ว", "Not possible · payments exist"), canVoid) { onVoid() }
            }
        }
    }
}

@Composable
private fun SheetItem(title: String, color: Color = P.text, sub: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    HLine()
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onClick() }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(title, 16, true, color, maxLines = 1)
            if (sub != null) Txt(sub, 12, false, P.text2, maxLines = 1)
        }
        if (enabled) Txt("›", 18, true, P.text2)
    }
}

@Composable
private fun TabHistory(d: Debtor, v: Store.DebtorView) {
    val loanIds = v.sums.map { it.loan.id }.toSet()
    val pays = Store.payments.filter { it.loanId in loanIds }.sortedByDescending { it.at }
    val live = pays.filter { !it.voided }
    var addDlg by remember { mutableStateOf(false) }
    SecHead(t("การชำระเงิน", "Payments"), t("รวม ฿ ", "Total ฿ ") + Fmt.money(live.fold(Calc.ZERO) { a, p -> a + p.amount }))
    Column(Modifier.card(14.dp)) {
        if (pays.isEmpty()) Txt(t("ยังไม่มีการชำระ", "No payments yet"), 14, false, P.text2)
        pays.forEachIndexed { i, p ->
            if (i > 0) HLine()
            val loanN = Store.loan(p.loanId)?.let { loanNo(it) } ?: 0
            val what = if (p.principalPay) t("คืนต้น", "Principal") else if (p.instNo == Calc.CLOSE_NO) t("ปิดสัญญา", "Close") else t("งวด ", "#") + p.instNo
            Row(Modifier.fillMaxWidth().clickable { Nav.push(Screen.Receipt(p.id)) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(p.receiptNo, 14, true, if (p.voided) P.grey else P.text, maxLines = 1)
                    Txt((if (p.voided) t("ยกเลิกแล้ว · ", "void · ") else Fmt.date(Calc.dayOf(p.at)) + " · ") + (if (v.sums.size > 1) t("สัญญา $loanN · ", "loan $loanN · ") else "") + what + " · " + p.channel, 12, false, P.text2, maxLines = 1)
                }
                Txt("฿ " + Fmt.money(p.amount), 15, true, if (p.voided) P.grey else P.green, maxLines = 1)
            }
        }
    }
    Gap(12)
    val over = v.sums.flatMap { s -> s.states.filter { it.kind == 3 }.map { s.loan to it } }
    SecHead(t("งวดที่เลยกำหนด", "Overdue installments"))
    Column(Modifier.card(14.dp)) {
        if (over.isEmpty()) Txt(t("ไม่มีงวดค้าง", "Nothing overdue"), 14, false, P.text2)
        over.forEachIndexed { i, (l, st) ->
            if (i > 0) HLine()
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                Txt((if (v.sums.size > 1) t("สัญญา ${loanNo(l)} · ", "loan ${loanNo(l)} · ") else "") + t("งวด ${st.inst.no} · ค้าง ${st.daysOverdue} วัน", "#${st.inst.no} · ${st.daysOverdue}d late"), 14, true, P.red, Modifier.weight(1f), maxLines = 1)
                Txt("฿ " + Fmt.money(st.unpaid), 14, true, P.red, maxLines = 1)
            }
        }
    }
    Gap(12)
    val logs = Store.contacts.filter { it.debtorId == d.id }.sortedByDescending { it.at }
    SecHead(t("บันทึกการติดต่อ", "Contact log"), t("+ เพิ่ม", "+ Add"), P.green) { addDlg = true }
    Column(Modifier.card(14.dp)) {
        if (logs.isEmpty()) Txt(t("ยังไม่มีบันทึก", "Nothing yet"), 14, false, P.text2)
        logs.forEachIndexed { i, c ->
            if (i > 0) HLine()
            Column(Modifier.padding(vertical = 8.dp)) { Txt(Fmt.dateTime(c.at) + " · " + c.kind, 12, true, P.text2); Txt(c.note, 14) }
        }
    }
    if (addDlg) {
        var kind by remember { mutableStateOf(0) }
        var text by remember { mutableStateOf("") }
        val kinds = listOf(t("โทร", "Call"), "LINE", t("พบตัว", "Visit"), t("อื่นๆ", "Other"))
        AlertDialog(onDismissRequest = { addDlg = false }, title = { Text(t("บันทึกการติดต่อ", "Log a contact")) },
            text = { Column { Chips(kinds, kind) { kind = it }; OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(t("รายละเอียด", "Details")) }, modifier = Modifier.fillMaxWidth()) } },
            confirmButton = { TextButton(onClick = {
                if (text.isBlank()) toast(t("ใส่รายละเอียด", "Enter details"))
                else { Store.addContact(ContactLog(Store.id(), d.id, System.currentTimeMillis(), kinds[kind], text.trim())); addDlg = false }
            }) { Text(t("บันทึก", "Save")) } },
            dismissButton = { TextButton(onClick = { addDlg = false }) { Text(t("ยกเลิก", "Cancel")) } })
    }
}

@Composable
private fun TabInfo(d: Debtor) {
    SecHead(t("ข้อมูลส่วนตัว", "Personal info"), t("แก้ไข", "Edit"), P.green) { Nav.push(Screen.DebtorForm(d.id)) }
    Column(Modifier.card(16.dp)) {
        InfoRow(t("เบอร์โทร", "Phone"), d.phone.ifBlank { "-" }, first = true)
        InfoRow(t("ที่อยู่", "Address"), d.address.ifBlank { "-" })
        InfoRow(t("อาชีพ", "Occupation"), d.job.ifBlank { "-" })
        InfoRow(t("รายได้", "Income"), if (d.income.isBlank()) "-" else d.income + t(" / เดือน", " / month"))
        InfoRow(t("เลขบัตร", "ID"), if (d.idCard.isBlank()) "-" else maskId(d.idCard))
        InfoRow(t("ติดต่อฉุกเฉิน", "Emergency"), d.emergency.ifBlank { "-" })
        if (d.note.isNotBlank()) InfoRow(t("หมายเหตุ", "Notes"), d.note)
    }
}

@Composable
private fun TabCollateral(d: Debtor, v: Store.DebtorView) {
    val all = Store.collaterals.filter { it.debtorId == d.id }
    val liveIds = v.sums.map { it.loan.id }.toSet()
    v.sums.sortedWith(compareBy<Calc.LoanSummary> { it.closed }.thenByDescending { it.loan.startDay }).forEach { s ->
        val l = s.loan
        val (_, sc) = loanStatus(s)
        val c = if (s.closed) P.grey else sc
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(t("สัญญาที่ ${loanNo(l)} · เริ่ม ", "Loan ${loanNo(l)} · from ") + Fmt.date(l.startDay), 15, true, c, Modifier.weight(1f), maxLines = 1)
            Txt(t("ต้น ฿ ", "฿ ") + money0(l.principal), 13, false, P.text2, maxLines = 1)
        }
        Gap(6)
        val mine = all.filter { it.loanId == l.id }
        if (mine.isEmpty()) Txt(t("ยังไม่มีหลักประกัน", "No collateral"), 13, false, P.text2, Modifier.padding(start = 6.dp, bottom = 6.dp))
        mine.forEach { col -> CollateralRow(col) { Nav.push(Screen.CollateralForm(col.id, d.id)) }; Gap(6) }
        if (!s.closed) PBtn(t("+ เพิ่มหลักประกันของสัญญานี้", "+ Add collateral to this loan"), { Nav.push(Screen.CollateralForm(null, d.id, l.id)) }, Modifier.fillMaxWidth(), outline = true)
        Gap(14)
    }
    val loose = all.filter { it.loanId !in liveIds }
    if (loose.isNotEmpty() || v.sums.isEmpty()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.grey.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 11.dp)) {
            Txt(t("ยังไม่ระบุสัญญา", "No loan linked"), 15, true, P.grey)
        }
        Gap(6)
        if (loose.isEmpty()) Txt(t("ยังไม่มีหลักประกัน", "No collateral"), 13, false, P.text2, Modifier.padding(start = 6.dp, bottom = 6.dp))
        loose.forEach { col -> CollateralRow(col) { Nav.push(Screen.CollateralForm(col.id, d.id)) }; Gap(6) }
        if (loose.isNotEmpty() && v.sums.isNotEmpty()) Txt(t("แตะรายการแล้วเลือกสัญญาเพื่อย้ายเข้าสัญญา", "Tap an item and pick a loan to link it"), 12, false, P.text2)
        if (v.sums.isEmpty()) PBtn(t("+ เพิ่มหลักประกัน", "+ Add collateral"), { Nav.push(Screen.CollateralForm(null, d.id)) }, Modifier.fillMaxWidth(), outline = true)
    }
}

// ================================================================ ใบแจ้งหนี้ (ดูตัวอย่างก่อนบันทึก)
@Composable
fun InvoiceScreen(loanId: String) {
    val loan = Store.loan(loanId); val d = loan?.let { Store.debtor(it.debtorId) }
    if (loan == null || d == null) { Page(t("ใบแจ้งหนี้", "Invoice")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val ctx = LocalContext.current
    val savePdf = rememberPdfSaver()
    val today = Calc.today()
    val unpaid = remember { Calc.states(loan, Store.payments.toList(), today).filter { !it.isPaid } }
    val sel = remember { mutableStateListOf<Int>().also { l -> l.addAll(unpaid.filter { it.inst.due <= today }.ifEmpty { unpaid.take(1) }.map { it.inst.no }) } }
    val banks = Store.wallets.filter { it.type == 1 }
    var bankId by remember { mutableStateOf(banks.firstOrNull()?.id ?: "") }
    var note by remember { mutableStateOf(t("กรุณาชำระภายใน 7 วัน ขอบคุณครับ", "Please pay within 7 days. Thank you.")) }
    var editing by remember { mutableStateOf(false) }
    val no = remember { App.prefs.peekInvoiceNo(today) }
    val items = unpaid.filter { it.inst.no in sel }
    val bank = banks.firstOrNull { it.id == bankId }
    val total = items.fold(Calc.ZERO) { a, s -> a + s.unpaid + s.penaltyDue }
    val label = t("สัญญาที่ ", "Loan ") + loanNo(loan) + " · " + t("เริ่ม ", "from ") + Fmt.date(loan.startDay)
    fun instLabel(n: Int) = Fmt.inst(n) + if (!loan.openEnded && n != Calc.CLOSE_NO) " / ${loan.periods}" else ""
    fun bytes(): ByteArray? { if (items.isEmpty()) { toast(t("เลือกอย่างน้อย 1 งวด", "Pick at least one installment")); return null }; App.prefs.commitInvoiceNo(no); Sync.invoiceUsed(no); return Docs.invoice(no, today, d, label, items, bank, note.trim()) }
    FixedFont {
        Page(t("ตัวอย่างใบแจ้งหนี้", "Invoice preview"), bell = false, bottom = {
            Column(Modifier.fillMaxWidth().background(P.bg).padding(12.dp)) {
                PBtn(t("บันทึก PDF", "Save PDF"), { bytes()?.let { savePdf("$no.pdf", it) } }, Modifier.fillMaxWidth())
                Gap(8)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PBtn(t("แชร์ไฟล์", "Share"), { bytes()?.let { sharePdf(ctx, "$no.pdf", it) } }, Modifier.weight(1f), outline = true)
                    PBtn(if (editing) t("เสร็จ", "Done") else t("แก้ไขรายการ", "Edit items"), { editing = !editing }, Modifier.weight(1f), P.text2, outline = true)
                }
            }
        }) {
            if (editing) {
                Column(Modifier.card(14.dp)) {
                    Txt(t("งวดที่จะแจ้ง", "Installments to include"), 14, true); Gap(4)
                    if (unpaid.isEmpty()) Txt(t("ไม่มีงวดค้าง", "Nothing unpaid"), 13, false, P.text2)
                    unpaid.forEach { s ->
                        val on = s.inst.no in sel
                        Row(Modifier.fillMaxWidth().clickable { if (on) sel.remove(s.inst.no) else sel.add(s.inst.no) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(if (on) P.green else Color.White).border(1.5.dp, if (on) P.green else P.line, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                                if (on) Txt("✓", 13, true, Color.White)
                            }
                            Spacer(Modifier.width(10.dp))
                            Txt(t("งวด ", "#") + instLabel(s.inst.no) + " · " + Fmt.date(s.inst.due), 14, false, if (s.kind == 3) P.red else P.text, Modifier.weight(1f), maxLines = 1)
                            Txt("฿ " + Fmt.money(s.unpaid + s.penaltyDue), 14, true, maxLines = 1)
                        }
                    }
                    Gap(8)
                    Txt(t("ช่องทางชำระเงิน", "Pay to"), 14, true); Gap(4)
                    if (banks.isEmpty()) Txt(t("ยังไม่มีกระเป๋าแบบบัญชีธนาคาร (เพิ่มได้ที่ ตั้งค่า › กระเป๋าเงิน)", "No bank wallet yet (add one in Settings › Wallets)"), 12, false, P.text2)
                    else Chips(listOf(t("ไม่แสดง", "Hide")) + banks.map { it.name }, banks.indexOfFirst { it.id == bankId } + 1) { bankId = if (it == 0) "" else banks[it - 1].id }
                    Field(t("ข้อความท้ายใบ", "Footer note"), note, { note = it }, singleLine = false)
                }
                Gap(10)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.White).border(1.dp, P.line, RoundedCornerShape(8.dp)).padding(18.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Txt(t("ใบแจ้งหนี้", "Invoice"), 22, true, P.dark)
                        if (App.prefs.company.value.isNotBlank()) Txt(App.prefs.company.value, 12, false, P.text2, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Txt(t("เลขที่ ", "No. ") + no, 11, false, P.text2, maxLines = 1)
                        Txt(t("วันที่ ", "Date ") + Fmt.date(today), 11, false, P.text2, maxLines = 1)
                    }
                }
                Gap(8); Box(Modifier.fillMaxWidth().height(2.dp).background(P.green)); Gap(10)
                Txt(t("เรียน  ", "To  ") + d.name, 14, true, maxLines = 2)
                if (d.phone.isNotBlank()) Txt(t("โทร ", "Tel ") + d.phone, 12, false, P.text2)
                Txt(label, 12, false, P.text2)
                Gap(12)
                Txt(t("รายการที่ถึงกำหนดชำระ", "Amounts due"), 13, true, P.dark); Gap(6)
                Row(Modifier.fillMaxWidth().background(P.light).padding(horizontal = 8.dp, vertical = 7.dp)) {
                    Txt(t("งวด", "No."), 11, true, P.dark, Modifier.weight(1f)); Txt(t("ครบกำหนด", "Due"), 11, true, P.dark, Modifier.weight(1.3f)); Txt(t("จำนวนเงิน", "Amount"), 11, true, P.dark, Modifier.weight(1.2f), TextAlign.End)
                }
                if (items.isEmpty()) Txt(t("ยังไม่ได้เลือกงวด กด \"แก้ไขรายการ\"", "No installments selected"), 12, false, P.text2, Modifier.padding(8.dp))
                items.forEachIndexed { i, s ->
                    if (i > 0) HLine()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 9.dp)) {
                        Txt(instLabel(s.inst.no), 13, false, P.text, Modifier.weight(1f), maxLines = 1)
                        Txt(Fmt.date(s.inst.due), 13, false, if (s.kind == 3) P.red else P.text, Modifier.weight(1.3f), maxLines = 1)
                        Txt("฿ " + Fmt.money(s.unpaid + s.penaltyDue), 13, false, P.text, Modifier.weight(1.2f), TextAlign.End, 1)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(P.green))
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(t("รวมที่ต้องชำระ", "Total due"), 14, true, modifier = Modifier.weight(1f))
                    Txt("฿ " + Fmt.money(total), 19, true, P.red, maxLines = 1)
                }
                if (bank != null) {
                    Gap(8)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(P.bg).padding(12.dp)) {
                        Txt(t("ช่องทางชำระเงิน", "Pay to"), 12, true, P.dark)
                        Txt((bank.bank.ifBlank { t("บัญชี", "Account") }) + "  " + bank.accNo, 13)
                        Txt(t("ชื่อบัญชี  ", "Name  ") + bank.name, 13)
                    }
                }
                if (note.isNotBlank()) { Gap(10); Txt(note.trim(), 12, false, P.text2) }
            }
            Gap(6)
            Txt(t("ยังไม่ได้บันทึกไฟล์ จนกว่าจะกด \"บันทึก PDF\" หรือ \"แชร์ไฟล์\"", "Nothing is saved until you tap Save or Share"), 12, false, P.text2)
        }
    }
}

// ================================================================ แก้ไขสัญญา
@Composable
fun LoanEditScreen(loanId: String) {
    val loan = Store.loan(loanId)
    if (loan == null) { Page(t("แก้ไขสัญญา", "Edit loan")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val pays = Store.payments.toList()
    val locked = remember { loan.isClosed || Calc.hasLivePayments(loan, pays) }
    if (!locked) { LoanFormScreen(loan.debtorId, loan.id); return }
    var note by remember { mutableStateOf(loan.note) }
    val nPay = pays.count { it.loanId == loan.id && !it.voided }
    fun save() { if (Store.updateLoan(loan.copy(note = note.trim()))) { toast(t("บันทึกแล้ว", "Saved")); Nav.pop() } else toast(t("บันทึกไม่สำเร็จ", "Could not save")) }
    Page(t("แก้ไขสัญญา", "Edit loan"), right = t("บันทึก", "Save"), onRight = { save() }, bell = false) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF8E1)).padding(14.dp)) {
            Txt(if (loan.isClosed) t("สัญญานี้ปิดแล้ว", "This loan is closed") else t("สัญญานี้รับเงินแล้ว $nPay รายการ", "This loan has $nPay payment(s)"), 14, true, Amber)
            Txt(t("ช่องที่ล็อกไว้แก้ไม่ได้ เพื่อไม่ให้ยอดที่รับแล้วเพี้ยน", "Locked fields keep received amounts correct"), 12, false, Amber)
        }
        Gap(12)
        val freq = when (loan.freq) { 2 -> t("รายวัน", "daily"); 1 -> t("รายสัปดาห์", "weekly"); else -> t("รายเดือน", "monthly") }
        LockedField(t("เงินต้น (บาท)", "Principal (THB)"), Fmt.money(loan.principal))
        LockedField(t("ดอกเบี้ย (% ต่อเดือน)", "Rate (% per month)"), Calc.monthlyRate(loan.ratePct, loan.freq).toPlainString())
        LockedField(t("รูปแบบ", "Type"), Fmt.methodOf(loan) + " · " + freq)
        if (!loan.openEnded) LockedField(t("จำนวนงวด", "Installments"), "${loan.periods}")
        LockedField(t("วันเริ่มสัญญา", "Start date"), Fmt.date(loan.startDay))
        Field(t("หมายเหตุ", "Notes"), note, { note = it }, singleLine = false)
        Txt(if (loan.isClosed) t("ต้องการแก้ยอด: เมนูจัดการ › เปิดสัญญาอีกครั้ง แล้วยกเลิกใบเสร็จทุกใบของสัญญานี้ก่อน", "To change amounts: reopen the loan and void its receipts first")
            else t("ต้องการแก้ยอด: ยกเลิกใบเสร็จทุกใบของสัญญานี้ก่อน (แตะใบเสร็จในแท็บประวัติ) แล้วกลับมาแก้ได้ทุกช่อง", "To change amounts: void all receipts of this loan first (History tab), then every field unlocks"),
            12, false, P.text2)
    }
}

@Composable
private fun LockedField(label: String, value: String) {
    Txt("$label  " + t("(ล็อก)", "(locked)"), 12, false, P.text2, Modifier.padding(start = 4.dp, bottom = 4.dp))
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFEDF1EE)).border(1.dp, P.line, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 13.dp)) {
        Txt(value, 15, false, P.text2, maxLines = 1)
    }
    Gap(10)
}

// ================================================================ ปิดสัญญา
@Composable
fun LoanCloseScreen(loanId: String) {
    val loan = Store.loan(loanId); val d = loan?.let { Store.debtor(it.debtorId) }
    if (loan == null || d == null) { Page(t("ปิดสัญญา", "Close loan")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val pays = Store.payments.toList()
    val today = Calc.today()
    val minDay = remember { Calc.minCloseDay(loan, pays) }
    val blocked = minDay > today
    var day by remember { mutableStateOf(today) }
    val po = Calc.payoff(loan, pays, day)
    var mode by remember { mutableStateOf(0) }
    var amountText by remember(day) { mutableStateOf(po.total.toPlainString()) }
    var channel by remember { mutableStateOf(0) }
    var wallet by remember { mutableStateOf(walletForChannel(0, defaultWallet())) }
    var note by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val channels = listOf(t("เงินสด", "Cash"), t("โอนเงิน", "Transfer"), t("พร้อมเพย์", "PromptPay"), t("อื่นๆ", "Other"))
    val amt = if (amountText.isBlank()) Calc.ZERO else Calc.parseMoney(amountText)
    val waived = if (amt != null) (po.total - amt).max(Calc.ZERO) else Calc.ZERO
    val prinLoss = if (amt != null) (po.principal - Calc.closePlan(loan, pays, day, amt).fold(Calc.ZERO) { a, p -> a + p.principal }).max(Calc.ZERO) else Calc.ZERO
    FixedFont {
        Page(t("ปิดสัญญา", "Close loan"), bell = false, bottom = {
            Box(Modifier.fillMaxWidth().background(P.bg).padding(12.dp)) {
                PBtn(t("ยืนยันปิดสัญญา", "Confirm close"), {
                    when {
                        amt == null || amt.signum() < 0 -> toast(t("ใส่จำนวนเงินให้ถูกต้อง", "Enter a valid amount"))
                        amt > po.total -> toast(t("เกินยอดปิดสัญญา (${Fmt.money(po.total)})", "More than the payoff (${Fmt.money(po.total)})"))
                        day > today -> toast(t("วันที่อยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                        day < minDay -> toast(t("ปิดได้ตั้งแต่ ${Fmt.date(minDay)}", "Earliest close date ${Fmt.date(minDay)}"))
                        mode == 0 && amt < po.total -> toast(t("ยอดไม่ครบ ถ้าจะรับน้อยกว่านี้ เลือก \"ลดยอด / ยกหนี้\"", "Less than the payoff: choose \"Write down\""))
                        mode == 1 && note.isBlank() -> toast(t("ใส่เหตุผลที่ลดยอด / ยกหนี้", "Enter a reason"))
                        else -> ask = true
                    }
                }, Modifier.fillMaxWidth(), enabled = !done && !blocked)
            }
        }) {
            Column(Modifier.card(16.dp)) {
                Txt(shortName(d.name) + t(" · สัญญาที่ ", " · loan ") + loanNo(loan), 15, true, maxLines = 1); Gap(8)
                CloseLine(t("เงินต้นคงเหลือ", "Principal left"), po.principal, P.text)
                CloseLine(t("ดอกเบี้ยค้างชำระ", "Interest due"), po.interest, if (po.interest.signum() > 0) P.red else P.text)
                Gap(6); HLine(); Gap(8)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(t("ยอดปิดสัญญา", "Payoff"), 16, true, modifier = Modifier.weight(1f))
                    Txt("฿ " + Fmt.money(po.total), 22, true, P.green, maxLines = 1)
                }
                Txt(t("งวดที่ยังไม่ถึงกำหนดไม่คิดดอก", "No interest on installments not yet due"), 12, false, P.text2)
            }
            if (blocked) { Gap(8); Txt(t("มีงวดที่จ่ายล่วงหน้าไว้แล้ว ปิดได้ตั้งแต่ ${Fmt.date(minDay)}", "An installment was prepaid; earliest close ${Fmt.date(minDay)}"), 13, true, P.orange) }
            Gap(12)
            Txt(t("วิธีปิด", "How"), 13, false, P.text2, Modifier.padding(start = 4.dp, bottom = 4.dp))
            Chips(listOf(t("รับเงินก้อนสุดท้าย", "Final payment"), t("ลดยอด / ยกหนี้", "Write down / forgive")), mode) { mode = it; if (it == 0) amountText = po.total.toPlainString() }
            Field(t("จำนวนเงินที่รับ (บาท)", "Amount received (THB)"), amountText, { amountText = it }, KeyboardType.Decimal)
            DateField(t("วันที่ปิดสัญญา", "Close date"), day, { day = it })
            if (amt != null && amt.signum() > 0) {
                Txt(t("ช่องทาง", "Channel"), 13, false, P.text2, Modifier.padding(start = 4.dp, bottom = 4.dp))
                Chips(channels, channel) { channel = it; wallet = walletForChannel(it, wallet) }
                WalletPicker(t("เงินเข้ากระเป๋า", "Into wallet"), wallet) { wallet = it }
            }
            Field(if (mode == 1) t("เหตุผลที่ลดยอด / ยกหนี้", "Reason") else t("หมายเหตุ", "Notes"), note, { note = it }, singleLine = false)
            val warn = mode == 1 && waived.signum() > 0
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (warn) Color(0xFFFFF3E0) else P.light).padding(14.dp)) {
                if (warn) {
                    Txt(t("ยกให้ ฿ ", "Forgiven ฿ ") + Fmt.money(waived), 14, true, P.orange)
                    if (prinLoss.signum() > 0) Txt(t("เงินต้น ฿ ${Fmt.money(prinLoss)} ที่ไม่ได้คืน นับเป็นขาดทุน หักจากกำไร", "Unrecovered principal ฿ ${Fmt.money(prinLoss)} counts as a loss against profit"), 12, false, P.orange)
                    Txt(t("หลังปิด: สถานะ ปิด · ลดยอด", "After: closed · written down"), 12, false, P.text2)
                } else {
                    Txt(t("หลังปิด: สถานะ ปิดแล้ว", "After: closed"), 14, true, P.dark)
                    Txt(t("ออกใบเสร็จให้ · ปิดผิดแก้ได้ที่ จัดการ › เปิดสัญญาอีกครั้ง", "Receipt issued · undo with Manage › Reopen"), 12, false, P.text2)
                }
            }
        }
    }
    if (ask && amt != null) Confirm(t("ยืนยันปิดสัญญา?", "Close this loan?"),
        t("รับเงิน ฿ ${Fmt.money(amt)}", "Receive ฿ ${Fmt.money(amt)}") + if (waived.signum() > 0) t(" · ยกให้ ฿ ${Fmt.money(waived)}", " · forgive ฿ ${Fmt.money(waived)}") else "",
        t("ปิดสัญญา", "Close"), {
            ask = false; done = true
            val rid = Store.closeLoan(loan, day, if (waived.signum() > 0) 1 else 0, amt, channels[channel], wallet, note)
            toast(t("ปิดสัญญาแล้ว", "Loan closed"))
            if (rid != null) Nav.replace(Screen.Receipt(rid)) else Nav.pop()
        }, { ask = false })
}

@Composable
private fun CloseLine(label: String, v: BigDecimal, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, 14, false, P.text2, Modifier.weight(1f), maxLines = 1)
        Txt("฿ " + Fmt.money(v), 15, true, color, maxLines = 1)
    }
}
