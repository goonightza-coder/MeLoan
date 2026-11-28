package com.meloan.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * แจ้งเตือนสรุปประจำวัน ไม่มีเซิร์ฟเวอร์: WorkManager ตรวจทุก ~1 ชั่วโมง เมื่อเลยเวลาที่ตั้งและวันนี้ยังไม่ได้แจ้ง จึงแจ้ง 1 ครั้ง
 * อาจช้าได้และบางยี่ห้อ (Xiaomi, Oppo, Vivo) อาจหยุดงานเบื้องหลัง ข้อความบนหน้าจอล็อกไม่มีชื่อลูกหนี้ เว้นแต่ผู้ใช้เปิดเอง
 */
object Reminders {
    const val CHANNEL = "meloan_due"

    fun createChannel(ctx: Context) {
        val ch = NotificationChannel(CHANNEL, t("แจ้งเตือนติดตามหนี้", "Debt follow-up"), NotificationManager.IMPORTANCE_DEFAULT)
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.HOURS).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("meloan_daily", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    class Summary(val dueToday: Int, val overdue: Int, val soon: Int, val names: List<String>) {
        val follow: Int get() = dueToday + overdue
    }

    /** ลูกหนี้ที่ต้องติดตามวันนี้: ครบวันนี้ เกินกำหนด และใกล้ครบใน 3 วัน (นับเป็นจำนวนราย) */
    fun summary(today: Long = Calc.today()): Summary {
        var dueToday = 0; var overdue = 0; var soon = 0
        val names = ArrayList<String>()
        Store.views().forEach { v ->
            val states = v.sums.flatMap { it.states }
            when {
                states.any { it.kind == 3 } -> { overdue++; names.add(v.debtor.name) }
                states.any { it.kind == 2 } -> { dueToday++; names.add(v.debtor.name) }
                states.any { it.kind == 1 && it.inst.due - today in 1L..3L } -> soon++
            }
        }
        return Summary(dueToday, overdue, soon, names)
    }

    fun notifyIfNeeded(ctx: Context) {
        val today = Calc.today()
        if (App.prefs.lastNotifiedDay == today) return
        if (LocalTime.now().hour < App.prefs.notifyHour.value) return
        val s = summary(today)
        App.prefs.lastNotifiedDay = today
        if (s.follow == 0 && s.soon == 0) return
        val text = buildString {
            append(t("ต้องติดตามวันนี้ ${s.follow} ราย (ครบวันนี้ ${s.dueToday}, เกินกำหนด ${s.overdue})", "Follow up today: ${s.follow} (due ${s.dueToday}, overdue ${s.overdue})"))
            if (s.soon > 0) append(t(" · ใกล้ครบ ${s.soon} ราย", " · due soon ${s.soon}"))
            if (App.prefs.showNamesInNotice.value && s.names.isNotEmpty()) append("\n" + s.names.take(5).joinToString(", "))
        }
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("MeLoan")
            .setContentText(text.substringBefore("\n"))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(1001, n) }.onFailure { CrashLog.record(it) }
        Diag.count("notify.posted")
    }
}

class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { Reminders.notifyIfNeeded(applicationContext) }.onFailure { CrashLog.record(it) }
        return Result.success()
    }
}
