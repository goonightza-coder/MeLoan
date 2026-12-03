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
import androidx.compose.foundation.layout.fillMaxHeight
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
    Page(t("หน้าหลัก", "Home"), back = false, nav = 0, fab = { menu = true }, fabSpace = false, scroll = false) {
      FixedFont {
       // พอดีหน้าเดียว: การ์ดแต่ละใบยืดตามความสูงจอ (weight) ไม่ต้องเลื่อน
       Column(Modifier.fillMaxSize().padding(bottom = 4.dp)) {
        val capLeft = Calc.available(Calc.capitalTotal(capList, exps), st.principalLeft)
        val profLeft = Calc.profitRemaining(loans, pays, capList, exps)
        val soft = Color(0xFFBFE8D0); val line = Color(0xFF3F8F69)
        Column(Modifier.fillMaxWidth().weight(1.35f).clip(RoundedCornerShape(20.dp)).background(P.dark).clickable { Nav.push(Screen.Capital) }.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceEvenly) {
            if (capList.isEmpty() && profLeft.signum() == 0) {
                Txt(t("ยังไม่ได้ตั้งเงินทุน: แตะเพื่อใส่เงินทุนสำหรับปล่อย", "No capital yet: tap to add"), 15, true, Color.White)
            } else {
                Column {
                    Txt(t("เงินรวมคงเหลือ", "Total funds left"), 13, false, soft)
                    Txt("฿ " + Fmt.money(capLeft + profLeft), 30, true, Color.White, maxLines = 1)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(line))
                SplitRow(t("เงินต้นคงเหลือ", "Principal left"), "฿ " + Fmt.money(capLeft), Color.White,
                    t("กำไรคงเหลือ", "Profit left"), "฿ " + Fmt.money(profLeft), Color(0xFFFFE08A), soft, line, compact = true)
            }
        }
        Gap(8)
        HomeLabel(t("กระเป๋าเงิน", "Wallets"), t("จัดการ ›", "Manage ›"), P.green) { Nav.push(Screen.Wallets) }
        HomeWalletStrip()
        Gap(8)
        val mi = Calc.monthInterest(loans, pays)
        HomeLabel(t("ดอกเบี้ยที่ต้องเก็บเดือนนี้", "Interest due this month"), monthLabel)
        Column(Modifier.softCard().weight(1.1f).padding(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceEvenly) {
            Txt("฿ " + Fmt.money(mi.total), 22, true, maxLines = 1)
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE8EEEA)))
            SplitRow(t("เก็บแล้ว", "Collected"), "฿ " + Fmt.money(mi.collected), P.green, t("ยังไม่ได้เก็บ", "Pending"), "฿ " + Fmt.money(mi.pending), P.orange, compact = true)
        }
        Gap(8)
        HomeLabel(t("ติดตามเงิน", "Collections"))
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DueTile(t("ต้องเก็บวันนี้", "Due today"), st.dueTodayCount, st.dueToday, P.blue, Color(0xFFE8F1FC), Modifier.weight(1f).fillMaxHeight())
            DueTile(t("ค้างชำระ", "Overdue"), st.overdueCount, st.overdue, P.red, Color(0xFFFDECEC), Modifier.weight(1f).fillMaxHeight())
        }
        Gap(8)
        HomeLabel(t("รายจ่าย", "Expenses"), monthLabel)
        // ปล่อยฝั่งขวาว่างให้ปุ่ม +
        Column(Modifier.softCard().weight(0.75f).clickable { Nav.push(Screen.Expenses) }.padding(horizontal = 18.dp, vertical = 6.dp), verticalArrangement = Arrangement.Center) {
            Txt(t("รายจ่ายเดือนนี้", "This month"), 12, false, P.text2, maxLines = 1)
            Txt("฿ " + Fmt.money(Calc.expenseSum(Calc.expensesOfMonth(exps, YearMonth.now()))), 20, true, P.red, maxLines = 1)
        }
       }
      }
    }
    if (menu) {
        androidx.compose.material3.AlertDialog(onDismissRequest = { menu = false }, title = { androidx.compose.material3.Text(t("เพิ่มรายการ", "Add")) },
            text = {
                Column {
                    PBtn(t("ปล่อยเงิน", "New loan"), { menu = false; Nav.push(Screen.Debtors(true)) }, Modifier.fillMaxWidth()); Gap(8)
                    PBtn(t("บันทึกรายจ่าย", "Add expense"), { menu = false; Nav.push(Screen.ExpenseForm()) }, Modifier.fillMaxWidth(), P.red, outline = true)
                }
            },
            confirmButton = {})
    }
}

@Composable
private fun HomeLabel(title: String, right: String? = null, rightColor: Color = P.text2, onRight: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, 13, true, P.text2, Modifier.weight(1f), maxLines = 1)
        if (right != null) Txt(right, 13, onRight != null, rightColor, if (onRight != null) Modifier.clickable { onRight() } else Modifier)
    }
}

@Composable
private fun DueTile(label: String, count: Int, amount: BigDecimal, color: Color, bg: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(bg).clickable { Nav.push(Screen.FollowUp) }.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceEvenly) {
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
    var sort by remember { mutableStateOf(0) }   // 0 กำไรมากสุด 1 คงค้างมากสุด 2 ชื่อ
    val all = Store.views()
    val filtered = all.filter { v -> q.isBlank() || v.debtor.name.contains(q, true) || v.debtor.phone.contains(q) }
    val profits = filtered.associate { it.debtor.id to it.profit }
    val lateInt = filtered.associate { v -> v.debtor.id to v.sums.fold(Calc.ZERO) { a, s -> a + Calc.overdueInterest(s) } }
    val list = when (sort) {
        0 -> filtered.sortedByDescending { profits[it.debtor.id] ?: Calc.ZERO }
        1 -> filtered.sortedByDescending { lateInt[it.debtor.id] ?: Calc.ZERO }
        else -> filtered.sortedBy { it.debtor.name }
    }
    val sumProfit = all.fold(Calc.ZERO) { a, v -> a + v.profit }
    val sumLeft = all.fold(Calc.ZERO) { a, v -> a + v.outstanding }
    Page(if (pick) t("เลือกลูกหนี้", "Pick a debtor") else t("ลูกหนี้", "Debtors"), back = pick, nav = if (pick) null else 3,
        bottom = if (pick) null else ({ TotalBar(t("รวม ${all.size} ราย", "Total ${all.size}"), t("สัญญา ", "Loans ") + all.sumOf { it.sums.size },
            t("กำไรที่ได้รวม", "Total profit"), "+฿ " + Fmt.money(sumProfit), P.green) }),
        fab = if (pick) null else ({ Nav.push(Screen.DebtorForm(null)) })) {
        Field(t("ค้นหาชื่อหรือเบอร์", "Search name or phone"), q, { q = it })
        if (!pick) {
            val sorts = listOf(t("เรียง: กำไรมากสุด", "Sort: profit"), t("เรียง: ดอกค้างมากสุด", "Sort: overdue interest"), t("เรียง: ชื่อ", "Sort: name"))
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
                FixedFont {
                    Column {
                        val wd = listOf(2.7f, 1.25f, 1.7f, 1.6f, 2.05f)
                        GridHead(listOf(t("ลูกหนี้", "Debtor"), t("สัญญา", "Loans"), t("ต้นค้าง", "Prin. left"), t("ดอกค้าง", "Late int."), t("กำไร", "Profit")), wd, 2, padH = 4)
                        list.forEachIndexed { k, v ->
                            val late = lateInt[v.debtor.id] ?: Calc.ZERO
                            val prin = v.sums.fold(Calc.ZERO) { a, s -> a + s.principalOutstanding }   // เงินต้นที่ยังไม่ได้คืน
                            val pr = profits[v.debtor.id] ?: Calc.ZERO
                            GridRow(k % 2 == 1, wd, 2, listOf(
                                { Txt(shortName(v.debtor.name), 12, true, maxLines = 2) },
                                { Txt("${v.sums.size}", 12, false, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center, maxLines = 1) },
                                { FitTxt(if (prin.signum() > 0) money0(prin) else "-", 12, color = if (prin.signum() > 0) P.text else P.text2) },
                                { FitTxt(if (late.signum() > 0) money0(late) else "-", 12, true, if (late.signum() > 0) P.red else P.text2) },
                                { FitTxt(if (!v.hasLoans) "-" else (if (pr.signum() < 0) "-" else "+") + money0(pr.abs()), 12, true, if (pr.signum() < 0) P.red else P.green) }
                            ), padH = 4) { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }
                        }
                    }
                }
            }
            Gap(72)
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
        // รูปเดิมไม่ลบทิ้ง (เก็บไว้ย้อนดูได้ เจ้าของล้างเองได้ที่ "พื้นที่เก็บข้อมูล")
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
        Txt(t("ซิงค์กับระบบออนไลน์ เห็นได้เฉพาะผู้ใช้ที่ได้รับเชิญ", "Synced online, visible only to invited users"), 12, false, P.text2)
        if (old != null) {
            if (Cloud.canManage) Gap(12)
            if (Cloud.canManage) PBtn(t("ลบลูกหนี้", "Delete debtor"), { askDelete = true }, Modifier.fillMaxWidth(), P.red, outline = true)
        }
    }
    if (askDelete && old != null) {
        val nl = (Store.loans + Store.voidedLoans).count { it.debtorId == old.id }
        Confirm(t("ลบลูกหนี้?", "Delete debtor?"), (if (nl > 0) t("สัญญา $nl สัญญา พร้อมใบเสร็จและหลักประกันจะถูกลบไปด้วย ", "$nl loan(s) with their receipts and collateral are deleted too. ") else "") +
            t("ทั้งหมดย้ายไปถังขยะ กู้คืนได้ทั้งชุด", "Everything moves to Trash and can be restored together."), t("ลบ", "Delete"),
            { askDelete = false; if (Store.deleteDebtor(old.id)) { toast(t("ลบแล้ว", "Deleted")); Nav.pop(); if (Nav.stack.lastOrNull() is Screen.DebtorDetail) Nav.pop() } }, { askDelete = false })
    }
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

