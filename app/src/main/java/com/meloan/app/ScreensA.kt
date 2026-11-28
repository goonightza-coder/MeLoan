package com.meloan.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

// ================================================================ หน้าหลัก
@Composable
private fun Tile(label: String, big: String, sub: String, color: Color, modifier: Modifier, onClick: (() -> Unit)? = null) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).clickable(enabled = onClick != null) { onClick?.invoke() }.padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(color)); Box(Modifier.size(6.dp))
            Txt(label, 11, true, color, maxLines = 1)
        }
        Gap(8); Txt(big, 22, true); Txt(sub, 13, false, P.text2)
    }
}

@Composable
fun HomeScreen() {
    val loans = Store.loans.toList(); val pays = Store.payments.toList()
    val capList = Store.capital.toList(); val exps = Store.expenses.toList()
    val st = Calc.stats(loans, pays)
    var menu by remember { mutableStateOf(false) }
    val now = LocalDate.now()
    val monthLabel = monthName(now.monthValue) + " " + (if (App.prefs.lang.value == "en") now.year else now.year + 543)
    Page(t("หน้าหลัก", "Home"), back = false, nav = 0, fab = { menu = true }, fabSpace = false) {
        if (Store.debtors.any { it.id.startsWith("demo-") }) {
            Txt(t("มีข้อมูลสมมุติอยู่ · แตะเพื่อลบ", "Demo data present · tap to remove"), 12, true, P.orange,
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF0DC)).clickable { Nav.push(Screen.DemoData) }.padding(horizontal = 12.dp, vertical = 8.dp)); Gap(10)
        }
        // ---- เงินรวมคงเหลือ
        val capLeft = Calc.available(Calc.capitalTotal(capList, exps), st.principalLeft)
        val profLeft = Calc.profitRemaining(loans, pays, capList, exps)
        val soft = Color(0xFFBFE8D0); val line = Color(0xFF3F8F69)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(P.dark).clickable { Nav.push(Screen.Capital) }.padding(horizontal = 18.dp, vertical = 14.dp)) {
            if (capList.isEmpty() && profLeft.signum() == 0) {
                Txt(t("ยังไม่ได้ตั้งเงินทุน: แตะเพื่อใส่เงินทุนสำหรับปล่อย", "No capital yet: tap to add"), 15, true, Color.White)
            } else {
                Txt(t("เงินรวมคงเหลือ", "Total funds left"), 13, false, soft)
                Txt("฿ " + Fmt.money(capLeft + profLeft), 30, true, Color.White, maxLines = 1)
                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(line))
                SplitRow(t("เงินต้นคงเหลือ", "Principal left"), "฿ " + Fmt.money(capLeft), Color.White,
                    t("กำไรคงเหลือ", "Profit left"), "฿ " + Fmt.money(profLeft), Color(0xFFFFE08A), soft, line, compact = true)
            }
        }
        Gap(10)
        // ---- ดอกเบี้ยที่ต้องเก็บเดือนนี้
        val mi = Calc.monthInterest(loans, pays)
        HomeLabel(t("ดอกเบี้ยที่ต้องเก็บเดือนนี้", "Interest due this month"), monthLabel)
        Column(Modifier.softCard().padding(horizontal = 18.dp, vertical = 12.dp)) {
            Txt("฿ " + Fmt.money(mi.total), 22, true, maxLines = 1)
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Color(0xFFE8EEEA)))
            SplitRow(t("เก็บแล้ว", "Collected"), "฿ " + Fmt.money(mi.collected), P.green, t("ยังไม่ได้เก็บ", "Pending"), "฿ " + Fmt.money(mi.pending), P.orange, compact = true)
        }
        Gap(10)
        // ---- ต้องเก็บวันนี้ / ค้างชำระ
        HomeLabel(t("ติดตามเงิน", "Collections"))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DueTile(t("ต้องเก็บวันนี้", "Due today"), st.dueTodayCount, st.dueToday, P.blue, Color(0xFFE8F1FC), Modifier.weight(1f))
            DueTile(t("ค้างชำระ", "Overdue"), st.overdueCount, st.overdue, P.red, Color(0xFFFDECEC), Modifier.weight(1f))
        }
        Gap(8)
        // ---- รายจ่ายเดือนนี้ (ป้ายอยู่ในการ์ด ปล่อยฝั่งขวาว่างให้ปุ่ม +)
        Column(Modifier.softCard().clickable { Nav.push(Screen.Expenses) }.padding(horizontal = 18.dp, vertical = 10.dp)) {
            Txt(t("รายจ่ายเดือนนี้ · ", "Expenses · ") + monthLabel, 12, false, P.text2, maxLines = 1)
            Txt("฿ " + Fmt.money(Calc.expenseSum(Calc.expensesOfMonth(exps, YearMonth.now()))), 20, true, P.red, maxLines = 1)
        }
    }
    if (menu) {
        androidx.compose.material3.AlertDialog(onDismissRequest = { menu = false }, title = { androidx.compose.material3.Text(t("เพิ่มรายการ", "Add")) },
            text = {
                Column {
                    PBtn(t("เพิ่มลูกหนี้ใหม่", "New debtor"), { menu = false; Nav.push(Screen.DebtorForm(null)) }, Modifier.fillMaxWidth()); Gap(8)
                    PBtn(t("ปล่อยเงิน (เลือกลูกหนี้)", "New loan (pick debtor)"), { menu = false; Nav.push(Screen.Debtors(true)) }, Modifier.fillMaxWidth(), outline = true); Gap(8)
                    PBtn(t("บันทึกรายจ่าย", "Add expense"), { menu = false; Nav.push(Screen.ExpenseForm) }, Modifier.fillMaxWidth(), P.red, outline = true)
                }
            },
            confirmButton = {}, dismissButton = { androidx.compose.material3.TextButton(onClick = { menu = false }) { androidx.compose.material3.Text(t("ปิด", "Close")) } })
    }
}

@Composable
private fun HomeLabel(title: String, right: String? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, 13, true, P.text2, Modifier.weight(1f), maxLines = 1)
        if (right != null) Txt(right, 13, false, P.text2)
    }
}

@Composable
private fun DueTile(label: String, count: Int, amount: BigDecimal, color: Color, bg: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(bg).clickable { Nav.push(Screen.FollowUp) }.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Txt(label, 13, true, color, maxLines = 1); Gap(4)
        Txt("฿ " + Fmt.money(amount), 19, true, maxLines = 1)
        Txt("$count " + t("ราย", "people"), 12, false, P.text2)
    }
}

@Suppress("unused")
@Composable
private fun MonthChart(loans: List<Loan>, pays: List<Payment>) {
    val states = loans.flatMap { Calc.states(it, pays) }
    val today = YearMonth.now()
    val months = (4 downTo 0).map { today.minusMonths(it.toLong()) }
    val got = months.map { ym -> pays.filter { !it.voided && YearMonth.from(LocalDate.ofEpochDay(Calc.dayOf(it.at))) == ym }.fold(BigDecimal.ZERO) { a, p -> a + p.amount }.toFloat() }
    val owe = months.map { ym -> states.filter { !it.isPaid && it.inst.due <= Calc.today() && YearMonth.from(LocalDate.ofEpochDay(it.inst.due)) == ym }.fold(BigDecimal.ZERO) { a, s -> a + s.unpaid }.toFloat() }
    val maxV = (got + owe).maxOrNull()?.coerceAtLeast(1f) ?: 1f
    Column(Modifier.card()) {
        Txt(t("กราฟรับชำระ / ยอดค้างรายเดือน", "Monthly received / overdue"), 16, true)
        Row { Txt("■ " + t("ได้รับ", "Received"), 12, false, P.green); Box(Modifier.size(12.dp)); Txt("■ " + t("ค้าง", "Overdue"), 12, false, P.orange) }
        Gap(8)
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val slot = size.width / months.size
            val bw = slot * 0.3f
            months.indices.forEach { i ->
                val x = i * slot + slot * 0.15f
                val h1 = size.height * got[i] / maxV; val h2 = size.height * owe[i] / maxV
                drawRoundRect(Color(0xFF12844A), Offset(x, size.height - h1), Size(bw, h1.coerceAtLeast(2f)), CornerRadius(6f, 6f))
                drawRoundRect(Color(0xFFEF6C00), Offset(x + bw + 6f, size.height - h2), Size(bw, h2.coerceAtLeast(2f)), CornerRadius(6f, 6f))
            }
        }
        Row(Modifier.fillMaxWidth()) { months.forEach { Txt(monthName(it.monthValue), 12, false, P.text2, Modifier.weight(1f), TextAlign.Center) } }
    }
}

// ================================================================ รายชื่อลูกหนี้
fun statusOf(v: Store.DebtorView): Pair<String, Color> {
    val today = Calc.today()
    return when {
        !v.hasLoans -> t("ยังไม่มีสัญญา", "No loan") to P.grey
        v.overdue.signum() > 0 -> t("ค้าง ${v.maxDays} วัน", "${v.maxDays}d late") to P.red
        v.allPaid -> t("จ่ายครบ", "Paid off") to P.blue
        (v.nextDue ?: Long.MAX_VALUE) - today <= 3 -> t("ใกล้ครบ", "Due soon") to P.orange
        else -> t("ปกติ", "Normal") to P.green
    }
}

@Composable
fun DebtorsScreen(pick: Boolean) {
    var q by remember { mutableStateOf("") }
    var f by remember { mutableStateOf(0) }
    var sort by remember { mutableStateOf(0) }   // 0 กำไรมากสุด 1 คงค้างมากสุด 2 ชื่อ
    val all = Store.views()
    val nOver = all.count { it.overdue.signum() > 0 }; val nPaid = all.count { it.allPaid }
    val filtered = all.filter { v ->
        (q.isBlank() || v.debtor.name.contains(q, true) || v.debtor.phone.contains(q)) &&
            when (f) { 1 -> v.overdue.signum() > 0; 2 -> v.allPaid; else -> true }
    }
    val profits = filtered.associate { it.debtor.id to it.profit }
    val list = when (sort) {
        0 -> filtered.sortedByDescending { profits[it.debtor.id] ?: Calc.ZERO }
        1 -> filtered.sortedByDescending { it.outstanding }
        else -> filtered.sortedBy { it.debtor.name }
    }
    val sumProfit = all.fold(Calc.ZERO) { a, v -> a + v.profit }
    val sumLeft = all.fold(Calc.ZERO) { a, v -> a + v.outstanding }
    Page(if (pick) t("เลือกลูกหนี้", "Pick a debtor") else t("ลูกหนี้", "Debtors"), back = pick, nav = if (pick) null else 3,
        bottom = if (pick) null else ({ TotalBar(t("รวม ${all.size} ราย", "Total ${all.size}"), t("สัญญา ", "Loans ") + all.sumOf { it.sums.size },
            t("กำไรที่ได้รวม", "Total profit"), "+฿ " + Fmt.money(sumProfit), P.green) }),
        fab = if (pick) null else ({ Nav.push(Screen.DebtorForm(null)) })) {
        Field(t("ค้นหาชื่อหรือเบอร์", "Search name or phone"), q, { q = it })
        Chips(listOf(t("ทั้งหมด (${all.size})", "All (${all.size})"), t("ค้างชำระ ($nOver)", "Overdue ($nOver)"), t("จ่ายครบ ($nPaid)", "Paid off ($nPaid)")), f) { f = it }
        if (!pick) {
            val sorts = listOf(t("เรียง: กำไรมากสุด", "Sort: profit"), t("เรียง: คงค้างมากสุด", "Sort: outstanding"), t("เรียง: ชื่อ", "Sort: name"))
            Txt(sorts[sort] + "  ›", 13, true, P.green, Modifier.clickable { sort = (sort + 1) % 3 }.padding(bottom = 8.dp))
        }
        if (list.isEmpty()) Txt(t("ยังไม่มีรายชื่อ กด + เพื่อเพิ่ม", "No debtors yet, tap + to add"), 15, false, P.text2, Modifier.padding(24.dp).fillMaxWidth(), TextAlign.Center)
        if (pick) {
            list.forEach { v ->
                val (txt, col) = statusOf(v)
                Row(Modifier.card(12.dp).clickable { Nav.replace(Screen.LoanForm(v.debtor.id)) }, verticalAlignment = Alignment.CenterVertically) {
                    Avatar(v.debtor.photo, v.debtor.name, 48); Box(Modifier.size(10.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(v.debtor.name, 16, true, maxLines = 1)
                        Txt(t("ยอดค้างชำระ: ", "Outstanding: ") + Fmt.money(v.outstanding) + (v.nextDue?.let { t(" · ครบ ", " · due ") + Fmt.date(it) } ?: ""), 12, false, P.text2, maxLines = 2)
                    }
                    Pill(txt, col)
                }
                Gap(8)
            }
        } else if (list.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)) {
                val wd = listOf(2.7f, 2.1f, 1.7f, 1.5f)
                Row(Modifier.fillMaxWidth().background(P.light).padding(horizontal = 12.dp, vertical = 13.dp)) {
                    listOf(t("ลูกหนี้", "Debtor"), t("สถานะ", "Status"), t("คงค้าง", "Left"), t("กำไร", "Profit")).forEachIndexed { i, h ->
                        Txt(h, 13, true, P.dark, Modifier.weight(wd[i]), if (i <= 1) TextAlign.Start else TextAlign.End, 1)
                    }
                }
                list.forEachIndexed { k, v ->
                    val (txt, col) = statusOf(v)
                    val c = if (v.allPaid) P.grey else col
                    Row(Modifier.fillMaxWidth().background(if (k % 2 == 1) Color(0xFFF7FAF8) else Color.White).clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }
                        .padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(shortName(v.debtor.name), 14, true, modifier = Modifier.weight(wd[0]), maxLines = 1)
                        Box(Modifier.weight(wd[1])) { Txt(txt, 11, true, c, Modifier.clip(RoundedCornerShape(10.dp)).background(c.copy(alpha = 0.13f)).padding(horizontal = 7.dp, vertical = 3.dp), maxLines = 1) }
                        Txt(Fmt.money(v.outstanding), 14, true, if (v.overdue.signum() > 0) P.red else P.text, Modifier.weight(wd[2]), TextAlign.End, 1)
                        Txt("+" + Fmt.money(profits[v.debtor.id] ?: Calc.ZERO), 14, true, P.green, Modifier.weight(wd[3]), TextAlign.End, 1)
                    }
                    if (k < list.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE1E9E4)))
                }
            }
            Gap(6)
            Txt(t("กำไร = ดอกเบี้ยที่เก็บได้แล้วจากลูกหนี้คนนี้ (ไม่รวมค่าธรรมเนียม) · กดชื่อเพื่อดูแยกตามสัญญา", "Profit = interest collected from this debtor (no fees) · tap a name for per-loan detail"), 11, false, P.text2)
        }
    }
}

// ================================================================ เพิ่ม/แก้ลูกหนี้
@Composable
fun DebtorFormScreen(id: String?) {
    val old = remember(id) { id?.let { Store.debtor(it) } }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var phone by remember { mutableStateOf(old?.phone ?: "") }
    var address by remember { mutableStateOf(old?.address ?: "") }
    var idCard by remember { mutableStateOf(old?.idCard ?: "") }
    var job by remember { mutableStateOf(old?.job ?: "") }
    var income by remember { mutableStateOf(old?.income ?: "") }
    var emergency by remember { mutableStateOf(old?.emergency ?: "") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var photo by remember { mutableStateOf(old?.photo ?: "") }
    var askDelete by remember { mutableStateOf(false) }
    val pickImage = rememberImagePicker { photo = it }
    fun save() {
        if (name.isBlank()) { toast(t("กรุณาใส่ชื่อ", "Please enter a name")); return }
        val d = Debtor(old?.id ?: Store.id(), name.trim(), phone.trim(), address.trim(), idCard.trim(), job.trim(), income.trim(), emergency.trim(), note.trim(), photo, old?.createdAt ?: System.currentTimeMillis())
        if (old != null && old.photo.isNotBlank() && old.photo != photo) Storage.deleteMedia(old.photo)
        Store.saveDebtor(d, old == null); Nav.pop()
    }
    Page(if (old == null) t("เพิ่มลูกหนี้", "Add debtor") else t("แก้ข้อมูลลูกหนี้", "Edit debtor"), right = t("บันทึก", "Save"), onRight = { save() }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(photo, name.ifBlank { "+" }, 96); Gap(6)
                PBtn(if (photo.isBlank()) t("เพิ่มรูป", "Add photo") else t("เปลี่ยนรูป", "Change photo"), { pickImage() }, outline = true)
            }
        }
        Gap(12)
        Field(t("ชื่อ–นามสกุล / บริษัท", "Name / company"), name, { name = it })
        Field(t("เบอร์โทร", "Phone"), phone, { phone = it }, KeyboardType.Phone)
        Field(t("ที่อยู่", "Address"), address, { address = it }, singleLine = false)
        Field(t("เลขบัตรประชาชน / ข้อมูลระบุตัวตน", "ID number"), idCard, { idCard = it }, KeyboardType.Number)
        Field(t("อาชีพ", "Occupation"), job, { job = it })
        Field(t("รายได้ต่อเดือน (บาท)", "Monthly income (THB)"), income, { income = it }, KeyboardType.Number)
        Field(t("ผู้ติดต่อฉุกเฉิน / ผู้ค้ำประกัน", "Emergency contact / guarantor"), emergency, { emergency = it }, singleLine = false)
        Field(t("หมายเหตุ", "Notes"), note, { note = it }, singleLine = false)
        Txt(t("เก็บในเครื่องนี้เท่านั้น ไม่ส่งออกนอกเครื่อง", "Stored on this device only"), 12, false, P.text2)
        if (old != null) {
            Gap(12); PBtn(t("ลบลูกหนี้", "Delete debtor"), { askDelete = true }, Modifier.fillMaxWidth(), P.red, outline = true)
        }
    }
    if (askDelete && old != null) Confirm(t("ลบลูกหนี้?", "Delete debtor?"), t("ลบได้เฉพาะลูกหนี้ที่ไม่มีสัญญา", "Only debtors without loans can be deleted"), t("ลบ", "Delete"),
        { askDelete = false; if (Store.deleteDebtor(old.id)) { Nav.pop(); Nav.pop() } else toast(t("ลบไม่ได้ ลูกหนี้นี้มีสัญญาอยู่", "Cannot delete: has loans")) }, { askDelete = false })
}

// ================================================================ รายละเอียดลูกหนี้
@Composable
fun DebtorDetailScreen(id: String, startTab: Int) {
    val d = Store.debtor(id)
    if (d == null) { Page(t("ไม่พบลูกหนี้", "Not found")) { Txt(t("ลูกหนี้นี้ถูกลบแล้ว", "This debtor was deleted"), 16) }; return }
    var tab by remember { mutableStateOf(startTab) }
    val v = Store.view(d)
    val ctx = LocalContext.current
    val savePdf = rememberPdfSaver()
    val (stTxt, stCol) = statusOf(v)
    Page(shortName(d.name), right = t("แก้ไข", "Edit"), onRight = { Nav.push(Screen.DebtorForm(id)) }, bottom = {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PBtn(t("บันทึกการชำระ", "Record payment"), {
                val target = v.sums.flatMap { it.states }.filter { !it.isPaid }.maxWithOrNull(compareBy<Calc.InstState>({ it.daysOverdue }, { -it.inst.due }))
                if (target == null) toast(t("ไม่มีงวดที่ค้างชำระ", "Nothing to collect")) else Nav.push(Screen.Receive(target.loan.id, target.inst.no))
            }, Modifier.weight(1f))
            PBtn(t("ปล่อยเงินใหม่", "New loan"), { Nav.push(Screen.LoanForm(d.id)) }, Modifier.weight(1f), outline = true)
        }
    }) {
        Row(Modifier.card(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(d.photo, d.name, 52); Box(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(d.phone.ifBlank { t("ไม่มีเบอร์", "No phone") }, 15, false, P.text2); Gap(4)
                SoftPill(stTxt, stCol)
            }
            if (d.phone.isNotBlank()) PBtn(t("โทร", "Call"), { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d.phone)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, outline = true)
        }
        Gap(10)
        Chips(listOf(t("สัญญา", "Loans"), t("ประวัติ", "History"), t("ข้อมูล", "Info"), t("หลักประกัน", "Collateral")), tab) { tab = it }
        when (tab) {
            0 -> DetailLoans(d, v) { l -> savePdf("invoice-${l.id}.pdf", Docs.invoice(l, d)) }
            1 -> { DetailPayments(v); Gap(10); DetailContacts(d) }
            2 -> DetailInfo(d, v)
            else -> DetailCollateral(d)
        }
    }
}

@Composable
private fun DetailInfo(d: Debtor, v: Store.DebtorView) {
    Column(Modifier.card()) {
        KV(t("ที่อยู่", "Address"), d.address.ifBlank { "-" }, bold = false)
        KV(t("อาชีพ", "Occupation"), d.job.ifBlank { "-" }, bold = false)
        KV(t("รายได้", "Income"), d.income.ifBlank { "-" }, bold = false)
        KV(t("เลขบัตร", "ID"), if (d.idCard.isBlank()) "-" else maskId(d.idCard), bold = false)
        KV(t("ผู้ติดต่อฉุกเฉิน", "Emergency"), d.emergency.ifBlank { "-" }, bold = false)
        KV(t("ความเสี่ยง", "Risk"), Fmt.riskName(v.risk), when (v.risk) { 0 -> P.green; 1 -> P.orange; else -> P.red })
        if (d.note.isNotBlank()) KV(t("หมายเหตุ", "Notes"), d.note, bold = false)
    }
    Gap(10)
    val principal = v.sums.fold(Calc.ZERO) { a, s -> a + Calc.r2(s.loan.principal) }
    val over = v.sums.flatMap { it.states }.filter { it.kind == 3 }
    Column(Modifier.card()) {
        Txt(t("ยอดค้างชำระปัจจุบัน", "Current balance"), 16, true)
        KV(t("ปล่อยทั้งหมด (ต้น)", "Principal lent"), Fmt.money(principal))
        KV(t("ยังไม่ได้รับ (ค่างวด)", "Outstanding"), Fmt.money(v.outstanding))
        KV(t("เกินกำหนด", "Overdue"), Fmt.money(v.overdue), if (v.overdue.signum() > 0) P.red else P.text)
        v.nextDue?.let { KV(t("ครบกำหนดถัดไป", "Next due"), Fmt.date(it)) }
        if (over.isNotEmpty()) Txt(t("ค้างมาแล้ว ${v.maxDays} วัน", "${v.maxDays} days overdue"), 14, true, P.red, Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun DetailPayments(v: Store.DebtorView) {
    val loanIds = v.sums.map { it.loan.id }.toSet()
    val pays = Store.payments.filter { it.loanId in loanIds }.sortedByDescending { it.at }
    Column(Modifier.card()) {
        Txt(t("ประวัติการจ่ายทุกครั้ง", "All payments"), 16, true)
        if (pays.isEmpty()) Txt(t("ยังไม่มีการชำระ", "No payments yet"), 14, false, P.text2, Modifier.padding(top = 8.dp))
        pays.forEach { p ->
            Row(Modifier.fillMaxWidth().clickable { Nav.push(Screen.Receipt(p.id)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(p.receiptNo + if (p.voided) t(" (ยกเลิก)", " (void)") else "", 14, true, if (p.voided) P.grey else P.text)
                    Txt(Fmt.dateTime(p.at) + " · " + (if (p.principalPay) t("คืนต้น", "Principal") else t("งวด ", "#") + p.instNo) + " · " + p.channel, 12, false, P.text2)
                }
                Txt(Fmt.money(p.amount), 15, true, if (p.voided) P.grey else P.green)
            }
        }
    }
    Gap(10)
    Column(Modifier.card()) {
        Txt(t("ประวัติการค้าง", "Late history"), 16, true)
        var any = false
        v.sums.forEach { s ->
            s.states.forEach { st ->
                if (st.daysOverdue > 0) { any = true; Txt(t("งวด ${st.inst.no}: ค้างอยู่ ${st.daysOverdue} วัน (ยอด ${Fmt.money(st.unpaid)})", "#${st.inst.no}: ${st.daysOverdue}d overdue (${Fmt.money(st.unpaid)})"), 14, true, P.red, Modifier.padding(top = 6.dp)) }
                Store.payments.filter { it.loanId == s.loan.id && it.instNo == st.inst.no && !it.voided }.forEach { p ->
                    val late = (Calc.dayOf(p.at) - st.inst.due).toInt()
                    if (late > 0) { any = true; Txt(t("งวด ${st.inst.no}: จ่ายช้า $late วัน", "#${st.inst.no}: paid $late days late"), 14, false, P.orange, Modifier.padding(top = 6.dp)) }
                }
            }
        }
        if (!any) Txt(t("ไม่เคยค้างชำระ", "Never late"), 14, false, P.text2, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun DetailCollateral(d: Debtor) {
    val list = Store.collaterals.filter { it.debtorId == d.id }
    if (list.isEmpty()) Txt(t("ยังไม่มีหลักประกัน", "No collateral"), 14, false, P.text2, Modifier.card())
    list.forEach { c -> CollateralRow(c) { Nav.push(Screen.CollateralForm(c.id, d.id)) }; Gap(8) }
    Gap(4); PBtn(t("เพิ่มหลักประกัน", "Add collateral"), { Nav.push(Screen.CollateralForm(null, d.id)) }, Modifier.fillMaxWidth())
}

@Composable
fun CollateralRow(c: Collateral, onClick: () -> Unit) {
    Row(Modifier.card(12.dp).clickable { onClick() }, verticalAlignment = Alignment.CenterVertically) {
        if (c.photos.isNotEmpty()) Thumb(c.photos.first(), 56) else Thumb("", 56)
        Box(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Txt("${Fmt.collType(c.type)} ${c.desc}".trim(), 15, true, maxLines = 2)
            Txt(c.regNo + " · " + t("ประเมิน ", "valued ") + Fmt.money(c.value), 12, false, P.text2, maxLines = 2)
        }
        Pill(Fmt.collStatus(c.status), if (c.status == "held") P.green else P.grey)
    }
}

@Composable
private fun DetailLoans(d: Debtor, v: Store.DebtorView, onInvoice: (Loan) -> Unit) {
    val pays = Store.payments.toList()
    var showMonths by remember { mutableStateOf(false) }
    if (v.sums.isEmpty()) { Txt(t("ยังไม่มีสัญญา กด \"ปล่อยเงินใหม่\" ด้านล่าง", "No loans yet. Tap \"New loan\" below."), 14, false, P.text2, Modifier.card()); return }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(P.light).padding(16.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Txt(t("กำไรที่ได้จากคนนี้", "Profit from this debtor"), 13, false, P.dark)
            Txt("+฿ " + Fmt.money(v.profit), 26, true, P.green)
        }
        Txt("${v.sums.size} " + t("สัญญา", "loans"), 13, false, P.text2)
    }
    Gap(10)
    v.sums.sortedBy { it.loan.startDay }.forEachIndexed { i, s ->
        val prof = Calc.profitOfLoan(s.loan, pays)
        val paidN = s.states.count { it.isPaid }
        val (st, sc) = when { s.closed -> t("จ่ายครบ", "Paid off") to P.grey; s.maxDaysOverdue > 0 -> t("เกิน ${s.maxDaysOverdue} วัน", "${s.maxDaysOverdue}d late") to P.red
            s.states.any { it.kind == 2 } -> t("ครบวันนี้", "Due today") to P.blue; else -> t("ปกติ", "Normal") to P.green }
        Column(Modifier.card(16.dp).clickable { Nav.push(Screen.Schedule(s.loan.id)) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(t("สัญญาที่ ${i + 1}", "Loan ${i + 1}"), 17, true, modifier = Modifier.weight(1f)); SoftPill(st, sc)
            }
            Gap(4)
            Txt(Fmt.methodOf(s.loan) + " · " + Fmt.monthRate(s.loan) + " · " + t("ต้น ", "principal ") + Fmt.money(s.loan.principal), 12, false, P.text2)
            Gap(10)
            val prinFrac = if (s.loan.principal.signum() > 0) (Calc.r2(s.loan.principal) - s.principalOutstanding).toFloat() / Calc.r2(s.loan.principal).toFloat() else 0f
            ProgressBar(if (s.loan.openEnded) prinFrac else if (s.states.isEmpty()) 0f else paidN.toFloat() / s.states.size, if (s.closed) P.grey else P.green)
            Gap(10)
            Row {
                if (s.loan.openEnded) Txt(t("ไม่กำหนดงวด · จ่ายดอกแล้ว $paidN งวด · ต้นคงเหลือ ", "Open-ended · $paidN paid · principal left ") + Fmt.money(s.principalOutstanding), 13, false, P.text, Modifier.weight(1f))
                else Txt(t("ได้รับ ", "Received ") + Fmt.money(s.received) + " / " + Fmt.money(s.total) + "  ($paidN/${s.states.size})", 13, false, P.text, Modifier.weight(1f))
                Txt(t("กำไร +", "Profit +") + Fmt.money(prof), 14, true, P.green)
            }
            if (!s.closed) Txt(t("ออกใบแจ้งหนี้ (PDF)", "Invoice (PDF)"), 13, true, P.green, Modifier.padding(top = 8.dp).clickable { onInvoice(s.loan) })
        }
        Gap(8)
    }
    val events = v.sums.flatMap { Calc.profitEvents(it.loan, pays) }
    if (events.isNotEmpty()) {
        Txt(if (showMonths) t("ซ่อนกำไรรายเดือน", "Hide profit by month") else t("ดูกำไรรายเดือน ›", "Profit by month ›"), 14, true, P.green,
            Modifier.fillMaxWidth().clickable { showMonths = !showMonths }.padding(vertical = 8.dp), TextAlign.Center)
        if (showMonths) Column(Modifier.card()) {
            events.groupBy { java.time.YearMonth.from(LocalDate.ofEpochDay(it.day)) }.toSortedMap(compareByDescending<java.time.YearMonth> { it }).forEach { (m, list) ->
                Row(Modifier.padding(vertical = 5.dp)) {
                    Txt(monthName(m.monthValue) + " " + (if (App.prefs.lang.value == "en") m.year else m.year + 543), 14, false, P.text2, Modifier.weight(1f))
                    Txt("+" + Fmt.money(list.fold(Calc.ZERO) { a, e -> a + e.amount }), 14, true, P.green)
                }
            }
        }
    }
}

@Composable
private fun DetailContacts(d: Debtor) {
    var kind by remember { mutableStateOf(0) }
    var text by remember { mutableStateOf("") }
    val kinds = listOf(t("โทร", "Call"), "LINE", t("พบตัว", "Visit"), t("อื่นๆ", "Other"))
    Column(Modifier.card()) {
        Txt(t("บันทึกการติดต่อ", "Log a contact"), 16, true); Gap(8)
        Chips(kinds, kind) { kind = it }
        Field(t("รายละเอียด", "Details"), text, { text = it }, singleLine = false)
        PBtn(t("บันทึก", "Save"), {
            if (text.isBlank()) toast(t("ใส่รายละเอียด", "Enter details")) else { Store.addContact(ContactLog(Store.id(), d.id, System.currentTimeMillis(), kinds[kind], text.trim())); text = "" }
        }, Modifier.fillMaxWidth())
    }
    Gap(10)
    val logs = Store.contacts.filter { it.debtorId == d.id }.sortedByDescending { it.at }
    if (logs.isNotEmpty()) Column(Modifier.card()) {
        logs.forEach { c -> Column(Modifier.padding(vertical = 6.dp)) { Txt(Fmt.dateTime(c.at) + " · " + c.kind, 12, true, P.text2); Txt(c.note, 14) } }
    }
}
