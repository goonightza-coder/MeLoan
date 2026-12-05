package com.meloan.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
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
    Column(modifier.soft().clickable(enabled = onClick != null) { onClick?.invoke() }.padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(color)); Box(Modifier.size(6.dp))
            Txt(label, 11, true, color, maxLines = 1)
        }
        Gap(8); Txt(big, 22, true); Txt(sub, 13, false, P.text2)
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
                drawRoundRect(Color(0xFF0E9A55), Offset(x, size.height - h1), Size(bw, h1.coerceAtLeast(2f)), CornerRadius(6f, 6f))
                drawRoundRect(Color(0xFFF07C16), Offset(x + bw + 6f, size.height - h2), Size(bw, h2.coerceAtLeast(2f)), CornerRadius(6f, 6f))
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
    val all = Store.views()
    val filtered = all.filter { v -> q.isBlank() || v.debtor.name.contains(q, true) || v.debtor.phone.contains(q) }
    if (pick) {
        Page(t("เลือกลูกหนี้", "Pick a debtor"), bell = false) {
            Field(t("พิมพ์ชื่อเพื่อค้นหา", "Type a name to search"), q, { q = it })
            if (filtered.isEmpty()) Txt(t("ยังไม่มีรายชื่อ", "No debtors yet"), 16, false, P.text2, Modifier.padding(24.dp).fillMaxWidth(), TextAlign.Center)
            filtered.sortedBy { it.debtor.name }.forEach { v ->
                Row(Modifier.card(14.dp).clickable { Nav.replace(Screen.LoanForm(v.debtor.id)) }, verticalAlignment = Alignment.CenterVertically) {
                    Avatar(v.debtor.photo, v.debtor.name, 52); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(v.debtor.name, 18, true, maxLines = 1)
                        Txt(if (v.outstanding.signum() > 0) t("ยังเหลือ ฿", "Left ฿") + money0(v.outstanding) else t("ไม่มียอดค้าง", "Nothing owed"), 14, false, P.text2, maxLines = 1)
                    }
                    Txt(t("เลือก ›", "Pick ›"), 16, true, P.primary)
                }
                Gap(10)
            }
            Gap(6)
            EBtn(t("+ เพิ่มลูกหนี้ใหม่", "+ New debtor"), { Nav.push(Screen.DebtorForm(null)) }, Modifier.fillMaxWidth(), kind = 2)
        }
        return
    }
    // หนึ่งการ์ดต่อหนึ่งสัญญา (คนเดียวกันหลายสัญญาแยกการ์ด)  0 ต้องเก็บวันนี้  1 รอถึงวันชำระ  2 ค้างชำระ  3 ทั้งหมด
    val rows = filtered.flatMap { v -> v.sums.map { v to it } }
    val today = rows.filter { (_, s) -> !s.closed && s.states.none { it.kind == 3 } && s.states.any { it.kind == 2 } }.sortedBy { it.first.debtor.name }
    val waiting = rows.filter { (_, s) -> !s.closed && s.states.none { it.kind == 2 || it.kind == 3 } }.sortedBy { it.second.nextUnpaid?.inst?.due ?: Long.MAX_VALUE }
    val late = rows.filter { (_, s) -> !s.closed && s.states.any { it.kind == 3 } }.sortedByDescending { it.second.maxDaysOverdue }
    val everyone = rows.sortedWith(compareBy({ it.first.debtor.name }, { it.second.loan.startDay }))
    val noLoans = filtered.filter { !it.hasLoans }.sortedBy { it.debtor.name }
    val groups = listOf(today, waiting, late, everyone)
    var tab by remember { mutableStateOf(-1) }
    var confirm by remember { mutableStateOf<Pair<Store.DebtorView, Calc.LoanSummary>?>(null) }
    val cur = if (tab >= 0) tab else (0..2).firstOrNull { groups[it].isNotEmpty() } ?: 3
    val list = groups[cur]
    fun people(l: List<Pair<Store.DebtorView, Calc.LoanSummary>>) = l.map { it.first.debtor.id }.toSet().size
    Page(t("ลูกหนี้", "Debtors"), back = false, nav = 1, bottom = {
        Row(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EBtn(t("+ เพิ่มลูกหนี้", "+ Debtor"), { Nav.push(Screen.DebtorForm(null)) }, Modifier.weight(1f), kind = 2)
            EBtn(t("+ ปล่อยกู้ใหม่", "+ New loan"), { Nav.push(Screen.Debtors(true)) }, Modifier.weight(1f), kind = 1)
        }
    }) {
        Field(t("พิมพ์ชื่อเพื่อค้นหา", "Type a name to search"), q, { q = it })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(Triple(t("ต้องเก็บวันนี้", "Due today"), today.size, P.blue), Triple(t("รอถึงวันชำระ", "Waiting"), waiting.size, P.green),
                Triple(t("ค้างชำระ", "Overdue"), late.size, P.red), Triple(t("ทั้งหมด", "All"), everyone.size + noLoans.size, P.text)).forEachIndexed { i, (l, n, c) ->
                val on = cur == i
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) c else Color.White)
                    .border(2.dp, if (on) c else Color(0xFFD5DEEC), RoundedCornerShape(16.dp)).clickable { tab = i }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt("$n", 20, true, if (on) Color.White else c, maxLines = 1)
                    FitTxt(l, 11, true, if (on) Color.White else c)
                }
            }
        }
        Gap(10)
        val dueSum = { l: List<Pair<Store.DebtorView, Calc.LoanSummary>> -> l.fold(Calc.ZERO) { a, (_, s) -> a + s.overdueAmount + s.dueTodayAmount } }
        val head = when (cur) {
            0 -> t("ครบกำหนดวันนี้ ${list.size} สัญญา (${people(list)} คน) · รวม ฿", "${list.size} due today · ฿") + money0(dueSum(list))
            1 -> t("ยังไม่ถึงกำหนด ${list.size} สัญญา · เรียงตามวันที่ใกล้สุด", "${list.size} not yet due · soonest first")
            2 -> t("ค้างชำระ ${list.size} สัญญา (${people(list)} คน) · รวม ฿", "${list.size} overdue · ฿") + money0(dueSum(list))
            else -> t("ทั้งหมด ${list.size} สัญญา · ลูกหนี้ ${filtered.size} คน", "${list.size} loans · ${filtered.size} debtors")
        }
        Txt(head, 13, true, P.text2, Modifier.padding(start = 4.dp, bottom = 8.dp))
        if (list.isEmpty() && (cur != 3 || noLoans.isEmpty())) Txt(when (cur) { 0 -> t("วันนี้ไม่มีสัญญาที่ครบกำหนด", "Nothing due today"); 1 -> t("ไม่มีรายการ", "Nothing here"); 2 -> t("ไม่มีสัญญาค้างชำระ", "Nothing overdue"); else -> t("ยังไม่มีรายชื่อ", "No debtors yet") },
            15, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
        if (list.isNotEmpty()) { LoanTable(list) { confirm = it }; Gap(10) }
        if (cur == 3) noLoans.forEach { v ->
            Row(Modifier.card(12.dp).clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }, verticalAlignment = Alignment.CenterVertically) {
                Avatar(v.debtor.photo, v.debtor.name, 42); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) { Txt(v.debtor.name, 16, true, maxLines = 1); Txt(t("ยังไม่มีสัญญา", "No loans yet"), 12, true, P.text2) }
                Txt("›", 22, true, Color(0xFFB4C0D4))
            }
            Gap(10)
        }
        Txt(t("ดูแบบตารางรายเดือน  ›", "Monthly table view  ›"), 14, true, P.primary,
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { Nav.push(Screen.MonthTable) }.padding(10.dp), TextAlign.Center)
    }
    confirm?.let { (v, s) -> QuickPayConfirm(v, s) { confirm = null } }
}

/** งวดที่จะรับเมื่อกด "จ่ายแล้ว": งวดที่ถึงกำหนดแล้วทั้งหมด ถ้าไม่มีใช้งวดถัดไป (จ่ายล่วงหน้า) */
private fun quickTargets(s: Calc.LoanSummary, day: Long): List<Calc.InstState> {
    val open = Calc.states(s.loan, Store.payments.toList(), day).filter { !it.isPaid }
    return open.filter { it.inst.due <= day }.ifEmpty { open.take(1) }
}

@Composable
private fun QuickPayConfirm(v: Store.DebtorView, s: Calc.LoanSummary, onClose: () -> Unit) {
    val day = Calc.today()
    val targets = quickTargets(s, day)
    val amt = targets.fold(Calc.ZERO) { a, st -> a + st.unpaid + st.penaltyDue }
    val wallet = walletForChannel(0, defaultWallet())
    var busy by remember { mutableStateOf(false) }
    val late = targets.count { it.kind == 3 }
    androidx.compose.material3.AlertDialog(onDismissRequest = onClose, containerColor = Color.White, shape = RoundedCornerShape(24.dp),
        title = { Txt(t("ยืนยัน ", "Confirm ") + shortName(v.debtor.name) + t(" จ่ายแล้ว?", " paid?"), 18, true) },
        text = {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFF5F8FD)).padding(14.dp)) {
                listOf(Triple(t("สัญญา", "Loan"), t("สัญญา ", "Loan ") + loanNo(s.loan) + (if (late > 0) t(" · ค้าง $late งวด", " · $late late") else ""), P.text),
                    Triple(t("ยอดที่รับ", "Amount"), "฿ " + Fmt.money(amt), P.green),
                    Triple(t("รับเป็น", "As"), payChannels()[0] + " · " + walletLabel(wallet), P.text),
                    Triple(t("วันที่", "Date"), t("วันนี้ ", "Today ") + Fmt.date(day), P.text)).forEach { (k, x, c) ->
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(k, 13, false, P.text2, Modifier.width(72.dp)); FitTxt(x, 14, true, c, Modifier.weight(1f), TextAlign.End)
                    }
                }
                Gap(6)
                Txt(t("ถ้ายอดหรือช่องทางไม่ตรง กด \"ใส่ยอดเอง\" แทน", "If the amount or channel differs, use \"Enter amount\""), 12, false, P.text2)
            }
        },
        confirmButton = {
            EBtn(t("ยืนยัน จ่ายแล้ว", "Confirm paid"), {
                if (busy || amt.signum() <= 0) return@EBtn
                busy = true
                val at = System.currentTimeMillis()
                var left = amt; var lastId = ""
                for (st in targets) {
                    val part = left.min(st.unpaid + st.penaltyDue); if (part.signum() <= 0) continue
                    val p = Payment(Store.id(), s.loan.id, st.inst.no, part, part.min(st.penaltyDue), at, payChannels()[0], "", App.prefs.ownerName.value, Store.nextReceiptNo(day), wallet = wallet)
                    Store.addPayment(p); lastId = p.id; left -= part
                }
                onClose()
                if (lastId.isNotEmpty()) { toast(t("บันทึกรับเงินแล้ว", "Payment recorded")); Nav.push(Screen.Receipt(lastId)) }
            }, Modifier.width(150.dp), kind = 0, height = 44, size = 14)
        },
        dismissButton = { EBtn(t("ยกเลิก", "Cancel"), onClose, Modifier.width(100.dp), kind = 3, height = 44, size = 14) })
}

@Composable
private fun LoanTable(rows: List<Pair<Store.DebtorView, Calc.LoanSummary>>, onPaid: (Pair<Store.DebtorView, Calc.LoanSummary>) -> Unit) {
    val wd = listOf(2.45f, 1.4f, 0.75f, 1.4f, 1.4f, 1.8f)
    val today = Calc.today()
    Column(Modifier.fillMaxWidth().soft(18.dp).clip(RoundedCornerShape(18.dp))) {
        FixedFont {
            Column {
                Row(Modifier.fillMaxWidth().background(P.light).padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(t("ลูกหนี้ / สัญญา", "Debtor / loan"), t("ยอดกู้", "Loan"), t("ดอก", "Rate"), t("จ่ายแล้ว", "Paid"), t("คงค้าง", "Left"), t("ต้องจ่าย", "Due")).forEachIndexed { i, h ->
                        Box(Modifier.weight(wd[i]).padding(horizontal = 2.dp), contentAlignment = if (i == 0) Alignment.CenterStart else Alignment.Center) { FitTxt(h, 11, true, P.primary) }
                    }
                }
                rows.forEachIndexed { k, pair ->
                    val (v, s) = pair
                    val l = s.loan
                    val lateN = s.states.count { it.kind == 3 }
                    val next = s.nextUnpaid
                    val (st, col) = when {
                        s.closed -> t("ปิดแล้ว", "Closed") to P.blue
                        lateN > 0 -> t("เลย ${s.maxDaysOverdue} วัน", "${s.maxDaysOverdue}d late") to P.red
                        s.states.any { it.kind == 2 } -> t("ครบวันนี้", "Due today") to P.orange
                        next != null -> (if (next.inst.due - today == 1L) t("พรุ่งนี้", "Tomorrow") else t("อีก ${next.inst.due - today} วัน", "in ${next.inst.due - today}d")) to P.green
                        else -> "-" to P.text2
                    }
                    val due = s.overdueAmount + s.dueTodayAmount
                    val showDue = if (due.signum() > 0) due else next?.unpaid
                    if (k > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEEF2F8)))
                    Row(Modifier.fillMaxWidth().background(if (k % 2 == 1) Color(0xFFF7FAFE) else Color.White)
                        .clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }.padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(wd[0]).padding(horizontal = 2.dp)) {
                            Txt(v.debtor.name, 13, true, maxLines = 2)
                            Txt(t("สัญญา ", "Loan ") + loanNo(l) + " · " + st, 10, true, col, maxLines = 1)
                        }
                        val cell: @Composable (Int, String, Color, Boolean) -> Unit = { i, x, c, b ->
                            Box(Modifier.weight(wd[i]).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) { FitTxt(x, 12, b, c) }
                        }
                        cell(1, money0(l.principal), P.text, false)
                        cell(2, Calc.monthlyRate(l.ratePct, l.freq).stripTrailingZeros().toPlainString() + "%", P.text, false)
                        cell(3, money0(s.received + s.penaltyReceived), P.green, true)
                        cell(4, money0(s.outstanding), if (s.outstanding.signum() > 0) P.red else P.green, true)
                        Column(Modifier.weight(wd[5]).padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (!s.closed && showDue != null) {
                                FitTxt(money0(showDue), 13, true, if (due.signum() > 0) col else P.text)
                                Gap(4)
                                Box(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(15.dp)).background(P.grad(0xFF2FD18A, 0xFF0E9A55))
                                    .clickable { onPaid(pair) }, contentAlignment = Alignment.Center) { FitTxt(t("จ่ายแล้ว", "Paid"), 11, true, Color.White) }
                            } else FitTxt("-", 12, false, P.text2)
                        }
                    }
                }
            }
        }
    }
    Txt(t("แตะชื่อเพื่อดูรายละเอียด · ปุ่มเขียว = บันทึกว่าจ่ายแล้ว", "Tap a name for details · green = mark paid"), 11, false, P.text2, Modifier.fillMaxWidth().padding(top = 6.dp), TextAlign.Center)
}

@Composable
private fun LoanRowCard(v: Store.DebtorView, s: Calc.LoanSummary, onPaid: () -> Unit) {
    val l = s.loan
    val today = Calc.today()
    val lateN = s.states.count { it.kind == 3 }
    val next = s.nextUnpaid
    val (line, col) = when {
        s.closed -> t("ปิดสัญญาแล้ว · จ่ายครบ", "Closed · fully paid") to P.blue
        lateN > 0 -> t("ค้าง $lateN งวด · เลยกำหนดมา ${s.maxDaysOverdue} วัน", "$lateN late · ${s.maxDaysOverdue} days overdue") to P.red
        s.states.any { it.kind == 2 } -> t("ครบกำหนดวันนี้", "Due today") to P.orange
        next != null -> (t("งวดต่อไป ", "Next ") + Fmt.date(next.inst.due) + t(" · อีก ${next.inst.due - today} วัน", " · in ${next.inst.due - today} days")) to P.green
        else -> t("ไม่มีงวดค้าง", "Nothing due") to P.green
    }
    val due = s.overdueAmount + s.dueTodayAmount
    val collect = due.signum() > 0
    Column(Modifier.fillMaxWidth().soft(20.dp).clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Avatar(v.debtor.photo, v.debtor.name, 42); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Txt(v.debtor.name, 16, true, maxLines = 1)
                Txt(line, 12, true, col, maxLines = 2)
            }
            Spacer(Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.End) {
                Txt(t("เริ่ม ", "Start ") + Fmt.date(l.startDay), 11, false, P.text2, maxLines = 1)
                Txt(t("สัญญา ", "Loan ") + loanNo(l) + " ›", 12, true, P.primary, Modifier.clip(RoundedCornerShape(8.dp)).clickable { Nav.push(Screen.LoanDetail(l.id)) }.padding(vertical = 3.dp), maxLines = 1)
            }
        }
        Gap(8)
        val facts = listOf(
            Triple(t("ยอดกู้", "Principal"), "฿ " + money0(l.principal), P.text),
            Triple(t("ดอกเบี้ย", "Interest"), Calc.monthlyRate(l.ratePct, l.freq).stripTrailingZeros().toPlainString() + t("%/เดือน", "%/mo"), P.text),
            Triple(t("จ่ายแล้ว", "Paid"), "฿ " + money0(s.received + s.penaltyReceived), P.green),
            Triple(t("ยอดคงค้าง", "Left"), "฿ " + money0(s.outstanding), if (s.outstanding.signum() > 0) P.red else P.green))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF5F8FD)).padding(horizontal = 12.dp, vertical = 8.dp)) {
            facts.chunked(2).forEach { row ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    row.forEach { (k, value, c) -> Column(Modifier.weight(1f)) { Txt(k, 11, false, P.text2, maxLines = 1); FitTxt(value, 14, true, c) } }
                }
            }
        }
        if (!s.closed && next != null) {
            Gap(10)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(if (collect) t("ต้องจ่ายตอนนี้", "Due now") else t("งวดต่อไป", "Next installment"), 12, false, P.text2, maxLines = 1)
                    FitTxt("฿ " + Fmt.money(if (collect) due else next.unpaid), 19, true, if (collect) col else P.text)
                }
                Spacer(Modifier.width(8.dp))
                EBtn(t("ใส่ยอดเอง", "Enter amount"), { Nav.push(Screen.ReceiveDue(l.id)) }, Modifier.width(96.dp), kind = 4, height = 40, size = 13)
                Spacer(Modifier.width(8.dp))
                EBtn(t("จ่ายแล้ว", "Paid"), onPaid, Modifier.width(96.dp), kind = 0, height = 40, size = 14)
            }
        }
    }
}

/** สัญญาที่ควรรับเงินก่อน: ค้างนานสุด แล้วงวดถัดไปที่ใกล้สุด */
fun urgentLoan(v: Store.DebtorView): Calc.LoanSummary? = v.sums.filter { !it.closed && it.nextUnpaid != null }
    .sortedWith(compareByDescending<Calc.LoanSummary> { it.maxDaysOverdue }.thenBy { it.nextUnpaid?.inst?.due ?: Long.MAX_VALUE }).firstOrNull()

/** ประโยคบอกสถานะให้อ่านแล้วเข้าใจทันที */
fun statusLine(v: Store.DebtorView): Pair<String, Color> {
    val today = Calc.today()
    return when {
        v.overdue.signum() > 0 -> {
            val n = v.sums.sumOf { s -> s.states.count { it.kind == 3 } }
            t("ค้าง $n งวด · เลยกำหนดมา ${v.maxDays} วัน", "$n late · ${v.maxDays} days overdue") to P.red
        }
        v.dueToday.signum() > 0 -> t("ครบกำหนดวันนี้", "Due today") to P.orange
        !v.hasLoans -> t("ยังไม่มีสัญญา", "No loans yet") to P.text2
        v.allPaid -> t("จ่ายครบแล้ว", "Fully paid") to P.blue
        else -> {
            val nd = v.nextDue
            if (nd == null) t("ไม่มีงวดค้าง", "Nothing due") to P.green
            else { val dd = (nd - today).toInt(); (t("งวดต่อไป ", "Next ") + Fmt.date(nd) + t(" · อีก $dd วัน", " · in $dd days")) to P.green }
        }
    }
}

@Composable
private fun EasyDebtorCard(v: Store.DebtorView) {
    val (line, col) = statusLine(v)
    val u = urgentLoan(v)
    val due = v.overdue + v.dueToday
    val collect = due.signum() > 0
    val liveN = v.sums.count { !it.closed }
    Column(Modifier.fillMaxWidth().soft(20.dp).clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(v.debtor.photo, v.debtor.name, 42); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Txt(v.debtor.name, 16, true, maxLines = 1)
                Txt(line, 12, true, col, maxLines = 2)
            }
            if (u != null) Txt(t("สัญญา ", "Loan ") + loanNo(u.loan) + " ›", 12, true, P.primary, Modifier.clip(RoundedCornerShape(10.dp)).clickable { Nav.push(Screen.LoanDetail(u.loan.id)) }.padding(6.dp), maxLines = 1)
            else Txt("›", 22, true, Color(0xFFB4C0D4))
        }
        if (u != null) {
            val l = u.loan
            val today = Calc.today()
            val paidN = u.states.count { it.isPaid && it.paidInst.signum() > 0 }
            val got = u.received + u.penaltyReceived
            val firstLate = u.states.firstOrNull { it.kind == 3 }
            val next = u.nextUnpaid
            val rate = Calc.monthlyRate(l.ratePct, l.freq).stripTrailingZeros().toPlainString() + t("%/เดือน", "%/mo")
            val per = next?.inst?.interest ?: Calc.periodInterest(l)
            val facts = listOf(
                Triple(t("ยอดกู้", "Principal"), "฿ " + money0(l.principal), P.text),
                Triple(t("ดอกเบี้ย", "Interest"), rate + " · ฿" + money0(per), P.text),
                Triple(t("จ่ายแล้ว", "Paid"), "฿ " + money0(got) + if (l.openEnded) "" else " ($paidN/${l.periods})", P.green),
                Triple(t("คงเหลือทั้งหมด", "Total left"), "฿ " + money0(u.outstanding), P.text),
                Triple(t("เริ่มสัญญา", "Started"), Fmt.date(l.startDay), P.text),
                if (firstLate != null) Triple(t("ครบงวดที่ค้าง", "Late since"), Fmt.date(firstLate.inst.due), P.red)
                else Triple(t("งวดต่อไป", "Next due"), (next?.let { Fmt.date(it.inst.due) + (if (it.inst.due > today) t(" (อีก ${it.inst.due - today} วัน)", " (${it.inst.due - today}d)") else t(" (วันนี้)", " (today)")) } ?: "-"), P.blue))
            Gap(10)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF5F8FD)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                facts.chunked(2).forEach { row ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        row.forEach { (k, value, c) ->
                            Column(Modifier.weight(1f)) { Txt(k, 11, false, P.text2, maxLines = 1); FitTxt(value, 14, true, c) }
                        }
                    }
                }
            }
            val frac = if (l.openEnded) (if (l.principal.signum() > 0) 1f - (u.openLeft ?: Calc.ZERO).toFloat() / l.principal.toFloat() else 0f)
                else if (u.total.signum() > 0) got.toFloat() / u.total.toFloat() else 0f
            Gap(8)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFE6EDF8))) {
                Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(P.green))
            }
            Row(Modifier.padding(top = 3.dp)) {
                Txt(t("จ่ายแล้ว ${(frac.coerceIn(0f, 1f) * 100).toInt()}%", "${(frac.coerceIn(0f, 1f) * 100).toInt()}% paid"), 11, true, P.green, Modifier.weight(1f))
                if (liveN > 1) Txt(t("มีอีก ${liveN - 1} สัญญา", "${liveN - 1} more loan(s)"), 11, true, P.primary)
            }
            Gap(8)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(if (collect) t("ต้องจ่ายตอนนี้", "Due now") else t("งวดต่อไป", "Next installment"), 12, false, P.text2, maxLines = 1)
                    FitTxt("฿ " + Fmt.money(if (collect) due else (next?.unpaid ?: Calc.ZERO)), 20, true, if (collect) col else P.text)
                }
                Spacer(Modifier.width(10.dp))
                EBtn(t("+ รับเงิน", "+ Receive"), { Nav.push(Screen.ReceiveDue(l.id)) }, Modifier.width(130.dp), kind = if (collect) 0 else 4, height = 42, size = 14)
            }
        }
    }
}

@Composable
fun MonthTableScreen() {
    var ym by remember { mutableStateOf(YearMonth.now()) }
    Page(t("ตารางรายเดือน", "Monthly table"), bell = false) {
        val all = Store.views().sortedBy { it.debtor.name }
        if (all.isEmpty()) Txt(t("ยังไม่มีรายชื่อ", "No debtors yet"), 15, false, P.text2, Modifier.padding(24.dp).fillMaxWidth(), TextAlign.Center)
        else MonthTable(all, ym) { ym = it }
    }
}

/** แถวตารางการจ่ายรายเดือน: หนึ่งแถวต่อหนึ่งสัญญาที่มีงวดครบกำหนดในเดือนนั้น */
private class MonthRow(val debtorId: String, val start: Long, val name: String, val principal: java.math.BigDecimal, val rate: String,
                       val interest: java.math.BigDecimal, val late: java.math.BigDecimal, val waiting: Boolean, val paidDay: Long?, val overdue: Boolean)

private fun monthRows(views: List<Store.DebtorView>, ym: YearMonth): List<MonthRow> {
    val pays = Store.payments.toList()
    val today = Calc.today()
    return views.flatMap { v ->
        val loans = v.sums.sortedBy { it.loan.startDay }
        loans.mapIndexedNotNull { i, s ->
            val inMonth = s.states.filter { YearMonth.from(LocalDate.ofEpochDay(it.inst.due)) == ym }
            if (inMonth.isEmpty()) return@mapIndexedNotNull null
            val dueNow = inMonth.filter { it.inst.due <= today }
            val late = dueNow.fold(Calc.ZERO) { a, st -> a + st.unpaid }
            val paid = pays.filter { it.loanId == s.loan.id && !it.voided && YearMonth.from(LocalDate.ofEpochDay(Calc.dayOf(it.at))) == ym }.maxOfOrNull { Calc.dayOf(it.at) }
            MonthRow(v.debtor.id, s.loan.startDay, shortName(v.debtor.name) + if (loans.size > 1) " (${i + 1})" else "",
                s.loan.principal, Calc.monthlyRate(s.loan.ratePct, s.loan.freq).stripTrailingZeros().toPlainString() + "%",
                inMonth.fold(Calc.ZERO) { a, st -> a + st.inst.interest }, late,
                inMonth.any { !it.isPaid && it.inst.due > today }, paid, dueNow.any { it.kind == 3 })
        }
    }.sortedBy { it.start }
}

@Composable
private fun MonthTable(views: List<Store.DebtorView>, ym: YearMonth, onMonth: (YearMonth) -> Unit) {
    val rows = monthRows(views, ym)
    val yr = if (App.prefs.lang.value == "en") ym.year else ym.year + 543
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(t("การจ่ายเดือน", "Payments for"), 12, false, P.text2)
            Txt(monthFull(ym.monthValue) + " " + yr, 18, true, P.text, maxLines = 1)
        }
        Txt("‹", 22, true, P.primary, Modifier.clip(CircleShape).background(Color.White).clickable { onMonth(ym.minusMonths(1)) }.padding(horizontal = 14.dp, vertical = 2.dp))
        Spacer(Modifier.width(8.dp))
        Txt("›", 22, true, P.primary, Modifier.clip(CircleShape).background(Color.White).clickable { onMonth(ym.plusMonths(1)) }.padding(horizontal = 14.dp, vertical = 2.dp))
    }
    Gap(6)
    Column(Modifier.fillMaxWidth().soft(20.dp).clip(RoundedCornerShape(20.dp))) {
        FixedFont {
            Column {
                val wd = listOf(1.5f, 2.05f, 1.5f, 0.85f, 1.3f, 1.35f, 1.2f)
                GridHead(listOf(t("วันที่", "Date"), t("ชื่อลูกค้า", "Name"), t("ยอด", "Amount"), "%", t("ดอกเบี้ย", "Interest"), t("ยอดค้าง", "Late"), t("การจ่าย", "Paid")), wd, 2, padH = 3, size = 10)
                if (rows.isEmpty()) Txt(t("เดือนนี้ไม่มีงวดที่ครบกำหนด", "No installments due this month"), 13, false, P.text2, Modifier.fillMaxWidth().background(Color.White).padding(20.dp), TextAlign.Center)
                rows.forEachIndexed { k, r ->
                    val d = LocalDate.ofEpochDay(r.start)
                    GridRow(k % 2 == 1, wd, 2, listOf(
                        { FitTxt("%02d/%02d/%02d".format(d.dayOfMonth, d.monthValue, (if (App.prefs.lang.value == "en") d.year else d.year + 543) % 100), 11, false, P.text2) },
                        { Txt(r.name, 11, true, maxLines = 2) },
                        { FitTxt(money0(r.principal), 11) },
                        { FitTxt(r.rate, 11, false, P.text2) },
                        { FitTxt(money0(r.interest), 11, true) },
                        { when {
                            r.late.signum() > 0 -> FitTxt(money0(r.late), 11, true, P.red)
                            r.waiting -> FitTxt(t("รอ", "Due"), 11, false, P.text2)
                            else -> FitTxt(t("ไม่มี", "None"), 11, true, P.green) } },
                        { when {
                            r.paidDay != null -> { val p = LocalDate.ofEpochDay(r.paidDay); FitTxt("%02d/%02d".format(p.dayOfMonth, p.monthValue), 11, true, P.green) }
                            r.overdue -> FitTxt(t("ค้าง", "Late"), 11, true, P.red)
                            else -> FitTxt("-", 11, false, P.text2) } }
                    ), padH = 3) { Nav.push(Screen.DebtorDetail(r.debtorId, 0)) }
                }
                if (rows.isNotEmpty()) {
                    val sumP = rows.fold(Calc.ZERO) { a, r -> a + r.principal }
                    val sumI = rows.fold(Calc.ZERO) { a, r -> a + r.interest }
                    val sumL = rows.fold(Calc.ZERO) { a, r -> a + r.late }
                    Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFFBCD0EC)))
                    Row(Modifier.fillMaxWidth().background(P.light).height(IntrinsicSize.Min)) {
                        val cell: @Composable RowScope.(Float, String, Color) -> Unit = { w, txt, c ->
                            Box(Modifier.weight(w).padding(horizontal = 3.dp, vertical = 11.dp), contentAlignment = Alignment.CenterEnd) { FitTxt(txt, 11, true, c) }
                        }
                        Box(Modifier.weight(wd[0] + wd[1]).padding(horizontal = 6.dp, vertical = 11.dp)) { Txt(t("รวม ${rows.size} สัญญา", "Total ${rows.size}"), 12, true, P.dark, maxLines = 1) }
                        cell(wd[2], money0(sumP), P.text); cell(wd[3], "", P.text); cell(wd[4], money0(sumI), P.text)
                        cell(wd[5], if (sumL.signum() > 0) money0(sumL) else "-", if (sumL.signum() > 0) P.red else P.text2); cell(wd[6], "", P.text)
                    }
                }
            }
        }
    }
    Gap(8)
    Txt(t("ยอด = เงินต้นที่ปล่อย · ดอกเบี้ย = ดอกของงวดในเดือนนี้ · ยอดค้าง = ที่ครบแล้วยังไม่จ่าย · การจ่าย = วันที่รับเงินเดือนนี้ · แตะแถวเพื่อเปิดลูกหนี้",
        "Amount = principal · Interest = this month · Late = due & unpaid · Paid = date received · Tap a row to open"), 11, false, P.text2, Modifier.padding(horizontal = 4.dp))
    Gap(16)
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

