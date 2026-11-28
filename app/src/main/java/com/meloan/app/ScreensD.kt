package com.meloan.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
@Composable
fun ReportsScreen() {
    var r by remember { mutableStateOf(1) }
    val savePdf = rememberPdfSaver()
    val today = LocalDate.now()
    val loans = Store.loans.toList(); val pays = Store.payments.toList()
    val from: Long = when (r) {
        0 -> today.toEpochDay(); 1 -> today.withDayOfMonth(1).toEpochDay(); 2 -> today.withDayOfYear(1).toEpochDay()
        else -> loans.minOfOrNull { it.startDay } ?: today.toEpochDay()
    }
    val to = today.toEpochDay()
    val st = Calc.stats(loans, pays)
    val inRange = pays.filter { !it.voided && Calc.dayOf(it.at) in from..to }
    val gotRange = inRange.fold(Calc.ZERO) { a, p -> a + p.amount }
    val rows = Store.debtorRows()
    val title = t("รายงานสรุป", "Summary report")
    Page(t("รายงาน", "Reports"), back = false, nav = 2, bottom = {
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            PBtn(t("ส่งออกรายงาน PDF (ช่วงที่เลือก)", "Export PDF (selected range)"), { savePdf("meloan-report.pdf", Docs.report(title, from, to)) }, Modifier.fillMaxWidth())
        }
    }) {
        Chips(listOf(t("วันนี้", "Today"), t("เดือนนี้", "This month"), t("ปีนี้", "This year"), t("ทั้งหมด", "All time")), r) { r = it }
        Txt(Fmt.date(from) + " – " + Fmt.date(to), 12, false, P.text2); Gap(6)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportTile(t("รับเงินในช่วงนี้", "Received"), "฿ " + Fmt.money(gotRange), P.green, Modifier.weight(1f))
            ReportTile(t("คงค้างรวม", "Outstanding"), "฿ " + Fmt.money(st.outstanding), P.orange, Modifier.weight(1f))
            ReportTile(t("เกินกำหนด", "Overdue"), "฿ " + Fmt.money(st.overdue), P.red, Modifier.weight(1f))
        }
        Gap(10)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)) {
            Row(Modifier.fillMaxWidth().background(P.light).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Txt(t("ลูกหนี้", "Debtor"), 12, true, P.dark, Modifier.weight(2.3f))
                Txt(t("ต้น", "Principal"), 12, true, P.dark, Modifier.weight(1.4f), align = TextAlign.End)
                Txt(t("ดอก/เดือน", "Rate/mo"), 12, true, P.dark, Modifier.weight(1.3f), align = TextAlign.End)
                Txt(t("งวด", "Inst."), 12, true, P.dark, Modifier.weight(1.4f), align = TextAlign.End)
                Txt(t("คงค้าง", "Left"), 12, true, P.dark, Modifier.weight(1.5f), align = TextAlign.End)
            }
            if (rows.isEmpty()) Txt(t("ยังไม่มีสัญญา", "No loans yet"), 14, false, P.text2, Modifier.padding(16.dp))
            rows.forEach { d ->
                val col = when { d.allPaid -> P.grey; d.maxDays > 0 -> P.red; d.dueToday -> P.blue; else -> P.green }
                val status = when { d.allPaid -> t("จ่ายครบ", "Paid off"); d.maxDays > 0 -> t("เกิน ${d.maxDays} วัน", "${d.maxDays}d overdue"); d.dueToday -> t("ครบวันนี้", "Due today"); else -> t("ปกติ", "On track") }
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))
                Row(Modifier.fillMaxWidth().clickable { Nav.push(Screen.DebtorDetail(d.debtor.id, 0)) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(2.3f)) { Txt(d.debtor.name, 13, true, maxLines = 1); Txt(status, 11, false, col) }
                    Txt(Fmt.money(d.principal), 12, true, modifier = Modifier.weight(1.4f), align = TextAlign.End)
                    Txt(d.rate, 12, true, modifier = Modifier.weight(1.3f), align = TextAlign.End)
                    Column(Modifier.weight(1.4f), horizontalAlignment = Alignment.End) {
                        Txt("${d.paidInst}/${d.totalInst}", 12, true, P.green)
                        Txt(t("ค้าง ${d.overdueInst}", "late ${d.overdueInst}"), 11, d.overdueInst > 0, if (d.overdueInst > 0) P.red else P.grey)
                    }
                    Txt(Fmt.money(d.outstanding), 12, true, if (d.maxDays > 0) P.red else P.text, Modifier.weight(1.5f), align = TextAlign.End)
                }
            }
            Box(Modifier.fillMaxWidth().height(2.dp).background(P.dark))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                Txt(t("รวม", "Total"), 13, true, P.dark, Modifier.weight(2.3f))
                Txt(Fmt.money(rows.fold(Calc.ZERO) { a, d -> a + d.principal }), 12, true, P.dark, Modifier.weight(1.4f), align = TextAlign.End)
                Box(Modifier.weight(1.3f))
                Txt("${rows.sumOf { it.paidInst }}/${rows.sumOf { it.totalInst }}", 12, true, P.dark, Modifier.weight(1.4f), align = TextAlign.End)
                Txt(Fmt.money(rows.fold(Calc.ZERO) { a, d -> a + d.outstanding }), 12, true, P.dark, Modifier.weight(1.5f), align = TextAlign.End)
            }
        }
        Gap(6)
        Txt(t("งวด = จ่ายครบแล้ว/ทั้งหมด · ค้าง = งวดที่เกินกำหนดและยังไม่จ่ายครบ · ดอกเบี้ยแสดงเป็น % ต่อเดือน", "Inst. = paid/total · late = overdue and unpaid · rate shown per month"), 11, false, P.text2)
        Gap(6)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PBtn(t("หลักประกัน", "Collateral"), { Nav.push(Screen.Collaterals) }, Modifier.weight(1f), outline = true)
            PBtn(t("ติดตามหนี้", "Follow up"), { Nav.push(Screen.FollowUp) }, Modifier.weight(1f), outline = true)
        }
    }
}

@Composable
private fun ReportTile(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(10.dp)) {
        Txt(label, 11, true, color, maxLines = 1); Gap(4); Txt(value, 13, true, maxLines = 1)
    }
}

// ================================================================ ตั้งค่า
@Composable
private fun PinField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = { onChange(it.filter { c -> c.isDigit() }.take(6)) }, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
}

@Composable
private fun PinDialog(mode: String, onClose: () -> Unit) {
    var cur by remember { mutableStateOf("") }; var n1 by remember { mutableStateOf("") }; var n2 by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onClose,
        title = { Text(when (mode) { "set" -> t("ตั้ง PIN 6 หลัก", "Set a 6-digit PIN"); "change" -> t("เปลี่ยน PIN", "Change PIN"); else -> t("ปิดการใช้ PIN", "Turn off PIN") }) },
        text = {
            Column {
                if (mode != "set") PinField(t("PIN ปัจจุบัน", "Current PIN"), cur) { cur = it }
                if (mode != "remove") { PinField(t("PIN ใหม่ (6 หลัก)", "New PIN (6 digits)"), n1) { n1 = it }; PinField(t("ยืนยัน PIN ใหม่", "Confirm new PIN"), n2) { n2 = it } }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    mode != "set" && !App.prefs.checkPin(cur) -> toast(t("PIN ปัจจุบันไม่ถูกต้อง", "Current PIN is wrong"))
                    mode == "remove" -> { App.prefs.clearPin(); Store.log("ปิด PIN"); onClose() }
                    n1.length != 6 -> toast(t("PIN ต้องมี 6 หลัก", "PIN must be 6 digits"))
                    n1 != n2 -> toast(t("PIN ไม่ตรงกัน", "PINs do not match"))
                    else -> { App.prefs.setPin(n1); Store.log(if (mode == "set") "ตั้ง PIN" else "เปลี่ยน PIN"); toast(t("บันทึก PIN แล้ว", "PIN saved")); onClose() }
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
    var pinMode by remember { mutableStateOf<String?>(null) }
    var company by remember { mutableStateOf(App.prefs.company.value) }
    var owner by remember { mutableStateOf(App.prefs.ownerName.value) }
    var rate by remember { mutableStateOf(App.prefs.defaultRate.value) }
    var pen by remember { mutableStateOf(App.prefs.defaultPenalty.value) }
    var dPeriods by remember { mutableStateOf(App.prefs.defaultPeriods.value) }
    var dFreq by remember { mutableStateOf(App.prefs.defaultFreq.value) }
    var dMethod by remember { mutableStateOf(App.prefs.defaultMethod.value) }
    var dUp by remember { mutableStateOf(App.prefs.defaultUpfront.value) }
    val hours = listOf(7, 8, 9, 10, 12, 18)
    Page(t("ตั้งค่า", "Settings"), back = false, nav = 4) {
        Txt(t("ความปลอดภัย", "Security"), 17, true); Gap(6)
        Column(Modifier.card()) {
            if (App.prefs.hasPin) {
                SRow(t("PIN", "PIN"), t("เปิดอยู่", "On"))
                SRow(t("เปลี่ยน PIN", "Change PIN"), ">") { pinMode = "change" }
                SRow(t("ปิดการใช้ PIN", "Turn off PIN"), ">") { pinMode = "remove" }
            } else SRow(t("ตั้ง PIN 6 หลัก", "Set a 6-digit PIN"), ">") { pinMode = "set" }
            if (App.prefs.hasPin && Security.available(androidx.compose.ui.platform.LocalContext.current))
                SRow(t("สแกนลายนิ้วมือ / ใบหน้า", "Fingerprint / face unlock"), if (App.prefs.biometric.value) t("เปิด", "On") else t("ปิด", "Off")) { App.prefs.setBiometric(!App.prefs.biometric.value) }
            SRow(t("ซ่อนหน้าจอในรายการแอปล่าสุด/จับภาพหน้าจอ", "Hide screen in recents / screenshots"), if (App.prefs.secure.value) t("เปิด", "On") else t("ปิด", "Off")) { App.prefs.setSecure(!App.prefs.secure.value) }
            SRow(t("แสดงชื่อลูกหนี้ในการแจ้งเตือน", "Show names in notifications"), if (App.prefs.showNamesInNotice.value) t("แสดง", "Show") else t("ซ่อน", "Hide")) { App.prefs.setShowNames(!App.prefs.showNamesInNotice.value) }
            SRow(t("ประวัติการแก้ไข (Audit Log)", "Audit log"), ">") { Nav.push(Screen.AuditLog) }
        }
        Txt(t("ยังไม่มีระบบสิทธิ์พนักงาน (รุ่นนี้เก็บข้อมูลในเครื่องเดียว) สแกนลายนิ้วมือจะแสดงเมื่อตั้ง PIN และเครื่องลงทะเบียนลายนิ้วมือไว้แล้ว", "Staff roles are not in this version. Fingerprint unlock appears once a PIN is set and a fingerprint is enrolled."), 12, false, P.text2, Modifier.padding(top = 4.dp))
        Gap(14)
        Txt(t("บริษัทและค่าตั้งต้น", "Company & defaults"), 17, true); Gap(6)
        Column(Modifier.card()) {
            Field(t("ชื่อบริษัท (แสดงบน PDF)", "Company name (on PDFs)"), company, { company = it })
            Field(t("ชื่อผู้บันทึก (Audit Log / ใบเสร็จ)", "Recorder name"), owner, { owner = it })
            Field(t("ดอกเบี้ยตั้งต้น (% ต่อเดือน)", "Default rate (% per month)"), rate, { rate = it }, KeyboardType.Decimal)
            Field(t("ค่าปรับตั้งต้น (% ต่อวัน)", "Default penalty (% per day)"), pen, { pen = it }, KeyboardType.Decimal)
            Field(t("จำนวนงวดตั้งต้น", "Default installments"), dPeriods, { dPeriods = it.filter { c -> c.isDigit() } }, KeyboardType.Number)
            Txt(t("ความถี่ตั้งต้น", "Default frequency"), 13, false, P.text2)
            Chips(listOf(t("รายเดือน", "Monthly"), t("รายสัปดาห์", "Weekly"), t("รายวัน", "Daily")), dFreq) { dFreq = it }
            Txt(t("รูปแบบดอกเบี้ยตั้งต้น", "Default interest type"), 13, false, P.text2)
            Chips(methodOrder.map { Fmt.method(it) }, methodOrder.indexOf(dMethod)) { dMethod = methodOrder[it] }
            Txt(t("การหักดอกงวดแรก (แบบจ่ายแต่ดอก)", "First-interest deduction (interest-only)"), 13, false, P.text2)
            Chips(listOf(t("หักดอกงวดแรกเลย", "Deduct upfront"), t("ไม่หัก", "No deduction")), if (dUp) 0 else 1) { dUp = it == 0 }
            Txt(t("เวลาแจ้งเตือนประจำวัน", "Daily alert time"), 13, false, P.text2)
            Chips(hours.map { "%02d:00".format(it) }, hours.indexOf(App.prefs.notifyHour.value).coerceAtLeast(0)) { App.prefs.setNotifyHour(hours[it]) }
            PBtn(t("บันทึก", "Save"), {
                if (rate.toBigDecimalOrNull() == null || pen.toBigDecimalOrNull() == null || (dPeriods.toIntOrNull() ?: 0) !in 1..360) toast(t("ตัวเลขไม่ถูกต้อง", "Invalid number"))
                else { App.prefs.setCompany(company.trim(), owner.trim().ifBlank { "เจ้าของ" }); App.prefs.setDefaults(rate.trim(), pen.trim()); App.prefs.setLoanDefaults(dPeriods, dFreq, dMethod, dUp); toast(t("บันทึกแล้ว", "Saved")) }
            }, Modifier.fillMaxWidth())
        }
        Gap(14)
        Txt(t("ทั่วไป", "General"), 17, true); Gap(6)
        Column(Modifier.card()) {
            Txt(t("ภาษา", "Language"), 13, false, P.text2)
            Chips(listOf("ไทย", "English"), if (App.prefs.lang.value == "en") 1 else 0) { App.prefs.setLang(if (it == 1) "en" else "th") }
            SRow(t("จัดการพื้นที่", "Storage"), ">") { Nav.push(Screen.StorageScreen) }
            SRow(t("รายงานวินิจฉัย (คัดลอกส่งผู้พัฒนา)", "Diagnostics report"), ">") { Nav.push(Screen.Diagnostics) }
            SRow(t("เวอร์ชัน", "Version"), BuildConfig.VERSION_NAME)
        }
        Txt(t("ข้อมูลทั้งหมดเก็บในเครื่องนี้ ไม่ส่งออกนอกเครื่องเอง ถ้าล้างข้อมูลแอปหรือถอนการติดตั้ง ข้อมูลลูกหนี้จะหาย", "All data stays on this device. Clearing app data or uninstalling deletes it."), 12, false, P.red, Modifier.padding(top = 8.dp))
    }
    pinMode?.let { PinDialog(it) { pinMode = null } }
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
            if (orphans.isNotEmpty()) { Gap(8); PBtn(t("ดูและลบไฟล์ที่ไม่ได้ใช้ (${orphans.size})", "Review unreferenced files (${orphans.size})"), { askOrphans = true }, Modifier.fillMaxWidth(), P.orange, outline = true) }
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
        t("ลบ", "Delete"), { orphans.forEach { runCatching { it.delete() } }; askOrphans = false; tick++ }, { askOrphans = false })
}

// ================================================================ ประวัติการแก้ไข / วินิจฉัย
@Composable
fun AuditLogScreen() {
    val list = Store.audit.toList().asReversed().take(300)
    Page(t("ประวัติการแก้ไข", "Audit log")) {
        Txt(t("บันทึกว่าใครทำอะไร เมื่อไร (ไม่เก็บยอดเงินหรือเลขบัตร)", "Who did what and when (no amounts or ID numbers)"), 12, false, P.text2); Gap(8)
        if (list.isEmpty()) Txt(t("ยังไม่มีรายการ", "Empty"), 14, false, P.text2)
        Column(Modifier.card()) {
            list.forEach { a -> Column(Modifier.padding(vertical = 5.dp)) { Txt(Fmt.dateTime(a.at) + " · " + a.who, 12, true, P.text2); Txt(a.action, 14) } }
        }
    }
}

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
    val cap = Calc.capitalTotal(list)
    val capLeft = Calc.available(cap, st.principalLeft)
    val profIn = Calc.profitInterest(loans, pays)
    val profOut = Calc.profitWithdrawn(list)
    val profLeft = profIn - profOut
    val gold = Color(0xFFB7791F)
    Page(t("เงินทุนและกำไร", "Capital & profit")) {
        MoneyCard(t("เงินทุนคงเหลือ", "Capital left"), "฿ " + Fmt.money(capLeft), t("= เงินทุน ", "= capital ") + Fmt.money(cap) + t(" - ต้นที่ปล่อยอยู่ ", " - principal lent ") + Fmt.money(st.principalLeft),
            if (capLeft.signum() < 0) P.red else P.green)
        Gap(10)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PBtn(t("+ ใส่เงินทุน", "+ Add capital"), { dlg = 1 }, Modifier.weight(1f))
            PBtn(t("ถอนเงินทุน", "Withdraw"), { dlg = 2 }, Modifier.weight(1f), P.orange, outline = true)
        }
        Gap(14)
        MoneyCard(t("กำไรคงเหลือ", "Profit left"), "฿ " + Fmt.money(profLeft), t("= ดอกเบี้ยที่เก็บแล้ว ", "= interest collected ") + Fmt.money(profIn) + t(" - กำไรที่ถอน ", " - profit withdrawn ") + Fmt.money(profOut),
            if (profLeft.signum() < 0) P.red else gold)
        Gap(10)
        PBtn(t("ถอนกำไร", "Withdraw profit"), { dlg = 3 }, Modifier.fillMaxWidth(), gold, outline = true)
        Gap(6)
        Txt(t("วงเงินที่ปล่อยได้ = เงินทุนคงเหลือ + กำไรคงเหลือ = ฿ ", "Lending limit = capital left + profit left = ฿ ") + Fmt.money(capLeft + profLeft), 13, true, P.dark, Modifier.padding(vertical = 6.dp))
        Txt(t("กำไรนับเฉพาะดอกเบี้ย (รวมดอกที่หักล่วงหน้า) ไม่รวมค่าธรรมเนียมและค่าปรับ", "Profit counts interest only (incl. upfront interest), not fees or penalties."), 12, false, P.text2)
        Gap(12)
        Txt(t("รายการ", "History"), 17, true); Gap(6)
        if (list.isEmpty()) Txt(t("ยังไม่มีรายการ", "Nothing yet"), 14, false, P.text2)
        list.sortedBy { it.at }.asReversed().forEach { c ->
            val label = when { c.kind == 1 -> t("ถอนกำไร", "Profit withdrawn"); c.amount.signum() >= 0 -> t("ใส่เงินทุน", "Capital added"); else -> t("ถอนเงินทุน", "Capital withdrawn") }
            Row(Modifier.fillMaxWidth().card(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(label, 15, true)
                    Txt(Fmt.dateTime(c.at) + if (c.note.isNotBlank()) " · " + c.note else "", 12, false, P.text2)
                }
                Txt((if (c.amount.signum() >= 0) "+ ฿ " else "- ฿ ") + Fmt.money(c.amount.abs()), 16, true, if (c.amount.signum() >= 0) P.green else P.red)
            }
            Gap(8)
        }
        Txt(t("รายการบันทึกแล้วแก้ไม่ได้ ถ้าใส่ผิดให้บันทึกรายการกลับ", "Entries cannot be edited; add a reversing entry to correct a mistake."), 12, false, P.text2)
    }
    dlg?.let { mode ->
        var amt by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var day by remember { mutableStateOf(Calc.today()) }
        AlertDialog(onDismissRequest = { dlg = null }, title = { Text(when (mode) { 1 -> t("ใส่เงินทุน", "Add capital"); 2 -> t("ถอนเงินทุน", "Withdraw capital"); else -> t("ถอนกำไร", "Withdraw profit") }) },
            text = { Column { DateField(t("วันที่", "Date"), day, { day = it }); Field(t("จำนวนเงิน (บาท)", "Amount (THB)"), amt, { amt = it }, KeyboardType.Decimal); Field(t("หมายเหตุ", "Note"), note, { note = it }) } },
            confirmButton = {
                TextButton(onClick = {
                    val v = Calc.parseMoney(amt)
                    if (v == null || v.signum() <= 0) toast(t("จำนวนเงินไม่ถูกต้อง", "Invalid amount"))
                    else if (day > Calc.today()) toast(t("วันที่อยู่ในอนาคตไม่ได้", "Date cannot be in the future"))
                    else {
                        val atMs = java.time.LocalDate.ofEpochDay(day).atTime(java.time.LocalTime.now()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        Store.addCapital(if (mode == 1) v else v.negate(), note.trim(), if (mode == 3) 1 else 0, atMs)
                        if (mode == 2 && Calc.available(cap - v, st.principalLeft).signum() < 0) toast(t("เตือน: เงินทุนคงเหลือติดลบ", "Warning: capital left is now negative"))
                        if (mode == 3 && profLeft - v < Calc.ZERO) toast(t("เตือน: ถอนกำไรเกินกำไรคงเหลือ", "Warning: withdrawing more than profit left"))
                        dlg = null
                    }
                }) { Text(t("บันทึก", "Save")) }
            },
            dismissButton = { TextButton(onClick = { dlg = null }) { Text(t("ยกเลิก", "Cancel")) } })
    }
}
