package com.meloan.app

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * ที่เก็บข้อมูลในเครื่อง: ไฟล์ JSON ใน files/data/ บันทึกผ่าน SafeWrite เท่านั้น (ไฟล์ชั่วคราว .tmp แล้ว rename, สำรอง .bak)
 * ข้อมูลเก็บในเครื่องและซิงค์ขึ้นระบบออนไลน์ผ่าน Sync (รุ่น 3.0)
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
    /** ถังขยะ: ลูกหนี้/หมวดที่ถูกลบ เก็บไว้ตลอด กู้คืนได้ */
    val trash = mutableStateListOf<TrashItem>()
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
        SafeWrite.read(File(dir, "trash.json")) { Json.parse(it, Json::trashOf) }?.let { trash.addAll(it) }
        Storage.sweepTemp(ctx)
    }

    fun dataDir(): File = dir

    private fun <T> androidx.compose.runtime.snapshots.SnapshotStateList<T>.replaceWith(x: List<T>) { if (toList() != x) { clear(); addAll(x) } }

    /** ใส่ข้อมูลที่ได้จากระบบออนไลน์ (Sync เรียก) แล้วเขียนไฟล์ในเครื่อง ไม่ส่งกลับขึ้นระบบ */
    @Suppress("UNCHECKED_CAST")
    fun setLocal(col: String, items: List<Any?>) {
        when (col) {
            "debtors" -> { debtors.replaceWith(items as List<Debtor>); saveDebtors() }
            "loans" -> { val l = items as List<Loan>; loans.replaceWith(l.filter { !it.voided }); voidedLoans.replaceWith(l.filter { it.voided }); saveLoans() }
            "payments" -> { payments.replaceWith(items as List<Payment>); savePayments() }
            "collaterals" -> { collaterals.replaceWith(items as List<Collateral>); saveCollaterals() }
            "contacts" -> { contacts.replaceWith(items as List<ContactLog>); saveContacts() }
            "capital" -> { capital.replaceWith(items as List<CapitalEntry>); saveCapital() }
            "wallets" -> { val w = items as List<Wallet>; wallets.replaceWith(w.ifEmpty { listOf(Wallet(MAIN_WALLET, "เงินสด", 0, "", "", 0L)) }); saveWallets() }
            "transfers" -> { transfers.replaceWith(items as List<Transfer>); saveTransfers() }
            "expenses" -> { expenses.replaceWith(items as List<Expense>); saveExpenses() }
            "cats" -> { expenseCats.replaceWith((items as List<String>).ifEmpty { DEFAULT_CATS }); saveCats() }
            "audit" -> { audit.replaceWith(items as List<AuditEntry>); saveAudit() }
            "trash" -> { trash.replaceWith(items as List<TrashItem>); saveTrash() }
        }
    }

    private fun saveDebtors() { val c = debtors.toList(); SafeWrite.later(File(dir, "debtors.json"), true) { Json.arr(c, Json::debtor) }; Sync.changed("debtors") }
    private fun saveLoans() { val c = loans.toList() + voidedLoans.toList(); SafeWrite.later(File(dir, "loans.json"), true) { Json.arr(c, Json::loan) }; Sync.changed("loans") }
    private fun savePayments() { val c = payments.toList(); SafeWrite.later(File(dir, "payments.json"), true) { Json.arr(c, Json::payment) }; Sync.changed("payments") }
    private fun saveCollaterals() { val c = collaterals.toList(); SafeWrite.later(File(dir, "collaterals.json"), true) { Json.arr(c, Json::collateral) }; Sync.changed("collaterals") }
    private fun saveContacts() { val c = contacts.toList(); SafeWrite.later(File(dir, "contacts.json"), true) { Json.arr(c, Json::contact) }; Sync.changed("contacts") }
    private fun saveCapital() { val c = capital.toList(); SafeWrite.later(File(dir, "capital.json"), true) { Json.arr(c, Json::capital) }; Sync.changed("capital") }
    /** amount เป็นบวก = ใส่เพิ่ม, ลบ = ถอนออก */
    fun addCapital(amount: java.math.BigDecimal, note: String, kind: Int = 0, at: Long = System.currentTimeMillis(), wallet: String = "") {
        val c = CapitalEntry(id(), at, amount, note, kind, wallet)
        capital.add(c)
        saveCapital(); log("cap", "add", if (kind == 1) "ถอนกำไร" else if (amount.signum() >= 0) "ใส่เงินทุนเพิ่ม" else "ถอนเงินทุนออก",
            listOf(AuditDetail("ยอด", m(amount.abs())), AuditDetail("กระเป๋า", wName(wallet))) + noteD(note) + backD(at), c.id)
    }
    const val MAIN_WALLET = "w-cash"
    private fun saveWallets() { val c = wallets.toList(); SafeWrite.later(File(dir, "wallets.json"), true) { Json.arr(c, Json::wallet) }; Sync.changed("wallets") }
    private fun saveTransfers() { val c = transfers.toList(); SafeWrite.later(File(dir, "transfers.json"), true) { Json.arr(c, Json::transfer) }; Sync.changed("transfers") }
    fun wallet(id: String): Wallet? = wallets.firstOrNull { it.id == Calc.walletKey(wallets, id) }
    fun walletName(id: String): String = wallet(id)?.name ?: ""
    fun walletBalances(): Map<String, java.math.BigDecimal> =
        Calc.walletBalances(wallets.toList(), Calc.ledger(loans.toList(), payments.toList(), capital.toList(), expenses.toList()), transfers.toList())
    /** เพิ่มกระเป๋าใหม่ ถ้า opening > 0 จะโอนจากกระเป๋า from มาไว้ที่กระเป๋านี้ */
    fun addWallet(w: Wallet, opening: java.math.BigDecimal, from: String) {
        wallets.add(w); saveWallets(); log("wallet", "add", "เพิ่มกระเป๋า · ${w.name}", listOf(AuditDetail("ยอดตั้งต้น", m(opening))), w.id)
        if (opening.signum() > 0) addTransfer(Transfer(id(), System.currentTimeMillis(), from, w.id, opening, "ยอดตั้งต้น"))
    }
    fun updateWallet(w: Wallet) {
        val i = wallets.indexOfFirst { it.id == w.id }; if (i < 0) return
        val o = wallets[i]; wallets[i] = w; saveWallets()
        log("wallet", "edit", "แก้กระเป๋า · ${w.name}", Audit.diff(Triple("ชื่อ", o.name, w.name), Triple("ประเภท", wType(o.type), wType(w.type)),
            Triple("ธนาคาร", o.bank, w.bank), Triple("เลขบัญชี", o.accNo, w.accNo)), w.id)
    }
    private fun wType(t: Int) = when (t) { 1 -> "บัญชีธนาคาร"; 2 -> "อื่นๆ"; else -> "เงินสด" }
    fun addTransfer(x: Transfer) {
        transfers.add(x); saveTransfers()
        log("wallet", "add", "โอน · ${wName(x.from)} → ${wName(x.to)}", listOf(AuditDetail("ยอด", m(x.amount))) + noteD(x.note) + backD(x.at), x.id)
    }
    fun voidTransfer(id: String, reason: String = "") {
        val i = transfers.indexOfFirst { it.id == id }; if (i < 0) return
        val x = transfers[i]; transfers[i] = x.copy(voided = true, voidBy = who(), voidAt = System.currentTimeMillis(), voidReason = reason.trim()); saveTransfers()
        log("wallet", "void", "ยกเลิกการโอน · ${wName(x.from)} → ${wName(x.to)}", listOf(AuditDetail("ยอด", m(x.amount)), AuditDetail("วันที่โอน", Fmt.dateTime(x.at))) + reasonD(reason), id)
    }
    private fun saveExpenses() { val c = expenses.toList(); SafeWrite.later(File(dir, "expenses.json"), true) { Json.arr(c, Json::expense) }; Sync.changed("expenses") }
    private fun saveCats() { val c = expenseCats.toList(); SafeWrite.later(File(dir, "expense_cats.json"), true) { org.json.JSONArray(c).toString() }; Sync.changed("cats") }

    fun addExpense(e: Expense) {
        expenses.add(e); saveExpenses()
        log("exp", "add", "รายจ่าย · ${e.cat}", listOf(AuditDetail("ยอด", m(e.amount)), AuditDetail("กระเป๋า", wName(e.wallet)),
            AuditDetail("หักจาก", if (e.from == 1) "เงินทุน" else "กำไร")) + noteD(e.note) + backD(e.at), e.id)
    }
    fun voidExpense(id: String, reason: String = "") {
        val i = expenses.indexOfFirst { it.id == id }; if (i < 0) return
        val e = expenses[i]; expenses[i] = e.copy(voided = true, voidBy = who(), voidAt = System.currentTimeMillis(), voidReason = reason.trim()); saveExpenses()
        log("exp", "void", "ยกเลิกรายจ่าย · ${e.cat}", listOf(AuditDetail("ยอด", m(e.amount)), AuditDetail("วันที่จ่าย", Fmt.dateTime(e.at))) + noteD(e.note) + reasonD(reason), id)
    }
    /** เพิ่มหมวดใหม่ (ไม่ซ้ำ) คืนค่าชื่อหมวดที่ใช้ */
    fun addExpenseCat(name: String): String? {
        val n = name.trim().take(30); if (n.isEmpty()) return null
        expenseCats.firstOrNull { it.equals(n, true) }?.let { return it }
        val other = expenseCats.indexOf("อื่นๆ")
        if (other >= 0) expenseCats.add(other, n) else expenseCats.add(n)
        saveCats(); log("exp", "add", "เพิ่มหมวดรายจ่าย · $n"); return n
    }
    /** ลบหมวด: ย้ายไปถังขยะ (กู้คืนได้) */
    fun removeExpenseCat(name: String) {
        if (name == "อื่นๆ" || !expenseCats.remove(name)) return
        saveCats()
        val used = expenses.count { it.cat == name }
        val tr = TrashItem(id(), "cat", System.currentTimeMillis(), who(), "หมวดรายจ่าย · $name", "ใช้ในรายจ่าย $used รายการ", name)
        trash.add(tr); saveTrash()
        log("exp", "del", "ลบหมวดรายจ่าย · $name", listOf(AuditDetail("สถานะ", "อยู่ในถังขยะ กู้คืนได้")), tr.id)
    }

    private fun saveAudit() { val c = audit.toList(); SafeWrite.later(File(dir, "audit.json"), true) { Json.arr(c, Json::audit) }; Sync.changed("audit") }
    private fun saveTrash() { val c = trash.toList(); SafeWrite.later(File(dir, "trash.json"), true) { Json.arr(c, Json::trash) }; Sync.changed("trash") }

    /** ประวัติการแก้ไข: เก็บทุกรายการไม่จำกัด ไม่มีปุ่มลบ  ห้ามใส่เลขบัตรเต็ม */
    fun log(cat: String, act: String, title: String, details: List<AuditDetail> = emptyList(), ref: String = "") {
        audit.add(AuditEntry(System.currentTimeMillis(), who(), title, cat, act, details, ref))
        saveAudit()
    }
    /** บันทึกการเปลี่ยนตั้งค่า (เรียกจากหน้าตั้งค่า) */
    fun logSetting(title: String, details: List<AuditDetail> = emptyList()) { if (details.isNotEmpty()) log("set", "edit", title, details) }

    private fun who() = App.prefs.ownerName.value
    private fun m(b: BigDecimal) = "฿ " + Fmt.money(Calc.r2(b))
    private fun wName(id: String) = walletName(id).ifEmpty { "-" }
    private fun dName(debtorId: String) = debtor(debtorId)?.name?.let { shortName(it) } ?: trashName(debtorId) ?: "-"
    private fun trashName(debtorId: String): String? = trash.firstOrNull { it.kind == "debtor" && it.data.contains("\"$debtorId\"") }?.title?.substringAfter("· ")
    private fun anyLoan(id: String): Loan? = loans.firstOrNull { it.id == id } ?: voidedLoans.firstOrNull { it.id == id }
    private fun lName(loanId: String) = anyLoan(loanId)?.let { dName(it.debtorId) } ?: "-"
    private fun noteD(n: String) = if (n.isBlank()) emptyList() else listOf(AuditDetail("หมายเหตุ", n.trim()))
    private fun reasonD(r: String) = listOf(AuditDetail("เหตุผล", r.trim().ifEmpty { "-" }))
    private fun backD(at: Long) = if (Calc.dayOf(at) < Calc.today()) listOf(AuditDetail("ลงวันที่ย้อนหลัง", Fmt.dateTime(at))) else emptyList()
    private fun yn(b: Boolean) = if (b) "ใช่" else "ไม่"
    private fun rateTxt(l: Loan) = l.ratePct.stripTrailingZeros().toPlainString() + "% " + Fmt.perPeriod(l.freq)
    private fun loanFields(l: Loan) = listOf(
        "เงินต้น" to m(l.principal), "ดอกเบี้ย" to rateTxt(l), "รูปแบบ" to Fmt.methodOf(l),
        "จำนวนงวด" to (if (l.openEnded) "ไม่กำหนด" else "${l.periods}"), "วันเริ่ม" to Fmt.date(l.startDay),
        "ค่าธรรมเนียม" to m(l.fee), "ค่าปรับ" to (l.penaltyPct.stripTrailingZeros().toPlainString() + "%"),
        "หักดอกงวดแรก" to yn(l.upfront), "กระเป๋า" to wName(l.wallet), "หมายเหตุ" to l.note)
    private fun debtorFields(d: Debtor) = listOf("ชื่อ" to d.name, "เบอร์โทร" to d.phone, "ที่อยู่" to d.address, "เลขบัตร" to maskId(d.idCard),
        "อาชีพ" to d.job, "รายได้" to d.income, "ผู้ติดต่อฉุกเฉิน" to d.emergency, "หมายเหตุ" to d.note, "รูป" to (if (d.photo.isBlank()) "ไม่มี" else "มีรูป (" + d.photo.takeLast(6) + ")"))
    private fun collFields(c: Collateral) = listOf("ประเภท" to Fmt.collType(c.type), "รายละเอียด" to c.desc, "เลขทะเบียน" to c.regNo, "มูลค่า" to m(c.value),
        "สถานะ" to Fmt.collStatus(c.status), "สัญญา" to (anyLoan(c.loanId)?.let { "สัญญาที่ ${loanNo(it)}" } ?: "ไม่ระบุ"), "รูป" to "${c.photos.size} รูป")
    private fun diffOf(a: List<Pair<String, String>>, b: List<Pair<String, String>>) = Audit.diff(*a.zip(b).map { (x, y) -> Triple(x.first, x.second, y.second) }.toTypedArray())

    // ---------------------------------------------------------------- ถังขยะ
    /** รูปของลูกหนี้ในถังขยะ (ห้ามนับเป็นไฟล์ที่ไม่ได้ใช้) */
    fun trashPhotos(): List<String> = trash.filter { it.kind == "debtor" }.mapNotNull { runCatching { Json.debtorOf(org.json.JSONObject(it.data)).photo }.getOrNull() }.filter { it.isNotBlank() }

    /** กู้คืนรายการจากถังขยะ  คืนค่า false ถ้ากู้ไม่ได้ (เช่น มีชื่อซ้ำอยู่แล้ว) */
    fun restore(itemId: String): Boolean {
        val x = trash.firstOrNull { it.id == itemId } ?: return false
        when (x.kind) {
            "debtor" -> {
                val d = runCatching { Json.debtorOf(org.json.JSONObject(x.data)) }.getOrNull() ?: return false
                if (debtors.none { it.id == d.id }) { debtors.add(d); saveDebtors() }
                trash.remove(x); saveTrash(); log("debtor", "restore", "กู้คืนลูกหนี้ · ${shortName(d.name)}", listOf(AuditDetail("ลบเมื่อ", Fmt.dateTime(x.at) + " โดย " + x.who)), d.id)
            }
            "cat" -> {
                if (expenseCats.none { it.equals(x.data, true) }) { val other = expenseCats.indexOf("อื่นๆ"); if (other >= 0) expenseCats.add(other, x.data) else expenseCats.add(x.data); saveCats() }
                trash.remove(x); saveTrash(); log("exp", "restore", "กู้คืนหมวดรายจ่าย · ${x.data}", listOf(AuditDetail("ลบเมื่อ", Fmt.dateTime(x.at) + " โดย " + x.who)), x.id)
            }
            else -> return false
        }
        return true
    }

    fun debtor(id: String): Debtor? = debtors.firstOrNull { it.id == id }
    fun loan(id: String): Loan? = loans.firstOrNull { it.id == id }
    fun loansOf(debtorId: String): List<Loan> = loans.filter { it.debtorId == debtorId }

    fun saveDebtor(d: Debtor, isNew: Boolean) {
        val i = debtors.indexOfFirst { it.id == d.id }
        val old = if (i >= 0) debtors[i] else null
        if (i >= 0) debtors[i] = d else debtors.add(d)
        saveDebtors()
        if (isNew || i < 0) log("debtor", "add", "เพิ่มลูกหนี้ · ${shortName(d.name)}", if (d.phone.isBlank()) emptyList() else listOf(AuditDetail("เบอร์โทร", d.phone)), d.id)
        else { val ch = diffOf(debtorFields(old!!), debtorFields(d)); if (ch.isNotEmpty()) log("debtor", "edit", "แก้ข้อมูลลูกหนี้ · ${shortName(d.name)}", ch, d.id) }
    }

    /** ลบลูกหนี้ได้เฉพาะที่ไม่มีสัญญา (กันข้อมูลการเงินหาย)  ย้ายไปถังขยะ เก็บไว้ตลอด กู้คืนได้ รูปไม่ถูกลบ */
    fun deleteDebtor(id: String): Boolean {
        if (loans.any { it.debtorId == id }) return false
        val d = debtor(id) ?: return false
        val tr = TrashItem(id(), "debtor", System.currentTimeMillis(), who(), "ลูกหนี้ · ${shortName(d.name)}",
            (if (voidedLoans.any { it.debtorId == id }) "มีสัญญาที่ยกเลิกแล้ว" else "ไม่มีสัญญา") + if (d.phone.isBlank()) "" else " · เบอร์ ${d.phone}", Json.debtor(d).toString())
        trash.add(tr); saveTrash()
        debtors.remove(d); saveDebtors()
        log("debtor", "del", "ลบลูกหนี้ · ${shortName(d.name)}", listOf(AuditDetail("สถานะ", "อยู่ในถังขยะ กู้คืนได้")), d.id)
        return true
    }

    fun addLoan(l: Loan) {
        loans.add(l); saveLoans()
        log("loan", "add", "สร้างสัญญา · ${dName(l.debtorId)}", loanFields(l).filter { it.second.isNotBlank() }.map { AuditDetail(it.first, it.second) }, l.id)
    }

    /** แก้สัญญา: ถ้ารับเงินไปแล้ว แก้ได้เฉพาะหมายเหตุ (กันยอดที่รับแล้วเพี้ยน) */
    fun updateLoan(l: Loan): Boolean {
        val i = loans.indexOfFirst { it.id == l.id }; if (i < 0) return false
        val old = loans[i]
        val moneyChanged = old.copy(note = l.note) != l
        if (moneyChanged && (old.isClosed || Calc.hasLivePayments(old, payments))) return false
        loans[i] = l; saveLoans()
        log("loan", "edit", "แก้เงื่อนไขสัญญา · ${dName(l.debtorId)} · สัญญาที่ ${loanNo(l)}", diffOf(loanFields(old), loanFields(l)), l.id); return true
    }

    /** ยกเลิกสัญญาที่บันทึกผิด ทำได้เมื่อยังไม่มีการรับเงิน เงินที่ปล่อยกลับเข้ากระเป๋าเดิม */
    fun voidLoan(id: String, reason: String = ""): Boolean {
        val l = loan(id) ?: return false
        if (Calc.hasLivePayments(l, payments)) return false
        val no = loanNo(l)
        loans.remove(l); voidedLoans.add(l.copy(voided = true, voidBy = who(), voidAt = System.currentTimeMillis(), voidReason = reason.trim())); saveLoans()
        log("loan", "void", "ยกเลิกสัญญา · ${dName(l.debtorId)} · สัญญาที่ $no", listOf(AuditDetail("เงินต้น", m(l.principal)), AuditDetail("วันเริ่ม", Fmt.date(l.startDay))) + reasonD(reason), id); return true
    }

    /** พักชำระ  คืนข้อความผิดพลาด (null = สำเร็จ) */
    fun addPause(loanId: String, from: Int, count: Int, withInterest: Boolean, reason: String): String? {
        val i = loans.indexOfFirst { it.id == loanId }; if (i < 0) return "ไม่พบสัญญา"
        val l = loans[i]
        Calc.pauseError(l, payments, from, count)?.let { return it }
        val before = Calc.schedule(l, payments).firstOrNull { it.no == from + count }?.amount
        val p = LoanPause(id(), from, count, withInterest, reason.trim(), System.currentTimeMillis(), who())
        val nl = l.copy(pauses = l.pauses + p)
        loans[i] = nl; saveLoans()
        val after = Calc.schedule(nl, payments).firstOrNull { it.no == from + count }?.amount
        log("loan", "edit", "พักชำระ · ${dName(l.debtorId)} · สัญญาที่ ${loanNo(l)}", listOf(
            AuditDetail("แบบ", if (withInterest) "พักแบบคิดดอก" else "พักแบบไม่คิดดอก"),
            AuditDetail("งวดที่พัก", if (count == 1) "$from" else "$from-${p.to}"),
            AuditDetail("ช่วง", Fmt.date(Calc.dueDay(l, from)) + " - " + Fmt.date(Calc.dueDay(l, p.to)))) +
            (if (before != null && after != null) listOf(AuditDetail("งวดที่ ${from + count}", m(before), m(after))) else emptyList()) + reasonD(reason), l.id)
        return null
    }

    fun cancelPause(loanId: String, pauseId: String, reason: String): Boolean {
        val i = loans.indexOfFirst { it.id == loanId }; if (i < 0) return false
        val l = loans[i]
        val p = l.pauses.firstOrNull { it.id == pauseId && !it.cancelled } ?: return false
        if (!Calc.canCancelPause(l, payments, p)) return false
        loans[i] = l.copy(pauses = l.pauses.map { if (it.id == pauseId) it.copy(cancelled = true, cancelBy = who(), cancelAt = System.currentTimeMillis()) else it }); saveLoans()
        log("loan", "edit", "ยกเลิกการพักชำระ · ${dName(l.debtorId)} · สัญญาที่ ${loanNo(l)}", listOf(
            AuditDetail("แบบ", if (p.withInterest) "พักแบบคิดดอก" else "พักแบบไม่คิดดอก"),
            AuditDetail("งวดที่พัก", if (p.count == 1) "${p.from}" else "${p.from}-${p.to}"),
            AuditDetail("พักเมื่อ", Fmt.dateTime(p.at) + " โดย " + p.by)) + reasonD(reason), l.id)
        return true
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
        savePayments(); saveLoans()
        log("loan", "edit", "ปิดสัญญา · ${dName(l.debtorId)} · สัญญาที่ ${loanNo(l)}", listOf(AuditDetail("วิธีปิด", if (mode == 1) "ลดยอด / ยกหนี้" else "รับเงินปิดครบ"),
            AuditDetail("วันที่ปิด", Fmt.date(day)), AuditDetail("รับเงิน", m(amount)), AuditDetail("ใบเสร็จ", saved.joinToString(", ") { it.receiptNo }.ifEmpty { "-" }),
            AuditDetail("กระเป๋า", wName(wallet))) + noteD(note), l.id)
        return saved.lastOrNull()?.id
    }

    /** เปิดสัญญาที่ปิดผิดกลับมา: ยกเลิกใบเสร็จที่ออกตอนปิด */
    fun reopenLoan(id: String) {
        val i = loans.indexOfFirst { it.id == id }; if (i < 0) return
        val now = System.currentTimeMillis(); val voidedNos = ArrayList<String>()
        for (k in payments.indices) { val p = payments[k]; if (p.loanId == id && !p.voided && p.note.startsWith(CLOSE_TAG)) { payments[k] = p.copy(voided = true, voidBy = who(), voidAt = now, voidReason = "เปิดสัญญาอีกครั้ง"); voidedNos.add(p.receiptNo) } }
        val old = loans[i]
        loans[i] = old.copy(closedDay = -1L, closeMode = 0, closeNote = "")
        savePayments(); saveLoans()
        log("loan", "edit", "เปิดสัญญาอีกครั้ง · ${dName(old.debtorId)} · สัญญาที่ ${loanNo(old)}", listOf(AuditDetail("เคยปิดเมื่อ", Fmt.date(old.closedDay)),
            AuditDetail("ใบเสร็จที่ยกเลิก", voidedNos.joinToString(", ").ifEmpty { "-" })), id)
    }

    fun nextReceiptNo(day: Long = LocalDate.now().toEpochDay()): String = Codec.nextReceipt(payments.map { it.receiptNo }, LocalDate.ofEpochDay(day).year + 543)

    fun addPayment(p: Payment) {
        payments.add(p); savePayments()
        log("pay", "add", if (p.principalPay) "คืนต้น · ${lName(p.loanId)}" else "รับเงิน · ${lName(p.loanId)} · งวด ${Fmt.inst(p.instNo)}",
            listOf(AuditDetail("ยอด", m(p.amount))) + (if (p.penaltyPart.signum() > 0) listOf(AuditDetail("ค่าปรับ", m(p.penaltyPart))) else emptyList()) +
                listOf(AuditDetail("ใบเสร็จ", p.receiptNo), AuditDetail("กระเป๋า", wName(p.wallet)), AuditDetail("ช่องทาง", p.channel.ifBlank { "-" })) + noteD(p.note) + backD(p.at), p.id)
    }

    fun voidPayment(id: String, reason: String = "") {
        val i = payments.indexOfFirst { it.id == id }; if (i < 0) return
        val p = payments[i]
        payments[i] = p.copy(voided = true, voidBy = who(), voidAt = System.currentTimeMillis(), voidReason = reason.trim()); savePayments()
        log("pay", "void", "ยกเลิกใบเสร็จ ${p.receiptNo} · ${lName(p.loanId)}", listOf(AuditDetail("ยอด", m(p.amount + p.penaltyPart)), AuditDetail("วันที่รับ", Fmt.dateTime(p.at)),
            AuditDetail("ผู้รับเงินเดิม", p.by.ifBlank { "-" })) + reasonD(reason), id)
    }

    fun saveCollateral(c: Collateral, isNew: Boolean) {
        val i = collaterals.indexOfFirst { it.id == c.id }
        val old = if (i >= 0) collaterals[i] else null
        if (i >= 0) collaterals[i] = c else collaterals.add(c)
        saveCollaterals()
        val title = " · ${dName(c.debtorId)} · ${Fmt.collType(c.type)}"
        if (old == null) log("coll", "add", "เพิ่มหลักประกัน$title", collFields(c).filter { it.second.isNotBlank() }.map { AuditDetail(it.first, it.second) }, c.id)
        else { val ch = diffOf(collFields(old), collFields(c)); if (ch.isNotEmpty()) log("coll", "edit", "แก้หลักประกัน$title", ch, c.id) }
    }

    fun addContact(c: ContactLog) { contacts.add(c); saveContacts(); log("debtor", "add", "บันทึกการติดต่อ · ${dName(c.debtorId)}", listOf(AuditDetail("ช่องทาง", c.kind)) + noteD(c.note), c.id) }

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
        saveDebtors(); saveLoans(); savePayments(); saveCollaterals(); saveCapital(); log("set", "add", "ใส่ข้อมูลสมมุติเพื่อทดลอง")
    }

    /** นำเข้าข้อมูลชุดใหญ่ (จากไฟล์ Excel) ครั้งเดียว */
    fun importBulk(d: List<Debtor>, l: List<Loan>, p: List<Payment>, cap: List<CapitalEntry>) {
        debtors.addAll(d); loans.addAll(l); payments.addAll(p); capital.addAll(cap)
        saveDebtors(); saveLoans(); savePayments(); saveCapital()
        log("set", "add", "นำเข้าข้อมูลจากไฟล์ Excel", listOf(AuditDetail("ลูกหนี้", "${d.size}"), AuditDetail("สัญญา", "${l.size}"), AuditDetail("ใบเสร็จ", "${p.size}"), AuditDetail("เงินทุน", "฿ " + Fmt.money(cap.fold(BigDecimal.ZERO) { a, c -> a + c.amount }))))
    }

    /** นำเข้ารายจ่ายหลายรายการ (เพิ่มหมวดที่ยังไม่มีให้ด้วย) บันทึกประวัติรายการเดียว */
    fun importExpenses(list: List<Expense>) {
        if (list.isEmpty()) return
        var catAdded = false
        list.map { it.cat }.distinct().forEach { c ->
            if (expenseCats.none { it.equals(c, true) }) { val other = expenseCats.indexOf("อื่นๆ"); if (other >= 0) expenseCats.add(other, c) else expenseCats.add(c); catAdded = true }
        }
        if (catAdded) saveCats()
        expenses.addAll(list); saveExpenses()
        log("exp", "add", "นำเข้ารายจ่าย ก.ย. 2569 จากไฟล์ Excel", listOf(AuditDetail("จำนวน", "${list.size} รายการ"),
            AuditDetail("ยอดรวม", m(list.fold(BigDecimal.ZERO) { a, e -> a + e.amount })), AuditDetail("วันที่", "1 ก.ย. 2569"), AuditDetail("หักจาก", "กำไร")))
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
        saveDebtors(); saveLoans(); savePayments(); saveCollaterals(); saveContacts(); saveCapital(); log("set", "del", "ลบข้อมูลสมมุติ")
    }

    fun view(d: Debtor): DebtorView = DebtorView(d, loansOf(d.id).map { summaryOf(it) })
    fun views(): List<DebtorView> = debtors.map { view(it) }
}
