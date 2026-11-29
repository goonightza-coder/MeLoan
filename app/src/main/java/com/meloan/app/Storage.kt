package com.meloan.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/** จัดการไฟล์และพื้นที่: ไฟล์ชั่วคราวชื่อขึ้นต้นด้วยจุด/ลงท้าย .tmp กวาดตอนเปิดแอป ไฟล์ที่สมบูรณ์แต่หลุดรายการ ห้ามลบเอง ให้ผู้ใช้เลือก */
object Storage {
    fun size(f: File): Long = if (!f.exists()) 0L else if (f.isFile) f.length() else (f.listFiles() ?: emptyArray()).sumOf { size(it) }

    fun fmtSize(b: Long): String = when {
        b >= 1_048_576 -> "%.1f MB".format(b / 1_048_576.0)
        b >= 1024 -> "%.1f KB".format(b / 1024.0)
        else -> "$b B"
    }

    class Sizes(val data: Long, val backup: Long, val media: Long, val cache: Long) { val total: Long get() = data + backup + media + cache }

    fun sizes(ctx: Context): Sizes {
        val files = Store.dataDir().listFiles() ?: emptyArray()
        val bak = files.filter { it.name.endsWith(".bak") }.sumOf { it.length() }
        val data = files.filter { !it.name.endsWith(".bak") }.sumOf { it.length() }
        return Sizes(data, bak, size(Store.mediaDir), size(ctx.cacheDir))
    }

    fun report(): String = runCatching {
        val s = sizes(App.ctx)
        "data=${fmtSize(s.data)} backup=${fmtSize(s.backup)} media=${fmtSize(s.media)} cache=${fmtSize(s.cache)} orphan=${orphans().size} missing=${missingCount()}"
    }.getOrDefault("n/a")

    /** กวาดไฟล์ชั่วคราวที่แอปสร้างเองและรู้ว่าเป็นของชั่วคราว (นามสกุล .tmp หรือชื่อขึ้นต้น .img_) เท่านั้น */
    fun sweepTemp(ctx: Context) {
        var n = 0
        listOf(Store.dataDir(), Store.mediaDir, ctx.cacheDir).forEach { d ->
            d.listFiles()?.forEach { f ->
                if (f.isFile && (f.name.endsWith(".tmp") || f.name.startsWith(".img_"))) { if (f.delete()) n++ }
            }
        }
        Diag.note("sweep.temp", "removed=$n")
    }

    fun clearCache(ctx: Context): Long {
        val before = size(ctx.cacheDir)
        ctx.cacheDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        return before
    }

    fun referenced(): Set<String> {
        val s = HashSet<String>()
        Store.debtors.forEach { if (it.photo.isNotBlank()) s.add(it.photo) }
        Store.collaterals.forEach { s.addAll(it.photos) }
        s.addAll(Store.trashPhotos())
        return s
    }
    /** ไฟล์รูปที่มีบนดิสก์แต่ไม่มีรายการอ้างถึง (ไม่ลบเอง) */
    fun orphans(): List<File> { val r = referenced(); return (Store.mediaDir.listFiles() ?: emptyArray()).filter { it.isFile && it.name !in r } }
    fun missingCount(): Int = referenced().count { !File(Store.mediaDir, it).exists() }

    fun deleteMedia(name: String) { runCatching { File(Store.mediaDir, name).delete() } }

    /** ย่อรูปไม่เกิน 1280 px แล้วเก็บเป็น JPEG ในพื้นที่ของแอป (เขียนไฟล์ซ่อนก่อนแล้วค่อย rename) */
    fun saveImage(ctx: Context, uri: Uri): String? {
        val id = Store.id()
        val tmp = File(Store.mediaDir, ".img_$id.tmp")
        val out = File(Store.mediaDir, "$id.jpg")
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            var sample = 1
            while (opts.outWidth / sample > 2000 || opts.outHeight / sample > 2000) sample *= 2
            val bm = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
                ?: return null
            val scale = 1280f / maxOf(bm.width, bm.height)
            val fin = if (scale < 1f) Bitmap.createScaledBitmap(bm, (bm.width * scale).toInt(), (bm.height * scale).toInt(), true) else bm
            FileOutputStream(tmp).use { fin.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            if (!tmp.renameTo(out)) { tmp.delete(); return null }
            Diag.count("image.saved")
            out.name
        } catch (e: Throwable) {
            tmp.delete(); out.delete(); CrashLog.record(e); Diag.count("image.save_failed"); null
        }
    }

    fun loadBitmap(name: String, maxPx: Int = 480): Bitmap? = runCatching {
        val f = File(Store.mediaDir, name); if (!f.isFile) return@runCatching null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        var s = 1; while (o.outWidth / s > maxPx * 2 || o.outHeight / s > maxPx * 2) s *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }.getOrNull()
}
