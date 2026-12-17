package com.jaben.tools.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.text.format.Formatter
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jaben.tools.MainActivity
import com.jaben.tools.R
import com.jaben.tools.data.AppLogManager
import com.jaben.tools.data.AppShortcutHelper
import com.jaben.tools.tools.downloader.MultiDownloadStatus
import com.jaben.tools.tools.downloader.MultiDownloadTask
import com.jaben.tools.tools.downloader.UniversalDownloaderEngine

class DownloaderForegroundService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun enterForegroundSafely(notif: Notification): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID_PROGRESS,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIF_ID_PROGRESS, notif)
            }
            foregroundStarted = true
            pendingStartForeground = false
            true
        }.getOrElse { err ->
            pendingStartForeground = false
            isRunning = false
            AppLogManager.log("DownloaderService", "startForeground 异常: ${err.message}")
            false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val notif = buildProgressNotification(
            context = this,
            title = lastTitle,
            text = lastText,
            progress = lastProgress,
            indeterminate = lastIndeterminate
        )
        // 若此前调用了 startForegroundService，必须先完成一次 startForeground 契约再停止，防止 Android 8+ 抛 ForegroundServiceDidNotStartInTimeException 闪退
        if (action == ACTION_STOP || action == ACTION_PAUSE_ALL || !shouldStayRunning) {
            if (action == ACTION_PAUSE_ALL) {
                UniversalDownloaderEngine.peekInstance()?.pauseAllActive()
            }
            if (pendingStartForeground && !foregroundStarted) {
                enterForegroundSafely(notif)
            }
            isRunning = false
            foregroundStarted = false
            pendingStartForeground = false
            shouldStayRunning = false
            releaseLocks()
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        if (!enterForegroundSafely(notif)) {
            stopSelf()
            return START_NOT_STICKY
        }
        isRunning = true
        acquireLocks()
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        foregroundStarted = false
        pendingStartForeground = false
        releaseLocks()
        super.onDestroy()
    }

    private fun acquireLocks() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld != true) {
                wakeLock?.acquire(2 * 60 * 60 * 1000L)
            }
        }
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            if (wifiLock == null) {
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, WIFI_LOCK_TAG).apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld != true) {
                wifiLock?.acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
    }

    companion object {
        private const val CHANNEL_PROGRESS_ID = "jools_downloader_progress_v1"
        private const val CHANNEL_RESULT_ID = "jools_downloader_result_v1"
        private const val NOTIF_ID_PROGRESS = 21041
        private const val ACTION_STOP = "com.jaben.tools.action.DOWNLOADER_FG_STOP"
        private const val ACTION_PAUSE_ALL = "com.jaben.tools.action.DOWNLOADER_FG_PAUSE_ALL"
        private const val WAKE_LOCK_TAG = "Jools:DownloaderWakeLock"
        private const val WIFI_LOCK_TAG = "Jools:DownloaderWifiLock"

        @Volatile
        private var isRunning: Boolean = false
        @Volatile
        private var foregroundStarted: Boolean = false
        @Volatile
        private var pendingStartForeground: Boolean = false
        @Volatile
        private var shouldStayRunning: Boolean = false
        @Volatile
        private var lastTitle: String = "下载器后台运行中"
        @Volatile
        private var lastText: String = "正在准备下载..."
        @Volatile
        private var lastProgress: Int = 0
        @Volatile
        private var lastIndeterminate: Boolean = true
        @Volatile
        private var lastNotifyUpdateMs: Long = 0L

        private fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        private fun ensureChannels(context: Context): NotificationManager {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val progressCh = NotificationChannel(
                    CHANNEL_PROGRESS_ID,
                    "文件下载进度",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "在状态栏显示下载进度并保持后台持续下载"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                }
                val resultCh = NotificationChannel(
                    CHANNEL_RESULT_ID,
                    "文件下载结果",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "文件下载完成或失败时发送提醒"
                    setShowBadge(true)
                }
                nm.createNotificationChannel(progressCh)
                nm.createNotificationChannel(resultCh)
            }
            return nm
        }

        private fun createOpenDownloaderIntent(context: Context, requestCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse("jools://shortcut/tool/downloader")
                putExtra(AppShortcutHelper.EXTRA_SHORTCUT_ROUTE, "tool/downloader")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildProgressNotification(
            context: Context,
            title: String,
            text: String,
            progress: Int,
            indeterminate: Boolean
        ): Notification {
            ensureChannels(context)
            val openPi = createOpenDownloaderIntent(context, NOTIF_ID_PROGRESS)
            val pauseIntent = Intent(context, DownloaderForegroundService::class.java).apply {
                action = ACTION_PAUSE_ALL
            }
            val pausePi = PendingIntent.getService(
                context,
                NOTIF_ID_PROGRESS + 1,
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return NotificationCompat.Builder(context, CHANNEL_PROGRESS_ID)
                .setSmallIcon(R.drawable.ic_stat_jools)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setProgress(100, progress.coerceIn(0, 100), indeterminate)
                .addAction(0, "全部暂停", pausePi)
                .build()
        }

        fun syncProgress(context: Context, tasks: List<MultiDownloadTask>, forceUpdate: Boolean = false) {
            val active = tasks.filter { it.status == MultiDownloadStatus.DOWNLOADING }
            if (active.isEmpty()) {
                stop(context)
                return
            }

            val totalKnown = active.filter { it.totalBytes > 0L }
            val sumTotal = totalKnown.sumOf { it.totalBytes }
            val sumDownloaded = totalKnown.sumOf { it.downloadedBytes }
            val totalSpeed = active.sumOf { it.speedBytesPerSec }
            val speedText = if (totalSpeed > 0L) "${Formatter.formatShortFileSize(context, totalSpeed)}/s" else "连接中..."

            val first = active.first()
            val title = if (active.size == 1) {
                "正在下载 · ${first.fileName}"
            } else {
                "正在下载 ${active.size} 个文件 · ${first.fileName}"
            }

            val indeterminate = sumTotal <= 0L
            val progress = if (!indeterminate) {
                ((sumDownloaded * 100L) / sumTotal).toInt().coerceIn(0, 100)
            } else {
                0
            }

            val text = if (!indeterminate) {
                val dlStr = Formatter.formatShortFileSize(context, sumDownloaded)
                val totStr = Formatter.formatShortFileSize(context, sumTotal)
                "$progress% · $dlStr / $totStr · $speedText"
            } else {
                val dlAny = active.sumOf { it.downloadedBytes }
                if (dlAny > 0L) {
                    "已下载 ${Formatter.formatShortFileSize(context, dlAny)} · $speedText"
                } else {
                    speedText
                }
            }

            lastTitle = title
            lastText = text
            lastProgress = progress
            lastIndeterminate = indeterminate

            shouldStayRunning = true
            if (!isRunning && !pendingStartForeground) {
                isRunning = true
                pendingStartForeground = true
                lastNotifyUpdateMs = System.currentTimeMillis()
                val intent = Intent(context, DownloaderForegroundService::class.java)
                runCatching {
                    ContextCompat.startForegroundService(context, intent)
                }.onFailure {
                    isRunning = false
                    pendingStartForeground = false
                    shouldStayRunning = false
                    AppLogManager.log("DownloaderService", "启动下载前台服务失败: ${it.message}")
                }
                return
            }

            val now = System.currentTimeMillis()
            if (!forceUpdate && now - lastNotifyUpdateMs < 700L) return
            lastNotifyUpdateMs = now

            if (!hasNotificationPermission(context)) return
            runCatching {
                val nm = ensureChannels(context)
                nm.notify(
                    NOTIF_ID_PROGRESS,
                    buildProgressNotification(context, title, text, progress, indeterminate)
                )
            }
        }

        fun notifyTaskResult(context: Context, task: MultiDownloadTask) {
            if (!hasNotificationPermission(context)) return
            val isSuccess = task.status == MultiDownloadStatus.COMPLETED
            val isFailed = task.status == MultiDownloadStatus.FAILED
            if (!isSuccess && !isFailed) return

            runCatching {
                val nm = ensureChannels(context)
                val notifId = 22000 + (task.id.hashCode() and 0x0FFF)
                val openPi = createOpenDownloaderIntent(context, notifId)
                val title = if (isSuccess) "下载完成" else "下载失败"
                val content = if (isSuccess) {
                    val sizeStr = if (task.downloadedBytes > 0L) {
                        " (${Formatter.formatShortFileSize(context, task.downloadedBytes)})"
                    } else ""
                    "${task.fileName}$sizeStr"
                } else {
                    "${task.fileName}：${task.errorMessage ?: "下载出错"}"
                }

                val notif = NotificationCompat.Builder(context, CHANNEL_RESULT_ID)
                    .setSmallIcon(R.drawable.ic_stat_jools)
                    .setContentTitle(title)
                    .setContentText(content)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(content))
                    .setContentIntent(openPi)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
                nm.notify(notifId, notif)
            }
        }

        fun stop(context: Context) {
            shouldStayRunning = false
            if (!isRunning && !pendingStartForeground) return
            // 若 startForegroundService 仍在异步启动队列中，交由 onStartCommand 满足契约后自行 stopSelf()，禁止直接 stopService 造成系统杀进程闪退
            if (pendingStartForeground && !foregroundStarted) return
            isRunning = false
            foregroundStarted = false
            val intent = Intent(context, DownloaderForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
