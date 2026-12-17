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
                    clone.querySelectorAll('script, style, ins, iframe, button, input, h1, .muye-reader-title, .chapter-title, .ad, .ads, .advert, [class*="advert"], [id*="ad"]').forEach(function(n) { n.remove(); });
                    var html = clone.innerHTML
                        .replace(/<br\s*\/?>/gi, '\n')
                        .replace(/<\/p>/gi, '\n')
                        .replace(/<\/div>/gi, '\n')
                        .replace(/<\/h[1-6]>/gi, '\n')
                        .replace(/<[^>]+>/g, '');
                    var txt = document.createElement('textarea');
                    txt.innerHTML = html;
                    var lines = txt.value.split(/\n+/).map(cleanText).filter(function(line) {
                        return line.length >= 2 && !adNoise.test(line);
                    });
                    return lines;
                }

                var selectors = ['.muye-reader-content', '#content', '#chaptercontent', '.read-content', '#BookText', '.chapter-content', '#nr1', '.nr_nr', '.txt', '.content', 'article', '.article-content', '#article'];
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
                var inlineToc = [];

                function resolveCandidateUrl(el) {
                    if (!el) return '';
                    var h = el.href || el.getAttribute('data-href') || el.getAttribute('data-url') || '';
                    if (h && h.indexOf('javascript:') !== 0 && h !== '#') {
                        try { return new URL(h, location.href).href; } catch (e) { return h; }
                    }
                    var oc = el.getAttribute('onclick') || '';
                    var m = oc.match(/['"]((?:https?:\/\/|\/)[^'"]+)['"]/);
                    if (m && m[1]) {
                        try { return new URL(m[1], location.href).href; } catch (e) { return m[1]; }
                    }
                    return '';
                }

                var relPrev = document.querySelector('link[rel="prev"], a[rel="prev"]');
                if (relPrev) { var rp = resolveCandidateUrl(relPrev); if (rp) prevUrl = rp; }
                var relNext = document.querySelector('link[rel="next"], a[rel="next"]');
                if (relNext) { var rn = resolveCandidateUrl(relNext); if (rn) nextUrl = rn; }

                var links = document.querySelectorAll('a[href], [data-href], [data-url], [onclick]');
                for (var k = 0; k < links.length; k++) {
                    var a = links[k];
                    var t = cleanText(a.innerText || a.textContent || a.getAttribute('title') || a.getAttribute('aria-label') || '');
                    var idCls = ((a.id || '') + ' ' + (a.className || '')).toLowerCase();
                    var href = resolveCandidateUrl(a);
                    if (!href) continue;
                    if (!prevUrl && (/^(上一章|上一页|上章|上一节|prev|previous|‹|«|<)$/i.test(t) || (/(上一章|上一页|上一节)/.test(t) && t.length <= 16) || (/(prev|pre_page|prev_page)/.test(idCls) && t.length <= 16 && !/下一/.test(t)))) {
                        prevUrl = href;
                    } else if (!nextUrl && (/^(下一章|下一页|下章|下一节|next|›|»|>)$/i.test(t) || (/(下一章|下一页|下一节)/.test(t) && t.length <= 16) || (/(next|next_page)/.test(idCls) && t.length <= 16 && !/上一/.test(t)))) {
                        nextUrl = href;
                    } else if (!tocUrl && (/(^目录$|章节目录|章节列表|返回目录|全部章节|查看目录|回目录|^catalog$|^contents$)/i.test(t) && t.length <= 16 || (/(mulu|catalog|chapterlist)/.test(idCls) && t.length <= 16))) {
                        tocUrl = href;
                    }
                }

                if (!tocUrl) {
                    var bookLinks = document.querySelectorAll('.breadcrumb a[href], .path a[href], .con_top a[href], .crumbs a[href], .bookname a[href], a[href*="/page/"], a[href*="/book/"], a[href*="/info/"]');
                    for (var bi = bookLinks.length - 1; bi >= 0; bi--) {
                        var bh = resolveCandidateUrl(bookLinks[bi]);
                        var bt = cleanText(bookLinks[bi].innerText);
                        if (bh && bh !== location.href && bt && !/^(首页|主页|书架|登录|注册)/.test(bt)) {
                            tocUrl = bh;
                            break;
                        }
                    }
                }

                try {
                    var st = window.__INITIAL_STATE__ || window.__NUXT__ || null;
                    if (st && st.reader) {
                        var rd = st.reader;
                        var cd = rd.chapterData || {};
                        var nid = cd.nextItemId || rd.nextItemId;
                        var pid = cd.preItemId || rd.preItemId;
                        var bid = cd.bookId || rd.bookId;
                        if (!nextUrl && nid && String(nid) !== '0') nextUrl = location.origin + '/reader/' + nid;
                        if (!prevUrl && pid && String(pid) !== '0') prevUrl = location.origin + '/reader/' + pid;
                        if (!tocUrl && bid && String(bid) !== '0') tocUrl = location.origin + '/page/' + bid;
                        var vols = rd.chapterListWithVolume || rd.itemDataList || [];
                        if (Array.isArray(vols)) {
                            for (var vi = 0; vi < vols.length; vi++) {
                                var v = vols[vi];
                                if (Array.isArray(v)) {
                                    for (var ci = 0; ci < v.length; ci++) {
                                        var it = v[ci];
                                        if (it && it.itemId && it.title) {
                                            inlineToc.push({ title: String(it.title), url: location.origin + '/reader/' + it.itemId });
                                        }
                                    }
                                } else if (v && v.itemId && v.title) {
                                    inlineToc.push({ title: String(v.title), url: location.origin + '/reader/' + v.itemId });
                                }
                            }
                        }
                    }
                } catch (e2) {}

                if (inlineToc.length === 0) {
                    var tocDomLinks = document.querySelectorAll('#chapter-list a[href], .chapter-list a[href], #list a[href], .listmain a[href], .catalog-list a[href], .mulu a[href], ul.chapters a[href], .chapter_list a[href]');
                    if (tocDomLinks.length >= 5) {
                        var seenToc = {};
                        for (var ti = 0; ti < tocDomLinks.length && inlineToc.length < 5000; ti++) {
                            var ta = tocDomLinks[ti];
                            var tu = resolveCandidateUrl(ta);
                            var tt = cleanText(ta.innerText || ta.textContent || '');
                            if (tu && tt && tt.length <= 60 && !seenToc[tu]) {
                                seenToc[tu] = true;
                                inlineToc.push({ title: tt, url: tu });
                            }
                        }
                    }
                }

                if (!tocUrl) {
                    var pSegs = location.pathname.split('/').filter(Boolean);
                    if (pSegs.length >= 2) {
                        tocUrl = location.origin + '/' + pSegs.slice(0, pSegs.length - 1).join('/') + '/';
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
                    inlineToc: inlineToc,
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

    private const val FANQIE_PUA_START = 0xE3E8
    private const val FANQIE_PUA_END = 0xE55B
    private const val FANQIE_PUA_CHARSET = "D在主特家军然表场4要只v和?6别还g现儿岁??此象月3出战工相o男直失世F都平文什VO将真T那当?会立些u是十张学气大爱两命全后东性通被1它乐接而感车山公了常以何可话先pi叫轻M士w着变尔快l个说少色里安花远7难师放t报认面道S?克地度I好机U民写把万同水新没书电吃像斯5为y白几日教看但第加候作上拉住有法r事应位利你声身国问马女他Y比父xAHNsX边美对所金活回意到z从j知又内因点Q三定8Rb正或夫向德听更?得告并本q过记L让打f人就者去原满体做经K走如孩cG给使物?最笑部?员等受k行一条果动光门头见往自解成处天能于名其发总母的死手入路进心来h时力多开已许d至由很界n小与Z想代么分生口再妈望次西风种带J?实情才这?E我神格长觉间年眼无不亲关结0友信下却重己老2音字m呢明之前高PB目太e9起稜她也W用方子英每理便四数期中C外样a海们任"

    fun decodeObfuscatedText(text: String): String {
        if (text.isEmpty()) return text
        var hasPua = false
        for (i in text.indices) {
            val code = text[i].code
            if (code in FANQIE_PUA_START..FANQIE_PUA_END) {
                hasPua = true
                break
            }
        }
        if (!hasPua) return text
        val sb = StringBuilder(text.length)
        for (i in text.indices) {
            val ch = text[i]
            val code = ch.code
            if (code in FANQIE_PUA_START..FANQIE_PUA_END) {
                val mapped = FANQIE_PUA_CHARSET[code - FANQIE_PUA_START]
                sb.append(if (mapped == '?') ch else mapped)
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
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
            val bookTitleDecoded = decodeObfuscatedText(obj.optString("bookTitle")).trim()
            val chapterTitleDecoded = decodeObfuscatedText(obj.optString("chapterTitle")).trim().ifBlank { "正文" }
            val paras = buildList {
                for (i in 0 until arr.length()) {
                    val p = decodeObfuscatedText(arr.optString(i)).trim()
                    if (p.isNotEmpty()) add(p)
                }
            }.let { list ->
                if (list.isNotEmpty() && (list.first() == bookTitleDecoded || list.first() == chapterTitleDecoded)) {
                    list.drop(1)
                } else list
            }
            if (paras.isEmpty()) return null
            NovelChapterData(
                url = obj.optString("currentUrl"),
                title = chapterTitleDecoded,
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
            decodeObfuscatedText(JSONObject(cleaned).optString("bookTitle")).ifBlank { "未命名小说" }
        }.getOrDefault("未命名小说")
    }

    fun parseInlineTocFromJson(raw: String?): List<LegadoTocChapter> {
        if (raw.isNullOrBlank() || raw == "null") return emptyList()
        return runCatching {
            val cleaned = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONObject("{\"v\":$raw}").getString("v")
            } else raw
            val arr = JSONObject(cleaned).optJSONArray("inlineToc") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = decodeObfuscatedText(item.optString("title")).trim()
                    val url = item.optString("url").trim()
                    if (title.isNotEmpty() && url.startsWith("http")) {
                        add(LegadoTocChapter(title = title, url = url))
                    }
                }
            }
        }.getOrDefault(emptyList())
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

    private fun extractBalancedTagBody(html: String, openPattern: Regex): String? {
        var best: String? = null
        val divOpen = Regex("<div\\b", RegexOption.IGNORE_CASE)
        val divClose = Regex("</div>", RegexOption.IGNORE_CASE)
        for (m in openPattern.findAll(html)) {
            val contentStart = m.range.last + 1
            var depth = 1
            var cursor = contentStart
            while (depth > 0 && cursor < html.length) {
                val nextOpen = divOpen.find(html, cursor)?.range?.first ?: Int.MAX_VALUE
                val nextClose = divClose.find(html, cursor)?.range?.first ?: Int.MAX_VALUE
                if (nextClose == Int.MAX_VALUE) break
                if (nextOpen < nextClose) {
                    depth++
                    cursor = nextOpen + 4
                } else {
                    depth--
                    if (depth == 0) {
                        val candidate = html.substring(contentStart, nextClose)
                        if (candidate.length > (best?.length ?: 0)) {
                            best = candidate
                        }
                        break
                    }
                    cursor = nextClose + 6
                }
            }
        }
        return best
    }

    private fun parseChapterFromHtml(baseUrl: String, html: String): NovelChapterData? {
        val rawTitle = Regex("<h1[^>]*>(.*?)</h1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)?.replace(Regex("<[^>]+>"), "")?.trim()
            ?: Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.getOrNull(1)?.trim()
            ?: "正文"
        val title = decodeObfuscatedText(rawTitle)

        val openDivPatterns = listOf(
            Regex("<div[^>]+id=[\"']?(?:content|chaptercontent|BookText|nr1|article|txt|chapterContent|novelcontent|text|booktext|readcon|htmlContent)[\"']?[^>]*>", RegexOption.IGNORE_CASE),
            Regex("<div[^>]+class=[\"'][^\"']*(?:muye-reader-content|read-content|chapter-content|nr_nr|txtnav|read-box|chapter-body|novel-content|book-content|article-content|content-body|\bcontent\b)[^\"']*[\"'][^>]*>", RegexOption.IGNORE_CASE)
        )

        var bestBody = ""
        for (pat in openDivPatterns) {
            val body = extractBalancedTagBody(html, pat)
            if (!body.isNullOrBlank() && body.length > bestBody.length) {
                bestBody = body
            }
        }
        if (bestBody.length < 100) {
            val art = Regex("<article[^>]*>(.*?)</article>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.getOrNull(1)
            if (!art.isNullOrBlank() && art.length > bestBody.length) {
                bestBody = art
            }
        }
        if (bestBody.length < 100) {
            // 密度兜底：找包含最多 <p> 或 <br> 文本的 div/section
            val pBlockMatches = Regex("<(?:div|section)[^>]*>([\\s\\S]{200,80000}?)</(?:div|section)>", RegexOption.IGNORE_CASE).findAll(html)
            for (m in pBlockMatches) {
                val seg = m.groupValues[1]
                val pCount = Regex("<p\\b|<br\\b", RegexOption.IGNORE_CASE).findAll(seg).count()
                if (pCount >= 3 && seg.length > bestBody.length) {
                    bestBody = seg
                }
            }
        }
        if (bestBody.length < 80) return null

        val adNoise = Regex("(天才一秒记住|笔趣阁|请记住本书域名|手机用户请浏览|最新章节|顶点小说|恋上你看书|无弹窗|记住网址|本章未完|点击下一页继续阅读|请收藏本站)")
        val cleanedHtml = bestBody
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<h[1-6][^>]*>.*?</h[1-6]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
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
            .map { decodeObfuscatedText(it).replace(Regex("[ \\t\\r]+"), " ").trim() }
            .filter { it.length >= 2 && !adNoise.containsMatchIn(it) }
        if (paras.isEmpty()) return null

        val baseUri = runCatching { URI(baseUrl) }.getOrNull()
        var prevUrl: String? = null
        var nextUrl: String? = null
        var tocUrl: String? = null

        val relPrev = Regex("<(?:link|a)[^>]+rel=[\"']prev[\"'][^>]+href=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
        val relNext = Regex("<(?:link|a)[^>]+rel=[\"']next[\"'][^>]+href=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
        if (!relPrev.isNullOrBlank()) prevUrl = runCatching { baseUri?.resolve(relPrev)?.toString() ?: relPrev }.getOrDefault(relPrev)
        if (!relNext.isNullOrBlank()) nextUrl = runCatching { baseUri?.resolve(relNext)?.toString() ?: relNext }.getOrDefault(relNext)

        val linkRegex = Regex("<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for (m in linkRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val text = decodeObfuscatedText(m.groupValues[2].replace(Regex("<[^>]+>"), "")).trim()
            if (href.isEmpty() || href.startsWith("javascript:", ignoreCase = true) || href == "#") continue
            val resolved = runCatching { baseUri?.resolve(href)?.toString() ?: href }.getOrDefault(href)
            if (prevUrl == null && (Regex("^(上一章|上一页|上章|上一节|prev|previous)$", RegexOption.IGNORE_CASE).containsMatchIn(text) || (Regex("(上一章|上一页|上一节)").containsMatchIn(text) && text.length <= 16))) {
                prevUrl = resolved
            } else if (nextUrl == null && (Regex("^(下一章|下一页|下章|下一节|next)$", RegexOption.IGNORE_CASE).containsMatchIn(text) || (Regex("(下一章|下一页|下一节)").containsMatchIn(text) && text.length <= 16))) {
                nextUrl = resolved
            } else if (tocUrl == null && Regex("(^目录$|章节目录|章节列表|返回目录|全部章节|查看目录|回目录)").containsMatchIn(text) && text.length <= 16) {
                tocUrl = resolved
            }
        }

        // SPA / 内嵌 JSON 状态兜底（番茄小说等）
        if (nextUrl == null) {
            val nid = Regex("\"nextItemId\"\\s*:\\s*\"?(\\d+)\"?").find(html)?.groupValues?.getOrNull(1)
            if (!nid.isNullOrBlank() && nid != "0" && baseUri != null) {
                nextUrl = "${baseUri.scheme}://${baseUri.host}/reader/$nid"
            } else {
                val nUrl = Regex("\"(?:nextUrl|next_url|nextChapterUrl)\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
                if (!nUrl.isNullOrBlank()) nextUrl = runCatching { baseUri?.resolve(nUrl)?.toString() ?: nUrl }.getOrDefault(nUrl)
            }
        }
        if (prevUrl == null) {
            val pid = Regex("\"preItemId\"\\s*:\\s*\"?(\\d+)\"?").find(html)?.groupValues?.getOrNull(1)
            if (!pid.isNullOrBlank() && pid != "0" && baseUri != null) {
                prevUrl = "${baseUri.scheme}://${baseUri.host}/reader/$pid"
            } else {
                val pUrl = Regex("\"(?:prevUrl|prev_url|prevChapterUrl)\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
                if (!pUrl.isNullOrBlank()) prevUrl = runCatching { baseUri?.resolve(pUrl)?.toString() ?: pUrl }.getOrDefault(pUrl)
            }
        }
        if (tocUrl == null) {
            val bid = Regex("\"bookId\"\\s*:\\s*\"?(\\d+)\"?").find(html)?.groupValues?.getOrNull(1)
            if (!bid.isNullOrBlank() && bid != "0" && baseUri != null && baseUri.host?.contains("fanqienovel.com") == true) {
                tocUrl = "${baseUri.scheme}://${baseUri.host}/page/$bid"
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

    fun parseChineseNumber(raw: String): Int? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        s.toIntOrNull()?.let { return it }
        val digits = mapOf(
            '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2,
            '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9
        )
        val units = mapOf('十' to 10, '百' to 100, '千' to 1000, '万' to 10000)
        var total = 0
        var section = 0
        var number = 0
        for (ch in s) {
            val d = digits[ch]
            if (d != null) {
                number = d
            } else {
                val u = units[ch] ?: return null
                if (u == 10000) {
                    section = (section + number) * u
                    total += section
                    section = 0
                } else {
                    if (number == 0 && u == 10 && section == 0) number = 1
                    section += number * u
                }
                number = 0
            }
        }
        val result = total + section + number
        return if (result > 0) result else null
    }

    fun extractChapterNumber(title: String): Int? {
        val m = Regex("第\\s*([\\d零〇一二两三四五六七八九十百千万]+)\\s*[章节回卷话]|^Chapter\\s+(\\d+)|^(\\d+)[.、\\s]", RegexOption.IGNORE_CASE).find(title)
        val numStr = m?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } ?: return null
        return parseChineseNumber(numStr)
    }

    fun looksTruncatedToc(list: List<LegadoTocChapter>, currentChapterUrl: String = ""): Boolean {
        if (list.isEmpty()) return true
        val firstNum = list.take(5).firstNotNullOfOrNull { extractChapterNumber(it.title) }
        if (firstNum != null && firstNum > 1) return true
        if (list.size in setOf(15, 20, 25, 30, 40, 50, 60, 100)) return true
        if (currentChapterUrl.isNotBlank()) {
            val normCur = currentChapterUrl.substringBefore("#").substringBefore("?").trimEnd('/')
            val hasCur = list.any {
                it.url.substringBefore("#").substringBefore("?").trimEnd('/') == normCur
            }
            if (!hasCur) return true
        }
        return false
    }

    fun normalizeTocAscending(list: List<LegadoTocChapter>): List<LegadoTocChapter> {
        if (list.size < 2) return list
        val firstNum = list.take(5).firstNotNullOfOrNull { extractChapterNumber(it.title) }
        val lastNum = list.takeLast(5).reversed().firstNotNullOfOrNull { extractChapterNumber(it.title) }
        return if (firstNum != null && lastNum != null && firstNum > lastNum) {
            list.reversed()
        } else list
    }

    fun deriveParentTocUrl(chapterUrl: String): String? = runCatching {
        val uri = URI(chapterUrl)
        val path = uri.path ?: return null
        val segs = path.split('/').filter { it.isNotEmpty() }
        if (segs.size < 2) return null
        "${uri.scheme}://${uri.host}/${segs.dropLast(1).joinToString("/")}/"
    }.getOrNull()

    private fun fetchFanqieDirectoryApi(bookId: String, referer: String): List<LegadoTocChapter> {
        if (bookId.isBlank()) return emptyList()
        return runCatching {
            val apiUrl = "https://fanqienovel.com/api/reader/directory/detail?bookId=$bookId"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 12000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
                setRequestProperty("Referer", referer.ifBlank { "https://fanqienovel.com/page/$bookId" })
                setRequestProperty("Accept", "application/json, text/plain, */*")
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val data = JSONObject(body).optJSONObject("data") ?: return emptyList()
            val vols = data.optJSONArray("chapterListWithVolume") ?: return emptyList()
            val out = mutableListOf<LegadoTocChapter>()
            val seen = HashSet<String>()
            for (vi in 0 until vols.length()) {
                val vol = vols.optJSONArray(vi) ?: continue
                for (ci in 0 until vol.length()) {
                    val it = vol.optJSONObject(ci) ?: continue
                    val id = it.optString("itemId").trim()
                    val t = decodeObfuscatedText(it.optString("title")).trim()
                    if (id.isNotEmpty() && t.isNotEmpty()) {
                        val u = "https://fanqienovel.com/reader/$id"
                        if (seen.add(u)) out.add(LegadoTocChapter(title = t, url = u))
                    }
                }
            }
            normalizeTocAscending(out)
        }.getOrDefault(emptyList())
    }

    suspend fun fetchToc(tocUrl: String, currentChapterUrl: String = ""): List<LegadoTocChapter> = withContext(Dispatchers.IO) {
        runCatching {
            val isFanqie = tocUrl.contains("fanqienovel.com", ignoreCase = true) ||
                currentChapterUrl.contains("fanqienovel.com", ignoreCase = true)
            if (isFanqie) {
                val directBookId = Regex("/page/(\\d+)|[?&]bookId=(\\d+)", RegexOption.IGNORE_CASE)
                    .find("$tocUrl $currentChapterUrl")
                    ?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }
                if (!directBookId.isNullOrBlank()) {
                    val apiToc = fetchFanqieDirectoryApi(directBookId, tocUrl)
                    if (apiToc.isNotEmpty()) return@runCatching apiToc
                }
            }
            val conn = (URL(tocUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 12000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
            }
            if (conn.responseCode !in 200..299) return@runCatching emptyList()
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
            val baseUri = runCatching { URI(tocUrl) }.getOrNull()

            // 0) 番茄小说 HTML 中提取 bookId 并直连官方完整目录 API
            if (isFanqie) {
                val htmlBookId = Regex("\"(?:bookId|book_id)\"\\s*:\\s*\"?(\\d{10,})\"?")
                    .find(html)?.groupValues?.getOrNull(1)
                if (!htmlBookId.isNullOrBlank()) {
                    val apiToc = fetchFanqieDirectoryApi(htmlBookId, tocUrl)
                    if (apiToc.isNotEmpty()) return@runCatching apiToc
                }
            }
            // 1) 内嵌 JSON 目录（番茄小说等 SPA）
            val jsonItems = mutableListOf<LegadoTocChapter>()
            val seenJson = HashSet<String>()
            val itemRegex = Regex("\"itemId\"\\s*:\\s*\"?(\\d+)\"?[^}]*?\"title\"\\s*:\\s*\"([^\"]+)\"")
            for (m in itemRegex.findAll(html)) {
                val id = m.groupValues[1]
                val t = decodeObfuscatedText(m.groupValues[2]).trim()
                if (id.isNotBlank() && t.isNotBlank() && baseUri != null) {
                    val u = "${baseUri.scheme}://${baseUri.host}/reader/$id"
                    if (seenJson.add(u)) jsonItems.add(LegadoTocChapter(title = t, url = u))
                }
            }
            if (jsonItems.size >= 3) return@runCatching normalizeTocAscending(jsonItems)

            // 2) 优先提取常见目录容器
            val tocContainerPatterns = listOf(
                Regex("<div[^>]+id=[\"']?(?:list|chapterlist|chapters|mulu|catalog|booklist)[\"']?[^>]*>", RegexOption.IGNORE_CASE),
                Regex("<div[^>]+class=[\"'][^\"']*(?:listmain|chapter-list|chapter_list|catalog|mulu|volume|page-directory-content|book-list|book_list)[^\"']*[\"'][^>]*>", RegexOption.IGNORE_CASE)
            )
            var scopeHtml = ""
            for (pat in tocContainerPatterns) {
                val b = extractBalancedTagBody(html, pat)
                if (!b.isNullOrBlank() && b.length > scopeHtml.length) scopeHtml = b
            }
            val targetHtml = if (scopeHtml.length >= 200) scopeHtml else html

            val linkRegex = Regex("<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            val chapterPrefix = runCatching {
                val cu = URI(currentChapterUrl)
                val segs = (cu.path ?: "").split('/').filter { it.isNotEmpty() }
                if (segs.size >= 2) "/${segs.dropLast(1).joinToString("/")}/" else ""
            }.getOrDefault("")

            val navExclude = Regex("^(首页|主页|书架|登录|注册|返回|上一页|下一页|首页目录|加入书架|投推荐票|开始阅读|最新章节|手机版|电脑版|TXT下载|升序|降序|正序|倒序|查看更多|加载更多|展开全部)$")
            val chapterTitleRe = Regex("(第[\\s\\d零〇一二三四五六七八九十百千万两]+[章节回卷话]|^Chapter\\s+\\d+|^\\d+[\\\\.、\\s]|前言|序言|序章|楔子|番外|引子|尾声|后记|终章)")

            val allLinks = mutableListOf<LegadoTocChapter>()
            val seen = HashSet<String>()
            for (m in linkRegex.findAll(targetHtml)) {
                val href = m.groupValues[1].trim()
                if (href.isEmpty() || href.startsWith("javascript:", ignoreCase = true) || href == "#") continue
                val title = decodeObfuscatedText(m.groupValues[2].replace(Regex("<[^>]+>"), "")).replace(Regex("\\s+"), " ").trim()
                if (title.isBlank() || title.length > 60 || navExclude.matches(title)) continue
                val resolved = runCatching { baseUri?.resolve(href)?.toString() ?: href }.getOrDefault(href)
                if (!resolved.startsWith("http") || !seen.add(resolved)) continue
                allLinks.add(LegadoTocChapter(title = title, url = resolved))
            }

            if (scopeHtml.length >= 200 && allLinks.size >= 3) {
                return@runCatching normalizeTocAscending(allLinks)
            }
            val filtered = allLinks.filter { item ->
                chapterTitleRe.containsMatchIn(item.title) ||
                    (chapterPrefix.isNotEmpty() && item.url.contains(chapterPrefix) && item.url != tocUrl)
            }
            normalizeTocAscending(if (filtered.size >= 3) filtered else allLinks)
        }.getOrDefault(emptyList())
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
