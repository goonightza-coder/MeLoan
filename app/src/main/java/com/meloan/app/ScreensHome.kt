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
    val now = LocalDate.now()
    val monthLabel = monthName(now.monthValue) + " " + (if (App.prefs.lang.value == "en") now.year else now.year + 543)
    val capLeft = Calc.available(Calc.capitalTotal(capList, exps), st.principalLeft)
    val profLeft = Calc.profitRemaining(loans, pays, capList, exps)
    val mi = Calc.monthInterest(loans, pays)
    Column(Modifier.fillMaxSize().background(P.bg)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            FixedFont {
                Column(Modifier.fillMaxSize()) {
                    // ---------- หัว: ทักทาย + การ์ดเงินรวมคงเหลือ (พอดีหน้าเดียว ไม่ต้องเลื่อน)
                    Box(Modifier.fillMaxWidth().weight(1.55f)) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(0.62f).clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)).background(P.head))
                        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                                    Txt(App.prefs.ownerName.value.trim().take(1).ifBlank { "M" }, 19, true, Color.White)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Txt(t("สวัสดีครับ", "Hello"), 12, false, P.soft, maxLines = 1)
                                    Txt(App.prefs.ownerName.value, 18, true, Color.White, maxLines = 1)
                                }
                                if (Sync.active) SyncPill()
                                BellButton()
                            }
                            FundsCard(capList.isEmpty() && profLeft.signum() == 0, capLeft, profLeft, Modifier.weight(1f))
                        }
                    }
                    Column(Modifier.weight(3.2f).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 8.dp)) {
                        HomeHead(t("กระเป๋าเงิน", "Wallets"), t("จัดการ ›", "Manage ›"), P.primary) { Nav.push(Screen.Wallets) }
                        HomeWalletStrip()
                        Gap(10)
                        HomeHead(t("ดอกเบี้ยที่ต้องเก็บเดือนนี้", "Interest due this month"), monthLabel)
                        Column(Modifier.fillMaxWidth().weight(1.35f).soft(22.dp).clickable { Nav.push(Screen.FollowUp) }.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBubble("%", 0xFF2FD18A, 0xFF0E9A55, 30); Spacer(Modifier.width(10.dp))
                                Txt("฿ " + Fmt.money(mi.total), 24, true, P.text, maxLines = 1)
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE3ECF8)))
                            Gap(2)
                            SplitRow(t("เก็บแล้ว", "Collected"), "฿ " + Fmt.money(mi.collected), P.green, t("ยังไม่ได้เก็บ", "Pending"), "฿ " + Fmt.money(mi.pending), P.orange, compact = true)
                        }
                        Gap(10)
                        HomeHead(t("ติดตามเงิน", "Collections"))
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DueBox(t("ต้องเก็บวันนี้", "Due today"), "+", 0xFF5FA2FF, 0xFF1E6BE6, P.primary, st.dueTodayCount, st.dueToday, 1, Modifier.weight(1f).fillMaxHeight())
                            DueBox(t("ค้างชำระ", "Overdue"), "!", 0xFFFF7B7B, 0xFFE23C3C, P.red, st.overdueCount, st.overdue, 0, Modifier.weight(1f).fillMaxHeight())
                        }
                        Gap(10)
                        HomeHead(t("รายจ่าย", "Expenses"), monthLabel)
                        Row(Modifier.fillMaxWidth().weight(0.6f).soft(22.dp).clickable { Nav.push(Screen.Expenses) }.padding(horizontal = 18.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            IconBubble("minus", 0xFFFF7B7B, 0xFFE23C3C, 30); Spacer(Modifier.width(10.dp))
                            Txt(t("รายจ่ายเดือนนี้", "This month"), 14, false, P.text2, Modifier.weight(1f), maxLines = 1)
                            Txt("฿ " + Fmt.money(Calc.expenseSum(Calc.expensesOfMonth(exps, YearMonth.now()))), 20, true, P.red, maxLines = 1)
                            Spacer(Modifier.width(8.dp))
                            Txt("›", 22, true, P.grey)
                        }
                    }
                }
            }
        }
        BottomNav(0)
    }
}

@Composable
private fun FundsCard(empty: Boolean, capLeft: BigDecimal, profLeft: BigDecimal, modifier: Modifier) {
    Box(modifier.fillMaxWidth().soft(26.dp, Color.Transparent).background(P.hero).clickable { Nav.push(if (Cloud.canManage) Screen.Capital else Screen.Wallets) }) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Color.White.copy(alpha = 0.10f), size.width * 0.42f, Offset(size.width * 0.98f, size.height * 1.1f))
            drawCircle(Color.White.copy(alpha = 0.06f), size.width * 0.26f, Offset(size.width * 0.72f, size.height * 1.3f))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceEvenly) {
            if (empty) {
                Txt(t("ยังไม่ได้ตั้งเงินทุน: แตะเพื่อใส่เงินทุนสำหรับปล่อย", "No capital yet: tap to add"), 15, true, Color.White)
            } else {
                Column {
                    Txt(t("เงินรวมคงเหลือ", "Total funds left"), 13, false, P.soft, maxLines = 1)
                    FitTxt("฿ " + Fmt.money(capLeft + profLeft), 30, true, Color.White)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.22f)))
                SplitRow(t("เงินต้นคงเหลือ", "Principal left"), "฿ " + Fmt.money(capLeft), Color.White,
                    t("กำไรคงเหลือ", "Profit left"), "฿ " + Fmt.money(profLeft), Color(0xFFFFE08A), P.soft, Color.White.copy(alpha = 0.22f), compact = true)
            }
        }
    }
}

@Composable
private fun HomeHead(title: String, right: String? = null, rightColor: Color = P.text2, onRight: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, 13, true, P.text2, Modifier.weight(1f), maxLines = 1)
        if (right != null) Txt(right, 13, onRight != null, rightColor, if (onRight != null) Modifier.clickable { onRight() } else Modifier)
    }
}

@Composable
private fun DueBox(label: String, glyph: String, a: Long, b: Long, color: Color, count: Int, amount: BigDecimal, group: Int, modifier: Modifier) {
    Column(modifier.soft(22.dp).clickable { Nav.push(Screen.FollowOnly(group)) }.padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.SpaceEvenly) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(glyph, a, b, 24); Spacer(Modifier.width(8.dp))
            Txt(label, 13, true, color, Modifier.weight(1f), maxLines = 1)
            Txt("$count " + t("ราย", "ppl"), 11, true, color, Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 7.dp, vertical = 1.dp), maxLines = 1)
        }
        Txt("฿ " + Fmt.money(amount), 20, true, P.text, maxLines = 1)
    }
}
