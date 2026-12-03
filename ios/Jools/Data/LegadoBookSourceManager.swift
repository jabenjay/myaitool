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
    var nextTocUrl: String = ""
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
    var coverUrl: String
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

struct LegadoHotRankBook: Identifiable, Hashable {
    var id: String { "\(rank)|\(title)" }
    let rank: Int
    let title: String
    let author: String
    let category: String
    let intro: String
    var coverUrl: String
}

struct LegadoPresetSubscription: Identifiable, Equatable {
    var id: String { name }
    let name: String
    let urls: [String]
}

struct LegadoSavedImport: Codable, Identifiable, Equatable {
    let id: String
    var name: String
    var jsonText: String
    var sourceCount: Int
    var updatedAt: TimeInterval
    var sourceUrl: String = ""

    enum CodingKeys: String, CodingKey {
        case id, name, jsonText, sourceCount, updatedAt, sourceUrl
    }

    init(id: String, name: String, jsonText: String, sourceCount: Int, updatedAt: TimeInterval, sourceUrl: String = "") {
        self.id = id
        self.name = name
        self.jsonText = jsonText
        self.sourceCount = sourceCount
        self.updatedAt = updatedAt
        self.sourceUrl = sourceUrl
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        name = try c.decode(String.self, forKey: .name)
        jsonText = try c.decode(String.self, forKey: .jsonText)
        sourceCount = try c.decode(Int.self, forKey: .sourceCount)
        updatedAt = try c.decode(TimeInterval.self, forKey: .updatedAt)
        sourceUrl = try c.decodeIfPresent(String.self, forKey: .sourceUrl) ?? ""
    }
}

@MainActor
final class LegadoBookSourceManager {
    static let shared = LegadoBookSourceManager()

    static let defaultSubscriptionUrl = "https://cdn.jsdmirror.com/gh/liufuyou/read@main/sources/yck-novel.json"
    private let fallbackSubscriptionUrls = [
        "https://cdn.jsdmirror.com/gh/liufuyou/read@main/sources/yck-novel.json",
        "https://cdn.jsdelivr.net/gh/liufuyou/read@main/sources/yck-novel.json",
        "https://raw.githubusercontent.com/liufuyou/read/main/sources/yck-novel.json",
        "https://raw.githubusercontent.com/jabenjay/readingbook/main/bookSource_20260925.json",
        "https://cdn.jsdmirror.com/gh/jabenjay/readingbook@main/bookSource_20260925.json",
        "https://ghfast.top/https://raw.githubusercontent.com/jabenjay/readingbook/main/bookSource_20260925.json",
        "https://raw.githubusercontent.com/shidahuilang/shuyuan-bak/refs/heads/main/good.json",
        "https://cdn.jsdmirror.com/gh/shidahuilang/shuyuan-bak@main/good.json",
        "https://cdn.jsdmirror.com/gh/XIU2/Yuedu/shuyuan"
    ]

    static let presetSubscriptions: [LegadoPresetSubscription] = [
        LegadoPresetSubscription(
            name: "精选书源 (20260925)",
            urls: [
                "https://cdn.jsdmirror.com/gh/jabenjay/readingbook@main/bookSource_20260925.json",
                "https://ghfast.top/https://raw.githubusercontent.com/jabenjay/readingbook/main/bookSource_20260925.json",
                "https://gh-proxy.com/https://raw.githubusercontent.com/jabenjay/readingbook/refs/heads/main/bookSource_20260925.json",
                "https://raw.githubusercontent.com/jabenjay/readingbook/main/bookSource_20260925.json"
            ]
        ),
        LegadoPresetSubscription(
            name: "精选书源 (good.json)",
            urls: [
                "https://cdn.jsdmirror.com/gh/shidahuilang/shuyuan-bak@main/good.json",
                "https://ghfast.top/https://raw.githubusercontent.com/shidahuilang/shuyuan-bak/main/good.json",
                "https://gh-proxy.com/https://raw.githubusercontent.com/shidahuilang/shuyuan-bak/refs/heads/main/good.json",
                "https://raw.githubusercontent.com/shidahuilang/shuyuan-bak/refs/heads/main/good.json"
            ]
        ),
        LegadoPresetSubscription(
            name: "订阅源 RSS (20260925)",
            urls: [
                "https://raw.githubusercontent.com/jabenjay/readingbook/refs/heads/main/rssSource_20260925.json",
                "https://cdn.jsdmirror.com/gh/jabenjay/readingbook@main/rssSource_20260925.json",
                "https://ghfast.top/https://raw.githubusercontent.com/jabenjay/readingbook/main/rssSource_20260925.json"
            ]
        ),
        LegadoPresetSubscription(
            name: "YCK 精选小说源 (267条)",
            urls: [
                "https://cdn.jsdmirror.com/gh/liufuyou/read@main/sources/yck-novel.json",
                "https://cdn.jsdelivr.net/gh/liufuyou/read@main/sources/yck-novel.json",
                "https://raw.githubusercontent.com/liufuyou/read/main/sources/yck-novel.json"
            ]
        ),
        LegadoPresetSubscription(
            name: "XIU2 精简书源 (22条)",
            urls: [
                "https://cdn.jsdmirror.com/gh/XIU2/Yuedu/shuyuan",
                "https://jsd.onmicrosoft.cn/gh/XIU2/Yuedu/shuyuan",
                "https://ghfast.top/https://raw.githubusercontent.com/XIU2/Yuedu/master/shuyuan"
            ]
        ),
        LegadoPresetSubscription(
            name: "Yiove 星辰小说源 (714条)",
            urls: [
                "https://cdn.jsdmirror.com/gh/liufuyou/read@main/sources/yiove-novel.json",
                "https://cdn.jsdelivr.net/gh/liufuyou/read@main/sources/yiove-novel.json",
                "https://raw.githubusercontent.com/liufuyou/read/main/sources/yiove-novel.json"
            ]
        ),
        LegadoPresetSubscription(
            name: "爱下电子书",
            urls: ["builtin://ixdzs8"]
        )
    ]

    private func buildIxdzs8BookSource() -> LegadoBookSource {
        LegadoBookSource(
            bookSourceName: "爱下电子书",
            bookSourceUrl: "https://ixdzs8.com",
            bookSourceGroup: "小说",
            enabled: true,
            searchUrl: "/bsearch?q={{key}}&page={{page}}",
            exploreUrl: [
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
            ].joined(separator: "\n"),
            header: #"{"User-Agent":"Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"}"#,
            ruleSearch: LegadoRuleSearch(
                bookList: ".u-list li",
                name: "a@title",
                author: ".bauthor a@text",
                bookUrl: "a@href",
                coverUrl: "img@src",
                intro: ".l-p2@text",
                lastChapter: ".l-chapter@text"
            ),
            ruleBookInfo: LegadoRuleBookInfo(
                name: ".n-text h1@text",
                author: ".bauthor a@text",
                intro: "#intro@text",
                coverUrl: ".n-img img@src"
            ),
            ruleToc: LegadoRuleToc(
                chapterList: "",
                chapterName: "title",
                chapterUrl: "url"
            ),
            ruleContent: LegadoRuleContent(
                content: "section@html"
            )
        )
    }

    private let keySubUrl = "jools_legado_subscription_url"
    private let keyActiveName = "jools_legado_active_source_name"
    private var sourcesFileURL: URL {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
        return docs.appendingPathComponent("legado_book_sources.json")
    }

    private var savedImportsFileURL: URL {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
        return docs.appendingPathComponent("legado_saved_imports.json")
    }

    private init() {}

    var activeSourceName: String {
        get {
            let v = UserDefaults.standard.string(forKey: keyActiveName)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            return v.isEmpty ? "默认书源" : v
        }
        set {
            UserDefaults.standard.set(newValue.trimmingCharacters(in: .whitespacesAndNewlines), forKey: keyActiveName)
        }
    }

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

    private var cachedSources: [LegadoBookSource]? = nil

    func loadSourcesAsync() async -> [LegadoBookSource] {
        if let cached = cachedSources { return cached }
        let url = sourcesFileURL
        let loaded = await Task.detached(priority: .userInitiated) {
            guard let data = try? Data(contentsOf: url),
                  let list = try? JSONDecoder().decode([LegadoBookSource].self, from: data) else {
                return [LegadoBookSource]()
            }
            return list
        }.value
        cachedSources = loaded
        return loaded
    }

    func loadSavedImportsAsync() async -> [LegadoSavedImport] {
        let url = savedImportsFileURL
        return await Task.detached(priority: .userInitiated) {
            guard let data = try? Data(contentsOf: url),
                  let list = try? JSONDecoder().decode([LegadoSavedImport].self, from: data) else {
                return [LegadoSavedImport]()
            }
            return list.sorted { $0.updatedAt > $1.updatedAt }
        }.value
    }

    func saveSources(_ sources: [LegadoBookSource]) {
        cachedSources = sources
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

    func setAllSourcesEnabled(_ enabled: Bool) -> [LegadoBookSource] {
        let updated = loadSources().map { src -> LegadoBookSource in
            var copy = src
            copy.enabled = enabled
            return copy
        }
        saveSources(updated)
        return updated
    }

    func invertAllSourcesEnabled() -> [LegadoBookSource] {
        let updated = loadSources().map { src -> LegadoBookSource in
            var copy = src
            copy.enabled.toggle()
            return copy
        }
        saveSources(updated)
        return updated
    }

    func parseSourcesJson(_ raw: String) -> [LegadoBookSource] {
        Self.parseSourcesJsonStatic(raw)
    }

    nonisolated static func parseSourcesJsonStatic(_ raw: String) -> [LegadoBookSource] {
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
            let name = ((d["bookSourceName"] as? String) ?? (d["sourceName"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let url = ((d["bookSourceUrl"] as? String) ?? (d["sourceUrl"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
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
                        chapterUrl: (rt["chapterUrl"] as? String) ?? "",
                        nextTocUrl: (rt["nextTocUrl"] as? String) ?? ""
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
        if target == "builtin://ixdzs8" {
            let builtIn = [buildIxdzs8BookSource()]
            saveSources(builtIn)
            return builtIn
        }
        let matchedPreset = Self.presetSubscriptions.first(where: { $0.urls.contains(target) })
        var candidates: [String] = []
        if target == Self.defaultSubscriptionUrl || matchedPreset?.name == "YCK 精选小说源 (267条)" {
            for u in fallbackSubscriptionUrls where !candidates.contains(u) { candidates.append(u) }
            for u in (matchedPreset?.urls ?? []) where !candidates.contains(u) { candidates.append(u) }
        } else if let mp = matchedPreset {
            for u in mp.urls where !candidates.contains(u) { candidates.append(u) }
        } else {
            for u in GitHubMirrorHelper.buildFallbackMirrorURLs(target) where !candidates.contains(u) { candidates.append(u) }
            if !candidates.contains(target) { candidates.append(target) }
        }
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

    func syncAllPresets() async throws -> [LegadoBookSource] {
        var merged: [String: LegadoBookSource] = [:]
        var orderedKeys: [String] = []
        for s in loadSources() {
            merged[s.bookSourceUrl] = s
            orderedKeys.append(s.bookSourceUrl)
        }
        var anySuccess = false
        for preset in Self.presetSubscriptions.prefix(2) {
            for u in preset.urls {
                if let raw = try? await httpFetch(urlStr: u, method: "GET", body: nil, headersJson: "") {
                    let parsed = parseSourcesJson(raw)
                    if !parsed.isEmpty {
                        anySuccess = true
                        for s in parsed where merged[s.bookSourceUrl] == nil {
                            merged[s.bookSourceUrl] = s
                            orderedKeys.append(s.bookSourceUrl)
                        }
                        break
                    }
                }
            }
        }
        guard anySuccess else {
            throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "所有预设书源拉取失败"])
        }
        let out = orderedKeys.compactMap { merged[$0] }
        saveSources(out)
        return out
    }

    func loadSavedImports() -> [LegadoSavedImport] {
        guard let data = try? Data(contentsOf: savedImportsFileURL),
              let list = try? JSONDecoder().decode([LegadoSavedImport].self, from: data) else {
            return []
        }
        return list.sorted { $0.updatedAt > $1.updatedAt }
    }

    private func saveSavedImports(_ list: [LegadoSavedImport]) {
        if let data = try? JSONEncoder().encode(list) {
            try? data.write(to: savedImportsFileURL, options: .atomic)
        }
    }

    func renameSavedImport(id: String, newName: String) -> [LegadoSavedImport] {
        let clean = newName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return loadSavedImports() }
        var list = loadSavedImports()
        for i in list.indices where list[i].id == id {
            list[i].name = clean
        }
        saveSavedImports(list)
        return list
    }

    func updateSavedImportConfig(id: String, newName: String, newJsonText: String) async throws -> [LegadoBookSource] {
        let parsed = await Task.detached(priority: .userInitiated) {
            Self.parseSourcesJsonStatic(newJsonText)
        }.value
        guard !parsed.isEmpty else {
            throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "未解析到有效书源 JSON"])
        }
        let cleanName = newName.trimmingCharacters(in: .whitespacesAndNewlines)
        let finalName = cleanName.isEmpty ? "自定义导入" : cleanName
        var list = loadSavedImports()
        var oldName: String?
        let now = Date().timeIntervalSince1970
        for i in list.indices where list[i].id == id {
            oldName = list[i].name
            list[i].name = finalName
            list[i].jsonText = newJsonText
            list[i].sourceCount = parsed.count
            list[i].updatedAt = now
        }
        let iURL = savedImportsFileURL
        let snapshot = list
        await Task.detached(priority: .userInitiated) {
            if let data = try? JSONEncoder().encode(snapshot) {
                try? data.write(to: iURL, options: .atomic)
            }
        }.value
        if let old = oldName, activeSourceName == old {
            saveSources(parsed)
            activeSourceName = finalName
        }
        return parsed
    }

    func updateSavedImportFromUrl(id: String, newName: String, newUrl: String) async throws -> [LegadoBookSource] {
        let cleanUrl = newUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard cleanUrl.hasPrefix("http://") || cleanUrl.hasPrefix("https://"),
              let url = URL(string: cleanUrl) else {
            throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "请输入有效的 http/https 订阅链接"])
        }
        let (raw, parsed): (String, [LegadoBookSource]) = try await Task.detached(priority: .userInitiated) {
            func fetchData(targetUrl: URL, timeout: TimeInterval) async throws -> Data {
                var req = URLRequest(url: targetUrl, timeoutInterval: timeout)
                req.httpMethod = "GET"
                req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148", forHTTPHeaderField: "User-Agent")
                req.setValue("application/json, text/plain, */*", forHTTPHeaderField: "Accept")
                let (data, resp) = try await URLSession.shared.data(for: req)
                if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
                    throw NSError(domain: "Legado", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"])
                }
                return data
            }
            let isGitHub = GitHubMirrorHelper.isGitHubUrl(cleanUrl)
            let data: Data
            if isGitHub {
                let candidates = GitHubMirrorHelper.buildFallbackMirrorURLs(cleanUrl) + [cleanUrl]
                var okData: Data?
                var lastErr: Error?
                for cStr in candidates {
                    guard let cUrl = URL(string: cStr) else { continue }
                    do {
                        okData = try await fetchData(targetUrl: cUrl, timeout: 60)
                        break
                    } catch let e {
                        lastErr = e
                    }
                }
                guard let valid = okData else {
                    throw lastErr ?? NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "GitHub 订阅下载失败"])
                }
                data = valid
            } else {
                data = try await fetchData(targetUrl: url, timeout: 60)
            }
            var text = ""
            if let utf8 = String(data: data, encoding: .utf8), !utf8.prefix(2048).lowercased().contains("charset=gb") {
                text = utf8
            } else {
                let cfEnc = CFStringEncodings.GB_18030_2000
                let nsEnc = CFStringConvertEncodingToNSStringEncoding(CFStringEncoding(cfEnc.rawValue))
                text = String(data: data, encoding: String.Encoding(rawValue: nsEnc)) ?? String(data: data, encoding: .utf8) ?? ""
            }
            if text.hasPrefix("\u{FEFF}") { text.removeFirst() }
            let list = Self.parseSourcesJsonStatic(text)
            guard !list.isEmpty else {
                throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "未解析到有效书源 JSON"])
            }
            return (text, list)
        }.value

        let cleanName = newName.trimmingCharacters(in: .whitespacesAndNewlines)
        let finalName = cleanName.isEmpty ? (url.host?.replacingOccurrences(of: "www.", with: "") ?? "订阅链接") : cleanName
        var list = loadSavedImports()
        var oldName: String?
        let now = Date().timeIntervalSince1970
        for i in list.indices where list[i].id == id {
            oldName = list[i].name
            list[i].name = finalName
            list[i].jsonText = raw
            list[i].sourceCount = parsed.count
            list[i].updatedAt = now
            list[i].sourceUrl = cleanUrl
        }
        let iURL = savedImportsFileURL
        let snapshot = list
        await Task.detached(priority: .userInitiated) {
            if let data = try? JSONEncoder().encode(snapshot) {
                try? data.write(to: iURL, options: .atomic)
            }
        }.value
        if let old = oldName, activeSourceName == old {
            saveSources(parsed)
            activeSourceName = finalName
        }
        return parsed
    }

    struct LegadoSubscriptionItem: Identifiable, Equatable {
        let id: String
        let isPreset: Bool
        let name: String
        let subtitle: String
        let savedImport: LegadoSavedImport?
        let preset: LegadoPresetSubscription?
    }

    private let deletedPresetsKey = "legado_deleted_presets_v1"
    private let subOrderKey = "legado_sub_order_v1"

    func getOrderedSubscriptions() -> [LegadoSubscriptionItem] {
        let deletedPresets = Set(UserDefaults.standard.stringArray(forKey: deletedPresetsKey) ?? [])
        let orderList = UserDefaults.standard.stringArray(forKey: subOrderKey) ?? []
        var orderIndex: [String: Int] = [:]
        for (idx, k) in orderList.enumerated() {
            orderIndex[k] = idx
        }

        let savedItems = loadSavedImports().map { imp in
            LegadoSubscriptionItem(
                id: "saved:\(imp.id)",
                isPreset: false,
                name: imp.name,
                subtitle: "\(imp.sourceCount) 条书源 · 本地导入",
                savedImport: imp,
                preset: nil
            )
        }
        let presetItems = Self.presetSubscriptions
            .filter { !deletedPresets.contains($0.name) }
            .map { preset in
                LegadoSubscriptionItem(
                    id: "preset:\(preset.name)",
                    isPreset: true,
                    name: preset.name,
                    subtitle: "默认订阅源",
                    savedImport: nil,
                    preset: preset
                )
            }

        let all = savedItems + presetItems
        if orderIndex.isEmpty { return all }
        let newSaved = all.filter { !$0.isPreset && orderIndex[$0.id] == nil }
        let orderedExisting = all.filter { orderIndex[$0.id] != nil }
            .sorted { (orderIndex[$0.id] ?? Int.max) < (orderIndex[$1.id] ?? Int.max) }
        let newPresets = all.filter { $0.isPreset && orderIndex[$0.id] == nil }
        return newSaved + orderedExisting + newPresets
    }

    func saveSubscriptionOrder(_ ids: [String]) {
        UserDefaults.standard.set(ids, forKey: subOrderKey)
    }

    func deletePresetSubscription(name: String) {
        var cur = Set(UserDefaults.standard.stringArray(forKey: deletedPresetsKey) ?? [])
        cur.insert(name)
        UserDefaults.standard.set(Array(cur), forKey: deletedPresetsKey)
    }

    func deleteSavedImport(id: String) -> [LegadoSavedImport] {
        let list = loadSavedImports().filter { $0.id != id }
        saveSavedImports(list)
        return list
    }

    func activateSavedImport(_ item: LegadoSavedImport) throws -> [LegadoBookSource] {
        let parsed = parseSourcesJson(item.jsonText)
        guard !parsed.isEmpty else {
            throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "该订阅内无有效书源"])
        }
        saveSources(parsed)
        return parsed
    }

    func importSourcesFromUrl(_ urlStr: String, importName: String? = nil) async throws -> [LegadoBookSource] {
        let cleanUrl = urlStr.trimmingCharacters(in: .whitespacesAndNewlines)
        guard cleanUrl.hasPrefix("http://") || cleanUrl.hasPrefix("https://") else {
            throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "请输入有效的 http/https 订阅链接"])
        }
        guard let url = URL(string: cleanUrl) else {
            throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "订阅链接格式无效"])
        }
        let trimmedName = importName?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let fallbackName = !trimmedName.isEmpty ? trimmedName : (url.host?.replacingOccurrences(of: "www.", with: "") ?? "订阅链接")

        let (raw, parsed): (String, [LegadoBookSource]) = try await Task.detached(priority: .userInitiated) {
            func fetchData(targetUrl: URL, timeout: TimeInterval) async throws -> Data {
                var req = URLRequest(url: targetUrl, timeoutInterval: timeout)
                req.httpMethod = "GET"
                req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148", forHTTPHeaderField: "User-Agent")
                req.setValue("application/json, text/plain, */*", forHTTPHeaderField: "Accept")
                let (data, resp) = try await URLSession.shared.data(for: req)
                if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
                    throw NSError(domain: "Legado", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"])
                }
                return data
            }

            let isGitHub = GitHubMirrorHelper.isGitHubUrl(cleanUrl)
            let data: Data
            if isGitHub {
                let candidates = GitHubMirrorHelper.buildFallbackMirrorURLs(cleanUrl) + [cleanUrl]
                var okData: Data?
                var lastErr: Error?
                for cStr in candidates {
                    guard let cUrl = URL(string: cStr) else { continue }
                    do {
                        okData = try await fetchData(targetUrl: cUrl, timeout: 60)
                        break
                    } catch let e {
                        lastErr = e
                    }
                }
                guard let valid = okData else {
                    throw lastErr ?? NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "GitHub 订阅下载失败"])
                }
                data = valid
            } else {
                data = try await fetchData(targetUrl: url, timeout: 60)
            }
            var text = ""
            if let utf8 = String(data: data, encoding: .utf8), !utf8.prefix(2048).lowercased().contains("charset=gb") {
                text = utf8
            } else {
                let cfEnc = CFStringEncodings.GB_18030_2000
                let nsEnc = CFStringConvertEncodingToNSStringEncoding(CFStringEncoding(cfEnc.rawValue))
                text = String(data: data, encoding: String.Encoding(rawValue: nsEnc)) ?? String(data: data, encoding: .utf8) ?? ""
            }
            if text.hasPrefix("\u{FEFF}") { text.removeFirst() }
            let list = Self.parseSourcesJsonStatic(text)
            guard !list.isEmpty else {
                throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "未解析到有效书源 JSON"])
            }
            return (text, list)
        }.value

        return try await commitImportedSources(rawText: raw, parsed: parsed, importName: fallbackName, sourceUrl: cleanUrl)
    }

    private func commitImportedSources(rawText: String, parsed: [LegadoBookSource], importName: String, sourceUrl: String = "") async throws -> [LegadoBookSource] {
        let sURL = sourcesFileURL
        let iURL = savedImportsFileURL
        let existingImports = loadSavedImports()
        let now = Date().timeIntervalSince1970
        let newImport = LegadoSavedImport(
            id: UUID().uuidString,
            name: importName,
            jsonText: rawText,
            sourceCount: parsed.count,
            updatedAt: now,
            sourceUrl: sourceUrl
        )
        var updatedImports = existingImports
        updatedImports.insert(newImport, at: 0)
        await Task.detached(priority: .userInitiated) {
            if let sData = try? JSONEncoder().encode(parsed) {
                try? sData.write(to: sURL, options: .atomic)
            }
            if let iData = try? JSONEncoder().encode(updatedImports) {
                try? iData.write(to: iURL, options: .atomic)
            }
        }.value
        return parsed
    }

    func importSourcesFromText(_ text: String, importName: String? = nil) throws -> [LegadoBookSource] {
        let parsed = parseSourcesJson(text)
        guard !parsed.isEmpty else {
            throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "未解析到有效书源 JSON"])
        }
        saveSources(parsed)
        let now = Date().timeIntervalSince1970
        let cleanName: String
        if let n = importName?.trimmingCharacters(in: .whitespacesAndNewlines), !n.isEmpty {
            cleanName = n
        } else {
            let f = DateFormatter()
            f.dateFormat = "MM-dd HH:mm"
            cleanName = "自定义导入 (\(f.string(from: Date())))"
        }
        var current = loadSavedImports()
        current.insert(
            LegadoSavedImport(
                id: UUID().uuidString,
                name: cleanName,
                jsonText: text,
                sourceCount: parsed.count,
                updatedAt: now
            ),
            at: 0
        )
        saveSavedImports(current)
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

    func fetchHotRank(boardKey: String = "yuepiao") async -> [LegadoHotRankBook] {
        let urlStr: String
        switch boardKey {
        case "hotsales":
            urlStr = "https://www.qidian.com/rank/hotsales/"
        case "recom":
            urlStr = "https://www.qidian.com/rank/recom/"
        default:
            urlStr = "https://www.qidian.com/rank/yuepiao/"
        }
        if let html = try? await httpFetch(urlStr: urlStr, method: "GET", body: nil, headersJson: "") {
            let parsed = parseQidianRankHtml(html)
            if !parsed.isEmpty { return parsed }
        }
        return fallbackHotRankBooks(boardKey: boardKey)
    }

    private func parseQidianRankHtml(_ html: String) -> [LegadoHotRankBook] {
        guard let blockRegex = try? NSRegularExpression(
            pattern: "<li[^>]*>([\\s\\S]*?)</li>",
            options: [.caseInsensitive]
        ) else { return [] }
        let matches = blockRegex.matches(in: html, range: NSRange(html.startIndex..., in: html))
            .filter { m in
                guard let r = Range(m.range(at: 1), in: html) else { return false }
                return html[r].localizedCaseInsensitiveContains("book-mid-info")
            }
        if matches.isEmpty { return [] }
        var results: [LegadoHotRankBook] = []
        for (idx, m) in matches.prefix(20).enumerated() {
            guard let r = Range(m.range(at: 1), in: html) else { continue }
            let block = String(html[r])
            let href = firstMatch(in: block, pattern: "<h[24][^>]*>\\s*<a[^>]*href=\"([^\"]*)\"") ?? ""
            let title = stripHtml(firstMatch(in: block, pattern: "<h[24][^>]*>\\s*<a[^>]*>([\\s\\S]*?)</a>") ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !title.isEmpty else { continue }
            let imgSrc = firstMatch(in: block, pattern: "<img[^>]*?(?:data-original|src)=\"([^\"]+)\"") ?? ""
            let bid = firstMatch(in: href, pattern: "/(?:book|info)/(\\d+)") ?? firstMatch(in: block, pattern: "data-bid=\"(\\d+)\"")
            var coverUrl: String
            if imgSrc.hasPrefix("//") {
                coverUrl = "https:\(imgSrc)"
            } else if imgSrc.hasPrefix("http") {
                coverUrl = imgSrc
            } else if let bid {
                coverUrl = "https://bookcover.yuewen.com/qdbimg/349573/\(bid)/150"
            } else {
                coverUrl = ""
            }
            let author = stripHtml(firstMatch(in: block, pattern: "<a[^>]*class=\"name\"[^>]*>([\\s\\S]*?)</a>") ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let category = stripHtml(firstMatch(in: block, pattern: "<a[^>]*data-eid=\"qd_C4[12]\"[^>]*>([\\s\\S]*?)</a>") ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let intro = stripHtml(firstMatch(in: block, pattern: "<p[^>]*class=\"intro\"[^>]*>([\\s\\S]*?)</p>") ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            results.append(LegadoHotRankBook(rank: idx + 1, title: title, author: author, category: category, intro: intro, coverUrl: coverUrl))
        }
        return results
    }

    private func firstMatch(in text: String, pattern: String) -> String? {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]),
              let m = regex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)),
              let r = Range(m.range(at: 1), in: text) else { return nil }
        return String(text[r])
    }

    private func fallbackHotRankBooks(boardKey: String) -> [LegadoHotRankBook] {
        switch boardKey {
        case "hotsales":
            return [
                LegadoHotRankBook(rank: 1, title: "神宠供应商", author: "轻泉流响", category: "轻小说", intro: "海洋纪元，人类与变异海兽共存。", coverUrl: ""),
                LegadoHotRankBook(rank: 2, title: "玄鉴仙族", author: "季越人", category: "仙侠", intro: "陆江仙残魂附在青灰色铜镜上，开启家族修仙路。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1036370336/150"),
                LegadoHotRankBook(rank: 3, title: "没钱修什么仙？", author: "熊狼狗", category: "仙侠", intro: "少年逆境崛起，誓要踏上仙途巅峰。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1038467367/150"),
                LegadoHotRankBook(rank: 4, title: "夜无疆", author: "辰东", category: "玄幻", intro: "那一天太阳落下再也没有升起。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1039604542/150"),
                LegadoHotRankBook(rank: 5, title: "让仙门再次伟大", author: "鹤守月满池", category: "玄幻", intro: "王平成为修士后的修仙日常与吐槽之路。", coverUrl: ""),
                LegadoHotRankBook(rank: 6, title: "原来我是仙道天骄", author: "醋六香", category: "仙侠", intro: "陈拙考入炼丹职业技术学院，开启意外修仙之旅。", coverUrl: ""),
                LegadoHotRankBook(rank: 7, title: "剑烛大荒", author: "爱潜水的乌贼", category: "玄幻", intro: "烛龙、相柳、肥遗……大荒神兽与剑修之路。", coverUrl: ""),
                LegadoHotRankBook(rank: 8, title: "武道！", author: "田隶", category: "玄幻", intro: "李修文穿越香海，在江湖余温中走出高武之路。", coverUrl: ""),
                LegadoHotRankBook(rank: 9, title: "诡秘之主", author: "爱潜水的乌贼", category: "玄幻", intro: "蒸汽与机械的浪潮中，谁能触及非凡？", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1010868264/150"),
                LegadoHotRankBook(rank: 10, title: "重生高考前99天", author: "柳岸花又明", category: "都市", intro: "陈着重生高三那年，开启全新人生。", coverUrl: ""),
                LegadoHotRankBook(rank: 11, title: "神秘复苏", author: "佛前献花", category: "悬疑", intro: "一张诡异的羊皮卷，一只窥视黑暗的眼睛。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1012237441/150"),
                LegadoHotRankBook(rank: 12, title: "元始法则", author: "飞天鱼", category: "玄幻", intro: "星空中的道城，修行最初的萌芽之地。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1036675602/150")
            ]
        case "recom":
            return [
                LegadoHotRankBook(rank: 1, title: "夜无疆", author: "辰东", category: "玄幻", intro: "那一天太阳落下再也没有升起。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1039604542/150"),
                LegadoHotRankBook(rank: 2, title: "神宠供应商", author: "轻泉流响", category: "轻小说", intro: "海洋纪元，人类与变异海兽共存。", coverUrl: ""),
                LegadoHotRankBook(rank: 3, title: "剑烛大荒", author: "爱潜水的乌贼", category: "玄幻", intro: "烛龙、相柳、肥遗……大荒神兽与剑修之路。", coverUrl: ""),
                LegadoHotRankBook(rank: 4, title: "玄鉴仙族", author: "季越人", category: "仙侠", intro: "陆江仙残魂附在青灰色铜镜上，开启家族修仙路。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1036370336/150"),
                LegadoHotRankBook(rank: 5, title: "异度旅社", author: "远瞳", category: "科幻", intro: "在日常之下，在理性尽头，探索熟悉世界之外的风景。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1039491343/150"),
                LegadoHotRankBook(rank: 6, title: "诡秘之主", author: "爱潜水的乌贼", category: "玄幻", intro: "蒸汽与机械的浪潮中，谁能触及非凡？", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1010868264/150"),
                LegadoHotRankBook(rank: 7, title: "廓晋", author: "榴弹怕水", category: "历史", intro: "既至东晋十六国，当中流击水，矢志北伐。", coverUrl: ""),
                LegadoHotRankBook(rank: 8, title: "无人死寂", author: "滚开", category: "仙侠", intro: "万物死寂即将到来，觉醒宿慧应对层层劫难。", coverUrl: ""),
                LegadoHotRankBook(rank: 9, title: "青山", author: "会说话的肘子", category: "玄幻", intro: "当今名利已斩天下九分侠气，这是最后一分侠气的故事。", coverUrl: ""),
                LegadoHotRankBook(rank: 10, title: "临圣", author: "卖报小郎君", category: "仙侠", intro: "这天下谁在执棋，谁在局里？", coverUrl: ""),
                LegadoHotRankBook(rank: 11, title: "千秋契", author: "姬叉", category: "仙侠", intro: "拜入最强女修门下，与通讯玉符对面的妹妹相见。", coverUrl: ""),
                LegadoHotRankBook(rank: 12, title: "北望江山", author: "孤独麦客", category: "历史", intro: "现代人来到元朝末年，在乱世中艰难挣扎。", coverUrl: "")
            ]
        default:
            return [
                LegadoHotRankBook(rank: 1, title: "神宠供应商", author: "轻泉流响", category: "轻小说", intro: "海洋纪元，人类与变异海兽共存。", coverUrl: ""),
                LegadoHotRankBook(rank: 2, title: "玄鉴仙族", author: "季越人", category: "仙侠", intro: "陆江仙残魂附在青灰色铜镜上，开启家族修仙路。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1036370336/150"),
                LegadoHotRankBook(rank: 3, title: "夜无疆", author: "辰东", category: "玄幻", intro: "那一天太阳落下再也没有升起。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1039604542/150"),
                LegadoHotRankBook(rank: 4, title: "诡秘之主", author: "爱潜水的乌贼", category: "玄幻", intro: "蒸汽与机械的浪潮中，谁能触及非凡？", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1010868264/150"),
                LegadoHotRankBook(rank: 5, title: "请勿高考时渡劫", author: "最白的乌鸦", category: "都市", intro: "妖魔鬼怪与修士藏在现代社会，享受科技便利。", coverUrl: ""),
                LegadoHotRankBook(rank: 6, title: "让仙门再次伟大", author: "鹤守月满池", category: "玄幻", intro: "王平成为修士后的修仙日常与吐槽之路。", coverUrl: ""),
                LegadoHotRankBook(rank: 7, title: "没钱修什么仙？", author: "熊狼狗", category: "仙侠", intro: "少年逆境崛起，誓要踏上仙途巅峰。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1038467367/150"),
                LegadoHotRankBook(rank: 8, title: "剑烛大荒", author: "爱潜水的乌贼", category: "玄幻", intro: "烛龙、相柳、肥遗……大荒神兽与剑修之路。", coverUrl: ""),
                LegadoHotRankBook(rank: 9, title: "异度旅社", author: "远瞳", category: "科幻", intro: "在日常之下，在理性尽头，探索熟悉世界之外的风景。", coverUrl: "https://bookcover.yuewen.com/qdbimg/349573/1039491343/150"),
                LegadoHotRankBook(rank: 10, title: "1984：从川菜馆开始", author: "轻语江湖", category: "都市", intro: "美食博主重生1984，接盘破产川菜馆的烟火日常。", coverUrl: ""),
                LegadoHotRankBook(rank: 11, title: "廓晋", author: "榴弹怕水", category: "历史", intro: "既至东晋十六国，当中流击水，矢志北伐。", coverUrl: ""),
                LegadoHotRankBook(rank: 12, title: "有仙则名", author: "金色茉莉花", category: "轻小说", intro: "看见灵气与会发光的树，开启都市修道奇遇。", coverUrl: "")
            ]
        }
    }


    func getMaxConcurrentDownloads() -> Int {
        let v = UserDefaults.standard.integer(forKey: "legado_max_concurrent_downloads")
        return v > 0 ? min(8, max(1, v)) : 3
    }

    func setMaxConcurrentDownloads(_ value: Int) {
        UserDefaults.standard.set(max(1, min(8, value)), forKey: "legado_max_concurrent_downloads")
    }

    func getSearchThreads() -> Int {
        let v = UserDefaults.standard.integer(forKey: "legado_search_threads")
        return (v >= 1 && v <= 256) ? v : 16
    }

    func setSearchThreads(_ value: Int) {
        UserDefaults.standard.set(max(1, min(256, value)), forKey: "legado_search_threads")
    }

    func getSearchHistory() -> [String] {
        UserDefaults.standard.stringArray(forKey: "legado_search_history_v1") ?? []
    }

    @discardableResult
    func addSearchHistory(_ query: String) -> [String] {
        let clean = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return getSearchHistory() }
        var list = getSearchHistory().filter { $0.caseInsensitiveCompare(clean) != .orderedSame }
        list.insert(clean, at: 0)
        if list.count > 30 { list = Array(list.prefix(30)) }
        UserDefaults.standard.set(list, forKey: "legado_search_history_v1")
        return list
    }

    @discardableResult
    func removeSearchHistory(_ query: String) -> [String] {
        let list = getSearchHistory().filter { $0 != query }
        UserDefaults.standard.set(list, forKey: "legado_search_history_v1")
        return list
    }

    func searchAllEnabled(sources: [LegadoBookSource], keyword: String, maxSources: Int = 256, threads: Int? = nil) async -> [LegadoSearchBook] {
        let q = keyword.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return [] }
        let usable = sources.filter {
            $0.enabled &&
                !$0.searchUrl.isEmpty &&
                $0.bookSourceUrl.lowercased().hasPrefix("https://") &&
                !$0.searchUrl.localizedCaseInsensitiveContains("@js:") &&
                !$0.searchUrl.localizedCaseInsensitiveContains("<js>") &&
                !$0.ruleSearch.bookList.localizedCaseInsensitiveContains("@js:") &&
                !$0.ruleSearch.bookList.localizedCaseInsensitiveContains("<js>")
        }
        let pool = usable.isEmpty ? sources.filter { $0.enabled && !$0.searchUrl.isEmpty } : usable
        let candidates = Array(pool.prefix(maxSources))
        let limit = max(1, min(256, threads ?? getSearchThreads()))
        let raw = await withTaskGroup(of: [LegadoSearchBook].self) { group in
            var idx = 0
            while idx < min(limit, candidates.count) {
                let src = candidates[idx]
                group.addTask {
                    (try? await self.searchSingleSource(src, keyword: q)) ?? []
                }
                idx += 1
            }
            var combined: [LegadoSearchBook] = []
            while let batch = await group.next() {
                combined.append(contentsOf: batch)
                if idx < candidates.count {
                    let nextSrc = candidates[idx]
                    group.addTask {
                        (try? await self.searchSingleSource(nextSrc, keyword: q)) ?? []
                    }
                    idx += 1
                }
            }
            return combined
        }
        let stripSet = CharacterSet.whitespacesAndNewlines.union(.punctuationCharacters)
        let normQ = q.lowercased().components(separatedBy: stripSet).joined()
        var seen = Set<String>()
        var scored: [(LegadoSearchBook, Int)] = []
        for book in raw {
            let dedupKey = "\(book.name)|\(book.sourceUrl)"
            if seen.contains(dedupKey) { continue }
            let normName = book.name.lowercased().components(separatedBy: stripSet).joined()
            let normAuthor = book.author.lowercased().components(separatedBy: stripSet).joined()
            let score: Int
            if normName == normQ { score = 4 }
            else if normName.contains(normQ) { score = 3 }
            else if normAuthor.contains(normQ) { score = 2 }
            else if normQ.count >= 2 && normQ.allSatisfy({ normName.contains($0) }) { score = 1 }
            else if book.sourceUrl.contains("ixdzs8.com") { score = 1 }
            else { score = 0 }
            if score > 0 {
                seen.insert(dedupKey)
                scored.append((book, score))
            }
        }
        func isUsableCoverUrl(_ url: String) -> Bool {
            let low = url.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            guard low.hasPrefix("http") else { return false }
            let bad = ["nopic", "nocover", "noimg", "no_cover", "default_cover", "blank.gif", "spacer", "loading.gif", ".svg"]
            return !bad.contains(where: { low.contains($0) })
        }
        var bestCoverByTitle: [String: String] = [:]
        for (b, _) in scored where isUsableCoverUrl(b.coverUrl) {
            let nk = b.name.lowercased().components(separatedBy: stripSet).joined()
            if !nk.isEmpty && bestCoverByTitle[nk] == nil {
                bestCoverByTitle[nk] = b.coverUrl
            }
        }
        return scored.sorted {
            if $0.1 != $1.1 { return $0.1 > $1.1 }
            return $0.0.name.count < $1.0.name.count
        }.map { pair in
            var b = pair.0
            if !isUsableCoverUrl(b.coverUrl) {
                let nk = b.name.lowercased().components(separatedBy: stripSet).joined()
                b.coverUrl = bestCoverByTitle[nk] ?? ""
            }
            return b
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
        let html: String
        if source.bookSourceUrl.contains("ixdzs8.com") && method == "GET" {
            html = try await httpFetchIxdzs8(urlStr: urlStr, headersJson: source.header)
        } else {
            html = try await httpFetch(urlStr: urlStr, method: method, body: body, headersJson: source.header)
        }
        if source.bookSourceUrl.contains("ixdzs8.com") {
            return parseIxdzs8BookList(html: html, source: source, baseUrl: urlStr)
        }
        return parseBookList(html: html, source: source, baseUrl: urlStr)
    }

    func fetchExploreBooks(source: LegadoBookSource, categoryUrl: String) async -> [LegadoSearchBook] {
        let (rawUrl, _) = splitUrlAndOptions(categoryUrl)
        let urlStr = resolveUrl(base: source.bookSourceUrl, rel: rawUrl.replacingOccurrences(of: "{{page}}", with: "1"))
        let htmlOpt: String?
        if source.bookSourceUrl.contains("ixdzs8.com") {
            htmlOpt = try? await httpFetchIxdzs8(urlStr: urlStr, headersJson: source.header)
        } else {
            htmlOpt = try? await httpFetch(urlStr: urlStr, method: "GET", body: nil, headersJson: source.header)
        }
        guard let html = htmlOpt else {
            return []
        }
        if source.bookSourceUrl.contains("ixdzs8.com") {
            return parseIxdzs8BookList(html: html, source: source, baseUrl: urlStr)
        }
        return parseBookList(html: html, source: source, baseUrl: urlStr)
    }

    func fetchBookDetailAndToc(source: LegadoBookSource, book: LegadoSearchBook) async -> (book: LegadoSearchBook, toc: [LegadoTocChapter]) {
        let (cleanBookUrl, bookOpts) = splitUrlAndOptions(book.bookUrl)
        let resolvedBookUrl = resolveUrl(base: source.bookSourceUrl, rel: cleanBookUrl)
        let bookMethod = ((bookOpts?["method"] as? String) ?? "GET").uppercased()
        let bookBody = bookOpts?["body"] as? String
        let detailHtmlOpt: String?
        if resolvedBookUrl.hasPrefix("http") {
            if source.bookSourceUrl.contains("ixdzs8.com") || resolvedBookUrl.contains("ixdzs8.com") {
                detailHtmlOpt = try? await httpFetchIxdzs8(urlStr: resolvedBookUrl, headersJson: source.header)
            } else {
                detailHtmlOpt = try? await httpFetch(urlStr: resolvedBookUrl, method: bookMethod == "POST" ? "POST" : "GET", body: bookBody, headersJson: source.header)
            }
        } else {
            detailHtmlOpt = nil
        }
        guard resolvedBookUrl.hasPrefix("http"), var html = detailHtmlOpt else {
            return (book, [])
        }
        let parsedAuthor = evaluateRuleText(html: html, rule: source.ruleBookInfo.author)
        let author = !parsedAuthor.isEmpty ? parsedAuthor : (extractMetaContent(html, key: "og:novel:author") ?? book.author)
        let parsedIntro = evaluateRuleText(html: html, rule: source.ruleBookInfo.intro)
        let intro = !parsedIntro.isEmpty ? parsedIntro : (extractMetaContent(html, key: "og:description") ?? extractMetaContent(html, key: "description") ?? book.intro)
        let rawCover = evaluateRuleText(html: html, rule: source.ruleBookInfo.coverUrl)
        let resolvedCover = resolveUrl(base: resolvedBookUrl, rel: !rawCover.isEmpty ? rawCover : (extractMetaContent(html, key: "og:image") ?? ""))
        let cover = !resolvedCover.isEmpty ? resolvedCover : book.coverUrl
        let parsedLast = evaluateRuleText(html: html, rule: source.ruleBookInfo.lastChapter)
        let lastChapter = !parsedLast.isEmpty ? parsedLast : (extractMetaContent(html, key: "og:novel:latest_chapter_name") ?? book.lastChapter)

        let updatedBook = LegadoSearchBook(
            name: book.name,
            author: author,
            bookUrl: book.bookUrl,
            coverUrl: cover,
            intro: intro,
            lastChapter: lastChapter,
            sourceName: book.sourceName,
            sourceUrl: book.sourceUrl
        )

        var tocBase = resolvedBookUrl
        let infoToc = source.ruleBookInfo.tocUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        if !infoToc.isEmpty {
            let (cleanNext, _) = splitUrlAndOptions(evaluateRuleText(html: html, rule: infoToc))
            if !cleanNext.isEmpty {
                let resolved = resolveUrl(base: resolvedBookUrl, rel: cleanNext)
                if resolved != resolvedBookUrl, resolved.hasPrefix("http"),
                   let nextHtml = try? await httpFetch(urlStr: resolved, method: "GET", body: nil, headersJson: source.header) {
                    tocBase = resolved
                    html = nextHtml
                }
            }
        }
        if source.bookSourceUrl.contains("ixdzs8.com") || resolvedBookUrl.contains("ixdzs8.com") {
            let ixdzsChapters = await fetchIxdzs8Toc(bookUrl: resolvedBookUrl, pageHtml: html)
            if !ixdzsChapters.isEmpty {
                return (updatedBook, ixdzsChapters)
            }
        }
        var chapters = await fetchAllTocPages(firstHtml: html, firstUrl: tocBase, source: source)
        if chapters.isEmpty {
            if let fallbackRel = firstMatch(in: html, pattern: #"<a\b[^>]*href=["']([^"']+)["'][^>]*>\s*(?:查看全部章节|全部章节|章节目录|完整目录|展开全部|更多章节|全部目录|目录)\s*</a>"#) {
                let fallbackUrl = resolveUrl(base: tocBase, rel: fallbackRel)
                if fallbackUrl.hasPrefix("http"), fallbackUrl != tocBase,
                   let nextHtml = try? await httpFetch(urlStr: fallbackUrl, method: "GET", body: nil, headersJson: source.header) {
                    chapters = await fetchAllTocPages(firstHtml: nextHtml, firstUrl: fallbackUrl, source: source)
                }
            }
        }
        return (updatedBook, chapters)
    }


    private func extractChaptersFromHtml(_ html: String, baseUrl: String, source: LegadoBookSource, seen: inout Set<String>) -> [LegadoTocChapter] {
        let rawListRule = source.ruleToc.chapterList.trimmingCharacters(in: .whitespacesAndNewlines)
        let isReversed = rawListRule.hasPrefix("-")
        let listRule = rawListRule.trimmingCharacters(in: CharacterSet(charactersIn: "-+")).trimmingCharacters(in: .whitespacesAndNewlines)
        let items = !listRule.isEmpty ? selectHtmlBlocks(html: html, rule: listRule) : []
        var out: [LegadoTocChapter] = []
        for item in items {
            var title = evaluateRuleText(html: item, rule: source.ruleToc.chapterName)
            if title.isEmpty { title = stripHtml(item) }
            var href = evaluateRuleText(html: item, rule: source.ruleToc.chapterUrl)
            if href.isEmpty { href = extractAttr(item, attr: "href") }
            let url = resolveUrl(base: baseUrl, rel: href)
            if !title.isEmpty && url.hasPrefix("http") && !seen.contains(url) {
                seen.insert(url)
                out.append(LegadoTocChapter(title: title, url: url))
            }
        }
        if !out.isEmpty {
            return isReversed ? out.reversed() : out
        }
        // 兜底：常见目录容器与章节链接特征提取
        let containerSelectors = ["#list a", ".listmain a", "#chapterlist a", ".chapter-list a", ".zjlist a", "#catalog a", ".mulu a", ".dir a"]
        var fallbackAnchors: [String] = []
        for sel in containerSelectors {
            let found = selectHtmlBlocks(html: html, rule: sel)
            if found.count >= 3 {
                fallbackAnchors = found
                break
            }
        }
        if fallbackAnchors.isEmpty {
            let allAnchors = regexMatches(html, pattern: #"<a\b[^>]*href=["'][^"']+["'][^>]*>[\s\S]*?</a>"#)
            let matched = allAnchors.filter { a in
                let t = stripHtml(a).trimmingCharacters(in: .whitespacesAndNewlines)
                let h = extractAttr(a, attr: "href").lowercased()
                guard !t.isEmpty, !h.hasPrefix("javascript:"), !h.hasPrefix("#") else { return false }
                return t.range(of: #"^(?:第[0-9零一二三四五六七八九十百千万两]+[章节回话卷集]|\d+[.、\s]|正文\s|番外|序章|楔子)"#, options: .regularExpression) != nil
            }
            if !matched.isEmpty {
                for a in matched {
                    let t = stripHtml(a).trimmingCharacters(in: .whitespacesAndNewlines)
                    let u = resolveUrl(base: baseUrl, rel: extractAttr(a, attr: "href"))
                    if !t.isEmpty && u.hasPrefix("http") && !seen.contains(u) {
                        seen.insert(u)
                        out.append(LegadoTocChapter(title: t, url: u))
                    }
                }
                return out
            }
            fallbackAnchors = allAnchors
        }
        let skipTitles: Set<String> = ["首页", "书架", "我的书架", "加入书架", "上一页", "下一页", "上一章", "下一章", "目录", "返回目录", "报错", "推荐", "投票", "登录", "注册", "历史记录", "最新章节"]
        for item in fallbackAnchors {
            let title = stripHtml(item).trimmingCharacters(in: .whitespacesAndNewlines)
            let href = extractAttr(item, attr: "href")
            let url = resolveUrl(base: baseUrl, rel: href)
            if title.count >= 2 && title.count <= 80 && !skipTitles.contains(title) && url.hasPrefix("http") && !seen.contains(url) {
                seen.insert(url)
                out.append(LegadoTocChapter(title: title, url: url))
            }
        }
        return isReversed ? out.reversed() : out
    }

    private func chineseNumeralToInt(_ raw: String) -> Int? {
        let map: [Character: Int] = [
            "零": 0, "〇": 0,
            "一": 1, "壹": 1,
            "二": 2, "两": 2, "贰": 2,
            "三": 3, "叁": 3,
            "四": 4, "肆": 4,
            "五": 5, "伍": 5,
            "六": 6, "陆": 6,
            "七": 7, "柒": 7,
            "八": 8, "捌": 8,
            "九": 9, "玖": 9
        ]
        let unitMap: [Character: Int] = ["十": 10, "拾": 10, "百": 100, "佰": 100, "千": 1000, "仟": 1000, "万": 10000]
        var total = 0
        var section = 0
        var num = 0
        var hasDigit = false
        for ch in raw {
            if let d = map[ch] {
                num = d
                hasDigit = true
            } else if let u = unitMap[ch] {
                hasDigit = true
                if u == 10000 {
                    section = (section + num) * 10000
                    total += section
                    section = 0
                    num = 0
                } else {
                    let v = (num == 0 && u == 10) ? 1 : num
                    section += v * u
                    num = 0
                }
            } else {
                return nil
            }
        }
        return hasDigit ? (total + section + num) : nil
    }

    private func parseChapterNumber(_ title: String) -> Int? {
        let t = title.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.isEmpty { return nil }
        if let m = firstMatch(in: t, pattern: "第\\s*(\\d+)\\s*[章节回卷集幕篇话]"), let v = Int(m) {
            return v
        }
        if let m = firstMatch(in: t, pattern: "(?i)(?:Chapter|Ch\\.?)\\s*(\\d+)"), let v = Int(m) {
            return v
        }
        if let m = firstMatch(in: t, pattern: "第\\s*([零〇一二两三四五六七八九十百千万壹贰叁肆伍陆柒捌玖拾佰仟]+)\\s*[章节回卷集幕篇话]"),
           let v = chineseNumeralToInt(m) {
            return v
        }
        if let m = firstMatch(in: t, pattern: "^(\\d{1,5})(?:[\\.、:\\s\\-]|$)"), let v = Int(m) {
            return v
        }
        return nil
    }

    private func normalizeTocOrder(_ chapters: [LegadoTocChapter]) -> [LegadoTocChapter] {
        guard chapters.count >= 4 else { return chapters }
        let nums = chapters.map { parseChapterNumber($0.title) }
        let numbered = nums.enumerated().compactMap { idx, n -> (Int, Int)? in
            guard let n, n > 0 else { return nil }
            return (idx, n)
        }
        guard numbered.count >= 4 else { return chapters }

        var asc = 0
        var desc = 0
        for i in 1..<numbered.count {
            let prev = numbered[i - 1].1
            let curr = numbered[i].1
            if curr > prev { asc += 1 }
            else if curr < prev { desc += 1 }
        }

        // 情况 A：整本目录完全倒序（如 第500章 -> 第499章 -> ... -> 第1章）
        if desc > asc * 2 && numbered.first!.1 > numbered.last!.1 {
            return Array(chapters.reversed())
        }

        // 情况 B：顶部混入倒序“最新章节”块，紧接着才是 第1章 -> 第2章...
        if numbered.first!.1 > 20 {
            let maxPrefixScan = min(25, chapters.count - 3)
            for k in 1...maxPrefixScan {
                if let nk = nums[k], nk >= 1 && nk <= 5 {
                    var tailAsc = 0
                    var tailDesc = 0
                    var prevTail: Int? = nil
                    for j in k..<chapters.count {
                        guard let nj = nums[j], nj > 0 else { continue }
                        if let p = prevTail {
                            if nj > p { tailAsc += 1 }
                            else if nj < p { tailDesc += 1 }
                        }
                        prevTail = nj
                    }
                    if tailAsc >= 3 && tailAsc > tailDesc * 2 {
                        let tailUrls = Set(chapters[k...].map { $0.url })
                        let prefixRemaining = chapters[0..<k].filter { !tailUrls.contains($0.url) }
                        if prefixRemaining.isEmpty {
                            return Array(chapters[k...])
                        } else {
                            return Array(chapters[k...]) + Array(prefixRemaining.reversed())
                        }
                    }
                }
            }
        }
        return chapters
    }

    private func extractNextTocUrls(_ html: String, baseUrl: String, source: LegadoBookSource) -> [String] {
        let nextRule = source.ruleToc.nextTocUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        var found: [String] = []
        if !nextRule.isEmpty {
            if let atIdx = nextRule.lastIndex(of: "@") {
                let ruleBase = String(nextRule[..<atIdx])
                let attrPart = String(nextRule[nextRule.index(after: atIdx)...]).lowercased()
                let blocks = !ruleBase.isEmpty ? selectHtmlBlocks(html: html, rule: ruleBase) : []
                if blocks.count > 1 {
                    for b in blocks {
                        let raw: String
                        if attrPart == "href" { raw = extractAttr(b, attr: "href") }
                        else if attrPart == "value" { raw = extractAttr(b, attr: "value") }
                        else { raw = evaluateRuleText(html: b, rule: nextRule) }
                        let u = resolveUrl(base: baseUrl, rel: raw)
                        if u.hasPrefix("http") && !found.contains(u) { found.append(u) }
                    }
                }
            }
            if found.isEmpty {
                let singleRaw = evaluateRuleText(html: html, rule: nextRule)
                for part in singleRaw.components(separatedBy: CharacterSet(charactersIn: "\n, ")) {
                    let u = resolveUrl(base: baseUrl, rel: part.trimmingCharacters(in: .whitespacesAndNewlines))
                    if u.hasPrefix("http") && !found.contains(u) { found.append(u) }
                }
            }
        }
        if found.isEmpty {
            let nextHref = firstMatch(in: html, pattern: #"<a\b[^>]*href=["']([^"']+)["'][^>]*>\s*(?:下一页|下页|下一頁|后一页|Next|&gt;|>)\s*</a>"#)
                ?? firstMatch(in: html, pattern: #"<a\b[^>]*rel=["']next["'][^>]*href=["']([^"']+)["']"#)
            if let nextHref {
                let u = resolveUrl(base: baseUrl, rel: nextHref)
                if u.hasPrefix("http") { found.append(u) }
            }
        }
        if found.isEmpty {
            let selects = regexMatches(html, pattern: #"<select\b[^>]*>[\s\S]*?</select>"#)
            for sel in selects {
                let optMatches = regexMatches(sel, pattern: #"<option\b[^>]*value=["']([^"']+)["'][^>]*>"#)
                var opts: [String] = []
                for om in optMatches {
                    if let rawVal = firstMatch(in: om, pattern: #"value=["']([^"']+)["']"#) {
                        let u = resolveUrl(base: baseUrl, rel: rawVal)
                        if u.hasPrefix("http") && !opts.contains(u) { opts.append(u) }
                    }
                }
                if opts.count >= 2 && opts.contains(where: { $0 == baseUrl || $0.contains("index") || $0.contains("page") || $0.contains("_") }) {
                    found.append(contentsOf: opts)
                    break
                }
            }
        }
        return found
    }

    private func fetchAllTocPages(firstHtml: String, firstUrl: String, source: LegadoBookSource) async -> [LegadoTocChapter] {
        var seenChapters = Set<String>()
        var allChapters = extractChaptersFromHtml(firstHtml, baseUrl: firstUrl, source: source, seen: &seenChapters)
        var visitedPages: Set<String> = [firstUrl]
        var curHtml = firstHtml
        var curUrl = firstUrl
        let maxPages = 500
        var pageCount = 1

        while pageCount < maxPages {
            let nextUrls = extractNextTocUrls(curHtml, baseUrl: curUrl, source: source).filter { !visitedPages.contains($0) }
            if nextUrls.isEmpty { break }
            if nextUrls.count > 1 {
                let remaining = Array(nextUrls.prefix(maxPages - pageCount))
                for u in remaining { visitedPages.insert(u) }
                var start = 0
                while start < remaining.count {
                    let end = min(start + 12, remaining.count)
                    let batch = Array(remaining[start..<end])
                    let batchResults = await withTaskGroup(of: (Int, String, String?).self) { group in
                        for (idx, pUrl) in batch.enumerated() {
                            group.addTask {
                                let pHtml = try? await self.httpFetch(urlStr: pUrl, method: "GET", body: nil, headersJson: source.header)
                                return (idx, pUrl, pHtml)
                            }
                        }
                        var list: [(Int, String, String?)] = []
                        for await item in group { list.append(item) }
                        return list.sorted { $0.0 < $1.0 }
                    }
                    for (_, pUrl, pHtml) in batchResults {
                        if let pHtml, !pHtml.isEmpty {
                            allChapters.append(contentsOf: extractChaptersFromHtml(pHtml, baseUrl: pUrl, source: source, seen: &seenChapters))
                        }
                    }
                    start = end
                }
                break
            } else {
                let nextUrl = nextUrls[0]
                visitedPages.insert(nextUrl)
                guard let nextHtml = try? await httpFetch(urlStr: nextUrl, method: "GET", body: nil, headersJson: source.header) else { break }
                let added = extractChaptersFromHtml(nextHtml, baseUrl: nextUrl, source: source, seen: &seenChapters)
                if added.isEmpty { break }
                allChapters.append(contentsOf: added)
                curHtml = nextHtml
                curUrl = nextUrl
                pageCount += 1
            }
        }
        return normalizeTocOrder(allChapters)
    }

    private func extractMetaContent(_ html: String, key: String) -> String? {
        let esc = NSRegularExpression.escapedPattern(for: key)
        let p1 = "<meta\\b[^>]*(?:property|name)=[\"']\(esc)[\"'][^>]*content=[\"']([^\"']*)[\"']"
        let p2 = "<meta\\b[^>]*content=[\"']([^\"']*)[\"'][^>]*(?:property|name)=[\"']\(esc)[\"']"
        guard let raw = firstMatch(in: html, pattern: p1) ?? firstMatch(in: html, pattern: p2) else { return nil }
        let cleaned = stripHtml(raw).trimmingCharacters(in: .whitespacesAndNewlines)
        return cleaned.isEmpty ? nil : cleaned
    }

    func fetchToc(source: LegadoBookSource, bookUrl: String) async -> [LegadoTocChapter] {
        let (cleanBookUrl, _) = splitUrlAndOptions(bookUrl)
        let resolvedBookUrl = resolveUrl(base: source.bookSourceUrl, rel: cleanBookUrl)
        guard resolvedBookUrl.hasPrefix("http"),
              var html = try? await httpFetch(urlStr: resolvedBookUrl, method: "GET", body: nil, headersJson: source.header) else {
            return []
        }
        var tocBase = resolvedBookUrl
        let infoToc = source.ruleBookInfo.tocUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        if !infoToc.isEmpty {
            let (cleanNext, _) = splitUrlAndOptions(evaluateRuleText(html: html, rule: infoToc))
            if !cleanNext.isEmpty {
                let resolved = resolveUrl(base: resolvedBookUrl, rel: cleanNext)
                if resolved != resolvedBookUrl, resolved.hasPrefix("http"),
                   let nextHtml = try? await httpFetch(urlStr: resolved, method: "GET", body: nil, headersJson: source.header) {
                    tocBase = resolved
                    html = nextHtml
                }
            }
        }
        return await fetchAllTocPages(firstHtml: html, firstUrl: tocBase, source: source)
    }

    private var scrapedCoverCache: [String: String] = [:]

    func scrapeCoverUrlByTitle(title: String, author: String = "") async -> String {
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanAuthor = author.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanTitle.isEmpty else { return "" }
        let cacheKey = "\(cleanTitle)|\(cleanAuthor)"
        if let hit = scrapedCoverCache[cacheKey] { return hit }
        let stripSet = CharacterSet.whitespacesAndNewlines.union(.punctuationCharacters)
        func norm(_ s: String) -> String {
            s.lowercased().components(separatedBy: stripSet).joined()
        }
        let targetNorm = norm(cleanTitle)
        let authorNorm = norm(cleanAuthor)
        guard !targetNorm.isEmpty else { return "" }
        let enc = cleanTitle.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? cleanTitle

        // 1. 起点中文网搜索刮削（严格校验书名匹配）
        if let html = try? await httpFetch(urlStr: "https://www.qidian.com/so/\(enc).html", method: "GET", body: nil, headersJson: "") {
            let anchors = regexMatches(html, pattern: #"<a\b[^>]*href=["'](?:https?:)?(?://(?:www\.|book\.)?qidian\.com)?/(?:book|info)/\d+(?:\.html)?["'][^>]*>[\s\S]*?</a>"#)
            var bestBid: String? = nil
            var bestScore = 0
            for a in anchors {
                guard let bid = firstMatch(in: a, pattern: #"/(?:book|info)/(\d+)"#) else { continue }
                let linkText = norm(stripHtml(a))
                guard !linkText.isEmpty else { continue }
                let score: Int
                if linkText == targetNorm { score = 3 }
                else if targetNorm.count >= 2 && linkText.contains(targetNorm) { score = 2 }
                else { score = 0 }
                if score > bestScore {
                    bestScore = score
                    bestBid = bid
                    if score == 3 { break }
                }
            }
            if let bestBid, bestScore >= 2 {
                let u = "https://bookcover.yuewen.com/qdbimg/349573/\(bestBid)/150"
                scrapedCoverCache[cacheKey] = u
                return u
            }
        }

        // 1b. 番茄小说搜索 API（JSON 精确书名/作者匹配）
        if let raw = try? await httpFetch(urlStr: "https://fanqienovel.com/api/author/search/search_book/v1?filter=127,127,127,127&page_count=10&page_index=0&query_word=\(enc)", method: "GET", body: nil, headersJson: ""),
           let data = raw.data(using: .utf8),
           let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let dataObj = root["data"] as? [String: Any],
           let arr = dataObj["search_book_data"] as? [[String: Any]] {
            var bestThumb = ""
            var bestScore = 0
            for bo in arr {
                let bName = norm((bo["book_name"] as? String) ?? "")
                let bAuthor = norm((bo["author"] as? String) ?? "")
                let thumb = ((bo["thumb_url"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                guard thumb.hasPrefix("http") else { continue }
                var sc = (bName == targetNorm) ? 4 : (bName.contains(targetNorm) ? 2 : 0)
                if sc > 0 && !authorNorm.isEmpty && bAuthor.contains(authorNorm) { sc += 2 }
                if sc > bestScore {
                    bestScore = sc
                    bestThumb = thumb
                }
            }
            if !bestThumb.isEmpty {
                scrapedCoverCache[cacheKey] = bestThumb
                return bestThumb
            }
        }

        // 1c. 书旗小说搜索 API（JSON 精确书名/作者匹配）
        if let raw = try? await httpFetch(urlStr: "https://walden1.shuqireader.com/webapi/rank/search?words=\(enc)&page=1&size=10", method: "GET", body: nil, headersJson: ""),
           let data = raw.data(using: .utf8),
           let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let arr = root["data"] as? [[String: Any]] {
            var bestCover = ""
            var bestScore = 0
            for bo in arr {
                let bName = norm((bo["bookName"] as? String) ?? "")
                let bAuthor = norm((bo["authorName"] as? String) ?? "")
                let cov = ((bo["cover"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                guard cov.hasPrefix("http") else { continue }
                var sc = (bName == targetNorm) ? 4 : (bName.contains(targetNorm) ? 2 : 0)
                if sc > 0 && !authorNorm.isEmpty && bAuthor.contains(authorNorm) { sc += 2 }
                if sc > bestScore {
                    bestScore = sc
                    bestCover = cov
                }
            }
            if !bestCover.isEmpty {
                scrapedCoverCache[cacheKey] = bestCover
                return bestCover
            }
        }

        // 1d. 七猫中文网搜索刮削
        if let html = try? await httpFetch(urlStr: "https://www.qimao.com/search/index/?keyword=\(enc)", method: "GET", body: nil, headersJson: "") {
            let tags = regexMatches(html, pattern: #"<img\b[^>]*src=["']https?://[^"'\s]+(?:wtzw|qimao)[^"'\s]+["'][^>]*>"#)
            for tag in tags {
                let alt = norm(firstMatch(in: tag, pattern: #"alt=["']([^"']*)["']"#) ?? "")
                if (alt == targetNorm || alt.contains(targetNorm)),
                   let img = firstMatch(in: tag, pattern: #"(https?://[^"'\s]+(?:wtzw|qimao)[^"'\s]+)"#) {
                    scrapedCoverCache[cacheKey] = img
                    return img
                }
            }
        }

        // 2. 纵横中文网搜索刮削（校验 alt 匹配）
        if let html = try? await httpFetch(urlStr: "https://search.zongheng.com/s?keyword=\(enc)", method: "GET", body: nil, headersJson: "") {
            let tags = regexMatches(html, pattern: #"<img\b[^>]*src=["']https?://static\.zongheng\.com/upload/cover/[^"'\s]+["'][^>]*>"#)
            for tag in tags {
                let alt = norm(firstMatch(in: tag, pattern: #"alt=["']([^"']*)["']"#) ?? "")
                if alt == targetNorm || alt.contains(targetNorm),
                   let img = firstMatch(in: tag, pattern: #"(https?://static\.zongheng\.com/upload/cover/[^"'\s]+)"#) {
                    scrapedCoverCache[cacheKey] = img
                    return img
                }
            }
        }

        // 3. 豆瓣读书搜索刮削（按结果块校验书名匹配）
        if let html = try? await httpFetch(urlStr: "https://www.douban.com/search?cat=1001&q=\(enc)", method: "GET", body: nil, headersJson: "") {
            let blocks = html.components(separatedBy: "class=\"result\"")
            for blk in blocks.dropFirst() {
                let blkNorm = norm(stripHtml(blk))
                if blkNorm.contains(targetNorm) && (authorNorm.isEmpty || blkNorm.contains(authorNorm)),
                   let img = firstMatch(in: blk, pattern: #"(https?://img\d+\.doubanio\.com/view/subject/[sml]/public/[^"'\s]+)"#) {
                    scrapedCoverCache[cacheKey] = img
                    return img
                }
            }
        }

        // 4. 必应图片兜底刮削（带上作者名并优先校验标题匹配）
        let rawKw = cleanAuthor.isEmpty ? "《\(cleanTitle)》 小说封面" : "《\(cleanTitle)》 \(cleanAuthor) 小说封面"
        let bingQ = rawKw.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? enc
        if let html = try? await httpFetch(urlStr: "https://cn.bing.com/images/search?q=\(bingQ)&first=1", method: "GET", body: nil, headersJson: "") {
            let pairs = regexMatches(html, pattern: #"murl&quot;:&quot;https?://[^&]+&quot;[\s\S]{0,600}?t&quot;:&quot;[^&]*&quot;"#)
            var matchedMurl: String? = nil
            for p in pairs {
                guard let murl = firstMatch(in: p, pattern: #"murl&quot;:&quot;(https?://[^&]+)&quot;"#)?.replacingOccurrences(of: "&amp;", with: "&") else { continue }
                let itemTitle = norm(firstMatch(in: p, pattern: #"t&quot;:&quot;([^&]*)&quot;"#) ?? "")
                if targetNorm.count >= 2 && itemTitle.contains(targetNorm) {
                    if authorNorm.isEmpty || itemTitle.contains(authorNorm) {
                        scrapedCoverCache[cacheKey] = murl
                        return murl
                    }
                    if matchedMurl == nil { matchedMurl = murl }
                }
            }
            if let matchedMurl {
                scrapedCoverCache[cacheKey] = matchedMurl
                return matchedMurl
            }
        }
        return ""
    }

    func fetchBookIntroMeta(bookUrl: String) async -> (title: String, cover: String) {
        let (cleanUrl, _) = splitUrlAndOptions(bookUrl)
        guard cleanUrl.hasPrefix("http"),
              let html = try? await httpFetch(urlStr: cleanUrl, method: "GET", body: nil, headersJson: "") else {
            return ("", "")
        }
        let rawTitle = extractMetaContent(html, key: "og:novel:book_name")
            ?? extractMetaContent(html, key: "og:title")
            ?? extractFirstTagText(html, tag: "h1")
        let title = rawTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        let rawImg = extractMetaContent(html, key: "og:image")
            ?? firstMatch(in: html, pattern: #"<div[^>]+(?:id=["']fmimg["']|class=["'][^"']*book-img[^"']*["'])[^>]*>[\s\S]*?<img[^>]+(?:data-original|data-src|src)=["']([^"']+)["']"#)
            ?? ""
        let cover = resolveUrl(base: cleanUrl, rel: rawImg)
        return (title, cover.hasPrefix("http") ? cover : "")
    }

    func fetchCoverFallback(source: LegadoBookSource?, bookUrl: String) async -> String {
        let (cleanUrl, _) = splitUrlAndOptions(bookUrl)
        guard cleanUrl.hasPrefix("http"),
              let html = try? await httpFetch(urlStr: cleanUrl, method: "GET", body: nil, headersJson: source?.header ?? "") else {
            return ""
        }
        let raw = source.flatMap { !$0.ruleBookInfo.coverUrl.isEmpty ? evaluateRuleText(html: html, rule: $0.ruleBookInfo.coverUrl) : nil } ?? ""
        let resolved = resolveUrl(base: cleanUrl, rel: !raw.isEmpty ? raw : (extractMetaContent(html, key: "og:image") ?? ""))
        return resolved.hasPrefix("http") ? resolved : ""
    }

    func fetchTocFallback(tocUrl: String) async -> [LegadoTocChapter] {
        guard let html = try? await httpFetch(urlStr: tocUrl, method: "GET", body: nil, headersJson: "") else {
            return []
        }
        let items = regexMatches(html, pattern: #"<a\b[^>]*href=["'][^"']+["'][^>]*>.*?</a>"#)
        var chapters: [LegadoTocChapter] = []
        var seen = Set<String>()
        for item in items {
            let title = stripHtml(item).trimmingCharacters(in: .whitespacesAndNewlines)
            let href = extractAttr(item, attr: "href")
            if title.isEmpty || title.count > 60 || href.hasPrefix("javascript:") || href == "#" { continue }
            let url = resolveUrl(base: tocUrl, rel: href)
            if url.hasPrefix("http") && !seen.contains(url) {
                seen.insert(url)
                chapters.append(LegadoTocChapter(title: title, url: url))
            }
        }
        let filtered = chapters.filter { $0.title.contains("章") || $0.title.contains("节") }
        return (filtered.count >= 5) ? filtered : chapters
    }

    private func fetchIxdzs8Toc(bookUrl: String, pageHtml: String) async -> [LegadoTocChapter] {
        guard let bid = firstMatch(in: bookUrl, pattern: #"/read/(\d+)"#), !bid.isEmpty else { return [] }
        let clistHeaders = #"{"X-Requested-With":"XMLHttpRequest","Content-Type":"application/x-www-form-urlencoded"}"#
        if let body = try? await httpFetch(urlStr: "https://ixdzs8.com/novel/clist/", method: "POST", body: "bid=\(bid)", headersJson: clistHeaders),
           let data = body.data(using: .utf8),
           let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let arr = obj["data"] as? [[String: Any]] {
            var list: [LegadoTocChapter] = []
            for item in arr {
                if let ctype = item["ctype"], "\(ctype)" == "1" { continue }
                let title = (item["title"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let order = item["ordernum"].map { "\($0)" }?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                if !title.isEmpty && !order.isEmpty {
                    list.append(LegadoTocChapter(title: title, url: "https://ixdzs8.com/read/\(bid)/p\(order).html"))
                }
            }
            if !list.isEmpty { return list }
        }
        var seen = Set<Int>()
        var found: [(Int, LegadoTocChapter)] = []
        if let rx = try? NSRegularExpression(pattern: #"<a[^>]*href=["']/read/\d+/p(\d+)\.html["'][^>]*>([^<]*)</a>"#, options: [.caseInsensitive]) {
            let ns = pageHtml as NSString
            for m in rx.matches(in: pageHtml, range: NSRange(location: 0, length: ns.length)) {
                guard m.numberOfRanges >= 3 else { continue }
                let numStr = ns.substring(with: m.range(at: 1))
                guard let num = Int(numStr), !seen.contains(num) else { continue }
                seen.insert(num)
                let title = stripHtml(ns.substring(with: m.range(at: 2))).trimmingCharacters(in: .whitespacesAndNewlines)
                if !title.isEmpty {
                    found.append((num, LegadoTocChapter(title: title, url: "https://ixdzs8.com/read/\(bid)/p\(num).html")))
                }
            }
        }
        return found.sorted { $0.0 < $1.0 }.map { $0.1 }
    }

    func fetchChapter(
        source: LegadoBookSource?,
        chapterUrl: String,
        chapterTitleHint: String,
        prevUrl: String?,
        nextUrl: String?,
        tocUrl: String?
    ) async -> NovelChapterData? {
        if var html = try? await httpFetch(urlStr: chapterUrl, method: "GET", body: nil, headersJson: source?.header ?? "") {
            if chapterUrl.contains("ixdzs8.com") || (source?.bookSourceUrl.contains("ixdzs8.com") == true) {
                if let token = firstMatch(in: html, pattern: #"token\s*=\s*"([^"]+)""#), !token.isEmpty {
                    let enc = token.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? token
                    let sep = chapterUrl.contains("?") ? "&" : "?"
                    if let nextHtml = try? await httpFetch(urlStr: "\(chapterUrl)\(sep)challenge=\(enc)", method: "GET", body: nil, headersJson: source?.header ?? "") {
                        html = nextHtml
                    }
                }
                if let sectionHtml = firstMatch(in: html, pattern: #"(?is)<section[^>]*>([\s\S]*?)</section>"#), !sectionHtml.isEmpty {
                    let paras = stripHtml(sectionHtml).components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { $0.count >= 2 }
                    if !paras.isEmpty {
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

    private func parseIxdzs8BookList(html: String, source: LegadoBookSource, baseUrl: String) -> [LegadoSearchBook] {
        var results: [LegadoSearchBook] = []
        var seenBids = Set<String>()
        let liBlocks = regexMatches(html, pattern: #"(?is)<li\b[^>]*>([\s\S]*?)</li>"#)
        for block in liBlocks {
            guard let bid = firstMatch(in: block, pattern: #"href=["'][^"']*?/read/(\d+)/?["']"#),
                  !bid.isEmpty,
                  !seenBids.contains(bid) else { continue }
            seenBids.insert(bid)
            let bookUrl = "https://ixdzs8.com/read/\(bid)/"

            let titleAttr = (firstMatch(in: block, pattern: #"<a[^>]*href=["'][^"']*?/read/\#(bid)/?["'][^>]*title=["']([^"']+)["']"#) ?? "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            let titleAttr2 = titleAttr.isEmpty ? (firstMatch(in: block, pattern: #"<a[^>]*title=["']([^"']+)["'][^>]*href=["'][^"']*?/read/"#) ?? "").trimmingCharacters(in: .whitespacesAndNewlines) : titleAttr
            let h3Title = stripHtml(firstMatch(in: block, pattern: #"(?is)<h3[^>]*>([\s\S]*?)</h3>"#) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let imgAlt = (firstMatch(in: block, pattern: #"<img[^>]*alt=["']([^"']+)["']"#) ?? "")
                .replacingOccurrences(of: "封面", with: "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            let name = !titleAttr2.isEmpty ? titleAttr2 : (!h3Title.isEmpty ? h3Title : imgAlt)
            guard !name.isEmpty else { continue }

            let rawImg = firstMatch(in: block, pattern: #"<img[^>]+(?:data-original|data-src|src)=["']([^"']+)["']"#) ?? ""
            let resolvedCover = resolveUrl(base: baseUrl, rel: rawImg)
            let cover = resolvedCover.contains("nopic2.jpg") ? "" : resolvedCover

            let author = stripHtml(
                firstMatch(in: block, pattern: #"(?is)class=["'][^"']*bauthor[^"']*["'][^>]*>([\s\S]*?)</"#)
                ?? firstMatch(in: block, pattern: #"<a[^>]*href=["'][^"']*?/author/[^"']*["'][^>]*>([^<]+)</a>"#)
                ?? ""
            ).trimmingCharacters(in: .whitespacesAndNewlines)
            let intro = stripHtml(firstMatch(in: block, pattern: #"(?is)class=["'][^"']*l-p2[^"']*["'][^>]*>([\s\S]*?)</p>"#) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let lastCh = stripHtml(firstMatch(in: block, pattern: #"(?is)class=["'][^"']*l-chapter[^"']*["'][^>]*>([\s\S]*?)</"#) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)

            results.append(LegadoSearchBook(
                name: name,
                author: author,
                bookUrl: bookUrl,
                coverUrl: cover,
                intro: intro,
                lastChapter: lastCh,
                sourceName: source.bookSourceName,
                sourceUrl: source.bookSourceUrl
            ))
            if results.count >= 30 { break }
        }
        if results.isEmpty {
            if let rx = try? NSRegularExpression(pattern: #"(?is)<a[^>]*href=["']([^"']*?/read/(\d+)/?)["'][^>]*>([\s\S]*?)</a>"#) {
                let ns = html as NSString
                for m in rx.matches(in: html, range: NSRange(location: 0, length: ns.length)) {
                    guard m.numberOfRanges >= 4 else { continue }
                    let bid = ns.substring(with: m.range(at: 2))
                    guard !seenBids.contains(bid) else { continue }
                    let name = stripHtml(ns.substring(with: m.range(at: 3))).replacingOccurrences(of: "封面", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
                    guard !name.isEmpty else { continue }
                    seenBids.insert(bid)
                    results.append(LegadoSearchBook(
                        name: name,
                        author: "",
                        bookUrl: "https://ixdzs8.com/read/\(bid)/",
                        coverUrl: "",
                        intro: "",
                        lastChapter: "",
                        sourceName: source.bookSourceName,
                        sourceUrl: source.bookSourceUrl
                    ))
                    if results.count >= 30 { break }
                }
            }
        }
        return results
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
            var rawCover = evaluateRuleText(html: block, rule: source.ruleSearch.coverUrl)
            if rawCover.isEmpty { rawCover = extractAttr(block, attr: "data-original") }
            if rawCover.isEmpty { rawCover = extractAttr(block, attr: "data-src") }
            if rawCover.isEmpty { rawCover = extractAttr(block, attr: "src") }
            let rawResolvedCover = resolveUrl(base: baseUrl, rel: rawCover)
            let cover = rawResolvedCover.contains("nopic2.jpg") ? "" : rawResolvedCover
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

    private func httpFetchIxdzs8(urlStr: String, headersJson: String) async throws -> String {
        var html = try await httpFetch(urlStr: urlStr, method: "GET", body: nil, headersJson: headersJson)
        if let token = firstMatch(in: html, pattern: #"token\s*=\s*["']([^"']+)["']"#), !token.isEmpty {
            let enc = token.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? token
            let sep = urlStr.contains("?") ? "&" : "?"
            html = try await httpFetch(urlStr: "\(urlStr)\(sep)challenge=\(enc)", method: "GET", body: nil, headersJson: headersJson)
        }
        return html
    }

    private func httpFetch(urlStr: String, method: String, body: String?, headersJson: String) async throws -> String {
        guard let url = URL(string: urlStr) else {
            throw NSError(domain: "Legado", code: -1, userInfo: [NSLocalizedDescriptionKey: "无效链接"])
        }
        var req = URLRequest(url: url, timeoutInterval: 60)
        req.httpMethod = method
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148", forHTTPHeaderField: "User-Agent")
        if urlStr.contains("ixdzs8.com") {
            req.setValue("https://ixdzs8.com/", forHTTPHeaderField: "Referer")
        }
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
        if let utf8 = String(data: data, encoding: .utf8), !utf8.prefix(2048).lowercased().contains("charset=gb") {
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
        let branches = rule.components(separatedBy: "||").map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        for branch in branches {
            let res = selectSingleRuleBranch(html: html, rule: branch)
            if !res.isEmpty { return res }
        }
        return []
    }

    private func selectSingleRuleBranch(html: String, rule: String) -> [String] {
        var cleanRule = rule.replacingOccurrences(of: #"<js>[\s\S]*?</js>"#, with: "", options: [.regularExpression, .caseInsensitive])
            .components(separatedBy: "@js:").first?
            .components(separatedBy: "##").first?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .trimmingCharacters(in: CharacterSet(charactersIn: "-+"))
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if cleanRule.lowercased().hasPrefix("@css:") {
            cleanRule = String(cleanRule.dropFirst(5)).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        cleanRule = cleanRule.replacingOccurrences(of: ">", with: " ")
            .replacingOccurrences(of: #"\[[^\]]*\]"#, with: "", options: .regularExpression)
            .replacingOccurrences(of: #":(?:nth-child|first-child|last-child|eq|gt|lt)\([^)]*\)|:(?:first-child|last-child)"#, with: "", options: [.regularExpression, .caseInsensitive])
        let terminalTokens = Set(["text", "textnodes", "html", "href", "src", "owntext"])
        let atChain = cleanRule.components(separatedBy: "@").map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        var expanded: [String] = []
        for part in atChain {
            if terminalTokens.contains(part.lowercased()) {
                expanded.append(part)
            } else {
                expanded.append(contentsOf: part.components(separatedBy: .whitespacesAndNewlines).filter { !$0.isEmpty })
            }
        }
        var current = [html]
        for step in expanded {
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
        if let idx = indexFilter {
            let resolvedIdx = idx < 0 ? (matches.count + idx) : idx
            if resolvedIdx >= 0 && resolvedIdx < matches.count {
                return [matches[resolvedIdx]]
            }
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
        while searchLoc < ns.length && out.count < 5000 {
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
