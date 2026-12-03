package com.jaben.tools.data

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.widget.Toast
import android.os.Environment
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import com.jaben.tools.tools.downloader.MultiDownloadStatus
import com.jaben.tools.tools.downloader.UniversalDownloaderEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL

enum class UpdateChannel(val key: String, val label: String) {
    ALL("all", "全部"),
    RELEASE("release", "release"),
    PRERELEASE("prerelease", "prerelease"),
    BETA("beta", "beta"),
    DEBUG("debug", "debug"),
    NONE("none", "不更新");

    companion object {
        fun fromKey(key: String?): UpdateChannel =
            entries.firstOrNull { it.key == key } ?: ALL
    }
}

sealed class UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val releaseName: String,
        val releaseNotes: String,
        val downloadUrl: String
    ) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object AppUpdateChecker {
    const val REPO_URL = "https://github.com/jabenjay/myaitool"
    private const val RELEASES_LIST_API = "https://api.github.com/repos/jabenjay/myaitool/releases?per_page=20"
    private const val PREFS_NAME = "jools_update_prefs"
    private const val KEY_CHANNEL = "update_channel"
    private const val KEY_IGNORED_VERSION = "ignored_update_version"

    private fun normalizeVersionKey(version: String): String {
        return version.trim().removePrefix("v").removePrefix("V").lowercase()
    }

    fun ignoreVersion(context: Context, version: String) {
        val key = normalizeVersionKey(version)
        if (key.isBlank()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_IGNORED_VERSION, key)
            .apply()
    }

    fun isVersionIgnored(context: Context, version: String): Boolean {
        val key = normalizeVersionKey(version)
        if (key.isBlank()) return false
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_IGNORED_VERSION, "")
            .orEmpty()
        return saved.isNotBlank() && saved == key
    }

    fun getSelectedChannel(context: Context): UpdateChannel {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return UpdateChannel.fromKey(prefs.getString(KEY_CHANNEL, UpdateChannel.ALL.key))
    }

    fun setSelectedChannel(context: Context, channel: UpdateChannel) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CHANNEL, channel.key)
            .apply()
    }

    fun getCurrentVersionName(context: Context): String {
        return runCatching {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    private fun matchesChannel(release: JSONObject, channel: UpdateChannel): Boolean {
        if (release.optBoolean("draft", false)) return false
        val tag = release.optString("tag_name", "").lowercase()
        val isPre = release.optBoolean("prerelease", false)
        return when (channel) {
            UpdateChannel.ALL -> true
            UpdateChannel.RELEASE -> !isPre && !tag.contains("-beta") && !tag.contains("-pre") && !tag.contains("-debug")
            UpdateChannel.PRERELEASE -> tag.contains("-pre") || (isPre && !tag.contains("beta") && !tag.contains("debug"))
            UpdateChannel.BETA -> tag.contains("beta")
            UpdateChannel.DEBUG -> tag.contains("debug")
            UpdateChannel.NONE -> false
        }
    }

    suspend fun checkLatestRelease(
        context: Context,
        proxy: Proxy? = null,
        channel: UpdateChannel = getSelectedChannel(context)
    ): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            val current = getCurrentVersionName(context)
            if (channel == UpdateChannel.NONE) {
                return@withContext UpdateCheckResult.UpToDate(current)
            }
            var conn: HttpURLConnection? = null
            try {
                val url = URL(RELEASES_LIST_API)
                conn = (if (proxy != null) url.openConnection(proxy) else url.openConnection()) as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 12_000
                conn.readTimeout = 12_000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "Jools-Android")

                val code = conn.responseCode
                if (code == 404) {
                    return@withContext UpdateCheckResult.UpToDate(current)
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error("检查失败 (HTTP $code)")
                }

                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                var matched: JSONObject? = null
                var matchedApkUrl: String? = null
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (!matchesChannel(item, channel)) continue
                    val assets = item.optJSONArray("assets")
                    var foundApk: String? = null
                    if (assets != null) {
                        for (j in 0 until assets.length()) {
                            val asset = assets.optJSONObject(j) ?: continue
                            val dl = asset.optString("browser_download_url", "")
                            if (dl.substringBefore("?").endsWith(".apk", ignoreCase = true)) {
                                foundApk = dl
                                break
                            }
                        }
                    }
                    if (foundApk != null) {
                        matched = item
                        matchedApkUrl = foundApk
                        break
                    }
                }
                val json = matched ?: return@withContext UpdateCheckResult.UpToDate(current)

                val tagName = json.optString("tag_name", "").trim()
                val releaseName = json.optString("name", tagName).trim().ifBlank { tagName }
                val rawNotes = json.optString("body", "").trim()
                val releaseNotes = extractPlatformNotes(rawNotes, "android")
                val htmlUrl = json.optString("html_url", "$REPO_URL/releases")
                val apkUrl = matchedApkUrl

                if (tagName.isNotBlank() && compareVersions(tagName, current) > 0) {
                    UpdateCheckResult.UpdateAvailable(
                        currentVersion = current,
                        latestVersion = tagName,
                        releaseName = releaseName,
                        releaseNotes = releaseNotes,
                        downloadUrl = apkUrl ?: htmlUrl
                    )
                } else {
                    UpdateCheckResult.UpToDate(current)
                }
            } catch (t: Throwable) {
                UpdateCheckResult.Error(t.message ?: "网络连接失败")
            } finally {
                runCatching { conn?.disconnect() }
            }
        }


    private fun extractPlatformNotes(body: String, platform: String): String {
        val lines = body.lines().filterNot { line ->
            val t = line.trim()
            t.startsWith("**Full Changelog**") || t.startsWith("Full Changelog:")
        }
        val targetHeader = if (platform == "android") "## android" else "## ios"
        val hasPlatformSections = lines.any {
            val t = it.trim().lowercase()
            t.startsWith("## android") || t.startsWith("## ios")
        }
        if (!hasPlatformSections) {
            return lines.joinToString("\n").trim()
        }
        var capturing = false
        val collected = ArrayList<String>()
        for (line in lines) {
            val trimmed = line.trim().lowercase()
            if (trimmed.startsWith("## ")) {
                if (trimmed.startsWith(targetHeader)) {
                    capturing = true
                } else if (capturing) {
                    break
                }
            } else if (capturing) {
                collected.add(line)
            }
        }
        return collected.joinToString("\n").trim()
    }

    fun startBuiltinDownload(context: Context, downloadUrl: String, latestVersion: String): Boolean {
        return runCatching {
            if (!downloadUrl.substringBefore("?").endsWith(".apk", ignoreCase = true)) {
                return false
            }
            val appCtx = context.applicationContext
            val cleanVer = latestVersion.removePrefix("v").removePrefix("V").ifBlank { "update" }
            val fileName = "Jools-$cleanVer.apk"
            val targetUrl = GitHubMirrorHelper.accelerateUrl(appCtx, downloadUrl)
            val gfw = GfwRuleManager(appCtx)
            val proxyManager = ProxyManager(appCtx, gfw)
            val engine = UniversalDownloaderEngine.getInstance(appCtx, proxyManager)
            val task = engine.startOrEnqueueLink(
                rawInput = targetUrl,
                threads = 8,
                customFileName = fileName
            )
            CoroutineScope(Dispatchers.IO).launch {
                val finished = engine.tasks
                    .mapNotNull { list -> list.firstOrNull { it.id == task.id } }
                    .first {
                        it.status == MultiDownloadStatus.COMPLETED ||
                            it.status == MultiDownloadStatus.FAILED
                    }
                if (finished.status == MultiDownloadStatus.COMPLETED) {
                    val uriStr = finished.savedUri ?: return@launch
                    val uri = Uri.parse(uriStr)
                    val autoDel = RootHelper.isAutoDeleteApkEnabled(appCtx)
                    if (autoDel) {
                        RootHelper.savePendingCleanup(
                            context = appCtx,
                            path = if (uri.scheme == "file") uri.path.orEmpty() else "",
                            uriStr = uriStr
                        )
                    }
                    val hasRoot = RootHelper.isSilentInstallEnabled(appCtx) || RootHelper.checkRootAccess().isRooted
                    if (hasRoot) {
                        var isTempCopy = false
                        val apkFile: File? = when (uri.scheme) {
                            "file" -> uri.path?.let { File(it) }?.takeIf { it.exists() }
                            "content" -> {
                                isTempCopy = true
                                val tmp = File(appCtx.cacheDir, "silent_update_${System.currentTimeMillis()}.apk")
                                val copied = runCatching {
                                    appCtx.contentResolver.openInputStream(uri)?.use { input ->
                                        tmp.outputStream().use { output -> input.copyTo(output) }
                                    }
                                    tmp.exists() && tmp.length() > 0L
                                }.getOrDefault(false)
                                if (copied) tmp else {
                                    runCatching { tmp.delete() }
                                    null
                                }
                            }
                            else -> null
                        }
                        if (apkFile != null && apkFile.exists()) {
                            withContext(Dispatchers.Main) {
                                Toast.makeText(appCtx, "下载完成，正在静默安装...", Toast.LENGTH_SHORT).show()
                            }
                            val (ok, msg) = RootHelper.silentInstallApk(
                                apkFile,
                                deleteAfterInstall = autoDel || isTempCopy
                            )
                            AppLogManager.log("Update", "Silent install: ok=$ok msg=$msg")
                            if (ok) {
                                if (autoDel) {
                                    RootHelper.cleanupPendingApkIfNeeded(appCtx)
                                }
                                return@launch
                            } else if (isTempCopy) {
                                runCatching { apkFile.delete() }
                            }
                        }
                    }
                    // 无 Root 或静默安装失败：直接拉起系统安装器
                    val installUri = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                        runCatching {
                            FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", File(uri.path!!))
                        }.getOrDefault(uri)
                    } else {
                        uri
                    }
                    withContext(Dispatchers.Main) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appCtx.packageManager.canRequestPackageInstalls()) {
                            Toast.makeText(appCtx, "请允许 Jools 安装未知应用后继续安装", Toast.LENGTH_LONG).show()
                            val permIntent = Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${appCtx.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { appCtx.startActivity(permIntent) }
                        } else {
                            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(installUri, "application/vnd.android.package-archive")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching { appCtx.startActivity(installIntent) }
                        }
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    fun startSystemDownload(context: Context, downloadUrl: String, latestVersion: String): Boolean {
        return runCatching {
            if (downloadUrl.substringBefore("?").endsWith(".apk", ignoreCase = true)) {
                val cleanVer = latestVersion.removePrefix("v").removePrefix("V").ifBlank { "update" }
                val fileName = "Jools-$cleanVer.apk"
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val targetUrl = GitHubMirrorHelper.accelerateUrl(context, downloadUrl)
                val req = DownloadManager.Request(Uri.parse(targetUrl)).apply {
                    setTitle("Jools $latestVersion")
                    setDescription("正在下载更新安装包...")
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setMimeType("application/vnd.android.package-archive")
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Jools/$fileName")
                }
                val downloadId = dm.enqueue(req)
                val appCtx = context.applicationContext
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: Intent?) {
                        val completedId = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
                        if (completedId != downloadId) return
                        runCatching { appCtx.unregisterReceiver(this) }
                        val query = DownloadManager.Query().setFilterById(downloadId)
                        dm.query(query)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                                val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                                    val localUriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                                    val localUriStr = if (localUriIdx >= 0) cursor.getString(localUriIdx) else null
                                    val resolvedPath = localUriStr?.let { runCatching { Uri.parse(it).path }.getOrNull() }
                                    val apkFile = if (!resolvedPath.isNullOrBlank()) {
                                        File(resolvedPath)
                                    } else {
                                        File(
                                            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                                            "Jools/$fileName"
                                        )
                                    }
                                    val silent = RootHelper.isSilentInstallEnabled(appCtx) || kotlinx.coroutines.runBlocking { RootHelper.checkRootAccess().isRooted }
                                    val autoDel = RootHelper.isAutoDeleteApkEnabled(appCtx)
                                    if (autoDel) {
                                        RootHelper.savePendingCleanup(appCtx, downloadId, apkFile.absolutePath)
                                    }
                                    if (silent && apkFile.exists()) {
                                        CoroutineScope(Dispatchers.IO).launch {
                                            val (ok, msg) = RootHelper.silentInstallApk(apkFile, deleteAfterInstall = autoDel)
                                            AppLogManager.log("Update", "Silent install: ok=$ok msg=$msg")
                                            if (!ok) {
                                                val apkUri = dm.getUriForDownloadedFile(downloadId)
                                                if (apkUri != null) {
                                                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                                        setDataAndType(apkUri, "application/vnd.android.package-archive")
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    runCatching { appCtx.startActivity(installIntent) }
                                                }
                                            }
                                        }
                                    } else {
                                        val apkUri = dm.getUriForDownloadedFile(downloadId) ?: return
                                        val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(apkUri, "application/vnd.android.package-archive")
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching { appCtx.startActivity(installIntent) }
                                    }
                                }
                            }
                        }
                    }
                }
                ContextCompat.registerReceiver(
                    appCtx,
                    receiver,
                    IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                    ContextCompat.RECEIVER_EXPORTED
                )
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    private fun compareVersions(remote: String, local: String): Int {
        val rParts = remote.removePrefix("v").removePrefix("V").split(Regex("[^0-9]+"))
            .filter { it.isNotBlank() }.map { it.toIntOrNull() ?: 0 }
        val lParts = local.removePrefix("v").removePrefix("V").split(Regex("[^0-9]+"))
            .filter { it.isNotBlank() }.map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }
}
