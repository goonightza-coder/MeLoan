package com.meloan.app

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * ที่เก็บข้อมูลในเครื่อง: ไฟล์ JSON ใน files/data/ บันทึกผ่าน SafeWrite เท่านั้น (ไฟล์ชั่วคราว .tmp แล้ว rename, สำรอง .bak)
 * ข้อมูลของแอปไม่ส่งออกนอกเครื่องเอง
 */
object Store {
    val debtors = mutableStateListOf<Debtor>()
    val loans = mutableStateListOf<Loan>()
    /** สัญญาที่ยกเลิก (บันทึกผิด) เก็บไว้ดูย้อนหลัง ไม่นับในยอดใดๆ */
    val voidedLoans = mutableStateListOf<Loan>()
    val payments = mutableStateListOf<Payment>()
    val collaterals = mutableStateListOf<Collateral>()
    val contacts = mutableStateListOf<ContactLog>()
    val audit = mutableStateListOf<AuditEntry>()
    val capital = mutableStateListOf<CapitalEntry>()
    val expenses = mutableStateListOf<Expense>()
    val wallets = mutableStateListOf<Wallet>()
    val transfers = mutableStateListOf<Transfer>()
    /** หมวดรายจ่าย: ค่าตั้งต้น + หมวดที่ผู้ใช้เพิ่มเอง (เก็บในไฟล์ expense_cats.json) */
    val expenseCats = mutableStateListOf<String>()
    val DEFAULT_CATS = listOf("ค่าอาหาร", "ค่าน้ำมัน", "ค่าจ้าง", "ค่าเช่า", "อื่นๆ")
    private lateinit var dir: File
    lateinit var mediaDir: File
        private set

    fun id(): String = UUID.randomUUID().toString().take(12)

    fun load(ctx: Context) {
        dir = File(ctx.filesDir, "data"); dir.mkdirs()
        mediaDir = File(ctx.filesDir, "media"); mediaDir.mkdirs()
        SafeWrite.read(File(dir, "debtors.json")) { Json.parse(it, Json::debtorOf) }?.let { debtors.addAll(it) }
        SafeWrite.read(File(dir, "loans.json")) { Json.parse(it, Json::loanOf) }?.let { all -> loans.addAll(all.filter { !it.voided }); voidedLoans.addAll(all.filter { it.voided }) }
        SafeWrite.read(File(dir, "payments.json")) { Json.parse(it, Json::paymentOf) }?.let { payments.addAll(it) }
        SafeWrite.read(File(dir, "collaterals.json")) { Json.parse(it, Json::collateralOf) }?.let { collaterals.addAll(it) }
        SafeWrite.read(File(dir, "contacts.json")) { Json.parse(it, Json::contactOf) }?.let { contacts.addAll(it) }
        SafeWrite.read(File(dir, "capital.json")) { Json.parse(it, Json::capitalOf) }?.let { capital.addAll(it) }
        SafeWrite.read(File(dir, "expenses.json")) { Json.parse(it, Json::expenseOf) }?.let { expenses.addAll(it) }
        val cats = SafeWrite.read(File(dir, "expense_cats.json")) { t -> val a = org.json.JSONArray(t); (0 until a.length()).map { a.getString(it) } }
        expenseCats.addAll(cats ?: DEFAULT_CATS)
        SafeWrite.read(File(dir, "wallets.json")) { Json.parse(it, Json::walletOf) }?.let { wallets.addAll(it) }
        if (wallets.isEmpty()) { wallets.add(Wallet(MAIN_WALLET, "เงินสด", 0, "", "", System.currentTimeMillis())); saveWallets() }
        SafeWrite.read(File(dir, "transfers.json")) { Json.parse(it, Json::transferOf) }?.let { transfers.addAll(it) }
        SafeWrite.read(File(dir, "audit.json")) { Json.parse(it, Json::auditOf) }?.let { audit.addAll(it) }
        Storage.sweepTemp(ctx)
    }

    fun dataDir(): File = dir

    private fun saveDebtors() { val c = debtors.toList(); SafeWrite.later(File(dir, "debtors.json"), true) { Json.arr(c, Json::debtor) } }
    private fun saveLoans() { val c = loans.toList() + voidedLoans.toList(); SafeWrite.later(File(dir, "loans.json"), true) { Json.arr(c, Json::loan) } }
    private fun savePayments() { val c = payments.toList(); SafeWrite.later(File(dir, "payments.json"), true) { Json.arr(c, Json::payment) } }
    private fun saveCollaterals() { val c = collaterals.toList(); SafeWrite.later(File(dir, "collaterals.json"), true) { Json.arr(c, Json::collateral) } }
    private fun saveContacts() { val c = contacts.toList(); SafeWrite.later(File(dir, "contacts.json"), true) { Json.arr(c, Json::contact) } }
    private fun saveCapital() { val c = capital.toList(); SafeWrite.later(File(dir, "capital.json"), true) { Json.arr(c, Json::capital) } }
    /** amount เป็นบวก = ใส่เพิ่ม, ลบ = ถอนออก  (audit ไม่เก็บยอดเงิน) */
    fun addCapital(amount: java.math.BigDecimal, note: String, kind: Int = 0, at: Long = System.currentTimeMillis(), wallet: String = "") {
        capital.add(CapitalEntry(id(), at, amount, note, kind, wallet))
        saveCapital(); log((if (kind == 1) "ถอนกำไร" else if (amount.signum() >= 0) "ใส่เงินทุนเพิ่ม" else "ถอนเงินทุนออก") + if (Calc.dayOf(at) < Calc.today()) " (ย้อนหลัง)" else "")
    }
    const val MAIN_WALLET = "w-cash"
    private fun saveWallets() { val c = wallets.toList(); SafeWrite.later(File(dir, "wallets.json"), true) { Json.arr(c, Json::wallet) } }
    private fun saveTransfers() { val c = transfers.toList(); SafeWrite.later(File(dir, "transfers.json"), true) { Json.arr(c, Json::transfer) } }
    fun wallet(id: String): Wallet? = wallets.firstOrNull { it.id == Calc.walletKey(wallets, id) }
    fun walletName(id: String): String = wallet(id)?.name ?: ""
    fun walletBalances(): Map<String, java.math.BigDecimal> =
        Calc.walletBalances(wallets.toList(), Calc.ledger(loans.toList(), payments.toList(), capital.toList(), expenses.toList()), transfers.toList())
    /** เพิ่มกระเป๋าใหม่ ถ้า opening > 0 จะโอนจากกระเป๋า from มาไว้ที่กระเป๋านี้ */
    fun addWallet(w: Wallet, opening: java.math.BigDecimal, from: String) {
        wallets.add(w); saveWallets(); log("เพิ่มกระเป๋า ${w.id}")
        if (opening.signum() > 0) addTransfer(Transfer(id(), System.currentTimeMillis(), from, w.id, opening, "ยอดตั้งต้น"))
    }
    fun updateWallet(w: Wallet) { val i = wallets.indexOfFirst { it.id == w.id }; if (i < 0) return; wallets[i] = w; saveWallets(); log("แก้กระเป๋า ${w.id}") }
    fun addTransfer(x: Transfer) { transfers.add(x); saveTransfers(); log("โอนระหว่างกระเป๋า ${x.id}") }
    fun voidTransfer(id: String) { val i = transfers.indexOfFirst { it.id == id }; if (i < 0) return; transfers[i] = transfers[i].copy(voided = true); saveTransfers(); log("ยกเลิกการโอน $id") }
    private fun saveExpenses() { val c = expenses.toList(); SafeWrite.later(File(dir, "expenses.json"), true) { Json.arr(c, Json::expense) } }
    private fun saveCats() { val c = expenseCats.toList(); SafeWrite.later(File(dir, "expense_cats.json"), true) { org.json.JSONArray(c).toString() } }

    fun addExpense(e: Expense) { expenses.add(e); saveExpenses(); log("บันทึกรายจ่าย ${e.id} หมวด ${e.cat}" + if (Calc.dayOf(e.at) < Calc.today()) " (ย้อนหลัง)" else "") }
    fun voidExpense(id: String) {
        val i = expenses.indexOfFirst { it.id == id }; if (i < 0) return
        expenses[i] = expenses[i].copy(voided = true); saveExpenses(); log("ยกเลิกรายจ่าย $id")
    }
    /** เพิ่มหมวดใหม่ (ไม่ซ้ำ) คืนค่าชื่อหมวดที่ใช้ */
    fun addExpenseCat(name: String): String? {
        val n = name.trim().take(30); if (n.isEmpty()) return null
        expenseCats.firstOrNull { it.equals(n, true) }?.let { return it }
        val other = expenseCats.indexOf("อื่นๆ")
        if (other >= 0) expenseCats.add(other, n) else expenseCats.add(n)
        saveCats(); log("เพิ่มหมวดรายจ่าย $n"); return n
    }
    fun removeExpenseCat(name: String) {
        if (name == "อื่นๆ") return
        expenseCats.remove(name); saveCats(); log("ลบหมวดรายจ่าย $name")
    }

    private fun saveAudit() { val c = audit.toList(); SafeWrite.later(File(dir, "audit.json"), true) { Json.arr(c, Json::audit) } }

    /** ประวัติการแก้ไข (Audit Log) ห้ามใส่ยอดเงินหรือเลขบัตร ใส่แค่ว่าทำอะไรกับรายการไหน */
    fun log(action: String) {
        audit.add(AuditEntry(System.currentTimeMillis(), App.prefs.ownerName.value, action))
        while (audit.size > 2000) audit.removeAt(0)
        saveAudit()
    }

    fun debtor(id: String): Debtor? = debtors.firstOrNull { it.id == id }
    fun loan(id: String): Loan? = loans.firstOrNull { it.id == id }
    fun loansOf(debtorId: String): List<Loan> = loans.filter { it.debtorId == debtorId }

    fun saveDebtor(d: Debtor, isNew: Boolean) {
        val i = debtors.indexOfFirst { it.id == d.id }
        if (i >= 0) debtors[i] = d else debtors.add(d)
        saveDebtors(); log(if (isNew) "เพิ่มลูกหนี้ ${d.id}" else "แก้ข้อมูลลูกหนี้ ${d.id}")
    }

    /** ลบลูกหนี้ได้เฉพาะที่ไม่มีสัญญา (กันข้อมูลการเงินหาย) */
    fun deleteDebtor(id: String): Boolean {
        if (loans.any { it.debtorId == id }) return false
        val d = debtor(id) ?: return false
        debtors.remove(d); saveDebtors(); log("ลบลูกหนี้ $id")
        if (d.photo.isNotBlank()) Storage.deleteMedia(d.photo)
        return true
    }

    fun addLoan(l: Loan) { loans.add(l); saveLoans(); log("สร้างสัญญา ${l.id} ของลูกหนี้ ${l.debtorId}") }

    /** แก้สัญญา: ถ้ารับเงินไปแล้ว แก้ได้เฉพาะหมายเหตุ (กันยอดที่รับแล้วเพี้ยน) */
    fun updateLoan(l: Loan): Boolean {
        val i = loans.indexOfFirst { it.id == l.id }; if (i < 0) return false
        val old = loans[i]
        val moneyChanged = old.copy(note = l.note) != l
        if (moneyChanged && (old.isClosed || Calc.hasLivePayments(old, payments))) return false
        loans[i] = l; saveLoans(); log("แก้สัญญา ${l.id}" + if (moneyChanged) "" else " (หมายเหตุ)"); return true
    }

    /** ยกเลิกสัญญาที่บันทึกผิด ทำได้เมื่อยังไม่มีการรับเงิน เงินที่ปล่อยกลับเข้ากระเป๋าเดิม */
    fun voidLoan(id: String): Boolean {
        val l = loan(id) ?: return false
        if (Calc.hasLivePayments(l, payments)) return false
        loans.remove(l); voidedLoans.add(l.copy(voided = true)); saveLoans(); log("ยกเลิกสัญญา $id"); return true
    }

    const val CLOSE_TAG = "ปิดสัญญา"

    /** ปิดสัญญา: รับเงิน amount แบ่งลงงวดที่ค้างแล้วเงินต้น ยอดที่เหลือ (ถ้ามี) ถือว่ายกให้  คืนค่า id ใบเสร็จใบสุดท้าย */
    fun closeLoan(l: Loan, day: Long, mode: Int, amount: BigDecimal, channel: String, wallet: String, note: String): String? {
        val at = LocalDate.ofEpochDay(day).atTime(java.time.LocalTime.now()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val n = CLOSE_TAG + if (note.isBlank()) "" else " · " + note.trim()
        val saved = Calc.closePlan(l, payments.toList(), day, amount).map { p ->
            Payment(id(), l.id, p.instNo, p.amount, Calc.ZERO, at, channel, n, App.prefs.ownerName.value, nextReceiptNo(day), principalPay = p.principalPay, wallet = wallet)
                .also { payments.add(it) }
        }
        val i = loans.indexOfFirst { it.id == l.id }
        if (i >= 0) loans[i] = loans[i].copy(closedDay = day, closeMode = mode, closeNote = note.trim())
        savePayments(); saveLoans(); log("ปิดสัญญา ${l.id}" + if (mode == 1) " (ลดยอด/ยกหนี้)" else "")
        return saved.lastOrNull()?.id
    }

    /** เปิดสัญญาที่ปิดผิดกลับมา: ยกเลิกใบเสร็จที่ออกตอนปิด */
    fun reopenLoan(id: String) {
        val i = loans.indexOfFirst { it.id == id }; if (i < 0) return
        for (k in payments.indices) { val p = payments[k]; if (p.loanId == id && !p.voided && p.note.startsWith(CLOSE_TAG)) payments[k] = p.copy(voided = true) }
        loans[i] = loans[i].copy(closedDay = -1L, closeMode = 0, closeNote = "")
        savePayments(); saveLoans(); log("เปิดสัญญาอีกครั้ง $id")
    }

    fun nextReceiptNo(day: Long = LocalDate.now().toEpochDay()): String {
        val year = LocalDate.ofEpochDay(day).year + 543
        val n = payments.count { it.receiptNo.startsWith("RC-$year-") } + 1
        return "RC-$year-" + n.toString().padStart(4, '0')
    }

    fun addPayment(p: Payment) { payments.add(p); savePayments(); log((if (p.principalPay) "คืนต้น ${p.receiptNo} สัญญา ${p.loanId}" else "รับเงิน ${p.receiptNo} สัญญา ${p.loanId} งวด ${p.instNo}") + if (Calc.dayOf(p.at) < Calc.today()) " (ย้อนหลัง)" else "") }

    fun voidPayment(id: String) {
        val i = payments.indexOfFirst { it.id == id }; if (i < 0) return
        payments[i] = payments[i].copy(voided = true); savePayments(); log("ยกเลิกรายการรับเงิน ${payments[i].receiptNo}")
    }

    fun saveCollateral(c: Collateral, isNew: Boolean) {
        val i = collaterals.indexOfFirst { it.id == c.id }
        if (i >= 0) collaterals[i] = c else collaterals.add(c)
        saveCollaterals(); log(if (isNew) "เพิ่มหลักประกัน ${c.id}" else "แก้หลักประกัน ${c.id}")
    }

    fun addContact(c: ContactLog) { contacts.add(c); saveContacts(); log("บันทึกการติดต่อลูกหนี้ ${c.debtorId}") }

    fun summaryOf(loan: Loan) = Calc.summary(loan, payments)

    /** ภาพรวมรายลูกหนี้ */
    class DebtorView(val debtor: Debtor, val sums: List<Calc.LoanSummary>) {
        val outstanding: BigDecimal get() = sums.fold(Calc.ZERO) { a, s -> a + s.outstanding }
        val overdue: BigDecimal get() = sums.fold(Calc.ZERO) { a, s -> a + s.overdueAmount }
        val dueToday: BigDecimal get() = sums.fold(Calc.ZERO) { a, s -> a + s.dueTodayAmount }
        val maxDays: Int get() = sums.maxOfOrNull { it.maxDaysOverdue } ?: 0
        val risk: Int get() = Calc.risk(maxDays)
        val nextDue: Long? get() = sums.mapNotNull { it.nextUnpaid?.inst?.due }.minOrNull()
        val hasLoans: Boolean get() = sums.isNotEmpty()
        val allPaid: Boolean get() = sums.isNotEmpty() && sums.all { it.closed }
        val profit: BigDecimal get() = sums.fold(Calc.ZERO) { a, s -> a + Calc.profitOfLoan(s.loan, payments.toList()) }
    }

    /** แถวรายงานรายคน */
    class DebtorRow(val debtor: Debtor, val principal: BigDecimal, val rate: String, val paidInst: Int, val totalInst: Int, val overdueInst: Int,
                    val outstanding: BigDecimal, val maxDays: Int, val allPaid: Boolean, val dueToday: Boolean)

    fun debtorRows(): List<DebtorRow> = views().filter { it.hasLoans }.map { v ->
        val loansV = v.sums.map { it.loan }
        val rates = loansV.map { Calc.monthlyRate(it.ratePct, it.freq) }
        val lo = rates.minOrNull() ?: BigDecimal.ZERO; val hi = rates.maxOrNull() ?: BigDecimal.ZERO
        val rate = (if (lo.compareTo(hi) == 0) lo.toPlainString() else lo.toPlainString() + "-" + hi.toPlainString()) + "%"
        val sts = v.sums.flatMap { it.states }
        DebtorRow(v.debtor, loansV.fold(Calc.ZERO) { a, l -> a + Calc.r2(l.principal) }, rate, sts.count { it.isPaid }, sts.size,
            sts.count { it.kind == 3 }, v.outstanding, v.maxDays, v.allPaid, v.dueToday.signum() > 0)
    }.sortedByDescending { it.outstanding }


    // ---------------------------------------------------------------- ข้อมูลสมมุติ (รหัสขึ้นต้น demo-)
    fun hasDemo(): Boolean = debtors.any { it.id.startsWith("demo-") }

    fun addDemo(d: List<Debtor>, l: List<Loan>, p: List<Payment>, c: List<Collateral>, cap: List<CapitalEntry>) {
        debtors.addAll(d); loans.addAll(l); payments.addAll(p); collaterals.addAll(c); capital.addAll(cap)
        saveDebtors(); saveLoans(); savePayments(); saveCollaterals(); saveCapital(); log("ใส่ข้อมูลสมมุติเพื่อทดลอง")
    }

    /** ลบเฉพาะรายการรหัส demo- ไม่แตะข้อมูลจริง */
    fun removeDemo() {
        debtors.removeAll { it.id.startsWith("demo-") }
        loans.removeAll { it.id.startsWith("demo-") }; voidedLoans.removeAll { it.id.startsWith("demo-") }
        payments.removeAll { it.id.startsWith("demo-") }
        collaterals.removeAll { it.id.startsWith("demo-") }
        capital.removeAll { it.id.startsWith("demo-") }
        contacts.removeAll { it.id.startsWith("demo-") }
        expenses.removeAll { it.id.startsWith("demo-") }; saveExpenses()
        saveDebtors(); saveLoans(); savePayments(); saveCollaterals(); saveContacts(); saveCapital(); log("ลบข้อมูลสมมุติ")
    }

    fun view(d: Debtor): DebtorView = DebtorView(d, loansOf(d.id).map { summaryOf(it) })
    fun views(): List<DebtorView> = debtors.map { view(it) }
}
