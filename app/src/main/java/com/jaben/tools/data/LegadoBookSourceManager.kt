package com.jaben.tools.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap

data class LegadoRuleSearch(
    val bookList: String = "",
    val name: String = "",
    val author: String = "",
    val bookUrl: String = "",
    val coverUrl: String = "",
    val intro: String = "",
    val lastChapter: String = ""
)

data class LegadoRuleBookInfo(
    val name: String = "",
    val author: String = "",
    val intro: String = "",
    val coverUrl: String = "",
    val tocUrl: String = "",
    val lastChapter: String = ""
)

data class LegadoRuleToc(
    val chapterList: String = "",
    val chapterName: String = "",
    val chapterUrl: String = "",
    val nextTocUrl: String = ""
)

data class LegadoRuleContent(
    val content: String = "",
    val nextContentUrl: String = "",
    val replaceRegex: String = ""
)

data class LegadoExploreCategory(
    val title: String,
    val url: String
)

data class LegadoBookSource(
    val bookSourceName: String,
    val bookSourceUrl: String,
    val bookSourceGroup: String = "",
    val enabled: Boolean = true,
    val searchUrl: String = "",
    val exploreUrl: String = "",
    val header: String = "",
    val ruleSearch: LegadoRuleSearch = LegadoRuleSearch(),
    val ruleBookInfo: LegadoRuleBookInfo = LegadoRuleBookInfo(),
    val ruleToc: LegadoRuleToc = LegadoRuleToc(),
    val ruleContent: LegadoRuleContent = LegadoRuleContent()
)

data class LegadoSearchBook(
    val name: String,
    val author: String,
    val bookUrl: String,
    val coverUrl: String = "",
    val intro: String = "",
    val lastChapter: String = "",
    val sourceName: String,
    val sourceUrl: String
)

data class LegadoTocChapter(
    val title: String,
    val url: String
)

data class LegadoBookDetail(
    val book: LegadoSearchBook,
    val toc: List<LegadoTocChapter>
)

data class LegadoHotRankBook(
    val rank: Int,
    val title: String,
    val author: String,
    val category: String,
    val intro: String,
    val coverUrl: String = ""
)

data class LegadoPresetSubscription(
    val name: String,
    val urls: List<String>
)

data class LegadoSavedImport(
    val id: String,
    val name: String,
    val jsonText: String,
    val sourceCount: Int,
    val updatedAt: Long,
    val sourceUrl: String = ""
)

object LegadoBookSourceManager {
    private const val PREFS_NAME = "jools_legado_reader"
    private const val KEY_SUBSCRIPTION_URL = "subscription_url"
    private const val KEY_LAST_SYNC = "last_sync_at"
    private const val KEY_ACTIVE_SOURCE_NAME = "active_source_name"
    private const val KEY_DELETED_PRESETS = "deleted_preset_subscriptions_v1"
    private const val KEY_SUB_ORDER = "subscription_order_v1"
    private const val KEY_SEARCH_HISTORY = "legado_search_history_v1"
    private const val SOURCES_FILE = "legado_book_sources.json"
    private const val SAVED_IMPORTS_FILE = "legado_saved_imports.json"

    const val DEFAULT_SUBSCRIPTION_URL = "https://cdn.jsdmirror.com/gh/liufuyou/read@main/sources/yck-novel.json"
    private val FALLBACK_SUBSCRIPTION_URLS = listOf(
        "https://cdn.jsdmirror.com/gh/liufuyou/read@main/sources/yck-novel.json",
        "https://cdn.jsdelivr.net/gh/liufuyou/read@main/sources/yck-novel.json",
        "https://raw.githubusercontent.com/liufuyou/read/main/sources/yck-novel.json",
        "https://raw.githubusercontent.com/jabenjay/readingbook/main/bookSource_20260925.json",
        "https://cdn.jsdmirror.com/gh/jabenjay/readingbook@main/bookSource_20260925.json",
        "https://ghfast.top/https://raw.githubusercontent.com/jabenjay/readingbook/main/bookSource_20260925.json",
        "https://raw.githubusercontent.com/shidahuilang/shuyuan-bak/refs/heads/main/good.json",
        "https://cdn.jsdmirror.com/gh/shidahuilang/shuyuan-bak@main/good.json",
        "https://cdn.jsdmirror.com/gh/XIU2/Yuedu/shuyuan"
    )

    val PRESET_SUBSCRIPTIONS = listOf(
        LegadoPresetSubscription(
            name = "精选书源 (20260925)",
            urls = listOf(
                "https://cdn.jsdmirror.com/gh/jabenjay/readingbook@main/bookSource_20260925.json",
                "https://ghfast.top/https://raw.githubusercontent.com/jabenjay/readingbook/main/bookSource_20260925.json",
                "https://gh-proxy.com/https://raw.githubusercontent.com/jabenjay/readingbook/refs/heads/main/bookSource_20260925.json",
                "https://raw.githubusercontent.com/jabenjay/readingbook/main/bookSource_20260925.json"
            )
        ),
        LegadoPresetSubscription(
            name = "精选书源 (good.json)",
            urls = listOf(
                "https://cdn.jsdmirror.com/gh/shidahuilang/shuyuan-bak@main/good.json",
                "https://ghfast.top/https://raw.githubusercontent.com/shidahuilang/shuyuan-bak/main/good.json",
                "https://gh-proxy.com/https://raw.githubusercontent.com/shidahuilang/shuyuan-bak/refs/heads/main/good.json",
                "https://raw.githubusercontent.com/shidahuilang/shuyuan-bak/refs/heads/main/good.json"
            )
        ),
        LegadoPresetSubscription(
            name = "订阅源 RSS (20260925)",
            urls = listOf(
                "https://raw.githubusercontent.com/jabenjay/readingbook/refs/heads/main/rssSource_20260925.json",
                "https://cdn.jsdmirror.com/gh/jabenjay/readingbook@main/rssSource_20260925.json",
                "https://ghfast.top/https://raw.githubusercontent.com/jabenjay/readingbook/main/rssSource_20260925.json"
            )
        ),
        LegadoPresetSubscription(
            name = "YCK 精选小说源 (267条)",
            urls = listOf(
                "https://cdn.jsdmirror.com/gh/liufuyou/read@main/sources/yck-novel.json",
                "https://cdn.jsdelivr.net/gh/liufuyou/read@main/sources/yck-novel.json",
                "https://raw.githubusercontent.com/liufuyou/read/main/sources/yck-novel.json"
            )
        ),
        LegadoPresetSubscription(
            name = "XIU2 精简书源 (22条)",
            urls = listOf(
                "https://cdn.jsdmirror.com/gh/XIU2/Yuedu/shuyuan",
                "https://jsd.onmicrosoft.cn/gh/XIU2/Yuedu/shuyuan",
                "https://ghfast.top/https://raw.githubusercontent.com/XIU2/Yuedu/master/shuyuan"
            )
        ),
        LegadoPresetSubscription(
            name = "Yiove 星辰小说源 (714条)",
            urls = listOf(
                "https://cdn.jsdmirror.com/gh/liufuyou/read@main/sources/yiove-novel.json",
                "https://cdn.jsdelivr.net/gh/liufuyou/read@main/sources/yiove-novel.json",
                "https://raw.githubusercontent.com/liufuyou/read/main/sources/yiove-novel.json"
            )
        ),
        LegadoPresetSubscription(
            name = "爱下电子书",
            urls = listOf("builtin://ixdzs8")
        )
    )

    private fun buildIxdzs8BookSource(): LegadoBookSource = LegadoBookSource(
        bookSourceName = "爱下电子书",
        bookSourceUrl = "https://ixdzs8.com",
        bookSourceGroup = "小说",
        enabled = true,
        searchUrl = "/bsearch?q={{key}}&page={{page}}",
        exploreUrl = listOf(
            "最近更新::/new/?page={{page}}",
            "完结小说::/end/?page={{page}}",
            "日榜::/hot/day/?page={{page}}",
            "月榜::/hot/month/?page={{page}}",
            "总榜::/hot/?page={{page}}",
            "玄幻奇幻::/sort/1/index-0-0-0-{{page}}.html",
            "修真仙侠::/sort/2/index-0-0-0-{{page}}.html",
            "都市青春::/sort/3/index-0-0-0-{{page}}.html",
            "军事历史::/sort/4/index-0-0-0-{{page}}.html",
            "网游竞技::/sort/5/index-0-0-0-{{page}}.html",
            "科幻灵异::/sort/6/index-0-0-0-{{page}}.html",
            "言情穿越::/sort/7/index-0-0-0-{{page}}.html",
            "耽美同人::/sort/8/index-0-0-0-{{page}}.html",
            "武侠小说::/sort/10/index-0-0-0-{{page}}.html"
        ).joinToString("\n"),
        header = "{\"User-Agent\":\"Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Mobile Safari/537.36\"}",
        ruleSearch = LegadoRuleSearch(
            bookList = ".u-list li",
            name = "a@title",
            author = ".bauthor a@text",
            bookUrl = "a@href",
            coverUrl = "img@src",
            intro = ".l-p2@text",
            lastChapter = ".l-chapter@text"
        ),
        ruleBookInfo = LegadoRuleBookInfo(
            name = ".n-text h1@text",
            author = ".bauthor a@text",
            intro = "#intro@text",
            coverUrl = ".n-img img@src"
        ),
        ruleToc = LegadoRuleToc(
            chapterList = "",
            chapterName = "title",
            chapterUrl = "url"
        ),
        ruleContent = LegadoRuleContent(
            content = "section@html"
        )
    )

    fun getActiveSourceName(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ACTIVE_SOURCE_NAME, "默认书源")
            ?.ifBlank { "默认书源" }
            ?: "默认书源"
    }

    fun setActiveSourceName(context: Context, name: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACTIVE_SOURCE_NAME, name.trim()).apply()
    }

    fun getSubscriptionUrl(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_SUBSCRIPTION_URL, DEFAULT_SUBSCRIPTION_URL)
            ?.ifBlank { DEFAULT_SUBSCRIPTION_URL }
            ?: DEFAULT_SUBSCRIPTION_URL
    }

    fun setSubscriptionUrl(context: Context, url: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SUBSCRIPTION_URL, url.trim()).apply()
    }

    fun getLastSyncTime(context: Context): Long {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_LAST_SYNC, 0L)
    }

    @Volatile
    private var cachedSources: List<LegadoBookSource>? = null

    fun loadSources(context: Context): List<LegadoBookSource> {
        cachedSources?.let { return it }
        return runCatching {
            val file = File(context.applicationContext.filesDir, SOURCES_FILE)
            if (!file.exists()) return emptyList()
            val raw = file.readText()
            parseSourcesJson(raw).also { cachedSources = it }
        }.getOrElse { emptyList() }
    }

    fun saveSources(context: Context, sources: List<LegadoBookSource>) {
        cachedSources = sources
        runCatching {
            val arr = JSONArray()
            sources.forEach { s ->
                arr.put(JSONObject().apply {
                    put("bookSourceName", s.bookSourceName)
                    put("bookSourceUrl", s.bookSourceUrl)
                    put("bookSourceGroup", s.bookSourceGroup)
                    put("enabled", s.enabled)
                    put("searchUrl", s.searchUrl)
                    put("exploreUrl", s.exploreUrl)
                    put("header", s.header)
                    put("ruleSearch", JSONObject().apply {
                        put("bookList", s.ruleSearch.bookList)
                        put("name", s.ruleSearch.name)
                        put("author", s.ruleSearch.author)
                        put("bookUrl", s.ruleSearch.bookUrl)
                        put("coverUrl", s.ruleSearch.coverUrl)
                        put("intro", s.ruleSearch.intro)
                        put("lastChapter", s.ruleSearch.lastChapter)
                    })
                    put("ruleBookInfo", JSONObject().apply {
                        put("name", s.ruleBookInfo.name)
                        put("author", s.ruleBookInfo.author)
                        put("intro", s.ruleBookInfo.intro)
                        put("coverUrl", s.ruleBookInfo.coverUrl)
                        put("tocUrl", s.ruleBookInfo.tocUrl)
                        put("lastChapter", s.ruleBookInfo.lastChapter)
                    })
                    put("ruleToc", JSONObject().apply {
                        put("chapterList", s.ruleToc.chapterList)
                        put("chapterName", s.ruleToc.chapterName)
                        put("chapterUrl", s.ruleToc.chapterUrl)
                        put("nextTocUrl", s.ruleToc.nextTocUrl)
                    })
                    put("ruleContent", JSONObject().apply {
                        put("content", s.ruleContent.content)
                        put("nextContentUrl", s.ruleContent.nextContentUrl)
                        put("replaceRegex", s.ruleContent.replaceRegex)
                    })
                })
            }
            val file = File(context.applicationContext.filesDir, SOURCES_FILE)
            file.writeText(arr.toString())
        }
    }

    fun toggleSourceEnabled(context: Context, sourceUrl: String, enabled: Boolean): List<LegadoBookSource> {
        val updated = loadSources(context).map {
            if (it.bookSourceUrl == sourceUrl) it.copy(enabled = enabled) else it
        }
        saveSources(context, updated)
        return updated
    }

    fun setAllSourcesEnabled(context: Context, enabled: Boolean): List<LegadoBookSource> {
        val updated = loadSources(context).map { it.copy(enabled = enabled) }
        saveSources(context, updated)
        return updated
    }

    fun invertAllSourcesEnabled(context: Context): List<LegadoBookSource> {
        val updated = loadSources(context).map { it.copy(enabled = !it.enabled) }
        saveSources(context, updated)
        return updated
    }

    fun parseSourcesJson(raw: String): List<LegadoBookSource> {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return emptyList()
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> JSONArray().apply { put(JSONObject(trimmed)) }
            else -> return emptyList()
        }
        val list = ArrayList<LegadoBookSource>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("bookSourceName", "").ifBlank { o.optString("sourceName", "") }.trim()
            val url = o.optString("bookSourceUrl", "").ifBlank { o.optString("sourceUrl", "") }.trim()
            if (name.isBlank() || url.isBlank()) continue
            val rs = o.optJSONObject("ruleSearch")
            val rbi = o.optJSONObject("ruleBookInfo")
            val rt = o.optJSONObject("ruleToc")
            val rc = o.optJSONObject("ruleContent")
            list.add(
                LegadoBookSource(
                    bookSourceName = name,
                    bookSourceUrl = url,
                    bookSourceGroup = o.optString("bookSourceGroup", ""),
                    enabled = o.optBoolean("enabled", true),
                    searchUrl = o.optString("searchUrl", ""),
                    exploreUrl = o.optString("exploreUrl", ""),
                    header = o.optString("header", ""),
                    ruleSearch = LegadoRuleSearch(
                        bookList = rs?.optString("bookList", "").orEmpty(),
                        name = rs?.optString("name", "").orEmpty(),
                        author = rs?.optString("author", "").orEmpty(),
                        bookUrl = rs?.optString("bookUrl", "").orEmpty(),
                        coverUrl = rs?.optString("coverUrl", "").orEmpty(),
                        intro = rs?.optString("intro", "").orEmpty(),
                        lastChapter = rs?.optString("lastChapter", "").orEmpty()
                    ),
                    ruleBookInfo = LegadoRuleBookInfo(
                        name = rbi?.optString("name", "").orEmpty(),
                        author = rbi?.optString("author", "").orEmpty(),
                        intro = rbi?.optString("intro", "").orEmpty(),
                        coverUrl = rbi?.optString("coverUrl", "").orEmpty(),
                        tocUrl = rbi?.optString("tocUrl", "").orEmpty(),
                        lastChapter = rbi?.optString("lastChapter", "").orEmpty()
                    ),
                    ruleToc = LegadoRuleToc(
                        chapterList = rt?.optString("chapterList", "").orEmpty(),
                        chapterName = rt?.optString("chapterName", "").orEmpty(),
                        chapterUrl = rt?.optString("chapterUrl", "").orEmpty(),
                        nextTocUrl = rt?.optString("nextTocUrl", "").orEmpty()
                    ),
                    ruleContent = LegadoRuleContent(
                        content = rc?.optString("content", "").orEmpty(),
                        nextContentUrl = rc?.optString("nextContentUrl", "").orEmpty(),
                        replaceRegex = rc?.optString("replaceRegex", "").orEmpty()
                    )
                )
            )
        }
        return list
    }

    suspend fun syncSubscription(
        context: Context,
        customUrl: String? = null
    ): Result<List<LegadoBookSource>> = withContext(Dispatchers.IO) {
        val target = customUrl?.trim()?.takeIf { it.isNotBlank() } ?: getSubscriptionUrl(context)
        setSubscriptionUrl(context, target)
        if (target == "builtin://ixdzs8") {
            val builtIn = listOf(buildIxdzs8BookSource())
            saveSources(context, builtIn)
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply()
            return@withContext Result.success(builtIn)
        }
        val matchedPreset = PRESET_SUBSCRIPTIONS.firstOrNull { p -> p.urls.any { it == target } }
        val candidates = buildList {
            if (target == DEFAULT_SUBSCRIPTION_URL || matchedPreset?.name == "YCK 精选小说源 (267条)") {
                FALLBACK_SUBSCRIPTION_URLS.forEach { if (it !in this) add(it) }
                matchedPreset?.urls?.forEach { if (it !in this) add(it) }
            } else if (matchedPreset != null) {
                matchedPreset.urls.forEach { if (it !in this) add(it) }
            } else {
                GitHubMirrorHelper.buildFallbackMirrorUrls(target).forEach { if (it !in this) add(it) }
                if (target !in this) add(target)
            }
        }
        var lastErr: Throwable? = null
        for (candidate in candidates) {
            try {
                val raw = httpGet(candidate, headersJson = "")
                val parsed = parseSourcesJson(raw)
                if (parsed.isNotEmpty()) {
                    saveSources(context, parsed)
                    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply()
                    return@withContext Result.success(parsed)
                }
            } catch (t: Throwable) {
                lastErr = t
            }
        }
        Result.failure(lastErr ?: IllegalStateException("书源订阅解析为空"))
    }

    suspend fun syncAllPresets(context: Context): Result<List<LegadoBookSource>> = withContext(Dispatchers.IO) {
        val merged = LinkedHashMap<String, LegadoBookSource>()
        for (existing in loadSources(context)) {
            merged[existing.bookSourceUrl] = existing
        }
        var anySuccess = false
        for (preset in PRESET_SUBSCRIPTIONS.take(2)) {
            for (u in preset.urls) {
                val parsed = runCatching { parseSourcesJson(httpGet(u, "")) }.getOrNull()
                if (!parsed.isNullOrEmpty()) {
                    anySuccess = true
                    for (s in parsed) {
                        if (!merged.containsKey(s.bookSourceUrl)) {
                            merged[s.bookSourceUrl] = s
                        }
                    }
                    break
                }
            }
        }
        if (anySuccess) {
            val out = merged.values.toList()
            saveSources(context, out)
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply()
            Result.success(out)
        } else {
            Result.failure(IllegalStateException("所有预设书源拉取失败，请检查网络"))
        }
    }

    fun loadSavedImports(context: Context): List<LegadoSavedImport> {
        return runCatching {
            val file = File(context.applicationContext.filesDir, SAVED_IMPORTS_FILE)
            if (!file.exists()) return emptyList()
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id", "").trim()
                val name = o.optString("name", "").trim()
                val jsonText = o.optString("jsonText", "")
                if (id.isBlank() || name.isBlank() || jsonText.isBlank()) return@mapNotNull null
                LegadoSavedImport(
                    id = id,
                    name = name,
                    jsonText = jsonText,
                    sourceCount = o.optInt("sourceCount", 0),
                    updatedAt = o.optLong("updatedAt", 0L),
                    sourceUrl = o.optString("sourceUrl", "").trim()
                )
            }.sortedByDescending { it.updatedAt }
        }.getOrElse { emptyList() }
    }

    private fun saveSavedImports(context: Context, list: List<LegadoSavedImport>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { item ->
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("jsonText", item.jsonText)
                    put("sourceCount", item.sourceCount)
                    put("updatedAt", item.updatedAt)
                    put("sourceUrl", item.sourceUrl)
                })
            }
            File(context.applicationContext.filesDir, SAVED_IMPORTS_FILE).writeText(arr.toString())
        }
    }

    fun renameSavedImport(context: Context, id: String, newName: String): List<LegadoSavedImport> {
        val clean = newName.trim()
        if (clean.isBlank()) return loadSavedImports(context)
        val updated = loadSavedImports(context).map {
            if (it.id == id) it.copy(name = clean) else it
        }
        saveSavedImports(context, updated)
        return updated
    }

    fun updateSavedImportConfig(
        context: Context,
        id: String,
        newName: String,
        newJsonText: String
    ): Result<List<LegadoBookSource>> {
        return runCatching {
            val parsed = parseSourcesJson(newJsonText)
            require(parsed.isNotEmpty()) { "未解析到有效书源 JSON" }
            val cleanName = newName.trim().ifBlank { "自定义导入" }
            val now = System.currentTimeMillis()
            val curList = loadSavedImports(context)
            val oldName = curList.firstOrNull { it.id == id }?.name
            val updated = curList.map {
                if (it.id == id) it.copy(name = cleanName, jsonText = newJsonText, sourceCount = parsed.size, updatedAt = now)
                else it
            }
            saveSavedImports(context, updated)
            if (oldName != null && getActiveSourceName(context) == oldName) {
                saveSources(context, parsed)
                setActiveSourceName(context, cleanName)
            }
            parsed
        }
    }

    suspend fun updateSavedImportFromUrl(
        context: Context,
        id: String,
        newName: String,
        newUrl: String,
        onStatus: ((String) -> Unit)? = null
    ): Result<List<LegadoBookSource>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = newUrl.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) { "请输入有效的 http/https 订阅链接" }
            onStatus?.invoke("正在连接订阅地址...")
            val progressCb: (Long, Long) -> Unit = { downloaded, total ->
                ensureActive()
                val dlMb = String.format(java.util.Locale.US, "%.2f MB", downloaded / (1024.0 * 1024.0))
                if (total > 0L) {
                    val totMb = String.format(java.util.Locale.US, "%.2f MB", total / (1024.0 * 1024.0))
                    val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                    onStatus?.invoke("正在下载 $pct% ($dlMb / $totMb)")
                } else {
                    onStatus?.invoke("正在下载 ($dlMb)...")
                }
            }
            val isGitHub = GitHubMirrorHelper.isGitHubResourceUrl(cleanUrl)
            val raw = if (isGitHub) {
                val candidates = GitHubMirrorHelper.buildFallbackMirrorUrls(cleanUrl) + cleanUrl
                var resultStr: String? = null
                var lastErr: Throwable? = null
                for ((idx, candidateUrl) in candidates.withIndex()) {
                    ensureActive()
                    val isDirect = candidateUrl == cleanUrl
                    onStatus?.invoke(
                        if (isDirect) "正在直连 GitHub..."
                        else "正在通过加速节点下载 (${idx + 1}/${candidates.size})..."
                    )
                    try {
                        resultStr = httpGetSubscription(
                            urlStr = candidateUrl,
                            connectTimeoutMs = 12_000,
                            readTimeoutMs = 60_000,
                            onProgress = progressCb
                        )
                        break
                    } catch (e: Throwable) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        lastErr = e
                    }
                }
                resultStr ?: throw (lastErr ?: IllegalStateException("GitHub 订阅下载失败"))
            } else {
                httpGetSubscription(
                    urlStr = cleanUrl,
                    connectTimeoutMs = 20_000,
                    readTimeoutMs = 60_000,
                    onProgress = progressCb
                )
            }
            ensureActive()
            onStatus?.invoke("正在解析并保存书源...")
            val parsed = parseSourcesJson(raw)
            require(parsed.isNotEmpty()) { "未解析到有效书源 JSON" }
            val cleanName = newName.trim().ifBlank {
                runCatching { URI(cleanUrl).host?.removePrefix("www.") }.getOrNull()?.takeIf { it.isNotBlank() } ?: "订阅链接"
            }
            val now = System.currentTimeMillis()
            val curList = loadSavedImports(context)
            val oldName = curList.firstOrNull { it.id == id }?.name
            val updated = curList.map {
                if (it.id == id) it.copy(name = cleanName, jsonText = raw, sourceCount = parsed.size, updatedAt = now, sourceUrl = cleanUrl)
                else it
            }
            saveSavedImports(context, updated)
            if (oldName != null && getActiveSourceName(context) == oldName) {
                saveSources(context, parsed)
                setActiveSourceName(context, cleanName)
            }
            parsed
        }
    }

    data class LegadoSubscriptionItem(
        val key: String,
        val isPreset: Boolean,
        val name: String,
        val subtitle: String,
        val savedImport: LegadoSavedImport? = null,
        val preset: LegadoPresetSubscription? = null
    )

    fun getOrderedSubscriptions(context: Context): List<LegadoSubscriptionItem> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val deletedPresets = prefs.getStringSet(KEY_DELETED_PRESETS, emptySet()) ?: emptySet()
        val orderRaw = prefs.getString(KEY_SUB_ORDER, "[]") ?: "[]"
        val orderList = runCatching {
            val arr = JSONArray(orderRaw)
            List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrElse { emptyList() }
        val orderIndex = orderList.withIndex().associate { it.value to it.index }

        val savedItems = loadSavedImports(context).map { imp ->
            LegadoSubscriptionItem(
                key = "saved:${imp.id}",
                isPreset = false,
                name = imp.name,
                subtitle = "${imp.sourceCount} 条书源 · 本地导入",
                savedImport = imp
            )
        }
        val presetItems = PRESET_SUBSCRIPTIONS
            .filterNot { it.name in deletedPresets }
            .map { preset ->
                LegadoSubscriptionItem(
                    key = "preset:${preset.name}",
                    isPreset = true,
                    name = preset.name,
                    subtitle = "默认订阅源",
                    preset = preset
                )
            }

        val all = savedItems + presetItems
        if (orderIndex.isEmpty()) return all
        val newSaved = all.filter { !it.isPreset && it.key !in orderIndex }
        val orderedExisting = all.filter { it.key in orderIndex }.sortedBy { orderIndex[it.key] ?: Int.MAX_VALUE }
        val newPresets = all.filter { it.isPreset && it.key !in orderIndex }
        return newSaved + orderedExisting + newPresets
    }

    fun saveSubscriptionOrder(context: Context, keys: List<String>) {
        val arr = JSONArray()
        keys.forEach { arr.put(it) }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SUB_ORDER, arr.toString()).apply()
    }

    fun deletePresetSubscription(context: Context, presetName: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cur = (prefs.getStringSet(KEY_DELETED_PRESETS, emptySet()) ?: emptySet()).toMutableSet()
        cur.add(presetName)
        prefs.edit().putStringSet(KEY_DELETED_PRESETS, cur).apply()
    }

    fun deleteSavedImport(context: Context, id: String): List<LegadoSavedImport> {
        val updated = loadSavedImports(context).filterNot { it.id == id }
        saveSavedImports(context, updated)
        return updated
    }

    fun activateSavedImport(context: Context, item: LegadoSavedImport): Result<List<LegadoBookSource>> {
        return runCatching {
            val parsed = parseSourcesJson(item.jsonText)
            require(parsed.isNotEmpty()) { "该订阅内无有效书源" }
            saveSources(context, parsed)
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply()
            parsed
        }
    }

    suspend fun importSourcesFromUrl(
        context: Context,
        url: String,
        importName: String? = null,
        onStatus: ((String) -> Unit)? = null
    ): Result<List<LegadoBookSource>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = url.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) { "请输入有效的 http/https 订阅链接" }
            onStatus?.invoke("正在连接订阅地址...")
            val progressCb: (Long, Long) -> Unit = { downloaded, total ->
                ensureActive()
                val dlMb = String.format(java.util.Locale.US, "%.2f MB", downloaded / (1024.0 * 1024.0))
                if (total > 0L) {
                    val totMb = String.format(java.util.Locale.US, "%.2f MB", total / (1024.0 * 1024.0))
                    val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                    onStatus?.invoke("正在下载 $pct% ($dlMb / $totMb)")
                } else {
                    onStatus?.invoke("正在下载 ($dlMb)...")
                }
            }
            val isGitHub = GitHubMirrorHelper.isGitHubResourceUrl(cleanUrl)
            val raw = if (isGitHub) {
                val candidates = GitHubMirrorHelper.buildFallbackMirrorUrls(cleanUrl) + cleanUrl
                var resultStr: String? = null
                var lastErr: Throwable? = null
                for ((idx, candidateUrl) in candidates.withIndex()) {
                    ensureActive()
                    val isDirect = candidateUrl == cleanUrl
                    onStatus?.invoke(
                        if (isDirect) "正在直连 GitHub..."
                        else "正在通过加速节点下载 (${idx + 1}/${candidates.size})..."
                    )
                    try {
                        resultStr = httpGetSubscription(
                            urlStr = candidateUrl,
                            connectTimeoutMs = 12_000,
                            readTimeoutMs = 60_000,
                            onProgress = progressCb
                        )
                        break
                    } catch (e: Throwable) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        lastErr = e
                    }
                }
                resultStr ?: throw (lastErr ?: IllegalStateException("GitHub 订阅下载失败"))
            } else {
                httpGetSubscription(
                    urlStr = cleanUrl,
                    connectTimeoutMs = 20_000,
                    readTimeoutMs = 60_000,
                    onProgress = progressCb
                )
            }
            ensureActive()
            onStatus?.invoke("正在解析并保存书源...")
            val fallbackName = importName?.trim()?.takeIf { it.isNotBlank() }
                ?: runCatching { URI(cleanUrl).host?.removePrefix("www.") }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "订阅链接"
            importSourcesFromText(context, raw, fallbackName, cleanUrl).getOrThrow()
        }
    }

    private fun httpGetSubscription(
        urlStr: String,
        connectTimeoutMs: Int = 20_000,
        readTimeoutMs: Int = 60_000,
        onProgress: ((Long, Long) -> Unit)? = null
    ): String {
        var cur = urlStr
        for (hop in 0 until 6) {
            val conn = (URL(cur).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
                setRequestProperty("Accept", "application/json, text/plain, */*")
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (loc.isNotBlank()) {
                        cur = URL(URL(cur), loc).toString()
                        continue
                    }
                }
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code")
                }
                val total = conn.contentLengthLong
                val baos = java.io.ByteArrayOutputStream()
                val buf = ByteArray(32 * 1024)
                var downloaded = 0L
                var lastNotifyMs = 0L
                conn.inputStream.use { inp ->
                    while (true) {
                        val r = inp.read(buf)
                        if (r <= 0) break
                        baos.write(buf, 0, r)
                        downloaded += r
                        val now = System.currentTimeMillis()
                        if (now - lastNotifyMs >= 250L) {
                            lastNotifyMs = now
                            onProgress?.invoke(downloaded, total)
                        }
                    }
                }
                onProgress?.invoke(downloaded, total)
                val bytes = baos.toByteArray()
                val ct = conn.contentType.orEmpty()
                val isGbk = ct.contains("gbk", ignoreCase = true) || ct.contains("gb2312", ignoreCase = true)
                var text = String(bytes, if (isGbk) Charset.forName("GBK") else Charsets.UTF_8)
                if (!isGbk && text.take(2048).contains("charset=gb", ignoreCase = true)) {
                    text = String(bytes, Charset.forName("GBK"))
                }
                return text.removePrefix("﻿")
            } finally {
                runCatching { conn.disconnect() }
            }
        }
        throw IllegalStateException("重定向次数过多")
    }

    fun importSourcesFromText(
        context: Context,
        jsonText: String,
        importName: String? = null,
        sourceUrl: String = ""
    ): Result<List<LegadoBookSource>> {
        return runCatching {
            val parsed = parseSourcesJson(jsonText)
            require(parsed.isNotEmpty()) { "未解析到有效书源 JSON" }
            saveSources(context, parsed)
            val now = System.currentTimeMillis()
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putLong(KEY_LAST_SYNC, now).apply()
            val cleanName = importName?.trim().orEmpty().ifBlank {
                val stamp = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(now))
                "自定义导入 ($stamp)"
            }
            val current = loadSavedImports(context).toMutableList()
            current.add(
                0,
                LegadoSavedImport(
                    id = java.util.UUID.randomUUID().toString(),
                    name = cleanName,
                    jsonText = jsonText,
                    sourceCount = parsed.size,
                    updatedAt = now,
                    sourceUrl = sourceUrl.trim()
                )
            )
            saveSavedImports(context, current)
            parsed
        }
    }

    fun parseExploreCategories(source: LegadoBookSource): List<LegadoExploreCategory> {
        val raw = source.exploreUrl.trim()
        if (raw.isBlank()) return emptyList()
        if (raw.startsWith("[")) {
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val title = o.optString("title", "").trim()
                    val url = o.optString("url", "").trim()
                    if (title.isNotBlank() && url.isNotBlank()) LegadoExploreCategory(title, url) else null
                }
            }.getOrElse { emptyList() }
        }
        return raw.split("\n", "&&").mapNotNull { entry ->
            val parts = entry.trim().split("::")
            if (parts.size >= 2) {
                val title = parts[0].trim()
                val url = parts[1].trim()
                if (title.isNotBlank() && url.isNotBlank()) LegadoExploreCategory(title, url) else null
            } else null
        }
    }

    suspend fun fetchHotRank(boardKey: String = "yuepiao"): List<LegadoHotRankBook> = withContext(Dispatchers.IO) {
        val url = when (boardKey) {
            "hotsales" -> "https://www.qidian.com/rank/hotsales/"
            "recom" -> "https://www.qidian.com/rank/recom/"
            else -> "https://www.qidian.com/rank/yuepiao/"
        }
        val parsed = runCatching {
            val html = httpGet(url, "")
            parseQidianRankHtml(html)
        }.getOrDefault(emptyList())
        if (parsed.isNotEmpty()) parsed else fallbackHotRankBooks(boardKey)
    }

    private fun parseQidianRankHtml(html: String): List<LegadoHotRankBook> {
        val blocks = Regex("<li[^>]*>([\\s\\S]*?)</li>", RegexOption.IGNORE_CASE)
            .findAll(html)
            .filter { it.groupValues[1].contains("book-mid-info", ignoreCase = true) }
            .toList()
        if (blocks.isEmpty()) return emptyList()
        val results = mutableListOf<LegadoHotRankBook>()
        for ((idx, m) in blocks.take(20).withIndex()) {
            val block = m.groupValues[1]
            val titleMatch = Regex("<h[24][^>]*>\\s*<a[^>]*href=\"([^\"]*)\"[^>]*>([\\s\\S]*?)</a>", RegexOption.IGNORE_CASE).find(block)
            val title = titleMatch?.groupValues?.getOrNull(2)?.let { stripHtml(it).trim() }.orEmpty()
            if (title.isBlank()) continue
            val href = titleMatch?.groupValues?.getOrNull(1).orEmpty()
            val imgSrc = Regex("<img[^>]*?(?:data-original|src)=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1).orEmpty()
            val bid = Regex("/(?:book|info)/(\\d+)").find(href)?.groupValues?.getOrNull(1)
                ?: Regex("data-bid=\"(\\d+)\"").find(block)?.groupValues?.getOrNull(1)
            val coverUrl = when {
                imgSrc.startsWith("//") -> "https:$imgSrc"
                imgSrc.startsWith("http") -> imgSrc
                bid != null -> "https://bookcover.yuewen.com/qdbimg/349573/$bid/150"
                else -> ""
            }
            val author = Regex("<a[^>]*class=\"name\"[^>]*>([\\s\\S]*?)</a>", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.let { stripHtml(it).trim() }.orEmpty()
            val category = Regex("<a[^>]*data-eid=\"qd_C4[12]\"[^>]*>([\\s\\S]*?)</a>", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.let { stripHtml(it).trim() }.orEmpty()
            val intro = Regex("<p[^>]*class=\"intro\"[^>]*>([\\s\\S]*?)</p>", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.let { stripHtml(it).trim() }.orEmpty()
            results.add(
                LegadoHotRankBook(
                    rank = idx + 1,
                    title = title,
                    author = author,
                    category = category,
                    intro = intro,
                    coverUrl = coverUrl
                )
            )
        }
        return results
    }

    private fun fallbackHotRankBooks(boardKey: String): List<LegadoHotRankBook> = when (boardKey) {
        "hotsales" -> listOf(
            LegadoHotRankBook(1, "神宠供应商", "轻泉流响", "轻小说", "海洋纪元，人类与变异海兽共存。", ""),
            LegadoHotRankBook(2, "玄鉴仙族", "季越人", "仙侠", "陆江仙残魂附在青灰色铜镜上，开启家族修仙路。", "https://bookcover.yuewen.com/qdbimg/349573/1036370336/150"),
            LegadoHotRankBook(3, "没钱修什么仙？", "熊狼狗", "仙侠", "少年逆境崛起，誓要踏上仙途巅峰。", "https://bookcover.yuewen.com/qdbimg/349573/1038467367/150"),
            LegadoHotRankBook(4, "夜无疆", "辰东", "玄幻", "那一天太阳落下再也没有升起。", "https://bookcover.yuewen.com/qdbimg/349573/1039604542/150"),
            LegadoHotRankBook(5, "让仙门再次伟大", "鹤守月满池", "玄幻", "王平成为修士后的修仙日常与吐槽之路。", ""),
            LegadoHotRankBook(6, "原来我是仙道天骄", "醋六香", "仙侠", "陈拙考入炼丹职业技术学院，开启意外修仙之旅。", ""),
            LegadoHotRankBook(7, "剑烛大荒", "爱潜水的乌贼", "玄幻", "烛龙、相柳、肥遗……大荒神兽与剑修之路。", ""),
            LegadoHotRankBook(8, "武道！", "田隶", "玄幻", "李修文穿越香海，在江湖余温中走出高武之路。", ""),
            LegadoHotRankBook(9, "诡秘之主", "爱潜水的乌贼", "玄幻", "蒸汽与机械的浪潮中，谁能触及非凡？", "https://bookcover.yuewen.com/qdbimg/349573/1010868264/150"),
            LegadoHotRankBook(10, "重生高考前99天", "柳岸花又明", "都市", "陈着重生高三那年，开启全新人生。", ""),
            LegadoHotRankBook(11, "神秘复苏", "佛前献花", "悬疑", "一张诡异的羊皮卷，一只窥视黑暗的眼睛。", "https://bookcover.yuewen.com/qdbimg/349573/1012237441/150"),
            LegadoHotRankBook(12, "元始法则", "飞天鱼", "玄幻", "星空中的道城，修行最初的萌芽之地。", "https://bookcover.yuewen.com/qdbimg/349573/1036675602/150")
        )
        "recom" -> listOf(
            LegadoHotRankBook(1, "夜无疆", "辰东", "玄幻", "那一天太阳落下再也没有升起。", "https://bookcover.yuewen.com/qdbimg/349573/1039604542/150"),
            LegadoHotRankBook(2, "神宠供应商", "轻泉流响", "轻小说", "海洋纪元，人类与变异海兽共存。", ""),
            LegadoHotRankBook(3, "剑烛大荒", "爱潜水的乌贼", "玄幻", "烛龙、相柳、肥遗……大荒神兽与剑修之路。", ""),
            LegadoHotRankBook(4, "玄鉴仙族", "季越人", "仙侠", "陆江仙残魂附在青灰色铜镜上，开启家族修仙路。", "https://bookcover.yuewen.com/qdbimg/349573/1036370336/150"),
            LegadoHotRankBook(5, "异度旅社", "远瞳", "科幻", "在日常之下，在理性尽头，探索熟悉世界之外的风景。", "https://bookcover.yuewen.com/qdbimg/349573/1039491343/150"),
            LegadoHotRankBook(6, "诡秘之主", "爱潜水的乌贼", "玄幻", "蒸汽与机械的浪潮中，谁能触及非凡？", "https://bookcover.yuewen.com/qdbimg/349573/1010868264/150"),
            LegadoHotRankBook(7, "廓晋", "榴弹怕水", "历史", "既至东晋十六国，当中流击水，矢志北伐。", ""),
            LegadoHotRankBook(8, "无人死寂", "滚开", "仙侠", "万物死寂即将到来，觉醒宿慧应对层层劫难。", ""),
            LegadoHotRankBook(9, "青山", "会说话的肘子", "玄幻", "当今名利已斩天下九分侠气，这是最后一分侠气的故事。", ""),
            LegadoHotRankBook(10, "临圣", "卖报小郎君", "仙侠", "这天下谁在执棋，谁在局里？", ""),
            LegadoHotRankBook(11, "千秋契", "姬叉", "仙侠", "拜入最强女修门下，与通讯玉符对面的妹妹相见。", ""),
            LegadoHotRankBook(12, "北望江山", "孤独麦客", "历史", "现代人来到元朝末年，在乱世中艰难挣扎。", "")
        )
        else -> listOf(
            LegadoHotRankBook(1, "神宠供应商", "轻泉流响", "轻小说", "海洋纪元，人类与变异海兽共存。", ""),
            LegadoHotRankBook(2, "玄鉴仙族", "季越人", "仙侠", "陆江仙残魂附在青灰色铜镜上，开启家族修仙路。", "https://bookcover.yuewen.com/qdbimg/349573/1036370336/150"),
            LegadoHotRankBook(3, "夜无疆", "辰东", "玄幻", "那一天太阳落下再也没有升起。", "https://bookcover.yuewen.com/qdbimg/349573/1039604542/150"),
            LegadoHotRankBook(4, "诡秘之主", "爱潜水的乌贼", "玄幻", "蒸汽与机械的浪潮中，谁能触及非凡？", "https://bookcover.yuewen.com/qdbimg/349573/1010868264/150"),
            LegadoHotRankBook(5, "请勿高考时渡劫", "最白的乌鸦", "都市", "妖魔鬼怪与修士藏在现代社会，享受科技便利。", ""),
            LegadoHotRankBook(6, "让仙门再次伟大", "鹤守月满池", "玄幻", "王平成为修士后的修仙日常与吐槽之路。", ""),
            LegadoHotRankBook(7, "没钱修什么仙？", "熊狼狗", "仙侠", "少年逆境崛起，誓要踏上仙途巅峰。", "https://bookcover.yuewen.com/qdbimg/349573/1038467367/150"),
            LegadoHotRankBook(8, "剑烛大荒", "爱潜水的乌贼", "玄幻", "烛龙、相柳、肥遗……大荒神兽与剑修之路。", ""),
            LegadoHotRankBook(9, "异度旅社", "远瞳", "科幻", "在日常之下，在理性尽头，探索熟悉世界之外的风景。", "https://bookcover.yuewen.com/qdbimg/349573/1039491343/150"),
            LegadoHotRankBook(10, "1984：从川菜馆开始", "轻语江湖", "都市", "美食博主重生1984，接盘破产川菜馆的烟火日常。", ""),
            LegadoHotRankBook(11, "廓晋", "榴弹怕水", "历史", "既至东晋十六国，当中流击水，矢志北伐。", ""),
            LegadoHotRankBook(12, "有仙则名", "金色茉莉花", "轻小说", "看见灵气与会发光的树，开启都市修道奇遇。", "")
        )
    }


    fun getMaxConcurrentDownloads(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt("legado_max_concurrent_downloads", 3).coerceIn(1, 8)
    }

    fun setMaxConcurrentDownloads(context: Context, count: Int) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("legado_max_concurrent_downloads", count.coerceIn(1, 8))
            .apply()
    }

    fun getSearchThreads(context: Context): Int {
        val prefs = context.getSharedPreferences("jools_legado_prefs", Context.MODE_PRIVATE)
        return prefs.getInt("legado_search_threads", 16).coerceIn(1, 256)
    }

    fun setSearchThreads(context: Context, threads: Int) {
        val prefs = context.getSharedPreferences("jools_legado_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("legado_search_threads", threads.coerceIn(1, 256)).apply()
    }

    fun getSearchHistory(context: Context): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SEARCH_HISTORY, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
        }.getOrDefault(emptyList())
    }

    fun addSearchHistory(context: Context, query: String): List<String> {
        val clean = query.trim()
        if (clean.isEmpty()) return getSearchHistory(context)
        val updated = (listOf(clean) + getSearchHistory(context).filterNot { it.equals(clean, ignoreCase = true) }).take(30)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SEARCH_HISTORY, JSONArray(updated).toString()).apply()
        return updated
    }

    fun removeSearchHistory(context: Context, query: String): List<String> {
        val updated = getSearchHistory(context).filterNot { it == query }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SEARCH_HISTORY, JSONArray(updated).toString()).apply()
        return updated
    }

    suspend fun searchAllEnabled(
        sources: List<LegadoBookSource>,
        keyword: String,
        maxSources: Int = 256,
        threads: Int = 16
    ): List<LegadoSearchBook> = withContext(Dispatchers.IO.limitedParallelism(threads.coerceIn(1, 256))) {
        val q = keyword.trim()
        if (q.isBlank()) return@withContext emptyList()
        val usable = sources.filter {
            it.enabled &&
                it.searchUrl.isNotBlank() &&
                it.bookSourceUrl.startsWith("https://", ignoreCase = true) &&
                !it.searchUrl.contains("@js:", ignoreCase = true) &&
                !it.searchUrl.contains("<js>", ignoreCase = true) &&
                !it.ruleSearch.bookList.contains("@js:", ignoreCase = true) &&
                !it.ruleSearch.bookList.contains("<js>", ignoreCase = true)
        }
        val candidates = (if (usable.isNotEmpty()) usable else sources.filter { it.enabled && it.searchUrl.isNotBlank() })
            .take(maxSources)
        val sem = Semaphore(threads.coerceIn(1, 256))
        val raw = coroutineScope {
            candidates.map { src ->
                async {
                    sem.withPermit {
                        runCatching { searchSingleSource(src, q) }.getOrElse { emptyList() }
                    }
                }
            }.awaitAll().flatten()
        }
        val normQ = q.lowercase().replace(Regex("[\\s\\p{P}]"), "")
        val scored = raw.mapNotNull { book ->
            val normName = book.name.lowercase().replace(Regex("[\\s\\p{P}]"), "")
            val normAuthor = book.author.lowercase().replace(Regex("[\\s\\p{P}]"), "")
            val score = when {
                normName == normQ -> 4
                normName.contains(normQ) -> 3
                normAuthor.contains(normQ) -> 2
                normQ.length >= 2 && normQ.all { ch -> normName.contains(ch) } -> 1
                book.sourceUrl.contains("ixdzs8.com") -> 1
                else -> 0
            }
            if (score > 0) book to score else null
        }
        fun isUsableCoverUrl(url: String): Boolean {
            val low = url.trim().lowercase()
            if (!low.startsWith("http")) return false
            val bad = listOf("nopic", "nocover", "noimg", "no_cover", "default_cover", "blank.gif", "spacer", "loading.gif", ".svg")
            return bad.none { low.contains(it) }
        }
        val bestCoverByTitle = mutableMapOf<String, String>()
        for ((b, _) in scored) {
            if (isUsableCoverUrl(b.coverUrl)) {
                val nk = b.name.lowercase().replace(Regex("[\\s\\p{P}]"), "")
                if (nk.isNotBlank() && !bestCoverByTitle.containsKey(nk)) {
                    bestCoverByTitle[nk] = b.coverUrl
                }
            }
        }
        scored
            .distinctBy { (b, _) -> "${b.name}|${b.sourceUrl}" }
            .sortedWith(compareByDescending<Pair<LegadoSearchBook, Int>> { it.second }.thenBy { it.first.name.length })
            .map { (b, _) ->
                if (isUsableCoverUrl(b.coverUrl)) {
                    b
                } else {
                    val nk = b.name.lowercase().replace(Regex("[\\s\\p{P}]"), "")
                    val sharedCover = bestCoverByTitle[nk].orEmpty()
                    b.copy(coverUrl = sharedCover)
                }
            }
    }

    suspend fun searchSingleSource(source: LegadoBookSource, keyword: String): List<LegadoSearchBook> =
        withContext(Dispatchers.IO) {
            val spec = source.searchUrl.trim()
            if (spec.isBlank()) return@withContext emptyList()
            val (rawUrlPart, optJson) = splitUrlAndOptions(spec)
            val charsetName = optJson?.optString("charset", "utf-8")?.ifBlank { "utf-8" } ?: "utf-8"
            val method = optJson?.optString("method", "GET")?.uppercase() ?: "GET"
            val encodedKey = runCatching { URLEncoder.encode(keyword, charsetName) }.getOrElse { keyword }
            val resolvedUrl = resolveUrl(
                source.bookSourceUrl,
                rawUrlPart.replace("{{key}}", encodedKey).replace("{{page}}", "1")
            )
            val body = optJson?.optString("body", "")
                ?.replace("{{key}}", encodedKey)
                ?.replace("{{page}}", "1")
                .orEmpty()

            val html = if (method == "POST") {
                httpPost(resolvedUrl, body, source.header, charsetName)
            } else if (source.bookSourceUrl.contains("ixdzs8.com")) {
                httpGetIxdzs8(resolvedUrl, source.header, charsetName)
            } else {
                httpGet(resolvedUrl, source.header, charsetName)
            }
            if (source.bookSourceUrl.contains("ixdzs8.com")) {
                parseIxdzs8BookList(html, source, resolvedUrl)
            } else {
                parseBookList(html, source, resolvedUrl)
            }
        }

    suspend fun fetchExploreBooks(
        source: LegadoBookSource,
        categoryUrl: String
    ): List<LegadoSearchBook> = withContext(Dispatchers.IO) {
        runCatching {
            val (rawUrlPart, optJson) = splitUrlAndOptions(categoryUrl)
            val charsetName = optJson?.optString("charset", "utf-8")?.ifBlank { "utf-8" } ?: "utf-8"
            val resolved = resolveUrl(source.bookSourceUrl, rawUrlPart.replace("{{page}}", "1"))
            if (!resolved.startsWith("http://") && !resolved.startsWith("https://")) return@runCatching emptyList()
            val html = if (source.bookSourceUrl.contains("ixdzs8.com")) {
                httpGetIxdzs8(resolved, source.header, charsetName)
            } else {
                httpGet(resolved, source.header, charsetName)
            }
            if (source.bookSourceUrl.contains("ixdzs8.com")) {
                parseIxdzs8BookList(html, source, resolved)
            } else {
                parseBookList(html, source, resolved)
            }
        }.getOrElse { emptyList() }
    }

    private fun parseIxdzs8BookList(html: String, source: LegadoBookSource, baseUrl: String): List<LegadoSearchBook> {
        val results = ArrayList<LegadoSearchBook>()
        val seenBids = HashSet<String>()
        val liRegex = Regex("""<li\b[^>]*>([\s\S]*?)</li>""", RegexOption.IGNORE_CASE)
        val readLinkRegex = Regex("""href=["']([^"']*?/read/(\d+)/?)["']""", RegexOption.IGNORE_CASE)

        for (m in liRegex.findAll(html)) {
            val block = m.groupValues[1]
            val linkMatch = readLinkRegex.find(block) ?: continue
            val bid = linkMatch.groupValues[2]
            if (!seenBids.add(bid)) continue
            val bookUrl = "https://ixdzs8.com/read/$bid/"

            val titleAttr = Regex("""<a[^>]*href=["'][^"']*?/read/$bid/?["'][^>]*title=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val h3Title = Regex("""<h3[^>]*>([\s\S]*?)</h3>""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.let { stripHtml(it).trim() }.orEmpty()
            val imgAlt = Regex("""<img[^>]*alt=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.replace(Regex("封面$"), "")?.trim().orEmpty()
            val linkText = Regex("""<a[^>]*href=["'][^"']*?/read/$bid/?["'][^>]*>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
                .findAll(block).map { stripHtml(it.groupValues[1]).trim() }.firstOrNull { it.isNotBlank() && !it.endsWith("封面") }.orEmpty()
            val name = titleAttr.ifBlank { h3Title }.ifBlank { linkText }.ifBlank { imgAlt }
            if (name.isBlank()) continue

            val rawImg = Regex("""<img[^>]+(?:data-original|data-src|src)=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1).orEmpty()
            val resolvedCover = resolveUrl(baseUrl, rawImg)
            val cover = if (resolvedCover.contains("nopic2.jpg")) "" else resolvedCover

            val author = Regex("""class=["'][^"']*bauthor[^"']*["'][^>]*>([\s\S]*?)</""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.let { stripHtml(it).trim() }
                ?: Regex("""<a[^>]*href=["'][^"']*?/author/[^"']*["'][^>]*>([^<]+)</a>""", RegexOption.IGNORE_CASE)
                    .find(block)?.groupValues?.getOrNull(1)?.let { stripHtml(it).trim() }
                ?: ""

            val intro = Regex("""class=["'][^"']*l-p2[^"']*["'][^>]*>([\s\S]*?)</p>""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.let { stripHtml(it).trim() }.orEmpty()
            val lastCh = Regex("""class=["'][^"']*l-chapter[^"']*["'][^>]*>([\s\S]*?)</""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.let { stripHtml(it).trim() }.orEmpty()

            results.add(
                LegadoSearchBook(
                    name = name,
                    author = author,
                    bookUrl = bookUrl,
                    coverUrl = cover,
                    intro = intro,
                    lastChapter = lastCh,
                    sourceName = source.bookSourceName,
                    sourceUrl = source.bookSourceUrl
                )
            )
            if (results.size >= 30) break
        }

        if (results.isEmpty()) {
            val aRegex = Regex("""<a[^>]*href=["']([^"']*?/read/(\d+)/?)["'][^>]*>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
            for (m in aRegex.findAll(html)) {
                val bid = m.groupValues[2]
                if (!seenBids.add(bid)) continue
                val name = stripHtml(m.groupValues[3]).replace(Regex("封面$"), "").trim()
                if (name.isBlank()) continue
                results.add(
                    LegadoSearchBook(
                        name = name,
                        author = "",
                        bookUrl = "https://ixdzs8.com/read/$bid/",
                        coverUrl = "",
                        intro = "",
                        lastChapter = "",
                        sourceName = source.bookSourceName,
                        sourceUrl = source.bookSourceUrl
                    )
                )
                if (results.size >= 30) break
            }
        }
        return results
    }

    private fun parseBookList(html: String, source: LegadoBookSource, baseUrl: String): List<LegadoSearchBook> {
        val listRule = source.ruleSearch.bookList.trim()
        val blocks = if (listRule.isNotBlank()) selectHtmlBlocks(html, listRule) else emptyList()
        val results = ArrayList<LegadoSearchBook>()
        for (block in blocks.take(25)) {
            val name = evaluateRuleText(block, source.ruleSearch.name).ifBlank {
                extractFirstTagText(block, "h4").ifBlank { extractFirstTagText(block, "a") }
            }
            if (name.isBlank()) continue
            val rawBookUrl = evaluateRuleText(block, source.ruleSearch.bookUrl).ifBlank {
                extractAttr(block, "href")
            }
            val bookUrl = resolveUrl(baseUrl, rawBookUrl)
            if (bookUrl.isBlank()) continue
            val author = evaluateRuleText(block, source.ruleSearch.author)
            val rawCover = evaluateRuleText(block, source.ruleSearch.coverUrl).ifBlank {
                extractAttr(block, "data-original")
                    .ifBlank { extractAttr(block, "data-src") }
                    .ifBlank { extractAttr(block, "src") }
            }
            val resolvedCover = resolveUrl(baseUrl, rawCover)
            val cover = if (resolvedCover.contains("nopic2.jpg")) "" else resolvedCover
            val intro = evaluateRuleText(block, source.ruleSearch.intro)
            val lastCh = evaluateRuleText(block, source.ruleSearch.lastChapter)
            results.add(
                LegadoSearchBook(
                    name = name,
                    author = author,
                    bookUrl = bookUrl,
                    coverUrl = cover,
                    intro = intro,
                    lastChapter = lastCh,
                    sourceName = source.bookSourceName,
                    sourceUrl = source.bookSourceUrl
                )
            )
        }
        return results
    }

    suspend fun fetchBookDetailAndToc(
        source: LegadoBookSource,
        book: LegadoSearchBook
    ): LegadoBookDetail = withContext(Dispatchers.IO) {
        runCatching {
            val (cleanBookUrl, bookOpts) = splitUrlAndOptions(book.bookUrl)
            val resolvedBookUrl = resolveUrl(source.bookSourceUrl, cleanBookUrl)
            if (!resolvedBookUrl.startsWith("http://") && !resolvedBookUrl.startsWith("https://")) {
                return@runCatching LegadoBookDetail(book, emptyList())
            }
            val bookMethod = bookOpts?.optString("method", "GET")?.uppercase() ?: "GET"
            val bookBody = bookOpts?.optString("body", "") ?: ""
            var tocPageHtml = if (source.bookSourceUrl.contains("ixdzs8.com") || resolvedBookUrl.contains("ixdzs8.com")) {
                httpGetIxdzs8(resolvedBookUrl, source.header)
            } else if (bookMethod == "POST") {
                httpPost(resolvedBookUrl, bookBody, source.header)
            } else {
                httpGet(resolvedBookUrl, source.header)
            }
            val parsedAuthor = evaluateRuleText(tocPageHtml, source.ruleBookInfo.author)
                .ifBlank { extractMetaContent(tocPageHtml, "og:novel:author") }
                .ifBlank { book.author }
            val parsedIntro = evaluateRuleText(tocPageHtml, source.ruleBookInfo.intro)
                .ifBlank { extractMetaContent(tocPageHtml, "og:description") }
                .ifBlank { extractMetaContent(tocPageHtml, "description") }
                .ifBlank { book.intro }
            val parsedCover = resolveUrl(
                resolvedBookUrl,
                evaluateRuleText(tocPageHtml, source.ruleBookInfo.coverUrl)
                    .ifBlank { extractMetaContent(tocPageHtml, "og:image") }
            ).ifBlank { book.coverUrl }
            val parsedLast = evaluateRuleText(tocPageHtml, source.ruleBookInfo.lastChapter)
                .ifBlank { extractMetaContent(tocPageHtml, "og:novel:latest_chapter_name") }
                .ifBlank { book.lastChapter }

            val updatedBook = book.copy(
                author = parsedAuthor,
                intro = parsedIntro,
                coverUrl = parsedCover,
                lastChapter = parsedLast
            )

            var tocBaseUrl = resolvedBookUrl
            val infoTocRule = source.ruleBookInfo.tocUrl.trim()
            if (infoTocRule.isNotBlank()) {
                val rawNextToc = evaluateRuleText(tocPageHtml, infoTocRule)
                val (cleanNextToc, _) = splitUrlAndOptions(rawNextToc)
                if (cleanNextToc.isNotBlank()) {
                    val resolvedToc = resolveUrl(resolvedBookUrl, cleanNextToc)
                    if (resolvedToc != resolvedBookUrl && (resolvedToc.startsWith("http://") || resolvedToc.startsWith("https://"))) {
                        tocBaseUrl = resolvedToc
                        tocPageHtml = httpGet(resolvedToc, source.header)
                    }
                }
            }
            if (source.bookSourceUrl.contains("ixdzs8.com") || resolvedBookUrl.contains("ixdzs8.com")) {
                val ixdzsChapters = fetchIxdzs8Toc(resolvedBookUrl, tocPageHtml, source.header)
                if (ixdzsChapters.isNotEmpty()) {
                    return@runCatching LegadoBookDetail(updatedBook, ixdzsChapters)
                }
            }
            var chapters = fetchAllTocPages(tocPageHtml, tocBaseUrl, source)
            if (chapters.isEmpty()) {
                val tocLinkMatch = Regex(
                    "<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>\\s*(?:查看全部章节|全部章节|章节目录|完整目录|展开全部|更多章节|全部目录|目录)\\s*</a>",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                ).find(tocPageHtml)
                val fallbackTocRel = tocLinkMatch?.groupValues?.getOrNull(1).orEmpty()
                val fallbackTocUrl = resolveUrl(tocBaseUrl, fallbackTocRel)
                if (fallbackTocUrl.startsWith("http") && fallbackTocUrl != tocBaseUrl) {
                    val nextHtml = runCatching { httpGet(fallbackTocUrl, source.header) }.getOrNull().orEmpty()
                    if (nextHtml.isNotBlank()) {
                        chapters = fetchAllTocPages(nextHtml, fallbackTocUrl, source)
                    }
                }
            }
            LegadoBookDetail(updatedBook, chapters)
        }.getOrElse { LegadoBookDetail(book, emptyList()) }
    }


    private fun extractChaptersFromHtml(
        html: String,
        baseUrl: String,
        source: LegadoBookSource,
        seen: MutableSet<String>
    ): List<LegadoTocChapter> {
        val rawListRule = source.ruleToc.chapterList.trim()
        val isReversed = rawListRule.startsWith("-")
        val listRule = rawListRule.trimStart('-', '+').trim()
        val items = if (listRule.isNotBlank()) {
            selectHtmlBlocks(html, listRule)
        } else {
            emptyList()
        }
        val result = ArrayList<LegadoTocChapter>(items.size)
        for (item in items) {
            val title = evaluateRuleText(item, source.ruleToc.chapterName).ifBlank { stripHtml(item) }
            val rawHref = evaluateRuleText(item, source.ruleToc.chapterUrl).ifBlank { extractAttr(item, "href") }
            val url = resolveUrl(baseUrl, rawHref)
            if (title.isNotBlank() && url.startsWith("http") && seen.add(url)) {
                result.add(LegadoTocChapter(title = title, url = url))
            }
        }
        if (result.isNotEmpty()) {
            return if (isReversed) result.reversed() else result
        }
        // 兜底：若规则未匹配到目录项，尝试常见目录容器与章节链接特征提取
        val containerSelectors = listOf("#list a", ".listmain a", "#chapterlist a", ".chapter-list a", ".zjlist a", "#catalog a", ".mulu a", ".dir a")
        var fallbackAnchors: List<String> = emptyList()
        for (sel in containerSelectors) {
            val found = selectHtmlBlocks(html, sel)
            if (found.size >= 3) {
                fallbackAnchors = found
                break
            }
        }
        if (fallbackAnchors.isEmpty()) {
            val chapterTitlePat = Regex("^(?:第[0-9零一二三四五六七八九十百千万两]+[章节回话卷集]|\\d+[.、\\s]|正文\\s|番外|序章|楔子)")
            val allAnchors = Regex("<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>([\\s\\S]*?)</a>", RegexOption.IGNORE_CASE)
                .findAll(html).toList()
            val matched = allAnchors.filter { m ->
                val t = stripHtml(m.groupValues[2]).trim()
                val h = m.groupValues[1].trim().lowercase()
                t.isNotBlank() && !h.startsWith("javascript:") && !h.startsWith("#") && chapterTitlePat.containsMatchIn(t)
            }
            if (matched.isNotEmpty()) {
                for (m in matched) {
                    val t = stripHtml(m.groupValues[2]).trim()
                    val u = resolveUrl(baseUrl, m.groupValues[1])
                    if (t.isNotBlank() && u.startsWith("http") && seen.add(u)) {
                        result.add(LegadoTocChapter(title = t, url = u))
                    }
                }
                return result
            }
            fallbackAnchors = allAnchors.map { it.value }
        }
        val skipTitles = setOf("首页", "书架", "我的书架", "加入书架", "上一页", "下一页", "上一章", "下一章", "目录", "返回目录", "报错", "推荐", "投票", "登录", "注册", "历史记录", "最新章节")
        for (item in fallbackAnchors) {
            val title = stripHtml(item).trim()
            val rawHref = extractAttr(item, "href")
            val url = resolveUrl(baseUrl, rawHref)
            if (title.length in 2..80 && title !in skipTitles && url.startsWith("http") && seen.add(url)) {
                result.add(LegadoTocChapter(title = title, url = url))
            }
        }
        return if (isReversed) result.reversed() else result
    }

    private fun chineseNumeralToInt(raw: String): Int? {
        val map = mapOf(
            '零' to 0, '〇' to 0,
            '一' to 1, '壹' to 1,
            '二' to 2, '两' to 2, '贰' to 2,
            '三' to 3, '叁' to 3,
            '四' to 4, '肆' to 4,
            '五' to 5, '伍' to 5,
            '六' to 6, '陆' to 6,
            '七' to 7, '柒' to 7,
            '八' to 8, '捌' to 8,
            '九' to 9, '玖' to 9
        )
        val unitMap = mapOf('十' to 10, '拾' to 10, '百' to 100, '佰' to 100, '千' to 1000, '仟' to 1000, '万' to 10000)
        var total = 0
        var section = 0
        var num = 0
        var hasDigit = false
        for (ch in raw) {
            val d = map[ch]
            if (d != null) {
                num = d
                hasDigit = true
            } else {
                val u = unitMap[ch] ?: return null
                hasDigit = true
                if (u == 10000) {
                    section = (section + num) * 10000
                    total += section
                    section = 0
                    num = 0
                } else {
                    val v = if (num == 0 && u == 10) 1 else num
                    section += v * u
                    num = 0
                }
            }
        }
        if (!hasDigit) return null
        return total + section + num
    }

    private fun parseChapterNumber(title: String): Int? {
        val t = title.trim()
        if (t.isEmpty()) return null
        Regex("第\\s*(\\d+)\\s*[章节回卷集幕篇话]").find(t)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        Regex("(?:Chapter|Ch\\.?)\\s*(\\d+)", RegexOption.IGNORE_CASE).find(t)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        Regex("第\\s*([零〇一二两三四五六七八九十百千万壹贰叁肆伍陆柒捌玖拾佰仟]+)\\s*[章节回卷集幕篇话]")
            .find(t)?.groupValues?.getOrNull(1)?.let { chineseNumeralToInt(it) }?.let { return it }
        Regex("^(\\d{1,5})(?:[\\.、:\\s\\-]|$)").find(t)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        return null
    }

    private fun normalizeTocOrder(chapters: List<LegadoTocChapter>): List<LegadoTocChapter> {
        if (chapters.size < 4) return chapters
        val nums = chapters.map { parseChapterNumber(it.title) }
        val numbered = nums.mapIndexedNotNull { idx, n -> if (n != null && n > 0) idx to n else null }
        if (numbered.size < 4) return chapters

        var asc = 0
        var desc = 0
        for (i in 1 until numbered.size) {
            val prev = numbered[i - 1].second
            val curr = numbered[i].second
            if (curr > prev) asc++
            else if (curr < prev) desc++
        }

        // 情况 A：整本目录完全倒序（如 第500章 -> 第499章 -> ... -> 第1章）
        if (desc > asc * 2 && numbered.first().second > numbered.last().second) {
            return chapters.reversed()
        }

        // 情况 B：顶部混入倒序“最新章节”块，紧接着才是 第1章 -> 第2章...
        val firstNum = numbered.first().second
        if (firstNum > 20) {
            val maxPrefixScan = minOf(25, chapters.size - 3)
            for (k in 1..maxPrefixScan) {
                val nk = nums[k]
                if (nk != null && nk in 1..5) {
                    var tailAsc = 0
                    var tailDesc = 0
                    var prevTail: Int? = null
                    for (j in k until chapters.size) {
                        val nj = nums[j] ?: continue
                        if (nj <= 0) continue
                        if (prevTail != null) {
                            if (nj > prevTail) tailAsc++
                            else if (nj < prevTail) tailDesc++
                        }
                        prevTail = nj
                    }
                    if (tailAsc >= 3 && tailAsc > tailDesc * 2) {
                        val tailSet = chapters.subList(k, chapters.size).map { it.url }.toHashSet()
                        val prefixRemaining = chapters.subList(0, k).filter { it.url !in tailSet }
                        return if (prefixRemaining.isEmpty()) {
                            chapters.subList(k, chapters.size)
                        } else {
                            chapters.subList(k, chapters.size) + prefixRemaining.reversed()
                        }
                    }
                }
            }
        }
        return chapters
    }

    private fun extractNextTocUrls(html: String, baseUrl: String, source: LegadoBookSource): List<String> {
        val nextRule = source.ruleToc.nextTocUrl.trim()
        val found = ArrayList<String>()
        if (nextRule.isNotBlank()) {
            val ruleBase = nextRule.substringBeforeLast("@")
            val attrPart = nextRule.substringAfterLast("@", "")
            val blocks = if (ruleBase.isNotBlank() && !ruleBase.contains("js:", ignoreCase = true)) {
                selectHtmlBlocks(html, ruleBase)
            } else emptyList()
            if (blocks.size > 1) {
                for (b in blocks) {
                    val raw = when {
                        attrPart.equals("href", ignoreCase = true) -> extractAttr(b, "href")
                        attrPart.equals("value", ignoreCase = true) -> extractAttr(b, "value")
                        else -> evaluateRuleText(b, nextRule)
                    }
                    val u = resolveUrl(baseUrl, raw)
                    if (u.startsWith("http") && u !in found) found.add(u)
                }
            }
            if (found.isEmpty()) {
                val singleRaw = evaluateRuleText(html, nextRule)
                for (part in singleRaw.split("\n", ",", " ")) {
                    val u = resolveUrl(baseUrl, part.trim())
                    if (u.startsWith("http") && u !in found) found.add(u)
                }
            }
        }
        if (found.isEmpty()) {
            val nextLink = Regex(
                "<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>\\s*(?:下一页|下页|下一頁|后一页|Next|&gt;|>)\\s*</a>",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
            ).find(html)?.groupValues?.getOrNull(1).orEmpty()
                .ifBlank {
                    Regex(
                        "<a\\b[^>]*rel=[\"']next[\"'][^>]*href=[\"']([^\"']+)[\"']",
                        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                    ).find(html)?.groupValues?.getOrNull(1).orEmpty()
                }
            val u = resolveUrl(baseUrl, nextLink)
            if (u.startsWith("http")) found.add(u)
        }
        if (found.isEmpty()) {
            // 兜底识别目录页 <select><option value="...">1-50章</option>...</select> 分页下拉框
            val selectMatches = Regex("<select\\b[^>]*>[\\s\\S]*?</select>", RegexOption.IGNORE_CASE).findAll(html)
            for (sel in selectMatches) {
                val opts = Regex("<option\\b[^>]*value=[\"']([^\"']+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
                    .findAll(sel.value)
                    .map { resolveUrl(baseUrl, it.groupValues[1]) }
                    .filter { it.startsWith("http") && !it.startsWith("javascript:") }
                    .distinct()
                    .toList()
                if (opts.size >= 2 && opts.any { it == baseUrl || it.contains("index") || it.contains("page") || it.contains("_") }) {
                    found.addAll(opts)
                    break
                }
            }
        }
        return found
    }

    private suspend fun fetchAllTocPages(
        firstHtml: String,
        firstUrl: String,
        source: LegadoBookSource
    ): List<LegadoTocChapter> {
        val seenChapters = HashSet<String>()
        val allChapters = ArrayList<LegadoTocChapter>()
        allChapters.addAll(extractChaptersFromHtml(firstHtml, firstUrl, source, seenChapters))
        val visitedPages = HashSet<String>().apply { add(firstUrl) }
        var curHtml = firstHtml
        var curUrl = firstUrl
        val maxPages = 500
        var pageCount = 1

        while (pageCount < maxPages) {
            val nextUrls = extractNextTocUrls(curHtml, curUrl, source).filter { it !in visitedPages }
            if (nextUrls.isEmpty()) break
            if (nextUrls.size > 1) {
                // 多页链接一次性返回（如目录页码列表/下拉框），并发批量拉取并按顺序拼接
                val remaining = nextUrls.take(maxPages - pageCount)
                remaining.forEach { visitedPages.add(it) }
                val fetchedPages = coroutineScope {
                    remaining.chunked(12).flatMap { batch ->
                        batch.map { pageUrl ->
                            async {
                                pageUrl to runCatching { httpGet(pageUrl, source.header) }.getOrNull()
                            }
                        }.awaitAll()
                    }
                }
                for ((pUrl, pHtml) in fetchedPages) {
                    if (!pHtml.isNullOrBlank()) {
                        allChapters.addAll(extractChaptersFromHtml(pHtml, pUrl, source, seenChapters))
                    }
                }
                break
            } else {
                val nextUrl = nextUrls.first()
                visitedPages.add(nextUrl)
                val nextHtml = runCatching { httpGet(nextUrl, source.header) }.getOrNull() ?: break
                val added = extractChaptersFromHtml(nextHtml, nextUrl, source, seenChapters)
                if (added.isEmpty()) break
                allChapters.addAll(added)
                curHtml = nextHtml
                curUrl = nextUrl
                pageCount++
            }
        }
        return normalizeTocOrder(allChapters)
    }

    private fun extractMetaContent(html: String, key: String): String {
        val esc = Regex.escape(key)
        val p1 = Regex("<meta\\b[^>]*(?:property|name)=[\"']$esc[\"'][^>]*content=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
        val p2 = Regex("<meta\\b[^>]*content=[\"']([^\"']*)[\"'][^>]*(?:property|name)=[\"']$esc[\"']", RegexOption.IGNORE_CASE)
        val raw = p1.find(html)?.groupValues?.getOrNull(1)
            ?: p2.find(html)?.groupValues?.getOrNull(1)
            ?: ""
        return stripHtml(raw).trim()
    }

    suspend fun fetchToc(
        source: LegadoBookSource,
        bookUrl: String
    ): List<LegadoTocChapter> = withContext(Dispatchers.IO) {
        runCatching {
            val (cleanBookUrl, _) = splitUrlAndOptions(bookUrl)
            val resolvedBookUrl = resolveUrl(source.bookSourceUrl, cleanBookUrl)
            if (!resolvedBookUrl.startsWith("http://") && !resolvedBookUrl.startsWith("https://")) {
                return@runCatching emptyList()
            }
            var tocPageHtml = httpGet(resolvedBookUrl, source.header)
            var tocBaseUrl = resolvedBookUrl
            val infoTocRule = source.ruleBookInfo.tocUrl.trim()
            if (infoTocRule.isNotBlank()) {
                val rawNextToc = evaluateRuleText(tocPageHtml, infoTocRule)
                val (cleanNextToc, _) = splitUrlAndOptions(rawNextToc)
                if (cleanNextToc.isNotBlank()) {
                    val resolvedToc = resolveUrl(resolvedBookUrl, cleanNextToc)
                    if (resolvedToc != resolvedBookUrl && (resolvedToc.startsWith("http://") || resolvedToc.startsWith("https://"))) {
                        tocBaseUrl = resolvedToc
                        tocPageHtml = httpGet(resolvedToc, source.header)
                    }
                }
            }
            fetchAllTocPages(tocPageHtml, tocBaseUrl, source)
        }.getOrElse { emptyList() }
    }

    private val scrapedCoverCache = ConcurrentHashMap<String, String>()

    suspend fun scrapeCoverUrlByTitle(title: String, author: String = ""): String = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return@withContext ""
        val cleanAuthor = author.trim()
        val cacheKey = "$cleanTitle|$cleanAuthor"
        scrapedCoverCache[cacheKey]?.let { return@withContext it }

        fun norm(s: String): String = s.lowercase().replace(Regex("[\\s\\p{P}]"), "")
        val targetNorm = norm(cleanTitle)
        val authorNorm = norm(cleanAuthor)
        if (targetNorm.isBlank()) return@withContext ""
        val encodedTitle = runCatching { URLEncoder.encode(cleanTitle, "UTF-8") }.getOrElse { cleanTitle }

        // 1. 起点中文网搜索刮削（严格校验书名匹配，不盲取侧边栏/推荐位第一个链接）
        runCatching {
            val html = httpGet("https://www.qidian.com/so/$encodedTitle.html", "")
            val linkRegex = Regex(
                "<a\\b[^>]*href=[\"'](?:https?:)?(?://(?:www\\.|book\\.)?qidian\\.com)?/(?:book|info)/(\\d+)(?:\\.html)?[\"'][^>]*>([\\s\\S]*?)</a>",
                setOf(RegexOption.IGNORE_CASE)
            )
            var bestBid: String? = null
            var bestScore = 0
            for (m in linkRegex.findAll(html)) {
                val bid = m.groupValues[1]
                val linkText = norm(stripHtml(m.groupValues[2]))
                if (linkText.isBlank()) continue
                val score = when {
                    linkText == targetNorm -> 3
                    targetNorm.length >= 2 && linkText.contains(targetNorm) -> 2
                    else -> 0
                }
                if (score > bestScore) {
                    bestScore = score
                    bestBid = bid
                    if (score == 3) break
                }
            }
            if (!bestBid.isNullOrBlank() && bestScore >= 2) {
                val u = "https://bookcover.yuewen.com/qdbimg/349573/$bestBid/150"
                scrapedCoverCache[cacheKey] = u
                return@withContext u
            }
        }

        // 1b. 番茄小说搜索 API（JSON 精确书名/作者匹配）
        runCatching {
            val raw = httpGet("https://fanqienovel.com/api/author/search/search_book/v1?filter=127,127,127,127&page_count=10&page_index=0&query_word=$encodedTitle", "")
            val arr = JSONObject(raw).optJSONObject("data")?.optJSONArray("search_book_data")
            if (arr != null) {
                var bestThumb = ""
                var bestScore = 0
                for (i in 0 until arr.length()) {
                    val bo = arr.optJSONObject(i) ?: continue
                    val bName = norm(bo.optString("book_name"))
                    val bAuthor = norm(bo.optString("author"))
                    val thumb = bo.optString("thumb_url").trim()
                    if (!thumb.startsWith("http")) continue
                    var sc = if (bName == targetNorm) 4 else if (bName.contains(targetNorm)) 2 else 0
                    if (sc > 0 && authorNorm.isNotBlank() && bAuthor.contains(authorNorm)) sc += 2
                    if (sc > bestScore) {
                        bestScore = sc
                        bestThumb = thumb
                    }
                }
                if (bestThumb.isNotBlank()) {
                    scrapedCoverCache[cacheKey] = bestThumb
                    return@withContext bestThumb
                }
            }
        }

        // 1c. 书旗小说搜索 API（JSON 精确书名/作者匹配）
        runCatching {
            val raw = httpGet("https://walden1.shuqireader.com/webapi/rank/search?words=$encodedTitle&page=1&size=10", "")
            val arr = JSONObject(raw).optJSONArray("data")
            if (arr != null) {
                var bestCover = ""
                var bestScore = 0
                for (i in 0 until arr.length()) {
                    val bo = arr.optJSONObject(i) ?: continue
                    val bName = norm(bo.optString("bookName"))
                    val bAuthor = norm(bo.optString("authorName"))
                    val cov = bo.optString("cover").trim()
                    if (!cov.startsWith("http")) continue
                    var sc = if (bName == targetNorm) 4 else if (bName.contains(targetNorm)) 2 else 0
                    if (sc > 0 && authorNorm.isNotBlank() && bAuthor.contains(authorNorm)) sc += 2
                    if (sc > bestScore) {
                        bestScore = sc
                        bestCover = cov
                    }
                }
                if (bestCover.isNotBlank()) {
                    scrapedCoverCache[cacheKey] = bestCover
                    return@withContext bestCover
                }
            }
        }

        // 1d. 七猫中文网搜索刮削
        runCatching {
            val html = httpGet("https://www.qimao.com/search/index/?keyword=$encodedTitle", "")
            val imgTagRegex = Regex("<img\\b[^>]*src=[\"'](https?://[^\"'\\s]+(?:wtzw|qimao)[^\"'\\s]+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
            for (m in imgTagRegex.findAll(html)) {
                val url = m.groupValues[1]
                val alt = norm(Regex("alt=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(m.value)?.groupValues?.getOrNull(1).orEmpty())
                val ctxStart = (m.range.first - 200).coerceAtLeast(0)
                val ctxEnd = (m.range.last + 350).coerceAtMost(html.length)
                val ctxNorm = norm(stripHtml(html.substring(ctxStart, ctxEnd)))
                if (alt == targetNorm || ctxNorm.contains(targetNorm)) {
                    scrapedCoverCache[cacheKey] = url
                    return@withContext url
                }
            }
        }

        // 2. 纵横中文网搜索刮削（校验 alt 或邻近书名匹配）
        runCatching {
            val html = httpGet("https://search.zongheng.com/s?keyword=$encodedTitle", "")
            val imgTagRegex = Regex("<img\\b[^>]*src=[\"'](https?://static\\.zongheng\\.com/upload/cover/[^\"'\\s]+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
            for (m in imgTagRegex.findAll(html)) {
                val tag = m.value
                val url = m.groupValues[1]
                val alt = norm(Regex("alt=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.getOrNull(1).orEmpty())
                val ctxStart = (m.range.first - 300).coerceAtLeast(0)
                val ctxEnd = (m.range.last + 400).coerceAtMost(html.length)
                val ctxNorm = norm(stripHtml(html.substring(ctxStart, ctxEnd)))
                if (alt == targetNorm || ctxNorm.contains(targetNorm)) {
                    scrapedCoverCache[cacheKey] = url
                    return@withContext url
                }
            }
        }

        // 3. 豆瓣读书搜索刮削（按结果块校验书名匹配）
        runCatching {
            val html = httpGet("https://www.douban.com/search?cat=1001&q=$encodedTitle", "")
            val blocks = html.split(Regex("<div\\s+class=[\"']result[\"']", RegexOption.IGNORE_CASE))
            for (blk in blocks.drop(1)) {
                val blkNorm = norm(stripHtml(blk))
                if (blkNorm.contains(targetNorm) && (authorNorm.isBlank() || blkNorm.contains(authorNorm))) {
                    val img = Regex("https?://img\\d+\\.doubanio\\.com/view/subject/[sml]/public/[^\"'\\s]+", RegexOption.IGNORE_CASE)
                        .find(blk)?.value
                    if (!img.isNullOrBlank()) {
                        scrapedCoverCache[cacheKey] = img
                        return@withContext img
                    }
                }
            }
        }

        // 4. 必应图片兜底刮削（带上作者名，并校验标题相关性）
        runCatching {
            val kw = if (cleanAuthor.isNotBlank()) "《$cleanTitle》 $cleanAuthor 小说封面" else "《$cleanTitle》 小说封面"
            val q = runCatching { URLEncoder.encode(kw, "UTF-8") }.getOrElse { encodedTitle }
            val html = httpGet("https://cn.bing.com/images/search?q=$q&first=1", "")
            val itemRegex = Regex("murl&quot;:&quot;(https?://[^&]+)&quot;[\\s\\S]{0,600}?t&quot;:&quot;([^&]*)&quot;", RegexOption.IGNORE_CASE)
            var matchedMurl: String? = null
            for (m in itemRegex.findAll(html)) {
                val murl = m.groupValues[1].replace("&amp;", "&")
                val itemTitle = norm(m.groupValues[2])
                if (targetNorm.length >= 2 && itemTitle.contains(targetNorm)) {
                    if (authorNorm.isBlank() || itemTitle.contains(authorNorm)) {
                        scrapedCoverCache[cacheKey] = murl
                        return@withContext murl
                    }
                    if (matchedMurl == null) matchedMurl = murl
                }
            }
            if (!matchedMurl.isNullOrBlank()) {
                scrapedCoverCache[cacheKey] = matchedMurl
                return@withContext matchedMurl
            }
        }

        ""
    }

    suspend fun fetchBookIntroMeta(bookUrl: String): Pair<String, String> = withContext(Dispatchers.IO) {
        runCatching {
            val (cleanUrl, _) = splitUrlAndOptions(bookUrl)
            if (!cleanUrl.startsWith("http")) return@runCatching "" to ""
            val html = httpGet(cleanUrl, "")
            val title = extractMetaContent(html, "og:novel:book_name")
                .ifBlank { extractMetaContent(html, "og:title") }
                .ifBlank { extractFirstTagText(html, "h1") }
                .trim()
            val rawImg = extractMetaContent(html, "og:image")
                .ifBlank {
                    Regex("""<div[^>]+(?:id=["']fmimg["']|class=["'][^"']*book-img[^"']*["'])[^>]*>[\s\S]*?<img[^>]+(?:data-original|data-src|src)=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                        .find(html)?.groupValues?.getOrNull(1).orEmpty()
                }
            val cover = resolveUrl(cleanUrl, rawImg)
            title to (if (cover.startsWith("http")) cover else "")
        }.getOrElse { "" to "" }
    }

    suspend fun fetchCoverFallback(source: LegadoBookSource?, bookUrl: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val (cleanUrl, _) = splitUrlAndOptions(bookUrl)
            if (!cleanUrl.startsWith("http")) return@runCatching ""
            val html = httpGet(cleanUrl, source?.header.orEmpty())
            val raw = if (source != null && source.ruleBookInfo.coverUrl.isNotBlank()) {
                evaluateRuleText(html, source.ruleBookInfo.coverUrl)
            } else ""
            val resolved = resolveUrl(cleanUrl, raw.ifBlank { extractMetaContent(html, "og:image") })
            if (resolved.startsWith("http")) resolved else ""
        }.getOrElse { "" }
    }

    suspend fun fetchTocFallback(tocUrl: String): List<LegadoTocChapter> = withContext(Dispatchers.IO) {
        runCatching {
            val html = httpGet(tocUrl, "")
            val links = Regex("<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .findAll(html)
            val chapters = ArrayList<LegadoTocChapter>()
            val seen = HashSet<String>()
            for (m in links) {
                val rawHref = m.groupValues[1].trim()
                val title = stripHtml(m.groupValues[2]).trim()
                if (title.isBlank() || title.length > 60) continue
                if (rawHref.startsWith("javascript:", ignoreCase = true) || rawHref == "#") continue
                val url = resolveUrl(tocUrl, rawHref)
                if (url.startsWith("http") && seen.add(url)) {
                    chapters.add(LegadoTocChapter(title = title, url = url))
                }
            }
            chapters.filter { it.title.contains("章") || it.title.contains("节") || chapters.size <= 30 }
                .ifEmpty { chapters }
        }.getOrElse { emptyList() }
    }

    private fun fetchIxdzs8Toc(bookUrl: String, pageHtml: String, headersJson: String): List<LegadoTocChapter> {
        val bid = Regex("""/read/(\d+)""").find(bookUrl)?.groupValues?.getOrNull(1) ?: return emptyList()
        val chapters = ArrayList<LegadoTocChapter>()
        runCatching {
            val clistHeaders = "{\"X-Requested-With\":\"XMLHttpRequest\",\"Content-Type\":\"application/x-www-form-urlencoded\"}"
            val body = httpPost("https://ixdzs8.com/novel/clist/", "bid=$bid", clistHeaders)
            val data = JSONObject(body).optJSONArray("data")
            if (data != null) {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    if (item.optString("ctype") == "1") continue
                    val title = item.optString("title").trim()
                    val order = item.optString("ordernum").trim()
                    if (title.isNotBlank() && order.isNotBlank()) {
                        chapters.add(LegadoTocChapter(title = title, url = "https://ixdzs8.com/read/$bid/p$order.html"))
                    }
                }
            }
        }
        if (chapters.isNotEmpty()) return chapters

        val seen = HashSet<Int>()
        val found = ArrayList<Pair<Int, LegadoTocChapter>>()
        val reg = Regex("""<a[^>]*href=["']/read/\d+/p(\d+)\.html["'][^>]*>([^<]*)</a>""", RegexOption.IGNORE_CASE)
        for (m in reg.findAll(pageHtml)) {
            val num = m.groupValues[1].toIntOrNull() ?: continue
            if (!seen.add(num)) continue
            val title = stripHtml(m.groupValues[2]).trim()
            if (title.isNotBlank()) {
                found.add(num to LegadoTocChapter(title = title, url = "https://ixdzs8.com/read/$bid/p$num.html"))
            }
        }
        found.sortBy { it.first }
        return found.map { it.second }
    }

    suspend fun fetchChapter(
        source: LegadoBookSource?,
        chapterUrl: String,
        chapterTitleHint: String,
        prevUrl: String?,
        nextUrl: String?,
        tocUrl: String?
    ): NovelChapterData? = withContext(Dispatchers.IO) {
        runCatching {
            var html = httpGet(chapterUrl, source?.header.orEmpty())
            if (chapterUrl.contains("ixdzs8.com") || source?.bookSourceUrl?.contains("ixdzs8.com") == true) {
                val tokenMatch = Regex("""token\s*=\s*"([^"]+)"""").find(html)
                if (tokenMatch != null) {
                    val token = tokenMatch.groupValues[1]
                    val sep = if (chapterUrl.contains("?")) "&" else "?"
                    val challengeUrl = chapterUrl + sep + "challenge=" + URLEncoder.encode(token, "UTF-8")
                    html = httpGet(challengeUrl, source?.header.orEmpty())
                }
                val sectionMatch = Regex("""<section[^>]*>([\s\S]*?)</section>""", RegexOption.IGNORE_CASE).find(html)
                if (sectionMatch != null) {
                    val paras = htmlToParagraphs(sectionMatch.groupValues[1])
                    if (paras.isNotEmpty()) {
                        return@runCatching NovelChapterData(
                            url = chapterUrl,
                            title = chapterTitleHint.ifBlank { "章节正文" },
                            paragraphs = paras,
                            prevUrl = prevUrl,
                            nextUrl = nextUrl,
                            tocUrl = tocUrl
                        )
                    }
                }
            }
            val contentRule = source?.ruleContent?.content?.trim().orEmpty()
            var paragraphs: List<String> = emptyList()
            if (contentRule.isNotBlank()) {
                val rawContent = evaluateRuleHtmlOrText(html, contentRule)
                if (rawContent.isNotBlank()) {
                    paragraphs = htmlToParagraphs(rawContent)
                }
            }
            if (paragraphs.size < 2) {
                val fallback = NovelReaderManager.fetchChapter(chapterUrl)
                if (fallback != null && fallback.paragraphs.isNotEmpty()) {
                    return@runCatching fallback.copy(
                        title = chapterTitleHint.ifBlank { fallback.title },
                        prevUrl = prevUrl ?: fallback.prevUrl,
                        nextUrl = nextUrl ?: fallback.nextUrl,
                        tocUrl = tocUrl ?: fallback.tocUrl
                    )
                }
            }
            if (paragraphs.isEmpty()) return@runCatching null
            NovelChapterData(
                url = chapterUrl,
                title = chapterTitleHint.ifBlank { "章节正文" },
                paragraphs = paragraphs,
                prevUrl = prevUrl,
                nextUrl = nextUrl,
                tocUrl = tocUrl
            )
        }.getOrNull()
    }

    private fun splitUrlAndOptions(raw: String): Pair<String, JSONObject?> {
        val m = Regex(",\\s*\\{").find(raw) ?: return raw to null
        val idx = m.range.first
        if (idx <= 0) return raw to null
        val urlPart = raw.substring(0, idx).trim()
        val jsonPart = raw.substring(idx + 1).trim()
        val obj = runCatching { JSONObject(jsonPart) }.getOrNull()
        return urlPart to obj
    }

    private fun resolveUrl(base: String, rel: String): String {
        val r = rel.trim()
        if (r.isBlank()) return ""
        if (r.startsWith("http://") || r.startsWith("https://")) return r
        return runCatching { URI(base).resolve(r).toString() }.getOrElse { r }
    }

    private val ixdzs8Cookies = ConcurrentHashMap<String, String>()

    private fun buildCookieHeader(): String {
        if (ixdzs8Cookies.isEmpty()) return ""
        return ixdzs8Cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun captureCookies(conn: HttpURLConnection) {
        val setCookies = conn.headerFields["Set-Cookie"] ?: conn.headerFields["set-cookie"] ?: return
        for (raw in setCookies) {
            val firstPart = raw.substringBefore(";").trim()
            val eqIdx = firstPart.indexOf('=')
            if (eqIdx > 0) {
                val k = firstPart.substring(0, eqIdx).trim()
                val v = firstPart.substring(eqIdx + 1).trim()
                if (k.isNotEmpty()) ixdzs8Cookies[k] = v
            }
        }
    }

    private fun httpGetIxdzs8(urlStr: String, headersJson: String, defaultCharset: String = "utf-8"): String {
        var html = httpGet(urlStr, headersJson, defaultCharset)
        val tokenMatch = Regex("""token\s*=\s*["']([^"']+)["']""").find(html)
        if (tokenMatch != null) {
            val token = tokenMatch.groupValues[1]
            val sep = if (urlStr.contains("?")) "&" else "?"
            val challengeUrl = urlStr + sep + "challenge=" + URLEncoder.encode(token, "UTF-8")
            html = httpGet(challengeUrl, headersJson, defaultCharset)
        }
        return html
    }

    private fun httpGet(urlStr: String, headersJson: String, defaultCharset: String = "utf-8"): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
            if (urlStr.contains("ixdzs8.com")) {
                val ck = buildCookieHeader()
                if (ck.isNotBlank()) setRequestProperty("Cookie", ck)
                setRequestProperty("Referer", "https://ixdzs8.com/")
            }
            applyHeaders(this, headersJson)
        }
        return readResponse(conn, defaultCharset)
    }

    private fun httpPost(urlStr: String, body: String, headersJson: String, defaultCharset: String = "utf-8"): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=$defaultCharset")
            if (urlStr.contains("ixdzs8.com")) {
                val ck = buildCookieHeader()
                if (ck.isNotBlank()) setRequestProperty("Cookie", ck)
                setRequestProperty("Referer", "https://ixdzs8.com/")
            }
            applyHeaders(this, headersJson)
        }
        conn.outputStream.use { it.write(body.toByteArray(Charset.forName(defaultCharset))) }
        return readResponse(conn, defaultCharset)
    }

    private fun applyHeaders(conn: HttpURLConnection, headersJson: String) {
        if (headersJson.isBlank()) return
        runCatching {
            val obj = JSONObject(headersJson)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                conn.setRequestProperty(k, obj.optString(k, ""))
            }
        }
    }

    private fun readResponse(conn: HttpURLConnection, defaultCharset: String): String {
        return try {
            captureCookies(conn)
            val bytes = conn.inputStream.use { it.readBytes() }
            val ct = conn.contentType.orEmpty()
            val charset = when {
                ct.contains("gbk", ignoreCase = true) || ct.contains("gb2312", ignoreCase = true) -> Charset.forName("GBK")
                defaultCharset.equals("gbk", ignoreCase = true) -> Charset.forName("GBK")
                else -> Charsets.UTF_8
            }
            val text = String(bytes, charset)
            if (charset == Charsets.UTF_8 && text.contains("charset=gb", ignoreCase = true)) {
                String(bytes, Charset.forName("GBK"))
            } else {
                text
            }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    // Lightweight Legado CSS/rule evaluator
    private fun selectHtmlBlocks(html: String, rule: String): List<String> {
        val orBranches = rule.split("||").map { it.trim() }.filter { it.isNotBlank() }
        for (branch in orBranches) {
            val res = selectSingleRuleBranch(html, branch)
            if (res.isNotEmpty()) return res
        }
        return emptyList()
    }

    private fun selectSingleRuleBranch(html: String, rule: String): List<String> {
        var cleanRule = rule
            .replace(Regex("<js>[\\s\\S]*?</js>", RegexOption.IGNORE_CASE), "")
            .substringBefore("@js:")
            .substringBefore("##")
            .trim()
            .trimStart('-', '+')
            .trim()
        if (cleanRule.startsWith("@css:", ignoreCase = true)) {
            cleanRule = cleanRule.substring(5).trim()
        }
        if (cleanRule.startsWith("$.") || cleanRule.startsWith("$[")) {
            return selectJsonBlocks(html, cleanRule)
        }
        cleanRule = cleanRule
            .replace(">", " ")
            .replace(Regex("\\[[^\\]]*\\]"), "")
            .replace(Regex(":(?:nth-child|first-child|last-child|eq|gt|lt)\\([^)]*\\)|:(?:first-child|last-child)", RegexOption.IGNORE_CASE), "")
        val atChain = cleanRule.split("@").map { it.trim() }.filter { it.isNotBlank() }
        val expandedChain = ArrayList<String>()
        for (part in atChain) {
            if (part.lowercase() in listOf("text", "textnodes", "html", "href", "src", "owntext")) {
                expandedChain.add(part)
            } else {
                part.split(Regex("\\s+")).filter { it.isNotBlank() }.forEach { expandedChain.add(it) }
            }
        }
        var current = listOf(html)
        for (step in expandedChain) {
            if (step.lowercase() in listOf("text", "textnodes", "html", "href", "src", "owntext")) break
            val next = ArrayList<String>()
            for (chunk in current) {
                next.addAll(matchSelectorStep(chunk, step))
            }
            current = next
            if (current.isEmpty()) break
        }
        return current
    }

    private fun selectJsonBlocks(raw: String, jsonPath: String): List<String> {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return emptyList()
        return runCatching {
            var current: List<Any> = listOf(
                if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed)
            )
            val path = jsonPath.removePrefix("$").trimStart('.')
            val tokens = path.split(".").filter { it.isNotBlank() }
            for (tok in tokens) {
                val key = tok.replace("[*]", "").replace(Regex("\\[\\d+]"), "")
                val next = ArrayList<Any>()
                for (node in current) {
                    val v = when (node) {
                        is JSONObject -> if (key.isNotEmpty()) node.opt(key) else node
                        else -> null
                    }
                    when (v) {
                        is JSONArray -> for (i in 0 until v.length()) { v.opt(i)?.let { next.add(it) } }
                        null -> {}
                        else -> next.add(v)
                    }
                }
                current = next
            }
            current.map { it.toString() }
        }.getOrDefault(emptyList())
    }

    private fun matchSelectorStep(html: String, rawStep: String): List<String> {
        // Handle !0 or !0:1 exclusion suffix
        val exclIdx = rawStep.indexOf("!")
        val step = if (exclIdx > 0) rawStep.substring(0, exclIdx).trim() else rawStep.trim()
        val excludeSet = if (exclIdx > 0) {
            rawStep.substring(exclIdx + 1).split(":").mapNotNull { it.trim().toIntOrNull() }.toSet()
        } else emptySet()

        val idxSplit = step.split(".")
        val basePart: String
        val indexFilter: Int?
        if (idxSplit.size >= 2 && idxSplit.last().toIntOrNull() != null && !step.startsWith(".")) {
            indexFilter = idxSplit.last().toIntOrNull()
            basePart = idxSplit.dropLast(1).joinToString(".")
        } else {
            indexFilter = null
            basePart = step
        }

        val matches = when {
            basePart.startsWith("class.") -> {
                val cls = Regex.escape(basePart.removePrefix("class.").trim())
                findElementsByAttr(html, "class", cls)
            }
            basePart.startsWith("id.") -> {
                val id = Regex.escape(basePart.removePrefix("id.").trim())
                findElementsByAttr(html, "id", id)
            }
            basePart.startsWith("tag.") -> {
                val tag = Regex.escape(basePart.removePrefix("tag.").trim())
                findElementsByTag(html, tag)
            }
            basePart.startsWith(".") -> {
                val cls = Regex.escape(basePart.removePrefix(".").trim())
                findElementsByAttr(html, "class", cls)
            }
            basePart.startsWith("#") -> {
                val id = Regex.escape(basePart.removePrefix("#").trim())
                findElementsByAttr(html, "id", id)
            }
            basePart.contains(".") && !basePart.startsWith(".") -> {
                val dotIdx = basePart.indexOf(".")
                val tag = Regex.escape(basePart.substring(0, dotIdx))
                val cls = Regex.escape(basePart.substring(dotIdx + 1))
                val pat = Regex(
                    "<($tag)\\b[^>]*\\bclass=[\"'][^\"']*\\b$cls\\b[^\"']*[\"'][^>]*>",
                    RegexOption.IGNORE_CASE
                )
                extractMatchedBlocks(html, pat)
            }
            basePart.contains("#") && !basePart.startsWith("#") -> {
                val hashIdx = basePart.indexOf("#")
                val tag = Regex.escape(basePart.substring(0, hashIdx))
                val id = Regex.escape(basePart.substring(hashIdx + 1))
                val pat = Regex(
                    "<($tag)\\b[^>]*\\bid=[\"'][^\"']*\\b$id\\b[^\"']*[\"'][^>]*>",
                    RegexOption.IGNORE_CASE
                )
                extractMatchedBlocks(html, pat)
            }
            else -> findElementsByTag(html, Regex.escape(basePart))
        }
        val filtered = if (excludeSet.isEmpty()) matches else matches.filterIndexed { i, _ -> i !in excludeSet }
        if (indexFilter != null) {
            val resolvedIdx = if (indexFilter < 0) filtered.size + indexFilter else indexFilter
            if (resolvedIdx in filtered.indices) return listOf(filtered[resolvedIdx])
        }
        return filtered
    }

    private fun findElementsByAttr(html: String, attr: String, valueRegex: String): List<String> {
        val pattern = Regex(
            "<([a-zA-Z0-9]+)\\b[^>]*\\b$attr=[\"'][^\"']*\\b$valueRegex\\b[^\"']*[\"'][^>]*>",
            RegexOption.IGNORE_CASE
        )
        return extractMatchedBlocks(html, pattern)
    }

    private fun findElementsByTag(html: String, tagRegex: String): List<String> {
        val pattern = Regex("<($tagRegex)\\b[^>]*>", RegexOption.IGNORE_CASE)
        return extractMatchedBlocks(html, pattern)
    }

    private fun extractMatchedBlocks(html: String, openPattern: Regex): List<String> {
        val out = ArrayList<String>()
        var searchFrom = 0
        while (searchFrom < html.length && out.size < 5000) {
            val m = openPattern.find(html, searchFrom) ?: break
            val tag = m.groupValues[1]
            val start = m.range.first
            val contentStart = m.range.last + 1
            if (m.value.endsWith("/>")) {
                out.add(m.value)
                searchFrom = contentStart
                continue
            }
            val openTag = Regex("<$tag\\b[^>]*>", RegexOption.IGNORE_CASE)
            val closeTag = Regex("</$tag\\s*>", RegexOption.IGNORE_CASE)
            var depth = 1
            var pos = contentStart
            while (depth > 0 && pos < html.length) {
                val nextOpen = openTag.find(html, pos)
                val nextClose = closeTag.find(html, pos) ?: break
                if (nextOpen != null && nextOpen.range.first < nextClose.range.first) {
                    depth++
                    pos = nextOpen.range.last + 1
                } else {
                    depth--
                    pos = nextClose.range.last + 1
                }
            }
            out.add(html.substring(start, pos.coerceAtMost(html.length)))
            searchFrom = pos.coerceAtLeast(contentStart)
        }
        return out
    }

    private fun evaluateRuleText(html: String, rule: String): String {
        val branches = rule.split("||").map { it.trim() }.filter { it.isNotBlank() }
        for (branch in branches) {
            val res = evaluateSingleRuleText(html, branch)
            if (res.isNotBlank()) return res
        }
        return ""
    }

    private fun evaluateSingleRuleText(html: String, rule: String): String {
        val r = rule.trim()
        if (r.isBlank()) return ""
        val regexParts = r.split("##")
        var selectorPart = regexParts[0].trim()
        if (selectorPart.startsWith("@css:", ignoreCase = true)) {
            selectorPart = selectorPart.substring(5).trim()
        }
        if (selectorPart.startsWith("$.")) {
            val jsonVal = selectJsonBlocks(html, selectorPart).firstOrNull().orEmpty()
            return if (regexParts.size >= 2) {
                runCatching { jsonVal.replace(Regex(regexParts[1]), regexParts.getOrElse(2) { "" }) }.getOrDefault(jsonVal)
            } else jsonVal
        }
        val steps = selectorPart.split("@").map { it.trim() }.filter { it.isNotBlank() }
        val attrOrMode = steps.lastOrNull()?.lowercase().orEmpty()
        val blocks = if (steps.size <= 1 && attrOrMode in listOf("text", "textnodes", "html", "href", "src", "owntext")) {
            listOf(html)
        } else {
            selectHtmlBlocks(html, selectorPart)
        }
        val first = blocks.firstOrNull() ?: return ""
        var value = when (attrOrMode) {
            "href" -> extractAttr(first, "href")
            "src" -> extractAttr(first, "data-original")
                .ifBlank { extractAttr(first, "data-src") }
                .ifBlank { extractAttr(first, "src") }
            "html" -> first
            else -> stripHtml(first)
        }
        if (regexParts.size >= 2) {
            val pat = regexParts[1]
            val rep = if (regexParts.size >= 3) regexParts[2] else ""
            runCatching { value = value.replace(Regex(pat), rep) }
        }
        return value.trim()
    }

    private fun evaluateRuleHtmlOrText(html: String, rule: String): String {
        val branches = rule.split("||").map { it.trim() }.filter { it.isNotBlank() }
        for (branch in branches) {
            val regexParts = branch.split("##")
            val selectorPart = regexParts[0].trim()
            val blocks = selectHtmlBlocks(html, selectorPart)
            if (blocks.isNotEmpty()) {
                var text = blocks.joinToString("\n")
                if (regexParts.size >= 2) {
                    val pat = regexParts[1]
                    val rep = if (regexParts.size >= 3) regexParts[2] else ""
                    runCatching { text = text.replace(Regex(pat), rep) }
                }
                if (text.isNotBlank()) return text
            }
        }
        return ""
    }

    private fun extractAttr(html: String, attr: String): String {
        val m = Regex("\\b$attr=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(html)
        return m?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun extractFirstTagText(html: String, tag: String): String {
        val m = Regex("<$tag\\b[^>]*>(.*?)</$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)
        return m?.groupValues?.getOrNull(1)?.let { stripHtml(it) }.orEmpty()
    }

    private fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(p|div|li|h[1-6])>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace(Regex("[ \\t]+"), " ")
            .trim()
    }

    private fun htmlToParagraphs(rawHtml: String): List<String> {
        return stripHtml(rawHtml)
            .lines()
            .map { it.trim() }
            .filter { it.length >= 2 }
    }
}
