import Foundation
import CryptoKit
import SwiftUI

enum NovelPageTurnMode: String, CaseIterable, Codable {
    case simulation = "simulation"
    case vertical = "vertical"
    case horizontal = "horizontal"

    var label: String {
        switch self {
        case .simulation: return "模拟翻页"
        case .vertical: return "上滑阅读"
        case .horizontal: return "左滑阅读"
        }
    }
}

enum NovelReaderTheme: String, CaseIterable, Codable {
    case parchment = "parchment"
    case green = "green"
    case light = "light"
    case dark = "dark"

    var label: String {
        switch self {
        case .parchment: return "羊皮纸"
        case .green: return "护眼绿"
        case .light: return "极简白"
        case .dark: return "夜间"
        }
    }

    var bgColor: Color {
        switch self {
        case .parchment: return Color(red: 0.961, green: 0.933, blue: 0.847)
        case .green: return Color(red: 0.804, green: 0.910, blue: 0.816)
        case .light: return Color(red: 0.980, green: 0.980, blue: 0.980)
        case .dark: return Color(red: 0.078, green: 0.086, blue: 0.098)
        }
    }

    var fgColor: Color {
        switch self {
        case .parchment: return Color(red: 0.169, green: 0.141, blue: 0.102)
        case .green: return Color(red: 0.118, green: 0.200, blue: 0.133)
        case .light: return Color(red: 0.122, green: 0.122, blue: 0.122)
        case .dark: return Color(red: 0.816, green: 0.835, blue: 0.867)
        }
    }

    var subFgColor: Color {
        switch self {
        case .parchment: return Color(red: 0.420, green: 0.365, blue: 0.302)
        case .green: return Color(red: 0.310, green: 0.420, blue: 0.329)
        case .light: return Color(red: 0.400, green: 0.400, blue: 0.400)
        case .dark: return Color(red: 0.533, green: 0.573, blue: 0.627)
        }
    }
}

struct NovelChapterData: Codable, Identifiable, Hashable {
    var id: String { url }
    let url: String
    let title: String
    let paragraphs: [String]
    let prevUrl: String?
    let nextUrl: String?
    let tocUrl: String?
}

struct NovelBookEntry: Codable, Identifiable {
    let id: String
    var bookTitle: String
    var sourceHost: String
    var tocUrl: String?
    var currentChapterUrl: String
    var currentChapterTitle: String
    var isFavorite: Bool
    var cachedChapters: [NovelChapterData]
    var updatedAt: TimeInterval
    var coverUrl: String? = nil
    var sourceUrl: String? = nil
}

@MainActor
final class NovelReaderManager {
    static let shared = NovelReaderManager()

    private let fontSizeKey = "novel_font_size"
    private let themeKey = "novel_reader_theme"
    private let turnModeKey = "novel_page_turn_mode"
    private let followSystemThemeKey = "novel_follow_system_theme"

    private var bookshelfFileURL: URL {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
        return docs.appendingPathComponent("novel_bookshelf.json")
    }

    let extractNovelJS = #"""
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
                return txt.value.split(/\n+/).map(cleanText).filter(function(line) {
                    return line.length >= 2 && !adNoise.test(line);
                });
            }
            var selectors = ['.muye-reader-content', '#content', '#chaptercontent', '.read-content', '#BookText', '.chapter-content', '#nr1', '.nr_nr', '.txt', '.content', 'article', '.article-content', '#article'];
            var bestParas = [];
            var bestLen = 0;
            for (var s = 0; s < selectors.length; s++) {
                var cand = document.querySelector(selectors[s]);
                if (cand) {
                    var paras = extractParagraphs(cand);
                    var total = paras.join('').length;
                    if (total > bestLen) { bestLen = total; bestParas = paras; }
                }
            }
            if (bestLen < 120) {
                var blocks = document.querySelectorAll('div, section, main, article');
                for (var b = 0; b < blocks.length; b++) {
                    var el = blocks[b];
                    var cls = ((el.className || '') + ' ' + (el.id || '')).toLowerCase();
                    if (/(nav|header|footer|menu|sidebar|comment|toolbar)/.test(cls)) continue;
                    if (el.querySelectorAll('p').length < 2 && el.querySelectorAll('br').length < 3) continue;
                    var paras = extractParagraphs(el);
                    var total = paras.join('').length;
                    var linkTextLen = 0;
                    el.querySelectorAll('a').forEach(function(a) { linkTextLen += (a.innerText || '').length; });
                    if (total > bestLen && linkTextLen < total * 0.25) {
                        bestLen = total;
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
                } else if (!tocUrl && ((/(^目录$|章节目录|章节列表|返回目录|全部章节|查看目录|回目录|^catalog$|^contents$)/i.test(t) && t.length <= 16) || (/(mulu|catalog|chapterlist)/.test(idCls) && t.length <= 16))) {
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
            return JSON.stringify({ isNovel: false });
        }
    })();
    """#

    func getFontSize() -> CGFloat {
        let v = UserDefaults.standard.double(forKey: fontSizeKey)
        return v > 0 ? min(30, max(14, CGFloat(v))) : 19
    }

    func setFontSize(_ size: CGFloat) {
        UserDefaults.standard.set(Double(min(30, max(14, size))), forKey: fontSizeKey)
    }

    func isFollowSystemTheme() -> Bool {
        if UserDefaults.standard.object(forKey: followSystemThemeKey) == nil {
            return true
        }
        return UserDefaults.standard.bool(forKey: followSystemThemeKey)
    }

    func setFollowSystemTheme(_ enabled: Bool) {
        UserDefaults.standard.set(enabled, forKey: followSystemThemeKey)
    }

    func getTheme() -> NovelReaderTheme {
        if let raw = UserDefaults.standard.string(forKey: themeKey),
           let t = NovelReaderTheme(rawValue: raw) {
            return t
        }
        return .parchment
    }

    func setTheme(_ theme: NovelReaderTheme) {
        UserDefaults.standard.set(theme.rawValue, forKey: themeKey)
    }

    func getPageTurnMode() -> NovelPageTurnMode {
        if let raw = UserDefaults.standard.string(forKey: turnModeKey),
           let m = NovelPageTurnMode(rawValue: raw) {
            return m
        }
        return .simulation
    }

    func setPageTurnMode(_ mode: NovelPageTurnMode) {
        UserDefaults.standard.set(mode.rawValue, forKey: turnModeKey)
    }

    private let fanqiePuaStart: UInt32 = 0xE3E8
    private let fanqiePuaEnd: UInt32 = 0xE55B
    private let fanqiePuaCharset: [Character] = Array("D在主特家军然表场4要只v和?6别还g现儿岁??此象月3出战工相o男直失世F都平文什VO将真T那当?会立些u是十张学气大爱两命全后东性通被1它乐接而感车山公了常以何可话先pi叫轻M士w着变尔快l个说少色里安花远7难师放t报认面道S?克地度I好机U民写把万同水新没书电吃像斯5为y白几日教看但第加候作上拉住有法r事应位利你声身国问马女他Y比父xAHNsX边美对所金活回意到z从j知又内因点Q三定8Rb正或夫向德听更?得告并本q过记L让打f人就者去原满体做经K走如孩cG给使物?最笑部?员等受k行一条果动光门头见往自解成处天能于名其发总母的死手入路进心来h时力多开已许d至由很界n小与Z想代么分生口再妈望次西风种带J?实情才这?E我神格长觉间年眼无不亲关结0友信下却重己老2音字m呢明之前高PB目太e9起稜她也W用方子英每理便四数期中C外样a海们任")

    func decodeObfuscatedText(_ text: String) -> String {
        guard !text.isEmpty else { return text }
        var hasPua = false
        for scalar in text.unicodeScalars {
            if scalar.value >= fanqiePuaStart && scalar.value <= fanqiePuaEnd {
                hasPua = true
                break
            }
        }
        guard hasPua else { return text }
        var out = ""
        out.reserveCapacity(text.count)
        for ch in text {
            if let scalar = ch.unicodeScalars.first, ch.unicodeScalars.count == 1,
               scalar.value >= fanqiePuaStart && scalar.value <= fanqiePuaEnd {
                let idx = Int(scalar.value - fanqiePuaStart)
                let mapped = fanqiePuaCharset[idx]
                out.append(mapped == "?" ? ch : mapped)
            } else {
                out.append(ch)
            }
        }
        return out
    }

    func parseExtracted(jsonString: String) -> (bookTitle: String, chapter: NovelChapterData)? {
        guard let data = jsonString.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let isNovel = obj["isNovel"] as? Bool, isNovel,
              let paras = obj["paragraphs"] as? [String], !paras.isEmpty,
              let currentUrl = obj["currentUrl"] as? String else {
            return nil
        }
        let chapterTitle = decodeObfuscatedText((obj["chapterTitle"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let bookTitle = decodeObfuscatedText((obj["bookTitle"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        var decodedParas = paras.map { decodeObfuscatedText($0).trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        if let first = decodedParas.first, (first == bookTitle || first == chapterTitle), decodedParas.count > 1 {
            decodedParas.removeFirst()
        }
        let prevUrl = (obj["prevUrl"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        let nextUrl = (obj["nextUrl"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        let tocUrl = (obj["tocUrl"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        let chapter = NovelChapterData(
            url: currentUrl,
            title: !chapterTitle.isEmpty ? chapterTitle : "正文",
            paragraphs: decodedParas,
            prevUrl: (prevUrl?.isEmpty == false) ? prevUrl : nil,
            nextUrl: (nextUrl?.isEmpty == false) ? nextUrl : nil,
            tocUrl: (tocUrl?.isEmpty == false) ? tocUrl : nil
        )
        return (!bookTitle.isEmpty ? bookTitle : "未命名小说", chapter)
    }

    func parseInlineToc(jsonString: String) -> [LegadoTocChapter] {
        guard let data = jsonString.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let arr = obj["inlineToc"] as? [[String: Any]] else {
            return []
        }
        return arr.compactMap { item in
            let title = decodeObfuscatedText((item["title"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let url = ((item["url"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !title.isEmpty, url.hasPrefix("http") else { return nil }
            return LegadoTocChapter(title: title, url: url)
        }
    }

    func makeBookId(bookTitle: String, url: String) -> String {
        let host = URL(string: url)?.host ?? ""
        let key = "\(bookTitle.trimmingCharacters(in: .whitespacesAndNewlines))|\(host)"
        let digest = SHA256.hash(data: Data(key.utf8))
        return digest.prefix(8).map { String(format: "%02x", $0) }.joined()
    }

    func getBookshelf() -> [NovelBookEntry] {
        guard let data = try? Data(contentsOf: bookshelfFileURL),
              let list = try? JSONDecoder().decode([NovelBookEntry].self, from: data) else {
            return []
        }
        return list.sorted { $0.updatedAt > $1.updatedAt }
    }

    private func saveBookshelf(_ list: [NovelBookEntry]) {
        if let data = try? JSONEncoder().encode(list) {
            try? data.write(to: bookshelfFileURL, options: .atomic)
        }
    }

    func isFavorite(bookId: String) -> Bool {
        getBookshelf().first(where: { $0.id == bookId })?.isFavorite == true
    }

    @discardableResult
    func toggleFavorite(bookTitle: String, chapter: NovelChapterData) -> Bool {
        let id = makeBookId(bookTitle: bookTitle, url: chapter.url)
        let host = URL(string: chapter.url)?.host ?? ""
        var list = getBookshelf()
        let now = Date().timeIntervalSince1970
        if let idx = list.firstIndex(where: { $0.id == id }) {
            let newFav = !list[idx].isFavorite
            if !newFav && list[idx].cachedChapters.isEmpty {
                list.remove(at: idx)
            } else {
                list[idx].isFavorite = newFav
                list[idx].currentChapterUrl = chapter.url
                list[idx].currentChapterTitle = chapter.title
                list[idx].tocUrl = chapter.tocUrl ?? list[idx].tocUrl
                list[idx].updatedAt = now
            }
            saveBookshelf(list)
            return newFav
        } else {
            let entry = NovelBookEntry(
                id: id,
                bookTitle: bookTitle,
                sourceHost: host,
                tocUrl: chapter.tocUrl,
                currentChapterUrl: chapter.url,
                currentChapterTitle: chapter.title,
                isFavorite: true,
                cachedChapters: [chapter],
                updatedAt: now
            )
            list.insert(entry, at: 0)
            saveBookshelf(list)
            return true
        }
    }

    func updateBookMeta(bookTitle: String, url: String, coverUrl: String, sourceUrl: String, newTitle: String? = nil) {
        let id = makeBookId(bookTitle: bookTitle, url: url)
        var list = getBookshelf()
        if let idx = list.firstIndex(where: { $0.id == id }) {
            if !coverUrl.isEmpty { list[idx].coverUrl = coverUrl }
            if !sourceUrl.isEmpty { list[idx].sourceUrl = sourceUrl }
            if let nt = newTitle?.trimmingCharacters(in: .whitespacesAndNewlines), !nt.isEmpty {
                list[idx].bookTitle = nt
            }
            saveBookshelf(list)
        }
    }

    func updateReadingProgress(bookTitle: String, chapter: NovelChapterData) {
        let id = makeBookId(bookTitle: bookTitle, url: chapter.url)
        var list = getBookshelf()
        if let idx = list.firstIndex(where: { $0.id == id }) {
            list[idx].currentChapterUrl = chapter.url
            list[idx].currentChapterTitle = chapter.title
            list[idx].updatedAt = Date().timeIntervalSince1970
            saveBookshelf(list)
        }
    }

    func getCachedChapter(url: String) -> NovelChapterData? {
        for book in getBookshelf() {
            if let hit = book.cachedChapters.first(where: { $0.url == url }) {
                return hit
            }
        }
        return nil
    }

    @discardableResult
    func toggleFavorite(id: String) -> Bool {
        var list = getBookshelf()
        guard let idx = list.firstIndex(where: { $0.id == id }) else { return false }
        let newFav = !list[idx].isFavorite
        if !newFav && list[idx].cachedChapters.isEmpty {
            list.remove(at: idx)
        } else {
            list[idx].isFavorite = newFav
            list[idx].updatedAt = Date().timeIntervalSince1970
        }
        saveBookshelf(list)
        return newFav
    }

    func saveBookProgress(
        bookTitle: String,
        sourceHost: String,
        chapter: NovelChapterData,
        setFavorite: Bool
    ) {
        let id = makeBookId(bookTitle: bookTitle, url: chapter.url)
        var list = getBookshelf()
        let now = Date().timeIntervalSince1970
        if let idx = list.firstIndex(where: { $0.id == id }) {
            list[idx].currentChapterUrl = chapter.url
            list[idx].currentChapterTitle = chapter.title
            if let toc = chapter.tocUrl, !toc.isEmpty {
                list[idx].tocUrl = toc
            }
            if setFavorite {
                list[idx].isFavorite = true
            }
            if !chapter.paragraphs.isEmpty,
               !list[idx].cachedChapters.contains(where: { $0.url == chapter.url }) {
                list[idx].cachedChapters.append(chapter)
            }
            list[idx].updatedAt = now
        } else {
            let entry = NovelBookEntry(
                id: id,
                bookTitle: bookTitle,
                sourceHost: sourceHost,
                tocUrl: chapter.tocUrl,
                currentChapterUrl: chapter.url,
                currentChapterTitle: chapter.title,
                isFavorite: setFavorite,
                cachedChapters: chapter.paragraphs.isEmpty ? [] : [chapter],
                updatedAt: now
            )
            list.insert(entry, at: 0)
        }
        saveBookshelf(list)
    }

    func importLocalTxtBook(title: String, data: Data) -> NovelBookEntry? {
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "本地书籍" : title.trimmingCharacters(in: .whitespacesAndNewlines)
        let bookId = makeBookId(bookTitle: cleanTitle, url: "local://\(cleanTitle)")
        var text = String(data: data, encoding: .utf8) ?? ""
        if text.isEmpty {
            let gbEnc = String.Encoding(rawValue: CFStringConvertEncodingToNSStringEncoding(CFStringEncoding(CFStringEncodings.GB_18030_2000.rawValue)))
            text = String(data: data, encoding: gbEnc) ?? ""
        }
        guard !text.isEmpty else { return nil }

        let lines = text.replacingOccurrences(of: "\r\n", with: "\n").replacingOccurrences(of: "\r", with: "\n").components(separatedBy: "\n")
        let chapterRegex = try? NSRegularExpression(pattern: "^\\s*(第[0-9零一二三四五六七八九十百千万两]+[章节回卷集幕篇].*|Chapter\\s+\\d+.*|序章|楔子|尾声|番外.*)$")

        var rawChapters: [(title: String, paras: [String])] = []
        var curTitle = "正文"
        var curParas: [String] = []
        var curChars = 0

        func flush() {
            if !curParas.isEmpty {
                rawChapters.append((curTitle, curParas))
                curParas = []
                curChars = 0
            }
        }

        for rawLine in lines {
            let line = rawLine.trimmingCharacters(in: .whitespacesAndNewlines)
            if line.isEmpty { continue }
            let range = NSRange(location: 0, length: line.utf16.count)
            if line.count <= 48, let rx = chapterRegex, rx.firstMatch(in: line, range: range) != nil {
                flush()
                curTitle = line
            } else {
                curParas.append(line)
                curChars += line.count
                if curChars >= 6000 {
                    flush()
                    curTitle = "第 \(rawChapters.count + 1) 节"
                }
            }
        }
        flush()
        guard !rawChapters.isEmpty else { return nil }

        let chapters: [NovelChapterData] = rawChapters.enumerated().map { idx, item in
            let url = "local://\(bookId)/ch_\(idx)"
            let prev = idx > 0 ? "local://\(bookId)/ch_\(idx - 1)" : nil
            let next = idx + 1 < rawChapters.count ? "local://\(bookId)/ch_\(idx + 1)" : nil
            return NovelChapterData(
                url: url,
                title: item.title,
                paragraphs: item.paras,
                prevUrl: prev,
                nextUrl: next,
                tocUrl: "local://\(bookId)/toc"
            )
        }
        let first = chapters[0]
        let entry = NovelBookEntry(
            id: bookId,
            bookTitle: cleanTitle,
            sourceHost: "本地导入",
            tocUrl: "local://\(bookId)/toc",
            currentChapterUrl: first.url,
            currentChapterTitle: first.title,
            isFavorite: true,
            cachedChapters: chapters,
            updatedAt: Date().timeIntervalSince1970,
            coverUrl: nil,
            sourceUrl: "local://\(bookId)"
        )
        var list = getBookshelf()
        list.removeAll { $0.id == entry.id }
        list.insert(entry, at: 0)
        saveBookshelf(list)
        return entry
    }

    func deleteBook(bookId: String) {
        let list = getBookshelf().filter { $0.id != bookId }
        saveBookshelf(list)
    }

    func updateBookCustomInfo(bookId: String, newTitle: String, newCoverUrl: String) {
        let cleanTitle = newTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanCover = newCoverUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        let defaults = UserDefaults.standard
        let titleBackupKey = "novel_orig_title_\(bookId)"
        let coverBackupKey = "novel_orig_cover_\(bookId)"
        var list = getBookshelf()
        for idx in list.indices where list[idx].id == bookId {
            if defaults.string(forKey: titleBackupKey) == nil {
                defaults.set(list[idx].bookTitle, forKey: titleBackupKey)
                defaults.set(list[idx].coverUrl ?? "", forKey: coverBackupKey)
            }
            if !cleanTitle.isEmpty {
                list[idx].bookTitle = cleanTitle
            }
            list[idx].coverUrl = cleanCover.isEmpty ? nil : cleanCover
        }
        saveBookshelf(list)
    }

    func restoreBookDefaultInfo(bookId: String) {
        let defaults = UserDefaults.standard
        let titleBackupKey = "novel_orig_title_\(bookId)"
        let coverBackupKey = "novel_orig_cover_\(bookId)"
        let origTitle = defaults.string(forKey: titleBackupKey)
        let origCover = defaults.string(forKey: coverBackupKey)
        var list = getBookshelf()
        for idx in list.indices where list[idx].id == bookId {
            if let oldCov = list[idx].coverUrl, oldCov.hasPrefix("file://"), let u = URL(string: oldCov) {
                try? FileManager.default.removeItem(at: u)
            }
            if let ot = origTitle, !ot.isEmpty {
                list[idx].bookTitle = ot
            }
            if let oc = origCover {
                list[idx].coverUrl = oc.isEmpty ? nil : oc
            } else {
                list[idx].coverUrl = nil
            }
        }
        defaults.removeObject(forKey: titleBackupKey)
        defaults.removeObject(forKey: coverBackupKey)
        saveBookshelf(list)
    }

    func fetchChapter(urlStr: String) async -> NovelChapterData? {
        guard let url = URL(string: urlStr) else { return nil }
        var req = URLRequest(url: url, timeoutInterval: 12)
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
            return nil
        }
        let html = decodeHTML(data: data, contentType: http.value(forHTTPHeaderField: "Content-Type") ?? "")
        return parseChapterFromHTML(baseUrl: urlStr, html: html)
    }

    private func decodeHTML(data: Data, contentType: String) -> String {
        let headStr = String(data: data.prefix(2048), encoding: .isoLatin1)?.lowercased() ?? ""
        if contentType.lowercased().contains("gb") || headStr.contains("gbk") || headStr.contains("gb2312") || headStr.contains("gb18030") {
            let cfEnc = CFStringEncodings.GB_18030_2000
            let nsEnc = CFStringConvertEncodingToNSStringEncoding(CFStringEncoding(cfEnc.rawValue))
            if let s = String(data: data, encoding: String.Encoding(rawValue: nsEnc)) {
                return s
            }
        }
        return String(data: data, encoding: .utf8) ?? String(data: data, encoding: .isoLatin1) ?? ""
    }

    private func extractBalancedDivBody(in html: String, openPattern: String) -> String? {
        guard let openRegex = try? NSRegularExpression(pattern: openPattern, options: [.caseInsensitive]),
              let divOpenRegex = try? NSRegularExpression(pattern: "<div\\b", options: [.caseInsensitive]),
              let divCloseRegex = try? NSRegularExpression(pattern: "</div>", options: [.caseInsensitive]) else {
            return nil
        }
        let nsRange = NSRange(html.startIndex..., in: html)
        let matches = openRegex.matches(in: html, range: nsRange)
        var best: String? = nil
        for m in matches {
            let startLoc = m.range.location + m.range.length
            var depth = 1
            var cursor = startLoc
            while depth > 0 && cursor < nsRange.length {
                let searchRange = NSRange(location: cursor, length: nsRange.length - cursor)
                let nextOpen = divOpenRegex.firstMatch(in: html, range: searchRange)?.range.location ?? Int.max
                let nextClose = divCloseRegex.firstMatch(in: html, range: searchRange)?.range.location ?? Int.max
                if nextClose == Int.max { break }
                if nextOpen < nextClose {
                    depth += 1
                    cursor = nextOpen + 4
                } else {
                    depth -= 1
                    if depth == 0 {
                        if let r = Range(NSRange(location: startLoc, length: nextClose - startLoc), in: html) {
                            let cand = String(html[r])
                            if cand.count > (best?.count ?? 0) { best = cand }
                        }
                        break
                    }
                    cursor = nextClose + 6
                }
            }
        }
        return best
    }

    private func parseChapterFromHTML(baseUrl: String, html: String) -> NovelChapterData? {
        let title = decodeObfuscatedText(
            firstCapture(in: html, pattern: "<h1[^>]*>([\\s\\S]*?)</h1>")?.strippingHTMLTags
                ?? firstCapture(in: html, pattern: "<title[^>]*>([\\s\\S]*?)</title>")?.strippingHTMLTags
                ?? "正文"
        )

        let openDivPatterns = [
            "<div[^>]+id=[\"']?(?:content|chaptercontent|BookText|nr1|article|txt|chapterContent|novelcontent|text|booktext|readcon|htmlContent)[\"']?[^>]*>",
            "<div[^>]+class=[\"'][^\"']*(?:muye-reader-content|read-content|chapter-content|nr_nr|txtnav|read-box|chapter-body|novel-content|book-content|article-content|content-body|\\bcontent\\b)[^\"']*[\"'][^>]*>"
        ]
        var bestBody = ""
        for pat in openDivPatterns {
            if let body = extractBalancedDivBody(in: html, openPattern: pat), body.count > bestBody.count {
                bestBody = body
            }
        }
        if bestBody.count < 100, let art = firstCapture(in: html, pattern: "<article[^>]*>([\\s\\S]*?)</article>"), art.count > bestBody.count {
            bestBody = art
        }
        guard bestBody.count >= 80 else { return nil }

        let stripped = bestBody
            .replacingOccurrences(of: "<script[^>]*>[\\s\\S]*?</script>", with: "", options: .regularExpression)
            .replacingOccurrences(of: "<style[^>]*>[\\s\\S]*?</style>", with: "", options: .regularExpression)
            .replacingOccurrences(of: "<h[1-6][^>]*>[\\s\\S]*?</h[1-6]>", with: "", options: [.regularExpression, .caseInsensitive])
            .replacingOccurrences(of: "<br\\s*/?>", with: "\n", options: [.regularExpression, .caseInsensitive])
            .replacingOccurrences(of: "</p>", with: "\n", options: .caseInsensitive)
            .replacingOccurrences(of: "</div>", with: "\n", options: .caseInsensitive)
            .replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            .replacingOccurrences(of: "&nbsp;", with: " ")
            .replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .replacingOccurrences(of: "&quot;", with: "\"")

        let adNoise = ["天才一秒记住", "笔趣阁", "请记住本书域名", "手机用户请浏览", "最新章节", "顶点小说", "恋上你看书", "无弹窗", "记住网址", "本章未完", "点击下一页继续阅读", "请收藏本站"]
        let paras = stripped
            .components(separatedBy: "\n")
            .map { decodeObfuscatedText($0).replacingOccurrences(of: "[ \\t\\r]+", with: " ", options: .regularExpression).trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { line in
                line.count >= 2 && !adNoise.contains(where: { line.contains($0) })
            }
        guard !paras.isEmpty else { return nil }

        let base = URL(string: baseUrl)
        var prevUrl: String? = nil
        var nextUrl: String? = nil
        var tocUrl: String? = nil

        if let rp = firstCapture(in: html, pattern: "<(?:link|a)[^>]+rel=[\"']prev[\"'][^>]+href=[\"']([^\"']+)[\"']") {
            prevUrl = URL(string: rp, relativeTo: base)?.absoluteString ?? rp
        }
        if let rn = firstCapture(in: html, pattern: "<(?:link|a)[^>]+rel=[\"']next[\"'][^>]+href=[\"']([^\"']+)[\"']") {
            nextUrl = URL(string: rn, relativeTo: base)?.absoluteString ?? rn
        }

        if let regex = try? NSRegularExpression(pattern: "<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>([\\s\\S]*?)</a>", options: [.caseInsensitive]) {
            let matches = regex.matches(in: html, range: NSRange(html.startIndex..., in: html))
            for m in matches {
                guard let r1 = Range(m.range(at: 1), in: html),
                      let r2 = Range(m.range(at: 2), in: html) else { continue }
                let href = String(html[r1]).trimmingCharacters(in: .whitespacesAndNewlines)
                let text = decodeObfuscatedText(String(html[r2]).strippingHTMLTags).trimmingCharacters(in: .whitespacesAndNewlines)
                if href.isEmpty || href.hasPrefix("javascript:") || href == "#" { continue }
                let resolved = URL(string: href, relativeTo: base)?.absoluteString ?? href
                if prevUrl == nil && (["上一章", "上一页", "上章", "上一节"].contains(text) || ((text.contains("上一章") || text.contains("上一页")) && text.count <= 16)) {
                    prevUrl = resolved
                } else if nextUrl == nil && (["下一章", "下一页", "下章", "下一节"].contains(text) || ((text.contains("下一章") || text.contains("下一页")) && text.count <= 16)) {
                    nextUrl = resolved
                } else if tocUrl == nil && (text.contains("目录") || text.contains("章节列表")) && text.count <= 16 {
                    tocUrl = resolved
                }
            }
        }

        if nextUrl == nil, let nid = firstCapture(in: html, pattern: "\"nextItemId\"\\s*:\\s*\"?(\\d+)\"?"), nid != "0", let h = base?.host, let sch = base?.scheme {
            nextUrl = "\(sch)://\(h)/reader/\(nid)"
        }
        if prevUrl == nil, let pid = firstCapture(in: html, pattern: "\"preItemId\"\\s*:\\s*\"?(\\d+)\"?"), pid != "0", let h = base?.host, let sch = base?.scheme {
            prevUrl = "\(sch)://\(h)/reader/\(pid)"
        }
        if tocUrl == nil, let bid = firstCapture(in: html, pattern: "\"bookId\"\\s*:\\s*\"?(\\d+)\"?"), bid != "0", let h = base?.host, h.contains("fanqienovel.com"), let sch = base?.scheme {
            tocUrl = "\(sch)://\(h)/page/\(bid)"
        }

        return NovelChapterData(url: baseUrl, title: decodeObfuscatedText(title), paragraphs: paras, prevUrl: prevUrl, nextUrl: nextUrl, tocUrl: tocUrl)
    }

    func parseChineseNumber(_ raw: String) -> Int? {
        let s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.isEmpty { return nil }
        if let v = Int(s) { return v }
        let digits: [Character: Int] = [
            "零": 0, "〇": 0, "一": 1, "二": 2, "两": 2,
            "三": 3, "四": 4, "五": 5, "六": 6, "七": 7, "八": 8, "九": 9
        ]
        let units: [Character: Int] = ["十": 10, "百": 100, "千": 1000, "万": 10000]
        var total = 0
        var section = 0
        var number = 0
        for ch in s {
            if let d = digits[ch] {
                number = d
            } else if let u = units[ch] {
                if u == 10000 {
                    section = (section + number) * u
                    total += section
                    section = 0
                } else {
                    if number == 0 && u == 10 && section == 0 { number = 1 }
                    section += number * u
                }
                number = 0
            } else {
                return nil
            }
        }
        let res = total + section + number
        return res > 0 ? res : nil
    }

    func extractChapterNumber(from title: String) -> Int? {
        guard let re = try? NSRegularExpression(pattern: "第\\s*([\\d零〇一二两三四五六七八九十百千万]+)\\s*[章节回卷话]|^Chapter\\s+(\\d+)|^(\\d+)[.、\\s]", options: [.caseInsensitive]),
              let m = re.firstMatch(in: title, range: NSRange(title.startIndex..., in: title)) else {
            return nil
        }
        for i in 1...3 {
            let r = m.range(at: i)
            if r.location != NSNotFound, let sr = Range(r, in: title), let val = parseChineseNumber(String(title[sr])) {
                return val
            }
        }
        return nil
    }

    func looksTruncatedToc(_ list: [LegadoTocChapter], currentChapterUrl: String = "") -> Bool {
        if list.isEmpty { return true }
        if let firstNum = list.prefix(5).compactMap({ extractChapterNumber(from: $0.title) }).first, firstNum > 1 {
            return true
        }
        if [15, 20, 25, 30, 40, 50, 60, 100].contains(list.count) {
            return true
        }
        if !currentChapterUrl.isEmpty {
            let normCur = currentChapterUrl.split(separator: "#").first.map(String.init)?.split(separator: "?").first.map(String.init)?.trimmingCharacters(in: CharacterSet(charactersIn: "/")) ?? currentChapterUrl
            let hasCur = list.contains {
                let nu = $0.url.split(separator: "#").first.map(String.init)?.split(separator: "?").first.map(String.init)?.trimmingCharacters(in: CharacterSet(charactersIn: "/")) ?? $0.url
                return nu == normCur
            }
            if !hasCur { return true }
        }
        return false
    }

    func normalizeTocAscending(_ list: [LegadoTocChapter]) -> [LegadoTocChapter] {
        guard list.count >= 2 else { return list }
        let firstNum = list.prefix(5).compactMap { extractChapterNumber(from: $0.title) }.first
        let lastNum = list.suffix(5).reversed().compactMap { extractChapterNumber(from: $0.title) }.first
        if let f = firstNum, let l = lastNum, f > l {
            return list.reversed()
        }
        return list
    }

    func deriveParentTocUrl(chapterUrl: String) -> String? {
        guard let url = URL(string: chapterUrl), let scheme = url.scheme, let host = url.host else { return nil }
        let segs = url.path.split(separator: "/").map(String.init)
        guard segs.count >= 2 else { return nil }
        return "\(scheme)://\(host)/\(segs.dropLast().joined(separator: "/"))/"
    }

    private func fetchFanqieDirectoryApi(bookId: String, referer: String) async -> [LegadoTocChapter] {
        guard !bookId.isEmpty, let apiUrl = URL(string: "https://fanqienovel.com/api/reader/directory/detail?bookId=\(bookId)") else { return [] }
        var req = URLRequest(url: apiUrl, timeoutInterval: 12)
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
        req.setValue(referer.isEmpty ? "https://fanqienovel.com/page/\(bookId)" : referer, forHTTPHeaderField: "Referer")
        req.setValue("application/json, text/plain, */*", forHTTPHeaderField: "Accept")
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let d = root["data"] as? [String: Any],
              let vols = d["chapterListWithVolume"] as? [[Any]] else {
            return []
        }
        var out: [LegadoTocChapter] = []
        var seen = Set<String>()
        for vol in vols {
            for raw in vol {
                guard let it = raw as? [String: Any] else { continue }
                let id = String(describing: it["itemId"] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let t = decodeObfuscatedText((it["title"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                if !id.isEmpty && id != "<null>" && !t.isEmpty {
                    let u = "https://fanqienovel.com/reader/\(id)"
                    if seen.insert(u).inserted {
                        out.append(LegadoTocChapter(title: t, url: u))
                    }
                }
            }
        }
        return normalizeTocAscending(out)
    }

    func fetchToc(tocUrl: String, currentChapterUrl: String = "") async -> [LegadoTocChapter] {
        let isFanqie = tocUrl.lowercased().contains("fanqienovel.com") || currentChapterUrl.lowercased().contains("fanqienovel.com")
        if isFanqie {
            let combined = "\(tocUrl) \(currentChapterUrl)"
            if let bid = firstCapture(in: combined, pattern: "/page/(\\d+)") ?? firstCapture(in: combined, pattern: "[?&]bookId=(\\d+)") {
                let apiToc = await fetchFanqieDirectoryApi(bookId: bid, referer: tocUrl)
                if !apiToc.isEmpty { return apiToc }
            }
        }
        guard let url = URL(string: tocUrl) else { return [] }
        var req = URLRequest(url: url, timeoutInterval: 12)
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
            return []
        }
        let html = decodeHTML(data: data, contentType: http.value(forHTTPHeaderField: "Content-Type") ?? "")
        let base = URL(string: tocUrl)

        if isFanqie, let bid = firstCapture(in: html, pattern: "\"(?:bookId|book_id)\"\\s*:\\s*\"?(\\d{10,})\"?") {
            let apiToc = await fetchFanqieDirectoryApi(bookId: bid, referer: tocUrl)
            if !apiToc.isEmpty { return apiToc }
        }
        if let jsonRe = try? NSRegularExpression(pattern: "\"itemId\"\\s*:\\s*\"?(\\d+)\"?[^}]*?\"title\"\\s*:\\s*\"([^\"]+)\""),
           let sch = base?.scheme, let h = base?.host {
            var items: [LegadoTocChapter] = []
            var seen = Set<String>()
            for m in jsonRe.matches(in: html, range: NSRange(html.startIndex..., in: html)) {
                guard let r1 = Range(m.range(at: 1), in: html),
                      let r2 = Range(m.range(at: 2), in: html) else { continue }
                let id = String(html[r1])
                let t = decodeObfuscatedText(String(html[r2])).trimmingCharacters(in: .whitespacesAndNewlines)
                let u = "\(sch)://\(h)/reader/\(id)"
                if !id.isEmpty && !t.isEmpty && seen.insert(u).inserted {
                    items.append(LegadoTocChapter(title: t, url: u))
                }
            }
            if items.count >= 3 { return normalizeTocAscending(items) }
        }

        let tocPats = [
            "<div[^>]+id=[\"']?(?:list|chapterlist|chapters|mulu|catalog|booklist)[\"']?[^>]*>",
            "<div[^>]+class=[\"'][^\"']*(?:listmain|chapter-list|chapter_list|catalog|mulu|volume|page-directory-content|book-list|book_list)[^\"']*[\"'][^>]*>"
        ]
        var scopeHtml = ""
        for p in tocPats {
            if let b = extractBalancedDivBody(in: html, openPattern: p), b.count > scopeHtml.count {
                scopeHtml = b
            }
        }
        let targetHtml = scopeHtml.count >= 200 ? scopeHtml : html
        guard let linkRe = try? NSRegularExpression(pattern: "<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>([\\s\\S]*?)</a>", options: [.caseInsensitive]) else {
            return []
        }
        let excludeTitles: Set<String> = ["首页", "主页", "书架", "登录", "注册", "返回", "上一页", "下一页", "开始阅读", "最新章节", "TXT下载", "加入书架", "升序", "降序", "正序", "倒序", "查看更多", "加载更多", "展开全部"]
        var allLinks: [LegadoTocChapter] = []
        var seen = Set<String>()
        for m in linkRe.matches(in: targetHtml, range: NSRange(targetHtml.startIndex..., in: targetHtml)) {
            guard let r1 = Range(m.range(at: 1), in: targetHtml),
                  let r2 = Range(m.range(at: 2), in: targetHtml) else { continue }
            let href = String(targetHtml[r1]).trimmingCharacters(in: .whitespacesAndNewlines)
            if href.isEmpty || href.hasPrefix("javascript:") || href == "#" { continue }
            let title = decodeObfuscatedText(String(targetHtml[r2]).strippingHTMLTags).trimmingCharacters(in: .whitespacesAndNewlines)
            if title.isEmpty || title.count > 60 || excludeTitles.contains(title) { continue }
            let resolved = URL(string: href, relativeTo: base)?.absoluteString ?? href
            if resolved.hasPrefix("http") && seen.insert(resolved).inserted {
                allLinks.append(LegadoTocChapter(title: title, url: resolved))
            }
        }
        if scopeHtml.count >= 200 && allLinks.count >= 3 { return normalizeTocAscending(allLinks) }
        let chapPrefix: String = {
            guard let cu = URL(string: currentChapterUrl) else { return "" }
            let segs = cu.path.split(separator: "/").map(String.init)
            return segs.count >= 2 ? "/\(segs.dropLast().joined(separator: "/"))/" : ""
        }()
        let chapTitleKeys = ["章", "节", "回", "卷", "前言", "序言", "序章", "楔子", "引子", "尾声", "后记", "番外", "终章"]
        let filtered = allLinks.filter { item in
            chapTitleKeys.contains(where: { item.title.contains($0) }) ||
            (!chapPrefix.isEmpty && item.url.contains(chapPrefix) && item.url != tocUrl)
        }
        return normalizeTocAscending(filtered.count >= 3 ? filtered : allLinks)
    }

    private func firstCapture(in text: String, pattern: String) -> String? {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]),
              let m = regex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)),
              let r = Range(m.range(at: 1), in: text) else { return nil }
        return String(text[r])
    }

    func cacheChapters(
        bookTitle: String,
        startChapter: NovelChapterData,
        maxCount: Int,
        onProgress: @escaping (Int, Int) -> Void
    ) async -> Int {
        let id = makeBookId(bookTitle: bookTitle, url: startChapter.url)
        let host = URL(string: startChapter.url)?.host ?? ""
        var list = getBookshelf()
        let baseEntry: NovelBookEntry
        if let idx = list.firstIndex(where: { $0.id == id }) {
            baseEntry = list[idx]
        } else {
            baseEntry = NovelBookEntry(
                id: id,
                bookTitle: bookTitle,
                sourceHost: host,
                tocUrl: startChapter.tocUrl,
                currentChapterUrl: startChapter.url,
                currentChapterTitle: startChapter.title,
                isFavorite: false,
                cachedChapters: [],
                updatedAt: Date().timeIntervalSince1970
            )
        }

        var ordered = baseEntry.cachedChapters
        var seen = Set(ordered.map { $0.url })
        if !seen.contains(startChapter.url) {
            ordered.append(startChapter)
            seen.insert(startChapter.url)
        }

        var fetchedCount = 0
        var cursorUrl = startChapter.nextUrl
        var step = 0
        while let next = cursorUrl, !next.isEmpty, step < maxCount {
            step += 1
            onProgress(step, maxCount)
            if let existing = ordered.first(where: { $0.url == next }) {
                cursorUrl = existing.nextUrl
                continue
            }
            guard let ch = await fetchChapter(urlStr: next) else { break }
            ordered.append(ch)
            seen.insert(ch.url)
            fetchedCount += 1
            cursorUrl = ch.nextUrl
        }

        var updated = baseEntry
        updated.cachedChapters = ordered
        updated.updatedAt = Date().timeIntervalSince1970
        list = getBookshelf()
        if let idx = list.firstIndex(where: { $0.id == id }) {
            list[idx] = updated
        } else {
            list.insert(updated, at: 0)
        }
        saveBookshelf(list)
        return fetchedCount
    }
}

private extension String {
    var strippingHTMLTags: String {
        self.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
