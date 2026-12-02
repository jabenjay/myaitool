package com.jaben.tools.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.Charset
import java.security.MessageDigest

enum class NovelPageTurnMode(val label: String) {
    SIMULATION("模拟翻页"),
    VERTICAL("上滑阅读"),
    HORIZONTAL("左滑阅读")
}

enum class NovelReaderTheme(
    val label: String,
    val bgColor: Long,
    val textColor: Long,
    val secondaryTextColor: Long
) {
    PARCHMENT("羊皮纸", 0xFFF5EED8, 0xFF2B241A, 0xFF6B5D4D),
    GREEN("护眼绿", 0xFFCDE8D0, 0xFF1E3322, 0xFF4F6B54),
    LIGHT("极简白", 0xFFFAFAFA, 0xFF1F1F1F, 0xFF666666),
    DARK("夜间", 0xFF141619, 0xFFD0D5DD, 0xFF8892A0)
}

data class NovelChapterData(
    val url: String,
    val title: String,
    val paragraphs: List<String>,
    val prevUrl: String? = null,
    val nextUrl: String? = null,
    val tocUrl: String? = null
)

data class NovelBookEntry(
    val id: String,
    val bookTitle: String,
    val sourceHost: String,
    val tocUrl: String?,
    val currentChapterUrl: String,
    val currentChapterTitle: String,
    val isFavorite: Boolean,
    val cachedChapters: List<NovelChapterData>,
    val updatedAt: Long,
    val coverUrl: String = "",
    val sourceUrl: String = ""
)

object NovelReaderManager {
    private const val PREFS_NAME = "jools_novel_reader"
    private const val KEY_FONT_SIZE = "font_size_sp"
    private const val KEY_THEME = "reader_theme"
    private const val KEY_TURN_MODE = "page_turn_mode"
    private const val KEY_FOLLOW_SYSTEM = "follow_system_theme"
    private const val BOOKSHELF_FILE = "novel_bookshelf.json"

    const val EXTRACT_NOVEL_JS: String = """
        (function() {
            try {
                var videoEls = document.querySelectorAll('video, iframe[src*="player"], iframe[src*="youtube"], iframe[src*="bilibili"]');
                var hasLargeVideo = false;
                for (var i = 0; i < videoEls.length; i++) {
                    var r = videoEls[i].getBoundingClientRect();
                    if (r.width >= 200 && r.height >= 140) { hasLargeVideo = true; break; }
                }

                function cleanText(raw) {
                    if (!raw) return '';
                    return raw.replace(/\u00a0/g, ' ').replace(/[ \t]+/g, ' ').trim();
                }

                var adNoise = /(天才一秒记住|笔趣阁|请记住本书域名|手机用户请浏览|最新章节|顶点小说|恋上你看书|无弹窗|记住网址|本章未完|点击下一页继续阅读|请收藏本站|推荐阅读：)/;

                function extractParagraphs(el) {
                    if (!el) return [];
                    var clone = el.cloneNode(true);
                    clone.querySelectorAll('script, style, ins, iframe, button, input, .ad, .ads, .advert, [class*="advert"], [id*="ad"]').forEach(function(n) { n.remove(); });
                    var html = clone.innerHTML
                        .replace(/<br\s*\/?>/gi, '\n')
                        .replace(/<\/p>/gi, '\n')
                        .replace(/<\/div>/gi, '\n')
                        .replace(/<[^>]+>/g, '');
                    var txt = document.createElement('textarea');
                    txt.innerHTML = html;
                    var lines = txt.value.split(/\n+/).map(cleanText).filter(function(line) {
                        return line.length >= 2 && !adNoise.test(line);
                    });
                    return lines;
                }

                var selectors = ['#content', '#chaptercontent', '.read-content', '#BookText', '.chapter-content', '#nr1', '.nr_nr', '.txt', '.content', 'article', '.article-content', '#article'];
                var bestEl = null;
                var bestParas = [];
                var bestLen = 0;

                for (var s = 0; s < selectors.length; s++) {
                    var cand = document.querySelector(selectors[s]);
                    if (cand) {
                        var paras = extractParagraphs(cand);
                        var total = paras.join('').length;
                        if (total > bestLen) {
                            bestLen = total;
                            bestEl = cand;
                            bestParas = paras;
                        }
                    }
                }

                if (bestLen < 120) {
                    var blocks = document.querySelectorAll('div, section, main, article');
                    for (var b = 0; b < blocks.length; b++) {
                        var el = blocks[b];
                        var cls = ((el.className || '') + ' ' + (el.id || '')).toLowerCase();
                        if (/(nav|header|footer|menu|sidebar|comment|toolbar)/.test(cls)) continue;
                        var pCount = el.querySelectorAll('p').length;
                        var brCount = el.querySelectorAll('br').length;
                        if (pCount < 2 && brCount < 3) continue;
                        var paras = extractParagraphs(el);
                        var total = paras.join('').length;
                        var linkTextLen = 0;
                        el.querySelectorAll('a').forEach(function(a) { linkTextLen += (a.innerText || '').length; });
                        if (total > bestLen && linkTextLen < total * 0.25) {
                            bestLen = total;
                            bestEl = el;
                            bestParas = paras;
                        }
                    }
                }

                if (bestLen < 100 || (hasLargeVideo && bestLen < 400)) {
                    return JSON.stringify({ isNovel: false });
                }

                var h1 = document.querySelector('h1, .bookname h1, .chapter-title, .title');
                var chapterTitle = cleanText(h1 ? h1.innerText : '') || cleanText(document.title);
                var isChapRe = /^第?\s*[\d零一二三四五六七八九十百千万两]+\s*[章节回话]/;
                var isSiteRe = /(笔趣阁|小说网|免费阅读|最新章节|顶点|文学网|中文网|全本|无弹窗|手机版)/;
                var ogBook = document.querySelector('meta[property="og:novel:book_name"]');
                var bookTitle = cleanText(ogBook ? ogBook.getAttribute('content') : '');
                if (!bookTitle || isChapRe.test(bookTitle)) {
                    var ogTitle = document.querySelector('meta[property="og:title"]');
                    var cand = cleanText(ogTitle ? ogTitle.getAttribute('content') : '');
                    if (cand && !isChapRe.test(cand)) bookTitle = cand; else bookTitle = '';
                }
                if (!bookTitle) {
                    var crumbs = document.querySelectorAll('.breadcrumb a, .path a, .con_top a, .crumbs a, .bookname a');
                    for (var c = crumbs.length - 1; c >= 0; c--) {
                        var ct = cleanText(crumbs[c].innerText);
                        if (ct && ct.length >= 2 && ct.length <= 30 && !/^(首页|主页|书架|目录|返回)/.test(ct) && !isChapRe.test(ct) && !isSiteRe.test(ct)) {
                            bookTitle = ct;
                            break;
                        }
                    }
                }
                if (!bookTitle) {
                    var parts = (document.title || '').split(/[-_|—]/);
                    for (var p = 0; p < parts.length; p++) {
                        var pt = cleanText(parts[p]);
                        if (pt && !isChapRe.test(pt) && !isSiteRe.test(pt)) { bookTitle = pt; break; }
                    }
                }
                if (!bookTitle) bookTitle = chapterTitle;
                if (bookTitle.length > 36) bookTitle = bookTitle.slice(0, 36);

                var prevUrl = null, nextUrl = null, tocUrl = null;
                var links = document.querySelectorAll('a[href]');
                for (var k = 0; k < links.length; k++) {
                    var a = links[k];
                    var t = cleanText(a.innerText);
                    var href = a.href || '';
                    if (!href || href.indexOf('javascript:') === 0 || href === '#') continue;
                    if (!prevUrl && /^(上一章|上一页|上章|prev|previous)$/i.test(t) || (!prevUrl && /(上一章|上一页)/.test(t) && t.length <= 8)) {
                        prevUrl = href;
                    } else if (!nextUrl && /^(下一章|下一页|下章|next)$/i.test(t) || (!nextUrl && /(下一章|下一页)/.test(t) && t.length <= 8)) {
                        nextUrl = href;
                    } else if (!tocUrl && /(目录|章节列表|返回目录)/.test(t) && t.length <= 8) {
                        tocUrl = href;
                    }
                }

                return JSON.stringify({
                    isNovel: true,
                    bookTitle: bookTitle,
                    chapterTitle: chapterTitle,
                    paragraphs: bestParas,
                    prevUrl: prevUrl,
                    nextUrl: nextUrl,
                    tocUrl: tocUrl,
                    currentUrl: location.href
                });
            } catch (e) {
                return JSON.stringify({ isNovel: false, error: String(e) });
            }
        })();
    """

    fun getFontSizeSp(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_FONT_SIZE, 19f).coerceIn(14f, 30f)

    fun setFontSizeSp(context: Context, size: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_FONT_SIZE, size.coerceIn(14f, 30f)).apply()
    }

    fun getTheme(context: Context): NovelReaderTheme {
        val name = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME, NovelReaderTheme.PARCHMENT.name)
        return NovelReaderTheme.entries.firstOrNull { it.name == name } ?: NovelReaderTheme.PARCHMENT
    }

    fun isFollowSystemTheme(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_FOLLOW_SYSTEM, true)

    fun setFollowSystemTheme(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FOLLOW_SYSTEM, enabled).apply()
    }

    fun setTheme(context: Context, theme: NovelReaderTheme) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME, theme.name).apply()
    }

    fun getPageTurnMode(context: Context): NovelPageTurnMode {
        val name = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TURN_MODE, NovelPageTurnMode.SIMULATION.name)
        return NovelPageTurnMode.entries.firstOrNull { it.name == name } ?: NovelPageTurnMode.SIMULATION
    }

    fun setPageTurnMode(context: Context, mode: NovelPageTurnMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_TURN_MODE, mode.name).apply()
    }

    fun parseExtractedJson(raw: String?): NovelChapterData? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return runCatching {
            val cleaned = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONObject("{\"v\":$raw}").getString("v")
            } else raw
            val obj = JSONObject(cleaned)
            if (!obj.optBoolean("isNovel", false)) return null
            val arr = obj.optJSONArray("paragraphs") ?: return null
            val paras = buildList {
                for (i in 0 until arr.length()) {
                    val p = arr.optString(i).trim()
                    if (p.isNotEmpty()) add(p)
                }
            }
            if (paras.isEmpty()) return null
            NovelChapterData(
                url = obj.optString("currentUrl"),
                title = obj.optString("chapterTitle").ifBlank { "正文" },
                paragraphs = paras,
                prevUrl = obj.optString("prevUrl").takeIf { it.isNotBlank() && it != "null" },
                nextUrl = obj.optString("nextUrl").takeIf { it.isNotBlank() && it != "null" },
                tocUrl = obj.optString("tocUrl").takeIf { it.isNotBlank() && it != "null" }
            )
        }.getOrNull()
    }

    fun parseBookTitleFromJson(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return "未命名小说"
        return runCatching {
            val cleaned = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONObject("{\"v\":$raw}").getString("v")
            } else raw
            JSONObject(cleaned).optString("bookTitle").ifBlank { "未命名小说" }
        }.getOrDefault("未命名小说")
    }

    fun makeBookId(bookTitle: String, url: String): String {
        val host = runCatching { URI(url).host ?: "" }.getOrDefault("")
        val key = "${bookTitle.trim()}|$host"
        val bytes = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    fun getBookshelf(context: Context): List<NovelBookEntry> {
        val file = File(context.filesDir, BOOKSHELF_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val chArr = o.optJSONArray("cachedChapters") ?: JSONArray()
                    val chapters = buildList {
                        for (j in 0 until chArr.length()) {
                            val c = chArr.getJSONObject(j)
                            val pArr = c.optJSONArray("paragraphs") ?: JSONArray()
                            val paras = buildList {
                                for (k in 0 until pArr.length()) add(pArr.getString(k))
                            }
                            add(
                                NovelChapterData(
                                    url = c.optString("url"),
                                    title = c.optString("title"),
                                    paragraphs = paras,
                                    prevUrl = c.optString("prevUrl").takeIf { it.isNotBlank() && it != "null" },
                                    nextUrl = c.optString("nextUrl").takeIf { it.isNotBlank() && it != "null" },
                                    tocUrl = c.optString("tocUrl").takeIf { it.isNotBlank() && it != "null" }
                                )
                            )
                        }
                    }
                    add(
                        NovelBookEntry(
                            id = o.optString("id"),
                            bookTitle = o.optString("bookTitle"),
                            sourceHost = o.optString("sourceHost"),
                            tocUrl = o.optString("tocUrl").takeIf { it.isNotBlank() && it != "null" },
                            currentChapterUrl = o.optString("currentChapterUrl"),
                            currentChapterTitle = o.optString("currentChapterTitle"),
                            isFavorite = o.optBoolean("isFavorite", false),
                            cachedChapters = chapters,
                            updatedAt = o.optLong("updatedAt", 0L),
                            coverUrl = o.optString("coverUrl", ""),
                            sourceUrl = o.optString("sourceUrl", "")
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    private fun saveBookshelf(context: Context, list: List<NovelBookEntry>) {
        val arr = JSONArray()
        list.forEach { b ->
            val o = JSONObject()
            o.put("id", b.id)
            o.put("bookTitle", b.bookTitle)
            o.put("sourceHost", b.sourceHost)
            o.put("tocUrl", b.tocUrl ?: "")
            o.put("currentChapterUrl", b.currentChapterUrl)
            o.put("currentChapterTitle", b.currentChapterTitle)
            o.put("isFavorite", b.isFavorite)
            o.put("updatedAt", b.updatedAt)
            o.put("coverUrl", b.coverUrl)
            o.put("sourceUrl", b.sourceUrl)
            val chArr = JSONArray()
            b.cachedChapters.forEach { c ->
                val co = JSONObject()
                co.put("url", c.url)
                co.put("title", c.title)
                co.put("prevUrl", c.prevUrl ?: "")
                co.put("nextUrl", c.nextUrl ?: "")
                co.put("tocUrl", c.tocUrl ?: "")
                val pArr = JSONArray()
                c.paragraphs.forEach { pArr.put(it) }
                co.put("paragraphs", pArr)
                chArr.put(co)
            }
            o.put("cachedChapters", chArr)
            arr.put(o)
        }
        File(context.filesDir, BOOKSHELF_FILE).writeText(arr.toString(), Charsets.UTF_8)
    }

    fun isFavorite(context: Context, bookId: String): Boolean =
        getBookshelf(context).firstOrNull { it.id == bookId }?.isFavorite == true

    fun toggleFavorite(
        context: Context,
        bookTitle: String,
        chapter: NovelChapterData,
        coverUrl: String = "",
        sourceUrl: String = ""
    ): Boolean {
        val id = makeBookId(bookTitle, chapter.url)
        val host = runCatching { URI(chapter.url).host ?: "" }.getOrDefault("")
        val list = getBookshelf(context).toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        val nowFav: Boolean
        if (idx >= 0) {
            val cur = list[idx]
            nowFav = !cur.isFavorite
            if (!nowFav && cur.cachedChapters.isEmpty()) {
                list.removeAt(idx)
            } else {
                list[idx] = cur.copy(
                    isFavorite = nowFav,
                    currentChapterUrl = chapter.url,
                    currentChapterTitle = chapter.title,
                    tocUrl = chapter.tocUrl ?: cur.tocUrl,
                    updatedAt = System.currentTimeMillis(),
                    coverUrl = coverUrl.ifBlank { cur.coverUrl },
                    sourceUrl = sourceUrl.ifBlank { cur.sourceUrl }
                )
            }
        } else {
            nowFav = true
            list.add(
                NovelBookEntry(
                    id = id,
                    bookTitle = bookTitle,
                    sourceHost = host,
                    tocUrl = chapter.tocUrl,
                    currentChapterUrl = chapter.url,
                    currentChapterTitle = chapter.title,
                    isFavorite = true,
                    cachedChapters = if (chapter.paragraphs.isNotEmpty()) listOf(chapter) else emptyList(),
                    updatedAt = System.currentTimeMillis(),
                    coverUrl = coverUrl,
                    sourceUrl = sourceUrl
                )
            )
        }
        saveBookshelf(context, list)
        return nowFav
    }

    fun updateReadingProgress(
        context: Context,
        bookTitle: String,
        chapter: NovelChapterData,
        coverUrl: String = "",
        sourceUrl: String = ""
    ) {
        val id = makeBookId(bookTitle, chapter.url)
        val list = getBookshelf(context).toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val cur = list[idx]
            list[idx] = cur.copy(
                currentChapterUrl = chapter.url,
                currentChapterTitle = chapter.title,
                tocUrl = chapter.tocUrl ?: cur.tocUrl,
                updatedAt = System.currentTimeMillis(),
                coverUrl = coverUrl.ifBlank { cur.coverUrl },
                sourceUrl = sourceUrl.ifBlank { cur.sourceUrl }
            )
            saveBookshelf(context, list)
        }
    }

    fun getCachedChapter(context: Context, url: String): NovelChapterData? {
        return getBookshelf(context)
            .asSequence()
            .flatMap { it.cachedChapters.asSequence() }
            .firstOrNull { it.url == url }
    }

    fun updateBookCover(context: Context, bookId: String, coverUrl: String) {
        if (coverUrl.isBlank()) return
        val list = getBookshelf(context).toMutableList()
        val idx = list.indexOfFirst { it.id == bookId }
        if (idx >= 0 && list[idx].coverUrl != coverUrl) {
            list[idx] = list[idx].copy(coverUrl = coverUrl)
            saveBookshelf(context, list)
        }
    }

    fun updateBookMeta(context: Context, bookId: String, newTitle: String? = null, newCover: String? = null) {
        val list = getBookshelf(context).toMutableList()
        val idx = list.indexOfFirst { it.id == bookId }
        if (idx >= 0) {
            val cur = list[idx]
            val t = newTitle?.trim().takeIf { !it.isNullOrBlank() } ?: cur.bookTitle
            val c = newCover?.trim().takeIf { !it.isNullOrBlank() } ?: cur.coverUrl
            if (t != cur.bookTitle || c != cur.coverUrl) {
                list[idx] = cur.copy(bookTitle = t, coverUrl = c)
                saveBookshelf(context, list)
            }
        }
    }

    fun importLocalBook(
        context: Context,
        title: String,
        rawBytes: ByteArray,
        isEpub: Boolean = false
    ): NovelBookEntry? {
        val cleanTitle = title.trim().ifBlank { "本地书籍" }
        val bookId = makeBookId(cleanTitle, "local://$cleanTitle")
        val chapters = mutableListOf<NovelChapterData>()

        if (isEpub) {
            runCatching {
                val htmlEntries = linkedMapOf<String, String>()
                java.util.zip.ZipInputStream(rawBytes.inputStream()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.lowercase(java.util.Locale.ROOT)
                        if (!entry.isDirectory && (name.endsWith(".html") || name.endsWith(".xhtml") || name.endsWith(".htm"))) {
                            val bytes = zis.readBytes()
                            htmlEntries[entry.name] = bytes.toString(Charsets.UTF_8)
                        }
                        entry = zis.nextEntry
                    }
                }
                val sortedKeys = htmlEntries.keys.sorted()
                sortedKeys.forEachIndexed { idx, key ->
                    val html = htmlEntries[key].orEmpty()
                    val titleMatch = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)
                    val chTitle = titleMatch?.groupValues?.getOrNull(1)
                        ?.replace(Regex("<[^>]+>"), "")?.trim()
                        ?.takeIf { it.isNotBlank() } ?: "第 ${idx + 1} 章"
                    val plain = html
                        .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
                        .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
                        .replace(Regex("<br\\s*/?>|</p>|</div>|</h[1-6]>", RegexOption.IGNORE_CASE), "\n")
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&nbsp;", " ")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&amp;", "&")
                    val paras = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    if (paras.isNotEmpty()) {
                        chapters.add(
                            NovelChapterData(
                                url = "local://$bookId/ch_${chapters.size}",
                                title = chTitle,
                                paragraphs = paras,
                                tocUrl = "local://$bookId/toc"
                            )
                        )
                    }
                }
            }
        }

        if (chapters.isEmpty()) {
            val utf8 = rawBytes.toString(Charsets.UTF_8)
            val badCount = utf8.count { it == '\uFFFD' }
            val text = if (badCount > utf8.length / 40) {
                runCatching { String(rawBytes, Charset.forName("GB18030")) }.getOrDefault(utf8)
            } else utf8

            val lines = text.replace("\r\n", "\n").replace("\r", "\n").lines()
            val chapterRegex = Regex("^\\s*(第[0-9零一二三四五六七八九十百千万两]+[章节回卷集幕篇].*|Chapter\\s+\\d+.*|序章|楔子|尾声|番外.*)$")
            var currentTitle = "正文"
            val currentParas = mutableListOf<String>()
            var currentChars = 0

            fun flushChapter() {
                if (currentParas.isNotEmpty()) {
                    chapters.add(
                        NovelChapterData(
                            url = "local://$bookId/ch_${chapters.size}",
                            title = currentTitle,
                            paragraphs = currentParas.toList(),
                            tocUrl = "local://$bookId/toc"
                        )
                    )
                    currentParas.clear()
                    currentChars = 0
                }
            }

            for (rawLine in lines) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue
                if (line.length <= 48 && chapterRegex.matches(line)) {
                    flushChapter()
                    currentTitle = line
                } else {
                    currentParas.add(line)
                    currentChars += line.length
                    if (currentChars >= 6000) {
                        flushChapter()
                        currentTitle = "第 ${chapters.size + 1} 节"
                    }
                }
            }
            flushChapter()
        }

        if (chapters.isEmpty()) return null
        val linked = chapters.mapIndexed { idx, ch ->
            ch.copy(
                prevUrl = chapters.getOrNull(idx - 1)?.url,
                nextUrl = chapters.getOrNull(idx + 1)?.url
            )
        }
        val first = linked.first()
        val entry = NovelBookEntry(
            id = bookId,
            bookTitle = cleanTitle,
            sourceHost = "本地导入",
            tocUrl = "local://$bookId/toc",
            currentChapterUrl = first.url,
            currentChapterTitle = first.title,
            isFavorite = true,
            cachedChapters = linked,
            updatedAt = System.currentTimeMillis(),
            coverUrl = "",
            sourceUrl = "local://$bookId"
        )
        val current = getBookshelf(context).toMutableList()
        current.removeAll { it.id == entry.id }
        current.add(0, entry)
        saveBookshelf(context, current)
        return entry
    }

    fun deleteBook(context: Context, bookId: String) {
        val list = getBookshelf(context).filterNot { it.id == bookId }
        saveBookshelf(context, list)
    }

    fun updateBookCustomInfo(
        context: Context,
        bookId: String,
        newTitle: String,
        newCoverUrl: String
    ) {
        val cleanTitle = newTitle.trim()
        val cleanCover = newCoverUrl.trim()
        val backupPrefs = context.applicationContext.getSharedPreferences("novel_custom_backup", Context.MODE_PRIVATE)
        val list = getBookshelf(context).map { entry ->
            if (entry.id == bookId) {
                if (!backupPrefs.contains("orig_title_$bookId")) {
                    backupPrefs.edit()
                        .putString("orig_title_$bookId", entry.bookTitle)
                        .putString("orig_cover_$bookId", entry.coverUrl)
                        .apply()
                }
                entry.copy(
                    bookTitle = cleanTitle.ifBlank { entry.bookTitle },
                    coverUrl = cleanCover
                )
            } else entry
        }
        saveBookshelf(context, list)
    }

    fun restoreBookDefaultInfo(context: Context, bookId: String) {
        val backupPrefs = context.applicationContext.getSharedPreferences("novel_custom_backup", Context.MODE_PRIVATE)
        val origTitle = backupPrefs.getString("orig_title_$bookId", null)
        val origCover = backupPrefs.getString("orig_cover_$bookId", null)
        val list = getBookshelf(context).map { entry ->
            if (entry.id == bookId) {
                if (entry.coverUrl.startsWith("file://")) {
                    runCatching { java.io.File(entry.coverUrl.removePrefix("file://")).delete() }
                }
                entry.copy(
                    bookTitle = origTitle?.takeIf { it.isNotBlank() } ?: entry.bookTitle,
                    coverUrl = origCover ?: ""
                )
            } else entry
        }
        backupPrefs.edit()
            .remove("orig_title_$bookId")
            .remove("orig_cover_$bookId")
            .apply()
        saveBookshelf(context, list)
    }

    suspend fun fetchChapter(urlStr: String): NovelChapterData? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 12000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
            }
            val code = conn.responseCode
            if (code !in 200..299) return@runCatching null
            val rawBytes = conn.inputStream.readBytes()
            val ct = conn.contentType ?: ""
            val charsetName = Regex("charset=([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
                .find(ct)?.groupValues?.getOrNull(1)
                ?: Regex("<meta[^>]+charset=[\"']?([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
                    .find(String(rawBytes.take(2048).toByteArray(), Charsets.ISO_8859_1))
                    ?.groupValues?.getOrNull(1)
                ?: "UTF-8"
            val cs = runCatching { Charset.forName(charsetName) }.getOrDefault(Charsets.UTF_8)
            val html = String(rawBytes, cs)
            parseChapterFromHtml(urlStr, html)
        }.getOrNull()
    }

    private fun parseChapterFromHtml(baseUrl: String, html: String): NovelChapterData? {
        val title = Regex("<h1[^>]*>(.*?)</h1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)?.replace(Regex("<[^>]+>"), "")?.trim()
            ?: Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.getOrNull(1)?.trim()
            ?: "正文"

        val contentPatterns = listOf(
            Regex("<div[^>]+id=[\"']?(?:content|chaptercontent|BookText|nr1|article)[\"']?[^>]*>(.*?)</div>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
            Regex("<div[^>]+class=[\"'][^\"']*(?:read-content|chapter-content|nr_nr|content)[^\"']*[\"'][^>]*>(.*?)</div>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
            Regex("<article[^>]*>(.*?)</article>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        )

        var bestBody = ""
        for (pat in contentPatterns) {
            val m = pat.find(html)?.groupValues?.getOrNull(1)
            if (!m.isNullOrBlank() && m.length > bestBody.length) {
                bestBody = m
            }
        }
        if (bestBody.length < 100) return null

        val adNoise = Regex("(天才一秒记住|笔趣阁|请记住本书域名|手机用户请浏览|最新章节|顶点小说|恋上你看书|无弹窗|记住网址|本章未完|点击下一页继续阅读|请收藏本站)")
        val cleanedHtml = bestBody
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</div>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")

        val paras = cleanedHtml.split('\n')
            .map { it.replace(Regex("[ \\t\\r]+"), " ").trim() }
            .filter { it.length >= 2 && !adNoise.containsMatchIn(it) }
        if (paras.isEmpty()) return null

        val baseUri = runCatching { URI(baseUrl) }.getOrNull()
        var prevUrl: String? = null
        var nextUrl: String? = null
        var tocUrl: String? = null

        val linkRegex = Regex("<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for (m in linkRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val text = m.groupValues[2].replace(Regex("<[^>]+>"), "").trim()
            if (href.isEmpty() || href.startsWith("javascript:") || href == "#") continue
            val resolved = runCatching { baseUri?.resolve(href)?.toString() ?: href }.getOrDefault(href)
            if (prevUrl == null && Regex("^(上一章|上一页|上章)$").containsMatchIn(text)) {
                prevUrl = resolved
            } else if (nextUrl == null && Regex("^(下一章|下一页|下章)$").containsMatchIn(text)) {
                nextUrl = resolved
            } else if (tocUrl == null && Regex("(目录|章节列表|返回目录)").containsMatchIn(text) && text.length <= 8) {
                tocUrl = resolved
            }
        }

        return NovelChapterData(
            url = baseUrl,
            title = title,
            paragraphs = paras,
            prevUrl = prevUrl,
            nextUrl = nextUrl,
            tocUrl = tocUrl
        )
    }

    suspend fun cacheChapters(
        context: Context,
        bookTitle: String,
        startChapter: NovelChapterData,
        maxCount: Int,
        onProgress: (Int, Int) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        val id = makeBookId(bookTitle, startChapter.url)
        val host = runCatching { URI(startChapter.url).host ?: "" }.getOrDefault("")
        val existingList = getBookshelf(context).toMutableList()
        val idx = existingList.indexOfFirst { it.id == id }
        val baseEntry = if (idx >= 0) existingList[idx] else NovelBookEntry(
            id = id,
            bookTitle = bookTitle,
            sourceHost = host,
            tocUrl = startChapter.tocUrl,
            currentChapterUrl = startChapter.url,
            currentChapterTitle = startChapter.title,
            isFavorite = false,
            cachedChapters = emptyList(),
            updatedAt = System.currentTimeMillis()
        )
        val cachedMap = LinkedHashMap<String, NovelChapterData>()
        baseEntry.cachedChapters.forEach { cachedMap[it.url] = it }
        cachedMap[startChapter.url] = startChapter

        var fetchedCount = 0
        var cursorUrl = startChapter.nextUrl
        var step = 0
        while (!cursorUrl.isNullOrBlank() && step < maxCount) {
            step++
            onProgress(step, maxCount)
            val cached = cachedMap[cursorUrl]
            val ch = cached ?: fetchChapter(cursorUrl)
            if (ch == null) break
            if (cached == null) {
                cachedMap[ch.url] = ch
                fetchedCount++
            }
            cursorUrl = ch.nextUrl
        }

        val updated = baseEntry.copy(
            cachedChapters = cachedMap.values.toList(),
            updatedAt = System.currentTimeMillis()
        )
        val freshList = getBookshelf(context).toMutableList()
        val freshIdx = freshList.indexOfFirst { it.id == id }
        if (freshIdx >= 0) freshList[freshIdx] = updated else freshList.add(0, updated)
        saveBookshelf(context, freshList)
        fetchedCount
    }
}
