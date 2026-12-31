package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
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
    var confirm by remember { mutableStateOf<String?>(null) }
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
    val green = Color(0xFF0E9A55)

    fun dayColor(list: List<CalItem>): Color = when {
        list.any { it.st.kind == 3 } -> P.red
        list.any { !it.st.isPaid } -> P.orange
        else -> green
    }

    Page(t("ปฏิทิน", "Calendar"), back = false, nav = 2) {
        MonthSwitcher(ym) { ym = it }
        Row(Modifier.softCard().padding(vertical = 14.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            listOf(Triple(t("เก็บแล้ว", "Collected"), collected, green), Triple(t("รอเก็บ", "Upcoming"), upcoming, P.orange), Triple(t("ค้าง", "Overdue"), late, P.red)).forEachIndexed { k, (lab, v, c) ->
                if (k > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFFE3ECF8)))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt(lab, 12, true, c, maxLines = 1); Gap(4); Txt("฿ " + Fmt.money(v), 14, true, maxLines = 1)
                }
            }
        }
        Gap(12)
        Column(Modifier.softCard().padding(horizontal = 6.dp, vertical = 8.dp)) {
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
                        if (day < 1 || day > ym.lengthOfMonth()) { Box(Modifier.weight(1f).height(64.dp)); continue }
                        val list = byDay[day].orEmpty()
                        val isToday = YearMonth.from(today) == ym && today.dayOfMonth == day
                        val isSel = sel == day
                        val amount = if (list.isEmpty()) null else if (list.all { it.st.isPaid }) list.fold(Calc.ZERO) { a, i -> a + i.st.inst.amount } else list.fold(Calc.ZERO) { a, i -> a + i.st.unpaid }
                        val dc = if (list.isEmpty()) Color.Transparent else dayColor(list)
                        Column(Modifier.weight(1f).height(64.dp).clickable { sel = day }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.padding(top = 2.dp).size(34.dp).clip(CircleShape)
                                .background(if (isSel) P.primary else Color.Transparent)
                                .then(if (isToday && !isSel) Modifier.border(2.dp, P.blue, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                                Txt("$day", 15, isSel || isToday, if (isSel) Color.White else if (c == 0) P.red else P.text)
                            }
                            if (amount != null) {
                                Txt(compactMoney(amount), 10, true, dc, maxLines = 1)
                                Box(Modifier.size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(dc))
                            }
                        }
                    }
                }
            }
        }
        Gap(10)
        Row(Modifier.padding(start = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Legend(green, t("เก็บแล้ว", "Collected")); Legend(P.orange, t("ครบกำหนด", "Due")); Legend(P.red, t("มีค้าง", "Overdue"))
        }
        Gap(14)
        val dayItems = byDay[sel].orEmpty()
        val selDate = ym.atDay(sel.coerceAtMost(ym.lengthOfMonth()))
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(Fmt.date(selDate.toEpochDay()) + if (dayItems.isEmpty()) "" else "  ·  ${dayItems.size} " + t("รายการ", "items"), 16, true, modifier = Modifier.weight(1f), maxLines = 1)
            if (dayItems.isNotEmpty()) Txt("฿ " + Fmt.money(dayItems.fold(Calc.ZERO) { a, i -> a + i.st.inst.amount }), 16, true, green)
        }
        if (dayItems.isEmpty()) Txt(t("ไม่มีงวดครบกำหนดในวันนี้", "Nothing due on this day"), 14, false, P.text2, Modifier.softCard().padding(16.dp))
        dayItems.forEach { i ->
            val s = i.st
            val (label, lc) = when (s.kind) {
                0 -> t("จ่ายแล้ว", "Paid") to green
                3 -> t("เกิน ${s.daysOverdue} วัน", "${s.daysOverdue}d overdue") to P.red
                2 -> t("ครบวันนี้", "Due today") to P.orange
                else -> t("รอเก็บ", "Upcoming") to P.orange
            }
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).soft().clickable { Nav.push(Screen.DebtorDetail(i.debtor.id, 0)) }) {
                Box(Modifier.width(5.dp).fillMaxHeight().background(lc))
                Row(Modifier.weight(1f).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(shortName(i.debtor.name), 15, true)
                        Txt(t("งวด ", "Inst. ") + "${s.inst.no}/${i.total} · " + Fmt.method(i.st.loan.method), 12, false, P.text2, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Txt("฿ " + Fmt.money(if (s.isPaid) s.inst.amount else s.unpaid), 16, true)
                        SoftPill(label, lc)
                    }
                    if (!s.isPaid) { Box(Modifier.size(8.dp)); EBtn(t("จ่ายแล้ว", "Paid"), { confirm = s.loan.id }, Modifier.width(88.dp), kind = 0, height = 36, size = 13) }
                }
            }
            Gap(8)
        }
    }
    confirm?.let { id ->
        val v = Store.views().firstOrNull { x -> x.sums.any { it.loan.id == id } }
        val sm = v?.sums?.firstOrNull { it.loan.id == id }
        if (v != null && sm != null) QuickPayConfirm(v, sm) { confirm = null }
    }
}


/** ตัวเลขสั้นในช่องปฏิทิน: 1,500 -> 1.5k */
private fun compactMoney(v: BigDecimal): String {
    val n = v.setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    return if (n >= 10_000) "${n / 1000}k" else if (n >= 1000) { val k = n / 100; if (k % 10 == 0L) "${k / 10}k" else "${k / 10}.${k % 10}k" } else "$n"
}

@Composable
private fun Legend(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(9.dp).clip(CircleShape).background(c)); Box(Modifier.size(4.dp)); Txt(label, 11, false, P.text2) }
}
