package com.jaben.tools.tools.downloader

import android.content.Context
import android.net.Uri
import android.webkit.URLUtil
import com.jaben.tools.data.AppLogManager
import com.jaben.tools.data.GitHubMirrorHelper
import com.jaben.tools.data.OutputStorageHelper
import com.jaben.tools.data.ProxyManager
import com.jaben.tools.service.DownloaderForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class DownloaderSourceMode(
    val id: String,
    val label: String,
    val placeholder: String
) {
    DIRECT_LINK("direct", "链接下载", "粘贴 HTTP / HTML / M3U8 / 磁力 / eD2k 链接"),
    TWITTER_X("x", "X (Twitter)", "粘贴 X / 推特帖子链接，如 https://x.com/.../status/..."),
    YOUTUBE("youtube", "YouTube", "粘贴 YouTube 视频或 Shorts 链接"),
    TIKTOK("tiktok", "TikTok / 抖音", "粘贴 TikTok 或抖音分享链接"),
    INSTAGRAM("instagram", "Instagram", "粘贴 Instagram Reels / 帖子链接"),
    BILIBILI("bilibili", "Bilibili (B站)", "粘贴 B站视频链接或 BV 号"),
    XIAOHONGSHU("xhs", "小红书", "粘贴小红书图文或视频链接"),
    WEB_PARSERS("parsers", "在线解析网站", "选择常用第三方在线解析站，在内置浏览器中打开")
}

data class ParsedMediaCandidate(
    val title: String,
    val quality: String,
    val type: String, // "video", "audio", "image"
    val url: String,
    val fileName: String
)

data class OnlineParserSite(
    val name: String,
    val desc: String,
    val url: String,
    val platforms: String
)

enum class MultiDownloadStatus {
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    P2P_READY
}

data class MultiDownloadTask(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val url: String,
    val linkType: String = "HTTP", // HTTP, M3U8, MAGNET, ED2K
    val subFolder: String = OutputStorageHelper.SUB_FILES,
    val mimeType: String = "application/octet-stream",
    val threads: Int = 8,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val supportsRange: Boolean = false,
    val status: MultiDownloadStatus = MultiDownloadStatus.DOWNLOADING,
    val savedUri: String? = null,
    val customDirPath: String? = null,
    val customTreeUriStr: String? = null,
    val errorMessage: String? = null,
    val metaDetail: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

class UniversalDownloaderEngine(
    private val context: Context,
    private val proxyManager: ProxyManager
) {
    private val prefs = context.getSharedPreferences("jools_universal_dl", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = mutableMapOf<String, Job>()
    private val pendingQueue = mutableListOf<String>()
    private val queueLock = Any()

    fun getMaxConcurrentDownloads(): Int {
        return context.getSharedPreferences("jools_udl_prefs", Context.MODE_PRIVATE)
            .getInt("udl_max_concurrent_downloads", 3)
            .coerceIn(1, 8)
    }

    fun setMaxConcurrentDownloads(count: Int) {
        context.getSharedPreferences("jools_udl_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt("udl_max_concurrent_downloads", count.coerceIn(1, 8))
            .apply()
        drainQueue()
    }

    private fun enqueueOrLaunchHttp(task: MultiDownloadTask) {
        val startNow: Boolean
        synchronized(queueLock) {
            pendingQueue.removeAll { it == task.id }
            if (activeJobs.size < getMaxConcurrentDownloads()) {
                startNow = true
            } else {
                startNow = false
                pendingQueue.add(task.id)
            }
        }
        if (startNow) {
            launchHttpTask(task)
        }
    }

    private fun drainQueue() {
        val toStart = mutableListOf<MultiDownloadTask>()
        synchronized(queueLock) {
            val limit = getMaxConcurrentDownloads()
            while (activeJobs.size + toStart.size < limit && pendingQueue.isNotEmpty()) {
                val nextId = pendingQueue.removeAt(0)
                val nextTask = _tasks.value.firstOrNull { it.id == nextId && it.status == MultiDownloadStatus.DOWNLOADING }
                if (nextTask != null) {
                    toStart.add(nextTask)
                }
            }
        }
        toStart.forEach { launchHttpTask(it) }
    }

    private val _tasks = MutableStateFlow(loadTasks())
    val tasks: StateFlow<List<MultiDownloadTask>> = _tasks.asStateFlow()

    val onlineParserSites: List<OnlineParserSite> = listOf(
        OnlineParserSite("Cobalt Tools", "支持 X / YouTube / TikTok / IG / B站等无水印解析", "https://cobalt.tools/", "全平台"),
        OnlineParserSite("GreenVideo (小红书)", "专精小红书无水印视频与高清图文原图提取", "https://greenvideo.cc/xiaohongshu", "小红书"),
        OnlineParserSite("存图喵", "小红书 / 抖音无水印视频与高清原图在线解析", "https://tools.emmmm.dev/media-saver", "小红书 / 抖音"),
        OnlineParserSite("SnapAny", "支持 B站 / 抖音 / X / YouTube 视频提取", "https://snapany.com/zh", "全平台"),
        OnlineParserSite("SSSTwitter", "专精 X (Twitter) 视频/GIF 多清晰度下载", "https://ssstwitter.com/", "X / Twitter"),
        OnlineParserSite("TwitSave", "X (Twitter) 帖子视频直链解析下载", "https://twitsave.com/", "X / Twitter"),
        OnlineParserSite("Y2Mate", "YouTube 高清视频与 MP3 音频在线转换下载", "https://www.y2mate.com/", "YouTube"),
        OnlineParserSite("SSSTik", "TikTok 无水印视频与音频提取", "https://ssstik.io/", "TikTok"),
        OnlineParserSite("SnapInsta", "Instagram Reels / 视频 / 图片下载", "https://snapinsta.app/", "Instagram"),
        OnlineParserSite("Webtor", "磁力链接 / 种子云端转直链在线播放与下载", "https://webtor.io/", "磁力 / BT")
    )

    fun loadAria2Config(): Pair<String, String> {
        val url = prefs.getString(KEY_ARIA2_URL, "") ?: ""
        val secret = prefs.getString(KEY_ARIA2_SECRET, "") ?: ""
        return url to secret
    }

    fun saveAria2Config(url: String, secret: String) {
        prefs.edit()
            .putString(KEY_ARIA2_URL, url.trim())
            .putString(KEY_ARIA2_SECRET, secret.trim())
            .apply()
    }

    private fun loadTasks(): List<MultiDownloadTask> {
        val raw = prefs.getString(KEY_TASKS, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                val st = runCatching { MultiDownloadStatus.valueOf(obj.optString("status")) }
                    .getOrDefault(MultiDownloadStatus.PAUSED)
                MultiDownloadTask(
                    id = obj.getString("id"),
                    fileName = obj.getString("fileName"),
                    url = obj.getString("url"),
                    linkType = obj.optString("linkType", "HTTP"),
                    subFolder = obj.optString("subFolder", OutputStorageHelper.SUB_FILES),
                    mimeType = obj.optString("mimeType", "application/octet-stream"),
                    threads = obj.optInt("threads", 8).coerceIn(1, 64),
                    totalBytes = obj.optLong("totalBytes", -1L),
                    downloadedBytes = obj.optLong("downloadedBytes", 0L),
                    speedBytesPerSec = 0L,
                    supportsRange = obj.optBoolean("supportsRange", false),
                    status = if (st == MultiDownloadStatus.DOWNLOADING) MultiDownloadStatus.PAUSED else st,
                    savedUri = obj.optString("savedUri", "").ifBlank { null },
                    customDirPath = obj.optString("customDirPath", "").ifBlank { null },
                    customTreeUriStr = obj.optString("customTreeUriStr", "").ifBlank { null },
                    errorMessage = obj.optString("errorMessage", "").ifBlank { null },
                    metaDetail = obj.optString("metaDetail", ""),
                    createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    private fun persistTasks(list: List<MultiDownloadTask>) {
        val arr = JSONArray()
        list.take(100).forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("fileName", t.fileName)
                    put("url", t.url)
                    put("linkType", t.linkType)
                    put("subFolder", t.subFolder)
                    put("mimeType", t.mimeType)
                    put("threads", t.threads)
                    put("totalBytes", t.totalBytes)
                    put("downloadedBytes", t.downloadedBytes)
                    put("supportsRange", t.supportsRange)
                    put("status", t.status.name)
                    put("savedUri", t.savedUri ?: "")
                    put("customDirPath", t.customDirPath ?: "")
                    put("customTreeUriStr", t.customTreeUriStr ?: "")
                    put("errorMessage", t.errorMessage ?: "")
                    put("metaDetail", t.metaDetail)
                    put("createdAtMs", t.createdAtMs)
                }
            )
        }
        prefs.edit().putString(KEY_TASKS, arr.toString()).apply()
    }

    @Synchronized
    private fun updateList(transform: (List<MultiDownloadTask>) -> List<MultiDownloadTask>) {
        val next = transform(_tasks.value)
        _tasks.value = next
        persistTasks(next)
        DownloaderForegroundService.syncProgress(context.applicationContext, next, forceUpdate = true)
    }

    @Synchronized
    private fun updateTask(id: String, transform: (MultiDownloadTask) -> MultiDownloadTask) {
        val prev = _tasks.value.firstOrNull { it.id == id }
        val next = _tasks.value.map { if (it.id == id) transform(it) else it }
        _tasks.value = next
        persistTasks(next)
        val updated = next.firstOrNull { it.id == id }
        val statusChanged = prev?.status != updated?.status
        DownloaderForegroundService.syncProgress(context.applicationContext, next, forceUpdate = statusChanged)
        if (statusChanged && updated != null &&
            (updated.status == MultiDownloadStatus.COMPLETED || updated.status == MultiDownloadStatus.FAILED)
        ) {
            DownloaderForegroundService.notifyTaskResult(context.applicationContext, updated)
        }
    }

    fun pauseAllActive() {
        val activeIds = _tasks.value.filter { it.status == MultiDownloadStatus.DOWNLOADING }.map { it.id }
        activeIds.forEach { id ->
            synchronized(queueLock) { pendingQueue.removeAll { it == id } }
            activeJobs[id]?.cancel()
            activeJobs.remove(id)
        }
        updateList { list ->
            list.map { t ->
                if (t.status == MultiDownloadStatus.DOWNLOADING) {
                    t.copy(status = MultiDownloadStatus.PAUSED, speedBytesPerSec = 0L)
                } else t
            }
        }
    }

    fun startOrEnqueueLink(
        rawInput: String,
        threads: Int = 8,
        customFileName: String? = null,
        customDirPath: String? = null,
        customTreeUri: Uri? = null
    ): MultiDownloadTask {
        val link = rawInput.trim()
        val lower = link.lowercase()
        val taskId = UUID.randomUUID().toString()

        if (lower.startsWith("magnet:?")) {
            val dn = Regex("[?&]dn=([^&]+)").find(link)?.groupValues?.getOrNull(1)?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull()
            }?.takeIf { it.isNotBlank() } ?: "磁力任务_${System.currentTimeMillis()}"
            val xt = Regex("btih:([A-Za-z0-9]+)", RegexOption.IGNORE_CASE).find(link)?.groupValues?.getOrNull(1) ?: ""
            val trackers = Regex("[?&]tr=").findAll(link).count()
            val task = MultiDownloadTask(
                id = taskId,
                fileName = customFileName?.trim()?.takeIf { it.isNotEmpty() } ?: dn,
                url = link,
                linkType = "MAGNET",
                threads = threads,
                status = MultiDownloadStatus.P2P_READY,
                metaDetail = "Hash: ${xt.take(16).ifBlank { "未知" }} · Tracker: ${trackers}个"
            )
            updateList { listOf(task) + it }
            return task
        }

        if (lower.startsWith("ed2k://")) {
            val parts = link.split("|")
            val edName = parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() ?: it
            } ?: "eD2k任务_${System.currentTimeMillis()}"
            val edSize = parts.getOrNull(3)?.toLongOrNull() ?: -1L
            val edHash = parts.getOrNull(4).orEmpty()
            val task = MultiDownloadTask(
                id = taskId,
                fileName = customFileName?.trim()?.takeIf { it.isNotEmpty() } ?: edName,
                url = link,
                linkType = "ED2K",
                threads = threads,
                totalBytes = edSize,
                status = MultiDownloadStatus.P2P_READY,
                metaDetail = "eD2k Hash: ${edHash.take(16).ifBlank { "未知" }}"
            )
            updateList { listOf(task) + it }
            return task
        }

        val guessed = customFileName?.trim()?.replace("/", "_")?.takeIf { it.isNotEmpty() }
            ?: URLUtil.guessFileName(link, null, null).ifBlank { "download_${System.currentTimeMillis()}" }
        val isM3u8 = link.substringBefore('?').lowercase().endsWith(".m3u8")
        val sub = detectSubFolder(guessed, "")

        val task = MultiDownloadTask(
            id = taskId,
            fileName = guessed,
            url = link,
            linkType = if (isM3u8) "M3U8" else "HTTP",
            subFolder = sub,
            threads = threads.coerceIn(1, 64),
            status = MultiDownloadStatus.DOWNLOADING,
            customDirPath = customDirPath,
            customTreeUriStr = customTreeUri?.toString()
        )
        updateList { listOf(task) + it }
        enqueueOrLaunchHttp(task)
        return task
    }

    fun pauseTask(id: String) {
        synchronized(queueLock) { pendingQueue.removeAll { it == id } }
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        drainQueue()
        updateTask(id) {
            if (it.status == MultiDownloadStatus.DOWNLOADING) {
                it.copy(status = MultiDownloadStatus.PAUSED, speedBytesPerSec = 0L)
            } else it
        }
    }

    fun resumeTask(id: String) {
        val task = _tasks.value.firstOrNull { it.id == id } ?: return
        if (task.linkType == "MAGNET" || task.linkType == "ED2K") return
        val updated = task.copy(status = MultiDownloadStatus.DOWNLOADING, errorMessage = null, speedBytesPerSec = 0L)
        updateTask(id) { updated }
        launchHttpTask(updated)
    }

    fun removeTask(id: String, deleteLocalFile: Boolean = false) {
        removeTasks(setOf(id), deleteLocalFile)
    }

    fun removeTasks(ids: Set<String>, deleteLocalFile: Boolean = false) {
        val current = _tasks.value
        for (id in ids) {
            if (deleteLocalFile) {
                val target = current.firstOrNull { it.id == id }
                val uriStr = target?.savedUri
                if (!uriStr.isNullOrBlank()) {
                    runCatching {
                        val uri = Uri.parse(uriStr)
                        if (uri.scheme == "file") {
                            uri.path?.let { File(it).delete() }
                        } else {
                            context.contentResolver.delete(uri, null, null)
                        }
                    }
                }
            }
            synchronized(queueLock) { pendingQueue.removeAll { it == id } }
            activeJobs[id]?.cancel()
            activeJobs.remove(id)
            runCatching { File(context.cacheDir, "udl_$id").deleteRecursively() }
        }
        updateList { it.filterNot { t -> t.id in ids } }
    }

    private fun launchHttpTask(task: MultiDownloadTask) {
        activeJobs[task.id]?.cancel()
        val job = scope.launch {
            val workDir = File(context.cacheDir, "udl_${task.id}").apply { mkdirs() }
            val mergedFile = File(workDir, "merged.tmp")
            try {
                val proxy = proxyManager.activeJavaProxy()
                val baseUrl = GitHubMirrorHelper.unwrapMirrorUrl(task.url)
                val candidates = if (GitHubMirrorHelper.isGitHubResourceUrl(baseUrl)) {
                    GitHubMirrorHelper.buildCandidateUrls(context, baseUrl).distinct()
                } else {
                    listOf(task.url)
                }
                var sub = detectSubFolder(task.fileName, task.mimeType)
                var mime = task.mimeType
                var total = -1L
                var lastErr: Throwable? = null
                var succeeded = false

                for ((candIdx, candUrl) in candidates.withIndex()) {
                    if (!isActive) throw CancellationException("Paused")
                    try {
                        val probe = probeRemoteFile(candUrl, proxy)
                        val finalUrl = probe.finalUrl
                        total = probe.contentLength
                        mime = probe.mimeType
                        val supportsRange = probe.acceptRanges && total > 512 * 1024L && task.threads > 1
                        sub = detectSubFolder(task.fileName, mime)

                        updateTask(task.id) {
                            it.copy(
                                url = candUrl,
                                totalBytes = total,
                                mimeType = mime,
                                subFolder = sub,
                                supportsRange = supportsRange,
                                errorMessage = null
                            )
                        }

                        if (supportsRange) {
                            downloadMultiThreaded(task.id, finalUrl, total, task.threads, proxy, workDir, mergedFile) { isActive }
                        } else {
                            downloadSingleThreaded(task.id, finalUrl, total, proxy, mergedFile) { isActive }
                        }
                        succeeded = true
                        break
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        lastErr = t
                        AppLogManager.log("DOWNLOADER", "节点 ${candIdx + 1}/${candidates.size} 失败 (${candUrl}): ${t.message}")
                        runCatching { mergedFile.delete() }
                        runCatching { workDir.listFiles()?.forEach { if (it.name.endsWith(".part")) it.delete() } }
                    }
                }
                if (!succeeded) {
                    throw (lastErr ?: IllegalStateException("所有下载节点均失败"))
                }

                if (!isActive) throw CancellationException("Paused")

                val treeUri = task.customTreeUriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }
                val savedUri = OutputStorageHelper.saveFileToCustomTarget(
                    context = context,
                    subFolder = sub,
                    fileName = task.fileName,
                    mimeType = mime,
                    sourceFile = mergedFile,
                    customDirPath = task.customDirPath,
                    customTreeUri = treeUri
                ) ?: throw IllegalStateException("写入目标目录失败")

                val finalSize = mergedFile.length()
                updateTask(task.id) {
                    it.copy(
                        downloadedBytes = finalSize,
                        totalBytes = if (total > 0) total else finalSize,
                        speedBytesPerSec = 0L,
                        status = MultiDownloadStatus.COMPLETED,
                        savedUri = savedUri.toString()
                    )
                }
                workDir.deleteRecursively()
                AppLogManager.log("DOWNLOADER", "多线程下载完成: ${task.fileName} (${finalSize} bytes)")
            } catch (_: CancellationException) {
                updateTask(task.id) {
                    if (it.status == MultiDownloadStatus.DOWNLOADING) {
                        it.copy(status = MultiDownloadStatus.PAUSED, speedBytesPerSec = 0L)
                    } else it
                }
            } catch (t: Throwable) {
                AppLogManager.log("DOWNLOADER", "下载失败: ${task.fileName} -> ${t.message}")
                updateTask(task.id) {
                    it.copy(
                        status = MultiDownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = t.message ?: "下载失败"
                    )
                }
            } finally {
                activeJobs.remove(task.id)
                drainQueue()
            }
        }
        activeJobs[task.id] = job
    }

    private data class ProbeResult(
        val finalUrl: String,
        val contentLength: Long,
        val acceptRanges: Boolean,
        val mimeType: String
    )

    private fun probeRemoteFile(urlStr: String, proxy: Proxy?): ProbeResult {
        var cur = urlStr
        for (i in 0 until 6) {
            val u = URL(cur)
            val c = (if (proxy != null) u.openConnection(proxy) else u.openConnection()) as HttpURLConnection
            c.requestMethod = "HEAD"
            c.connectTimeout = 15_000
            c.readTimeout = 15_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", DEFAULT_UA)
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (loc.isNullOrBlank()) break
                cur = URL(u, loc).toString()
                continue
            }
            val len = c.contentLengthLong
            val ranges = c.getHeaderField("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
            val mime = c.contentType?.substringBefore(';')?.trim()?.ifBlank { null } ?: "application/octet-stream"
            c.disconnect()
            if (code in 200..299 && len > 0L) {
                return ProbeResult(cur, len, ranges, mime)
            }
            break
        }
        return ProbeResult(cur, -1L, false, "application/octet-stream")
    }

    private suspend fun downloadMultiThreaded(
        taskId: String,
        urlStr: String,
        totalBytes: Long,
        threads: Int,
        proxy: Proxy?,
        workDir: File,
        mergedFile: File,
        isActiveCheck: () -> Boolean
    ) = coroutineScope {
        val chunkCount = threads.coerceIn(2, 64)
        val chunkSize = totalBytes / chunkCount
        val totalDownloaded = AtomicLong(0L)

        // Pre-count any resumed chunk bytes
        val ranges = (0 until chunkCount).map { idx ->
            val start = idx * chunkSize
            val end = if (idx == chunkCount - 1) totalBytes - 1 else (start + chunkSize - 1)
            val partFile = File(workDir, "chunk_$idx.part")
            val existing = if (partFile.exists()) partFile.length().coerceAtMost(end - start + 1) else 0L
            totalDownloaded.addAndGet(existing)
            Triple(idx, start to end, partFile)
        }

        val speedJob = launch {
            var lastBytes = totalDownloaded.get()
            var lastTime = System.currentTimeMillis()
            while (isActive && isActiveCheck()) {
                delay(500L)
                val now = System.currentTimeMillis()
                val curBytes = totalDownloaded.get()
                val dtMs = (now - lastTime).coerceAtLeast(1L)
                val speed = ((curBytes - lastBytes).coerceAtLeast(0L) * 1000L) / dtMs
                lastBytes = curBytes
                lastTime = now
                updateTask(taskId) {
                    it.copy(downloadedBytes = curBytes, speedBytesPerSec = speed)
                }
            }
        }

        try {
            val jobs = ranges.map { (idx, range, partFile) ->
                async(Dispatchers.IO) {
                    val (start, end) = range
                    val existing = if (partFile.exists()) partFile.length() else 0L
                    val reqStart = start + existing
                    if (reqStart > end) return@async

                    val c = (if (proxy != null) URL(urlStr).openConnection(proxy) else URL(urlStr).openConnection()) as HttpURLConnection
                    c.connectTimeout = 12_000
                    c.readTimeout = 20_000
                    c.setRequestProperty("Connection", "keep-alive")
                    c.setRequestProperty("Accept-Encoding", "identity")
                    c.setRequestProperty("User-Agent", DEFAULT_UA)
                    c.setRequestProperty("Range", "bytes=$reqStart-$end")
                    try {
                        val code = c.responseCode
                        if (code !in 200..299) throw IllegalStateException("分片 #$idx HTTP $code")
                        val buf = ByteArray(128 * 1024)
                        c.inputStream.use { inp ->
                            FileOutputStream(partFile, existing > 0L).use { fos ->
                                while (isActive && isActiveCheck()) {
                                    val r = inp.read(buf)
                                    if (r <= 0) break
                                    fos.write(buf, 0, r)
                                    totalDownloaded.addAndGet(r.toLong())
                                }
                            }
                        }
                    } finally {
                        c.disconnect()
                    }
                }
            }
            jobs.awaitAll()
        } finally {
            speedJob.cancel()
        }

        if (!isActiveCheck()) throw CancellationException("Paused")

        BufferedOutputStream(FileOutputStream(mergedFile), 262144).use { out ->
            val buf = ByteArray(128 * 1024)
            ranges.forEach { (_, _, partFile) ->
                FileInputStream(partFile).use { inp ->
                    while (true) {
                        val r = inp.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                    }
                }
                partFile.delete()
            }
        }
    }

    private fun downloadSingleThreaded(
        taskId: String,
        urlStr: String,
        knownTotal: Long,
        proxy: Proxy?,
        outFile: File,
        isActiveCheck: () -> Boolean
    ) {
        val c = (if (proxy != null) URL(urlStr).openConnection(proxy) else URL(urlStr).openConnection()) as HttpURLConnection
        c.connectTimeout = 12_000
        c.readTimeout = 20_000
        c.setRequestProperty("Connection", "keep-alive")
        c.setRequestProperty("Accept-Encoding", "identity")
        c.setRequestProperty("User-Agent", DEFAULT_UA)
        try {
            val code = c.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val total = c.contentLengthLong.takeIf { it > 0L } ?: knownTotal
            val buf = ByteArray(128 * 1024)
            var downloaded = 0L
            var lastBytes = 0L
            var lastTime = System.currentTimeMillis()
            c.inputStream.use { inp ->
                FileOutputStream(outFile).use { fos ->
                    while (isActiveCheck()) {
                        val r = inp.read(buf)
                        if (r <= 0) break
                        fos.write(buf, 0, r)
                        downloaded += r
                        val now = System.currentTimeMillis()
                        if (now - lastTime >= 400L) {
                            val speed = ((downloaded - lastBytes) * 1000L) / (now - lastTime).coerceAtLeast(1L)
                            lastBytes = downloaded
                            lastTime = now
                            updateTask(taskId) {
                                it.copy(downloadedBytes = downloaded, totalBytes = total, speedBytesPerSec = speed)
                            }
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    suspend fun pushToAria2(link: String): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        runCatching {
            val (rpcUrl, secret) = loadAria2Config()
            require(rpcUrl.isNotBlank()) { "请先配置 Aria2 RPC 地址" }
            val params = JSONArray()
            if (secret.isNotBlank()) params.put("token:$secret")
            params.put(JSONArray().put(link))
            val body = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", "jools_${System.currentTimeMillis()}")
                put("method", "aria2.addUri")
                put("params", params)
            }.toString()

            val c = URL(rpcUrl).openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 12_000
            c.readTimeout = 12_000
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val resp = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().readText()
            c.disconnect()
            if (code !in 200..299) throw IllegalStateException("Aria2 HTTP $code: $resp")
            val obj = JSONObject(resp)
            if (obj.has("error")) throw IllegalStateException(obj.getJSONObject("error").optString("message"))
            obj.optString("result", "已推送")
        }
    }

    suspend fun parsePlatformMedia(mode: DownloaderSourceMode, rawUrl: String): Result<List<ParsedMediaCandidate>> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                val url = rawUrl.trim()
                require(url.isNotBlank()) { "请输入媒体链接" }
                val proxy = proxyManager.activeJavaProxy()
                when (mode) {
                    DownloaderSourceMode.TWITTER_X -> parseTwitterX(url, proxy)
                    DownloaderSourceMode.BILIBILI -> parseBilibili(url, proxy)
                    DownloaderSourceMode.TIKTOK -> parseTikTokOrCobalt(url, proxy)
                    DownloaderSourceMode.XIAOHONGSHU -> parseXiaohongshu(url, proxy)
                    else -> parseViaCobalt(url, proxy)
                }
            }
        }

    private fun httpGetText(urlStr: String, proxy: Proxy?, headers: Map<String, String> = emptyMap()): String {
        val c = (if (proxy != null) URL(urlStr).openConnection(proxy) else URL(urlStr).openConnection()) as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", DEFAULT_UA)
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        try {
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return text
        } finally {
            c.disconnect()
        }
    }


    private fun parseXiaohongshu(rawInput: String, proxy: Proxy?): List<ParsedMediaCandidate> {
        val urlMatch = Regex("https?://[^\\s\\u4e00-\\u9fa5\"'<>]+").find(rawInput)
            ?: throw IllegalArgumentException("未识别到有效的小红书链接")
        val targetUrl = urlMatch.value
        val html = httpGetText(
            targetUrl,
            proxy,
            headers = mapOf(
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                "Accept-Language" to "zh-CN,zh;q=0.9",
                "Referer" to "https://www.xiaohongshu.com/"
            )
        )
        val rawTitle = Regex("<meta[^>]+(?:name|property)=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
            ?.replace(" - 小红书", "")
            ?.trim()
            ?.take(40)
            ?.ifBlank { "小红书笔记" }
            ?: "小红书笔记"

        val out = mutableListOf<ParsedMediaCandidate>()
        val seenUrls = LinkedHashSet<String>()

        fun addCandidate(url: String, type: String, quality: String, ext: String) {
            val clean = url.replace("\\u002F", "/").replace("\\/", "/").replace("&amp;", "&").trim()
            if (!clean.startsWith("http") || !seenUrls.add(clean)) return
            val idx = out.size + 1
            out.add(
                ParsedMediaCandidate(
                    title = rawTitle,
                    quality = quality,
                    type = type,
                    url = clean,
                    fileName = "xhs_${System.currentTimeMillis() % 100000}_$idx.$ext"
                )
            )
        }

        Regex("\"originVideoKey\"\\s*:\\s*\"([^\"]+)\"").findAll(html).forEach { m ->
            val key = m.groupValues[1].replace("\\u002F", "/").replace("\\/", "/").trim()
            if (key.isNotBlank()) {
                addCandidate("https://sns-video-bd.xhscdn.com/$key", "video", "无水印原画 MP4", "mp4")
            }
        }
        Regex("\"masterUrl\"\\s*:\\s*\"([^\"]+)\"").findAll(html).forEach { m ->
            addCandidate(m.groupValues[1], "video", "高清 MP4", "mp4")
        }
        Regex("<meta[^>]+(?:name|property)=[\"']og:video[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { m ->
                addCandidate(m.groupValues[1], "video", "视频 MP4", "mp4")
            }
        if (out.isEmpty()) {
            Regex("\"urlDefault\"\\s*:\\s*\"([^\"]+)\"").findAll(html).forEach { m ->
                addCandidate(m.groupValues[1], "image", "高清原图", "jpg")
            }
            if (out.isEmpty()) {
                Regex("<meta[^>]+(?:name|property)=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                    .findAll(html).forEach { m ->
                        addCandidate(m.groupValues[1], "image", "原图", "jpg")
                    }
            }
        }
        if (out.isEmpty()) {
            throw IllegalStateException("未能直接提取小红书媒体，请点击「去解析站打开」使用在线解析")
        }
        return out
    }

    private fun parseTwitterX(rawUrl: String, proxy: Proxy?): List<ParsedMediaCandidate> {
        val m = Regex("(?:twitter\\.com|x\\.com)/([^/]+)/status/(\\d+)").find(rawUrl)
            ?: throw IllegalArgumentException("未识别到有效的 X / Twitter 帖子链接")
        val user = m.groupValues[1]
        val statusId = m.groupValues[2]
        val jsonText = runCatching {
            httpGetText("https://api.vxtwitter.com/$user/status/$statusId", proxy)
        }.getOrElse {
            httpGetText("https://api.fxtwitter.com/$user/status/$statusId", proxy)
        }
        val root = JSONObject(jsonText)
        val out = mutableListOf<ParsedMediaCandidate>()
        val mediaArr = root.optJSONArray("media_extended")
        if (mediaArr != null) {
            for (i in 0 until mediaArr.length()) {
                val item = mediaArr.optJSONObject(i) ?: continue
                val type = item.optString("type", "video")
                val mUrl = item.optString("url")
                if (mUrl.isBlank()) continue
                val ext = if (type == "image") "jpg" else "mp4"
                out.add(
                    ParsedMediaCandidate(
                        title = root.optString("text", "X_Media_$statusId").take(40).ifBlank { "X_Media_$statusId" },
                        quality = if (type == "image") "原图" else "高清 MP4",
                        type = type,
                        url = mUrl,
                        fileName = "x_${statusId}_${i + 1}.$ext"
                    )
                )
            }
        }
        val tweetMedia = root.optJSONObject("tweet")?.optJSONObject("media")
        if (out.isEmpty() && tweetMedia != null) {
            val videos = tweetMedia.optJSONArray("videos")
            if (videos != null) {
                for (i in 0 until videos.length()) {
                    val v = videos.optJSONObject(i) ?: continue
                    val vUrl = v.optString("url")
                    if (vUrl.isNotBlank()) {
                        out.add(
                            ParsedMediaCandidate(
                                title = "X_Video_$statusId",
                                quality = "${v.optInt("width")}x${v.optInt("height")}",
                                type = "video",
                                url = vUrl,
                                fileName = "x_${statusId}_${i + 1}.mp4"
                            )
                        )
                    }
                }
            }
            val photos = tweetMedia.optJSONArray("photos")
            if (photos != null) {
                for (i in 0 until photos.length()) {
                    val p = photos.optJSONObject(i) ?: continue
                    val pUrl = p.optString("url")
                    if (pUrl.isNotBlank()) {
                        out.add(
                            ParsedMediaCandidate(
                                title = "X_Photo_$statusId",
                                quality = "原图",
                                type = "image",
                                url = pUrl,
                                fileName = "x_${statusId}_${i + 1}.jpg"
                            )
                        )
                    }
                }
            }
        }
        if (out.isEmpty()) throw IllegalStateException("该帖子中未检测到可下载的视频或图片")
        return out
    }

    private fun parseBilibili(rawUrl: String, proxy: Proxy?): List<ParsedMediaCandidate> {
        var target = rawUrl
        if (target.contains("b23.tv")) {
            val c = (if (proxy != null) URL(target).openConnection(proxy) else URL(target).openConnection()) as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 10_000
            c.responseCode
            target = c.getHeaderField("Location") ?: target
            c.disconnect()
        }
        val bv = Regex("BV[0-9A-Za-z]{10}").find(target)?.value
            ?: throw IllegalArgumentException("未识别到有效的 B站 BV 号")
        val viewJson = JSONObject(httpGetText("https://api.bilibili.com/x/web-interface/view?bvid=$bv", proxy))
        val data = viewJson.optJSONObject("data") ?: throw IllegalStateException("获取 B站视频信息失败")
        val title = data.optString("title", bv)
        val cid = data.optLong("cid", 0L)
        if (cid <= 0L) throw IllegalStateException("未找到视频 CID")
        val playJson = JSONObject(
            httpGetText(
                "https://api.bilibili.com/x/player/playurl?bvid=$bv&cid=$cid&qn=80&fnval=1&platform=html5&high_quality=1",
                proxy,
                mapOf("Referer" to "https://www.bilibili.com/")
            )
        )
        val durl = playJson.optJSONObject("data")?.optJSONArray("durl")
            ?: throw IllegalStateException("未能提取直链，请尝试下方在线解析站")
        val out = mutableListOf<ParsedMediaCandidate>()
        for (i in 0 until durl.length()) {
            val vUrl = durl.optJSONObject(i)?.optString("url").orEmpty()
            if (vUrl.isNotBlank()) {
                out.add(
                    ParsedMediaCandidate(
                        title = title,
                        quality = "高清 MP4",
                        type = "video",
                        url = vUrl,
                        fileName = "${bv}_${i + 1}.mp4"
                    )
                )
            }
        }
        if (out.isEmpty()) throw IllegalStateException("未获取到视频直链")
        return out
    }

    private fun parseTikTokOrCobalt(rawUrl: String, proxy: Proxy?): List<ParsedMediaCandidate> {
        if (rawUrl.contains("tiktok.com", ignoreCase = true)) {
            val res = runCatching {
                val encoded = java.net.URLEncoder.encode(rawUrl, "UTF-8")
                val obj = JSONObject(httpGetText("https://www.tikwm.com/api/?url=$encoded", proxy))
                val data = obj.optJSONObject("data")
                val play = data?.optString("play").orEmpty()
                val title = data?.optString("title", "TikTok_Video").orEmpty().take(40).ifBlank { "TikTok_Video" }
                if (play.isNotBlank()) {
                    listOf(
                        ParsedMediaCandidate(
                            title = title,
                            quality = "无水印 MP4",
                            type = "video",
                            url = play,
                            fileName = "tiktok_${System.currentTimeMillis()}.mp4"
                        )
                    )
                } else emptyList()
            }.getOrDefault(emptyList())
            if (res.isNotEmpty()) return res
        }
        return parseViaCobalt(rawUrl, proxy)
    }

    private fun parseViaCobalt(rawUrl: String, proxy: Proxy?): List<ParsedMediaCandidate> {
        val u = URL("https://api.cobalt.tools/")
        val c = (if (proxy != null) u.openConnection(proxy) else u.openConnection()) as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 15_000
        c.readTimeout = 15_000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("User-Agent", DEFAULT_UA)
        val payload = JSONObject().put("url", rawUrl).toString()
        c.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        val respText = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        c.disconnect()
        if (code !in 200..299) {
            throw IllegalStateException("在线接口暂不可用 (HTTP $code)，可使用下方在线解析站")
        }
        val obj = JSONObject(respText)
        val status = obj.optString("status")
        val out = mutableListOf<ParsedMediaCandidate>()
        when (status) {
            "tunnel", "redirect" -> {
                val dlUrl = obj.optString("url")
                if (dlUrl.isNotBlank()) {
                    val fn = obj.optString("filename").ifBlank { "media_${System.currentTimeMillis()}.mp4" }
                    out.add(ParsedMediaCandidate(fn, "直链", "video", dlUrl, fn))
                }
            }
            "picker" -> {
                val picker = obj.optJSONArray("picker")
                if (picker != null) {
                    for (i in 0 until picker.length()) {
                        val p = picker.optJSONObject(i) ?: continue
                        val pUrl = p.optString("url")
                        val pType = p.optString("type", "video")
                        if (pUrl.isNotBlank()) {
                            val ext = if (pType == "photo") "jpg" else "mp4"
                            out.add(
                                ParsedMediaCandidate(
                                    title = "媒体 #${i + 1}",
                                    quality = pType,
                                    type = if (pType == "photo") "image" else "video",
                                    url = pUrl,
                                    fileName = "media_${System.currentTimeMillis()}_${i + 1}.$ext"
                                )
                            )
                        }
                    }
                }
            }
            else -> {
                val msg = obj.optJSONObject("error")?.optString("code") ?: status
                throw IllegalStateException("解析受限 ($msg)，可使用下方在线解析站")
            }
        }
        if (out.isEmpty()) throw IllegalStateException("未解析到媒体直链，请使用下方在线解析站")
        return out
    }

    private fun detectSubFolder(fileName: String, mimeType: String): String {
        val mime = mimeType.lowercase()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "avif") ->
                OutputStorageHelper.SUB_PICTURES
            mime.startsWith("video/") || ext in setOf("mp4", "mov", "mkv", "webm", "avi", "3gp", "m4v", "ts", "flv") ->
                OutputStorageHelper.SUB_VIDEOS
            mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus") ->
                OutputStorageHelper.SUB_SOUNDS
            else -> OutputStorageHelper.SUB_FILES
        }
    }

    companion object {
        @Volatile
        private var instance: UniversalDownloaderEngine? = null

        fun getInstance(context: Context, proxyManager: ProxyManager): UniversalDownloaderEngine {
            return instance ?: synchronized(this) {
                instance ?: UniversalDownloaderEngine(context.applicationContext, proxyManager).also {
                    instance = it
                }
            }
        }

        fun peekInstance(): UniversalDownloaderEngine? = instance

        private const val KEY_TASKS = "universal_dl_tasks_v1"
        private const val KEY_ARIA2_URL = "aria2_rpc_url"
        private const val KEY_ARIA2_SECRET = "aria2_rpc_secret"
        private const val DEFAULT_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}
