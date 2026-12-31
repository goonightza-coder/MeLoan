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
 * อาจช้าได้และบางยี่ห้อ (Xiaomi, Oppo, Vivo) อาจหยุดงานเบื้องหลัง หน้าจอล็อกบอกแค่จำนวนคน ไม่มีชื่อและยอด (ถ้าเครื่องตั้งให้ซ่อนเนื้อหา)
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

    class Who(val name: String, val amount: java.math.BigDecimal)
    /** today: ทุกคนที่มีงวดครบวันนี้ (ถึงจะค้างงวดเก่าอยู่ด้วย)  promised: นัดจ่ายวันนี้  overdue: ค้างเก่าที่ไม่มีงวดครบวันนี้ */
    class Summary(val today: List<Who>, val promised: List<Who>, val overdue: Int, val soon: Int)

    fun summary(today: Long = Calc.today()): Summary {
        val due = ArrayList<Who>(); val prom = ArrayList<Who>(); var overdue = 0; var soon = 0
        Store.views().forEach { v ->
            val states = v.sums.flatMap { it.states }
            val now = states.filter { it.kind == 2 }
            if (now.isNotEmpty()) due.add(Who(shortName(v.debtor.name), now.fold(Calc.ZERO) { a, s -> a + s.unpaid }))
            else if (states.any { it.kind == 3 }) overdue++
            else if (states.any { it.kind == 1 && it.inst.due - today in 1L..3L }) soon++
            val p = v.sums.filter { !it.closed && Store.promiseOf(it.loan) == today }
            if (p.isNotEmpty()) prom.add(Who(shortName(v.debtor.name), p.fold(Calc.ZERO) { a, s -> a + s.overdueAmount + s.dueTodayAmount }))
        }
        return Summary(due.sortedByDescending { it.amount }, prom, overdue, soon)
    }

    fun notifyIfNeeded(ctx: Context) {
        val today = Calc.today()
        if (App.prefs.lastNotifiedDay == today) return
        if (LocalTime.now().hour < App.prefs.notifyHour.value) return
        val s = summary(today)
        App.prefs.lastNotifiedDay = today
        if (s.today.isEmpty() && s.promised.isEmpty() && s.overdue == 0 && s.soon == 0) return
        val title = if (s.today.isEmpty()) t("วันนี้ไม่มีงวดครบกำหนด", "Nothing due today")
            else t("วันนี้ต้องเก็บ ${s.today.size} คน", "Collect from ${s.today.size} today")
        val total = if (s.today.isEmpty()) "" else t(" รวม ฿", " · ฿") + money0(s.today.fold(Calc.ZERO) { a, w -> a + w.amount })
        fun names(l: List<Who>) = l.take(5).joinToString(" · ") { it.name + if (it.amount.signum() > 0) " ฿" + money0(it.amount) else "" } + if (l.size > 5) t(" และอีก ${l.size - 5} คน", " +${l.size - 5}") else ""
        val rest = listOfNotNull(
            if (s.promised.isNotEmpty()) t("นัดจ่ายวันนี้ ${s.promised.size} คน", "${s.promised.size} promised today") else null,
            if (s.overdue > 0) t("ค้างเก่า ${s.overdue} คน", "${s.overdue} overdue") else null,
            if (s.soon > 0) t("ใกล้ครบ ${s.soon} คน", "${s.soon} due soon") else null).joinToString(" · ")
        val text = listOf(names(s.today), if (s.promised.isNotEmpty()) t("นัดไว้: ", "Promised: ") + names(s.promised) else "", rest).filter { it.isNotBlank() }.joinToString("\n")
        // หน้าจอล็อก: บอกแค่จำนวนคน ไม่มีชื่อและยอด
        val locked = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(rest).build()
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title + total)
            .setContentText(text.substringBefore("\n"))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(locked)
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
