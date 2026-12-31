package com.meloan.app

import androidx.compose.ui.graphics.drawscope.rotate
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** โทนสีรุ่น 3.5: ฟ้า-เขียวอมน้ำเงิน ละมุน  เขียว = เงินเข้า/กำไร  แดง = ค้าง/รายจ่าย */
object P {
    val green = Color(0xFF0E9A55); val dark = Color(0xFF0B3B8C); val light = Color(0xFFE6F0FF)
    val orange = Color(0xFFF07C16); val red = Color(0xFFE23C3C); val blue = Color(0xFF1E6BE6)
    val bg = Color(0xFFEEF5FD); val text = Color(0xFF12233F); val text2 = Color(0xFF6B7A93); val line = Color(0xFFD5DFEE)
    val grey = Color(0xFF8A98B0); val white = Color.White; val purple = Color(0xFF6A3FE0)
    val primary = Color(0xFF1E6BE6); val teal = Color(0xFF12C2B3); val soft = Color(0xFFD8EBFF)
    /** หัวหน้าจอ และพื้นหลังหน้าเข้าสู่ระบบ */
    val head = Brush.verticalGradient(listOf(Color(0xFF10C6B8), Color(0xFF1456D8)))
    val headH = Brush.horizontalGradient(listOf(Color(0xFF10C6B8), Color(0xFF1456D8)))
    /** การ์ดเด่น (ยอดเงินหลัก) */
    val hero = Brush.linearGradient(listOf(Color(0xFF2A8CFF), Color(0xFF0F4FD0)))
    /** ปุ่มหลัก */
    val btn = Brush.horizontalGradient(listOf(Color(0xFF17C9C0), Color(0xFF1456D8)))
    val shadow = Color(0xFF1E4FA0)
    fun grad(a: Long, b: Long) = Brush.linearGradient(listOf(Color(a), Color(b)))
}

@Composable
fun MeLoanTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = lightColorScheme(primary = P.primary, onPrimary = Color.White, background = P.bg, surface = Color.White), content = content)
}

// ---------------------------------------------------------------- การนำทาง
sealed class Screen {
    object Home : Screen()
    class Debtors(val pick: Boolean = false) : Screen()
    class DebtorForm(val id: String?) : Screen()
    class DebtorDetail(val id: String, val tab: Int = 0) : Screen()
    class LoanForm(val debtorId: String, val editId: String? = null) : Screen()
    class LoanEdit(val loanId: String) : Screen()
    class LoanClose(val loanId: String) : Screen()
    class LoanPause(val loanId: String) : Screen()
    class Invoice(val loanId: String) : Screen()
    class Contract(val loanId: String) : Screen()
    class Schedule(val loanId: String) : Screen()
    class Receive(val loanId: String, val instNo: Int) : Screen()
    class Receipt(val paymentId: String) : Screen()
    object Notifications : Screen()
    object FollowUp : Screen()
    /** ติดตามหนี้เฉพาะกลุ่ม: 0 ค้างชำระ  1 ครบวันนี้ */
    class FollowOnly(val group: Int) : Screen()
    object Collaterals : Screen()
    class CollateralForm(val id: String?, val debtorId: String?, val loanId: String? = null) : Screen()
    object Reports : Screen()
    object Capital : Screen()
    object Calendar : Screen()
    object History : Screen()
    class ReturnPrincipal(val loanId: String) : Screen()
    object Expenses : Screen()
    class ReceiveDue(val loanId: String) : Screen()
    object Wallets : Screen()
    class WalletForm(val id: String?) : Screen()
    object WalletTransfer : Screen()
    class WalletDetail(val id: String) : Screen()
    class ExpenseForm(val id: String? = null) : Screen()
    class PaymentEdit(val id: String) : Screen()
    class CapitalEdit(val id: String) : Screen()
    class TransferEdit(val id: String) : Screen()
    object Profile : Screen()
    object LoanDefaults : Screen()
    object DemoData : Screen()
    object Settings : Screen()
    object StorageScreen : Screen()
    object AuditLog : Screen()
    class Member(val uid: String) : Screen()
    class LoanDetail(val loanId: String) : Screen()
    object Trash : Screen()
    object Users : Screen()
    object SyncInfo : Screen()
    object Diagnostics : Screen()
    object MonthTable : Screen()
}

object Nav {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun tab(s: Screen) { stack.clear(); stack.add(s) }
    /** แทนหน้าบนสุดด้วยหน้าใหม่ (ใช้หลังบันทึกฟอร์ม เพื่อไม่ให้กด back กลับมาที่ฟอร์ม) */
    fun replace(s: Screen) { if (stack.size > 1) stack.removeAt(stack.lastIndex); stack.add(s) }
}

fun toast(msg: String) { Toast.makeText(App.ctx, msg, Toast.LENGTH_SHORT).show() }

fun copyText(ctx: Context, label: String, text: String) {
    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
}

// ---------------------------------------------------------------- ส่วนประกอบพื้นฐาน
@Composable
fun Txt(s: String, size: Int = 16, bold: Boolean = false, color: Color = P.text, modifier: Modifier = Modifier,
        align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE) {
    Text(text = s, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, color = color,
        modifier = modifier, textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

fun Modifier.card(pad: Dp = 16.dp): Modifier = this.fillMaxWidth().soft().padding(pad)

/** การ์ดขาวมุมโค้ง เงาฟ้านุ่มๆ */
fun Modifier.soft(r: Dp = 22.dp, bg: Color = Color.White): Modifier =
    this.shadow(6.dp, RoundedCornerShape(r), clip = false, ambientColor = P.shadow.copy(alpha = 0.10f), spotColor = P.shadow.copy(alpha = 0.18f))
        .clip(RoundedCornerShape(r)).background(bg)

@Composable fun Gap(h: Int = 10) { Spacer(Modifier.height(h.dp)) }

@Composable
fun Page(title: String, back: Boolean = true, right: String? = null, onRight: (() -> Unit)? = null, nav: Int? = null,
         bottom: (@Composable () -> Unit)? = null, fab: (() -> Unit)? = null, bell: Boolean = true, fabSpace: Boolean = true, scroll: Boolean = true, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(P.bg)) {
        val pill = !back && nav != null && Sync.active
        if (pill) {
            // หน้าหลักทั้ง 5 แท็บ: ป้ายสถานะซิงค์มุมซ้ายบน ชื่อหน้าอยู่กลางจอ
            Box(Modifier.fillMaxWidth().background(P.headH).padding(horizontal = 12.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
                Txt(title, 20, true, Color.White, Modifier.fillMaxWidth().padding(horizontal = 112.dp), TextAlign.Center, 1)
                Box(Modifier.align(Alignment.CenterStart)) { SyncPill() }
                Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                    if (right != null) Txt(right, 15, true, Color.White, Modifier.width(60.dp).clickable { onRight?.invoke() }, TextAlign.Center)
                    if (bell) BellButton() else Spacer(Modifier.width(48.dp))
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().background(P.headH).padding(horizontal = 12.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (back) Txt("‹", 30, true, Color.White, Modifier.width(44.dp).clickable { if (onBack != null) onBack() else Nav.pop() }, TextAlign.Center)
                else Spacer(Modifier.width(44.dp))
                Txt(title, 20, true, Color.White, Modifier.weight(1f), TextAlign.Center, 1)
                if (right != null) Txt(right, 15, true, Color.White, Modifier.width(60.dp).clickable { onRight?.invoke() }, TextAlign.Center)
                if (bell) BellButton() else Spacer(Modifier.width(48.dp))
            }
            SyncBanner()
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (fab != null && fabSpace) 88.dp else 12.dp), content = content)
            if (fab != null) Box(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp).shadow(10.dp, CircleShape, spotColor = P.shadow).size(58.dp).clip(CircleShape).background(P.btn).clickable { fab() }, contentAlignment = Alignment.Center) { Txt("+", 30, true, Color.White) }
        }
        bottom?.invoke()
        if (nav != null) BottomNav(nav)
    }
}

/** ป้ายสถานะซิงค์มุมซ้ายบน: เขียว ซิงค์แล้ว / ส้ม กำลังซิงค์ หรือ รอซิงค์ N / แดง ออฟไลน์  กดเพื่อดูรายละเอียด */
@Composable
fun SyncPill() {
    val (txt, dot) = when {
        Sync.pending > 0 && Sync.online -> t("กำลังซิงค์", "Syncing") to Color(0xFFFFC46B)
        Sync.pending > 0 -> t("รอซิงค์ ${Sync.pending}", "${Sync.pending} waiting") to Color(0xFFFFC46B)
        !Sync.online -> t("ออฟไลน์", "Offline") to Color(0xFFFF9C9C)
        else -> t("ซิงค์แล้ว", "Synced") to Color(0xFF7FE3A8)
    }
    Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.14f)).clickable { Nav.push(Screen.SyncInfo) }
        .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(6.dp))
        Txt(txt, 13, true, Color.White, maxLines = 1)
    }
}

/** แถบบอกสถานะเมื่อออฟไลน์หรือยังส่งข้อมูลไม่หมด (หน้าย่อยที่ไม่มีป้ายมุมซ้ายบน) */
@Composable
fun SyncBanner() {
    if (!Sync.active) return
    val msg = when {
        !Sync.online -> t("ออฟไลน์ · บันทึกได้ตามปกติ", "Offline · saving locally") + if (Sync.pending > 0) t(" · รอซิงค์ ${Sync.pending}", " · ${Sync.pending} waiting") else ""
        Sync.pending > 0 -> t("กำลังส่งข้อมูลขึ้นระบบ…", "Syncing…")
        else -> return
    }
    Txt(msg, 12, true, Color.White, Modifier.fillMaxWidth().background(if (Sync.online) P.blue else P.orange).padding(vertical = 4.dp), TextAlign.Center)
}

@Composable
private fun NavIcon(i: Int, col: Color) {
    androidx.compose.foundation.Canvas(Modifier.size(28.dp)) {
        val w = size.width; val h = size.height
        when (i) {
            0 -> {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * .5f, h * .08f); lineTo(w * .96f, h * .5f); lineTo(w * .82f, h * .5f); lineTo(w * .82f, h * .92f)
                    lineTo(w * .18f, h * .92f); lineTo(w * .18f, h * .5f); lineTo(w * .04f, h * .5f); close()
                }
                drawPath(p, col)
            }
            1 -> {
                drawCircle(col, w * .2f, androidx.compose.ui.geometry.Offset(w * .5f, h * .28f))
                drawArc(col, 180f, 180f, true, androidx.compose.ui.geometry.Offset(w * .12f, h * .55f), androidx.compose.ui.geometry.Size(w * .76f, h * .8f))
            }
            2 -> {
                drawArc(col, 180f, 180f, true, androidx.compose.ui.geometry.Offset(w * .2f, h * .08f), androidx.compose.ui.geometry.Size(w * .6f, h * .6f))
                drawRect(col, androidx.compose.ui.geometry.Offset(w * .2f, h * .38f), androidx.compose.ui.geometry.Size(w * .6f, h * .3f))
                drawRect(col, androidx.compose.ui.geometry.Offset(w * .1f, h * .66f), androidx.compose.ui.geometry.Size(w * .8f, h * .1f))
                drawCircle(col, w * .09f, androidx.compose.ui.geometry.Offset(w * .5f, h * .9f))
            }
            3 -> {
                drawRect(col, androidx.compose.ui.geometry.Offset(w * .1f, h * .57f), androidx.compose.ui.geometry.Size(w * .2f, h * .35f))
                drawRect(col, androidx.compose.ui.geometry.Offset(w * .4f, h * .32f), androidx.compose.ui.geometry.Size(w * .2f, h * .6f))
                drawRect(col, androidx.compose.ui.geometry.Offset(w * .7f, h * .08f), androidx.compose.ui.geometry.Size(w * .2f, h * .84f))
            }
            5 -> {
                drawRoundRect(col, androidx.compose.ui.geometry.Offset(w * .08f, h * .16f), androidx.compose.ui.geometry.Size(w * .84f, h * .76f), androidx.compose.ui.geometry.CornerRadius(w * .1f, w * .1f))
                drawRect(Color.White, androidx.compose.ui.geometry.Offset(w * .16f, h * .42f), androidx.compose.ui.geometry.Size(w * .68f, h * .42f))
                for (k in 0 until 3) drawRect(col, androidx.compose.ui.geometry.Offset(w * (.24f + k * .22f), h * .54f), androidx.compose.ui.geometry.Size(w * .12f, h * .12f))
                drawRect(col, androidx.compose.ui.geometry.Offset(w * .24f, h * .04f), androidx.compose.ui.geometry.Size(w * .1f, h * .2f))
                drawRect(col, androidx.compose.ui.geometry.Offset(w * .66f, h * .04f), androidx.compose.ui.geometry.Size(w * .1f, h * .2f))
            }
            6 -> {
                for (k in 0 until 4) drawRoundRect(col, androidx.compose.ui.geometry.Offset(w * (if (k % 2 == 0) .08f else .56f), h * (if (k < 2) .08f else .56f)),
                    androidx.compose.ui.geometry.Size(w * .36f, h * .36f), androidx.compose.ui.geometry.CornerRadius(w * .1f, w * .1f))
            }
            else -> {
                val c = androidx.compose.ui.geometry.Offset(w * .5f, h * .5f)
                for (k in 0 until 4) rotate(k * 45f, c) {
                    drawRect(col, androidx.compose.ui.geometry.Offset(w * .43f, h * .04f), androidx.compose.ui.geometry.Size(w * .14f, h * .92f))
                }
                drawCircle(col, w * .3f, c)
                drawCircle(Color.White, w * .12f, c)
            }
        }
    }
}

@Composable
fun BellButton() {
    val st = Calc.stats(Store.loans.toList(), Store.payments.toList())
    val n = st.dueTodayCount + st.overdueCount
    Box(Modifier.width(48.dp).clickable { if (Nav.current !is Screen.Notifications) Nav.push(Screen.Notifications) }, contentAlignment = Alignment.Center) {
        NavIcon(2, Color.White)
        if (n > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 0.dp).clip(CircleShape).background(P.red).padding(horizontal = 5.dp, vertical = 1.dp)) {
            Txt(if (n > 99) "99+" else "$n", 10, true, Color.White)
        }
    }
}

/** เมนูล่าง 4 ปุ่มใหญ่ มีชื่อชัด: หน้าแรก ลูกหนี้ ปฏิทิน อื่นๆ */
@Composable
fun BottomNav(active: Int) {
    val items = listOf(Triple(t("หน้าแรก", "Home"), Screen.Home as Screen, 0), Triple(t("ลูกหนี้", "Debtors"), Screen.Debtors() as Screen, 1),
        Triple(t("ปฏิทิน", "Calendar"), Screen.Calendar as Screen, 5), Triple(t("อื่นๆ", "More"), Screen.Settings as Screen, 6))
    Row(Modifier.fillMaxWidth().height(68.dp)
        .shadow(16.dp, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), spotColor = P.shadow.copy(alpha = 0.25f))
        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color.White).padding(horizontal = 8.dp, vertical = 6.dp)) {
        items.forEachIndexed { i, (label, s, icon) ->
            val on = i == active
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(if (on) P.light else Color.Transparent)
                .clickable { if (!on) Nav.tab(s) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                NavIcon(icon, if (on) P.primary else Color(0xFF7D8BA3))
                Gap(2)
                Txt(label, 13, true, if (on) P.primary else Color(0xFF5E6E88), maxLines = 1)
            }
        }
    }
}

/** ปุ่มใหญ่สำหรับใช้ง่าย  kind 0 เขียว  1 ฟ้า  2 ขอบฟ้า  3 ขอบเทา  4 ขอบเขียว  5 แดง */
@Composable
fun EBtn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: Int = 0, height: Int = 46, size: Int = 15) {
    val shape = RoundedCornerShape((height / 2).dp)
    val (fill, fg, line) = when (kind) {
        0 -> Triple(P.grad(0xFF2FD18A, 0xFF0E9A55), Color.White, null)
        1 -> Triple(P.grad(0xFF2F80FF, 0xFF1456D8), Color.White, null)
        5 -> Triple(P.grad(0xFFFF6B6B, 0xFFD62F2F), Color.White, null)
        2 -> Triple(null, P.primary, P.primary)
        4 -> Triple(null, P.green, P.green)
        else -> Triple(null, P.text2, Color(0xFFC9D4E6))
    }
    var m = modifier.height(height.dp)
    m = if (fill != null) m.shadow(8.dp, shape, spotColor = P.shadow.copy(alpha = 0.35f)).clip(shape).background(fill)
        else m.clip(shape).background(Color.White).border(2.dp, line!!, shape)
    Box(m.clickable { onClick() }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { Txt(text, size, true, fg, maxLines = 1, align = TextAlign.Center) }
}

@Composable
fun PlusIcon(rot: Float = 0f, color: Color = Color.White, sizeDp: Int = 26) {
    androidx.compose.foundation.Canvas(Modifier.size(sizeDp.dp)) {
        val w = size.width; val c = androidx.compose.ui.geometry.Offset(w / 2, w / 2)
        rotate(rot, c) {
            drawRoundRect(color, androidx.compose.ui.geometry.Offset(w * .42f, 0f), androidx.compose.ui.geometry.Size(w * .16f, w), androidx.compose.ui.geometry.CornerRadius(w * .08f))
            drawRoundRect(color, androidx.compose.ui.geometry.Offset(0f, w * .42f), androidx.compose.ui.geometry.Size(w, w * .16f), androidx.compose.ui.geometry.CornerRadius(w * .08f))
        }
    }
}

/** วงกลมไล่สีพร้อมสัญลักษณ์ (ปุ่มลัด) */
@Composable
fun IconBubble(glyph: String, a: Long, b: Long, size: Int = 50) {
    Box(Modifier.shadow(6.dp, CircleShape, spotColor = Color(b).copy(alpha = 0.5f)).size(size.dp).clip(CircleShape).background(P.grad(a, b)), contentAlignment = Alignment.Center) {
        when (glyph) {
            "+" -> PlusIcon(0f, Color.White, size * 2 / 5)
            "check", "pause", "edit", "swap", "list", "diamond", "undo", "minus" -> GlyphIcon(glyph, (size * 2 / 5))
            else -> Txt(glyph, size * 9 / 20, true, Color.White)
        }
    }
}

/** ไอคอนวาดเอง (ไม่พึ่งฟอนต์สัญลักษณ์ของเครื่อง) */
@Composable
fun GlyphIcon(kind: String, sizeDp: Int, color: Color = Color.White) {
    androidx.compose.foundation.Canvas(Modifier.size(sizeDp.dp)) {
        val w = size.width; val sw = w * 0.14f
        val st = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        fun o(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(w * x, w * y)
        when (kind) {
            "check" -> drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * .12f, w * .52f); lineTo(w * .40f, w * .80f); lineTo(w * .90f, w * .22f) }, color, style = st)
            "pause" -> { drawLine(color, o(.32f, .14f), o(.32f, .86f), sw * 1.3f, androidx.compose.ui.graphics.StrokeCap.Round); drawLine(color, o(.68f, .14f), o(.68f, .86f), sw * 1.3f, androidx.compose.ui.graphics.StrokeCap.Round) }
            "edit" -> { drawLine(color, o(.18f, .82f), o(.80f, .20f), sw * 1.5f, androidx.compose.ui.graphics.StrokeCap.Round); drawLine(color, o(.10f, .92f), o(.26f, .92f), sw, androidx.compose.ui.graphics.StrokeCap.Round) }
            "swap" -> {
                drawLine(color, o(.10f, .32f), o(.86f, .32f), sw, androidx.compose.ui.graphics.StrokeCap.Round); drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * .66f, w * .14f); lineTo(w * .88f, w * .32f); lineTo(w * .66f, w * .50f) }, color, style = st)
                drawLine(color, o(.14f, .70f), o(.90f, .70f), sw, androidx.compose.ui.graphics.StrokeCap.Round); drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * .34f, w * .52f); lineTo(w * .12f, w * .70f); lineTo(w * .34f, w * .88f) }, color, style = st)
            }
            "list" -> for (k in 0 until 3) drawLine(color, o(.12f, .22f + k * .28f), o(.88f, .22f + k * .28f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            "diamond" -> drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * .5f, w * .06f); lineTo(w * .94f, w * .5f); lineTo(w * .5f, w * .94f); lineTo(w * .06f, w * .5f); close() }, color)
            "undo" -> { drawArc(color, 200f, 280f, false, o(.14f, .14f), androidx.compose.ui.geometry.Size(w * .72f, w * .72f), style = st); drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * .06f, w * .22f); lineTo(w * .20f, w * .48f); lineTo(w * .44f, w * .34f) }, color, style = st) }
            "minus" -> drawLine(color, o(.10f, .5f), o(.90f, .5f), sw * 1.3f, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

class QuickItem(val title: String, val sub: String, val glyph: String, val a: Long, val b: Long, val go: () -> Unit)

fun quickItems(): List<QuickItem> = listOfNotNull(
    QuickItem(t("รับเงิน", "Receive"), t("รับชำระจากลูกหนี้", "Collect a payment"), "+", 0xFF27D17E, 0xFF10A862) { Nav.push(Screen.FollowUp) },
    QuickItem(t("ปล่อยกู้ใหม่", "New loan"), t("สร้างสัญญาให้ลูกหนี้", "Create a contract"), "฿", 0xFF9B6BFF, 0xFF6A3FE0) { Nav.push(Screen.Debtors(true)) },
    QuickItem(t("บันทึกรายจ่าย", "Expense"), t("ค่าใช้จ่ายต่างๆ", "Any cost"), "minus", 0xFFFF7B7B, 0xFFE23C3C) { Nav.push(Screen.ExpenseForm()) },
    if (Cloud.canManage) QuickItem(t("เงินทุน / กำไร", "Capital"), t("ใส่ทุน ถอนทุน ถอนกำไร", "Add or withdraw"), "%", 0xFFFFB347, 0xFFF07C16) { Nav.push(Screen.Capital) } else null,
    QuickItem(t("โอนระหว่างกระเป๋า", "Transfer"), t("ย้ายเงินสด-ธนาคาร", "Cash and bank"), "swap", 0xFF19D3C5, 0xFF0E8FA6) { Nav.push(Screen.WalletTransfer) },
    QuickItem(t("เพิ่มลูกหนี้", "New debtor"), t("ลูกหนี้รายใหม่", "Add a person"), "+", 0xFF5FA2FF, 0xFF2B6BDB) { Nav.push(Screen.DebtorForm(null)) },
    QuickItem(t("รายงาน", "Reports"), t("สรุปตามช่วงเวลา", "By period"), "list", 0xFF4FC3F7, 0xFF1E88E5) { Nav.push(Screen.Reports) },
    QuickItem(t("ติดตามหนี้", "Follow up"), t("รายการค้างทั้งหมด", "All overdue"), "!", 0xFFFFA26B, 0xFFE8590C) { Nav.push(Screen.FollowUp) },
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun QuickSheet(onClose: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onClose, containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
            Txt(t("ทำรายการอะไร", "What would you like to do?"), 20, true, P.text, Modifier.padding(start = 4.dp, bottom = 14.dp))
            quickItems().chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { q ->
                        Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(Color(0xFFF2F7FF)).clickable { onClose(); q.go() }.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(q.glyph, q.a, q.b, 36); Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) { Txt(q.title, 13, true); Txt(q.sub, 10, false, P.text2) }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Gap(10)
            }
        }
    }
}

@Composable
fun PBtn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = P.primary, outline: Boolean = false, enabled: Boolean = true) {
    val fg = if (outline) color else Color.White
    val shape = RoundedCornerShape(28.dp)
    val m = when {
        !enabled -> modifier.clip(shape).background(P.line)
        outline -> modifier.clip(shape).background(Color.White).border(1.5.dp, color, shape)
        color == P.primary -> modifier.shadow(8.dp, shape, spotColor = P.shadow.copy(alpha = 0.35f)).clip(shape).background(P.btn)
        else -> modifier.shadow(6.dp, shape, spotColor = color.copy(alpha = 0.35f)).clip(shape).background(color)
    }
    Box(m.clickable(enabled = enabled) { onClick() }.padding(vertical = 15.dp, horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Txt(text, 16, true, if (!enabled) Color.White else fg, align = TextAlign.Center)
    }
}

@Composable
fun Pill(text: String, color: Color, solid: Boolean = true, modifier: Modifier = Modifier) {
    Txt(text, 12, true, if (solid) Color.White else color,
        modifier.clip(RoundedCornerShape(14.dp)).background(if (solid) color else color.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 4.dp), TextAlign.Center, 1)
}

@Composable
fun Chips(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Txt(o, 14, true, if (on) Color.White else P.text2,
                Modifier.padding(vertical = 3.dp).shadow(if (on) 6.dp else 2.dp, RoundedCornerShape(20.dp), spotColor = P.shadow.copy(alpha = if (on) 0.3f else 0.12f))
                    .clip(RoundedCornerShape(20.dp)).then(if (on) Modifier.background(P.headH) else Modifier.background(Color.White)).clickable { onSelect(i) }.padding(horizontal = 16.dp, vertical = 9.dp), maxLines = 1)
        }
    }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text, singleLine: Boolean = true, modifier: Modifier = Modifier) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = singleLine, shape = RoundedCornerShape(16.dp), colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), modifier = modifier.fillMaxWidth().padding(bottom = 10.dp))
}

@Composable
fun fieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = P.primary, unfocusedBorderColor = P.line,
    focusedLabelColor = P.primary, unfocusedLabelColor = P.text2, cursorColor = P.primary)

@Composable
fun DateField(label: String, day: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Box(modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        OutlinedTextField(value = Fmt.date(day), onValueChange = {}, readOnly = true, label = { Text(label) }, shape = RoundedCornerShape(16.dp), colors = fieldColors(), modifier = Modifier.fillMaxWidth())
        Box(Modifier.matchParentSize().clickable {
            val d = LocalDate.ofEpochDay(day)
            DatePickerDialog(ctx, { _, y, m, dd -> onChange(LocalDate.of(y, m + 1, dd).toEpochDay()) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
        })
    }
}

@Composable
fun KV(label: String, value: String, color: Color = P.text, bold: Boolean = true, size: Int = 15) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Txt(label, size, false, P.text2, Modifier.weight(1f))
        Txt(value, size, bold, color, Modifier.weight(1.4f), TextAlign.End)
    }
}

@Composable
fun Confirm(title: String, text: String, ok: String, onOk: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(onDismissRequest = onCancel, title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = onOk) { Text(ok) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(t("ยกเลิก", "Cancel")) } })
}

/** ยืนยันการยกเลิก/ลบ พร้อมช่องใส่เหตุผล (บันทึกในประวัติการแก้ไข) */
@Composable
fun ConfirmReason(title: String, text: String, ok: String, onOk: (String) -> Unit, onCancel: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onCancel, title = { Text(title) },
        text = { Column { Text(text); Spacer(Modifier.height(10.dp)); OutlinedTextField(value = reason, onValueChange = { reason = it.take(120) }, label = { Text(t("เหตุผล", "Reason")) }, singleLine = true, modifier = Modifier.fillMaxWidth()) } },
        confirmButton = { TextButton(onClick = { if (reason.isBlank()) toast(t("ใส่เหตุผลก่อน", "Enter a reason")) else onOk(reason.trim()) }) { Text(ok) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(t("ยกเลิก", "Cancel")) } })
}

@Composable
fun Avatar(photo: String, name: String, size: Int = 48) {
    val bmp = remember(photo, PhotoSync.rev) { if (photo.isBlank()) null else Storage.loadBitmap(photo, 200) }
    if (bmp != null) {
        Image(bitmap = bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size.dp).clip(CircleShape))
    } else {
        Box(Modifier.size(size.dp).clip(CircleShape).background(P.grad(0xFF7FD8E8, 0xFF4C9CF0)), contentAlignment = Alignment.Center) {
            Txt(name.trim().take(1).ifBlank { "?" }, (size / 2).coerceAtLeast(14), true, Color.White)
        }
    }
}

@Composable
fun Thumb(photo: String, size: Int = 64) {
    val bmp = remember(photo, PhotoSync.rev) { Storage.loadBitmap(photo, 240) }
    if (bmp != null) Image(bitmap = bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size.dp).clip(RoundedCornerShape(10.dp)))
    else Box(Modifier.size(size.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFDCE5F3)), contentAlignment = Alignment.Center) { Txt("?", 18, true, P.grey) }
}

@Composable
fun Fab(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 8.dp), contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.shadow(10.dp, CircleShape, spotColor = P.shadow).size(58.dp).clip(CircleShape).background(P.btn).clickable { onClick() }, contentAlignment = Alignment.Center) { Txt("+", 30, true, Color.White) }
    }
}

// ---------------------------------------------------------------- ตัวช่วยเรื่องไฟล์ (PDF / รูป)
@Composable
fun rememberPdfSaver(): (String, ByteArray) -> Unit {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        val bytes = pending; pending = null
        if (uri != null && bytes != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                toast(t("บันทึก PDF แล้ว", "PDF saved")); Diag.count("pdf.saved")
            } catch (e: Throwable) { CrashLog.record(e); Diag.count("pdf.save_failed"); toast(t("บันทึก PDF ไม่สำเร็จ", "Could not save the PDF")) }
        }
    }
    return { name, bytes -> pending = bytes; launcher.launch(name) }
}

/** เลือกรูปจากเครื่อง ย่อแล้วเก็บในพื้นที่ของแอป ส่งชื่อไฟล์กลับ (ทำงานเบื้องหลัง ไม่บล็อกหน้าจอ) */
@Composable
fun rememberImagePicker(onDone: (String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) Thread {
            val name = Storage.saveImage(ctx, uri)
            Handler(Looper.getMainLooper()).post { if (name != null) onDone(name) else toast(t("เพิ่มรูปไม่สำเร็จ", "Could not add the picture")) }
        }.start()
    }
    return { launcher.launch("image/*") }
}

fun pct(a: java.math.BigDecimal, b: java.math.BigDecimal): String =
    if (b.signum() == 0) "0.0" else a.multiply(java.math.BigDecimal(100)).divide(b, 1, java.math.RoundingMode.HALF_UP).toPlainString()

fun maskId(s: String): String {
    val d = s.filter { it.isDigit() }
    if (d.length != 13) return if (s.length <= 4) s else s.take(1) + "xxxx" + s.takeLast(2)
    return "${d[0]}-${d.substring(1, 5)}-${d[5]}xxxx-${d.substring(10, 12)}-${d[12]}"
}

fun monthName(m: Int): String {
    val th = listOf("ม.ค.", "ก.พ.", "มี.ค.", "เม.ย.", "พ.ค.", "มิ.ย.", "ก.ค.", "ส.ค.", "ก.ย.", "ต.ค.", "พ.ย.", "ธ.ค.")
    val en = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    return if (App.prefs.lang.value == "en") en[m - 1] else th[m - 1]
}
