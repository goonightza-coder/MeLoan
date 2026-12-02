package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.LocalDate

// ================================================================ ประวัติเงินเข้า-ออก
private fun ledgerTitle(i: Calc.LedgerItem): String = when (i.kind) {
    0 -> t("รับชำระ ", "Payment ") + i.note.replace("งวด", t("งวด", "inst."))
    1 -> t("เพิ่มเงินทุน", "Capital added")
    2 -> t("ปล่อยกู้ (สุทธิ)", "Loan disbursed (net)")
    3 -> t("ถอนเงินทุน", "Capital withdrawn")
    5 -> t("รายจ่าย", "Expense")
    else -> t("ถอนกำไร", "Profit withdrawn")
} + if (i.voided) t(" (ยกเลิก)", " (void)") else ""

private fun ledgerSub(i: Calc.LedgerItem): String {
    val who = i.loanId?.let { Store.loan(it)?.let { l -> Store.debtor(l.debtorId)?.name } } ?: ""
    return when (i.kind) {
        0 -> (if (who.isNotBlank()) who + " · " else "") + i.ref
        2 -> (if (who.isNotBlank()) who + " · " else "") + t("สัญญา ", "Loan ") + Fmt.money(Store.loan(i.loanId ?: "")?.principal ?: Calc.ZERO)
        else -> i.note
    }
}

@Composable
fun HistoryScreen() {
    var type by remember { mutableStateOf(0) }       // 0 ทั้งหมด 1 เข้า 2 ออก
    var per by remember { mutableStateOf(0) }        // 0 เดือนนี้ 1 เดือนที่แล้ว 2 ปีนี้ 3 ทั้งหมด 4 กำหนดเอง
    var q by remember { mutableStateOf("") }
    val today = LocalDate.now()
    var cFrom by remember { mutableStateOf(today.withDayOfMonth(1).toEpochDay()) }
    var cTo by remember { mutableStateOf(today.toEpochDay()) }
    val all = Calc.ledger(Store.loans.toList(), Store.payments.toList(), Store.capital.toList(), Store.expenses.toList())
    val first = all.minOfOrNull { it.day } ?: today.toEpochDay()
    val lastMonth = today.minusMonths(1)
    val (from, to) = when (per) {
        0 -> today.withDayOfMonth(1).toEpochDay() to today.toEpochDay()
        1 -> lastMonth.withDayOfMonth(1).toEpochDay() to lastMonth.withDayOfMonth(lastMonth.lengthOfMonth()).toEpochDay()
        2 -> today.withDayOfYear(1).toEpochDay() to today.toEpochDay()
        3 -> first to today.toEpochDay()
        else -> cFrom to cTo
    }
    val key = q.trim()
    val list = all.filter { i ->
        i.day in from..to && (type == 0 || (type == 1 && i.isIn) || (type == 2 && !i.isIn)) &&
            (key.isEmpty() || ledgerSub(i).contains(key, ignoreCase = true))
    }
    val inSum = Calc.ledgerIn(list); val outSum = Calc.ledgerOut(list)
    val title = t("ประวัติเงินเข้า-ออก", "Cash history")
    Page(title) {
        Chips(listOf(t("ทั้งหมด", "All"), t("เงินเข้า", "In"), t("เงินออก", "Out")), type) { type = it }
        Chips(listOf(t("เดือนนี้", "This month"), t("เดือนที่แล้ว", "Last month"), t("ปีนี้", "This year"), t("ทั้งหมด", "All time"), t("กำหนดเอง", "Custom")), per) { per = it }
        if (per == 4) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(t("จาก", "From"), cFrom, { cFrom = it }, Modifier.weight(1f))
                DateField(t("ถึง", "To"), cTo, { cTo = it }, Modifier.weight(1f))
            }
        }
        OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, label = { Text(t("ค้นหาชื่อลูกหนี้ / เลขใบเสร็จ", "Search debtor / receipt")) }, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SumTile(t("เงินเข้า", "In"), "+฿ " + Fmt.money(inSum), P.green, Modifier.weight(1f))
            SumTile(t("เงินออก", "Out"), "-฿ " + Fmt.money(outSum), P.red, Modifier.weight(1f))
            val net = inSum - outSum
            SumTile(t("สุทธิ", "Net"), (if (net.signum() >= 0) "+฿ " else "-฿ ") + Fmt.money(net.abs()), P.dark, Modifier.weight(1f))
        }
        Gap(8)
        Txt(Fmt.date(from) + " – " + Fmt.date(to) + " · ${list.size} " + t("รายการ", "items"), 12, false, P.text2); Gap(6)
        if (list.isEmpty()) Txt(t("ไม่มีรายการในช่วงนี้", "Nothing in this range"), 14, false, P.text2, Modifier.padding(vertical = 20.dp))
        list.groupBy { it.day }.toSortedMap(compareByDescending<Long> { it }).forEach { (day, items) ->
            Txt(Fmt.date(day), 14, true, P.dark, Modifier.padding(top = 8.dp, bottom = 4.dp))
            Column(Modifier.card(0.dp)) {
                items.forEachIndexed { k, i ->
                    val col = if (i.voided) P.grey else if (i.isIn) P.green else P.red
                    Row(Modifier.fillMaxWidth().clickable(enabled = i.payId != null || (i.kind == 2 && i.loanId != null) || i.kind == 5) {
                        if (i.kind == 5) Nav.push(Screen.Expenses) else if (i.payId != null) Nav.push(Screen.Receipt(i.payId)) else i.loanId?.let { Nav.push(Screen.Contract(it)) }
                    }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(if (i.isIn) "↓" else "↑", 18, true, col, Modifier.clip(RoundedCornerShape(50)).background(if (i.voided) Color(0xFFE4E4E4) else col.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 4.dp))
                        Box(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(ledgerTitle(i), 14, true, if (i.voided) P.grey else P.text)
                            Txt(ledgerSub(i), 12, false, P.text2)
                        }
                        Txt((if (i.isIn) "+฿ " else "-฿ ") + Fmt.money(i.amount.abs()), 15, true, col)
                    }
                    if (k < items.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE8EEEA)))
                }
            }
        }
        Gap(8)
        Txt(t("ปล่อยกู้แสดงเป็นยอดสุทธิที่จ่ายจริง (หักดอกงวดแรกแล้ว) · ใบเสร็จที่ยกเลิกไม่นับยอด · กดรายการเพื่อเปิดใบเสร็จหรือสัญญา", "Loans show net paid out · voided receipts are not counted · tap an item to open it"), 11, false, P.text2)
    }
}

@Composable
private fun SumTile(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(10.dp)) {
        Txt(label, 11, true, color, maxLines = 1); Gap(4); Txt(value, 13, true, color, maxLines = 1)
    }
}

// ================================================================ ข้อมูลสมมุติ (ใช้ในหน้าตั้งค่า)
@Composable
fun DemoSection() {
    var dlg by remember { mutableStateOf(0) }  // 1 ใส่ 2 ลบ
    val has = Store.debtors.any { it.id.startsWith("demo-") }
    Txt(t("ข้อมูลสมมุติเพื่อทดลอง", "Demo data"), 17, true); Gap(6)
    Column(Modifier.card()) {
        Txt(t("ใส่ลูกหนี้ สัญญา ใบเสร็จ เงินทุนและหลักประกันสมมุติ เพื่อลองใช้แอป ข้อมูลสมมุติรวมอยู่ในตัวเลขหน้าหลัก รายงาน และวงเงิน ต้องลบก่อนใช้งานจริง", "Adds sample debtors, loans, receipts, capital and collateral to try the app. Demo data counts in totals, so delete it before real use."), 13, false, P.text2)
        Gap(10)
        PBtn(t("ใส่ข้อมูลสมมุติ", "Add demo data"), { dlg = 1 }, Modifier.fillMaxWidth(), enabled = !has)
        Gap(8)
        PBtn(t("ลบเฉพาะข้อมูลสมมุติ", "Delete demo data only"), { dlg = 2 }, Modifier.fillMaxWidth(), P.red, outline = true, enabled = has)
    }
    if (dlg == 1) AlertDialog(onDismissRequest = { dlg = 0 }, title = { Text(t("ใส่ข้อมูลสมมุติ?", "Add demo data?")) },
        text = { Text(t("จะเพิ่มลูกหนี้สมมุติ 6 คน พร้อมสัญญาและรายการรับเงิน ข้อมูลจริงของคุณไม่ถูกแก้ไข", "Adds 6 sample debtors with loans and payments. Your real data is not changed.")) },
        confirmButton = { TextButton(onClick = { dlg = 0; toast(if (Demo.insert()) t("ใส่ข้อมูลสมมุติแล้ว", "Demo data added") else t("มีข้อมูลสมมุติอยู่แล้ว", "Demo data already exists")) }) { Text(t("ใส่", "Add")) } },
        dismissButton = { TextButton(onClick = { dlg = 0 }) { Text(t("ยกเลิก", "Cancel")) } })
    if (dlg == 2) AlertDialog(onDismissRequest = { dlg = 0 }, title = { Text(t("ลบข้อมูลสมมุติ?", "Delete demo data?")) },
        text = { Text(t("ลบเฉพาะรายการสมมุติที่แอปใส่เอง ข้อมูลจริงที่คุณกรอกไม่ถูกลบ", "Only app-generated demo records are removed. Your real data stays.")) },
        confirmButton = { TextButton(onClick = { dlg = 0; Demo.remove(); toast(t("ลบข้อมูลสมมุติแล้ว", "Demo data deleted")) }) { Text(t("ลบ", "Delete")) } },
        dismissButton = { TextButton(onClick = { dlg = 0 }) { Text(t("ยกเลิก", "Cancel")) } })
}

// ================================================================ ส่วนประกอบตารางที่ใช้ร่วมกัน (รายงาน / ลูกหนี้)
@Composable
fun SectionHead(title: String, link: String? = null, onLink: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, 17, true, modifier = Modifier.weight(1f))
        if (link != null) Txt(link, 14, true, P.green, Modifier.clickable { onLink?.invoke() })
    }
}

@Composable
fun ProgressBar(frac: Float, color: Color = P.green) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFE4EBE6))) {
        Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(color))
    }
}

/** แถวรายการในการ์ด (หน้าตั้งค่า) */
@Composable
fun ListRow(label: String, value: String = "", first: Boolean = false, onClick: (() -> Unit)? = null) {
    if (!first) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Color(0xFFE8EEEA)))
    Row(Modifier.fillMaxWidth().clickable(enabled = onClick != null) { onClick?.invoke() }.padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        val vt = value + if (onClick != null && value.isEmpty()) "›" else if (onClick != null) "  ›" else ""
        if (value.isEmpty()) {
            Txt(label, 16, false, P.text, Modifier.weight(1f))
            Txt(vt, 14, true, if (onClick != null) P.green else P.text2)
        } else {
            Txt(label, 16, false, P.text, maxLines = 1)
            Gap(0); Spacer(Modifier.width(12.dp))
            Txt(vt, 14, true, if (onClick != null) P.green else P.text2, Modifier.weight(1f), TextAlign.End, 1)
        }
    }
}

@Composable
fun ListCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Txt(title, 14, true, P.text2, Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White), content = content)
    Gap(8)
}

fun shortName(n: String): String = n.removeSuffix(" (ตัวอย่าง)")

@Composable
fun SoftPill(text: String, color: Color) {
    Txt(text, 12, true, color, Modifier.clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.13f)).padding(horizontal = 10.dp, vertical = 3.dp), maxLines = 1)
}

@Composable
fun TableHead(cols: List<Pair<String, Float>>) {
    Row(Modifier.fillMaxWidth().background(P.light).padding(horizontal = 14.dp, vertical = 12.dp)) {
        cols.forEachIndexed { i, c -> Txt(c.first, 13, true, P.dark, Modifier.weight(c.second), if (i == 0) TextAlign.Start else TextAlign.End, 1) }
    }
}

/** แถวตาราง: คอลัมน์แรกเป็นชื่อ + ป้ายสถานะ ที่เหลือเป็นตัวเลขชิดขวา */
@Composable
fun TableRow(zebra: Boolean, accent: Color, name: String, status: String, weights: List<Float>, cells: List<@Composable () -> Unit>, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(if (zebra) Color(0xFFF7FAF8) else Color.White).clickable { onClick() }) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(accent))
        Row(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(weights[0])) { Txt(shortName(name), 15, true, maxLines = 2); Gap(4); SoftPill(status, accent) }
            cells.forEachIndexed { i, c -> Box(Modifier.weight(weights[i + 1]), contentAlignment = Alignment.CenterEnd) { c() } }
        }
    }
}

@Composable
fun TotalBar(left: String, leftSub: String, rightLabel: String, rightValue: String, color: Color = P.dark) {
    Row(Modifier.fillMaxWidth().background(P.light).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Txt(left, 15, true, P.dark); Txt(leftSub, 12, false, P.text2) }
        Column(horizontalAlignment = Alignment.End) { Txt(rightLabel, 12, false, P.text2); Txt(rightValue, 20, true, color) }
    }
}


// ================================================================ ตารางแบบมีเส้นแบ่งคอลัมน์ (ไม่ขยายตามขนาดตัวอักษรของเครื่อง เพื่อให้พอดีบรรทัดเดียว)
@Composable
fun FixedFont(content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 1f), content = content)
}

private val GridLine = Color(0xFFE1E9E4)

/** หัวตาราง: คอลัมน์ index < textCols ชิดซ้าย ที่เหลือชิดขวา */
@Composable
fun GridHead(labels: List<String>, weights: List<Float>, textCols: Int, padH: Int = 6, size: Int = 11) {
    Row(Modifier.fillMaxWidth().background(P.light).height(IntrinsicSize.Min)) {
        labels.forEachIndexed { i, h ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(GridLine))
            Box(Modifier.weight(weights[i]).padding(horizontal = padH.dp, vertical = 11.dp), contentAlignment = if (i < textCols) Alignment.CenterStart else Alignment.CenterEnd) {
                FitTxt(h, size, true, P.dark)
            }
        }
    }
}

@Composable
fun GridRow(zebra: Boolean, weights: List<Float>, textCols: Int, cells: List<@Composable () -> Unit>, padH: Int = 6, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(GridLine))
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(if (zebra) Color(0xFFF7FAF8) else Color.White).clickable { onClick() }) {
        cells.forEachIndexed { i, c ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(GridLine))
            Box(Modifier.weight(weights[i]).padding(horizontal = padH.dp, vertical = 11.dp), contentAlignment = if (i < textCols) Alignment.CenterStart else Alignment.CenterEnd) { c() }
        }
    }
}

@Composable
fun GridPill(text: String, color: Color) {
    FitTxt(text, 10, true, color, Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.13f)).padding(horizontal = 6.dp, vertical = 2.dp))
}

/** ข้อความบรรทัดเดียวที่ย่อขนาดตัวอักษรเองจนแสดงครบ (ไม่ตัดเป็น …) ใช้กับตัวเลขในตาราง */
@Composable
fun FitTxt(s: String, size: Int, bold: Boolean = false, color: Color = P.text, modifier: Modifier = Modifier, align: androidx.compose.ui.text.style.TextAlign? = null, min: Int = 7) {
    var sz by remember(s, size) { mutableStateOf(size.toFloat()) }
    var ready by remember(s, size) { mutableStateOf(false) }
    androidx.compose.material3.Text(s, modifier.drawWithContent { if (ready) drawContent() }, color = color, fontSize = sz.sp,
        fontWeight = if (bold) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
        textAlign = align, maxLines = 1, softWrap = false,
        onTextLayout = { r -> if (r.hasVisualOverflow && sz > min) sz -= 0.5f else ready = true })
}

/** ตัวเลขเต็มบาท (ปัดเศษสตางค์) สำหรับตาราง */
fun money0(b: java.math.BigDecimal): String = Fmt.money(b.setScale(0, java.math.RoundingMode.HALF_UP))
