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
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jaben.tools.MainActivity
import com.jaben.tools.R
import com.jaben.tools.data.AppLogManager
import com.jaben.tools.data.AppShortcutHelper
import com.jaben.tools.data.NotificationPreferences
import com.jaben.tools.tools.git.BuildMonitorManager

class BuildMonitorService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private val tickerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            isRunning = false
            tickerJob?.cancel()
            tickerJob = null
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        isRunning = true
        val extraStartMs = intent?.getLongExtra(EXTRA_START_TIME_MS, 0L) ?: 0L
        if (extraStartMs > 0L) {
            sessionStartTimeMs = extraStartMs
        } else if (sessionStartTimeMs <= 0L) {
            sessionStartTimeMs = System.currentTimeMillis()
        }
        val subtitle = intent?.getStringExtra(EXTRA_SUBTITLE) ?: lastSubtitle
        val notif = buildNotification(this, subtitle)
        if (Build.VERSION.SDK_INT >= 36) {
            val canPromoted = NotificationPreferences.canPostPromotedNotifications(this)
            val hasChar = runCatching { notif.hasPromotableCharacteristics() }.getOrDefault(false)
            AppLogManager.log("BuildMonitorService", "启动流体云监听: canPromoted=$canPromoted, hasPromotableCharacteristics=$hasChar")
        }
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
        startTicker()
        if (intent == null) {
            AppLogManager.log("BuildMonitorService", "系统重启监听服务，恢复构建轮询")
            BuildMonitorManager.resumeFromServiceRestart(applicationContext)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        tickerJob?.cancel()
        tickerJob = null
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = tickerScope.launch {
            while (isActive && isRunning) {
                delay(1000L)
                if (!isRunning) break
                refreshIfRunning(applicationContext)
            }
        }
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

    companion object {
        private const val CHANNEL_ID = "jools_build_monitor_live_v4"
        private const val NOTIF_ID = 90421
        private const val TEST_NOTIF_ID = 90422
        private const val ACTION_STOP = "com.jaben.tools.action.STOP_BUILD_MONITOR"
        private const val EXTRA_SUBTITLE = "extra_subtitle"
        private const val EXTRA_START_TIME_MS = "extra_start_time_ms"
        private const val WAKE_LOCK_TAG = "Jools:BuildMonitorWakeLock"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var lastSubtitle: String = "工作流构建\n正在监听构建状态"
        private var lastNotifiedProgress: Int = -1

        @Volatile
        private var sessionStartTimeMs: Long = System.currentTimeMillis()

        private fun shortChipTextFor(subtitle: String): String {
            return when {
                subtitle.contains("完成") || subtitle.contains("成功") -> "已完成"
                else -> "构建中"
            }
        }

        private fun progressFor(subtitle: String): Int {
            if (subtitle.contains("完成") || subtitle.contains("成功")) return 100
            val elapsedSec = ((System.currentTimeMillis() - sessionStartTimeMs) / 1000L).coerceAtLeast(0L)
            return ((elapsedSec * 95L) / 800L).toInt().coerceIn(0, 95)
        }

        private fun resolveSystemAccentColor(context: Context): Int {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                val resId = if (night) android.R.color.system_accent1_200 else android.R.color.system_accent1_500
                return ContextCompat.getColor(context, resId)
            }
            return ContextCompat.getColor(context, R.color.ic_bg_base)
        }

        private fun createEndDotIcon(color: Int): Icon {
            val size = 24
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }
            canvas.drawCircle(size / 2f, size / 2f, size * 0.34f, paint)
            return Icon.createWithBitmap(bmp)
        }

        private fun ensureChannel(context: Context): NotificationManager {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { nm.deleteNotificationChannel("jools_build_monitor_live_v3") }
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "构建实时监听（流体云）",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "工作流构建期间保持实时活动状态（适配 ColorOS 流体云 / Android 16 实时更新）"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                }
                nm.createNotificationChannel(ch)
            }
            return nm
        }

        private fun buildNotification(context: Context, subtitle: String, forcedProgress: Int? = null): Notification {
            lastSubtitle = subtitle
            ensureChannel(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse("jools://shortcut/tool/pushgit?openHistory=true")
                putExtra(AppShortcutHelper.EXTRA_SHORTCUT_ROUTE, "tool/pushgit?openHistory=true")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                NOTIF_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val useFluidCloud = NotificationPreferences.isFluidCloudEnabled(context)
            val progress = forcedProgress ?: progressFor(subtitle)
            lastNotifiedProgress = progress
            val chipText = shortChipTextFor(subtitle)
            val startTime = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(sessionStartTimeMs))
            val dynamicTitle = "PushGit $chipText · $startTime"
            val parts = subtitle.split("\n", limit = 2)
            val buildName = parts.getOrNull(0)?.trim().orEmpty().ifEmpty { "工作流构建" }
                .replace(Regex("\\s{2,}"), " ")
                .trim()
            val descLine = parts.getOrNull(1)?.trim().orEmpty()
            val statusLine = if (descLine.isNotEmpty()) descLine else chipText
            val formattedBody = "$buildName · $statusLine"
            val systemAccent = resolveSystemAccentColor(context)
            if (Build.VERSION.SDK_INT >= 36 && useFluidCloud) {
                val progressStyle = Notification.ProgressStyle()
                    .setStyledByProgress(true)
                    .setProgressSegments(
                        listOf(Notification.ProgressStyle.Segment(100).setColor(systemAccent))
                    )
                    .setProgressIndeterminate(false)
                    .setProgress(progress)
                    .setProgressTrackerIcon(null)
                val builder = Notification.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_jools)
                    .setColor(systemAccent)
                    .setContentTitle(dynamicTitle)
                    .setContentText(formattedBody)
                    .setStyle(progressStyle)
                    .setContentIntent(pi)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setWhen(sessionStartTimeMs)
                    .setCategory(Notification.CATEGORY_PROGRESS)
                    .setShortCriticalText(chipText)


                runCatching {
                    val m = Notification.Builder::class.java.getMethod(
                        "setRequestPromotedOngoing",
                        Boolean::class.javaPrimitiveType
                    )
                    m.invoke(builder, true)
                }

                val extras = Bundle().apply {
                    putBoolean("android.requestPromotedOngoing", true)
                }
                builder.addExtras(extras)
                val built = builder.build()
                built.flags = built.flags or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_ONLY_ALERT_ONCE
                return built
            }
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_jools)
                .setColor(systemAccent)
                .setContentTitle(dynamicTitle)
                .setContentText(formattedBody)
                .setStyle(NotificationCompat.BigTextStyle().bigText(formattedBody))
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setWhen(sessionStartTimeMs)
                .setProgress(100, progress, false)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
        }

        fun postTestLiveUpdate(context: Context): String {
            sessionStartTimeMs = System.currentTimeMillis()
            val nm = ensureChannel(context)
            val notif = buildNotification(context, "#测试 · Jools Release\nmain 分支构建中", forcedProgress = 55)
            nm.notify(TEST_NOTIF_ID, notif)
            val canPromoted = NotificationPreferences.canPostPromotedNotifications(context)
            val hasChar = if (Build.VERSION.SDK_INT >= 36) {
                runCatching {
                    val m = Notification::class.java.getMethod("hasPromotableCharacteristics")
                    (m.invoke(notif) as? Boolean) ?: false
                }.getOrDefault(false)
            } else false
            return when {
                Build.VERSION.SDK_INT < 36 -> "已发送兼容模式实时通知（当前系统低于 Android 16）"
                !canPromoted -> "已发送通知，但系统「实时更新/流体云」权限未开启，请点击上方按钮开启"
                hasChar -> "已发送流体云实时通知（特征校验通过）"
                else -> "已发送实时通知（请检查通知栏或锁屏显示）"
            }
        }

        fun refreshIfRunning(context: Context) {
            if (!isRunning) return
            updateSubtitle(context, lastSubtitle)
        }

        fun start(context: Context, subtitle: String = "工作流构建\n正在监听构建状态", startTimeMs: Long? = null) {
            val resolvedStartMs = startTimeMs?.takeIf { it > 0L }
            if (isRunning) {
                updateSubtitle(context, subtitle, resolvedStartMs)
                return
            }
            sessionStartTimeMs = resolvedStartMs ?: System.currentTimeMillis()
            val intent = Intent(context, BuildMonitorService::class.java).apply {
                putExtra(EXTRA_SUBTITLE, subtitle)
                if (resolvedStartMs != null) {
                    putExtra(EXTRA_START_TIME_MS, resolvedStartMs)
                }
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure {
                AppLogManager.log("BuildMonitorService", "启动前台服务失败: ${it.message}")
            }
        }

        fun updateSubtitle(context: Context, subtitle: String, startTimeMs: Long? = null) {
            if (!isRunning) return
            val validStart = startTimeMs?.takeIf { it > 0L }
            val startChanged = validStart != null && validStart != sessionStartTimeMs
            if (startChanged) {
                sessionStartTimeMs = validStart!!
            }
            val nextProgress = progressFor(subtitle)
            if (!startChanged && subtitle == lastSubtitle && kotlin.math.abs(nextProgress - lastNotifiedProgress) < 2) return
            runCatching {
                val nm = ensureChannel(context)
                nm.notify(NOTIF_ID, buildNotification(context, subtitle))
            }
        }

        fun stop(context: Context) {
            isRunning = false
            val intent = Intent(context, BuildMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
