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


@Composable
private fun HomeLabel(title: String, right: String? = null, rightColor: Color = P.text2, onRight: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, 13, true, P.text2, Modifier.weight(1f), maxLines = 1)
        if (right != null) Txt(right, 13, onRight != null, rightColor, if (onRight != null) Modifier.clickable { onRight() } else Modifier)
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
                        Txt(v.debtor.name, 18, true)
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
    // เมนู 2: ทะเบียนสัญญา หนึ่งแถวต่อหนึ่งสัญญา ไม่มีปุ่มรับเงิน (เก็บเงินอยู่เมนูแรก)
    val rows = filtered.flatMap { v -> v.sums.map { v to it } }.sortedWith(compareBy({ it.first.debtor.name }, { it.second.loan.startDay }))
    val live = rows.filter { !it.second.closed }; val done = rows.filter { it.second.closed }
    val noLoans = filtered.filter { !it.hasLoans }.sortedBy { it.debtor.name }
    var tab by remember { mutableStateOf(0) }
    val list = if (tab == 0) live else done
    Page(t("ลูกหนี้", "Debtors"), back = false, nav = 1, bottom = {
        Row(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EBtn(t("+ ลูกหนี้ใหม่", "+ New debtor"), { Nav.push(Screen.DebtorForm(null)) }, Modifier.weight(1f), kind = 2)
            EBtn(t("+ ปล่อยกู้", "+ New loan"), { Nav.push(Screen.Debtors(true)) }, Modifier.weight(1f), kind = 1)
        }
    }) {
        Field(t("ค้นหาชื่อหรือเบอร์โทร", "Search name or phone"), q, { q = it })
        SegTabs(listOf(t("กำลังผ่อน ${live.size}", "Active ${live.size}"), t("ปิดแล้ว ${done.size}", "Closed ${done.size}")), tab) { tab = it }
        Gap(10)
        if (list.isEmpty() && (tab == 1 || noLoans.isEmpty())) Txt(if (q.isNotBlank()) t("ไม่พบชื่อนี้", "No match") else if (tab == 1) t("ยังไม่มีสัญญาที่ปิด", "No closed loans") else t("ยังไม่มีลูกหนี้ กดปุ่มด้านล่างเพื่อเพิ่ม", "No debtors yet"), 15, false, P.text2, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)
        if (list.isNotEmpty()) { LoanTable(list); Gap(10) }
        if (tab == 0 && noLoans.isNotEmpty()) {
            SecHead(t("ยังไม่มีสัญญา (${noLoans.size})", "No loans yet (${noLoans.size})"))
            noLoans.forEach { v ->
                Row(Modifier.card(12.dp).clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }, verticalAlignment = Alignment.CenterVertically) {
                    Avatar(v.debtor.photo, v.debtor.name, 38); Spacer(Modifier.width(10.dp))
                    Txt(v.debtor.name, 15, true, modifier = Modifier.weight(1f)); Txt("›", 22, true, Color(0xFFB4C0D4))
                }
                Gap(8)
            }
        }
    }
}

/** งวดที่จะรับเมื่อกด "จ่ายแล้ว": งวดที่ถึงกำหนดแล้วทั้งหมด ถ้าไม่มีใช้งวดถัดไป (จ่ายล่วงหน้า) */
private fun quickTargets(s: Calc.LoanSummary, day: Long): List<Calc.InstState> {
    val open = Calc.states(s.loan, Store.payments.toList(), day).filter { !it.isPaid }
    return open.filter { it.inst.due <= day }.ifEmpty { open.take(1) }
}

@Composable
fun QuickPayConfirm(v: Store.DebtorView, s: Calc.LoanSummary, onClose: () -> Unit) {
    val day = Calc.today()
    val allDue = quickTargets(s, day)
    // ค้างหลายงวด: ต้องเลือกก่อนว่าจ่ายงวดเดียวหรือทั้งหมด (0 = ยังไม่เลือก)
    var pick by remember { mutableStateOf(if (allDue.size > 1) 0 else 2) }
    val targets = when (pick) { 0 -> emptyList(); 1 -> allDue.take(1); else -> allDue }
    val amt = targets.fold(Calc.ZERO) { a, st -> a + st.unpaid + st.penaltyDue }
    var channel by remember { mutableStateOf(0) }
    val wallet = walletForChannel(channel, defaultWallet())
    var busy by remember { mutableStateOf(false) }
    val late = allDue.count { it.kind == 3 }
    androidx.compose.material3.AlertDialog(onDismissRequest = onClose, containerColor = Color.White, shape = RoundedCornerShape(24.dp),
        title = { Txt(t("ยืนยัน ", "Confirm ") + shortName(v.debtor.name) + t(" จ่ายแล้ว?", " paid?"), 18, true) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            if (allDue.size > 1) {
                Txt(t("เขาจ่ายเท่าไร", "How much was paid?"), 15, true); Gap(6)
                listOf(Triple(1, t("งวดเดียว", "One installment"), allDue.take(1)), Triple(2, t("ทั้งหมดที่ค้าง ${allDue.size} งวด", "All ${allDue.size} due"), allDue)).forEach { (k, label, list) ->
                    val on = pick == k
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) Color(0xFFE4F7EE) else Color.White).border(2.dp, if (on) P.green else Color(0xFFD5DEEC), RoundedCornerShape(14.dp))
                        .clickable { pick = k }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt((if (on) "✓ " else "") + label, 14, true, if (on) P.green else P.text, Modifier.weight(1f))
                        Txt("฿" + money0(list.fold(Calc.ZERO) { a, st -> a + st.unpaid + st.penaltyDue }), 16, true, if (on) P.green else P.text, maxLines = 1)
                    }
                    Gap(7)
                }
                if (pick == 1) { Txt(t("ตัดงวดเก่าสุดก่อน: งวดวันที่ ", "Goes to the oldest one: ") + Fmt.date(allDue.first().inst.due), 12, false, P.text2); Gap(7) }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFF5F8FD)).padding(14.dp)) {
                listOf(Triple(t("สัญญา", "Loan"), t("สัญญา ", "Loan ") + loanNo(s.loan) + (if (late > 0) t(" · ค้าง $late งวด", " · $late late") else ""), P.text),
                    Triple(t("ยอดที่รับ", "Amount"), if (pick == 0) t("เลือกด้านบนก่อน", "Choose above") else "฿ " + Fmt.money(amt), if (pick == 0) P.orange else P.green),
                    Triple(t("เข้ากระเป๋า", "Into"), walletLabel(wallet), P.text),
                    Triple(t("วันที่", "Date"), t("วันนี้ ", "Today ") + Fmt.date(day), P.text)).forEach { (k, x, c) ->
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(k, 13, false, P.text2, Modifier.width(72.dp)); FitTxt(x, 14, true, c, Modifier.weight(1f), TextAlign.End)
                    }
                }
            }
            Gap(10)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                payChannels().forEachIndexed { i, c ->
                    val on = channel == i
                    Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(14.dp)).background(if (on) Color(0xFFE4F7EE) else Color.White)
                        .border(2.dp, if (on) P.green else Color(0xFFD5DEEC), RoundedCornerShape(14.dp)).clickable { channel = i }, contentAlignment = Alignment.Center) { Txt(c, 14, true, if (on) P.green else P.text, maxLines = 1) }
                }
            }
            Gap(8)
            Txt(t("จ่ายไม่ครบ หรือจ่ายวันอื่น? ใส่ยอดเอง ›", "Different amount or date? Enter it ›"), 13, true, P.primary,
                Modifier.fillMaxWidth().clickable { onClose(); Nav.push(Screen.ReceiveDue(s.loan.id)) }.padding(vertical = 6.dp), TextAlign.Center)
        } },
        confirmButton = {
            EBtn(t("ยืนยัน จ่ายแล้ว", "Confirm paid"), {
                if (pick == 0) { toast(t("เลือกก่อนว่าจ่ายงวดเดียวหรือทั้งหมด", "Choose one installment or all")); return@EBtn }
                if (busy || amt.signum() <= 0) return@EBtn
                busy = true; Store.justPaid.clear()
                val at = System.currentTimeMillis()
                var left = amt; var lastId = ""
                for (st in targets) {
                    val part = left.min(st.unpaid + st.penaltyDue); if (part.signum() <= 0) continue
                    val p = Payment(Store.id(), s.loan.id, st.inst.no, part, part.min(st.penaltyDue), at, payChannels()[channel], "", App.prefs.ownerName.value, Store.nextReceiptNo(day), wallet = wallet)
                    Store.addPayment(p); Store.justPaid.add(p.id); lastId = p.id; left -= part
                }
                onClose()
                if (lastId.isNotEmpty()) { toast(t("บันทึกรับเงินแล้ว", "Payment recorded")); Nav.push(Screen.Receipt(lastId)) }
            }, Modifier.width(150.dp), kind = 0, height = 44, size = 14)
        },
        dismissButton = { EBtn(t("ยกเลิก", "Cancel"), onClose, Modifier.width(100.dp), kind = 3, height = 44, size = 14) })
}

@Composable
private fun LoanTable(rows: List<Pair<Store.DebtorView, Calc.LoanSummary>>) {
    val wd = listOf(1.1f, 0.7f, 1.1f, 1.1f)
    // ชื่ออยู่บรรทัดบนเต็มความกว้าง ตัวเลขสี่ช่องอยู่บรรทัดล่าง
    val cells: @Composable (List<Triple<String, Color, Boolean>>, Int) -> Unit = { xs, size ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            xs.forEachIndexed { i, (x, c, b) -> Box(Modifier.weight(wd[i]).padding(horizontal = 2.dp), contentAlignment = if (i == 0) Alignment.CenterStart else Alignment.CenterEnd) { FitTxt(x, size, b, c) } }
        }
    }
    Column(Modifier.fillMaxWidth().soft(18.dp).clip(RoundedCornerShape(18.dp))) {
        FixedFont {
            Column {
                Box(Modifier.fillMaxWidth().background(P.light).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    cells(listOf(t("ยอดกู้", "Loan"), t("ดอก", "Rate"), t("จ่ายแล้ว", "Paid"), t("คงค้าง", "Left")).map { Triple(it, P.primary, true) }, 13)
                }
                rows.forEachIndexed { k, (v, s) ->
                    val l = s.loan
                    val (tag, col) = when { s.closed -> t("ปิดแล้ว", "Closed") to P.blue; s.overdueAmount.signum() > 0 -> t("ค้าง", "Late") to P.red; else -> t("ปกติ", "OK") to P.green }
                    if (k > 0) HLine()
                    Column(Modifier.fillMaxWidth().background(if (k % 2 == 1) Color(0xFFF7FAFE) else Color.White).clickable { Nav.push(Screen.DebtorDetail(v.debtor.id, 0)) }.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.Top) {
                            Txt(shortName(v.debtor.name), 15, true, modifier = Modifier.weight(1f)); Spacer(Modifier.width(8.dp))
                            Txt(t("สัญญา ", "Loan ") + loanNo(l) + "  ", 12, false, P.text2, Modifier.padding(top = 2.dp), maxLines = 1); Txt(tag, 12, true, col, Modifier.padding(top = 2.dp), maxLines = 1)
                        }
                        cells(listOf(Triple(money0(l.principal), P.text, false), Triple(Calc.monthlyRate(l.ratePct, l.freq).stripTrailingZeros().toPlainString() + "%", P.text, false),
                            Triple(money0(s.received + s.penaltyReceived), P.green, false), Triple(money0(s.outstanding), if (s.outstanding.signum() > 0) P.red else P.green, true)), 15)
                    }
                }
                Row(Modifier.fillMaxWidth().background(P.light).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Txt(t("รวม ${rows.size} สัญญา", "${rows.size} loans"), 13, true, P.dark, Modifier.weight(1f), maxLines = 1)
                    Txt(t("คงค้าง ฿", "Left ฿") + money0(rows.fold(Calc.ZERO) { a, (_, s) -> a + s.outstanding }), 13, true, P.dark, maxLines = 1)
                }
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
    var more by remember { mutableStateOf(old != null) }
    fun save(thenLoan: Boolean = false) {
        if (name.isBlank()) { toast(t("กรุณาใส่ชื่อ", "Please enter a name")); return }
        if (old == null && phone.isBlank()) { toast(t("กรุณาใส่เบอร์โทร", "Please enter a phone number")); return }
        val d = Debtor(old?.id ?: Store.id(), name.trim(), phone.trim(), address.trim(), idCard.trim(), job.trim(), income.trim(), emergency.trim(), note.trim(), photo, old?.createdAt ?: System.currentTimeMillis())
        // รูปเดิมไม่ลบทิ้ง (เก็บไว้ย้อนดูได้ เจ้าของล้างเองได้ที่ "พื้นที่เก็บข้อมูล")
        Store.saveDebtor(d, old == null); if (thenLoan) Nav.replace(Screen.LoanForm(d.id)) else Nav.pop()
    }
    Page(if (old == null) t("เพิ่มลูกหนี้", "Add debtor") else t("แก้ข้อมูลลูกหนี้", "Edit debtor"), bell = false, bottom = {
        Row(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EBtn(t("บันทึก", "Save"), { save() }, Modifier.weight(1f), kind = if (old == null) 3 else 1, height = 48)
            if (old == null) EBtn(t("บันทึก แล้วปล่อยกู้", "Save, then lend"), { save(true) }, Modifier.weight(1.5f), kind = 1, height = 48)
        }
    }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(photo, name.ifBlank { "+" }, 76); Gap(6)
                PBtn(if (photo.isBlank()) t("เพิ่มรูป", "Add photo") else t("เปลี่ยนรูป", "Change photo"), { pickImage() }, outline = true)
            }
        }
        Gap(12)
        Field(t("ชื่อ–นามสกุล / บริษัท *", "Name / company *"), name, { name = it })
        Field(t("เบอร์โทร", "Phone") + if (old == null) " *" else "", phone, { phone = it }, KeyboardType.Phone)
        Field(t("ที่อยู่ (ไม่ใส่ก็ได้)", "Address (optional)"), address, { address = it }, singleLine = false)
        Field(t("เลขบัตรประชาชน (ไม่ใส่ก็ได้)", "ID number (optional)"), idCard, { idCard = it }, KeyboardType.Number)
        if (!more) Txt(t("+ ใส่ข้อมูลเพิ่ม (อาชีพ รายได้ ผู้ค้ำประกัน หมายเหตุ)", "+ More details (job, income, guarantor, notes)"), 14, true, P.primary, Modifier.fillMaxWidth().clickable { more = true }.padding(vertical = 10.dp), TextAlign.Center)
        if (more) {
        Field(t("อาชีพ", "Occupation"), job, { job = it })
        Field(t("รายได้ต่อเดือน (บาท)", "Monthly income (THB)"), income, { income = it }, KeyboardType.Number)
        Field(t("ผู้ติดต่อฉุกเฉิน / ผู้ค้ำประกัน", "Emergency contact / guarantor"), emergency, { emergency = it }, singleLine = false)
        Field(t("หมายเหตุ", "Notes"), note, { note = it }, singleLine = false)
        }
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

