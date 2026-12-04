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
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val loans = Store.loans.toList(); val pays = Store.payments.toList()
    val capList = Store.capital.toList(); val exps = Store.expenses.toList()
    val st = Calc.stats(loans, pays)
    val capLeft = Calc.available(Calc.capitalTotal(capList, exps), st.principalLeft)
    val profLeft = Calc.profitRemaining(loans, pays, capList, exps)
    val today = Calc.today()
    val views = Store.views()
    val collect = views.filter { (it.overdue + it.dueToday).signum() > 0 }.sortedByDescending { it.maxDays }
    val total = collect.fold(Calc.ZERO) { a, v -> a + v.overdue + v.dueToday }
    val soon = views.filter { v -> (v.overdue + v.dueToday).signum() == 0 && v.hasLoans && !v.allPaid && (v.nextDue?.let { it - today in 1..3 } == true) }
        .sortedBy { it.nextDue }
    var showAll by remember { mutableStateOf(false) }
    val now = LocalDate.now()
    val dow = listOf("จันทร์", "อังคาร", "พุธ", "พฤหัสบดี", "ศุกร์", "เสาร์", "อาทิตย์")[now.dayOfWeek.value - 1]
    Column(Modifier.fillMaxSize().background(P.bg)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            FixedFont {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    // ---------- หัว
                    Row(Modifier.fillMaxWidth().background(P.headH).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt(t("สวัสดี คุณ", "Hello, ") + App.prefs.ownerName.value, 21, true, Color.White, maxLines = 1)
                            Txt(t("วัน$dow ที่ ", "") + Fmt.date(today), 14, false, P.soft, maxLines = 1)
                        }
                        if (Sync.active) SyncPill()
                        BellButton()
                    }
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        // ---------- สรุปวันนี้
                        if (collect.isEmpty()) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(P.grad(0xFF2FD18A, 0xFF0E9A55)).padding(20.dp)) {
                                Txt(t("วันนี้ไม่มีใครต้องเก็บเงิน", "No one to collect from today"), 21, true, Color.White)
                                Gap(2); Txt(t("ทุกคนจ่ายตรงเวลา เรียบร้อยดี", "Everyone is on time"), 15, false, Color.White.copy(alpha = 0.9f))
                            }
                        } else {
                            Row(Modifier.fillMaxWidth().soft(24.dp).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Txt(t("วันนี้ต้องเก็บเงิน", "Collect today from"), 15, false, P.text2)
                                    Txt("${collect.size} " + t("คน", "people"), 32, true, P.text)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Txt(t("รวมทั้งหมด", "Total"), 15, false, P.text2)
                                    Txt("฿ " + money0(total), 28, true, P.red, maxLines = 1)
                                }
                            }
                            Gap(18)
                            Txt(t("รายชื่อที่ต้องเก็บ", "To collect"), 18, true, P.text)
                            Txt(t("ได้รับเงินแล้ว กดปุ่มสีเขียว", "Got the money? Tap the green button"), 14, false, P.text2)
                            Gap(10)
                            (if (showAll) collect else collect.take(5)).forEach { v ->
                                val (line, col) = statusLine(v)
                                val loan = urgentLoan(v)
                                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).soft(24.dp).clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }) {
                                    Box(Modifier.width(8.dp).fillMaxHeight().background(col))
                                    Column(Modifier.weight(1f).padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Txt(v.debtor.name, 19, true, maxLines = 1)
                                                Txt(line, 14, true, col, maxLines = 2)
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Txt("฿ " + money0(v.overdue + v.dueToday), 23, true, P.text, maxLines = 1)
                                        }
                                        Gap(12)
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            EBtn(t("+ รับเงิน", "+ Receive"), { loan?.let { Nav.push(Screen.ReceiveDue(it.loan.id)) } }, Modifier.weight(1f), kind = 0)
                                            EBtn(t("โทร", "Call"), {
                                                if (v.debtor.phone.isNotBlank()) ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + v.debtor.phone)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                                else toast(t("ไม่มีเบอร์โทร", "No phone number"))
                                            }, Modifier.width(100.dp), kind = 2)
                                        }
                                    }
                                }
                                Gap(12)
                            }
                            if (collect.size > 5) Txt(if (showAll) t("ย่อรายการ", "Show less") else t("ดูอีก ${collect.size - 5} คน  ›", "See ${collect.size - 5} more  ›"), 17, true, P.primary,
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { showAll = !showAll }.padding(10.dp), TextAlign.Center)
                        }
                        // ---------- ใกล้ถึงกำหนด
                        if (soon.isNotEmpty()) {
                            Gap(18)
                            Txt(t("ใกล้ถึงกำหนด (3 วันข้างหน้า)", "Coming up (next 3 days)"), 18, true, P.text)
                            Gap(8)
                            Column(Modifier.fillMaxWidth().soft(24.dp)) {
                                soon.forEachIndexed { i, v ->
                                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Color(0xFFE3ECF8)))
                                    val dd = ((v.nextDue ?: today) - today).toInt()
                                    val amt = urgentLoan(v)?.nextUnpaid?.unpaid ?: Calc.ZERO
                                    Row(Modifier.fillMaxWidth().clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Txt(v.debtor.name, 17, true, maxLines = 1)
                                            Txt(if (dd == 1) t("พรุ่งนี้", "Tomorrow") else t("อีก $dd วัน", "In $dd days"), 14, true, P.orange)
                                        }
                                        Txt("฿ " + money0(amt), 19, true, P.text, maxLines = 1)
                                    }
                                }
                            }
                        }
                        // ---------- เงินในมือ
                        Gap(18)
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(P.hero).clickable { Nav.push(Screen.Wallets) }.padding(18.dp)) {
                            Txt(t("เงินในมือตอนนี้", "Money on hand"), 15, false, P.soft)
                            FitTxt("฿ " + Fmt.money(capLeft + profLeft), 30, true, Color.White)
                            Gap(4)
                            Txt(t("ต้นทุน ฿", "Capital ฿") + money0(capLeft) + t("  ·  กำไร ฿", "  ·  Profit ฿") + money0(profLeft), 14, false, Color.White.copy(alpha = 0.9f), maxLines = 1)
                        }
                        Gap(14)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            EBtn(t("+ ปล่อยกู้ใหม่", "+ New loan"), { Nav.push(Screen.Debtors(true)) }, Modifier.weight(1f), kind = 1)
                            EBtn(t("บันทึกรายจ่าย", "Add expense"), { Nav.push(Screen.ExpenseForm()) }, Modifier.weight(1f), kind = 2)
                        }
                        Gap(16)
                    }
                }
            }
        }
        BottomNav(0)
    }
}
