package com.jaben.tools.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset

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
    val chapterUrl: String = ""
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

object LegadoBookSourceManager {
    private const val PREFS_NAME = "jools_legado_reader"
    private const val KEY_SUBSCRIPTION_URL = "subscription_url"
    private const val KEY_LAST_SYNC = "last_sync_at"
    private const val SOURCES_FILE = "legado_book_sources.json"

    const val DEFAULT_SUBSCRIPTION_URL = "https://cdn.jsdmirror.com/gh/XIU2/Yuedu/shuyuan"
    private val FALLBACK_SUBSCRIPTION_URLS = listOf(
        "https://cdn.jsdmirror.com/gh/XIU2/Yuedu/shuyuan",
        "https://jsd.onmicrosoft.cn/gh/XIU2/Yuedu/shuyuan",
        "https://ghfast.top/https://raw.githubusercontent.com/XIU2/Yuedu/master/shuyuan",
        "https://raw.githubusercontent.com/XIU2/Yuedu/master/shuyuan"
    )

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

    fun loadSources(context: Context): List<LegadoBookSource> {
        return runCatching {
            val file = File(context.applicationContext.filesDir, SOURCES_FILE)
            if (!file.exists()) return emptyList()
            val raw = file.readText()
            parseSourcesJson(raw)
        }.getOrElse { emptyList() }
    }

    fun saveSources(context: Context, sources: List<LegadoBookSource>) {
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
            val name = o.optString("bookSourceName", "").trim()
            val url = o.optString("bookSourceUrl", "").trim()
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
                        chapterUrl = rt?.optString("chapterUrl", "").orEmpty()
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
        val candidates = if (target == DEFAULT_SUBSCRIPTION_URL) {
            FALLBACK_SUBSCRIPTION_URLS
        } else {
            listOf(target)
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

    fun importSourcesFromText(context: Context, jsonText: String): Result<List<LegadoBookSource>> {
        return runCatching {
            val parsed = parseSourcesJson(jsonText)
            require(parsed.isNotEmpty()) { "未解析到有效书源 JSON" }
            saveSources(context, parsed)
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply()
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

    suspend fun searchAllEnabled(
        sources: List<LegadoBookSource>,
        keyword: String,
        maxSources: Int = 10
    ): List<LegadoSearchBook> = withContext(Dispatchers.IO) {
        val q = keyword.trim()
        if (q.isBlank()) return@withContext emptyList()
        val enabled = sources.filter { it.enabled && it.searchUrl.isNotBlank() }.take(maxSources)
        coroutineScope {
            enabled.map { src ->
                async {
                    runCatching { searchSingleSource(src, q) }.getOrElse { emptyList() }
                }
            }.awaitAll().flatten()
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
            } else {
                httpGet(resolvedUrl, source.header, charsetName)
            }
            parseBookList(html, source, resolvedUrl)
        }

    suspend fun fetchExploreBooks(
        source: LegadoBookSource,
        categoryUrl: String
    ): List<LegadoSearchBook> = withContext(Dispatchers.IO) {
        val (rawUrlPart, optJson) = splitUrlAndOptions(categoryUrl)
        val charsetName = optJson?.optString("charset", "utf-8")?.ifBlank { "utf-8" } ?: "utf-8"
        val resolved = resolveUrl(source.bookSourceUrl, rawUrlPart.replace("{{page}}", "1"))
        val html = httpGet(resolved, source.header, charsetName)
        parseBookList(html, source, resolved)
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
            val cover = resolveUrl(baseUrl, evaluateRuleText(block, source.ruleSearch.coverUrl))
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

    suspend fun fetchToc(
        source: LegadoBookSource,
        bookUrl: String
    ): List<LegadoTocChapter> = withContext(Dispatchers.IO) {
        var tocPageHtml = httpGet(bookUrl, source.header)
        var tocBaseUrl = bookUrl
        val infoTocRule = source.ruleBookInfo.tocUrl.trim()
        if (infoTocRule.isNotBlank()) {
            val nextTocUrl = evaluateRuleText(tocPageHtml, infoTocRule)
            if (nextTocUrl.isNotBlank()) {
                val resolvedToc = resolveUrl(bookUrl, nextTocUrl)
                if (resolvedToc != bookUrl) {
                    tocBaseUrl = resolvedToc
                    tocPageHtml = httpGet(resolvedToc, source.header)
                }
            }
        }
        val listRule = source.ruleToc.chapterList.trim()
        val items = if (listRule.isNotBlank()) {
            selectHtmlBlocks(tocPageHtml, listRule)
        } else {
            Regex("<a\\b[^>]*href=[\"'][^\"']+[\"'][^>]*>.*?</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .findAll(tocPageHtml).map { it.value }.toList()
        }
        val chapters = ArrayList<LegadoTocChapter>(items.size)
        val seen = HashSet<String>()
        for (item in items) {
            val title = evaluateRuleText(item, source.ruleToc.chapterName).ifBlank { stripHtml(item) }
            val rawHref = evaluateRuleText(item, source.ruleToc.chapterUrl).ifBlank { extractAttr(item, "href") }
            val url = resolveUrl(tocBaseUrl, rawHref)
            if (title.isNotBlank() && url.startsWith("http") && seen.add(url)) {
                chapters.add(LegadoTocChapter(title = title, url = url))
            }
        }
        chapters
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
            val html = httpGet(chapterUrl, source?.header.orEmpty())
            val contentRule = source?.ruleContent?.content?.trim().orEmpty()
            var paragraphs: List<String> = emptyList()
            if (contentRule.isNotBlank()) {
                val rawContent = evaluateRuleHtmlOrText(html, contentRule)
                if (rawContent.isNotBlank()) {
                    paragraphs = htmlToParagraphs(rawContent)
                }
            }
            if (paragraphs.size < 2) {
                val fallback = NovelReaderManager.fetchChapterFromUrl(chapterUrl)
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
        val idx = raw.indexOf(",{")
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

    private fun httpGet(urlStr: String, headersJson: String, defaultCharset: String = "utf-8"): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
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
        val cleanRule = rule.substringBefore("##").trim()
        val chain = cleanRule.split("@").map { it.trim() }.filter { it.isNotBlank() }
        var current = listOf(html)
        for (step in chain) {
            if (step in listOf("text", "textNodes", "html", "href", "src", "ownText")) break
            val next = ArrayList<String>()
            for (chunk in current) {
                next.addAll(matchSelectorStep(chunk, step))
            }
            current = next
            if (current.isEmpty()) break
        }
        return current
    }

    private fun matchSelectorStep(html: String, step: String): List<String> {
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
            else -> findElementsByTag(html, Regex.escape(basePart))
        }
        return if (indexFilter != null && indexFilter in matches.indices) {
            listOf(matches[indexFilter])
        } else {
            matches
        }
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
        while (searchFrom < html.length && out.size < 80) {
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
        val r = rule.trim()
        if (r.isBlank()) return ""
        val regexParts = r.split("##")
        val selectorPart = regexParts[0].trim()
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
            "src" -> extractAttr(first, "src")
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
        val r = rule.trim()
        if (r.isBlank()) return ""
        val selectorPart = r.substringBefore("##").trim()
        val blocks = selectHtmlBlocks(html, selectorPart)
        return blocks.joinToString("\n")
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
