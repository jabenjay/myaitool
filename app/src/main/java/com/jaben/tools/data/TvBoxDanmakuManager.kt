package com.jaben.tools.data

import android.content.Context
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * 管理 LogVar (danmu_api) 弹幕源与弹幕匹配/拉取。
 * 内置默认弹幕源地址采用字节混淆存储，不在 UI、本地存储、日志或错误提示中暴露真实地址。
 */
class TvBoxDanmakuManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("jools_tvbox_danmaku", Context.MODE_PRIVATE)

    companion object {
        const val BUILTIN_SOURCE_ID = "builtin_default_danmaku"
        private const val KEY_CUSTOM_SOURCES = "custom_danmaku_sources"
        private const val KEY_SOURCE_ORDER = "danmaku_source_order"
        private const val KEY_ACTIVE_SOURCE_ID = "active_danmaku_source_id"
        private const val KEY_SETTINGS = "danmaku_settings"

        // XOR-obfuscated bytes so the real default endpoint is never stored or displayed in plaintext
        private const val SECRET_KEY = 0x5A
        private val SECRET_BYTES = intArrayOf(
            50, 46, 46, 42, 96, 117, 117, 107, 110, 108, 116, 111, 108, 116, 107, 111,
            105, 116, 107, 108, 104, 96, 99, 105, 104, 107, 117, 108, 106, 105, 111, 98,
            99, 110, 98, 107
        )

        private fun decodeBuiltinUrl(): String {
            val sb = StringBuilder(SECRET_BYTES.size)
            for (b in SECRET_BYTES) {
                sb.append((b xor SECRET_KEY).toChar())
            }
            return sb.toString()
        }
    }

    fun getSources(): List<DanmakuSource> {
        val builtin = DanmakuSource(
            id = BUILTIN_SOURCE_ID,
            name = "默认弹幕源",
            url = "", // 故意留空，界面永远不展示真实地址
            isBuiltinHidden = true
        )
        val raw = prefs.getString(KEY_CUSTOM_SOURCES, null).orEmpty()
        if (raw.isBlank()) return listOf(builtin)
        val customs = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    val url = obj.optString("url")
                    if (id.isNotBlank() && url.isNotBlank()) {
                        add(DanmakuSource(id = id, name = name.ifBlank { "自定义弹幕源" }, url = url, isBuiltinHidden = false))
                    }
                }
            }
        }.getOrDefault(emptyList())
        val all = listOf(builtin) + customs
        val orderRaw = prefs.getString(KEY_SOURCE_ORDER, null).orEmpty()
        if (orderRaw.isBlank()) return all
        val orderIds = runCatching {
            val arr = JSONArray(orderRaw)
            buildList { for (i in 0 until arr.length()) add(arr.optString(i)) }
        }.getOrDefault(emptyList())
        if (orderIds.isEmpty()) return all
        val byId = all.associateBy { it.id }
        return orderIds.mapNotNull { byId[it] } + all.filter { it.id !in orderIds }
    }

    fun saveSourceOrder(orderedIds: List<String>) {
        val arr = JSONArray()
        orderedIds.forEach { arr.put(it) }
        prefs.edit().putString(KEY_SOURCE_ORDER, arr.toString()).apply()
    }

    fun getActiveSourceId(): String {
        val saved = prefs.getString(KEY_ACTIVE_SOURCE_ID, BUILTIN_SOURCE_ID).orEmpty()
        val all = getSources()
        return if (all.any { it.id == saved }) saved else BUILTIN_SOURCE_ID
    }

    fun setActiveSourceId(id: String) {
        prefs.edit().putString(KEY_ACTIVE_SOURCE_ID, id).apply()
    }

    fun addCustomSource(name: String, url: String): DanmakuSource {
        val cleanUrl = url.trim().trimEnd('/')
        val cleanName = name.trim().ifBlank { "自定义弹幕源" }
        val item = DanmakuSource(
            id = "dm_${UUID.randomUUID()}",
            name = cleanName,
            url = cleanUrl,
            isBuiltinHidden = false
        )
        val current = getSources().filter { !it.isBuiltinHidden } + item
        saveCustomSources(current)
        setActiveSourceId(item.id)
        return item
    }

    fun updateCustomSource(id: String, name: String, url: String) {
        if (id == BUILTIN_SOURCE_ID) return
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val updated = getSources().filter { !it.isBuiltinHidden }.map { src ->
            if (src.id == id) src.copy(name = name.trim().ifBlank { src.name }, url = cleanUrl) else src
        }
        saveCustomSources(updated)
    }

    fun deleteCustomSource(id: String) {
        if (id == BUILTIN_SOURCE_ID) return
        val remaining = getSources().filter { !it.isBuiltinHidden && it.id != id }
        saveCustomSources(remaining)
        if (getActiveSourceId() == id) {
            setActiveSourceId(BUILTIN_SOURCE_ID)
        }
    }

    private fun saveCustomSources(list: List<DanmakuSource>) {
        val arr = JSONArray()
        list.forEach { src ->
            arr.put(JSONObject().apply {
                put("id", src.id)
                put("name", src.name)
                put("url", src.url)
            })
        }
        prefs.edit().putString(KEY_CUSTOM_SOURCES, arr.toString()).apply()
    }

    fun getSettings(): DanmakuSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return DanmakuSettings()
        return runCatching {
            val obj = JSONObject(raw)
            DanmakuSettings(
                enabled = obj.optBoolean("enabled", true),
                opacity = obj.optDouble("opacity", 0.85).toFloat().coerceIn(0.2f, 1.0f),
                fontSizeSp = obj.optDouble("fontSizeSp", 16.0).toFloat().coerceIn(12f, 26f),
                areaFraction = obj.optDouble("areaFraction", 0.5).toFloat().coerceIn(0.25f, 1.0f),
                speedFactor = obj.optDouble("speedFactor", 1.0).toFloat().coerceIn(0.1f, 2.0f),
                offsetSec = obj.optDouble("offsetSec", 0.0).toFloat().coerceIn(-30f, 30f),
                preventOverlap = obj.optBoolean("preventOverlap", true),
                maxCount = obj.optInt("maxCount", 0).coerceIn(0, 120)
            )
        }.getOrDefault(DanmakuSettings())
    }

    fun saveSettings(s: DanmakuSettings) {
        val obj = JSONObject().apply {
            put("enabled", s.enabled)
            put("opacity", s.opacity.toDouble())
            put("fontSizeSp", s.fontSizeSp.toDouble())
            put("areaFraction", s.areaFraction.toDouble())
            put("speedFactor", s.speedFactor.toDouble())
            put("offsetSec", s.offsetSec.toDouble())
            put("preventOverlap", s.preventOverlap)
            put("maxCount", s.maxCount)
        }
        prefs.edit().putString(KEY_SETTINGS, obj.toString()).apply()
    }

    private fun resolveActiveBaseUrl(): Pair<String, Boolean> {
        val activeId = getActiveSourceId()
        if (activeId == BUILTIN_SOURCE_ID) {
            return decodeBuiltinUrl().trimEnd('/') to true
        }
        val custom = getSources().firstOrNull { it.id == activeId && !it.isBuiltinHidden }
        return if (custom != null && custom.url.isNotBlank()) {
            custom.url.trimEnd('/') to false
        } else {
            decodeBuiltinUrl().trimEnd('/') to true
        }
    }

    private fun buildEndpoint(baseUrl: String, path: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return if (cleanBase.endsWith("/api/v2") && cleanPath.startsWith("/api/v2")) {
            cleanBase.removeSuffix("/api/v2") + cleanPath
        } else {
            cleanBase + cleanPath
        }
    }

    private suspend fun httpGet(fullUrl: String, isHidden: Boolean): String = withContext(Dispatchers.IO) {
        val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "Jools-TVBox/1.0")
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException(if (isHidden) "默认弹幕服务返回 HTTP $code" else "弹幕接口返回 HTTP $code")
            }
            body
        } catch (e: Exception) {
            if (isHidden) {
                throw IllegalStateException("默认弹幕服务连接失败，请检查网络或切换自定义弹幕源")
            }
            throw e
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun httpPostJson(fullUrl: String, jsonBody: String, isHidden: Boolean): String = withContext(Dispatchers.IO) {
        val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "Jools-TVBox/1.0")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.use { os ->
                os.write(jsonBody.toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException(if (isHidden) "默认弹幕服务返回 HTTP $code" else "弹幕接口返回 HTTP $code")
            }
            body
        } catch (e: Exception) {
            if (isHidden) {
                throw IllegalStateException("默认弹幕服务连接失败")
            }
            throw e
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 自动匹配并加载弹幕：聚合 /api/v2/match 与 search/anime -> bangumi 的候选集，
     * 并发拉取弹幕并按弹幕数量从多到少排序；默认选最多的一条，若失败或为空则顺延选第二多、第三多…
     */
    suspend fun autoFetchDanmaku(
        vodTitle: String,
        episodeName: String,
        episodeIndex: Int
    ): Pair<String, List<DanmakuComment>> {
        val primary = runCatching { autoFetchDanmakuOnce(vodTitle, episodeName, episodeIndex) }.getOrNull()
        if (primary != null && primary.second.isNotEmpty()) return primary
        val stripped = vodTitle
            .replace(Regex("[（(\\[【].*?[）)\\]】]"), "")
            .trim()
        val fallbacks = buildList {
            val colonPrefix = stripped.split(Regex("[：:·]|\\s+-\\s+"), limit = 2).firstOrNull()?.trim().orEmpty()
            if (colonPrefix.length >= 2 && colonPrefix != stripped) add(colonPrefix)
            val noSeason = stripped.replace(Regex("第[一二三四五六七八九十0-9]+季.*$"), "").trim()
            if (noSeason.length >= 2 && noSeason != stripped && !contains(noSeason)) add(noSeason)
            val spacePrefix = stripped.split(Regex("\\s+"), limit = 2).firstOrNull()?.trim().orEmpty()
            if (spacePrefix.length >= 2 && spacePrefix != stripped && !contains(spacePrefix)) add(spacePrefix)
        }
        for (fb in fallbacks) {
            val res = runCatching { autoFetchDanmakuOnce(fb, episodeName, episodeIndex) }.getOrNull()
            if (res != null && res.second.isNotEmpty()) return res
        }
        return primary ?: ("" to emptyList())
    }

    private suspend fun autoFetchDanmakuOnce(
        vodTitle: String,
        episodeName: String,
        episodeIndex: Int
    ): Pair<String, List<DanmakuComment>> = coroutineScope {
        val (baseUrl, isHidden) = resolveActiveBaseUrl()
        val cleanTitle = vodTitle
            .replace(Regex("[（(\\[【].*?[）)\\]】]"), "")
            .trim()
            .ifBlank { vodTitle.trim() }
        val epNum = extractEpisodeNumber(episodeName) ?: (episodeIndex + 1)
        val fileName = if (epNum > 0) {
            "$cleanTitle S01E${epNum.toString().padStart(2, '0')}"
        } else {
            cleanTitle
        }

        val candidates = LinkedHashMap<String, String>() // episodeId -> label

        // 1. 并发执行 /api/v2/match 和 /api/v2/search/anime 收集所有候选剧集
        val matchDeferred = async {
            runCatching {
                val payload = JSONObject().apply { put("fileName", fileName) }.toString()
                httpPostJson(buildEndpoint(baseUrl, "/api/v2/match"), payload, isHidden)
            }.getOrNull()
        }
        val searchDeferred = async {
            runCatching { searchAnime(cleanTitle) }.getOrDefault(emptyList())
        }

        val matchResp = matchDeferred.await()
        if (!matchResp.isNullOrBlank()) {
            val matchObj = runCatching { JSONObject(matchResp) }.getOrNull()
            val matches = matchObj?.optJSONArray("matches")
            if (matches != null) {
                val count = minOf(matches.length(), 6)
                for (i in 0 until count) {
                    val m = matches.optJSONObject(i) ?: continue
                    val epId = m.opt("episodeId")?.toString().orEmpty()
                    if (epId.isNotBlank() && epId != "0" && epId != "null") {
                        val label = buildString {
                            append(m.optString("animeTitle").orEmpty())
                            val et = m.optString("episodeTitle").orEmpty()
                            if (et.isNotBlank()) append(" · $et")
                        }.ifBlank { fileName }
                        candidates.putIfAbsent(epId, label)
                    }
                }
            }
        }

        val animes = searchDeferred.await().take(6)
        if (animes.isNotEmpty()) {
            val animeEps = animes.map { anime ->
                async {
                    val eps = runCatching { getEpisodes(anime.animeId) }.getOrDefault(emptyList())
                    val targetEp = eps.firstOrNull { it.episodeNumber == epNum }
                        ?: eps.getOrNull(episodeIndex)
                        ?: eps.firstOrNull()
                    if (targetEp != null && targetEp.episodeId.isNotBlank() && targetEp.episodeId != "0") {
                        targetEp.episodeId to "${anime.title} · ${targetEp.episodeTitle}"
                    } else null
                }
            }.awaitAll()
            for (pair in animeEps) {
                if (pair != null) {
                    candidates.putIfAbsent(pair.first, pair.second)
                }
            }
        }

        if (candidates.isEmpty()) return@coroutineScope "" to emptyList()

        // 2. 并发拉取候选弹幕（最多取前 8 个去重候选），按弹幕数量降序排列，失败或空结果自动顺延下一名
        val fetched = candidates.entries.take(8).map { (epId, label) ->
            async {
                val comments = runCatching { fetchCommentsByEpisodeId(epId) }.getOrNull()
                if (!comments.isNullOrEmpty()) label to comments else null
            }
        }.awaitAll().filterNotNull()

        val sorted = fetched.sortedByDescending { it.second.size }
        sorted.firstOrNull() ?: ("" to emptyList())
    }

    suspend fun searchAnime(keyword: String): List<DanmakuAnimeResult> {
        val q = keyword.trim()
        if (q.isEmpty()) return emptyList()
        val (baseUrl, isHidden) = resolveActiveBaseUrl()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val raw = httpGet(buildEndpoint(baseUrl, "/api/v2/search/anime?keyword=$encoded"), isHidden)
        val obj = JSONObject(raw)
        val arr = obj.optJSONArray("animes") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.opt("animeId")?.toString().orEmpty()
                val title = item.optString("animeTitle")
                if (id.isNotBlank() && title.isNotBlank()) {
                    add(
                        DanmakuAnimeResult(
                            animeId = id,
                            title = title,
                            typeDesc = item.optString("typeDescription"),
                            episodeCount = item.optInt("episodeCount", 0)
                        )
                    )
                }
            }
        }
    }

    suspend fun getEpisodes(animeId: String): List<DanmakuEpisodeResult> {
        val (baseUrl, isHidden) = resolveActiveBaseUrl()
        val raw = httpGet(buildEndpoint(baseUrl, "/api/v2/bangumi/${URLEncoder.encode(animeId, "UTF-8")}"), isHidden)
        val obj = JSONObject(raw)
        val bangumi = obj.optJSONObject("bangumi") ?: obj
        val arr = bangumi.optJSONArray("episodes") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val epId = item.opt("episodeId")?.toString().orEmpty()
                val epTitle = item.optString("episodeTitle").ifBlank { "第${i + 1}集" }
                val epNum = item.optInt("episodeNumber", i + 1)
                if (epId.isNotBlank()) {
                    add(DanmakuEpisodeResult(episodeId = epId, episodeTitle = epTitle, episodeNumber = epNum))
                }
            }
        }
    }

    suspend fun fetchCommentsByEpisodeId(episodeId: String): List<DanmakuComment> {
        val (baseUrl, isHidden) = resolveActiveBaseUrl()
        val raw = httpGet(
            buildEndpoint(baseUrl, "/api/v2/comment/${URLEncoder.encode(episodeId, "UTF-8")}?format=json"),
            isHidden
        )
        val obj = JSONObject(raw)
        val arr = obj.optJSONArray("comments") ?: return emptyList()
        val result = ArrayList<DanmakuComment>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val text = item.optString("m").trim()
            if (text.isEmpty()) continue
            val pParts = item.optString("p").split(',')
            val timeSec = pParts.getOrNull(0)?.toFloatOrNull() ?: continue
            val mode = pParts.getOrNull(1)?.toIntOrNull() ?: 1
            val colorInt = pParts.getOrNull(2)?.toIntOrNull() ?: 16777215
            result.add(
                DanmakuComment(
                    timeSec = timeSec,
                    mode = mode,
                    colorInt = colorInt,
                    text = text
                )
            )
        }
        result.sortBy { it.timeSec }
        return result
    }


    private fun localDanmakuFile(key: String): File {
        val dir = File(appContext.filesDir, "tvbox_danmaku_cache")
        if (!dir.exists()) dir.mkdirs()
        val md = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hex = md.joinToString("") { "%02x".format(it) }.take(32)
        return File(dir, "$hex.json")
    }

    private fun candidateKeys(key: String): List<String> {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return emptyList()
        val base = trimmed.substringBeforeLast('.', trimmed)
        return listOf(trimmed, "$base.mp4", "$base.ts", "$base.mkv", base).filter { it.isNotBlank() }.distinct()
    }

    fun hasLocalDanmaku(key: String): Boolean {
        return candidateKeys(key).any { cand ->
            val f = localDanmakuFile(cand)
            f.exists() && f.length() > 2L
        }
    }

    fun saveLocalDanmaku(key: String, comments: List<DanmakuComment>) {
        if (comments.isEmpty()) return
        runCatching {
            val arr = JSONArray()
            for (c in comments) {
                arr.put(JSONObject().apply {
                    put("t", c.timeSec.toDouble())
                    put("m", c.mode)
                    put("c", c.colorInt)
                    put("s", c.text)
                })
            }
            localDanmakuFile(key).writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    fun loadLocalDanmaku(key: String): List<DanmakuComment> {
        return runCatching {
            val f = candidateKeys(key)
                .map { localDanmakuFile(it) }
                .firstOrNull { it.exists() && it.length() > 2L }
                ?: return emptyList()
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            val out = ArrayList<DanmakuComment>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val text = o.optString("s")
                if (text.isEmpty()) continue
                out.add(
                    DanmakuComment(
                        timeSec = o.optDouble("t", 0.0).toFloat(),
                        mode = o.optInt("m", 1),
                        colorInt = o.optInt("c", 16777215),
                        text = text
                    )
                )
            }
            out.sortBy { it.timeSec }
            out
        }.getOrDefault(emptyList())
    }

    fun deleteLocalDanmaku(key: String) {
        candidateKeys(key).forEach { cand ->
            runCatching { localDanmakuFile(cand).delete() }
        }
    }

    private fun extractEpisodeNumber(name: String): Int? {
        val m = Regex("(\\d+)").find(name) ?: return null
        return m.groupValues[1].toIntOrNull()
    }
}
