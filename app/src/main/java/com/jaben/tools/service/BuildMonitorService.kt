package com.jaben.tools.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jaben.tools.MainActivity
import com.jaben.tools.R
import com.jaben.tools.data.AppShortcutHelper
import com.jaben.tools.tools.git.BuildMonitorManager

class BuildMonitorService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val subtitle = intent?.getStringExtra(EXTRA_SUBTITLE) ?: "正在持续监听工作流构建状态..."
        val notif = buildNotification(subtitle)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }
        acquireWakeLock()
        if (intent == null) {
            BuildMonitorManager.resumeIfSavedConfig(applicationContext)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld != true) {
                wakeLock?.acquire(30 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    private fun buildNotification(subtitle: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "构建后台监听",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "工作流构建期间保持后台状态监听"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("jools://shortcut/tool/pushgit")
            putExtra(AppShortcutHelper.EXTRA_SHORTCUT_ROUTE, "tool/pushgit")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            NOTIF_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_jools)
            .setColor(ContextCompat.getColor(this, R.color.ic_bg_base))
            .setContentTitle("PushGit 构建监听中")
            .setContentText(subtitle)
            .setContentIntent(pi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "jools_build_monitor_fg"
        private const val NOTIF_ID = 90421
        private const val ACTION_STOP = "com.jaben.tools.action.STOP_BUILD_MONITOR"
        private const val EXTRA_SUBTITLE = "extra_subtitle"
        private const val WAKE_LOCK_TAG = "Jools:BuildMonitorWakeLock"

        fun start(context: Context, subtitle: String = "正在持续监听工作流构建状态...") {
            val intent = Intent(context, BuildMonitorService::class.java).apply {
                putExtra(EXTRA_SUBTITLE, subtitle)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BuildMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
