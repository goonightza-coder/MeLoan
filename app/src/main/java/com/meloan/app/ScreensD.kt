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
    Page(t("รายงาน", "Reports"), back = false, nav = 2, bottom = {
        TotalBar(t("รวม ${rows.size} สัญญา · ${rows.map { it.debtor.id }.toSet().size} ราย", "${rows.size} loans · ${rows.map { it.debtor.id }.toSet().size} debtors"),
            t("ต้นที่ปล่อย ", "Lent ") + Fmt.money(sumPrin) + if (openN > 0) t(" · ต่อเนื่อง $openN", " · open-ended $openN") else "",
            t("ต้นคงเหลือ", "Principal left"), "฿ " + Fmt.money(sumPrinLeft))
    }) {
        Chips(listOf(t("วันนี้", "Today"), t("เดือนนี้", "This month"), t("ปีนี้", "This year"), t("ทั้งหมด", "All time"), t("เลือกช่วง", "Custom")), r) { if (it == 4) dlg = true else r = it }
        Txt(Fmt.date(from) + " – " + Fmt.date(to), 12, false, P.text2); Gap(6)
        // สรุป: รับเงินช่วงนี้ตัวใหญ่ แถวล่างคงค้าง / เกินกำหนด
        val overN = sums.count { it.maxDaysOverdue > 0 && !it.closed }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(16.dp)) {
            Txt(t("รับเงินช่วงนี้", "Received in range"), 13, false, P.text2, maxLines = 1)
            FitTxt("฿ " + Fmt.money(gotRange), 30, true, P.green)
            Gap(10); Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE1E9E4))); Gap(10)
            Row(Modifier.height(IntrinsicSize.Min)) {
                Column(Modifier.weight(1f)) { Txt(t("คงค้างทั้งหมด", "Outstanding"), 12, false, P.text2, maxLines = 1); FitTxt("฿ " + Fmt.money(sumLeft), 18, true) }
                Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFFE1E9E4))); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Txt(t("เกินกำหนด · $overN สัญญา", "Overdue · $overN"), 12, false, P.red, maxLines = 1); FitTxt("฿ " + Fmt.money(sumOver), 18, true, P.red) }
            }
        }
        Gap(14)
        // รายการสัญญา เรียงตามเกินกำหนดนานสุดก่อน
        val sorted = rows.sortedWith(compareBy<ContractRow> { if (it.sum.closed) 1 else 0 }.thenByDescending { it.sum.maxDaysOverdue }
            .thenBy { if (it.sum.states.any { s -> s.kind == 2 }) 0 else 1 }.thenByDescending { it.sum.outstanding })
        var all by remember { mutableStateOf(false) }
        val shown = if (all) sorted else sorted.take(4)
        SecHead(if (overN > 0) t("ต้องตามก่อน (เรียงตามเกินนานสุด)", "Follow up first (most overdue)") else t("สัญญาในช่วงนี้", "Loans in range"))
        FixedFont {
            Column {
                if (rows.isEmpty()) Txt(t("ไม่มีสัญญาในช่วงนี้", "No loans in this range"), 14, false, P.text2, Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(16.dp))
                shown.forEach { row -> ReportLoanRow(row); Gap(8) }
                if (sorted.size > 4) Txt(if (all) t("ย่อรายการ", "Show less") else t("ดูทั้งหมด ${sorted.size} สัญญา", "Show all ${sorted.size}"), 15, true, P.green,
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { all = !all }.padding(12.dp), TextAlign.Center)
                Gap(12)
            }
        }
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
private fun ReportLoanRow(row: ContractRow) {
    val s = row.sum
    val paidN = s.states.count { it.isPaid }
    val late = s.states.count { it.kind == 3 }
    val (status, col) = when { s.closed -> t("จ่ายครบ", "Paid off") to P.grey; s.maxDaysOverdue > 0 -> t("เกิน ${s.maxDaysOverdue} วัน", "${s.maxDaysOverdue}d late") to P.red
        s.states.any { it.kind == 2 } -> t("ครบวันนี้", "Due today") to P.blue; else -> t("ปกติ", "On track") to P.green }
    val rate = Calc.monthlyRate(s.loan.ratePct, s.loan.freq).stripTrailingZeros().toPlainString() + "%"
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(18.dp)).background(Color.White).clickable { Nav.push(Screen.LoanDetail(s.loan.id)) }) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(col))
        Column(Modifier.weight(1f).padding(start = 14.dp, top = 12.dp, bottom = 12.dp)) {
            Txt(row.name, 16, true, maxLines = 1); Gap(4)
            Txt(t("ต้น ", "Prin. ") + money0(s.loan.principal) + " · " + rate + t(" · จ่าย ", " · paid ") + "$paidN/${s.states.size}", 13, false, if (late > 0) P.text2 else P.text2, maxLines = 1)
        }
        Column(Modifier.padding(horizontal = 12.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.End) {
            SoftPill(status, col); Gap(4); Txt("›", 18, true, P.text2)
        }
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
    val on = t("เปิด", "On"); val off = t("ปิด", "Off")
    Page(t("ตั้งค่า", "Settings"), back = false, nav = 4) {
        ListCard(t("บัญชีและความเป็นส่วนตัว", "Account & privacy")) {
            ListRow(t("บัญชีและการซิงค์", "Account & sync"), (if (Sync.online) t("ออนไลน์", "Online") else t("ออฟไลน์", "Offline")) + " · " + Cloud.email, first = true) { Nav.push(Screen.SyncInfo) }
            if (Cloud.isOwner) ListRow(t("ผู้ใช้และสิทธิ์", "Users & access")) { Nav.push(Screen.Users) }
            ListRow(t("ชื่อผู้ใช้และบริษัท", "Username & company"), App.prefs.ownerName.value) { Nav.push(Screen.Profile) }
            ListRow(t("ซ่อนหน้าจอ / กันจับภาพ", "Hide screen / block screenshots"), if (App.prefs.secure.value) on else off) {
                val v = !App.prefs.secure.value; App.prefs.setSecure(v)
                Store.logSetting("ตั้งค่า · ซ่อนหน้าจอ / กันจับภาพ", listOf(AuditDetail("ค่า", if (v) "ปิด" else "เปิด", if (v) "เปิด" else "ปิด")))
            }
            ListRow(t("ชื่อลูกหนี้ในการแจ้งเตือน", "Names in notifications"), if (App.prefs.showNamesInNotice.value) t("แสดง", "Show") else t("ซ่อน", "Hide")) {
                val v = !App.prefs.showNamesInNotice.value; App.prefs.setShowNames(v)
                Store.logSetting("ตั้งค่า · ชื่อลูกหนี้ในการแจ้งเตือน", listOf(AuditDetail("ค่า", if (v) "ซ่อน" else "แสดง", if (v) "แสดง" else "ซ่อน")))
            }
        }
        ListCard(t("การปล่อยกู้", "Lending")) {
            ListRow(t("ค่าตั้งต้นสัญญา", "Loan defaults"), App.prefs.defaultRate.value + "% · " + App.prefs.defaultPeriods.value + t(" งวด", " inst."), first = true) { Nav.push(Screen.LoanDefaults) }
            ListRow(t("เงินทุนและกำไร", "Capital & profit")) { Nav.push(Screen.Capital) }
            ListRow(t("กระเป๋าเงิน / บัญชี", "Wallets"), "${Store.wallets.size}") { Nav.push(Screen.Wallets) }
            ListRow(t("หลักประกัน", "Collateral")) { Nav.push(Screen.Collaterals) }
            ListRow(t("ติดตามหนี้", "Follow up")) { Nav.push(Screen.FollowUp) }
            ListRow(t("ประวัติเงินเข้า-ออก", "Cash history")) { Nav.push(Screen.History) }
        }
        ListCard(t("ข้อมูล", "Data")) {
            if (Cloud.canManage && Store.hasDemo()) ListRow(t("ข้อมูลสมมุติเพื่อทดลอง", "Demo data"), if (Store.hasDemo()) t("มีอยู่", "Present") else t("ไม่มี", "None"), first = true) { Nav.push(Screen.DemoData) }
            ListRow(t("พื้นที่เก็บข้อมูล", "Storage"), first = !(Cloud.canManage && Store.hasDemo())) { Nav.push(Screen.StorageScreen) }
            if (Cloud.isOwner) ListRow(t("ประวัติการแก้ไข", "Audit log"), "${Store.audit.size}") { Nav.push(Screen.AuditLog) }
            if (Cloud.canManage) ListRow(t("ถังขยะ", "Trash"), "${Store.trash.size}") { Nav.push(Screen.Trash) }
        }
        ListCard(t("ทั่วไป", "General")) {
            ListRow(t("ภาษา", "Language"), if (App.prefs.lang.value == "en") "English" else "ไทย", first = true) { App.prefs.setLang(if (App.prefs.lang.value == "en") "th" else "en") }
            ListRow(t("วินิจฉัยปัญหา", "Diagnostics")) { Nav.push(Screen.Diagnostics) }
        }
        Txt("MeLoan " + BuildConfig.VERSION_NAME + t(" · ข้อมูลและรูปถ่ายซิงค์ขึ้นระบบออนไลน์", " · data and photos synced online"), 12, false, P.text2, Modifier.fillMaxWidth().padding(top = 6.dp), TextAlign.Center)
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
    Page(t("ค่าตั้งต้นสัญญา", "Loan defaults"), bottom = {
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            PBtn(t("บันทึก", "Save"), {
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
        Column(Modifier.card()) {
            Field(t("ดอกเบี้ยตั้งต้น (% ต่อเดือน)", "Default rate (% per month)"), rate, { rate = it }, KeyboardType.Decimal)
            Field(t("จำนวนงวดตั้งต้น", "Default installments"), dPeriods, { dPeriods = it.filter { c -> c.isDigit() } }, KeyboardType.Number)
            Txt(t("ความถี่", "Frequency"), 13, false, P.text2)
            Chips(listOf(t("รายเดือน", "Monthly"), t("รายสัปดาห์", "Weekly"), t("รายวัน", "Daily")), dFreq) { dFreq = it }
            Txt(t("รูปแบบดอกเบี้ย", "Interest type"), 13, false, P.text2)
            Chips(methodOrder.map { Fmt.method(it) }, methodOrder.indexOf(dMethod)) { dMethod = methodOrder[it] }
            Txt(t("การหักดอกงวดแรก (แบบจ่ายแต่ดอก)", "First-interest deduction (interest-only)"), 13, false, P.text2)
            Chips(listOf(t("หักดอกงวดแรกเลย", "Deduct upfront"), t("ไม่หัก", "No deduction")), if (dUp) 0 else 1) { dUp = it == 0 }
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
    Page(t("จัดการพื้นที่", "Storage")) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(P.green).padding(18.dp)) {
            Txt(t("พื้นที่ที่แอปใช้", "App storage"), 14, false, Color(0xFFD8F3E3)); Txt(Storage.fmtSize(sz.total), 30, true, Color.White)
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

@Composable
fun CapitalScreen() {
    var dlg by remember { mutableStateOf<Int?>(null) }   // 1 = ใส่เงินทุน, 2 = ถอนเงินทุน, 3 = ถอนกำไร
    val loans = Store.loans.toList(); val pays = Store.payments.toList(); val list = Store.capital.toList()
    val st = Calc.stats(loans, pays)
    val exps = Store.expenses.toList()
    val cap = Calc.capitalTotal(list, exps)
    val capLeft = Calc.available(cap, st.principalLeft)
    val profIn = Calc.profitInterest(loans, pays)
    val profOut = Calc.profitWithdrawn(list, exps)
    val profLeft = profIn - profOut
    val gold = Color(0xFFB7791F)
    Page(t("เงินทุนและกำไร", "Capital & profit")) {
        MoneyCard(t("เงินทุนคงเหลือ", "Capital left"), "฿ " + Fmt.money(capLeft), t("= เงินทุน ", "= capital ") + Fmt.money(cap) + t(" - ต้นที่ปล่อยอยู่ ", " - principal lent ") + Fmt.money(st.principalLeft),
            if (capLeft.signum() < 0) P.red else P.green)
        Gap(10)
        if (Cloud.canManage) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PBtn(t("+ ใส่เงินทุน", "+ Add capital"), { dlg = 1 }, Modifier.weight(1f))
            PBtn(t("ถอนเงินทุน", "Withdraw"), { dlg = 2 }, Modifier.weight(1f), P.orange, outline = true)
        }
        Gap(14)
        MoneyCard(t("กำไรคงเหลือ", "Profit left"), "฿ " + Fmt.money(profLeft), t("= ดอกเบี้ยที่เก็บแล้ว ", "= interest collected ") + Fmt.money(profIn) + t(" - ถอน/รายจ่าย ", " - withdrawn/expenses ") + Fmt.money(profOut),
            if (profLeft.signum() < 0) P.red else gold)
        Gap(10)
        if (Cloud.canManage) PBtn(t("ถอนกำไร", "Withdraw profit"), { dlg = 3 }, Modifier.fillMaxWidth(), gold, outline = true)
        Gap(6)
        Txt(t("วงเงินที่ปล่อยได้ = เงินทุนคงเหลือ + กำไรคงเหลือ = ฿ ", "Lending limit = capital left + profit left = ฿ ") + Fmt.money(capLeft + profLeft), 13, true, P.dark, Modifier.padding(vertical = 6.dp))
        Txt(t("กำไรนับเฉพาะดอกเบี้ย (รวมดอกที่หักล่วงหน้า) ไม่รวมค่าธรรมเนียม", "Profit counts interest only (incl. upfront interest), not fees."), 12, false, P.text2)
        Gap(12)
        Txt(t("รายการ", "History"), 17, true); Gap(6)
        if (list.isEmpty()) Txt(t("ยังไม่มีรายการ", "Nothing yet"), 14, false, P.text2)
        list.sortedBy { it.at }.asReversed().forEach { c ->
            val label = when { c.kind == 1 -> t("ถอนกำไร", "Profit withdrawn"); c.amount.signum() >= 0 -> t("ใส่เงินทุน", "Capital added"); else -> t("ถอนเงินทุน", "Capital withdrawn") }
            Row(Modifier.fillMaxWidth().card(12.dp).clickable(enabled = Cloud.canManage) { Nav.push(Screen.CapitalEdit(c.id)) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(label, 15, true)
                    Txt(Fmt.dateTime(c.at) + if (c.note.isNotBlank()) " · " + c.note else "", 12, false, P.text2)
                }
                Txt((if (c.amount.signum() >= 0) "+ ฿ " else "- ฿ ") + Fmt.money(c.amount.abs()), 16, true, if (c.amount.signum() >= 0) P.green else P.red)
            }
            Gap(8)
        }
        Txt(t("แตะรายการเพื่อแก้ไขหรือลบ", "Tap an entry to edit or delete"), 12, false, P.text2)
    }
    dlg?.let { mode ->
        var amt by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var day by remember { mutableStateOf(Calc.today()) }
        var wallet by remember { mutableStateOf(defaultWallet()) }
        AlertDialog(onDismissRequest = { dlg = null }, title = { Text(when (mode) { 1 -> t("ใส่เงินทุน", "Add capital"); 2 -> t("ถอนเงินทุน", "Withdraw capital"); else -> t("ถอนกำไร", "Withdraw profit") }) },
            text = { Column { DateField(t("วันที่", "Date"), day, { day = it }); Field(t("จำนวนเงิน (บาท)", "Amount (THB)"), amt, { amt = it }, KeyboardType.Decimal); Field(t("หมายเหตุ", "Note"), note, { note = it }); WalletPicker(if (mode == 1) t("เข้ากระเป๋า", "Into wallet") else t("ออกจากกระเป๋า", "From wallet"), wallet) { wallet = it } } },
            confirmButton = {
                TextButton(onClick = {
                    val v = Calc.parseMoney(amt)
                    if (v == null || v.signum() <= 0) toast(t("จำนวนเงินไม่ถูกต้อง", "Invalid amount"))
                    else if (day > Calc.today()) toast(t("วันที่อยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                    else {
                        val atMs = java.time.LocalDate.ofEpochDay(day).atTime(java.time.LocalTime.now()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        Store.addCapital(if (mode == 1) v else v.negate(), note.trim(), if (mode == 3) 1 else 0, atMs, wallet)
                        if (mode == 2 && Calc.available(cap - v, st.principalLeft).signum() < 0) toast(t("เตือน: เงินทุนคงเหลือติดลบ", "Warning: capital left is now negative"))
                        if (mode == 3 && profLeft - v < Calc.ZERO) toast(t("เตือน: ถอนกำไรเกินกำไรคงเหลือ", "Warning: withdrawing more than profit left"))
                        dlg = null
                    }
                }) { Text(t("บันทึก", "Save")) }
            },
            dismissButton = { TextButton(onClick = { dlg = null }) { Text(t("ยกเลิก", "Cancel")) } })
    }
}
