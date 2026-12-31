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
    fun loanFields(l: Loan) = listOf(
        "เงินต้น" to m(l.principal), "ดอกเบี้ย" to rateTxt(l), "รูปแบบ" to Fmt.methodOf(l),
        "จำนวนงวด" to (if (l.openEnded) "ไม่กำหนด" else "${l.periods}"), "วันเริ่ม" to Fmt.date(l.startDay),
        "ค่าธรรมเนียม" to m(l.fee), "ค่าปรับ" to (l.penaltyPct.stripTrailingZeros().toPlainString() + "%"),
        "หักดอกงวดแรก" to yn(l.upfront), "กระเป๋า" to wName(l.wallet), "หมายเหตุ" to l.note)
    private fun debtorFields(d: Debtor) = listOf("ชื่อ" to d.name, "เบอร์โทร" to d.phone, "ที่อยู่" to d.address, "เลขบัตร" to maskId(d.idCard),
        "อาชีพ" to d.job, "รายได้" to d.income, "ผู้ติดต่อฉุกเฉิน" to d.emergency, "หมายเหตุ" to d.note, "รูป" to (if (d.photo.isBlank()) "ไม่มี" else "มีรูป (" + d.photo.takeLast(6) + ")"))
    private fun collFields(c: Collateral) = listOf("ประเภท" to Fmt.collType(c.type), "รายละเอียด" to c.desc, "เลขทะเบียน" to c.regNo, "มูลค่า" to m(c.value),
        "สถานะ" to Fmt.collStatus(c.status), "สัญญา" to (anyLoan(c.loanId)?.let { "สัญญาที่ ${loanNo(it)}" } ?: "ไม่ระบุ"), "รูป" to "${c.photos.size} รูป")
    fun diffOf(a: List<Pair<String, String>>, b: List<Pair<String, String>>) = Audit.diff(*a.zip(b).map { (x, y) -> Triple(x.first, x.second, y.second) }.toTypedArray())

    // ---------------------------------------------------------------- ถังขยะ
    /** รูปของลูกหนี้ในถังขยะ (ห้ามนับเป็นไฟล์ที่ไม่ได้ใช้) */
    fun trashPhotos(): List<String> = trash.flatMap { x ->
        runCatching {
            val o = org.json.JSONObject(x.data)
            when (x.kind) {
                "debtor" -> listOf(Json.debtorOf(o).photo) + jlist(o, "_colls", Json::collateralOf).flatMap { it.photos }
                "coll" -> Json.collateralOf(o).photos
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }.filter { it.isNotBlank() }

    /** กู้คืนรายการจากถังขยะ  คืนค่า false ถ้ากู้ไม่ได้ (เช่น มีชื่อซ้ำอยู่แล้ว) */
    fun restore(itemId: String): Boolean {
        val x = trash.firstOrNull { it.id == itemId } ?: return false
        when (x.kind) {
            "debtor" -> {
                val d = runCatching { Json.debtorOf(org.json.JSONObject(x.data)) }.getOrNull() ?: return false
                if (debtors.none { it.id == d.id }) { debtors.add(d); saveDebtors() }
                val o = org.json.JSONObject(x.data)
                val ls = jlist(o, "_loans", Json::loanOf).filter { anyLoan(it.id) == null }
                if (ls.isNotEmpty()) { loans.addAll(ls.filter { !it.voided }); voidedLoans.addAll(ls.filter { it.voided }); saveLoans() }
                val ps = jlist(o, "_payments", Json::paymentOf).filter { p -> payments.none { it.id == p.id } }
                if (ps.isNotEmpty()) { payments.addAll(ps); savePayments() }
                val cs = jlist(o, "_colls", Json::collateralOf).filter { c -> collaterals.none { it.id == c.id } }
                if (cs.isNotEmpty()) { collaterals.addAll(cs); saveCollaterals() }
                trash.remove(x); saveTrash(); log("debtor", "restore", "กู้คืนลูกหนี้ · ${shortName(d.name)}", listOf(AuditDetail("ลบเมื่อ", Fmt.dateTime(x.at) + " โดย " + x.who)), d.id)
            }
            "loan" -> {
                val o = runCatching { org.json.JSONObject(x.data) }.getOrNull() ?: return false
                val l = runCatching { Json.loanOf(o) }.getOrNull() ?: return false
                if (debtor(l.debtorId) == null) return false
                if (anyLoan(l.id) == null) { if (l.voided) voidedLoans.add(l) else loans.add(l) }
                val ps = jlist(o, "_payments", Json::paymentOf).filter { p -> payments.none { it.id == p.id } }
                payments.addAll(ps); saveLoans(); savePayments()
                trash.remove(x); saveTrash(); log("loan", "restore", "กู้คืน" + x.title, listOf(AuditDetail("ใบเสร็จ", "${ps.size}"), AuditDetail("ลบเมื่อ", Fmt.dateTime(x.at) + " โดย " + x.who)), l.id)
            }
            "payment", "expense", "capital", "transfer", "coll", "wallet" -> {
                val o = runCatching { org.json.JSONObject(x.data) }.getOrNull() ?: return false
                val ok = runCatching {
                    when (x.kind) {
                        "payment" -> { val p = Json.paymentOf(o); if (anyLoan(p.loanId) == null) false else { if (payments.none { it.id == p.id }) payments.add(p); savePayments(); true } }
                        "expense" -> { val e = Json.expenseOf(o); if (expenses.none { it.id == e.id }) expenses.add(e); saveExpenses(); true }
                        "capital" -> { val c = Json.capitalOf(o); if (capital.none { it.id == c.id }) capital.add(c); saveCapital(); true }
                        "transfer" -> { val tr = Json.transferOf(o); if (transfers.none { it.id == tr.id }) transfers.add(tr); saveTransfers(); true }
                        "coll" -> { val c = Json.collateralOf(o); if (debtor(c.debtorId) == null) false else { if (collaterals.none { it.id == c.id }) collaterals.add(if (c.loanId.isNotEmpty() && anyLoan(c.loanId) == null) c.copy(loanId = "") else c); saveCollaterals(); true } }
                        else -> { val w = Json.walletOf(o); if (wallets.none { it.id == w.id }) wallets.add(w); saveWallets(); true }
                    }
                }.getOrDefault(false)
                if (!ok) return false
                trash.remove(x); saveTrash(); log("set", "restore", "กู้คืน" + x.title, listOf(AuditDetail("ลบเมื่อ", Fmt.dateTime(x.at) + " โดย " + x.who)), x.id)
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

    /** ลบลูกหนี้ (รุ่น 3.4: ลบได้แม้มีสัญญา สัญญา ใบเสร็จ หลักประกันย้ายไปถังขยะด้วยกัน กู้คืนได้ทั้งชุด) */
    fun deleteDebtor(id: String): Boolean {
        val d = debtor(id) ?: return false
        val ls = (loans + voidedLoans).filter { it.debtorId == id }; val ids = ls.map { it.id }.toSet()
        val ps = payments.filter { it.loanId in ids }; val cs = collaterals.filter { it.debtorId == id }
        val data = Json.debtor(d).put("_loans", jarr(ls, Json::loan)).put("_payments", jarr(ps, Json::payment)).put("_colls", jarr(cs, Json::collateral))
        val sub = (if (ls.isEmpty()) "ไม่มีสัญญา" else "สัญญา ${ls.size} · ใบเสร็จ ${ps.size}") + if (d.phone.isBlank()) "" else " · เบอร์ ${d.phone}"
        val tr = TrashItem(id(), "debtor", System.currentTimeMillis(), who(), "ลูกหนี้ · ${shortName(d.name)}", sub, data.toString())
        trash.add(tr); saveTrash()
        loans.removeAll { it.id in ids }; voidedLoans.removeAll { it.id in ids }; payments.removeAll { it.loanId in ids }; collaterals.removeAll { it.debtorId == id }
        debtors.remove(d); saveDebtors(); saveLoans(); savePayments(); saveCollaterals()
        log("debtor", "del", "ลบลูกหนี้ · ${shortName(d.name)}", listOf(AuditDetail("สัญญา", "${ls.size}"), AuditDetail("ใบเสร็จ", "${ps.size}"),
            AuditDetail("หลักประกัน", "${cs.size}"), AuditDetail("สถานะ", "อยู่ในถังขยะ กู้คืนได้")), d.id)
        return true
    }

    private fun <T> jarr(list: List<T>, enc: (T) -> org.json.JSONObject) = org.json.JSONArray().apply { list.forEach { put(enc(it)) } }
    private fun <T> jlist(o: org.json.JSONObject, k: String, dec: (org.json.JSONObject) -> T): List<T> {
        val a = o.optJSONArray(k) ?: return emptyList(); return (0 until a.length()).mapNotNull { runCatching { dec(a.getJSONObject(it)) }.getOrNull() }
    }
    private fun toTrash(kind: String, title: String, sub: String, data: org.json.JSONObject): TrashItem {
        val tr = TrashItem(id(), kind, System.currentTimeMillis(), who(), title, sub, data.toString()); trash.add(tr); saveTrash(); return tr
    }

    fun addLoan(l: Loan) {
        loans.add(l); saveLoans()
        log("loan", "add", "สร้างสัญญา · ${dName(l.debtorId)}", loanFields(l).filter { it.second.isNotBlank() }.map { AuditDetail(it.first, it.second) }, l.id)
    }

    /** แก้สัญญา  force = true (ผู้ดูแล/เจ้าของ): แก้ได้ทุกอย่างแม้รับเงินแล้ว ระบบคำนวณงวดใหม่จากใบเสร็จเดิม
     *  force = false: ถ้ารับเงินไปแล้ว แก้ได้เฉพาะหมายเหตุ */
    fun updateLoan(l: Loan, force: Boolean = false): Boolean {
        val i = loans.indexOfFirst { it.id == l.id }; if (i < 0) return false
        val old = loans[i]
        val moneyChanged = old.copy(note = l.note) != l
        if (!force && moneyChanged && (old.isClosed || Calc.hasLivePayments(old, payments))) return false
        loans[i] = l; saveLoans()
        val ch = diffOf(loanFields(old), loanFields(l))
        val extra = if (moneyChanged && Calc.hasLivePayments(old, payments)) listOf(AuditDetail("หมายเหตุระบบ", "แก้หลังรับเงินแล้ว คำนวณงวดใหม่")) else emptyList()
        if (ch.isNotEmpty()) log("loan", "edit", "แก้สัญญา · ${dName(l.debtorId)} · สัญญาที่ ${loanNo(l)}", ch + extra, l.id); return true
    }

    /** ลบสัญญา (แม้รับเงินแล้ว): สัญญาและใบเสร็จทั้งหมดย้ายไปถังขยะ หลักประกันยังอยู่กับลูกหนี้ (ไม่ระบุสัญญา) */
    fun deleteLoan(id: String): Boolean {
        val l = anyLoan(id) ?: return false
        val no = if (l.voided) 0 else loanNo(l)
        val ps = payments.filter { it.loanId == id }
        toTrash("loan", "สัญญา · ${dName(l.debtorId)}" + (if (no > 0) " · สัญญาที่ $no" else ""), "ต้น ${m(l.principal)} · เริ่ม ${Fmt.date(l.startDay)} · ใบเสร็จ ${ps.size}",
            Json.loan(l).put("_payments", jarr(ps, Json::payment)))
        loans.removeAll { it.id == id }; voidedLoans.removeAll { it.id == id }; payments.removeAll { it.loanId == id }
        var cc = false
        for (k in collaterals.indices) if (collaterals[k].loanId == id) { collaterals[k] = collaterals[k].copy(loanId = ""); cc = true }
        saveLoans(); savePayments(); if (cc) saveCollaterals()
        log("loan", "del", "ลบสัญญา · ${dName(l.debtorId)}" + (if (no > 0) " · สัญญาที่ $no" else ""), listOf(AuditDetail("เงินต้น", m(l.principal)),
            AuditDetail("วันเริ่ม", Fmt.date(l.startDay)), AuditDetail("ใบเสร็จที่ลบด้วย", "${ps.size}"), AuditDetail("สถานะ", "อยู่ในถังขยะ กู้คืนได้")), id)
        return true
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

    fun nextReceiptNo(day: Long = LocalDate.now().toEpochDay()): String = Codec.nextReceipt(payments.map { it.receiptNo }, LocalDate.ofEpochDay(day).year + 543, if (Sync.active && !Sync.online) App.prefs.deviceCode else "")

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

    fun payFields(p: Payment) = listOf("ยอด" to m(p.amount), "ค่าปรับ" to m(p.penaltyPart), "งวดที่" to (if (p.principalPay) "คืนต้น" else Fmt.inst(p.instNo)),
        "วันที่รับ" to Fmt.dateTime(p.at), "ช่องทาง" to p.channel, "กระเป๋า" to wName(p.wallet), "หมายเหตุ" to p.note)
    fun updatePayment(p: Payment): Boolean {
        val i = payments.indexOfFirst { it.id == p.id }; if (i < 0) return false
        val o = payments[i]; payments[i] = p; savePayments()
        val ch = diffOf(payFields(o), payFields(p))
        if (ch.isNotEmpty()) log("pay", "edit", "แก้ใบเสร็จ ${p.receiptNo} · ${lName(p.loanId)}", ch, p.id); return true
    }
    /** ใบเสร็จของการรับเงินครั้งล่าสุดในเครื่องนี้ (ใช้กับปุ่มเลิกทำ ไม่บันทึกลงเครื่อง) */
    val justPaid = mutableStateListOf<String>()
    /** นัดวันจ่าย day = -1 ลบนัด (ไม่กระทบยอดหรือวันครบกำหนด) */
    fun setPromise(loanId: String, day: Long) {
        val i = loans.indexOfFirst { it.id == loanId }; if (i < 0) return
        val old = loans[i]
        loans[i] = old.copy(promiseDay = day, promiseAt = System.currentTimeMillis()); saveLoans()
        fun p(d: Long) = if (d < 0) "ไม่มี" else Fmt.date(d)
        log("loan", "edit", "นัดวันจ่าย · ${dName(old.debtorId)} · สัญญาที่ ${loanNo(old)}", listOf(AuditDetail("วันนัด", p(old.promiseDay), p(day))), loanId)
    }
    /** วันนัดที่ยังใช้อยู่ (null ถ้าไม่มี หรือรับเงินแล้วหลังจากจดนัด) */
    fun promiseOf(l: Loan): Long? = l.promiseDay.takeIf { it >= 0 && payments.none { p -> p.loanId == l.id && !p.voided && p.at > l.promiseAt } }

    // ---------------------------------------------------------------- สำรองข้อมูลเป็นไฟล์
    fun backupText(): String = org.json.JSONObject().put("app", "MeLoan").put("version", BuildConfig.VERSION_NAME).put("at", System.currentTimeMillis())
        .put("debtors", Json.arr(debtors.toList(), Json::debtor)).put("loans", Json.arr(loans.toList() + voidedLoans.toList(), Json::loan))
        .put("payments", Json.arr(payments.toList(), Json::payment)).put("collaterals", Json.arr(collaterals.toList(), Json::collateral))
        .put("capital", Json.arr(capital.toList(), Json::capital)).put("expenses", Json.arr(expenses.toList(), Json::expense))
        .put("wallets", Json.arr(wallets.toList(), Json::wallet)).put("transfers", Json.arr(transfers.toList(), Json::transfer)).toString()

    /** เติมเฉพาะรายการที่ไม่มีในเครื่อง ไม่เขียนทับของเดิม  apply = false นับอย่างเดียว  คืนจำนวนรายการที่ขาด (null = ไฟล์ไม่ถูกต้อง) */
    fun mergeBackup(text: String, apply: Boolean): Int? {
        val o = runCatching { org.json.JSONObject(text) }.getOrNull() ?: return null
        if (o.optString("app") != "MeLoan") return null
        return runCatching {
            val d = Json.parse(o.getString("debtors"), Json::debtorOf).filter { x -> debtors.none { it.id == x.id } }
            val l = Json.parse(o.getString("loans"), Json::loanOf).filter { x -> loans.none { it.id == x.id } && voidedLoans.none { it.id == x.id } }
            val p = Json.parse(o.getString("payments"), Json::paymentOf).filter { x -> payments.none { it.id == x.id } }
            val c = Json.parse(o.getString("collaterals"), Json::collateralOf).filter { x -> collaterals.none { it.id == x.id } }
            val k = Json.parse(o.getString("capital"), Json::capitalOf).filter { x -> capital.none { it.id == x.id } }
            val e = Json.parse(o.getString("expenses"), Json::expenseOf).filter { x -> expenses.none { it.id == x.id } }
            val w = Json.parse(o.getString("wallets"), Json::walletOf).filter { x -> wallets.none { it.id == x.id } }
            val r = Json.parse(o.getString("transfers"), Json::transferOf).filter { x -> transfers.none { it.id == x.id } }
            val n = d.size + l.size + p.size + c.size + k.size + e.size + w.size + r.size
            if (apply && n > 0) {
                if (d.isNotEmpty()) { debtors.addAll(d); saveDebtors() }
                if (l.isNotEmpty()) { loans.addAll(l.filter { !it.voided }); voidedLoans.addAll(l.filter { it.voided }); saveLoans() }
                if (p.isNotEmpty()) { payments.addAll(p); savePayments() }
                if (c.isNotEmpty()) { collaterals.addAll(c); saveCollaterals() }
                if (k.isNotEmpty()) { capital.addAll(k); saveCapital() }
                if (e.isNotEmpty()) { expenses.addAll(e); saveExpenses() }
                if (w.isNotEmpty()) { wallets.addAll(w); saveWallets() }
                if (r.isNotEmpty()) { transfers.addAll(r); saveTransfers() }
                log("set", "add", "กู้ข้อมูลจากไฟล์สำรอง", listOf(AuditDetail("เติมรายการที่ขาด", "$n รายการ")))
            }
            n
        }.getOrNull()
    }

    fun deletePayment(id: String): Boolean {
        val p = payments.firstOrNull { it.id == id } ?: return false
        toTrash("payment", "ใบเสร็จ ${p.receiptNo} · ${lName(p.loanId)}", "${m(p.amount)} · ${Fmt.dateTime(p.at)}", Json.payment(p))
        payments.remove(p); savePayments()
        log("pay", "del", "ลบใบเสร็จ ${p.receiptNo} · ${lName(p.loanId)}", listOf(AuditDetail("ยอด", m(p.amount)), AuditDetail("วันที่รับ", Fmt.dateTime(p.at)), AuditDetail("สถานะ", "อยู่ในถังขยะ กู้คืนได้")), id)
        return true
    }

    // ---------------------------------------------------------------- แก้ / ลบ รายจ่าย เงินทุน การโอน หลักประกัน กระเป๋า (รุ่น 3.4)
    fun expFields(e: Expense) = listOf("ยอด" to m(e.amount), "หมวด" to e.cat, "วันที่" to Fmt.dateTime(e.at), "กระเป๋า" to wName(e.wallet),
        "หักจาก" to (if (e.from == 1) "เงินทุน" else "กำไร"), "หมายเหตุ" to e.note)
    fun updateExpense(e: Expense) {
        val i = expenses.indexOfFirst { it.id == e.id }; if (i < 0) return
        val o = expenses[i]; expenses[i] = e; saveExpenses()
        val ch = diffOf(expFields(o), expFields(e)); if (ch.isNotEmpty()) log("exp", "edit", "แก้รายจ่าย · ${e.cat}", ch, e.id)
    }
    fun deleteExpense(id: String) {
        val e = expenses.firstOrNull { it.id == id } ?: return
        toTrash("expense", "รายจ่าย · ${e.cat}", "${m(e.amount)} · ${Fmt.dateTime(e.at)}", Json.expense(e))
        expenses.remove(e); saveExpenses()
        log("exp", "del", "ลบรายจ่าย · ${e.cat}", listOf(AuditDetail("ยอด", m(e.amount)), AuditDetail("วันที่", Fmt.dateTime(e.at)), AuditDetail("สถานะ", "อยู่ในถังขยะ กู้คืนได้")), id)
    }
    private fun capName(c: CapitalEntry) = if (c.kind == 1) "ถอนกำไร" else if (c.amount.signum() >= 0) "ใส่เงินทุน" else "ถอนเงินทุน"
    fun capFields(c: CapitalEntry) = listOf("รายการ" to capName(c), "ยอด" to m(c.amount.abs()), "วันที่" to Fmt.dateTime(c.at), "กระเป๋า" to wName(c.wallet), "หมายเหตุ" to c.note)
    fun updateCapital(c: CapitalEntry) {
        val i = capital.indexOfFirst { it.id == c.id }; if (i < 0) return
        val o = capital[i]; capital[i] = c; saveCapital()
        val ch = diffOf(capFields(o), capFields(c)); if (ch.isNotEmpty()) log("cap", "edit", "แก้รายการเงินทุน · ${capName(c)}", ch, c.id)
    }
    fun deleteCapital(id: String) {
        val c = capital.firstOrNull { it.id == id } ?: return
        toTrash("capital", "เงินทุน · ${capName(c)}", "${m(c.amount.abs())} · ${Fmt.dateTime(c.at)}", Json.capital(c))
        capital.remove(c); saveCapital()
        log("cap", "del", "ลบรายการเงินทุน · ${capName(c)}", listOf(AuditDetail("ยอด", m(c.amount.abs())), AuditDetail("วันที่", Fmt.dateTime(c.at)), AuditDetail("สถานะ", "อยู่ในถังขยะ กู้คืนได้")), id)
    }
    fun trFields(x: Transfer) = listOf("จาก" to wName(x.from), "ไป" to wName(x.to), "ยอด" to m(x.amount), "วันที่" to Fmt.dateTime(x.at), "หมายเหตุ" to x.note)
    fun updateTransfer(x: Transfer) {
        val i = transfers.indexOfFirst { it.id == x.id }; if (i < 0) return
        val o = transfers[i]; transfers[i] = x; saveTransfers()
        val ch = diffOf(trFields(o), trFields(x)); if (ch.isNotEmpty()) log("wallet", "edit", "แก้การโอน · ${wName(x.from)} → ${wName(x.to)}", ch, x.id)
    }
    fun deleteTransfer(id: String) {
        val x = transfers.firstOrNull { it.id == id } ?: return
        toTrash("transfer", "โอน · ${wName(x.from)} → ${wName(x.to)}", "${m(x.amount)} · ${Fmt.dateTime(x.at)}", Json.transfer(x))
        transfers.remove(x); saveTransfers()
        log("wallet", "del", "ลบการโอน · ${wName(x.from)} → ${wName(x.to)}", listOf(AuditDetail("ยอด", m(x.amount)), AuditDetail("วันที่", Fmt.dateTime(x.at)), AuditDetail("สถานะ", "อยู่ในถังขยะ กู้คืนได้")), id)
    }
    fun deleteCollateral(id: String) {
        val c = collaterals.firstOrNull { it.id == id } ?: return
        toTrash("coll", "หลักประกัน · ${dName(c.debtorId)} · ${Fmt.collType(c.type)}", c.desc.ifBlank { "-" }, Json.collateral(c))
        collaterals.remove(c); saveCollaterals()
        log("coll", "del", "ลบหลักประกัน · ${dName(c.debtorId)} · ${Fmt.collType(c.type)}", listOf(AuditDetail("สถานะ", "อยู่ในถังขยะ กู้คืนได้")), id)
    }
    /** กระเป๋าที่มีรายการอ้างถึงลบไม่ได้ (ยอดจะเพี้ยน) ต้องแก้รายการให้ไปกระเป๋าอื่นก่อน */
    fun walletInUse(id: String): Int = loans.count { it.wallet == id } + payments.count { it.wallet == id } + capital.count { it.wallet == id } +
        expenses.count { it.wallet == id } + transfers.count { it.from == id || it.to == id }
    fun deleteWallet(id: String): Boolean {
        if (id == MAIN_WALLET || walletInUse(id) > 0) return false
        val w = wallets.firstOrNull { it.id == id } ?: return false
        toTrash("wallet", "กระเป๋า · ${w.name}", wType(w.type), Json.wallet(w))
        wallets.remove(w); saveWallets()
        log("wallet", "del", "ลบกระเป๋า · ${w.name}", listOf(AuditDetail("สถานะ", "อยู่ในถังขยะ กู้คืนได้")), id); return true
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
