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
import kotlinx.coroutines.launch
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
    val createdAtMs: Long = System.currentTimeMillis()
)

class BrowserDownloadManager(
    private val context: Context,
    private val proxyManager: ProxyManager
) {
    private val prefs = context.getSharedPreferences("toolbox_downloads", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = mutableMapOf<String, Job>()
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
                    DownloadStatus.CANCELLED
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
                    createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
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
        refererUrl: String? = null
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
            status = DownloadStatus.DOWNLOADING
        )
        updateList { listOf(item) + it }

        val job = scope.launch {
            val cacheDir = File(context.cacheDir, "browser_dl").apply { mkdirs() }
            val tempFile = File(cacheDir, "${item.id}.tmp")
            var conn: HttpURLConnection? = null

            try {
                val proxy = proxyManager.activeJavaProxy()
                conn = openUrlWithRedirects(url, userAgent, refererUrl, proxy)
                val activeConn = conn
                val code = activeConn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code")
                }

                val finalUrl = activeConn.url?.toString() ?: url
                val total = activeConn.contentLengthLong.takeIf { it > 0L } ?: contentLength
                val resolvedMime = activeConn.contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }
                    ?: cleanMime
                val isUrlM3u8 = finalUrl.substringBefore('?').lowercase().endsWith(".m3u8") ||
                    url.substringBefore('?').lowercase().endsWith(".m3u8")
                val isMimeM3u8 = resolvedMime.lowercase().contains("mpegurl")

                val buf = ByteArray(16 * 1024)
                val input = activeConn.inputStream
                val firstLen = input.read(buf)
                val firstChunk = if (firstLen > 0) buf.copyOf(firstLen) else ByteArray(0)
                val headStr = if (firstChunk.isNotEmpty()) {
                    String(firstChunk, 0, minOf(firstChunk.size, 64), Charsets.UTF_8).trimStart()
                } else ""
                val looksLikeM3u8 = isUrlM3u8 || isMimeM3u8 || headStr.startsWith("#EXTM3U")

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
                    try {
                        val hlsResult = downloadHlsStream(
                            taskId = item.id,
                            playlistUrl = finalUrl,
                            playlistText = playlistText,
                            userAgent = userAgent,
                            refererUrl = refererUrl ?: url,
                            proxy = proxy,
                            outFile = rawTsFile,
                            isActiveCheck = { isActive }
                        )
                        finalMime = "video/mp4"
                        finalSub = OutputStorageHelper.SUB_VIDEOS
                        if (hlsResult.isFmp4) {
                            rawTsFile.copyTo(tempFile, overwrite = true)
                        } else {
                            val remuxOk = runCatching {
                                remuxTsToMp4(rawTsFile, tempFile)
                            }.isSuccess && tempFile.exists() && tempFile.length() > 1024L
                            if (!remuxOk) {
                                rawTsFile.copyTo(tempFile, overwrite = true)
                                finalMime = "video/mp2t"
                                if (finalFileName.lowercase().endsWith(".mp4") || finalFileName.lowercase().endsWith(".m3u8")) {
                                    finalFileName = finalFileName.substringBeforeLast('.') + ".ts"
                                }
                            }
                        }
                    } finally {
                        runCatching { rawTsFile.delete() }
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

                    var downloaded = 0L
                    var lastUiUpdate = 0L
                    input.use { inp ->
                        FileOutputStream(tempFile).use { fos ->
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
                }

                if (!isActive) throw CancellationException("Cancelled")

                val savedUri = OutputStorageHelper.saveFileToCustomTarget(
                    context = context,
                    subFolder = finalSub,
                    fileName = finalFileName,
                    mimeType = finalMime,
                    sourceFile = tempFile,
                    customDirPath = customDirPath,
                    customTreeUri = customTreeUri
                ) ?: throw IllegalStateException("写入存储目录失败")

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
                updateItem(item.id) { it.copy(status = DownloadStatus.CANCELLED) }
            } catch (t: Throwable) {
                AppLogManager.log("BROWSER", "下载失败: $guessedName (${t.message})")
                updateItem(item.id) {
                    it.copy(status = DownloadStatus.FAILED, errorMessage = t.message ?: "下载失败")
                }
            } finally {
                runCatching { conn?.disconnect() }
                runCatching { tempFile.delete() }
                activeJobs.remove(item.id)
            }
        }
        activeJobs[item.id] = job
        return item
    }

    fun cancelDownload(id: String) {
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
    }

    fun removeRecord(id: String) {
        cancelDownload(id)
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

    private data class HlsDownloadResult(val isFmp4: Boolean)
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
        proxy: Proxy?
    ): HttpURLConnection {
        var currentUrl = targetUrl
        var redirects = 0
        while (redirects < 6) {
            val u = URL(currentUrl)
            val c = (if (proxy != null) u.openConnection(proxy) else u.openConnection()) as HttpURLConnection
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = false
            if (!userAgent.isNullOrBlank()) c.setRequestProperty("User-Agent", userAgent)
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
        val regex = Regex("$key=(?:\"([^\"]*)\"|([^,]*))")
        val m = regex.find(line) ?: return null
        return m.groupValues[1].ifEmpty { m.groupValues[2] }.trim()
    }

    private fun downloadHlsStream(
        taskId: String,
        playlistUrl: String,
        playlistText: String,
        userAgent: String?,
        refererUrl: String?,
        proxy: Proxy?,
        outFile: File,
        isActiveCheck: () -> Boolean
    ): HlsDownloadResult {
        var mediaUrl = playlistUrl
        var mediaText = playlistText

        if (mediaText.contains("#EXT-X-STREAM-INF")) {
            val lines = mediaText.lines().map { it.trim() }
            var bestBw = -1L
            var bestUri: String? = null
            for (i in lines.indices) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = parseAttrValue(line, "BANDWIDTH")?.toLongOrNull() ?: 0L
                    val nextUri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                    if (nextUri != null && bw >= bestBw) {
                        bestBw = bw
                        bestUri = nextUri
                    }
                }
            }
            val chosen = bestUri ?: throw IllegalStateException("未找到可用的视频清晰度流")
            mediaUrl = URL(URL(mediaUrl), chosen).toString()
            mediaText = String(fetchBytes(mediaUrl, userAgent, refererUrl, proxy), Charsets.UTF_8)
        }

        val base = URL(mediaUrl)
        var mediaSeq = 0L
        var curKeyUri: String? = null
        var curKeyIv: String? = null
        var mapUri: String? = null
        val segments = mutableListOf<HlsSegment>()

        for (rawLine in mediaText.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    mediaSeq = line.substringAfter(":").trim().toLongOrNull() ?: 0L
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
                    segments.add(
                        HlsSegment(
                            url = segUrl,
                            seq = mediaSeq + segments.size,
                            keyUri = curKeyUri,
                            keyIvHex = curKeyIv
                        )
                    )
                }
            }
        }

        if (segments.isEmpty()) {
            throw IllegalStateException("播放列表中没有视频分片")
        }

        val keyCache = mutableMapOf<String, ByteArray>()
        var downloadedBytes = 0L
        val totalSegs = segments.size
        updateItem(taskId) {
            it.copy(mimeType = "video/mp4", subFolder = OutputStorageHelper.SUB_VIDEOS, totalBytes = -1L)
        }

        BufferedOutputStream(FileOutputStream(outFile), 65536).use { out ->
            if (mapUri != null) {
                val initBytes = fetchBytes(mapUri, userAgent, refererUrl, proxy)
                out.write(initBytes)
                downloadedBytes += initBytes.size
            }
            for ((idx, seg) in segments.withIndex()) {
                if (!isActiveCheck()) throw CancellationException("Cancelled")
                var segBytes = fetchBytes(seg.url, userAgent, refererUrl, proxy)
                if (seg.keyUri != null) {
                    val keyBytes = keyCache.getOrPut(seg.keyUri) {
                        fetchBytes(seg.keyUri, userAgent, refererUrl, proxy)
                    }
                    if (keyBytes.size == 16) {
                        val iv = buildHlsIv(seg.keyIvHex, seg.seq)
                        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
                        segBytes = cipher.doFinal(segBytes)
                    }
                }
                out.write(segBytes)
                downloadedBytes += segBytes.size
                val estTotal = ((downloadedBytes.toDouble() / (idx + 1).toDouble()) * totalSegs).toLong()
                updateItem(taskId) {
                    it.copy(
                        downloadedBytes = downloadedBytes,
                        totalBytes = maxOf(estTotal, downloadedBytes),
                        speedBytesPerSec = computeSpeed(taskId, downloadedBytes, it.speedBytesPerSec)
                    )
                }
            }
        }
        return HlsDownloadResult(isFmp4 = mapUri != null)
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
            while (true) {
                val trackIdx = extractor.sampleTrackIndex
                if (trackIdx < 0) break
                val size = extractor.readSampleData(buf, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                val dstTrack = trackMap[trackIdx]
                if (dstTrack != null) {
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

    private companion object {
        const val KEY_HISTORY = "download_history_json"
    }
}
