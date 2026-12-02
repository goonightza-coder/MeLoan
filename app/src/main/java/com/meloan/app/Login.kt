package com.meloan.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

const val MIN_PASSWORD = 6

/** ช่องกรอกบนพื้นเขียวเข้ม (หน้าเข้าสู่ระบบ/ตั้งรหัสผ่าน) */
@Composable
fun LoginField(label: String, value: String, onChange: (String) -> Unit, secret: Boolean = false, enabled: Boolean = true) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, enabled = enabled,
        visualTransformation = if (secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text),
        trailingIcon = if (secret) ({ TextButton(onClick = { show = !show }) { Text(if (show) t("ซ่อน", "Hide") else t("แสดง", "Show")) } }) else null,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, disabledContainerColor = Color(0xFFE9F2EC),
            focusedTextColor = P.text, unfocusedTextColor = P.text, disabledTextColor = P.text2, cursorColor = P.green,
            focusedBorderColor = Color.White, unfocusedBorderColor = Color(0xFFCFD9D3),
            focusedLabelColor = P.text, unfocusedLabelColor = P.text2, disabledLabelColor = P.text2),
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
}

@Composable
fun LoginBrand() {
    Box(Modifier.size(96.dp).clip(RoundedCornerShape(48.dp)).background(Color.White), contentAlignment = Alignment.Center) { Txt("ML", 34, true, P.green) }
    Gap(12); Txt("MeLoan", 30, true, Color.White); Gap(6)
}

@Composable
private fun FingerIcon(color: Color) {
    Canvas(Modifier.size(64.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        for (r in listOf(10f, 20f, 30f)) {
            drawArc(color, 200f, 140f, false, Offset(c.x - r * 1.6f, c.y - r * 1.6f - 4f), Size(r * 3.2f, r * 3.2f), style = Stroke(width = 5f))
            drawArc(color, 20f, 140f, false, Offset(c.x - r * 1.6f, c.y - r * 1.6f + 10f), Size(r * 3.2f, r * 3.2f), style = Stroke(width = 5f))
        }
    }
}

// ================================================================ เข้าใช้งานแบบไม่ใช้รหัส (ช่วงทดลอง ก่อนทำระบบล็อกอินจริงกับ Firebase)
@Composable
fun SimpleLoginScreen(onEnter: () -> Unit) {
    var user by remember { mutableStateOf(App.prefs.ownerName.value) }
    Column(Modifier.fillMaxSize().background(P.dark).verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(56); LoginBrand()
        Txt(t("ระบบปล่อยกู้ภายในบริษัท", "Internal lending app"), 15, false, Color(0xFFCDEEDD)); Gap(28)
        LoginField(t("ชื่อผู้ใช้", "Username"), user, { user = it.take(40) })
        Gap(8)
        PBtn(t("เข้าใช้งาน", "Enter"), {
            val u = user.trim().ifBlank { "เจ้าของ" }
            if (u != App.prefs.ownerName.value) App.prefs.setCompany(App.prefs.company.value, u)
            Diag.count("login.enter"); onEnter()
        }, Modifier.fillMaxWidth())
        Gap(20)
        Txt(t("ช่วงทดลองยังไม่ต้องใช้รหัสผ่าน", "No password needed during the trial"), 12, false, Color(0xFFA9DCC0), align = TextAlign.Center)
    }
}

// ================================================================ ตั้งชื่อผู้ใช้และรหัสผ่าน (ติดตั้งครั้งแรก) — ปิดไว้ในช่วงทดลอง
@Composable
fun SetupScreen(onDone: () -> Unit) {
    var user by remember { mutableStateOf("") }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(P.dark).verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(32); LoginBrand()
        Txt(t("เริ่มใช้งาน: ตั้งชื่อผู้ใช้และรหัสผ่าน", "Get started: choose a username and password"), 15, false, Color(0xFFCDEEDD)); Gap(18)
        LoginField(t("ชื่อผู้ใช้", "Username"), user, { user = it.take(40) })
        LoginField(t("รหัสผ่าน (อย่างน้อย $MIN_PASSWORD ตัว)", "Password (at least $MIN_PASSWORD characters)"), p1, { p1 = it.take(64) }, secret = true)
        LoginField(t("ยืนยันรหัสผ่าน", "Confirm password"), p2, { p2 = it.take(64) }, secret = true)
        Txt(t("ลืมรหัสผ่านกู้คืนไม่ได้ ต้องถอนแอปแล้วติดตั้งใหม่ (ข้อมูลในเครื่องจะหาย)", "A forgotten password cannot be recovered; reinstalling the app erases the data on this device."), 12, true, Color(0xFFFFCC80),
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)).padding(12.dp), TextAlign.Center)
        Gap(16)
        PBtn(t("เข้าสู่ระบบ", "Sign in"), {
            when {
                user.isBlank() -> toast(t("ใส่ชื่อผู้ใช้", "Enter a username"))
                p1.length < MIN_PASSWORD -> toast(t("รหัสผ่านต้องมีอย่างน้อย $MIN_PASSWORD ตัว", "Password must be at least $MIN_PASSWORD characters"))
                p1 != p2 -> toast(t("รหัสผ่านไม่ตรงกัน", "Passwords do not match"))
                else -> { App.prefs.setPin(p1); App.prefs.setCompany(App.prefs.company.value, user.trim()); Store.log("set", "add", "ตั้งรหัสผ่านครั้งแรก"); Diag.count("login.setup"); onDone() }
            }
        }, Modifier.fillMaxWidth())
    }
}

// ================================================================ เข้าสู่ระบบ
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var fails by remember { mutableStateOf(0) }
    var wrong by remember { mutableStateOf(false) }
    var until by remember { mutableStateOf(0L) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until) {
        while (System.currentTimeMillis() < until) { delay(500); now = System.currentTimeMillis() }
        now = System.currentTimeMillis()
    }
    val blocked = now < until
    val secs = ((until - now) / 1000 + 1).coerceAtLeast(0)
    val ctx = LocalContext.current
    val canBio = App.prefs.biometric.value && Security.available(ctx)
    LaunchedEffect(Unit) {
        if (canBio) (ctx as? androidx.fragment.app.FragmentActivity)?.let { Security.prompt(it, onUnlock) }
    }
    fun submit() {
        if (blocked || pw.isEmpty()) return
        if (App.prefs.checkPin(pw)) { Diag.count("lock.unlock_ok"); onUnlock(); return }
        Diag.count("lock.wrong_password"); pw = ""; fails++; wrong = true
        if (fails >= 3) { fails = 0; until = System.currentTimeMillis() + 30_000; now = System.currentTimeMillis() }
    }
    Column(Modifier.fillMaxSize().background(P.dark).verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(32); LoginBrand()
        Txt(t("สวัสดี ", "Hello ") + App.prefs.ownerName.value, 17, true, Color.White); Gap(18)
        LoginField(t("รหัสผ่าน", "Password"), pw, { pw = it.take(64); wrong = false }, secret = true)
        if (blocked) Txt(t("ใส่ผิดหลายครั้ง รอ $secs วินาที", "Too many wrong tries, wait $secs s"), 13, true, Color(0xFFFFB4A8))
        else if (wrong) Txt(t("รหัสผ่านไม่ถูกต้อง", "Wrong password"), 13, true, Color(0xFFFFB4A8))
        Gap(8)
        PBtn(if (blocked) t("เข้าสู่ระบบ ($secs)", "Sign in ($secs)") else t("เข้าสู่ระบบ", "Sign in"), { submit() }, Modifier.fillMaxWidth(), enabled = !blocked)
        if (canBio) {
            Gap(16); Txt(t("หรือ", "or"), 14, false, Color(0xFFCDEEDD)); Gap(6)
            Box(Modifier.clip(RoundedCornerShape(40.dp)).androidClick { (ctx as? androidx.fragment.app.FragmentActivity)?.let { Security.prompt(it, onUnlock) } }.padding(10.dp)) { FingerIcon(Color.White) }
            Txt(t("สแกนลายนิ้วมือ / ใบหน้า", "Fingerprint / face"), 14, true, Color.White)
        }
        Gap(28)
        Txt(t("ข้อมูลทั้งหมดเก็บในเครื่องนี้", "All data stays on this device"), 12, false, Color(0xFFA9DCC0), align = TextAlign.Center)
    }
}

private fun Modifier.androidClick(onClick: () -> Unit): Modifier = this.then(Modifier.clickable { onClick() })

// ================================================================ ถามว่าจะใช้ลายนิ้วมือไหม (หลังตั้งรหัสผ่านครั้งแรก)
@Composable
fun BioAskDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(onDismissRequest = onClose,
        title = { Text(t("ใช้ลายนิ้วมือเข้าแอปไหม?", "Use fingerprint to open the app?")) },
        text = { Text(t("ครั้งต่อไปสแกนนิ้วแทนการพิมพ์รหัสผ่านได้ เปลี่ยนใจได้ในหน้าตั้งค่า", "Next time you can scan instead of typing the password. You can change this in Settings.")) },
        confirmButton = {
            TextButton(onClick = {
                val act = ctx as? androidx.fragment.app.FragmentActivity
                if (act != null) Security.prompt(act) { App.prefs.setBiometric(true); toast(t("เปิดใช้ลายนิ้วมือแล้ว", "Fingerprint unlock on")) }
                onClose()
            }) { Text(t("เปิดใช้ลายนิ้วมือ", "Turn on")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(t("ไว้ทีหลัง", "Later")) } })
}
