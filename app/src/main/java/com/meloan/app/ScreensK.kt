package com.meloan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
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
    Column(Modifier.fillMaxSize().background(P.head).verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(48); LoginBrand()
        when (Cloud.state) {
            0 -> LoginForm()
            1 -> {
                Gap(24); CircularProgressIndicator(color = Color.White); Gap(16)
                Txt(Cloud.message.ifBlank { t("กำลังเข้าสู่ระบบ", "Signing in") }, 15, true, Color.White, align = TextAlign.Center)
                Txt(t("ครั้งแรกต้องต่ออินเทอร์เน็ต", "Internet is needed the first time"), 12, false, Color(0xFFBCD8FF), align = TextAlign.Center)
            }
            3 -> GateMsg(t("บัญชีนี้ถูกปิดใช้งาน", "This account is disabled"), t("ติดต่อเจ้าของเพื่อเปิดใช้งานอีกครั้ง", "Ask the owner to enable it again"), false)
            4 -> GateMsg(t("บัญชีนี้ยังไม่ได้รับเชิญ", "This account has no access"), t("ขอโค้ดเชิญจากเจ้าของ แล้วสมัครด้วยอีเมลอื่น", "Ask the owner for an invite code"), false)
            else -> GateMsg(t("เข้าสู่ระบบไม่สำเร็จ", "Could not sign in"), Cloud.message, true)
        }
        Gap(28)
        Txt(t("ข้อมูลซิงค์ทุกเครื่องผ่านระบบออนไลน์ ใช้งานออฟไลน์ได้", "Data syncs across devices and works offline"), 12, false, Color(0xFFBCD8FF), align = TextAlign.Center)
    }
}

@Composable
private fun GateMsg(title: String, sub: String, canRetry: Boolean) {
    Gap(24); Txt(title, 18, true, Color.White, align = TextAlign.Center); Gap(6)
    Txt(sub, 14, false, Color(0xFFD8EBFF), align = TextAlign.Center); Gap(20)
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
    Txt(if (signup) t("สมัครด้วยโค้ดเชิญ", "Join with invite code") else t("เข้าสู่ระบบ", "Sign in"), 16, false, Color(0xFFD8EBFF)); Gap(20)
    if (signup) {
        LoginField(t("โค้ดเชิญ", "Invite code"), code, { code = it.take(12); err = "" })
        LoginField(t("ชื่อที่แสดง", "Display name"), display, { display = it.take(40); err = "" })
    }
    LoginField(t("อีเมล", "Email"), mail, { mail = it.trim().take(80); err = "" })
    LoginField(if (signup) t("รหัสผ่าน (8 ตัวขึ้นไป)", "Password (8+ chars)") else t("รหัสผ่าน", "Password"), pw, { pw = it.take(64); err = "" }, secret = true)
    if (err.isNotEmpty()) { Txt(err, 13, true, Color(0xFFFFB4A8), align = TextAlign.Center); Gap(6) }
    Gap(6)
    PBtn(when { busy -> t("กำลังดำเนินการ…", "Working…"); signup -> t("สมัครและเข้าใช้งาน", "Join"); else -> t("เข้าสู่ระบบ", "Sign in") }, {
        if (busy) return@PBtn
        when {
            mail.isBlank() || pw.isBlank() -> err = t("กรอกอีเมลและรหัสผ่าน", "Enter email and password")
            signup && Codec.normCode(code).length != 8 -> err = t("โค้ดเชิญมี 8 ตัว", "Invite code has 8 characters")
            signup && display.isBlank() -> err = t("ใส่ชื่อที่แสดง", "Enter a display name")
            signup && pw.length < 10 -> err = t("รหัสผ่านต้องยาว 10 ตัวขึ้นไป", "Password must be 10+ characters")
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
        Txt(if (signup) t("มีบัญชีแล้ว?", "Have an account?") else t("ได้รับโค้ดเชิญจากเจ้าของ?", "Got an invite code?"), 13, false, Color(0xFFD8EBFF))
        Txt(if (signup) t("เข้าสู่ระบบ ›", "Sign in ›") else t("สมัครด้วยโค้ดเชิญ ›", "Join with code ›"), 15, true, Color.White)
    }
}

// ================================================================ ผู้ใช้และสิทธิ์ (เจ้าของ)
@Composable
fun UsersScreen() {
    val ctx = LocalContext.current
    var members by remember { mutableStateOf<List<Cloud.Member>>(emptyList()) }
    var invites by remember { mutableStateOf<List<Cloud.Invite>>(emptyList()) }
    var creating by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val a = Cloud.listenMembers { members = it }; val b = Cloud.listenInvites { invites = it }
        onDispose { a.remove(); b.remove() }
    }
    Page(t("ผู้ใช้และสิทธิ์", "Users & access"), bell = false) {
        SecHead(t("สมาชิก", "Members"))
        members.forEach { m ->
            Row(Modifier.card(14.dp).clickable(enabled = m.role != "owner") { Nav.push(Screen.Member(m.uid)) }, verticalAlignment = Alignment.CenterVertically) {
                Avatar("", m.name.ifBlank { m.email }, 44); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(m.name + if (m.uid == Cloud.uid) t(" (คุณ)", " (you)") else "", 16, true, maxLines = 1)
                    Txt(when { m.role == "owner" -> t("มอบสิทธิ์ · ตรวจสอบประวัติ", "Grants access · reviews log")
                        !m.active -> t("ปิดใช้งานแล้ว", "Disabled")
                        m.lastSeen > 0 -> t("ใช้งานล่าสุด ", "Last seen ") + Fmt.dateTime(m.lastSeen)
                        else -> m.email }, 12, false, P.text2, maxLines = 1)
                    if (m.role != "owner" && m.active) Txt(if (m.shot) t("จับภาพหน้าจอได้", "Screenshots allowed") else t("ห้ามจับภาพหน้าจอ", "Screenshots blocked"), 11, true, if (m.shot) P.orange else P.text2, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                SoftPill(if (!m.active && m.role != "owner") t("ปิดใช้งาน", "Disabled") else Cloud.roleName(m.role), roleColor(m))
                if (m.role != "owner") Txt("  ›", 18, true, P.text2)
            }
            Gap(10)
        }
        Gap(4)
        PBtn(if (creating) t("กำลังสร้าง…", "Creating…") else t("+ เชิญสมาชิกใหม่", "+ Invite member"), {
            if (!creating) { creating = true; Cloud.createInvite { c -> creating = false; if (c != null) { copyText(ctx, "invite", Codec.showCode(c)); toast(t("สร้างและคัดลอกโค้ดแล้ว", "Code created and copied")) } } }
        }, Modifier.fillMaxWidth())
        Txt(t("สมาชิกใหม่เริ่มเป็นผู้ช่วยทั่วไป แตะชื่อเพื่อเปลี่ยนระดับ", "New members start as helpers. Tap a name to change level."), 12, false, P.text2, Modifier.fillMaxWidth().padding(top = 6.dp), TextAlign.Center)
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
        SecHead(t("ระดับสิทธิ์", "Levels"))
        Column(Modifier.card(14.dp)) {
            LevelInfo(t("เจ้าของ", "Owner"), P.green, t("มอบสิทธิ์ เชิญ เปลี่ยนระดับ ปิดบัญชี และดูประวัติการแก้ไข (คนเดียว)", "Grants access, invites, changes levels, disables, and reviews the audit log (only one)"))
            HLine()
            LevelInfo(t("ผู้ดูแล", "Admin"), P.blue, t("ทำงานได้ทุกอย่าง รวมยกเลิกรายการ ปิด/เปิดสัญญา ลบ ถังขยะ เงินทุน กระเป๋าเงิน", "Everything incl. voids, closing/reopening loans, deleting, trash, capital, wallets"))
            HLine()
            LevelInfo(t("ผู้ช่วยทั่วไป", "Helper"), P.purple, t("บันทึกงานประจำวัน: ลูกหนี้ สัญญา รับเงิน รายจ่าย โอน พักชำระ", "Daily work: debtors, loans, payments, expenses, transfers, pauses"))
        }
    }
}

private fun roleColor(m: Cloud.Member): Color = when { m.role == "owner" -> P.green; !m.active -> P.red; m.role == "admin" -> P.blue; else -> P.purple }

@Composable
private fun LevelInfo(name: String, col: Color, desc: String) {
    Column(Modifier.padding(vertical = 8.dp)) { SoftPill(name, col); Gap(4); Txt(desc, 13, false, P.text) }
}

/** หน้าสมาชิกรายคน: เลือกระดับ ผู้ดูแล / ผู้ช่วยทั่วไป  ปิดหรือเปิดใช้งาน */
@Composable
fun MemberScreen(uid: String) {
    var members by remember { mutableStateOf<List<Cloud.Member>>(emptyList()) }
    var askActive by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { val a = Cloud.listenMembers { members = it }; onDispose { a.remove() } }
    val m = members.firstOrNull { it.uid == uid }
    Page(m?.name ?: t("สมาชิก", "Member"), bell = false, bottom = {
        if (m != null) Box(Modifier.fillMaxWidth().background(P.bg).padding(12.dp)) {
            PBtn(if (m.active) t("ปิดบัญชีสมาชิกคนนี้", "Disable this member") else t("เปิดใช้งานอีกครั้ง", "Enable again"), { askActive = true }, Modifier.fillMaxWidth(), if (m.active) P.red else P.green, outline = true)
        }
    }) {
        if (m == null) { Txt(t("กำลังโหลด…", "Loading…"), 14, false, P.text2); return@Page }
        Row(Modifier.card(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar("", m.name.ifBlank { m.email }, 44); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Txt(m.name, 17, true, maxLines = 1); Txt(m.email, 13, false, P.text2, maxLines = 1) }
            if (!m.active) SoftPill(t("ปิดใช้งาน", "Disabled"), P.red)
        }
        Gap(12)
        SecHead(t("ระดับสิทธิ์", "Level"))
        listOf(Triple("admin", t("ผู้ดูแล", "Admin"), t("ทำได้ทุกอย่าง ยกเว้นจัดการผู้ใช้และดูประวัติการแก้ไข", "Everything except managing users and the audit log")),
            Triple("helper", t("ผู้ช่วยทั่วไป", "Helper"), t("บันทึกงานประจำวัน ยกเลิกรายการ ปิดสัญญา ลบ และแก้เงินทุนไม่ได้", "Daily work only; cannot void, close loans, delete or change capital"))).forEach { (r, name, desc) ->
            val on = m.role == r
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) P.light else Color.White)
                .border(if (on) 2.dp else 1.dp, if (on) P.green else P.line, RoundedCornerShape(18.dp))
                .clickable(enabled = !on && m.active) { Cloud.setRole(m, r); toast(t("เปลี่ยนเป็น", "Changed to ") + name) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).border(2.dp, if (on) P.green else P.line, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                    if (on) Box(Modifier.size(11.dp).clip(androidx.compose.foundation.shape.CircleShape).background(P.green))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) { Txt(name, 17, true, if (on) P.green else P.text); Gap(2); Txt(desc, 13, false, P.text2) }
            }
            Gap(10)
        }
        Gap(6)
        SecHead(t("ความปลอดภัย", "Security"))
        Row(Modifier.card(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(t("อนุญาตจับภาพหน้าจอ", "Allow screenshots"), 16, true)
                Txt(t("ปิดไว้ = จับภาพ/อัดหน้าจอไม่ได้ และซ่อนหน้าแอปในรายการแอปล่าสุด", "Off = no screenshots or recording, app hidden in recents"), 12, false, P.text2)
            }
            Spacer(Modifier.width(10.dp))
            androidx.compose.material3.Switch(checked = m.shot, enabled = m.active, onCheckedChange = { Cloud.setShot(m, it); toast(if (it) t("อนุญาตจับภาพแล้ว", "Screenshots allowed") else t("ห้ามจับภาพแล้ว", "Screenshots blocked")) },
                colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = P.primary))
        }
        Gap(10)
        Txt(t("เปลี่ยนแล้วมีผลทันทีที่เครื่องของสมาชิก และบันทึกในประวัติ", "Takes effect immediately and is logged"), 12, false, P.text2)
    }
    if (askActive && m != null) Confirm(if (m.active) t("ปิดบัญชี ${m.name}?", "Disable ${m.name}?") else t("เปิดใช้งาน ${m.name}?", "Enable ${m.name}?"),
        if (m.active) t("สมาชิกจะเข้าแอปไม่ได้ทันที ข้อมูลที่เคยบันทึกยังอยู่ครบ", "They lose access immediately. Their records stay.") else t("สมาชิกจะกลับมาใช้งานได้", "They regain access."),
        if (m.active) t("ปิดบัญชี", "Disable") else t("เปิดใช้งาน", "Enable"), { askActive = false; Cloud.setActive(m, !m.active) }, { askActive = false })
}

// ================================================================ สถานะการซิงค์
@Composable
fun SyncScreen() {
    var askOut by remember { mutableStateOf(false) }
    Page(t("บัญชีและการซิงค์", "Account & sync"), bell = false) {
        Column(Modifier.card(14.dp)) {
            Txt(Cloud.name, 17, true); Txt(Cloud.email, 13, false, P.text2); Gap(6)
            SoftPill(Cloud.roleName(), if (Cloud.isOwner) P.green else if (Cloud.canManage) P.blue else P.purple)
        }
        Gap(12)
        ListCard(t("ข้อมูลผู้ใช้", "Profile")) {
            ListRow(t("ชื่อผู้ใช้และบริษัท", "Username & company"), App.prefs.ownerName.value, first = true) { Nav.push(Screen.Profile) }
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
