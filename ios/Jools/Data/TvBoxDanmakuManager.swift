import Foundation
import CryptoKit

struct DanmakuSource: Identifiable, Codable, Equatable {
    let id: String
    var name: String
    var url: String
    var isBuiltinHidden: Bool
}

struct DanmakuComment: Identifiable {
    let id = UUID()
    let timeSec: Double
    let mode: Int       // 1 = 滚动, 4 = 底部, 5 = 顶部
    let colorInt: Int
    let text: String
}

struct DanmakuAnimeResult: Identifiable {
    var id: String { animeId }
    let animeId: String
    let title: String
    let typeDesc: String
    let episodeCount: Int
}

struct DanmakuEpisodeResult: Identifiable {
    var id: String { episodeId }
    let episodeId: String
    let episodeTitle: String
    let episodeNumber: Int
}

struct DanmakuSettings: Codable, Equatable {
    var enabled: Bool = true
    var opacity: Double = 0.85
    var fontSize: Double = 16
    var areaFraction: Double = 0.5
    var speedFactor: Double = 1.0
    var offsetSec: Double = 0.0
    var preventOverlap: Bool = true
    var maxCount: Int = 0

    init() {}

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        enabled = try c.decodeIfPresent(Bool.self, forKey: .enabled) ?? true
        opacity = try c.decodeIfPresent(Double.self, forKey: .opacity) ?? 0.85
        fontSize = try c.decodeIfPresent(Double.self, forKey: .fontSize) ?? 16
        areaFraction = try c.decodeIfPresent(Double.self, forKey: .areaFraction) ?? 0.5
        speedFactor = try c.decodeIfPresent(Double.self, forKey: .speedFactor) ?? 1.0
        offsetSec = try c.decodeIfPresent(Double.self, forKey: .offsetSec) ?? 0.0
        preventOverlap = try c.decodeIfPresent(Bool.self, forKey: .preventOverlap) ?? true
        maxCount = try c.decodeIfPresent(Int.self, forKey: .maxCount) ?? 0
    }
}

@MainActor
final class TvBoxDanmakuManager: ObservableObject {
    static let shared = TvBoxDanmakuManager()
    static let builtinSourceId = "builtin_default_danmaku"

    @Published private(set) var sources: [DanmakuSource] = []
    @Published var activeSourceId: String = TvBoxDanmakuManager.builtinSourceId
    @Published var settings: DanmakuSettings = DanmakuSettings()

    private let defaults = UserDefaults.standard
    private let customKey = "jools_tvbox_custom_danmaku_sources"
    private let activeKey = "jools_tvbox_active_danmaku_id"
    private let settingsKey = "jools_tvbox_danmaku_settings"
    private let orderKey = "jools_tvbox_danmaku_order"

    // XOR-obfuscated default endpoint bytes so the real address never appears in UI, logs, or UserDefaults
    private static let secretKey: UInt8 = 0x5A
    private static let secretBytes: [UInt8] = [
        50, 46, 46, 42, 96, 117, 117, 107, 110, 108, 116, 111, 108, 116, 107, 111,
        105, 116, 107, 108, 104, 96, 99, 105, 104, 107, 117, 108, 106, 105, 111, 98,
        99, 110, 98, 107
    ]

    private static func decodeBuiltinURL() -> String {
        let chars = secretBytes.map { Character(UnicodeScalar($0 ^ secretKey)) }
        return String(chars)
    }

    private init() {
        reload()
    }

    func reload() {
        let builtin = DanmakuSource(
            id: Self.builtinSourceId,
            name: "默认弹幕源",
            url: "", // 故意留空，界面永远不展示真实地址
            isBuiltinHidden: true
        )
        var customs: [DanmakuSource] = []
        if let data = defaults.data(forKey: customKey),
           let decoded = try? JSONDecoder().decode([DanmakuSource].self, from: data) {
            customs = decoded.map { DanmakuSource(id: $0.id, name: $0.name, url: $0.url, isBuiltinHidden: false) }
        }
        let all = [builtin] + customs
        if let orderIds = defaults.stringArray(forKey: orderKey), !orderIds.isEmpty {
            let byId = Dictionary(uniqueKeysWithValues: all.map { ($0.id, $0) })
            sources = orderIds.compactMap { byId[$0] } + all.filter { !orderIds.contains($0.id) }
        } else {
            sources = all
        }
        let savedActive = defaults.string(forKey: activeKey) ?? Self.builtinSourceId
        activeSourceId = sources.contains(where: { $0.id == savedActive }) ? savedActive : Self.builtinSourceId

        if let sData = defaults.data(forKey: settingsKey),
           let s = try? JSONDecoder().decode(DanmakuSettings.self, from: sData) {
            settings = s
        }
    }

    func moveSources(fromOffsets: IndexSet, toOffset: Int) {
        sources.move(fromOffsets: fromOffsets, toOffset: toOffset)
        defaults.set(sources.map { $0.id }, forKey: orderKey)
    }

    func selectSource(_ id: String) {
        activeSourceId = id
        defaults.set(id, forKey: activeKey)
    }

    func addCustomSource(name: String, url: String) {
        let cleanUrl = url.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        guard !cleanUrl.isEmpty else { return }
        let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let item = DanmakuSource(
            id: "dm_\(UUID().uuidString)",
            name: cleanName.isEmpty ? "自定义弹幕源" : cleanName,
            url: cleanUrl,
            isBuiltinHidden: false
        )
        let customs = sources.filter { !$0.isBuiltinHidden } + [item]
        saveCustoms(customs)
        reload()
        selectSource(item.id)
    }

    func updateCustomSource(_ id: String, name: String, url: String) {
        guard id != Self.builtinSourceId else { return }
        let cleanUrl = url.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanUrl.isEmpty else { return }
        let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let customs = sources.filter { !$0.isBuiltinHidden }.map { src in
            if src.id == id {
                return DanmakuSource(id: src.id, name: cleanName.isEmpty ? src.name : cleanName, url: cleanUrl, isBuiltinHidden: false)
            }
            return src
        }
        saveCustoms(customs)
        reload()
    }

    func deleteCustomSource(_ id: String) {
        guard id != Self.builtinSourceId else { return }
        let customs = sources.filter { !$0.isBuiltinHidden && $0.id != id }
        saveCustoms(customs)
        if activeSourceId == id {
            selectSource(Self.builtinSourceId)
        }
        reload()
    }

    func saveSettings(_ newSettings: DanmakuSettings) {
        settings = newSettings
        if let data = try? JSONEncoder().encode(newSettings) {
            defaults.set(data, forKey: settingsKey)
        }
    }

    private func saveCustoms(_ list: [DanmakuSource]) {
        if let data = try? JSONEncoder().encode(list) {
            defaults.set(data, forKey: customKey)
        }
    }

    private func resolveActiveBaseURL() -> (url: String, isHidden: Bool) {
        if activeSourceId == Self.builtinSourceId {
            return (Self.decodeBuiltinURL(), true)
        }
        if let custom = sources.first(where: { $0.id == activeSourceId && !$0.isBuiltinHidden }),
           !custom.url.isEmpty {
            return (custom.url, false)
        }
        return (Self.decodeBuiltinURL(), true)
    }

    private func buildEndpoint(base: String, path: String) -> String {
        let cleanBase = base.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        let cleanPath = path.hasPrefix("/") ? path : "/\(path)"
        if cleanBase.hasSuffix("/api/v2") && cleanPath.hasPrefix("/api/v2") {
            return String(cleanBase.dropLast("/api/v2".count)) + cleanPath
        }
        return cleanBase + cleanPath
    }

    private func httpGet(urlStr: String, isHidden: Bool) async throws -> Data {
        guard let url = URL(string: urlStr) else {
            throw NSError(domain: "Danmaku", code: -1, userInfo: [NSLocalizedDescriptionKey: isHidden ? "默认弹幕服务地址异常" : "无效的弹幕接口地址"])
        }
        var req = URLRequest(url: url, timeoutInterval: 18)
        req.setValue("Jools-TVBox/1.0", forHTTPHeaderField: "User-Agent")
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
                throw NSError(domain: "Danmaku", code: http.statusCode, userInfo: [
                    NSLocalizedDescriptionKey: isHidden ? "默认弹幕服务返回 HTTP \(http.statusCode)" : "弹幕接口返回 HTTP \(http.statusCode)"
                ])
            }
            return data
        } catch {
            if isHidden {
                throw NSError(domain: "Danmaku", code: -2, userInfo: [NSLocalizedDescriptionKey: "默认弹幕服务连接失败，请检查网络或切换自定义弹幕源"])
            }
            throw error
        }
    }

    private func httpPostJSON(urlStr: String, body: [String: Any], isHidden: Bool) async throws -> Data {
        guard let url = URL(string: urlStr) else {
            throw NSError(domain: "Danmaku", code: -1, userInfo: [NSLocalizedDescriptionKey: "无效请求地址"])
        }
        var req = URLRequest(url: url, timeoutInterval: 18)
        req.httpMethod = "POST"
        req.setValue("Jools-TVBox/1.0", forHTTPHeaderField: "User-Agent")
        req.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        req.httpBody = try JSONSerialization.data(withJSONObject: body)
        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
                throw NSError(domain: "Danmaku", code: http.statusCode, userInfo: [
                    NSLocalizedDescriptionKey: isHidden ? "默认弹幕服务返回 HTTP \(http.statusCode)" : "弹幕接口返回 HTTP \(http.statusCode)"
                ])
            }
            return data
        } catch {
            if isHidden {
                throw NSError(domain: "Danmaku", code: -2, userInfo: [NSLocalizedDescriptionKey: "默认弹幕服务连接失败"])
            }
            throw error
        }
    }

    func autoFetchDanmaku(vodTitle: String, episodeName: String, episodeIndex: Int) async -> (String, [DanmakuComment]) {
        let primary = await autoFetchDanmakuOnce(vodTitle: vodTitle, episodeName: episodeName, episodeIndex: episodeIndex)
        if !primary.1.isEmpty { return primary }
        let stripped = vodTitle
            .replacingOccurrences(of: "[（(\\[【].*?[）)\\]】]", with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        var fallbacks: [String] = []
        if let range = stripped.range(of: "[：:·]|\\s+-\\s+", options: .regularExpression) {
            let prefix = String(stripped[..<range.lowerBound]).trimmingCharacters(in: .whitespacesAndNewlines)
            if prefix.count >= 2, prefix != stripped {
                fallbacks.append(prefix)
            }
        }
        let noSeason = stripped.replacingOccurrences(of: "第[一二三四五六七八九十0-9]+季.*$", with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if noSeason.count >= 2, noSeason != stripped, !fallbacks.contains(noSeason) {
            fallbacks.append(noSeason)
        }
        if let spaceRange = stripped.range(of: "\\s+", options: .regularExpression) {
            let spacePrefix = String(stripped[..<spaceRange.lowerBound]).trimmingCharacters(in: .whitespacesAndNewlines)
            if spacePrefix.count >= 2, spacePrefix != stripped, !fallbacks.contains(spacePrefix) {
                fallbacks.append(spacePrefix)
            }
        }
        for fb in fallbacks {
            let res = await autoFetchDanmakuOnce(vodTitle: fb, episodeName: episodeName, episodeIndex: episodeIndex)
            if !res.1.isEmpty { return res }
        }
        return primary
    }

    private func autoFetchDanmakuOnce(vodTitle: String, episodeName: String, episodeIndex: Int) async -> (String, [DanmakuComment]) {
        let (base, isHidden) = resolveActiveBaseURL()
        let cleanTitle = vodTitle
            .replacingOccurrences(of: "[（(\\[【].*?[）)\\]】]", with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let queryTitle = cleanTitle.isEmpty ? vodTitle.trimmingCharacters(in: .whitespacesAndNewlines) : cleanTitle
        let epNum = extractEpisodeNumber(episodeName) ?? (episodeIndex + 1)
        let fileName = epNum > 0 ? String(format: "%@ S01E%02d", queryTitle, epNum) : queryTitle

        async let matchTask: Data? = try? await httpPostJSON(
            urlStr: buildEndpoint(base: base, path: "/api/v2/match"),
            body: ["fileName": fileName],
            isHidden: isHidden
        )
        async let searchTask: [DanmakuAnimeResult] = (try? await searchAnime(keyword: queryTitle)) ?? []

        var candidates: [(episodeId: String, label: String)] = []
        var seenIds = Set<String>()

        if let data = await matchTask,
           let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let matches = obj["matches"] as? [[String: Any]] {
            for m in matches.prefix(6) {
                let epId = "\(m["episodeId"] ?? "")"
                guard !epId.isEmpty, epId != "0", epId != "<null>", !seenIds.contains(epId) else { continue }
                let aTitle = (m["animeTitle"] as? String) ?? queryTitle
                let eTitle = (m["episodeTitle"] as? String) ?? ""
                let label = eTitle.isEmpty ? aTitle : "\(aTitle) · \(eTitle)"
                seenIds.insert(epId)
                candidates.append((epId, label))
            }
        }

        let topAnimes = Array((await searchTask).prefix(6))
        if !topAnimes.isEmpty {
            let animeEps = await withTaskGroup(of: (String, String)?.self) { group in
                for anime in topAnimes {
                    group.addTask {
                        guard let eps = try? await self.getEpisodes(animeId: anime.animeId) else { return nil }
                        let targetEp = eps.first(where: { $0.episodeNumber == epNum })
                            ?? (episodeIndex < eps.count ? eps[episodeIndex] : eps.first)
                        guard let ep = targetEp, !ep.episodeId.isEmpty, ep.episodeId != "0" else { return nil }
                        return (ep.episodeId, "\(anime.title) · \(ep.episodeTitle)")
                    }
                }
                var out: [(String, String)] = []
                for await res in group {
                    if let r = res { out.append(r) }
                }
                return out
            }
            for (epId, label) in animeEps where !seenIds.contains(epId) {
                seenIds.insert(epId)
                candidates.append((epId, label))
            }
        }

        guard !candidates.isEmpty else { return ("", []) }

        let fetched = await withTaskGroup(of: (String, [DanmakuComment])?.self) { group in
            for cand in candidates.prefix(8) {
                group.addTask {
                    guard let comments = try? await self.fetchComments(episodeId: cand.episodeId), !comments.isEmpty else {
                        return nil
                    }
                    return (cand.label, comments)
                }
            }
            var out: [(String, [DanmakuComment])] = []
            for await res in group {
                if let r = res { out.append(r) }
            }
            return out
        }

        let sorted = fetched.sorted { $0.1.count > $1.1.count }
        return sorted.first ?? ("", [])
    }

    func searchAnime(keyword: String) async throws -> [DanmakuAnimeResult] {
        let q = keyword.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return [] }
        let (base, isHidden) = resolveActiveBaseURL()
        let encoded = q.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? q
        let data = try await httpGet(urlStr: buildEndpoint(base: base, path: "/api/v2/search/anime?keyword=\(encoded)"), isHidden: isHidden)
        guard let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              let arr = obj["animes"] as? [[String: Any]] else { return [] }
        return arr.compactMap { item in
            let id = "\(item["animeId"] ?? "")"
            let title = (item["animeTitle"] as? String) ?? ""
            guard !id.isEmpty, !title.isEmpty else { return nil }
            return DanmakuAnimeResult(
                animeId: id,
                title: title,
                typeDesc: (item["typeDescription"] as? String) ?? "",
                episodeCount: (item["episodeCount"] as? Int) ?? 0
            )
        }
    }

    func getEpisodes(animeId: String) async throws -> [DanmakuEpisodeResult] {
        let (base, isHidden) = resolveActiveBaseURL()
        let encoded = animeId.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? animeId
        let data = try await httpGet(urlStr: buildEndpoint(base: base, path: "/api/v2/bangumi/\(encoded)"), isHidden: isHidden)
        guard let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any] else { return [] }
        let bangumi = (obj["bangumi"] as? [String: Any]) ?? obj
        guard let arr = bangumi["episodes"] as? [[String: Any]] else { return [] }
        return arr.enumerated().compactMap { idx, item in
            let epId = "\(item["episodeId"] ?? "")"
            guard !epId.isEmpty else { return nil }
            let epTitle = ((item["episodeTitle"] as? String) ?? "").isEmpty ? "第\(idx + 1)集" : (item["episodeTitle"] as! String)
            let epNum = (item["episodeNumber"] as? Int) ?? (idx + 1)
            return DanmakuEpisodeResult(episodeId: epId, episodeTitle: epTitle, episodeNumber: epNum)
        }
    }

    func fetchComments(episodeId: String) async throws -> [DanmakuComment] {
        let (base, isHidden) = resolveActiveBaseURL()
        let encoded = episodeId.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? episodeId
        let data = try await httpGet(urlStr: buildEndpoint(base: base, path: "/api/v2/comment/\(encoded)?format=json"), isHidden: isHidden)
        guard let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              let arr = obj["comments"] as? [[String: Any]] else { return [] }
        var out: [DanmakuComment] = []
        out.reserveCapacity(arr.count)
        for item in arr {
            let text = ((item["m"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !text.isEmpty else { continue }
            let pParts = ((item["p"] as? String) ?? "").split(separator: ",")
            guard let first = pParts.first, let timeSec = Double(first) else { continue }
            let mode = pParts.count > 1 ? (Int(pParts[1]) ?? 1) : 1
            let colorInt = pParts.count > 2 ? (Int(pParts[2]) ?? 16777215) : 16777215
            out.append(DanmakuComment(timeSec: timeSec, mode: mode, colorInt: colorInt, text: text))
        }
        out.sort { $0.timeSec < $1.timeSec }
        return out
    }


    private func localDanmakuURL(for key: String) -> URL {
        let fm = FileManager.default
        let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? fm.temporaryDirectory
        let dir = base.appendingPathComponent("tvbox_danmaku_cache", isDirectory: true)
        if !fm.fileExists(atPath: dir.path) {
            try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        }
        let digest = SHA256.hash(data: Data(key.utf8))
        let hex = digest.map { String(format: "%02x", $0) }.joined().prefix(32)
        return dir.appendingPathComponent("\(hex).json")
    }

    func hasLocalDanmaku(for key: String) -> Bool {
        let base = (key as NSString).deletingPathExtension
        for cand in [key, "\(base).mp4", "\(base).ts", "\(base).mkv", base] where !cand.isEmpty {
            let u = localDanmakuURL(for: cand)
            if let attrs = try? FileManager.default.attributesOfItem(atPath: u.path),
               let size = attrs[.size] as? NSNumber,
               size.intValue > 2 {
                return true
            }
        }
        return false
    }

    func saveLocalDanmaku(for key: String, comments: [DanmakuComment]) {
        guard !comments.isEmpty else { return }
        let arr: [[String: Any]] = comments.map { c in
            ["t": c.timeSec, "m": c.mode, "c": c.colorInt, "s": c.text]
        }
        if let data = try? JSONSerialization.data(withJSONObject: arr) {
            try? data.write(to: localDanmakuURL(for: key), options: .atomic)
        }
    }

    func loadLocalDanmaku(for key: String) -> [DanmakuComment] {
        let base = (key as NSString).deletingPathExtension
        let candidates = [key, "\(base).mp4", "\(base).ts", "\(base).mkv", base]
        var foundData: Data? = nil
        for cand in candidates where !cand.isEmpty {
            let u = localDanmakuURL(for: cand)
            if let d = try? Data(contentsOf: u), !d.isEmpty {
                foundData = d
                break
            }
        }
        guard let data = foundData,
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            return []
        }
        var out: [DanmakuComment] = []
        out.reserveCapacity(arr.count)
        for o in arr {
            guard let text = o["s"] as? String, !text.isEmpty else { continue }
            let t = (o["t"] as? Double) ?? Double(o["t"] as? Int ?? 0)
            let m = (o["m"] as? Int) ?? 1
            let c = (o["c"] as? Int) ?? 16777215
            out.append(DanmakuComment(timeSec: t, mode: m, colorInt: c, text: text))
        }
        out.sort { $0.timeSec < $1.timeSec }
        return out
    }

    func deleteLocalDanmaku(for key: String) {
        try? FileManager.default.removeItem(at: localDanmakuURL(for: key))
    }

    private func extractEpisodeNumber(_ text: String) -> Int? {
        guard let range = text.range(of: "\\d+", options: .regularExpression) else { return nil }
        return Int(text[range])
    }
}
