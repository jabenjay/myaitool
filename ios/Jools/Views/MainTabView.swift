import SwiftUI

enum JoolsRoute: Hashable {
    case tool(JoolsToolId)
    case novelBookshelf
    case browserWithUrl(String)
    case proxy
    case storage
    case notifications
    case about
    case logs
}

struct MainTabView: View {
    @ObservedObject var prefs: AppPreferences
    @StateObject private var proxyManager = ProxyManager.shared
    @ObservedObject private var incomingRouter = IncomingFileRouter.shared

    @Namespace private var dockNamespace
    @State private var selectedTab: Int = 0
    @State private var path: [JoolsRoute] = []
    @State private var pendingNotices: [PendingNoticeItem] = []
    @State private var startupUpdate: UpdateCheckResult?

    var body: some View {
        ZStack {
            NavigationStack(path: $path) {
                Group {
                    if prefs.uiStyle == .liquidGlass {
                        ZStack(alignment: .bottom) {
                            tabContent
                                .safeAreaInset(edge: .bottom) {
                                    Color.clear.frame(height: 74)
                                }

                            if path.isEmpty {
                                floatingLiquidGlassDock
                                    .padding(.bottom, 8)
                                    .transition(.move(edge: .bottom).combined(with: .opacity))
                            }
                        }
                    } else {
                        VStack(spacing: 0) {
                            tabContent
                                .frame(maxWidth: .infinity, maxHeight: .infinity)

                            if path.isEmpty {
                                standardBottomBar
                            }
                        }
                    }
                }
                .navigationDestination(for: JoolsRoute.self) { route in
                    switch route {
                    case .tool(let tool):
                        switch tool {
                        case .base64: Base64ToolView(prefs: prefs)
                        case .fileProcessor: FileProcessorView(prefs: prefs, initialTab: incomingRouter.consumePreferredFileProcessorTab())
                        case .qrGenerator: QrToolView(prefs: prefs, onOpenUrlInBrowser: { url in path.append(.browserWithUrl(url)) })
                        case .qrScanner: QrScannerView { url in path.append(.browserWithUrl(url)) }
                        case .browser: BrowserView(prefs: prefs, initialUrl: "", onOpenNovelBookshelf: { path.append(.novelBookshelf) }, onOpenDownloader: { path.append(.tool(.downloader)) })
                        case .tvbox: TvBoxView(prefs: prefs, onOpenBrowser: { url in path.append(.browserWithUrl(url)) }, onOpenDownloader: { path.append(.tool(.downloader)) })
                        case .novelReader: LegadoReaderView(prefs: prefs, onOpenBrowser: { url in path.append(.browserWithUrl(url)) })
                        case .downloader: DownloaderView(prefs: prefs) { url in path.append(.browserWithUrl(url)) }
                        case .pushGit: PushGitView(prefs: prefs, onOpenDownloader: { path.append(.tool(.downloader)) })
                        case .ssh: SshView(prefs: prefs)
                        }
                    case .browserWithUrl(let u):
                        BrowserView(prefs: prefs, initialUrl: u, onOpenNovelBookshelf: { path.append(.novelBookshelf) }, onOpenDownloader: { path.append(.tool(.downloader)) })
                    case .novelBookshelf:
                        LegadoReaderView(prefs: prefs, initialTab: 1, onOpenBrowser: { url in path.append(.browserWithUrl(url)) })
                    case .proxy:
                        ProxySettingsView(prefs: prefs, proxyManager: proxyManager)
                    case .storage:
                        StorageSettingsView(prefs: prefs)
                    case .notifications:
                        NotificationSettingsView(prefs: prefs)
                    case .about:
                        AboutView(
                            prefs: prefs,
                            onOpenRepo: { url in path.append(.browserWithUrl(url)) },
                            onOpenLogs: { path.append(.logs) }
                        )
                    case .logs:
                        LogViewerView()
                    }
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: .joolsOpenPushGit)) { _ in
                selectedTab = 0
                if path.last != .tool(.pushGit) {
                    path.append(.tool(.pushGit))
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: .joolsOpenTool)) { note in
                if let tool = note.object as? JoolsToolId {
                    selectedTab = 0
                    if path.last != .tool(tool) {
                        path = [.tool(tool)]
                    }
                    _ = QuickActionManager.shared.consumePendingTool()
                }
            }
            .onOpenURL { url in
                IncomingFileRouter.shared.handleIncomingURL(url)
            }
            .onAppear {
                QuickActionManager.shared.syncShortcutItems(toolOrder: prefs.effectiveShortcutToolOrder)
                if let tool = QuickActionManager.shared.consumePendingTool() {
                    selectedTab = 0
                    path = [.tool(tool)]
                }
            }

            if let incoming = incomingRouter.pendingFile {
                incomingFileModal(item: incoming)
                    .transition(.opacity.combined(with: .scale(scale: 0.95)))
                    .zIndex(95)
            }

            if let item = pendingNotices.first {
                NoticeConfirmSheet(item: item) {
                    withAnimation(.spring(response: 0.28, dampingFraction: 0.8)) {
                        RemoteNoticeManager.shared.markAcknowledged(item)
                        if !pendingNotices.isEmpty { pendingNotices.removeFirst() }
                    }
                }
                .transition(.opacity.combined(with: .scale(scale: 0.95)))
                .zIndex(100)
            }
        }
        .preferredColorScheme(prefs.themeMode.colorScheme)
        .task {
            let notices = await RemoteNoticeManager.shared.checkPendingNotices()
            if !notices.isEmpty {
                withAnimation(.spring(response: 0.32, dampingFraction: 0.82)) {
                    pendingNotices = notices
                }
            }
            let upd = await AppUpdateChecker.checkLatestRelease()
            if case let .updateAvailable(_, lat, _, _, _) = upd, !AppUpdateChecker.isVersionIgnored(lat) {
                startupUpdate = upd
            }
        }
        .fullScreenCover(item: $startupUpdate) { upd in
            if case let .updateAvailable(cur, lat, name, notes, dl) = upd {
                UpdateSheet(current: cur, latest: lat, name: name, notes: notes, downloadUrl: dl, onOpenInBrowser: { url in path.append(.browserWithUrl(url)) }, onStartDownloader: { _ in path.append(.tool(.downloader)) })
            }
        }
    }

    @ViewBuilder
    private var tabContent: some View {
        if selectedTab == 0 {
            ToolboxHomeView(
                prefs: prefs,
                onOpenTool: { tool in path.append(.tool(tool)) },
                onOpenScanner: { path.append(.tool(.qrScanner)) }
            )
        } else {
            SettingsView(
                prefs: prefs,
                onOpenProxy: { path.append(.proxy) },
                onOpenStorage: { path.append(.storage) },
                onOpenNotifications: { path.append(.notifications) },
                onOpenAbout: { path.append(.about) },
                onOpenBrowser: { url in path.append(.browserWithUrl(url)) },
                onOpenDownloader: { path.append(.tool(.downloader)) }
            )
        }
    }

    @ViewBuilder
    private var standardBottomBar: some View {
        VStack(spacing: 0) {
            Divider()
            HStack(spacing: 0) {
                standardTabButton(index: 0, title: "主页", icon: "square.grid.2x2.fill")
                standardTabButton(index: 1, title: "设置", icon: "gearshape.fill")
            }
            .padding(.top, 7)
            .padding(.bottom, 4)
        }
        .frame(maxWidth: .infinity)
        .background(.bar)
    }

    @ViewBuilder
    private func standardTabButton(index: Int, title: String, icon: String) -> some View {
        let isSelected = selectedTab == index
        Button {
            selectedTab = index
        } label: {
            VStack(spacing: 3) {
                Image(systemName: icon)
                    .font(.system(size: 20, weight: isSelected ? .semibold : .regular))
                Text(title)
                    .font(.system(size: 10.5, weight: isSelected ? .semibold : .medium))
                    .lineLimit(1)
            }
            .foregroundColor(isSelected ? .accentColor : .secondary)
            .frame(maxWidth: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder
    private var floatingLiquidGlassDock: some View {
        let dockOpacity = min(0.95, prefs.glassOpacity + 0.14)
        HStack(spacing: 8) {
            dockTabButton(index: 0, title: "主页", icon: "square.grid.2x2.fill")
            dockTabButton(index: 1, title: "设置", icon: "gearshape.fill")
        }
        .padding(6)
        .background(
            ZStack {
                Capsule(style: .continuous)
                    .fill(.ultraThinMaterial)
                Capsule(style: .continuous)
                    .fill(Color(uiColor: .systemBackground).opacity(dockOpacity * 0.65))
            }
        )
        .overlay(
            Capsule(style: .continuous)
                .stroke(
                    LinearGradient(
                        colors: [Color.white.opacity(0.65), Color.white.opacity(0.12)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    ),
                    lineWidth: 0.9
                )
        )
        .shadow(color: Color.black.opacity(0.14), radius: 14, y: 6)
        .padding(.horizontal, 48)
    }

    @ViewBuilder
    private func dockTabButton(index: Int, title: String, icon: String) -> some View {
        let isSelected = selectedTab == index
        Button {
            withAnimation(.spring(response: 0.34, dampingFraction: 0.68)) {
                selectedTab = index
            }
        } label: {
            HStack(spacing: 6) {
                Image(systemName: icon)
                    .font(.system(size: 15, weight: .semibold))
                Text(title)
                    .font(.system(size: 13.5, weight: isSelected ? .bold : .medium))
                    .lineLimit(1)
            }
            .foregroundColor(isSelected ? .accentColor : .primary.opacity(0.72))
            .frame(maxWidth: .infinity)
            .padding(.vertical, 10)
            .background {
                if isSelected {
                    Capsule(style: .continuous)
                        .fill(Color.accentColor.opacity(0.18))
                        .overlay(
                            Capsule(style: .continuous)
                                .stroke(Color.white.opacity(0.35), lineWidth: 0.6)
                        )
                        .matchedGeometryEffect(id: "dockPill", in: dockNamespace)
                }
            }
        }
        .buttonStyle(.plain)
    }

    private func incomingFileModal(item: IncomingFileItem) -> some View {
        ZStack {
            Color.black.opacity(0.4)
                .ignoresSafeArea()
                .onTapGesture { incomingRouter.dismissPending() }

            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 10) {
                    Image(systemName: "square.and.arrow.down.fill")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundColor(.white)
                        .frame(width: 38, height: 38)
                        .background(Color.accentColor.gradient)
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    VStack(alignment: .leading, spacing: 2) {
                        Text("选择导入模块")
                            .font(.system(size: 16.5, weight: .bold))
                        Text("\(item.fileName) · \(ByteCountFormatter.string(fromByteCount: item.fileSize, countStyle: .file))")
                            .font(.system(size: 11.5))
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    Button {
                        incomingRouter.dismissPending()
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 20))
                            .foregroundColor(.secondary)
                    }
                    .buttonStyle(.plain)
                }

                VStack(spacing: 8) {
                    incomingModuleButton(
                        tool: .fileProcessor,
                        subtitle: "导入到文件压缩进行打包处理",
                        titleOverride: "文件处理 · 文件压缩",
                        iconOverride: "archivebox.fill",
                        action: { incomingRouter.selectFileProcessor(tab: 0) }
                    )
                    incomingModuleButton(
                        tool: .fileProcessor,
                        subtitle: "导入图片或音视频进行格式转换",
                        titleOverride: "文件处理 · 格式工厂",
                        iconOverride: "arrow.triangle.2.circlepath",
                        action: { incomingRouter.selectFileProcessor(tab: 1) }
                    )
                    incomingModuleButton(tool: .pushGit, subtitle: "作为源代码/ZIP 导入到推送列表")
                    incomingModuleButton(tool: .base64, subtitle: "读取文件内容进行 Base64 编码")
                }
            }
            .padding(18)
            .frame(maxWidth: 330)
            .background(Color(uiColor: .secondarySystemGroupedBackground))
            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
            .shadow(color: .black.opacity(0.22), radius: 20, y: 8)
            .padding(.horizontal, 24)
        }
    }

    private func incomingModuleButton(
        tool: JoolsToolId,
        subtitle: String,
        titleOverride: String? = nil,
        iconOverride: String? = nil,
        action: (() -> Void)? = nil
    ) -> some View {
        Button {
            if let action = action {
                action()
            } else {
                incomingRouter.selectModule(tool)
            }
        } label: {
            HStack(spacing: 12) {
                Image(systemName: iconOverride ?? tool.systemIcon)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(.white)
                    .frame(width: 34, height: 34)
                    .background(LinearGradient(colors: tool.gradientColors, startPoint: .topLeading, endPoint: .bottomTrailing))
                    .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    Text(titleOverride ?? tool.title)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(.primary)
                    Text(subtitle)
                        .font(.system(size: 11))
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(.secondary)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(Color(uiColor: .tertiarySystemFill))
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        }
        .buttonStyle(.plain)
    }

}
