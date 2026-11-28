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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.time.LocalDate

// ================================================================ แจ้งเตือน
private class AlertItem(val debtor: Debtor, val st: Calc.InstState, val rank: Int)

@Composable
fun NotificationsScreen() {
    var f by remember { mutableStateOf(0) }
    val today = Calc.today()
    val pays = Store.payments.toList()
    val items = ArrayList<AlertItem>()
    Store.loans.toList().forEach { l ->
        val d = Store.debtor(l.debtorId) ?: return@forEach
        Calc.states(l, pays, today).filter { !it.isPaid }.forEach { s ->
            val rank = when { s.kind == 3 -> 0; s.kind == 2 -> 1; s.inst.due - today <= 7 -> 2; else -> -1 }
            if (rank >= 0) items.add(AlertItem(d, s, rank))
        }
    }
    val shown = items.filter { f == 0 || (f == 1 && it.rank == 0) || (f == 2 && it.rank >= 1) }.sortedWith(compareBy<AlertItem>({ it.rank }, { it.st.inst.due }))
    val sum = Reminders.summary(today)
    Page(t("แจ้งเตือน", "Alerts"), back = false, nav = 2) {
        Chips(listOf(t("ทั้งหมด", "All"), t("เกินกำหนด", "Overdue"), t("ใกล้ครบ/วันนี้", "Due soon")), f) { f = it }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF3E0)).padding(14.dp).clickable { Nav.push(Screen.FollowUp) }) {
            Txt(t("สรุปติดตามประจำวัน", "Daily follow-up summary"), 13, false, P.text2)
            Txt(t("วันนี้ต้องติดตาม ${sum.follow} ราย", "${sum.follow} to follow up today"), 18, true, P.orange)
            Txt(t("ครบวันนี้ ${sum.dueToday} · เกินกำหนด ${sum.overdue} · ใกล้ครบ ${sum.soon}", "Due ${sum.dueToday} · overdue ${sum.overdue} · soon ${sum.soon}"), 13, false, P.text2)
        }
        Gap(10)
        if (shown.isEmpty()) Txt(t("ไม่มีรายการที่ต้องติดตาม", "Nothing to follow up"), 15, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
        shown.forEach { a ->
            val col = when (a.rank) { 0 -> P.red; 1 -> P.blue; else -> P.orange }
            val title = when (a.rank) { 0 -> t("เลยกำหนด ${a.st.daysOverdue} วัน", "${a.st.daysOverdue} days overdue"); 1 -> t("ครบกำหนดวันนี้", "Due today"); else -> t("อีก ${a.st.inst.due - today} วันครบกำหนด", "Due in ${a.st.inst.due - today} days") }
            Row(Modifier.card(12.dp).clickable { Nav.push(Screen.DebtorDetail(a.debtor.id)) }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(col)); Box(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(title, 15, true, col)
                    Txt(a.debtor.name + " · " + Fmt.money(a.st.unpaid) + t(" · งวด ", " · #") + a.st.inst.no, 13, false, P.text2, maxLines = 2)
                }
            }
            Gap(8)
        }
        Txt(t("การแจ้งเตือนบนหน้าจอล็อกจะสรุปเป็นจำนวนราย และซ่อนชื่อลูกหนี้ (ตั้งค่าได้)", "Lock-screen alerts show counts only and hide names (configurable)"), 12, false, P.text2)
    }
}

// ================================================================ ติดตามหนี้
@Composable
fun FollowUpScreen() {
    var th by remember { mutableStateOf(0) }
    val mins = listOf(1, 3, 7, 30)
    val ctx = LocalContext.current
    var logFor by remember { mutableStateOf<Debtor?>(null) }
    val views = Store.views().filter { it.maxDays >= mins[th] }.sortedByDescending { it.maxDays }
    Page(t("ติดตามหนี้", "Follow up")) {
        Chips(mins.map { t("ค้าง $it วัน+", "$it+ days") }, th) { th = it }
        if (views.isEmpty()) Txt(t("ไม่มีลูกหนี้ค้างตามเงื่อนไขนี้", "No debtors match"), 15, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
        views.forEach { v ->
            val last = Store.contacts.filter { it.debtorId == v.debtor.id }.maxByOrNull { it.at }
            Column(Modifier.card()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(v.debtor.name, 16, true, modifier = Modifier.weight(1f).clickable { Nav.push(Screen.DebtorDetail(v.debtor.id)) }, maxLines = 1)
                    Txt(t("ค้าง ${v.maxDays} วัน", "${v.maxDays} days"), 14, true, P.red)
                }
                Txt(t("ยอดเกินกำหนด ", "Overdue ") + Fmt.money(v.overdue) + " · " + Fmt.riskName(v.risk), 13, false, P.text2)
                Txt(if (last == null) t("ยังไม่เคยบันทึกการติดต่อ", "No contact logged") else t("ติดต่อล่าสุด: ", "Last contact: ") + Fmt.dateTime(last.at) + " " + last.kind + " — " + last.note, 12, false, P.text2, maxLines = 2)
                Gap(8)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PBtn(t("โทร", "Call"), { if (v.debtor.phone.isNotBlank()) ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + v.debtor.phone)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else toast(t("ไม่มีเบอร์", "No phone number")) }, Modifier.weight(1f))
                    PBtn(t("บันทึกการติดต่อ", "Log contact"), { logFor = v.debtor }, Modifier.weight(1f), outline = true)
                }
            }
            Gap(8)
        }
    }
    logFor?.let { d ->
        var kind by remember(d.id) { mutableStateOf(0) }
        var text by remember(d.id) { mutableStateOf("") }
        val kinds = listOf(t("โทร", "Call"), "LINE", t("พบตัว", "Visit"), t("อื่นๆ", "Other"))
        AlertDialog(onDismissRequest = { logFor = null }, title = { Text(d.name) },
            text = { Column { Chips(kinds, kind) { kind = it }; Field(t("รายละเอียด", "Details"), text, { text = it }, singleLine = false) } },
            confirmButton = { TextButton(onClick = { if (text.isBlank()) toast(t("ใส่รายละเอียด", "Enter details")) else { Store.addContact(ContactLog(Store.id(), d.id, System.currentTimeMillis(), kinds[kind], text.trim())); logFor = null } }) { Text(t("บันทึก", "Save")) } },
            dismissButton = { TextButton(onClick = { logFor = null }) { Text(t("ยกเลิก", "Cancel")) } })
    }
}

// ================================================================ หลักประกัน
@Composable
fun CollateralsScreen() {
    var f by remember { mutableStateOf(0) }
    val opts = listOf(t("ทั้งหมด", "All")) + Fmt.collTypes.map { Fmt.collType(it) }
    val list = Store.collaterals.filter { f == 0 || it.type == Fmt.collTypes[f - 1] }
    Page(t("หลักประกัน", "Collateral"), bottom = { Fab { Nav.push(Screen.CollateralForm(null, null)) } }) {
        Chips(opts, f) { f = it }
        if (list.isEmpty()) Txt(t("ยังไม่มีหลักประกัน กด + เพื่อเพิ่ม", "No collateral yet, tap +"), 15, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
        list.forEach { c ->
            Column {
                CollateralRow(c) { Nav.push(Screen.CollateralForm(c.id, c.debtorId)) }
                Txt(Store.debtor(c.debtorId)?.name ?: "-", 12, false, P.text2, Modifier.padding(start = 8.dp, top = 2.dp))
            }
            Gap(8)
        }
    }
}

@Composable
fun CollateralFormScreen(id: String?, presetDebtor: String?) {
    val old = remember(id) { id?.let { cid -> Store.collaterals.firstOrNull { it.id == cid } } }
    var debtorId by remember { mutableStateOf(old?.debtorId ?: presetDebtor ?: "") }
    var loanId by remember { mutableStateOf(old?.loanId ?: "") }
    var type by remember { mutableStateOf(old?.let { Fmt.collTypes.indexOf(it.type).coerceAtLeast(0) } ?: 0) }
    var desc by remember { mutableStateOf(old?.desc ?: "") }
    var reg by remember { mutableStateOf(old?.regNo ?: "") }
    var value by remember { mutableStateOf(old?.value?.toPlainString() ?: "") }
    var status by remember { mutableStateOf(listOf("held", "returned", "seized").indexOf(old?.status ?: "held").coerceAtLeast(0)) }
    val photos = remember { mutableStateListOf<String>().also { l -> old?.let { l.addAll(it.photos) } } }
    val removed = remember { mutableStateListOf<String>() }
    var pickDebtor by remember { mutableStateOf(false) }
    val pickImage = rememberImagePicker { if (photos.size < 6) photos.add(it) }
    val loans = Store.loansOf(debtorId)
    fun save() {
        val v = Calc.parseMoney(value) ?: Calc.ZERO
        if (debtorId.isBlank()) { toast(t("เลือกลูกหนี้", "Pick a debtor")); return }
        if (desc.isBlank()) { toast(t("ใส่รายละเอียดทรัพย์สิน", "Enter a description")); return }
        val c = Collateral(old?.id ?: Store.id(), debtorId, loanId, Fmt.collTypes[type], desc.trim(), reg.trim(), v, listOf("held", "returned", "seized")[status], photos.toList(), old?.createdAt ?: System.currentTimeMillis())
        Store.saveCollateral(c, old == null)
        removed.forEach { Storage.deleteMedia(it) }
        Nav.pop()
    }
    Page(if (old == null) t("เพิ่มหลักประกัน", "Add collateral") else t("แก้หลักประกัน", "Edit collateral"), right = t("บันทึก", "Save"), onRight = { save() }) {
        Txt(t("ลูกหนี้", "Debtor"), 13, false, P.text2)
        PBtn(Store.debtor(debtorId)?.name ?: t("เลือกลูกหนี้", "Pick a debtor"), { pickDebtor = true }, Modifier.fillMaxWidth(), outline = true); Gap(10)
        if (loans.isNotEmpty()) {
            Txt(t("ผูกกับสัญญา", "Linked loan"), 13, false, P.text2)
            Chips(listOf(t("ไม่ระบุ", "None")) + loans.map { it.id.uppercase().take(6) + " " + Fmt.money(it.principal) }, loans.indexOfFirst { it.id == loanId } + 1) { loanId = if (it == 0) "" else loans[it - 1].id }
        }
        Txt(t("ประเภท", "Type"), 13, false, P.text2); Chips(Fmt.collTypes.map { Fmt.collType(it) }, type) { type = it }
        Field(t("รายละเอียดทรัพย์สิน", "Description"), desc, { desc = it }, singleLine = false)
        Field(t("เลขทะเบียน / เลขเอกสาร", "Registration / document no."), reg, { reg = it })
        Field(t("มูลค่าประเมิน (บาท)", "Appraised value (THB)"), value, { value = it }, KeyboardType.Decimal)
        Txt(t("สถานะ", "Status"), 13, false, P.text2); Chips(listOf(Fmt.collStatus("held"), Fmt.collStatus("returned"), Fmt.collStatus("seized")), status) { status = it }
        Txt(t("รูปถ่ายและเอกสาร (สูงสุด 6)", "Photos / documents (max 6)"), 13, false, P.text2); Gap(6)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.take(3).forEach { ph -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Thumb(ph, 80); Txt(t("ลบ", "Remove"), 12, true, P.red, Modifier.clickable { photos.remove(ph); removed.add(ph) }) } }
        }
        if (photos.size > 3) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.drop(3).forEach { ph -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Thumb(ph, 80); Txt(t("ลบ", "Remove"), 12, true, P.red, Modifier.clickable { photos.remove(ph); removed.add(ph) }) } }
        }
        Gap(8)
        if (photos.size < 6) PBtn(t("+ เพิ่มรูป", "+ Add photo"), { pickImage() }, outline = true)
    }
    if (pickDebtor) AlertDialog(onDismissRequest = { pickDebtor = false }, title = { Text(t("เลือกลูกหนี้", "Pick a debtor")) },
        text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) { Store.debtors.forEach { d -> Txt(d.name, 16, false, modifier = Modifier.fillMaxWidth().clickable { debtorId = d.id; loanId = ""; pickDebtor = false }.padding(vertical = 10.dp)) } } },
        confirmButton = {}, dismissButton = { TextButton(onClick = { pickDebtor = false }) { Text(t("ปิด", "Close")) } })
}
