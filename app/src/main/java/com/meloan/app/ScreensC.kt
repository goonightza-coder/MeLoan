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
    Page(t("แจ้งเตือน", "Alerts"), bell = false) {
        Chips(listOf(t("ทั้งหมด", "All"), t("เกินกำหนด", "Overdue"), t("ใกล้ครบ/วันนี้", "Due soon")), f) { f = it }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF3E0)).padding(14.dp).clickable { Nav.push(Screen.FollowUp) }) {
            Txt(t("สรุปติดตามประจำวัน", "Daily follow-up summary"), 13, false, P.text2)
            Txt(t("วันนี้ต้องติดตาม ${sum.follow} ราย", "${sum.follow} to follow up today"), 18, true, P.orange)
            Txt(t("ครบวันนี้ ${sum.dueToday} · เกินกำหนด ${sum.overdue} · ใกล้ครบ ${sum.soon}", "Due ${sum.dueToday} · overdue ${sum.overdue} · soon ${sum.soon}"), 13, false, P.text2)
        }
        Gap(10)
        if (shown.isEmpty()) Txt(t("ไม่มีรายการที่ต้องติดตาม", "Nothing to follow up"), 15, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
        shown.forEach { a ->
            val col = when (a.rank) { 0 -> P.red; 1 -> P.orange; else -> P.blue }
            val title = when (a.rank) { 0 -> t("เลยกำหนด ${a.st.daysOverdue} วัน", "${a.st.daysOverdue} days overdue"); 1 -> t("ครบกำหนดวันนี้", "Due today"); else -> t("อีก ${a.st.inst.due - today} วันครบกำหนด", "Due in ${a.st.inst.due - today} days") }
            Row(Modifier.card(12.dp).clickable { Nav.push(Screen.DebtorDetail(a.debtor.id)) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(shortName(a.debtor.name), 15, true, maxLines = 1)
                    Txt(title + " · ฿" + Fmt.money(a.st.unpaid) + t(" · งวด ", " · #") + a.st.inst.no, 12, true, col, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                SoftPill(when (a.rank) { 0 -> t("ค้างชำระ", "Overdue"); 1 -> t("ครบวันนี้", "Today"); else -> t("ใกล้ครบ", "Soon") }, col)
            }
            Gap(8)
        }
val got = pays.filter { !it.voided && today - Calc.dayOf(it.at) in 0..1 }.sortedByDescending { it.at }.take(5)
        if (f == 0 && got.isNotEmpty()) {
            SecHead(t("รับเงินล่าสุด", "Recently received"))
            got.forEach { p ->
                val who = Store.loan(p.loanId)?.let { Store.debtor(it.debtorId) }?.let { shortName(it.name) } ?: "-"
                Row(Modifier.card(12.dp).clickable { Nav.push(Screen.Receipt(p.id)) }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Txt("$who · ฿" + Fmt.money(p.amount), 15, true, maxLines = 1); Txt(Fmt.dateTime(p.at) + t(" · บันทึกโดย ", " · by ") + p.by, 12, false, P.text2, maxLines = 1) }
                    SoftPill(t("รับเงินแล้ว", "Received"), P.green)
                }
                Gap(8)
            }
        }
        Txt(t("แตะรายการเพื่อเปิดลูกหนี้คนนั้น", "Tap an item to open the debtor"), 12, false, P.text2, Modifier.fillMaxWidth(), TextAlign.Center)
    }
}

// ================================================================ ติดตามหนี้ (ทุกสัญญาที่ยังไม่ปิด แยก 3 หมวด: ค้างชำระ / ครบวันนี้ / ยังไม่ถึงกำหนด)
private class FollowItem(val sum: Calc.LoanSummary, val debtor: Debtor, val name: String, val group: Int) {
    val states get() = sum.states
    /** งวดที่ถึงกำหนดแล้ว (ค้าง + วันนี้) */
    val dueStates get() = states.filter { it.kind == 2 || it.kind == 3 }
    val amount: java.math.BigDecimal get() = if (group == 2) sum.nextUnpaid?.unpaid ?: Calc.ZERO else dueStates.fold(Calc.ZERO) { a, s -> a + s.unpaid }
    val dueTotal: java.math.BigDecimal get() = dueStates.fold(Calc.ZERO) { a, s -> a + s.inst.amount }
    val duePaid: java.math.BigDecimal get() = dueStates.fold(Calc.ZERO) { a, s -> a + s.paidInst }
    val daysToNext: Int get() = ((sum.nextUnpaid?.inst?.due ?: Calc.today()) - Calc.today()).toInt()
}

@Composable
fun FollowUpScreen(only: Int = -1) {
    val ctx = LocalContext.current
    val loans = Store.loans.toList(); val pays = Store.payments.toList()
    val items = loans.map { Calc.summary(it, pays) }.filter { !it.closed && it.nextUnpaid != null }.mapNotNull { s ->
        val d = Store.debtor(s.loan.debtorId) ?: return@mapNotNull null
        val all = loans.filter { it.debtorId == d.id }.sortedBy { it.startDay }
        val name = shortName(d.name) + if (all.size > 1) " (${all.indexOfFirst { it.id == s.loan.id } + 1})" else ""
        val g = when { s.overdueAmount.signum() > 0 -> 0; s.dueTodayAmount.signum() > 0 -> 1; else -> 2 }
        FollowItem(s, d, name, g)
    }
    val groups = listOf(
        items.filter { it.group == 0 }.sortedByDescending { it.sum.maxDaysOverdue },
        items.filter { it.group == 1 }.sortedBy { it.name },
        items.filter { it.group == 2 }.sortedBy { it.daysToNext })
    val titles = listOf(t("ค้างชำระ", "Overdue"), t("ครบกำหนดวันนี้", "Due today"), t("ยังไม่ถึงกำหนด", "Upcoming"))
    val cols = listOf(P.red, P.blue, P.green)
    val bgs = listOf(Color(0xFFFDECEC), Color(0xFFE8F1FC), P.light)
    fun people(l: List<FollowItem>) = l.map { it.debtor.id }.toSet().size
    if (only in 0..1) {
        val list = groups[only]; val col = cols[only]
        Page(if (only == 0) t("ค้างชำระ", "Overdue") else t("ต้องเก็บวันนี้", "Due today")) {
            FixedFont {
                Column {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(if (only == 0) P.grad(0xFFFF7B7B, 0xFFD62F2F) else P.grad(0xFF5FA2FF, 0xFF1E5FD0)).padding(horizontal = 18.dp, vertical = 14.dp)) {
                        Txt(if (only == 0) t("ยอดค้างรวม", "Total overdue") else t("ครบกำหนดวันนี้", "Due today"), 13, false, Color.White.copy(alpha = 0.85f))
                        Txt("฿ " + Fmt.money(list.fold(Calc.ZERO) { a, i -> a + i.amount }), 26, true, Color.White, maxLines = 1)
                        Txt("${people(list)} " + t("ราย", "people") + " · ${list.size} " + t("สัญญา", "loans") +
                            (if (only == 0 && list.isNotEmpty()) t(" · ค้างนานสุด ", " · longest ") + list.first().sum.maxDaysOverdue + t(" วัน", "d") else ""),
                            12, true, Color.White, maxLines = 1)
                    }
                    Gap(12)
                    if (list.isEmpty()) Txt(if (only == 0) t("ไม่มีรายการค้าง เยี่ยมมาก", "Nothing overdue") else t("วันนี้ไม่มีรายการครบกำหนด", "Nothing due today"),
                        15, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
                    list.forEach { FollowCard(it, col, bgs[only], ctx); Gap(8) }
                }
            }
        }
        return
    }
    Page(t("ติดตามหนี้", "Follow up")) {
      FixedFont {
     Column {
        Row(Modifier.softCard().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(t("ค้างชำระ", "Overdue"), t("ครบวันนี้", "Today"), t("ยังไม่ถึงกำหนด", "Upcoming")).forEachIndexed { i, lab ->
                if (i > 0) Box(Modifier.width(1.dp).height(36.dp).background(Color(0xFFE3ECF8)))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt(lab, 12, false, P.text2, maxLines = 1)
                    Txt("${people(groups[i])} " + t("ราย", "ppl"), 18, true, cols[i], maxLines = 1)
                }
            }
        }
        Gap(12)
        if (items.isEmpty()) Txt(t("ไม่มีสัญญาที่ต้องติดตาม", "Nothing to follow up"), 15, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
        groups.forEachIndexed { gi, list ->
            if (list.isEmpty()) return@forEachIndexed
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bgs[gi]).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(titles[gi], 15, true, cols[gi], maxLines = 1)
                Txt("  ${people(list)} " + t("ราย", "ppl"), 13, false, P.text2, Modifier.weight(1f), maxLines = 1)
                Txt("฿ " + Fmt.money(list.fold(Calc.ZERO) { a, i -> a + i.amount }), 15, true, cols[gi], maxLines = 1)
            }
            Gap(8)
            list.forEach { it -> FollowCard(it, cols[gi], bgs[gi], ctx); Gap(8) }
            Gap(4)
        }
     }
      }
    }
}

@Composable
private fun SmallBtn(text: String, onClick: () -> Unit, modifier: Modifier, color: Color, outline: Boolean = false) {
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(if (outline) Color.White else color)
        .border(1.dp, if (outline) color.copy(alpha = 0.5f) else color, RoundedCornerShape(20.dp)).clickable { onClick() }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Txt(text, 13, true, if (outline) color else Color.White, maxLines = 1)
    }
}

@Composable
private fun FollowCard(it: FollowItem, col: Color, bg: Color, ctx: android.content.Context) {
    val s = it.sum
    val pill = when (it.group) { 0 -> t("ค้าง ${s.maxDaysOverdue} วัน", "${s.maxDaysOverdue}d late"); 1 -> t("ครบวันนี้", "Due today")
        else -> if (it.daysToNext <= 0) t("ครบวันนี้", "Today") else t("อีก ${it.daysToNext} วัน", "in ${it.daysToNext}d") }
    val paidN = s.states.count { st -> st.isPaid }
    val next = s.nextUnpaid
    Row(Modifier.fillMaxWidth().soft().height(IntrinsicSize.Min)) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(col))
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(it.name, 14, true, modifier = Modifier.weight(1f), maxLines = 1)
                Txt(pill, 11, true, col, Modifier.clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 9.dp, vertical = 3.dp), maxLines = 1)
            }
            Gap(2)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("฿ " + Fmt.money(it.amount), 18, true, if (it.group == 2) P.text else col, maxLines = 1)
                Spacer(Modifier.weight(1f))
                if (it.group == 0 && it.duePaid.signum() > 0) Txt(t("จ่ายแล้ว ฿", "Paid ฿") + Fmt.money(it.duePaid) + t(" จาก ฿", " of ฿") + Fmt.money(it.dueTotal), 12, false, P.text2, maxLines = 1)
                else Txt(if (s.loan.openEnded) t("จ่ายแล้ว $paidN งวด", "$paidN paid") else t("งวด ${next?.inst?.no ?: paidN}/${s.states.size}", "Inst. ${next?.inst?.no ?: paidN}/${s.states.size}"), 12, false, P.text2, maxLines = 1)
            }
            if (it.group == 0 && it.duePaid.signum() > 0 && it.dueTotal.signum() > 0) {
                Gap(6)
                val f = it.duePaid.toFloat() / it.dueTotal.toFloat()
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFE3ECF8))) {
                    Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).fillMaxHeight().background(P.green))
                }
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(Color(0xFFE3ECF8)))
            Row {
                listOf(t("ต้น", "Principal") to "฿ " + Fmt.money(Calc.r2(s.loan.principal)),
                    t("ดอกเบี้ย", "Rate") to Calc.monthlyRate(s.loan.ratePct, s.loan.freq).stripTrailingZeros().toPlainString() + t("%/เดือน", "%/mo"),
                    t("ดอกเบี้ย/งวด", "Interest/inst.") to "฿ " + Fmt.money(next?.inst?.interest ?: Calc.periodInterest(s.loan))).forEach { (l, v) ->
                    Column(Modifier.weight(1f)) { Txt(l, 10, false, P.text2, maxLines = 1); Txt(v, 12, true, maxLines = 1) }
                }
            }
            Gap(8)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallBtn(t("โทร", "Call"), { if (it.debtor.phone.isNotBlank()) ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + it.debtor.phone)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else toast(t("ไม่มีเบอร์", "No phone number")) },
                    Modifier.weight(1f), col)
                SmallBtn(t("รับเงิน", "Receive"), { Nav.push(Screen.ReceiveDue(s.loan.id)) }, Modifier.weight(1f), P.green, outline = true)
                SmallBtn(t("ดูสัญญา", "Contract"), { Nav.push(Screen.DebtorDetail(it.debtor.id, 0)) }, Modifier.weight(1f), P.text2, outline = true)
            }
        }
    }
}

// ================================================================ หลักประกัน
@Composable
fun CollateralsScreen() {
    var f by remember { mutableStateOf(0) }
    val opts = listOf(t("ทั้งหมด", "All")) + Fmt.collTypes.map { Fmt.collType(it) }
    val list = Store.collaterals.filter { f == 0 || it.type == Fmt.collTypes[f - 1] }
    Page(t("หลักประกัน", "Collateral"), fab = { Nav.push(Screen.CollateralForm(null, null)) }) {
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
