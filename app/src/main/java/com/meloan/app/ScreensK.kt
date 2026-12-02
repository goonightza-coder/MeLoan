package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// ================================================================ ก่อนเข้าแอป (รุ่น 3.0)
@Composable
fun CloudGate() {
    Column(Modifier.fillMaxSize().background(P.dark).verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(48); LoginBrand()
        when (Cloud.state) {
            0 -> LoginForm()
            1 -> {
                Gap(24); CircularProgressIndicator(color = Color.White); Gap(16)
                Txt(Cloud.message.ifBlank { t("กำลังเข้าสู่ระบบ", "Signing in") }, 15, true, Color.White, align = TextAlign.Center)
                Txt(t("ครั้งแรกต้องต่ออินเทอร์เน็ต", "Internet is needed the first time"), 12, false, Color(0xFFA9DCC0), align = TextAlign.Center)
            }
            3 -> GateMsg(t("บัญชีนี้ถูกปิดใช้งาน", "This account is disabled"), t("ติดต่อเจ้าของเพื่อเปิดใช้งานอีกครั้ง", "Ask the owner to enable it again"), false)
            4 -> GateMsg(t("บัญชีนี้ยังไม่ได้รับเชิญ", "This account has no access"), t("ขอโค้ดเชิญจากเจ้าของ แล้วสมัครด้วยอีเมลอื่น", "Ask the owner for an invite code"), false)
            else -> GateMsg(t("เข้าสู่ระบบไม่สำเร็จ", "Could not sign in"), Cloud.message, true)
        }
        Gap(28)
        Txt(t("ข้อมูลซิงค์ทุกเครื่องผ่านระบบออนไลน์ ใช้งานออฟไลน์ได้", "Data syncs across devices and works offline"), 12, false, Color(0xFFA9DCC0), align = TextAlign.Center)
    }
}

@Composable
private fun GateMsg(title: String, sub: String, canRetry: Boolean) {
    Gap(24); Txt(title, 18, true, Color.White, align = TextAlign.Center); Gap(6)
    Txt(sub, 14, false, Color(0xFFCDEEDD), align = TextAlign.Center); Gap(20)
    if (canRetry) { PBtn(t("ลองใหม่", "Retry"), { Cloud.retry() }, Modifier.fillMaxWidth()); Gap(10) }
    PBtn(t("ออกจากระบบ", "Sign out"), { Cloud.signOut() }, Modifier.fillMaxWidth(), outline = true)
}

@Composable
private fun LoginForm() {
    var signup by remember { mutableStateOf(false) }
    var mail by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var display by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val fail: (String) -> Unit = { busy = false; err = it }
    Txt(if (signup) t("สมัครด้วยโค้ดเชิญ", "Join with invite code") else t("เข้าสู่ระบบ", "Sign in"), 16, false, Color(0xFFCDEEDD)); Gap(20)
    if (signup) {
        LoginField(t("โค้ดเชิญ", "Invite code"), code, { code = it.take(12); err = "" })
        LoginField(t("ชื่อที่แสดง", "Display name"), display, { display = it.take(40); err = "" })
    }
    LoginField(t("อีเมล", "Email"), mail, { mail = it.trim().take(80); err = "" })
    LoginField(if (signup) t("รหัสผ่าน (12 ตัวขึ้นไป)", "Password (12+ chars)") else t("รหัสผ่าน", "Password"), pw, { pw = it.take(64); err = "" }, secret = true)
    if (err.isNotEmpty()) { Txt(err, 13, true, Color(0xFFFFB4A8), align = TextAlign.Center); Gap(6) }
    Gap(6)
    PBtn(when { busy -> t("กำลังดำเนินการ…", "Working…"); signup -> t("สมัครและเข้าใช้งาน", "Join"); else -> t("เข้าสู่ระบบ", "Sign in") }, {
        if (busy) return@PBtn
        when {
            mail.isBlank() || pw.isBlank() -> err = t("กรอกอีเมลและรหัสผ่าน", "Enter email and password")
            signup && Codec.normCode(code).length != 8 -> err = t("โค้ดเชิญมี 8 ตัว", "Invite code has 8 characters")
            signup && display.isBlank() -> err = t("ใส่ชื่อที่แสดง", "Enter a display name")
            signup && pw.length < 12 -> err = t("รหัสผ่านต้องยาว 12 ตัวขึ้นไป", "Password must be 12+ characters")
            signup -> { busy = true; Cloud.signUp(code, display, mail, pw, fail) }
            else -> { busy = true; Cloud.signIn(mail, pw, fail) }
        }
    }, Modifier.fillMaxWidth(), enabled = !busy)
    Gap(14)
    if (!signup) Txt(t("ลืมรหัสผ่าน", "Forgot password"), 14, true, Color.White, Modifier.clickable {
        if (mail.isBlank()) err = t("กรอกอีเมลก่อน แล้วกดลืมรหัสผ่าน", "Enter your email first") else Cloud.resetPassword(mail) { err = it }
    }.padding(8.dp))
    Gap(18)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x22FFFFFF)).clickable { signup = !signup; err = "" }.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(if (signup) t("มีบัญชีแล้ว?", "Have an account?") else t("ได้รับโค้ดเชิญจากเจ้าของ?", "Got an invite code?"), 13, false, Color(0xFFCDEEDD))
        Txt(if (signup) t("เข้าสู่ระบบ ›", "Sign in ›") else t("สมัครด้วยโค้ดเชิญ ›", "Join with code ›"), 15, true, Color.White)
    }
}

// ================================================================ ผู้ใช้และสิทธิ์ (เจ้าของ)
@Composable
fun UsersScreen() {
    val ctx = LocalContext.current
    var members by remember { mutableStateOf<List<Cloud.Member>>(emptyList()) }
    var invites by remember { mutableStateOf<List<Cloud.Invite>>(emptyList()) }
    var ask by remember { mutableStateOf<Cloud.Member?>(null) }
    var creating by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val a = Cloud.listenMembers { members = it }; val b = Cloud.listenInvites { invites = it }
        onDispose { a.remove(); b.remove() }
    }
    Page(t("ผู้ใช้และสิทธิ์", "Users & access"), bell = false) {
        members.forEach { m ->
            Row(Modifier.card(14.dp).clickable(enabled = m.role != "owner") { ask = m }, verticalAlignment = Alignment.CenterVertically) {
                Avatar("", m.name.ifBlank { m.email }, 44); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(m.name + if (m.uid == Cloud.uid) t(" (คุณ)", " (you)") else "", 16, true, maxLines = 1)
                    Txt(m.email, 12, false, P.text2, maxLines = 1)
                    if (m.lastSeen > 0) Txt(t("ใช้งานล่าสุด ", "Last seen ") + Fmt.dateTime(m.lastSeen), 12, false, P.text2, maxLines = 1)
                }
                val (lab, col) = when { m.role == "owner" -> t("เจ้าของ", "Owner") to P.green; !m.active -> t("ปิดใช้งาน", "Disabled") to P.red; else -> t("ผู้ช่วย", "Helper") to P.blue }
                SoftPill(lab, col)
            }
            Gap(10)
        }
        Gap(4)
        PBtn(if (creating) t("กำลังสร้าง…", "Creating…") else t("+ เชิญผู้ช่วยใหม่", "+ Invite helper"), {
            if (!creating) { creating = true; Cloud.createInvite { c -> creating = false; if (c != null) { copyText(ctx, "invite", Codec.showCode(c)); toast(t("สร้างและคัดลอกโค้ดแล้ว", "Code created and copied")) } } }
        }, Modifier.fillMaxWidth())
        Gap(14)
        if (invites.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFF8E1)).padding(14.dp)) {
                Txt(t("โค้ดเชิญที่ยังไม่ใช้", "Unused invite codes"), 14, true, Color(0xFF8A6D00))
                invites.forEach { iv ->
                    Gap(8)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt(Codec.showCode(iv.code), 22, true)
                            Txt(t("หมดอายุ ", "Expires ") + Fmt.dateTime(iv.expiresAt) + t(" · ใช้ได้ 1 ครั้ง", " · single use"), 12, false, P.text2)
                        }
                        Txt(t("คัดลอก", "Copy"), 14, true, P.green, Modifier.clickable { copyText(ctx, "invite", Codec.showCode(iv.code)); toast(t("คัดลอกแล้ว", "Copied")) }.padding(8.dp))
                        Txt(t("ยกเลิก", "Cancel"), 14, true, P.red, Modifier.clickable { Cloud.cancelInvite(iv.code) }.padding(8.dp))
                    }
                }
            }
            Gap(14)
        }
        Column(Modifier.card(14.dp)) {
            Txt(t("สิทธิ์ของผู้ช่วย", "Helper permissions"), 15, true); Gap(6)
            listOf(t("รับเงิน ปล่อยกู้ แก้ไขข้อมูล พักชำระ", "Receive, lend, edit, pause") to true,
                t("ยกเลิกใบเสร็จ / รายจ่าย / การโอน", "Void receipts / expenses / transfers") to false,
                t("ยกเลิกสัญญา เปิดสัญญาที่ปิดแล้ว", "Void or reopen loans") to false,
                t("ลบลูกหนี้ ลบหมวด ถังขยะ", "Delete debtors, categories, trash") to false,
                t("ดูยอดเงินในประวัติการแก้ไข", "See amounts in audit log") to false,
                t("จัดการผู้ใช้", "Manage users") to false).forEach { (a, ok) ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    Txt(a, 13, false, P.text, Modifier.weight(1f))
                    Txt(if (ok) t("ทำได้", "Allowed") else t("เจ้าของเท่านั้น", "Owner only"), 13, true, if (ok) P.green else P.red)
                }
            }
        }
    }
    ask?.let { m ->
        Confirm(if (m.active) t("ปิดใช้งาน ${m.name}?", "Disable ${m.name}?") else t("เปิดใช้งาน ${m.name}?", "Enable ${m.name}?"),
            if (m.active) t("ผู้ช่วยจะเข้าแอปไม่ได้ทันที ข้อมูลที่เคยบันทึกยังอยู่ครบ", "They lose access immediately. Their records stay.") else t("ผู้ช่วยจะกลับมาใช้งานได้", "They regain access."),
            if (m.active) t("ปิดใช้งาน", "Disable") else t("เปิดใช้งาน", "Enable"), { ask = null; Cloud.setActive(m, !m.active) }, { ask = null })
    }
}

// ================================================================ สถานะการซิงค์
@Composable
fun SyncScreen() {
    var askOut by remember { mutableStateOf(false) }
    Page(t("บัญชีและการซิงค์", "Account & sync"), bell = false) {
        Column(Modifier.card(14.dp)) {
            Txt(Cloud.name, 17, true); Txt(Cloud.email, 13, false, P.text2); Gap(6)
            SoftPill(if (Cloud.isOwner) t("เจ้าของ", "Owner") else t("ผู้ช่วย", "Helper"), if (Cloud.isOwner) P.green else P.blue)
        }
        Gap(12)
        Column(Modifier.card(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(t("การซิงค์ข้อมูล", "Sync"), 16, true, modifier = Modifier.weight(1f))
                SoftPill(if (Sync.online) t("ออนไลน์", "Online") else t("ออฟไลน์", "Offline"), if (Sync.online) P.green else P.orange)
            }
            Gap(6)
            Txt(t("ซิงค์กับระบบล่าสุด ", "Last server sync ") + if (Sync.lastServer > 0) Fmt.dateTime(Sync.lastServer) else "-", 13, false, P.text2)
            Txt(t("รอส่งขึ้นระบบ ${Sync.pending} ชุด", "${Sync.pending} batches waiting"), 13, false, P.text2)
            if (Sync.lastError.isNotBlank()) Txt(t("ปัญหาล่าสุด: ", "Last problem: ") + Sync.lastError, 13, true, P.red)
            Gap(6)
            Txt(t("ออฟไลน์บันทึกได้ตามปกติ แอปส่งขึ้นระบบเองเมื่อมีเน็ต ถ้าสองเครื่องแก้รายการเดียวกัน ระบบใช้ฉบับที่บันทึกทีหลัง ทุกการแก้ยังอยู่ในประวัติการแก้ไข",
                "Works offline and syncs when online. If two devices edit the same item, the later save wins; every change stays in the audit log."), 12, false, P.text2)
        }
        Gap(12)
        Column(Modifier.card(14.dp)) {
            val unsent = remember(PhotoSync.uploading, PhotoSync.rev, Store.debtors.size, Store.collaterals.size) { PhotoSync.unsent() }
            val missing = remember(PhotoSync.downloading, PhotoSync.rev, Store.debtors.size, Store.collaterals.size) { PhotoSync.missing() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(t("รูปถ่าย", "Photos"), 16, true, modifier = Modifier.weight(1f))
                SoftPill(if (unsent + missing == 0) t("ครบ", "Complete") else t("กำลังซิงค์", "Syncing"), if (unsent + missing == 0) P.green else P.orange)
            }
            Gap(6)
            Txt(t("รอส่งขึ้นระบบ $unsent รูป · รอรับจากระบบ $missing รูป", "$unsent to upload · $missing to download"), 13, false, P.text2)
            if (PhotoSync.lastError.isNotBlank()) Txt(PhotoSync.lastError, 13, true, P.red)
            if (missing > 0) Txt(t("รูปที่ถ่ายจากเครื่องอื่นจะขึ้นเมื่อเครื่องนั้นต่อเน็ต", "Photos from another device appear once it is online"), 12, false, P.text2)
            Gap(8)
            PBtn(t("ซิงค์รูปตอนนี้", "Sync photos now"), { PhotoSync.reset(); PhotoSync.kick(); toast(t("เริ่มซิงค์รูปแล้ว", "Photo sync started")) }, Modifier.fillMaxWidth(), outline = true)
        }
        val dups = remember(Store.payments.size) { Codec.duplicateReceipts(Store.payments.filter { !it.voided }.map { it.receiptNo }) }
        if (dups.isNotEmpty()) {
            Gap(12)
            Column(Modifier.card(14.dp)) {
                Txt(t("เลขใบเสร็จซ้ำ ${dups.size} เลข", "${dups.size} duplicate receipt numbers"), 16, true, P.red)
                Gap(4)
                Txt(dups.take(10).joinToString(", ") + if (dups.size > 10) " …" else "", 13, false, P.text)
                Txt(t("เกิดจากสองเครื่องออกใบเสร็จตอนออฟไลน์พร้อมกัน ยอดเงินยังถูกต้อง ถ้าต้องการเลขไม่ซ้ำ ให้เจ้าของยกเลิกใบหนึ่งแล้วออกใหม่",
                    "Two devices issued receipts offline at the same time. Amounts are still correct; to fix, the owner can void one and reissue."), 12, false, P.text2)
            }
        }
        Gap(16)
        PBtn(t("ออกจากระบบ", "Sign out"), { askOut = true }, Modifier.fillMaxWidth(), P.red, outline = true)
    }
    if (askOut) Confirm(t("ออกจากระบบ?", "Sign out?"),
        if (Sync.pending > 0) t("ยังมีข้อมูลรอส่ง ${Sync.pending} ชุด ถ้าออกตอนนี้อาจไม่ถูกส่งขึ้นระบบ", "${Sync.pending} batches not yet sent and may be lost") else t("ต้องใส่อีเมลและรหัสผ่านเพื่อเข้าใหม่", "You'll need your email and password to sign in again"),
        t("ออกจากระบบ", "Sign out"), { askOut = false; Cloud.signOut() }, { askOut = false })
}
