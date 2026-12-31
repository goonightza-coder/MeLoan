package com.meloan.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** สถานะล็อก: ล็อกเมื่อเปิดแอปใหม่ และเมื่อกลับมาหลังออกจากแอปเกิน 60 วินาที */
object Security {
    var locked by mutableStateOf(false)
    var needSetup by mutableStateOf(false)   // ติดตั้งใหม่ ยังไม่เคยตั้งรหัสผ่าน
    var askBio by mutableStateOf(false)      // ถามว่าจะใช้ลายนิ้วมือไหมหลังตั้งรหัสผ่าน
    var initialized = false
    /** ลายนิ้วมือ/ใบหน้า หรือ PIN/รูปแบบของเครื่อง */
    private const val AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    /** ปลดล็อกแล้วอย่างน้อยหนึ่งครั้งตั้งแต่เปิดแอป */
    var opened by mutableStateOf(false)
    /** เครื่องมีเซ็นเซอร์และลงทะเบียนลายนิ้วมือ/ใบหน้าไว้แล้วหรือไม่ (ระบบ Android จัดการเอง แอปไม่เก็บข้อมูลชีวมิติ) */
    fun available(ctx: Context): Boolean = runCatching { BiometricManager.from(ctx).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS }.getOrDefault(false)
    fun prompt(act: FragmentActivity, onOk: () -> Unit) {
        runCatching {
            val cb = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { Diag.count("lock.bio_ok"); onOk() }
            }
            val info = BiometricPrompt.PromptInfo.Builder().setTitle("MeLoan").setSubtitle("สแกนเพื่อปลดล็อก")
                .setAllowedAuthenticators(AUTH).build()
            BiometricPrompt(act, ContextCompat.getMainExecutor(act), cb).authenticate(info)
        }
    }
}

class MainActivity : FragmentActivity() {
    private var stoppedAt = 0L
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Security.initialized) { Security.initialized = true; Security.locked = true; Security.needSetup = false }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { MeLoanTheme { Root() } }
    }

    override fun onStop() { stoppedAt = System.currentTimeMillis(); super.onStop() }
    override fun onStart() {
        super.onStart()
        if (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 60_000) Security.locked = true
    }
}

@Composable
fun Root() {
    val ctx = LocalContext.current
    val secure = !Cloud.shotOk
    LaunchedEffect(secure) {
        val w = (ctx as? ComponentActivity)?.window
        if (secure) w?.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE) else w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    LaunchedEffect(Unit) { Cloud.start() }
    if (Cloud.state != 2) { CloudGate(); return }
    // ล็อกแอป: เครื่องที่ไม่ได้ตั้งลายนิ้วมือหรือ PIN ไว้เลยจะไม่ล็อก
    val act = ctx as? FragmentActivity
    val mustLock = Security.locked && App.prefs.appLock.value && act != null && Security.available(ctx)
    if (mustLock && !Security.opened) { LockGate(act!!); return }
    // กลับมาหลังออกไปนาน: บังทุกอย่างด้วยหน้าต่างล็อก ข้อมูลที่กรอกค้างไว้ไม่หาย
    if (mustLock) androidx.compose.ui.window.Dialog(onDismissRequest = { }, properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false)) { LockGate(act!!) }
    BackHandler(enabled = Nav.stack.size > 1) { Nav.pop() }
    when (val s = Nav.current) {
        is Screen.Home -> HomeScreen()
        is Screen.Debtors -> DebtorsScreen(s.pick)
        is Screen.DebtorForm -> DebtorFormScreen(s.id)
        is Screen.DebtorDetail -> DebtorDetailScreen(s.id, s.tab)
        is Screen.LoanForm -> LoanFormScreen(s.debtorId, s.editId)
        is Screen.LoanEdit -> LoanEditScreen(s.loanId)
        is Screen.LoanClose -> if (Cloud.canManage) LoanCloseScreen(s.loanId) else SettingsScreen()
        is Screen.LoanPause -> LoanPauseScreen(s.loanId)
        is Screen.Invoice -> InvoiceScreen(s.loanId)
        is Screen.Contract -> ContractScreen(s.loanId)
        is Screen.Receipt -> ReceiptScreen(s.paymentId)
        is Screen.Collaterals -> CollateralsScreen()
        is Screen.CollateralForm -> CollateralFormScreen(s.id, s.debtorId, s.loanId)
        is Screen.Reports -> ReportsScreen()
        is Screen.ReturnPrincipal -> ReturnPrincipalScreen(s.loanId)
        is Screen.ReceiveDue -> ReceiveDueScreen(s.loanId)
        is Screen.Wallets -> WalletsScreen()
        is Screen.WalletForm -> if (Cloud.canManage) WalletFormScreen(s.id) else SettingsScreen()
        is Screen.WalletTransfer -> WalletTransferScreen()
        is Screen.WalletDetail -> WalletDetailScreen(s.id)
        is Screen.ExpenseForm -> ExpenseFormScreen(s.id)
        is Screen.PaymentEdit -> PaymentEditScreen(s.id)
        is Screen.CapitalEdit -> if (Cloud.canManage) CapitalEditScreen(s.id) else SettingsScreen()
        is Screen.TransferEdit -> TransferEditScreen(s.id)
        is Screen.Profile -> ProfileScreen()
        is Screen.LoanDefaults -> LoanDefaultsScreen()
        is Screen.DemoData -> DemoDataScreen()
        is Screen.Settings -> SettingsScreen()
        is Screen.StorageScreen -> StorageScreen()
        is Screen.AuditLog -> if (Cloud.isOwner) AuditLogScreen() else Page(t("ประวัติการแก้ไข", "Audit log")) { Txt(t("เฉพาะเจ้าของ", "Owner only"), 16) }
        is Screen.Trash -> if (Cloud.canManage) TrashScreen() else SettingsScreen()
        is Screen.LoanDetail -> LoanDetailScreen(s.loanId)
        is Screen.Member -> if (Cloud.isOwner) MemberScreen(s.uid) else SettingsScreen()
        is Screen.Users -> if (Cloud.isOwner) UsersScreen() else SettingsScreen()
        is Screen.SyncInfo -> SyncScreen()
        is Screen.Diagnostics -> DiagnosticsScreen()
        is Screen.CapitalForm -> if (Cloud.canManage) CapitalFormScreen(s.mode) else WalletsScreen()
    }
    CrashLog.lastCrash?.let { CrashDialog(it) }
}


@Composable
private fun LockGate(act: FragmentActivity) {
    val open = { Security.locked = false; Security.opened = true }
    LaunchedEffect(Unit) { Security.prompt(act, open) }
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(P.head).padding(32.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        Txt("MeLoan", 30, true, androidx.compose.ui.graphics.Color.White)
        Gap(6)
        Txt(t("แตะปุ่มแล้วสแกนนิ้ว ใบหน้า หรือใส่ PIN ของเครื่อง", "Tap, then use fingerprint, face or phone PIN"), 15, false, androidx.compose.ui.graphics.Color.White, align = androidx.compose.ui.text.style.TextAlign.Center)
        Gap(24)
        EBtn(t("ปลดล็อก", "Unlock"), { Security.prompt(act, open) }, androidx.compose.ui.Modifier.fillMaxWidth(), kind = 0, height = 54, size = 18)
    }
}
