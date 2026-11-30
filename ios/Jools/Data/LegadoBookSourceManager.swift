import Foundation

struct LegadoRuleSearch: Codable {
    var bookList: String = ""
    var name: String = ""
    var author: String = ""
    var bookUrl: String = ""
    var coverUrl: String = ""
    var intro: String = ""
    var lastChapter: String = ""
}

struct LegadoRuleBookInfo: Codable {
    var name: String = ""
    var author: String = ""
    var intro: String = ""
    var coverUrl: String = ""
    var tocUrl: String = ""
    var lastChapter: String = ""
}

struct LegadoRuleToc: Codable {
    var chapterList: String = ""
    var chapterName: String = ""
    var chapterUrl: String = ""
}

struct LegadoRuleContent: Codable {
    var content: String = ""
    var nextContentUrl: String = ""
    var replaceRegex: String = ""
}

struct LegadoExploreCategory: Identifiable, Hashable {
    var id: String { "\(title)|\(url)" }
    let title: String
    let url: String
}

struct LegadoBookSource: Codable, Identifiable {
    var id: String { bookSourceUrl }
    var bookSourceName: String
    var bookSourceUrl: String
    var bookSourceGroup: String = ""
    var enabled: Bool = true
    var searchUrl: String = ""
    var exploreUrl: String = ""
    var header: String = ""
    var ruleSearch: LegadoRuleSearch = LegadoRuleSearch()
    var ruleBookInfo: LegadoRuleBookInfo = LegadoRuleBookInfo()
    var ruleToc: LegadoRuleToc = LegadoRuleToc()
    var ruleContent: LegadoRuleContent = LegadoRuleContent()
}

struct LegadoSearchBook: Identifiable, Hashable {
    var id: String { "\(sourceUrl)|\(bookUrl)" }
    let name: String
    let author: String
    let bookUrl: String
    let coverUrl: String
    let intro: String
    let lastChapter: String
    let sourceName: String
    let sourceUrl: String
}

struct LegadoTocChapter: Identifiable, Hashable {
    var id: String { url }
    let title: String
    let url: String
}

@MainActor
final class LegadoBookSourceManager {
    static let shared = LegadoBookSourceManager()

    static let defaultSubscriptionUrl = "https://cdn.jsdmirror.com/gh/XIU2/Yuedu/shuyuan"
    private let fallbackSubscriptionUrls = [
        "https://cdn.jsdmirror.com/gh/XIU2/Yuedu/shuyuan",
        "https://jsd.onmicrosoft.cn/gh/XIU2/Yuedu/shuyuan",
        "https://ghfast.top/https://raw.githubusercontent.com/XIU2/Yuedu/master/shuyuan",
        "https://raw.githubusercontent.com/XIU2/Yuedu/master/shuyuan"
    ]

    private let keySubUrl = "jools_legado_subscription_url"
    private var sourcesFileURL: URL {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
        return docs.appendingPathComponent("legado_book_sources.json")
    }

    private init() {}

    var subscriptionUrl: String {
        get {
            let s = UserDefaults.standard.string(forKey: keySubUrl) ?? ""
            return s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? Self.defaultSubscriptionUrl : s
        }
        set {
            UserDefaults.standard.set(newValue.trimmingCharacters(in: .whitespacesAndNewlines), forKey: keySubUrl)
        }
    }

    func loadSources() -> [LegadoBookSource] {
        guard let data = try? Data(contentsOf: sourcesFileURL),
              let raw = String(data: data, encoding: .utf8) else {
            return []
        }
        return parseSourcesJson(raw)
    }

    func saveSources(_ sources: [LegadoBookSource]) {
        if let data = try? JSONEncoder().encode(sources) {
            try? data.write(to: sourcesFileURL, options: .atomic)
        }
    }

    func toggleSource(url: String, enabled: Bool) -> [LegadoBookSource] {
        let updated = loadSources().map { src -> LegadoBookSource in
            if src.bookSourceUrl == url {
                var copy = src
                copy.enabled = enabled
                return copy
            }
            return src
        }
        saveSources(updated)
        return updated
    }

    func parseSourcesJson(_ raw: String) -> [LegadoBookSource] {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let data = trimmed.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) else {
            return []
        }
        let dicts: [[String: Any]]
        if let arr = obj as? [[String: Any]] {
            dicts = arr
        } else if let single = obj as? [String: Any] {
            dicts = [single]
        } else {
            return []
        }
        var out: [LegadoBookSource] = []
        for d in dicts {
            let name = (d["bookSourceName"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            let url = (d["bookSourceUrl"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            guard !name.isEmpty, !url.isEmpty else { continue }
            let rs = d["ruleSearch"] as? [String: Any] ?? [:]
            let rbi = d["ruleBookInfo"] as? [String: Any] ?? [:]
            let rt = d["ruleToc"] as? [String: Any] ?? [:]
            let rc = d["ruleContent"] as? [String: Any] ?? [:]
            out.append(
                LegadoBookSource(
                    bookSourceName: name,
                    bookSourceUrl: url,
                    bookSourceGroup: (d["bookSourceGroup"] as? String) ?? "",
                    enabled: (d["enabled"] as? Bool) ?? true,
                    searchUrl: (d["searchUrl"] as? String) ?? "",
                    exploreUrl: (d["exploreUrl"] as? String) ?? "",
                    header: (d["header"] as? String) ?? "",
                    ruleSearch: LegadoRuleSearch(
                        bookList: (rs["bookList"] as? String) ?? "",
                        name: (rs["name"] as? String) ?? "",
                        author: (rs["author"] as? String) ?? "",
                        bookUrl: (rs["bookUrl"] as? String) ?? "",
                        coverUrl: (rs["coverUrl"] as? String) ?? "",
                        intro: (rs["intro"] as? String) ?? "",
                        lastChapter: (rs["lastChapter"] as? String) ?? ""
                    ),
                    ruleBookInfo: LegadoRuleBookInfo(
                        name: (rbi["name"] as? String) ?? "",
                        author: (rbi["author"] as? String) ?? "",
                        intro: (rbi["intro"] as? String) ?? "",
                        coverUrl: (rbi["coverUrl"] as? String) ?? "",
                        tocUrl: (rbi["tocUrl"] as? String) ?? "",
                        lastChapter: (rbi["lastChapter"] as? String) ?? ""
                    ),
                    ruleToc: LegadoRuleToc(
                        chapterList: (rt["chapterList"] as? String) ?? "",
                        chapterName: (rt["chapterName"] as? String) ?? "",
                        chapterUrl: (rt["chapterUrl"] as? String) ?? ""
                    ),
                    ruleContent: LegadoRuleContent(
                        content: (rc["content"] as? String) ?? "",
                        nextContentUrl: (rc["nextContentUrl"] as? String) ?? "",
                        replaceRegex: (rc["replaceRegex"] as? String) ?? ""
                    )
                )
            )
        }
        return out
    }

    func syncSubscription(customUrl: String? = nil) async throws -> [LegadoBookSource] {
        let target = (customUrl?.trimmingCharacters(in: .whitespacesAndNewlines)).flatMap { $0.isEmpty ? nil : $0 } ?? subscriptionUrl
        subscriptionUrl = target
        let candidates = (target == Self.defaultSubscriptionUrl) ? fallbackSubscriptionUrls : [target]
        var lastError: Error?
        for candidate in candidates {
            do {
                let raw = try await httpFetch(urlStr: candidate, method: "GET", body: nil, headersJson: "")
                let parsed = parseSourcesJson(raw)
                if !parsed.isEmpty {
                    saveSources(parsed)
                    return parsed
                }
            } catch {
                lastError = error
            }
        }
        throw lastError ?? NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "未解析到有效书源"])
    }

    func importSourcesFromText(_ text: String) throws -> [LegadoBookSource] {
        let parsed = parseSourcesJson(text)
        guard !parsed.isEmpty else {
            throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "未解析到有效书源 JSON"])
        }
        saveSources(parsed)
        return parsed
    }

    func parseExploreCategories(source: LegadoBookSource) -> [LegadoExploreCategory] {
        let raw = source.exploreUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !raw.isEmpty else { return [] }
        if raw.hasPrefix("["),
           let data = raw.data(using: .utf8),
           let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] {
            return arr.compactMap { item in
                let t = (item["title"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                let u = (item["url"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                return (!t.isEmpty && !u.isEmpty) ? LegadoExploreCategory(title: t, url: u) : nil
            }
        }
        let entries = raw.replacingOccurrences(of: "&&", with: "\n").components(separatedBy: "\n")
        return entries.compactMap { entry in
            let parts = entry.trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: "::")
            guard parts.count >= 2 else { return nil }
            let t = parts[0].trimmingCharacters(in: .whitespacesAndNewlines)
            let u = parts[1].trimmingCharacters(in: .whitespacesAndNewlines)
            return (!t.isEmpty && !u.isEmpty) ? LegadoExploreCategory(title: t, url: u) : nil
        }
    }

    func searchAllEnabled(sources: [LegadoBookSource], keyword: String, maxSources: Int = 10) async -> [LegadoSearchBook] {
        let q = keyword.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return [] }
        let enabled = Array(sources.filter { $0.enabled && !$0.searchUrl.isEmpty }.prefix(maxSources))
        return await withTaskGroup(of: [LegadoSearchBook].self) { group in
            for src in enabled {
                group.addTask {
                    (try? await self.searchSingleSource(src, keyword: q)) ?? []
                }
            }
            var combined: [LegadoSearchBook] = []
            for await batch in group {
                combined.append(contentsOf: batch)
            }
            return combined
        }
    }

    func searchSingleSource(_ source: LegadoBookSource, keyword: String) async throws -> [LegadoSearchBook] {
        let spec = source.searchUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !spec.isEmpty else { return [] }
        let (rawUrl, opt) = splitUrlAndOptions(spec)
        let method = ((opt?["method"] as? String) ?? "GET").uppercased()
        let encoded = keyword.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? keyword
        let urlStr = resolveUrl(
            base: source.bookSourceUrl,
            rel: rawUrl.replacingOccurrences(of: "{{key}}", with: encoded).replacingOccurrences(of: "{{page}}", with: "1")
        )
        let body = (opt?["body"] as? String)?
            .replacingOccurrences(of: "{{key}}", with: encoded)
            .replacingOccurrences(of: "{{page}}", with: "1")
        let html = try await httpFetch(urlStr: urlStr, method: method, body: body, headersJson: source.header)
        return parseBookList(html: html, source: source, baseUrl: urlStr)
    }

    func fetchExploreBooks(source: LegadoBookSource, categoryUrl: String) async -> [LegadoSearchBook] {
        let (rawUrl, _) = splitUrlAndOptions(categoryUrl)
        let urlStr = resolveUrl(base: source.bookSourceUrl, rel: rawUrl.replacingOccurrences(of: "{{page}}", with: "1"))
        guard let html = try? await httpFetch(urlStr: urlStr, method: "GET", body: nil, headersJson: source.header) else {
            return []
        }
        return parseBookList(html: html, source: source, baseUrl: urlStr)
    }

    func fetchToc(source: LegadoBookSource, bookUrl: String) async -> [LegadoTocChapter] {
        guard var html = try? await httpFetch(urlStr: bookUrl, method: "GET", body: nil, headersJson: source.header) else {
            return []
        }
        var tocBase = bookUrl
        let infoToc = source.ruleBookInfo.tocUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        if !infoToc.isEmpty {
            let nextToc = evaluateRuleText(html: html, rule: infoToc)
            if !nextToc.isEmpty {
                let resolved = resolveUrl(base: bookUrl, rel: nextToc)
                if resolved != bookUrl, let nextHtml = try? await httpFetch(urlStr: resolved, method: "GET", body: nil, headersJson: source.header) {
                    tocBase = resolved
                    html = nextHtml
                }
            }
        }
        let listRule = source.ruleToc.chapterList.trimmingCharacters(in: .whitespacesAndNewlines)
        let items: [String]
        if !listRule.isEmpty {
            items = selectHtmlBlocks(html: html, rule: listRule)
        } else {
            items = regexMatches(html, pattern: #"<a\b[^>]*href=["'][^"']+["'][^>]*>.*?</a>"#)
        }
        var chapters: [LegadoTocChapter] = []
        var seen = Set<String>()
        for item in items {
            var title = evaluateRuleText(html: item, rule: source.ruleToc.chapterName)
            if title.isEmpty { title = stripHtml(item) }
            var href = evaluateRuleText(html: item, rule: source.ruleToc.chapterUrl)
            if href.isEmpty { href = extractAttr(item, attr: "href") }
            let url = resolveUrl(base: tocBase, rel: href)
            if !title.isEmpty && url.hasPrefix("http") && !seen.contains(url) {
                seen.insert(url)
                chapters.append(LegadoTocChapter(title: title, url: url))
            }
        }
        return chapters
    }

    func fetchChapter(
        source: LegadoBookSource?,
        chapterUrl: String,
        chapterTitleHint: String,
        prevUrl: String?,
        nextUrl: String?,
        tocUrl: String?
    ) async -> NovelChapterData? {
        if let html = try? await httpFetch(urlStr: chapterUrl, method: "GET", body: nil, headersJson: source?.header ?? "") {
            let rule = source?.ruleContent.content.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            if !rule.isEmpty {
                let raw = evaluateRuleHtmlOrText(html: html, rule: rule)
                let paras = stripHtml(raw).components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { $0.count >= 2 }
                if paras.count >= 2 {
                    return NovelChapterData(
                        url: chapterUrl,
                        title: chapterTitleHint.isEmpty ? "章节正文" : chapterTitleHint,
                        paragraphs: paras,
                        prevUrl: prevUrl,
                        nextUrl: nextUrl,
                        tocUrl: tocUrl
                    )
                }
            }
        }
        if let fallback = await NovelReaderManager.shared.fetchChapter(urlStr: chapterUrl) {
            return NovelChapterData(
                url: fallback.url,
                title: chapterTitleHint.isEmpty ? fallback.title : chapterTitleHint,
                paragraphs: fallback.paragraphs,
                prevUrl: prevUrl ?? fallback.prevUrl,
                nextUrl: nextUrl ?? fallback.nextUrl,
                tocUrl: tocUrl ?? fallback.tocUrl
            )
        }
        return nil
    }

    private func parseBookList(html: String, source: LegadoBookSource, baseUrl: String) -> [LegadoSearchBook] {
        let listRule = source.ruleSearch.bookList.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !listRule.isEmpty else { return [] }
        let blocks = selectHtmlBlocks(html: html, rule: listRule)
        var results: [LegadoSearchBook] = []
        for block in blocks.prefix(25) {
            var name = evaluateRuleText(html: block, rule: source.ruleSearch.name)
            if name.isEmpty { name = extractFirstTagText(block, tag: "h4") }
            if name.isEmpty { name = extractFirstTagText(block, tag: "a") }
            guard !name.isEmpty else { continue }
            var rawUrl = evaluateRuleText(html: block, rule: source.ruleSearch.bookUrl)
            if rawUrl.isEmpty { rawUrl = extractAttr(block, attr: "href") }
            let bookUrl = resolveUrl(base: baseUrl, rel: rawUrl)
            guard !bookUrl.isEmpty else { continue }
            let author = evaluateRuleText(html: block, rule: source.ruleSearch.author)
            let cover = resolveUrl(base: baseUrl, rel: evaluateRuleText(html: block, rule: source.ruleSearch.coverUrl))
            let intro = evaluateRuleText(html: block, rule: source.ruleSearch.intro)
            let lastCh = evaluateRuleText(html: block, rule: source.ruleSearch.lastChapter)
            results.append(
                LegadoSearchBook(
                    name: name,
                    author: author,
                    bookUrl: bookUrl,
                    coverUrl: cover,
                    intro: intro,
                    lastChapter: lastCh,
                    sourceName: source.bookSourceName,
                    sourceUrl: source.bookSourceUrl
                )
            )
        }
        return results
    }

    private func splitUrlAndOptions(_ raw: String) -> (String, [String: Any]?) {
        guard let range = raw.range(of: ",{") else { return (raw, nil) }
        let urlPart = String(raw[..<range.lowerBound]).trimmingCharacters(in: .whitespacesAndNewlines)
        let jsonPart = String(raw[raw.index(after: range.lowerBound)...]).trimmingCharacters(in: .whitespacesAndNewlines)
        let obj = (jsonPart.data(using: .utf8)).flatMap { try? JSONSerialization.jsonObject(with: $0) as? [String: Any] }
        return (urlPart, obj)
    }

    private func resolveUrl(base: String, rel: String) -> String {
        let r = rel.trimmingCharacters(in: .whitespacesAndNewlines)
        if r.isEmpty { return "" }
        if r.hasPrefix("http://") || r.hasPrefix("https://") { return r }
        if let baseUrl = URL(string: base), let resolved = URL(string: r, relativeTo: baseUrl)?.absoluteString {
            return resolved
        }
        return r
    }

    private func httpFetch(urlStr: String, method: String, body: String?, headersJson: String) async throws -> String {
        guard let url = URL(string: urlStr) else {
            throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "无效链接"])
        }
        var req = URLRequest(url: url, timeoutInterval: 14)
        req.httpMethod = method
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148", forHTTPHeaderField: "User-Agent")
        if let body, method == "POST" {
            req.setValue("application/x-www-form-urlencoded; charset=utf-8", forHTTPHeaderField: "Content-Type")
            req.httpBody = body.data(using: .utf8)
        }
        if let hData = headersJson.data(using: .utf8),
           let hDict = try? JSONSerialization.jsonObject(with: hData) as? [String: Any] {
            for (k, v) in hDict {
                req.setValue("\(v)", forHTTPHeaderField: k)
            }
        }
        let (data, _) = try await URLSession.shared.data(for: req)
        if let utf8 = String(data: data, encoding: .utf8), !utf8.lowercased().contains("charset=gb") {
            return utf8
        }
        let cfEnc = CFStringEncodings.GB_18030_2000
        let nsEnc = CFStringConvertEncodingToNSStringEncoding(CFStringEncoding(cfEnc.rawValue))
        if let gbk = String(data: data, encoding: String.Encoding(rawValue: nsEnc)) {
            return gbk
        }
        return String(data: data, encoding: .utf8) ?? ""
    }

    // Lightweight Legado rule evaluator
    private func selectHtmlBlocks(html: String, rule: String) -> [String] {
        let cleanRule = rule.components(separatedBy: "##").first?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let chain = cleanRule.components(separatedBy: "@").map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        var current = [html]
        let terminalTokens = Set(["text", "textnodes", "html", "href", "src", "owntext"])
        for step in chain {
            if terminalTokens.contains(step.lowercased()) { break }
            var next: [String] = []
            for chunk in current {
                next.append(contentsOf: matchSelectorStep(html: chunk, step: step))
            }
            current = next
            if current.isEmpty { break }
        }
        return current
    }

    private func matchSelectorStep(html: String, step: String) -> [String] {
        let parts = step.components(separatedBy: ".")
        var basePart = step
        var indexFilter: Int? = nil
        if parts.count >= 2, !step.hasPrefix("."), let idx = Int(parts.last ?? "") {
            indexFilter = idx
            basePart = parts.dropLast().joined(separator: ".")
        }
        let matches: [String]
        if basePart.hasPrefix("class.") {
            let cls = NSRegularExpression.escapedPattern(for: String(basePart.dropFirst(6)).trimmingCharacters(in: .whitespaces))
            matches = findElementsByAttr(html: html, attr: "class", valueRegex: cls)
        } else if basePart.hasPrefix("id.") {
            let id = NSRegularExpression.escapedPattern(for: String(basePart.dropFirst(3)).trimmingCharacters(in: .whitespaces))
            matches = findElementsByAttr(html: html, attr: "id", valueRegex: id)
        } else if basePart.hasPrefix("tag.") {
            let tag = NSRegularExpression.escapedPattern(for: String(basePart.dropFirst(4)).trimmingCharacters(in: .whitespaces))
            matches = findElementsByTag(html: html, tagRegex: tag)
        } else if basePart.hasPrefix(".") {
            let cls = NSRegularExpression.escapedPattern(for: String(basePart.dropFirst(1)).trimmingCharacters(in: .whitespaces))
            matches = findElementsByAttr(html: html, attr: "class", valueRegex: cls)
        } else if basePart.hasPrefix("#") {
            let id = NSRegularExpression.escapedPattern(for: String(basePart.dropFirst(1)).trimmingCharacters(in: .whitespaces))
            matches = findElementsByAttr(html: html, attr: "id", valueRegex: id)
        } else {
            matches = findElementsByTag(html: html, tagRegex: NSRegularExpression.escapedPattern(for: basePart))
        }
        if let idx = indexFilter, idx >= 0, idx < matches.count {
            return [matches[idx]]
        }
        return matches
    }

    private func findElementsByAttr(html: String, attr: String, valueRegex: String) -> [String] {
        let pat = #"<([a-zA-Z0-9]+)\b[^>]*\b"# + attr + #"=["'][^"']*\b"# + valueRegex + #"\b[^"']*["'][^>]*>"#
        return extractMatchedBlocks(html: html, openPattern: pat)
    }

    private func findElementsByTag(html: String, tagRegex: String) -> [String] {
        let pat = #"<("# + tagRegex + #")\b[^>]*>"#
        return extractMatchedBlocks(html: html, openPattern: pat)
    }

    private func extractMatchedBlocks(html: String, openPattern: String) -> [String] {
        guard let openRegex = try? NSRegularExpression(pattern: openPattern, options: [.caseInsensitive]) else {
            return []
        }
        let ns = html as NSString
        var out: [String] = []
        var searchLoc = 0
        while searchLoc < ns.length && out.count < 80 {
            let range = NSRange(location: searchLoc, length: ns.length - searchLoc)
            guard let m = openRegex.firstMatch(in: html, range: range) else { break }
            let tag = ns.substring(with: m.range(at: 1))
            let start = m.range.location
            let contentStart = m.range.location + m.range.length
            let matchedStr = ns.substring(with: m.range)
            if matchedStr.hasSuffix("/>") {
                out.append(matchedStr)
                searchLoc = contentStart
                continue
            }
            let openTagRegex = try? NSRegularExpression(pattern: "<\(tag)\\b[^>]*>", options: [.caseInsensitive])
            let closeTagRegex = try? NSRegularExpression(pattern: "</\(tag)\\s*>", options: [.caseInsensitive])
            var depth = 1
            var pos = contentStart
            while depth > 0 && pos < ns.length {
                let r = NSRange(location: pos, length: ns.length - pos)
                let nextOpen = openTagRegex?.firstMatch(in: html, range: r)
                guard let nextClose = closeTagRegex?.firstMatch(in: html, range: r) else { break }
                if let no = nextOpen, no.range.location < nextClose.range.location {
                    depth += 1
                    pos = no.range.location + no.range.length
                } else {
                    depth -= 1
                    pos = nextClose.range.location + nextClose.range.length
                }
            }
            let endPos = min(pos, ns.length)
            out.append(ns.substring(with: NSRange(location: start, length: max(0, endPos - start))))
            searchLoc = max(endPos, contentStart)
        }
        return out
    }

    private func evaluateRuleText(html: String, rule: String) -> String {
        let r = rule.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !r.isEmpty else { return "" }
        let regexParts = r.components(separatedBy: "##")
        let selectorPart = regexParts[0].trimmingCharacters(in: .whitespacesAndNewlines)
        let steps = selectorPart.components(separatedBy: "@").map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        let last = steps.last?.lowercased() ?? ""
        let terminalTokens = Set(["text", "textnodes", "html", "href", "src", "owntext"])
        let blocks: [String]
        if steps.count <= 1 && terminalTokens.contains(last) {
            blocks = [html]
        } else {
            blocks = selectHtmlBlocks(html: html, rule: selectorPart)
        }
        guard let first = blocks.first else { return "" }
        var value: String
        switch last {
        case "href": value = extractAttr(first, attr: "href")
        case "src": value = extractAttr(first, attr: "src")
        case "html": value = first
        default: value = stripHtml(first)
        }
        if regexParts.count >= 2, let rx = try? NSRegularExpression(pattern: regexParts[1]) {
            let rep = regexParts.count >= 3 ? regexParts[2] : ""
            value = rx.stringByReplacingMatches(in: value, range: NSRange(location: 0, length: value.utf16.count), withTemplate: rep)
        }
        return value.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private func evaluateRuleHtmlOrText(html: String, rule: String) -> String {
        let selectorPart = rule.components(separatedBy: "##").first?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return selectHtmlBlocks(html: html, rule: selectorPart).joined(separator: "\n")
    }

    private func extractAttr(_ html: String, attr: String) -> String {
        let pat = #"\b"# + attr + #"=["']([^"']+)["']"#
        guard let rx = try? NSRegularExpression(pattern: pat, options: [.caseInsensitive]),
              let m = rx.firstMatch(in: html, range: NSRange(location: 0, length: html.utf16.count)),
              let range = Range(m.range(at: 1), in: html) else {
            return ""
        }
        return String(html[range]).trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private func extractFirstTagText(_ html: String, tag: String) -> String {
        let pat = "<\(tag)\\b[^>]*>(.*?)</\(tag)>"
        guard let rx = try? NSRegularExpression(pattern: pat, options: [.caseInsensitive, .dotMatchesLineSeparators]),
              let m = rx.firstMatch(in: html, range: NSRange(location: 0, length: html.utf16.count)),
              let range = Range(m.range(at: 1), in: html) else {
            return ""
        }
        return stripHtml(String(html[range]))
    }

    private func regexMatches(_ html: String, pattern: String) -> [String] {
        guard let rx = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive, .dotMatchesLineSeparators]) else {
            return []
        }
        return rx.matches(in: html, range: NSRange(location: 0, length: html.utf16.count)).compactMap {
            Range($0.range, in: html).map { String(html[$0]) }
        }
    }

    private func stripHtml(_ raw: String) -> String {
        var s = raw
        let removals = [
            #"<script[^>]*>.*?</script>"#,
            #"<style[^>]*>.*?</style>"#
        ]
        for pat in removals {
            if let rx = try? NSRegularExpression(pattern: pat, options: [.caseInsensitive, .dotMatchesLineSeparators]) {
                s = rx.stringByReplacingMatches(in: s, range: NSRange(location: 0, length: s.utf16.count), withTemplate: "")
            }
        }
        s = s.replacingOccurrences(of: "(?i)<br\\s*/?>", with: "\n", options: .regularExpression)
        s = s.replacingOccurrences(of: "(?i)</(p|div|li|h[1-6])>", with: "\n", options: .regularExpression)
        s = s.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
        s = s.replacingOccurrences(of: "&nbsp;", with: " ")
            .replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .replacingOccurrences(of: "&quot;", with: "\"")
        return s.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
