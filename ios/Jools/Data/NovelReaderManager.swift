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
                clone.querySelectorAll('script, style, ins, iframe, button, input, .ad, .ads, .advert, [class*="advert"], [id*="ad"]').forEach(function(n) { n.remove(); });
                var html = clone.innerHTML
                    .replace(/<br\s*\/?>/gi, '\n')
                    .replace(/<\/p>/gi, '\n')
                    .replace(/<\/div>/gi, '\n')
                    .replace(/<[^>]+>/g, '');
                var txt = document.createElement('textarea');
                txt.innerHTML = html;
                return txt.value.split(/\n+/).map(cleanText).filter(function(line) {
                    return line.length >= 2 && !adNoise.test(line);
                });
            }
            var selectors = ['#content', '#chaptercontent', '.read-content', '#BookText', '.chapter-content', '#nr1', '.nr_nr', '.txt', '.content', 'article', '.article-content', '#article'];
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
            var links = document.querySelectorAll('a[href]');
            for (var k = 0; k < links.length; k++) {
                var a = links[k];
                var t = cleanText(a.innerText);
                var href = a.href || '';
                if (!href || href.indexOf('javascript:') === 0 || href === '#') continue;
                if (!prevUrl && (/^(上一章|上一页|上章|prev|previous)$/i.test(t) || (/(上一章|上一页)/.test(t) && t.length <= 8))) {
                    prevUrl = href;
                } else if (!nextUrl && (/^(下一章|下一页|下章|next)$/i.test(t) || (/(下一章|下一页)/.test(t) && t.length <= 8))) {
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

    func parseExtracted(jsonString: String) -> (bookTitle: String, chapter: NovelChapterData)? {
        guard let data = jsonString.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let isNovel = obj["isNovel"] as? Bool, isNovel,
              let paras = obj["paragraphs"] as? [String], !paras.isEmpty,
              let currentUrl = obj["currentUrl"] as? String else {
            return nil
        }
        let chapterTitle = (obj["chapterTitle"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        let bookTitle = (obj["bookTitle"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        let prevUrl = (obj["prevUrl"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        let nextUrl = (obj["nextUrl"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        let tocUrl = (obj["tocUrl"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        let chapter = NovelChapterData(
            url: currentUrl,
            title: (chapterTitle?.isEmpty == false) ? chapterTitle! : "正文",
            paragraphs: paras,
            prevUrl: (prevUrl?.isEmpty == false) ? prevUrl : nil,
            nextUrl: (nextUrl?.isEmpty == false) ? nextUrl : nil,
            tocUrl: (tocUrl?.isEmpty == false) ? tocUrl : nil
        )
        return ((bookTitle?.isEmpty == false) ? bookTitle! : "未命名小说", chapter)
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

    private func parseChapterFromHTML(baseUrl: String, html: String) -> NovelChapterData? {
        let title = firstCapture(in: html, pattern: "<h1[^>]*>(.*?)</h1>")?.strippingHTMLTags
            ?? firstCapture(in: html, pattern: "<title[^>]*>(.*?)</title>")?.strippingHTMLTags
            ?? "正文"

        let bodyPatterns = [
            "<div[^>]+id=[\"']?(?:content|chaptercontent|BookText|nr1|article)[\"']?[^>]*>([\\s\\S]*?)</div>",
            "<div[^>]+class=[\"'][^\"']*(?:read-content|chapter-content|nr_nr|content)[^\"']*[\"'][^>]*>([\\s\\S]*?)</div>",
            "<article[^>]*>([\\s\\S]*?)</article>"
        ]
        var bestBody = ""
        for pat in bodyPatterns {
            if let m = firstCapture(in: html, pattern: pat), m.count > bestBody.count {
                bestBody = m
            }
        }
        guard bestBody.count >= 100 else { return nil }

        let stripped = bestBody
            .replacingOccurrences(of: "<script[^>]*>[\\s\\S]*?</script>", with: "", options: .regularExpression)
            .replacingOccurrences(of: "<style[^>]*>[\\s\\S]*?</style>", with: "", options: .regularExpression)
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
            .map { $0.replacingOccurrences(of: "[ \\t\\r]+", with: " ", options: .regularExpression).trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { line in
                line.count >= 2 && !adNoise.contains(where: { line.contains($0) })
            }
        guard !paras.isEmpty else { return nil }

        let base = URL(string: baseUrl)
        var prevUrl: String? = nil
        var nextUrl: String? = nil
        var tocUrl: String? = nil

        if let regex = try? NSRegularExpression(pattern: "<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>([\\s\\S]*?)</a>", options: [.caseInsensitive]) {
            let matches = regex.matches(in: html, range: NSRange(html.startIndex..., in: html))
            for m in matches {
                guard let r1 = Range(m.range(at: 1), in: html),
                      let r2 = Range(m.range(at: 2), in: html) else { continue }
                let href = String(html[r1]).trimmingCharacters(in: .whitespacesAndNewlines)
                let text = String(html[r2]).strippingHTMLTags
                if href.isEmpty || href.hasPrefix("javascript:") || href == "#" { continue }
                let resolved = URL(string: href, relativeTo: base)?.absoluteString ?? href
                if prevUrl == nil && ["上一章", "上一页", "上章"].contains(text) {
                    prevUrl = resolved
                } else if nextUrl == nil && ["下一章", "下一页", "下章"].contains(text) {
                    nextUrl = resolved
                } else if tocUrl == nil && (text.contains("目录") || text.contains("章节列表")) && text.count <= 8 {
                    tocUrl = resolved
                }
            }
        }

        return NovelChapterData(url: baseUrl, title: title, paragraphs: paras, prevUrl: prevUrl, nextUrl: nextUrl, tocUrl: tocUrl)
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
