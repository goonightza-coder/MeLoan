package com.meloan.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.time.LocalDate

// ================================================================ รายงาน
private class ContractRow(val sum: Calc.LoanSummary, val debtor: Debtor, val name: String)

@Composable
fun ReportsScreen() {
    var r by remember { mutableStateOf(1) }
    val today = LocalDate.now()
    var cFrom by remember { mutableStateOf(today.withDayOfMonth(1).toEpochDay()) }
    var cTo by remember { mutableStateOf(today.toEpochDay()) }
    var dlg by remember { mutableStateOf(false) }
    val loans = Store.loans.toList(); val pays = Store.payments.toList()
    val firstDay = loans.minOfOrNull { it.startDay } ?: today.toEpochDay()
    val (from, to) = when (r) {
        0 -> today.toEpochDay() to today.toEpochDay()
        1 -> today.withDayOfMonth(1).toEpochDay() to today.toEpochDay()
        2 -> today.withDayOfYear(1).toEpochDay() to today.toEpochDay()
        3 -> firstDay to today.toEpochDay()
        else -> cFrom to cTo
    }
    val gotRange = pays.filter { !it.voided && Calc.dayOf(it.at) in from..to }.fold(Calc.ZERO) { a, p -> a + p.amount }
    // สัญญาที่ยังเปิดอยู่ในช่วงที่เลือก = เริ่มก่อนสิ้นช่วง และ (ยังไม่ปิด หรือปิดหลังต้นช่วง) ; "ทั้งหมด" แสดงทุกสัญญา
    fun lastDay(l: Loan): Long = pays.filter { it.loanId == l.id && !it.voided }.maxOfOrNull { Calc.dayOf(it.at) } ?: l.startDay
    val sums = loans.map { Calc.summary(it, pays) }.filter { s -> s.loan.startDay <= to && (r == 3 || !s.closed || lastDay(s.loan) >= from) }
    val rows = ArrayList<ContractRow>()
    sums.groupBy { it.loan.debtorId }.entries.sortedByDescending { e -> e.value.fold(Calc.ZERO) { a, s -> a + s.outstanding } }.forEach { (id, list) ->
        val d = Store.debtor(id) ?: return@forEach
        val all = loans.filter { it.debtorId == id }.sortedBy { it.startDay }
        list.sortedBy { it.loan.startDay }.forEach { s ->
            rows.add(ContractRow(s, d, shortName(d.name) + if (all.size > 1) " (${all.indexOfFirst { it.id == s.loan.id } + 1})" else ""))
        }
    }
    val sumPrin = sums.fold(Calc.ZERO) { a, s -> a + Calc.r2(s.loan.principal) }
    val sumLeft = sums.fold(Calc.ZERO) { a, s -> a + s.outstanding }
    val sumPrinLeft = sums.fold(Calc.ZERO) { a, s -> a + s.principalOutstanding }
    val sumOver = sums.fold(Calc.ZERO) { a, s -> a + s.overdueAmount }
    val openN = sums.count { it.loan.openEnded }
    // กำไรสุทธิของช่วง = ดอกเบี้ยที่เก็บได้ในช่วง - รายจ่ายในช่วง
    val exps = Store.expenses.toList()
    val interestGot = loans.flatMap { Calc.profitEvents(it, pays) }.filter { it.day in from..to }.fold(Calc.ZERO) { a, e -> a + e.amount }
    val spent = Calc.expenseSum(exps.filter { Calc.dayOf(it.at) in from..to })
    val net = interestGot - spent
    val mNow = java.time.YearMonth.from(today)
    val months = (5 downTo 0).map { mNow.minusMonths(it.toLong()) }
    val inM = months.map { m -> pays.filter { !it.voided && java.time.YearMonth.from(LocalDate.ofEpochDay(Calc.dayOf(it.at))) == m }.fold(Calc.ZERO) { a, p -> a + p.amount } }
    val outM = months.map { Calc.expenseSum(Calc.expensesOfMonth(exps, it)) }
    val ctx = LocalContext.current
    fun signedB(v: BigDecimal) = (if (v.signum() < 0) "-฿" else "฿") + Fmt.money(v.abs())
    Page(t("รายงาน", "Reports"), bottom = {
        Column(Modifier.fillMaxWidth().background(P.bg)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            EBtn(t("ส่งรายงานเป็นรูป", "Send as image"), {
                shareImage(ctx, "report.png", Docs.receiptImage(Fmt.date(from) + " – " + Fmt.date(to), listOf(
                    t("รับเงินเข้า", "Received") to "฿ " + Fmt.money(gotRange), t("ดอกเบี้ยที่ได้", "Interest earned") to "฿ " + Fmt.money(interestGot), t("รายจ่าย", "Expenses") to "฿ " + Fmt.money(spent)),
                    signedB(net), listOf(t("เงินต้นที่ปล่อยอยู่", "Principal out") to "฿ " + Fmt.money(sumPrinLeft), t("คงค้างทั้งหมด", "Outstanding") to "฿ " + Fmt.money(sumLeft), t("เกินกำหนด", "Overdue") to "฿ " + Fmt.money(sumOver)),
                    t("รายงาน", "Report"), t("กำไรสุทธิ", "Net profit")))
            }, Modifier.fillMaxWidth(), kind = 2)
        }
        TotalBar(t("รวม ${rows.size} สัญญา · ${rows.map { it.debtor.id }.toSet().size} ราย", "${rows.size} loans · ${rows.map { it.debtor.id }.toSet().size} debtors"),
            t("ต้นที่ปล่อย ", "Lent ") + Fmt.money(sumPrin) + if (openN > 0) t(" · ต่อเนื่อง $openN", " · open-ended $openN") else "",
            t("ต้นคงเหลือ", "Principal left"), "฿ " + Fmt.money(sumPrinLeft))
        }
    }) {
        Chips(listOf(t("วันนี้", "Today"), t("เดือนนี้", "This month"), t("ปีนี้", "This year"), t("ทั้งหมด", "All time"), t("เลือกช่วง", "Custom")), r) { if (it == 4) dlg = true else r = it }
        Txt(Fmt.date(from) + " – " + Fmt.date(to), 12, false, P.text2); Gap(6)
        // สรุป: รับเงินช่วงนี้ตัวใหญ่ แถวล่างคงค้าง / เกินกำหนด
        val overN = sums.count { it.maxDaysOverdue > 0 && !it.closed }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).soft(18.dp).padding(12.dp)) {
                Txt(t("รับเงินเข้า", "Received"), 12, false, P.text2, maxLines = 1); FitTxt("฿" + Fmt.money(gotRange), 20, true, P.green)
                Txt(t("ทั้งต้นและดอก", "principal + interest"), 11, false, P.text2, maxLines = 1)
            }
            Column(Modifier.weight(1f).soft(18.dp).padding(12.dp)) {
                Txt(t("กำไรสุทธิ", "Net profit"), 12, false, P.text2, maxLines = 1); FitTxt(signedB(net), 20, true, if (net.signum() < 0) P.red else P.blue)
                Txt(t("ดอกที่ได้ − รายจ่าย", "interest − expenses"), 11, false, P.text2, maxLines = 1)
            }
        }
        Gap(12)
        Column(Modifier.fillMaxWidth().soft(18.dp).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(t("6 เดือนล่าสุด", "Last 6 months"), 14, true, P.text, Modifier.weight(1f), maxLines = 1)
                Box(Modifier.size(9.dp).background(P.green)); Txt(t(" รับเงิน   ", " in   "), 11, false, P.text2); Box(Modifier.size(9.dp).background(P.orange)); Txt(t(" รายจ่าย", " out"), 11, false, P.text2)
            }
            Gap(10)
            val mx = (inM + outM).maxOf { it }.toFloat().coerceAtLeast(1f)
            Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                val g = size.width / 6f; val bw = g * 0.26f
                for (i in 0 until 6) {
                    val x = g * i + g / 2
                    val h1 = (size.height * inM[i].toFloat() / mx).coerceAtLeast(3f); val h2 = (size.height * outM[i].toFloat() / mx).coerceAtLeast(3f)
                    val r0 = androidx.compose.ui.geometry.CornerRadius(bw / 4, bw / 4)
                    drawRoundRect(if (i == 5) P.green else Color(0xFF9FE3BF), Offset(x - bw - 2f, size.height - h1), Size(bw, h1), r0)
                    drawRoundRect(if (i == 5) P.orange else Color(0xFFFFD3A8), Offset(x + 2f, size.height - h2), Size(bw, h2), r0)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) { months.forEach { Txt(monthName(it.monthValue), 11, false, P.text2, Modifier.weight(1f), TextAlign.Center, 1) } }
        }
        Gap(12)
        Column(Modifier.fillMaxWidth().soft(18.dp).padding(horizontal = 14.dp, vertical = 8.dp)) {
            listOf(Triple(t("ดอกเบี้ยที่ได้", "Interest earned"), "฿" + Fmt.money(interestGot), P.green), Triple(t("รายจ่าย", "Expenses"), "฿" + Fmt.money(spent), P.orange),
                Triple(t("คงค้างทั้งหมด", "Outstanding"), "฿" + Fmt.money(sumLeft), P.text), Triple(t("เกินกำหนด · $overN สัญญา", "Overdue · $overN"), "฿" + Fmt.money(sumOver), P.red)).forEach { (k, x, c) ->
                Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { Txt(k, 13, false, P.text2, Modifier.weight(1f), maxLines = 1); Txt(x, 14, true, c, maxLines = 1) }
            }
        }
        Gap(12)
    }
    if (dlg) {
        var dFrom by remember { mutableStateOf(cFrom) }
        var dTo by remember { mutableStateOf(cTo) }
        AlertDialog(onDismissRequest = { dlg = false }, title = { Text(t("เลือกช่วงเวลา", "Select range")) },
            text = {
                Column {
                    DateField(t("จากวันที่", "From"), dFrom, { dFrom = it })
                    DateField(t("ถึงวันที่", "To"), dTo, { dTo = it })
                    Txt(if (dTo >= dFrom) t("รวม ${dTo - dFrom + 1} วัน", "${dTo - dFrom + 1} days") else t("วันที่เริ่มต้องไม่เกินวันที่สิ้นสุด", "Start must not be after end"), 12, false, if (dTo >= dFrom) P.text2 else P.red)
                }
            },
            confirmButton = { TextButton(onClick = { if (dTo >= dFrom) { cFrom = dFrom; cTo = dTo; r = 4; dlg = false } else toast(t("ช่วงวันที่ไม่ถูกต้อง", "Invalid range")) }) { Text(t("ตกลง", "OK")) } },
            dismissButton = { TextButton(onClick = { dlg = false }) { Text(t("ยกเลิก", "Cancel")) } })
    }
}


@Composable
private fun SumCol(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(label, 12, false, P.text2, maxLines = 1); Gap(4); FitTxt(value, 16, true, color)
    }
}

@Composable
fun ReportTile(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(10.dp)) {
        Txt(label, 11, true, color, maxLines = 1); Gap(4); FitTxt(value, 13, true)
    }
}

// ================================================================ ตั้งค่า
@Composable
private fun PinField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = { onChange(it.take(64)) }, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
}

@Composable
private fun PinDialog(onClose: () -> Unit) {
    var cur by remember { mutableStateOf("") }; var n1 by remember { mutableStateOf("") }; var n2 by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onClose,
        title = { Text(t("เปลี่ยนรหัสผ่าน", "Change password")) },
        text = {
            Column {
                PinField(t("รหัสผ่านปัจจุบัน", "Current password"), cur) { cur = it }
                PinField(t("รหัสผ่านใหม่ (อย่างน้อย $MIN_PASSWORD ตัว)", "New password (min $MIN_PASSWORD)"), n1) { n1 = it }
                PinField(t("ยืนยันรหัสผ่านใหม่", "Confirm new password"), n2) { n2 = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    !App.prefs.checkPin(cur) -> toast(t("รหัสผ่านปัจจุบันไม่ถูกต้อง", "Current password is wrong"))
                    n1.length < MIN_PASSWORD -> toast(t("รหัสผ่านต้องมีอย่างน้อย $MIN_PASSWORD ตัว", "At least $MIN_PASSWORD characters"))
                    n1 != n2 -> toast(t("รหัสผ่านไม่ตรงกัน", "Passwords do not match"))
                    else -> { App.prefs.setPin(n1); Store.log("set", "edit", "เปลี่ยนรหัสผ่าน"); toast(t("บันทึกรหัสผ่านแล้ว", "Password saved")); onClose() }
                }
            }) { Text(t("ตกลง", "OK")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(t("ยกเลิก", "Cancel")) } })
}

@Composable
private fun SRow(label: String, value: String = "", onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable(enabled = onClick != null) { onClick?.invoke() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, 15, false, P.text, Modifier.weight(1f)); Txt(value, 14, true, if (onClick != null) P.green else P.text2)
    }
}

@Composable
fun SettingsScreen() {
    val last = App.prefs.lastBackup.value
    val oldBackup = Cloud.isOwner && System.currentTimeMillis() - last > 30L * 86_400_000L
    Page(t("อื่นๆ", "More"), back = false, nav = 3) {
        if (oldBackup) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF1E0)).clickable { Nav.push(Screen.StorageScreen) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(if (last == 0L) t("ยังไม่เคยสำรองข้อมูลเก็บไว้เอง", "No backup file yet") else t("ไม่ได้สำรองข้อมูลมาเกิน 30 วัน", "Last backup over 30 days ago"), 14, true, P.orange, Modifier.weight(1f)); Txt(t("สำรอง ›", "Back up ›"), 14, true, P.orange)
            }
            Gap(12)
        }
        MoreGroup(t("ดูสรุป", "Summaries")) {
            MoreRow("list", 0xFF4FC3F7, 0xFF1E88E5, t("รายงาน", "Reports"), t("รับ จ่าย กำไร แต่ละเดือน", "In, out and profit"), true) { Nav.push(Screen.Reports) }
            MoreRow("diamond", 0xFF2DD4C4, 0xFF0E9AA8, t("หลักประกัน", "Collateral"), t("ของที่ถือไว้ทั้งหมด", "Everything held")) { Nav.push(Screen.Collaterals) }
        }
        MoreGroup(t("ตั้งค่า", "Settings")) {
            MoreRow(App.prefs.ownerName.value.take(1).ifBlank { "M" }, 0xFF9B6BFF, 0xFF6A3FE0, t("บัญชีของฉัน", "My account"), t("ชื่อ บริษัท การซิงค์ ออกจากระบบ", "Name, company, sync, sign out"), true) { Nav.push(Screen.SyncInfo) }
            if (Cloud.isOwner) MoreRow("edit", 0xFF9B6BFF, 0xFF6A3FE0, t("ผู้ใช้และสิทธิ์", "Users & access"), t("ใครใช้แอปได้บ้าง", "Who can use the app")) { Nav.push(Screen.Users) }
            MoreRow("%", 0xFF2FD18A, 0xFF0E9A55, t("ตั้งค่าแอป", "App settings"), t("ล็อกแอป แจ้งเตือน ดอกเบี้ยตั้งต้น ภาษา", "Lock, alerts, loan defaults, language")) { Nav.push(Screen.LoanDefaults) }
        }
        MoreGroup(t("ดูแลข้อมูล", "Data")) {
            MoreRow("check", 0xFF5FA2FF, 0xFF1E6BE6, t("สำรองข้อมูลและพื้นที่เก็บ", "Backup & storage"), if (!Cloud.isOwner) t("รูปถ่ายและข้อมูลในเครื่อง", "Photos and local data") else if (last > 0) t("สำรองล่าสุด ", "Last backup ") + Fmt.dateTime(last) else t("ยังไม่เคยสำรอง", "Never backed up"), true) { Nav.push(Screen.StorageScreen) }
            if (Cloud.canManage) MoreRow("minus", 0xFFB0BCCF, 0xFF7D8BA3, t("ถังขยะ", "Trash"), "${Store.trash.size} " + t("รายการ กู้คืนได้", "items, restorable")) { Nav.push(Screen.Trash) }
            if (Cloud.isOwner) MoreRow("list", 0xFF8FA6C8, 0xFF5E7CA8, t("ประวัติการแก้ไข", "Audit log"), t("ใครแก้อะไร เมื่อไร", "Who changed what")) { Nav.push(Screen.AuditLog) }
            if (Cloud.canManage && Store.hasDemo()) MoreRow("?", 0xFFB0BCCF, 0xFF7D8BA3, t("ข้อมูลสมมุติเพื่อทดลอง", "Demo data"), t("มีอยู่", "Present")) { Nav.push(Screen.DemoData) }
            MoreRow("?", 0xFFB0BCCF, 0xFF7D8BA3, t("แก้ปัญหา", "Diagnostics"), t("ใช้เมื่อแอปทำงานผิดปกติ", "When something goes wrong")) { Nav.push(Screen.Diagnostics) }
        }
        Txt("MeLoan " + BuildConfig.VERSION_NAME, 13, false, P.text2, Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), TextAlign.Center)
    }
}

@Composable
private fun MoreGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Txt(title, 13, true, P.text2, Modifier.padding(start = 4.dp, bottom = 6.dp))
    Column(Modifier.fillMaxWidth().soft(22.dp), content = content)
    Gap(12)
}

@Composable
private fun MoreRow(glyph: String, a: Long, b: Long, title: String, sub: String, first: Boolean = false, onClick: () -> Unit) {
    if (!first) Box(Modifier.fillMaxWidth().padding(start = 66.dp, end = 16.dp).height(1.dp).background(Color(0xFFEEF2F8)))
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(glyph, a, b, 38); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Txt(title, 15, true, maxLines = 1); Txt(sub, 12, false, P.text2, maxLines = 1) }
        Txt("›", 22, true, Color(0xFFB4C0D4))
    }
}

@Composable
fun ProfileScreen() {
    var company by remember { mutableStateOf(App.prefs.company.value) }
    var owner by remember { mutableStateOf(App.prefs.ownerName.value) }
    Page(t("ชื่อผู้ใช้และบริษัท", "Username & company"), bottom = {
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            PBtn(t("บันทึก", "Save"), {
                val ch = Audit.diff(Triple("ชื่อผู้ใช้", App.prefs.ownerName.value, owner.trim().ifBlank { "เจ้าของ" }), Triple("ชื่อบริษัท", App.prefs.company.value, company.trim()))
                Store.logSetting("ตั้งค่า · ชื่อผู้ใช้และบริษัท", ch)
                App.prefs.setCompany(company.trim(), owner.trim().ifBlank { "เจ้าของ" }); Cloud.rename(owner.trim()); Sync.settingsChanged(); toast(t("บันทึกแล้ว", "Saved")); Nav.pop()
            }, Modifier.fillMaxWidth())
        }
    }) {
        Column(Modifier.card()) {
            Field(t("ชื่อผู้ใช้ (แสดงในใบเสร็จและประวัติการแก้ไข)", "Username (on receipts and audit log)"), owner, { owner = it })
            Field(t("ชื่อบริษัท (แสดงบน PDF ใช้ร่วมกันทุกเครื่อง)", "Company name (on PDFs, shared by all devices)"), company, { company = it })
        }
    }
}

@Composable
fun LoanDefaultsScreen() {
    var rate by remember { mutableStateOf(App.prefs.defaultRate.value) }
    var dPeriods by remember { mutableStateOf(App.prefs.defaultPeriods.value) }
    var dFreq by remember { mutableStateOf(App.prefs.defaultFreq.value) }
    var dMethod by remember { mutableStateOf(App.prefs.defaultMethod.value) }
    var dUp by remember { mutableStateOf(App.prefs.defaultUpfront.value) }
    val hours = listOf(7, 8, 9, 10, 12, 18)
    Page(t("ตั้งค่าแอป", "App settings"), bottom = {
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            PBtn(t("บันทึกค่าเริ่มต้นสัญญา", "Save loan defaults"), {
                if (rate.toBigDecimalOrNull() == null || (dPeriods.toIntOrNull() ?: 0) !in 1..360) toast(t("ตัวเลขไม่ถูกต้อง", "Invalid number"))
                else {
                    val pf = App.prefs; val fq = { f: Int -> Fmt.perPeriod(f) }
                    Store.logSetting("ตั้งค่า · ค่าตั้งต้นสัญญา", Audit.diff(Triple("ดอกเบี้ย", pf.defaultRate.value + "%", rate.trim() + "%"), Triple("จำนวนงวด", pf.defaultPeriods.value, dPeriods),
                        Triple("ความถี่", fq(pf.defaultFreq.value), fq(dFreq)), Triple("รูปแบบ", Fmt.method(pf.defaultMethod.value), Fmt.method(dMethod)),
                        Triple("หักดอกงวดแรก", if (pf.defaultUpfront.value) "ใช่" else "ไม่", if (dUp) "ใช่" else "ไม่")))
                    pf.setDefaults(rate.trim(), "0"); pf.setLoanDefaults(dPeriods, dFreq, dMethod, dUp); Sync.settingsChanged(); toast(t("บันทึกแล้ว", "Saved")); Nav.pop()
                }
            }, Modifier.fillMaxWidth())
        }
    }) {
        val lctx = LocalContext.current
        Row(Modifier.card(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(t("ล็อกแอป", "App lock"), 15, true)
                Txt(if (Security.available(lctx)) t("สแกนนิ้ว ใบหน้า หรือ PIN ของเครื่อง ล็อกเองเมื่อออกไปเกิน 1 นาที", "Fingerprint, face or phone PIN. Locks after 1 minute away.") else t("เครื่องนี้ยังไม่ได้ตั้งลายนิ้วมือหรือ PIN ตั้งที่การตั้งค่าของโทรศัพท์ก่อน", "Set a fingerprint or PIN in phone settings first."), 12, false, P.text2)
            }
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.Switch(checked = App.prefs.appLock.value, onCheckedChange = { App.prefs.setAppLock(it) }, colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = P.primary))
        }
        Gap(10)
        Column(Modifier.card(14.dp)) {
            Txt(t("ภาษา", "Language"), 15, true); Gap(6)
            SegTabs(listOf("ไทย", "English"), if (App.prefs.lang.value == "en") 1 else 0) { App.prefs.setLang(if (it == 1) "en" else "th") }
        }
        Gap(10)
        SecHead(t("ค่าเริ่มต้นตอนปล่อยกู้", "Defaults for new loans"))
        Column(Modifier.card()) {
            Field(t("ดอกเบี้ยตั้งต้น (% ต่อเดือน)", "Default rate (% per month)"), rate, { rate = it }, KeyboardType.Decimal)
            Field(t("จำนวนงวดตั้งต้น", "Default installments"), dPeriods, { dPeriods = it.filter { c -> c.isDigit() } }, KeyboardType.Number)
            Txt(t("ความถี่", "Frequency"), 13, false, P.text2)
            Chips(listOf(t("รายเดือน", "Monthly"), t("รายสัปดาห์", "Weekly"), t("รายวัน", "Daily")), dFreq) { dFreq = it }
            Txt(t("รูปแบบดอกเบี้ย", "Interest type"), 13, false, P.text2)
            Chips(methodOrder.map { Fmt.method(it) }, methodOrder.indexOf(dMethod)) { dMethod = methodOrder[it] }
        }
        Gap(10)
        Column(Modifier.card()) {
            Txt(t("เวลาแจ้งเตือนประจำวัน", "Daily alert time"), 13, false, P.text2)
            Chips(hours.map { "%02d:00".format(it) }, hours.indexOf(App.prefs.notifyHour.value).coerceAtLeast(0)) { val o = App.prefs.notifyHour.value; App.prefs.setNotifyHour(hours[it]); Store.logSetting("ตั้งค่า · เวลาแจ้งเตือน", Audit.diff(Triple("เวลา", "%02d:00".format(o), "%02d:00".format(hours[it])))) }
        }
    }
}

@Composable
fun DemoDataScreen() {
    Page(t("ข้อมูลสมมุติ", "Demo data")) { DemoSection() }
}

// ================================================================ จัดการพื้นที่
@Composable
fun StorageScreen() {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    var askOrphans by remember { mutableStateOf(false) }
    val sz = remember(tick) { Storage.sizes(ctx) }
    val orphans = remember(tick) { Storage.orphans() }
    val missing = remember(tick) { Storage.missingCount() }
    var mergeText by remember { mutableStateOf<String?>(null) }
    val saver = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { (ctx.contentResolver.openOutputStream(uri) ?: throw java.io.IOException("open")).use { it.write(Store.backupText().toByteArray()) } }
            .onSuccess { App.prefs.setLastBackup(System.currentTimeMillis()); toast(t("สำรองข้อมูลแล้ว", "Backup saved")) }.onFailure { CrashLog.record(it); toast(t("สำรองไม่สำเร็จ", "Backup failed")) }
    }
    val opener = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { (ctx.contentResolver.openInputStream(uri) ?: throw java.io.IOException("open")).use { it.readBytes().toString(Charsets.UTF_8) } }
            .onSuccess { x -> when (val n = Store.mergeBackup(x, false)) { null -> toast(t("ไฟล์นี้ไม่ใช่ไฟล์สำรองของ MeLoan", "Not a MeLoan backup")); 0 -> toast(t("ข้อมูลครบอยู่แล้ว ไม่มีอะไรต้องกู้", "Nothing missing")); else -> mergeText = x } }
            .onFailure { toast(t("เปิดไฟล์ไม่ได้", "Could not open the file")) }
    }
    Page(t("สำรองข้อมูลและพื้นที่เก็บ", "Backup & storage")) {
        if (Cloud.isOwner) {
            Column(Modifier.card(16.dp)) {
                Txt(t("สำรองข้อมูลเก็บไว้เอง", "Your own backup"), 16, true)
                Txt(if (App.prefs.lastBackup.value > 0) t("ล่าสุด ", "Last ") + Fmt.dateTime(App.prefs.lastBackup.value) else t("ยังไม่เคยสำรอง", "Never"), 13, true, P.text2)
                Txt(t("ไฟล์มีข้อมูลลูกหนี้ทั้งหมด (ไม่รวมรูป) และไม่ได้ใส่รหัส เก็บในที่ปลอดภัย อย่าส่งต่อ", "Contains all debtor data (no photos) and is not encrypted. Keep it safe."), 12, false, P.orange); Gap(10)
                EBtn(t("สำรองเป็นไฟล์", "Save backup file"), { saver.launch("MeLoan-" + LocalDate.now() + ".json") }, Modifier.fillMaxWidth(), kind = 1)
                Gap(8); EBtn(t("กู้จากไฟล์สำรอง", "Restore from file"), { opener.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), kind = 3)
            }
            Gap(10)
        }
        Column(Modifier.fillMaxWidth().soft(24.dp, Color.Transparent).background(P.hero).padding(18.dp)) {
            Txt(t("พื้นที่ที่แอปใช้", "App storage"), 14, false, Color(0xFFD8EBFF)); Txt(Storage.fmtSize(sz.total), 30, true, Color.White)
        }
        Gap(10)
        Column(Modifier.card()) {
            KV(t("ฐานข้อมูลลูกหนี้/สัญญา", "Data files"), Storage.fmtSize(sz.data))
            KV(t("รูปและเอกสารแนบ", "Photos"), Storage.fmtSize(sz.media))
            KV(t("ไฟล์สำรองอัตโนมัติ (.bak)", "Auto backups (.bak)"), Storage.fmtSize(sz.backup))
            KV(t("แคช (ล้างได้)", "Cache (clearable)"), Storage.fmtSize(sz.cache))
        }
        Gap(10)
        Column(Modifier.card()) {
            Txt(t("ตรวจไฟล์จริงเทียบรายการ", "Files vs records"), 15, true)
            Txt(t("รูปที่รายการอ้างถึง: ${Storage.referenced().size} · ไฟล์ที่หายไป: $missing · ไฟล์ที่ไม่มีรายการอ้างถึง: ${orphans.size}", "Referenced: ${Storage.referenced().size} · missing: $missing · unreferenced: ${orphans.size}"), 13, false, if (missing > 0) P.red else P.text2)
            if (orphans.isNotEmpty() && Cloud.canManage) { Gap(8); PBtn(t("ดูและลบไฟล์ที่ไม่ได้ใช้ (${orphans.size})", "Review unreferenced files (${orphans.size})"), { askOrphans = true }, Modifier.fillMaxWidth(), P.orange, outline = true) }
        }
        Gap(10)
        PBtn(t("ล้างแคช (ไม่แตะข้อมูลลูกหนี้)", "Clear cache (keeps debtor data)"), { val n = Storage.clearCache(ctx); toast(t("ล้างแล้ว ", "Cleared ") + Storage.fmtSize(n)); tick++ }, Modifier.fillMaxWidth(), outline = true)
        Gap(8)
        PBtn(t("ตรวจใหม่", "Rescan"), { tick++ }, Modifier.fillMaxWidth())
        Gap(10)
        Txt(t("ห้ามกด \"ล้างข้อมูล\" ของแอปในการตั้งค่าระบบ เพราะจะลบข้อมูลลูกหนี้ทั้งหมด", "Never use \"Clear data\" in system settings: it deletes all debtor data"), 12, true, P.red)
    }
    mergeText?.let { x ->
        val n = Store.mergeBackup(x, false) ?: 0
        Confirm(t("กู้ข้อมูลจากไฟล์?", "Restore from file?"), t("พบ $n รายการที่ไม่มีในแอปตอนนี้ จะเติมเฉพาะรายการที่ขาด ไม่เขียนทับของเดิม รายการที่เคยลบไปแล้วอาจกลับมาด้วย", "$n missing items will be added. Existing items are not changed. Items you deleted may come back."),
            t("เติมข้อมูล", "Add"), { mergeText = null; Store.mergeBackup(x, true); toast(t("เติม $n รายการแล้ว", "$n items added")) }, { mergeText = null })
    }
    if (askOrphans) Confirm(t("ลบไฟล์ที่ไม่มีรายการอ้างถึง?", "Delete unreferenced files?"),
        t("พบ ${orphans.size} ไฟล์ (${Storage.fmtSize(orphans.sumOf { it.length() })}) เป็นรูปที่ไม่มีลูกหนี้หรือหลักประกันใดใช้อยู่ ลบแล้วกู้คืนไม่ได้", "${orphans.size} files not used by any record. This cannot be undone."),
        t("ลบ", "Delete"), { val n = orphans.size; val sz = orphans.sumOf { it.length() }; orphans.forEach { runCatching { it.delete() } }
            Store.log("set", "del", "ล้างไฟล์รูปที่ไม่ได้ใช้", listOf(AuditDetail("จำนวน", "$n ไฟล์ · " + Storage.fmtSize(sz)))); askOrphans = false; tick++ }, { askOrphans = false })
}

// ================================================================ ประวัติการแก้ไข / วินิจฉัย
@Composable
fun DiagnosticsScreen() {
    val ctx = LocalContext.current
    val text = remember { Diag.fullReport() }
    Page(t("รายงานวินิจฉัย", "Diagnostics")) {
        Txt(t("ไม่มีชื่อลูกหนี้ เบอร์ เลขบัตร หรือยอดเงินในรายงานนี้ มีแต่จำนวนและสถานะของแอป กดคัดลอกแล้วส่งให้ผู้พัฒนาเอง", "No debtor names, phones, IDs or amounts. Copy and send it to the developer yourself."), 13, false, P.text2); Gap(8)
        PBtn(t("คัดลอกรายงาน", "Copy report"), { copyText(ctx, "MeLoan diag", text); toast(t("คัดลอกแล้ว", "Copied")) }, Modifier.fillMaxWidth()); Gap(8)
        Txt(text, 11, false, P.text, Modifier.card())
    }
}

@Composable
fun CrashDialog(text: String) {
    val ctx = LocalContext.current
    AlertDialog(onDismissRequest = { CrashLog.lastCrash = null }, title = { Text(t("แอปปิดตัวเองเมื่อครั้งก่อน", "The app closed unexpectedly last time")) },
        text = { Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) { Txt(text, 10, false, P.text) } },
        confirmButton = { TextButton(onClick = { copyText(ctx, "MeLoan crash", text); CrashLog.lastCrash = null; toast(t("คัดลอกแล้ว ส่งให้ผู้พัฒนาได้เลย", "Copied")) }) { Text(t("คัดลอกรายละเอียด", "Copy details")) } },
        dismissButton = { TextButton(onClick = { CrashLog.lastCrash = null }) { Text(t("ปิด", "Close")) } })
}


// ================================================================ เงินทุนและกำไร
@Composable
private fun MoneyCard(title: String, big: String, formula: String, bg: Color, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(bg).padding(18.dp)) {
        Txt(title, 14, false, Color(0xFFFFF8E1)); Txt(big, 32, true, Color.White); Txt(formula, 12, false, Color(0xFFFFF8E1))
    }
}

