package com.studycortex.pro.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.studycortex.pro.MainActivity
import com.studycortex.pro.StudyCortexApplication
import com.studycortex.pro.data.preferences.ReminderPreferences
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class DailyReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as StudyCortexApplication
        val reminder = app.preferences.getReminderPrefs()
        if (!reminder.enabled) return Result.success()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val today = LocalDate.now()
        val todayStr = NormalizationEngine.formatLocalDate(today)
        val snap = app.repository.getSnapshot()

        val dueRevCount = snap.revisions.count { it.status == "DUE" && it.scheduledDate <= todayStr }
        val urgentExam = ExamReadinessEngine.partitionExams(snap.exams, today).upcoming
            .firstOrNull { !it.invalidDate && it.days in 0..7 }

        if (dueRevCount == 0 && urgentExam == null) return Result.success()

        val parts = mutableListOf<String>()
        if (dueRevCount > 0) parts.add("$dueRevCount active recall revision(s) due")
        if (urgentExam != null) {
            val whenTxt = if (urgentExam.days == 0) "TODAY" else "in ${urgentExam.days}d"
            parts.add("${urgentExam.exam.name} is $whenTxt")
        }

        ensureChannel(applicationContext)
        val tapIntent = PendingIntent.getActivity(
            applicationContext,
            901,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("StudyCORTEX Daily Brief")
            .setContentText(parts.joinToString(" • "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(parts.joinToString("\n• ", prefix = "• ")))
            .setContentIntent(tapIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, notif)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "studycortex_daily_reminder"
        const val CHANNEL_ID = "studycortex_daily_reminders"
        private const val NOTIF_ID = 4301

        private fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Daily Study Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily brief for due revisions and upcoming exams within 7 days"
            }
            nm.createNotificationChannel(ch)
        }

        fun scheduleOrCancel(context: Context, prefs: ReminderPreferences) {
            val wm = WorkManager.getInstance(context)
            if (!prefs.enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val now = LocalDateTime.now()
            var nextRun = now.withHour(prefs.hour).withMinute(prefs.minute).withSecond(0).withNano(0)
            if (!nextRun.isAfter(now)) {
                nextRun = nextRun.plusDays(1)
            }
            val initialDelayMin = Duration.between(now, nextRun).toMinutes().coerceAtLeast(1L)
            val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMin, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
