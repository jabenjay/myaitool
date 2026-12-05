package com.jaben.tools.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.URLUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.nio.ByteBuffer
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class DownloadStatus {
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DownloadTaskItem(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val url: String,
    val subFolder: String,
    val mimeType: String,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.DOWNLOADING,
    val savedUri: String? = null,
    val errorMessage: String? = null,
    val speedBytesPerSec: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val customDirPath: String? = null,
    val refererUrl: String? = null,
    val userAgent: String? = null,
    val threadCount: Int = 4,
    val vodTitle: String = "",
    val episodeTitle: String = "",
    val siteKey: String = "",
    val siteApi: String = "",
    val vodId: String = ""
)

class BrowserDownloadManager(
    private val context: Context,
    private val proxyManager: ProxyManager
) {
    private val prefs = context.getSharedPreferences("toolbox_downloads", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = mutableMapOf<String, Job>()
    private val pendingQueue = mutableListOf<Pair<String, android.net.Uri?>>()
    private val queueLock = Any()

    private val permissiveSslFactory: javax.net.ssl.SSLSocketFactory? by lazy {
        runCatching {
            val tm = arrayOf<javax.net.ssl.TrustManager>(object : javax.net.ssl.X509TrustManager {
                override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            })
            val sc = javax.net.ssl.SSLContext.getInstance("TLS")
            sc.init(null, tm, java.security.SecureRandom())
            sc.socketFactory
        }.getOrNull()
    }
    private val permissiveHostVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }

    init {
        System.setProperty("http.keepAlive", "true")
        System.setProperty("http.maxConnections", "32")
    }

    fun getMaxConcurrentDownloads(): Int {
        return context.getSharedPreferences("jools_dl_prefs", Context.MODE_PRIVATE)
            .getInt("browser_max_concurrent_downloads", 3)
            .coerceIn(1, 8)
    }

    fun setMaxConcurrentDownloads(count: Int) {
        context.getSharedPreferences("jools_dl_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt("browser_max_concurrent_downloads", count.coerceIn(1, 8))
            .apply()
        drainQueue()
    }

    private fun enqueueOrLaunch(item: DownloadTaskItem, customTreeUri: android.net.Uri?) {
        val shouldStartNow: Boolean
        synchronized(queueLock) {
            pendingQueue.removeAll { it.first == item.id }
            if (activeJobs.size < getMaxConcurrentDownloads()) {
                shouldStartNow = true
            } else {
                shouldStartNow = false
                pendingQueue.add(item.id to customTreeUri)
            }
        }
        if (shouldStartNow) {
            launchDownloadJob(item, customTreeUri)
        }
    }

    private fun drainQueue() {
        val toStart = mutableListOf<Pair<DownloadTaskItem, android.net.Uri?>>()
        synchronized(queueLock) {
            val limit = getMaxConcurrentDownloads()
            while (activeJobs.size + toStart.size < limit && pendingQueue.isNotEmpty()) {
                val (nextId, treeUri) = pendingQueue.removeAt(0)
                val nextItem = _items.value.firstOrNull { it.id == nextId && it.status == DownloadStatus.DOWNLOADING }
                if (nextItem != null && !pausedIds.contains(nextId)) {
                    toStart.add(nextItem to treeUri)
                }
            }
        }
        toStart.forEach { (item, treeUri) ->
            launchDownloadJob(item, treeUri)
        }
    }
    private val pausedIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val speedSamples = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Long>>()

    private fun computeSpeed(taskId: String, downloadedBytes: Long, prevSpeed: Long): Long {
        val now = System.currentTimeMillis()
        val prev = speedSamples[taskId]
        if (prev == null) {
            speedSamples[taskId] = now to downloadedBytes
            return prevSpeed
        }
        val dt = now - prev.first
        if (dt >= 400L) {
            val spd = (((downloadedBytes - prev.second) * 1000L) / dt).coerceAtLeast(0L)
            speedSamples[taskId] = now to downloadedBytes
            return spd
        }
        return prevSpeed
    }

    private val _items = MutableStateFlow(loadHistory())
    val items: StateFlow<List<DownloadTaskItem>> = _items.asStateFlow()

    private fun loadHistory(): List<DownloadTaskItem> {
        val raw = prefs.getString(KEY_HISTORY, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                val statusStr = obj.optString("status", DownloadStatus.FAILED.name)
                val parsedStatus = runCatching { DownloadStatus.valueOf(statusStr) }
                    .getOrDefault(DownloadStatus.FAILED)
                val finalStatus = if (parsedStatus == DownloadStatus.DOWNLOADING) {
                    DownloadStatus.PAUSED
                } else {
                    parsedStatus
                }
                DownloadTaskItem(
                    id = obj.getString("id"),
                    fileName = obj.getString("fileName"),
                    url = obj.getString("url"),
                    subFolder = obj.optString("subFolder", OutputStorageHelper.SUB_FILES),
                    mimeType = obj.optString("mimeType", "application/octet-stream"),
                    totalBytes = obj.optLong("totalBytes", -1L),
                    downloadedBytes = obj.optLong("downloadedBytes", 0L),
                    status = finalStatus,
                    savedUri = obj.optString("savedUri", "").ifBlank { null },
                    errorMessage = obj.optString("errorMessage", "").ifBlank { null },
                    createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                    customDirPath = obj.optString("customDirPath", "").ifBlank { null },
                    refererUrl = obj.optString("refererUrl", "").ifBlank { null },
                    userAgent = obj.optString("userAgent", "").ifBlank { null },
                    threadCount = obj.optInt("threadCount", 4).coerceIn(1, 16),
                    vodTitle = obj.optString("vodTitle", ""),
                    episodeTitle = obj.optString("episodeTitle", ""),
                    siteKey = obj.optString("siteKey", ""),
                    siteApi = obj.optString("siteApi", ""),
                    vodId = obj.optString("vodId", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    private fun persistHistory(list: List<DownloadTaskItem>) {
        val arr = JSONArray()
        list.take(80).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("fileName", item.fileName)
                    put("url", item.url)
                    put("subFolder", item.subFolder)
                    put("mimeType", item.mimeType)
                    put("totalBytes", item.totalBytes)
                    put("downloadedBytes", item.downloadedBytes)
                    put("status", item.status.name)
                    put("savedUri", item.savedUri ?: "")
                    put("errorMessage", item.errorMessage ?: "")
                    put("createdAtMs", item.createdAtMs)
                    put("customDirPath", item.customDirPath ?: "")
                    put("refererUrl", item.refererUrl ?: "")
                    put("userAgent", item.userAgent ?: "")
                    put("threadCount", item.threadCount)
                    put("vodTitle", item.vodTitle)
                    put("episodeTitle", item.episodeTitle)
                    put("siteKey", item.siteKey)
                    put("siteApi", item.siteApi)
                    put("vodId", item.vodId)
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    private fun detectSubFolder(fileName: String, mimeType: String): String {
        val mime = mimeType.lowercase()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "ico", "tif", "tiff", "svg") ->
                OutputStorageHelper.SUB_PICTURES
            mime.startsWith("video/") || ext in setOf("mp4", "mov", "mkv", "webm", "avi", "3gp", "m4v", "ts", "flv") ->
                OutputStorageHelper.SUB_VIDEOS
            mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "amr", "aiff") ->
                OutputStorageHelper.SUB_SOUNDS
            else -> OutputStorageHelper.SUB_FILES
        }
    }

    fun guessDownloadMeta(
        url: String,
        contentDisposition: String?,
        mimeType: String?
    ): Pair<String, String> {
        val cleanMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: "application/octet-stream"
        val guessedName = URLUtil.guessFileName(url, contentDisposition, cleanMime)
            .ifBlank { "download_${System.currentTimeMillis()}" }
        val subFolder = detectSubFolder(guessedName, cleanMime)
        return guessedName to subFolder
    }

    fun startDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long,
        customFileName: String? = null,
        customDirPath: String? = null,
        customTreeUri: android.net.Uri? = null,
        refererUrl: String? = null,
        threadCount: Int = 4,
        vodTitle: String = "",
        episodeTitle: String = "",
        siteKey: String = "",
        siteApi: String = "",
        vodId: String = ""
    ): DownloadTaskItem {
        val cleanMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: "application/octet-stream"
        val rawGuessed = URLUtil.guessFileName(url, contentDisposition, cleanMime)
            .ifBlank { "download_${System.currentTimeMillis()}" }
        val guessedName = customFileName?.trim()?.replace("/", "_")?.takeIf { it.isNotEmpty() } ?: rawGuessed
        val subFolder = detectSubFolder(guessedName, cleanMime)

        val item = DownloadTaskItem(
            fileName = guessedName,
            url = url,
            subFolder = subFolder,
            mimeType = cleanMime,
            totalBytes = contentLength,
            status = DownloadStatus.DOWNLOADING,
            customDirPath = customDirPath,
            refererUrl = refererUrl,
            userAgent = userAgent,
            threadCount = threadCount.coerceIn(1, 16),
            vodTitle = vodTitle,
            episodeTitle = episodeTitle,
            siteKey = siteKey,
            siteApi = siteApi,
            vodId = vodId
        )
        updateList { listOf(item) + it }
        launchDownloadJob(item, customTreeUri)
        return item
    }

    fun pauseDownload(id: String) {
        pausedIds.add(id)
        synchronized(queueLock) { pendingQueue.removeAll { it.first == id } }
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        drainQueue()
        updateItem(id) {
            it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L)
        }
    }

    fun resumeDownload(id: String) {
        val existing = _items.value.firstOrNull { it.id == id } ?: return
        if (existing.status == DownloadStatus.DOWNLOADING || existing.status == DownloadStatus.COMPLETED) return
        pausedIds.remove(id)
        val updated = existing.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null, speedBytesPerSec = 0L)
        updateItem(id) { updated }
        enqueueOrLaunch(updated, null)
    }

    fun retryDownload(id: String) = resumeDownload(id)

    fun createPreparingTask(
        fileName: String,
        customDirPath: String?,
        threadCount: Int,
        vodTitle: String,
        episodeTitle: String,
        statusMessage: String = "正在搜索可用下载源..."
    ): DownloadTaskItem {
        val item = DownloadTaskItem(
            fileName = fileName.trim().replace("/", "_"),
            url = "",
            subFolder = OutputStorageHelper.SUB_VIDEOS,
            mimeType = "video/mp4",
            totalBytes = -1L,
            status = DownloadStatus.DOWNLOADING,
            customDirPath = customDirPath,
            userAgent = "Mozilla/5.0",
            threadCount = threadCount.coerceIn(1, 16),
            vodTitle = vodTitle,
            episodeTitle = episodeTitle,
            errorMessage = statusMessage
        )
        updateList { listOf(item) + it }
        return item
    }

    fun setTaskStatusMessage(id: String, status: DownloadStatus, errorMessage: String?) {
        updateItem(id) {
            it.copy(status = status, errorMessage = errorMessage, speedBytesPerSec = 0L)
        }
    }

    fun replaceSourceAndRestart(
        id: String,
        newUrl: String,
        siteKey: String,
        siteApi: String,
        vodId: String
    ) {
        val existing = _items.value.firstOrNull { it.id == id } ?: return
        pausedIds.remove(id)
        synchronized(queueLock) { pendingQueue.removeAll { it.first == id } }
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        runCatching {
            val cacheDir = File(context.cacheDir, "browser_dl")
            File(cacheDir, "${id}.part").delete()
            File(cacheDir, "${id}.tmp").delete()
            File(cacheDir, "hls_${id}").deleteRecursively()
        }
        val updated = existing.copy(
            url = newUrl,
            siteKey = siteKey,
            siteApi = siteApi,
            vodId = vodId,
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = 0L,
            totalBytes = 0L,
            speedBytesPerSec = 0L,
            errorMessage = null,
            savedUri = null
        )
        updateItem(id) { updated }
        enqueueOrLaunch(updated, null)
    }

    private fun launchDownloadJob(item: DownloadTaskItem, customTreeUri: android.net.Uri?) {
        activeJobs[item.id]?.cancel()
        pausedIds.remove(item.id)
        val url = item.url
        val userAgent = item.userAgent
        val refererUrl = item.refererUrl
        val guessedName = item.fileName
        val cleanMime = item.mimeType
        val customDirPath = item.customDirPath
        val threads = item.threadCount.coerceIn(1, 16)

        val job = scope.launch {
            val cacheDir = File(context.cacheDir, "browser_dl").apply { mkdirs() }
            val partFile = File(cacheDir, "${item.id}.part")
            val tempFile = File(cacheDir, "${item.id}.tmp")
            val segDir = File(cacheDir, "hls_${item.id}")
            var conn: HttpURLConnection? = null
            var completedOk = false

            try {
                val proxy = proxyManager.activeJavaProxy()
                val existingLen = if (partFile.exists() && partFile.length() > 0L) partFile.length() else 0L
                val baseConn = openUrlWithRedirects(url, userAgent, refererUrl, proxy, rangeStart = existingLen)
                conn = baseConn
                val code = baseConn.responseCode
                if (code !in 200..299 && code != 206) {
                    throw IllegalStateException("HTTP $code")
                }

                val isPartialResume = (code == 206 && existingLen > 0L)
                val finalUrl = baseConn.url?.toString() ?: url
                val contentLen = baseConn.contentLengthLong
                val total = when {
                    isPartialResume && contentLen > 0L -> existingLen + contentLen
                    contentLen > 0L -> contentLen
                    else -> item.totalBytes
                }
                val resolvedMime = baseConn.contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }
                    ?: cleanMime
                val isUrlM3u8 = finalUrl.substringBefore('?').lowercase().endsWith(".m3u8") ||
                    url.substringBefore('?').lowercase().endsWith(".m3u8")
                val isMimeM3u8 = resolvedMime.lowercase().contains("mpegurl")

                val buf = ByteArray(128 * 1024)
                val input = baseConn.inputStream
                val firstLen = input.read(buf)
                val firstChunk = if (firstLen > 0) buf.copyOf(firstLen) else ByteArray(0)
                val headStr = if (firstChunk.isNotEmpty()) {
                    String(firstChunk, 0, minOf(firstChunk.size, 64), Charsets.UTF_8).trimStart()
                } else ""
                val looksLikeM3u8 = !isPartialResume && (isUrlM3u8 || isMimeM3u8 || headStr.startsWith("#EXTM3U"))

                var finalFileName = guessedName
                var finalMime = resolvedMime
                var finalSub = detectSubFolder(finalFileName, finalMime)

                if (looksLikeM3u8) {
                    val baos = ByteArrayOutputStream()
                    if (firstLen > 0) baos.write(firstChunk, 0, firstLen)
                    while (isActive) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        baos.write(buf, 0, r)
                    }
                    input.close()
                    if (!isActive) throw CancellationException("Cancelled")

                    val playlistText = baos.toString("UTF-8")
                    val rawTsFile = File(cacheDir, "${item.id}_raw.ts")
                    val rawAudioFile = File(cacheDir, "${item.id}_raw_audio.bin")
                    try {
                        val hlsResult = downloadHlsStream(
                            taskId = item.id,
                            playlistUrl = finalUrl,
                            playlistText = playlistText,
                            userAgent = userAgent,
                            refererUrl = refererUrl ?: url,
                            proxy = proxy,
                            segDir = segDir,
                            outFile = rawTsFile,
                            outAudioFile = rawAudioFile,
                            threads = threads,
                            isActiveCheck = { isActive }
                        )
                        finalMime = "video/mp4"
                        finalSub = OutputStorageHelper.SUB_VIDEOS
                        if (hlsResult.hasAudio && rawAudioFile.exists() && rawAudioFile.length() > 0L) {
                            val muxOk = runCatching {
                                muxVideoAndAudioToMp4(rawTsFile, rawAudioFile, tempFile)
                            }.isSuccess && tempFile.exists() && tempFile.length() > 1024L
                            if (!muxOk) {
                                rawTsFile.copyTo(tempFile, overwrite = true)
                            }
                        } else if (hlsResult.isFmp4) {
                            rawTsFile.copyTo(tempFile, overwrite = true)
                        } else {
                            val remuxOk = runCatching {
                                remuxTsToMp4(rawTsFile, tempFile)
                            }.onFailure { err ->
                                AppLogManager.log("DOWNLOAD", "TS->MP4封装失败，回退保存TS: ${err.message}")
                            }.isSuccess && tempFile.exists() && tempFile.length() > 1024L &&
                                (rawTsFile.length() <= 1024L * 1024L || tempFile.length() >= (rawTsFile.length() * 0.35).toLong())
                            if (remuxOk) {
                                finalMime = "video/mp4"
                                if (finalFileName.lowercase().endsWith(".ts") || finalFileName.lowercase().endsWith(".m3u8")) {
                                    finalFileName = finalFileName.substringBeforeLast('.') + ".mp4"
                                } else if (!finalFileName.lowercase().endsWith(".mp4")) {
                                    finalFileName = "$finalFileName.mp4"
                                }
                            } else {
                                rawTsFile.copyTo(tempFile, overwrite = true)
                                finalMime = "video/mp2t"
                                if (finalFileName.lowercase().endsWith(".mp4") || finalFileName.lowercase().endsWith(".m3u8")) {
                                    finalFileName = finalFileName.substringBeforeLast('.') + ".ts"
                                } else if (!finalFileName.lowercase().endsWith(".ts")) {
                                    finalFileName = "$finalFileName.ts"
                                }
                            }
                        }
                    } finally {
                        runCatching { rawTsFile.delete() }
                        runCatching { rawAudioFile.delete() }
                    }
                } else {
                    val isVideoWanted = cleanMime.lowercase().startsWith("video/") ||
                        guessedName.substringAfterLast('.', "").lowercase() in setOf("mp4", "mov", "mkv", "webm", "m4v", "ts")
                    if (isVideoWanted && resolvedMime.lowercase().contains("text/html")) {
                        input.close()
                        throw IllegalStateException("服务器返回了网页而非视频文件（可能需要防盗链或登录验证）")
                    }

                    updateItem(item.id) {
                        it.copy(totalBytes = total, mimeType = resolvedMime, subFolder = finalSub)
                    }

                    var downloaded = if (isPartialResume) existingLen else 0L
                    var lastUiUpdate = 0L
                    input.use { inp ->
                        FileOutputStream(partFile, isPartialResume).use { fos ->
                            if (firstLen > 0) {
                                fos.write(firstChunk, 0, firstLen)
                                downloaded += firstLen
                                updateItem(item.id) { it.copy(downloadedBytes = downloaded) }
                            }
                            while (isActive) {
                                val read = inp.read(buf)
                                if (read <= 0) break
                                fos.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastUiUpdate >= 180L) {
                                    lastUiUpdate = now
                                    updateItem(item.id) { it.copy(downloadedBytes = downloaded, speedBytesPerSec = computeSpeed(item.id, downloaded, it.speedBytesPerSec)) }
                                }
                            }
                        }
                    }
                    if (!isActive) throw CancellationException("Cancelled")
                    partFile.copyTo(tempFile, overwrite = true)
                    if (isVideoWanted && tempFile.length() < 64 * 1024L) {
                        val headBytes = tempFile.inputStream().use { ins ->
                            val b = ByteArray(512)
                            val n = ins.read(b)
                            if (n > 0) String(b, 0, n, Charsets.UTF_8).trimStart().lowercase() else ""
                        }
                        if (tempFile.length() < 8 * 1024L || headBytes.startsWith("<!doctype") || headBytes.startsWith("<html") || headBytes.startsWith("<?xml") || headBytes.startsWith("{")) {
                            runCatching { partFile.delete() }
                            throw IllegalStateException("服务器返回了无效视频文件（仅 ${tempFile.length()} 字节）")
                        }
                    }
                }

                if (!isActive) throw CancellationException("Cancelled")

                val savedUri = if (customDirPath?.startsWith("app_private://") == true) {
                    val rel = customDirPath.removePrefix("app_private://").trim('/')
                    val baseRoot = context.getExternalFilesDir(null) ?: context.filesDir
                    val topName = rel.substringBefore('/').ifBlank { "TvBoxVideos" }
                    val topDir = File(baseRoot, topName).apply { mkdirs() }
                    runCatching {
                        val nomedia = File(topDir, ".nomedia")
                        if (!nomedia.exists()) nomedia.createNewFile()
                    }
                    val targetDir = File(baseRoot, rel).apply { mkdirs() }
                    val destFile = File(targetDir, finalFileName)
                    tempFile.copyTo(destFile, overwrite = true)
                    android.net.Uri.fromFile(destFile)
                } else {
                    OutputStorageHelper.saveFileToCustomTarget(
                        context = context,
                        subFolder = finalSub,
                        fileName = finalFileName,
                        mimeType = finalMime,
                        sourceFile = tempFile,
                        customDirPath = customDirPath,
                        customTreeUri = customTreeUri
                    ) ?: throw IllegalStateException("写入存储目录失败")
                }

                completedOk = true
                runCatching { partFile.delete() }
                runCatching { segDir.deleteRecursively() }

                updateItem(item.id) {
                    it.copy(
                        fileName = finalFileName,
                        mimeType = finalMime,
                        subFolder = finalSub,
                        downloadedBytes = tempFile.length(),
                        totalBytes = if (looksLikeM3u8 || total <= 0) tempFile.length() else total,
                        speedBytesPerSec = 0L,
                        status = DownloadStatus.COMPLETED,
                        savedUri = savedUri.toString()
                    )
                }
                AppLogManager.log("BROWSER", "下载完成: $finalFileName -> $finalSub (${tempFile.length()} bytes)")
            } catch (_: CancellationException) {
                val isPaused = pausedIds.remove(item.id)
                updateItem(item.id) {
                    it.copy(
                        status = if (isPaused) DownloadStatus.PAUSED else DownloadStatus.CANCELLED,
                        speedBytesPerSec = 0L
                    )
                }
            } catch (t: Throwable) {
                AppLogManager.log("BROWSER", "下载失败: $guessedName (${t.message})")
                updateItem(item.id) {
                    it.copy(status = DownloadStatus.FAILED, errorMessage = t.message ?: "下载失败", speedBytesPerSec = 0L)
                }
            } finally {
                runCatching { conn?.disconnect() }
                runCatching { tempFile.delete() }
                if (completedOk) {
                    runCatching { partFile.delete() }
                    runCatching { segDir.deleteRecursively() }
                }
                activeJobs.remove(item.id)
                drainQueue()
            }
        }
        activeJobs[item.id] = job
    }

    fun cancelDownload(id: String) {
        pausedIds.remove(id)
        synchronized(queueLock) { pendingQueue.removeAll { it.first == id } }
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        drainQueue()
    }

    fun removeRecord(id: String) {
        cancelDownload(id)
        val cacheDir = File(context.cacheDir, "browser_dl")
        runCatching { File(cacheDir, "$id.part").delete() }
        runCatching { File(cacheDir, "$id.tmp").delete() }
        runCatching { File(cacheDir, "hls_$id").deleteRecursively() }
        updateList { it.filterNot { item -> item.id == id } }
    }

    fun clearFinished() {
        updateList { it.filter { item -> item.status == DownloadStatus.DOWNLOADING } }
    }

    @Synchronized
    private fun updateList(transform: (List<DownloadTaskItem>) -> List<DownloadTaskItem>) {
        val next = transform(_items.value)
        _items.value = next
        persistHistory(next)
    }

    @Synchronized
    private fun updateItem(id: String, transform: (DownloadTaskItem) -> DownloadTaskItem) {
        val next = _items.value.map { if (it.id == id) transform(it) else it }
        _items.value = next
        persistHistory(next)
    }

    private data class HlsDownloadResult(val isFmp4: Boolean, val hasAudio: Boolean = false)
    private data class HlsSegment(
        val url: String,
        val seq: Long,
        val keyUri: String?,
        val keyIvHex: String?
    )

    private fun openUrlWithRedirects(
        targetUrl: String,
        userAgent: String?,
        refererUrl: String?,
        proxy: Proxy?,
        rangeStart: Long = 0L
    ): HttpURLConnection {
        var currentUrl = targetUrl
        var redirects = 0
        while (redirects < 6) {
            val u = URL(currentUrl)
            val c = (if (proxy != null) u.openConnection(proxy) else u.openConnection()) as HttpURLConnection
            if (c is javax.net.ssl.HttpsURLConnection) {
                permissiveSslFactory?.let { c.sslSocketFactory = it }
                c.hostnameVerifier = permissiveHostVerifier
            }
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("Connection", "keep-alive")
            c.setRequestProperty("Accept-Encoding", "identity")
            c.instanceFollowRedirects = false
            if (!userAgent.isNullOrBlank()) c.setRequestProperty("User-Agent", userAgent)
            if (rangeStart > 0L) {
                c.setRequestProperty("Range", "bytes=$rangeStart-")
            }
            if (!refererUrl.isNullOrBlank()) {
                c.setRequestProperty("Referer", refererUrl)
                runCatching {
                    val ru = URL(refererUrl)
                    c.setRequestProperty("Origin", "${ru.protocol}://${ru.authority}")
                }
            }
            val cookie = runCatching { CookieManager.getInstance().getCookie(currentUrl) }.getOrNull()
            if (!cookie.isNullOrBlank()) c.setRequestProperty("Cookie", cookie)

            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: return c
                currentUrl = URL(u, loc).toString()
                c.disconnect()
                redirects++
            } else {
                return c
            }
        }
        throw IllegalStateException("重定向次数过多")
    }

    private fun fetchBytes(
        targetUrl: String,
        userAgent: String?,
        refererUrl: String?,
        proxy: Proxy?
    ): ByteArray {
        val c = openUrlWithRedirects(targetUrl, userAgent, refererUrl, proxy)
        try {
            val code = c.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    private fun parseAttrValue(line: String, key: String): String? {
        val regex = Regex("(?:^|,|\\s)$key=(?:\"([^\"]*)\"|([^,]*))")
        val m = regex.find(line) ?: return null
        return m.groupValues[1].ifEmpty { m.groupValues[2] }.trim()
    }

    private fun resolveAudioPlaylistUri(masterText: String, audioGroupId: String?): String? {
        val audioLines = masterText.lines()
            .map { it.trim() }
            .filter { it.startsWith("#EXT-X-MEDIA:") && parseAttrValue(it, "TYPE")?.equals("AUDIO", ignoreCase = true) == true }
            .filter { !parseAttrValue(it, "URI").isNullOrBlank() }
        if (audioLines.isEmpty()) return null
        val groupMatched = if (!audioGroupId.isNullOrBlank()) {
            audioLines.filter { parseAttrValue(it, "GROUP-ID") == audioGroupId }
        } else emptyList()
        val candidates = groupMatched.ifEmpty { audioLines }
        val chosen = candidates.firstOrNull { parseAttrValue(it, "DEFAULT")?.equals("YES", ignoreCase = true) == true }
            ?: candidates.firstOrNull { parseAttrValue(it, "AUTOSELECT")?.equals("YES", ignoreCase = true) == true }
            ?: candidates.first()
        return parseAttrValue(chosen, "URI")
    }

    private suspend fun downloadHlsStream(
        taskId: String,
        playlistUrl: String,
        playlistText: String,
        userAgent: String?,
        refererUrl: String?,
        proxy: Proxy?,
        segDir: File,
        outFile: File,
        outAudioFile: File,
        threads: Int,
        isActiveCheck: () -> Boolean
    ): HlsDownloadResult = coroutineScope {
        var mediaUrl = playlistUrl
        var mediaText = playlistText
        var audioMediaUrl: String? = null

        if (mediaText.contains("#EXT-X-STREAM-INF")) {
            val lines = mediaText.lines().map { it.trim() }
            var bestBw = -1L
            var bestUri: String? = null
            var bestInfLine: String? = null
            for (i in lines.indices) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = parseAttrValue(line, "BANDWIDTH")?.toLongOrNull() ?: 0L
                    val nextUri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                    if (nextUri != null && bw >= bestBw) {
                        bestBw = bw
                        bestUri = nextUri
                        bestInfLine = line
                    }
                }
            }
            val chosen = bestUri ?: throw IllegalStateException("未找到可用的视频清晰度流")
            val audioGroupId = bestInfLine?.let { parseAttrValue(it, "AUDIO") }
            val audioRelUri = resolveAudioPlaylistUri(mediaText, audioGroupId)
            if (!audioRelUri.isNullOrBlank()) {
                audioMediaUrl = URL(URL(playlistUrl), audioRelUri).toString()
            }
            mediaUrl = URL(URL(mediaUrl), chosen).toString()
            mediaText = String(fetchBytes(mediaUrl, userAgent, refererUrl, proxy), Charsets.UTF_8)
        }

        val videoIsFmp4 = downloadSingleHlsMediaPlaylist(
            taskId = taskId,
            mediaUrl = mediaUrl,
            mediaText = mediaText,
            userAgent = userAgent,
            refererUrl = refererUrl,
            proxy = proxy,
            segDir = segDir,
            outFile = outFile,
            threads = threads,
            updateProgress = true,
            isActiveCheck = isActiveCheck
        )

        var hasAudio = false
        if (!audioMediaUrl.isNullOrBlank()) {
            val audioResult = runCatching {
                val audioText = String(fetchBytes(audioMediaUrl, userAgent, refererUrl, proxy), Charsets.UTF_8)
                val audioSegDir = File(segDir, "audio")
                downloadSingleHlsMediaPlaylist(
                    taskId = taskId,
                    mediaUrl = audioMediaUrl,
                    mediaText = audioText,
                    userAgent = userAgent,
                    refererUrl = refererUrl,
                    proxy = proxy,
                    segDir = audioSegDir,
                    outFile = outAudioFile,
                    threads = threads,
                    updateProgress = false,
                    isActiveCheck = isActiveCheck
                )
            }
            hasAudio = audioResult.isSuccess && outAudioFile.exists() && outAudioFile.length() > 0L
        }

        HlsDownloadResult(isFmp4 = videoIsFmp4, hasAudio = hasAudio)
    }

    private suspend fun downloadSingleHlsMediaPlaylist(
        taskId: String,
        mediaUrl: String,
        mediaText: String,
        userAgent: String?,
        refererUrl: String?,
        proxy: Proxy?,
        segDir: File,
        outFile: File,
        threads: Int,
        updateProgress: Boolean,
        isActiveCheck: () -> Boolean
    ): Boolean = coroutineScope {

        val base = URL(mediaUrl)
        var mediaSeq = 0L
        var curKeyUri: String? = null
        var curKeyIv: String? = null
        var mapUri: String? = null
        var pendingDur = 0.0
        var totalSegsParsed = 0
        data class SegBlock(val items: MutableList<HlsSegment> = mutableListOf(), var durSec: Double = 0.0)
        val blocks = mutableListOf(SegBlock())

        for (rawLine in mediaText.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    mediaSeq = line.substringAfter(":").trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-DISCONTINUITY") -> {
                    if (blocks.last().items.isNotEmpty()) {
                        blocks.add(SegBlock())
                    }
                }
                line.startsWith("#EXTINF:") -> {
                    pendingDur = line.substringAfter(":").substringBefore(",").trim().toDoubleOrNull() ?: 0.0
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    val method = parseAttrValue(line, "METHOD")?.uppercase() ?: "NONE"
                    if (method == "NONE") {
                        curKeyUri = null
                        curKeyIv = null
                    } else if (method == "AES-128") {
                        val u = parseAttrValue(line, "URI")
                        curKeyUri = if (!u.isNullOrBlank()) URL(base, u).toString() else null
                        curKeyIv = parseAttrValue(line, "IV")
                    } else {
                        throw IllegalStateException("暂不支持加密方式: $method")
                    }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val u = parseAttrValue(line, "URI")
                    if (!u.isNullOrBlank() && mapUri == null) {
                        mapUri = URL(base, u).toString()
                    }
                }
                !line.startsWith("#") -> {
                    val segUrl = URL(base, line).toString()
                    val curBlock = blocks.last()
                    curBlock.items.add(
                        HlsSegment(
                            url = segUrl,
                            seq = mediaSeq + totalSegsParsed,
                            keyUri = curKeyUri,
                            keyIvHex = curKeyIv
                        )
                    )
                    curBlock.durSec += if (pendingDur > 0.0) pendingDur else 4.0
                    pendingDur = 0.0
                    totalSegsParsed++
                }
            }
        }

        val nonEmptyBlocks = blocks.filter { it.items.isNotEmpty() }
        val segments: List<HlsSegment> = if (nonEmptyBlocks.size >= 2) {
            val maxDur = nonEmptyBlocks.maxOf { it.durSec }
            if (maxDur >= 180.0) {
                val kept = nonEmptyBlocks.filter { !(it.durSec <= 95.0 && it.durSec < maxDur * 0.15) }
                val finalBlocks = kept.ifEmpty { nonEmptyBlocks }
                val droppedCount = nonEmptyBlocks.sumOf { it.items.size } - finalBlocks.sumOf { it.items.size }
                if (droppedCount > 0) {
                    AppLogManager.log("DOWNLOAD", "已自动过滤 M3U8 插播广告分片 $droppedCount 个")
                }
                finalBlocks.flatMap { it.items }
            } else {
                nonEmptyBlocks.flatMap { it.items }
            }
        } else {
            nonEmptyBlocks.flatMap { it.items }
        }

        if (segments.isEmpty()) {
            throw IllegalStateException("播放列表中没有视频分片")
        }

        segDir.mkdirs()
        val keyCache = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
        val downloadedBytes = AtomicLong(0L)
        val doneCount = AtomicInteger(0)
        val totalSegs = segments.size
        if (updateProgress) {
            updateItem(taskId) {
                it.copy(mimeType = "video/mp4", subFolder = OutputStorageHelper.SUB_VIDEOS, totalBytes = -1L)
            }
        }

        val initFile = File(segDir, "init.bin")
        if (mapUri != null) {
            if (!initFile.exists() || initFile.length() == 0L) {
                val initBytes = fetchBytes(mapUri, userAgent, refererUrl, proxy)
                initFile.writeBytes(initBytes)
            }
            downloadedBytes.addAndGet(initFile.length())
        }

        val failedCount = AtomicInteger(0)
        val validCount = AtomicInteger(0)
        val maxAllowedFailures = maxOf(2, totalSegs / 50)
        val effThreads = if (threads <= 8) 16 else threads.coerceIn(1, 24)
        val sem = Semaphore(effThreads)
        segments.mapIndexed { idx, seg ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    if (!isActiveCheck()) throw CancellationException("Cancelled")
                    val segFile = File(segDir, "seg_${idx.toString().padStart(6, '0')}.bin")
                    val existingSize = if (segFile.exists() && segFile.length() > 0L) segFile.length() else 0L
                    val segSize = if (existingSize > 0L) {
                        validCount.incrementAndGet()
                        existingSize
                    } else {
                        var segBytes: ByteArray? = null
                        var lastSegErr: Throwable? = null
                        for (attempt in 0 until 3) {
                            if (!isActiveCheck()) throw CancellationException("Cancelled")
                            try {
                                segBytes = fetchBytes(seg.url, userAgent, refererUrl, proxy)
                                break
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                lastSegErr = e
                                if (attempt < 2) kotlinx.coroutines.delay(300L * (attempt + 1))
                            }
                        }
                        if (segBytes == null) {
                            val fails = failedCount.incrementAndGet()
                            if (fails > maxAllowedFailures) {
                                throw (lastSegErr ?: IllegalStateException("分片 #$idx 下载失败"))
                            }
                            0L
                        } else {
                            var processed = segBytes
                            if (seg.keyUri != null) {
                                val keyBytes = keyCache.getOrPut(seg.keyUri) {
                                    var kb: ByteArray? = null
                                    var kErr: Throwable? = null
                                    for (ka in 0 until 3) {
                                        try {
                                            kb = fetchBytes(seg.keyUri, userAgent, refererUrl, proxy)
                                            break
                                        } catch (e: Throwable) {
                                            kErr = e
                                            if (ka < 2) kotlinx.coroutines.delay(250L)
                                        }
                                    }
                                    kb ?: throw (kErr ?: IllegalStateException("密钥获取失败"))
                                }
                                if (keyBytes.size == 16) {
                                    val iv = buildHlsIv(seg.keyIvHex, seg.seq)
                                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
                                    processed = cipher.doFinal(processed)
                                }
                            }
                            if (mapUri == null) {
                                if (processed.size > 377 &&
                                    !(processed[0] == 0x47.toByte() && processed[188] == 0x47.toByte() && processed[376] == 0x47.toByte())
                                ) {
                                    var foundTsOff = -1
                                    val limit = minOf(processed.size - 377, 524288)
                                    for (off in 1 until limit) {
                                        if (processed[off] == 0x47.toByte() &&
                                            processed[off + 188] == 0x47.toByte() &&
                                            processed[off + 376] == 0x47.toByte() &&
                                            (off + 564 >= processed.size || processed[off + 564] == 0x47.toByte())
                                        ) {
                                            foundTsOff = off
                                            break
                                        }
                                    }
                                    if (foundTsOff > 0) {
                                        processed = processed.copyOfRange(foundTsOff, processed.size)
                                    } else {
                                        val hexHead = processed.take(16).joinToString(" ") { "%02X".format(it) }
                                        AppLogManager.log("DOWNLOAD", "跳过非TS分片#$idx len=${processed.size} head=$hexHead")
                                        processed = ByteArray(0)
                                    }
                                }
                            }
                            if (processed.isNotEmpty()) {
                                segFile.writeBytes(processed)
                                validCount.incrementAndGet()
                            }
                            processed.size.toLong()
                        }
                    }
                    val curBytes = downloadedBytes.addAndGet(segSize)
                    val curDone = doneCount.incrementAndGet()
                    if (updateProgress) {
                        val avg = if (curDone > 0) curBytes.toDouble() / curDone.toDouble() else 0.0
                        val estTotal = (avg * totalSegs).toLong()
                        updateItem(taskId) {
                            it.copy(
                                downloadedBytes = curBytes,
                                totalBytes = maxOf(estTotal, curBytes),
                                speedBytesPerSec = computeSpeed(taskId, curBytes, it.speedBytesPerSec)
                            )
                        }
                    }
                }
            }
        }.awaitAll()

        if (!isActiveCheck()) throw CancellationException("Cancelled")
        BufferedOutputStream(FileOutputStream(outFile), 262144).use { out ->
            if (mapUri != null && initFile.exists()) {
                initFile.inputStream().use { it.copyTo(out) }
            }
            for (idx in segments.indices) {
                if (!isActiveCheck()) throw CancellationException("Cancelled")
                val segFile = File(segDir, "seg_${idx.toString().padStart(6, '0')}.bin")
                if (segFile.exists()) {
                    segFile.inputStream().use { it.copyTo(out) }
                }
            }
        }
        if (validCount.get() == 0 || outFile.length() < 32 * 1024L) {
            runCatching { outFile.delete() }
            throw IllegalStateException("未获取到有效视频分片（链接可能已失效或受防盗链限制）")
        }
        mapUri != null
    }

    private fun buildHlsIv(ivHex: String?, seq: Long): ByteArray {
        val iv = ByteArray(16)
        if (!ivHex.isNullOrBlank()) {
            val clean = ivHex.removePrefix("0x").removePrefix("0X").padStart(32, '0').takeLast(32)
            for (i in 0 until 16) {
                iv[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            return iv
        }
        var s = seq
        for (i in 15 downTo 8) {
            iv[i] = (s and 0xFF).toByte()
            s = s ushr 8
        }
        return iv
    }

    private fun remuxTsToMp4(tsFile: File, mp4File: File) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(tsFile.absolutePath)
            muxer = MediaMuxer(mp4File.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val trackMap = HashMap<Int, Int>()
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    trackMap[i] = muxer.addTrack(fmt)
                }
            }
            if (trackMap.isEmpty()) throw IllegalStateException("未找到音视频轨道")
            muxer.start()
            val buf = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            val lastPtsByTrack = HashMap<Int, Long>()
            val ptsOffsetByTrack = HashMap<Int, Long>()
            var bFrameCount = 0
            while (true) {
                val trackIdx = extractor.sampleTrackIndex
                if (trackIdx < 0) break
                val size = extractor.readSampleData(buf, 0)
                if (size < 0) break
                val dstTrack = trackMap[trackIdx]
                if (dstTrack != null) {
                    val rawPts = extractor.sampleTime.coerceAtLeast(0L)
                    val prevPts = lastPtsByTrack[dstTrack] ?: -1L
                    var ptsOffset = ptsOffsetByTrack[dstTrack] ?: 0L
                    var adjPts = rawPts + ptsOffset
                    if (prevPts >= 0L) {
                        if (adjPts + 500_000L < prevPts || adjPts - prevPts > 10_000_000L) {
                            ptsOffset = prevPts + 33_333L - rawPts
                            ptsOffsetByTrack[dstTrack] = ptsOffset
                            adjPts = rawPts + ptsOffset
                        } else if (adjPts < prevPts) {
                            bFrameCount++
                            if (bFrameCount > 5) {
                                throw IllegalStateException("包含B帧重排，保留TS原流以保证满帧流畅播放")
                            }
                        }
                    }
                    val safePts = if (adjPts <= prevPts) prevPts + 1L else adjPts
                    lastPtsByTrack[dstTrack] = safePts
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = safePts
                    var sampleFlags = extractor.sampleFlags
                    if ((sampleFlags and MediaCodec.BUFFER_FLAG_KEY_FRAME) == 0 && size >= 5) {
                        val checkLen = minOf(size, 256)
                        var isIdr = false
                        var k = 0
                        while (k + 4 < checkLen) {
                            val b0 = buf.get(k).toInt() and 0xFF
                            val b1 = buf.get(k + 1).toInt() and 0xFF
                            val b2 = buf.get(k + 2).toInt() and 0xFF
                            val b3 = buf.get(k + 3).toInt() and 0xFF
                            if (b0 == 0 && b1 == 0 && b2 == 0 && b3 == 1) {
                                val nal = buf.get(k + 4).toInt() and 0x1F
                                if (nal == 5) { isIdr = true; break }
                                k += 4
                            } else if (b0 == 0 && b1 == 0 && b2 == 1) {
                                val nal = buf.get(k + 3).toInt() and 0x1F
                                if (nal == 5) { isIdr = true; break }
                                k += 3
                            } else {
                                k++
                            }
                        }
                        if (isIdr) sampleFlags = sampleFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                    }
                    info.flags = sampleFlags
                    muxer.writeSampleData(dstTrack, buf, info)
                }
                extractor.advance()
            }
            muxer.stop()
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }


    private fun muxVideoAndAudioToMp4(videoFile: File, audioFile: File, mp4File: File) {
        val vExtractor = MediaExtractor()
        val aExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            vExtractor.setDataSource(videoFile.absolutePath)
            aExtractor.setDataSource(audioFile.absolutePath)
            muxer = MediaMuxer(mp4File.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var vSrcTrack = -1
            var vDstTrack = -1
            for (i in 0 until vExtractor.trackCount) {
                val fmt = vExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    vExtractor.selectTrack(i)
                    vSrcTrack = i
                    vDstTrack = muxer.addTrack(fmt)
                    break
                }
            }
            var aSrcTrack = -1
            var aDstTrack = -1
            for (i in 0 until aExtractor.trackCount) {
                val fmt = aExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    aExtractor.selectTrack(i)
                    aSrcTrack = i
                    aDstTrack = muxer.addTrack(fmt)
                    break
                }
            }
            if (vDstTrack < 0) throw IllegalStateException("未找到视频轨道")
            muxer.start()

            val buf = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            var lastVPts = -1L
            var lastAPts = -1L

            while (true) {
                val vIdx = vExtractor.sampleTrackIndex
                val aIdx = if (aDstTrack >= 0) aExtractor.sampleTrackIndex else -1
                if (vIdx < 0 && aIdx < 0) break

                val takeVideo = when {
                    vIdx < 0 -> false
                    aIdx < 0 -> true
                    else -> vExtractor.sampleTime <= aExtractor.sampleTime
                }

                if (takeVideo) {
                    val size = vExtractor.readSampleData(buf, 0)
                    if (size >= 0 && vIdx == vSrcTrack) {
                        val rawPts = vExtractor.sampleTime.coerceAtLeast(0L)
                        val safePts = if (rawPts < lastVPts) lastVPts else rawPts
                        lastVPts = safePts
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = safePts
                        info.flags = vExtractor.sampleFlags
                        muxer.writeSampleData(vDstTrack, buf, info)
                    }
                    vExtractor.advance()
                } else {
                    val size = aExtractor.readSampleData(buf, 0)
                    if (size >= 0 && aIdx == aSrcTrack) {
                        val rawPts = aExtractor.sampleTime.coerceAtLeast(0L)
                        val safePts = if (rawPts < lastAPts) lastAPts else rawPts
                        lastAPts = safePts
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = safePts
                        info.flags = aExtractor.sampleFlags
                        muxer.writeSampleData(aDstTrack, buf, info)
                    }
                    aExtractor.advance()
                }
            }
            muxer.stop()
        } finally {
            runCatching { muxer?.release() }
            runCatching { vExtractor.release() }
            runCatching { aExtractor.release() }
        }
    }

    data class PendingTvBoxPlayRequest(
        val folderTitle: String,
        val items: List<DownloadTaskItem>,
        val clickedIndex: Int
    )

    companion object {
        @Volatile
        private var INSTANCE: BrowserDownloadManager? = null

        fun getInstance(context: Context, proxyManager: ProxyManager): BrowserDownloadManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BrowserDownloadManager(context.applicationContext, proxyManager).also {
                    INSTANCE = it
                }
            }
        }

        @Volatile
        var pendingTvBoxPlayRequest: PendingTvBoxPlayRequest? = null

        const val KEY_HISTORY = "download_history_json"
    }
}
