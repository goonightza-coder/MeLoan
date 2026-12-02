package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// ================================================================ ประวัติการแก้ไข (2.14)
fun auditCatName(c: String) = when (c) {
    "pay" -> t("เงินรับ", "Payments"); "exp" -> t("รายจ่าย", "Expenses"); "wallet" -> t("กระเป๋า/โอน", "Wallets"); "cap" -> t("เงินทุน", "Capital")
    "loan" -> t("สัญญา", "Loans"); "debtor" -> t("ลูกหนี้", "Debtors"); "coll" -> t("หลักประกัน", "Collateral"); else -> t("ตั้งค่า", "Settings")
}
fun auditActName(a: String) = when (a) {
    "add" -> t("เพิ่ม", "Added"); "edit" -> t("แก้ไข", "Edited"); "void" -> t("ยกเลิก", "Voided"); "del" -> t("ลบ", "Deleted"); else -> t("กู้คืน", "Restored")
}
private fun actColor(a: String) = when (a) { "add" -> P.green; "edit" -> P.orange; "void", "del" -> P.red; else -> P.blue }
private fun actGroupName(g: String) = if (g == "del") t("ลบ/ยกเลิก", "Deleted/voided") else auditActName(g)

/** แถวปุ่มกรอง: ปุ่มแรก "ทั้งหมด" = ค่าว่าง */
@Composable
private fun FilterChips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) ->
            val on = key == selected
            Txt(label, 13, true, if (on) Color.White else P.text2,
                Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) P.green else Color.White).border(1.dp, if (on) P.green else P.line, RoundedCornerShape(18.dp))
                    .clickable { onSelect(key) }.padding(horizontal = 13.dp, vertical = 7.dp), maxLines = 1)
        }
    }
}

private fun dayOfMs(ms: Long): Long = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
private fun timeOf(ms: Long): String = Fmt.dateTime(ms).substringAfter(" ")
private fun dayHead(day: Long): String {
    val today = LocalDate.now().toEpochDay()
    return when (day) { today -> t("วันนี้ · ", "Today · "); today - 1 -> t("เมื่อวาน · ", "Yesterday · "); else -> "" } + Fmt.date(day)
}

@Composable
fun AuditLogScreen() {
    var q by remember { mutableStateOf("") }
    var act by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("") }
    var who by remember { mutableStateOf("") }
    val size = Store.audit.size
    val all = remember(size) { Store.audit.toList().asReversed() }
    val people = remember(size) { all.map { it.who }.filter { it.isNotBlank() }.distinct() }
    val shown = remember(size, q, act, cat, who) { all.filter { Audit.matches(it, act, cat, who, q) } }
    val actCounts = remember(size, q, cat, who) { Audit.countBy(all.filter { Audit.matches(it, "", cat, who, q) }) { Audit.actGroup(Audit.actOf(it)) } }
    val catCounts = remember(size, q, act, who) { Audit.countBy(all.filter { Audit.matches(it, act, "", who, q) }) { Audit.catOf(it) } }
    val groups = remember(shown) { shown.groupBy { dayOfMs(it.at) }.toList() }
    Page(t("ประวัติการแก้ไข", "Audit log"), scroll = false, bell = false) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Field(t("ค้นหา ชื่อลูกหนี้ เลขใบเสร็จ", "Search name, receipt no."), q, { q = it })
                Txt(t("1. การกระทำ", "1. Action"), 13, true, P.text2, Modifier.padding(start = 2.dp, bottom = 6.dp))
                FilterChips(listOf("" to t("ทั้งหมด ", "All ") + actCounts.values.sum()) + Audit.ACT_GROUPS.map { it to actGroupName(it) + " " + (actCounts[it] ?: 0) }, act) { act = it }
                Txt(t("2. ประเภทข้อมูล", "2. Data type"), 13, true, P.text2, Modifier.padding(start = 2.dp, bottom = 6.dp))
                FilterChips(listOf("" to t("ทั้งหมด ", "All ") + catCounts.values.sum()) + Audit.CATS.filter { (catCounts[it] ?: 0) > 0 || it == cat }.map { it to auditCatName(it) + " " + (catCounts[it] ?: 0) }, cat) { cat = it }
                if (people.size > 1 || who.isNotEmpty()) {
                    Txt(t("3. ผู้ทำ", "3. By"), 13, true, P.text2, Modifier.padding(start = 2.dp, bottom = 6.dp))
                    FilterChips(listOf("" to t("ทุกคน", "Everyone")) + people.map { it to it }, who) { who = it }
                }
                Txt(t("เจอ ${shown.size} รายการ · ใหม่ไปเก่า · เก็บทุกรายการ ลบไม่ได้", "${shown.size} entries · newest first · kept forever"), 12, false, P.text2, Modifier.padding(start = 2.dp, bottom = 8.dp))
                if (shown.isEmpty()) Txt(t("ไม่มีรายการ", "No entries"), 14, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
            }
            groups.forEach { (day, list) ->
                item(key = "h$day") { Txt(dayHead(day), 14, true, P.text2, Modifier.padding(start = 2.dp, top = 6.dp, bottom = 6.dp)) }
                items(list) { a -> AuditCard(a); Spacer(Modifier.padding(top = 8.dp)) }
            }
            item { Spacer(Modifier.padding(top = 24.dp)) }
        }
    }
}

@Composable
private fun AuditCard(a: AuditEntry) {
    val c = Audit.catOf(a); val ac = Audit.actOf(a)
    Column(Modifier.card(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(timeOf(a.at) + "  ·  " + auditCatName(c), 12, false, P.text2, Modifier.weight(1f), maxLines = 1)
            Txt(a.who, 12, true, P.text2, maxLines = 1)
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(a.action, 15, true, P.text, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            SoftPill(auditActName(ac), actColor(ac))
        }
        a.details.filter { Cloud.isOwner || !(it.value.startsWith("฿") || (it.after?.startsWith("฿") ?: false)) }.forEach { d ->
            Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.Top) {
                Txt(d.label, 13, false, P.text2, Modifier.width(104.dp))
                if (d.after == null) Txt(d.value, 13, false, P.text, Modifier.weight(1f))
                else Column(Modifier.weight(1f)) {
                    Txt(t("เดิม ", "was ") + d.value, 13, false, P.red)
                    Txt(t("ใหม่ ", "now ") + d.after, 13, true, P.green)
                }
            }
        }
    }
}

// ================================================================ ถังขยะ
@Composable
fun TrashScreen() {
    var ask by remember { mutableStateOf<TrashItem?>(null) }
    val list = Store.trash.toList().sortedByDescending { it.at }
    Page(t("ถังขยะ", "Trash"), bell = false) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF8E1)).padding(14.dp)) {
            Txt(t("เฉพาะเจ้าของเท่านั้นที่ดูและกู้คืนได้", "Only the owner can view and restore"), 14, true, Color(0xFF8A6D00))
            Txt(t("รายการที่ถูกลบจะมาอยู่ที่นี่ และเก็บไว้ตลอด ไม่มีการลบถาวร", "Deleted items stay here forever. Nothing is permanently deleted."), 12, false, Color(0xFF8A6D00))
        }
        Gap(10)
        if (list.isEmpty()) Txt(t("ถังขยะว่าง", "Trash is empty"), 14, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
        list.forEach { x ->
            Column(Modifier.card(14.dp)) {
                Txt(x.title, 16, true)
                Txt(x.sub, 13, false, P.text2)
                Txt(t("ลบโดย ", "Deleted by ") + x.who + " · " + Fmt.dateTime(x.at), 13, false, P.text2)
                Gap(8)
                PBtn(t("กู้คืน", "Restore"), { ask = x }, Modifier.width(160.dp))
            }
            Gap(10)
        }
    }
    ask?.let { x ->
        Confirm(t("กู้คืนรายการนี้?", "Restore this item?"), x.title, t("กู้คืน", "Restore"),
            { ask = null; if (Store.restore(x.id)) toast(t("กู้คืนแล้ว", "Restored")) else toast(t("กู้คืนไม่ได้", "Could not restore")) }, { ask = null })
    }
}
