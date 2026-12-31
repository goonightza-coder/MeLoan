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

// ================================================================ เมนู 1: เก็บเงิน (รุ่น 6.0) ที่เดียวที่บอกว่าเดือนนี้ต้องเก็บใคร ใครค้าง
private fun dayMonth(day: Long): String {
    val d = LocalDate.ofEpochDay(day); val en = App.prefs.lang.value == "en"
    return "${d.dayOfMonth} " + monthName(d.monthValue) + if (d.year != LocalDate.now().year) " " + ((if (en) d.year else d.year + 543) % 100) else ""
}

@Composable
fun HomeScreen() {
    val loans = Store.loans.toList(); val pays = Store.payments.toList()
    val today = Calc.today()
    var ym by remember { mutableStateOf(YearMonth.now()) }
    var cal by remember { mutableStateOf(false) }
    var f by remember { mutableStateOf(0) }          // 0 ทั้งหมด 1 ค้าง 2 วันนี้ 3 จ่ายแล้ว
    var find by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var payId by remember { mutableStateOf<String?>(null) }
    var askId by remember { mutableStateOf<String?>(null) }
    val views = Store.views()
    val dues = Calc.monthDues(loans, pays, ym, today)
    fun sum(g: (Calc.MonthDue) -> BigDecimal) = dues.fold(Calc.ZERO) { a, d -> a + g(d) }
    val people = dues.map { it.loan.debtorId }.toSet().size
    val sorted = dues.sortedWith(compareBy<Calc.MonthDue> { if (it.done) 2 else if (it.overdue.signum() > 0) 0 else 1 }.thenByDescending { it.lateDays }.thenBy { it.nextDue ?: Long.MAX_VALUE })
    fun isToday(m: Calc.MonthDue) = m.items.any { !it.isPaid && it.inst.due == today }
    val groups = listOf(sorted, sorted.filter { it.overdue.signum() > 0 }, sorted.filter { isToday(it) }, sorted.filter { it.done })
    val shown = groups[f].filter { m -> q.isBlank() || views.any { v -> v.debtor.id == m.loan.debtorId && (v.debtor.name.contains(q.trim(), true) || v.debtor.phone.contains(q.trim())) } }
    Column(Modifier.fillMaxSize().background(P.bg)) {
        Row(Modifier.fillMaxWidth().background(P.headH).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(t("เก็บเงิน", "Collect"), 20, true, Color.White, Modifier.weight(1f))
            if (Sync.active) SyncPill()
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            FixedFont {
                Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                    MonthSwitcher(ym) { ym = it; f = 0 }
                    Column(Modifier.fillMaxWidth().soft(18.dp).padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row {
                            listOf(Triple(t("ต้องเก็บ $people คน", "$people to collect"), sum { it.amount }, P.text), Triple(t("เก็บแล้ว", "Collected"), Calc.receivedInMonth(pays, ym), P.green), Triple(t("ค้างชำระ", "Overdue"), sum { it.overdue }, P.red)).forEach { (l, v, c) ->
                                Column(Modifier.weight(1f).padding(end = 6.dp)) { Txt(l, 12, false, P.text2, maxLines = 1); FitTxt("฿" + money0(v), 18, true, c) }
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(vertical = 7.dp).height(1.dp).background(Color(0xFFEDF1F7)))
                        Row {
                            Txt(t("ดอกเบี้ยเดือนนี้ ฿", "Interest ฿") + money0(sum { it.interest }), 13, true, P.blue, Modifier.weight(1f), maxLines = 1)
                            Txt(t("ดอกที่รับแล้ว ฿", "Received ฿") + money0(Calc.interestReceivedInMonth(loans, pays, ym)), 13, true, P.green, maxLines = 1)
                        }
                    }
                    Gap(9)
                    SegTabs(listOf(t("รายชื่อ", "List"), t("ปฏิทิน", "Calendar")), if (cal) 1 else 0) { cal = it == 1 }
                    Gap(8)
                    if (cal) CalendarPane(dues, ym, views, today, { payId = it }, { askId = it })
                    else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(t("ทั้งหมด", "All") to P.primary, t("ค้าง", "Late") to P.red, t("วันนี้", "Today") to P.orange, t("จ่ายแล้ว", "Paid") to P.green).forEachIndexed { i, (l, c) ->
                                Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (f == i) c else Color.White).clickable { f = i }.padding(vertical = 7.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                    FitTxt("$l ${groups[i].size}", 12, true, if (f == i) Color.White else c)
                                }
                            }
                            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (find) P.light else Color.White).clickable { find = !find; if (!find) q = "" }.padding(horizontal = 10.dp, vertical = 7.dp)) { Txt(if (find) t("ปิด", "Close") else t("ค้นหา", "Find"), 12, true, P.primary, maxLines = 1) }
                        }
                        if (find) { Gap(4); Field(t("ค้นหาชื่อหรือเบอร์โทร", "Search name or phone"), q, { q = it }) } else Gap(8)
                        if (shown.isEmpty()) Txt(if (dues.isEmpty()) t("เดือนนี้ไม่มีใครต้องเก็บเงิน", "No one to collect from this month") else t("ไม่มีรายชื่อในกลุ่มนี้", "No one here"), 14, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
                        else Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).background(Color.White).verticalScroll(rememberScrollState())) {
                            shown.forEachIndexed { i, m ->
                                val v = views.firstOrNull { it.debtor.id == m.loan.debtorId } ?: return@forEachIndexed
                                if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Color(0xFFEDF1F7)))
                                CollectRow(m, v, pays, ym, today, { payId = m.loan.id }, { askId = m.loan.id })
                            }
                            Gap(12)
                        }
                    }
                }
            }
        }
        BottomNav(0)
    }
    fun find(id: String): Pair<Store.DebtorView, Calc.LoanSummary>? = views.firstNotNullOfOrNull { v -> v.sums.firstOrNull { it.loan.id == id }?.let { v to it } }
    payId?.let { id -> find(id)?.let { (v, s) -> QuickPayConfirm(v, s) { payId = null } } }
    askId?.let { id -> find(id)?.let { (v, s) -> PersonSheet(v, s) { askId = null } } }
}

/** แถวหนึ่งสัญญา: แตะแถว = ทวง โทร นัดวัน ดูข้อมูล  ปุ่มเขียว = จ่ายแล้ว */
@Composable
private fun CollectRow(m: Calc.MonthDue, v: Store.DebtorView, pays: List<Payment>, ym: YearMonth, today: Long, onPay: () -> Unit, onOpen: () -> Unit) {
    val late = m.overdue.signum() > 0
    val nos = m.items.map { it.inst.no }.toSet()
    val (line, col) = when {
        late -> (t("ค้างรวม ฿", "Late ฿") + money0(m.overdue) + t(" · เลย ${m.lateDays} วัน", " · ${m.lateDays}d")) to P.red
        m.done -> (t("จ่ายแล้ว", "Paid") + (pays.filter { it.loanId == m.loan.id && !it.voided && it.instNo in nos }.maxOfOrNull { Calc.dayOf(it.at) }?.let { " " + dayMonth(it) } ?: "")) to P.green
        m.nextDue == today -> t("ครบวันนี้", "Due today") to P.orange
        else -> { val nd = m.nextDue ?: today; (t("ครบ ", "Due ") + dayMonth(nd) + if (nd > today) t(" · อีก ${nd - today} วัน", " · in ${nd - today}d") else "") to P.text2 }
    }
    val promise = if (m.done) null else Store.promiseOf(m.loan)
    val month = if (m.done) m.amount else m.unpaid
    Row(Modifier.fillMaxWidth().clickable { onOpen() }.padding(horizontal = 14.dp, vertical = 11.dp).alpha(if (m.done) 0.6f else 1f), verticalAlignment = Alignment.CenterVertically) {
        // ชื่อขึ้นเต็ม ยาวได้หลายบรรทัด ไม่ตัดเป็น ...
        Column(Modifier.weight(1f)) {
            Txt(shortName(v.debtor.name), 16, true)
            if (v.sums.size > 1) Txt(t("สัญญา ", "Loan ") + loanNo(m.loan), 12, false, P.text2)
            if (month.signum() > 0) Txt(t("เดือนนี้ ฿", "This month ฿") + money0(month), 14, true)
            Txt(line, 13, true, col)
            // จ่ายมาแล้วบางส่วนในเดือนนี้แต่ยังไม่หมด: บอกให้รู้ว่าเงินเข้าแล้ว
            val got = if (m.done) Calc.ZERO else Calc.receivedInMonth(pays.filter { it.loanId == m.loan.id }, ym)
            if (got.signum() > 0) Txt(t("รับมาแล้วเดือนนี้ ฿", "Received this month ฿") + money0(got), 13, true, P.green)
            if (promise != null) Txt(if (promise < today) t("เลยวันนัด ", "Missed promise ") + dayMonth(promise) else t("นัดจ่าย ", "Promised ") + dayMonth(promise), 13, true, if (promise < today) P.red else P.purple)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.width(86.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (m.done) Box(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFFE2F6EB)), contentAlignment = Alignment.Center) { Txt(t("✓ แล้ว", "✓ Paid"), 13, true, P.green, maxLines = 1) }
            else {
                Box(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(P.grad(0xFF2FD18A, 0xFF0E9A55)).clickable { onPay() }, contentAlignment = Alignment.Center) { Txt(t("จ่ายแล้ว", "Paid"), 14, true, Color.White, maxLines = 1) }
                Box(Modifier.fillMaxWidth().clickable { onOpen() }.padding(top = 8.dp, bottom = 2.dp), contentAlignment = Alignment.Center) { Txt(t("ทวง / นัด ›", "Remind ›"), 13, true, P.primary, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun CalendarPane(dues: List<Calc.MonthDue>, ym: YearMonth, views: List<Store.DebtorView>, today: Long, onPay: (String) -> Unit, onOpen: (String) -> Unit) {
    val now = LocalDate.ofEpochDay(today)
    var sel by remember(ym) { mutableStateOf(if (YearMonth.from(now) == ym) now.dayOfMonth else 1) }
    val byDay = dues.flatMap { m -> m.items.map { m to it } }.groupBy { LocalDate.ofEpochDay(it.second.inst.due).dayOfMonth }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().soft(18.dp).padding(horizontal = 6.dp, vertical = 8.dp)) {
            Row { listOf(t("อา", "Su"), t("จ", "Mo"), t("อ", "Tu"), t("พ", "We"), t("พฤ", "Th"), t("ศ", "Fr"), t("ส", "Sa")).forEach { Txt(it, 12, true, P.text2, Modifier.weight(1f), TextAlign.Center, 1) } }
            val first = ym.atDay(1).dayOfWeek.value % 7
            for (w in 0 until (first + ym.lengthOfMonth() + 6) / 7) Row {
                for (c in 0 until 7) {
                    val day = w * 7 + c - first + 1
                    if (day < 1 || day > ym.lengthOfMonth()) Spacer(Modifier.weight(1f).height(42.dp))
                    else {
                        val items = byDay[day].orEmpty()
                        val dot = when { items.isEmpty() -> Color.Transparent; items.any { it.second.inst.due < today && !it.second.isPaid } -> P.red; items.any { !it.second.isPaid } -> P.orange; else -> P.green }
                        val isNow = YearMonth.from(now) == ym && now.dayOfMonth == day
                        Column(Modifier.weight(1f).height(42.dp).clickable { sel = day }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(if (sel == day) P.primary else if (isNow) P.light else Color.Transparent), contentAlignment = Alignment.Center) { Txt("$day", 14, sel == day || isNow, if (sel == day) Color.White else P.text) }
                            Gap(2); Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                listOf(P.green to t("จ่ายแล้ว", "Paid"), P.orange to t("ครบกำหนด", "Due"), P.red to t("ค้าง", "Late")).forEach { (c, l) -> Box(Modifier.size(7.dp).clip(CircleShape).background(c)); Txt("  $l     ", 11, false, P.text2) }
            }
        }
        Gap(10)
        val items = byDay[sel].orEmpty()
        Txt(Fmt.date(ym.atDay(sel).toEpochDay()) + " · " + if (items.isEmpty()) t("ไม่มีงวดครบกำหนด", "nothing due") else "${items.size} " + t("รายการ", "items"), 14, true, P.text2, Modifier.padding(start = 4.dp, bottom = 6.dp))
        if (items.isNotEmpty()) Column(Modifier.fillMaxWidth().soft(18.dp)) {
            items.forEachIndexed { i, (m, st) ->
                val v = views.firstOrNull { it.debtor.id == m.loan.debtorId } ?: return@forEachIndexed
                if (i > 0) HLine()
                Row(Modifier.fillMaxWidth().clickable { onOpen(m.loan.id) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Txt(shortName(v.debtor.name), 15, true); Txt(t("สัญญา ", "Loan ") + loanNo(m.loan) + t(" · งวด ", " · #") + st.inst.no, 12, false, P.text2, maxLines = 1) }
                    Txt("฿" + money0(if (st.isPaid) st.inst.amount else st.unpaid), 14, true, P.text, maxLines = 1); Spacer(Modifier.width(8.dp))
                    if (st.isPaid) SoftPill(t("✓ แล้ว", "✓ Paid"), P.green) else EBtn(t("จ่ายแล้ว", "Paid"), { onPay(m.loan.id) }, Modifier.width(86.dp), kind = 0, height = 36, size = 13)
                }
            }
        }
        Gap(16)
    }
}

/** ข้อความทวงที่แก้ได้ก่อนส่ง สุภาพ บอกงวด ยอด และบัญชีรับโอน */
private fun remindText(v: Store.DebtorView, s: Calc.LoanSummary): String {
    val today = Calc.today()
    val due = s.states.filter { !it.isPaid && it.inst.due <= today }.ifEmpty { listOfNotNull(s.nextUnpaid) }
    val total = due.fold(Calc.ZERO) { a, x -> a + x.unpaid }
    val bank = Store.wallets.firstOrNull { it.type == 1 && it.accNo.isNotBlank() }
    return buildString {
        append("สวัสดีครับ คุณ" + shortName(v.debtor.name) + "\n")
        append(if (due.any { it.inst.due < today }) "แจ้งยอดที่ถึงกำหนดชำระแล้ว\n" else "แจ้งเตือนยอดที่จะถึงกำหนดชำระ\n")
        due.take(6).forEach { append("- งวดวันที่ " + Fmt.date(it.inst.due) + " ยอด " + Fmt.money(it.unpaid) + " บาท\n") }
        if (due.size > 6) append("- และงวดอื่นอีก ${due.size - 6} งวด\n")
        if (due.size > 1) append("รวม " + Fmt.money(total) + " บาท\n")
        if (bank != null) append("โอนได้ที่ " + listOf(bank.bank, bank.accNo, bank.name).filter { it.isNotBlank() }.joinToString(" ") + "\n")
        append("หากชำระแล้ว ขออภัยด้วยครับ")
        if (App.prefs.company.value.isNotBlank()) append("\n" + App.prefs.company.value)
    }
}

/** สิ่งที่ทำได้กับสัญญานี้ ใช้จากหน้าเก็บเงิน */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PersonSheet(v: Store.DebtorView, s: Calc.LoanSummary, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var page by remember { mutableStateOf(0) }      // 0 เมนู 1 ทวง 2 นัด
    var text by remember { mutableStateOf(remindText(v, s)) }
    val today = Calc.today()
    val cur = Store.promiseOf(s.loan)
    var day by remember { mutableStateOf(cur?.coerceAtLeast(today) ?: (today + 1)) }
    fun go(i: android.content.Intent) = runCatching { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { toast(t("เปิดไม่ได้", "Could not open")) }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onClose, containerColor = Color.White) {
        FixedFont {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
                Txt(shortName(v.debtor.name) + t(" · สัญญา ", " · loan ") + loanNo(s.loan), 18, true)
                val due = s.overdueAmount + s.dueTodayAmount
                Txt(if (due.signum() > 0) t("ต้องจ่ายตอนนี้ ฿", "Due now ฿") + Fmt.money(due) else s.nextUnpaid?.let { t("งวดต่อไป ", "Next ") + Fmt.date(it.inst.due) + " · ฿" + Fmt.money(it.unpaid) } ?: t("จ่ายครบแล้ว", "Fully paid"), 14, true, if (s.overdueAmount.signum() > 0) P.red else P.text2)
                Gap(8)
                when (page) {
                    0 -> {
                        class Act(val title: String, val sub: String, val glyph: String, val a: Long, val b: Long, val go: () -> Unit)
                        listOfNotNull(
                            if (!s.closed) Act(t("ทวง / แจ้งยอด", "Send reminder"), t("ส่งข้อความทาง LINE หรือ SMS", "By LINE or SMS"), "!", 0xFFFF8A4C, 0xFFE8531E) { page = 1 } else null,
                            if (v.debtor.phone.isNotBlank()) Act(t("โทร", "Call"), v.debtor.phone, "undo", 0xFF5FA2FF, 0xFF1E6BE6) { go(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + v.debtor.phone))) } else null,
                            if (!s.closed) Act(t("นัดวันจ่าย", "Promise date"), cur?.let { t("นัดไว้ ", "Set for ") + Fmt.date(it) } ?: t("จดวันที่ลูกหนี้บอกว่าจะจ่าย", "Note when they said they will pay"), "pause", 0xFF9B6BFF, 0xFF6A3FE0) { page = 2 } else null,
                            if (!s.closed) Act(t("รับเงินแบบใส่ยอดเอง", "Receive a custom amount"), t("จ่ายไม่ครบ หรือจ่ายวันอื่น", "Partial or another date"), "฿", 0xFF2FD18A, 0xFF0E9A55) { onClose(); Nav.push(Screen.ReceiveDue(s.loan.id)) } else null,
                            Act(t("ดูสัญญา", "Open loan"), t("ตารางงวด ใบเสร็จ จัดการสัญญา", "Schedule, receipts, manage"), "list", 0xFF8FA6C8, 0xFF5E7CA8) { onClose(); Nav.push(Screen.LoanDetail(s.loan.id)) }
                        ).forEachIndexed { i, a ->
                            if (i > 0) HLine()
                            Row(Modifier.fillMaxWidth().clickable { a.go() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconBubble(a.glyph, a.a, a.b, 38); Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) { Txt(a.title, 15, true); Txt(a.sub, 12, false, P.text2) }
                                Txt("›", 22, true, Color(0xFFB4C0D4))
                            }
                        }
                    }
                    1 -> {
                        Field(t("ข้อความ (แก้ได้)", "Message (editable)"), text, { text = it }, singleLine = false)
                        EBtn(t("ส่งทาง LINE หรือแอปอื่น", "Send via LINE or another app"), {
                            go(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), t("ส่งข้อความ", "Send"))); onClose()
                        }, Modifier.fillMaxWidth(), kind = 0, height = 48)
                        if (v.debtor.phone.isNotBlank()) { Gap(8); EBtn(t("ส่ง SMS", "Send SMS"), { go(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + v.debtor.phone)).putExtra("sms_body", text)); onClose() }, Modifier.fillMaxWidth(), kind = 2) }
                    }
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(t("พรุ่งนี้", "Tomorrow") to 1L, t("3 วัน", "3 days") to 3L, t("7 วัน", "7 days") to 7L).forEach { (l, n) ->
                                val on = day == today + n
                                Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (on) P.primary else P.light).clickable { day = today + n }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Txt(l, 14, true, if (on) Color.White else P.primary, maxLines = 1) }
                            }
                        }
                        Gap(10)
                        DateField(t("วันที่นัดจ่าย", "Promised date"), day, { day = it })
                        Txt(t("จดไว้เตือนตัวเองเท่านั้น วันครบกำหนดและยอดไม่เปลี่ยน", "A note only. Due dates and amounts do not change."), 12, false, P.text2); Gap(8)
                        EBtn(t("บันทึกวันนัด", "Save"), { if (day < today) toast(t("เลือกวันนี้หรือหลังจากนี้", "Pick today or later")) else { Store.setPromise(s.loan.id, day); toast(t("จดวันนัดแล้ว", "Saved")); onClose() } }, Modifier.fillMaxWidth(), kind = 1, height = 48)
                        if (cur != null) { Gap(8); EBtn(t("ลบวันนัด", "Remove"), { Store.setPromise(s.loan.id, -1L); onClose() }, Modifier.fillMaxWidth(), kind = 3) }
                    }
                }
            }
        }
    }
}
