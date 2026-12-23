package com.studycortex.pro.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.studycortex.pro.MainActivity
import com.studycortex.pro.StudyCortexApplication
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.model.ActiveStudySessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android 14/15-safe specialUse foreground study timer service.
 * Uses native Chronometer (~0% CPU background wakeups!) instead of polling every second.
 */
class StudyTimerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as StudyCortexApplication
        when (intent?.action) {
            ACTION_SYNC -> {
                serviceScope.launch {
                    val active = app.preferences.getActiveSession()
                    if (active == null) {
                        stopSelfSafely()
                    } else {
                        showForegroundNotification(active)
                    }
                }
            }
            ACTION_TOGGLE_PAUSE -> {
                serviceScope.launch {
                    val active = app.preferences.getActiveSession() ?: return@launch
                    val nowWall = System.currentTimeMillis()
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val bootId = currentBootId(app)
                    val updated = if (active.isPaused) {
                        active.copy(
                            isPaused = false,
                            lastResumeWallMs = nowWall,
                            lastResumeElapsedRealtimeMs = nowElapsed,
                            bootId = bootId
                        )
                    } else {
                        val elapsed = active.computeElapsedSeconds(nowWall, nowElapsed, bootId)
                        active.copy(
                            isPaused = true,
                            accumulatedSeconds = elapsed
                        )
                    }
                    app.preferences.setActiveSession(updated)
                    showForegroundNotification(updated)
                }
            }
            ACTION_STOP -> {
                stopSelfSafely()
            }
            else -> {
                serviceScope.launch {
                    val active = app.preferences.getActiveSession()
                    if (active != null) showForegroundNotification(active)
                    else stopSelfSafely()
                }
            }
        }
        return START_STICKY
    }

    private fun showForegroundNotification(session: ActiveStudySessionState) {
        val app = application as StudyCortexApplication
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val elapsedSec = session.computeElapsedSeconds(nowWall, nowElapsed, currentBootId(app))
        val notification = buildNotification(session, elapsedSec, nowWall)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Api34Impl.startSpecialUse(this, NOTIF_ID, notification)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (_: Exception) {
            // Gracefully ignore if OS denies notification/foreground privilege
            stopSelf()
        }
    }

    private fun buildNotification(
        session: ActiveStudySessionState,
        elapsedSec: Long,
        nowWall: Long
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = PendingIntent.getService(
            this, 1,
            Intent(this, StudyTimerForegroundService::class.java).apply { action = ACTION_TOGGLE_PAUSE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val completeIntent = PendingIntent.getActivity(
            this, 2,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_COMPLETE_TIMER, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusTitle = if (session.isPaused) {
            "PAUSED • ${session.subj} — ${session.topic}"
        } else {
            "${session.subj} — ${session.topic}"
        }
        val statusText = if (session.isPaused) {
            "Elapsed: ${NormalizationEngine.formatTimerSeconds(elapsedSec)} (Paused)"
        } else {
            "Planned: ${session.plannedMin}m • Tap Complete to log"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(statusTitle)
            .setContentText(statusText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, if (session.isPaused) "Resume" else "Pause", pauseIntent)
            .addAction(0, "Complete", completeIntent)

        if (!session.isPaused) {
            builder.setWhen(nowWall - (elapsedSec * 1000L))
            builder.setShowWhen(true)
            builder.setUsesChronometer(true)
        } else {
            builder.setUsesChronometer(false)
            builder.setShowWhen(false)
        }
        return builder.build()
    }

    private fun stopSelfSafely() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        stopSelf()
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Active Study Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live lock-screen stopwatch for your active StudyCORTEX session"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private object Api34Impl {
        fun startSpecialUse(service: Service, id: Int, notification: Notification) {
            service.startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        }
    }

    companion object {
        const val CHANNEL_ID = "studycortex_active_timer"
        const val NOTIF_ID = 4201
        const val ACTION_SYNC = "com.studycortex.pro.TIMER_SYNC"
        const val ACTION_TOGGLE_PAUSE = "com.studycortex.pro.TIMER_TOGGLE_PAUSE"
        const val ACTION_STOP = "com.studycortex.pro.TIMER_STOP"
        const val EXTRA_COMPLETE_TIMER = "extra_complete_timer"

        fun currentBootId(context: Context): Int {
            return try {
                Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
            } catch (_: Exception) {
                -1
            }
        }

        fun sync(context: Context) {
            try {
                val intent = Intent(context, StudyTimerForegroundService::class.java).apply {
                    action = ACTION_SYNC
                }
                androidx.core.content.ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // UI/DataStore timer keeps working even if OS blocks background FGS start
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, StudyTimerForegroundService::class.java))
            } catch (_: Exception) {}
        }
    }
}
