package com.meloan.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

fun shareImage(ctx: Context, name: String, bmp: android.graphics.Bitmap) {
    try {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, name); f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val uri: Uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, t("ส่งใบเสร็จ", "Send receipt")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Throwable) { CrashLog.record(e); toast(t("แชร์ไม่สำเร็จ", "Could not share")) }
}

/** บันทึกรูปลงแกลเลอรี (Android 10 ขึ้นไป) รุ่นเก่ากว่านั้นเปิดหน้าส่งต่อแทน */
fun saveImage(ctx: Context, name: String, bmp: android.graphics.Bitmap) {
    if (android.os.Build.VERSION.SDK_INT < 29) { shareImage(ctx, name, bmp); return }
    try {
        val v = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name); put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MeLoan")
        }
        val uri = ctx.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: throw java.io.IOException("insert")
        (ctx.contentResolver.openOutputStream(uri) ?: throw java.io.IOException("open")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        toast(t("บันทึกรูปในแกลเลอรีแล้ว", "Saved to gallery"))
    } catch (e: Throwable) { CrashLog.record(e); toast(t("บันทึกรูปไม่สำเร็จ", "Could not save the image")) }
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

// ================================================================ รายละเอียดลูกหนี้ (หน้าเดียว ไม่มีแท็บ)
@Composable
fun DebtorDetailScreen(id: String, startTab: Int) {
    val d = Store.debtor(id)
    if (d == null) { Page(t("ไม่พบลูกหนี้", "Not found")) { Txt(t("ลูกหนี้นี้ถูกลบแล้ว", "This debtor was deleted"), 16) }; return }
    val v = Store.view(d)
    val ctx = LocalContext.current
    val pays = Store.payments.toList()
    val newest = compareByDescending<Calc.LoanSummary> { it.loan.startDay }.thenByDescending { it.loan.createdAt }
    // ค้างนานสุดอยู่บน แล้วตามด้วยสัญญาใหม่ไปเก่า สัญญาที่ปิดแล้วอยู่ล่าง
    val live = v.sums.filter { !it.closed }.sortedWith(compareByDescending<Calc.LoanSummary> { it.maxDaysOverdue }.then(newest))
    val done = v.sums.filter { it.closed }.sortedWith(newest)
    val loose = Store.collaterals.toList().filter { it.debtorId == d.id }.filter { c -> v.sums.none { it.loan.id == c.loanId } }
    FixedFont {
        Page(t("ลูกหนี้", "Debtor"), bottom = {
            Box(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 10.dp)) {
                EBtn(t("+ ปล่อยกู้ใหม่ให้คนนี้", "+ New loan for this debtor"), { Nav.push(Screen.LoanForm(d.id)) }, Modifier.fillMaxWidth(), kind = 1)
            }
        }) {
            Column(Modifier.card(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(d.photo, d.name, 52); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(d.name, 18, true, maxLines = 2)
                        Txt(listOf(d.phone, d.address).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { t("ไม่มีเบอร์โทร", "No phone") }, 13, false, P.text2, maxLines = 2)
                    }
                    Txt(t("แก้ไข", "Edit"), 13, true, P.primary, Modifier.clickable { Nav.push(Screen.DebtorForm(d.id)) }.padding(8.dp))
                }
                if (d.phone.isNotBlank()) {
                    Gap(12)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EBtn(t("โทร", "Call"), { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d.phone)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, Modifier.weight(1f), kind = 2, height = 40, size = 14)
                        EBtn(t("ข้อความ", "Message"), { ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + d.phone)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, Modifier.weight(1f), kind = 4, height = 40, size = 14)
                    }
                }
            }
            if (live.isNotEmpty()) {
                Gap(12)
                val due = v.overdue + v.dueToday
                val isDue = due.signum() > 0
                val col = if (v.overdue.signum() > 0) P.red else if (isDue) P.orange else P.green
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(col.copy(alpha = 0.10f)).padding(horizontal = 16.dp, vertical = 11.dp)) {
                    Txt(if (v.overdue.signum() > 0) t("ตอนนี้ค้างรวม", "Owed now") else if (isDue) t("ครบกำหนดวันนี้", "Due today") else t("ไม่มีค้าง · ยอดที่เหลือทั้งหมด", "Nothing owed · total left"), 13, true, col)
                    FitTxt("฿ " + Fmt.money(if (isDue) due else v.outstanding), 24, true, col)
                    val n = live.count { it.overdueAmount.signum() > 0 }
                    Txt(if (n > 0) t("$n สัญญา · ค้างนานสุด ${v.maxDays} วัน", "$n loan(s) · longest ${v.maxDays} days") else statusLine(v).first, 12, false, col, maxLines = 1)
                }
            }
            Gap(14)
            if (v.sums.isEmpty()) Txt(t("ยังไม่มีสัญญา กด \"ปล่อยกู้ใหม่\" ด้านล่าง", "No loans yet. Tap \"New loan\" below."), 14, false, P.text2, Modifier.card())
            if (live.isNotEmpty()) SecHead(t("สัญญา (${live.size})", "Loans (${live.size})"))
            live.forEach { s -> LoanCard(s, loanNo(s.loan)); Gap(10) }
            if (done.isNotEmpty()) {
                SecHead(t("สัญญาที่ปิดแล้ว (${done.size})", "Closed loans (${done.size})"))
                done.forEach { s -> ClosedCard(s, pays) { Nav.push(Screen.LoanDetail(s.loan.id)) }; Gap(10) }
            }
            if (loose.isNotEmpty()) {
                SecHead(t("หลักประกันที่ยังไม่ระบุสัญญา", "Collateral without a loan"))
                loose.forEach { c -> CollateralRow(c) { Nav.push(Screen.CollateralForm(c.id, d.id)) }; Gap(6) }
            }
            Gap(6)
            if (v.sums.isNotEmpty()) {
                SecHead(t("สรุปของคนนี้", "Summary"))
                Column(Modifier.card(14.dp)) {
                    InfoRow(t("รับเงินมาแล้ว", "Received"), "฿ " + money0(v.sums.fold(Calc.ZERO) { a, s -> a + s.received + s.penaltyReceived }), first = true)
                    InfoRow(t("กำไรที่ได้", "Profit"), signed(v.profit), if (v.profit.signum() < 0) P.red else P.green)
                }
                Gap(10)
            }
            TabInfo(d)
            Gap(12)
        }
    }
}

/** กล่องข้อมูล 4 ช่องของสัญญา */
@Composable
private fun FactGrid(s: Calc.LoanSummary) {
    val l = s.loan
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFF5F8FD)).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Triple(t("ยอดกู้", "Loan"), "฿" + money0(l.principal), P.text),
            Triple(t("ดอกเบี้ย", "Interest"), Calc.monthlyRate(l.ratePct, l.freq).stripTrailingZeros().toPlainString() + t("%/ด.", "%/mo"), P.text),
            Triple(t("จ่ายแล้ว", "Paid"), "฿" + money0(s.received + s.penaltyReceived), P.green),
            Triple(t("คงค้าง", "Left"), "฿" + money0(s.outstanding), if (s.outstanding.signum() > 0) P.red else P.green)).forEach { (k, x, c) ->
            Column(Modifier.weight(1f)) { Txt(k, 11, false, P.text2, maxLines = 1); FitTxt(x, 14, true, c) }
        }
    }
}

@Composable
private fun LoanCard(s: Calc.LoanSummary, no: Int) {
    val l = s.loan
    val today = Calc.today()
    val lateN = s.states.count { it.kind == 3 }
    val nx = s.nextUnpaid
    val due = s.overdueAmount + s.dueTodayAmount
    val isDue = due.signum() > 0
    val (pill, col) = when {
        lateN > 0 -> t("ค้าง $lateN งวด", "$lateN late") to P.red
        isDue -> t("ครบวันนี้", "Due today") to P.orange
        else -> t("ปกติ", "On track") to P.green
    }
    Column(Modifier.fillMaxWidth().soft(18.dp).clickable { Nav.push(Screen.LoanDetail(l.id)) }.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Txt(t("สัญญา $no", "Loan $no"), 15, true, maxLines = 1); Spacer(Modifier.width(8.dp)); SoftPill(pill, col) }
                Txt(t("เริ่ม ", "From ") + Fmt.date(l.startDay) + " · " + if (l.openEnded) t("จ่ายแต่ดอก", "interest only") else "${l.periods} " + Fmt.freqName(l.freq), 12, false, P.text2, maxLines = 1)
            }
            Txt(t("ดูสัญญา ›", "Open ›"), 13, true, P.primary)
        }
        l.activePauses.filter { p -> s.states.none { it.inst.no == p.to + 1 && it.isPaid && it.paidInst.signum() > 0 } && Calc.dueDay(l, p.to + 1) >= today }.forEach { p -> Gap(6); PauseBand(l, p) }
        Gap(10)
        FactGrid(s)
        Gap(10)
        if (nx != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(if (isDue) t("ต้องจ่ายตอนนี้", "Due now") else t("งวดต่อไป ", "Next ") + Fmt.date(nx.inst.due), 13, false, P.text2, Modifier.weight(1f), maxLines = 1)
            Txt("฿ " + Fmt.money(if (isDue) due else nx.unpaid), 16, true, if (isDue) col else P.text, maxLines = 1)
        }
        Store.promiseOf(l)?.let { Gap(4); Txt(t("นัดจ่าย ", "Promised ") + Fmt.date(it), 13, true, if (it < today) P.red else P.purple) }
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailScreen(loanId: String) {
    val l = Store.loan(loanId); val d = l?.let { Store.debtor(it.debtorId) }
    if (l == null || d == null) { Page(t("สัญญา", "Loan")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val pays = Store.payments.toList()
    val s = Store.view(d).sums.firstOrNull { it.loan.id == l.id } ?: run { Page(t("สัญญา", "Loan")) { Txt(t("ไม่พบสัญญา", "Not found"), 16) }; return }
    val st = loanStatus(s).first
    val colls = Store.collaterals.filter { it.loanId == l.id }
    var manage by remember { mutableStateOf(false) }
    var showInst by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    var askVoid by remember { mutableStateOf(false) }
    var askReopen by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf(false) }
    val perInst = if (l.openEnded) Calc.periodInterest(l) else Calc.schedule(l).firstOrNull { it.interest.signum() > 0 }?.interest ?: Calc.ZERO
    val lp = pays.filter { it.loanId == l.id }.sortedByDescending { it.at }
    val due = s.overdueAmount + s.dueTodayAmount
    val nx = s.nextUnpaid
    val today = Calc.today()
    FixedFont {
        Page(shortName(d.name) + t(" · สัญญา ", " · loan ") + loanNo(l), bottom = {
            Row(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EBtn(t("จัดการ", "Manage"), { manage = true }, if (s.closed) Modifier.weight(1f) else Modifier.width(110.dp), kind = 3, height = 48)
                if (!s.closed) EBtn(t("รับเงิน", "Receive") + if (due.signum() > 0) " ฿" + Fmt.money(due) else nx?.let { " ฿" + Fmt.money(it.unpaid) } ?: "", { Nav.push(Screen.ReceiveDue(l.id)) }, Modifier.weight(1f), kind = 0, height = 48, size = 16)
            }
        }) {
            // ---------- ยอดคงค้างและความคืบหน้า
            Column(Modifier.fillMaxWidth().soft(20.dp, Color.Transparent).background(P.hero).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(t("ยอดคงค้างทั้งสัญญา", "Total left"), 12, false, P.soft, maxLines = 1)
                        FitTxt("฿ " + Fmt.money(s.outstanding), 25, true, Color.White)
                    }
                    val lateN = s.states.count { it.kind == 3 }
                    Txt(if (!s.closed && lateN > 0) t("ค้าง $lateN งวด", "$lateN late") else st, 12, true, Color.White, Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.22f)).padding(horizontal = 10.dp, vertical = 3.dp), maxLines = 1)
                }
                val back = l.principal - s.principalOutstanding
                val paidN = s.states.count { it.isPaid && !it.waived && it.inst.amount.signum() > 0 }
                val allN = s.states.count { it.inst.amount.signum() > 0 }
                val frac = if (s.closed) 1f else if (l.openEnded) { if (l.principal.signum() > 0) back.toFloat() / l.principal.toFloat() else 0f } else if (s.total.signum() > 0) s.received.toFloat() / s.total.toFloat() else 0f
                Gap(10)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.25f))) {
                    Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Color(0xFF7DF0C0)))
                }
                Gap(4)
                Row {
                    Txt(if (s.closed) t("ปิดสัญญาแล้ว", "Closed") else if (l.openEnded) t("คืนต้นแล้ว ฿", "Principal back ฿") + money0(back) else t("จ่ายแล้ว $paidN จาก $allN งวด", "$paidN of $allN paid"), 12, false, Color.White, Modifier.weight(1f), maxLines = 1)
                    Txt("${(frac.coerceIn(0f, 1f) * 100).toInt()}%", 12, true, Color.White)
                }
            }
            if (!l.isClosed) l.activePauses.forEach { p -> Gap(8); PauseBand(l, p) }
            Gap(12)
            Column(Modifier.card(14.dp)) {
                val rate = Calc.monthlyRate(l.ratePct, l.freq).stripTrailingZeros().toPlainString() + t("% ต่อเดือน", "% / month")
                listOfNotNull(t("ลูกหนี้", "Debtor") to shortName(d.name) + "  ›", t("ยอดกู้", "Loan") to "฿" + Fmt.money(l.principal), t("ดอกเบี้ย", "Interest") to rate + " · ฿" + Fmt.money(perInst) + t("/งวด", "/period"),
                    t("แบบ", "Type") to Fmt.methodOf(l), if (l.openEnded) null else t("ผ่อน", "Term") to "${l.periods} " + Fmt.freqName(l.freq),
                    t("จ่ายมาแล้ว", "Paid") to "฿" + Fmt.money(s.received + s.penaltyReceived), t("เริ่มสัญญา", "Started") to Fmt.date(l.startDay),
                    if (l.isClosed) t("ปิดสัญญา", "Closed") to Fmt.date(l.closedDay) else null).forEachIndexed { i, (k, x) ->
                    Row((if (i == 0) Modifier.clickable { openDebtorPage(d.id) } else Modifier).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(k, 13, false, P.text2, Modifier.width(84.dp), maxLines = 1); FitTxt(x, 14, true, if (i == 0) P.primary else P.text, Modifier.weight(1f), TextAlign.End)
                    }
                }
            }
            // ---------- ตารางงวด
            Gap(14)
            val inst = s.states.filter { it.inst.amount.signum() > 0 || !s.closed }
            val firstOpen = inst.indexOfFirst { !it.isPaid }
            val from = if (showInst || inst.size <= 5) 0 else (if (firstOpen < 0) inst.size - 5 else firstOpen - 1).coerceIn(0, inst.size - 5)
            val shown = if (showInst) inst else inst.drop(from).take(5)
            SecHead(t("ตารางงวด", "Installments"), if (inst.size > 5) (if (showInst) t("ย่อ", "Less") else t("ดูทั้งหมด (${inst.size}) ›", "All (${inst.size}) ›")) else null, P.primary) { showInst = !showInst }
            Column(Modifier.card(12.dp)) {
                if (shown.isEmpty()) Txt(t("ไม่มีงวด", "No installments"), 14, false, P.text2)
                shown.forEachIndexed { i, x ->
                    if (i > 0) HLine()
                    val paidDay = pays.filter { it.loanId == l.id && !it.voided && it.instNo == x.inst.no }.maxOfOrNull { Calc.dayOf(it.at) }
                    val (tag, c) = when {
                        x.inst.amount.signum() == 0 -> t("พักชำระ", "Paused") to P.text2
                        x.waived && x.paidInst < x.inst.amount -> t("ยกให้", "Waived") to P.text2
                        x.isPaid -> (t("จ่ายแล้ว", "Paid") + (paidDay?.let { " " + Fmt.date(it).take(5) } ?: "")) to P.green
                        x.kind == 3 -> t("ค้าง ${x.daysOverdue} วัน", "${x.daysOverdue}d late") to P.red
                        x.kind == 2 -> t("ครบวันนี้", "Today") to P.orange
                        else -> t("อีก ${x.inst.due - today} วัน", "in ${x.inst.due - today}d") to P.text2
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(if (x.inst.no == Calc.CLOSE_NO) t("ปิด", "End") else t("งวด ", "#") + x.inst.no, 13, true, P.text2, Modifier.width(56.dp), maxLines = 1)
                        Txt(Fmt.date(x.inst.due), 13, false, P.text, Modifier.weight(1f), maxLines = 1)
                        Column(horizontalAlignment = Alignment.End) {
                            Txt("฿" + Fmt.money(if (x.partial) x.unpaid else x.inst.amount), 14, true, P.text, maxLines = 1)
                            if (x.partial) Txt(t("จ่ายบางส่วน ฿", "part paid ฿") + Fmt.money(x.paidInst), 10, true, P.orange, maxLines = 1)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.width(106.dp).clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = 0.12f)).padding(horizontal = 4.dp, vertical = 3.dp), contentAlignment = Alignment.Center) { FitTxt(tag, 12, true, c) }
                    }
                }
            }
            if (colls.isNotEmpty()) {
                Gap(14); SecHead(t("หลักประกัน (${colls.size})", "Collateral (${colls.size})"))
                colls.forEach { c -> CollateralRow(c) { Nav.push(Screen.CollateralForm(c.id, d.id)) }; Gap(6) }
            }
            Gap(12)
            SecHead(t("รายการรับเงิน", "Payments"), if (lp.size > 5 && !showAll) t("ดูทั้งหมด (${lp.size}) ›", "All (${lp.size}) ›") else null, P.primary) { showAll = true }
            Column(Modifier.card(14.dp)) {
                if (lp.isEmpty()) Txt(t("ยังไม่มีการรับเงิน", "No payments yet"), 14, false, P.text2)
                (if (showAll) lp else lp.take(5)).forEachIndexed { i, p -> if (i > 0) HLine(); PayRow(p, false) }
            }
            Gap(12)
        }
    }
    if (manage) ModalBottomSheet(onDismissRequest = { manage = false }, containerColor = Color.White) {
        FixedFont {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
                Txt(t("จัดการสัญญา", "Manage loan"), 18, true, P.text, Modifier.padding(bottom = 6.dp))
                class Opt(val title: String, val sub: String, val glyph: String, val a: Long, val b: Long, val go: () -> Unit)
                listOfNotNull(
                    if (l.openEnded && !s.closed) Opt(t("คืนต้น", "Return principal"), t("ลูกหนี้คืนเงินต้นบางส่วน", "Debtor pays back principal"), "฿", 0xFF9B6BFF, 0xFF6A3FE0) { Nav.push(Screen.ReturnPrincipal(l.id)) } else null,
                    if (!l.isClosed) Opt(t("พักชำระ", "Pause"), t("หยุดเก็บชั่วคราว", "Skip some installments"), "pause", 0xFFFFB347, 0xFFF07C16) { Nav.push(Screen.LoanPause(l.id)) } else null,
                    Opt(t("แก้ไขสัญญา", "Edit loan"), t("ยอด ดอกเบี้ย วันที่", "Amount, interest, dates"), "edit", 0xFF5FA2FF, 0xFF2B6BDB) { Nav.push(Screen.LoanEdit(l.id)) },
                    if (!s.closed) Opt(t("เพิ่มหลักประกัน", "Add collateral"), t("ของที่ลูกหนี้นำมาค้ำ", "Item held as security"), "diamond", 0xFF19D3C5, 0xFF0E8FA6) { Nav.push(Screen.CollateralForm(null, d.id, l.id)) } else null,
                    Opt(t("หนังสือสัญญา", "Contract"), t("ดูและบันทึกเป็น PDF", "View and save as PDF"), "list", 0xFF5FA2FF, 0xFF1E6BE6) { Nav.push(Screen.Contract(l.id)) },
                    if (!s.closed) Opt(t("ใบแจ้งหนี้", "Invoice"), t("ทำใบแจ้งหนี้ส่งให้ลูกหนี้", "Send a bill to the debtor"), "list", 0xFF4FC3F7, 0xFF1E88E5) { Nav.push(Screen.Invoice(l.id)) } else null,
                    if (!s.closed && Cloud.canManage) Opt(t("ปิดสัญญา", "Close loan"), t("จ่ายหมดแล้ว หรือตกลงปิดยอด", "Paid off or settled"), "check", 0xFF27D17E, 0xFF10A862) { Nav.push(Screen.LoanClose(l.id)) } else null,
                    if (l.isClosed && Cloud.canManage) Opt(t("เปิดสัญญาอีกครั้ง", "Reopen loan"), t("ยกเลิกการปิดสัญญา", "Undo closing"), "undo", 0xFFFFB347, 0xFFF07C16) { askReopen = true } else null,
                    if (Cloud.canManage) Opt(t("ลบสัญญา", "Delete loan"), t("ย้ายไปถังขยะ กู้คืนได้", "Moves to Trash, restorable"), "minus", 0xFFFF7B7B, 0xFFE23C3C) { askDel = true } else null
                ).forEachIndexed { i, o ->
                    if (i > 0) HLine()
                    Row(Modifier.fillMaxWidth().clickable { manage = false; o.go() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(o.glyph, o.a, o.b, 38); Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) { Txt(o.title, 15, true, maxLines = 1); Txt(o.sub, 12, false, P.text2, maxLines = 1) }
                        Txt("›", 22, true, Color(0xFFB4C0D4))
                    }
                }
            }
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
