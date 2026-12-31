package com.meloan.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Task
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.File

/**
 * ระบบออนไลน์ (รุ่น 3.0): ล็อกอินด้วยอีเมล+รหัสผ่าน  เจ้าของ = อีเมล OWNER_EMAIL  ผู้ช่วยสมัครด้วยโค้ดเชิญ
 * โครงสร้าง Firestore: users/{uid}  invites/{code}  data/main/{ชุดข้อมูล}/{id}
 * กฎความปลอดภัยอยู่ในไฟล์ firestore.rules (ต้องวางในหน้า Firebase Console เอง)
 */
object Cloud {
    const val OWNER_EMAIL = "domebrnp@gmail.com"
    /** 0 ยังไม่ล็อกอิน · 1 กำลังโหลด · 2 พร้อมใช้ · 3 ถูกปิดใช้งาน · 4 ไม่ได้รับเชิญ · 5 ผิดพลาด */
    var state by mutableStateOf(1)
    var role by mutableStateOf("")
    var name by mutableStateOf("")
    var email by mutableStateOf("")
    var uid by mutableStateOf("")
    var message by mutableStateOf("")
    /** อนุญาตจับภาพหน้าจอ: เจ้าของได้เสมอ คนอื่นต้องให้เจ้าของเปิดให้ (ช่อง shot ใน users/{uid}) */
    var shotOk by mutableStateOf(false)
    /** เจ้าของ: มอบสิทธิ์และตรวจสอบ (จัดการผู้ใช้ ดูประวัติการแก้ไข) */
    val isOwner: Boolean get() = role == "owner"
    /** เจ้าของหรือผู้ดูแล: ยกเลิกรายการ ปิด/เปิดสัญญา ลบ ถังขยะ เงินทุน กระเป๋าเงิน */
    val canManage: Boolean get() = role == "owner" || role == "admin"
    fun roleName(r: String = role): String = when (r) { "owner" -> t("เจ้าของ", "Owner"); "admin" -> t("ผู้ดูแล", "Admin"); else -> t("ผู้ช่วยทั่วไป", "Helper") }

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val scope = MainScope()
    private var profileReg: ListenerRegistration? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        if (auth.currentUser == null) { state = 0; return }
        scope.launch { loadProfile() }
    }

    fun retry() { scope.launch { loadProfile() } }

    private suspend fun loadProfile() {
        val u = auth.currentUser ?: run { state = 0; return }
        state = 1; message = ""; email = u.email ?: ""; uid = u.uid
        try {
            val ref = db.collection("users").document(u.uid)
            var snap = ref.get().await()
            if (!snap.exists()) {
                if (!email.equals(OWNER_EMAIL, true)) { state = 4; return }
                ref.set(mapOf("email" to email, "name" to App.prefs.ownerName.value.ifBlank { "เจ้าของ" }, "role" to "owner", "active" to true,
                    "createdAt" to System.currentTimeMillis(), "lastSeen" to System.currentTimeMillis())).await()
                snap = ref.get().await()
            }
            if (!readProfile(snap)) return
            ref.update("lastSeen", System.currentTimeMillis())
            profileReg?.remove()
            profileReg = ref.addSnapshotListener { s, _ ->
                if (s == null || !s.exists()) return@addSnapshotListener
                val before = role
                if (!readProfile(s)) Sync.stop() else if (before != role && state == 2) Sync.relisten()   // เจ้าของเปลี่ยนระดับ มีผลทันที
            }
            message = t("กำลังเตรียมข้อมูล", "Preparing data")
            Sync.begin(u.uid)
            message = ""; state = 2
        } catch (e: Exception) {
            CrashLog.record(e); message = friendly(e); state = 5
        }
    }

    /** อ่านบทบาท คืนค่า false ถ้าบัญชีถูกปิดใช้งาน */
    private fun readProfile(s: DocumentSnapshot): Boolean {
        role = if (email.equals(OWNER_EMAIL, true)) "owner" else (if (s.getString("role") == "admin") "admin" else "helper")
        name = s.getString("name").orEmpty().ifBlank { email.substringBefore("@") }
        shotOk = role == "owner" || s.getBoolean("shot") == true
        if (name != App.prefs.ownerName.value) App.prefs.setCompany(App.prefs.company.value, name)
        if (s.getBoolean("active") == false && role != "owner") { state = 3; return false }
        return true
    }

    fun signIn(mail: String, pw: String, onError: (String) -> Unit) {
        scope.launch {
            try { auth.signInWithEmailAndPassword(mail.trim(), pw).await(); loadProfile() }
            catch (e: Exception) { onError(friendly(e)) }
        }
    }

    fun resetPassword(mail: String, onDone: (String) -> Unit) {
        scope.launch {
            try { auth.sendPasswordResetEmail(mail.trim()).await(); onDone(t("ส่งลิงก์ตั้งรหัสใหม่ไปที่อีเมลแล้ว", "Reset link sent")) }
            catch (e: Exception) { onDone(friendly(e)) }
        }
    }

    /** สมัครด้วยโค้ดเชิญ: ตรวจโค้ด → สร้างบัญชี → บันทึกผู้ใช้และใช้โค้ดในครั้งเดียว (ไม่สำเร็จจะลบบัญชีที่เพิ่งสร้าง) */
    fun signUp(code: String, display: String, mail: String, pw: String, onError: (String) -> Unit) {
        scope.launch {
            val c = Codec.normCode(code)
            try {
                val inv = db.collection("invites").document(c).get(Source.SERVER).await()
                val exp = inv.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
                if (!inv.exists() || inv.getString("usedBy").orEmpty().isNotEmpty() || exp < System.currentTimeMillis()) {
                    onError(t("โค้ดเชิญไม่ถูกต้อง ใช้แล้ว หรือหมดอายุ", "Invite code is invalid, used or expired")); return@launch
                }
                val res = auth.createUserWithEmailAndPassword(mail.trim(), pw).await()
                val user = res.user ?: throw IllegalStateException("no user")
                try {
                    val now = System.currentTimeMillis()
                    db.runBatch { b ->
                        b.set(db.collection("users").document(user.uid), mapOf("email" to (user.email ?: mail.trim()), "name" to display.trim(), "role" to "helper",
                            "active" to true, "invite" to c, "createdAt" to now, "lastSeen" to now))
                        b.update(db.collection("invites").document(c), mapOf("usedBy" to user.uid, "usedAt" to now))
                    }.await()
                } catch (e: Exception) { runCatching { user.delete().await() }; throw e }
                loadProfile()
            } catch (e: Exception) { onError(friendly(e)) }
        }
    }

    fun signOut() {
        Sync.stop(); PhotoSync.reset(); profileReg?.remove(); profileReg = null
        auth.signOut(); role = ""; name = ""; uid = ""; shotOk = false; state = 0
    }

    // ---------------------------------------------------------------- จัดการผู้ใช้ (เจ้าของ)
    class Member(val uid: String, val name: String, val email: String, val role: String, val active: Boolean, val lastSeen: Long, val shot: Boolean = false)
    class Invite(val code: String, val expiresAt: Long, val usedBy: String)

    fun listenMembers(on: (List<Member>) -> Unit): ListenerRegistration = db.collection("users").addSnapshotListener { s, _ ->
        if (s != null) on(s.documents.map { d -> Member(d.id, d.getString("name").orEmpty(), d.getString("email").orEmpty(), d.getString("role") ?: "helper",
            d.getBoolean("active") != false, d.getLong("lastSeen") ?: 0L, d.getBoolean("shot") == true) }.sortedWith(compareBy({ it.role != "owner" }, { it.name })))
    }
    fun listenInvites(on: (List<Invite>) -> Unit): ListenerRegistration = db.collection("invites").addSnapshotListener { s, _ ->
        if (s != null) on(s.documents.map { d -> Invite(d.id, d.getTimestamp("expiresAt")?.toDate()?.time ?: 0L, d.getString("usedBy").orEmpty()) }
            .filter { it.usedBy.isEmpty() && it.expiresAt > System.currentTimeMillis() }.sortedByDescending { it.expiresAt })
    }
    fun createInvite(onDone: (String?) -> Unit) {
        val c = Codec.newInviteCode()
        val exp = Timestamp(java.util.Date(System.currentTimeMillis() + 48L * 3600_000))
        db.collection("invites").document(c).set(mapOf("role" to "helper", "createdBy" to uid, "createdAt" to System.currentTimeMillis(), "expiresAt" to exp, "usedBy" to ""))
            .addOnSuccessListener { Store.log("set", "add", "สร้างโค้ดเชิญผู้ช่วย", listOf(AuditDetail("โค้ด", Codec.showCode(c)))); onDone(c) }
            .addOnFailureListener { onDone(null); toast(friendly(it)) }
    }
    fun cancelInvite(code: String) { db.collection("invites").document(code).delete() }
    /** เปลี่ยนระดับสิทธิ์: admin = ผู้ดูแล  helper = ผู้ช่วยทั่วไป (เจ้าของเท่านั้น) */
    fun setRole(m: Member, newRole: String) {
        if (newRole != "admin" && newRole != "helper" || m.role == "owner" || m.role == newRole) return
        db.collection("users").document(m.uid).update("role", newRole)
            .addOnSuccessListener { Store.log("set", "edit", "เปลี่ยนระดับสิทธิ์ · " + m.name, listOf(AuditDetail("ระดับ", roleName(m.role), roleName(newRole)), AuditDetail("อีเมล", m.email))) }
            .addOnFailureListener { toast(friendly(it)) }
    }

    /** เปิด/ปิดสิทธิ์จับภาพหน้าจอของสมาชิก (เจ้าของเท่านั้น) */
    fun setShot(m: Member, allow: Boolean) {
        if (!isOwner || m.role == "owner") return
        db.collection("users").document(m.uid).update("shot", allow)
            .addOnSuccessListener { Store.log("set", "edit", "สิทธิ์จับภาพหน้าจอ · " + m.name, listOf(AuditDetail("จับภาพ", if (allow) "ห้าม" else "อนุญาต", if (allow) "อนุญาต" else "ห้าม"), AuditDetail("อีเมล", m.email))) }
            .addOnFailureListener { toast(friendly(it)) }
    }

    fun setActive(m: Member, active: Boolean) {
        db.collection("users").document(m.uid).update("active", active)
            .addOnSuccessListener { Store.log("set", "edit", (if (active) "เปิดใช้งานสมาชิก · " else "ปิดใช้งานสมาชิก · ") + m.name, listOf(AuditDetail("อีเมล", m.email))) }
            .addOnFailureListener { toast(friendly(it)) }
    }
    fun rename(newName: String) {
        if (uid.isEmpty() || newName.isBlank()) return
        name = newName.trim(); db.collection("users").document(uid).update("name", name)
    }

    fun friendly(e: Exception): String = when {
        e is FirebaseAuthException -> when (e.errorCode) {
            "ERROR_INVALID_EMAIL" -> t("อีเมลไม่ถูกต้อง", "Invalid email")
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND" -> t("อีเมลหรือรหัสผ่านไม่ถูกต้อง", "Wrong email or password")
            "ERROR_EMAIL_ALREADY_IN_USE" -> t("อีเมลนี้มีบัญชีแล้ว ให้เข้าสู่ระบบแทน", "Email already registered")
            "ERROR_WEAK_PASSWORD" -> t("รหัสผ่านสั้นเกินไป", "Password too weak")
            "ERROR_TOO_MANY_REQUESTS" -> t("ลองผิดหลายครั้ง รอสักครู่", "Too many attempts, wait a moment")
            "ERROR_USER_DISABLED" -> t("บัญชีถูกระงับ", "Account disabled")
            else -> e.message ?: e.errorCode
        }
        e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED -> t("ไม่มีสิทธิ์ (ตรวจว่าวางกฎ Firestore แล้ว)", "Permission denied")
        e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.UNAVAILABLE -> t("ต่ออินเทอร์เน็ตไม่ได้", "No internet connection")
        e is com.google.firebase.FirebaseNetworkException -> t("ต่ออินเทอร์เน็ตไม่ได้", "No internet connection")
        else -> e.message ?: e.javaClass.simpleName
    }
}

/**
 * ซิงค์ข้อมูลในเครื่อง ↔ Firestore
 * ส่งขึ้น: ทุกครั้งที่ Store บันทึก จะเทียบกับข้อมูลที่ส่งล่าสุด ส่งเฉพาะรายการที่เปลี่ยน (ออฟไลน์ Firestore เก็บคิวไว้ส่งทีหลัง)
 * รับลง: ฟังการเปลี่ยนแปลงทุกชุดข้อมูล แล้วแทนที่ข้อมูลในเครื่อง  ฉบับที่บันทึกทีหลังชนะ
 */
object Sync {
    private class Col<T>(val name: String, val items: () -> List<T>, val id: (T) -> String, val enc: (T) -> JSONObject,
                         val dec: (JSONObject) -> T, val key: (T) -> Long, val append: Boolean = false)

    private val cols: List<Col<*>> = listOf(
        Col("debtors", { Store.debtors.toList() }, { it.id }, Json::debtor, Json::debtorOf, { it.createdAt }),
        Col("loans", { Store.loans.toList() + Store.voidedLoans.toList() }, { it.id }, Json::loan, Json::loanOf, { it.createdAt }),
        Col("payments", { Store.payments.toList() }, { it.id }, Json::payment, Json::paymentOf, { it.at }),
        Col("collaterals", { Store.collaterals.toList() }, { it.id }, Json::collateral, Json::collateralOf, { it.createdAt }),
        Col("contacts", { Store.contacts.toList() }, { it.id }, Json::contact, Json::contactOf, { it.at }),
        Col("capital", { Store.capital.toList() }, { it.id }, Json::capital, Json::capitalOf, { it.at }),
        Col("wallets", { Store.wallets.toList() }, { it.id }, Json::wallet, Json::walletOf, { it.createdAt }),
        Col("transfers", { Store.transfers.toList() }, { it.id }, Json::transfer, Json::transferOf, { it.at }),
        Col("expenses", { Store.expenses.toList() }, { it.id }, Json::expense, Json::expenseOf, { it.at }),
        Col("trash", { Store.trash.toList() }, { it.id }, Json::trash, Json::trashOf, { it.at }),
        Col("audit", { Store.audit.toList() }, { Codec.auditId(it) }, Json::audit, Json::auditOf, { it.at }, append = true))

    var online by mutableStateOf(true)
    var pending by mutableStateOf(0)
    var lastServer by mutableStateOf(0L)
    var lastError by mutableStateOf("")
    var active = false; private set
    private var applying = false
    private val pushed = HashMap<String, HashMap<String, String>>()
    private var pushedCats: String? = null
    private val regs = ArrayList<ListenerRegistration>()

    private fun base() = Cloud.db.collection("data").document("main")

    /** เริ่มซิงค์หลังล็อกอิน  เครื่องเจ้าของครั้งแรก (ระบบยังว่าง) อัปโหลดข้อมูลในเครื่องขึ้นไป  เครื่องอื่นสำรองข้อมูลเดิมแล้วรับจากระบบ */
    suspend fun begin(uid: String) {
        stop()
        val first = App.prefs.cloudUid != uid
        val stateRef = base().collection("meta").document("state")
        val st = try { stateRef.get(if (first) Source.SERVER else Source.DEFAULT).await() } catch (e: Exception) { if (first) throw e else null }
        val remoteReady = st?.exists() == true
        if (first) backupLocal()
        if (first && Cloud.isOwner && st != null && !remoteReady) {
            if (Store.hasDemo()) Store.removeDemo()
            Cloud.message = t("กำลังอัปโหลดข้อมูลในเครื่องขึ้นระบบ", "Uploading this device's data")
            pushed.clear(); pushedCats = null
            active = true
            pushedSettings = null
            settingsChanged()
            val tasks = cols.flatMap { push(it) } + listOfNotNull(pushCats())
            tasks.forEach { it.await() }
            stateRef.set(mapOf("initialized" to true, "at" to System.currentTimeMillis(), "by" to Cloud.email)).await()
            Store.log("set", "add", "อัปโหลดข้อมูลขึ้นระบบออนไลน์ครั้งแรก", listOf(AuditDetail("ลูกหนี้", "${Store.debtors.size}"),
                AuditDetail("สัญญา", "${Store.loans.size}"), AuditDetail("ใบเสร็จ", "${Store.payments.size}")))
        } else {
            if (first) clearLocal()
            snapshotPushed()
            active = true
        }
        App.prefs.cloudUid = uid
        track(Cloud.db.waitForPendingWrites())   // ข้อมูลที่ค้างส่งจากรอบก่อน (ปิดแอปตอนออฟไลน์) นับเป็นรอซิงค์
        listen()
        PhotoSync.kick()
    }

    /** ระดับสิทธิ์เปลี่ยน: ฟังชุดข้อมูลใหม่ตามสิทธิ์ */
    fun relisten() {
        if (!active) return
        regs.forEach { it.remove() }; regs.clear(); listen()
    }

    fun stop() {
        regs.forEach { it.remove() }; regs.clear(); active = false
    }

    /** ข้อมูลในเครื่องตอนนี้ถือว่าตรงกับที่ส่งแล้ว (เปิดแอปครั้งถัดไป) */
    private fun snapshotPushed() {
        pushed.clear()
        cols.forEach { c -> pushed[c.name] = canonMap(c) }
        pushedCats = Store.expenseCats.joinToString("\n")
    }
    private fun <T> canonMap(c: Col<T>): HashMap<String, String> = HashMap(c.items().associate { c.id(it) to (if (c.append) "" else Codec.canon(c.enc(it))) })

    private fun clearLocal() {
        applying = true
        try { cols.forEach { Store.setLocal(it.name, emptyList()) }; Store.setLocal("cats", emptyList()) } finally { applying = false }
    }

    private fun backupLocal() {
        runCatching {
            val src = Store.dataDir(); val dst = File(src.parentFile, "backup-before-cloud-" + System.currentTimeMillis())
            src.copyRecursively(dst, overwrite = true)
        }.onFailure { CrashLog.record(it) }
    }

    /** Store เรียกทุกครั้งที่บันทึกชุดข้อมูล */
    fun changed(name: String) {
        if (!active || applying) return
        runCatching { if (name == "cats") pushCats() else cols.firstOrNull { it.name == name }?.let { push(it) } }.onFailure { CrashLog.record(it) }
        if (name == "debtors" || name == "collaterals" || name == "trash") PhotoSync.kick()
    }

    private fun <T> push(c: Col<T>): List<Task<Void>> {
        val old = pushed.getOrPut(c.name) { HashMap() }
        val writes = ArrayList<Pair<String, JSONObject?>>()
        if (c.append) {
            for (x in c.items()) { val id = c.id(x); if (id !in old) { old[id] = ""; writes.add(id to c.enc(x)) } }
        } else {
            val cur = HashMap<String, String>()
            for (x in c.items()) { val id = c.id(x); val j = c.enc(x); val s = Codec.canon(j); cur[id] = s; if (old[id] != s) writes.add(id to j) }
            old.keys.filter { it !in cur }.forEach { writes.add(it to null) }
            pushed[c.name] = cur
        }
        return commit(c.name, writes)
    }

    // ---------------------------------------------------------------- ค่าตั้งของกิจการ (ใช้ร่วมกันทุกเครื่อง) และเลขใบแจ้งหนี้
    private var pushedSettings: String? = null

    private fun settingsMap(): Map<String, Any> {
        val p = App.prefs
        return mapOf("company" to p.company.value, "defRate" to p.defaultRate.value, "defPen" to p.defaultPenalty.value,
            "defPeriods" to p.defaultPeriods.value, "defFreq" to p.defaultFreq.value.toLong(), "defMethod" to p.defaultMethod.value.toLong(),
            "defUpfront" to p.defaultUpfront.value)
    }
    private fun settingsKey(m: Map<String, Any?>): String = m.entries.sortedBy { it.key }.joinToString("|") { it.key + "=" + it.value }

    /** เรียกหลังบันทึกชื่อบริษัทหรือค่าตั้งต้นสัญญา */
    fun settingsChanged() {
        if (!active) return
        val m = settingsMap(); val k = settingsKey(m)
        if (k == pushedSettings) return
        pushedSettings = k
        track(base().collection("meta").document("settings").set(m))
    }

    private fun applySettings(m: Map<String, Any?>) {
        val p = App.prefs
        fun str(k: String, d: String) = (m[k] as? String) ?: d
        fun int(k: String, d: Int) = (m[k] as? Number)?.toInt() ?: d
        p.setCompany(str("company", p.company.value), p.ownerName.value)
        p.setDefaults(str("defRate", p.defaultRate.value), str("defPen", p.defaultPenalty.value))
        p.setLoanDefaults(str("defPeriods", p.defaultPeriods.value), int("defFreq", p.defaultFreq.value), int("defMethod", p.defaultMethod.value),
            (m["defUpfront"] as? Boolean) ?: p.defaultUpfront.value)
        pushedSettings = settingsKey(settingsMap())
    }

    /** ใช้เลขใบแจ้งหนี้ไปแล้ว: แจ้งเครื่องอื่นให้นับต่อจากเลขนี้ */
    fun invoiceUsed(no: String) {
        if (!active) return
        val y = no.split("-").getOrNull(1)?.toIntOrNull() ?: return; val n = no.substringAfterLast("-").toIntOrNull() ?: return
        track(base().collection("meta").document("counters").set(mapOf("inv$y" to n.toLong()), SetOptions.merge()))
    }

    private fun pushCats(): Task<Void>? {
        val s = Store.expenseCats.joinToString("\n")
        if (s == pushedCats) return null
        pushedCats = s
        return track(base().collection("meta").document("cats").set(mapOf("list" to Store.expenseCats.toList())))
    }

    private fun commit(col: String, writes: List<Pair<String, JSONObject?>>): List<Task<Void>> {
        if (writes.isEmpty()) return emptyList()
        val ref = base().collection(col)
        return writes.chunked(400).map { part ->
            val b = Cloud.db.batch()
            part.forEach { (id, j) -> if (j == null) b.delete(ref.document(id)) else b.set(ref.document(id), Codec.toMap(j)) }
            track(b.commit())
        }
    }

    private fun track(t: Task<Void>): Task<Void> {
        pending++
        t.addOnCompleteListener { r ->
            pending = (pending - 1).coerceAtLeast(0)
            val e = r.exception
            if (e != null) { lastError = Cloud.friendly(e); CrashLog.record(e); toast(t("บันทึกขึ้นระบบไม่สำเร็จ: ", "Sync failed: ") + lastError) }
        }
        return t
    }

    private fun listen() {
        cols.filter { (it.name != "trash" || Cloud.canManage) && (it.name != "audit" || Cloud.isOwner) }.forEach { c -> regs.add(base().collection(c.name).addSnapshotListener(MetadataChanges.INCLUDE) { s, e ->
            if (e != null) { lastError = Cloud.friendly(e); return@addSnapshotListener }
            if (s != null) { runCatching { apply(c, s) }.onFailure { CrashLog.record(it) }; if (!s.metadata.isFromCache) afterServer(c.name) }
        }) }
        regs.add(base().collection("meta").document("settings").addSnapshotListener { s, _ ->
            if (s == null) return@addSnapshotListener
            val m = s.data
            if (m == null) { if (!s.metadata.isFromCache && Cloud.isOwner) { pushedSettings = null; settingsChanged() }; return@addSnapshotListener }
            if (settingsKey(m.filterKeys { it in settingsMap().keys }) != pushedSettings)
                runCatching { applySettings(m) }.onFailure { CrashLog.record(it) }
        })
        regs.add(base().collection("meta").document("counters").addSnapshotListener { s, _ ->
            if (s == null) return@addSnapshotListener
            val m = s.data ?: emptyMap()
            m.forEach { (k, v) -> if (k.startsWith("inv")) { val y = k.removePrefix("inv").toIntOrNull(); val n = (v as? Number)?.toInt(); if (y != null && n != null) App.prefs.bumpInvoice(y, n) } }
            // เลขที่เครื่องนี้ใช้ไปก่อนรุ่น 3.1 (ยังไม่เคยแจ้ง) ส่งขึ้นระบบ
            if (!s.metadata.isFromCache) {
                val y = java.time.LocalDate.now().year + 543
                val loc = App.prefs.invoiceCount(y); val rem = (m["inv$y"] as? Number)?.toInt() ?: 0
                if (loc > rem) track(base().collection("meta").document("counters").set(mapOf("inv$y" to loc.toLong()), SetOptions.merge()))
            }
        })
        regs.add(base().collection("meta").document("cats").addSnapshotListener { s, _ ->
            val list = (s?.get("list") as? List<*>)?.map { it.toString() } ?: return@addSnapshotListener
            val str = list.joinToString("\n")
            if (str == pushedCats) return@addSnapshotListener
            pushedCats = str
            applying = true; try { Store.setLocal("cats", list) } finally { applying = false }
        })
    }

    private fun <T> apply(c: Col<T>, s: QuerySnapshot) {
        if (c.name == "debtors") { val was = online; online = !s.metadata.isFromCache; if (online && !was) PhotoSync.kick() }
        if (!s.metadata.isFromCache) lastServer = System.currentTimeMillis()
        val local = c.items()
        if (s.metadata.isFromCache && s.isEmpty && local.isNotEmpty()) return
        if (c.append) {
            val have = pushed.getOrPut(c.name) { HashMap() }
            val add = s.documents.filter { it.id !in have }.mapNotNull { d -> d.data?.let { m -> runCatching { d.id to c.dec(Codec.toJson(m)) }.getOrNull() } }
            if (add.isEmpty()) return
            add.forEach { have[it.first] = "" }
            val known = local.map { c.id(it) }.toHashSet()
            val merged = (local + add.filter { it.first !in known }.map { it.second }).sortedBy { c.key(it) }
            applying = true; try { Store.setLocal(c.name, merged) } finally { applying = false }
            return
        }
        val json = HashMap<String, JSONObject>()
        s.documents.forEach { d -> d.data?.let { json[d.id] = Codec.toJson(it) } }
        val strs = HashMap(json.mapValues { Codec.canon(it.value) })
        if (strs == pushed[c.name]) return
        val dec = LinkedHashMap<String, T>()
        json.forEach { (id, j) -> runCatching { c.dec(j) }.getOrNull()?.let { dec[id] = it } }
        val out = ArrayList<T>()
        val seen = HashSet<String>()
        // รายการที่อ่านไม่ออก: ใช้ฉบับในเครื่องต่อ และไม่นับว่า "เคยส่งแล้ว" ไม่งั้นรอบถัดไปจะถูกมองว่าลบทิ้ง
        val bad = json.keys.filter { it !in dec }
        bad.forEach { strs.remove(it) }
        if (bad.isNotEmpty()) CrashLog.record(IllegalStateException("sync ${c.name}: unreadable ${bad.size}"))
        local.forEach { x -> val id = c.id(x); val y = dec[id] ?: if (id in bad) x else null; if (y != null) { out.add(y); seen.add(id) } }
        dec.filterKeys { it !in seen }.values.sortedBy { c.key(it) }.forEach { out.add(it) }
        pushed[c.name] = strs
        applying = true; try { Store.setLocal(c.name, out) } finally { applying = false }
        if (c.name == "debtors" || c.name == "collaterals" || c.name == "trash") PhotoSync.kick()
    }

    /** หลังได้ข้อมูลจากระบบ (ไม่ใช่แคช) */
    private fun afterServer(name: String) {
    }
}
