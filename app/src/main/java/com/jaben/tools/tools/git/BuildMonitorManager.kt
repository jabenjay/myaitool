package com.jaben.tools.tools.git

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jaben.tools.MainActivity
import com.jaben.tools.R
import com.jaben.tools.data.AppLogManager
import com.jaben.tools.data.NotificationPreferences
import com.jaben.tools.data.AppShortcutHelper
import com.jaben.tools.service.BuildMonitorService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

object BuildMonitorManager {
    private const val PREFS_NAME = "jools_build_monitor_prefs"
    private const val KEY_RUN_STATES = "run_states_json"
    private const val KEY_MONITOR_UNTIL = "monitor_until_ms"
    private const val KEY_MONITOR_REPO = "monitor_repo"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastKnownRunStates = ConcurrentHashMap<Long, String>()
    private val gracePollsRemaining = AtomicInteger(0)

    @Volatile
    private var hasLoadedPersisted = false
    @Volatile
    private var pollJob: Job? = null
    @Volatile
    private var currentPat: String = ""
    @Volatile
    private var currentRepo: String = ""

    private fun ensureLoaded(appCtx: Context) {
        if (hasLoadedPersisted) return
        synchronized(this) {
            if (hasLoadedPersisted) return
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_RUN_STATES, "").orEmpty()
            if (raw.isNotBlank()) {
                runCatching {
                    val obj = JSONObject(raw)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val id = k.toLongOrNull() ?: continue
                        lastKnownRunStates[id] = obj.optString(k)
                    }
                }
            }
            hasLoadedPersisted = true
        }
    }

    private fun persistStates(appCtx: Context) {
        runCatching {
            val sorted = lastKnownRunStates.entries
                .sortedByDescending { it.key }
                .take(40)
            val obj = JSONObject()
            sorted.forEach { (k, v) -> obj.put(k.toString(), v) }
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_RUN_STATES, obj.toString())
                .apply()
        }
    }

    private fun setMonitoringWindow(appCtx: Context, repo: String, durationMs: Long) {
        runCatching {
            val until = if (durationMs > 0L) System.currentTimeMillis() + durationMs else 0L
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_MONITOR_UNTIL, until)
                .putString(KEY_MONITOR_REPO, repo)
                .apply()
        }
    }

    private fun nowTimeStr(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    private fun parseIsoUtcMs(iso: String): Long? {
        if (iso.isBlank()) return null
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.parse(iso)?.time
        }.getOrNull()
    }

    private fun resolveRunStartTimeMs(run: WorkflowRunInfo?): Long? {
        if (run == null) return null
        val startIso = run.runStartedAt.ifBlank { run.createdAt }
        return parseIsoUtcMs(startIso)
    }

    private fun formatActiveSubtitle(run: WorkflowRunInfo): String {
        val desc = when (run.status) {
            "queued", "waiting", "pending", "requested" -> "${run.branch} 分支排队中"
            else -> "${run.branch} 分支构建中"
        }
        return "#${run.runNumber} · ${run.name}\n$desc"
    }

    private fun normalizeStateKey(status: String, conclusion: String): String = when (status) {
        "queued", "waiting", "pending", "requested" -> "queued"
        "in_progress" -> "in_progress"
        "completed" -> "completed:$conclusion"
        else -> "$status:$conclusion"
    }

    private fun formatStatusBody(stateKey: String, branch: String): String {
        val label = when {
            stateKey == "queued" -> "工作流排队中"
            stateKey == "in_progress" -> "工作流构建中"
            stateKey == "completed:success" -> "工作流构建成功"
            stateKey == "completed:failure" -> "工作流构建失败"
            stateKey == "completed:cancelled" -> "工作流已取消"
            stateKey == "completed:timed_out" -> "工作流构建超时"
            stateKey.startsWith("completed:") -> "工作流已完成"
            else -> "状态更新"
        }
        return "$label（$branch）"
    }

    fun onRunsObserved(
        context: Context,
        pat: String,
        repo: String,
        runs: List<WorkflowRunInfo>
    ) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        var changed = false
        if (runs.isNotEmpty()) {
            val hadAnyHistory = lastKnownRunStates.isNotEmpty()
            runs.forEach { r ->
                val newKey = normalizeStateKey(r.status, r.conclusion)
                val oldKey = lastKnownRunStates[r.id]
                if (oldKey != newKey) {
                    val shouldNotify = if (oldKey != null) {
                        true
                    } else if (!hadAnyHistory) {
                        // First time ever seeing any runs: only notify if actively running/queued
                        r.status != "completed"
                    } else {
                        // New run appeared after prior history: notify even if it already completed quickly
                        r.status != "completed" || r.conclusion == "failure" || r.conclusion == "cancelled" || r.conclusion == "timed_out"
                    }
                    if (shouldNotify) {
                        AppLogManager.log("BuildMonitor", "#${r.runNumber} ${r.name}: $oldKey -> $newKey")
                        sendNotification(
                            context = appCtx,
                            runId = r.id,
                            stateKey = newKey,
                            title = "#${r.runNumber} · ${r.name}",
                            body = formatStatusBody(newKey, r.branch)
                        )
                    }
                    lastKnownRunStates[r.id] = newKey
                    changed = true
                }
            }
            if (changed) {
                persistStates(appCtx)
            }
        }
        val activeRun = runs.firstOrNull { it.status != "completed" }
        if (activeRun != null && pat.isNotBlank() && repo.isNotBlank()) {
            ensurePolling(appCtx, pat, repo, gracePolls = 0, initialRun = activeRun)
        }
    }

    fun resumeIfSavedConfig(context: Context) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val engine = PushGitEngine(appCtx)
        val pat = engine.loadSavedToken()
        val repo = engine.loadSavedRepo()
        if (pat.isBlank() || repo.isBlank()) return
        scope.launch {
            val runs = withTimeoutOrNull(20_000L) {
                engine.listWorkflowRuns(pat, repo).getOrNull()
            } ?: return@launch
            onRunsObserved(appCtx, pat, repo, runs)
        }
    }

    fun resumeFromServiceRestart(context: Context) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val engine = PushGitEngine(appCtx)
        val pat = engine.loadSavedToken()
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedRepo = prefs.getString(KEY_MONITOR_REPO, "").orEmpty().ifBlank { engine.loadSavedRepo() }
        val monitorUntil = prefs.getLong(KEY_MONITOR_UNTIL, 0L)
        if (pat.isBlank() || savedRepo.isBlank()) {
            BuildMonitorService.stop(appCtx)
            return
        }
        val remainingMs = monitorUntil - System.currentTimeMillis()
        val grace = if (remainingMs > 0L) ((remainingMs / 4500L).toInt()).coerceIn(1, 24) else 2
        ensurePolling(appCtx, pat, savedRepo, gracePolls = grace)
    }

    fun startMonitoringAfterDispatch(
        context: Context,
        pat: String,
        repo: String
    ) {
        if (pat.isBlank() || repo.isBlank()) return
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        setMonitoringWindow(appCtx, repo, 3 * 60 * 1000L)
        AppLogManager.log("BuildMonitor", "触发工作流后启动后台实时监听: $repo")
        ensurePolling(appCtx, pat, repo, gracePolls = 24)
    }

    @Synchronized
    private fun ensurePolling(
        appCtx: Context,
        pat: String,
        repo: String,
        gracePolls: Int,
        initialRun: WorkflowRunInfo? = null
    ) {
        currentPat = pat
        currentRepo = repo
        if (gracePolls > 0) {
            val prev = gracePollsRemaining.get()
            if (gracePolls > prev) {
                gracePollsRemaining.set(gracePolls)
            }
        }
        val initialSubtitle = initialRun?.let { formatActiveSubtitle(it) } ?: "$repo\n等待工作流启动"
        val initialStartMs = resolveRunStartTimeMs(initialRun)
        if (pollJob?.isActive == true) {
            if (NotificationPreferences.isBuildMonitorServiceEnabled(appCtx)) {
                if (!BuildMonitorService.isRunning) {
                    BuildMonitorService.start(appCtx, initialSubtitle, initialStartMs)
                } else if (initialRun != null) {
                    BuildMonitorService.updateSubtitle(appCtx, initialSubtitle, initialStartMs)
                }
            }
            return
        }
        if (NotificationPreferences.isBuildMonitorServiceEnabled(appCtx)) {
            BuildMonitorService.start(appCtx, initialSubtitle, initialStartMs)
        }
        pollJob = scope.launch {
            try {
                val engine = PushGitEngine(appCtx)
                var consecutiveErrors = 0
                while (true) {
                    delay(4500)
                    val activePat = currentPat.ifBlank { engine.loadSavedToken() }
                    val activeRepo = currentRepo.ifBlank { engine.loadSavedRepo() }
                    if (activePat.isBlank() || activeRepo.isBlank()) break

                    val runs = try {
                        withTimeoutOrNull(25_000L) {
                            engine.listWorkflowRuns(activePat, activeRepo).getOrNull()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        AppLogManager.log("BuildMonitor", "探测构建状态异常: ${t.message}")
                        null
                    }
                    if (runs != null) {
                        consecutiveErrors = 0
                        onRunsObserved(appCtx, activePat, activeRepo, runs)
                        val activeRun = runs.firstOrNull { it.status != "completed" }
                        if (activeRun != null) {
                            gracePollsRemaining.set(0)
                            setMonitoringWindow(appCtx, activeRepo, 5 * 60 * 1000L)
                            BuildMonitorService.updateSubtitle(
                                appCtx,
                                formatActiveSubtitle(activeRun),
                                resolveRunStartTimeMs(activeRun)
                            )
                        } else if (gracePollsRemaining.get() > 0) {
                            val left = gracePollsRemaining.decrementAndGet()
                            BuildMonitorService.updateSubtitle(
                                appCtx,
                                "$activeRepo\n等待工作流启动"
                            )
                        } else {
                            AppLogManager.log("BuildMonitor", "无活跃构建任务，停止后台监听")
                            break
                        }
                    } else {
                        consecutiveErrors++
                        AppLogManager.log("BuildMonitor", "轮询 GitHub Actions 失败 ($consecutiveErrors/12)")
                        BuildMonitorService.updateSubtitle(
                            appCtx,
                            "$activeRepo\n网络探测重试中"
                        )
                        if (gracePollsRemaining.get() > 0) {
                            gracePollsRemaining.decrementAndGet()
                        } else if (consecutiveErrors >= 12) {
                            AppLogManager.log("BuildMonitor", "连续探测失败达到上限，停止后台监听")
                            break
                        }
                    }
                }
            } finally {
                pollJob = null
                setMonitoringWindow(appCtx, "", 0L)
                BuildMonitorService.stop(appCtx)
            }
        }
    }

    private fun sendNotification(
        context: Context,
        runId: Long,
        stateKey: String,
        title: String,
        body: String
    ) {
        if (!NotificationPreferences.isBuildStatusAlertsEnabled(context)) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            AppLogManager.log("BuildMonitor", "缺少通知权限，无法发送: $title - $body")
            return
        }
        val channelId = "jools_build_status_v2"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "构建状态通知", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "PushGit 工作流构建状态通知"
                enableVibration(true)
            }
            nm.createNotificationChannel(ch)
        }
        val route = "tool/pushgit?openHistory=true&runId=$runId"
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("jools://shortcut/$route")
            putExtra(AppShortcutHelper.EXTRA_SHORTCUT_ROUTE, route)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val notifId = ((runId.toString() + ":" + stateKey).hashCode() and 0x7FFFFFFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val largeIcon = runCatching {
            BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
        }.getOrNull()

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_jools)
            .setColor(ContextCompat.getColor(context, R.color.ic_bg_base))
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (largeIcon != null) {
            builder.setLargeIcon(largeIcon)
        }
        nm.notify(notifId, builder.build())
    }
}
