package com.meloan.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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





@Composable
private fun SmallBtn(text: String, onClick: () -> Unit, modifier: Modifier, color: Color, outline: Boolean = false) {
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(if (outline) Color.White else color)
        .border(1.dp, if (outline) color.copy(alpha = 0.5f) else color, RoundedCornerShape(20.dp)).clickable { onClick() }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Txt(text, 13, true, if (outline) color else Color.White, maxLines = 1)
    }
}


// ================================================================ หลักประกัน
@Composable
fun CollateralsScreen() {
    var f by remember { mutableStateOf(0) }
    val (held, gone) = Store.collaterals.toList().partition { it.status == "held" }
    val list = if (f == 0) held else gone
    Page(t("หลักประกัน", "Collateral"), fab = { Nav.push(Screen.CollateralForm(null, null)) }) {
        SegTabs(listOf(t("ถือไว้ ${held.size}", "Held ${held.size}"), t("คืน / ยึดแล้ว ${gone.size}", "Returned / seized ${gone.size}")), f) { f = it }
        Gap(10)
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
fun CollateralFormScreen(id: String?, presetDebtor: String?, presetLoan: String? = null) {
    val old = remember(id) { id?.let { cid -> Store.collaterals.firstOrNull { it.id == cid } } }
    var debtorId by remember { mutableStateOf(old?.debtorId ?: presetDebtor ?: "") }
    var loanId by remember { mutableStateOf(old?.loanId ?: presetLoan ?: "") }
    var type by remember { mutableStateOf(old?.let { Fmt.collTypes.indexOf(it.type).coerceAtLeast(0) } ?: 0) }
    var desc by remember { mutableStateOf(old?.desc ?: "") }
    var reg by remember { mutableStateOf(old?.regNo ?: "") }
    var value by remember { mutableStateOf(old?.value?.toPlainString() ?: "") }
    var status by remember { mutableStateOf(listOf("held", "returned", "seized").indexOf(old?.status ?: "held").coerceAtLeast(0)) }
    val photos = remember { mutableStateListOf<String>().also { l -> old?.let { l.addAll(it.photos) } } }
    val removed = remember { mutableStateListOf<String>() }
    var pickDebtor by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf(false) }
    val pickImage = rememberImagePicker { if (photos.size < 6) photos.add(it) }
    val loans = Store.loansOf(debtorId)
    fun save() {
        val v = Calc.parseMoney(value) ?: Calc.ZERO
        if (debtorId.isBlank()) { toast(t("เลือกลูกหนี้", "Pick a debtor")); return }
        if (desc.isBlank()) { toast(t("ใส่รายละเอียดทรัพย์สิน", "Enter a description")); return }
        val c = Collateral(old?.id ?: Store.id(), debtorId, loanId, Fmt.collTypes[type], desc.trim(), reg.trim(), v, listOf("held", "returned", "seized")[status], photos.toList(), old?.createdAt ?: System.currentTimeMillis())
        Store.saveCollateral(c, old == null)
        // รูปที่เอาออกไม่ลบไฟล์ทิ้ง (เก็บไว้ย้อนดูได้ เจ้าของล้างเองได้ที่ "พื้นที่เก็บข้อมูล")
        Nav.pop()
    }
    Page(if (old == null) t("เพิ่มหลักประกัน", "Add collateral") else t("แก้หลักประกัน", "Edit collateral"), right = t("บันทึก", "Save"), onRight = { save() }) {
        Txt(t("ลูกหนี้", "Debtor"), 13, false, P.text2)
        PBtn(Store.debtor(debtorId)?.name ?: t("เลือกลูกหนี้", "Pick a debtor"), { pickDebtor = true }, Modifier.fillMaxWidth(), outline = true); Gap(10)
        if (loans.isNotEmpty()) {
            Txt(t("ผูกกับสัญญา", "Linked loan"), 13, false, P.text2)
            Chips(listOf(t("ไม่ระบุ", "None")) + loans.map { t("สัญญาที่ ", "Loan ") + loanNo(it) + " · " + Fmt.date(it.startDay) }, loans.indexOfFirst { it.id == loanId } + 1) { loanId = if (it == 0) "" else loans[it - 1].id }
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
        if (old != null && Cloud.canManage) DeleteBtn(t("ลบหลักประกันนี้", "Delete this collateral")) { askDel = true }
        Gap(20)
    }
    if (old != null && askDel) Confirm(t("ลบหลักประกันนี้?", "Delete this collateral?"), t("ย้ายไปถังขยะ กู้คืนได้", "Moves to Trash and can be restored."), t("ลบ", "Delete"),
        { askDel = false; Store.deleteCollateral(old.id); toast(t("ลบแล้ว", "Deleted")); Nav.pop() }, { askDel = false })
    if (pickDebtor) AlertDialog(onDismissRequest = { pickDebtor = false }, title = { Text(t("เลือกลูกหนี้", "Pick a debtor")) },
        text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) { Store.debtors.forEach { d -> Txt(d.name, 16, false, modifier = Modifier.fillMaxWidth().clickable { debtorId = d.id; loanId = ""; pickDebtor = false }.padding(vertical = 10.dp)) } } },
        confirmButton = {}, dismissButton = { TextButton(onClick = { pickDebtor = false }) { Text(t("ปิด", "Close")) } })
}
