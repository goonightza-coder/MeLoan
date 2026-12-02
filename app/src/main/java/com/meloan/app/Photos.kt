package com.meloan.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.firestore.Blob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * ซิงค์รูปถ่ายผ่าน Firestore (รุ่น 3.1 ไม่ต้องใช้ Firebase Storage จึงไม่ต้องผูกบัตร)
 * data/main/photos/{ชื่อไฟล์} = { b: ไบต์ JPEG (ไม่เกิน ~900 KB), at, by }  ชื่อไฟล์เป็นรหัสสุ่มจึงไม่ชนกันข้ามเครื่อง
 * รูปที่รายการอ้างถึง: มีในเครื่องแต่ยังไม่ขึ้นระบบ → อัปโหลด  ไม่มีในเครื่อง → ดาวน์โหลด
 */
object PhotoSync {
    const val MAX_BYTES = 900_000
    private const val RETRY_MS = 10 * 60_000L

    /** เพิ่มทุกครั้งที่ได้รูปใหม่จากระบบ ให้หน้าจอโหลดรูปใหม่ */
    var rev by mutableStateOf(0)
    var uploading by mutableStateOf(0)
    var downloading by mutableStateOf(0)
    var lastError by mutableStateOf("")

    private val busy = HashSet<String>()
    private val noRemote = HashMap<String, Long>()
    private val scope = MainScope()

    private fun col() = Cloud.db.collection("data").document("main").collection("photos")
    private val sp get() = App.ctx.getSharedPreferences("meloan_photos", Context.MODE_PRIVATE)
    private fun sent(): Set<String> = sp.getStringSet("up", emptySet()) ?: emptySet()
    private fun markSent(n: String) { val s = HashSet(sent()); if (s.add(n)) sp.edit().putStringSet("up", s).apply() }

    /** จำนวนรูปที่รายการอ้างถึงแต่ยังไม่มีในเครื่อง */
    fun missing(): Int = runCatching { Storage.referenced().count { !File(Store.mediaDir, it).isFile } }.getOrDefault(0)
    /** จำนวนรูปในเครื่องที่ยังไม่ขึ้นระบบ */
    fun unsent(): Int = runCatching { val s = sent(); Storage.referenced().count { it !in s && File(Store.mediaDir, it).isFile } }.getOrDefault(0)

    fun reset() { busy.clear(); noRemote.clear() }

    /** เรียกเมื่อข้อมูลลูกหนี้/หลักประกันเปลี่ยน หรือกลับมาออนไลน์ */
    fun kick() {
        if (!Sync.active) return
        val refs = runCatching { Storage.referenced() }.getOrElse { CrashLog.record(it); return }
        val up = sent(); val now = System.currentTimeMillis()
        for (n in refs) {
            if (!safeName(n)) continue
            val f = File(Store.mediaDir, n)
            if (f.isFile) { if (n !in up && busy.add(n)) upload(n, f) }
            else if ((noRemote[n] ?: 0L) + RETRY_MS < now && busy.add(n)) download(n, f)
        }
    }

    fun safeName(n: String): Boolean = n.isNotBlank() && n.length <= 80 && !n.contains('/') && !n.contains('\\') && !n.startsWith(".")

    private fun upload(n: String, f: File) {
        uploading++
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { fit(f.readBytes()) }
                if (bytes == null) { lastError = t("รูปใหญ่เกินกว่าจะส่งขึ้นระบบ: ", "Photo too large to sync: ") + n; return@launch }
                col().document(n).set(mapOf("b" to Blob.fromBytes(bytes), "at" to System.currentTimeMillis(), "by" to Cloud.email)).await()
                markSent(n)
            } catch (e: Exception) {
                lastError = t("ส่งรูปไม่สำเร็จ: ", "Photo upload failed: ") + Cloud.friendly(e); CrashLog.record(e)
            } finally { uploading = (uploading - 1).coerceAtLeast(0); busy.remove(n) }
        }
    }

    private fun download(n: String, f: File) {
        downloading++
        scope.launch {
            try {
                val d = col().document(n).get().await()
                val b = d.getBlob("b")
                if (b == null) { noRemote[n] = System.currentTimeMillis() - (if (d.metadata.isFromCache) RETRY_MS - 30_000L else 0L); return@launch }
                val ok = withContext(Dispatchers.IO) {
                    val tmp = File(f.parentFile, ".img_dl_$n.tmp")
                    tmp.writeBytes(b.toBytes())
                    tmp.renameTo(f) || run { tmp.delete(); false }
                }
                if (ok) { markSent(n); rev++ }
            } catch (e: Exception) {
                noRemote[n] = System.currentTimeMillis() - RETRY_MS + 30_000L   // ออฟไลน์: ลองใหม่ใน 30 วินาทีถัดไปที่มีการเรียก
            } finally { downloading = (downloading - 1).coerceAtLeast(0); busy.remove(n) }
        }
    }

    /** ย่อรูปให้ไม่เกิน MAX_BYTES (เอกสาร Firestore จำกัด 1 MB) */
    fun fit(src: ByteArray): ByteArray? {
        if (src.size <= MAX_BYTES) return src
        val bm = BitmapFactory.decodeByteArray(src, 0, src.size) ?: return null
        for ((px, q) in listOf(1280 to 70, 1024 to 65, 800 to 60, 640 to 55)) {
            val sc = px.toFloat() / maxOf(bm.width, bm.height)
            val b2 = if (sc < 1f) Bitmap.createScaledBitmap(bm, (bm.width * sc).toInt().coerceAtLeast(1), (bm.height * sc).toInt().coerceAtLeast(1), true) else bm
            val out = ByteArrayOutputStream(); b2.compress(Bitmap.CompressFormat.JPEG, q, out)
            if (out.size() <= MAX_BYTES) return out.toByteArray()
        }
        return null
    }
}
