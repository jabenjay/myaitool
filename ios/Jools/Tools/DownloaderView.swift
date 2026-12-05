import SwiftUI
import UniformTypeIdentifiers

struct DownloaderView: View {
    @ObservedObject var prefs: AppPreferences
    let onOpenInBrowser: (String) -> Void

    @StateObject private var engine = UniversalDownloaderEngine.shared
    @ObservedObject private var browserDm = BrowserDownloadManager.shared
    @State private var expandedVideoFolders: Set<String> = []

    @State private var selectedMode: DownloaderSourceMode = {
        let raw = UserDefaults.standard.string(forKey: "jools_downloader_mode") ?? ""
        return DownloaderSourceMode(rawValue: raw) ?? .directLink
    }()
    @State private var linkInput: String = ""
    @State private var customFileName: String = ""
    @State private var threadCount: Int = {
        let v = UserDefaults.standard.integer(forKey: "jools_downloader_threads")
        return (v >= 1 && v <= 64) ? v : 8
    }()
    @State private var customDirURL: URL? = nil
    @State private var showDirPicker = false

    @State private var filterTab: Int = 0 // 0: 进行中, 1: 已下载
    @State private var isParsing = false
    @State private var parseError: String? = nil
    @State private var parsedMedia: [ParsedMediaCandidate] = []

    @State private var showAria2Sheet = false
    @State private var aria2UrlInput = ""
    @State private var aria2SecretInput = ""
    @State private var maxConcurrentDownloads: Int = UniversalDownloaderEngine.shared.maxConcurrentDownloads
    @State private var shareFileURL: URL? = nil
    @State private var toastMsg: String? = nil
    @State private var isSelectionMode = false
    @State private var isInputCardCollapsed = false
    @State private var selectedTaskIds: Set<String> = []
    @State private var selectedVideoIds: Set<String> = []
    @State private var pendingDeleteIds: Set<String> = []
    @State private var pendingDeleteVideoIds: Set<String> = []
    @State private var showDeleteConfirm = false
    @State private var deleteLocalFile = false
    @State private var fileCheckTick: Int = 0

    private var filteredTasks: [MultiDownloadTask] {
        switch filterTab {
        case 1: return engine.tasks.filter { $0.status == .completed }
        default: return engine.tasks.filter { $0.status != .completed }
        }
    }

    private func isVideoBrowserItem(_ item: BrowserDownloadItem) -> Bool {
        let exts: Set<String> = ["mp4", "mkv", "ts", "mov", "m4v", "avi", "flv", "webm", "wmv", "3gp", "mpg", "mpeg"]
        let ext = (item.fileName as NSString).pathExtension.lowercased()
        return !item.vodTitle.isEmpty || item.mimeType.lowercased().hasPrefix("video/") || exts.contains(ext)
    }

    private var activeBrowserItems: [BrowserDownloadItem] {
        browserDm.items.filter { $0.status != .completed }
    }

    private var doneBrowserItems: [BrowserDownloadItem] {
        browserDm.items.filter { $0.status == .completed }
    }

    private var doneOtherBrowserItems: [BrowserDownloadItem] {
        doneBrowserItems.filter { !isVideoBrowserItem($0) }
    }

    private var doneVideoFolders: [(title: String, items: [BrowserDownloadItem])] {
        let done = doneBrowserItems.filter { isVideoBrowserItem($0) }
        let grouped = Dictionary(grouping: done) { item -> String in
            if !item.vodTitle.isEmpty { return item.vodTitle }
            let base = (item.fileName as NSString).deletingPathExtension
            if base.contains("_") { return String(base.split(separator: "_", maxSplits: 1).first ?? Substring(base)) }
            return base
        }
        return grouped.map { (title: $0.key, items: $0.value) }
            .sorted { ($0.items.map(\.createdAt).max() ?? 0) > ($1.items.map(\.createdAt).max() ?? 0) }
    }

    var body: some View {
        VStack(spacing: 10) {
            // Top Mode Dropdown + Input Card
            if selectedMode == .webParsers {
                onlineParsersList
            } else {
                if !isSelectionMode && !isInputCardCollapsed {
                    inputCard
                        .transition(.move(edge: .top).combined(with: .opacity))
                }
                filterTabBar
                taskListSection
            }
        }
        .animation(.easeInOut(duration: 0.22), value: isSelectionMode)
        .animation(.easeInOut(duration: 0.22), value: isInputCardCollapsed)
        .scrollContentBackground(.hidden)
        .joolsPageBackground(prefs)
        .navigationTitle("全能下载器")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) {
                Menu {
                    ForEach(DownloaderSourceMode.allCases) { mode in
                        Button {
                            selectedMode = mode
                            UserDefaults.standard.set(mode.rawValue, forKey: "jools_downloader_mode")
                            parseError = nil
                            parsedMedia = []
                        } label: {
                            HStack {
                                Text(mode.label)
                                if selectedMode == mode {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }
                    }
                } label: {
                    HStack(spacing: 4) {
                        Text(selectedMode.label)
                            .font(.system(size: 15, weight: .bold))
                            .lineLimit(1)
                        Image(systemName: "chevron.down")
                            .font(.system(size: 11, weight: .semibold))
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background(Color.accentColor.opacity(0.14))
                    .clipShape(Capsule())
                }
            }
            ToolbarItem(placement: .primaryAction) {
                Button {
                    let cfg = engine.loadAria2Config()
                    aria2UrlInput = cfg.url
                    aria2SecretInput = cfg.secret
                    showAria2Sheet = true
                } label: {
                    Image(systemName: "gearshape")
                }
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.willEnterForegroundNotification)) { _ in
            fileCheckTick += 1
        }
        .onChange(of: filterTab) { _ in
            fileCheckTick += 1
        }
        .sheet(isPresented: $showDirPicker) {
            JoolsFolderPickerView { first in
                showDirPicker = false
                if let first {
                    customDirURL = first
                }
            }
        }
        .sheet(isPresented: $showAria2Sheet) {
            aria2ConfigSheet
        }
        .sheet(item: Binding(
            get: { shareFileURL.map { IdentifiableURL(url: $0) } },
            set: { if $0 == nil { shareFileURL = nil } }
        )) { item in
            DownloaderActivitySheet(activityItems: [item.url])
        }

        .alert(toastMsg ?? "", isPresented: Binding(get: { toastMsg != nil }, set: { if !$0 { toastMsg = nil } })) {
            Button("确定", role: .cancel) {}
        }
        .sheet(isPresented: $showDeleteConfirm) {
            let totalPendingCount = pendingDeleteIds.count + pendingDeleteVideoIds.count
            NavigationStack {
                VStack(alignment: .leading, spacing: 16) {
                    Text(totalPendingCount > 1 ? "确定要删除选中的 \(totalPendingCount) 条下载记录吗？" : "确定要删除这条下载记录吗？")
                        .font(.system(size: 15))
                    Toggle("同时删除本地文件", isOn: $deleteLocalFile)
                        .font(.system(size: 14))
                    Spacer()
                }
                .padding()
                .navigationTitle("确认删除")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("取消") {
                            showDeleteConfirm = false
                            pendingDeleteIds = []
                            pendingDeleteVideoIds = []
                        }
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("删除", role: .destructive) {
                            if !pendingDeleteIds.isEmpty {
                                engine.removeTasks(ids: pendingDeleteIds, deleteLocalFile: deleteLocalFile)
                                selectedTaskIds.subtract(pendingDeleteIds)
                            }
                            if !pendingDeleteVideoIds.isEmpty {
                                let toDel = browserDm.items.filter { pendingDeleteVideoIds.contains($0.id) }
                                for vItem in toDel {
                                    browserDm.deleteItem(vItem, deleteLocalFile: deleteLocalFile)
                                }
                                selectedVideoIds.subtract(pendingDeleteVideoIds)
                            }
                            if selectedTaskIds.isEmpty && selectedVideoIds.isEmpty && isSelectionMode && filteredTasks.isEmpty && activeBrowserItems.isEmpty && doneVideoFolders.isEmpty && doneOtherBrowserItems.isEmpty {
                                isSelectionMode = false
                            }
                            showDeleteConfirm = false
                            pendingDeleteIds = []
                            pendingDeleteVideoIds = []
                        }
                    }
                }
            }
            .presentationDetents([.height(210)])
        }
    }

    private var inputCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                TextField(selectedMode.placeholder, text: $linkInput)
                    .textFieldStyle(.roundedBorder)
                    .autocapitalization(.none)
                    .disableAutocorrection(true)
                Button {
                    if let clip = UIPasteboard.general.string?.trimmingCharacters(in: .whitespacesAndNewlines), !clip.isEmpty {
                        linkInput = clip
                    } else {
                        toastMsg = "剪贴板为空"
                    }
                } label: {
                    Image(systemName: "doc.on.clipboard")
                        .padding(8)
                        .background(Color.secondary.opacity(0.15))
                        .cornerRadius(8)
                }
            }

            if selectedMode == .directLink {
                HStack(spacing: 8) {
                    TextField("自定义文件名", text: $customFileName)
                        .textFieldStyle(.roundedBorder)
                        .autocapitalization(.none)
                    Button {
                        showDirPicker = true
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "folder")
                            Text(customDirURL?.lastPathComponent ?? "默认目录")
                                .lineLimit(1)
                        }
                        .font(.system(size: 12))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .background(Color.secondary.opacity(0.14))
                        .cornerRadius(8)
                    }
                }

                HStack(spacing: 6) {
                    Text("线程:")
                        .font(.system(size: 12))
                        .foregroundColor(.secondary)
                    Menu {
                        ForEach([1, 4, 8, 16, 32, 64], id: \.self) { n in
                            Button {
                                threadCount = n
                                UserDefaults.standard.set(n, forKey: "jools_downloader_threads")
                            } label: {
                                Text(n == 32 ? "32线程（推荐高速）" : (n == 64 ? "64线程（极限并发）" : "\(n)线程"))
                            }
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Text("\(threadCount)线程")
                                .font(.system(size: 12, weight: .semibold))
                                .lineLimit(1)
                            Image(systemName: "chevron.down")
                                .font(.system(size: 10, weight: .semibold))
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Color.accentColor.opacity(0.18))
                        .foregroundColor(.accentColor)
                        .cornerRadius(8)
                    }
                    Spacer()
                    Button {
                        let raw = linkInput.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard !raw.isEmpty else {
                            toastMsg = "请输入下载链接"
                            return
                        }
                        engine.startOrEnqueueLink(
                            rawInput: raw,
                            threads: threadCount,
                            customFileName: customFileName,
                            customDirURL: customDirURL
                        )
                        linkInput = ""
                        customFileName = ""
                    } label: {
                        Label("下载", systemImage: "arrow.down.circle.fill")
                            .font(.system(size: 13, weight: .semibold))
                            .lineLimit(1)
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.small)
                }
            } else {
                HStack(spacing: 8) {
                    Button {
                        let raw = linkInput.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard !raw.isEmpty else {
                            toastMsg = "请先粘贴链接"
                            return
                        }
                        isParsing = true
                        parseError = nil
                        parsedMedia = []
                        Task {
                            do {
                                let res = try await engine.parsePlatformMedia(mode: selectedMode, rawUrl: raw)
                                parsedMedia = res
                            } catch {
                                parseError = error.localizedDescription
                            }
                            isParsing = false
                        }
                    } label: {
                        HStack(spacing: 4) {
                            if isParsing {
                                ProgressView().controlSize(.mini)
                            } else {
                                Image(systemName: "bolt.fill")
                            }
                            Text(isParsing ? "解析中..." : "解析媒体")
                                .lineLimit(1)
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(isParsing)

                    Button("网页解析站") {
                        let fallback: String
                        switch selectedMode {
                        case .twitterX: fallback = "https://ssstwitter.com/"
                        case .youtube: fallback = "https://www.y2mate.com/"
                        case .tiktok: fallback = "https://ssstik.io/"
                        case .instagram: fallback = "https://snapinsta.app/"
                        case .bilibili: fallback = "https://snapany.com/zh"
                        case .xiaohongshu: fallback = "https://greenvideo.cc/xiaohongshu"
                        default: fallback = "https://cobalt.tools/"
                        }
                        onOpenInBrowser(fallback)
                    }
                    .buttonStyle(.bordered)
                    .lineLimit(1)
                }

                if let err = parseError {
                    Text(err)
                        .font(.system(size: 12))
                        .foregroundColor(.red)
                }

                if !parsedMedia.isEmpty {
                    ForEach(parsedMedia) { cand in
                        HStack(spacing: 8) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(cand.title)
                                    .font(.system(size: 12.5, weight: .semibold))
                                    .lineLimit(1)
                                Text("\(cand.quality) · \(cand.fileName)")
                                    .font(.system(size: 11))
                                    .foregroundColor(.secondary)
                                    .lineLimit(1)
                            }
                            Spacer()
                            Button("下载") {
                                engine.startOrEnqueueLink(
                                    rawInput: cand.url,
                                    threads: threadCount,
                                    customFileName: cand.fileName,
                                    customDirURL: customDirURL
                                )
                                toastMsg = "已开始多线程下载"
                            }
                            .buttonStyle(.bordered)
                            .controlSize(.small)
                            .lineLimit(1)
                        }
                        .padding(8)
                        .background(Color(uiColor: .secondarySystemGroupedBackground))
                        .cornerRadius(10)
                    }
                }
            }
        }
        .padding(12)
        .background(Color(uiColor: .secondarySystemGroupedBackground))
        .cornerRadius(14)
        .padding(.horizontal, 14)
        .padding(.top, 8)
    }

    private var filterTabBar: some View {
        let activeCount = engine.tasks.filter { $0.status != .completed }.count + activeBrowserItems.count
        let doneCount = engine.tasks.filter { $0.status == .completed }.count + doneBrowserItems.count
        return VStack(spacing: 8) {
            Picker("", selection: $filterTab) {
                Text("进行中 (\(activeCount))").tag(0)
                Text("已下载 (\(doneCount))").tag(1)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 14)

            if isSelectionMode {
                let visibleVideoIds: Set<String> = filterTab == 0
                    ? Set(activeBrowserItems.map { $0.id })
                    : Set(doneVideoFolders.flatMap { $0.items }.map { $0.id } + doneOtherBrowserItems.map { $0.id })
                let totalSelectedCount = selectedTaskIds.count + selectedVideoIds.count
                HStack(spacing: 8) {
                    Button("全选") {
                        selectedTaskIds = Set(filteredTasks.map { $0.id })
                        selectedVideoIds = visibleVideoIds
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    .lineLimit(1)

                    Button("反选") {
                        let visibleIds = Set(filteredTasks.map { $0.id })
                        selectedTaskIds = visibleIds.subtracting(selectedTaskIds)
                        selectedVideoIds = visibleVideoIds.subtracting(selectedVideoIds)
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    .lineLimit(1)

                    Spacer()

                    Button("完成") {
                        isSelectionMode = false
                        selectedTaskIds.removeAll()
                        selectedVideoIds.removeAll()
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    .lineLimit(1)

                    Button(role: .destructive) {
                        pendingDeleteIds = selectedTaskIds
                        pendingDeleteVideoIds = selectedVideoIds
                        deleteLocalFile = !selectedVideoIds.isEmpty && selectedTaskIds.isEmpty
                        showDeleteConfirm = true
                    } label: {
                        Text("删除(\(totalSelectedCount))")
                            .lineLimit(1)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(.red)
                    .controlSize(.small)
                    .disabled(totalSelectedCount == 0)
                }
                .padding(.horizontal, 14)
            }
        }
    }

    private var taskListSection: some View {
        let isEmptyTab = filterTab == 0
            ? (filteredTasks.isEmpty && activeBrowserItems.isEmpty)
            : (filteredTasks.isEmpty && doneVideoFolders.isEmpty && doneOtherBrowserItems.isEmpty)
        return Group {
            if isEmptyTab {
                Spacer()
                Text("暂无下载任务，支持 HTTP / M3U8 / 磁力 / eD2k")
                    .font(.system(size: 13))
                    .foregroundColor(.secondary)
                Spacer()
            } else {
                List {
                    if filterTab == 0 {
                        ForEach(activeBrowserItems) { vItem in
                            browserVideoActiveRow(vItem)
                        }
                    } else {
                        ForEach(doneVideoFolders, id: \.title) { folder in
                            browserVideoFolderRow(title: folder.title, items: folder.items)
                        }
                        ForEach(doneOtherBrowserItems) { bItem in
                            browserOtherDoneRow(bItem)
                        }
                    }
                    ForEach(filteredTasks) { task in
                        taskRow(task)
                    }
                }
                .listStyle(.plain)
                .simultaneousGesture(
                    DragGesture(minimumDistance: 20)
                        .onChanged { value in
                            if value.translation.height < -24 && filteredTasks.count >= 4 {
                                isInputCardCollapsed = true
                            } else if value.translation.height > 28 {
                                isInputCardCollapsed = false
                            }
                        }
                )
            }
        }
    }

    private func browserVideoActiveRow(_ vItem: BrowserDownloadItem) -> some View {
        let pct = vItem.totalBytes > 0 ? min(100, Int((Double(vItem.downloadedBytes) / Double(vItem.totalBytes)) * 100)) : 0
        let title = (!vItem.vodTitle.isEmpty && !vItem.episodeTitle.isEmpty)
            ? "\(vItem.vodTitle) · \(vItem.episodeTitle)"
            : vItem.fileName
        let speedStr = (vItem.status == .downloading && vItem.speedBytesPerSec > 0)
            ? " · \(ByteCountFormatter.string(fromByteCount: vItem.speedBytesPerSec, countStyle: .file))/s"
            : ""
        let subText: String = {
            switch vItem.status {
            case .downloading: return "下载中 \(pct)%\(speedStr)"
            case .paused: return "已暂停 \(pct)%"
            case .failed: return vItem.errorMessage ?? "下载失败"
            case .completed: return "已完成"
            }
        }()
        let isVSelected = selectedVideoIds.contains(vItem.id)
        return VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 10) {
                if isSelectionMode {
                    Image(systemName: isVSelected ? "checkmark.circle.fill" : "circle")
                        .font(.system(size: 18))
                        .foregroundColor(isVSelected ? .accentColor : .secondary)
                }
                FilePreviewThumbnail(
                    fileName: vItem.fileName,
                    localURL: browserDm.localFileURL(for: vItem),
                    size: 38,
                    cornerRadius: 8,
                    isFailed: vItem.status == .failed
                )
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 13.5, weight: .semibold))
                        .lineLimit(1)
                    Text(subText)
                        .font(.system(size: 11.5))
                        .foregroundColor(vItem.status == .failed ? .red : .secondary)
                        .lineLimit(1)
                }
                Spacer()
                if vItem.status == .downloading {
                    Button("暂停") { browserDm.pauseDownload(vItem) }
                        .buttonStyle(.bordered)
                        .controlSize(.mini)
                        .lineLimit(1)
                } else {
                    Button("继续") { browserDm.resumeDownload(vItem) }
                        .buttonStyle(.bordered)
                        .controlSize(.mini)
                        .lineLimit(1)
                }
                Button("删除", role: .destructive) {
                    pendingDeleteIds = []
                    pendingDeleteVideoIds = [vItem.id]
                    deleteLocalFile = true
                    showDeleteConfirm = true
                }
                    .buttonStyle(.bordered)
                    .controlSize(.mini)
                    .lineLimit(1)
            }
            if vItem.status == .downloading, vItem.totalBytes > 0 {
                ProgressView(value: min(1.0, Double(vItem.downloadedBytes) / Double(vItem.totalBytes)))
            }
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
        .onTapGesture {
            if isSelectionMode {
                if isVSelected { selectedVideoIds.remove(vItem.id) } else { selectedVideoIds.insert(vItem.id) }
            }
        }
        .onLongPressGesture(minimumDuration: 0.4) {
            isSelectionMode = true
            selectedVideoIds.insert(vItem.id)
        }
    }

    private func browserOtherDoneRow(_ bItem: BrowserDownloadItem) -> some View {
        let _ = fileCheckTick
        let localURL = browserDm.localFileURL(for: bItem)
        let exists = localURL != nil
        let sz = max(bItem.totalBytes, bItem.downloadedBytes)
        let szText = ByteCountFormatter.string(fromByteCount: sz, countStyle: .file)
        let isSelected = selectedVideoIds.contains(bItem.id)
        return HStack(spacing: 10) {
            if isSelectionMode {
                Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 18))
                    .foregroundColor(isSelected ? .accentColor : .secondary)
            }
            FilePreviewThumbnail(
                fileName: bItem.fileName,
                localURL: localURL,
                size: 38,
                cornerRadius: 8,
                isDeleted: !exists
            )
            VStack(alignment: .leading, spacing: 2) {
                Text(bItem.fileName)
                    .font(.system(size: 13.5, weight: .semibold))
                    .strikethrough(!exists)
                    .foregroundColor(exists ? .primary : .secondary)
                    .lineLimit(1)
                Text(exists ? szText : "\(szText) · 已删除")
                    .font(.system(size: 11.5))
                    .foregroundColor(.secondary)
                    .lineLimit(1)
            }
            Spacer()
            if let u = localURL {
                Button("分享") { shareFileURL = u }
                    .buttonStyle(.bordered)
                    .controlSize(.mini)
                    .lineLimit(1)
            }
            Button("删除", role: .destructive) {
                pendingDeleteIds = []
                pendingDeleteVideoIds = [bItem.id]
                deleteLocalFile = true
                showDeleteConfirm = true
            }
            .buttonStyle(.bordered)
            .controlSize(.mini)
            .lineLimit(1)
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
        .onTapGesture {
            if isSelectionMode {
                if isSelected { selectedVideoIds.remove(bItem.id) } else { selectedVideoIds.insert(bItem.id) }
            } else if let u = localURL {
                shareFileURL = u
            }
        }
        .onLongPressGesture(minimumDuration: 0.4) {
            isSelectionMode = true
            selectedVideoIds.insert(bItem.id)
        }
    }

    private func browserVideoFolderRow(title: String, items: [BrowserDownloadItem]) -> some View {
        let isExp = expandedVideoFolders.contains(title)
        let totalSz = items.reduce(Int64(0)) { $0 + max($1.totalBytes, $1.downloadedBytes) }
        let szStr = ByteCountFormatter.string(fromByteCount: totalSz, countStyle: .file)
        let sorted = items.sorted {
            ($0.episodeTitle.isEmpty ? $0.fileName : $0.episodeTitle)
                .localizedStandardCompare($1.episodeTitle.isEmpty ? $1.fileName : $1.episodeTitle) == .orderedAscending
        }
        let epIds = Set(items.map { $0.id })
        let isFolderSelected = !epIds.isEmpty && epIds.isSubset(of: selectedVideoIds)
        return VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 10) {
                if isSelectionMode {
                    Image(systemName: isFolderSelected ? "checkmark.circle.fill" : "circle")
                        .font(.system(size: 18))
                        .foregroundColor(isFolderSelected ? .accentColor : .secondary)
                }
                Image(systemName: "folder.fill")
                    .font(.system(size: 20))
                    .foregroundColor(.accentColor)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(.primary)
                        .lineLimit(1)
                    Text("共 \(items.count) 集 · \(szStr)")
                        .font(.system(size: 11.5))
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                }
                Spacer()
                Image(systemName: isExp ? "chevron.up" : "chevron.down")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(.secondary)
            }
            .padding(.vertical, 4)
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .onTapGesture {
                if isSelectionMode {
                    if isFolderSelected {
                        selectedVideoIds.subtract(epIds)
                    } else {
                        selectedVideoIds.formUnion(epIds)
                    }
                } else {
                    if isExp { expandedVideoFolders.remove(title) } else { expandedVideoFolders.insert(title) }
                }
            }
            .onLongPressGesture(minimumDuration: 0.4) {
                isSelectionMode = true
                selectedVideoIds.formUnion(epIds)
            }

            if isExp {
                ForEach(sorted.indices, id: \.self) { epIdx in
                    browserVideoEpisodeRow(epIdx: epIdx, epItem: sorted[epIdx], folderTitle: title, sorted: sorted)
                }
            }
        }
        .padding(.vertical, 4)
    }

    @ViewBuilder
    private func browserVideoEpisodeRow(
        epIdx: Int,
        epItem: BrowserDownloadItem,
        folderTitle: String,
        sorted: [BrowserDownloadItem]
    ) -> some View {
        let _ = fileCheckTick
        let epLocalURL = browserDm.localFileURL(for: epItem)
        let isEpDeleted = epLocalURL == nil
        let epSz = ByteCountFormatter.string(fromByteCount: max(epItem.totalBytes, epItem.downloadedBytes), countStyle: .file)
        let isEpSelected = selectedVideoIds.contains(epItem.id)
        HStack(spacing: 12) {
            if isSelectionMode {
                Image(systemName: isEpSelected ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 17))
                    .foregroundColor(isEpSelected ? .accentColor : .secondary)
            }
            FilePreviewThumbnail(
                fileName: epItem.fileName,
                localURL: epLocalURL,
                size: 38,
                cornerRadius: 8,
                isDeleted: isEpDeleted
            )
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(epItem.episodeTitle.isEmpty ? epItem.fileName : epItem.episodeTitle)
                        .font(.system(size: 13))
                        .strikethrough(isEpDeleted, color: .secondary)
                        .foregroundColor(isEpDeleted ? .secondary : .primary)
                        .lineLimit(1)
                    Text(isEpDeleted ? "\(epSz) · 已删除" : epSz)
                        .font(.system(size: 11))
                        .foregroundColor(.secondary)
                }
                Spacer()
            }
            .contentShape(Rectangle())
            .onTapGesture {
                if isSelectionMode {
                    if isEpSelected { selectedVideoIds.remove(epItem.id) } else { selectedVideoIds.insert(epItem.id) }
                } else if epLocalURL != nil {
                    browserDm.pendingTvBoxPlayRequest = (folderTitle, sorted, epIdx)
                    NotificationCenter.default.post(name: .joolsOpenTool, object: JoolsToolId.tvbox)
                } else {
                    toastMsg = "本地文件已删除"
                }
            }
            .onLongPressGesture(minimumDuration: 0.4) {
                isSelectionMode = true
                selectedVideoIds.insert(epItem.id)
            }
            if let u = epLocalURL {
                Button {
                    shareFileURL = u
                } label: {
                    Image(systemName: "square.and.arrow.up")
                        .font(.system(size: 15))
                }
                .buttonStyle(.borderless)
            }
            Button(role: .destructive) {
                pendingDeleteIds = []
                pendingDeleteVideoIds = [epItem.id]
                deleteLocalFile = true
                showDeleteConfirm = true
            } label: {
                Image(systemName: "trash")
                    .font(.system(size: 15))
            }
            .buttonStyle(.borderless)
        }
        .padding(.leading, 18)
        .padding(.vertical, 4)
    }

    private func taskRow(_ task: MultiDownloadTask) -> some View {
        let isP2p = task.linkType == "MAGNET" || task.linkType == "ED2K"
        let progress = task.totalBytes > 0 ? min(1.0, Double(task.downloadedBytes) / Double(task.totalBytes)) : 0.0
        let dlStr = ByteCountFormatter.string(fromByteCount: task.downloadedBytes, countStyle: .file)
        let totalStr = task.totalBytes > 0 ? ByteCountFormatter.string(fromByteCount: task.totalBytes, countStyle: .file) : ""
        let speedStr = (task.status == .downloading && task.speedBytesPerSec > 0) ? "\(ByteCountFormatter.string(fromByteCount: task.speedBytesPerSec, countStyle: .file))/s" : ""
        let realSizeBytes = task.totalBytes > 0 ? task.totalBytes : task.downloadedBytes
        let sizeLabel = isP2p
            ? (task.totalBytes > 0 ? totalStr : "P2P 链接")
            : (task.status == .completed
                ? ByteCountFormatter.string(fromByteCount: realSizeBytes, countStyle: .file)
                : (totalStr.isEmpty ? dlStr : "\(dlStr) / \(totalStr)"))

        let _ = fileCheckTick
        let localFileURL = (!isP2p && task.status == .completed) ? engine.resolvedLocalURL(for: task) : nil
        let isFileDeleted = !isP2p && task.status == .completed && localFileURL == nil
        let isSelected = selectedTaskIds.contains(task.id)
        return VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 10) {
                if isSelectionMode {
                    Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                        .font(.system(size: 20))
                        .foregroundColor(isSelected ? .accentColor : .secondary)
                }
                FilePreviewThumbnail(
                    fileName: task.fileName,
                    localURL: localFileURL,
                    size: 38,
                    cornerRadius: 9,
                    isFailed: task.status == .failed,
                    isDeleted: isFileDeleted
                )

                VStack(alignment: .leading, spacing: 2) {
                    Text(task.fileName)
                        .font(.system(size: 13.5, weight: .semibold))
                        .strikethrough(isFileDeleted, color: .secondary)
                        .foregroundColor(isFileDeleted ? .secondary : .primary)
                        .lineLimit(1)
                    HStack(spacing: 6) {
                        if isP2p {
                            Text(task.linkType)
                                .font(.system(size: 10, weight: .semibold))
                                .padding(.horizontal, 5)
                                .padding(.vertical, 1)
                                .background(Color.secondary.opacity(0.16))
                                .cornerRadius(4)
                        }
                        Text(isFileDeleted ? "\(sizeLabel) · 已删除" : (speedStr.isEmpty ? sizeLabel : "\(sizeLabel) · \(speedStr)"))
                            .font(.system(size: 11.5))
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                    }
                }
                .opacity(isFileDeleted ? 0.65 : 1.0)
                Spacer()
                if !isP2p {
                    if task.status == .downloading {
                        Button { engine.pauseTask(id: task.id) } label: {
                            Image(systemName: "pause.circle")
                        }
                        .buttonStyle(.borderless)
                    } else if task.status == .paused {
                        Button { engine.resumeTask(id: task.id) } label: {
                            Image(systemName: "play.circle")
                        }
                        .buttonStyle(.borderless)
                    } else if task.status == .failed {
                        Button { engine.resumeTask(id: task.id) } label: {
                            Image(systemName: "arrow.clockwise.circle")
                        }
                        .buttonStyle(.borderless)
                    }
                }
                if let localURL = localFileURL {
                    Button {
                        shareFileURL = localURL
                    } label: {
                        Image(systemName: "square.and.arrow.up")
                    }
                    .buttonStyle(.borderless)
                }
                if !task.url.isEmpty {
                    Button {
                        UIPasteboard.general.string = task.url
                        toastMsg = "已复制下载链接"
                    } label: {
                        Image(systemName: "doc.on.doc")
                    }
                    .buttonStyle(.borderless)
                }
                Button(role: .destructive) {
                    pendingDeleteIds = [task.id]
                    deleteLocalFile = false
                    showDeleteConfirm = true
                } label: {
                    Image(systemName: "trash")
                }
                .buttonStyle(.borderless)
            }

            if task.status == .downloading {
                if task.totalBytes > 0 {
                    ProgressView(value: progress)
                } else {
                    ProgressView()
                }
            }

            if task.status == .failed, let err = task.errorMessage {
                Text(err)
                    .font(.system(size: 11.5))
                    .foregroundColor(.red)
            }

            if isP2p {
                if !task.metaDetail.isEmpty {
                    Text(task.metaDetail)
                        .font(.system(size: 11))
                        .foregroundColor(.secondary)
                }
                HStack(spacing: 8) {
                    Button("复制") {
                        UIPasteboard.general.string = task.url
                        toastMsg = "已复制链接"
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    .lineLimit(1)

                    Button("Aria2推送") {
                        Task {
                            do {
                                let res = try await engine.pushToAria2(link: task.url)
                                toastMsg = "已推送到 Aria2 (\(res))"
                            } catch {
                                toastMsg = error.localizedDescription
                            }
                        }
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.small)
                    .lineLimit(1)
                }
            }
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
        .onTapGesture {
            if isSelectionMode {
                if selectedTaskIds.contains(task.id) {
                    selectedTaskIds.remove(task.id)
                } else {
                    selectedTaskIds.insert(task.id)
                }
            } else if let localURL = localFileURL {
                shareFileURL = localURL
            } else if isFileDeleted {
                toastMsg = "本地文件已删除"
            }
        }
        .onLongPressGesture(minimumDuration: 0.4) {
            if !isSelectionMode {
                isSelectionMode = true
            }
            selectedTaskIds.insert(task.id)
        }
    }

    private var onlineParsersList: some View {
        List {
            Section {
                Text("在内置浏览器中打开以下在线解析站，配合悬浮视频嗅探可直接下载：")
                    .font(.system(size: 12.5))
                    .foregroundColor(.secondary)
            }
            ForEach(engine.onlineParserSites) { site in
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 6) {
                            Text(site.name)
                                .font(.system(size: 14, weight: .bold))
                            Text(site.platforms)
                                .font(.system(size: 10, weight: .medium))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(Color.accentColor.opacity(0.15))
                                .cornerRadius(5)
                        }
                        Text(site.desc)
                            .font(.system(size: 12))
                            .foregroundColor(.secondary)
                            .lineLimit(2)
                    }
                    Spacer()
                    Button("打开") {
                        onOpenInBrowser(site.url)
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    .lineLimit(1)
                }
                .padding(.vertical, 4)
            }
        }
        .listStyle(.insetGrouped)
    }

    private var aria2ConfigSheet: some View {
        NavigationStack {
            Form {
                Section {
                    Stepper(
                        "同时最大下载数量：\(maxConcurrentDownloads) 个",
                        value: Binding(
                            get: { maxConcurrentDownloads },
                            set: { v in
                                let c = max(1, min(8, v))
                                maxConcurrentDownloads = c
                                engine.setMaxConcurrentDownloads(c)
                            }
                        ),
                        in: 1...8
                    )
                    .font(.system(size: 14))
                } header: {
                    Text("下载并发")
                } footer: {
                    Text("控制同时下载的文件数量，超出部分自动排队（范围 1 ~ 8，默认 3）。")
                }
                Section("Aria2 JSON-RPC 配置") {
                    TextField("RPC 地址，如 http://192.168.1.10:6800/jsonrpc", text: $aria2UrlInput)
                        .autocapitalization(.none)
                        .disableAutocorrection(true)
                    SecureField("RPC 密钥（可选）", text: $aria2SecretInput)
                }
                Section {
                    Text("配置 NAS 或服务器的 Aria2 后，可将磁力 / eD2k / 直链一键推送到远程下载。")
                        .font(.system(size: 12))
                        .foregroundColor(.secondary)
                }
            }
            .navigationTitle("下载器设置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { showAria2Sheet = false }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        engine.saveAria2Config(url: aria2UrlInput, secret: aria2SecretInput)
                        showAria2Sheet = false
                    }
                }
            }
        }
    }
}

private struct IdentifiableURL: Identifiable {
    let id = UUID().uuidString
    let url: URL
}

private struct DownloaderActivitySheet: UIViewControllerRepresentable {
    let activityItems: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: activityItems, applicationActivities: nil)
    }
    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}
