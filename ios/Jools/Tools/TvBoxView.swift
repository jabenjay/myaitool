import SwiftUI
import AVKit
import WebKit

struct TvBoxView: View {
    @ObservedObject var prefs: AppPreferences
    var onOpenBrowser: ((String) -> Void)? = nil
    @StateObject private var repo = TvBoxRepository.shared
    @StateObject private var danmakuMgr = TvBoxDanmakuManager.shared
    @Environment(\.horizontalSizeClass) private var hSizeClass

    @State private var parsedConfig: TvBoxParsedConfig? = nil
    @State private var activeRepoEntry: TvBoxRepoEntry? = nil
    @State private var activeSite: TvBoxSite? = nil
    @State private var categories: [VodCategory] = []
    @State private var knownSitesByKey: [String: TvBoxSite] = [:]
    @State private var selectedCategoryId: String = ""
    @State private var vodItems: [VodItem] = []

    @State private var isLoadingConfig = false
    @State private var isLoadingVod = false
    @State private var isLoadingDetail = false
    @State private var configError: String? = nil
    @State private var vodMessage: String? = nil
    @State private var searchQuery: String = ""

    @State private var selectedDetail: VodDetail? = nil
    @State private var currentLineIndex: Int = 0
    @State private var currentEpisodeIndex: Int = 0
    @State private var resolvedStreamURL: String = ""
    @State private var sniffingURL: String? = nil
    @State private var initialSeekSec: Double = 0

    @State private var player = AVPlayer()
    @State private var isPlaying = false
    @State private var currentTimeSec: Double = 0
    @State private var durationSec: Double = 0
    @State private var playbackRate: Float = 1.0
    @State private var showPlayerControls = true
    @State private var isFullscreen = false

    @State private var danmakuComments: [DanmakuComment] = []
    @State private var danmakuLabel: String = ""
    @State private var isLoadingDanmaku = false

    @State private var showSettingsSheet = false
    @State private var showHistorySheet = false
    @State private var showDanmakuSearchSheet = false
    @State private var showDanmakuStyleSheet = false
    @State private var alertMessage: String? = nil
    @State private var browserFallbackItem: VodItem? = nil

    private let progressTimer = Timer.publish(every: 0.05, on: .main, in: .common).autoconnect()

    var body: some View {
        GeometryReader { geo in
            let isIPadWide = hSizeClass == .regular || geo.size.width >= 720

            ZStack {
                if let detail = selectedDetail {
                    detailAndPlayerView(detail: detail, isIPadWide: isIPadWide)
                } else {
                    browseView(isIPadWide: isIPadWide)
                }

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
        }
        .navigationTitle(selectedDetail?.item.vodName ?? "影视")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .navigationBarTrailing) {
                if selectedDetail != nil {
                    Button {
                        selectedDetail = nil
                        player.pause()
                        resolvedStreamURL = ""
                        sniffingURL = nil
                        danmakuComments = []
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
                Button { showHistorySheet = true } label: {
                    Image(systemName: "clock.arrow.circlepath")
                }
                Button { showSettingsSheet = true } label: {
                    Image(systemName: "slider.horizontal.3")
                }
            }
        }
        .onAppear {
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
        .onDisappear {
            player.pause()
        }
        .onReceive(progressTimer) { _ in
            guard selectedDetail != nil else { return }
            let t = player.currentTime().seconds
            if t.isFinite && t >= 0 { currentTimeSec = t }
            if let dur = player.currentItem?.duration.seconds, dur.isFinite, dur > 0 {
                durationSec = dur
            }
            isPlaying = player.timeControlStatus == .playing
        }
        .fullScreenCover(isPresented: $isFullscreen) {
            if let detail = selectedDetail {
                ZStack {
                    Color.black.ignoresSafeArea()
                    playerBox(detail: detail, fullscreenMode: true)
                }
            }
        }
        .sheet(isPresented: $showSettingsSheet) {
            TvBoxSettingsSheet(
                repo: repo,
                danmakuMgr: danmakuMgr,
                onSelectSub: { sub in
                    repo.selectSubscription(sub.id)
                    showSettingsSheet = false
                    loadSubscription(sub)
                }
            )
        }
        .sheet(isPresented: $showHistorySheet) {
            historySheet
        }
        .sheet(isPresented: $showDanmakuSearchSheet) {
            TvBoxDanmakuSearchSheet(
                initialKeyword: selectedDetail?.item.vodName ?? "",
                danmakuMgr: danmakuMgr
            ) { label, comments in
                danmakuLabel = label
                danmakuComments = comments
                showDanmakuSearchSheet = false
            }
        }
        .sheet(isPresented: $showDanmakuStyleSheet) {
            danmakuStyleSheet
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
                                        loadSubscription(sub, subRepo: r)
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
                                    Text(site.isHttpDirectSupported ? "直连" : "插件")
                                        .font(.system(size: 10, weight: .medium))
                                        .foregroundColor(site.isHttpDirectSupported ? .accentColor : .secondary)
                                }
                            }
                        }
                    }

                    if !categories.isEmpty {
                        Section("分类") {
                            ForEach(categories) { cat in
                                Button {
                                    selectCategory(cat)
                                } label: {
                                    Text(cat.typeName)
                                        .font(.system(size: 13.5))
                                        .foregroundColor(selectedCategoryId == cat.typeId ? .accentColor : .primary)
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
                                        loadSubscription(sub, subRepo: r)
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
                                    loadSubscription(s)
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
                    Spacer()
                }
                .padding(.horizontal, 14)
                .padding(.top, 6)

                HStack(spacing: 8) {
                    HStack(spacing: 6) {
                        Image(systemName: "magnifyingglass").foregroundColor(.secondary)
                        TextField("搜索片名、剧集或演员...", text: $searchQuery)
                            .submitLabel(.search)
                            .onSubmit { performSearch() }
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

                    Button("搜索") { performSearch() }
                        .buttonStyle(.borderedProminent)
                        .disabled(searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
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
                                ForEach(categories) { c in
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
                    LazyVGrid(columns: cols, spacing: 14) {
                        ForEach(vodItems) { item in
                            Button {
                                openVodItem(item)
                            } label: {
                                VStack(alignment: .leading, spacing: 6) {
                                    ZStack(alignment: .bottomTrailing) {
                                        Color(.secondarySystemBackground)
                                            .aspectRatio(0.72, contentMode: .fit)
                                            .overlay(
                                                TvBoxPosterImageView(urlString: item.vodPic)
                                            )
                                            .clipped()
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
    private func detailAndPlayerView(detail: VodDetail, isIPadWide: Bool) -> some View {
        if isIPadWide {
            HStack(alignment: .top, spacing: 16) {
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        playerBox(detail: detail, fullscreenMode: false)
                            .aspectRatio(16/9, contentMode: .fit)
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                        vodMetaCard(detail: detail)
                    }
                    .padding(16)
                }
                .frame(maxWidth: .infinity)

                ScrollView {
                    episodePane(detail: detail)
                        .padding(.vertical, 16)
                        .padding(.trailing, 16)
                }
                .frame(width: 360)
            }
        } else {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    playerBox(detail: detail, fullscreenMode: false)
                        .aspectRatio(16/9, contentMode: .fit)
                    VStack(alignment: .leading, spacing: 12) {
                        vodMetaCard(detail: detail)
                        episodePane(detail: detail)
                    }
                    .padding(.horizontal, 14)
                    .padding(.bottom, 20)
                }
            }
        }
    }

    @ViewBuilder
    private func playerBox(detail: VodDetail, fullscreenMode: Bool) -> some View {
        let epName = detail.playLines[safe: currentLineIndex]?.episodes[safe: currentEpisodeIndex]?.name ?? ""
        ZStack {
            Color.black
            TvBoxAVPlayerSurface(player: player)

            if danmakuMgr.settings.enabled && !danmakuComments.isEmpty {
                TvBoxDanmakuCanvasView(
                    comments: danmakuComments,
                    currentTimeSec: currentTimeSec,
                    settings: danmakuMgr.settings
                )
                .allowsHitTesting(false)
            }

            if sniffingURL != nil || resolvedStreamURL.isEmpty {
                VStack(spacing: 8) {
                    ProgressView().tint(.white)
                    Text("正在解析播放地址...").font(.system(size: 12)).foregroundColor(.white)
                }
            }

            if showPlayerControls {
                VStack {
                    HStack {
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
                    .padding(10)
                    .background(LinearGradient(colors: [Color.black.opacity(0.65), .clear], startPoint: .top, endPoint: .bottom))

                    Spacer()

                    VStack(spacing: 4) {
                        if durationSec > 0 {
                            Slider(
                                value: Binding(
                                    get: { min(max(currentTimeSec / durationSec, 0), 1) },
                                    set: { frac in
                                        let target = CMTime(seconds: frac * durationSec, preferredTimescale: 600)
                                        player.seek(to: target)
                                    }
                                )
                            )
                            .tint(.cyan)
                        }
                        HStack(spacing: 14) {
                            Button {
                                if player.timeControlStatus == .playing { player.pause() }
                                else { player.playImmediately(atRate: playbackRate) }
                            } label: {
                                Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                                    .foregroundColor(.white)
                                    .font(.system(size: 17))
                            }
                            Button {
                                let eps = detail.playLines[safe: currentLineIndex]?.episodes ?? []
                                if currentEpisodeIndex + 1 < eps.count {
                                    playEpisode(detail: detail, lineIdx: currentLineIndex, epIdx: currentEpisodeIndex + 1, seekSec: 0)
                                }
                            } label: {
                                Image(systemName: "forward.end.fill").foregroundColor(.white)
                            }
                            Text("\(formatSec(currentTimeSec)) / \(formatSec(durationSec))")
                                .font(.system(size: 11, design: .monospaced))
                                .foregroundColor(.white)
                            Spacer()
                            Button {
                                playbackRate = playbackRate == 1.0 ? 1.25 : (playbackRate == 1.25 ? 1.5 : (playbackRate == 1.5 ? 2.0 : 1.0))
                                if isPlaying { player.rate = playbackRate }
                            } label: {
                                Text("\(String(format: "%.2g", playbackRate))x")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(.white)
                            }
                            Button {
                                isFullscreen = !fullscreenMode
                            } label: {
                                Image(systemName: fullscreenMode ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right")
                                    .foregroundColor(.white)
                            }
                        }
                    }
                    .padding(10)
                    .background(LinearGradient(colors: [.clear, Color.black.opacity(0.72)], startPoint: .top, endPoint: .bottom))
                }
            }
        }
        .contentShape(Rectangle())
        .onTapGesture {
            showPlayerControls.toggle()
        }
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

            let eps = detail.playLines[safe: currentLineIndex]?.episodes ?? []
            Text("选集（共 \(eps.count) 集）").font(.system(size: 14, weight: .semibold))
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 4), spacing: 8) {
                ForEach(Array(eps.enumerated()), id: \.offset) { idx, ep in
                    let sel = idx == currentEpisodeIndex
                    Button {
                        playEpisode(detail: detail, lineIdx: currentLineIndex, epIdx: idx, seekSec: 0)
                    } label: {
                        Text(ep.name)
                            .font(.system(size: 12))
                            .lineLimit(1)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(sel ? Color.accentColor : Color(.systemBackground))
                            .foregroundColor(sel ? .white : .primary)
                            .clipShape(RoundedRectangle(cornerRadius: 8))
                    }
                    .buttonStyle(.plain)
                }
            }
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
            Form {
                Toggle("开启弹幕", isOn: Binding(
                    get: { danmakuMgr.settings.enabled },
                    set: { var s = danmakuMgr.settings; s.enabled = $0; danmakuMgr.saveSettings(s) }
                ))
                VStack(alignment: .leading) {
                    Text("透明度：\(Int(danmakuMgr.settings.opacity * 100))%")
                    Slider(value: Binding(
                        get: { danmakuMgr.settings.opacity },
                        set: { var s = danmakuMgr.settings; s.opacity = $0; danmakuMgr.saveSettings(s) }
                    ), in: 0.2...1.0)
                }
                VStack(alignment: .leading) {
                    Text("字号：\(Int(danmakuMgr.settings.fontSize))pt")
                    Slider(value: Binding(
                        get: { danmakuMgr.settings.fontSize },
                        set: { var s = danmakuMgr.settings; s.fontSize = $0; danmakuMgr.saveSettings(s) }
                    ), in: 12...24)
                }
                VStack(alignment: .leading) {
                    Text("显示区域：\(Int(danmakuMgr.settings.areaFraction * 100))%")
                    Slider(value: Binding(
                        get: { danmakuMgr.settings.areaFraction },
                        set: { var s = danmakuMgr.settings; s.areaFraction = $0; danmakuMgr.saveSettings(s) }
                    ), in: 0.25...1.0)
                }
                VStack(alignment: .leading) {
                    Text("弹幕速度：\(String(format: "%.1fx", danmakuMgr.settings.speedFactor))")
                    Slider(value: Binding(
                        get: { danmakuMgr.settings.speedFactor },
                        set: { var s = danmakuMgr.settings; s.speedFactor = $0; danmakuMgr.saveSettings(s) }
                    ), in: 0.6...1.8)
                }
                VStack(alignment: .leading) {
                    Text("时间偏移：\(String(format: "%+.1fs", danmakuMgr.settings.offsetSec))")
                    Slider(value: Binding(
                        get: { danmakuMgr.settings.offsetSec },
                        set: { var s = danmakuMgr.settings; s.offsetSec = $0; danmakuMgr.saveSettings(s) }
                    ), in: -15...15)
                }
            }
            .navigationTitle("弹幕显示设置")
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("完成") { showDanmakuStyleSheet = false }
                }
            }
        }
    }

    // MARK: - Actions

    private func loadSubscription(_ sub: TvBoxSubscription, subRepo: TvBoxRepoEntry? = nil) {
        Task {
            isLoadingConfig = true
            configError = nil
            do {
                let cfg = try await repo.loadConfig(sub: sub, overrideURL: subRepo?.url)
                if subRepo == nil && !cfg.repos.isEmpty && cfg.sites.isEmpty {
                    // 多仓模式：先保留全部集成源到左上角下拉菜单，再依次尝试加载默认子仓
                    parsedConfig = cfg
                    var loadedInner: TvBoxParsedConfig? = nil
                    var chosenEntry: TvBoxRepoEntry? = nil
                    for candidate in cfg.repos.prefix(5) {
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
                        let finalRepos = loadedInner.repos.isEmpty ? cfg.repos : loadedInner.repos
                        applyConfig(TvBoxParsedConfig(repos: finalRepos, sites: loadedInner.sites, parses: loadedInner.parses))
                    } else {
                        activeRepoEntry = cfg.repos.first
                        configError = "多仓已加载（共 \(cfg.repos.count) 个源），请点击左上角切换其他集成源"
                    }
                } else {
                    activeRepoEntry = subRepo
                    let preservedRepos = cfg.repos.isEmpty ? (parsedConfig?.repos ?? []) : cfg.repos
                    applyConfig(TvBoxParsedConfig(repos: preservedRepos, sites: cfg.sites, parses: cfg.parses))
                }
            } catch {
                configError = error.localizedDescription
            }
            isLoadingConfig = false
        }
    }

    private func applyConfig(_ cfg: TvBoxParsedConfig) {
        parsedConfig = cfg
        for s in cfg.sites { knownSitesByKey[s.key] = s }
        let saved = repo.savedActiveSiteKey()
        let preferred = cfg.sites.first(where: { $0.key == saved })
            ?? cfg.sites.first(where: { $0.isHttpDirectSupported })
            ?? cfg.sites.first
        if let preferred { selectSite(preferred) }
    }

    private func selectSite(_ site: TvBoxSite) {
        activeSite = site
        repo.saveActiveSiteKey(site.key)
        selectedCategoryId = ""
        Task {
            isLoadingVod = true
            vodMessage = nil
            if site.isHttpDirectSupported {
                do {
                    let (cats, items) = try await repo.fetchHomeAndCategories(site: site)
                    categories = cats
                    vodItems = items
                    if items.isEmpty { vodMessage = "该站点暂无返回影片，可尝试搜索或切换站点" }
                } catch {
                    categories = []
                    vodItems = []
                    vodMessage = error.localizedDescription
                }
            } else {
                categories = [VodCategory(typeId: "tv", typeName: "热门剧集"), VodCategory(typeId: "movie", typeName: "热门电影")]
                selectedCategoryId = "tv"
                vodItems = await repo.fetchDoubanHot(type: "tv")
                vodMessage = "当前站点「\(site.name)」为插件扩展源；下方展示热门片单，点击影片可聚合搜索站内可直连片源。"
            }
            isLoadingVod = false
        }
    }

    private func selectCategory(_ cat: VodCategory) {
        selectedCategoryId = cat.typeId
        Task {
            isLoadingVod = true
            if activeSite?.isHttpDirectSupported == true, let site = activeSite {
                vodItems = await repo.fetchCategoryPage(site: site, typeId: cat.typeId, page: 1)
            } else {
                vodItems = await repo.fetchDoubanHot(type: cat.typeId)
            }
            isLoadingVod = false
        }
    }

    private func performSearch() {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return }
        Task {
            isLoadingVod = true
            vodMessage = nil
            let httpSites = await repo.collectHttpDirectSites(currentSites: parsedConfig?.sites ?? [])
            for s in httpSites { knownSitesByKey[s.key] = s }
            var results: [VodItem] = []
            if let cur = activeSite, cur.isHttpDirectSupported {
                results = await repo.searchSite(site: cur, keyword: q)
            }
            if results.isEmpty {
                results = await repo.searchSitesConcurrently(sites: httpSites, keyword: q)
            }
            if results.isEmpty {
                results = await repo.searchDoubanSuggest(query: q)
            }
            vodItems = results
            if results.isEmpty {
                vodMessage = "未找到「\(q)」相关影片"
            }
            isLoadingVod = false
        }
    }

    private func openVodItem(_ item: VodItem, resumeLine: Int = 0, resumeEp: Int = 0, resumeSec: Double = 0) {
        Task {
            isLoadingDetail = true
            if item.siteKey == "__douban_hot__" {
                let httpSites = await repo.collectHttpDirectSites(currentSites: parsedConfig?.sites ?? [])
                for s in httpSites { knownSitesByKey[s.key] = s }
                let found = await repo.searchSitesConcurrently(sites: httpSites, keyword: item.vodName)
                guard let match = found.first(where: { $0.vodName.localizedCaseInsensitiveContains(item.vodName) }) ?? found.first,
                      let matchSite = httpSites.first(where: { $0.key == match.siteKey }) ?? knownSitesByKey[match.siteKey] else {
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
                guard let site = parsedConfig?.sites.first(where: { $0.key == item.siteKey })
                    ?? knownSitesByKey[item.siteKey]
                    ?? TvBoxRepository.builtinDirectCmsSites.first(where: { $0.key == item.siteKey })
                    ?? activeSite else {
                    isLoadingDetail = false
                    return
                }
                do {
                    let detail = try await repo.fetchVodDetail(site: site, vodId: item.vodId)
                    isLoadingDetail = false
                    selectedDetail = detail
                    playEpisode(detail: detail, lineIdx: resumeLine, epIdx: resumeEp, seekSec: resumeSec)
                } catch {
                    isLoadingDetail = false
                    alertMessage = error.localizedDescription
                }
            }
        }
    }

    private func playEpisode(detail: VodDetail, lineIdx: Int, epIdx: Int, seekSec: Double) {
        guard !detail.playLines.isEmpty else { return }
        let safeLine = min(max(0, lineIdx), detail.playLines.count - 1)
        let eps = detail.playLines[safeLine].episodes
        guard !eps.isEmpty else { return }
        let safeEp = min(max(0, epIdx), eps.count - 1)
        let ep = eps[safeEp]

        currentLineIndex = safeLine
        currentEpisodeIndex = safeEp
        initialSeekSec = seekSec

        let raw = ep.url.trimmingCharacters(in: .whitespacesAndNewlines)
        let lower = raw.lowercased()
        if lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains(".flv") || lower.hasSuffix(".ts") {
            sniffingURL = nil
            loadStreamInPlayer(urlStr: raw, seekSec: seekSec)
        } else {
            let prefix = parsedConfig?.parses.first(where: { $0.type == 0 || $0.type == 1 })?.url ?? activeSite?.playUrl ?? ""
            let target = (!prefix.isEmpty && !raw.hasPrefix(prefix)) ? "\(prefix)\(raw)" : raw
            resolvedStreamURL = ""
            sniffingURL = target
        }

        repo.saveHistory(TvBoxWatchHistory(
            siteKey: detail.item.siteKey, siteName: detail.item.siteName,
            vodId: detail.item.vodId, vodName: detail.item.vodName, vodPic: detail.item.vodPic,
            episodeName: ep.name, lineIndex: safeLine, episodeIndex: safeEp,
            positionSec: seekSec, updatedAt: Date().timeIntervalSince1970
        ))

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

    private func loadStreamInPlayer(urlStr: String, seekSec: Double) {
        resolvedStreamURL = urlStr
        guard let url = URL(string: urlStr) else { return }
        let item = AVPlayerItem(url: url)
        player.replaceCurrentItem(with: item)
        if seekSec > 0 {
            player.seek(to: CMTime(seconds: seekSec, preferredTimescale: 600))
        }
        player.playImmediately(atRate: playbackRate)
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

    func makeUIView(context: Context) -> PlayerContainerView {
        let view = PlayerContainerView()
        view.playerLayer.player = player
        view.playerLayer.videoGravity = .resizeAspect
        return view
    }

    func updateUIView(_ uiView: PlayerContainerView, context: Context) {
        if uiView.playerLayer.player !== player {
            uiView.playerLayer.player = player
        }
    }

    final class PlayerContainerView: UIView {
        override static var layerClass: AnyClass { AVPlayerLayer.self }
        var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
    }
}

struct TvBoxDanmakuCanvasView: View {
    let comments: [DanmakuComment]
    let currentTimeSec: Double
    let settings: DanmakuSettings

    var body: some View {
        GeometryReader { geo in
            let curSec = currentTimeSec + settings.offsetSec
            let scrollDuration = 7.0 / settings.speedFactor
            let fixedDuration = 4.0
            let lineHeight = settings.fontSize + 8
            let usableHeight = geo.size.height * settings.areaFraction
            let maxTracks = max(2, Int(usableHeight / lineHeight))
            let visible = activeWindow(curSec: curSec, scrollDuration: scrollDuration, fixedDuration: fixedDuration)

            ZStack(alignment: .topLeading) {
                ForEach(visible, id: \.0) { idx, c in
                    let age = curSec - c.timeSec
                    let color = Color(
                        red: Double((c.colorInt >> 16) & 0xFF) / 255.0,
                        green: Double((c.colorInt >> 8) & 0xFF) / 255.0,
                        blue: Double(c.colorInt & 0xFF) / 255.0
                    ).opacity(settings.opacity)

                    if c.mode == 5 {
                        let track = idx % max(1, maxTracks / 2)
                        Text(c.text)
                            .font(.system(size: settings.fontSize, weight: .semibold))
                            .foregroundColor(color)
                            .shadow(color: .black.opacity(0.85), radius: 2, x: 1, y: 1)
                            .frame(width: geo.size.width, alignment: .center)
                            .offset(y: CGFloat(track) * lineHeight + 8)
                    } else if c.mode == 4 {
                        let track = idx % max(1, maxTracks / 2)
                        Text(c.text)
                            .font(.system(size: settings.fontSize, weight: .semibold))
                            .foregroundColor(color)
                            .shadow(color: .black.opacity(0.85), radius: 2, x: 1, y: 1)
                            .frame(width: geo.size.width, alignment: .center)
                            .offset(y: geo.size.height - CGFloat(track + 1) * lineHeight - 12)
                    } else {
                        let track = idx % maxTracks
                        let progress = min(max(age / scrollDuration, 0), 1)
                        let estWidth = CGFloat(c.text.count) * settings.fontSize + 40
                        let x = geo.size.width - CGFloat(progress) * (geo.size.width + estWidth)
                        let y = CGFloat(track) * lineHeight + 8
                        Text(c.text)
                            .font(.system(size: settings.fontSize, weight: .semibold))
                            .foregroundColor(color)
                            .shadow(color: .black.opacity(0.85), radius: 2, x: 1, y: 1)
                            .fixedSize()
                            .offset(x: x, y: y)
                    }
                }
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .topLeading)
            .clipped()
        }
    }

    private func activeWindow(curSec: Double, scrollDuration: Double, fixedDuration: Double) -> [(Int, DanmakuComment)] {
        let minT = curSec - scrollDuration
        var l = 0
        var r = comments.count
        while l < r {
            let m = (l + r) / 2
            if comments[m].timeSec < minT { l = m + 1 } else { r = m }
        }
        var out: [(Int, DanmakuComment)] = []
        var i = l
        while i < comments.count && out.count < 45 {
            let c = comments[i]
            if c.timeSec > curSec + 0.1 { break }
            let maxAge = (c.mode == 4 || c.mode == 5) ? fixedDuration : scrollDuration
            let age = curSec - c.timeSec
            if age >= 0 && age <= maxAge {
                out.append((i, c))
            }
            i += 1
        }
        return out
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

    var body: some View {
        NavigationStack {
            VStack(spacing: 10) {
                Picker("", selection: $tab) {
                    Text("影视源 (\(repo.subscriptions.count))").tag(0)
                    Text("弹幕源 (\(danmakuMgr.sources.count))").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)

                if tab == 0 {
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
                                        }
                                        Spacer()
                                        if sub.id == repo.activeSubscriptionId {
                                            Image(systemName: "checkmark.circle.fill").foregroundColor(.accentColor)
                                        }
                                    }
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)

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
                                }
                            }
                            .swipeActions(edge: .trailing) {
                                if !sub.isPreset {
                                    Button("删除", role: .destructive) { repo.deleteSubscription(sub.id) }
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
                    }
                    .listStyle(.insetGrouped)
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
                    }
                    .listStyle(.insetGrouped)
                }
            }
            .navigationTitle("影视源与弹幕源管理")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button {
                        editingId = nil
                        draftName = ""
                        draftURL = ""
                        showEditor = true
                    } label: {
                        Label(tab == 0 ? "添加影视源" : "添加弹幕源", systemImage: "plus")
                    }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("完成") { dismiss() }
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
                                } else {
                                    if let eid {
                                        danmakuMgr.updateCustomSource(eid, name: draftName, url: draftURL)
                                    } else {
                                        _ = danmakuMgr.addCustomSource(name: draftName, url: draftURL)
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
}

private struct TvBoxPosterImageView: View {
    let urlString: String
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
        .task(id: urlString) {
            let trimmed = urlString.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmed.isEmpty else { return }
            if let cached = TvBoxPosterCache.shared.object(forKey: trimmed as NSString) {
                image = cached
                return
            }
            guard let url = URL(string: trimmed) else { return }
            var req = URLRequest(url: url, timeoutInterval: 10)
            req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15", forHTTPHeaderField: "User-Agent")
            req.setValue("https://movie.douban.com/", forHTTPHeaderField: "Referer")
            if let (data, resp) = try? await URLSession.shared.data(for: req),
               let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
               let uiImg = UIImage(data: data) {
                TvBoxPosterCache.shared.setObject(uiImg, forKey: trimmed as NSString)
                image = uiImg
            }
        }
    }
}
