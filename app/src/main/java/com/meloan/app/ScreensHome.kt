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

// helpers
private fun sumPaid(pays: List<Payment>, ym: YearMonth) =
    pays.filter { !it.voided && YearMonth.from(LocalDate.ofEpochDay(Calc.dayOf(it.at))) == ym }.fold(Calc.ZERO) { a, p -> a + p.amount }

/** % เปลี่ยนจากเดือนก่อน (null ถ้าเดือนก่อนเป็นศูนย์) */
private fun deltaPct(now: BigDecimal, prev: BigDecimal): Int? =
    if (prev.signum() == 0) null else now.subtract(prev).multiply(BigDecimal(100)).divide(prev, 0, RoundingMode.HALF_UP).toInt()

// ================================================================ หน้าแรก (รุ่น 4.0 ใช้ง่าย: วันนี้ต้องทำอะไร)

@Composable
fun HomeScreen() {
    val loans = Store.loans.toList(); val pays = Store.payments.toList()
    val capList = Store.capital.toList(); val exps = Store.expenses.toList()
    val st = Calc.stats(loans, pays)
    val capLeft = Calc.available(Calc.capitalTotal(capList, exps), st.principalLeft)
    val profLeft = Calc.profitRemaining(loans, pays, capList, exps)
    val today = Calc.today()
    val ym = YearMonth.now()
    val views = Store.views()
    val todayPeople = views.count { it.dueToday.signum() > 0 }
    val latePeople = views.count { it.overdue.signum() > 0 }
    val collect = views.filter { (it.overdue + it.dueToday).signum() > 0 }.sortedByDescending { it.maxDays }
    val mi = Calc.monthInterest(loans, pays)
    val monthExps = Calc.expensesOfMonth(exps, ym)
    val dow = listOf("จันทร์", "อังคาร", "พุธ", "พฤหัสบดี", "ศุกร์", "เสาร์", "อาทิตย์")[LocalDate.now().dayOfWeek.value - 1]
    Column(Modifier.fillMaxSize().background(P.bg)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            FixedFont {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    // ---------- หัว + เงินในมือ
                    Box(Modifier.fillMaxWidth()) {
                        Box(Modifier.fillMaxWidth().height(190.dp).background(P.headH))
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Txt(t("สวัสดี คุณ", "Hello, ") + App.prefs.ownerName.value, 18, true, Color.White, maxLines = 1)
                                    Txt(t("วัน$dow ที่ ", "") + Fmt.date(today), 12, false, P.soft, maxLines = 1)
                                }
                                if (Sync.active) SyncPill()
                                BellButton()
                            }
                            Column(Modifier.fillMaxWidth().clickable { Nav.push(Screen.Wallets) }.padding(top = 14.dp, bottom = 12.dp)) {
                                Txt(t("เงินในมือตอนนี้", "Money on hand"), 13, false, P.soft)
                                FitTxt("฿ " + Fmt.money(capLeft + profLeft), 28, true, Color.White)
                                Txt(t("ต้นทุน ฿", "Capital ฿") + money0(capLeft) + t("  ·  กำไร ฿", "  ·  Profit ฿") + money0(profLeft), 12, false, Color.White.copy(alpha = 0.9f), maxLines = 1)
                            }
                            // ---------- ภาพรวม 4 กล่อง
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Tile(t("ต้องเก็บวันนี้", "Due today"), "฿ " + money0(st.dueToday), "$todayPeople " + t("คน", "people"), P.blue, Modifier.weight(1f)) { Nav.push(Screen.FollowOnly(1)) }
                                Tile(t("ค้างชำระ", "Overdue"), "฿ " + money0(st.overdue), "$latePeople " + t("คน", "people"), P.red, Modifier.weight(1f)) { Nav.push(Screen.FollowOnly(0)) }
                            }
                            Gap(10)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Tile(t("รับเงินเดือนนี้", "Received this month"), "฿ " + money0(sumPaid(pays, ym)), t("ดอก ฿", "Interest ฿") + money0(mi.collected), P.green, Modifier.weight(1f)) { Nav.push(Screen.History) }
                                Tile(t("รายจ่ายเดือนนี้", "Expenses this month"), "฿ " + money0(Calc.expenseSum(monthExps)), "${monthExps.size} " + t("รายการ", "items"), P.orange, Modifier.weight(1f)) { Nav.push(Screen.Expenses) }
                            }
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Gap(10)
                        // ---------- ดอกเบี้ยเดือนนี้
                        val pct = if (mi.total.signum() == 0) 0 else mi.collected.multiply(BigDecimal(100)).divide(mi.total, 0, RoundingMode.HALF_UP).toInt()
                        Column(Modifier.fillMaxWidth().soft(20.dp).padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Txt(t("ดอกเบี้ยเดือนนี้", "Interest this month"), 14, true, P.text, Modifier.weight(1f), maxLines = 1)
                                Txt(t("เก็บแล้ว $pct%", "$pct% collected"), 13, true, P.green, maxLines = 1)
                            }
                            Gap(8)
                            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFE6EDF8))) {
                                Box(Modifier.fillMaxWidth(pct / 100f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(P.green))
                            }
                            Gap(8)
                            Row {
                                Txt(t("เก็บแล้ว ฿", "Collected ฿") + money0(mi.collected), 12, false, P.green, Modifier.weight(1f), maxLines = 1)
                                Txt(t("ยังไม่เก็บ ฿", "Pending ฿") + money0(mi.pending), 12, false, P.orange, maxLines = 1)
                            }
                        }
                        Gap(14)
                        // ---------- ต้องเก็บเงิน
                        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt(t("ต้องเก็บเงิน", "To collect"), 15, true, P.text, Modifier.weight(1f))
                            if (collect.isNotEmpty()) Txt(t("ดูทั้งหมด ${collect.size} คน ›", "All ${collect.size} ›"), 13, true, P.primary, Modifier.clickable { Nav.tab(Screen.Debtors()) })
                        }
                        Gap(6)
                        if (collect.isEmpty()) {
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFFE4F7EE)).padding(16.dp)) {
                                Txt(t("วันนี้ไม่มีใครต้องเก็บเงิน ทุกคนจ่ายตรงเวลา", "No one to collect from today"), 14, true, P.green)
                            }
                        } else Column(Modifier.fillMaxWidth().soft(20.dp)) {
                            collect.take(3).forEachIndexed { i, v ->
                                if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Color(0xFFEEF2F8)))
                                val (line, col) = statusLine(v)
                                val loan = urgentLoan(v)
                                Row(Modifier.fillMaxWidth().clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(col)); Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Txt(v.debtor.name, 15, true, maxLines = 1)
                                        Txt(if (v.overdue.signum() > 0) t("เลยมา ${v.maxDays} วัน", "${v.maxDays} days late") else line, 12, true, col, maxLines = 1)
                                    }
                                    Txt("฿ " + money0(v.overdue + v.dueToday), 15, true, P.text, maxLines = 1)
                                    Spacer(Modifier.width(10.dp))
                                    EBtn(t("+ รับเงิน", "+ Receive"), { loan?.let { Nav.push(Screen.ReceiveDue(it.loan.id)) } }, Modifier.width(96.dp), kind = 0, height = 36, size = 13)
                                }
                            }
                        }
                        Gap(14)
                    }
                }
            }
        }
        BottomNav(0)
    }
}

@Composable
private fun Tile(label: String, value: String, sub: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.soft(20.dp).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(14.dp).clip(RoundedCornerShape(2.dp)).background(color)); Spacer(Modifier.width(6.dp))
            Txt(label, 13, true, P.text, maxLines = 1)
        }
        Gap(6)
        FitTxt(value, 19, true, color)
        Txt(sub, 12, false, P.text2, maxLines = 1)
    }
}
