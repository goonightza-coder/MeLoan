package com.meloan.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

// ================================================================ หน้าแรก (รุ่น 5.0: เดือนนี้ต้องเก็บเงินใครบ้าง)
/** ส่วนบนอยู่กับที่ เลื่อนได้เฉพาะรายชื่อ */
@Composable
fun HomeScreen() {
    val loans = Store.loans.toList(); val pays = Store.payments.toList()
    val today = Calc.today()
    val now = LocalDate.now()
    val ym = YearMonth.from(now)
    val views = Store.views()
    val dues = Calc.monthDues(loans, pays, ym, today)
    val rows = dues.sortedWith(compareBy<Calc.MonthDue> { if (it.done) 2 else if (it.overdue.signum() > 0) 0 else 1 }.thenByDescending { it.lateDays }.thenBy { it.nextDue ?: Long.MAX_VALUE })
    fun sum(f: (Calc.MonthDue) -> BigDecimal) = dues.fold(Calc.ZERO) { a, d -> a + f(d) }
    val people = dues.map { it.loan.debtorId }.toSet().size
    val interest = sum { it.interest }; val interestPaid = sum { it.interestPaid }
    val pct = if (interest.signum() == 0) 0 else interestPaid.multiply(BigDecimal(100)).divide(interest, 0, RoundingMode.DOWN).toInt()
    var confirm by remember { mutableStateOf<String?>(null) }
    val dow = listOf("จันทร์", "อังคาร", "พุธ", "พฤหัสบดี", "ศุกร์", "เสาร์", "อาทิตย์")[now.dayOfWeek.value - 1]
    val yr = if (App.prefs.lang.value == "en") now.year else now.year + 543
    fun dm(day: Long): String { val d = LocalDate.ofEpochDay(day); return "${d.dayOfMonth} " + monthName(d.monthValue) + if (d.year != now.year) " " + ((if (App.prefs.lang.value == "en") d.year else d.year + 543) % 100) else "" }
    Column(Modifier.fillMaxSize().background(P.bg)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            FixedFont {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().background(P.headH).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt(t("สวัสดี คุณ", "Hello, ") + App.prefs.ownerName.value, 18, true, Color.White, maxLines = 1)
                            Txt(t("วัน${dow}ที่ ", "") + "${now.dayOfMonth} " + monthName(now.monthValue) + " $yr", 12, false, P.soft, maxLines = 1)
                        }
                        if (Sync.active) SyncPill()
                        BellButton()
                    }
                    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                        Gap(12)
                        // ---------- เดือนนี้ต้องเก็บเงิน
                        Column(Modifier.fillMaxWidth().soft(18.dp).padding(horizontal = 14.dp, vertical = 11.dp)) {
                            Row {
                                Txt(t("เดือนนี้ต้องเก็บเงิน ", "To collect this month: "), 14, true, P.text, maxLines = 1)
                                Txt("$people " + t("คน", "people"), 14, true, P.primary, maxLines = 1)
                            }
                            Gap(6)
                            Row(Modifier.height(IntrinsicSize.Min)) {
                                listOf(Triple(t("ต้องเก็บทั้งเดือน", "Whole month"), sum { it.amount }, P.text), Triple(t("เก็บแล้ว", "Collected"), sum { it.paid }, P.green),
                                    Triple(t("ค้างชำระ", "Overdue"), sum { it.overdue }, P.red)).forEachIndexed { i, (l, v, c) ->
                                    if (i > 0) { Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFFE3ECF8))); Spacer(Modifier.width(10.dp)) }
                                    Column(Modifier.weight(1f).padding(end = 6.dp)) { Txt(l, 11, false, P.text2, maxLines = 1); FitTxt("฿" + money0(v), 17, true, c) }
                                }
                            }
                        }
                        Gap(10)
                        // ---------- ดอกเบี้ย
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            InterestBox(t("ดอกเบี้ยทั้งเดือน", "Interest this month"), interest, t("ยังไม่ชำระ ฿", "Unpaid ฿") + money0(interest - interestPaid), P.blue, Color(0xFFE6F0FF), Modifier.weight(1f))
                            InterestBox(t("ดอกเบี้ยชำระแล้ว", "Interest paid"), interestPaid, t("$pct% ของทั้งเดือน", "$pct% of the month"), P.green, Color(0xFFE2F6EB), Modifier.weight(1f))
                        }
                        Gap(12)
                        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt(t("รายชื่อเดือน", "List for ") + monthFull(now.monthValue), 14, true, P.text2, Modifier.weight(1f), maxLines = 1)
                            Txt("${rows.size} " + t("สัญญา", "loans"), 13, true, P.primary)
                        }
                        Gap(6)
                        if (rows.isEmpty()) Txt(t("เดือนนี้ไม่มีใครต้องเก็บเงิน", "No one to collect from this month"), 14, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
                        else Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).background(Color.White).verticalScroll(rememberScrollState())) {
                            rows.forEachIndexed { i, m ->
                                val v = views.firstOrNull { it.debtor.id == m.loan.debtorId } ?: return@forEachIndexed
                                if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Color(0xFFEDF1F7)))
                                val late = m.overdue.signum() > 0
                                val nos = m.items.map { it.inst.no }.toSet()
                                val (line, col) = when {
                                    late -> (t("ครบ ", "Due ") + dm(m.lateSince ?: today) + t(" · เลย ${m.lateDays} วัน", " · ${m.lateDays}d late")) to P.red
                                    m.done -> {
                                        val pd = pays.filter { it.loanId == m.loan.id && !it.voided && it.instNo in nos }.maxOfOrNull { Calc.dayOf(it.at) }
                                        (t("จ่ายแล้ว", "Paid") + (pd?.let { " " + dm(it) } ?: "")) to P.green
                                    }
                                    m.nextDue == today -> t("ครบวันนี้", "Due today") to P.orange
                                    else -> { val nd = m.nextDue ?: today; (t("ครบ ", "Due ") + dm(nd) + t(" · อีก ${nd - today} วัน", " · in ${nd - today}d")) to P.text2 }
                                }
                                Row(Modifier.fillMaxWidth().clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }.padding(horizontal = 12.dp, vertical = 9.dp).alpha(if (m.done) 0.6f else 1f), verticalAlignment = Alignment.CenterVertically) {
                                    Avatar(v.debtor.photo, v.debtor.name, 34); Spacer(Modifier.width(9.dp))
                                    Column(Modifier.weight(1f)) {
                                        Txt(shortName(v.debtor.name) + if (v.sums.size > 1) t(" · สัญญา ", " · loan ") + loanNo(m.loan) else "", 14, true, maxLines = 1)
                                        Txt(line, 11, true, col, maxLines = 1)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        // ยอดของเดือนนี้ ถ้าเดือนนี้ไม่มีงวดเหลือแล้วแต่ยังค้างของเดือนก่อน แสดงยอดค้างแทน
                                        val main = if (m.done) m.amount else if (m.unpaid.signum() > 0) m.unpaid else m.overdue
                                        Txt("฿" + money0(main), 14, true, P.text, maxLines = 1)
                                        if (late) Txt(t("ค้าง ฿", "late ฿") + money0(m.overdue), 11, true, P.red, maxLines = 1)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    if (m.done) Box(Modifier.width(78.dp).height(28.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFE2F6EB)), contentAlignment = Alignment.Center) { Txt(t("✓ แล้ว", "✓ Paid"), 12, true, P.green, maxLines = 1) }
                                    else Box(Modifier.width(78.dp).height(34.dp).clip(RoundedCornerShape(12.dp)).background(P.grad(0xFF2FD18A, 0xFF0E9A55)).clickable { confirm = m.loan.id }, contentAlignment = Alignment.Center) { Txt(t("จ่ายแล้ว", "Paid"), 13, true, Color.White, maxLines = 1) }
                                }
                            }
                            Gap(12)
                        }
                    }
                }
            }
        }
        BottomNav(0)
    }
    confirm?.let { id ->
        val v = views.firstOrNull { x -> x.sums.any { it.loan.id == id } }
        val s = v?.sums?.firstOrNull { it.loan.id == id }
        if (v != null && s != null) QuickPayConfirm(v, s) { confirm = null }
    }
}

@Composable
private fun InterestBox(label: String, value: BigDecimal, sub: String, color: Color, bg: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(bg).padding(horizontal = 12.dp, vertical = 9.dp)) {
        Txt(label, 12, true, color, maxLines = 1)
        FitTxt("฿ " + money0(value), 19, true, color)
        Txt(sub, 11, false, color, maxLines = 1)
    }
}
