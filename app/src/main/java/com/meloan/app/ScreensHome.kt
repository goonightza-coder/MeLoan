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

// ================================================================ หน้าหลัก (รุ่น 3.5 โทนฟ้า)

private fun sumPaid(pays: List<Payment>, ym: YearMonth) =
    pays.filter { !it.voided && YearMonth.from(LocalDate.ofEpochDay(Calc.dayOf(it.at))) == ym }.fold(Calc.ZERO) { a, p -> a + p.amount }

/** % เปลี่ยนจากเดือนก่อน (null ถ้าเดือนก่อนเป็นศูนย์) */
private fun deltaPct(now: BigDecimal, prev: BigDecimal): Int? =
    if (prev.signum() == 0) null else now.subtract(prev).multiply(BigDecimal(100)).divide(prev, 0, RoundingMode.HALF_UP).toInt()

@Composable
fun HomeScreen() {
    val loans = Store.loans.toList(); val pays = Store.payments.toList()
    val capList = Store.capital.toList(); val exps = Store.expenses.toList()
    val st = Calc.stats(loans, pays)
    val ym = YearMonth.now()
    val capLeft = Calc.available(Calc.capitalTotal(capList, exps), st.principalLeft)
    val profLeft = Calc.profitRemaining(loans, pays, capList, exps)
    Column(Modifier.fillMaxSize().background(P.bg)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            FixedFont {
                Column {
                    // ---------- หัว: ทักทาย + การ์ดเงินหลัก
                    Box(Modifier.fillMaxWidth()) {
                        Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)).background(P.head))
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                                    Txt(App.prefs.ownerName.value.trim().take(1).ifBlank { "M" }, 22, true, Color.White)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Txt(t("สวัสดีครับ", "Hello"), 13, false, P.soft, maxLines = 1)
                                    Txt(App.prefs.ownerName.value, 19, true, Color.White, maxLines = 1)
                                }
                                if (Sync.active) SyncPill()
                                BellButton()
                            }
                            HeroCard(capLeft, profLeft, sumPaid(pays, ym))
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Gap(16)
                        // ---------- ปุ่มลัด
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            QuickTile(t("รับเงิน", "Receive"), "+", 0xFF27D17E, 0xFF10A862) { Nav.push(Screen.FollowUp) }
                            QuickTile(t("รายจ่าย", "Expense"), "minus", 0xFFFF7B7B, 0xFFE23C3C) { Nav.push(Screen.ExpenseForm()) }
                            QuickTile(t("ปล่อยกู้", "New loan"), "฿", 0xFF9B6BFF, 0xFF6A3FE0) { Nav.push(Screen.Debtors(true)) }
                            QuickTile(t("กระเป๋า", "Wallets"), "swap", 0xFFFFB347, 0xFFF07C16) { Nav.push(Screen.Wallets) }
                        }
                        Gap(16)
                        // ---------- รับเงิน / รายจ่าย เดือนนี้
                        val months = (5 downTo 0).map { ym.minusMonths(it.toLong()) }
                        val got = months.map { sumPaid(pays, it) }
                        val spent = months.map { Calc.expenseSum(Calc.expensesOfMonth(exps, it)) }
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MonthCard(t("รับเงินเดือนนี้", "Received"), "+", 0xFF27D17E, 0xFF10A862, got, P.green, Color(0xFF2FCB86), true, Modifier.weight(1f).fillMaxHeight()) { Nav.push(Screen.History) }
                            MonthCard(t("รายจ่ายเดือนนี้", "Expenses"), "minus", 0xFFFF7B7B, 0xFFE23C3C, spent, P.red, Color(0xFFFF8A8A), false, Modifier.weight(1f).fillMaxHeight()) { Nav.push(Screen.Expenses) }
                        }
                        Gap(16)
                        DebtorsCard()
                        Gap(16)
                        InterestCard(Calc.monthInterest(loans, pays))
                        Gap(16)
                        FollowCard(loans, pays)
                        Gap(20)
                    }
                }
            }
        }
        BottomNav(0)
    }
}

@Composable
private fun HeroCard(capLeft: BigDecimal, profLeft: BigDecimal, gotMonth: BigDecimal) {
    Box(Modifier.fillMaxWidth().soft(26.dp, Color.Transparent).background(P.hero).clickable { Nav.push(if (Cloud.canManage) Screen.Capital else Screen.Wallets) }) {
        // วงกลมโปร่งตกแต่ง
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Color.White.copy(alpha = 0.10f), size.width * 0.45f, Offset(size.width * 0.95f, size.height * 1.05f))
            drawCircle(Color.White.copy(alpha = 0.07f), size.width * 0.30f, Offset(size.width * 0.70f, size.height * 1.25f))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(70.dp)) {
                Box(Modifier.align(Alignment.BottomStart).size(56.dp).clip(CircleShape).background(P.grad(0xFFFFD36A, 0xFFF2A91F)), contentAlignment = Alignment.Center) { Txt("฿", 28, true, Color.White) }
                Box(Modifier.align(Alignment.TopEnd).size(30.dp).clip(CircleShape).background(P.grad(0xFFFFE08F, 0xFFF2B534)), contentAlignment = Alignment.Center) { Txt("฿", 15, true, Color.White) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(t("เงินรวมคงเหลือ", "Total funds left"), 13, false, P.soft, Modifier.weight(1f), maxLines = 1)
                    Txt(t("ดูรายละเอียด ›", "Details ›"), 11, true, Color.White, Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 9.dp, vertical = 3.dp), maxLines = 1)
                }
                FitTxt("฿ " + Fmt.money(capLeft + profLeft), 30, true, Color.White)
                Gap(4)
                Txt(t("ต้น ฿", "Principal ฿") + money0(capLeft) + t("  ·  กำไร ฿", "  ·  profit ฿") + money0(profLeft), 12, false, P.soft, maxLines = 1)
                Txt("▲ " + t("รับเงินเดือนนี้ ฿", "received this month ฿") + money0(gotMonth), 12, true, Color(0xFF7FFFD4), maxLines = 1)
            }
        }
    }
}

@Composable
private fun RowScope.QuickTile(label: String, glyph: String, a: Long, b: Long, onClick: () -> Unit) {
    Column(Modifier.weight(1f).soft(22.dp).clickable { onClick() }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconBubble(glyph, a, b, 46); Gap(8)
        Txt(label, 13, true, P.text, maxLines = 1)
    }
}

@Composable
private fun MonthCard(title: String, glyph: String, a: Long, b: Long, series: List<BigDecimal>, color: Color, bar: Color, upGood: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val now = series.last(); val d = deltaPct(now, series[series.size - 2])
    Column(modifier.soft(24.dp).clickable { onClick() }.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { IconBubble(glyph, a, b, 24); Spacer(Modifier.width(6.dp)); Txt(title, 13, true, P.text, maxLines = 1) }
        Gap(8)
        FitTxt("฿ " + money0(now), 21, true, color)
        Gap(6)
        Row(verticalAlignment = Alignment.Bottom) {
            if (d != null) {
                val good = (d >= 0) == upGood
                val c = if (good) P.green else P.red
                Txt((if (d >= 0) "▲ " else "▼ ") + "${kotlin.math.abs(d)}%", 11, true, c,
                    Modifier.clip(RoundedCornerShape(10.dp)).background(c.copy(alpha = 0.12f)).padding(horizontal = 7.dp, vertical = 2.dp), maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            val mx = series.maxOrNull()?.takeIf { it.signum() > 0 } ?: BigDecimal.ONE
            Canvas(Modifier.width(62.dp).height(34.dp)) {
                val n = series.size; val gap = size.width / n; val bw = gap * 0.62f
                series.forEachIndexed { i, v ->
                    val h = (size.height * v.toFloat() / mx.toFloat()).coerceAtLeast(size.height * 0.12f)
                    drawRoundRect(if (i == n - 1) color else bar.copy(alpha = 0.55f), Offset(i * gap, size.height - h), Size(bw, h), CornerRadius(bw / 3, bw / 3))
                }
            }
        }
    }
}

@Composable
private fun DebtorsCard() {
    val views = Store.views().filter { it.hasLoans && !it.allPaid }
    val today = Calc.today()
    val late = views.filter { it.overdue.signum() > 0 }
    val soon = views.filter { it.overdue.signum() == 0 && ((it.nextDue ?: Long.MAX_VALUE) - today) <= 3 }
    val ok = views - late.toSet() - soon.toSet()
    fun sum(l: List<Store.DebtorView>) = l.fold(Calc.ZERO) { a, v -> a + v.outstanding }
    val groups = listOf(Triple(t("เกินกำหนด", "Overdue"), late, P.red), Triple(t("ใกล้ครบ", "Due soon"), soon, P.orange), Triple(t("ปกติ", "On track"), ok, P.green))
    val total = sum(views)
    Column(Modifier.soft(26.dp).clickable { Nav.tab(Screen.Debtors()) }.padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(P.grad(0xFF8E7BFF, 0xFF5B3FD9)), contentAlignment = Alignment.Center) { Txt("${views.size}", 14, true, Color.White) }
            Spacer(Modifier.width(10.dp))
            Txt(t("ลูกหนี้ทั้งหมด", "All debtors"), 17, true, P.text, Modifier.weight(1f))
            Txt(t("ดูทั้งหมด ›", "View all ›"), 13, true, P.primary)
        }
        Gap(6)
        FitTxt("฿ " + Fmt.money(total), 28, true, P.text)
        Gap(12)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            groups.forEachIndexed { i, (l, list, c) ->
                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFFE3ECF8)))
                Column(Modifier.weight(1f).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt(l, 12, false, P.text2, maxLines = 1)
                    FitTxt("฿ " + money0(sum(list)), 15, true, c)
                    Txt("(${list.size} " + t("ราย)", ")"), 11, false, c, maxLines = 1)
                }
            }
        }
        Gap(12)
        val tot = total.toFloat().takeIf { it > 0f } ?: 1f
        Row(Modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            groups.forEach { (_, list, c) ->
                val w = sum(list).toFloat() / tot
                if (w > 0f) Box(Modifier.weight(w).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(c))
            }
            if (total.signum() == 0) Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(Color(0xFFE3ECF8)))
        }
    }
}

@Composable
private fun InterestCard(mi: Calc.MonthInterest) {
    val frac = if (mi.total.signum() == 0) 0f else (mi.collected.toFloat() / mi.total.toFloat())
    Box(Modifier.fillMaxWidth().soft(26.dp, Color.Transparent).background(Brush.linearGradient(listOf(Color(0xFFE4F7F0), Color(0xFFD4F2E6))))) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(t("ดอกเบี้ยที่ต้องเก็บเดือนนี้", "Interest due this month"), 14, true, P.text, maxLines = 1)
                FitTxt("฿ " + money0(mi.total), 22, true, Color(0xFF0B7A45))
                Gap(8)
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White)) {
                    Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF2FD18A), Color(0xFF0E9A55)))))
                }
                Gap(6)
                Row {
                    Txt(t("เก็บแล้ว ฿", "Collected ฿") + money0(mi.collected), 12, true, P.green, Modifier.weight(1f), maxLines = 1)
                    Txt(t("ยังไม่เก็บ ฿", "Pending ฿") + money0(mi.pending), 12, true, P.orange, maxLines = 1)
                }
            }
            Spacer(Modifier.width(14.dp))
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val sw = size.width * 0.14f
                    drawArc(Color.White, 0f, 360f, false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
                    drawArc(Color(0xFF0E9A55), -90f, 360f * frac.coerceIn(0f, 1f), false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                Txt("${(frac * 100).toInt()}%", 14, true, Color(0xFF0B7A45))
            }
        }
    }
}

@Composable
private fun FollowCard(loans: List<Loan>, pays: List<Payment>) {
    val items = loans.map { Calc.summary(it, pays) }.filter { !it.closed && (it.maxDaysOverdue > 0 || it.states.any { s -> s.kind == 2 }) }
        .sortedWith(compareBy<Calc.LoanSummary> { if (it.states.any { s -> s.kind == 2 }) 0 else 1 }.thenByDescending { it.maxDaysOverdue })
    Column(Modifier.fillMaxWidth().soft(26.dp, Color.Transparent).background(Brush.linearGradient(listOf(Color(0xFFFFF6E6), Color(0xFFFFE9C9)))).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble("!", 0xFFFFB347, 0xFFF07C16, 30); Spacer(Modifier.width(10.dp))
            Txt(t("ต้องติดตาม", "Follow up"), 17, true, P.text, Modifier.weight(1f))
            Txt(t("ทั้งหมด ${items.size} ›", "All ${items.size} ›"), 13, true, Color(0xFFC46A00),
                Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.6f)).clickable { Nav.push(Screen.FollowUp) }.padding(horizontal = 10.dp, vertical = 4.dp))
        }
        Gap(12)
        if (items.isEmpty()) Txt(t("ไม่มีรายการค้าง เยี่ยมมาก", "Nothing overdue. Nice!"), 14, false, P.text2)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            items.take(2).forEachIndexed { i, s ->
                if (i > 0) Box(Modifier.padding(horizontal = 10.dp).width(1.dp).fillMaxHeight().background(Color(0xFFF1CF9B)))
                val today = s.states.any { it.kind == 2 } && s.maxDaysOverdue == 0
                val d = Store.debtor(s.loan.debtorId)
                Column(Modifier.weight(1f).clickable { Nav.push(Screen.LoanDetail(s.loan.id)) }) {
                    SoftPill(if (today) t("ครบวันนี้", "Due today") else t("เกิน ${s.maxDaysOverdue} วัน", "${s.maxDaysOverdue}d late"), P.red)
                    Gap(6)
                    Txt(shortName(d?.name ?: "-"), 14, true, P.text, maxLines = 1)
                    Txt(t("ชำระ ฿", "Due ฿") + money0(s.overdueAmount + s.dueTodayAmount), 12, false, P.text2, maxLines = 1)
                }
            }
            if (items.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}
