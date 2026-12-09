import SwiftUI
import AVKit
import WebKit
import Network
import MediaPlayer

struct TvBoxView: View {
    @ObservedObject var prefs: AppPreferences
    var onOpenBrowser: ((String) -> Void)? = nil
    var onOpenDownloader: (() -> Void)? = nil
    @StateObject private var repo = TvBoxRepository.shared
    @StateObject private var danmakuMgr = TvBoxDanmakuManager.shared
    @StateObject private var downloadMgr = BrowserDownloadManager.shared
    @Environment(\.horizontalSizeClass) private var hSizeClass
    @Environment(\.scenePhase) private var scenePhase

    @State private var parsedConfig: TvBoxParsedConfig? = nil
    @State private var activeRepoEntry: TvBoxRepoEntry? = nil
    @State private var activeSite: TvBoxSite? = nil
    @State private var categories: [VodCategory] = []

    private var orderedCategories: [VodCategory] {
        guard !selectedCategoryId.isEmpty,
              let sel = categories.first(where: { $0.typeId == selectedCategoryId }) else {
            return categories
        }
        return [sel] + categories.filter { $0.typeId != selectedCategoryId }
    }
    @State private var knownSitesByKey: [String: TvBoxSite] = [:]
    @State private var knownSitesByApi: [String: TvBoxSite] = [:]
    @State private var selectedCategoryId: String = ""
    @State private var vodItems: [VodItem] = []

    @State private var isLoadingConfig = false
    @State private var isLoadingVod = false
    @State private var activeProbeTask: Task<Void, Never>? = nil
    @State private var wallRefreshTriggeredToday = false
    @State private var isLoadingDetail = false
    @State private var configError: String? = nil
    @State private var vodMessage: String? = nil
    @State private var searchQuery: String = ""

    @State private var selectedDetail: VodDetail? = nil
    @State private var currentLineIndex: Int = 0
    @State private var currentEpisodeIndex: Int = 0
    @State private var failoverTask: Task<Void, Never>? = nil
    @State private var activePlaybackToken: UUID = UUID()
    @State private var triedLineIndices: Set<Int> = []
    @State private var triedSiteKeys: Set<String> = []
    @State private var triedSubIds: Set<String> = []
    @State private var showFullscreenSourcePicker = false
    @State private var showFullscreenEpisodePicker = false
    @State private var wasPlayingBeforeDanmakuSearch = false
    @State private var fullscreenSourceCandidates: [VodItem] = []
    @State private var isLoadingFullscreenSources = false
    @State private var resolvedStreamURL: String = ""
    @State private var sniffingURL: String? = nil
    @State private var initialSeekSec: Double = 0

    @State private var player = AVPlayer()
    @State private var isPlaying = false
    @State private var isBuffering = false
    @State private var userPaused = false
    @State private var currentTimeSec: Double = 0
    @State private var lastProgressSaveAt: Date = .distantPast
    @State private var durationSec: Double = 0
    @State private var playbackRate: Float = 1.0
    @State private var showPlayerControls = true
    @State private var isFullscreen = false
    @State private var fillZoomMode = false
    @State private var isRetryingLocalPlayback = false
    @State private var isVerticalDragging = false
    @State private var dragStartBrightness: CGFloat = UIScreen.main.brightness
    @State private var dragStartVolume: Float = AVAudioSession.sharedInstance().outputVolume

    @State private var danmakuComments: [DanmakuComment] = []
    @State private var danmakuCacheVersion: Int = 0
    @State private var danmakuLabel: String = ""
    @State private var isLoadingDanmaku = false

    @State private var showSettingsSheet = false
    @State private var showHomeCloudDriveSheet = false
    @State private var showHistorySheet = false
    @State private var showDownloadsSheet = false
    @State private var showDanmakuSearchSheet = false
    @State private var showDanmakuStyleSheet = false
    @State private var showEpisodeDownloadSheet = false
    @State private var sessionActiveDownloadIds: Set<String> = []
    @State private var autoSwitchAttemptsById: [String: Int] = [:]
    @State private var activeAutoSwitchIds: Set<String> = []
    @State private var triedUrlsById: [String: Set<String>] = [:]
    @State private var showDownloadNoticeOverlay = false
    @State private var alertMessage: String? = nil
    @State private var browserFallbackItem: VodItem? = nil
    @State private var homeTab: Int = 0 // 0 = 影视库, 1 = 已下载
    @State private var isShowingSearchResults: Bool = false
    @FocusState private var isSearchFocused: Bool
    @State private var tvSearchHistory: [String] = TvBoxRepository.shared.getSearchHistory()
    @State private var showTvSearchHistory = false
    @State private var tvHistoryExpanded = false
    @State private var searchResultItems: [VodItem] = []
    @State private var activeSearchKeyword: String = ""
    @State private var activeSearchTask: Task<Void, Never>? = nil
    @State private var searchSelectedSiteKey: String = ""
    @State private var isSearchingVod: Bool = false
    @State private var isProbingMetrics: Bool = false

    // Player gesture & seekbar states
    @State private var longPressSeekMode: Int = 0
    @State private var wasPlayingBeforeLongPress: Bool = true
    @State private var rewindTimer: Timer? = nil
    @State private var seekOverlaySide: Int = 0
    @State private var seekOverlayAccumSec: Int = 0
    @State private var seekOverlayDismissWork: DispatchWorkItem? = nil
    @State private var centerToastText: String? = nil
    @State private var centerToastWork: DispatchWorkItem? = nil
    @State private var isHorizontalDragging: Bool = false
    @State private var dragSeekStartSec: Double = 0
    @State private var dragSeekTargetSec: Double = 0
    @State private var isBarSeeking: Bool = false
    @State private var fullscreenVideoScale: CGFloat = 1.0
    @State private var barSliderRatio: Double = 0
    @State private var pendingSeekTargetSec: Double? = nil
    @State private var pendingSeekDeadline: Date = .distantPast
    @State private var pendingSeekToken: Int = 0

    private let speeds: [Float] = [0.5, 0.75, 1.0, 1.25, 1.5, 2.0]
    private let progressTimer = Timer.publish(every: 0.2, on: .main, in: .common).autoconnect()

    var body: some View {
        withAlerts(
            withSheets(
                withLifecycle(
                    GeometryReader { geo in
                        let isIPadWide = hSizeClass == .regular && geo.size.width >= 840
                        mainZStack(isIPadWide: isIPadWide)
                    }
                    .navigationTitle(selectedDetail?.item.vodName ?? "影视")
                    .navigationBarTitleDisplayMode(.inline)
                    .navigationBarBackButtonHidden((selectedDetail != nil) || (isShowingSearchResults && homeTab == 0))
                    .toolbar { toolbarContent }
                )
            )
        )
    }

    @ViewBuilder
    private func mainZStack(isIPadWide: Bool) -> some View {
        ZStack {
            homeTabContent(isIPadWide: isIPadWide)
                .opacity(selectedDetail == nil ? 1 : 0)
                .allowsHitTesting(selectedDetail == nil)
                .accessibilityHidden(selectedDetail != nil)
            if let detail = selectedDetail {
                detailAndPlayerView(detail: detail, isIPadWide: isIPadWide)
            }
            snifferOverlayView
        }
        .onChange(of: downloadMgr.items) { items in
            for dlItem in items {
                let isTvItem = !dlItem.vodTitle.isEmpty || (dlItem.customSubPath?.contains("/Videos/") == true)
                guard isTvItem else { continue }
                if dlItem.status == .downloading {
                    sessionActiveDownloadIds.insert(dlItem.id)
                } else if dlItem.status == .failed,
                          sessionActiveDownloadIds.contains(dlItem.id),
                          !activeAutoSwitchIds.contains(dlItem.id),
                          (autoSwitchAttemptsById[dlItem.id] ?? 0) < 6,
                          dlItem.errorMessage != "暂无有效下载源，请换个时间再试" {
                    autoSwitchAttemptsById[dlItem.id, default: 0] += 1
                    Task { await autoSwitchDownloadSource(dlItem, isManual: false) }
                }
            }
        }
    }

    @ViewBuilder
    private func homeTabContent(isIPadWide: Bool) -> some View {
        VStack(spacing: 0) {
            if !isShowingSearchResults || homeTab == 1 {
                Picker("", selection: $homeTab) {
                    Text("影视库").tag(0)
                    let dlCount = videoDownloads.count
                    Text(dlCount > 0 ? "下载管理 (\(dlCount))" : "下载管理").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 14)
                .padding(.vertical, 6)
            }

            if homeTab == 1 {
                downloadedTabView
            } else if isShowingSearchResults {
                searchResultsPageView(isIPadWide: isIPadWide)
            } else {
                browseView(isIPadWide: isIPadWide)
            }
        }
        .onChange(of: homeTab) { tab in
            if tab == 1 {
                isShowingSearchResults = false
            }
        }
    }

    @ViewBuilder
    private var downloadedTabView: some View {
        TvBoxDownloadedTabView(
            items: videoDownloads,
            danmakuMgr: danmakuMgr,
            downloadMgr: downloadMgr,
            danmakuVersion: danmakuCacheVersion,
            onDanmakuSaved: { danmakuCacheVersion += 1 },
            onPlayDownloaded: playDownloadedFolder,
            onPauseDownload: { item in downloadMgr.pauseDownload(item) },
            onSwitchDownloadSource: { item in Task { await autoSwitchDownloadSource(item, isManual: true) } },
            onSearchCacheMore: { fName, fItems in await prepareCacheMoreData(folderName: fName, folderItems: fItems) },
            onStartCacheMoreDownload: { cData, eps, dlDm in await startCacheMoreDownload(data: cData, selectedEps: eps, downloadDanmaku: dlDm) },
            onResumeDownload: { item in downloadMgr.resumeDownload(item) },
            onDeleteDownloaded: deleteDownloadedItem,
            onOpenDownloader: { onOpenDownloader?() }
        )
    }

    private func normalizeEpKey(_ name: String) -> String {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if let range = clean.range(of: "\\d+", options: .regularExpression),
           let num = Int(clean[range]) {
            return "ep_\(num)"
        }
        return clean
    }

    private func playDownloadedFolder(folderTitle: String, folderItems: [BrowserDownloadItem], clickedIndex: Int) {
        var validPairs: [(item: BrowserDownloadItem, url: URL)] = []
        for it in folderItems {
            if let u = downloadMgr.localFileURL(for: it) {
                validPairs.append((it, u))
            }
        }
        guard !validPairs.isEmpty else { return }
        showDownloadsSheet = false
        let safeIdx = min(max(0, clickedIndex), validPairs.count - 1)
        let clicked = validPairs[safeIdx]
        let localEps = validPairs.map { pair in
            let base = (pair.item.fileName as NSString).deletingPathExtension
            let fallbackEp = base.contains("_") ? String(base.split(separator: "_", maxSplits: 1).last ?? Substring(base)) : base
            let epTitle = pair.item.episodeTitle.isEmpty ? fallbackEp : pair.item.episodeTitle
            return VodEpisode(name: epTitle, url: pair.url.absoluteString)
        }
        let savedVodId = validPairs.first(where: { !$0.item.vodId.isEmpty })?.item.vodId ?? "local_\(folderTitle)"
        let fakeVod = VodItem(
            vodId: savedVodId,
            vodName: folderTitle,
            vodPic: "",
            vodRemarks: "本地已下载 (\(localEps.count)集)",
            vodYear: "",
            vodArea: "",
            vodActor: "",
            vodContent: "",
            typeName: "本地",
            siteKey: "__local__",
            siteName: "本地下载"
        )
        let initialDetail = VodDetail(
            item: fakeVod,
            playLines: [VodPlayLine(flag: "本地文件", episodes: localEps)]
        )
        selectedDetail = initialDetail
        triedLineIndices = []
        triedSiteKeys = []
        triedSubIds = []
        playEpisode(detail: initialDetail, lineIdx: 0, epIdx: safeIdx, seekSec: 0)
        if danmakuComments.isEmpty {
            let localDm = danmakuMgr.loadLocalDanmaku(for: clicked.item.fileName)
            if !localDm.isEmpty {
                danmakuComments = localDm
                danmakuLabel = "本地弹幕 (\(localDm.count)条)"
            }
        }
    }

    private func probeDownloadableMediaUrl(_ urlStr: String) async -> Bool {
        guard let url = URL(string: urlStr) else { return false }
        let isM3u8Url = urlStr.lowercased().contains(".m3u8")
        var req = URLRequest(url: url, timeoutInterval: 5)
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
        if !isM3u8Url {
            req.setValue("bytes=0-1023", forHTTPHeaderField: "Range")
        }
        do {
            let (data, resp) = try await ProxyManager.makeDownloadSession(timeoutSec: 6).data(for: req)
            guard let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode) || http.statusCode == 206 else {
                return false
            }
            let ctype = (http.value(forHTTPHeaderField: "Content-Type") ?? "").lowercased()
            if ctype.contains("text/html") || data.isEmpty { return false }
            let head = String(data: data.prefix(4096), encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            if head.lowercased().hasPrefix("<html") || head.lowercased().hasPrefix("<!doctype") {
                return false
            }
            if isM3u8Url || head.hasPrefix("#EXTM3U") {
                return head.contains("#EXTINF") || head.contains("#EXT-X-STREAM-INF")
            }
            return true
        } catch {
            return false
        }
    }

    private func autoSwitchDownloadSource(_ item: BrowserDownloadItem, isManual: Bool = false) async {
        guard !activeAutoSwitchIds.contains(item.id) else { return }
        activeAutoSwitchIds.insert(item.id)
        defer { activeAutoSwitchIds.remove(item.id) }
        if isManual {
            autoSwitchAttemptsById[item.id] = 0
        }
        var triedSet = triedUrlsById[item.id] ?? []
        if !item.sourceUrl.isEmpty { triedSet.insert(item.sourceUrl) }
        triedUrlsById[item.id] = triedSet

        let baseName = (item.fileName as NSString).deletingPathExtension
        let vodTitle = item.vodTitle.isEmpty
            ? (baseName.contains("_") ? String(baseName.split(separator: "_", maxSplits: 1).first ?? Substring(baseName)) : baseName)
            : item.vodTitle
        let epTarget = item.episodeTitle.isEmpty
            ? (baseName.contains("_") ? String(baseName.split(separator: "_", maxSplits: 1).last ?? Substring(baseName)) : baseName)
            : item.episodeTitle
        let targetKey = normalizeEpKey(epTarget)
        let digits = epTarget.filter { $0.isNumber }
        let targetNum = Int(digits)

        downloadMgr.setTaskStatusMessage(id: item.id, status: .downloading, errorMessage: "正在测速匹配可用下载源...")
        let httpSites = await repo.collectHttpDirectSites(currentSites: parsedConfig?.sites ?? [])
        for s in httpSites { knownSitesByKey[s.key] = s }
        if httpSites.isEmpty {
            downloadMgr.setTaskStatusMessage(id: item.id, status: .failed, errorMessage: "暂无有效下载源，请换个时间再试")
            return
        }
        let searched = await repo.searchSitesConcurrently(sites: httpSites, keyword: vodTitle, threads: 32)
        let exact = searched.filter { $0.vodName.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(vodTitle) == .orderedSame }
        let exactKeys = Set(exact.map { "\($0.siteKey)|\($0.vodId)" })
        let fuzzy = searched.filter { !exactKeys.contains("\($0.siteKey)|\($0.vodId)") && $0.vodName.localizedCaseInsensitiveContains(vodTitle) }
        let pool = exact + fuzzy
        if pool.isEmpty {
            downloadMgr.setTaskStatusMessage(id: item.id, status: .failed, errorMessage: "暂无有效下载源，请换个时间再试")
            return
        }
        let probed = await repo.probeSearchResultsMetrics(items: pool, sites: httpSites, keyword: vodTitle)
        let sorted = probed.sorted { a, b in
            if a.speedKbps != b.speedKbps { return a.speedKbps > b.speedKbps }
            let la = a.latencyMs > 0 ? a.latencyMs : Int.max
            let lb = b.latencyMs > 0 ? b.latencyMs : Int.max
            return la < lb
        }
        let others = sorted.filter { !($0.siteKey == item.siteKey && $0.vodId == item.vodId) }
        let same = sorted.filter { $0.siteKey == item.siteKey && $0.vodId == item.vodId }
        let ordered = others + same
        let withSpeed = ordered.filter { $0.speedKbps > 0 || $0.latencyMs > 0 }
        let ranked = withSpeed.isEmpty ? ordered : withSpeed

        for (idx, cand) in ranked.enumerated() {
            let label = cand.siteName.isEmpty ? cand.siteKey : cand.siteName
            downloadMgr.setTaskStatusMessage(id: item.id, status: .downloading, errorMessage: "尝试换源 \(idx + 1)/\(ranked.count): \(label)")
            guard let candSite = httpSites.first(where: { $0.key == cand.siteKey }) ?? knownSitesByKey[cand.siteKey],
                  let detail = try? await repo.fetchVodDetail(site: candSite, vodId: cand.vodId) else {
                continue
            }
            for line in detail.playLines {
                let matchedEp: VodEpisode? = line.episodes.first(where: { normalizeEpKey($0.name) == targetKey }) ?? {
                    guard let n = targetNum else { return nil }
                    if let byNum = line.episodes.first(where: { Int($0.name.filter { $0.isNumber }) == n }) {
                        return byNum
                    }
                    let idxFallback = max(0, n - 1)
                    return idxFallback < line.episodes.count ? line.episodes[idxFallback] : nil
                }()
                guard let ep = matchedEp, !ep.url.isEmpty else { continue }
                let resolved = ep.url
                guard !resolved.isEmpty, !triedSet.contains(resolved) else { continue }
                if await probeDownloadableMediaUrl(resolved) {
                    triedSet.insert(resolved)
                    triedUrlsById[item.id] = triedSet
                    downloadMgr.replaceSourceAndRestart(
                        id: item.id,
                        newUrl: resolved,
                        siteKey: cand.siteKey,
                        siteApi: cand.siteApi,
                        vodId: cand.vodId
                    )
                    return
                }
                triedSet.insert(resolved)
                triedUrlsById[item.id] = triedSet
            }
        }
        downloadMgr.setTaskStatusMessage(id: item.id, status: .failed, errorMessage: "暂无有效下载源，请换个时间再试")
    }

    private func prepareCacheMoreData(folderName: String, folderItems: [BrowserDownloadItem]) async -> TvBoxCacheMoreData? {
        let cleanTitle = folderName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanTitle.isEmpty else { return nil }
        let httpSites = await repo.collectHttpDirectSites(currentSites: parsedConfig?.sites ?? [])
        for s in httpSites { knownSitesByKey[s.key] = s }
        guard !httpSites.isEmpty else { return nil }

        var chosenDetail: VodDetail? = nil
        var chosenEps: [VodEpisode] = []

        // 快速路径：优先直接使用已下载剧集保存的原站点 ID 秒开剧集列表
        if let meta = folderItems.first(where: { !$0.vodId.isEmpty && (!$0.siteKey.isEmpty || !$0.siteApi.isEmpty) }) {
            let directSite = httpSites.first(where: { !$0.effectiveApi.isEmpty && $0.effectiveApi == meta.siteApi })
                ?? httpSites.first(where: { !$0.key.isEmpty && $0.key == meta.siteKey })
                ?? knownSitesByKey[meta.siteKey]
            if let directSite,
               let d = try? await repo.fetchVodDetail(site: directSite, vodId: meta.vodId),
               let bestLine = d.playLines.max(by: { $0.episodes.count < $1.episodes.count }),
               !bestLine.episodes.isEmpty {
                chosenDetail = d
                chosenEps = bestLine.episodes
            }
        }

        // 若无原站点或已失效，仅并发搜索前 12 个直连站并取首个命中剧集立即弹窗（不做耗时测速）
        if chosenDetail == nil {
            let searched = await repo.searchSitesConcurrently(sites: Array(httpSites.prefix(12)), keyword: cleanTitle, threads: 32)
            let exact = searched.filter { $0.vodName.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(cleanTitle) == .orderedSame }
            let pool = exact.isEmpty ? searched.filter { $0.vodName.localizedCaseInsensitiveContains(cleanTitle) } : exact
            for cand in pool {
                guard let candSite = httpSites.first(where: { $0.key == cand.siteKey }) ?? knownSitesByKey[cand.siteKey],
                      let d = try? await repo.fetchVodDetail(site: candSite, vodId: cand.vodId) else { continue }
                if let bestLine = d.playLines.max(by: { $0.episodes.count < $1.episodes.count }), !bestLine.episodes.isEmpty {
                    chosenDetail = d
                    chosenEps = bestLine.episodes
                    break
                }
            }
        }

        guard let finalDetail = chosenDetail else { return nil }
        let allForShow = downloadMgr.items.filter {
            $0.status != .failed &&
                ($0.vodTitle.caseInsensitiveCompare(cleanTitle) == .orderedSame ||
                 $0.fileName.lowercased().hasPrefix("\(cleanTitle.lowercased())_"))
        }
        let cachedKeys = Set((folderItems + allForShow).map { item in
            let base = (item.fileName as NSString).deletingPathExtension
            let epRaw = item.episodeTitle.isEmpty
                ? (base.contains("_") ? String(base.split(separator: "_", maxSplits: 1).last ?? Substring(base)) : base)
                : item.episodeTitle
            return normalizeEpKey(epRaw)
        })
        return TvBoxCacheMoreData(
            folderName: cleanTitle,
            detail: finalDetail,
            episodes: chosenEps,
            rankedCandidates: [],
            sites: httpSites,
            cachedEpKeys: cachedKeys
        )
    }

    private func startCacheMoreDownload(data: TvBoxCacheMoreData, selectedEps: [VodEpisode], downloadDanmaku: Bool) async -> Int {
        let cleanVod = data.folderName.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
        let liveExistingKeys = Set(downloadMgr.items.filter {
            $0.status != .failed &&
                ($0.vodTitle.caseInsensitiveCompare(cleanVod) == .orderedSame ||
                 $0.vodTitle.caseInsensitiveCompare(data.folderName) == .orderedSame ||
                 $0.fileName.lowercased().hasPrefix("\(cleanVod.lowercased())_"))
        }.map { item in
            let base = (item.fileName as NSString).deletingPathExtension
            let epRaw = item.episodeTitle.isEmpty
                ? (base.contains("_") ? String(base.split(separator: "_", maxSplits: 1).last ?? Substring(base)) : base)
                : item.episodeTitle
            return normalizeEpKey(epRaw)
        })
        let filteredEps = selectedEps.filter { !liveExistingKeys.contains(normalizeEpKey($0.name)) }
        if filteredEps.count < selectedEps.count {
            let skipped = selectedEps.count - filteredEps.count
            await MainActor.run {
                alertMessage = filteredEps.isEmpty ? "所选剧集均已存在下载记录" : "已跳过 \(skipped) 集已存在下载记录的剧集"
            }
        }
        guard !filteredEps.isEmpty else { return 0 }

        // 立即为每一集创建可见下载记录（状态：正在搜索可用下载源...），用户无需等待
        let placeholderTasks: [(ep: VodEpisode, item: BrowserDownloadItem, fileName: String)] = filteredEps.map { ep in
            let cleanEp = ep.name.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
            let placeholderName = "\(cleanVod)_\(cleanEp).mp4"
            let created = downloadMgr.createPreparingTask(
                suggestedName: placeholderName,
                customSubPath: "Downloads/Videos/\(cleanVod)",
                threadCount: repo.downloadThreads,
                vodTitle: cleanVod,
                episodeTitle: cleanEp,
                statusMessage: "正在搜索可用下载源..."
            )
            return (ep, created, placeholderName)
        }

        // 后台执行全站搜索与测速排序
        let searched = await repo.searchSitesConcurrently(sites: data.sites, keyword: data.folderName, threads: 32)
        let exact = searched.filter { $0.vodName.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(data.folderName) == .orderedSame }
        let pool = exact.isEmpty ? searched.filter { $0.vodName.localizedCaseInsensitiveContains(data.folderName) } : exact
        let ranked: [VodItem]
        if !pool.isEmpty {
            for (_, t, _) in placeholderTasks {
                downloadMgr.setTaskStatusMessage(id: t.id, status: .downloading, errorMessage: "正在测速匹配下载源...")
            }
            let probed = await repo.probeSearchResultsMetrics(items: pool, sites: data.sites, keyword: data.folderName)
            let sorted = probed.sorted { a, b in
                if a.speedKbps != b.speedKbps { return a.speedKbps > b.speedKbps }
                let la = a.latencyMs > 0 ? a.latencyMs : Int.max
                let lb = b.latencyMs > 0 ? b.latencyMs : Int.max
                return la < lb
            }
            let withSpeed = sorted.filter { $0.speedKbps > 0 || $0.latencyMs > 0 }
            ranked = withSpeed.isEmpty ? sorted : withSpeed
        } else {
            ranked = data.rankedCandidates
        }
        var detailCache: [String: VodDetail] = [:]
        var enqueued = 0
        var dmTasks: [(Int, String, String)] = []

        for (ep, placeholderItem, fileName) in placeholderTasks {
            let epKey = normalizeEpKey(ep.name)
            let epNum = Int(ep.name.filter { $0.isNumber })
            var pickedUrl = ""
            var pickedCand: VodItem? = nil

            for cand in ranked {
                guard let candSite = data.sites.first(where: { $0.key == cand.siteKey }) ?? knownSitesByKey[cand.siteKey] else { continue }
                let cacheKey = "\(cand.siteKey)|\(cand.vodId)"
                let d: VodDetail?
                if let cached = detailCache[cacheKey] {
                    d = cached
                } else if let fetched = try? await repo.fetchVodDetail(site: candSite, vodId: cand.vodId) {
                    detailCache[cacheKey] = fetched
                    d = fetched
                } else {
                    d = nil
                }
                guard let detail = d else { continue }

                for line in detail.playLines {
                    let matched: VodEpisode? = line.episodes.first(where: { normalizeEpKey($0.name) == epKey }) ?? {
                        guard let n = epNum else { return nil }
                        if let byNum = line.episodes.first(where: { Int($0.name.filter { $0.isNumber }) == n }) { return byNum }
                        let idx = max(0, n - 1)
                        return idx < line.episodes.count ? line.episodes[idx] : nil
                    }()
                    let rawUrl = matched?.url.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                    guard rawUrl.hasPrefix("http://") || rawUrl.hasPrefix("https://") else { continue }
                    if await probeDownloadableMediaUrl(rawUrl) {
                        pickedUrl = rawUrl
                        pickedCand = cand
                        break
                    }
                }
                if !pickedUrl.isEmpty { break }
            }

            if pickedUrl.isEmpty {
                let fallbackRaw = ep.url.trimmingCharacters(in: .whitespacesAndNewlines)
                if fallbackRaw.hasPrefix("http://") || fallbackRaw.hasPrefix("https://") {
                    pickedUrl = fallbackRaw
                    pickedCand = ranked.first
                }
            }
            guard !pickedUrl.isEmpty else {
                downloadMgr.setTaskStatusMessage(id: placeholderItem.id, status: .failed, errorMessage: "暂无有效下载源，请换个时间再试")
                continue
            }

            downloadMgr.replaceSourceAndRestart(
                id: placeholderItem.id,
                newUrl: pickedUrl,
                siteKey: pickedCand?.siteKey ?? "",
                siteApi: pickedCand?.siteApi ?? "",
                vodId: pickedCand?.vodId ?? ""
            )
            if downloadDanmaku {
                dmTasks.append((enqueued, ep.name, fileName))
            }
            enqueued += 1
        }

        if !dmTasks.isEmpty {
            Task.detached(priority: .utility) {
                var savedAny = false
                for (pos, (idx, epName, fileName)) in dmTasks.enumerated() {
                    if pos > 0 { try? await Task.sleep(nanoseconds: 250_000_000) }
                    let (_, comments) = await danmakuMgr.autoFetchDanmaku(vodTitle: data.folderName, episodeName: epName, episodeIndex: idx)
                    if !comments.isEmpty {
                        await MainActor.run {
                            danmakuMgr.saveLocalDanmaku(for: fileName, comments: comments)
                        }
                        savedAny = true
                    }
                }
                if savedAny {
                    await MainActor.run { danmakuCacheVersion += 1 }
                }
            }
        }
        return enqueued
    }

    private func deleteDownloadedItem(_ dlItem: BrowserDownloadItem, deleteLocal: Bool) {
        if deleteLocal {
            danmakuMgr.deleteLocalDanmaku(for: dlItem.fileName)
        }
        downloadMgr.deleteItem(dlItem, deleteLocalFile: deleteLocal)
    }

    @ViewBuilder
    private var snifferOverlayView: some View {
        if let sniff = sniffingURL {
            TvBoxSnifferWebView(targetURL: sniff) { found in
                if sniffingURL == sniff {
                    sniffingURL = nil
                    loadStreamInPlayer(urlStr: found, seekSec: initialSeekSec)
                }
            }
            .frame(width: 1, height: 1)
            .opacity(0.01)
            .allowsHitTesting(false)
        }
    }

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        if selectedDetail != nil {
            ToolbarItem(placement: .navigationBarLeading) {
                Button {
                    selectedDetail = nil
                    resetPlayerState()
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 16, weight: .semibold))
                        Text(isShowingSearchResults ? "搜索结果" : "影视库")
                            .font(.system(size: 16))
                    }
                }
            }
        } else if isShowingSearchResults && homeTab == 0 {
            ToolbarItem(placement: .navigationBarLeading) {
                Button {
                    isShowingSearchResults = false
                    searchQuery = ""
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 16, weight: .semibold))
                        Text("影视库")
                            .font(.system(size: 16))
                    }
                }
            }
        }
        ToolbarItemGroup(placement: .navigationBarTrailing) {
            if selectedDetail != nil {
                Button {
                    selectedDetail = nil
                    resetPlayerState()
                } label: {
                    Image(systemName: "chevron.backward.circle")
                }
            } else if isShowingSearchResults {
                Button {
                    isShowingSearchResults = false
                } label: {
                    Image(systemName: "chevron.backward.circle")
                }
            } else {
                Button {
                    if let sub = repo.subscriptions.first(where: { $0.id == repo.activeSubscriptionId }) ?? repo.subscriptions.first {
                        loadSubscription(sub, subRepo: activeRepoEntry)
                    }
                } label: {
                    Image(systemName: "arrow.clockwise")
                }
            }
            Button {
                showDownloadsSheet = true
            } label: {
                Image(systemName: "arrow.down.circle")
            }
            Button { showHistorySheet = true } label: {
                Image(systemName: "clock.arrow.circlepath")
            }
            Button { showSettingsSheet = true } label: {
                Image(systemName: "slider.horizontal.3")
            }
        }
    }

    private func withLifecycle<Content: View>(_ content: Content) -> some View {
        content
        .task {
            let merged = await repo.syncMergedSitePoolInBackground(currentSites: parsedConfig?.sites ?? [], forceRefreshSubs: true)
            for st in merged {
                knownSitesByKey[st.key] = st
                knownSitesByApi[st.effectiveApi] = st
            }
        }
        .onChange(of: searchResultItems.count) { _ in
            guard showFullscreenSourcePicker, let curD = selectedDetail else { return }
            let cleanTitle = curD.item.vodName.trimmingCharacters(in: .whitespacesAndNewlines)
            let liveMatches = searchResultItems.filter {
                $0.vodName.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(cleanTitle) == .orderedSame && $0.siteKey != "__douban_hot__"
            }
            if !liveMatches.isEmpty {
                var seen = Set<String>()
                let combined = (fullscreenSourceCandidates + liveMatches).filter { seen.insert("\($0.siteKey)_\($0.vodId)").inserted }
                fullscreenSourceCandidates = sortSourceCandidatesBySpeed(combined)
            }
        }
        .onChange(of: repo.organizeState.finishedAt) { finished in
            guard finished != nil else { return }
            for st in repo.loadMergedSitePool() {
                knownSitesByKey[st.key] = st
                knownSitesByApi[st.effectiveApi] = st
            }
        }
            .onAppear(perform: handleOnAppear)
            .onDisappear(perform: handleOnDisappear)
            .onChange(of: scenePhase) { phase in
                if phase != .active {
                    stopLongPressSeek()
                    player.pause()
                    isPlaying = false
                }
            }
            .onChange(of: isFullscreen) { fs in
                handleFullscreenChange(fs)
            }
            .onReceive(progressTimer) { _ in
                handleProgressTick()
            }
    }

    private func handleOnAppear() {
        if let req = downloadMgr.pendingTvBoxPlayRequest {
            downloadMgr.pendingTvBoxPlayRequest = nil
            playDownloadedFolder(folderTitle: req.folderTitle, folderItems: req.items, clickedIndex: req.clickedIndex)
        }
        if parsedConfig == nil {
            let active = repo.subscriptions.first(where: { $0.id == repo.activeSubscriptionId }) ?? repo.subscriptions.first
            if let active {
                if let cached = repo.cachedConfig(for: active.id) {
                    if !cached.sites.isEmpty {
                        applyConfig(cached)
                    } else if !cached.repos.isEmpty {
                        parsedConfig = cached
                    }
                }
                loadSubscription(active)
            }
        }
    }

    private func handleOnDisappear() {
        stopLongPressSeek()
        player.pause()
        OrientationManager.shared.restoreDefault()
    }

    private func handleFullscreenChange(_ fs: Bool) {
        let wasPlaying = isPlaying || player.timeControlStatus == .playing
        if fs {
            OrientationManager.shared.apply(mask: .landscape, preferred: .landscapeRight)
        } else {
            stopLongPressSeek()
            fullscreenVideoScale = 1.0
            OrientationManager.shared.restoreDefault()
        }
        if wasPlaying {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.12) {
                if self.player.timeControlStatus != .playing {
                    self.player.playImmediately(atRate: self.playbackRate)
                }
            }
        }
    }

    private func seekPlayerWithLock(toSeconds targetSec: Double) {
        let clamped = durationSec > 0 ? min(max(0.0, targetSec), durationSec) : max(0.0, targetSec)
        currentTimeSec = clamped
        if durationSec > 0 {
            barSliderRatio = clamped / durationSec
        }
        pendingSeekToken &+= 1
        let token = pendingSeekToken
        pendingSeekTargetSec = clamped
        pendingSeekDeadline = Date().addingTimeInterval(5.0)
        let target = CMTime(seconds: clamped, preferredTimescale: 600)
        player.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero) { finished in
            DispatchQueue.main.async {
                guard pendingSeekToken == token else { return }
                if finished || Date() >= pendingSeekDeadline {
                    pendingSeekTargetSec = nil
                }
            }
        }
    }

    private func handleProgressTick() {
        guard selectedDetail != nil else { return }
        if !isBarSeeking && !isHorizontalDragging {
            let t = player.currentTime().seconds
            if let lockTarget = pendingSeekTargetSec {
                if t.isFinite && abs(t - lockTarget) <= 1.2 {
                    pendingSeekTargetSec = nil
                } else if Date() < pendingSeekDeadline {
                    currentTimeSec = lockTarget
                    if durationSec > 0 {
                        barSliderRatio = min(max(lockTarget / durationSec, 0), 1)
                    }
                } else {
                    pendingSeekTargetSec = nil
                }
            }
            if pendingSeekTargetSec == nil && t.isFinite && t >= 0 {
                currentTimeSec = t
                if t > 3.0, let detail = selectedDetail,
                   Date().timeIntervalSince(lastProgressSaveAt) >= 4.0,
                   let ep = detail.playLines[safe: currentLineIndex]?.episodes[safe: currentEpisodeIndex] {
                    lastProgressSaveAt = Date()
                    repo.saveEpisodeProgress(vodName: detail.item.vodName, episodeName: ep.name, episodeIndex: currentEpisodeIndex, positionSec: t)
                    repo.saveHistory(TvBoxWatchHistory(
                        siteKey: detail.item.siteKey, siteName: detail.item.siteName,
                        vodId: detail.item.vodId, vodName: detail.item.vodName, vodPic: detail.item.vodPic,
                        episodeName: ep.name, lineIndex: currentLineIndex, episodeIndex: currentEpisodeIndex,
                        positionSec: t, updatedAt: Date().timeIntervalSince1970
                    ))
                }
            }
            if let dur = player.currentItem?.duration.seconds, dur.isFinite, dur > 0 {
                durationSec = dur
                barSliderRatio = min(max(currentTimeSec / dur, 0), 1)
            }
        }
        if !userPaused && sniffingURL == nil && !resolvedStreamURL.isEmpty && longPressSeekMode == 0,
           let item = player.currentItem, item.status == .readyToPlay {
            let notEnded = durationSec <= 0 || currentTimeSec < durationSec - 1.5
            let bufferedAhead: Double = {
                for r in item.loadedTimeRanges {
                    let tr = r.timeRangeValue
                    let start = CMTimeGetSeconds(tr.start)
                    let end = start + CMTimeGetSeconds(tr.duration)
                    if currentTimeSec >= start - 0.5 && currentTimeSec <= end {
                        return max(0, end - currentTimeSec)
                    }
                }
                return 0
            }()
            if player.timeControlStatus != .playing && notEnded {
                if item.isPlaybackLikelyToKeepUp || bufferedAhead >= 2.5 {
                    player.playImmediately(atRate: playbackRate)
                } else if player.timeControlStatus == .paused {
                    if resolvedStreamURL.hasPrefix("file://") || resolvedStreamURL.hasPrefix("/") {
                        player.playImmediately(atRate: playbackRate)
                    } else {
                        player.play()
                    }
                }
            }
        }
        let isLocalAsset = resolvedStreamURL.hasPrefix("file://") || resolvedStreamURL.hasPrefix("/")
        let itemFailed = player.currentItem?.status == .failed
        if itemFailed && isLocalAsset && !isRetryingLocalPlayback, let detail = selectedDetail, detail.playLines.count > 1 {
            let resumeAt = currentTimeSec
            let epIdx = currentEpisodeIndex
            let targetLine = (1..<detail.playLines.count).first(where: { li in
                let epUrl = detail.playLines[li].episodes[safe: epIdx]?.url ?? ""
                return isDirectMediaURL(epUrl)
            }) ?? 1
            resolvedStreamURL = ""
            showCenterToast("本地文件异常，已自动切换在线播放")
            playEpisode(detail: detail, lineIdx: targetLine, epIdx: epIdx, seekSec: resumeAt)
            return
        }
        isPlaying = player.timeControlStatus == .playing
        isBuffering = !itemFailed && !userPaused && !showEpisodeDownloadSheet && longPressSeekMode == 0 && (
            player.timeControlStatus == .waitingToPlayAtSpecifiedRate ||
            (player.timeControlStatus != .playing && !resolvedStreamURL.isEmpty && sniffingURL == nil && !(isLocalAsset && player.currentItem?.status == .readyToPlay)) ||
            (!isLocalAsset && player.currentItem?.isPlaybackBufferEmpty == true && player.timeControlStatus != .playing)
        )
    }

    @ViewBuilder
    private var fullscreenCoverView: some View {
        if let detail = selectedDetail {
            ZStack {
                Color.black.ignoresSafeArea()
                playerBox(detail: detail, fullscreenMode: true)
                if showDownloadNoticeOverlay {
                    downloadNoticeOverlay
                }
            }
            .statusBarHidden(true)
            .sheet(isPresented: $showDanmakuSearchSheet) {
                TvBoxDanmakuSearchSheet(
                    initialKeyword: selectedDetail?.item.vodName ?? "",
                    danmakuMgr: danmakuMgr
                ) { label, comments in
                    danmakuLabel = label
                    danmakuComments = comments
                    if let cur = selectedDetail, cur.item.siteKey == "__local__", !comments.isEmpty,
                       let ep = cur.playLines[safe: currentLineIndex]?.episodes[safe: currentEpisodeIndex] {
                        let cleanVod = cur.item.vodName.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
                        let cleanEp = ep.name.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
                        let ext = URL(string: ep.url)?.pathExtension.lowercased() ?? "mp4"
                        danmakuMgr.saveLocalDanmaku(for: "\(cleanVod)_\(cleanEp).\(ext.isEmpty ? "mp4" : ext)", comments: comments)
                        danmakuCacheVersion += 1
                    }
                    showDanmakuSearchSheet = false
                }
            }
            .sheet(isPresented: $showDanmakuStyleSheet) {
                danmakuStyleSheet
            }
            .sheet(isPresented: $showEpisodeDownloadSheet) {
                episodeDownloadSheet(detail: detail)
            }
            .onChange(of: showEpisodeDownloadSheet) { isOpen in
                if isOpen {
                    player.pause()
                } else if !userPaused {
                    player.playImmediately(atRate: playbackRate)
                }
            }
        }
    }

    private func withSheets<Content: View>(_ content: Content) -> some View {
        content
            .fullScreenCover(isPresented: $isFullscreen) {
                fullscreenCoverView
            }
            .sheet(isPresented: $showHomeCloudDriveSheet) {
            TvBoxCloudDriveLoginSheet {}
        }
        .sheet(isPresented: $showSettingsSheet) {
                TvBoxSettingsSheet(
                    repo: repo,
                    danmakuMgr: danmakuMgr,
                    onSelectSub: { sub in
                        repo.selectSubscription(sub.id)
                        showSettingsSheet = false
                        loadSubscription(sub, preferFirstSite: true)
                    }
                )
                .presentationDetents([.medium, .large])
            }
            .sheet(isPresented: $showDownloadsSheet) {
                NavigationStack {
                    TvBoxDownloadedTabView(
                        items: videoDownloads,
                        danmakuMgr: danmakuMgr,
                        downloadMgr: downloadMgr,
                        danmakuVersion: danmakuCacheVersion,
                        onDanmakuSaved: { danmakuCacheVersion += 1 },
                        onPlayDownloaded: playDownloadedFolder,
                        onPauseDownload: { item in downloadMgr.pauseDownload(item) },
                        onSwitchDownloadSource: { item in Task { await autoSwitchDownloadSource(item, isManual: true) } },
                        onSearchCacheMore: { fName, fItems in await prepareCacheMoreData(folderName: fName, folderItems: fItems) },
                        onStartCacheMoreDownload: { cData, eps, dlDm in await startCacheMoreDownload(data: cData, selectedEps: eps, downloadDanmaku: dlDm) },
                        onResumeDownload: { item in downloadMgr.resumeDownload(item) },
                        onDeleteDownloaded: deleteDownloadedItem,
                        onOpenDownloader: {
                            showDownloadsSheet = false
                            onOpenDownloader?()
                        }
                    )
                    .navigationTitle(videoDownloads.isEmpty ? "下载管理" : "下载管理 (\(videoDownloads.count))")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .navigationBarTrailing) {
                            Button("关闭") { showDownloadsSheet = false }
                        }
                    }
                }
                .presentationDetents([.medium, .large])
            }
            .sheet(isPresented: $showHistorySheet) {
                historySheet
            }
            .onChange(of: showDanmakuSearchSheet || showDanmakuStyleSheet || showDownloadsSheet || showEpisodeDownloadSheet) { showing in
                if showing {
                    if selectedDetail != nil && !wasPlayingBeforeDanmakuSearch {
                        wasPlayingBeforeDanmakuSearch = !userPaused
                    }
                    if selectedDetail != nil {
                        userPaused = true
                        player.pause()
                    }
                } else if wasPlayingBeforeDanmakuSearch {
                    wasPlayingBeforeDanmakuSearch = false
                    if selectedDetail != nil {
                        userPaused = false
                        player.play()
                        player.rate = playbackRate
                    }
                }
            }
            .sheet(isPresented: Binding(
                get: { !isFullscreen && showDanmakuSearchSheet },
                set: { showDanmakuSearchSheet = $0 }
            )) {
                TvBoxDanmakuSearchSheet(
                    initialKeyword: selectedDetail?.item.vodName ?? "",
                    danmakuMgr: danmakuMgr
                ) { label, comments in
                    danmakuLabel = label
                    danmakuComments = comments
                    if let cur = selectedDetail, cur.item.siteKey == "__local__", !comments.isEmpty,
                       let ep = cur.playLines[safe: currentLineIndex]?.episodes[safe: currentEpisodeIndex] {
                        let cleanVod = cur.item.vodName.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
                        let cleanEp = ep.name.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
                        let ext = URL(string: ep.url)?.pathExtension.lowercased() ?? "mp4"
                        danmakuMgr.saveLocalDanmaku(for: "\(cleanVod)_\(cleanEp).\(ext.isEmpty ? "mp4" : ext)", comments: comments)
                        danmakuCacheVersion += 1
                    }
                    showDanmakuSearchSheet = false
                }
            }
            .sheet(isPresented: Binding(
                get: { !isFullscreen && showDanmakuStyleSheet },
                set: { showDanmakuStyleSheet = $0 }
            )) {
                danmakuStyleSheet
            }
            .sheet(isPresented: Binding(
                get: { !isFullscreen && showEpisodeDownloadSheet },
                set: { showEpisodeDownloadSheet = $0 }
            )) {
                if let detail = selectedDetail {
                    episodeDownloadSheet(detail: detail)
                }
            }
    }

    private func openEpisodeDownload() {
        if TvBoxDownloadNoticePrefs.shouldShow() {
            player.pause()
            showDownloadNoticeOverlay = true
        } else {
            showEpisodeDownloadSheet = true
        }
    }

    @ViewBuilder
    private var downloadNoticeOverlay: some View {
        ZStack {
            Color.black.opacity(0.55)
                .ignoresSafeArea()
                .onTapGesture {
                    showDownloadNoticeOverlay = false
                    showEpisodeDownloadSheet = true
                }
            VStack(spacing: 14) {
                HStack {
                    Spacer()
                    Button {
                        TvBoxDownloadNoticePrefs.dismissForever()
                        showDownloadNoticeOverlay = false
                        showEpisodeDownloadSheet = true
                    } label: {
                        Text("以后不再提示")
                            .font(.system(size: 12))
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                    }
                    .buttonStyle(.plain)
                }

                Text("离线下载提示")
                    .font(.system(size: 17, weight: .bold))
                    .foregroundColor(.primary)

                Text("因各站点可能存在限制，建议先下载 1 集并确认可以正常离线观看后，再下载更多剧集。\n\n若当前节点下载的剧集无法观看，请尝试更换其他节点进行下载。")
                    .font(.system(size: 14))
                    .foregroundColor(.secondary)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)

                Button {
                    showDownloadNoticeOverlay = false
                    showEpisodeDownloadSheet = true
                } label: {
                    Text("我已知晓")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(.white)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(Color.accentColor)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                }
                .buttonStyle(.plain)
                .padding(.top, 4)
            }
            .padding(18)
            .frame(maxWidth: 330)
            .background(Color(.systemBackground))
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .shadow(color: .black.opacity(0.25), radius: 16, y: 6)
            .padding(.horizontal, 24)
        }
    }

    private func withAlerts<Content: View>(_ content: Content) -> some View {
        content
            .overlay {
                if !isFullscreen && showDownloadNoticeOverlay {
                    downloadNoticeOverlay
                }
            }
            .alert("提示", isPresented: Binding(get: { alertMessage != nil }, set: { if !$0 { alertMessage = nil } })) {
                Button("确定", role: .cancel) {}
            } message: {
                Text(alertMessage ?? "")
            }
            .alert(browserFallbackItem?.vodName ?? "提示", isPresented: Binding(get: { browserFallbackItem != nil }, set: { if !$0 { browserFallbackItem = nil } })) {
                if let fb = browserFallbackItem, let onOpenBrowser {
                    Button("浏览器搜索观看") {
                        let q = "\(fb.vodName) 在线观看".addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? fb.vodName
                        browserFallbackItem = nil
                        onOpenBrowser("https://www.bing.com/search?q=\(q)")
                    }
                }
                Button("关闭", role: .cancel) { browserFallbackItem = nil }
            } message: {
                Text("当前配置中未匹配到可直连播放的 HTTP/CMS 片源，可在内置浏览器中搜索在线观看并自动嗅探视频。")
            }
    }

    // MARK: - Browse View (iPad Sidebar + Adaptive Grid)

    @ViewBuilder
    private func browseView(isIPadWide: Bool) -> some View {
        HStack(spacing: 0) {
            if isIPadWide {
                List {
                    if let repos = parsedConfig?.repos, !repos.isEmpty {
                        Section("多仓线路") {
                            ForEach(repos) { r in
                                Button {
                                    if let sub = repo.subscriptions.first(where: { $0.id == repo.activeSubscriptionId }) {
                                        loadSubscription(sub, subRepo: r, preferFirstSite: true)
                                    }
                                } label: {
                                    HStack {
                                        Text(r.name).lineLimit(1)
                                        Spacer()
                                        if activeRepoEntry?.url == r.url {
                                            Image(systemName: "checkmark").foregroundColor(.accentColor)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Section("影视站点") {
                        ForEach(parsedConfig?.sites ?? []) { site in
                            Button {
                                selectSite(site)
                            } label: {
                                HStack {
                                    Text(site.name)
                                        .font(.system(size: 13.5))
                                        .lineLimit(1)
                                        .foregroundColor(activeSite?.key == site.key ? .accentColor : .primary)
                                    Spacer()
                                    Text(site.isAnySupported ? "直连" : "插件")
                                        .font(.system(size: 10, weight: .medium))
                                        .foregroundColor(site.isAnySupported ? .accentColor : .secondary)
                                }
                            }
                        }
                    }

                }
                .listStyle(.sidebar)
                .frame(width: 240)
            }

            VStack(spacing: 8) {
                HStack(spacing: 8) {
                    let activeSub = repo.subscriptions.first(where: { $0.id == repo.activeSubscriptionId }) ?? repo.subscriptions.first
                    let reposList = parsedConfig?.repos ?? []
                    Menu {
                        if !reposList.isEmpty, let sub = activeSub {
                            Section("集成源切换") {
                                ForEach(reposList) { r in
                                    Button {
                                        loadSubscription(sub, subRepo: r, preferFirstSite: true)
                                    } label: {
                                        if activeRepoEntry?.url == r.url {
                                            Label(r.name, systemImage: "checkmark")
                                        } else {
                                            Text(r.name)
                                        }
                                    }
                                }
                            }
                        }
                        Section("订阅源") {
                            ForEach(repo.subscriptions) { s in
                                Button {
                                    repo.selectSubscription(s.id)
                                    activeRepoEntry = nil
                                    loadSubscription(s, preferFirstSite: true)
                                } label: {
                                    if s.id == repo.activeSubscriptionId {
                                        Label(s.name, systemImage: "checkmark")
                                    } else {
                                        Text(s.name)
                                    }
                                }
                            }
                        }
                    } label: {
                        HStack(spacing: 5) {
                            Image(systemName: "globe")
                                .font(.system(size: 12, weight: .semibold))
                            Text(activeRepoEntry?.name ?? activeSub?.name ?? "选择影视源")
                                .font(.system(size: 13, weight: .semibold))
                                .lineLimit(1)
                            Image(systemName: "chevron.down")
                                .font(.system(size: 10.5, weight: .semibold))
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Color.accentColor.opacity(0.12))
                        .foregroundColor(.accentColor)
                        .clipShape(Capsule())
                        .contentShape(Rectangle())
                    }
                    if isIPadWide && !categories.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(orderedCategories) { c in
                                    Button {
                                        selectCategory(c)
                                    } label: {
                                        Text(c.typeName)
                                            .font(.system(size: 12, weight: .medium))
                                            .lineLimit(1)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 5)
                                            .background(selectedCategoryId == c.typeId ? Color.accentColor.opacity(0.18) : Color(.secondarySystemBackground))
                                            .foregroundColor(selectedCategoryId == c.typeId ? .accentColor : .primary)
                                            .clipShape(Capsule())
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    } else {
                        Spacer()
                    }
                }
                .padding(.horizontal, 14)
                .padding(.top, 6)

                VStack(spacing: 6) {
                    HStack(spacing: 8) {
                        HStack(spacing: 6) {
                            Image(systemName: "magnifyingglass").foregroundColor(.secondary)
                            TextField("搜索片名、剧集或演员...", text: $searchQuery)
                                .focused($isSearchFocused)
                                .submitLabel(.search)
                                .onSubmit { performSearch() }
                                .onChange(of: isSearchFocused) { focused in
                                    if focused {
                                        if !tvSearchHistory.isEmpty {
                                            showTvSearchHistory = true
                                            tvHistoryExpanded = false
                                        }
                                    } else {
                                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.16) {
                                            if !isSearchFocused {
                                                showTvSearchHistory = false
                                            }
                                        }
                                    }
                                }
                                .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in
                                    if isSearchFocused && !tvSearchHistory.isEmpty {
                                        showTvSearchHistory = true
                                        tvHistoryExpanded = false
                                    }
                                }
                                .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in
                                    showTvSearchHistory = false
                                    tvHistoryExpanded = false
                                    isSearchFocused = false
                                }
                            if !searchQuery.isEmpty {
                                Button { searchQuery = "" } label: {
                                    Image(systemName: "xmark.circle.fill").foregroundColor(.secondary)
                                }
                            }
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 8)
                        .background(Color(.secondarySystemBackground))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .onTapGesture {
                            isSearchFocused = true
                            if !tvSearchHistory.isEmpty {
                                showTvSearchHistory = true
                            }
                        }

                        Button("搜索") { performSearch() }
                            .buttonStyle(.borderedProminent)
                            .disabled(searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                    if showTvSearchHistory && !tvSearchHistory.isEmpty {
                        ScrollView {
                            LazyVStack(spacing: 0) {
                                ForEach(Array(tvSearchHistory.enumerated()), id: \.element) { idx, hist in
                                    HStack(spacing: 8) {
                                        Button {
                                            searchQuery = hist
                                            performSearch()
                                        } label: {
                                            HStack(spacing: 8) {
                                                Image(systemName: "clock.arrow.circlepath")
                                                    .font(.system(size: 12))
                                                    .foregroundColor(.secondary)
                                                Text(hist)
                                                    .font(.system(size: 13))
                                                    .foregroundColor(.primary)
                                                    .lineLimit(1)
                                                Spacer()
                                            }
                                            .contentShape(Rectangle())
                                        }
                                        .buttonStyle(.plain)
                                        Button {
                                            tvSearchHistory = repo.removeSearchHistory(hist)
                                            if tvSearchHistory.isEmpty { showTvSearchHistory = false }
                                        } label: {
                                            Image(systemName: "xmark")
                                                .font(.system(size: 11.5))
                                                .foregroundColor(.secondary)
                                                .frame(width: 24, height: 24)
                                        }
                                        .buttonStyle(.plain)
                                    }
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    if idx < tvSearchHistory.count - 1 {
                                        Divider()
                                    }
                                }
                            }
                        }
                        .frame(height: min(CGFloat(tvSearchHistory.count) * 38.0, 5.0 * 38.0))
                        .background(Color(.secondarySystemBackground))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
                .padding(.horizontal, 14)
                .padding(.top, 8)

                if !isIPadWide {
                    let sites = parsedConfig?.sites ?? []
                    if !sites.isEmpty || !categories.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                if !sites.isEmpty {
                                    Menu {
                                        ForEach(sites) { s in
                                            Button {
                                                selectSite(s)
                                            } label: {
                                                if activeSite?.key == s.key {
                                                    Label(s.isHttpDirectSupported ? s.name : "\(s.name) · 插件", systemImage: "checkmark")
                                                } else {
                                                    Text(s.isHttpDirectSupported ? s.name : "\(s.name) · 插件")
                                                }
                                            }
                                        }
                                    } label: {
                                        HStack(spacing: 3) {
                                            Text(activeSite?.name ?? "选择站点")
                                                .font(.system(size: 12, weight: .semibold))
                                                .lineLimit(1)
                                            Image(systemName: "chevron.down")
                                                .font(.system(size: 9.5, weight: .semibold))
                                        }
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 5)
                                        .background(Color.accentColor)
                                        .foregroundColor(.white)
                                        .clipShape(Capsule())
                                    }
                                }
                                ForEach(orderedCategories) { c in
                                    Button {
                                        selectCategory(c)
                                    } label: {
                                        Text(c.typeName)
                                            .font(.system(size: 12, weight: .medium))
                                            .lineLimit(1)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 5)
                                            .background(selectedCategoryId == c.typeId ? Color.accentColor.opacity(0.18) : Color(.secondarySystemBackground))
                                            .foregroundColor(selectedCategoryId == c.typeId ? .accentColor : .primary)
                                            .clipShape(Capsule())
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(.horizontal, 14)
                        }
                    }
                }

                if isLoadingConfig || isLoadingVod || isLoadingDetail {
                    HStack(spacing: 8) {
                        ProgressView()
                        Text(isLoadingConfig ? "正在拉取影视源配置..." : (isLoadingDetail ? "正在获取详情..." : "正在加载片源..."))
                            .font(.system(size: 13))
                            .foregroundColor(.secondary)
                    }
                    .padding(.vertical, 4)
                }

                let hasAnyData = !(parsedConfig?.sites.isEmpty ?? true) || !vodItems.isEmpty
                if !hasAnyData, let err = configError {
                    Text("配置加载提示：\(err)")
                        .font(.system(size: 12))
                        .foregroundColor(.red)
                        .padding(.horizontal, 14)
                }

                if let msg = vodMessage {
                    Text(msg)
                        .font(.system(size: 12))
                        .foregroundColor(.secondary)
                        .padding(.horizontal, 14)
                }

                ScrollView {
                    let cols = isIPadWide
                        ? [GridItem(.adaptive(minimum: 132, maximum: 176), spacing: 12)]
                        : Array(repeating: GridItem(.flexible(), spacing: 10), count: 3)
                    LazyVGrid(columns: cols, alignment: .center, spacing: 14) {
                        ForEach(Array(vodItems.enumerated()), id: \.offset) { _, item in
                            Button {
                                openVodItem(item)
                            } label: {
                                VStack(alignment: .leading, spacing: 6) {
                                    ZStack(alignment: .bottomTrailing) {
                                        Color(.secondarySystemBackground)
                                            .aspectRatio(0.72, contentMode: .fit)
                                            .overlay(
                                                TvBoxPosterImageView(urlString: item.vodPic, title: item.vodName)
                                            )
                                            .clipped()
                                            .overlay(alignment: .topTrailing) {
                                                if !item.resolutionLabel.isEmpty {
                                                    Text(item.resolutionLabel)
                                                        .font(.system(size: 9, weight: .bold))
                                                        .foregroundColor(.white)
                                                        .padding(.horizontal, 5)
                                                        .padding(.vertical, 2)
                                                        .background(
                                                            (item.resolutionLabel == "4K" || item.resolutionLabel == "1080P")
                                                                ? Color.blue.opacity(0.82)
                                                                : Color.black.opacity(0.68)
                                                        )
                                                        .clipShape(RoundedRectangle(cornerRadius: 5))
                                                        .padding(5)
                                                        .lineLimit(1)
                                                }
                                            }
                                            .clipShape(RoundedRectangle(cornerRadius: 10))

                                        if !item.vodRemarks.isEmpty {
                                            Text(item.vodRemarks)
                                                .font(.system(size: 10, weight: .medium))
                                                .foregroundColor(.white)
                                                .lineLimit(1)
                                                .padding(.horizontal, 6)
                                                .padding(.vertical, 2)
                                                .background(Color.black.opacity(0.68))
                                                .clipShape(RoundedRectangle(cornerRadius: 6))
                                                .padding(4)
                                        }
                                    }
                                    Text(item.vodName)
                                        .font(.system(size: 12.5, weight: .medium))
                                        .foregroundColor(.primary)
                                        .lineLimit(1)
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(14)
                }
                .scrollDismissesKeyboard(.immediately)
                .simultaneousGesture(
                    DragGesture(minimumDistance: 6).onChanged { _ in
                        if showTvSearchHistory || isSearchFocused {
                            showTvSearchHistory = false
                            tvHistoryExpanded = false
                            isSearchFocused = false
                        }
                    }
                )
            }
        }
    }

    private func chipRow(items: [(String, String, Bool)], onTap: @escaping (String) -> Void) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(items, id: \.0) { id, title, selected in
                    Button {
                        onTap(id)
                    } label: {
                        Text(title)
                            .font(.system(size: 12.5, weight: selected ? .semibold : .regular))
                            .lineLimit(1)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(selected ? Color.accentColor : Color(.secondarySystemBackground))
                            .foregroundColor(selected ? .white : .primary)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 14)
        }
    }

    // MARK: - Detail & Player View (iPad Split-Screen)

    @ViewBuilder
    private func inlineSourcePickerPanel(detail: VodDetail) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("切换片源 (\(fullscreenSourceCandidates.count))")
                    .font(.system(size: 13.5, weight: .semibold))
                    .foregroundColor(.white)
                    .lineLimit(1)
                Spacer()
                if isLoadingFullscreenSources {
                    ProgressView()
                        .tint(.white)
                        .scaleEffect(0.75)
                } else {
                    Button {
                        Task { await refreshFullscreenSourcePicker(detail: detail) }
                    } label: {
                        Image(systemName: "arrow.clockwise")
                            .font(.system(size: 13.5, weight: .semibold))
                            .foregroundColor(.white.opacity(0.85))
                    }
                }
                Button {
                    showFullscreenSourcePicker = false
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.system(size: 16))
                        .foregroundColor(.white.opacity(0.8))
                }
            }
            if fullscreenSourceCandidates.isEmpty {
                Text(isLoadingFullscreenSources ? "正在搜索并测速可用片源..." : "暂无其他可用片源")
                    .font(.system(size: 12))
                    .foregroundColor(.white.opacity(0.78))
                    .frame(maxWidth: .infinity, minHeight: 80, alignment: .center)
            } else {
                ScrollView {
                    LazyVStack(spacing: 4) {
                        ForEach(Array(fullscreenSourceCandidates.enumerated()), id: \.offset) { _, cand in
                            let isCurrent = cand.siteKey == detail.item.siteKey && cand.vodId == detail.item.vodId
                            Button {
                                showFullscreenSourcePicker = false
                                switchToSourceCandidate(cand, currentEp: currentEpisodeIndex, keepSec: currentTimeSec)
                            } label: {
                                HStack(spacing: 6) {
                                    HStack(spacing: 4) {
                                        Text(cand.siteName.isEmpty ? cand.siteKey : cand.siteName)
                                            .font(.system(size: 12, weight: isCurrent ? .bold : .medium))
                                            .foregroundColor(isCurrent ? Color(red: 0.45, green: 0.82, blue: 1.0) : .white)
                                            .lineLimit(1)
                                        if isCurrent {
                                            Text("当前")
                                                .font(.system(size: 9.5, weight: .semibold))
                                                .foregroundColor(.white)
                                                .padding(.horizontal, 4)
                                                .padding(.vertical, 1)
                                                .background(Color.accentColor.opacity(0.85))
                                                .clipShape(RoundedRectangle(cornerRadius: 4))
                                        }
                                    }
                                    Spacer(minLength: 4)
                                    let epInfoText = cand.episodeCount > 0 ? "共\(cand.episodeCount)集" : cand.vodRemarks
                                    if !epInfoText.isEmpty {
                                        Text(epInfoText)
                                            .font(.system(size: 10.5))
                                            .foregroundColor(.white.opacity(0.78))
                                            .lineLimit(1)
                                    }
                                    Spacer(minLength: 4)
                                    HStack(spacing: 5) {
                                        if !cand.resolutionLabel.isEmpty {
                                            Text(cand.resolutionLabel)
                                                .font(.system(size: 9.5, weight: .bold))
                                                .foregroundColor(.white)
                                                .padding(.horizontal, 4)
                                                .padding(.vertical, 1)
                                                .background(Color.blue.opacity(0.75))
                                                .clipShape(RoundedRectangle(cornerRadius: 4))
                                                .lineLimit(1)
                                        }
                                        if cand.speedKbps > 0 {
                                            let spdStr = cand.speedKbps >= 1024
                                                ? String(format: "%.1fMB/s", cand.speedKbps / 1024.0)
                                                : "\(Int(cand.speedKbps))KB/s"
                                            Text(spdStr)
                                                .font(.system(size: 10, weight: .medium))
                                                .foregroundColor(cand.speedKbps >= 1024 ? .green : (cand.speedKbps >= 300 ? .orange : .white.opacity(0.8)))
                                                .lineLimit(1)
                                        }
                                        if cand.latencyMs > 0 {
                                            let latStr = cand.latencyMs >= 1000
                                                ? String(format: "%.1fs", Double(cand.latencyMs) / 1000.0)
                                                : "\(cand.latencyMs)ms"
                                            Text(latStr)
                                                .font(.system(size: 10, weight: .medium))
                                                .foregroundColor(cand.latencyMs < 600 ? .green : (cand.latencyMs < 1500 ? .orange : .white.opacity(0.75)))
                                                .lineLimit(1)
                                        }
                                    }
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 8)
                                .background(isCurrent ? Color.white.opacity(0.18) : Color.white.opacity(0.08))
                                .clipShape(RoundedRectangle(cornerRadius: 8))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                .frame(maxHeight: 240)
                .refreshable {
                    await refreshFullscreenSourcePicker(detail: detail)
                }
            }
        }
        .padding(12)
        .background(Color(red: 0.22, green: 0.23, blue: 0.26).opacity(0.84))
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
    }

    @ViewBuilder
    private func detailAndPlayerView(detail: VodDetail, isIPadWide: Bool) -> some View {
        if isIPadWide {
            HStack(alignment: .top, spacing: 16) {
                VStack(alignment: .leading, spacing: 12) {
                    playerBox(detail: detail, fullscreenMode: false)
                        .aspectRatio(16/9, contentMode: .fit)
                        .clipped()
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                    ScrollView {
                        VStack(alignment: .leading, spacing: 12) {
                            if showFullscreenSourcePicker {
                                inlineSourcePickerPanel(detail: detail)
                            }
                            vodMetaCard(detail: detail)
                        }
                    }
                }
                .padding(16)
                .frame(maxWidth: .infinity)

                ScrollView {
                    episodePane(detail: detail)
                        .padding(.vertical, 16)
                        .padding(.trailing, 16)
                }
                .frame(width: 360)
            }
        } else {
            VStack(spacing: 0) {
                playerBox(detail: detail, fullscreenMode: false)
                    .aspectRatio(16/9, contentMode: .fit)
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        if showFullscreenSourcePicker {
                            inlineSourcePickerPanel(detail: detail)
                                .padding(.horizontal, 14)
                        }
                        VStack(alignment: .leading, spacing: 12) {
                            vodMetaCard(detail: detail)
                            episodePane(detail: detail)
                        }
                        .padding(.horizontal, 14)
                        .padding(.bottom, 20)
                    }
                    .padding(.top, 12)
                }
            }
        }
    }

    private var videoDownloads: [BrowserDownloadItem] {
        let exts: Set<String> = ["mp4", "mkv", "ts", "mov", "m4v", "avi", "flv", "webm", "wmv", "3gp", "mpg", "mpeg", "m3u8"]
        return downloadMgr.items.filter { item in
            let ext = (item.fileName as NSString).pathExtension.lowercased()
            return item.mimeType.lowercased().hasPrefix("video/") || exts.contains(ext)
        }
    }

    @ViewBuilder
    private func playerBox(detail: VodDetail, fullscreenMode: Bool) -> some View {
        let epName = detail.playLines[safe: currentLineIndex]?.episodes[safe: currentEpisodeIndex]?.name ?? ""
        ZStack {
            Color.black
                .ignoresSafeArea(edges: fullscreenMode ? .all : [])
            TvBoxAVPlayerSurface(player: player, videoGravity: fillZoomMode ? .resizeAspectFill : .resizeAspect)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .scaleEffect(fullscreenMode ? fullscreenVideoScale : 1.0)
                .clipped()
                .ignoresSafeArea(edges: fullscreenMode ? .all : [])

            if danmakuMgr.settings.enabled && !danmakuComments.isEmpty {
                TvBoxDanmakuCanvasView(
                    comments: danmakuComments,
                    currentTimeSec: currentTimeSec,
                    settings: danmakuMgr.settings,
                    isPlaying: isPlaying && !isBuffering,
                    playbackRate: longPressSeekMode > 0 ? 3.0 : (longPressSeekMode < 0 ? -3.0 : playbackRate)
                )
                .allowsHitTesting(false)
            }

            TvBoxPlayerGestureOverlay(
                onSingleTap: {
                    withAnimation(.easeInOut(duration: 0.18)) {
                        showPlayerControls.toggle()
                    }
                },
                onDoubleTapZone: { zone in
                    if zone == 0 {
                        if player.timeControlStatus == .playing {
                            userPaused = true
                            player.pause()
                            isPlaying = false
                            showCenterToast("已暂停")
                        } else {
                            userPaused = false
                            player.playImmediately(atRate: playbackRate)
                            isPlaying = true
                            showCenterToast("继续播放")
                        }
                    } else {
                        let cur = player.currentTime().seconds.isFinite ? player.currentTime().seconds : currentTimeSec
                        let maxDur = durationSec > 0 ? durationSec : (cur + 10.0)
                        let target = min(max(0.0, cur + Double(zone * 10)), maxDur)
                        seekPlayerWithLock(toSeconds: target)
                        seekOverlayAccumSec = (seekOverlaySide == zone) ? (seekOverlayAccumSec + 10) : 10
                        seekOverlaySide = zone
                        seekOverlayDismissWork?.cancel()
                        let work = DispatchWorkItem {
                            withAnimation(.easeOut(duration: 0.18)) {
                                seekOverlaySide = 0
                                seekOverlayAccumSec = 0
                            }
                        }
                        seekOverlayDismissWork = work
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.9, execute: work)
                    }
                },
                onLongPressBegin: { isRight in
                    startLongPressSeek(side: isRight ? 1 : -1)
                },
                onLongPressEnd: {
                    stopLongPressSeek()
                },
                onHorizontalDragChanged: { ratioDelta in
                    if !isHorizontalDragging {
                        isHorizontalDragging = true
                        let cur = player.currentTime().seconds.isFinite ? player.currentTime().seconds : currentTimeSec
                        dragSeekStartSec = cur
                    }
                    let span = durationSec > 0 ? durationSec : 120.0
                    let maxDur = durationSec > 0 ? durationSec : (dragSeekStartSec + 120.0)
                    let target = min(max(0.0, dragSeekStartSec + Double(ratioDelta) * span * 0.65), maxDur)
                    dragSeekTargetSec = target
                    currentTimeSec = target
                    if durationSec > 0 { barSliderRatio = target / durationSec }
                },
                onHorizontalDragEnded: {
                    if isHorizontalDragging {
                        seekPlayerWithLock(toSeconds: dragSeekTargetSec)
                        isHorizontalDragging = false
                    }
                },
                onVerticalDragChanged: { isLeft, ratioDelta in
                    if !isVerticalDragging {
                        isVerticalDragging = true
                        dragStartBrightness = UIScreen.main.brightness
                        dragStartVolume = TvBoxSystemVolumeHelper.shared.currentVolume()
                    }
                    if isLeft {
                        let newBri = min(max(0.02, dragStartBrightness + ratioDelta), 1.0)
                        UIScreen.main.brightness = newBri
                        showCenterToast("亮度 \(Int((newBri * 100).rounded()))%")
                    } else {
                        let newVol = min(max(0.0, dragStartVolume + Float(ratioDelta)), 1.0)
                        TvBoxSystemVolumeHelper.shared.setVolume(newVol)
                        showCenterToast("音量 \(Int((newVol * 100).rounded()))%")
                    }
                },
                onVerticalDragEnded: {
                    isVerticalDragging = false
                },
                onPinchChanged: fullscreenMode ? { delta in
                    let next = min(max(0.5, fullscreenVideoScale * delta), 3.0)
                    fullscreenVideoScale = next
                    showCenterToast("画面 \(Int((next * 100.0).rounded()))%")
                } : nil,
                onPinchEnded: fullscreenMode ? {
                    if fullscreenVideoScale >= 0.96 && fullscreenVideoScale <= 1.04 {
                        fullscreenVideoScale = 1.0
                    }
                } : nil
            )

            if sniffingURL != nil || resolvedStreamURL.isEmpty {
                VStack(spacing: 8) {
                    ProgressView().tint(.white)
                    Text("正在解析播放地址...").font(.system(size: 12)).foregroundColor(.white)
                }
                .allowsHitTesting(false)
            }

            if longPressSeekMode != 0 {
                VStack {
                    HStack(spacing: 6) {
                        Image(systemName: longPressSeekMode < 0 ? "backward.fill" : "forward.fill")
                            .font(.system(size: 13, weight: .bold))
                        Text(longPressSeekMode < 0 ? "3x 快退中" : "3x 快进中")
                            .font(.system(size: 13, weight: .semibold))
                    }
                    .foregroundColor(.white)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 6)
                    .background(Color.black.opacity(0.72))
                    .clipShape(Capsule())
                    .padding(.top, fullscreenMode ? 44 : 14)
                    Spacer()
                }
                .allowsHitTesting(false)
            }

            if isHorizontalDragging {
                Text("\(formatSec(dragSeekTargetSec)) / \(formatSec(durationSec))")
                    .font(.system(size: 15, weight: .semibold, design: .monospaced))
                    .foregroundColor(.white)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .background(Color.black.opacity(0.74))
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                    .allowsHitTesting(false)
            } else if let toast = centerToastText {
                Text(toast)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 7)
                    .background(Color.black.opacity(0.7))
                    .clipShape(Capsule())
                    .allowsHitTesting(false)
            }

            if seekOverlaySide != 0 {
                HStack {
                    if seekOverlaySide > 0 { Spacer() }
                    Text(seekOverlaySide < 0 ? "<< \(seekOverlayAccumSec)秒" : "\(seekOverlayAccumSec)秒 >>")
                        .font(.system(size: fullscreenMode ? 15 : 12, weight: .semibold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Color.black.opacity(0.68))
                        .clipShape(Capsule())
                        .padding(.horizontal, fullscreenMode ? 44 : 16)
                    if seekOverlaySide < 0 { Spacer() }
                }
                .allowsHitTesting(false)
            }

            if fullscreenMode && showFullscreenEpisodePicker {
                let fsEps = detail.playLines[safe: currentLineIndex]?.episodes ?? []
                Color.black.opacity(0.22)
                    .ignoresSafeArea()
                    .onTapGesture { showFullscreenEpisodePicker = false }
                HStack {
                    Spacer()
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("选集（共 \(fsEps.count) 集）")
                                .font(.system(size: 13.5, weight: .semibold))
                                .foregroundColor(.white)
                                .lineLimit(1)
                            Spacer()
                            Button {
                                showFullscreenEpisodePicker = false
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.system(size: 16))
                                    .foregroundColor(.white.opacity(0.8))
                            }
                        }
                        ScrollView {
                            TvBoxCollapsibleEpisodeGrid(
                                episodes: fsEps,
                                currentEpisodeIndex: currentEpisodeIndex,
                                darkOverlay: true,
                                onSelectEpisode: { idx in
                                    showFullscreenEpisodePicker = false
                                    playEpisode(detail: detail, lineIdx: currentLineIndex, epIdx: idx, seekSec: 0)
                                }
                            )
                        }
                    }
                    .padding(12)
                    .frame(width: 320)
                    .frame(maxHeight: .infinity)
                    .background(Color(red: 0.22, green: 0.23, blue: 0.25).opacity(0.88))
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .padding(.trailing, 16)
                    .padding(.vertical, 16)
                }
            }

            if fullscreenMode && showFullscreenSourcePicker {
                Color.black.opacity(0.22)
                    .ignoresSafeArea()
                    .onTapGesture { showFullscreenSourcePicker = false }
                HStack {
                    Spacer()
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("切换片源 (\(fullscreenSourceCandidates.count))")
                                .font(.system(size: 13.5, weight: .semibold))
                                .foregroundColor(.white)
                                .lineLimit(1)
                            Spacer()
                            if isLoadingFullscreenSources {
                                ProgressView()
                                    .tint(.white)
                                    .scaleEffect(0.75)
                            } else {
                                Button {
                                    Task { await refreshFullscreenSourcePicker(detail: detail) }
                                } label: {
                                    Image(systemName: "arrow.clockwise")
                                        .font(.system(size: 13.5, weight: .semibold))
                                        .foregroundColor(.white.opacity(0.85))
                                }
                            }
                            Button {
                                showFullscreenSourcePicker = false
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.system(size: 16))
                                    .foregroundColor(.white.opacity(0.8))
                            }
                        }
                        if fullscreenSourceCandidates.isEmpty {
                            Spacer()
                            Text(isLoadingFullscreenSources ? "正在搜索并测速可用片源..." : "暂无其他可用片源")
                                .font(.system(size: 12))
                                .foregroundColor(.white.opacity(0.78))
                                .frame(maxWidth: .infinity, alignment: .center)
                            Spacer()
                        } else {
                            ScrollView {
                                LazyVStack(spacing: 4) {
                                    ForEach(Array(fullscreenSourceCandidates.enumerated()), id: \.offset) { _, cand in
                                        let isCurrent = cand.siteKey == detail.item.siteKey && cand.vodId == detail.item.vodId
                                        Button {
                                            showFullscreenSourcePicker = false
                                            switchToSourceCandidate(cand, currentEp: currentEpisodeIndex, keepSec: currentTimeSec)
                                        } label: {
                                            HStack(spacing: 6) {
                                                HStack(spacing: 4) {
                                                    Text(cand.siteName.isEmpty ? cand.siteKey : cand.siteName)
                                                        .font(.system(size: 12, weight: isCurrent ? .bold : .medium))
                                                        .foregroundColor(isCurrent ? Color(red: 0.45, green: 0.82, blue: 1.0) : .white)
                                                        .lineLimit(1)
                                                    if isCurrent {
                                                        Text("当前")
                                                            .font(.system(size: 9.5, weight: .semibold))
                                                            .foregroundColor(.white)
                                                            .padding(.horizontal, 4)
                                                            .padding(.vertical, 1)
                                                            .background(Color.accentColor.opacity(0.85))
                                                            .clipShape(RoundedRectangle(cornerRadius: 4))
                                                    }
                                                }
                                                Spacer(minLength: 4)
                                                let epInfoText = cand.episodeCount > 0 ? "共\(cand.episodeCount)集" : cand.vodRemarks
                                                if !epInfoText.isEmpty {
                                                    Text(epInfoText)
                                                        .font(.system(size: 10.5))
                                                        .foregroundColor(.white.opacity(0.78))
                                                        .lineLimit(1)
                                                }
                                                Spacer(minLength: 4)
                                                HStack(spacing: 5) {
                                                    if !cand.resolutionLabel.isEmpty {
                                                        Text(cand.resolutionLabel)
                                                            .font(.system(size: 9.5, weight: .bold))
                                                            .foregroundColor(.white)
                                                            .padding(.horizontal, 4)
                                                            .padding(.vertical, 1)
                                                            .background(Color.blue.opacity(0.75))
                                                            .clipShape(RoundedRectangle(cornerRadius: 4))
                                                            .lineLimit(1)
                                                    }
                                                    if cand.speedKbps > 0 {
                                                        let spdStr = cand.speedKbps >= 1024
                                                            ? String(format: "%.1fMB/s", cand.speedKbps / 1024.0)
                                                            : "\(Int(cand.speedKbps))KB/s"
                                                        Text(spdStr)
                                                            .font(.system(size: 10, weight: .medium))
                                                            .foregroundColor(cand.speedKbps >= 1024 ? .green : (cand.speedKbps >= 300 ? .orange : .white.opacity(0.8)))
                                                            .lineLimit(1)
                                                    }
                                                    if cand.latencyMs > 0 {
                                                        let latStr = cand.latencyMs >= 1000
                                                            ? String(format: "%.1fs", Double(cand.latencyMs) / 1000.0)
                                                            : "\(cand.latencyMs)ms"
                                                        Text(latStr)
                                                            .font(.system(size: 10, weight: .medium))
                                                            .foregroundColor(cand.latencyMs < 600 ? .green : (cand.latencyMs < 1500 ? .orange : .white.opacity(0.75)))
                                                            .lineLimit(1)
                                                    }
                                                }
                                            }
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 8)
                                            .background(isCurrent ? Color.white.opacity(0.18) : Color.white.opacity(0.08))
                                            .clipShape(RoundedRectangle(cornerRadius: 8))
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                            .refreshable {
                                await refreshFullscreenSourcePicker(detail: detail)
                            }
                        }
                    }
                    .padding(12)
                    .frame(width: 330)
                    .frame(maxHeight: .infinity)
                    .background(Color(red: 0.22, green: 0.23, blue: 0.26).opacity(0.76))
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .padding(.vertical, 12)
                    .padding(.trailing, 14)
                }
                .zIndex(5)
            }

            if showPlayerControls {
                ZStack {
                    if sniffingURL == nil && !resolvedStreamURL.isEmpty && !isHorizontalDragging && centerToastText == nil {
                        Button {
                            if player.timeControlStatus == .playing {
                                userPaused = true
                                player.pause()
                                isPlaying = false
                            } else {
                                userPaused = false
                                player.playImmediately(atRate: playbackRate)
                                isPlaying = true
                            }
                        } label: {
                            Group {
                                if isBuffering && !userPaused && !isPlaying {
                                    TimelineView(.animation(minimumInterval: 1.0 / 60.0, paused: false)) { tl in
                                        let deg = (tl.date.timeIntervalSinceReferenceDate * 420.0).truncatingRemainder(dividingBy: 360.0)
                                        Circle()
                                            .trim(from: 0.14, to: 0.90)
                                            .stroke(Color.white, style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
                                            .frame(width: fullscreenMode ? 24 : 18, height: fullscreenMode ? 24 : 18)
                                            .rotationEffect(.degrees(deg))
                                    }
                                } else {
                                    Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                                        .font(.system(size: fullscreenMode ? 26 : 18))
                                        .foregroundColor(.white)
                                }
                            }
                            .frame(width: fullscreenMode ? 54 : 40, height: fullscreenMode ? 54 : 40)
                            .background(Color.black.opacity(0.5))
                            .clipShape(Circle())
                        }
                        .buttonStyle(.plain)
                    }
                VStack {
                    HStack(spacing: 6) {
                        if fullscreenMode {
                            Button {
                                isFullscreen = false
                            } label: {
                                Image(systemName: "chevron.left")
                                    .font(.system(size: 16, weight: .bold))
                                    .foregroundColor(.white)
                                    .frame(width: 28, height: 28)
                            }
                        }
                        Text("\(detail.item.vodName) · \(epName)")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundColor(.white)
                            .lineLimit(1)
                        Spacer()
                        Button {
                            showDanmakuSearchSheet = true
                        } label: {
                            Text(isLoadingDanmaku ? "匹配中..." : (danmakuComments.isEmpty ? "搜弹幕" : "搜弹幕(\(danmakuComments.count))"))
                                .font(.system(size: 11.5, weight: .medium))
                                .foregroundColor(.white)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(Color.white.opacity(0.18))
                                .clipShape(Capsule())
                        }
                        Button {
                            var s = danmakuMgr.settings
                            s.enabled.toggle()
                            danmakuMgr.saveSettings(s)
                        } label: {
                            Image(systemName: "captions.bubble.fill")
                                .foregroundColor(danmakuMgr.settings.enabled ? .cyan : .white.opacity(0.5))
                        }
                        Button { showDanmakuStyleSheet = true } label: {
                            Image(systemName: "gearshape.fill").foregroundColor(.white)
                        }
                    }
                    .padding(.horizontal, fullscreenMode ? 24 : 10)
                    .padding(.top, fullscreenMode ? 12 : 8)
                    .padding(.bottom, 6)
                    .background(LinearGradient(colors: [Color.black.opacity(0.65), .clear], startPoint: .top, endPoint: .bottom))
                    .contentShape(Rectangle())
                    .onTapGesture { }

                    Spacer()

                    VStack(spacing: 10) {
                        if durationSec > 0 {
                            TvBoxSlimSeekBar(
                                value: barSliderRatio,
                                onChanged: { frac in
                                    isBarSeeking = true
                                    barSliderRatio = frac
                                    currentTimeSec = frac * durationSec
                                },
                                onEnded: {
                                    seekPlayerWithLock(toSeconds: barSliderRatio * durationSec)
                                    isBarSeeking = false
                                }
                            )
                        }
                        HStack(spacing: 10) {
                            Button {
                                if player.timeControlStatus == .playing {
                                    userPaused = true
                                    player.pause()
                                } else {
                                    userPaused = false
                                    player.playImmediately(atRate: playbackRate)
                                }
                            } label: {
                                Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                                    .foregroundColor(.white)
                                    .font(.system(size: 16))
                                    .frame(width: 30, height: 30)
                                    .contentShape(Rectangle())
                            }
                            Button {
                                let eps = detail.playLines[safe: currentLineIndex]?.episodes ?? []
                                if currentEpisodeIndex + 1 < eps.count {
                                    playEpisode(detail: detail, lineIdx: currentLineIndex, epIdx: currentEpisodeIndex + 1, seekSec: 0)
                                }
                            } label: {
                                Image(systemName: "forward.end.fill")
                                    .foregroundColor(.white)
                                    .font(.system(size: 14))
                                    .frame(width: 28, height: 30)
                                    .contentShape(Rectangle())
                            }
                            Text("\(formatSec(currentTimeSec)) / \(formatSec(durationSec))")
                                .font(.system(size: 11, design: .monospaced))
                                .foregroundColor(.white)
                                .lineLimit(1)
                            Spacer(minLength: 4)

                            if detail.item.siteKey != "__local__" {
                                Image(systemName: "arrow.down.to.line")
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundColor(.white)
                                    .frame(width: 28, height: 30)
                                    .contentShape(Rectangle())
                                    .onTapGesture {
                                        openEpisodeDownload()
                                    }
                                    .onLongPressGesture(minimumDuration: 0.4) {
                                        if isFullscreen {
                                            isFullscreen = false
                                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                                                onOpenDownloader?()
                                            }
                                        } else {
                                            onOpenDownloader?()
                                        }
                                    }

                                Button {
                                    showFullscreenEpisodePicker = false
                                    if showFullscreenSourcePicker {
                                        showFullscreenSourcePicker = false
                                    } else {
                                        openFullscreenSourcePicker(detail: detail)
                                    }
                                } label: {
                                    Text("换源")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(.white)
                                        .lineLimit(1)
                                        .padding(.horizontal, 5)
                                        .frame(height: 30)
                                        .contentShape(Rectangle())
                                }
                            }

                            Button {
                                fillZoomMode.toggle()
                            } label: {
                                Text(fillZoomMode ? "填充" : "适应")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(.white)
                                    .lineLimit(1)
                                    .padding(.horizontal, 5)
                                    .frame(height: 30)
                                    .contentShape(Rectangle())
                            }

                            Button {
                                let idx = ((speeds.firstIndex(of: playbackRate) ?? 2) + 1) % speeds.count
                                playbackRate = speeds[idx]
                                if isPlaying { player.rate = playbackRate }
                            } label: {
                                Text(playbackRate == 1.0 ? "1x" : "\(String(format: "%.2g", playbackRate))x")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(.white)
                                    .lineLimit(1)
                                    .padding(.horizontal, 5)
                                    .frame(height: 30)
                                    .contentShape(Rectangle())
                            }

                            if fullscreenMode {
                                Button {
                                    showFullscreenSourcePicker = false
                                    showFullscreenEpisodePicker.toggle()
                                } label: {
                                    Text("选集")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(.white)
                                        .lineLimit(1)
                                        .padding(.horizontal, 5)
                                        .frame(height: 30)
                                        .contentShape(Rectangle())
                                }
                            }

                            Button {
                                isFullscreen = !fullscreenMode
                            } label: {
                                Image(systemName: fullscreenMode ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right")
                                    .foregroundColor(.white)
                                    .font(.system(size: 14))
                                    .frame(width: 30, height: 30)
                                    .contentShape(Rectangle())
                            }
                        }
                        .padding(.top, 2)
                    }
                    .padding(.horizontal, fullscreenMode ? 24 : 10)
                    .padding(.bottom, fullscreenMode ? 12 : 8)
                    .padding(.top, 4)
                    .background(LinearGradient(colors: [.clear, Color.black.opacity(0.72)], startPoint: .top, endPoint: .bottom))
                    .contentShape(Rectangle())
                    .onTapGesture { }
                }
                }
            }
        }
    }

    private func showCenterToast(_ msg: String) {
        centerToastText = msg
        centerToastWork?.cancel()
        let work = DispatchWorkItem {
            centerToastText = nil
        }
        centerToastWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.85, execute: work)
    }

    private func startLongPressSeek(side: Int) {
        guard longPressSeekMode == 0 else { return }
        wasPlayingBeforeLongPress = player.timeControlStatus == .playing
        longPressSeekMode = side
        if side > 0 {
            let isLocalHls = resolvedStreamURL.contains("127.0.0.1")
            if !isLocalHls && player.currentItem?.canPlayFastForward == true {
                player.automaticallyWaitsToMinimizeStalling = false
                player.playImmediately(atRate: 3.0)
                isPlaying = true
            } else {
                player.pause()
                rewindTimer?.invalidate()
                rewindTimer = Timer.scheduledTimer(withTimeInterval: 0.15, repeats: true) { _ in
                    Task { @MainActor in
                        let cur = self.player.currentTime().seconds.isFinite ? self.player.currentTime().seconds : self.currentTimeSec
                        let maxDur = self.durationSec > 0 ? self.durationSec : (cur + 30.0)
                        let target = min(maxDur, cur + 0.45)
                        let tol = CMTime(seconds: 0.25, preferredTimescale: 600)
                        self.player.seek(to: CMTime(seconds: target, preferredTimescale: 600), toleranceBefore: tol, toleranceAfter: tol)
                        self.currentTimeSec = target
                        if self.durationSec > 0 { self.barSliderRatio = target / self.durationSec }
                    }
                }
            }
        } else {
            if player.currentItem?.canPlayFastReverse == true {
                player.automaticallyWaitsToMinimizeStalling = false
                player.playImmediately(atRate: -3.0)
                isPlaying = true
            } else {
                player.pause()
                rewindTimer?.invalidate()
                rewindTimer = Timer.scheduledTimer(withTimeInterval: 0.15, repeats: true) { _ in
                    Task { @MainActor in
                        let cur = self.player.currentTime().seconds.isFinite ? self.player.currentTime().seconds : self.currentTimeSec
                        let target = max(0.0, cur - 0.45)
                        let tol = CMTime(seconds: 0.25, preferredTimescale: 600)
                        self.player.seek(to: CMTime(seconds: target, preferredTimescale: 600), toleranceBefore: tol, toleranceAfter: tol)
                        self.currentTimeSec = target
                        if self.durationSec > 0 { self.barSliderRatio = target / self.durationSec }
                    }
                }
            }
        }
    }

    private func stopLongPressSeek() {
        guard longPressSeekMode != 0 else { return }
        rewindTimer?.invalidate()
        rewindTimer = nil
        longPressSeekMode = 0
        player.automaticallyWaitsToMinimizeStalling = true
        if wasPlayingBeforeLongPress {
            player.playImmediately(atRate: playbackRate)
            isPlaying = true
        } else {
            player.pause()
            isPlaying = false
        }
    }

    private func episodeDownloadSheet(detail: VodDetail) -> some View {
        let eps = detail.playLines[safe: currentLineIndex]?.episodes ?? []
        let site = parsedConfig?.sites.first(where: { $0.key == detail.item.siteKey }) ?? activeSite
        return TvBoxEpisodeDownloadSheet(
            vodName: detail.item.vodName,
            site: site,
            siteKey: detail.item.siteKey.isEmpty ? (site?.key ?? "") : detail.item.siteKey,
            siteApi: detail.item.siteApi.isEmpty ? (site?.effectiveApi ?? "") : detail.item.siteApi,
            vodId: detail.item.vodId,
            episodes: eps,
            currentEpisodeIndex: currentEpisodeIndex,
            currentDanmakuComments: danmakuComments,
            repo: repo,
            danmakuMgr: danmakuMgr,
            downloadMgr: downloadMgr,
            onDanmakuSaved: { danmakuCacheVersion += 1 }
        )
    }

    private func vodMetaCard(detail: VodDetail) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(detail.item.vodName).font(.system(size: 17, weight: .bold))
            let meta = [detail.item.typeName, detail.item.vodYear, detail.item.vodArea, detail.item.vodRemarks]
                .filter { !$0.isEmpty }.joined(separator: " · ")
            if !meta.isEmpty {
                Text(meta).font(.system(size: 12.5)).foregroundColor(.accentColor)
            }
            if !detail.item.vodActor.isEmpty {
                Text("主演：\(detail.item.vodActor)").font(.system(size: 12)).foregroundColor(.secondary).lineLimit(2)
            }
            if !detail.item.vodContent.isEmpty {
                Text(detail.item.vodContent).font(.system(size: 12)).foregroundColor(.secondary).lineLimit(4)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    private func episodePane(detail: VodDetail) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            if detail.item.siteKey != "__local__" {
                Text("播放线路").font(.system(size: 14, weight: .semibold))
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(Array(detail.playLines.enumerated()), id: \.offset) { idx, line in
                            Button {
                                playEpisode(detail: detail, lineIdx: idx, epIdx: 0, seekSec: 0)
                            } label: {
                                Text(line.flag)
                                    .font(.system(size: 12.5, weight: idx == currentLineIndex ? .semibold : .regular))
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 6)
                                    .background(idx == currentLineIndex ? Color.accentColor : Color(.tertiarySystemBackground))
                                    .foregroundColor(idx == currentLineIndex ? .white : .primary)
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }

            let eps = detail.playLines[safe: currentLineIndex]?.episodes ?? []
            Text("选集（共 \(eps.count) 集）").font(.system(size: 14, weight: .semibold))
            TvBoxCollapsibleEpisodeGrid(
                episodes: eps,
                currentEpisodeIndex: currentEpisodeIndex,
                darkOverlay: false,
                onSelectEpisode: { idx in
                    playEpisode(detail: detail, lineIdx: currentLineIndex, epIdx: idx, seekSec: 0)
                }
            )
        }
        .padding(12)
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    // MARK: - Sheets

    private var historySheet: some View {
        NavigationStack {
            List {
                if repo.watchHistory.isEmpty {
                    Text("暂无观看记录").foregroundColor(.secondary)
                } else {
                    ForEach(repo.watchHistory) { h in
                        Button {
                            showHistorySheet = false
                            openVodItem(
                                VodItem(
                                    vodId: h.vodId, vodName: h.vodName, vodPic: h.vodPic,
                                    vodRemarks: "", vodYear: "", vodArea: "", vodActor: "",
                                    vodContent: "", typeName: "", siteKey: h.siteKey, siteName: h.siteName
                                ),
                                resumeLine: h.lineIndex,
                                resumeEp: h.episodeIndex,
                                resumeSec: h.positionSec
                            )
                        } label: {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(h.vodName).font(.system(size: 15, weight: .semibold))
                                Text("\(h.siteName) · \(h.episodeName)").font(.system(size: 12)).foregroundColor(.secondary)
                            }
                        }
                    }
                }
            }
            .navigationTitle("观看历史")
            .toolbar {
                if !repo.watchHistory.isEmpty {
                    ToolbarItem(placement: .navigationBarLeading) {
                        Button("清空") { repo.clearHistory() }
                    }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("关闭") { showHistorySheet = false }
                }
            }
        }
    }

    private var danmakuStyleSheet: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Toggle("开启弹幕", isOn: Binding(
                        get: { danmakuMgr.settings.enabled },
                        set: { var s = danmakuMgr.settings; s.enabled = $0; danmakuMgr.saveSettings(s) }
                    ))
                    Toggle("弹幕防遮挡", isOn: Binding(
                        get: { danmakuMgr.settings.preventOverlap },
                        set: { var s = danmakuMgr.settings; s.preventOverlap = $0; danmakuMgr.saveSettings(s) }
                    ))
                    VStack(alignment: .leading, spacing: 6) {
                        Text("同屏弹幕数量：\(danmakuMgr.settings.maxCount <= 0 ? "自动优化" : "\(danmakuMgr.settings.maxCount) 条")")
                            .font(.system(size: 13.5, weight: .medium))
                        Picker("同屏弹幕数量", selection: Binding(
                            get: { danmakuMgr.settings.maxCount },
                            set: { var s = danmakuMgr.settings; s.maxCount = $0; danmakuMgr.saveSettings(s) }
                        )) {
                            Text("自动").tag(0)
                            Text("15条").tag(15)
                            Text("30条").tag(30)
                            Text("50条").tag(50)
                            Text("80条").tag(80)
                        }
                        .pickerStyle(.segmented)
                    }
                    Divider()
                    VStack(alignment: .leading, spacing: 4) {
                        Text("透明度：\(Int(danmakuMgr.settings.opacity * 100))%").font(.system(size: 13.5, weight: .medium))
                        Slider(value: Binding(
                            get: { danmakuMgr.settings.opacity },
                            set: { var s = danmakuMgr.settings; s.opacity = $0; danmakuMgr.saveSettings(s) }
                        ), in: 0.2...1.0)
                    }
                    VStack(alignment: .leading, spacing: 4) {
                        Text("字号：\(Int(danmakuMgr.settings.fontSize))pt").font(.system(size: 13.5, weight: .medium))
                        Slider(value: Binding(
                            get: { danmakuMgr.settings.fontSize },
                            set: { var s = danmakuMgr.settings; s.fontSize = $0; danmakuMgr.saveSettings(s) }
                        ), in: 12...24)
                    }
                    VStack(alignment: .leading, spacing: 4) {
                        Text("显示区域：\(Int(danmakuMgr.settings.areaFraction * 100))%").font(.system(size: 13.5, weight: .medium))
                        Slider(value: Binding(
                            get: { danmakuMgr.settings.areaFraction },
                            set: { var s = danmakuMgr.settings; s.areaFraction = $0; danmakuMgr.saveSettings(s) }
                        ), in: 0.25...1.0)
                    }
                    VStack(alignment: .leading, spacing: 4) {
                        Text("弹幕速度：\(String(format: "%.1fx", danmakuMgr.settings.speedFactor))").font(.system(size: 13.5, weight: .medium))
                        Slider(value: Binding(
                            get: { danmakuMgr.settings.speedFactor },
                            set: { var s = danmakuMgr.settings; s.speedFactor = $0; danmakuMgr.saveSettings(s) }
                        ), in: 0.1...2.0, step: 0.1)
                    }
                    VStack(alignment: .leading, spacing: 4) {
                        Text("时间偏移：\(String(format: "%+.1fs", danmakuMgr.settings.offsetSec))").font(.system(size: 13.5, weight: .medium))
                        Slider(value: Binding(
                            get: { danmakuMgr.settings.offsetSec },
                            set: { var s = danmakuMgr.settings; s.offsetSec = $0; danmakuMgr.saveSettings(s) }
                        ), in: -15...15)
                    }
                }
                .padding()
            }
            .navigationTitle("弹幕显示设置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("完成") { showDanmakuStyleSheet = false }
                }
            }
        }
    }

    // MARK: - Actions

    private func loadSubscription(_ sub: TvBoxSubscription, subRepo: TvBoxRepoEntry? = nil, preferFirstSite: Bool = false) {
        Task {
            isLoadingConfig = true
            configError = nil
            if let subRepo {
                repo.saveActiveRepoUrl(subRepo.url)
            } else {
                activeRepoEntry = nil
                if let cachedSub = repo.cachedConfig(for: sub.id), !cachedSub.sites.isEmpty {
                    applyConfig(cachedSub, preferFirstSite: preferFirstSite)
                } else {
                    parsedConfig = nil
                    vodItems = []
                    categories = []
                }
            }
            do {
                let cfg = try await repo.loadConfig(sub: sub, overrideURL: subRepo?.url)
                if subRepo == nil && !cfg.repos.isEmpty && cfg.sites.isEmpty {
                    // 多仓模式：先保留全部集成源到左上角下拉菜单；若未强制重置，优先尝试上次选中的子仓，失败再从第一个开始试
                    parsedConfig = cfg
                    let savedRepoUrl = preferFirstSite ? "" : repo.savedActiveRepoUrl()
                    let savedEntry = !savedRepoUrl.isEmpty ? cfg.repos.first(where: { $0.url == savedRepoUrl }) : nil
                    var candidateRepos: [TvBoxRepoEntry] = []
                    if let savedEntry { candidateRepos.append(savedEntry) }
                    for r in cfg.repos where r.url != savedEntry?.url {
                        candidateRepos.append(r)
                        if candidateRepos.count >= 6 { break }
                    }
                    var loadedInner: TvBoxParsedConfig? = nil
                    var chosenEntry: TvBoxRepoEntry? = nil
                    for candidate in candidateRepos {
                        if let inner = try? await repo.loadConfig(sub: sub, overrideURL: candidate.url) {
                            if !inner.sites.isEmpty {
                                loadedInner = inner
                                chosenEntry = candidate
                                break
                            } else if !inner.repos.isEmpty, let nestedFirst = inner.repos.first,
                                      let deep = try? await repo.loadConfig(sub: sub, overrideURL: nestedFirst.url),
                                      !deep.sites.isEmpty {
                                loadedInner = TvBoxParsedConfig(repos: inner.repos, sites: deep.sites, parses: deep.parses)
                                chosenEntry = nestedFirst
                                break
                            }
                        }
                    }
                    if let loadedInner, let chosenEntry {
                        activeRepoEntry = chosenEntry
                        repo.saveActiveRepoUrl(chosenEntry.url)
                        let finalRepos = loadedInner.repos.isEmpty ? cfg.repos : loadedInner.repos
                        let useSavedSite = !preferFirstSite && savedEntry != nil && chosenEntry.url == savedEntry?.url
                        applyConfig(TvBoxParsedConfig(repos: finalRepos, sites: loadedInner.sites, parses: loadedInner.parses), preferFirstSite: !useSavedSite)
                    } else {
                        activeRepoEntry = cfg.repos.first
                        configError = "多仓已加载（共 \(cfg.repos.count) 个源），请点击左上角切换其他集成源"
                    }
                } else {
                    activeRepoEntry = subRepo
                    let preservedRepos = (subRepo != nil && cfg.repos.isEmpty) ? (parsedConfig?.repos ?? []) : cfg.repos
                    applyConfig(TvBoxParsedConfig(repos: preservedRepos, sites: cfg.sites, parses: cfg.parses), preferFirstSite: preferFirstSite)
                }
            } catch {
                configError = error.localizedDescription
            }
            isLoadingConfig = false
        }
    }

    private func applyConfig(_ cfg: TvBoxParsedConfig, preferFirstSite: Bool = false) {
        parsedConfig = cfg
        for s in cfg.sites { knownSitesByKey[s.key] = s; knownSitesByApi[s.effectiveApi] = s }
        let saved = preferFirstSite ? "" : repo.savedActiveSiteKey()
        let doubanDefault = cfg.sites.first(where: { $0.name.contains("豆瓣 | 搜索·插件") })
            ?? cfg.sites.first(where: { $0.name.contains("豆瓣") })
        let savedSite = !saved.isEmpty ? cfg.sites.first(where: { $0.key == saved }) : doubanDefault
        let preferred = savedSite ?? cfg.sites.first
        let orderedHttpSites = cfg.sites.filter { $0.isHttpDirectSupported }
        guard !orderedHttpSites.isEmpty || savedSite != nil else {
            if let preferred { selectSite(preferred) }
            return
        }
        if !preferFirstSite, let savedSite, activeSite?.key == savedSite.key, !vodItems.isEmpty {
            isLoadingVod = false
            return
        }
        if !preferFirstSite, let savedSite, let cached = repo.getCachedHomeWall(),
           cached.siteKey == savedSite.key, !cached.items.isEmpty {
            activeProbeTask?.cancel()
            activeSite = savedSite
            repo.saveActiveSiteKey(savedSite.key)
            categories = cached.categories
            selectedCategoryId = cached.selectedCategoryId
            vodItems = cached.items
            vodMessage = nil
            isLoadingVod = false
            return
        }
        activeSite = savedSite ?? orderedHttpSites.first ?? preferred
        selectedCategoryId = ""
        activeProbeTask?.cancel()
        activeProbeTask = Task {
            isLoadingVod = true
            vodMessage = nil
            var matched = false

            // 1. 优先尝试上次选中的站点；若加载成功则保留为默认，否则再从第一个站点开始探测
            if let savedSite {
                let rememberedCatId = repo.savedSiteCategoryId(siteKey: savedSite.key)
                if savedSite.isAnySupported {
                    if let (cats, items) = try? await repo.fetchHomeAndCategories(site: savedSite, timeout: 6.0),
                       !items.isEmpty {
                        activeSite = savedSite
                        repo.saveActiveSiteKey(savedSite.key)
                        categories = cats
                        let validRemembered = !rememberedCatId.isEmpty && cats.contains(where: { $0.typeId == rememberedCatId })
                        let finalCatId = validRemembered ? rememberedCatId : ""
                        selectedCategoryId = finalCatId
                        var finalItems = items
                        if validRemembered {
                            let catItems = await repo.fetchCategoryPage(site: savedSite, typeId: finalCatId, page: 1)
                            if !catItems.isEmpty { finalItems = catItems }
                        }
                        vodItems = finalItems
                        vodMessage = nil
                        repo.saveCachedHomeWall(site: savedSite, selectedCategoryId: finalCatId, categories: cats, items: finalItems, isDoubanFallback: false)
                        matched = true
                    }
                } else {
                    let doubanCat = (rememberedCatId == "movie" || rememberedCatId == "tv") ? rememberedCatId : "tv"
                    let hot = await repo.fetchDoubanHot(type: doubanCat)
                    if !hot.isEmpty {
                        let fallbackCats = [VodCategory(typeId: "tv", typeName: "热门剧集"), VodCategory(typeId: "movie", typeName: "热门电影")]
                        activeSite = savedSite
                        repo.saveActiveSiteKey(savedSite.key)
                        categories = fallbackCats
                        selectedCategoryId = doubanCat
                        vodItems = hot
                        vodMessage = nil
                        repo.saveCachedHomeWall(site: savedSite, selectedCategoryId: doubanCat, categories: fallbackCats, items: hot, isDoubanFallback: true)
                        matched = true
                    }
                }
            }

            // 2. 若未命中（首次进入或上次选中的站点加载失败），从第一个可直连站点开始按顺序探测
            if !matched {
                let fallbackCandidates = orderedHttpSites.filter { $0.key != savedSite?.key }
                var start = 0
                while start < fallbackCandidates.count && !matched {
                    let end = min(start + 6, fallbackCandidates.count)
                    let batch = Array(fallbackCandidates[start..<end])
                    let batchResults = await withTaskGroup(of: (Int, TvBoxSite, [VodCategory], [VodItem])?.self) { group in
                        for (offset, candidate) in batch.enumerated() {
                            group.addTask {
                                guard let (cats, items) = try? await repo.fetchHomeAndCategories(site: candidate, timeout: 4.0),
                                      !items.isEmpty else { return nil }
                                return (offset, candidate, cats, items)
                            }
                        }
                        var hits: [(Int, TvBoxSite, [VodCategory], [VodItem])] = []
                        for await res in group {
                            if let res { hits.append(res) }
                        }
                        return hits.sorted { $0.0 < $1.0 }
                    }
                    if let winner = batchResults.first {
                        activeSite = winner.1
                        repo.saveActiveSiteKey(winner.1.key)
                        categories = winner.2
                        vodItems = winner.3
                        vodMessage = nil
                        repo.saveCachedHomeWall(site: winner.1, selectedCategoryId: "", categories: winner.2, items: winner.3, isDoubanFallback: false)
                        matched = true
                        break
                    }
                    start = end
                }
            }

            if !matched {
                if let fallback = preferred ?? cfg.sites.first, !fallback.isHttpDirectSupported {
                    activeSite = fallback
                    repo.saveActiveSiteKey(fallback.key)
                    categories = [VodCategory(typeId: "tv", typeName: "热门剧集"), VodCategory(typeId: "movie", typeName: "热门电影")]
                    selectedCategoryId = "tv"
                    vodItems = await repo.fetchDoubanHot(type: "tv")
                    vodMessage = "当前站点「\(fallback.name)」为插件扩展源；下方展示热门片单，点击影片可聚合搜索站内可直连片源。"
                } else {
                    categories = []
                    vodItems = []
                    vodMessage = "该站点暂无返回影片，可尝试搜索或切换站点"
                }
            }
            isLoadingVod = false
        }
    }

    private func selectSite(_ site: TvBoxSite) {
        activeSite = site
        repo.saveActiveSiteKey(site.key)
        let rememberedCatId = repo.savedSiteCategoryId(siteKey: site.key)
        selectedCategoryId = rememberedCatId
        Task {
            isLoadingVod = true
            vodMessage = nil
            if site.isAnySupported {
                do {
                    let (cats, items) = try await repo.fetchHomeAndCategories(site: site)
                    categories = cats
                    let validRemembered = !rememberedCatId.isEmpty && cats.contains(where: { $0.typeId == rememberedCatId })
                    let finalCatId = validRemembered ? rememberedCatId : ""
                    selectedCategoryId = finalCatId
                    var finalItems = items
                    if validRemembered {
                        let catItems = await repo.fetchCategoryPage(site: site, typeId: finalCatId, page: 1)
                        if !catItems.isEmpty { finalItems = catItems }
                    }
                    vodItems = finalItems
                    if finalItems.isEmpty {
                        vodMessage = "该站点暂无返回影片，可尝试搜索或切换站点"
                    } else {
                        repo.saveCachedHomeWall(site: site, selectedCategoryId: finalCatId, categories: cats, items: finalItems, isDoubanFallback: false)
                    }
                } catch {
                    categories = []
                    vodItems = []
                    vodMessage = error.localizedDescription
                }
            } else {
                let fallbackCats = [VodCategory(typeId: "tv", typeName: "热门剧集"), VodCategory(typeId: "movie", typeName: "热门电影")]
                let doubanCat = (rememberedCatId == "movie" || rememberedCatId == "tv") ? rememberedCatId : "tv"
                categories = fallbackCats
                selectedCategoryId = doubanCat
                let hot = await repo.fetchDoubanHot(type: doubanCat)
                vodItems = hot
                vodMessage = nil
                if !hot.isEmpty {
                    repo.saveCachedHomeWall(site: site, selectedCategoryId: doubanCat, categories: fallbackCats, items: hot, isDoubanFallback: true)
                }
            }
            isLoadingVod = false
        }
    }

    private func triggerDailyWallBackgroundRefreshIfNeeded() {
        guard !wallRefreshTriggeredToday else { return }
        let cached = repo.getCachedHomeWall()
        let today = repo.todayDateString()
        if let cached, cached.lastRefreshDate == today {
            wallRefreshTriggeredToday = true
            return
        }
        guard let targetSite = activeSite else { return }
        let targetCatId = selectedCategoryId
        wallRefreshTriggeredToday = true
        Task {
            if targetSite.isAnySupported {
                if !targetCatId.isEmpty && cached?.isDoubanFallback != true {
                    let pageItems = await repo.fetchCategoryPage(site: targetSite, typeId: targetCatId, page: 1)
                    if !pageItems.isEmpty {
                        repo.saveCachedHomeWall(site: targetSite, selectedCategoryId: targetCatId, categories: categories, items: pageItems, isDoubanFallback: false, refreshDate: today)
                        if activeSite?.key == targetSite.key {
                            vodItems = pageItems
                            vodMessage = nil
                        }
                    }
                } else if let (cats, items) = try? await repo.fetchHomeAndCategories(site: targetSite), !items.isEmpty {
                    let finalCats = cats.isEmpty ? categories : cats
                    repo.saveCachedHomeWall(site: targetSite, selectedCategoryId: targetCatId, categories: finalCats, items: items, isDoubanFallback: false, refreshDate: today)
                    if activeSite?.key == targetSite.key {
                        categories = finalCats
                        vodItems = items
                        vodMessage = nil
                    }
                }
            } else {
                let doubanType = targetCatId.isEmpty ? "tv" : targetCatId
                let hot = await repo.fetchDoubanHot(type: doubanType)
                if !hot.isEmpty {
                    let fallbackCats = [VodCategory(typeId: "tv", typeName: "热门剧集"), VodCategory(typeId: "movie", typeName: "热门电影")]
                    repo.saveCachedHomeWall(site: targetSite, selectedCategoryId: doubanType, categories: fallbackCats, items: hot, isDoubanFallback: true, refreshDate: today)
                    if activeSite?.key == targetSite.key {
                        categories = fallbackCats
                        vodItems = hot
                        vodMessage = nil
                    }
                }
            }
        }
    }

    private func selectCategory(_ cat: VodCategory) {
        selectedCategoryId = cat.typeId
        if let site = activeSite {
            repo.saveSiteCategoryId(siteKey: site.key, categoryId: cat.typeId)
        }
        Task {
            isLoadingVod = true
            if activeSite?.isAnySupported == true, let site = activeSite {
                let loaded = await repo.fetchCategoryPage(site: site, typeId: cat.typeId, page: 1)
                vodItems = loaded
                if !loaded.isEmpty {
                    repo.saveCachedHomeWall(site: site, selectedCategoryId: cat.typeId, categories: categories, items: loaded, isDoubanFallback: false)
                }
            } else {
                let loaded = await repo.fetchDoubanHot(type: cat.typeId)
                vodItems = loaded
                if let site = activeSite, !loaded.isEmpty {
                    repo.saveCachedHomeWall(site: site, selectedCategoryId: cat.typeId, categories: categories, items: loaded, isDoubanFallback: true)
                }
            }
            isLoadingVod = false
        }
    }

    private func performSearch() {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return }
        triggerDailyWallBackgroundRefreshIfNeeded()
        isSearchFocused = false
        showTvSearchHistory = false
        tvHistoryExpanded = false
        tvSearchHistory = repo.addSearchHistory(q)
        activeSearchKeyword = q
        selectedDetail = nil
        homeTab = 0
        searchSelectedSiteKey = ""
        activeSearchTask?.cancel()
        isShowingSearchResults = true
        searchResultItems = []
        activeSearchTask = Task {
            isSearchingVod = true
            let cachedSites = repo.collectCachedHttpDirectSites(currentSites: parsedConfig?.sites ?? [])
            for s in cachedSites { knownSitesByKey[s.key] = s; knownSitesByApi[s.effectiveApi] = s }
            let orderedCached: [TvBoxSite]
            if let cur = activeSite, cur.isAnySupported {
                orderedCached = [cur] + cachedSites.filter { $0.key != cur.key }
            } else {
                orderedCached = cachedSites
            }

            async let extraSitesTask = repo.collectHttpDirectSites(currentSites: parsedConfig?.sites ?? [])

            var results = await repo.searchSitesConcurrently(sites: orderedCached, keyword: q, threads: 24) { partial in
                if activeSearchKeyword == q && !partial.isEmpty {
                    searchResultItems = partial
                    isSearchingVod = false
                }
            }

            let allSites = await extraSitesTask
            for s in allSites { knownSitesByKey[s.key] = s; knownSitesByApi[s.effectiveApi] = s }
            let cachedApis = Set(orderedCached.map { $0.effectiveApi })
            let extraSites = allSites.filter { !cachedApis.contains($0.effectiveApi) }
            if !extraSites.isEmpty && activeSearchKeyword == q {
                let extraResults = await repo.searchSitesConcurrently(sites: extraSites, keyword: q, threads: 24) { partial in
                    if activeSearchKeyword == q && !partial.isEmpty {
                        let merged = results + partial
                        var seen = Set<String>()
                        searchResultItems = merged.filter { seen.insert("\($0.siteKey)_\($0.vodId)_\($0.vodName)").inserted }
                    }
                }
                if !extraResults.isEmpty {
                    let combined = results + extraResults
                    var seen = Set<String>()
                    results = combined.filter { seen.insert("\($0.siteKey)_\($0.vodId)_\($0.vodName)").inserted }
                }
            }

            if results.isEmpty {
                results = await repo.searchDoubanSuggest(query: q)
            }
            if activeSearchKeyword == q {
                searchResultItems = results
            }
            isSearchingVod = false
            if !results.isEmpty && activeSearchKeyword == q {
                isProbingMetrics = true
                let enriched = await repo.probeSearchResultsMetrics(items: results, sites: allSites, keyword: q) { partialEnriched in
                    await MainActor.run {
                        if activeSearchKeyword == q {
                            searchResultItems = partialEnriched
                        }
                    }
                }
                if activeSearchKeyword == q {
                    searchResultItems = enriched
                    isProbingMetrics = false
                }
            } else {
                isProbingMetrics = false
            }
        }
    }

    @ViewBuilder
    private func searchResultsPageView(isIPadWide: Bool) -> some View {
        let grouped = Dictionary(grouping: searchResultItems, by: { $0.siteKey })
        let siteOptions: [(key: String, name: String, count: Int)] = {
            var seen = Set<String>()
            var res: [(String, String, Int)] = []
            for item in searchResultItems where !seen.contains(item.siteKey) {
                seen.insert(item.siteKey)
                let cnt = grouped[item.siteKey]?.count ?? 0
                res.append((item.siteKey, item.siteName.isEmpty ? item.siteKey : item.siteName, cnt))
            }
            return res
        }()
        let filteredItems = searchSelectedSiteKey.isEmpty
            ? searchResultItems
            : searchResultItems.filter { $0.siteKey == searchSelectedSiteKey }
        let activeSiteLabel = searchSelectedSiteKey.isEmpty
            ? "全部站点"
            : (siteOptions.first(where: { $0.key == searchSelectedSiteKey })?.name ?? "全部站点")

        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                Menu {
                    Button {
                        searchSelectedSiteKey = ""
                    } label: {
                        if searchSelectedSiteKey.isEmpty {
                            Label("全部站点 (\(searchResultItems.count))", systemImage: "checkmark")
                        } else {
                            Text("全部站点 (\(searchResultItems.count))")
                        }
                    }
                    ForEach(siteOptions, id: \.key) { opt in
                        Button {
                            searchSelectedSiteKey = opt.key
                        } label: {
                            if searchSelectedSiteKey == opt.key {
                                Label("\(opt.name) (\(opt.count))", systemImage: "checkmark")
                            } else {
                                Text("\(opt.name) (\(opt.count))")
                            }
                        }
                    }
                } label: {
                    HStack(spacing: 3) {
                        Text(activeSiteLabel)
                            .font(.system(size: 12, weight: .semibold))
                            .lineLimit(1)
                        Image(systemName: "chevron.down")
                            .font(.system(size: 9.5, weight: .semibold))
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(Color.accentColor)
                    .foregroundColor(.white)
                    .clipShape(Capsule())
                }

                TvBoxMarqueeText(text: "搜索结果：\(activeSearchKeyword)", font: .system(size: 14.5, weight: .bold))
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(.horizontal, 14)
            .padding(.top, 4)

            if !searchResultItems.isEmpty {
                HStack(spacing: 6) {
                    if isSearchingVod {
                        ProgressView().controlSize(.mini)
                        Text("已搜到 \(filteredItems.count) 条，正在继续搜索...")
                    } else {
                        Text("共 \(filteredItems.count) 条")
                    }
                }
                .font(.system(size: 11.5))
                .foregroundColor(.secondary)
                .padding(.horizontal, 16)
            }

            if isSearchingVod && searchResultItems.isEmpty {
                Spacer()
                VStack(spacing: 10) {
                    ProgressView()
                    Text("正在搜索中...")
                        .font(.system(size: 13))
                        .foregroundColor(.secondary)
                }
                .frame(maxWidth: .infinity)
                Spacer()
            } else if filteredItems.isEmpty {
                Spacer()
                Text("未找到「\(activeSearchKeyword)」相关影片")
                    .font(.system(size: 14))
                    .foregroundColor(.secondary)
                    .frame(maxWidth: .infinity)
                Spacer()
            } else {
                ScrollView {
                    let cols = isIPadWide
                        ? [GridItem(.adaptive(minimum: 132, maximum: 176), spacing: 12)]
                        : Array(repeating: GridItem(.flexible(), spacing: 10), count: 3)
                    LazyVGrid(columns: cols, alignment: .center, spacing: 14) {
                        ForEach(Array(filteredItems.enumerated()), id: \.offset) { _, item in
                            Button {
                                openVodItem(item)
                            } label: {
                                VStack(alignment: .leading, spacing: 6) {
                                    ZStack(alignment: .bottomLeading) {
                                        Color(.secondarySystemBackground)
                                            .aspectRatio(0.72, contentMode: .fit)
                                            .overlay(
                                                TvBoxPosterImageView(urlString: item.vodPic, title: item.vodName)
                                            )
                                            .clipped()
                                            .clipShape(RoundedRectangle(cornerRadius: 10))
                                        if !item.vodRemarks.isEmpty {
                                            Text(item.vodRemarks)
                                                .font(.system(size: 10, weight: .semibold))
                                                .foregroundColor(.white)
                                                .padding(.horizontal, 6)
                                                .padding(.vertical, 2)
                                                .background(Color.black.opacity(0.68))
                                                .clipShape(RoundedRectangle(cornerRadius: 5))
                                                .padding(5)
                                                .lineLimit(1)
                                        }
                                    }
                                    Text(item.vodName)
                                        .font(.system(size: 12.5, weight: .semibold))
                                        .foregroundColor(.primary)
                                        .lineLimit(1)
                                    Text(item.siteName.isEmpty ? item.siteKey : item.siteName)
                                        .font(.system(size: 10.5))
                                        .foregroundColor(.accentColor)
                                        .lineLimit(1)
                                    if item.speedKbps > 0 || (!isProbingMetrics && item.latencyMs > 0) || (isProbingMetrics && item.siteKey != "__douban_hot__") {
                                        HStack(spacing: 4) {
                                            if item.speedKbps > 0 {
                                                let rateText = item.speedKbps >= 1024
                                                    ? String(format: "%.1fMB/s", item.speedKbps / 1024.0)
                                                    : "\(Int(item.speedKbps))KB/s"
                                                let rateColor: Color = item.speedKbps >= 1024 ? .green : (item.speedKbps >= 300 ? .orange : .secondary)
                                                Text(rateText)
                                                    .font(.system(size: 9, weight: .medium))
                                                    .foregroundColor(rateColor)
                                                    .lineLimit(1)
                                                if item.latencyMs > 0 {
                                                    let latText = item.latencyMs >= 1000
                                                        ? String(format: "%.1fs", Double(item.latencyMs) / 1000.0)
                                                        : "\(item.latencyMs)ms"
                                                    let latColor: Color = item.latencyMs < 600 ? .green : (item.latencyMs < 1500 ? .orange : .secondary)
                                                    Text(latText)
                                                        .font(.system(size: 9, weight: .medium))
                                                        .foregroundColor(latColor)
                                                        .lineLimit(1)
                                                }
                                            } else if isProbingMetrics && item.siteKey != "__douban_hot__" {
                                                Text("测速中")
                                                    .font(.system(size: 9, weight: .medium))
                                                    .foregroundColor(.secondary)
                                                    .lineLimit(1)
                                            } else if item.latencyMs > 0 {
                                                let latText = item.latencyMs >= 1000
                                                    ? String(format: "%.1fs", Double(item.latencyMs) / 1000.0)
                                                    : "\(item.latencyMs)ms"
                                                let latColor: Color = item.latencyMs < 600 ? .green : (item.latencyMs < 1500 ? .orange : .secondary)
                                                Text(latText)
                                                    .font(.system(size: 9, weight: .medium))
                                                    .foregroundColor(latColor)
                                                    .lineLimit(1)
                                            }
                                        }
                                    }
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.bottom, 20)
                }
            }
        }
    }

    private func persistCurrentPlaybackProgress() {
        let t = player.currentTime().seconds
        let pos = (t.isFinite && t > 3.0) ? t : currentTimeSec
        guard pos > 3.0, let detail = selectedDetail,
              let ep = detail.playLines[safe: currentLineIndex]?.episodes[safe: currentEpisodeIndex] else { return }
        repo.saveEpisodeProgress(vodName: detail.item.vodName, episodeName: ep.name, episodeIndex: currentEpisodeIndex, positionSec: pos)
        repo.saveHistory(TvBoxWatchHistory(
            siteKey: detail.item.siteKey, siteName: detail.item.siteName,
            vodId: detail.item.vodId, vodName: detail.item.vodName, vodPic: detail.item.vodPic,
            episodeName: ep.name, lineIndex: currentLineIndex, episodeIndex: currentEpisodeIndex,
            positionSec: pos, updatedAt: Date().timeIntervalSince1970
        ))
    }

    private func resetPlayerState() {
        persistCurrentPlaybackProgress()
        failoverTask?.cancel()
        failoverTask = nil
        activePlaybackToken = UUID()
        player.pause()
        player.replaceCurrentItem(with: nil)
        resolvedStreamURL = ""
        sniffingURL = nil
        isPlaying = false
        isBuffering = false
        userPaused = false
        currentTimeSec = 0
        durationSec = 0
        danmakuComments = []
        danmakuLabel = ""
    }

    private func openVodItem(_ item: VodItem, resumeLine: Int = 0, resumeEp: Int = 0, resumeSec: Double = 0) {
        resetPlayerState()
        triedLineIndices = []
        triedSiteKeys = [item.siteKey]
        triedSubIds = [repo.activeSubscriptionId]
        Task {
            isLoadingDetail = true
            if item.siteKey == "__douban_hot__" {
                let httpSites = await repo.collectHttpDirectSites(currentSites: parsedConfig?.sites ?? [])
                for s in httpSites { knownSitesByKey[s.key] = s; knownSitesByApi[s.effectiveApi] = s }
                let found = await repo.searchSitesConcurrently(sites: httpSites, keyword: item.vodName)
                let cleanTarget = item.vodName.trimmingCharacters(in: .whitespacesAndNewlines)
                guard let match = found.first(where: {
                          $0.vodName.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(cleanTarget) == .orderedSame
                      }) ?? found.first(where: {
                          $0.vodName.localizedCaseInsensitiveContains(cleanTarget)
                      }),
                      let matchSite = (!match.siteApi.isEmpty ? httpSites.first(where: { $0.effectiveApi == match.siteApi }) ?? knownSitesByApi[match.siteApi] : nil)
                          ?? httpSites.first(where: { $0.key == match.siteKey })
                          ?? knownSitesByKey[match.siteKey] else {
                    isLoadingDetail = false
                    browserFallbackItem = item
                    return
                }
                do {
                    let detail = try await repo.fetchVodDetail(site: matchSite, vodId: match.vodId)
                    isLoadingDetail = false
                    selectedDetail = detail
                    playEpisode(detail: detail, lineIdx: 0, epIdx: 0, seekSec: 0)
                } catch {
                    isLoadingDetail = false
                    alertMessage = error.localizedDescription
                }
            } else {
                var resolvedSite = (!item.siteApi.isEmpty ? (
                    parsedConfig?.sites.first(where: { $0.effectiveApi == item.siteApi })
                        ?? knownSitesByApi[item.siteApi]
                        ?? TvBoxRepository.builtinDirectCmsSites.first(where: { $0.effectiveApi == item.siteApi })
                ) : nil)
                    ?? parsedConfig?.sites.first(where: { $0.key == item.siteKey })
                    ?? knownSitesByKey[item.siteKey]
                    ?? TvBoxRepository.builtinDirectCmsSites.first(where: { $0.key == item.siteKey })
                if resolvedSite == nil {
                    let collected = await repo.collectHttpDirectSites(currentSites: parsedConfig?.sites ?? [])
                    for s in collected { knownSitesByKey[s.key] = s; knownSitesByApi[s.effectiveApi] = s }
                    resolvedSite = collected.first(where: { $0.key == item.siteKey })
                }
                guard let site = resolvedSite ?? activeSite else {
                    isLoadingDetail = false
                    return
                }
                if let detail = try? await repo.fetchVodDetail(site: site, vodId: item.vodId), !detail.playLines.isEmpty {
                    isLoadingDetail = false
                    selectedDetail = detail
                    playEpisode(detail: detail, lineIdx: resumeLine, epIdx: resumeEp, seekSec: resumeSec)
                } else {
                    var fallbackDetail: VodDetail? = nil
                    let alts = searchResultItems.filter {
                        $0.vodName.caseInsensitiveCompare(item.vodName) == .orderedSame && $0.siteKey != item.siteKey
                    }.prefix(4)
                    for alt in alts {
                        let altSite = parsedConfig?.sites.first(where: { $0.key == alt.siteKey })
                            ?? knownSitesByKey[alt.siteKey]
                            ?? TvBoxRepository.builtinDirectCmsSites.first(where: { $0.key == alt.siteKey })
                        if let altSite, let d = try? await repo.fetchVodDetail(site: altSite, vodId: alt.vodId), !d.playLines.isEmpty {
                            fallbackDetail = d
                            break
                        }
                    }
                    isLoadingDetail = false
                    if let fallbackDetail {
                        selectedDetail = fallbackDetail
                        playEpisode(detail: fallbackDetail, lineIdx: resumeLine, epIdx: resumeEp, seekSec: resumeSec)
                    } else {
                        let vName = item.vodName
                        let isCloudConfig = site.name.contains("云盘") ||
                            site.name.contains("配置") ||
                            site.api.lowercased().contains("config") ||
                            vName.contains("网盘") ||
                            vName.contains("登入") ||
                            vName.lowercased().contains("cookie") ||
                            vName.lowercased().contains("token") ||
                            vName.contains("清除")
                        if isCloudConfig {
                            if vName.contains("清除") && (vName.contains("阿里") || vName.contains("阿狸")) {
                                TvBoxCloudDriveAuthManager.shared.clearCredential(.ali)
                                alertMessage = "已清除阿里网盘登录凭证"
                            } else if vName.contains("清除") && vName.contains("夸") {
                                TvBoxCloudDriveAuthManager.shared.clearCredential(.quark)
                                alertMessage = "已清除夸克网盘登录凭证"
                            } else if vName.contains("清除") && (vName.contains("优") || vName.uppercased().contains("UC")) {
                                TvBoxCloudDriveAuthManager.shared.clearCredential(.uc)
                                alertMessage = "已清除UC网盘登录凭证"
                            } else if vName.contains("清除") && (vName.contains("百") || vName.contains("嘟")) {
                                TvBoxCloudDriveAuthManager.shared.clearCredential(.baidu)
                                alertMessage = "已清除百度网盘登录凭证"
                            } else {
                                showHomeCloudDriveSheet = true
                            }
                        } else {
                            alertMessage = "该站点暂不可用，请切换其他片源"
                        }
                    }
                }
            }
        }
    }

    private func isDirectMediaURL(_ urlStr: String) -> Bool {
        let lower = urlStr.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if lower.hasPrefix("file://") || lower.hasPrefix("/") { return true }
        let cleanPath = lower.split(separator: "?").first?.split(separator: "#").first.map(String.init) ?? lower
        let exts = [".m3u8", ".mp4", ".mkv", ".ts", ".mov", ".m4v", ".avi", ".flv", ".webm", ".3gp", ".mpg", ".mpeg"]
        return exts.contains { cleanPath.hasSuffix($0) || lower.contains("\($0)?") }
    }

    private func playEpisode(detail: VodDetail, lineIdx: Int, epIdx: Int, seekSec: Double, isAutoFailover: Bool = false) {
        triggerDailyWallBackgroundRefreshIfNeeded()
        guard !detail.playLines.isEmpty else { return }
        var safeLine = min(max(0, lineIdx), detail.playLines.count - 1)
        if !isAutoFailover && lineIdx == 0 && detail.playLines.count > 1 && detail.playLines[0].flag != "本地文件" {
            let curEps = detail.playLines[0].episodes
            let curUrl = curEps[min(max(0, epIdx), max(0, curEps.count - 1))].url
            if !isDirectMediaURL(curUrl) {
                if let directLine = detail.playLines.indices.first(where: { li in
                    let e = detail.playLines[li].episodes
                    guard !e.isEmpty else { return false }
                    return isDirectMediaURL(e[min(max(0, epIdx), e.count - 1)].url)
                }) {
                    safeLine = directLine
                }
            }
        }
        let eps = detail.playLines[safeLine].episodes
        guard !eps.isEmpty else { return }
        let safeEp = min(max(0, epIdx), eps.count - 1)
        let ep = eps[safeEp]

        if !isAutoFailover {
            userPaused = false
            triedLineIndices = [safeLine]
            triedSiteKeys.insert(detail.item.siteKey)
        } else {
            triedLineIndices.insert(safeLine)
            triedSiteKeys.insert(detail.item.siteKey)
        }

        let effectiveSeekSec: Double
        if !isAutoFailover && seekSec <= 0 {
            effectiveSeekSec = repo.findSavedEpisodePosition(vodName: detail.item.vodName, episodeName: ep.name, episodeIndex: safeEp)
        } else {
            effectiveSeekSec = seekSec
        }
        currentLineIndex = safeLine
        currentEpisodeIndex = safeEp
        initialSeekSec = effectiveSeekSec

        let token = UUID()
        activePlaybackToken = token
        failoverTask?.cancel()

        let raw = ep.url.trimmingCharacters(in: .whitespacesAndNewlines)
        if isDirectMediaURL(raw) {
            sniffingURL = nil
            loadStreamInPlayer(urlStr: raw, seekSec: effectiveSeekSec)
        } else {
            let prefix = parsedConfig?.parses.first(where: { $0.type == 0 || $0.type == 1 })?.url ?? activeSite?.playUrl ?? ""
            let target = (!prefix.isEmpty && !raw.hasPrefix(prefix)) ? "\(prefix)\(raw)" : raw
            player.pause()
            player.replaceCurrentItem(with: nil)
            isPlaying = false
            isBuffering = true
            resolvedStreamURL = ""
            sniffingURL = target
        }

        let isLocalFileUrl = raw.hasPrefix("file://") || raw.hasPrefix("/")
        if detail.item.siteKey != "__local__" && !isLocalFileUrl {
            scheduleFailoverWatchdog(token: token, detail: detail, epIdx: safeEp, seekSec: seekSec)
        }

        repo.saveHistory(TvBoxWatchHistory(
            siteKey: detail.item.siteKey, siteName: detail.item.siteName,
            vodId: detail.item.vodId, vodName: detail.item.vodName, vodPic: detail.item.vodPic,
            episodeName: ep.name, lineIndex: safeLine, episodeIndex: safeEp,
            positionSec: effectiveSeekSec, updatedAt: Date().timeIntervalSince1970
        ))

        if detail.item.siteKey == "__local__" || isLocalFileUrl {
            let cleanVod = detail.item.vodName.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
            let cleanEp = ep.name.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
            let ext = URL(string: ep.url)?.pathExtension.lowercased() ?? "mp4"
            let primaryKey = "\(cleanVod)_\(cleanEp).\(ext.isEmpty ? "mp4" : ext)"
            let keys = [primaryKey, "\(cleanVod)_\(cleanEp).mp4", "\(cleanVod)_\(cleanEp).ts", ep.name]
            let found = keys.map { danmakuMgr.loadLocalDanmaku(for: $0) }.first(where: { !$0.isEmpty }) ?? []
            danmakuComments = found
            danmakuLabel = found.isEmpty ? "" : "本地弹幕 (\(found.count)条)"
            isLoadingDanmaku = false
            if found.isEmpty {
                Task {
                    isLoadingDanmaku = true
                    let (lbl, comments) = await danmakuMgr.autoFetchDanmaku(
                        vodTitle: detail.item.vodName,
                        episodeName: ep.name,
                        episodeIndex: safeEp
                    )
                    if !comments.isEmpty {
                        danmakuMgr.saveLocalDanmaku(for: primaryKey, comments: comments)
                        danmakuComments = comments
                        danmakuLabel = lbl.isEmpty ? "本地弹幕 (\(comments.count)条)" : lbl
                    }
                    isLoadingDanmaku = false
                }
            }
            return
        }

        Task {
            isLoadingDanmaku = true
            danmakuComments = []
            danmakuLabel = ""
            let (lbl, comments) = await danmakuMgr.autoFetchDanmaku(
                vodTitle: detail.item.vodName,
                episodeName: ep.name,
                episodeIndex: safeEp
            )
            danmakuLabel = lbl
            danmakuComments = comments
            isLoadingDanmaku = false
        }
    }

    private func scheduleFailoverWatchdog(token: UUID, detail: VodDetail, epIdx: Int, seekSec: Double) {
        failoverTask = Task { @MainActor in
            for _ in 0..<30 {
                try? await Task.sleep(nanoseconds: 500_000_000)
                if Task.isCancelled || activePlaybackToken != token || selectedDetail == nil || userPaused { return }
                if player.timeControlStatus == .playing || player.currentTime().seconds > 0.4 {
                    return
                }
            }
            if Task.isCancelled || activePlaybackToken != token || selectedDetail == nil || userPaused { return }
            let durSec = player.currentItem?.duration.seconds ?? 0
            let hasDuration = durSec.isFinite && durSec > 0
            let hasBuffer = !(player.currentItem?.loadedTimeRanges.isEmpty ?? true)
            if hasDuration || hasBuffer {
                for _ in 0..<40 {
                    try? await Task.sleep(nanoseconds: 500_000_000)
                    if Task.isCancelled || activePlaybackToken != token || selectedDetail == nil || userPaused { return }
                    if player.timeControlStatus == .playing || player.currentTime().seconds > 0.4 {
                        return
                    }
                }
            }
            guard !Task.isCancelled, activePlaybackToken == token, selectedDetail != nil else { return }

            // 1. 优先切换本站点下一可用线路（优先直连线路）
            let untriedLines = detail.playLines.indices.filter { !triedLineIndices.contains($0) }
            if let nextLine = untriedLines.first(where: { li in
                let eps = detail.playLines[li].episodes
                guard !eps.isEmpty else { return false }
                return isDirectMediaURL(eps[min(max(0, epIdx), eps.count - 1)].url)
            }) ?? untriedLines.first {
                alertMessage = "当前线路加载超时，自动切换线路 \(nextLine + 1)"
                playEpisode(detail: detail, lineIdx: nextLine, epIdx: epIdx, seekSec: seekSec, isAutoFailover: true)
                return
            }

            // 2. 线路均不可用 -> 自动切换当前搜索/站内同片名其他站点
            let title = detail.item.vodName.trimmingCharacters(in: .whitespacesAndNewlines)
            var siteCandidates = searchResultItems.filter {
                $0.vodName.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(title) == .orderedSame && !triedSiteKeys.contains($0.siteKey)
            }
            if siteCandidates.isEmpty {
                let httpSites = await repo.collectHttpDirectSites(currentSites: parsedConfig?.sites ?? [])
                let found = await repo.searchSitesConcurrently(sites: Array(httpSites.prefix(24)), keyword: title)
                siteCandidates = found.filter {
                    $0.vodName.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(title) == .orderedSame && !triedSiteKeys.contains($0.siteKey)
                }
            }
            for cand in siteCandidates.prefix(4) {
                triedSiteKeys.insert(cand.siteKey)
                let candSite = parsedConfig?.sites.first(where: { $0.key == cand.siteKey })
                    ?? knownSitesByKey[cand.siteKey]
                    ?? TvBoxRepository.builtinDirectCmsSites.first(where: { $0.key == cand.siteKey })
                if let candSite,
                   let nextDetail = try? await repo.fetchVodDetail(site: candSite, vodId: cand.vodId),
                   !nextDetail.playLines.isEmpty {
                    guard !Task.isCancelled, activePlaybackToken == token, selectedDetail != nil else { return }
                    triedLineIndices = []
                    selectedDetail = nextDetail
                    alertMessage = "当前站点加载较慢，已切换「\(cand.siteName.isEmpty ? cand.siteKey : cand.siteName)」"
                    playEpisode(detail: nextDetail, lineIdx: 0, epIdx: epIdx, seekSec: seekSec, isAutoFailover: true)
                    return
                }
            }

            // 3. 站内站点均不可用 -> 自动切换其他订阅源（含多仓子仓）
            for sub in repo.subscriptions where !triedSubIds.contains(sub.id) {
                triedSubIds.insert(sub.id)
                if let cfg = try? await repo.loadConfig(sub: sub) {
                    var candidateConfigs: [(String, TvBoxParsedConfig)] = []
                    if !cfg.sites.isEmpty { candidateConfigs.append((sub.name, cfg)) }
                    for r in cfg.repos.prefix(4) {
                        if let inner = try? await repo.loadConfig(sub: sub, overrideURL: r.url), !inner.sites.isEmpty {
                            candidateConfigs.append(("\(sub.name)·\(r.name)", inner))
                        }
                    }
                    for (label, subCfg) in candidateConfigs {
                        let subSites = subCfg.sites.filter { $0.isHttpDirectSupported && $0.searchable && !triedSiteKeys.contains($0.key) }
                        if subSites.isEmpty { continue }
                        let found = await repo.searchSitesConcurrently(sites: Array(subSites.prefix(20)), keyword: title)
                            .filter { $0.vodName.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(title) == .orderedSame }
                        for cand in found.prefix(3) {
                            triedSiteKeys.insert(cand.siteKey)
                            if let candSite = subSites.first(where: { $0.key == cand.siteKey }),
                               let nextDetail = try? await repo.fetchVodDetail(site: candSite, vodId: cand.vodId),
                               !nextDetail.playLines.isEmpty {
                                guard !Task.isCancelled, activePlaybackToken == token, selectedDetail != nil else { return }
                                knownSitesByKey[candSite.key] = candSite
                                triedLineIndices = []
                                selectedDetail = nextDetail
                                alertMessage = "已自动切换片源「\(label)」"
                                playEpisode(detail: nextDetail, lineIdx: 0, epIdx: epIdx, seekSec: seekSec, isAutoFailover: true)
                                return
                            }
                        }
                    }
                }
            }
        }
    }

    private func sortSourceCandidatesBySpeed(_ items: [VodItem]) -> [VodItem] {
        items.sorted { a, b in
            let sa = a.speedKbps > 0 ? a.speedKbps : -1.0
            let sb = b.speedKbps > 0 ? b.speedKbps : -1.0
            if abs(sa - sb) > 0.01 { return sa > sb }
            let la = a.latencyMs > 0 ? a.latencyMs : Int.max
            let lb = b.latencyMs > 0 ? b.latencyMs : Int.max
            return la < lb
        }
    }

    private func openFullscreenSourcePicker(detail: VodDetail) {
        let title = detail.item.vodName
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let existing = searchResultItems.filter {
            $0.vodName.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(cleanTitle) == .orderedSame && $0.siteKey != "__douban_hot__"
        }
        let curEpCount = detail.playLines.map { $0.episodes.count }.max() ?? detail.item.episodeCount
        var curItemWithEp = detail.item
        if curEpCount > 0 { curItemWithEp.episodeCount = curEpCount }
        var initialList = sortSourceCandidatesBySpeed(existing)
        if !initialList.contains(where: { $0.siteKey == detail.item.siteKey && $0.vodId == detail.item.vodId }) {
            initialList.insert(curItemWithEp, at: 0)
        }
        fullscreenSourceCandidates = initialList
        showFullscreenSourcePicker = true
        Task {
            await refreshFullscreenSourcePicker(detail: detail)
        }
    }

    @MainActor
    private func refreshFullscreenSourcePicker(detail: VodDetail) async {
        guard !isLoadingFullscreenSources else { return }
        isLoadingFullscreenSources = true
        let title = detail.item.vodName
        let httpSites = await repo.collectHttpDirectSites(currentSites: parsedConfig?.sites ?? [])
        for s in httpSites { knownSitesByKey[s.key] = s; knownSitesByApi[s.effectiveApi] = s }
        let searched = await repo.searchSitesConcurrently(sites: httpSites, keyword: title)
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let exact = searched.filter {
            $0.vodName.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(cleanTitle) == .orderedSame
        }
        let probed = await repo.probeSearchResultsMetrics(items: exact, sites: httpSites, keyword: title)
        let curEpCount = detail.playLines.map { $0.episodes.count }.max() ?? detail.item.episodeCount
        var curItemWithEp = detail.item
        if curEpCount > 0 { curItemWithEp.episodeCount = curEpCount }
        var merged = probed
        if !merged.contains(where: { $0.siteKey == detail.item.siteKey && $0.vodId == detail.item.vodId }) {
            merged.insert(curItemWithEp, at: 0)
        }
        fullscreenSourceCandidates = sortSourceCandidatesBySpeed(merged)
        isLoadingFullscreenSources = false
    }

    private func switchToSourceCandidate(_ cand: VodItem, currentEp: Int, keepSec: Double) {
        Task {
            isLoadingDetail = true
            let site = (!cand.siteApi.isEmpty ? (
                parsedConfig?.sites.first(where: { $0.effectiveApi == cand.siteApi })
                    ?? knownSitesByApi[cand.siteApi]
                    ?? TvBoxRepository.builtinDirectCmsSites.first(where: { $0.effectiveApi == cand.siteApi })
            ) : nil)
                ?? parsedConfig?.sites.first(where: { $0.key == cand.siteKey })
                ?? knownSitesByKey[cand.siteKey]
                ?? TvBoxRepository.builtinDirectCmsSites.first(where: { $0.key == cand.siteKey })
            guard let site,
                  let nextDetail = try? await repo.fetchVodDetail(site: site, vodId: cand.vodId),
                  !nextDetail.playLines.isEmpty else {
                isLoadingDetail = false
                alertMessage = "切换片源失败，请尝试其他源"
                return
            }
            isLoadingDetail = false
            triedLineIndices = []
            triedSiteKeys.insert(cand.siteKey)
            selectedDetail = nextDetail
            playEpisode(detail: nextDetail, lineIdx: 0, epIdx: currentEp, seekSec: keepSec)
        }
    }

    private func loadStreamInPlayer(urlStr: String, seekSec: Double) {
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
        try? AVAudioSession.sharedInstance().setActive(true)
        player.isMuted = false
        player.volume = 1.0
        let trimmed = urlStr.trimmingCharacters(in: .whitespacesAndNewlines)
        resolvedStreamURL = trimmed
        let parsedUrl: URL? = trimmed.hasPrefix("/") ? URL(fileURLWithPath: trimmed) : URL(string: trimmed)
        guard let url = parsedUrl else { return }
        if url.isFileURL && url.pathExtension.lowercased() == "ts" {
            let token = activePlaybackToken
            Task { @MainActor in
                guard let hlsURL = await LocalTsHlsServer.shared.url(for: url),
                      activePlaybackToken == token else { return }
                let asset = AVURLAsset(url: hlsURL)
                let item = AVPlayerItem(asset: asset)
                item.preferredForwardBufferDuration = 12.0
                item.canUseNetworkResourcesForLiveStreamingWhilePaused = false
                player.automaticallyWaitsToMinimizeStalling = true
                player.replaceCurrentItem(with: item)
                var waitedMs = 0
                while item.status == .unknown && waitedMs < 3500 && activePlaybackToken == token {
                    try? await Task.sleep(nanoseconds: 50_000_000)
                    waitedMs += 50
                }
                guard activePlaybackToken == token else { return }
                if item.status != .readyToPlay {
                    isRetryingLocalPlayback = true
                    defer { isRetryingLocalPlayback = false }
                    await LocalTsHlsServer.shared.resetServer()
                    if let retryURL = await LocalTsHlsServer.shared.url(for: url), activePlaybackToken == token {
                        let retryItem = AVPlayerItem(asset: AVURLAsset(url: retryURL))
                        retryItem.preferredForwardBufferDuration = 12.0
                        retryItem.canUseNetworkResourcesForLiveStreamingWhilePaused = false
                        player.replaceCurrentItem(with: retryItem)
                        var retryMs = 0
                        while retryItem.status == .unknown && retryMs < 3500 && activePlaybackToken == token {
                            try? await Task.sleep(nanoseconds: 50_000_000)
                            retryMs += 50
                        }
                    }
                }
                guard activePlaybackToken == token else { return }
                if seekSec > 0 && player.currentItem?.status == .readyToPlay {
                    await player.seek(to: CMTime(seconds: seekSec, preferredTimescale: 600))
                }
                if !userPaused && player.currentItem?.status != .failed {
                    player.play()
                    if playbackRate != 1.0 {
                        player.rate = playbackRate
                    }
                }
            }
            return
        }
        let asset: AVURLAsset
        if url.isFileURL {
            asset = AVURLAsset(url: url)
        } else {
            let headers = ["User-Agent": "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148"]
            asset = AVURLAsset(url: url, options: ["AVURLAssetHTTPHeaderFieldsKey": headers])
        }
        let item = AVPlayerItem(asset: asset)
        if url.isFileURL {
            item.preferredForwardBufferDuration = 0
            item.canUseNetworkResourcesForLiveStreamingWhilePaused = false
            player.automaticallyWaitsToMinimizeStalling = false
        } else {
            item.preferredForwardBufferDuration = 600.0
            item.canUseNetworkResourcesForLiveStreamingWhilePaused = true
            player.automaticallyWaitsToMinimizeStalling = true
        }
        player.replaceCurrentItem(with: item)
        if url.isFileURL {
            let token = activePlaybackToken
            Task { @MainActor in
                var waitedMs = 0
                while item.status == .unknown && waitedMs < 3500 && activePlaybackToken == token {
                    try? await Task.sleep(nanoseconds: 50_000_000)
                    waitedMs += 50
                }
                guard activePlaybackToken == token else { return }
                if seekSec > 0 && item.status == .readyToPlay {
                    await player.seek(to: CMTime(seconds: seekSec, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
                }
                if !userPaused && item.status != .failed {
                    player.playImmediately(atRate: playbackRate)
                }
            }
        } else if seekSec > 0 {
            player.seek(to: CMTime(seconds: seekSec, preferredTimescale: 600)) { _ in
                DispatchQueue.main.async {
                    if !self.userPaused {
                        self.player.playImmediately(atRate: self.playbackRate)
                    }
                }
            }
        } else if !userPaused {
            player.play()
            player.playImmediately(atRate: playbackRate)
        }
    }

    private func formatSec(_ sec: Double) -> String {
        guard sec.isFinite && sec >= 0 else { return "00:00" }
        let total = Int(sec)
        let h = total / 3600
        let m = (total % 3600) / 60
        let s = total % 60
        return h > 0 ? String(format: "%d:%02d:%02d", h, m, s) : String(format: "%02d:%02d", m, s)
    }
}

private struct TvBoxAVPlayerSurface: UIViewRepresentable {
    let player: AVPlayer
    var videoGravity: AVLayerVideoGravity = .resizeAspect

    func makeUIView(context: Context) -> PlayerContainerView {
        let view = PlayerContainerView()
        view.playerLayer.player = player
        view.playerLayer.videoGravity = videoGravity
        return view
    }

    func updateUIView(_ uiView: PlayerContainerView, context: Context) {
        if uiView.playerLayer.player !== player {
            uiView.playerLayer.player = player
        }
        if uiView.playerLayer.videoGravity != videoGravity {
            uiView.playerLayer.videoGravity = videoGravity
        }
    }

    final class PlayerContainerView: UIView {
        override static var layerClass: AnyClass { AVPlayerLayer.self }
        var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
    }
}

struct TvBoxDanmakuCanvasView: UIViewRepresentable {
    let comments: [DanmakuComment]
    let currentTimeSec: Double
    let settings: DanmakuSettings
    var isPlaying: Bool = true
    var playbackRate: Float = 1.0

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> UIView {
        let v = UIView()
        v.backgroundColor = .clear
        v.isUserInteractionEnabled = false
        v.clipsToBounds = true
        context.coordinator.attach(to: v)
        return v
    }

    func updateUIView(_ uiView: UIView, context: Context) {
        context.coordinator.update(
            comments: comments,
            currentTimeSec: currentTimeSec,
            settings: settings,
            isPlaying: isPlaying,
            playbackRate: playbackRate
        )
    }

    static func dismantleUIView(_ uiView: UIView, coordinator: Coordinator) {
        coordinator.stop()
    }

    final class Coordinator: NSObject {
        private weak var hostView: UIView?
        private var displayLink: CADisplayLink?
        private var activeLayers: [Int: CATextLayer] = [:]
        private var freePool: [CATextLayer] = []
        private var widthCache: [Int: CGFloat] = [:]
        private var assignedTracks: [Int] = []
        private var layoutSignature: String = ""
        private var comments: [DanmakuComment] = []
        private var settings = DanmakuSettings()
        private var isPlaying = true
        private var playbackRate: Float = 1.0
        private var smoothSec: Double = 0
        private var lastTickTime: CFTimeInterval = 0
        private var cachedFontSize: CGFloat = 0
        private var lastObservedTimeSec: Double = -1
        private var lastTimeChangedAt: CFTimeInterval = 0

        func attach(to view: UIView) {
            self.hostView = view
            let dl = CADisplayLink(target: self, selector: #selector(onFrame(_:)))
            if #available(iOS 15.0, *) {
                dl.preferredFrameRateRange = CAFrameRateRange(minimum: 30, maximum: 60, preferred: 60)
            }
            dl.add(to: .main, forMode: .common)
            self.displayLink = dl
        }

        func stop() {
            displayLink?.invalidate()
            displayLink = nil
            activeLayers.values.forEach { $0.removeFromSuperlayer() }
            freePool.forEach { $0.removeFromSuperlayer() }
            activeLayers.removeAll()
            freePool.removeAll()
        }

        func update(
            comments: [DanmakuComment],
            currentTimeSec: Double,
            settings: DanmakuSettings,
            isPlaying: Bool,
            playbackRate: Float
        ) {
            if self.comments.count != comments.count || abs(self.cachedFontSize - CGFloat(settings.fontSize)) > 0.1 {
                widthCache.removeAll(keepingCapacity: true)
                cachedFontSize = CGFloat(settings.fontSize)
                layoutSignature = ""
                recycleAllActive()
            }
            self.comments = comments
            self.settings = settings
            self.isPlaying = isPlaying
            self.playbackRate = playbackRate
            if abs(currentTimeSec - lastObservedTimeSec) > 0.001 {
                lastObservedTimeSec = currentTimeSec
                lastTimeChangedAt = CACurrentMediaTime()
            }
            if abs(currentTimeSec - smoothSec) > max(0.8, 0.45 * abs(Double(playbackRate))) || (!isPlaying && playbackRate >= 0) {
                smoothSec = currentTimeSec
            }
            renderFrame()
        }

        @objc private func onFrame(_ dl: CADisplayLink) {
            let now = dl.timestamp
            if lastTickTime == 0 {
                lastTickTime = now
                return
            }
            let dt = min(max(now - lastTickTime, 0), 0.1)
            lastTickTime = now
            if isPlaying || playbackRate < 0 {
                let isStale = playbackRate >= 0 && lastTimeChangedAt > 0 && (CACurrentMediaTime() - lastTimeChangedAt) > 0.5
                if !isStale {
                    smoothSec = max(0, smoothSec + dt * Double(playbackRate))
                }
                renderFrame()
            }
        }

        private func acquireLayer(in host: UIView) -> CATextLayer {
            if let reused = freePool.popLast() {
                return reused
            }
            let layer = CATextLayer()
            layer.contentsScale = UIScreen.main.scale
            layer.alignmentMode = .left
            layer.anchorPoint = .zero
            layer.shadowColor = UIColor.black.cgColor
            layer.shadowOffset = CGSize(width: 1, height: 1)
            layer.shadowRadius = 1.5
            layer.shadowOpacity = 0.85
            layer.isHidden = true
            host.layer.addSublayer(layer)
            return layer
        }

        private func recycleAllActive() {
            for (_, layer) in activeLayers {
                layer.isHidden = true
                freePool.append(layer)
            }
            activeLayers.removeAll(keepingCapacity: true)
        }

        private func measureWidth(for idx: Int, text: String, font: UIFont) -> CGFloat {
            if let cached = widthCache[idx] { return cached }
            let w = ceil((text as NSString).size(withAttributes: [.font: font]).width)
            widthCache[idx] = w
            return w
        }

        private func ensureAssignedTracks(size: CGSize, scrollDuration: Double, fixedDuration: Double, maxTracks: Int, halfTracks: Int, uiFont: UIFont) {
            let sig = "\(comments.count)|\(Int(size.width))|\(maxTracks)|\(settings.preventOverlap)|\(Int(settings.speedFactor * 10))"
            if sig == layoutSignature && assignedTracks.count == comments.count { return }
            layoutSignature = sig
            var tracks = [Int](repeating: -1, count: comments.count)
            var trackTailClearT = [Double](repeating: -.greatestFiniteMagnitude, count: maxTracks)
            var trackExitT = [Double](repeating: -.greatestFiniteMagnitude, count: maxTracks)
            var topFreeAt = [Double](repeating: -.greatestFiniteMagnitude, count: halfTracks)
            var bottomFreeAt = [Double](repeating: -.greatestFiniteMagnitude, count: halfTracks)

            for i in 0..<comments.count {
                let c = comments[i]
                let tw = measureWidth(for: i, text: c.text, font: uiFont)
                if c.mode == 5 {
                    var chosen = -1
                    if settings.preventOverlap {
                        for t in 0..<halfTracks where c.timeSec >= topFreeAt[t] { chosen = t; break }
                    } else {
                        chosen = i % halfTracks
                    }
                    if chosen >= 0 {
                        topFreeAt[chosen] = c.timeSec + fixedDuration
                        tracks[i] = chosen
                    }
                } else if c.mode == 4 {
                    var chosen = -1
                    if settings.preventOverlap {
                        for t in 0..<halfTracks where c.timeSec >= bottomFreeAt[t] { chosen = t; break }
                    } else {
                        chosen = i % halfTracks
                    }
                    if chosen >= 0 {
                        bottomFreeAt[chosen] = c.timeSec + fixedDuration
                        tracks[i] = chosen
                    }
                } else {
                    let v = (Double(size.width) + Double(tw) + 32.0) / scrollDuration
                    let tailClearT = c.timeSec + (Double(tw) + 18.0) / v
                    let exitT = c.timeSec + scrollDuration
                    var chosen = -1
                    if settings.preventOverlap {
                        for t in 0..<maxTracks where c.timeSec >= trackTailClearT[t] && exitT >= trackExitT[t] {
                            chosen = t
                            break
                        }
                    } else {
                        chosen = i % maxTracks
                    }
                    if chosen >= 0 {
                        trackTailClearT[chosen] = tailClearT
                        trackExitT[chosen] = exitT
                        tracks[i] = chosen
                    }
                }
            }
            assignedTracks = tracks
        }

        private func renderFrame() {
            guard let host = hostView else { return }
            let size = host.bounds.size
            guard size.width > 0, size.height > 0, !comments.isEmpty else {
                recycleAllActive()
                return
            }

            let curSec = smoothSec + settings.offsetSec
            let scrollDuration = 7.0 / max(settings.speedFactor, 0.1)
            let fixedDuration = 4.0
            let fontPt = CGFloat(settings.fontSize)
            let lineHeight = fontPt + 8
            let usableHeight = size.height * CGFloat(settings.areaFraction)
            let maxTracks = max(2, Int(usableHeight / lineHeight))
            let halfTracks = max(1, maxTracks / 2)
            let effectiveMaxCount = settings.maxCount > 0 ? settings.maxCount : min(48, max(12, maxTracks * 3))
            let uiFont = UIFont.systemFont(ofSize: fontPt, weight: .semibold)
            let textHeight = ceil(uiFont.lineHeight)

            ensureAssignedTracks(size: size, scrollDuration: scrollDuration, fixedDuration: fixedDuration, maxTracks: maxTracks, halfTracks: halfTracks, uiFont: uiFont)

            let minT = curSec - max(scrollDuration, fixedDuration)
            var l = 0
            var r = comments.count
            while l < r {
                let m = (l + r) / 2
                if comments[m].timeSec < minT { l = m + 1 } else { r = m }
            }

            var hiL = l
            var hiR = comments.count
            while hiL < hiR {
                let m = (hiL + hiR) / 2
                if comments[m].timeSec <= curSec + 0.1 { hiL = m + 1 } else { hiR = m }
            }
            let endIdx = hiL - 1

            var nextIndices: [Int] = []
            var nextSet = Set<Int>()

            // 1. 保留所有已在屏幕上的弹幕，直到完全飘出屏幕左侧（age > maxAge）才回收
            for idx in activeLayers.keys.sorted() where idx >= 0 && idx < comments.count && idx < assignedTracks.count {
                if assignedTracks[idx] >= 0 {
                    let c = comments[idx]
                    let maxAge = (c.mode == 4 || c.mode == 5) ? fixedDuration : scrollDuration
                    let age = curSec - c.timeSec
                    if age >= 0 && age <= maxAge {
                        nextIndices.append(idx)
                        nextSet.insert(idx)
                    }
                }
            }

            // 2. 仅对新入场弹幕应用同屏上限，绝不中途淘汰已在屏幕上的弹幕
            if endIdx >= l {
                var i = endIdx
                while i >= l && nextIndices.count < effectiveMaxCount {
                    if !nextSet.contains(i) && i < assignedTracks.count && assignedTracks[i] >= 0 {
                        let c = comments[i]
                        let isFixed = (c.mode == 4 || c.mode == 5)
                        let entryWindow: CGFloat = isFixed ? 0.8 : 0.45
                        let age = curSec - c.timeSec
                        if age >= 0 && age <= entryWindow {
                            nextIndices.append(i)
                            nextSet.insert(i)
                        }
                    }
                    i -= 1
                }
            }

            if nextIndices.isEmpty {
                recycleAllActive()
                return
            }
            CATransaction.begin()
            CATransaction.setDisableActions(true)

            for (idx, layer) in activeLayers where !nextSet.contains(idx) {
                layer.isHidden = true
                freePool.append(layer)
                activeLayers.removeValue(forKey: idx)
            }

            for idx in nextIndices {
                let c = comments[idx]
                let track = assignedTracks[idx]
                let maxAge = (c.mode == 4 || c.mode == 5) ? fixedDuration : scrollDuration
                let age = curSec - c.timeSec
                let tw = measureWidth(for: idx, text: c.text, font: uiFont)

                let targetX: CGFloat
                let targetY: CGFloat
                if c.mode == 5 {
                    targetX = (size.width - tw) * 0.5
                    targetY = CGFloat(track) * lineHeight + 8
                } else if c.mode == 4 {
                    targetX = (size.width - tw) * 0.5
                    targetY = size.height - CGFloat(track) * lineHeight - textHeight - 12
                } else {
                    let progress = min(max(age / scrollDuration, 0), 1)
                    targetX = size.width - CGFloat(progress) * (size.width + tw + 32)
                    targetY = CGFloat(track) * lineHeight + 8
                }

                if let existing = activeLayers[idx] {
                    existing.position = CGPoint(x: targetX, y: targetY)
                    existing.isHidden = false
                } else {
                    let layer = acquireLayer(in: host)
                    layer.string = c.text
                    layer.font = uiFont
                    layer.fontSize = fontPt
                    layer.foregroundColor = UIColor(
                        red: CGFloat((c.colorInt >> 16) & 0xFF) / 255.0,
                        green: CGFloat((c.colorInt >> 8) & 0xFF) / 255.0,
                        blue: CGFloat(c.colorInt & 0xFF) / 255.0,
                        alpha: CGFloat(settings.opacity)
                    ).cgColor
                    layer.shadowOpacity = Float(0.85 * settings.opacity)
                    layer.bounds = CGRect(x: 0, y: 0, width: tw + 4, height: textHeight + 2)
                    layer.position = CGPoint(x: targetX, y: targetY)
                    layer.isHidden = false
                    activeLayers[idx] = layer
                }
            }

            CATransaction.commit()
        }
    }
}

private struct TvBoxSnifferWebView: UIViewRepresentable {
    let targetURL: String
    let onMediaFound: (String) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onMediaFound: onMediaFound) }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.mediaTypesRequiringUserActionForPlayback = []
        let js = """
        (function() {
            if (window.__joolsTvSniffed) return;
            window.__joolsTvSniffed = true;
            function checkUrl(u) {
                if (!u || typeof u !== 'string') return;
                var l = u.toLowerCase();
                if (l.indexOf('.m3u8') !== -1 || l.indexOf('.mp4') !== -1 || l.indexOf('.flv') !== -1) {
                    try { window.webkit.messageHandlers.joolsSniff.postMessage(u); } catch(e) {}
                }
            }
            var origOpen = XMLHttpRequest.prototype.open;
            XMLHttpRequest.prototype.open = function(m, u) {
                checkUrl(u);
                return origOpen.apply(this, arguments);
            };
            var origFetch = window.fetch;
            if (origFetch) {
                window.fetch = function(input) {
                    var u = typeof input === 'string' ? input : (input && input.url);
                    checkUrl(u);
                    return origFetch.apply(this, arguments);
                };
            }
            setInterval(function() {
                document.querySelectorAll('video, source').forEach(function(el) {
                    checkUrl(el.currentSrc || el.src);
                });
                if (performance && performance.getEntriesByType) {
                    performance.getEntriesByType('resource').forEach(function(r) { checkUrl(r.name); });
                }
            }, 700);
        })();
        """
        let script = WKUserScript(source: js, injectionTime: .atDocumentStart, forMainFrameOnly: false)
        config.userContentController.addUserScript(script)
        config.userContentController.add(context.coordinator, name: "joolsSniff")
        let wv = WKWebView(frame: .zero, configuration: config)
        wv.navigationDelegate = context.coordinator
        if let u = URL(string: targetURL) { wv.load(URLRequest(url: u)) }
        return wv
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}

    final class Coordinator: NSObject, WKNavigationDelegate, WKScriptMessageHandler {
        let onMediaFound: (String) -> Void
        private var reported = false
        init(onMediaFound: @escaping (String) -> Void) { self.onMediaFound = onMediaFound }

        private func emit(_ u: String) {
            guard !reported else { return }
            let lower = u.lowercased()
            if lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains(".flv") {
                reported = true
                DispatchQueue.main.async { self.onMediaFound(u) }
            }
        }

        func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
            if let s = message.body as? String { emit(s) }
        }

        func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            if let u = navigationAction.request.url?.absoluteString { emit(u) }
            decisionHandler(.allow)
        }
    }
}

private struct TvBoxSettingsSheet: View {
    @ObservedObject var repo: TvBoxRepository
    @ObservedObject var danmakuMgr: TvBoxDanmakuManager
    let onSelectSub: (TvBoxSubscription) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var tab = 0
    @State private var showEditor = false
    @State private var editingId: String? = nil
    @State private var draftName = ""
    @State private var draftURL = ""
    @State private var showCloudDriveLogin = false
    @State private var cloudLoggedCount = TvBoxCloudDriveAuthManager.shared.loggedInCount()
    @State private var maxConcurrentDownloads = BrowserDownloadManager.shared.maxConcurrentDownloads
    @State private var updatingSubIds: Set<String> = []
    @State private var subUpdateNotes: [String: String] = [:]
    @State private var showOrganizeSheet = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 10) {
                Picker("", selection: $tab) {
                    Text("影视源 (\(repo.subscriptions.count))").tag(0)
                    Text("弹幕源 (\(danmakuMgr.sources.count))").tag(1)
                    Text("通用设置").tag(2)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)

                if tab == 0 {
                    HStack(spacing: 10) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("长按条目可拖动排序")
                                .font(.system(size: 11.5))
                                .foregroundColor(.secondary)
                                .lineLimit(1)
                            if repo.organizeState.isRunning {
                                Text("全部更新中 \(repo.organizeState.completedSteps)/\(repo.organizeState.totalSteps) · 已整合 \(repo.organizeState.collectedSiteCount) 站")
                                    .font(.system(size: 11))
                                    .foregroundColor(.accentColor)
                                    .lineLimit(1)
                            } else if repo.organizeState.hasRun {
                                Text("上次整理：共 \(repo.organizeState.collectedSiteCount) 个可搜站点")
                                    .font(.system(size: 11))
                                    .foregroundColor(.secondary)
                                    .lineLimit(1)
                            }
                        }
                        Spacer()
                        Button {
                            if !repo.organizeState.isRunning && !repo.organizeState.hasRun {
                                repo.startOrganizeAllSubscriptions()
                            }
                            showOrganizeSheet = true
                        } label: {
                            HStack(spacing: 4) {
                                if repo.organizeState.isRunning {
                                    ProgressView()
                                        .scaleEffect(0.65)
                                }
                                Text(repo.organizeState.isRunning ? "整理中" : "整理")
                                    .font(.system(size: 12.5, weight: .medium))
                                    .lineLimit(1)
                            }
                        }
                        .buttonStyle(.bordered)
                        .fixedSize(horizontal: true, vertical: false)

                        Button {
                            repo.startOrganizeAllSubscriptions(forceRestart: true)
                        } label: {
                            HStack(spacing: 4) {
                                if repo.organizeState.isRunning {
                                    ProgressView()
                                        .scaleEffect(0.65)
                                }
                                Text(repo.organizeState.isRunning ? "更新中" : "全部更新")
                                    .font(.system(size: 12.5, weight: .medium))
                                    .lineLimit(1)
                            }
                        }
                        .buttonStyle(.bordered)
                        .disabled(repo.organizeState.isRunning)
                    }
                    .padding(.horizontal)

                    List {
                        ForEach(repo.subscriptions) { sub in
                            HStack(spacing: 10) {
                                Button {
                                    onSelectSub(sub)
                                } label: {
                                    HStack {
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(sub.name).font(.system(size: 14, weight: .semibold)).foregroundColor(.primary)
                                            Text(sub.url).font(.system(size: 11.5)).foregroundColor(.secondary).lineLimit(1)
                                            if let note = subUpdateNotes[sub.id] {
                                                Text(note)
                                                    .font(.system(size: 11))
                                                    .foregroundColor(note.contains("失败") ? .red : .accentColor)
                                                    .lineLimit(1)
                                            }
                                        }
                                        Spacer()
                                        if sub.id == repo.activeSubscriptionId {
                                            Image(systemName: "checkmark.circle.fill").foregroundColor(.accentColor)
                                        }
                                    }
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)

                                let isRowUpdating = updatingSubIds.contains(sub.id)
                                Button {
                                    guard !isRowUpdating else { return }
                                    updatingSubIds.insert(sub.id)
                                    subUpdateNotes[sub.id] = "正在更新..."
                                    Task {
                                        let res = await repo.refreshSingleSubscription(sub)
                                        updatingSubIds.remove(sub.id)
                                        switch res {
                                        case .success(let cnt):
                                            subUpdateNotes[sub.id] = "已更新 · \(cnt) 站"
                                            if sub.id == repo.activeSubscriptionId {
                                                onSelectSub(sub)
                                            }
                                        case .failure:
                                            subUpdateNotes[sub.id] = "更新失败，请检查地址或网络"
                                        }
                                    }
                                } label: {
                                    if isRowUpdating {
                                        ProgressView()
                                            .scaleEffect(0.7)
                                    } else {
                                        Text("更新")
                                            .font(.system(size: 12, weight: .medium))
                                            .foregroundColor(.accentColor)
                                            .lineLimit(1)
                                    }
                                }
                                .buttonStyle(.bordered)
                                .controlSize(.mini)
                                .disabled(isRowUpdating)

                                if !sub.isPreset {
                                    Button {
                                        editingId = sub.id
                                        draftName = sub.name
                                        draftURL = sub.url
                                        showEditor = true
                                    } label: {
                                        Image(systemName: "pencil")
                                            .font(.system(size: 14))
                                            .foregroundColor(.secondary)
                                    }
                                    .buttonStyle(.plain)

                                    Button {
                                        repo.deleteSubscription(sub.id)
                                        Task { _ = await repo.syncMergedSitePoolInBackground(forceRefreshSubs: true) }
                                    } label: {
                                        Image(systemName: "trash")
                                            .font(.system(size: 14))
                                            .foregroundColor(.red.opacity(0.85))
                                            .padding(.leading, 2)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .swipeActions(edge: .trailing) {
                                if !sub.isPreset {
                                    Button("删除", role: .destructive) {
                                        repo.deleteSubscription(sub.id)
                                        Task { _ = await repo.syncMergedSitePoolInBackground(forceRefreshSubs: true) }
                                    }
                                    Button("编辑") {
                                        editingId = sub.id
                                        draftName = sub.name
                                        draftURL = sub.url
                                        showEditor = true
                                    }
                                    .tint(.blue)
                                }
                            }
                        }
                        .onMove { from, to in
                            repo.moveSubscriptions(fromOffsets: from, toOffset: to)
                        }
                    }
                    .listStyle(.insetGrouped)
                } else if tab == 2 {
                    Form {
                        Section {
                            Button {
                                showCloudDriveLogin = true
                            } label: {
                                HStack {
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text("网盘扫码登录")
                                            .font(.system(size: 15, weight: .semibold))
                                            .foregroundColor(.primary)
                                        Text("已登录 \(cloudLoggedCount)/4 个网盘（阿里 · 夸克 · UC · 百度）")
                                            .font(.system(size: 12))
                                            .foregroundColor(.secondary)
                                    }
                                    Spacer()
                                    Image(systemName: "chevron.right")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(.secondary)
                                }
                            }
                        } header: {
                            Text("网盘账号")
                        }

                        Section {
                            VStack(alignment: .leading, spacing: 8) {
                                HStack {
                                    Text("多线程并发搜索")
                                        .font(.system(size: 14.5, weight: .semibold))
                                    Spacer()
                                    Text("\(repo.searchThreads) 线程")
                                        .font(.system(size: 13.5, weight: .bold))
                                        .foregroundColor(.accentColor)
                                }
                                Slider(
                                    value: Binding(
                                        get: { Double(repo.searchThreads) },
                                        set: { repo.setSearchThreads(Int($0.rounded())) }
                                    ),
                                    in: 1...64,
                                    step: 1
                                )
                                Stepper(
                                    "微调线程数：\(repo.searchThreads)",
                                    value: Binding(
                                        get: { repo.searchThreads },
                                        set: { repo.setSearchThreads($0) }
                                    ),
                                    in: 1...64
                                )
                                .font(.system(size: 13))
                            }
                        } header: {
                            Text("搜索性能")
                        } footer: {
                            Text("同时并发搜索多个影视站点，线程越高搜索越快（范围 1 ~ 64，默认 16）。")
                        }

                        Section {
                            VStack(alignment: .leading, spacing: 8) {
                                HStack {
                                    Text("下载线程")
                                        .font(.system(size: 14.5, weight: .semibold))
                                    Spacer()
                                    Text("\(repo.downloadThreads) 线程")
                                        .font(.system(size: 13.5, weight: .bold))
                                        .foregroundColor(.accentColor)
                                }
                                Slider(
                                    value: Binding(
                                        get: { Double(repo.downloadThreads) },
                                        set: { repo.setDownloadThreads(Int($0.rounded())) }
                                    ),
                                    in: 1...16,
                                    step: 1
                                )
                                Stepper(
                                    "微调线程数：\(repo.downloadThreads)",
                                    value: Binding(
                                        get: { repo.downloadThreads },
                                        set: { repo.setDownloadThreads($0) }
                                    ),
                                    in: 1...16
                                )
                                .font(.system(size: 13))
                            }
                        } header: {
                            Text("下载性能")
                        } footer: {
                            Text("默认多线程并发下载影视分片与资源，线程越高下载越快（范围 1 ~ 16，默认 4）。")
                        }

                        Section {
                            Stepper(
                                "同时最大下载数量：\(maxConcurrentDownloads) 个",
                                value: Binding(
                                    get: { maxConcurrentDownloads },
                                    set: { v in
                                        let c = max(1, min(8, v))
                                        maxConcurrentDownloads = c
                                        BrowserDownloadManager.shared.setMaxConcurrentDownloads(c)
                                    }
                                ),
                                in: 1...8
                            )
                            .font(.system(size: 14))
                        } footer: {
                            Text("控制同时下载的影视文件数量，超出部分自动排队（范围 1 ~ 8，默认 3）。")
                        }
                    }
                } else {
                    List {
                        ForEach(danmakuMgr.sources) { src in
                            HStack(spacing: 10) {
                                Button {
                                    danmakuMgr.selectSource(src.id)
                                } label: {
                                    HStack {
                                        VStack(alignment: .leading, spacing: 2) {
                                            HStack(spacing: 4) {
                                                if src.isBuiltinHidden {
                                                    Image(systemName: "lock.fill").font(.system(size: 11)).foregroundColor(.accentColor)
                                                }
                                                Text(src.name).font(.system(size: 14, weight: .semibold)).foregroundColor(.primary)
                                            }
                                            if !src.isBuiltinHidden {
                                                Text(src.url)
                                                    .font(.system(size: 11.5))
                                                    .foregroundColor(.secondary)
                                                    .lineLimit(1)
                                            }
                                        }
                                        Spacer()
                                        if src.id == danmakuMgr.activeSourceId {
                                            Image(systemName: "checkmark.circle.fill").foregroundColor(.accentColor)
                                        }
                                    }
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)

                                if !src.isBuiltinHidden {
                                    Button {
                                        editingId = src.id
                                        draftName = src.name
                                        draftURL = src.url
                                        showEditor = true
                                    } label: {
                                        Image(systemName: "pencil")
                                            .font(.system(size: 14))
                                            .foregroundColor(.secondary)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .swipeActions(edge: .trailing) {
                                if !src.isBuiltinHidden {
                                    Button("删除", role: .destructive) { danmakuMgr.deleteCustomSource(src.id) }
                                    Button("编辑") {
                                        editingId = src.id
                                        draftName = src.name
                                        draftURL = src.url
                                        showEditor = true
                                    }
                                    .tint(.blue)
                                }
                            }
                        }
                        .onMove { from, to in
                            danmakuMgr.moveSources(fromOffsets: from, toOffset: to)
                        }
                    }
                    .listStyle(.insetGrouped)
                }
            }
            .navigationTitle("影视源与弹幕源管理")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    if tab != 2 {
                        Button {
                            editingId = nil
                            draftName = ""
                            draftURL = ""
                            showEditor = true
                        } label: {
                            Label(tab == 0 ? "添加影视源" : "添加弹幕源", systemImage: "plus")
                        }
                    }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("完成") { dismiss() }
                }
            }
            .sheet(isPresented: $showOrganizeSheet) {
                TvBoxOrganizeSheetView(isPresented: $showOrganizeSheet)
            }
            .sheet(isPresented: $showCloudDriveLogin) {
                TvBoxCloudDriveLoginSheet {
                    cloudLoggedCount = TvBoxCloudDriveAuthManager.shared.loggedInCount()
                }
            }
            .sheet(isPresented: $showEditor) {
                NavigationStack {
                    Form {
                        Section(tab == 0 ? "影视源信息" : "弹幕源信息") {
                            TextField("名称（可选）", text: $draftName)
                            TextField(tab == 0 ? "TVBox 配置接口 URL" : "LogVar 弹幕接口 URL", text: $draftURL)
                                .autocapitalization(.none)
                                .disableAutocorrection(true)
                        }
                    }
                    .navigationTitle(tab == 0 ? (editingId == nil ? "添加影视源" : "编辑影视源") : (editingId == nil ? "添加弹幕源" : "编辑弹幕源"))
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("取消") { showEditor = false }
                        }
                        ToolbarItem(placement: .confirmationAction) {
                            Button(editingId == nil ? "添加" : "保存") {
                                let eid = editingId
                                if tab == 0 {
                                    if let eid {
                                        repo.updateSubscription(eid, name: draftName, url: draftURL)
                                        if repo.activeSubscriptionId == eid,
                                           let updated = repo.subscriptions.first(where: { $0.id == eid }) {
                                            onSelectSub(updated)
                                        }
                                    } else {
                                        let sub = repo.addSubscription(name: draftName, url: draftURL)
                                        onSelectSub(sub)
                                    }
                                    Task { _ = await repo.syncMergedSitePoolInBackground(forceRefreshSubs: true) }
                                } else {
                                    if let eid {
                                        danmakuMgr.updateCustomSource(eid, name: draftName, url: draftURL)
                                    } else {
                                        danmakuMgr.addCustomSource(name: draftName, url: draftURL)
                                    }
                                }
                                showEditor = false
                            }
                            .disabled(draftURL.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                        }
                    }
                }
                .presentationDetents([.medium])
            }
        }
    }
}

struct TvBoxDanmakuSearchSheet: View {
    let initialKeyword: String
    @ObservedObject var danmakuMgr: TvBoxDanmakuManager
    let onPicked: (String, [DanmakuComment]) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var keyword: String = ""
    @State private var animes: [DanmakuAnimeResult] = []
    @State private var selectedAnime: DanmakuAnimeResult? = nil
    @State private var episodes: [DanmakuEpisodeResult] = []
    @State private var isBusy = false
    @State private var errMsg: String? = nil

    var body: some View {
        NavigationStack {
            VStack(spacing: 10) {
                HStack {
                    TextField("输入剧名搜索弹幕", text: $keyword)
                        .textFieldStyle(.roundedBorder)
                    Button("搜索") { runSearch() }
                        .buttonStyle(.borderedProminent)
                }
                .padding(.horizontal)

                if isBusy { ProgressView() }
                if let err = errMsg {
                    Text(err).font(.system(size: 12)).foregroundColor(.red).padding(.horizontal)
                }

                if let anime = selectedAnime {
                    Button("← 返回剧集列表（\(anime.title)）") {
                        selectedAnime = nil
                        episodes = []
                    }
                    .padding(.horizontal)

                    List(episodes) { ep in
                        Button(ep.episodeTitle) {
                            Task {
                                isBusy = true
                                do {
                                    let comments = try await danmakuMgr.fetchComments(episodeId: ep.episodeId)
                                    onPicked("\(anime.title) · \(ep.episodeTitle)", comments)
                                } catch {
                                    errMsg = error.localizedDescription
                                }
                                isBusy = false
                            }
                        }
                    }
                } else {
                    List(animes) { a in
                        Button {
                            selectedAnime = a
                            Task {
                                isBusy = true
                                do {
                                    episodes = try await danmakuMgr.getEpisodes(animeId: a.animeId)
                                } catch {
                                    errMsg = error.localizedDescription
                                }
                                isBusy = false
                            }
                        } label: {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(a.title).font(.system(size: 14, weight: .semibold))
                                if !a.typeDesc.isEmpty || a.episodeCount > 0 {
                                    Text("\(a.typeDesc) · \(a.episodeCount) 集").font(.system(size: 11.5)).foregroundColor(.secondary)
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle("手动搜索弹幕")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("关闭") { dismiss() }
                }
            }
            .onAppear {
                keyword = initialKeyword
                if !keyword.isEmpty { runSearch() }
            }
        }
    }

    private func runSearch() {
        Task {
            isBusy = true; errMsg = nil; selectedAnime = nil; episodes = []
            do {
                animes = try await danmakuMgr.searchAnime(keyword: keyword)
            } catch {
                errMsg = error.localizedDescription
            }
            isBusy = false
        }
    }
}

private extension Array {
    subscript(safe index: Int) -> Element? {
        indices.contains(index) ? self[index] : nil
    }
}

private final class TvBoxPosterCache {
    static let shared = NSCache<NSString, UIImage>()
    static let titleCache = NSCache<NSString, UIImage>()
    static let scrapedUrlLock = NSLock()
    static var scrapedUrls: [String: String] = [:]

    static func cleanTitle(_ raw: String) -> String {
        var s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !s.isEmpty else { return "" }
        s = s.replacingOccurrences(of: "\\[[^\\]]*\\]|【[^】]*】|\\([^)]*\\)|（[^）]*）", with: " ", options: .regularExpression)
        s = s.replacingOccurrences(of: "\\b(4k|2k|1080p|720p|hd|bd|ts|tc|国语|粤语|中字|双语|抢先版|完结)\\b", with: " ", options: [.regularExpression, .caseInsensitive])
        s = s.replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
        return s.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func scrapePosterUrl(for rawTitle: String) async -> String? {
        let clean = cleanTitle(rawTitle)
        guard !clean.isEmpty else { return nil }
        scrapedUrlLock.lock()
        let cached = scrapedUrls[clean]
        scrapedUrlLock.unlock()
        if let cached { return cached.isEmpty ? nil : cached }

        let baseNoSeason = clean.replacingOccurrences(of: "第[一二三四五六七八九十百0-9]+[季部辑].*$", with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        var queries = [clean]
        if !baseNoSeason.isEmpty && baseNoSeason != clean { queries.append(baseNoSeason) }

        for q in queries {
            // 1. 豆瓣影视建议
            let suggestions = await TvBoxRepository.shared.searchDoubanSuggest(query: q)
            if let pic = suggestions.first(where: { $0.vodPic.hasPrefix("http") })?.vodPic {
                scrapedUrlLock.lock(); scrapedUrls[clean] = pic; scrapedUrlLock.unlock()
                return pic
            }

            // 2. Bangumi 番剧/动漫库
            if let enc = q.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed),
               let url = URL(string: "https://api.bgm.tv/search/subject/\(enc)?type=2&responseGroup=medium&max_results=5") {
                var req = URLRequest(url: url, timeoutInterval: 5)
                req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
                if let (data, resp) = try? await URLSession.shared.data(for: req),
                   let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
                   let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                   let list = obj["list"] as? [[String: Any]] {
                    for item in list {
                        if let imgs = item["images"] as? [String: Any],
                           let pic = (imgs["large"] as? String ?? imgs["common"] as? String ?? imgs["medium"] as? String),
                           pic.hasPrefix("http") {
                            scrapedUrlLock.lock(); scrapedUrls[clean] = pic; scrapedUrlLock.unlock()
                            return pic
                        }
                    }
                }
            }

            // 3. Bing 图片海报兜底
            if let enc = "\(q) 海报".addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
               let url = URL(string: "https://cn.bing.com/images/search?q=\(enc)&first=1") {
                var req = URLRequest(url: url, timeoutInterval: 5)
                req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
                req.setValue("https://cn.bing.com/", forHTTPHeaderField: "Referer")
                if let (data, resp) = try? await URLSession.shared.data(for: req),
                   let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
                   let html = String(data: data, encoding: .utf8),
                   let rx = try? NSRegularExpression(pattern: "https://tse[0-9]+\\.mm\\.bing\\.net/th/id/[^\"'&\\s<>]+"),
                   let m = rx.firstMatch(in: html, range: NSRange(html.startIndex..., in: html)),
                   let r = Range(m.range, in: html) {
                    let pic = String(html[r]).replacingOccurrences(of: "&amp;", with: "&")
                    scrapedUrlLock.lock(); scrapedUrls[clean] = pic; scrapedUrlLock.unlock()
                    return pic
                }
            }
        }

        scrapedUrlLock.lock(); scrapedUrls[clean] = ""; scrapedUrlLock.unlock()
        return nil
    }
}

private struct TvBoxPosterImageView: View {
    let urlString: String
    var title: String = ""
    @State private var image: UIImage? = nil

    var body: some View {
        Group {
            if let image {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFill()
            } else {
                Color(.secondarySystemBackground)
                    .overlay(Image(systemName: "film").foregroundColor(.secondary))
            }
        }
        .frame(minWidth: 0, maxWidth: .infinity, minHeight: 0, maxHeight: .infinity)
        .clipped()
        .task(id: "\(urlString)|\(title)") {
            image = nil
            let trimmed = urlString.trimmingCharacters(in: .whitespacesAndNewlines)
            let cleanTitle = TvBoxPosterCache.cleanTitle(title)
            let cacheKey = (!trimmed.isEmpty ? trimmed : "title:\(cleanTitle)") as NSString
            if let cached = TvBoxPosterCache.shared.object(forKey: cacheKey) {
                image = cached
                return
            }
            if !trimmed.isEmpty,
               let data = await TvBoxRepository.shared.fetchPosterData(urlStr: trimmed),
               let uiImg = UIImage(data: data), uiImg.size.width >= 16, uiImg.size.height >= 16 {
                TvBoxPosterCache.shared.setObject(uiImg, forKey: cacheKey)
                if !cleanTitle.isEmpty { TvBoxPosterCache.titleCache.setObject(uiImg, forKey: cleanTitle as NSString) }
                image = uiImg
                return
            }
            if !cleanTitle.isEmpty, let titleHit = TvBoxPosterCache.titleCache.object(forKey: cleanTitle as NSString) {
                TvBoxPosterCache.shared.setObject(titleHit, forKey: cacheKey)
                image = titleHit
                return
            }
            if !title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
               let pic = await TvBoxPosterCache.scrapePosterUrl(for: title),
               let data = await TvBoxRepository.shared.fetchPosterData(urlStr: pic),
               let uiImg = UIImage(data: data), uiImg.size.width >= 16, uiImg.size.height >= 16 {
                TvBoxPosterCache.shared.setObject(uiImg, forKey: cacheKey)
                if !cleanTitle.isEmpty { TvBoxPosterCache.titleCache.setObject(uiImg, forKey: cleanTitle as NSString) }
                image = uiImg
            }
        }
    }
}


private struct TvBoxSlimSeekBar: View {
    let value: Double
    let onChanged: (Double) -> Void
    let onEnded: () -> Void

    @State private var isDragging = false

    var body: some View {
        GeometryReader { geo in
            let w = max(1, geo.size.width)
            let clamped = min(max(value, 0), 1)
            let trackH: CGFloat = isDragging ? 3.5 : 2.2
            let thumbSize: CGFloat = isDragging ? 10 : 6.5

            ZStack(alignment: .leading) {
                Capsule()
                    .fill(Color.white.opacity(0.28))
                    .frame(height: trackH)
                Capsule()
                    .fill(Color.cyan)
                    .frame(width: w * clamped, height: trackH)
                Circle()
                    .fill(Color.white)
                    .frame(width: thumbSize, height: thumbSize)
                    .offset(x: max(0, (w - thumbSize) * clamped))
            }
            .frame(height: 14)
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { v in
                        isDragging = true
                        onChanged(min(max(Double(v.location.x / w), 0), 1))
                    }
                    .onEnded { _ in
                        isDragging = false
                        onEnded()
                    }
            )
        }
        .frame(height: 14)
    }
}

private struct TvBoxPlayerGestureOverlay: UIViewRepresentable {
    let onSingleTap: () -> Void
    let onDoubleTapZone: (Int) -> Void // -1 left, 0 center, 1 right
    let onLongPressBegin: (Bool) -> Void // true = right
    let onLongPressEnd: () -> Void
    let onHorizontalDragChanged: (CGFloat) -> Void
    let onHorizontalDragEnded: () -> Void
    var onVerticalDragChanged: ((Bool, CGFloat) -> Void)? = nil
    var onVerticalDragEnded: (() -> Void)? = nil
    var onPinchChanged: ((CGFloat) -> Void)? = nil
    var onPinchEnded: (() -> Void)? = nil

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> UIView {
        let v = UIView()
        v.backgroundColor = .clear

        let doubleTap = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleDoubleTap(_:)))
        doubleTap.numberOfTapsRequired = 2

        let singleTap = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleSingleTap(_:)))
        singleTap.numberOfTapsRequired = 1
        singleTap.require(toFail: doubleTap)

        let longPress = UILongPressGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleLongPress(_:)))
        longPress.minimumPressDuration = 0.35

        let pan = UIPanGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handlePan(_:)))
        pan.maximumNumberOfTouches = 1
        pan.delegate = context.coordinator

        let pinch = UIPinchGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handlePinch(_:)))
        pinch.delegate = context.coordinator

        v.addGestureRecognizer(doubleTap)
        v.addGestureRecognizer(singleTap)
        v.addGestureRecognizer(longPress)
        v.addGestureRecognizer(pan)
        v.addGestureRecognizer(pinch)
        return v
    }

    func updateUIView(_ uiView: UIView, context: Context) {
        context.coordinator.parent = self
    }

    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        var parent: TvBoxPlayerGestureOverlay
        private var panAxis: Int = 0 // 0: undecided, 1: horizontal, 2: vertical
        private var panIsLeft: Bool = true
        init(_ parent: TvBoxPlayerGestureOverlay) {
            self.parent = parent
        }

        func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
            return true
        }

        @objc func handleSingleTap(_ gr: UITapGestureRecognizer) {
            if gr.state == .ended {
                parent.onSingleTap()
            }
        }

        @objc func handleDoubleTap(_ gr: UITapGestureRecognizer) {
            guard gr.state == .ended, let view = gr.view else { return }
            let w = max(1, view.bounds.width)
            let x = gr.location(in: view).x
            let zone: Int = x < w / 3.0 ? -1 : (x > w * 2.0 / 3.0 ? 1 : 0)
            parent.onDoubleTapZone(zone)
        }

        @objc func handleLongPress(_ gr: UILongPressGestureRecognizer) {
            guard let view = gr.view else { return }
            switch gr.state {
            case .began:
                let x = gr.location(in: view).x
                parent.onLongPressBegin(x >= view.bounds.width / 2.0)
            case .ended, .cancelled, .failed:
                parent.onLongPressEnd()
            default:
                break
            }
        }

        @objc func handlePinch(_ gr: UIPinchGestureRecognizer) {
            switch gr.state {
            case .changed:
                let delta = gr.scale
                gr.scale = 1.0
                parent.onPinchChanged?(delta)
            case .ended, .cancelled, .failed:
                parent.onPinchEnded?()
            default:
                break
            }
        }

        @objc func handlePan(_ gr: UIPanGestureRecognizer) {
            guard let view = gr.view else { return }
            let w = max(1, view.bounds.width)
            let h = max(1, view.bounds.height)
            let trans = gr.translation(in: view)
            switch gr.state {
            case .began:
                panAxis = 0
                panIsLeft = gr.location(in: view).x < w / 2.0
            case .changed:
                if panAxis == 0 {
                    if abs(trans.x) > 10 || abs(trans.y) > 10 {
                        panAxis = abs(trans.x) > abs(trans.y) ? 1 : 2
                    } else {
                        return
                    }
                }
                if panAxis == 1 {
                    parent.onHorizontalDragChanged(trans.x / w)
                } else {
                    parent.onVerticalDragChanged?(panIsLeft, -trans.y / (h * 0.65))
                }
            case .ended, .cancelled, .failed:
                if panAxis == 1 {
                    parent.onHorizontalDragEnded()
                } else if panAxis == 2 {
                    parent.onVerticalDragEnded?()
                }
                panAxis = 0
            default:
                break
            }        }
    }
}

private struct TvBoxEpisodeDownloadSheet: View {
    let vodName: String
    let site: TvBoxSite?
    var siteKey: String = ""
    var siteApi: String = ""
    var vodId: String = ""
    let episodes: [VodEpisode]
    let currentEpisodeIndex: Int
    var currentDanmakuComments: [DanmakuComment] = []
    @ObservedObject var repo: TvBoxRepository
    @ObservedObject var danmakuMgr: TvBoxDanmakuManager
    @ObservedObject var downloadMgr: BrowserDownloadManager
    var onDanmakuSaved: () -> Void = {}
    @Environment(\.dismiss) private var dismiss

    @State private var selectedIndices: Set<Int> = []
    @State private var downloadDanmaku: Bool = true
    @State private var isSubmitting: Bool = false

    private func epKey(_ name: String) -> String {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if let range = clean.range(of: "\\d+", options: .regularExpression),
           let num = Int(clean[range]) {
            return "ep_\(num)"
        }
        return clean
    }

    private var existingEpKeys: Set<String> {
        let cleanVod = vodName.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
        return Set(downloadMgr.items.filter {
            $0.status != .failed &&
                ($0.vodTitle.caseInsensitiveCompare(cleanVod) == .orderedSame ||
                 $0.vodTitle.caseInsensitiveCompare(vodName) == .orderedSame ||
                 $0.fileName.lowercased().hasPrefix("\(cleanVod.lowercased())_"))
        }.map { item in
            let base = (item.fileName as NSString).deletingPathExtension
            let epRaw = item.episodeTitle.isEmpty
                ? (base.contains("_") ? String(base.split(separator: "_", maxSplits: 1).last ?? Substring(base)) : base)
                : item.episodeTitle
            return epKey(epRaw)
        })
    }

    var body: some View {
        let existingKeys = existingEpKeys
        let uncachedIndices = episodes.indices.filter { !existingKeys.contains(epKey(episodes[$0].name)) }
        NavigationStack {
            VStack(spacing: 10) {
                Toggle("同时下载弹幕", isOn: $downloadDanmaku)
                    .padding(.horizontal)
                    .padding(.top, 6)

                HStack {
                    Text("已选 \(selectedIndices.count) / \(episodes.count) 集")
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                    Spacer()
                    Button(uncachedIndices.isEmpty ? "已全部缓存" : (selectedIndices.count >= uncachedIndices.count ? "取消全选" : "全选")) {
                        if selectedIndices.count >= uncachedIndices.count {
                            selectedIndices.removeAll()
                        } else {
                            selectedIndices = Set(uncachedIndices)
                        }
                    }
                    .font(.system(size: 13))
                    .disabled(uncachedIndices.isEmpty)
                }
                .padding(.horizontal)

                List(episodes.indices, id: \.self) { idx in
                    let ep = episodes[idx]
                    let isCached = existingKeys.contains(epKey(ep.name))
                    let checked = !isCached && selectedIndices.contains(idx)
                    Button {
                        if !isCached {
                            if checked { selectedIndices.remove(idx) } else { selectedIndices.insert(idx) }
                        }
                    } label: {
                        HStack {
                            Image(systemName: isCached ? "checkmark.circle.fill" : (checked ? "checkmark.circle.fill" : "circle"))
                                .foregroundColor(isCached ? .secondary.opacity(0.45) : (checked ? .accentColor : .secondary))
                            Text(ep.name)
                                .foregroundColor(isCached ? .secondary : .primary)
                                .lineLimit(1)
                            Spacer()
                            if isCached {
                                Text("已存在")
                                    .font(.system(size: 11))
                                    .foregroundColor(.accentColor)
                            }
                        }
                    }
                    .disabled(isCached)
                }
            }
            .navigationTitle("选择下载集数")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("取消") { dismiss() }.disabled(isSubmitting)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(isSubmitting ? "解析中..." : "下载(\(selectedIndices.count))") {
                        startBatchDownload()
                    }
                    .disabled(selectedIndices.isEmpty || isSubmitting)
                }
            }
            .onAppear {
                if episodes.indices.contains(currentEpisodeIndex),
                   !existingEpKeys.contains(epKey(episodes[currentEpisodeIndex].name)) {
                    selectedIndices = [currentEpisodeIndex]
                }
            }
        }
    }

    private func startBatchDownload() {
        isSubmitting = true
        let targets = selectedIndices.sorted()
        var dmTasks: [(Int, String, String)] = []
        for idx in targets {
            guard episodes.indices.contains(idx) else { continue }
            let ep = episodes[idx]
            let rawUrl = ep.url.trimmingCharacters(in: .whitespacesAndNewlines)
            let resolved: String
            if !rawUrl.hasPrefix("http://"), !rawUrl.hasPrefix("https://"), let playUrl = site?.playUrl, !playUrl.isEmpty {
                resolved = "\(playUrl)\(rawUrl)"
            } else {
                resolved = rawUrl
            }
            if resolved.hasPrefix("http://") || resolved.hasPrefix("https://") {
                let cleanVod = vodName.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
                let cleanEp = ep.name.replacingOccurrences(of: "/", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
                let ext = resolved.lowercased().contains(".mkv") ? "mkv" : "mp4"
                let fileName = "\(cleanVod)_\(cleanEp).\(ext)"
                downloadMgr.startDownload(
                    urlStr: resolved,
                    suggestedName: fileName,
                    mimeType: "video/mp4",
                    customSubPath: "Downloads/Videos/\(cleanVod)",
                    threadCount: repo.downloadThreads,
                    vodTitle: cleanVod,
                    episodeTitle: cleanEp,
                    siteKey: siteKey.isEmpty ? (site?.key ?? "") : siteKey,
                    siteApi: siteApi.isEmpty ? (site?.effectiveApi ?? "") : siteApi,
                    vodId: vodId
                )
                if downloadDanmaku {
                    if idx == currentEpisodeIndex && !currentDanmakuComments.isEmpty {
                        danmakuMgr.saveLocalDanmaku(for: fileName, comments: currentDanmakuComments)
                        onDanmakuSaved()
                    } else {
                        dmTasks.append((idx, ep.name, fileName))
                    }
                }
            }
        }
        isSubmitting = false
        dismiss()
        if !dmTasks.isEmpty {
            let mgr = danmakuMgr
            let title = vodName
            let notifySaved = onDanmakuSaved
            Task.detached(priority: .utility) {
                var savedAny = false
                for (pos, taskItem) in dmTasks.enumerated() {
                    let (idx, epName, fileName) = taskItem
                    if pos > 0 { try? await Task.sleep(nanoseconds: 250_000_000) }
                    var (_, comments) = await mgr.autoFetchDanmaku(
                        vodTitle: title,
                        episodeName: epName,
                        episodeIndex: idx
                    )
                    if comments.isEmpty {
                        try? await Task.sleep(nanoseconds: 1_200_000_000)
                        (_, comments) = await mgr.autoFetchDanmaku(
                            vodTitle: title,
                            episodeName: epName,
                            episodeIndex: idx
                        )
                    }
                    if !comments.isEmpty {
                        let fetchedComments = comments
                        await MainActor.run {
                            mgr.saveLocalDanmaku(for: fileName, comments: fetchedComments)
                        }
                        savedAny = true
                    }
                }
                if savedAny {
                    await MainActor.run {
                        notifySaved()
                    }
                }
            }
        }
    }
}

private struct TvBoxDownloadedTabView: View {
    private static func formatByteCount(_ b: Int64) -> String {
        if b >= 1024 * 1024 * 1024 {
            return String(format: "%.2f GB", Double(b) / (1024.0 * 1024.0 * 1024.0))
        } else if b >= 1024 * 1024 {
            return String(format: "%.1f MB", Double(b) / (1024.0 * 1024.0))
        } else if b >= 1024 {
            return String(format: "%.0f KB", Double(b) / 1024.0)
        }
        return "\(b) B"
    }

    private static func formatBytesMeta(_ item: BrowserDownloadItem) -> String {
        var parts: [String] = []
        if item.status == .completed && item.totalBytes > 0 {
            parts.append(formatByteCount(item.totalBytes))
        } else if item.totalBytes > 0 {
            parts.append("\(formatByteCount(item.downloadedBytes)) / \(formatByteCount(item.totalBytes))")
        } else if item.downloadedBytes > 0 {
            parts.append(formatByteCount(item.downloadedBytes))
        }
        if item.status == .downloading && item.speedBytesPerSec > 0 {
            parts.append("\(formatByteCount(item.speedBytesPerSec))/s")
        }
        return parts.joined(separator: " · ")
    }

    private static func extractEpOrder(_ item: BrowserDownloadItem) -> Int {
        let base = (item.fileName as NSString).deletingPathExtension
        let fallbackEp = base.contains("_") ? String(base.split(separator: "_", maxSplits: 1).last ?? Substring(base)) : base
        let text = item.episodeTitle.isEmpty ? fallbackEp : item.episodeTitle
        if let range = text.range(of: "\\d+", options: .regularExpression), let n = Int(text[range]) {
            return n
        }
        return Int.max
    }

    private static func resolveShowFolder(_ item: BrowserDownloadItem) -> String {
        if !item.vodTitle.isEmpty { return item.vodTitle }
        if let sub = item.customSubPath?.trimmingCharacters(in: CharacterSet(charactersIn: "/")), !sub.isEmpty {
            let tail = (sub as NSString).lastPathComponent
            if !tail.isEmpty && tail.lowercased() != "videos" && tail.lowercased() != "downloads" {
                return tail
            }
        }
        let base = (item.fileName as NSString).deletingPathExtension
        if let idx = base.lastIndex(of: "_") {
            return String(base[..<idx])
        }
        return base
    }

    let items: [BrowserDownloadItem]
    @ObservedObject var danmakuMgr: TvBoxDanmakuManager
    @ObservedObject var downloadMgr: BrowserDownloadManager
    var danmakuVersion: Int = 0
    var onDanmakuSaved: () -> Void = {}
    let onPlayDownloaded: (String, [BrowserDownloadItem], Int) -> Void
    let onPauseDownload: (BrowserDownloadItem) -> Void
    var onSwitchDownloadSource: (BrowserDownloadItem) -> Void = { _ in }
    var onSearchCacheMore: ((String, [BrowserDownloadItem]) async -> TvBoxCacheMoreData?)? = nil
    var onStartCacheMoreDownload: ((TvBoxCacheMoreData, [VodEpisode], Bool) async -> Int)? = nil
    let onResumeDownload: (BrowserDownloadItem) -> Void
    let onDeleteDownloaded: (BrowserDownloadItem, Bool) -> Void
    let onOpenDownloader: () -> Void

    @State private var pendingDelete: BrowserDownloadItem? = nil
    @State private var fetchingDanmakuItemIds: Set<String> = []
    @State private var manualDanmakuTarget: (folderName: String, epItem: BrowserDownloadItem)? = nil
    @State private var pendingDeleteDanmaku: (epTitle: String, epItem: BrowserDownloadItem)? = nil
    @State private var deleteLocalFile: Bool = true
    @State private var expandedFolders: Set<String> = []
    @State private var pendingDeleteFolder: (name: String, items: [BrowserDownloadItem])? = nil
    @State private var loadingCacheMoreFolder: String? = nil
    @State private var cacheMoreData: TvBoxCacheMoreData? = nil
    @State private var cacheMoreAlertMsg: String? = nil

    var body: some View {
        let pendingItems = items.filter { $0.status != .completed || downloadMgr.localFileURL(for: $0) == nil }
        let completedItems = items.filter { $0.status == .completed && downloadMgr.localFileURL(for: $0) != nil }
        let grouped = Dictionary(grouping: completedItems) { Self.resolveShowFolder($0) }
        let folders = grouped.keys.sorted().map { key in
            let sortedList = (grouped[key] ?? []).sorted { a, b in
                let oa = Self.extractEpOrder(a)
                let ob = Self.extractEpOrder(b)
                if oa != ob { return oa < ob }
                if a.episodeTitle != b.episodeTitle { return a.episodeTitle < b.episodeTitle }
                return a.createdAt < b.createdAt
            }
            return (name: key, list: sortedList)
        }

        VStack(spacing: 8) {
            HStack {
                Text("下载管理 (\(items.count))")
                    .font(.system(size: 14, weight: .semibold))
                Spacer()
                Button("浏览器下载") { onOpenDownloader() }
                    .font(.system(size: 13))
            }
            .padding(.horizontal, 14)
            .padding(.top, 4)

            if items.isEmpty {
                Spacer()
                VStack(spacing: 8) {
                    Image(systemName: "arrow.down.circle")
                        .font(.system(size: 34))
                        .foregroundColor(.secondary.opacity(0.5))
                    Text("暂无下载任务或已下载视频")
                        .font(.system(size: 14))
                        .foregroundColor(.secondary)
                    Text("在播放器倍速左侧点击下载按钮即可缓存")
                        .font(.system(size: 12))
                        .foregroundColor(.secondary.opacity(0.75))
                }
                Spacer()
            } else {
                List {
                    if !pendingItems.isEmpty {
                        Section("进行中 / 未完成 (\(pendingItems.count))") {
                            ForEach(pendingItems) { item in
                                HStack(spacing: 6) {
                                    FilePreviewThumbnail(
                                        fileName: item.fileName,
                                        localURL: downloadMgr.localFileURL(for: item),
                                        size: 36,
                                        cornerRadius: 8,
                                        isFailed: item.status == .failed
                                    )
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(item.fileName)
                                            .font(.system(size: 13.5, weight: .medium))
                                            .lineLimit(1)
                                        HStack(spacing: 6) {
                                            let pctText = (item.status == .downloading && item.totalBytes > 0)
                                                ? " \(Int((item.progress * 100).rounded()))%"
                                                : ""
                                            let statusStr: String = {
                                                switch item.status {
                                                case .downloading:
                                                    if let msg = item.errorMessage, !msg.isEmpty { return msg }
                                                    return "下载中\(pctText)"
                                                case .paused: return "已暂停"
                                                case .failed:
                                                    if item.errorMessage == "暂无有效下载源，请换个时间再试" {
                                                        return "暂无有效下载源，请换个时间再试"
                                                    }
                                                    if let msg = item.errorMessage, !msg.isEmpty {
                                                        return "下载失败: \(msg)"
                                                    }
                                                    return "下载失败"
                                                case .completed: return "已完成"
                                                }
                                            }()
                                            Text(statusStr)
                                                .font(.system(size: 11.5))
                                                .foregroundColor(item.status == .failed ? .red : .secondary)
                                                .lineLimit(1)
                                            let sizeLabel = Self.formatBytesMeta(item)
                                            if !sizeLabel.isEmpty {
                                                Text(sizeLabel)
                                                    .font(.system(size: 11))
                                                    .foregroundColor(.secondary)
                                                    .lineLimit(1)
                                            }
                                        }
                                        if item.status == .downloading || item.status == .paused {
                                            if item.totalBytes > 0 {
                                                ProgressView(value: min(max(item.progress, 0), 1))
                                                    .progressViewStyle(.linear)
                                            } else if item.status == .downloading {
                                                ProgressView()
                                                    .progressViewStyle(.linear)
                                            }
                                        }
                                    }
                                    Spacer(minLength: 2)
                                    HStack(spacing: 2) {
                                        Button { onSwitchDownloadSource(item) } label: {
                                            Image(systemName: "arrow.triangle.2.circlepath")
                                                .font(.system(size: 13.5, weight: .semibold))
                                                .foregroundColor(.accentColor)
                                                .frame(width: 24, height: 24)
                                        }
                                        .buttonStyle(.borderless)
                                        if item.status == .downloading {
                                            Button { onPauseDownload(item) } label: {
                                                Image(systemName: "pause.fill")
                                                    .font(.system(size: 13.5, weight: .semibold))
                                                    .frame(width: 24, height: 24)
                                            }
                                            .buttonStyle(.borderless)
                                        } else {
                                            Button { onResumeDownload(item) } label: {
                                                Image(systemName: item.status == .failed ? "arrow.clockwise" : "play.fill")
                                                    .font(.system(size: 13.5, weight: .semibold))
                                                    .frame(width: 24, height: 24)
                                            }
                                            .buttonStyle(.borderless)
                                        }
                                        Button(role: .destructive) {
                                            deleteLocalFile = true
                                            pendingDelete = item
                                        } label: {
                                            Image(systemName: "trash")
                                                .font(.system(size: 13.5))
                                                .foregroundColor(.red)
                                                .frame(width: 24, height: 24)
                                        }
                                        .buttonStyle(.borderless)
                                    }
                                }
                            }
                        }
                    }

                    if !folders.isEmpty {
                        Section("已下载 · 剧集文件夹 (\(folders.count))") {
                            ForEach(folders, id: \.name) { folder in
                                let isExpanded = expandedFolders.contains(folder.name)
                                let totalSize = folder.list.reduce(Int64(0)) { $0 + max($1.totalBytes, $1.downloadedBytes) }
                                VStack(alignment: .leading, spacing: 6) {
                                    Button {
                                        if isExpanded {
                                            expandedFolders.remove(folder.name)
                                        } else {
                                            expandedFolders.insert(folder.name)
                                        }
                                    } label: {
                                        HStack(spacing: 10) {
                                            Image(systemName: "folder.fill")
                                                .font(.system(size: 22))
                                                .foregroundColor(.accentColor)
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(folder.name)
                                                    .font(.system(size: 14.5, weight: .semibold))
                                                    .foregroundColor(.primary)
                                                    .lineLimit(1)
                                                Text("共 \(folder.list.count) 集\(totalSize > 0 ? " · " + Self.formatByteCount(totalSize) : "")")
                                                    .font(.system(size: 11.5))
                                                    .foregroundColor(.secondary)
                                            }
                                            Spacer()
                                            Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
                                                .font(.system(size: 12, weight: .semibold))
                                                .foregroundColor(.secondary)
                                        }
                                        .padding(.vertical, 4)
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                        .contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)
                                    .contextMenu {
                                        Button(role: .destructive) {
                                            pendingDeleteFolder = (folder.name, folder.list)
                                        } label: {
                                            Label("删除整部影片", systemImage: "trash")
                                        }
                                    }

                                    if isExpanded {
                                        ForEach(Array(folder.list.enumerated()), id: \.element.id) { idx, epItem in
                                            let base = (epItem.fileName as NSString).deletingPathExtension
                                            let fallbackEp = base.contains("_") ? String(base.split(separator: "_", maxSplits: 1).last ?? Substring(base)) : base
                                            let epTitle = epItem.episodeTitle.isEmpty ? fallbackEp : epItem.episodeTitle
                                            let hasDm = danmakuVersion >= 0 && danmakuMgr.hasLocalDanmaku(for: epItem.fileName)
                                            HStack(spacing: 8) {
                                                Button {
                                                    onPlayDownloaded(folder.name, folder.list, idx)
                                                } label: {
                                                    HStack(spacing: 8) {
                                                        FilePreviewThumbnail(
                                                            fileName: epItem.fileName,
                                                            localURL: downloadMgr.localFileURL(for: epItem),
                                                            size: 38,
                                                            cornerRadius: 8
                                                        )
                                                        VStack(alignment: .leading, spacing: 2) {
                                                            Text(epTitle)
                                                                .font(.system(size: 13.5, weight: .medium))
                                                                .foregroundColor(.primary)
                                                                .lineLimit(1)
                                                            HStack(spacing: 6) {
                                                                let sz = max(epItem.totalBytes, epItem.downloadedBytes)
                                                                if sz > 0 {
                                                                    Text(Self.formatByteCount(sz))
                                                                        .font(.system(size: 11))
                                                                        .foregroundColor(.secondary)
                                                                }
                                                            }
                                                        }
                                                        Spacer()
                                                    }
                                                }
                                                .buttonStyle(.plain)

                                                let isFetchingThis = fetchingDanmakuItemIds.contains(epItem.id)
                                                Button {
                                                    if hasDm {
                                                        pendingDeleteDanmaku = (epTitle, epItem)
                                                    } else {
                                                        fetchingDanmakuItemIds.insert(epItem.id)
                                                        Task {
                                                            let (_, comments) = await danmakuMgr.autoFetchDanmaku(
                                                                vodTitle: folder.name,
                                                                episodeName: epTitle,
                                                                episodeIndex: idx
                                                            )
                                                            await MainActor.run {
                                                                if !comments.isEmpty {
                                                                    danmakuMgr.saveLocalDanmaku(for: epItem.fileName, comments: comments)
                                                                    onDanmakuSaved()
                                                                } else {
                                                                    manualDanmakuTarget = (folder.name, epItem)
                                                                }
                                                                fetchingDanmakuItemIds.remove(epItem.id)
                                                            }
                                                        }
                                                    }
                                                } label: {
                                                    ZStack {
                                                        if isFetchingThis {
                                                            TimelineView(.animation(minimumInterval: 1.0 / 60.0, paused: false)) { tl in
                                                                let deg = (tl.date.timeIntervalSinceReferenceDate * 420.0).truncatingRemainder(dividingBy: 360.0)
                                                                Circle()
                                                                    .trim(from: 0.14, to: 0.90)
                                                                    .stroke(Color.accentColor, style: StrokeStyle(lineWidth: 1.8, lineCap: .round))
                                                                    .frame(width: 22, height: 22)
                                                                    .rotationEffect(.degrees(deg))
                                                            }
                                                        } else if hasDm {
                                                            Circle()
                                                                .fill(Color.accentColor)
                                                                .frame(width: 22, height: 22)
                                                        } else {
                                                            Circle()
                                                                .stroke(Color.secondary.opacity(0.6), lineWidth: 1.2)
                                                                .frame(width: 22, height: 22)
                                                        }
                                                        Text("弹")
                                                            .font(.system(size: 10.5, weight: hasDm ? .semibold : .regular))
                                                            .foregroundColor(hasDm && !isFetchingThis ? .white : .secondary)
                                                    }
                                                    .frame(width: 24, height: 24)
                                                }
                                                .buttonStyle(.borderless)
                                                .disabled(isFetchingThis)

                                                Button(role: .destructive) {
                                                    deleteLocalFile = true
                                                    pendingDelete = epItem
                                                } label: {
                                                    Image(systemName: "trash")
                                                        .font(.system(size: 13))
                                                        .foregroundColor(.red)
                                                }
                                                .buttonStyle(.borderless)
                                            }
                                            .padding(.leading, 18)
                                            .padding(.vertical, 4)
                                        }
                                        if let onSearchCacheMore {
                                            let isSearchingThis = loadingCacheMoreFolder == folder.name
                                            Button {
                                                guard loadingCacheMoreFolder == nil else { return }
                                                loadingCacheMoreFolder = folder.name
                                                Task {
                                                    let res = await onSearchCacheMore(folder.name, folder.list)
                                                    await MainActor.run {
                                                        loadingCacheMoreFolder = nil
                                                        if let res {
                                                            cacheMoreData = res
                                                        } else {
                                                            cacheMoreAlertMsg = "暂未搜到该剧集在线信息"
                                                        }
                                                    }
                                                }
                                            } label: {
                                                HStack(spacing: 5) {
                                                    if isSearchingThis {
                                                        ProgressView()
                                                            .scaleEffect(0.75)
                                                    } else {
                                                        Image(systemName: "arrow.down.circle")
                                                            .font(.system(size: 13))
                                                    }
                                                    Text(isSearchingThis ? "正在搜索剧集..." : "缓存更多剧集")
                                                        .font(.system(size: 12, weight: .medium))
                                                        .lineLimit(1)
                                                }
                                                .foregroundColor(.accentColor)
                                                .frame(maxWidth: .infinity)
                                                .frame(height: 30)
                                                .background(Color.accentColor.opacity(0.10))
                                                .clipShape(RoundedRectangle(cornerRadius: 8))
                                            }
                                            .buttonStyle(.plain)
                                            .padding(.top, 4)
                                        }
                                    }
                                }
                                .padding(.vertical, 4)
                            }
                        }
                    }
                }
                .listStyle(.insetGrouped)
            }
        }
        .sheet(item: $cacheMoreData) { cData in
            TvBoxCacheMoreSheet(
                data: cData,
                onConfirm: { selectedEps, dlDm in
                    guard let onStartCacheMoreDownload else { return 0 }
                    return await onStartCacheMoreDownload(cData, selectedEps, dlDm)
                }
            )
        }
        .alert(cacheMoreAlertMsg ?? "", isPresented: Binding(get: { cacheMoreAlertMsg != nil }, set: { if !$0 { cacheMoreAlertMsg = nil } })) {
            Button("确定", role: .cancel) {}
        }
        .sheet(isPresented: Binding(get: { manualDanmakuTarget != nil }, set: { if !$0 { manualDanmakuTarget = nil } })) {
            TvBoxDanmakuSearchSheet(
                initialKeyword: manualDanmakuTarget?.folderName ?? "",
                danmakuMgr: danmakuMgr
            ) { _, comments in
                if let target = manualDanmakuTarget, !comments.isEmpty {
                    danmakuMgr.saveLocalDanmaku(for: target.epItem.fileName, comments: comments)
                    onDanmakuSaved()
                }
                manualDanmakuTarget = nil
            }
        }
        .alert("确认删除整部影片", isPresented: Binding(get: { pendingDeleteFolder != nil }, set: { if !$0 { pendingDeleteFolder = nil } })) {
            Button("仅删记录") {
                if let target = pendingDeleteFolder {
                    for ep in target.items {
                        onDeleteDownloaded(ep, false)
                    }
                    expandedFolders.remove(target.name)
                }
                pendingDeleteFolder = nil
            }
            Button("删除记录与本地文件", role: .destructive) {
                if let target = pendingDeleteFolder {
                    for ep in target.items {
                        danmakuMgr.deleteLocalDanmaku(for: ep.fileName)
                        onDeleteDownloaded(ep, true)
                    }
                    expandedFolders.remove(target.name)
                    onDanmakuSaved()
                }
                pendingDeleteFolder = nil
            }
            Button("取消", role: .cancel) { pendingDeleteFolder = nil }
        } message: {
            if let target = pendingDeleteFolder {
                Text("确定要批量删除「\(target.name)」的全部 \(target.items.count) 集吗？")
            }
        }
        .alert("删除弹幕", isPresented: Binding(get: { pendingDeleteDanmaku != nil }, set: { if !$0 { pendingDeleteDanmaku = nil } })) {
            Button("删除", role: .destructive) {
                if let target = pendingDeleteDanmaku {
                    danmakuMgr.deleteLocalDanmaku(for: target.epItem.fileName)
                    onDanmakuSaved()
                }
                pendingDeleteDanmaku = nil
            }
            Button("取消", role: .cancel) { pendingDeleteDanmaku = nil }
        } message: {
            Text("确定要删除「\(pendingDeleteDanmaku?.epTitle ?? "")」的本地弹幕吗？")
        }
        .alert("确认删除", isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } })) {
            Button("删除", role: .destructive) {
                if let target = pendingDelete {
                    onDeleteDownloaded(target, deleteLocalFile)
                    pendingDelete = nil
                }
            }
            Button("取消", role: .cancel) { pendingDelete = nil }
        } message: {
            Text("确定要删除「\(pendingDelete?.fileName ?? "")」吗？将同时移除本地缓存文件。")
        }
    }
}

private struct TvBoxMarqueeText: View {
    let text: String
    let font: Font
    @State private var containerWidth: CGFloat = 0
    @State private var textWidth: CGFloat = 0
    @State private var offsetX: CGFloat = 0

    var body: some View {
        let shouldScroll = textWidth > containerWidth && containerWidth > 0
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Text(text)
                    .font(font)
                    .lineLimit(1)
                    .fixedSize(horizontal: true, vertical: false)
                    .background(
                        GeometryReader { textGeo in
                            Color.clear.onAppear {
                                textWidth = textGeo.size.width
                            }
                            .onChange(of: text) { _ in
                                textWidth = textGeo.size.width
                                restartAnimation()
                            }
                        }
                    )
                    .offset(x: shouldScroll ? offsetX : 0)
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .leading)
            .clipped()
            .onAppear {
                containerWidth = geo.size.width
                restartAnimation()
            }
            .onChange(of: geo.size.width) { w in
                containerWidth = w
                restartAnimation()
            }
        }
        .frame(height: 22)
    }

    private func restartAnimation() {
        offsetX = 0
        let overflow = textWidth - containerWidth
        guard overflow > 4 else { return }
        let duration = max(3.0, Double(overflow) / 28.0)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) {
            withAnimation(.linear(duration: duration).repeatForever(autoreverses: true)) {
                offsetX = -overflow - 8
            }
        }
    }
}


final class LocalTsHlsServer: @unchecked Sendable {
    static let shared = LocalTsHlsServer()

    private let queue = DispatchQueue(label: "com.jaben.jools.localtshls")
    private let lock = NSLock()
    private var listener: NWListener?
    private var boundPort: UInt16 = 0
    private var filesByToken: [String: URL] = [:]
    private var tokenByPath: [String: String] = [:]

    func resetServer() async {
        let oldListener: NWListener? = lock.withLock {
            let l = listener
            listener = nil
            boundPort = 0
            tokenByPath.removeAll()
            return l
        }
        oldListener?.cancel()
    }

    func url(for fileURL: URL) async -> URL? {
        let port = await startIfNeeded()
        guard port > 0 else { return nil }
        let token: String = lock.withLock {
            if let existing = tokenByPath[fileURL.path] {
                return existing
            }
            let fresh = UUID().uuidString.replacingOccurrences(of: "-", with: "")
            tokenByPath[fileURL.path] = fresh
            filesByToken[fresh] = fileURL
            return fresh
        }
        return URL(string: "http://127.0.0.1:\(port)/play/\(token)/index.m3u8")
    }

    private func startIfNeeded() async -> UInt16 {
        let currentPort: UInt16 = lock.withLock {
            if let l = listener, l.state == .ready, boundPort > 0 {
                return boundPort
            }
            return 0
        }
        if currentPort > 0 { return currentPort }

        return await withCheckedContinuation { cont in
            queue.async { [weak self] in
                guard let self else { cont.resume(returning: 0); return }
                let existing: UInt16 = self.lock.withLock { self.boundPort }
                if existing > 0 { cont.resume(returning: existing); return }

                let params = NWParameters.tcp
                params.requiredLocalEndpoint = NWEndpoint.hostPort(host: .ipv4(.loopback), port: .any)
                guard let newListener = try? NWListener(using: params) else {
                    cont.resume(returning: 0)
                    return
                }
                var resumed = false
                newListener.stateUpdateHandler = { [weak self] state in
                    guard let self else { return }
                    switch state {
                    case .ready:
                        let p = newListener.port?.rawValue ?? 0
                        self.lock.withLock {
                            self.listener = newListener
                            self.boundPort = p
                        }
                        if !resumed {
                            resumed = true
                            cont.resume(returning: p)
                        }
                    case .failed, .cancelled:
                        self.lock.withLock {
                            self.listener = nil
                            self.boundPort = 0
                            self.tokenByPath.removeAll()
                        }
                        if !resumed {
                            resumed = true
                            cont.resume(returning: 0)
                        }
                    default:
                        break
                    }
                }
                newListener.newConnectionHandler = { [weak self] conn in
                    self?.handleConnection(conn)
                }
                newListener.start(queue: self.queue)
            }
        }
    }

    private func handleConnection(_ conn: NWConnection) {
        conn.start(queue: queue)
        readRequest(conn: conn, buffer: Data())
    }

    private func readRequest(conn: NWConnection, buffer: Data) {
        conn.receive(minimumIncompleteLength: 1, maximumLength: 16384) { [weak self] data, _, isComplete, error in
            guard let self else { conn.cancel(); return }
            if let error {
                _ = error
                conn.cancel()
                return
            }
            var acc = buffer
            if let data { acc.append(data) }
            if let range = acc.range(of: Data("\r\n\r\n".utf8)) {
                let headerData = acc.subdata(in: 0..<range.lowerBound)
                let reqStr = String(data: headerData, encoding: .utf8) ?? ""
                self.dispatchRequest(reqStr, conn: conn)
                return
            }
            if isComplete || acc.count > 65536 {
                conn.cancel()
                return
            }
            self.readRequest(conn: conn, buffer: acc)
        }
    }

    private func dispatchRequest(_ reqStr: String, conn: NWConnection) {
        let lines = reqStr.components(separatedBy: "\r\n")
        guard let firstLine = lines.first else { conn.cancel(); return }
        let parts = firstLine.split(separator: " ")
        guard parts.count >= 2 else { conn.cancel(); return }
        let method = String(parts[0]).uppercased()
        let rawPath = String(parts[1]).split(separator: "?").first.map(String.init) ?? ""
        let pathComps = rawPath.split(separator: "/").map(String.init)
        guard pathComps.count >= 3, pathComps[0] == "play",
              let fileURL: URL = lock.withLock({ filesByToken[pathComps[1]] }) else {
            let notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            conn.send(content: Data(notFound.utf8), completion: .contentProcessed { _ in conn.cancel() })
            return
        }

        let target = pathComps[2]
        if target == "index.m3u8" {
            let dur = estimateTsDurationSeconds(fileURL: fileURL)
            let targetDur = max(1, Int(ceil(dur)))
            let durStr = String(format: "%.3f", dur)
            let m3u8 = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:\(targetDur)\n#EXT-X-MEDIA-SEQUENCE:0\n#EXT-X-PLAYLIST-TYPE:VOD\n#EXTINF:\(durStr),\nvideo.ts\n#EXT-X-ENDLIST\n"
            let body = Data(m3u8.utf8)
            let hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/vnd.apple.mpegurl\r\nContent-Length: \(body.count)\r\nConnection: close\r\n\r\n"
            var resp = Data(hdr.utf8)
            if method != "HEAD" { resp.append(body) }
            conn.send(content: resp, contentContext: .finalMessage, isComplete: true, completion: .contentProcessed { _ in
                self.queue.asyncAfter(deadline: .now() + 0.05) { conn.cancel() }
            })
            return
        }

        if target == "video.ts" {
            let headOff = tsHeaderOffset(fileURL: fileURL)
            guard let attrs = try? FileManager.default.attributesOfItem(atPath: fileURL.path),
                  let rawTotalSize = (attrs[.size] as? NSNumber)?.int64Value,
                  rawTotalSize > headOff,
                  let fh = try? FileHandle(forReadingFrom: fileURL) else {
                let notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                conn.send(content: Data(notFound.utf8), completion: .contentProcessed { _ in conn.cancel() })
                return
            }
            let totalSize = rawTotalSize - headOff

            var startByte: Int64 = 0
            var endByte: Int64 = totalSize - 1
            var isPartial = false
            for line in lines.dropFirst() {
                if line.lowercased().hasPrefix("range:") {
                    let val = line.dropFirst(6).trimmingCharacters(in: .whitespaces)
                    if val.lowercased().hasPrefix("bytes=") {
                        let rangePart = String(val.dropFirst(6))
                        let bounds = rangePart.split(separator: "-", omittingEmptySubsequences: false).map(String.init)
                        if bounds.count == 2 {
                            if let s = Int64(bounds[0]) {
                                startByte = max(0, min(s, totalSize - 1))
                                if let e = Int64(bounds[1]), e >= startByte {
                                    endByte = min(e, totalSize - 1)
                                }
                                isPartial = true
                            }
                        }
                    }
                    break
                }
            }

            let contentLen = max(0, endByte - startByte + 1)
            let statusLine = isPartial ? "HTTP/1.1 206 Partial Content" : "HTTP/1.1 200 OK"
            var hdr = "\(statusLine)\r\nContent-Type: video/mp2t\r\nAccept-Ranges: bytes\r\nContent-Length: \(contentLen)\r\n"
            if isPartial {
                hdr += "Content-Range: bytes \(startByte)-\(endByte)/\(totalSize)\r\n"
            }
            hdr += "Connection: close\r\n\r\n"

            if method == "HEAD" {
                try? fh.close()
                conn.send(content: Data(hdr.utf8), contentContext: .finalMessage, isComplete: true, completion: .contentProcessed { _ in
                    self.queue.asyncAfter(deadline: .now() + 0.05) { conn.cancel() }
                })
                return
            }

            try? fh.seek(toOffset: UInt64(headOff + startByte))
            conn.send(content: Data(hdr.utf8), completion: .contentProcessed { [weak self] err in
                if err != nil {
                    try? fh.close()
                    conn.cancel()
                    return
                }
                self?.streamFileChunks(conn: conn, fh: fh, remaining: contentLen)
            })
            return
        }

        conn.cancel()
    }

    private var durationByPath: [String: Double] = [:]
    private var headerOffsetByPath: [String: Int64] = [:]

    private func tsHeaderOffset(fileURL: URL) -> Int64 {
        if let cached = lock.withLock({ headerOffsetByPath[fileURL.path] }) {
            return cached
        }
        var found: Int64 = 0
        if let fh = try? FileHandle(forReadingFrom: fileURL) {
            let probe = (try? fh.read(upToCount: 524_288)) ?? Data()
            try? fh.close()
            let bytes = [UInt8](probe)
            if bytes.count > 377, !(bytes[0] == 0x47 && bytes[188] == 0x47 && bytes[376] == 0x47) {
                let limit = bytes.count - 377
                for off in 1..<limit {
                    if bytes[off] == 0x47 && bytes[off + 188] == 0x47 && bytes[off + 376] == 0x47 &&
                       (off + 564 >= bytes.count || bytes[off + 564] == 0x47) {
                        found = Int64(off)
                        break
                    }
                }
            }
        }
        lock.withLock { headerOffsetByPath[fileURL.path] = found }
        return found
    }

    private func estimateTsDurationSeconds(fileURL: URL) -> Double {
        if let cached = lock.withLock({ durationByPath[fileURL.path] }) {
            return cached
        }
        guard let attrs = try? FileManager.default.attributesOfItem(atPath: fileURL.path),
              let totalSize = (attrs[.size] as? NSNumber)?.int64Value,
              totalSize >= 188,
              let fh = try? FileHandle(forReadingFrom: fileURL) else {
            return 7200.0
        }
        defer { try? fh.close() }
        let scanSize: Int64 = min(totalSize, 262_144)
        let headData = (try? fh.read(upToCount: Int(scanSize))) ?? Data()
        let tailOffset = max(Int64(0), totalSize - scanSize)
        try? fh.seek(toOffset: UInt64(tailOffset))
        let tailData = (try? fh.read(upToCount: Int(scanSize))) ?? Data()

        let firstPts = scanTsTimestamps(in: headData, wantFirst: true)
        let lastPts = scanTsTimestamps(in: tailData, wantFirst: false)
        var dur = 7200.0
        if let s = firstPts, let e = lastPts {
            var diff = e - s
            if diff < 0 {
                // 33-bit 90kHz PTS wraparound (~26.5 hours)
                diff += 8589934592.0 / 90000.0
            }
            if diff > 1.0 && diff < 43200.0 {
                dur = diff
            }
        }
        lock.withLock { durationByPath[fileURL.path] = dur }
        return dur
    }

    private func scanTsTimestamps(in data: Data, wantFirst: Bool) -> Double? {
        let bytes = [UInt8](data)
        let count = bytes.count
        guard count >= 188 else { return nil }
        var startIdx = 0
        while startIdx + 188 < count {
            if bytes[startIdx] == 0x47 && bytes[startIdx + 188] == 0x47 {
                break
            }
            startIdx += 1
        }
        var found: Double? = nil
        var i = startIdx
        while i + 188 <= count {
            if bytes[i] == 0x47 {
                let afc = (bytes[i + 3] & 0x30) >> 4
                // Check PCR in adaptation field
                if afc == 2 || afc == 3 {
                    let adLen = Int(bytes[i + 4])
                    if adLen >= 7 && i + 5 + 6 <= i + 188 && (bytes[i + 5] & 0x10) != 0 {
                        let pcrBase: UInt64 = (UInt64(bytes[i + 6]) << 25)
                            | (UInt64(bytes[i + 7]) << 17)
                            | (UInt64(bytes[i + 8]) << 9)
                            | (UInt64(bytes[i + 9]) << 1)
                            | (UInt64(bytes[i + 10]) >> 7)
                        let sec = Double(pcrBase) / 90000.0
                        if wantFirst { return sec }
                        found = sec
                    }
                }
                // Check PES PTS if payload present
                let pusi = (bytes[i + 1] & 0x40) != 0
                if pusi && (afc == 1 || afc == 3) {
                    var payloadOff = i + 4
                    if afc == 3 { payloadOff += 1 + Int(bytes[i + 4]) }
                    if payloadOff + 14 <= i + 188,
                       bytes[payloadOff] == 0x00, bytes[payloadOff + 1] == 0x00, bytes[payloadOff + 2] == 0x01,
                       (bytes[payloadOff + 7] & 0x80) != 0 {
                        let p0 = payloadOff + 9
                        let pts: UInt64 = (UInt64(bytes[p0] & 0x0E) << 29)
                            | (UInt64(bytes[p0 + 1]) << 22)
                            | (UInt64(bytes[p0 + 2] & 0xFE) << 14)
                            | (UInt64(bytes[p0 + 3]) << 7)
                            | (UInt64(bytes[p0 + 4] & 0xFE) >> 1)
                        let sec = Double(pts) / 90000.0
                        if wantFirst { return sec }
                        found = sec
                    }
                }
                i += 188
            } else {
                i += 1
            }
        }
        return found
    }

    private func streamFileChunks(conn: NWConnection, fh: FileHandle, remaining: Int64) {
        if remaining <= 0 {
            try? fh.close()
            conn.send(content: Data(), contentContext: .finalMessage, isComplete: true, completion: .contentProcessed { _ in
                self.queue.asyncAfter(deadline: .now() + 0.05) { conn.cancel() }
            })
            return
        }
        let toRead = Int(min(Int64(262_144), remaining))
        let chunk = (try? fh.read(upToCount: toRead)) ?? Data()
        if chunk.isEmpty {
            try? fh.close()
            conn.send(content: Data(), contentContext: .finalMessage, isComplete: true, completion: .contentProcessed { _ in
                self.queue.asyncAfter(deadline: .now() + 0.05) { conn.cancel() }
            })
            return
        }
        let nextRem = remaining - Int64(chunk.count)
        conn.send(content: chunk, completion: .contentProcessed { [weak self] err in
            if err != nil {
                try? fh.close()
                conn.cancel()
                return
            }
            self?.streamFileChunks(conn: conn, fh: fh, remaining: nextRem)
        })
    }
}


private struct TvBoxCollapsibleEpisodeGrid: View {
    let episodes: [VodEpisode]
    let currentEpisodeIndex: Int
    let darkOverlay: Bool
    let onSelectEpisode: (Int) -> Void

    @State private var expandedGroups: Set<Int> = []
    @State private var lastSyncedSignature: String = ""

    private let groupSize = 50

    private var signature: String {
        "\(episodes.count)_\(currentEpisodeIndex)"
    }

    private func syncDefaultExpanded() {
        let activeGroup = max(0, currentEpisodeIndex) / groupSize
        expandedGroups = [activeGroup]
        lastSyncedSignature = signature
    }

    var body: some View {
        Group {
            if episodes.count <= groupSize {
                episodeGrid(range: 0..<episodes.count)
            } else {
                let totalGroups = (episodes.count + groupSize - 1) / groupSize
                VStack(spacing: 8) {
                    ForEach(0..<totalGroups, id: \.self) { g in
                        let start = g * groupSize
                        let end = min(start + groupSize, episodes.count)
                        let isExpanded = expandedGroups.contains(g)
                        let hasActive = currentEpisodeIndex >= start && currentEpisodeIndex < end

                        Button {
                            withAnimation(.easeInOut(duration: 0.2)) {
                                if isExpanded {
                                    expandedGroups.remove(g)
                                } else {
                                    expandedGroups.insert(g)
                                }
                            }
                        } label: {
                            HStack {
                                Text("第 \(start + 1) - \(end) 集")
                                    .font(.system(size: 12.5, weight: hasActive ? .bold : .semibold))
                                    .foregroundColor(darkOverlay ? .white : .primary)
                                Spacer()
                                Text(isExpanded ? "收起 ▲" : "展开 ▼")
                                    .font(.system(size: 11.5))
                                    .foregroundColor(darkOverlay ? .white.opacity(0.78) : .secondary)
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 9)
                            .background(
                                darkOverlay
                                ? (hasActive ? Color.accentColor.opacity(0.35) : Color.white.opacity(0.12))
                                : (hasActive ? Color.accentColor.opacity(0.14) : Color(.tertiarySystemBackground))
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 8))
                        }
                        .buttonStyle(.plain)

                        if isExpanded {
                            episodeGrid(range: start..<end)
                        }
                    }
                }
            }
        }
        .onAppear {
            if lastSyncedSignature != signature { syncDefaultExpanded() }
        }
        .onChange(of: signature) { _ in
            syncDefaultExpanded()
        }
    }

    @ViewBuilder
    private func episodeGrid(range: Range<Int>) -> some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 4), spacing: 8) {
            ForEach(Array(range), id: \.self) { idx in
                episodeCell(idx: idx, ep: episodes[idx])
            }
        }
    }

    @ViewBuilder
    private func episodeCell(idx: Int, ep: VodEpisode) -> some View {
        let sel = idx == currentEpisodeIndex
        let bgColor: Color = sel
            ? Color.accentColor
            : (darkOverlay ? Color.white.opacity(0.12) : Color(.systemBackground))
        let fgColor: Color = sel ? .white : (darkOverlay ? .white : .primary)

        Button {
            onSelectEpisode(idx)
        } label: {
            Text(ep.name)
                .font(.system(size: 12))
                .lineLimit(1)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 8)
                .background(bgColor)
                .foregroundColor(fgColor)
                .clipShape(RoundedRectangle(cornerRadius: 8))
        }
        .buttonStyle(.plain)
    }
}

private struct TvBoxCloudDriveLoginSheet: View {
    var onChanged: () -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var selectedDrive: CloudDriveType = .ali
    @State private var qrSession: CloudDriveQrSession? = nil
    @State private var qrImage: UIImage? = nil
    @State private var statusText = "正在获取登录二维码..."
    @State private var isLoadingQr = false
    @State private var refreshTrigger = 0
    @State private var isLoggedIn = false
    @State private var showManualInput = false
    @State private var manualDraft = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    Picker("网盘", selection: $selectedDrive) {
                        ForEach(CloudDriveType.allCases) { drive in
                            Text(TvBoxCloudDriveAuthManager.shared.isLoggedIn(drive) ? "✓ \(drive.displayName)" : drive.displayName)
                                .tag(drive)
                        }
                    }
                    .pickerStyle(.segmented)

                    ZStack {
                        RoundedRectangle(cornerRadius: 16, style: .continuous)
                            .fill(Color.white)
                            .shadow(color: .black.opacity(0.08), radius: 8, y: 2)
                        if isLoadingQr {
                            ProgressView()
                        } else if let qrImage {
                            Image(uiImage: qrImage)
                                .interpolation(.none)
                                .resizable()
                                .scaledToFit()
                                .padding(14)
                        } else {
                            Text("暂无二维码")
                                .font(.system(size: 13))
                                .foregroundColor(.gray)
                        }
                    }
                    .frame(width: 210, height: 210)

                    HStack(spacing: 6) {
                        if isLoggedIn {
                            Text("已登录")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundColor(.green)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(Color.green.opacity(0.15))
                                .clipShape(Capsule())
                        }
                        Text(statusText)
                            .font(.system(size: 12.5))
                            .foregroundColor(.secondary)
                            .multilineTextAlignment(.center)
                    }

                    HStack(spacing: 12) {
                        Button("刷新二维码") {
                            refreshTrigger += 1
                        }
                        .buttonStyle(.bordered)
                        if isLoggedIn {
                            Button("清除凭证", role: .destructive) {
                                TvBoxCloudDriveAuthManager.shared.clearCredential(selectedDrive)
                                isLoggedIn = false
                                manualDraft = ""
                                onChanged()
                            }
                            .buttonStyle(.bordered)
                        }
                    }

                    Button(showManualInput ? "收起手动输入" : "手动粘贴 Token / Cookie") {
                        showManualInput.toggle()
                    }
                    .font(.system(size: 12.5))

                    if showManualInput {
                        VStack(spacing: 8) {
                            TextField("\(selectedDrive.displayName) Token / Cookie", text: $manualDraft, axis: .vertical)
                                .lineLimit(2...4)
                                .textFieldStyle(.roundedBorder)
                            Button("保存凭证") {
                                TvBoxCloudDriveAuthManager.shared.saveCredential(selectedDrive, credential: manualDraft)
                                isLoggedIn = !manualDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                                onChanged()
                            }
                            .buttonStyle(.borderedProminent)
                            .frame(maxWidth: .infinity)
                        }
                    }
                }
                .padding()
            }
            .navigationTitle("网盘扫码登录")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { dismiss() }
                }
            }
            .task(id: "\(selectedDrive.rawValue)_\(refreshTrigger)") {
                isLoggedIn = TvBoxCloudDriveAuthManager.shared.isLoggedIn(selectedDrive)
                manualDraft = TvBoxCloudDriveAuthManager.shared.getCredential(selectedDrive)
                isLoadingQr = true
                qrImage = nil
                qrSession = nil
                statusText = "正在获取\(selectedDrive.displayName)二维码..."
                do {
                    let s = try await TvBoxCloudDriveAuthManager.shared.generateQrSession(for: selectedDrive)
                    isLoadingQr = false
                    qrSession = s
                    qrImage = JoolsQRGenerator.makeQRImage(from: s.qrContent, size: 520)
                    statusText = selectedDrive.appHint
                } catch {
                    isLoadingQr = false
                    statusText = "获取二维码失败：\(error.localizedDescription)"
                }
            }
            .task(id: qrSession?.tokenOrSign) {
                guard let activeSession = qrSession else { return }
                while !Task.isCancelled {
                    try? await Task.sleep(nanoseconds: 2_000_000_000)
                    guard !Task.isCancelled else { break }
                    let poll = await TvBoxCloudDriveAuthManager.shared.pollQrStatus(activeSession)
                    switch poll {
                    case .waiting:
                        break
                    case .scanned:
                        statusText = "已扫码，请在手机上点击确认登录"
                    case .expired:
                        statusText = "二维码已过期，请点击「刷新二维码」"
                        return
                    case .success(let cred):
                        TvBoxCloudDriveAuthManager.shared.saveCredential(activeSession.drive, credential: cred)
                        isLoggedIn = true
                        manualDraft = cred
                        statusText = "\(activeSession.drive.displayName)登录成功！已自动保存凭证"
                        onChanged()
                        return
                    case .error(let msg):
                        statusText = msg
                    }
                }
            }
        }
    }
}

@MainActor
private final class TvBoxSystemVolumeHelper {
    static let shared = TvBoxSystemVolumeHelper()
    private lazy var volumeView: MPVolumeView = {
        let v = MPVolumeView(frame: CGRect(x: -1000, y: -1000, width: 1, height: 1))
        v.isHidden = true
        return v
    }()

    private func slider() -> UISlider? {
        if volumeView.superview == nil,
           let win = UIApplication.shared.connectedScenes
            .compactMap({ $0 as? UIWindowScene })
            .flatMap({ $0.windows })
            .first(where: { $0.isKeyWindow }) ?? UIApplication.shared.connectedScenes
            .compactMap({ $0 as? UIWindowScene })
            .flatMap({ $0.windows }).first {
            win.addSubview(volumeView)
        }
        return volumeView.subviews.first(where: { $0 is UISlider }) as? UISlider
    }

    func currentVolume() -> Float {
        slider()?.value ?? AVAudioSession.sharedInstance().outputVolume
    }

    func setVolume(_ value: Float) {
        let clamped = min(max(0.0, value), 1.0)
        if let s = slider() {
            s.value = clamped
        }
    }
}


@MainActor
private enum TvBoxDownloadNoticePrefs {
    private static var shownThisLaunch = false
    private static let foreverKey = "jools_tvbox_download_notice_dismissed_forever"

    static func shouldShow() -> Bool {
        if UserDefaults.standard.bool(forKey: foreverKey) || shownThisLaunch {
            return false
        }
        shownThisLaunch = true
        return true
    }

    static func dismissForever() {
        UserDefaults.standard.set(true, forKey: foreverKey)
    }
}


private struct TvBoxCacheMoreData: Identifiable {
    let id = UUID().uuidString
    let folderName: String
    let detail: VodDetail
    let episodes: [VodEpisode]
    let rankedCandidates: [VodItem]
    let sites: [TvBoxSite]
    let cachedEpKeys: Set<String>
}

private struct TvBoxCacheMoreSheet: View {
    let data: TvBoxCacheMoreData
    let onConfirm: ([VodEpisode], Bool) async -> Int
    @Environment(\.dismiss) private var dismiss

    @State private var selectedIndices: Set<Int> = []
    @State private var downloadDanmaku: Bool = true
    @State private var isSubmitting: Bool = false

    private func epKey(_ name: String) -> String {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if let range = clean.range(of: "\\d+", options: .regularExpression),
           let num = Int(clean[range]) {
            return "ep_\(num)"
        }
        return clean
    }

    var body: some View {
        let uncachedIndices = data.episodes.indices.filter { !data.cachedEpKeys.contains(epKey(data.episodes[$0].name)) }
        NavigationStack {
            VStack(spacing: 10) {
                let meta = [data.detail.item.vodYear, data.detail.item.vodArea, data.detail.item.vodRemarks]
                    .filter { !$0.isEmpty }.joined(separator: " · ")
                if !meta.isEmpty || !data.detail.item.vodContent.isEmpty {
                    VStack(alignment: .leading, spacing: 3) {
                        if !meta.isEmpty {
                            Text(meta)
                                .font(.system(size: 12))
                                .foregroundColor(.accentColor)
                                .lineLimit(1)
                        }
                        if !data.detail.item.vodContent.isEmpty {
                            Text(data.detail.item.vodContent)
                                .font(.system(size: 12))
                                .foregroundColor(.secondary)
                                .lineLimit(2)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal)
                }

                Toggle("同时下载弹幕", isOn: $downloadDanmaku)
                    .padding(.horizontal)
                    .padding(.top, 2)

                HStack {
                    Text("已选 \(selectedIndices.count) / \(data.episodes.count) 集")
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                    Spacer()
                    Button(uncachedIndices.isEmpty ? "已全部缓存" : (selectedIndices.count >= uncachedIndices.count ? "取消全选" : "全选未缓存")) {
                        if selectedIndices.count >= uncachedIndices.count {
                            selectedIndices.removeAll()
                        } else {
                            selectedIndices = Set(uncachedIndices)
                        }
                    }
                    .font(.system(size: 13))
                    .disabled(uncachedIndices.isEmpty)
                }
                .padding(.horizontal)

                List(data.episodes.indices, id: \.self) { idx in
                    let ep = data.episodes[idx]
                    let isCached = data.cachedEpKeys.contains(epKey(ep.name))
                    let checked = !isCached && selectedIndices.contains(idx)
                    Button {
                        if !isCached {
                            if checked { selectedIndices.remove(idx) } else { selectedIndices.insert(idx) }
                        }
                    } label: {
                        HStack {
                            Image(systemName: isCached ? "checkmark.circle.fill" : (checked ? "checkmark.circle.fill" : "circle"))
                                .foregroundColor(isCached ? .secondary.opacity(0.45) : (checked ? .accentColor : .secondary))
                            Text(ep.name)
                                .foregroundColor(isCached ? .secondary : .primary)
                                .lineLimit(1)
                            Spacer()
                            if isCached {
                                Text("已存在")
                                    .font(.system(size: 11))
                                    .foregroundColor(.accentColor)
                            }
                        }
                    }
                    .disabled(isCached)
                }
            }
            .navigationTitle(data.folderName)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("取消") { dismiss() }.disabled(isSubmitting)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("下载(\(selectedIndices.count))") {
                        let epsToDl = selectedIndices.sorted().compactMap { data.episodes.indices.contains($0) ? data.episodes[$0] : nil }
                        dismiss()
                        Task {
                            _ = await onConfirm(epsToDl, downloadDanmaku)
                        }
                    }
                    .disabled(selectedIndices.isEmpty)
                }
            }
        }
    }
}


private struct TvBoxOrganizeSheetView: View {
    @ObservedObject private var repo = TvBoxRepository.shared
    @Binding var isPresented: Bool

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 14) {
                let st = repo.organizeState
                let pct = Int((st.progress * 100.0).rounded())
                VStack(alignment: .leading, spacing: 8) {
                    ProgressView(value: st.progress)
                    HStack {
                        Text("进度 \(st.completedSteps)/\(st.totalSteps)")
                            .font(.caption)
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                        Spacer()
                        Text("\(pct)%")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(.accentColor)
                            .lineLimit(1)
                    }
                    Text(st.currentLabel.isEmpty ? "准备整理内置与自建订阅源..." : st.currentLabel)
                        .font(.subheadline)
                        .lineLimit(2)
                    Text("内置 \(st.builtinSubCount) · 自建 \(st.customSubCount) · 保留 \(st.collectedSiteCount) 站（已去重 \(st.duplicateSkippedCount)）")
                        .font(.caption)
                        .foregroundColor(.accentColor)
                        .lineLimit(1)
                }
                .padding(.horizontal)
                .padding(.top, 8)

                if !st.subLogs.isEmpty {
                    List(Array(st.subLogs.reversed().enumerated()), id: \.offset) { _, line in
                        Text(line)
                            .font(.caption)
                            .foregroundColor(line.hasPrefix("[失败]") ? .red : .secondary)
                    }
                    .listStyle(.plain)
                } else {
                    Spacer()
                }

                HStack(spacing: 12) {
                    if st.isRunning {
                        Button {
                            isPresented = false
                        } label: {
                            Text("最小化")
                                .frame(maxWidth: .infinity)
                                .lineLimit(1)
                        }
                        .buttonStyle(.borderedProminent)
                    } else {
                        Button {
                            repo.startOrganizeAllSubscriptions(forceRestart: true)
                        } label: {
                            Text("重新整理")
                                .frame(maxWidth: .infinity)
                                .lineLimit(1)
                        }
                        .buttonStyle(.bordered)

                        Button {
                            isPresented = false
                        } label: {
                            Text("完成")
                                .frame(maxWidth: .infinity)
                                .lineLimit(1)
                        }
                        .buttonStyle(.borderedProminent)
                    }
                }
                .padding()
            }
            .navigationTitle(repo.organizeState.isRunning ? "正在整理全部影视源" : "影视源整理")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}
