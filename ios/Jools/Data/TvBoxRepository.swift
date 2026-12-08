import Foundation
import JavaScriptCore
import CommonCrypto

struct TvBoxSubscription: Identifiable, Codable, Equatable {
    let id: String
    var name: String
    var url: String
    var isPreset: Bool
}

struct TvBoxRepoEntry: Identifiable, Equatable {
    var id: String { url }
    let name: String
    let url: String
}

struct TvBoxSite: Identifiable, Equatable, Codable {
    var id: String { key }
    let key: String
    let name: String
    let type: Int
    let api: String
    let searchable: Bool
    var ext: String = ""
    let playUrl: String

    var extHttpUrl: String {
        let t = ext.trimmingCharacters(in: .whitespacesAndNewlines)
        let tl = t.lowercased()
        if tl.hasPrefix("http://") || tl.hasPrefix("https://") { return t }
        if t.hasPrefix("{"), let d = t.data(using: .utf8),
           let obj = try? JSONSerialization.jsonObject(with: d) as? [String: Any] {
            for k in ["url", "api", "site", "host", "主页url"] {
                if let v = (obj[k] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) {
                    let vl = v.lowercased()
                    if vl.hasPrefix("http://") || vl.hasPrefix("https://") { return v }
                }
            }
        }
        if t.count >= 12 && t.count <= 512 && !t.contains("{") && !t.contains(" "),
           let decData = Data(base64Encoded: t, options: .ignoreUnknownCharacters),
           let decStr = String(data: decData, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines) {
            let dl = decStr.lowercased()
            if dl.hasPrefix("http://") || dl.hasPrefix("https://") { return decStr }
        }
        return ""
    }

    var isAppYsV2: Bool {
        return api.lowercased().contains("appysv2") && !extHttpUrl.isEmpty
    }

    var isXbpqOrXyq: Bool {
        let a = api.lowercased()
        return (a.contains("xbpq") || a.contains("xyqhiker") || a.contains("xyq")) && !ext.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var effectiveApi: String {
        let a = api.trimmingCharacters(in: .whitespacesAndNewlines)
        if a.lowercased().hasPrefix("http://") || a.lowercased().hasPrefix("https://") { return a }
        if !extHttpUrl.isEmpty { return extHttpUrl }
        return a
    }

    var isPythonSpider: Bool {
        let cleanApi = api.trimmingCharacters(in: .whitespacesAndNewlines).split(separator: "?").first.map(String.init) ?? ""
        let cleanExt = ext.trimmingCharacters(in: .whitespacesAndNewlines).split(separator: "?").first.map(String.init) ?? ""
        return cleanApi.lowercased().hasSuffix(".py") ||
            api.trimmingCharacters(in: .whitespacesAndNewlines).lowercased().hasPrefix("py_") ||
            cleanExt.lowercased().hasSuffix(".py")
    }

    var isJsSpider: Bool {
        if isPythonSpider { return false }
        let cleanApi = api.trimmingCharacters(in: .whitespacesAndNewlines).split(separator: "?").first.map(String.init) ?? ""
        let cleanExt = ext.trimmingCharacters(in: .whitespacesAndNewlines).split(separator: "?").first.map(String.init) ?? ""
        return cleanApi.lowercased().hasSuffix(".js") ||
            cleanExt.lowercased().hasSuffix(".js") ||
            api.lowercased().contains("drpy")
    }

    var isHttpDirectSupported: Bool {
        if isPythonSpider || isJsSpider { return false }
        if isAppYsV2 { return true }
        let eff = effectiveApi.lowercased()
        guard eff.hasPrefix("http://") || eff.hasPrefix("https://") else { return false }
        return type == 0 || type == 1 || type == 4 ||
            api.lowercased().hasPrefix("http://") ||
            api.lowercased().hasPrefix("https://") ||
            ext.lowercased().contains("provide/vod")
    }

    var isAnySupported: Bool {
        isHttpDirectSupported || isXbpqOrXyq || isJsSpider
    }
}

struct TvBoxParse: Identifiable, Equatable {
    var id: String { "\(name)_\(url)" }
    let name: String
    let type: Int
    let url: String
}

struct TvBoxParsedConfig {
    let repos: [TvBoxRepoEntry]
    let sites: [TvBoxSite]
    let parses: [TvBoxParse]
}

struct VodCategory: Identifiable, Equatable {
    var id: String { typeId }
    let typeId: String
    let typeName: String
}

struct VodItem: Identifiable, Equatable {
    var id: String { "\(siteKey)_\(vodId)_\(vodName)" }
    let vodId: String
    let vodName: String
    let vodPic: String
    let vodRemarks: String
    let vodYear: String
    let vodArea: String
    let vodActor: String
    let vodContent: String
    let typeName: String
    let siteKey: String
    let siteName: String
    var latencyMs: Int = -1
    var speedKbps: Double = -1.0
    var resolutionLabel: String = ""
    var siteApi: String = ""
    var episodeCount: Int = 0
}

struct VodEpisode: Identifiable, Equatable {
    var id: String { "\(name)_\(url)" }
    let name: String
    let url: String
}

struct VodPlayLine: Identifiable, Equatable {
    var id: String { flag }
    let flag: String
    let episodes: [VodEpisode]
}

struct VodDetail {
    let item: VodItem
    let playLines: [VodPlayLine]
}

struct TvBoxWatchHistory: Identifiable, Codable, Equatable {
    var id: String { "\(siteKey)_\(vodId)" }
    let siteKey: String
    let siteName: String
    let vodId: String
    let vodName: String
    let vodPic: String
    let episodeName: String
    let lineIndex: Int
    let episodeIndex: Int
    let positionSec: Double
    let updatedAt: Double
}

struct TvBoxOrganizeState: Equatable {
    var isRunning: Bool = false
    var hasRun: Bool = false
    var totalSteps: Int = 0
    var completedSteps: Int = 0
    var currentLabel: String = ""
    var totalSubs: Int = 0
    var builtinSubCount: Int = 0
    var customSubCount: Int = 0
    var collectedSiteCount: Int = 0
    var duplicateSkippedCount: Int = 0
    var failedSubs: [String] = []
    var subLogs: [String] = []
    var finishedAt: Date? = nil

    var progress: Double {
        guard totalSteps > 0 else { return 0 }
        return min(1.0, max(0.0, Double(completedSteps) / Double(totalSteps)))
    }
}

@MainActor
final class TvBoxRepository: ObservableObject {
    static let shared = TvBoxRepository()
    static let presetFanTaiYingId = "preset_fantaiying"
    static let presetFanTaiYingURL = "http://www.饭太硬.cc/tv"
    private static let fanTaiYingFallbacks = [
        "http://www.xn--sss604efuw.com/tv",
        "http://www.饭太硬.com/tv",
        "http://xn--sss604efuw.top/tv",
        "http://饭太硬.top/tv",
        "https://www.xn--sss604efuw.com/tv",
        "https://www.饭太硬.com/tv"
    ]

    @Published private(set) var subscriptions: [TvBoxSubscription] = []
    @Published var activeSubscriptionId: String = TvBoxRepository.presetFanTaiYingId
    @Published private(set) var watchHistory: [TvBoxWatchHistory] = []
    @Published var searchThreads: Int = 16
    @Published var downloadThreads: Int = 8
    @Published var organizeState = TvBoxOrganizeState()
    private var organizeTask: Task<Void, Never>?

    private func isBuiltinSub(_ sub: TvBoxSubscription) -> Bool {
        sub.isPreset ||
        sub.id == Self.presetFanTaiYingId ||
        sub.id == Self.builtinCmsDirectId ||
        sub.id.hasPrefix("builtin_") ||
        Self.defaultBuiltinSources.contains { $0.id == sub.id || $0.url == sub.url }
    }

    private let defaults = UserDefaults.standard
    private let subKey = "jools_tvbox_subscriptions"
    private let seededV2Key = "jools_tvbox_seeded_v3"
    private let activeSubKey = "jools_tvbox_active_sub"
    private let historyKey = "jools_tvbox_history"
    private let cachePrefix = "jools_tvbox_cfg_"
    private let activeSiteKey = "jools_tvbox_active_site"
    private let activeRepoUrlKey = "jools_tvbox_active_repo_url"
    private let searchHistoryKey = "jools_tvbox_search_history"

    static let builtinCmsDirectId = "builtin_cms_direct"

    static let builtinDirectCmsSites: [TvBoxSite] = [
        TvBoxSite(key: "builtin_dytt", name: "电影天堂资源", type: 1, api: "http://caiji.dyttzyapi.com/api.php/provide/vod/", searchable: true, ext: "", playUrl: ""),
        TvBoxSite(key: "builtin_lz", name: "量子资源", type: 1, api: "https://cj.lziapi.com/api.php/provide/vod/", searchable: true, ext: "", playUrl: ""),
        TvBoxSite(key: "builtin_ff", name: "非凡资源", type: 1, api: "https://cj.ffzyapi.com/api.php/provide/vod/", searchable: true, ext: "", playUrl: ""),
        TvBoxSite(key: "builtin_sn", name: "索尼资源", type: 1, api: "https://suoniapi.com/api.php/provide/vod/", searchable: true, ext: "", playUrl: ""),
        TvBoxSite(key: "builtin_bf", name: "暴风资源", type: 1, api: "https://bfzyapi.com/api.php/provide/vod/", searchable: true, ext: "", playUrl: ""),
        TvBoxSite(key: "builtin_wl", name: "卧龙资源", type: 1, api: "https://collect.wolongzy.cc/api.php/provide/vod/", searchable: true, ext: "", playUrl: ""),
        TvBoxSite(key: "builtin_js", name: "极速资源", type: 1, api: "https://jszyapi.com/api.php/provide/vod/", searchable: true, ext: "", playUrl: ""),
        TvBoxSite(key: "builtin_hn", name: "红牛资源", type: 1, api: "https://www.hongniuzy2.com/api.php/provide/vod/", searchable: true, ext: "", playUrl: ""),
        TvBoxSite(key: "builtin_gs", name: "光速资源", type: 1, api: "https://api.guangsuapi.com/api.php/provide/vod/", searchable: true, ext: "", playUrl: ""),
        TvBoxSite(key: "builtin_mt", name: "茅台资源", type: 1, api: "https://mtzy.me/api.php/provide/vod/", searchable: true, ext: "", playUrl: "")
    ]

    private static let defaultBuiltinSources: [TvBoxSubscription] = [
        TvBoxSubscription(id: presetFanTaiYingId, name: "饭太硬", url: presetFanTaiYingURL, isPreset: false),
        TvBoxSubscription(id: builtinCmsDirectId, name: "精选直连片源", url: "builtin://cms_direct", isPreset: false),
        TvBoxSubscription(id: "builtin_feimao", name: "肥猫多仓", url: "http://肥猫.com", isPreset: false),
        TvBoxSubscription(id: "builtin_xc", name: "采集直连源 (XC)", url: "https://raw.githubusercontent.com/hy5528/tvbox/main/XC.json", isPreset: false),
        TvBoxSubscription(id: "builtin_dianshi", name: "Qist 电视直连源", url: "https://raw.githubusercontent.com/qist/tvbox/master/dianshi.json", isPreset: false),
        TvBoxSubscription(id: "builtin_zy", name: "采集接口大全 (zy)", url: "https://raw.githubusercontent.com/hd9211/Tvbox1/main/zy.json", isPreset: false),
        TvBoxSubscription(id: "builtin_gao", name: "高天流云 (0821)", url: "https://raw.githubusercontent.com/gaotianliuyun/gao/master/0821.json", isPreset: false)
    ]

    private init() {
        reload()
    }

    func reload() {
        var existing: [TvBoxSubscription] = []
        if let data = defaults.data(forKey: subKey),
           let decoded = try? JSONDecoder().decode([TvBoxSubscription].self, from: data) {
            existing = decoded.map {
                let u = ($0.id == Self.presetFanTaiYingId && $0.url == "http://www.饭太硬.com/tv") ? Self.presetFanTaiYingURL : $0.url
                return TvBoxSubscription(id: $0.id, name: $0.name, url: u, isPreset: false)
            }
        }
        if !defaults.bool(forKey: seededV2Key) {
            let existingIds = Set(existing.map { $0.id })
            let existingUrls = Set(existing.map { $0.url })
            let toAdd = Self.defaultBuiltinSources.filter { !existingIds.contains($0.id) && !existingUrls.contains($0.url) }
            let merged = toAdd + existing
            if let data = try? JSONEncoder().encode(merged) {
                defaults.set(data, forKey: subKey)
            }
            defaults.set(true, forKey: seededV2Key)
            subscriptions = merged
        } else {
            subscriptions = existing
        }
        let saved = defaults.string(forKey: activeSubKey) ?? ""
        activeSubscriptionId = subscriptions.first(where: { $0.id == saved })?.id
            ?? subscriptions.first(where: { $0.id == "builtin_gao" })?.id
            ?? subscriptions.first?.id
            ?? "builtin_gao" 

        let savedThreads = defaults.integer(forKey: "tvbox_search_threads")
        if savedThreads >= 1 && savedThreads <= 64 {
            searchThreads = savedThreads
        }
        let savedDlThreads = defaults.integer(forKey: "tvbox_download_threads")
        if savedDlThreads > 0 {
            downloadThreads = min(16, max(1, savedDlThreads))
        }

        if let hData = defaults.data(forKey: historyKey),
           let hist = try? JSONDecoder().decode([TvBoxWatchHistory].self, from: hData) {
            watchHistory = hist.sorted { $0.updatedAt > $1.updatedAt }
        } else {
            watchHistory = []
        }
    }

    func moveSubscriptions(fromOffsets: IndexSet, toOffset: Int) {
        subscriptions.move(fromOffsets: fromOffsets, toOffset: toOffset)
        if let data = try? JSONEncoder().encode(subscriptions) {
            defaults.set(data, forKey: subKey)
        }
    }

    func selectSubscription(_ id: String) {
        activeSubscriptionId = id
        defaults.set(id, forKey: activeSubKey)
    }

    func addSubscription(name: String, url: String) -> TvBoxSubscription {
        let cleanUrl = url.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let item = TvBoxSubscription(
            id: "sub_\(UUID().uuidString)",
            name: cleanName.isEmpty ? "自定义影视源" : cleanName,
            url: cleanUrl,
            isPreset: false
        )
        let all = subscriptions + [item]
        if let data = try? JSONEncoder().encode(all) {
            defaults.set(data, forKey: subKey)
        }
        reload()
        selectSubscription(item.id)
        return item
    }

    func updateSubscription(_ id: String, name: String, url: String) {
        let cleanUrl = url.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanUrl.isEmpty else { return }
        let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let all = subscriptions.map { sub in
            if sub.id == id {
                return TvBoxSubscription(id: sub.id, name: cleanName.isEmpty ? sub.name : cleanName, url: cleanUrl, isPreset: false)
            }
            return sub
        }
        if let data = try? JSONEncoder().encode(all) {
            defaults.set(data, forKey: subKey)
        }
        defaults.removeObject(forKey: cachePrefix + id)
        reload()
    }

    func deleteSubscription(_ id: String) {
        let all = subscriptions.filter { $0.id != id }
        if let data = try? JSONEncoder().encode(all) {
            defaults.set(data, forKey: subKey)
        }
        defaults.removeObject(forKey: cachePrefix + id)
        if activeSubscriptionId == id, let first = all.first {
            selectSubscription(first.id)
        }
        reload()
    }

    private var mergedPoolURL: URL {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("tvbox_merged_sites_v1.json")
    }

    private func normalizeDedupUrl(_ raw: String) -> String {
        var s = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if s.hasPrefix("https://") {
            s.removeFirst("https://".count)
        } else if s.hasPrefix("http://") {
            s.removeFirst("http://".count)
        }
        return s.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
    }

    private func siteDedupKey(_ site: TvBoxSite) -> String {
        if site.isHttpDirectSupported {
            return "http|\(normalizeDedupUrl(site.effectiveApi))"
        }
        let apiNorm = normalizeDedupUrl(site.api)
        let extTrim = site.ext.trimmingCharacters(in: .whitespacesAndNewlines)
        let extLow = extTrim.lowercased()
        let extNorm = (extLow.hasPrefix("http://") || extLow.hasPrefix("https://")) ? normalizeDedupUrl(extTrim) : extTrim
        return "plugin|\(apiNorm)|\(extNorm)"
    }


    func refreshSingleSubscription(_ sub: TvBoxSubscription) async -> Result<Int, Error> {
        do {
            let cfg: TvBoxParsedConfig
            if sub.id == Self.builtinCmsDirectId || sub.url == "builtin://cms_direct" {
                cfg = TvBoxParsedConfig(repos: [], sites: Self.builtinDirectCmsSites, parses: [])
            } else {
                cfg = try await loadConfig(sub: sub)
            }
            var collected: [TvBoxSite] = cfg.sites.filter { $0.isAnySupported && $0.searchable }
            if !cfg.repos.isEmpty {
                let innerConfigs = await withTaskGroup(of: TvBoxParsedConfig?.self) { group in
                    for r in cfg.repos.prefix(30) {
                        group.addTask {
                            try? await self.loadConfig(sub: sub, overrideURL: r.url)
                        }
                    }
                    var out: [TvBoxParsedConfig] = []
                    for await c in group {
                        if let c { out.append(c) }
                    }
                    return out
                }
                for rc in innerConfigs {
                    collected.append(contentsOf: rc.sites.filter { $0.isAnySupported && $0.searchable })
                }
            }
            let existing = loadMergedSitePool()
            var seen = Set<String>()
            var merged: [TvBoxSite] = []
            for s in collected {
                if seen.insert(siteDedupKey(s)).inserted { merged.append(s) }
            }
            for s in existing {
                if seen.insert(siteDedupKey(s)).inserted { merged.append(s) }
            }
            if !merged.isEmpty {
                saveMergedSitePool(merged)
            }
            return .success(collected.count)
        } catch {
            return .failure(error)
        }
    }

    func loadMergedSitePool() -> [TvBoxSite] {
        guard let data = try? Data(contentsOf: mergedPoolURL),
              let decoded = try? JSONDecoder().decode([TvBoxSite].self, from: data) else {
            return []
        }
        return decoded.filter { $0.isAnySupported && $0.searchable }
    }

    private func saveMergedSitePool(_ sites: [TvBoxSite]) {
        if let data = try? JSONEncoder().encode(sites) {
            try? data.write(to: mergedPoolURL, options: .atomic)
        }
    }

    func syncMergedSitePoolInBackground(currentSites: [TvBoxSite] = [], forceRefreshSubs: Bool = true) async -> [TvBoxSite] {
        var result: [TvBoxSite] = []
        var seen = Set<String>()
        func addSite(_ s: TvBoxSite) {
            if s.isAnySupported && s.searchable && seen.insert(siteDedupKey(s)).inserted {
                result.append(s)
            }
        }

        var seenSubUrls = Set<String>()
        let orderedSubs = subscriptions
            .sorted { (!isBuiltinSub($0)) && isBuiltinSub($1) }
            .filter { seenSubUrls.insert(normalizeDedupUrl($0.url)).inserted }
        let loadedConfigs = await withTaskGroup(of: (TvBoxSubscription, TvBoxParsedConfig?).self) { group in
            for sub in orderedSubs {
                group.addTask {
                    if sub.id == Self.builtinCmsDirectId || sub.url == "builtin://cms_direct" {
                        return (sub, TvBoxParsedConfig(repos: [], sites: Self.builtinDirectCmsSites, parses: []))
                    }
                    var cfg: TvBoxParsedConfig? = nil
                    if forceRefreshSubs {
                        cfg = try? await self.loadConfig(sub: sub)
                    }
                    if cfg == nil {
                        cfg = await self.cachedConfig(for: sub.id)
                    }
                    if cfg == nil {
                        cfg = try? await self.loadConfig(sub: sub)
                    }
                    return (sub, cfg)
                }
            }
            var out: [(TvBoxSubscription, TvBoxParsedConfig)] = []
            for await (sub, cfg) in group {
                if let cfg { out.append((sub, cfg)) }
            }
            return out
        }

        var multiRepoTargets: [(TvBoxSubscription, TvBoxRepoEntry)] = []
        for (sub, cfg) in loadedConfigs {
            cfg.sites.forEach { addSite($0) }
            for r in cfg.repos { multiRepoTargets.append((sub, r)) }
        }
        currentSites.forEach { addSite($0) }

        if !multiRepoTargets.isEmpty {
            var seenRepoUrl = Set<String>()
            let uniqueRepos = Array(multiRepoTargets.filter { seenRepoUrl.insert($0.1.url).inserted }.prefix(100))
            let innerConfigs = await withTaskGroup(of: TvBoxParsedConfig?.self) { group in
                for (sub, repoEntry) in uniqueRepos {
                    group.addTask {
                        try? await self.loadConfig(sub: sub, overrideURL: repoEntry.url)
                    }
                }
                var out: [TvBoxParsedConfig] = []
                for await c in group {
                    if let c { out.append(c) }
                }
                return out
            }
            for cfg in innerConfigs {
                cfg.sites.forEach { addSite($0) }
            }
        }
        Self.builtinDirectCmsSites.forEach { addSite($0) }
        if !result.isEmpty {
            saveMergedSitePool(result)
        }
        return result
    }

    func startOrganizeAllSubscriptions(currentSites: [TvBoxSite] = [], forceRestart: Bool = false) {
        if organizeState.isRunning && !forceRestart { return }
        if forceRestart {
            organizeTask?.cancel()
        }
        let orderedSubs = subscriptions.sorted { (!isBuiltinSub($0)) && isBuiltinSub($1) }
        let builtinCount = orderedSubs.filter { isBuiltinSub($0) }.count
        let customCount = orderedSubs.count - builtinCount

        var result: [TvBoxSite] = []
        var seen = Set<String>()
        var dupSkipped = 0
        func addSite(_ s: TvBoxSite) -> Bool {
            guard s.isAnySupported && s.searchable else { return false }
            if seen.insert(siteDedupKey(s)).inserted {
                result.append(s)
                return true
            } else {
                dupSkipped += 1
                return false
            }
        }
        for s in currentSites { _ = addSite(s) }

        organizeState = TvBoxOrganizeState(
            isRunning: true,
            hasRun: true,
            totalSteps: max(1, orderedSubs.count),
            completedSteps: 0,
            currentLabel: "正在准备整理 \(orderedSubs.count) 个订阅源...",
            totalSubs: orderedSubs.count,
            builtinSubCount: builtinCount,
            customSubCount: customCount,
            collectedSiteCount: result.count,
            failedSubs: [],
            subLogs: [],
            finishedAt: nil
        )

        organizeTask = Task { [weak self] in
            guard let self else { return }
            var logs: [String] = []
            var failed: [String] = []
            var multiRepoTargets: [(TvBoxSubscription, TvBoxRepoEntry)] = []

            await withTaskGroup(of: (TvBoxSubscription, TvBoxParsedConfig?).self) { group in
                var idx = 0
                let maxConc = 4
                while idx < min(maxConc, orderedSubs.count) {
                    let sub = orderedSubs[idx]
                    group.addTask {
                        if sub.id == Self.builtinCmsDirectId || sub.url == "builtin://cms_direct" {
                            return (sub, TvBoxParsedConfig(repos: [], sites: Self.builtinDirectCmsSites, parses: []))
                        }
                        var cfg = try? await self.loadConfig(sub: sub)
                        if cfg == nil {
                            cfg = await self.cachedConfig(for: sub.id)
                        }
                        return (sub, cfg)
                    }
                    idx += 1
                }
                while let (sub, cfg) = await group.next() {
                    if Task.isCancelled { break }
                    let isBuiltin = self.isBuiltinSub(sub)
                    let tag = isBuiltin ? "内置" : "自建"
                    if let cfg {
                        var addedCount = 0
                        for s in cfg.sites {
                            if addSite(s) { addedCount += 1 }
                        }
                        for r in cfg.repos { multiRepoTargets.append((sub, r)) }
                        let searchableInCfg = cfg.sites.filter { $0.isAnySupported && $0.searchable }.count
                        let repoNote = cfg.repos.isEmpty ? "" : " (+\(cfg.repos.count) 子仓)"
                        logs.append("[\(tag)] \(sub.name) · 共\(searchableInCfg)站，新增\(addedCount)站\(repoNote)")
                    } else {
                        failed.append(sub.name)
                        logs.append("[失败] [\(tag)] \(sub.name) · 获取超时或解析失败")
                    }
                    self.organizeState.completedSteps += 1
                    self.organizeState.currentLabel = "已处理: \(sub.name)"
                    self.organizeState.collectedSiteCount = result.count
                    self.organizeState.duplicateSkippedCount = dupSkipped
                    self.organizeState.failedSubs = failed
                    self.organizeState.subLogs = logs

                    if idx < orderedSubs.count {
                        let nextSub = orderedSubs[idx]
                        group.addTask {
                            if nextSub.id == Self.builtinCmsDirectId || nextSub.url == "builtin://cms_direct" {
                                return (nextSub, TvBoxParsedConfig(repos: [], sites: Self.builtinDirectCmsSites, parses: []))
                            }
                            var cfg = try? await self.loadConfig(sub: nextSub)
                            if cfg == nil {
                                cfg = await self.cachedConfig(for: nextSub.id)
                            }
                            return (nextSub, cfg)
                        }
                        idx += 1
                    }
                }
            }

            if Task.isCancelled { return }

            var seenRepoUrl = Set<String>()
            let uniqueRepos = Array(multiRepoTargets.filter { seenRepoUrl.insert($0.1.url).inserted }.prefix(100))
            if !uniqueRepos.isEmpty {
                self.organizeState.totalSteps += uniqueRepos.count
                self.organizeState.currentLabel = "正在整理 \(uniqueRepos.count) 个多仓子源..."
                await withTaskGroup(of: (TvBoxRepoEntry, TvBoxParsedConfig?).self) { group in
                    var rIdx = 0
                    let maxConc = 6
                    while rIdx < min(maxConc, uniqueRepos.count) {
                        let (sub, repoEntry) = uniqueRepos[rIdx]
                        group.addTask {
                            let c = try? await self.loadConfig(sub: sub, overrideURL: repoEntry.url)
                            return (repoEntry, c)
                        }
                        rIdx += 1
                    }
                    while let (repoEntry, cfg) = await group.next() {
                        if Task.isCancelled { break }
                        if let cfg {
                            var addedCount = 0
                            for s in cfg.sites {
                                if addSite(s) { addedCount += 1 }
                            }
                            if addedCount > 0 {
                                logs.append("[子仓] \(repoEntry.name) · 新增\(addedCount)站")
                            }
                        }
                        self.organizeState.completedSteps += 1
                        self.organizeState.currentLabel = "已整理子仓: \(repoEntry.name)"
                        self.organizeState.collectedSiteCount = result.count
                        self.organizeState.duplicateSkippedCount = dupSkipped
                        self.organizeState.subLogs = logs

                        if rIdx < uniqueRepos.count {
                            let (sub, nextEntry) = uniqueRepos[rIdx]
                            group.addTask {
                                let c = try? await self.loadConfig(sub: sub, overrideURL: nextEntry.url)
                                return (nextEntry, c)
                            }
                            rIdx += 1
                        }
                    }
                }
            }

            if Task.isCancelled { return }
            Self.builtinDirectCmsSites.forEach { _ = addSite($0) }
            if !result.isEmpty {
                self.saveMergedSitePool(result)
            }
            self.organizeState.isRunning = false
            self.organizeState.hasRun = true
            self.organizeState.completedSteps = max(1, self.organizeState.totalSteps)
            self.organizeState.currentLabel = "整理完成，保留 \(result.count) 个站点（已自动去重 \(dupSkipped) 个）"
            self.organizeState.collectedSiteCount = result.count
            self.organizeState.duplicateSkippedCount = dupSkipped
            self.organizeState.failedSubs = failed
            self.organizeState.subLogs = logs
            self.organizeState.finishedAt = Date()
        }
    }

    func collectCachedHttpDirectSites(currentSites: [TvBoxSite]) -> [TvBoxSite] {
        var result: [TvBoxSite] = []
        var seen = Set<String>()
        for s in currentSites where s.isAnySupported && s.searchable {
            if seen.insert(siteDedupKey(s)).inserted { result.append(s) }
        }
        for s in loadMergedSitePool() where s.isAnySupported && s.searchable {
            if seen.insert(siteDedupKey(s)).inserted { result.append(s) }
        }
        for s in Self.builtinDirectCmsSites {
            if seen.insert(siteDedupKey(s)).inserted {
                result.append(s)
            }
        }
        for sub in subscriptions.sorted { (!isBuiltinSub($0)) && isBuiltinSub($1) } {
            let cfg: TvBoxParsedConfig?
            if let c = cachedConfig(for: sub.id) {
                cfg = c
            } else if sub.id == Self.builtinCmsDirectId || sub.url == "builtin://cms_direct" {
                cfg = TvBoxParsedConfig(repos: [], sites: Self.builtinDirectCmsSites, parses: [])
            } else {
                cfg = nil
            }
            if let sites = cfg?.sites {
                for s in sites where s.isAnySupported && s.searchable {
                    if seen.insert(siteDedupKey(s)).inserted {
                        result.append(s)
                    }
                }
            }
            if result.count >= 2000 { break }
        }
        return Array(result.prefix(2000))
    }

    func collectHttpDirectSites(currentSites: [TvBoxSite]) async -> [TvBoxSite] {
        var result: [TvBoxSite] = []
        var seen = Set<String>()
        for s in currentSites where s.isAnySupported && s.searchable {
            if seen.insert(siteDedupKey(s)).inserted { result.append(s) }
        }
        for s in loadMergedSitePool() where s.isAnySupported && s.searchable {
            if seen.insert(siteDedupKey(s)).inserted { result.append(s) }
        }
        for s in Self.builtinDirectCmsSites {
            if seen.insert(siteDedupKey(s)).inserted {
                result.append(s)
            }
        }
        for sub in subscriptions.sorted { (!isBuiltinSub($0)) && isBuiltinSub($1) } {
            let cfg: TvBoxParsedConfig?
            if let c = cachedConfig(for: sub.id) {
                cfg = c
            } else if sub.id == Self.builtinCmsDirectId || sub.url == "builtin://cms_direct" {
                cfg = TvBoxParsedConfig(repos: [], sites: Self.builtinDirectCmsSites, parses: [])
            } else {
                cfg = nil
            }
            if let sites = cfg?.sites {
                for s in sites where s.isAnySupported && s.searchable {
                    if seen.insert(siteDedupKey(s)).inserted {
                        result.append(s)
                    }
                }
            }
            if result.count >= 2000 { break }
        }
        var multiRepoTargets: [(TvBoxSubscription, TvBoxRepoEntry)] = []
        for sub in subscriptions.sorted { (!isBuiltinSub($0)) && isBuiltinSub($1) } {
            if let cached = cachedConfig(for: sub.id), !cached.repos.isEmpty {
                for r in cached.repos.prefix(6) { multiRepoTargets.append((sub, r)) }
            }
        }
        let uncachedSubs = subscriptions.filter { sub in
            sub.id != Self.builtinCmsDirectId && sub.url != "builtin://cms_direct" && cachedConfig(for: sub.id) == nil
        }
        if !uncachedSubs.isEmpty && result.count < 2000 {
            let loadedPairs = await withTaskGroup(of: (TvBoxSubscription, TvBoxParsedConfig?)?.self) { group in
                for sub in uncachedSubs {
                    group.addTask {
                        let c = try? await self.loadConfig(sub: sub)
                        return (sub, c)
                    }
                }
                var out: [(TvBoxSubscription, TvBoxParsedConfig)] = []
                let deadline = Date().addingTimeInterval(3.5)
                for await pair in group {
                    if let (sub, c) = pair, let c { out.append((sub, c)) }
                    if Date() >= deadline { group.cancelAll(); break }
                }
                return out
            }
            for (sub, cfg) in loadedPairs {
                for s in cfg.sites where s.isAnySupported && s.searchable {
                    if seen.insert(siteDedupKey(s)).inserted { result.append(s) }
                }
                for r in cfg.repos.prefix(6) { multiRepoTargets.append((sub, r)) }
                if result.count >= 2000 { break }
            }
        }
        if !multiRepoTargets.isEmpty && result.count < 2000 {
            var seenRepoUrl = Set<String>()
            let uniqueRepos = multiRepoTargets.filter { seenRepoUrl.insert($0.1.url).inserted }.prefix(12)
            let innerConfigs = await withTaskGroup(of: TvBoxParsedConfig?.self) { group in
                for (sub, repoEntry) in uniqueRepos {
                    group.addTask {
                        try? await self.loadConfig(sub: sub, overrideURL: repoEntry.url)
                    }
                }
                var out: [TvBoxParsedConfig] = []
                let deadline = Date().addingTimeInterval(3.0)
                for await c in group {
                    if let c { out.append(c) }
                    if Date() >= deadline { group.cancelAll(); break }
                }
                return out
            }
            for cfg in innerConfigs {
                for s in cfg.sites where s.isAnySupported && s.searchable {
                    if seen.insert(siteDedupKey(s)).inserted { result.append(s) }
                }
                if result.count >= 2000 { break }
            }
        }
        return Array(result.prefix(2000))
    }

    func setSearchThreads(_ value: Int) {
        let clamped = max(1, min(64, value))
        searchThreads = clamped
        defaults.set(clamped, forKey: "tvbox_search_threads")
    }

    func setDownloadThreads(_ value: Int) {
        let clamped = max(1, min(16, value))
        downloadThreads = clamped
        defaults.set(clamped, forKey: "tvbox_download_threads")
    }

    func searchSitesConcurrently(
        sites: [TvBoxSite],
        keyword: String,
        threads: Int? = nil,
        onPartial: (@MainActor @Sendable ([VodItem]) -> Void)? = nil
    ) async -> [VodItem] {
        let builtinKeys = Set(Self.builtinDirectCmsSites.map { $0.key })
        let rawHttp = sites.filter { $0.isHttpDirectSupported && $0.searchable }
        let httpTargets = Array((rawHttp.filter { builtinKeys.contains($0.key) } + rawHttp.filter { !builtinKeys.contains($0.key) }).prefix(1500))
        let ruleTargets = Array(sites.filter { !$0.isHttpDirectSupported && $0.isAnySupported && $0.searchable }.prefix(300))
        guard !httpTargets.isEmpty || !ruleTargets.isEmpty else { return [] }
        let httpLimit = max(24, min(36, threads ?? searchThreads))
        let ruleLimit = 8
        let normKw = normalizeSearchText(keyword)
        let deadline = Date().addingTimeInterval(75.0)

        @MainActor
        final class SearchLaneState {
            var combined: [VodItem] = []
            var lastEmit = Date.distantPast
        }
        let acc = SearchLaneState()

        @MainActor
        func runLane(targets: [TvBoxSite], limit: Int) async {
            guard !targets.isEmpty else { return }
            await withTaskGroup(of: [VodItem].self) { group in
                var idx = 0
                while idx < min(limit, targets.count) {
                    let site = targets[idx]
                    group.addTask {
                        await self.searchSite(site: site, keyword: keyword)
                    }
                    idx += 1
                }
                while let part = await group.next() {
                    if !part.isEmpty {
                        acc.combined.append(contentsOf: part)
                        if let onPartial, Date().timeIntervalSince(acc.lastEmit) >= 0.15 {
                            acc.lastEmit = Date()
                            let ranked = self.rankSearchResults(acc.combined, normKw: normKw)
                            await onPartial(ranked)
                        }
                    }
                    if Date() >= deadline {
                        group.cancelAll()
                        break
                    }
                    if idx < targets.count {
                        let nextSite = targets[idx]
                        group.addTask {
                            await self.searchSite(site: nextSite, keyword: keyword)
                        }
                        idx += 1
                    }
                }
            }
        }

        async let httpTask: Void = runLane(targets: httpTargets, limit: httpLimit)
        async let ruleTask: Void = runLane(targets: ruleTargets, limit: ruleLimit)
        _ = await (httpTask, ruleTask)

        let finalRanked = self.rankSearchResults(acc.combined, normKw: normKw)
        if let onPartial {
            await onPartial(finalRanked)
        }
        return finalRanked
    }

    private func rankSearchResults(_ rawItems: [VodItem], normKw: String) -> [VodItem] {
        var seenIds = Set<String>()
        var dedupedRaw: [VodItem] = []
        dedupedRaw.reserveCapacity(rawItems.count)
        for item in rawItems {
            let uid = "\(item.siteKey)_\(item.vodId)_\(item.vodName)"
            if seenIds.insert(uid).inserted {
                dedupedRaw.append(item)
            }
        }
        var bestPicByTitle: [String: String] = [:]
        for item in dedupedRaw {
            let k = normalizeSearchText(item.vodName)
            let p = item.vodPic.trimmingCharacters(in: .whitespacesAndNewlines)
            if !k.isEmpty && !p.isEmpty && bestPicByTitle[k] == nil {
                bestPicByTitle[k] = p
            }
        }
        let items = dedupedRaw.map { item -> VodItem in
            if item.vodPic.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
               let sharedPic = bestPicByTitle[normalizeSearchText(item.vodName)] {
                return VodItem(
                    vodId: item.vodId, vodName: item.vodName, vodPic: sharedPic,
                    vodRemarks: item.vodRemarks, vodYear: item.vodYear, vodArea: item.vodArea,
                    vodActor: item.vodActor, vodContent: item.vodContent, typeName: item.typeName,
                    siteKey: item.siteKey, siteName: item.siteName, latencyMs: item.latencyMs,
                    speedKbps: item.speedKbps, resolutionLabel: item.resolutionLabel, siteApi: item.siteApi
                )
            }
            return item
        }
        guard !normKw.isEmpty else { return items }
        return items.compactMap { item -> (VodItem, Int)? in
            let score = scoreSearchRelevance(item: item, normKw: normKw)
            return score > 0 ? (item, score) : nil
        }
        .sorted { a, b in
            if a.1 != b.1 { return a.1 > b.1 }
            let sa = a.0.speedKbps > 0 ? a.0.speedKbps : -1.0
            let sb = b.0.speedKbps > 0 ? b.0.speedKbps : -1.0
            if abs(sa - sb) > 0.01 { return sa > sb }
            let la = a.0.latencyMs > 0 ? a.0.latencyMs : Int.max
            let lb = b.0.latencyMs > 0 ? b.0.latencyMs : Int.max
            return la < lb
        }
        .map { $0.0 }
    }

    private func normalizeSearchText(_ text: String) -> String {
        let lower = text.lowercased()
        let allowed = CharacterSet.alphanumerics
        return String(lower.unicodeScalars.filter { allowed.contains($0) })
    }

    private func scoreSearchRelevance(item: VodItem, normKw: String) -> Int {
        guard !normKw.isEmpty else { return 1 }
        let normTitle = normalizeSearchText(item.vodName)
        if !normTitle.isEmpty {
            if normTitle == normKw { return 1000 }
            if normTitle.hasPrefix(normKw) {
                return 850 - min(100, normTitle.count - normKw.count)
            }
            if normTitle.contains(normKw) {
                return 700 - min(150, normTitle.count - normKw.count)
            }
            if normKw.count >= 2 && normKw.contains(normTitle) && normTitle.count >= 2 {
                return 450
            }
            let kwChars = Set(normKw)
            let titleChars = Set(normTitle)
            let matchCount = kwChars.filter { titleChars.contains($0) }.count
            let ratio = Double(matchCount) / Double(max(1, kwChars.count))
            if normKw.count >= 2 && ratio >= 0.50 {
                return Int(ratio * 320.0)
            }
        }
        let normExtra = normalizeSearchText("\(item.vodActor) \(item.vodRemarks)")
        if normExtra.contains(normKw) {
            return 320
        }
        let normContent = normalizeSearchText(item.vodContent)
        if normContent.contains(normKw) {
            return 200
        }
        return 0
    }

    struct HomeWallCache {
        let siteKey: String
        let siteName: String
        let selectedCategoryId: String
        let categories: [VodCategory]
        let items: [VodItem]
        let lastRefreshDate: String
        let isDoubanFallback: Bool
    }

    func todayDateString() -> String {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: Date())
    }

    func getCachedHomeWall() -> HomeWallCache? {
        guard let raw = defaults.string(forKey: "tvbox_home_wall_cache"),
              let data = raw.data(using: .utf8),
              let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
              let siteKey = obj["siteKey"] as? String, !siteKey.isEmpty else { return nil }
        let catsArr = obj["categories"] as? [[String: Any]] ?? []
        let cats = catsArr.compactMap { c -> VodCategory? in
            guard let id = c["typeId"] as? String, let name = c["typeName"] as? String else { return nil }
            return VodCategory(typeId: id, typeName: name)
        }
        let itemsArr = obj["items"] as? [[String: Any]] ?? []
        let items = itemsArr.compactMap { it -> VodItem? in
            guard let vid = it["vodId"] as? String, let vname = it["vodName"] as? String else { return nil }
            return VodItem(
                vodId: vid,
                vodName: vname,
                vodPic: it["vodPic"] as? String ?? "",
                vodRemarks: it["vodRemarks"] as? String ?? "",
                vodYear: it["vodYear"] as? String ?? "",
                vodArea: it["vodArea"] as? String ?? "",
                vodActor: it["vodActor"] as? String ?? "",
                vodContent: it["vodContent"] as? String ?? "",
                typeName: it["typeName"] as? String ?? "",
                siteKey: it["siteKey"] as? String ?? "",
                siteName: it["siteName"] as? String ?? "",
                siteApi: it["siteApi"] as? String ?? ""
            )
        }
        guard !items.isEmpty else { return nil }
        return HomeWallCache(
            siteKey: siteKey,
            siteName: obj["siteName"] as? String ?? "",
            selectedCategoryId: obj["selectedCategoryId"] as? String ?? "",
            categories: cats,
            items: items,
            lastRefreshDate: obj["lastRefreshDate"] as? String ?? "",
            isDoubanFallback: obj["isDoubanFallback"] as? Bool ?? false
        )
    }

    func saveCachedHomeWall(
        site: TvBoxSite,
        selectedCategoryId: String,
        categories: [VodCategory],
        items: [VodItem],
        isDoubanFallback: Bool = false,
        refreshDate: String? = nil
    ) {
        guard !items.isEmpty else { return }
        let catsArr: [[String: Any]] = categories.map { ["typeId": $0.typeId, "typeName": $0.typeName] }
        let itemsArr: [[String: Any]] = items.prefix(60).map {
            [
                "vodId": $0.vodId,
                "vodName": $0.vodName,
                "vodPic": $0.vodPic,
                "vodRemarks": $0.vodRemarks,
                "vodYear": $0.vodYear,
                "vodArea": $0.vodArea,
                "vodActor": $0.vodActor,
                "vodContent": $0.vodContent,
                "typeName": $0.typeName,
                "siteKey": $0.siteKey,
                "siteName": $0.siteName,
                "siteApi": $0.siteApi
            ]
        }
        let root: [String: Any] = [
            "siteKey": site.key,
            "siteName": site.name,
            "selectedCategoryId": selectedCategoryId,
            "categories": catsArr,
            "items": itemsArr,
            "lastRefreshDate": refreshDate ?? todayDateString(),
            "isDoubanFallback": isDoubanFallback
        ]
        if let data = try? JSONSerialization.data(withJSONObject: root),
           let str = String(data: data, encoding: .utf8) {
            defaults.set(str, forKey: "tvbox_home_wall_cache")
        }
    }

    func savedActiveSiteKey() -> String {
        defaults.string(forKey: activeSiteKey) ?? ""
    }

    func saveActiveSiteKey(_ key: String) {
        defaults.set(key, forKey: activeSiteKey)
    }

    func savedSiteCategoryId(siteKey: String) -> String {
        guard !siteKey.isEmpty,
              let map = defaults.dictionary(forKey: "tvbox_site_category_map") as? [String: String] else { return "" }
        return map[siteKey] ?? ""
    }

    func saveSiteCategoryId(siteKey: String, categoryId: String) {
        guard !siteKey.isEmpty else { return }
        var map = (defaults.dictionary(forKey: "tvbox_site_category_map") as? [String: String]) ?? [:]
        if categoryId.isEmpty {
            map.removeValue(forKey: siteKey)
        } else {
            map[siteKey] = categoryId
        }
        defaults.set(map, forKey: "tvbox_site_category_map")
    }

    func savedActiveRepoUrl() -> String {
        defaults.string(forKey: activeRepoUrlKey) ?? ""
    }

    func saveActiveRepoUrl(_ url: String) {
        defaults.set(url, forKey: activeRepoUrlKey)
    }

    func getSearchHistory() -> [String] {
        defaults.stringArray(forKey: searchHistoryKey) ?? []
    }

    @discardableResult
    func addSearchHistory(_ query: String) -> [String] {
        let clean = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return getSearchHistory() }
        var list = getSearchHistory().filter { $0.caseInsensitiveCompare(clean) != .orderedSame }
        list.insert(clean, at: 0)
        if list.count > 30 { list = Array(list.prefix(30)) }
        defaults.set(list, forKey: searchHistoryKey)
        return list
    }

    @discardableResult
    func removeSearchHistory(_ query: String) -> [String] {
        let list = getSearchHistory().filter { $0 != query }
        defaults.set(list, forKey: searchHistoryKey)
        return list
    }

    func cachedConfig(for subId: String) -> TvBoxParsedConfig? {
        guard let raw = defaults.string(forKey: cachePrefix + subId) else { return nil }
        return try? parseTvBoxJSON(raw)
    }

    private func normalizeVodTitleForProgress(_ raw: String) -> String {
        var s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if let range = s.range(of: "\\s*[（(\\[【][^）)\\]】]{1,20}[）)\\]】]\\s*$", options: .regularExpression) {
            s.removeSubrange(range)
        }
        return s.replacingOccurrences(of: "\\s+", with: "", options: .regularExpression).lowercased()
    }

    func saveEpisodeProgress(vodName: String, episodeName: String, episodeIndex: Int, positionSec: Double) {
        let normTitle = normalizeVodTitleForProgress(vodName)
        guard !normTitle.isEmpty, positionSec >= 3.0 else { return }
        let cleanEp = episodeName.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        var map = (defaults.dictionary(forKey: "tvbox_episode_progress_map") as? [String: Double]) ?? [:]
        map["\(normTitle)::idx::\(episodeIndex)"] = positionSec
        if !cleanEp.isEmpty {
            map["\(normTitle)::name::\(cleanEp)"] = positionSec
        }
        if map.count > 400 {
            let keysToDrop = Array(map.keys.prefix(map.count - 350))
            for k in keysToDrop { map.removeValue(forKey: k) }
        }
        defaults.set(map, forKey: "tvbox_episode_progress_map")
    }

    func findSavedEpisodePosition(vodName: String, episodeName: String, episodeIndex: Int) -> Double {
        let normTitle = normalizeVodTitleForProgress(vodName)
        guard !normTitle.isEmpty else { return 0 }
        let cleanEp = episodeName.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if let map = defaults.dictionary(forKey: "tvbox_episode_progress_map") as? [String: Double] {
            if !cleanEp.isEmpty, let byName = map["\(normTitle)::name::\(cleanEp)"], byName > 3.0 {
                return byName
            }
            if let byIdx = map["\(normTitle)::idx::\(episodeIndex)"], byIdx > 3.0 {
                return byIdx
            }
        }
        if let hit = watchHistory.first(where: { h in
            normalizeVodTitleForProgress(h.vodName) == normTitle &&
                (h.episodeIndex == episodeIndex || (!cleanEp.isEmpty && h.episodeName.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == cleanEp)) &&
                h.positionSec > 3.0
        }) {
            return hit.positionSec
        }
        return 0
    }

    func saveHistory(_ record: TvBoxWatchHistory) {
        var list = watchHistory.filter { !($0.siteKey == record.siteKey && $0.vodId == record.vodId) }
        list.insert(record, at: 0)
        if list.count > 60 { list = Array(list.prefix(60)) }
        watchHistory = list
        if let data = try? JSONEncoder().encode(list) {
            defaults.set(data, forKey: historyKey)
        }
    }

    func clearHistory() {
        watchHistory = []
        defaults.removeObject(forKey: historyKey)
    }

    func loadConfig(sub: TvBoxSubscription, overrideURL: String? = nil) async throws -> TvBoxParsedConfig {
        let target = (overrideURL?.trimmingCharacters(in: .whitespacesAndNewlines)).flatMap { $0.isEmpty ? nil : $0 } ?? sub.url
        if target == "builtin://cms_direct" || (overrideURL == nil && sub.id == Self.builtinCmsDirectId && sub.url == "builtin://cms_direct") {
            return TvBoxParsedConfig(repos: [], sites: Self.builtinDirectCmsSites, parses: [])
        }
        let candidates: [String]
        if overrideURL == nil && sub.id == Self.presetFanTaiYingId && sub.url == Self.presetFanTaiYingURL {
            candidates = Self.fanTaiYingFallbacks
        } else {
            candidates = GitHubMirrorHelper.buildFallbackMirrorURLs(target) + [target]
        }

        var lastErr: Error?
        for candidate in candidates {
            do {
                let data = try await httpGetData(urlStr: candidate)
                let jsonText = decodeTvBoxConfig(data: data)
                let parsed = try parseTvBoxJSON(jsonText)
                if parsed.sites.isEmpty && parsed.repos.isEmpty {
                    throw NSError(domain: "TvBox", code: -1, userInfo: [NSLocalizedDescriptionKey: "配置中未找到有效站点或仓库"])
                }
                if overrideURL == nil {
                    defaults.set(jsonText, forKey: cachePrefix + sub.id)
                }
                return parsed
            } catch {
                lastErr = error
            }
        }
        throw lastErr ?? NSError(domain: "TvBox", code: -1, userInfo: [NSLocalizedDescriptionKey: "加载影视源配置失败"])
    }

    private func makeURL(_ raw: String) -> URL? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if let u = URL(string: trimmed), u.host != nil {
            return u
        }
        var comps = URLComponents(string: trimmed)
        if comps == nil {
            let escaped = trimmed.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? trimmed
            comps = URLComponents(string: escaped)
        }
        if let host = comps?.host, !host.canBeConverted(to: .ascii) {
            comps?.encodedHost = host.addingPercentEncoding(withAllowedCharacters: .urlHostAllowed)
        }
        return comps?.url
    }

    private final class TvBoxTrustSessionDelegate: NSObject, URLSessionDelegate {
        func urlSession(
            _ session: URLSession,
            didReceive challenge: URLAuthenticationChallenge,
            completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void
        ) {
            if challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
               let trust = challenge.protectionSpace.serverTrust {
                completionHandler(.useCredential, URLCredential(trust: trust))
                return
            }
            completionHandler(.performDefaultHandling, nil)
        }
    }

    private lazy var tvBoxTrustDelegate = TvBoxTrustSessionDelegate()
    private lazy var tvBoxSession: URLSession = {
        let cfg = URLSessionConfiguration.default
        cfg.httpMaximumConnectionsPerHost = 32
        cfg.httpShouldUsePipelining = true
        cfg.timeoutIntervalForRequest = 15
        cfg.waitsForConnectivity = true
        cfg.tlsMinimumSupportedProtocolVersion = .TLSv10
        cfg.timeoutIntervalForRequest = 15
        cfg.timeoutIntervalForResource = 30
        return URLSession(configuration: cfg, delegate: tvBoxTrustDelegate, delegateQueue: nil)
    }()

    private func performGet(url: URL, userAgent: String, timeout: TimeInterval) async throws -> Data {
        var req = URLRequest(url: url, timeoutInterval: timeout)
        req.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        req.setValue("*/*", forHTTPHeaderField: "Accept")
        let (data, resp) = try await tvBoxSession.data(for: req)
        if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw NSError(domain: "TvBox", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"])
        }
        return data
    }

    private func httpGetData(urlStr: String, timeout: TimeInterval = 12) async throws -> Data {
        if GitHubMirrorHelper.isGitHubUrl(urlStr) {
            let candidates = await GitHubMirrorHelper.buildCandidateURLs(urlStr)
            var lastErr: Error?
            for cand in candidates {
                if let u = makeURL(cand) {
                    do {
                        return try await performGet(url: u, userAgent: "okhttp/3.12.11", timeout: timeout)
                    } catch {
                        lastErr = error
                    }
                }
            }
            if let lastErr { throw lastErr }
        }
        guard let url = makeURL(urlStr) else {
            throw NSError(domain: "TvBox", code: -1, userInfo: [NSLocalizedDescriptionKey: "无效接口地址"])
        }
        do {
            return try await performGet(url: url, userAgent: "okhttp/3.12.11", timeout: timeout)
        } catch {
            let nsErr = error as NSError
            // 若被站点 WAF/CDN 拦截返回 403/404，改用常规浏览器 UA 重试
            if nsErr.domain == "TvBox" && (nsErr.code == 403 || nsErr.code == 404) {
                if let retryData = try? await performGet(
                    url: url,
                    userAgent: "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 Safari/604.1",
                    timeout: timeout
                ) {
                    return retryData
                }
            }
            // 若 HTTPS 仍遇到 TLS 握手错误且原链接为 https://，尝试回退 http://
            let tlsCodes: Set<Int> = [-1200, -1201, -1202, -1203, -1204, -1205, -1206]
            if urlStr.lowercased().hasPrefix("https://"),
               nsErr.domain == NSURLErrorDomain && tlsCodes.contains(nsErr.code),
               let httpUrl = makeURL("http://" + urlStr.dropFirst(8)) {
                return try await performGet(url: httpUrl, userAgent: "okhttp/3.12.11", timeout: timeout)
            }
            throw error
        }
    }

    func fetchPosterData(urlStr: String) async -> Data? {
        var clean = urlStr.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return nil }
        if clean.hasPrefix("//") { clean = "https:" + clean }
        let candidates: [String]
        if clean.lowercased().hasPrefix("http://") {
            candidates = ["https://" + clean.dropFirst(7), clean]
        } else if clean.lowercased().hasPrefix("https://") {
            candidates = [clean, "http://" + clean.dropFirst(8)]
        } else {
            candidates = [clean]
        }
        for cand in candidates {
            guard let url = makeURL(cand) else { continue }
            var req = URLRequest(url: url, timeoutInterval: 8)
            req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
            let host = (url.host ?? "").lowercased()
            let referer = host.contains("douban") ? "https://movie.douban.com/" : "\(url.scheme ?? "https")://\(url.host ?? "")/"
            req.setValue(referer, forHTTPHeaderField: "Referer")
            if let (data, resp) = try? await tvBoxSession.data(for: req),
               let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
               !data.isEmpty {
                return data
            }
        }
        return nil
    }

    private func decodeTextData(_ data: Data) -> String {
        if let utf8 = String(data: data, encoding: .utf8) {
            return utf8.replacingOccurrences(of: "\u{FEFF}", with: "")
        }
        let gbkEnc = String.Encoding(rawValue: CFStringConvertEncodingToNSStringEncoding(CFStringEncoding(CFStringEncodings.GB_18030_2000.rawValue)))
        if let gbk = String(data: data, encoding: gbkEnc) {
            return gbk.replacingOccurrences(of: "\u{FEFF}", with: "")
        }
        return String(decoding: data, as: UTF8.self).replacingOccurrences(of: "\u{FEFF}", with: "")
    }

    private func httpGetText(urlStr: String, timeout: TimeInterval = 10) async throws -> String {
        let data = try await httpGetData(urlStr: urlStr, timeout: timeout)
        return decodeTextData(data)
    }

    private func decodeTvBoxConfig(data: Data) -> String {
        let rawStr = decodeTextData(data)
            .replacingOccurrences(of: "\u{FEFF}", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)

        let cleaned = stripJSONComments(rawStr).trimmingCharacters(in: .whitespacesAndNewlines)
        if cleaned.hasPrefix("{"), let d = cleaned.data(using: .utf8), (try? JSONSerialization.jsonObject(with: d)) != nil {
            return cleaned
        }

        if let range = rawStr.range(of: "**") {
            let b64 = String(rawStr[range.upperBound...]).trimmingCharacters(in: .whitespacesAndNewlines)
            if let decodedData = Data(base64Encoded: b64, options: .ignoreUnknownCharacters),
               let decodedStr = String(data: decodedData, encoding: .utf8) {
                let inner = stripJSONComments(decodedStr).trimmingCharacters(in: .whitespacesAndNewlines)
                if inner.hasPrefix("{") { return inner }
            }
        }

        let cleanHexStr = rawStr.replacingOccurrences(of: "\\s+", with: "", options: .regularExpression)
        if cleanHexStr.lowercased().hasPrefix("2423"),
           let endRange = cleanHexStr.range(of: "2324", options: .caseInsensitive, range: cleanHexStr.index(cleanHexStr.startIndex, offsetBy: 4)..<cleanHexStr.endIndex) {
            let keyHex = String(cleanHexStr[cleanHexStr.index(cleanHexStr.startIndex, offsetBy: 4)..<endRange.lowerBound])
            let bodyHex = String(cleanHexStr[endRange.upperBound...])
            let mod32 = bodyHex.count % 32
            var ivHexLens: [Int] = []
            for l in [mod32 == 0 ? 32 : mod32, 32, 26] {
                if l >= 2 && l < bodyHex.count && !ivHexLens.contains(l) { ivHexLens.append(l) }
            }
            if let keyBytes = hexToData(keyHex), let keyStr = String(data: keyBytes, encoding: .utf8) {
                for ivLen in ivHexLens {
                    let cipherHex = String(bodyHex.dropLast(ivLen))
                    if cipherHex.count % 32 != 0 { continue }
                    let ivHex = String(bodyHex.suffix(ivLen))
                    guard let ivBytes = hexToData(ivHex),
                          let ivStr = String(data: ivBytes, encoding: .utf8),
                          let cipherData = hexToData(cipherHex) else { continue }
                    for padChar in ["0", "\u{0000}"] {
                        let paddedKey = Data(keyStr.padding(toLength: 16, withPad: padChar, startingAt: 0).prefix(16).utf8)
                        let paddedIV = Data(ivStr.padding(toLength: 16, withPad: padChar, startingAt: 0).prefix(16).utf8)
                        if let dec = aesCBCDecrypt(data: cipherData, key: paddedKey, iv: paddedIV),
                           let decStr = String(data: dec, encoding: .utf8) {
                            let inner = stripJSONComments(decStr).replacingOccurrences(of: "\u{FEFF}", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
                            if inner.hasPrefix("{") { return inner }
                        }
                    }
                }
            }
        }

        if let wholeData = Data(base64Encoded: rawStr, options: .ignoreUnknownCharacters),
           let wholeStr = String(data: wholeData, encoding: .utf8) {
            let inner = stripJSONComments(wholeStr).trimmingCharacters(in: .whitespacesAndNewlines)
            if inner.hasPrefix("{") { return inner }
        }

        return cleaned
    }

    private func hexToData(_ hex: String) -> Data? {
        let chars = Array(hex.trimmingCharacters(in: .whitespacesAndNewlines))
        guard chars.count % 2 == 0 else { return nil }
        var data = Data(capacity: chars.count / 2)
        for i in stride(from: 0, to: chars.count, by: 2) {
            guard let byte = UInt8(String(chars[i...i+1]), radix: 16) else { return nil }
            data.append(byte)
        }
        return data
    }

    private func aesCBCDecrypt(data: Data, key: Data, iv: Data) -> Data? {
        var outLen = 0
        var outData = Data(count: data.count + kCCBlockSizeAES128)
        let outCount = outData.count
        let status = outData.withUnsafeMutableBytes { outPtr in
            data.withUnsafeBytes { inPtr in
                key.withUnsafeBytes { keyPtr in
                    iv.withUnsafeBytes { ivPtr in
                        CCCrypt(
                            CCOperation(kCCDecrypt),
                            CCAlgorithm(kCCAlgorithmAES),
                            CCOptions(kCCOptionPKCS7Padding),
                            keyPtr.baseAddress, key.count,
                            ivPtr.baseAddress,
                            inPtr.baseAddress, data.count,
                            outPtr.baseAddress, outCount,
                            &outLen
                        )
                    }
                }
            }
        }
        guard status == kCCSuccess else { return nil }
        outData.removeSubrange(outLen..<outData.count)
        return outData
    }

    private func stripJSONComments(_ input: String) -> String {
        var out = ""
        out.reserveCapacity(input.count)
        let chars = Array(input)
        var i = 0
        var inString = false
        var escape = false
        while i < chars.count {
            let c = chars[i]
            if inString {
                if escape {
                    out.append(c)
                    escape = false
                } else if c == "\\" {
                    out.append(c)
                    escape = true
                } else if c == "\"" {
                    out.append(c)
                    inString = false
                } else if c == "\n" {
                    out.append("\\n")
                } else if c == "\r" {
                    out.append("\\r")
                } else if c == "\t" {
                    out.append("\\t")
                } else if let ascii = c.asciiValue, ascii < 0x20 {
                    // 跳过未转义的控制字符
                } else {
                    out.append(c)
                }
                i += 1
                continue
            }
            if c == "\"" {
                inString = true
                out.append(c)
                i += 1
                continue
            }
            if c == "/" && i + 1 < chars.count {
                if chars[i + 1] == "/" {
                    i += 2
                    while i < chars.count && chars[i] != "\n" { i += 1 }
                    continue
                }
                if chars[i + 1] == "*" {
                    i += 2
                    while i + 1 < chars.count && !(chars[i] == "*" && chars[i + 1] == "/") { i += 1 }
                    i += 2
                    continue
                }
            }
            // 去除尾随逗号 (trailing comma before } or ])
            if c == "," {
                var j = i + 1
                while j < chars.count && (chars[j] == " " || chars[j] == "\t" || chars[j] == "\n" || chars[j] == "\r") {
                    j += 1
                }
                if j < chars.count && (chars[j] == "}" || chars[j] == "]") {
                    i += 1
                    continue
                }
            }
            out.append(c)
            i += 1
        }
        return out
    }

    private func parseTvBoxJSON(_ text: String) throws -> TvBoxParsedConfig {
        var sanitized = stripJSONComments(text).trimmingCharacters(in: .whitespacesAndNewlines)
        if !sanitized.hasPrefix("{"), let firstBrace = sanitized.firstIndex(of: "{"), let lastBrace = sanitized.lastIndex(of: "}") , firstBrace < lastBrace {
            sanitized = String(sanitized[firstBrace...lastBrace])
        }
        guard let data = sanitized.data(using: .utf8),
              let obj = try JSONSerialization.jsonObject(with: data, options: [.fragmentsAllowed]) as? [String: Any] else {
            throw NSError(domain: "TvBox", code: -2, userInfo: [NSLocalizedDescriptionKey: "配置 JSON 解析失败"])
        }

        let rawRepoArr = (obj["urls"] as? [[String: Any]]) ?? (obj["storeHouse"] as? [[String: Any]]) ?? []
        let repos: [TvBoxRepoEntry] = rawRepoArr.enumerated().compactMap { idx, uo in
            let url = ((uo["url"] as? String) ?? (uo["sourceUrl"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !url.isEmpty else { return nil }
            let name = ((uo["name"] as? String) ?? (uo["sourceName"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            return TvBoxRepoEntry(name: name.isEmpty ? "线路 \(idx + 1)" : name, url: url)
        }

        let sites: [TvBoxSite] = (obj["sites"] as? [[String: Any]] ?? []).enumerated().compactMap { idx, so in
            let key = ((so["key"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let api = ((so["api"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !key.isEmpty || !api.isEmpty else { return nil }
            let name = ((so["name"] as? String) ?? key).trimmingCharacters(in: .whitespacesAndNewlines)
            let type = (so["type"] as? Int) ?? 0
            let searchable = ((so["searchable"] as? Int) ?? 1) != 0
            let ext: String
            if let extStr = so["ext"] as? String {
                ext = extStr.trimmingCharacters(in: .whitespacesAndNewlines)
            } else if let extObj = so["ext"], JSONSerialization.isValidJSONObject(extObj),
                      let d = try? JSONSerialization.data(withJSONObject: extObj),
                      let s = String(data: d, encoding: .utf8) {
                ext = s
            } else {
                ext = ""
            }
            let playUrl = ((so["playUrl"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            return TvBoxSite(
                key: key.isEmpty ? "site_\(idx)" : key,
                name: name.isEmpty ? key : name,
                type: type,
                api: api,
                searchable: searchable,
                ext: ext,
                playUrl: playUrl
            )
        }

        let parses: [TvBoxParse] = (obj["parses"] as? [[String: Any]] ?? []).enumerated().compactMap { idx, po in
            let url = ((po["url"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !url.isEmpty else { return nil }
            let name = ((po["name"] as? String) ?? "解析 \(idx + 1)").trimmingCharacters(in: .whitespacesAndNewlines)
            let type = (po["type"] as? Int) ?? 0
            return TvBoxParse(name: name, type: type, url: url)
        }

        return TvBoxParsedConfig(repos: repos, sites: sites, parses: parses)
    }

    // MARK: - Site VOD Fetching

    func fetchHomeAndCategories(site: TvBoxSite, timeout: TimeInterval = 8) async throws -> ([VodCategory], [VodItem]) {
        if !site.isHttpDirectSupported {
            if site.isJsSpider, let res = await jsHome(site: site) {
                return res
            }
            if site.isXbpqOrXyq, let res = await xbpqHome(site: site) {
                return res
            }
            throw NSError(domain: "TvBox", code: -3, userInfo: [NSLocalizedDescriptionKey: "站点「\(site.name)」为插件扩展源"])
        }
        if site.isAppYsV2 {
            let base = site.effectiveApi.hasSuffix("/") ? site.effectiveApi : site.effectiveApi + "/"
            let navRaw = (try? await httpGetText(urlStr: base + "nav", timeout: 8)) ?? ""
            let cats = parseAppYsV2Categories(raw: navRaw)
            let tid = cats.first?.typeId ?? ""
            let vRaw = (try? await httpGetText(urlStr: base + "video?tid=\(tid)&pg=1", timeout: 8)) ?? ""
            return (cats, parseVodList(raw: vRaw, site: site))
        }
        let listRaw = (try? await httpGetText(urlStr: appendQuery(site.effectiveApi, "ac=list"), timeout: 8)) ?? ""
        let cats = parseCategories(raw: listRaw)
        let detailRaw = (try? await httpGetText(urlStr: appendQuery(site.effectiveApi, "ac=detail&pg=1"), timeout: 8)) ?? ""
        var items = parseVodList(raw: detailRaw, site: site)
        if items.isEmpty {
            items = parseVodList(raw: listRaw, site: site)
        }
        return (cats, items)
    }

    func fetchCategoryPage(site: TvBoxSite, typeId: String, page: Int = 1) async -> [VodItem] {
        if !site.isHttpDirectSupported {
            if site.isJsSpider { return await jsCategory(site: site, tid: typeId, page: page) }
            if site.isXbpqOrXyq { return await xbpqCategory(site: site, tid: typeId, page: page) }
            return []
        }
        let enc = typeId.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? typeId
        if site.isAppYsV2 {
            let base = site.effectiveApi.hasSuffix("/") ? site.effectiveApi : site.effectiveApi + "/"
            let raw = (try? await httpGetText(urlStr: base + "video?tid=\(enc)&pg=\(page)", timeout: 8)) ?? ""
            return parseVodList(raw: raw, site: site)
        }
        let q = typeId.isEmpty ? "ac=detail&pg=\(page)" : "ac=detail&t=\(enc)&pg=\(page)"
        let raw = (try? await httpGetText(urlStr: appendQuery(site.effectiveApi, q), timeout: 8)) ?? ""
        let items = parseVodList(raw: raw, site: site)
        if !items.isEmpty { return items }
        let fbQ = typeId.isEmpty ? "ac=videolist&pg=\(page)" : "ac=videolist&t=\(enc)&pg=\(page)"
        let fbRaw = (try? await httpGetText(urlStr: appendQuery(site.effectiveApi, fbQ), timeout: 8)) ?? ""
        return parseVodList(raw: fbRaw, site: site)
    }

    func searchSite(site: TvBoxSite, keyword: String, page: Int = 1) async -> [VodItem] {
        guard site.isAnySupported, site.searchable else { return [] }
        if !site.isHttpDirectSupported {
            if site.isJsSpider {
                let start = Date()
                let items = await jsSearch(site: site, keyword: keyword)
                let ms = max(1, Int(Date().timeIntervalSince(start) * 1000))
                return items.map { var copy = $0; copy.latencyMs = ms; return copy }
            }
            if site.isXbpqOrXyq {
                let start = Date()
                let items = await xbpqSearch(site: site, keyword: keyword)
                let ms = max(1, Int(Date().timeIntervalSince(start) * 1000))
                return items.map { var copy = $0; copy.latencyMs = ms; return copy }
            }
            return []
        }
        let wd = keyword.trimmingCharacters(in: .whitespacesAndNewlines).addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? keyword
        let start = Date()
        if site.isAppYsV2 {
            let base = site.effectiveApi.hasSuffix("/") ? site.effectiveApi : site.effectiveApi + "/"
            let raw = (try? await httpGetText(urlStr: base + "search?text=\(wd)&pg=\(page)", timeout: 2.5)) ?? ""
            let ms = max(1, Int(Date().timeIntervalSince(start) * 1000))
            return parseVodList(raw: raw, site: site).map { var copy = $0; copy.latencyMs = ms; return copy }
        }
        // 先请求轻量的 ac=list（体积小、速度快且兼容性最高），存活但无结果时再回退 ac=videolist
        guard let raw = try? await httpGetText(urlStr: appendQuery(site.effectiveApi, "ac=list&wd=\(wd)&pg=\(page)"), timeout: 2.5) else {
            return []
        }
        let items = parseVodList(raw: raw, site: site)
        if !items.isEmpty {
            let ms = max(1, Int(Date().timeIntervalSince(start) * 1000))
            return items.map { var copy = $0; copy.latencyMs = ms; return copy }
        }
        let vl = (try? await httpGetText(urlStr: appendQuery(site.effectiveApi, "ac=videolist&wd=\(wd)&pg=\(page)"), timeout: 2.5)) ?? ""
        let ms = max(1, Int(Date().timeIntervalSince(start) * 1000))
        return parseVodList(raw: vl, site: site).map { var copy = $0; copy.latencyMs = ms; return copy }
    }


    private func extractResolutionHint(_ text: String) -> String {
        let u = text.uppercased()
        if u.contains("4K") || u.contains("2160P") { return "4K" }
        if u.contains("1080P") || u.contains("1080I") { return "1080P" }
        if u.contains("720P") { return "720P" }
        if u.contains("480P") { return "480P" }
        return ""
    }

    private func resolutionFromDimensions(w: Int, h: Int) -> String {
        if h >= 2000 || w >= 3800 { return "4K" }
        if h >= 1000 || w >= 1900 { return "1080P" }
        if h >= 700 || w >= 1200 { return "720P" }
        if h >= 460 { return "480P" }
        return ""
    }

    private func probeStreamSpeedAndResolution(streamUrl: String) async -> (Double, String) {
        var targetUrl = streamUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard targetUrl.hasPrefix("http://") || targetUrl.hasPrefix("https://") else { return (-1.0, "") }
        var resLabel = extractResolutionHint(targetUrl)

        if targetUrl.lowercased().contains(".m3u8") {
            if let m3u8Text = try? await httpGetText(urlStr: targetUrl, timeout: 2.5), !m3u8Text.isEmpty {
                if let rx = try? NSRegularExpression(pattern: "RESOLUTION=(\\d+)x(\\d+)") {
                    let ns = m3u8Text as NSString
                    let matches = rx.matches(in: m3u8Text, range: NSRange(location: 0, length: ns.length))
                    var bestH = 0
                    var bestW = 0
                    for m in matches where m.numberOfRanges >= 3 {
                        let w = Int(ns.substring(with: m.range(at: 1))) ?? 0
                        let h = Int(ns.substring(with: m.range(at: 2))) ?? 0
                        if h > bestH { bestH = h; bestW = w }
                    }
                    let detected = resolutionFromDimensions(w: bestW, h: bestH)
                    if !detected.isEmpty { resLabel = detected }
                }
                let lines = m3u8Text.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                if let firstSub = lines.first(where: { !$0.isEmpty && !$0.hasPrefix("#") }),
                   let base = URL(string: targetUrl),
                   let resolved = URL(string: firstSub, relativeTo: base)?.absoluteString {
                    var segUrl = resolved
                    if segUrl.lowercased().contains(".m3u8"),
                       let subText = try? await httpGetText(urlStr: segUrl, timeout: 2.5) {
                        let subLines = subText.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                        if let seg = subLines.first(where: { !$0.isEmpty && !$0.hasPrefix("#") }),
                           let subBase = URL(string: segUrl),
                           let resolvedSeg = URL(string: seg, relativeTo: subBase)?.absoluteString {
                            segUrl = resolvedSeg
                        }
                    }
                    targetUrl = segUrl
                }
            }
        }

        guard let url = URL(string: targetUrl) else { return (-1.0, resLabel) }
        var req = URLRequest(url: url, timeoutInterval: 2.8)
        req.setValue("Mozilla/5.0", forHTTPHeaderField: "User-Agent")
        req.setValue("bytes=0-262143", forHTTPHeaderField: "Range")
        let t0 = Date()
        if let (data, _) = try? await tvBoxSession.data(for: req), data.count >= 1024 {
            let elapsed = max(0.05, Date().timeIntervalSince(t0))
            let kbps = (Double(data.count) / 1024.0) / elapsed
            return (kbps, resLabel)
        }
        return (-1.0, resLabel)
    }

    func probeSearchResultsMetrics(
        items: [VodItem],
        sites: [TvBoxSite],
        keyword: String,
        onUpdated: (([VodItem]) async -> Void)? = nil
    ) async -> [VodItem] {
        guard !items.isEmpty else { return items }
        var siteMap: [String: TvBoxSite] = [:]
        var siteApiMap: [String: TvBoxSite] = [:]
        for s in sites { siteMap[s.key] = s; siteApiMap[s.effectiveApi] = s }
        let normKw = normalizeSearchText(keyword)
        let initial: [VodItem] = items.map { item in
            if item.resolutionLabel.isEmpty {
                let hint = extractResolutionHint("\(item.vodName) \(item.vodRemarks)")
                if !hint.isEmpty {
                    var copy = item
                    copy.resolutionLabel = hint
                    return copy
                }
            }
            return item
        }

        let nonDouban = initial.filter { $0.siteKey != "__douban_hot__" && !$0.vodId.hasPrefix("douban_") }
        var seenSites = Set<String>()
        var bySite: [VodItem] = []
        for item in nonDouban where seenSites.insert(item.siteKey).inserted {
            bySite.append(item)
        }
        var seenItems = Set(bySite.map { "\($0.siteKey)_\($0.vodId)" })
        var candidates = bySite
        for item in nonDouban where seenItems.insert("\(item.siteKey)_\(item.vodId)").inserted {
            candidates.append(item)
        }
        if candidates.count > 28 { candidates = Array(candidates.prefix(28)) }
        guard !candidates.isEmpty else { return initial }

        var siteSpeedMap: [String: Double] = [:]
        var itemResMap: [String: String] = [:]
        var itemEpCountMap: [String: Int] = [:]

        func buildRankedSnapshot() -> [VodItem] {
            let enriched = initial.map { item -> VodItem in
                var copy = item
                if let kbps = siteSpeedMap[item.siteKey] { copy.speedKbps = kbps }
                if let res = itemResMap["\(item.siteKey)_\(item.vodId)"], !res.isEmpty { copy.resolutionLabel = res }
                if let ep = itemEpCountMap["\(item.siteKey)_\(item.vodId)"], ep > 0 { copy.episodeCount = ep }
                return copy
            }
            return rankSearchResults(enriched, normKw: normKw)
        }

        await onUpdated?(initial)

        await withTaskGroup(of: (String, String, Double, String, Int)?.self) { group in
            for item in candidates {
                guard let site = (!item.siteApi.isEmpty ? siteApiMap[item.siteApi] : nil) ?? siteMap[item.siteKey] else { continue }
                group.addTask {
                    guard let detail = try? await self.fetchVodDetail(site: site, vodId: item.vodId) else { return nil }
                    let epCount = detail.playLines.map { $0.episodes.count }.max() ?? 0
                    let allUrls = detail.playLines.flatMap { $0.episodes }.map { $0.url.trimmingCharacters(in: .whitespacesAndNewlines) }
                    let streamUrl = allUrls.first {
                        let l = $0.lowercased()
                        return l.contains(".m3u8") || l.contains(".mp4") || l.contains(".flv") || l.contains(".ts")
                    } ?? allUrls.first {
                        let l = $0.lowercased()
                        return (l.hasPrefix("http://") || l.hasPrefix("https://")) && !l.contains(".html") && !l.contains(".htm")
                    }
                    guard let streamUrl else {
                        return (item.siteKey, item.vodId, -1.0, "", epCount)
                    }
                    let (kbps, res) = await self.probeStreamSpeedAndResolution(streamUrl: streamUrl)
                    return (item.siteKey, item.vodId, kbps, res, epCount)
                }
            }
            var lastEmit = Date.distantPast
            for await res in group {
                guard let (sKey, vId, kbps, resLabel, epCount) = res else { continue }
                if kbps > 0 { siteSpeedMap[sKey] = kbps }
                if !resLabel.isEmpty { itemResMap["\(sKey)_\(vId)"] = resLabel }
                if epCount > 0 { itemEpCountMap["\(sKey)_\(vId)"] = epCount }
                if let onUpdated, Date().timeIntervalSince(lastEmit) >= 0.25 {
                    lastEmit = Date()
                    await onUpdated(buildRankedSnapshot())
                }
            }
        }

        let ranked = buildRankedSnapshot()
        await onUpdated?(ranked)
        return ranked
    }

    func fetchVodDetail(site: TvBoxSite, vodId: String) async throws -> VodDetail {
        if !site.isHttpDirectSupported {
            if site.isJsSpider, let d = await jsDetail(site: site, vodId: vodId) {
                return d
            }
            if site.isXbpqOrXyq, let d = await xbpqDetail(site: site, vodId: vodId) {
                return d
            }
            throw NSError(domain: "TvBox", code: -4, userInfo: [NSLocalizedDescriptionKey: "未获取到插件影片详情"])
        }
        let enc = vodId.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? vodId
        if site.isAppYsV2 {
            let base = site.effectiveApi.hasSuffix("/") ? site.effectiveApi : site.effectiveApi + "/"
            let raw = try await httpGetText(urlStr: base + "video_detail?id=\(enc)", timeout: 10)
            if let d = raw.data(using: .utf8),
               let obj = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
               let dataObj = obj["data"] as? [String: Any] {
                let item = dictToVodItem(dataObj, site: site)
                var lines: [VodPlayLine] = []
                if let urlInfo = dataObj["vod_url_with_player"] as? [[String: Any]] {
                    for (idx, uo) in urlInfo.enumerated() {
                        let flag = (uo["name"] as? String) ?? (uo["code"] as? String) ?? "线路 \(idx + 1)"
                        let uStr = (uo["url"] as? String) ?? ""
                        let eps = TvBoxXMLParser.parseEpisodeList(rawGroup: uStr)
                        if !eps.isEmpty { lines.append(VodPlayLine(flag: flag, episodes: eps)) }
                    }
                }
                if lines.isEmpty {
                    let playFrom = (dataObj["vod_play_from"] as? String) ?? ""
                    let playUrl = (dataObj["vod_play_url"] as? String) ?? ""
                    lines = parsePlayLines(playFrom: playFrom, playUrl: playUrl)
                }
                return VodDetail(item: item, playLines: lines)
            }
        }
        let raw = try await httpGetText(urlStr: appendQuery(site.effectiveApi, "ac=detail&ids=\(enc)"))
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.hasPrefix("{"), let d = trimmed.data(using: .utf8),
           let obj = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
           let arr = obj["list"] as? [[String: Any]], let first = arr.first {
            let item = dictToVodItem(first, site: site)
            let playFrom = (first["vod_play_from"] as? String) ?? ""
            let playUrl = (first["vod_play_url"] as? String) ?? ""
            return VodDetail(item: item, playLines: parsePlayLines(playFrom: playFrom, playUrl: playUrl))
        }
        if trimmed.hasPrefix("<") {
            let details = TvBoxXMLParser.parseVodList(xml: trimmed, site: site, includePlayLines: true)
            if let first = details.first { return first }
        }
        throw NSError(domain: "TvBox", code: -4, userInfo: [NSLocalizedDescriptionKey: "未获取到影片详情"])
    }

    func fetchDoubanHot(type: String = "movie") async -> [VodItem] {
        let urlStr = "https://movie.douban.com/j/search_subjects?type=\(type)&tag=%E7%83%AD%E9%97%A8&page_limit=24&page_start=0"
        guard let url = URL(string: urlStr) else { return [] }
        var req = URLRequest(url: url, timeoutInterval: 10)
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
        req.setValue("https://movie.douban.com/", forHTTPHeaderField: "Referer")
        guard let (data, _) = try? await URLSession.shared.data(for: req),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let arr = obj["subjects"] as? [[String: Any]] else { return [] }
        return arr.compactMap { o in
            let title = ((o["title"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !title.isEmpty else { return nil }
            let rate = ((o["rate"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            return VodItem(
                vodId: "douban_\(o["id"] ?? "")",
                vodName: title,
                vodPic: (o["cover"] as? String) ?? "",
                vodRemarks: rate.isEmpty ? "热门推荐" : "豆瓣 \(rate)",
                vodYear: "",
                vodArea: "",
                vodActor: "",
                vodContent: "",
                typeName: "",
                siteKey: "__douban_hot__",
                siteName: "豆瓣热门"
            )
        }
    }

    func searchDoubanSuggest(query: String) async -> [VodItem] {
        let encoded = query.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? query
        let urlStr = "https://movie.douban.com/j/subject_suggest?q=\(encoded)"
        guard let url = URL(string: urlStr) else { return [] }
        var req = URLRequest(url: url, timeoutInterval: 10)
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15", forHTTPHeaderField: "User-Agent")
        req.setValue("https://movie.douban.com/", forHTTPHeaderField: "Referer")
        guard let (data, _) = try? await URLSession.shared.data(for: req),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else { return [] }
        return arr.compactMap { o in
            let title = ((o["title"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !title.isEmpty else { return nil }
            let year = ((o["year"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let subTitle = ((o["sub_title"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            return VodItem(
                vodId: "douban_\(o["id"] ?? "")",
                vodName: title,
                vodPic: (o["img"] as? String) ?? "",
                vodRemarks: year.isEmpty ? "豆瓣" : year,
                vodYear: year,
                vodArea: "",
                vodActor: subTitle,
                vodContent: "",
                typeName: (o["type"] as? String) ?? "",
                siteKey: "__douban_hot__",
                siteName: "豆瓣搜索"
            )
        }
    }

    private func appendQuery(_ base: String, _ q: String) -> String {
        let sep = base.contains("?") ? "&" : "?"
        return "\(base)\(sep)\(q)"
    }

    private func parseAppYsV2Categories(raw: String) -> [VodCategory] {
        guard let d = raw.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
              let arr = (obj["list"] as? [[String: Any]]) ?? (obj["data"] as? [[String: Any]]) else { return [] }
        return arr.compactMap { o in
            let id = "\(o["type_id"] ?? "")"
            let name = ((o["type_name"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            return (!id.isEmpty && !name.isEmpty) ? VodCategory(typeId: id, typeName: name) : nil
        }
    }

    private func parseCategories(raw: String) -> [VodCategory] {
        let t = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.hasPrefix("{"), let d = t.data(using: .utf8),
           let obj = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
           let arr = obj["class"] as? [[String: Any]] {
            return arr.compactMap { o in
                let id = "\(o["type_id"] ?? "")"
                let name = ((o["type_name"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                return (!id.isEmpty && !name.isEmpty) ? VodCategory(typeId: id, typeName: name) : nil
            }
        }
        if t.hasPrefix("<") {
            return TvBoxXMLParser.parseCategories(xml: t)
        }
        return []
    }

    private func parseVodList(raw: String, site: TvBoxSite) -> [VodItem] {
        let t = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.hasPrefix("{"), let d = t.data(using: .utf8),
           let obj = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
           let arr = obj["list"] as? [[String: Any]] {
            return arr.map { dictToVodItem($0, site: site) }
        }
        if t.hasPrefix("<") {
            return TvBoxXMLParser.parseVodList(xml: t, site: site, includePlayLines: false).map { $0.item }
        }
        return []
    }

    private func dictToVodItem(_ o: [String: Any], site: TvBoxSite) -> VodItem {
        let content = ((o["vod_content"] as? String) ?? "")
            .replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return VodItem(
            vodId: "\(o["vod_id"] ?? "")",
            vodName: ((o["vod_name"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
            vodPic: ((o["vod_pic"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
            vodRemarks: ((o["vod_remarks"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
            vodYear: ((o["vod_year"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
            vodArea: ((o["vod_area"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
            vodActor: ((o["vod_actor"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
            vodContent: content,
            typeName: ((o["type_name"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
            siteKey: site.key,
            siteName: site.name,
            siteApi: site.effectiveApi
        )
    }



    // MARK: - XBPQ / XYQHiker 规则解析引擎 (iOS)

    private func loadRuleJSON(site: TvBoxSite) async -> [String: Any]? {
        var raw = site.ext.trimmingCharacters(in: .whitespacesAndNewlines)
        if raw.lowercased().hasPrefix("http://") || raw.lowercased().hasPrefix("https://") {
            raw = (try? await httpGetText(urlStr: raw, timeout: 6)) ?? ""
        }
        guard let d = raw.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: d) as? [String: Any] else { return nil }
        return obj
    }

    private func extractByRule(_ html: String, rule: String) -> String {
        guard !rule.isEmpty else { return "" }
        let parts = rule.components(separatedBy: "&&")
        if parts.count == 2, !parts[0].isEmpty, !parts[1].isEmpty,
           let sRange = html.range(of: parts[0]),
           let eRange = html.range(of: parts[1], range: sRange.upperBound..<html.endIndex) {
            let sub = String(html[sRange.upperBound..<eRange.lowerBound])
            return sub.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
                .trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return ""
    }

    private func extractAllByRule(_ html: String, rule: String) -> [String] {
        guard !rule.isEmpty else { return [] }
        let parts = rule.components(separatedBy: "&&")
        guard parts.count == 2, !parts[0].isEmpty, !parts[1].isEmpty else { return [] }
        var out: [String] = []
        var cur = html.startIndex
        while cur < html.endIndex {
            guard let sRange = html.range(of: parts[0], range: cur..<html.endIndex),
                  let eRange = html.range(of: parts[1], range: sRange.upperBound..<html.endIndex) else { break }
            out.append(String(html[sRange.upperBound..<eRange.lowerBound]))
            cur = eRange.upperBound
        }
        return out
    }

    private func resolveRuleURL(base: String, rel: String) -> String {
        let c = rel.trimmingCharacters(in: .whitespacesAndNewlines)
        if c.lowercased().hasPrefix("http://") || c.lowercased().hasPrefix("https://") { return c }
        if let b = URL(string: base), let u = URL(string: c, relativeTo: b) { return u.absoluteString }
        return c
    }

    private func parseRuleVodBlocks(html: String, baseUrl: String, rule: [String: Any], site: TvBoxSite) -> [VodItem] {
        guard !html.isEmpty else { return [] }
        let arrRule = (rule["数组"] as? String) ?? (rule["搜索数组"] as? String) ?? ""
        let blocks = extractAllByRule(html, rule: arrRule)
        let titleRule = (rule["标题"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "title=\"&&\""
        let linkRule = (rule["链接"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "href=\"&&\""
        let picRule = (rule["图片"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "data-original=\"&&\""
        let remarkRule = (rule["副标题"] as? String) ?? ""
        return blocks.compactMap { blk in
            let name = extractByRule(blk, rule: titleRule)
            let link = extractByRule(blk, rule: linkRule)
            guard !name.isEmpty, !link.isEmpty else { return nil }
            let picRaw = extractByRule(blk, rule: picRule)
            let pic = picRaw.isEmpty ? "" : resolveRuleURL(base: baseUrl, rel: picRaw)
            return VodItem(
                vodId: resolveRuleURL(base: baseUrl, rel: link),
                vodName: name,
                vodPic: pic,
                vodRemarks: extractByRule(blk, rule: remarkRule),
                vodYear: "", vodArea: "", vodActor: "", vodContent: "", typeName: "",
                siteKey: site.key, siteName: site.name, siteApi: site.effectiveApi
            )
        }
    }


    // MARK: - JS / drpy2 Spider Runtime (JavaScriptCore)

    private static var jsScriptCache: [String: String] = [:]
    private static let jsScriptLock = NSLock()
    private static let drpyRunnerJs: String = #"""
// Jools TVBox JS / drpy2 Runtime Bridge (ES5/ES6 compatible for QuickJS & JavaScriptCore)
(function(global) {
    if (global.__JOOLS_DRPY_READY__) return;
    global.__JOOLS_DRPY_READY__ = true;

    var _kv = {};
    global.local = {
        get: function(key, defVal) { return _kv.hasOwnProperty(key) ? _kv[key] : (defVal || ""); },
        set: function(key, val) { _kv[key] = val; },
        delete: function(key) { delete _kv[key]; }
    };
    if (!global.console) global.console = {};
    global.console.log = global.console.log || function() {};
    global.console.warn = global.console.warn || function() {};
    global.console.error = global.console.error || function() {};

    var _b64chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=";
    if (!global.btoa) {
        global.btoa = function(str) {
            var out = "", i = 0, s = String(str);
            while (i < s.length) {
                var c1 = s.charCodeAt(i++) & 0xff;
                if (i === s.length) {
                    out += _b64chars.charAt(c1 >> 2) + _b64chars.charAt((c1 & 0x3) << 4) + "==";
                    break;
                }
                var c2 = s.charCodeAt(i++) & 0xff;
                if (i === s.length) {
                    out += _b64chars.charAt(c1 >> 2) + _b64chars.charAt(((c1 & 0x3) << 4) | ((c2 & 0xf0) >> 4)) + _b64chars.charAt((c2 & 0xf) << 2) + "=";
                    break;
                }
                var c3 = s.charCodeAt(i++) & 0xff;
                out += _b64chars.charAt(c1 >> 2) + _b64chars.charAt(((c1 & 0x3) << 4) | ((c2 & 0xf0) >> 4)) + _b64chars.charAt(((c2 & 0xf) << 2) | ((c3 & 0xc0) >> 6)) + _b64chars.charAt(c3 & 0x3f);
            }
            return out;
        };
    }
    if (!global.atob) {
        global.atob = function(str) {
            var s = String(str).replace(/=+$/, ""), out = "", i = 0;
            while (i < s.length) {
                var e1 = _b64chars.indexOf(s.charAt(i++));
                var e2 = _b64chars.indexOf(s.charAt(i++));
                var e3 = _b64chars.indexOf(s.charAt(i++));
                var e4 = _b64chars.indexOf(s.charAt(i++));
                var c1 = (e1 << 2) | (e2 >> 4);
                var c2 = ((e2 & 15) << 4) | (e3 >> 2);
                var c3 = ((e3 & 3) << 6) | e4;
                out += String.fromCharCode(c1);
                if (e3 !== 64 && e3 >= 0) out += String.fromCharCode(c2);
                if (e4 !== 64 && e4 >= 0) out += String.fromCharCode(c3);
            }
            return out;
        };
    }

    global.req = function(url, options) {
        try {
            var raw = global.__jools_req(String(url), JSON.stringify(options || {}));
            return JSON.parse(raw || "{}");
        } catch (e) {
            return { code: 0, headers: {}, content: "" };
        }
    };
    global.request = function(url, options) {
        var r = global.req(url, options);
        return r && r.content ? r.content : "";
    };
    global.fetch = global.request;
    global.urlencode = function(s) { return encodeURIComponent(String(s || "")); };
    global.urljoin = function(base, rel) {
        if (!rel) return base || "";
        var r = String(rel).trim();
        if (/^https?:\/\//i.test(r)) return r;
        if (r.indexOf("//") === 0) return "https:" + r;
        var b = String(base || "");
        var m = b.match(/^(https?:\/\/[^\/]+)/i);
        var origin = m ? m[1] : "";
        if (r.charAt(0) === "/") return origin + r;
        var dir = b.replace(/[#?].*$/, "").replace(/\/[^\/]*$/, "/");
        return dir + r;
    };

    function stripTags(html) {
        return String(html || "")
            .replace(/<script[\s\S]*?<\/script>/gi, "")
            .replace(/<style[\s\S]*?<\/style>/gi, "")
            .replace(/<[^>]+>/g, " ")
            .replace(/&nbsp;/gi, " ")
            .replace(/&amp;/gi, "&")
            .replace(/&lt;/gi, "<")
            .replace(/&gt;/gi, ">")
            .replace(/&quot;/gi, '"')
            .replace(/\s+/g, " ")
            .trim();
    }

    function matchSingleSelector(html, sel) {
        sel = String(sel || "").trim();
        if (!sel) return [String(html || "")];
        var eqIdx = -1;
        var eqMatch = sel.match(/:eq\((-?\d+)\)\s*$/);
        if (eqMatch) {
            eqIdx = parseInt(eqMatch[1], 10);
            sel = sel.slice(0, eqMatch.index).trim();
        }
        var tag = "[a-zA-Z0-9]+";
        var idMatch = sel.match(/#([a-zA-Z0-9_-]+)/);
        var clsMatches = [];
        var cm, clsRe = /\.([a-zA-Z0-9_-]+)/g;
        while ((cm = clsRe.exec(sel)) !== null) clsMatches.push(cm[1]);
        var tagMatch = sel.match(/^([a-zA-Z0-9*]+)/);
        if (tagMatch && tagMatch[1] !== "*") tag = tagMatch[1];

        var re = new RegExp("<(" + tag + ")(\\s[^>]*)?>([\\s\\S]*?)<\\/\\1>|<(" + tag + ")(\\s[^>]*?)?\\/?>", "gi");
        var results = [], m;
        var voidTags = { img: 1, br: 1, hr: 1, input: 1, meta: 1, link: 1 };
        while ((m = re.exec(html)) !== null) {
            var tName = (m[1] || m[4] || "").toLowerCase();
            var attrs = m[2] || m[5] || "";
            if (m[4] && !voidTags[tName]) {
                // fallback self-closed only for void tags unless no closing tag
            }
            if (idMatch) {
                var idRe = new RegExp("\\bid\\s*=\\s*[\"']?" + idMatch[1] + "\\b", "i");
                if (!idRe.test(attrs)) continue;
            }
            var ok = true;
            for (var i = 0; i < clsMatches.length; i++) {
                var cRe = new RegExp("\\bclass\\s*=\\s*[\"'][^\"']*\\b" + clsMatches[i] + "\\b", "i");
                if (!cRe.test(attrs)) { ok = false; break; }
            }
            if (ok) results.push(m[0]);
        }
        if (eqIdx >= 0) return eqIdx < results.length ? [results[eqIdx]] : [];
        if (eqIdx < -1) {
            var idx = results.length + eqIdx;
            return (idx >= 0 && idx < results.length) ? [results[idx]] : [];
        }
        return results;
    }

    function queryHtmlList(html, selectorChain) {
        var parts = String(selectorChain || "").trim().split(/\s+/);
        var cur = [String(html || "")];
        for (var i = 0; i < parts.length; i++) {
            var part = parts[i].trim();
            if (!part) continue;
            var next = [];
            for (var j = 0; j < cur.length; j++) {
                var sub = matchSingleSelector(cur[j], part);
                for (var k = 0; k < sub.length; k++) next.push(sub[k]);
            }
            cur = next;
        }
        return cur;
    }

    function extractAttr(elemHtml, attrSpec) {
        var alts = String(attrSpec || "Text").split("||");
        for (var i = 0; i < alts.length; i++) {
            var a = alts[i].trim();
            if (!a || a === "Text") {
                var txt = stripTags(elemHtml);
                if (txt) return txt;
            } else if (a === "Html") {
                return String(elemHtml || "");
            } else {
                var re = new RegExp("\\b" + a + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", "i");
                var m = String(elemHtml || "").match(re);
                if (m) {
                    var val = (m[1] !== undefined ? m[1] : (m[2] !== undefined ? m[2] : m[3])) || "";
                    if (val) return val;
                }
            }
        }
        return "";
    }

    global.pdfa = function(html, ruleStr) {
        if (!html || !ruleStr) return [];
        var r = String(ruleStr).split(";")[0].trim();
        return queryHtmlList(html, r);
    };
    global.pdfh = function(html, ruleStr) {
        if (!html || !ruleStr) return "";
        var parts = String(ruleStr).split("&&");
        var sel = parts[0].trim();
        var attr = parts.length > 1 ? parts[1].trim() : "Text";
        var list = sel ? queryHtmlList(html, sel) : [String(html)];
        if (!list.length) return "";
        return extractAttr(list[0], attr);
    };
    global.pd = function(html, ruleStr, baseUrl) {
        var v = global.pdfh(html, ruleStr);
        return v ? global.urljoin(baseUrl || "", v) : "";
    };
    global.jsp = { pdfa: global.pdfa, pdfh: global.pdfh, pd: global.pd };
    global.parseDomForArray = global.pdfa;
    global.parseDomForHtml = global.pdfh;

    function buildRuleHeaders(r) {
        var h = {
            "User-Agent": "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        };
        if (r && r.headers && typeof r.headers === "object") {
            for (var k in r.headers) {
                if (r.headers.hasOwnProperty(k)) h[k] = String(r.headers[k]);
            }
        }
        return h;
    }

    function parseRuleList(html, ruleDef, host) {
        if (!html || !ruleDef) return [];
        var parts = String(ruleDef).split(";");
        if (parts.length < 2) return [];
        var listSel = parts[0].trim();
        var titleSel = parts[1] || "";
        var picSel = parts[2] || "";
        var descSel = parts[3] || "";
        var linkSel = parts[4] || "";
        var elems = queryHtmlList(html, listSel);
        var out = [];
        for (var i = 0; i < elems.length; i++) {
            var el = elems[i];
            var name = titleSel ? global.pdfh(el, titleSel) : "";
            var pic = picSel ? global.pd(el, picSel, host) : "";
            var rem = descSel ? global.pdfh(el, descSel) : "";
            var url = linkSel ? global.pd(el, linkSel, host) : "";
            if (name && url) {
                out.push({ vod_id: url, vod_name: name, vod_pic: pic, vod_remarks: rem });
            }
        }
        return out;
    }

    function drpyHome(r) {
        var host = (r.host || "").replace(/\/+$/, "");
        var hdrs = buildRuleHeaders(r);
        var classes = [];
        if (r.class_name && r.class_url) {
            var names = String(r.class_name).split("&");
            var urls = String(r.class_url).split("&");
            for (var i = 0; i < Math.min(names.length, urls.length); i++) {
                if (names[i] && urls[i]) classes.push({ type_id: urls[i], type_name: names[i] });
            }
        }
        var list = [];
        if (host) {
            var html = global.request(host + (r.homeUrl || "/"), { headers: hdrs });
            if (!classes.length && r.class_parse) {
                var cp = String(r.class_parse).split(";");
                if (cp.length >= 3) {
                    var cElems = queryHtmlList(html, cp[0]);
                    for (var j = 0; j < cElems.length; j++) {
                        var cn = global.pdfh(cElems[j], cp[1]);
                        var cu = global.pdfh(cElems[j], cp[2]);
                        if (cn && cu) classes.push({ type_id: cu, type_name: cn });
                    }
                }
            }
            if (r["推荐"]) {
                list = parseRuleList(html, r["推荐"], host);
            }
            if (!list.length && r["一级"]) {
                list = parseRuleList(html, r["一级"], host);
            }
        }
        return { class: classes, list: list };
    }

    function drpyCategory(r, tid, pg) {
        var host = (r.host || "").replace(/\/+$/, "");
        var hdrs = buildRuleHeaders(r);
        var tpl = String(r.url || "");
        var target = tpl.replace(/fyclass/g, encodeURIComponent(tid)).replace(/fypage/g, String(pg || "1"));
        target = global.urljoin(host + "/", target);
        var html = global.request(target, { headers: hdrs });
        return { list: parseRuleList(html, r["一级"], host) };
    }

    function drpySearch(r, key, pg) {
        var host = (r.host || "").replace(/\/+$/, "");
        var hdrs = buildRuleHeaders(r);
        var tpl = String(r.searchUrl || "");
        if (!tpl) return { list: [] };
        var target = tpl.replace(/\*\*/g, encodeURIComponent(key)).replace(/fypage/g, String(pg || "1"));
        target = global.urljoin(host + "/", target);
        var html = global.request(target, { headers: hdrs });
        var searchRule = r["搜索"] === "*" ? r["一级"] : r["搜索"];
        return { list: parseRuleList(html, searchRule, host) };
    }

    function drpyDetail(r, ids) {
        var host = (r.host || "").replace(/\/+$/, "");
        var hdrs = buildRuleHeaders(r);
        var vid = Array.isArray(ids) ? ids[0] : String(ids || "");
        var target = global.urljoin(host + "/", vid);
        var html = global.request(target, { headers: hdrs });
        var vodName = "", vodPic = "", vodContent = "", playFrom = [], playUrl = [];
        var sec = r["二级"];
        if (sec && typeof sec === "object") {
            if (sec.title) vodName = global.pdfh(html, sec.title.split(";")[0]);
            if (sec.img) vodPic = global.pd(html, sec.img, host);
            if (sec.desc) vodContent = global.pdfh(html, sec.desc);
            if (sec.tabs) {
                var tElems = queryHtmlList(html, sec.tabs);
                for (var i = 0; i < tElems.length; i++) playFrom.push(stripTags(tElems[i]) || ("线路" + (i + 1)));
            }
            if (sec.lists) {
                var lSel = String(sec.lists).replace(/#id/g, "");
                var lists = queryHtmlList(html, lSel);
                var group = [];
                for (var j = 0; j < lists.length; j++) {
                    var en = global.pdfh(lists[j], "Text");
                    var eu = global.pd(lists[j], "href", host);
                    if (en && eu) group.push(en + "$" + eu);
                }
                if (group.length) {
                    if (!playFrom.length) playFrom.push("默认线路");
                    playUrl.push(group.join("#"));
                }
            }
        }
        if (!vodName) vodName = global.pdfh(html, "h1") || global.pdfh(html, "title");
        return {
            list: [{
                vod_id: vid,
                vod_name: vodName,
                vod_pic: vodPic,
                vod_content: vodContent,
                vod_play_from: playFrom.join("$$$"),
                vod_play_url: playUrl.join("$$$")
            }]
        };
    }

    function drpyPlay(r, flag, id) {
        var url = String(id || "");
        if (/\.(m3u8|mp4|mkv|flv|ts)(\?|$)/i.test(url)) {
            return { parse: 0, url: url };
        }
        var host = (r.host || "").replace(/\/+$/, "");
        var hdrs = buildRuleHeaders(r);
        var html = global.request(global.urljoin(host + "/", url), { headers: hdrs });
        var m = html.match(/https?:\/\/[^"'\\\s<>]+\.(?:m3u8|mp4)[^"'\\\s<>]*/i);
        if (m) return { parse: 0, url: m[0] };
        return { parse: r.play_parse ? 1 : 0, url: url };
    }

    global.__jools_run = function(method, a1, a2, a3, a4) {
        try {
            var sp = global.__JS_SPIDER__;
            var res = null;
            if (sp) {
                if (method === "init") {
                    if (typeof sp.init === "function") sp.init(a1 || "");
                    return "{}";
                } else if (method === "home") {
                    res = typeof sp.home === "function" ? sp.home(true) : (typeof sp.homeContent === "function" ? sp.homeContent(true) : {});
                } else if (method === "category") {
                    res = typeof sp.category === "function" ? sp.category(a1, a2, true, {}) : (typeof sp.categoryContent === "function" ? sp.categoryContent(a1, a2, true, {}) : {});
                } else if (method === "detail") {
                    res = typeof sp.detail === "function" ? sp.detail(a1) : (typeof sp.detailContent === "function" ? sp.detailContent([a1]) : {});
                } else if (method === "search") {
                    res = typeof sp.search === "function" ? sp.search(a1, false, a2 || "1") : (typeof sp.searchContent === "function" ? sp.searchContent(a1, false, a2 || "1") : {});
                } else if (method === "play") {
                    res = typeof sp.play === "function" ? sp.play(a1, a2, []) : (typeof sp.playerContent === "function" ? sp.playerContent(a1, a2, []) : {});
                }
                return typeof res === "string" ? res : JSON.stringify(res || {});
            }
            var r = global.rule;
            if (r) {
                if (method === "init") {
                    if (typeof r["预处理"] === "function") { try { r["预处理"](); } catch (e) {} }
                    return "{}";
                } else if (method === "home") {
                    res = drpyHome(r);
                } else if (method === "category") {
                    res = drpyCategory(r, a1, a2);
                } else if (method === "detail") {
                    res = drpyDetail(r, [a1]);
                } else if (method === "search") {
                    res = drpySearch(r, a1, a2 || "1");
                } else if (method === "play") {
                    res = drpyPlay(r, a1, a2);
                }
                return JSON.stringify(res || {});
            }
            return "{}";
        } catch (err) {
            return JSON.stringify({ error: String(err) });
        }
    };
})(this);

"""#

    private func downloadJsScript(site: TvBoxSite) async -> String? {
        let cleanExt = site.extHttpUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanApi = site.api.trimmingCharacters(in: .whitespacesAndNewlines)
        let rawUrl: String
        if (cleanExt.split(separator: "?").first.map(String.init) ?? "").lowercased().hasSuffix(".js") {
            rawUrl = cleanExt
        } else if (cleanApi.split(separator: "?").first.map(String.init) ?? "").lowercased().hasSuffix(".js") {
            rawUrl = cleanApi
        } else {
            return nil
        }
        guard rawUrl.lowercased().hasPrefix("http://") || rawUrl.lowercased().hasPrefix("https://") else {
            return nil
        }
        Self.jsScriptLock.lock()
        if let cached = Self.jsScriptCache[rawUrl] {
            Self.jsScriptLock.unlock()
            return cached
        }
        Self.jsScriptLock.unlock()

        let text = (try? await httpGetText(urlStr: rawUrl, timeout: 10)) ?? ""
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard text.count > 32, !trimmed.hasPrefix("<!doctype"), !trimmed.hasPrefix("<html") else {
            return nil
        }
        Self.jsScriptLock.lock()
        Self.jsScriptCache[rawUrl] = text
        Self.jsScriptLock.unlock()
        return text
    }

    private func sanitizeJsSpider(_ raw: String) -> String {
        var out = raw
        if let importRe = try? NSRegularExpression(pattern: "^\\s*import\\s+.*?;?\\s*$", options: [.anchorsMatchLines]) {
            out = importRe.stringByReplacingMatches(in: out, range: NSRange(out.startIndex..., in: out), withTemplate: "")
        }
        if let exportRe = try? NSRegularExpression(pattern: "\\bexport\\s+default\\s+", options: []) {
            out = exportRe.stringByReplacingMatches(in: out, range: NSRange(out.startIndex..., in: out), withTemplate: "var __JS_SPIDER__ = ")
        }
        return out
    }

    nonisolated private static func performJsHttpSync(urlStr: String, optionsJson: String) -> String {
        guard let url = URL(string: urlStr) else { return "{\"code\":0,\"headers\":{},\"content\":\"\"}" }
        var req = URLRequest(url: url, timeoutInterval: 12)
        var method = "GET"
        var bodyData = ""
        if let d = optionsJson.data(using: .utf8),
           let opts = try? JSONSerialization.jsonObject(with: d) as? [String: Any] {
            if let m = opts["method"] as? String, !m.isEmpty { method = m.uppercased() }
            if let b = opts["data"] as? String { bodyData = b }
            if let hdrs = opts["headers"] as? [String: Any] {
                for (k, v) in hdrs {
                    req.setValue("\(v)", forHTTPHeaderField: k)
                }
            }
        }
        req.httpMethod = method
        if req.value(forHTTPHeaderField: "User-Agent") == nil {
            req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148", forHTTPHeaderField: "User-Agent")
        }
        if method == "POST", !bodyData.isEmpty {
            req.httpBody = bodyData.data(using: .utf8)
        }
        let sem = DispatchSemaphore(value: 0)
        var outCode = 0
        var outBody = ""
        let task = URLSession.shared.dataTask(with: req) { data, resp, _ in
            outCode = (resp as? HTTPURLResponse)?.statusCode ?? 0
            if let data, let str = String(data: data, encoding: .utf8) ?? String(data: data, encoding: .ascii) {
                outBody = str
            }
            sem.signal()
        }
        task.resume()
        _ = sem.wait(timeout: .now() + 13)
        let resDict: [String: Any] = ["code": outCode, "headers": [:], "content": outBody]
        if let d = try? JSONSerialization.data(withJSONObject: resDict),
           let s = String(data: d, encoding: .utf8) {
            return s
        }
        return "{\"code\":0,\"headers\":{},\"content\":\"\"}"
    }

    private func runJsSpider(site: TvBoxSite, method: String, a1: String = "", a2: String = "") async -> String {
        guard let rawScript = await downloadJsScript(site: site) else { return "" }
        let sanitized = sanitizeJsSpider(rawScript)
        return await Task.detached(priority: .userInitiated) {
            guard let ctx = JSContext() else { return "" }
            let reqBlock: @convention(block) (String, String) -> String = { u, opt in
                return TvBoxRepository.performJsHttpSync(urlStr: u, optionsJson: opt)
            }
            ctx.setObject(unsafeBitCast(reqBlock, to: AnyObject.self), forKeyedSubscript: "__jools_req" as NSString)
            ctx.evaluateScript(Self.drpyRunnerJs)
            ctx.evaluateScript(sanitized)
            if let fn = ctx.objectForKeyedSubscript("__jools_run") {
                _ = fn.call(withArguments: ["init", site.ext, "", "", ""])
                let ret = fn.call(withArguments: [method, a1, a2, "", ""])
                return ret?.toString() ?? ""
            }
            return ""
        }.value
    }

    private func jsHome(site: TvBoxSite) async -> ([VodCategory], [VodItem])? {
        let raw = await runJsSpider(site: site, method: "home")
        let cats = parseCategories(raw: raw)
        var items = parseVodList(raw: raw, site: site)
        if !cats.isEmpty, items.isEmpty {
            items = await jsCategory(site: site, tid: cats[0].typeId, page: 1)
        }
        if cats.isEmpty && items.isEmpty { return nil }
        return (cats, items)
    }

    private func jsCategory(site: TvBoxSite, tid: String, page: Int) async -> [VodItem] {
        let raw = await runJsSpider(site: site, method: "category", a1: tid, a2: "\(page)")
        return parseVodList(raw: raw, site: site)
    }

    private func jsSearch(site: TvBoxSite, keyword: String) async -> [VodItem] {
        let raw = await runJsSpider(site: site, method: "search", a1: keyword, a2: "1")
        return parseVodList(raw: raw, site: site)
    }

    private func jsDetail(site: TvBoxSite, vodId: String) async -> VodDetail? {
        let raw = await runJsSpider(site: site, method: "detail", a1: vodId)
        guard let d = raw.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
              let list = obj["list"] as? [[String: Any]],
              let first = list.first else { return nil }
        let item = dictToVodItem(first, site: site)
        let playFrom = (first["vod_play_from"] as? String) ?? ""
        let playUrl = (first["vod_play_url"] as? String) ?? ""
        let lines = parsePlayLines(playFrom: playFrom, playUrl: playUrl)
        return VodDetail(item: item, playLines: lines)
    }

    private func xbpqHome(site: TvBoxSite) async -> ([VodCategory], [VodItem])? {
        guard let rule = await loadRuleJSON(site: site) else { return nil }
        let homeUrl = ((rule["主页url"] as? String) ?? (rule["首页url"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        guard homeUrl.lowercased().hasPrefix("http") else { return nil }
        let cats: [VodCategory] = ((rule["分类"] as? String) ?? "")
            .split(separator: "#")
            .compactMap { part in
                let segs = part.split(separator: "$", maxSplits: 1).map(String.init)
                guard segs.count == 2 else { return nil }
                return VodCategory(typeId: segs[1].trimmingCharacters(in: .whitespacesAndNewlines),
                                   typeName: segs[0].trimmingCharacters(in: .whitespacesAndNewlines))
            }
        let html = (try? await httpGetText(urlStr: homeUrl, timeout: 7)) ?? ""
        return (cats, parseRuleVodBlocks(html: html, baseUrl: homeUrl, rule: rule, site: site))
    }

    private func xbpqCategory(site: TvBoxSite, tid: String, page: Int) async -> [VodItem] {
        guard let rule = await loadRuleJSON(site: site),
              let tpl = (rule["分类url"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
              !tpl.isEmpty else { return [] }
        let url = tpl.replacingOccurrences(of: "{cateId}", with: tid).replacingOccurrences(of: "{catePg}", with: "\(page)")
        let html = (try? await httpGetText(urlStr: url, timeout: 7)) ?? ""
        return parseRuleVodBlocks(html: html, baseUrl: url, rule: rule, site: site)
    }

    private func xbpqSearch(site: TvBoxSite, keyword: String) async -> [VodItem] {
        guard let rule = await loadRuleJSON(site: site),
              let tpl = (rule["搜索url"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
              !tpl.isEmpty else { return [] }
        let wd = keyword.trimmingCharacters(in: .whitespacesAndNewlines)
            .addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? keyword
        let url = tpl.replacingOccurrences(of: "{wd}", with: wd).replacingOccurrences(of: "{pg}", with: "1")
        let html = (try? await httpGetText(urlStr: url, timeout: 5)) ?? ""
        return parseRuleVodBlocks(html: html, baseUrl: url, rule: rule, site: site)
    }

    private func xbpqDetail(site: TvBoxSite, vodId: String) async -> VodDetail? {
        guard let rule = await loadRuleJSON(site: site) else { return nil }
        let homeUrl = ((rule["主页url"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let url = vodId.lowercased().hasPrefix("http") ? vodId : resolveRuleURL(base: homeUrl, rel: vodId)
        let html = (try? await httpGetText(urlStr: url, timeout: 7)) ?? ""
        guard !html.isEmpty else { return nil }
        let lineBlocks = extractAllByRule(html, rule: (rule["播放数组"] as? String) ?? "")
        let flagNames = extractAllByRule(html, rule: (rule["线路数组"] as? String) ?? "").map {
            $0.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        let epRule = (rule["播放列表"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "<a&&</a>"
        let lines: [VodPlayLine] = lineBlocks.enumerated().compactMap { idx, blk in
            let eps: [VodEpisode] = extractAllByRule(blk, rule: epRule).compactMap { a in
                let href = extractByRule(a, rule: "href=\"&&\"")
                let epName = a.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression).trimmingCharacters(in: .whitespacesAndNewlines)
                guard !href.isEmpty else { return nil }
                return VodEpisode(name: epName.isEmpty ? "正片" : epName, url: resolveRuleURL(base: url, rel: href))
            }
            guard !eps.isEmpty else { return nil }
            let flag = idx < flagNames.count && !flagNames[idx].isEmpty ? flagNames[idx] : "线路 \(idx + 1)"
            return VodPlayLine(flag: flag, episodes: eps)
        }
        guard !lines.isEmpty else { return nil }
        let title = extractByRule(html, rule: "<h1&&</h1>")
        let item = VodItem(
            vodId: vodId, vodName: title.isEmpty ? site.name : title,
            vodPic: "", vodRemarks: "", vodYear: "", vodArea: "", vodActor: "", vodContent: "", typeName: "",
            siteKey: site.key, siteName: site.name, siteApi: site.effectiveApi
        )
        return VodDetail(item: item, playLines: lines)
    }

    private func parsePlayLines(playFrom: String, playUrl: String) -> [VodPlayLine] {
        guard !playUrl.isEmpty else { return [] }
        let flags = playFrom.components(separatedBy: "$$$")
        let groups = playUrl.components(separatedBy: "$$$")
        return groups.enumerated().compactMap { idx, grp in
            let flag = idx < flags.count ? flags[idx].trimmingCharacters(in: .whitespacesAndNewlines) : ""
            let eps = TvBoxXMLParser.parseEpisodeList(rawGroup: grp)
            guard !eps.isEmpty else { return nil }
            return VodPlayLine(flag: flag.isEmpty ? "线路 \(idx + 1)" : flag, episodes: eps)
        }
    }
}

private final class TvBoxXMLParser: NSObject, XMLParserDelegate {
    private var modeCategories = false
    private var includePlayLines = false
    private var site: TvBoxSite?

    private var categories: [VodCategory] = []
    private var details: [VodDetail] = []

    private var currentTag = ""
    private var currentText = ""
    private var currentAttrId = ""
    private var currentAttrFlag = ""

    private var inVideo = false
    private var vId = ""
    private var vName = ""
    private var vPic = ""
    private var vNote = ""
    private var vYear = ""
    private var vArea = ""
    private var vActor = ""
    private var vDes = ""
    private var vType = ""
    private var playFlags: [String] = []
    private var playUrls: [String] = []

    static func parseCategories(xml: String) -> [VodCategory] {
        guard let data = xml.data(using: .utf8) else { return [] }
        let delegate = TvBoxXMLParser()
        delegate.modeCategories = true
        let parser = XMLParser(data: data)
        parser.delegate = delegate
        parser.parse()
        return delegate.categories
    }

    static func parseVodList(xml: String, site: TvBoxSite, includePlayLines: Bool) -> [VodDetail] {
        guard let data = xml.data(using: .utf8) else { return [] }
        let delegate = TvBoxXMLParser()
        delegate.modeCategories = false
        delegate.includePlayLines = includePlayLines
        delegate.site = site
        let parser = XMLParser(data: data)
        parser.delegate = delegate
        parser.parse()
        return delegate.details
    }

    private static func extractEpisodeSortKey(_ name: String) -> Int {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        if let rx1 = try? NSRegularExpression(pattern: "(?:第\\s*0*(\\d+)\\s*[集话期部]|^0*(\\d+)(?:\\s*[集话期])?$|ep\\s*0*(\\d+))", options: [.caseInsensitive]),
           let m = rx1.firstMatch(in: trimmed, range: NSRange(trimmed.startIndex..., in: trimmed)) {
            for g in 1..<m.numberOfRanges {
                let r = m.range(at: g)
                if r.location != NSNotFound, let sr = Range(r, in: trimmed), let v = Int(trimmed[sr]) {
                    return v
                }
            }
        }
        let cleaned = trimmed.replacingOccurrences(of: "\\b(4k|2k|1080p|720p|480p|2160p)\\b", with: "", options: [.regularExpression, .caseInsensitive])
        if let rx2 = try? NSRegularExpression(pattern: "(\\d+)", options: []),
           let m = rx2.firstMatch(in: cleaned, range: NSRange(cleaned.startIndex..., in: cleaned)),
           let sr = Range(m.range(at: 1), in: cleaned),
           let v = Int(cleaned[sr]) {
            return v
        }
        return Int.max
    }

    static func parseEpisodeList(rawGroup: String) -> [VodEpisode] {
        let list: [VodEpisode] = rawGroup.split(separator: "#").compactMap { raw in
            let s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !s.isEmpty else { return nil }
            if let idx = s.firstIndex(of: "$") {
                let name = String(s[..<idx]).trimmingCharacters(in: .whitespacesAndNewlines)
                let url = String(s[s.index(after: idx)...]).trimmingCharacters(in: .whitespacesAndNewlines)
                return url.isEmpty ? nil : VodEpisode(name: name.isEmpty ? "正片" : name, url: url)
            }
            return VodEpisode(name: "正片", url: s)
        }
        guard list.count > 1 else { return list }
        return list.enumerated().sorted { a, b in
            let ka = extractEpisodeSortKey(a.element.name)
            let kb = extractEpisodeSortKey(b.element.name)
            if ka != kb { return ka < kb }
            return a.offset < b.offset
        }.map { $0.element }
    }

    func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName qName: String?, attributes attributeDict: [String: String] = [:]) {
        currentTag = elementName
        currentText = ""
        if modeCategories && elementName == "ty" {
            currentAttrId = attributeDict["id"] ?? ""
        } else if !modeCategories {
            if elementName == "video" {
                inVideo = true
                vId = ""; vName = ""; vPic = ""; vNote = ""; vYear = ""; vArea = ""; vActor = ""; vDes = ""; vType = ""
                playFlags = []; playUrls = []
            } else if elementName == "dd" {
                currentAttrFlag = attributeDict["flag"] ?? ""
            }
        }
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) {
        currentText += string
    }

    func parser(_ parser: XMLParser, foundCDATA CDATABlock: Data) {
        if let str = String(data: CDATABlock, encoding: .utf8) {
            currentText += str
        }
    }

    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
        let trimmed = currentText.trimmingCharacters(in: .whitespacesAndNewlines)
        if modeCategories && elementName == "ty" {
            if !currentAttrId.isEmpty && !trimmed.isEmpty {
                categories.append(VodCategory(typeId: currentAttrId, typeName: trimmed))
            }
            return
        }
        guard inVideo else { return }
        switch elementName {
        case "id": vId = trimmed
        case "name": vName = trimmed
        case "pic": vPic = trimmed
        case "note": vNote = trimmed
        case "year": vYear = trimmed
        case "area": vArea = trimmed
        case "actor": vActor = trimmed
        case "des": vDes = trimmed.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
        case "type": vType = trimmed
        case "dd":
            if includePlayLines {
                playFlags.append(currentAttrFlag.isEmpty ? "线路 \(playFlags.count + 1)" : currentAttrFlag)
                playUrls.append(trimmed)
            }
        case "video":
            inVideo = false
            if let s = site {
                let item = VodItem(
                    vodId: vId, vodName: vName, vodPic: vPic, vodRemarks: vNote,
                    vodYear: vYear, vodArea: vArea, vodActor: vActor, vodContent: vDes,
                    typeName: vType, siteKey: s.key, siteName: s.name
                )
                let lines: [VodPlayLine] = includePlayLines ? zip(playFlags, playUrls).compactMap { f, u in
                    let eps = Self.parseEpisodeList(rawGroup: u)
                    return eps.isEmpty ? nil : VodPlayLine(flag: f, episodes: eps)
                } : []
                details.append(VodDetail(item: item, playLines: lines))
            }
        default: break
        }
    }
}

enum CloudDriveType: String, CaseIterable, Identifiable {
    case ali = "ali"
    case quark = "quark"
    case uc = "uc"
    case baidu = "baidu"

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .ali: return "阿里网盘"
        case .quark: return "夸克网盘"
        case .uc: return "UC网盘"
        case .baidu: return "百度网盘"
        }
    }

    var appHint: String {
        switch self {
        case .ali: return "请使用「阿里云盘」App 扫码确认"
        case .quark: return "请使用「夸克」App 扫码确认"
        case .uc: return "请使用「UC浏览器」App 扫码确认"
        case .baidu: return "请使用「百度网盘」App 扫码确认"
        }
    }
}

struct CloudDriveQrSession {
    let drive: CloudDriveType
    let qrContent: String
    let tokenOrSign: String
    let extraParam: String
}

enum CloudDrivePollResult {
    case waiting
    case scanned
    case expired
    case success(String)
    case error(String)
}

@MainActor
final class TvBoxCloudDriveAuthManager {
    static let shared = TvBoxCloudDriveAuthManager()
    private let defaults = UserDefaults.standard
    private let ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    func getCredential(_ drive: CloudDriveType) -> String {
        (defaults.string(forKey: "tvbox_cloud_cred_\(drive.rawValue)") ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    func isLoggedIn(_ drive: CloudDriveType) -> Bool {
        !getCredential(drive).isEmpty
    }

    func saveCredential(_ drive: CloudDriveType, credential: String) {
        defaults.set(credential.trimmingCharacters(in: .whitespacesAndNewlines), forKey: "tvbox_cloud_cred_\(drive.rawValue)")
    }

    func clearCredential(_ drive: CloudDriveType) {
        defaults.removeObject(forKey: "tvbox_cloud_cred_\(drive.rawValue)")
    }

    func loggedInCount() -> Int {
        CloudDriveType.allCases.filter { isLoggedIn($0) }.count
    }

    func generateQrSession(for drive: CloudDriveType) async throws -> CloudDriveQrSession {
        switch drive {
        case .ali:
            let url = URL(string: "https://passport.aliyundrive.com/newlogin/qrcode/generate.do?appName=aliyun_drive&fromSite=52&appEntrance=web&_bx-v=2.0.31")!
            let (data, _) = try await request(url: url, method: "GET")
            guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
                  let content = obj["content"] as? [String: Any],
                  let d = content["data"] as? [String: Any],
                  let qr = d["codeContent"] as? String,
                  let ck = d["ck"] as? String else {
                throw NSError(domain: "CloudDrive", code: -1, userInfo: [NSLocalizedDescriptionKey: "解析阿里网盘二维码失败"])
            }
            let t = "\(d["t"] ?? "")"
            return CloudDriveQrSession(drive: drive, qrContent: qr, tokenOrSign: ck, extraParam: t)

        case .quark:
            let reqId = UUID().uuidString
            let url = URL(string: "https://uop.quark.cn/cas/ajax/getTokenForQrcodeLogin?client_id=532&v=1.2&request_id=\(reqId)")!
            let (data, _) = try await request(url: url, method: "GET")
            guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
                  let d = obj["data"] as? [String: Any],
                  let members = d["members"] as? [String: Any],
                  let token = members["token"] as? String else {
                throw NSError(domain: "CloudDrive", code: -1, userInfo: [NSLocalizedDescriptionKey: "解析夸克网盘二维码失败"])
            }
            let enc = token.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? token
            let qr = "https://su.quark.cn/4_eMHBJ?token=\(enc)&client_id=532&ssb=weblogin&uc_param_str=&uc_biz_str=S%3Acustom%7COPT%3ASAREA%400%7COPT%3AIMMERSIVE%401%7COPT%3ABACK_BTN_STYLE%400"
            return CloudDriveQrSession(drive: drive, qrContent: qr, tokenOrSign: token, extraParam: reqId)

        case .uc:
            let reqId = UUID().uuidString
            let url = URL(string: "https://api.open.uc.cn/cas/ajax/getTokenForQrcodeLogin?client_id=381&v=1.2&request_id=\(reqId)")!
            let (data, _) = try await request(url: url, method: "GET")
            guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
                  let d = obj["data"] as? [String: Any],
                  let members = d["members"] as? [String: Any],
                  let token = members["token"] as? String else {
                throw NSError(domain: "CloudDrive", code: -1, userInfo: [NSLocalizedDescriptionKey: "解析UC网盘二维码失败"])
            }
            let enc = token.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? token
            let qr = "https://su.uc.cn/1_n0ZGm?token=\(enc)&client_id=381&ssb=weblogin&uc_param_str=&uc_biz_str=S%3Acustom%7COPT%3ASAREA%400%7COPT%3AIMMERSIVE%401%7COPT%3ABACK_BTN_STYLE%400"
            return CloudDriveQrSession(drive: drive, qrContent: qr, tokenOrSign: token, extraParam: reqId)

        case .baidu:
            let tt = Int(Date().timeIntervalSince1970 * 1000)
            let url = URL(string: "https://passport.baidu.com/v2/api/getqrcode?lp=pc&qrloginfrom=pc&apiver=v3&tt=\(tt)&tpl=netdisk")!
            let (data, _) = try await request(url: url, method: "GET")
            guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
                  let sign = obj["sign"] as? String else {
                throw NSError(domain: "CloudDrive", code: -1, userInfo: [NSLocalizedDescriptionKey: "解析百度网盘二维码失败"])
            }
            let enc = sign.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? sign
            let qr = "https://wappass.baidu.com/wp/?qrlogin=&sign=\(enc)&lp=pc&qrloginfrom=pc&tpl=netdisk"
            return CloudDriveQrSession(drive: drive, qrContent: qr, tokenOrSign: sign, extraParam: "\(tt)")
        }
    }

    func pollQrStatus(_ session: CloudDriveQrSession) async -> CloudDrivePollResult {
        do {
            switch session.drive {
            case .ali:
                let url = URL(string: "https://passport.aliyundrive.com/newlogin/qrcode/query.do?appName=aliyun_drive&fromSite=52")!
                let tEnc = session.extraParam.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? session.extraParam
                let ckEnc = session.tokenOrSign.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? session.tokenOrSign
                let body = "t=\(tEnc)&ck=\(ckEnc)&appName=aliyun_drive&fromSite=52"
                let (data, _) = try await request(url: url, method: "POST", formBody: body)
                guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
                      let content = obj["content"] as? [String: Any],
                      let d = content["data"] as? [String: Any] else { return .waiting }
                switch d["qrCodeStatus"] as? String ?? "" {
                case "CONFIRMED":
                    if let b64 = d["bizExt"] as? String,
                       let rawData = Data(base64Encoded: b64, options: .ignoreUnknownCharacters),
                       let bizObj = (try? JSONSerialization.jsonObject(with: rawData)) as? [String: Any],
                       let pds = bizObj["pds_login_result"] as? [String: Any],
                       let refresh = pds["refreshToken"] as? String, !refresh.isEmpty {
                        return .success(refresh)
                    }
                    return .error("解析阿里网盘凭证失败")
                case "SCANED": return .scanned
                case "EXPIRED", "CANCELED": return .expired
                default: return .waiting
                }

            case .quark:
                let reqId = UUID().uuidString
                let enc = session.tokenOrSign.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? session.tokenOrSign
                let url = URL(string: "https://uop.quark.cn/cas/ajax/getServiceTicketByQrcodeToken?client_id=532&v=1.2&token=\(enc)&request_id=\(reqId)")!
                let (data, _) = try await request(url: url, method: "GET")
                guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return .waiting }
                let status = obj["status"] as? Int ?? -1
                if status == 2000000,
                   let d = obj["data"] as? [String: Any],
                   let members = d["members"] as? [String: Any],
                   let st = members["service_ticket"] as? String {
                    let stEnc = st.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? st
                    let infoUrl = URL(string: "https://pan.quark.cn/account/info?st=\(stEnc)&fr=pc&platform=pc")!
                    let (_, cookie) = try await request(url: infoUrl, method: "GET")
                    return cookie.isEmpty ? .error("已确认但未获取到 Cookie") : .success(cookie)
                } else if status == 50004002 || status == 50004001 {
                    return .expired
                }
                return .waiting

            case .uc:
                let reqId = UUID().uuidString
                let enc = session.tokenOrSign.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? session.tokenOrSign
                let url = URL(string: "https://api.open.uc.cn/cas/ajax/getServiceTicketByQrcodeToken?client_id=381&v=1.2&token=\(enc)&request_id=\(reqId)")!
                let (data, _) = try await request(url: url, method: "GET")
                guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return .waiting }
                let status = obj["status"] as? Int ?? -1
                if status == 2000000,
                   let d = obj["data"] as? [String: Any],
                   let members = d["members"] as? [String: Any],
                   let st = members["service_ticket"] as? String {
                    let stEnc = st.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? st
                    let infoUrl = URL(string: "https://drive.uc.cn/account/info?st=\(stEnc)&fr=pc&platform=pc")!
                    let (_, cookie) = try await request(url: infoUrl, method: "GET")
                    return cookie.isEmpty ? .error("已确认但未获取到 Cookie") : .success(cookie)
                } else if status == 50004002 || status == 50004001 {
                    return .expired
                }
                return .waiting

            case .baidu:
                let tt = Int(Date().timeIntervalSince1970 * 1000)
                let enc = session.tokenOrSign.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? session.tokenOrSign
                let url = URL(string: "https://passport.baidu.com/channel/unicast?channel_id=\(enc)&tpl=netdisk&apiver=v3&tt=\(tt)&callback=tangram_guid")!
                let (data, _) = try await request(url: url, method: "GET")
                let raw = String(data: data, encoding: .utf8) ?? ""
                guard let start = raw.firstIndex(of: "{"), let end = raw.lastIndex(of: "}"), start < end else { return .waiting }
                let jsonStr = String(raw[start...end])
                guard let jd = jsonStr.data(using: .utf8),
                      let obj = (try? JSONSerialization.jsonObject(with: jd)) as? [String: Any],
                      (obj["errno"] as? Int ?? -1) == 0,
                      let cvStr = obj["channel_v"] as? String,
                      let cvData = cvStr.data(using: .utf8),
                      let cv = (try? JSONSerialization.jsonObject(with: cvData)) as? [String: Any] else { return .waiting }
                let st = cv["status"] as? Int ?? -1
                if st == 0, let v = cv["v"] as? String {
                    let vEnc = v.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? v
                    let loginUrl = URL(string: "https://passport.baidu.com/v3/login/main/qrbdusslogin?v=\(tt)&bduss=\(vEnc)&u=https%3A%2F%2Fpan.baidu.com%2Fdisk%2Fmain&loginVersion=v4&tpl=netdisk")!
                    let (_, cookie) = try await request(url: loginUrl, method: "GET")
                    let finalCookie = cookie.lowercased().contains("bduss=") ? cookie : (cookie.isEmpty ? "BDUSS=\(v)" : "BDUSS=\(v); \(cookie)")
                    return .success(finalCookie)
                } else if st == 1 {
                    return .scanned
                } else if st == 2 {
                    return .expired
                }
                return .waiting
            }
        } catch {
            return .error(error.localizedDescription)
        }
    }

    private func request(url: URL, method: String, formBody: String? = nil) async throws -> (Data, String) {
        var req = URLRequest(url: url, timeoutInterval: 10)
        req.httpMethod = method
        req.setValue(ua, forHTTPHeaderField: "User-Agent")
        if let formBody {
            req.httpBody = formBody.data(using: .utf8)
            req.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        }
        let (data, resp) = try await URLSession.shared.data(for: req)
        var cookieStr = ""
        if let http = resp as? HTTPURLResponse,
           let headerFields = http.allHeaderFields as? [String: String] {
            let cookies = HTTPCookie.cookies(withResponseHeaderFields: headerFields, for: url)
            cookieStr = cookies.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
        }
        return (data, cookieStr)
    }
}
