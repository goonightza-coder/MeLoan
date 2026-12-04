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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** สถานะล็อก: ล็อกเมื่อเปิดแอปใหม่ และเมื่อกลับมาหลังออกจากแอปเกิน 60 วินาที */
object Security {
    var locked by mutableStateOf(false)
    var needSetup by mutableStateOf(false)   // ติดตั้งใหม่ ยังไม่เคยตั้งรหัสผ่าน
    var askBio by mutableStateOf(false)      // ถามว่าจะใช้ลายนิ้วมือไหมหลังตั้งรหัสผ่าน
    var initialized = false
    private const val AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK
    /** เครื่องมีเซ็นเซอร์และลงทะเบียนลายนิ้วมือ/ใบหน้าไว้แล้วหรือไม่ (ระบบ Android จัดการเอง แอปไม่เก็บข้อมูลชีวมิติ) */
    fun available(ctx: Context): Boolean = runCatching { BiometricManager.from(ctx).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS }.getOrDefault(false)
    fun prompt(act: FragmentActivity, onOk: () -> Unit) {
        runCatching {
            val cb = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { Diag.count("lock.bio_ok"); onOk() }
            }
            val info = BiometricPrompt.PromptInfo.Builder().setTitle("MeLoan").setSubtitle("สแกนเพื่อปลดล็อก")
                .setNegativeButtonText("ใช้รหัสผ่านแทน").setAllowedAuthenticators(AUTH).build()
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
        is Screen.Schedule -> ScheduleScreen(s.loanId)
        is Screen.Receive -> ReceiveScreen(s.loanId, s.instNo)
        is Screen.Receipt -> ReceiptScreen(s.paymentId)
        is Screen.Notifications -> NotificationsScreen()
        is Screen.FollowUp -> FollowUpScreen()
        is Screen.FollowOnly -> FollowUpScreen(s.group)
        is Screen.Collaterals -> CollateralsScreen()
        is Screen.CollateralForm -> CollateralFormScreen(s.id, s.debtorId, s.loanId)
        is Screen.Reports -> ReportsScreen()
        is Screen.Capital -> CapitalScreen()
        is Screen.Calendar -> CalendarScreen()
        is Screen.History -> HistoryScreen()
        is Screen.ReturnPrincipal -> ReturnPrincipalScreen(s.loanId)
        is Screen.Expenses -> ExpensesScreen()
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
        is Screen.MonthTable -> MonthTableScreen()
    }
    CrashLog.lastCrash?.let { CrashDialog(it) }
}
