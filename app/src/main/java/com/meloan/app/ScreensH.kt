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

private val Line = Color(0xFFE3ECF8)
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
fun SecHead(title: String, right: String? = null, rightColor: Color = P.text2, onRight: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, 14, true, P.text2, Modifier.weight(1f), maxLines = 1)
        if (right != null) Txt(right, 13, onRight != null, rightColor, if (onRight != null) Modifier.clickable { onRight() } else Modifier, maxLines = 1)
    }
}

@Composable
fun HLine() { Box(Modifier.fillMaxWidth().height(1.dp).background(Line)) }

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
    var tab by remember { mutableStateOf(if (startTab >= 2) 1 else 0) }
    val v = Store.view(d)
    val ctx = LocalContext.current
    FixedFont {
        Page(shortName(d.name), bottom = {
            if (tab == 0) Box(Modifier.fillMaxWidth().background(P.bg).padding(12.dp)) { PBtn(t("+ ปล่อยเงินใหม่ให้คนนี้", "+ New loan for this debtor"), { Nav.push(Screen.LoanForm(d.id)) }, Modifier.fillMaxWidth(), outline = true) }
        }) {
            Column(Modifier.card(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(d.photo, d.name, 52); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(d.name, 18, true, maxLines = 2); Gap(2)
                        Txt(d.phone.ifBlank { t("ไม่มีเบอร์โทร", "No phone") }, 14, false, P.text2, maxLines = 1)
                    }
                }
                if (d.phone.isNotBlank()) {
                    Gap(12)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EBtn(t("โทรหา", "Call"), { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d.phone)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, Modifier.weight(1f), kind = 2, height = 40, size = 14)
                        EBtn(t("ส่งข้อความ", "Message"), { ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + d.phone)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, Modifier.weight(1f), kind = 4, height = 40, size = 14)
                    }
                }
            }
            if (v.hasLoans && !v.allPaid) {
                Gap(12)
                val due = v.overdue + v.dueToday
                val (line, col) = statusLine(v)
                val late = due.signum() > 0
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (late) Color(0xFFFDECEC) else Color(0xFFE4F7EE)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Txt(if (late) t("ตอนนี้ค้างอยู่", "Owed now") else t("ยังไม่มียอดค้าง · ยอดที่เหลือทั้งหมด", "Nothing owed now · total left"), 13, true, col)
                    FitTxt("฿ " + Fmt.money(if (late) due else v.outstanding), 24, true, col)
                    Txt(line, 12, false, col, maxLines = 2)
                }
                urgentLoan(v)?.let { u ->
                    Gap(12)
                    EBtn(t("+ รับเงินจาก ", "+ Receive from ") + shortName(d.name), { Nav.push(Screen.ReceiveDue(u.loan.id)) }, Modifier.fillMaxWidth(), kind = 0, height = 50, size = 16)
                }
            }
            Gap(10)
            Chips(listOf(t("สัญญา", "Loans"), t("ข้อมูลส่วนตัว", "Profile")), tab) { tab = it }
            when (tab) {
                0 -> TabLoans(d, v)
                else -> TabInfo(d)
            }
        }
    }
}

@Composable
private fun TabLoans(d: Debtor, v: Store.DebtorView) {
    val pays = Store.payments.toList()
    val colls = Store.collaterals.toList().filter { it.debtorId == d.id }
    val loose = colls.filter { c -> v.sums.none { it.loan.id == c.loanId } }
    if (v.sums.isEmpty()) {
        Txt(t("ยังไม่มีสัญญา กด \"ปล่อยเงินใหม่\" ด้านล่าง", "No loans yet. Tap \"New loan\" below."), 14, false, P.text2, Modifier.card())
        if (loose.isNotEmpty()) { Gap(10); SecHead(t("หลักประกัน", "Collateral")); loose.forEach { c -> CollateralRow(c) { Nav.push(Screen.CollateralForm(c.id, d.id)) }; Gap(6) } }
        Gap(28); return
    }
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
    // สัญญาที่ยังเดินอยู่ (ใหม่ไปเก่า) แล้วค่อยสัญญาที่ปิดแล้ว (ใหม่ไปเก่า) อยู่ล่างสุด
    val newest = compareByDescending<Calc.LoanSummary> { it.loan.startDay }.thenByDescending { it.loan.createdAt }
    val live = v.sums.filter { !it.closed }.sortedWith(newest)
    val done = v.sums.filter { it.closed }.sortedWith(newest)
    if (live.isNotEmpty()) SecHead(t("สัญญาที่ยังเดินอยู่ (${live.size})", "Active loans (${live.size})"))
    live.forEach { s ->
        LoanCard(s, loanNo(s.loan))
        Gap(10)
    }
    if (done.isNotEmpty()) {
        SecHead(t("สัญญาที่ปิดแล้ว (${done.size})", "Closed loans (${done.size})"))
        done.forEach { s ->
            ClosedCard(s, pays) { Nav.push(Screen.LoanDetail(s.loan.id)) }
            Gap(10)
        }
    }
    if (loose.isNotEmpty()) {
        SecHead(t("หลักประกันที่ยังไม่ระบุสัญญา", "Collateral without a loan"))
        loose.forEach { c -> CollateralRow(c) { Nav.push(Screen.CollateralForm(c.id, d.id)) }; Gap(6) }
        Txt(t("แตะรายการแล้วเลือกสัญญาเพื่อย้ายเข้าสัญญา", "Tap an item and pick a loan to link it"), 12, false, P.text2)
    }
    Gap(28)   // เว้นที่ด้านล่างไม่ให้ชิดปุ่ม "ปล่อยเงินใหม่"
}

@Composable
private fun LoanCard(s: Calc.LoanSummary, no: Int) {
    val l = s.loan
    val (st0, sc) = loanStatus(s)
    val over = s.maxDaysOverdue > 0
    val st = if (over) t("ค้าง", "Late") else st0
    val bar = if (s.closed) P.grey else sc
    val paidN = s.states.count { it.isPaid && it.paidInst.signum() > 0 }
    val today = Calc.today()
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).soft().clickable { Nav.push(Screen.LoanDetail(l.id)) }) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(bar))
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(t("สัญญาที่ $no", "Loan $no"), 17, true, maxLines = 1); Spacer(Modifier.width(8.dp)); SoftPill(st, sc)
                Spacer(Modifier.weight(1f))
                Txt(t("รายละเอียด ›", "Details ›"), 13, true, P.green, Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, P.green, RoundedCornerShape(16.dp))
                    .clickable { Nav.push(Screen.LoanDetail(l.id)) }.padding(horizontal = 12.dp, vertical = 5.dp), maxLines = 1)
            }
            Gap(2)
            Txt(Fmt.methodOf(l), 12, false, P.text2, maxLines = 1)
            if (!l.isClosed) l.activePauses.filter { p -> s.states.none { it.inst.no == p.to + 1 && it.isPaid && it.paidInst.signum() > 0 } && Calc.dueDay(l, p.to + 1) >= today }
                .forEach { p -> Gap(6); PauseBand(l, p) }
            // กล่องเน้น: ค้างเท่าไร เลยมากี่วัน / งวดถัดไปอีกกี่วัน
            val nx = s.nextUnpaid
            if (!s.closed && (over || nx != null)) {
                Gap(8)
                val red = Color(0xFFFDECEA)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (over) red else P.light).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (over) {
                            val n = s.states.count { it.kind == 3 }
                            Txt(t("ค้างรับ · $n งวด", "Overdue · $n"), 12, false, P.text2, maxLines = 1)
                            FitTxt("฿ " + Fmt.money(s.overdueAmount), 24, true, P.red)
                        } else {
                            Txt(if (l.openEnded) t("ดอกที่ต้องรับ", "Interest due") else t("ยอดงวดนี้", "This installment"), 12, false, P.text2, maxLines = 1)
                            FitTxt("฿ " + Fmt.money(nx!!.unpaid), 24, true, P.dark)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        if (over) {
                            Txt(t("เลยกำหนดมา", "Late by"), 12, false, P.text2, maxLines = 1)
                            Txt(t("${s.maxDaysOverdue} วัน", "${s.maxDaysOverdue} days"), 20, true, P.red, maxLines = 1)
                        } else {
                            val dd = (nx!!.inst.due - today).toInt()
                            Txt(t("ครบกำหนด ", "Due ") + Fmt.date(nx.inst.due), 12, false, P.text2, maxLines = 1)
                            Txt(if (dd <= 0) t("วันนี้", "Today") else t("อีก $dd วัน", "in $dd days"), 20, true, P.blue, maxLines = 1)
                        }
                    }
                }
            }
            Gap(10)
            Column {
                val rate = Calc.monthlyRate(l.ratePct, l.freq).stripTrailingZeros().toPlainString() + t("% ต่อเดือน", "% / month")
                listOf(Triple(t("ยืมไป", "Borrowed"), "฿ " + money0(l.principal), P.text),
                    Triple(t("ดอกเบี้ย", "Interest"), rate, P.text),
                    Triple(t("จ่ายแล้ว", "Paid"), "฿ " + money0(s.received + s.penaltyReceived) + if (l.openEnded) "" else t("  ($paidN/${l.periods} งวด)", "  ($paidN/${l.periods})"), P.green),
                    Triple(t("ยังเหลือ", "Left"), "฿ " + money0(s.outstanding), if (over) P.red else P.text)).forEachIndexed { i, (a, b, c) ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEEF2F8)))
                    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(a, 13, false, P.text2, Modifier.width(70.dp), maxLines = 1); FitTxt(b, 14, true, c, Modifier.weight(1f), TextAlign.End)
                    }
                }
            }
            if (!s.closed) {
                Gap(10)
                EBtn(t("+ รับเงินสัญญานี้", "+ Receive for this loan"), { Nav.push(Screen.ReceiveDue(l.id)) }, Modifier.fillMaxWidth(), kind = if (over) 0 else 4, height = 42, size = 14)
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
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(18.dp)).background(Color(0xFFF7FAFF)).border(1.dp, Line, RoundedCornerShape(18.dp)).clickable { onOpen() }) {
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

/** ไปหน้าลูกหนี้: ถ้าเพิ่งมาจากหน้าลูกหนี้คนนี้ ให้ย้อนกลับแทน (ไม่ซ้อนหน้า) */
fun openDebtorPage(id: String) {
    val st = Nav.stack
    val i = st.indexOfLast { it is Screen.DebtorDetail && it.id == id }
    if (i >= 0 && i < st.lastIndex) { while (st.lastIndex > i) st.removeAt(st.lastIndex) } else Nav.push(Screen.DebtorDetail(id))
}

/** การ์ดผู้กู้: รูป ชื่อ เบอร์ ปุ่มโทร  แตะเพื่อดูข้อมูลลูกค้า (เปิดเป็นแผ่นด้านล่าง ข้อมูลที่กรอกค้างไว้ไม่หาย) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BorrowerCard(d: Debtor, sub: String, openDebtor: Boolean = false) {
    val ctx = LocalContext.current
    var sheet by remember { mutableStateOf(false) }
    Row(Modifier.card(14.dp).clickable { if (openDebtor) openDebtorPage(d.id) else sheet = true }, verticalAlignment = Alignment.CenterVertically) {
        Avatar(d.photo, d.name, 48); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt(shortName(d.name) + "  ›", 17, true, maxLines = 1)
            Txt(listOf(d.phone.ifBlank { t("ไม่มีเบอร์", "No phone") }, sub).filter { it.isNotBlank() }.joinToString(" · "), 13, false, P.text2, maxLines = 1)
        }
        if (d.phone.isNotBlank()) { Spacer(Modifier.width(8.dp)); MiniBtn(t("โทร", "Call"), true) { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d.phone)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }
    if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false }, containerColor = Color.White) {
        FixedFont {
            Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 28.dp)) {
                Txt(shortName(d.name), 18, true, maxLines = 1); Gap(6)
                InfoRow(t("เบอร์โทร", "Phone"), d.phone.ifBlank { "-" }, first = true)
                InfoRow(t("ที่อยู่", "Address"), d.address.ifBlank { "-" })
                InfoRow(t("อาชีพ", "Occupation"), d.job.ifBlank { "-" })
                InfoRow(t("เลขบัตร", "ID"), if (d.idCard.isBlank()) "-" else maskId(d.idCard))
                InfoRow(t("ติดต่อฉุกเฉิน", "Emergency"), d.emergency.ifBlank { "-" })
                if (d.note.isNotBlank()) InfoRow(t("หมายเหตุ", "Notes"), d.note)
                Gap(10)
                PBtn(t("เปิดหน้าลูกหนี้", "Open debtor page"), { sheet = false; openDebtorPage(d.id) }, Modifier.fillMaxWidth(), outline = true)
            }
        }
    }
}

// ================================================================ หน้าสัญญา (แตะการ์ดสัญญา)
@Composable
fun LoanDetailScreen(loanId: String) {
    val l = Store.loan(loanId); val d = l?.let { Store.debtor(it.debtorId) }
    if (l == null || d == null) { Page(t("สัญญา", "Loan")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val pays = Store.payments.toList()
    val s = Store.view(d).sums.firstOrNull { it.loan.id == l.id } ?: run { Page(t("สัญญา", "Loan")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val (st, sc) = loanStatus(s)
    val canVoid = !Calc.hasLivePayments(l, pays)
    val locked = l.isClosed || !canVoid
    val colls = Store.collaterals.filter { it.loanId == l.id }
    var showColl by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    var askVoid by remember { mutableStateOf(false) }
    var askReopen by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf(false) }
    val perInst = if (l.openEnded) Calc.periodInterest(l) else Calc.schedule(l).firstOrNull { it.interest.signum() > 0 }?.interest ?: Calc.ZERO
    val lp = pays.filter { it.loanId == l.id }.sortedByDescending { it.at }
    FixedFont {
        Page(t("สัญญาที่ ", "Loan ") + loanNo(l)) {
            BorrowerCard(d, "", openDebtor = true)
            Gap(10)
            // การ์ดเด่นสีฟ้า: ต้นค้าง / ดอกค้าง
            Column(Modifier.fillMaxWidth().soft(26.dp, Color.Transparent).background(P.hero).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(Fmt.methodOf(l) + " · " + Calc.monthlyRate(l.ratePct, l.freq).toPlainString() + t("%/เดือน", "%/mo"), 13, false, P.soft, Modifier.weight(1f), maxLines = 1)
                    Txt(st, 12, true, Color.White, Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.2f)).padding(horizontal = 10.dp, vertical = 3.dp), maxLines = 1)
                }
                Gap(10)
                Row {
                    Column(Modifier.weight(1f)) { Txt(t("ต้นค้าง", "Principal left"), 12, false, P.soft); FitTxt("฿ " + money0(s.principalOutstanding), 26, true, Color.White) }
                    Column(Modifier.weight(1f)) { Txt(t("ดอกค้าง", "Late"), 12, false, P.soft); FitTxt("฿ " + money0(s.overdueAmount), 26, true, if (s.overdueAmount.signum() > 0) Color(0xFFFFC2BD) else Color.White) }
                }
                Gap(10)
                Txt(t("ต้นที่ปล่อย ฿", "Lent ฿") + money0(l.principal) + t(" · ดอก ", " · interest ") + Fmt.money(perInst) + t("/งวด · เริ่ม ", "/period · from ") + Fmt.date(l.startDay), 12, false, P.soft)
                s.nextUnpaid?.let { nx -> Txt((if (nx.kind == 3) t("ค้างตั้งแต่ ", "Late since ") else t("งวดถัดไป ", "Next ")) + Fmt.date(nx.inst.due), 13, true, if (nx.kind == 3) Color(0xFFFFC2BD) else Color(0xFF7FFFD4)) }
            }
            if (!l.isClosed) l.activePauses.forEach { p -> Gap(8); PauseBand(l, p) }
            if (!s.closed) { Gap(12); PBtn(t("รับเงิน", "Receive"), { Nav.push(Screen.ReceiveDue(l.id)) }, Modifier.fillMaxWidth()) }
            Gap(16)
            SecHead(t("จัดการสัญญา", "Manage"))
            class Opt(val title: String, val glyph: String, val a: Long, val b: Long, val go: () -> Unit)
            val opts = listOfNotNull(
                if (l.openEnded && !s.closed) Opt(t("คืนต้น", "Principal"), "฿", 0xFF9B6BFF, 0xFF6A3FE0) { Nav.push(Screen.ReturnPrincipal(l.id)) } else null,
                if (!l.isClosed) Opt(t("พักชำระ", "Pause"), "pause", 0xFFFFB347, 0xFFF07C16) { Nav.push(Screen.LoanPause(l.id)) } else null,
                Opt(t("แก้ไขสัญญา", "Edit"), "edit", 0xFF5FA2FF, 0xFF2B6BDB) { Nav.push(Screen.LoanEdit(l.id)) },
                Opt(t("หลักประกัน (${colls.size})", "Collateral (${colls.size})"), "diamond", 0xFF19D3C5, 0xFF0E8FA6) { showColl = !showColl },
                if (!s.closed && Cloud.canManage) Opt(t("ปิดสัญญา", "Close"), "check", 0xFF27D17E, 0xFF10A862) { Nav.push(Screen.LoanClose(l.id)) } else null,
                if (l.isClosed && Cloud.canManage) Opt(t("เปิดอีกครั้ง", "Reopen"), "undo", 0xFFFFB347, 0xFFF07C16) { askReopen = true } else null,
                if (Cloud.canManage) Opt(t("ลบสัญญา", "Delete"), "minus", 0xFFFF7B7B, 0xFFE23C3C) { askDel = true } else null)
            opts.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { o ->
                        Column(Modifier.weight(1f).soft(20.dp).clickable { o.go() }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            IconBubble(o.glyph, o.a, o.b, 40); Gap(6); Txt(o.title, 12, true, P.text, maxLines = 1)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Gap(10)
            }
            if (showColl) {
                Column(Modifier.card(14.dp)) {
                    Txt(t("หลักประกันของสัญญานี้", "Collateral on this loan"), 14, true); Gap(8)
                    if (colls.isEmpty()) Txt(t("ยังไม่มีหลักประกัน", "No collateral"), 13, false, P.text2, Modifier.padding(bottom = 6.dp))
                    colls.forEach { c -> CollateralRow(c) { Nav.push(Screen.CollateralForm(c.id, d.id)) }; Gap(6) }
                    if (!s.closed) PBtn(t("+ เพิ่มหลักประกัน", "+ Add collateral"), { Nav.push(Screen.CollateralForm(null, d.id, l.id)) }, Modifier.fillMaxWidth(), outline = true)
                }
            }
            Gap(12)
            SecHead(t("รายการรับเงินของสัญญานี้", "Payments on this loan"), if (lp.size > 5 && !showAll) t("ดูทั้งหมด (${lp.size})", "All (${lp.size})") else null, P.primary) { showAll = true }
            Column(Modifier.card(14.dp)) {
                if (lp.isEmpty()) Txt(t("ยังไม่มีการรับเงิน", "No payments yet"), 14, false, P.text2)
                (if (showAll) lp else lp.take(5)).forEachIndexed { i, p -> if (i > 0) HLine(); PayRow(p, false) }
            }
            Gap(28)
        }
    }
    if (askVoid) ConfirmReason(t("ยกเลิกสัญญานี้?", "Void this loan?"), t("ใช้กับสัญญาที่บันทึกผิด สัญญาจะไม่นับในยอดใดๆ และเงินที่ปล่อยจะกลับเข้ากระเป๋าเดิม", "For loans entered by mistake. It no longer counts anywhere and the money goes back to its wallet."),
        t("ยกเลิกสัญญา", "Void loan"), { r -> askVoid = false; if (Store.voidLoan(l.id, r)) { toast(t("ยกเลิกสัญญาแล้ว", "Loan voided")); Nav.pop() } else toast(t("ยกเลิกไม่ได้ มีการรับเงินแล้ว", "Cannot void: payments exist")) }, { askVoid = false })
    if (askDel) Confirm(t("ลบสัญญานี้?", "Delete this loan?"), t("สัญญาและใบเสร็จ ${lp.size} ใบจะไม่นับในยอดใดๆ หลักประกันยังอยู่กับลูกหนี้ ทั้งหมดย้ายไปถังขยะ กู้คืนได้", "The loan and its ${lp.size} receipt(s) stop counting. Collateral stays with the debtor. Restorable from Trash."),
        t("ลบสัญญา", "Delete"), { askDel = false; if (Store.deleteLoan(l.id)) { toast(t("ลบสัญญาแล้ว", "Loan deleted")); Nav.pop() } }, { askDel = false })
    if (askReopen) Confirm(t("เปิดสัญญาอีกครั้ง?", "Reopen this loan?"), t("ใบเสร็จที่ออกตอนปิดสัญญาจะถูกยกเลิก และงวดที่เหลือกลับมาเหมือนเดิม", "Receipts issued at closing are voided and the remaining installments come back."),
        t("เปิดอีกครั้ง", "Reopen"), { askReopen = false; Store.reopenLoan(l.id); toast(t("เปิดสัญญาแล้ว", "Loan reopened")) }, { askReopen = false })
}

/** แถวใบเสร็จ: เลข วันที่ งวด ช่องทาง (เงินสด/โอน + บัญชี) ยอด */
@Composable
private fun PayRow(p: Payment, showLoan: Boolean) {
    val what = if (p.principalPay) t("คืนต้น", "Principal") else if (p.instNo == Calc.CLOSE_NO) t("ปิดสัญญา", "Close") else t("งวด ", "#") + p.instNo
    val loanN = if (showLoan) Store.loan(p.loanId)?.let { loanNo(it) } ?: 0 else 0
    Row(Modifier.fillMaxWidth().clickable { Nav.push(Screen.Receipt(p.id)) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(p.receiptNo, 14, true, if (p.voided) P.grey else P.text, maxLines = 1)
            Txt((if (p.voided) t("ยกเลิกแล้ว · ", "void · ") else Fmt.date(Calc.dayOf(p.at)) + " · ") + (if (loanN > 0) t("สัญญา $loanN · ", "loan $loanN · ") else "") + what, 12, false, P.text2, maxLines = 1)
            Gap(3); PayVia(p)
        }
        Txt("฿ " + Fmt.money(p.amount), 15, true, if (p.voided) P.grey else P.green, maxLines = 1)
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
                                if (on) Txt("check", 13, true, Color.White)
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
    if (!locked || Cloud.canManage) { LoanFormScreen(loan.debtorId, loan.id); return }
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
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFEDF2FA)).border(1.dp, P.line, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 13.dp)) {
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
    val channels = payChannels()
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
            BorrowerCard(d, t("สัญญาที่ ", "Loan ") + loanNo(loan)); Gap(10)
            Column(Modifier.card(16.dp)) {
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
                WalletPicker(t("เงินเข้ากระเป๋า", "Into wallet"), wallet, channel) { wallet = it }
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
