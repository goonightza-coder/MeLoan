package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

// ================================================================ ปฏิทินเก็บเงิน
private class CalItem(val debtor: Debtor, val st: Calc.InstState, val total: Int)

@Composable
fun CalendarScreen() {
    var ym by remember { mutableStateOf(YearMonth.now()) }
    val today = LocalDate.now()
    var sel by remember(ym) { mutableStateOf(if (YearMonth.from(today) == ym) today.dayOfMonth else 1) }
    val loans = Store.loans.toList(); val pays = Store.payments.toList()
    val todayD = today.toEpochDay()
    val items = ArrayList<CalItem>()
    loans.forEach { l ->
        val d = Store.debtor(l.debtorId) ?: return@forEach
        val sts = Calc.states(l, pays, todayD)
        sts.forEach { s -> if (YearMonth.from(LocalDate.ofEpochDay(s.inst.due)) == ym) items.add(CalItem(d, s, sts.size)) }
    }
    fun dayOfItem(i: CalItem) = LocalDate.ofEpochDay(i.st.inst.due).dayOfMonth
    val byDay = items.groupBy { dayOfItem(it) }
    val collected = items.fold(Calc.ZERO) { a, i -> a + i.st.paidInst }
    val upcoming = items.filter { !it.st.isPaid && it.st.inst.due >= todayD }.fold(Calc.ZERO) { a, i -> a + i.st.unpaid }
    val late = items.filter { !it.st.isPaid && it.st.inst.due < todayD }.fold(Calc.ZERO) { a, i -> a + i.st.unpaid }
    val yearShown = if (App.prefs.lang.value == "en") ym.year else ym.year + 543
    val green = Color(0xFF12844A)

    fun dayColor(list: List<CalItem>): Color = when {
        list.any { it.st.kind == 3 } -> P.red
        list.any { it.st.kind == 2 } -> P.blue
        list.any { !it.st.isPaid } -> P.orange
        else -> green
    }

    Page(t("ปฏิทินเก็บเงิน", "Collection calendar"), back = false, nav = 1) {
        Row(Modifier.fillMaxWidth().card(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("‹", 28, true, P.green, Modifier.clickable { ym = ym.minusMonths(1) }.padding(horizontal = 14.dp), TextAlign.Center)
            Txt(monthName(ym.monthValue) + " " + yearShown, 17, true, modifier = Modifier.weight(1f), align = TextAlign.Center)
            Txt("›", 28, true, P.green, Modifier.clickable { ym = ym.plusMonths(1) }.padding(horizontal = 14.dp), TextAlign.Center)
        }
        Gap(8)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CalTile(t("เก็บแล้ว", "Collected"), collected, green, Modifier.weight(1f))
            CalTile(t("ยังไม่ถึง", "Upcoming"), upcoming, P.orange, Modifier.weight(1f))
            CalTile(t("เกินกำหนด", "Overdue"), late, P.red, Modifier.weight(1f))
        }
        Gap(8)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(6.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                listOf(t("อา", "Su"), t("จ", "Mo"), t("อ", "Tu"), t("พ", "We"), t("พฤ", "Th"), t("ศ", "Fr"), t("ส", "Sa")).forEachIndexed { i, n ->
                    Txt(n, 12, true, if (i == 0) P.red else P.text2, Modifier.weight(1f), TextAlign.Center)
                }
            }
            val first = ym.atDay(1).dayOfWeek.value % 7     // อาทิตย์ = 0
            val cells = first + ym.lengthOfMonth()
            val weeks = (cells + 6) / 7
            for (w in 0 until weeks) {
                Row(Modifier.fillMaxWidth()) {
                    for (c in 0 until 7) {
                        val day = w * 7 + c - first + 1
                        if (day < 1 || day > ym.lengthOfMonth()) { Box(Modifier.weight(1f).height(58.dp)); continue }
                        val list = byDay[day].orEmpty()
                        val isToday = YearMonth.from(today) == ym && today.dayOfMonth == day
                        val col = if (list.isEmpty()) Color.Transparent else dayColor(list)
                        val amount = if (list.isEmpty()) null else if (list.all { it.st.isPaid }) list.fold(Calc.ZERO) { a, i -> a + i.st.inst.amount } else list.fold(Calc.ZERO) { a, i -> a + i.st.unpaid }
                        Box(Modifier.weight(1f).height(58.dp).padding(1.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (sel == day) P.light else Color.Transparent)
                            .then(if (isToday) Modifier.border(1.5.dp, P.blue, RoundedCornerShape(10.dp)) else Modifier)
                            .clickable { sel = day }) {
                            Txt("$day", 12, isToday || sel == day, if (c == 0) P.red else P.text, Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 2.dp))
                            if (list.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 5.dp).size(7.dp).clip(CircleShape).background(col))
                            if (amount != null) Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Txt(compactMoney(amount), 10, true, col, maxLines = 1)
                                Box(Modifier.size(width = 22.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(col))
                            }
                        }
                    }
                }
            }
        }
        Gap(8)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Legend(green, t("เก็บแล้ว", "Collected")); Legend(P.orange, t("ยังไม่ถึง", "Upcoming")); Legend(P.red, t("เกินกำหนด", "Overdue")); Legend(P.blue, t("วันนี้", "Today"))
        }
        Gap(10)
        val dayItems = byDay[sel].orEmpty()
        val selDate = ym.atDay(sel.coerceAtMost(ym.lengthOfMonth()))
        Column(Modifier.card()) {
            Txt(t("วันที่ ", "Date ") + Fmt.date(selDate.toEpochDay()) + if (dayItems.isEmpty()) "" else t(" · ครบกำหนด ฿ ", " · due ฿ ") + Fmt.money(dayItems.fold(Calc.ZERO) { a, i -> a + i.st.inst.amount }), 15, true)
            if (dayItems.isEmpty()) Txt(t("ไม่มีงวดครบกำหนดในวันนี้", "Nothing due on this day"), 13, false, P.text2, Modifier.padding(top = 6.dp))
            dayItems.forEach { i ->
                val s = i.st
                val (label, lc) = when (s.kind) {
                    0 -> t("จ่ายแล้ว", "Paid") to green
                    3 -> t("เกินกำหนด ${s.daysOverdue} วัน", "${s.daysOverdue}d overdue") to P.red
                    2 -> t("ครบกำหนดวันนี้", "Due today") to P.blue
                    else -> t("ยังไม่ถึงกำหนด", "Upcoming") to P.orange
                }
                Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(1.dp).background(P.line))
                Row(Modifier.fillMaxWidth().clickable { Nav.push(Screen.DebtorDetail(i.debtor.id, 0)) }.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(i.debtor.name + " · " + t("งวด ", "#") + "${s.inst.no}/${i.total}", 14, true)
                        Txt(label + if (s.penaltyDue.signum() > 0) t(" · ค่าปรับ ", " · penalty ") + Fmt.money(s.penaltyDue) else "", 12, false, lc)
                    }
                    Txt("฿ " + Fmt.money(if (s.isPaid) s.inst.amount else s.unpaid), 15, true, lc)
                }
            }
        }
        Txt(t("ยอดในปฏิทินคือค่างวด (ต้น+ดอก+ธรรมเนียม) ไม่รวมค่าปรับ แตะรายชื่อเพื่อเปิดลูกหนี้และรับเงิน", "Amounts are installments (excl. penalties). Tap a name to open the debtor."), 11, false, P.text2, Modifier.padding(top = 8.dp))
    }
}


/** ตัวเลขสั้นในช่องปฏิทิน: 1,500 -> 1.5k */
private fun compactMoney(v: BigDecimal): String {
    val n = v.setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    return if (n >= 10_000) "${n / 1000}k" else if (n >= 1000) { val k = n / 100; if (k % 10 == 0L) "${k / 10}k" else "${k / 10}.${k % 10}k" } else "$n"
}

@Composable
private fun CalTile(label: String, v: BigDecimal, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(9.dp).clip(CircleShape).background(color)); Box(Modifier.size(5.dp)); Txt(label, 11, true, color, maxLines = 1) }
        Gap(4); Txt("฿ " + Fmt.money(v), 13, true, maxLines = 1)
    }
}

@Composable
private fun Legend(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(9.dp).clip(CircleShape).background(c)); Box(Modifier.size(4.dp)); Txt(label, 11, false, P.text2) }
}
