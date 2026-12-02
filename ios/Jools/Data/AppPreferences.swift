import Foundation
import SwiftUI

enum JoolsToolId: String, CaseIterable, Identifiable {
    case tvbox = "tvbox"
    case novelReader = "novel_reader"
    case browser = "browser"
    case qrGenerator = "qr_generator"
    case formatFactory = "format_factory"
    case fileCompressor = "file_compressor"
    case downloader = "downloader"
    case base64 = "base64"
    case ssh = "ssh"
    case pushGit = "push_git"
    case qrScanner = "qr_scanner"

    var id: String { rawValue }

    var title: String {
        switch self {
        case .browser: return "轻量浏览器"
        case .tvbox: return "影视"
        case .novelReader: return "阅读"
        case .downloader: return "全能下载器"
        case .base64: return "Base64编码"
        case .qrGenerator: return "二维码工具"
        case .formatFactory: return "格式工厂"
        case .fileCompressor: return "文件压缩"
        case .pushGit: return "PushGit"
        case .ssh: return "SSH 工具"
        case .qrScanner: return "扫一扫"
        }
    }

    var subtitle: String {
        switch self {
        case .browser: return "Safari 风格多标签、书签与浮窗播放"
        case .tvbox: return "TVBox 多源点播与弹幕播放"
        case .novelReader: return "书城订阅与书架"
        case .downloader: return "多平台解析、1DM风格多线程与磁力"
        case .base64: return "文本与文件编解码、长文本定位"
        case .qrGenerator: return "自定义样式生成与相册保存"
        case .formatFactory: return "图片、视频、音频格式转换"
        case .fileCompressor: return "ZIP 与媒体体积压缩"
        case .pushGit: return "推送文件至 GitHub 并触发构建"
        case .ssh: return "服务器管理、SFTP 文件与终端"
        case .qrScanner: return "相机扫码与相册二维码识别"
        }
    }

    var systemIcon: String {
        switch self {
        case .browser: return "safari.fill"
        case .tvbox: return "tv.fill"
        case .novelReader: return "book.closed.fill"
        case .downloader: return "arrow.down.circle.fill"
        case .base64: return "chevron.left.forwardslash.chevron.right"
        case .qrGenerator: return "qrcode"
        case .formatFactory: return "arrow.triangle.2.circlepath"
        case .fileCompressor: return "archivebox.fill"
        case .pushGit: return "arrow.up.circle.fill"
        case .ssh: return "terminal.fill"
        case .qrScanner: return "qrcode.viewfinder"
        }
    }

    var accentColor: Color {
        switch self {
        case .browser: return Color(red: 0.04, green: 0.52, blue: 1.00)
        case .tvbox: return Color(red: 0.92, green: 0.30, blue: 0.24)
        case .novelReader: return Color(red: 0.05, green: 0.65, blue: 0.91)
        case .downloader: return Color(red: 0.06, green: 0.58, blue: 0.88)
        case .base64: return Color(red: 0.35, green: 0.34, blue: 0.84)
        case .qrGenerator: return Color(red: 0.19, green: 0.69, blue: 0.35)
        case .formatFactory: return Color(red: 0.69, green: 0.32, blue: 0.87)
        case .fileCompressor: return Color(red: 0.96, green: 0.55, blue: 0.14)
        case .pushGit: return Color(red: 0.16, green: 0.64, blue: 0.45)
        case .ssh: return Color(red: 0.14, green: 0.56, blue: 0.44)
        case .qrScanner: return Color(red: 0.12, green: 0.68, blue: 0.85)
        }
    }

    var gradientColors: [Color] {
        switch self {
        case .browser: return [Color(red: 0.18, green: 0.62, blue: 1.0), Color(red: 0.02, green: 0.42, blue: 0.95)]
        case .tvbox: return [Color(red: 0.96, green: 0.36, blue: 0.28), Color(red: 0.80, green: 0.18, blue: 0.32)]
        case .novelReader: return [Color(red: 0.12, green: 0.72, blue: 0.96), Color(red: 0.15, green: 0.42, blue: 0.90)]
        case .downloader: return [Color(red: 0.15, green: 0.68, blue: 0.96), Color(red: 0.03, green: 0.46, blue: 0.82)]
        case .base64: return [Color(red: 0.45, green: 0.44, blue: 0.96), Color(red: 0.28, green: 0.27, blue: 0.78)]
        case .qrGenerator: return [Color(red: 0.25, green: 0.78, blue: 0.45), Color(red: 0.12, green: 0.58, blue: 0.30)]
        case .formatFactory: return [Color(red: 0.78, green: 0.42, blue: 0.95), Color(red: 0.56, green: 0.22, blue: 0.78)]
        case .fileCompressor: return [Color(red: 1.00, green: 0.65, blue: 0.24), Color(red: 0.88, green: 0.45, blue: 0.08)]
        case .pushGit: return [Color(red: 0.22, green: 0.74, blue: 0.52), Color(red: 0.11, green: 0.52, blue: 0.35)]
        case .ssh: return [Color(red: 0.20, green: 0.68, blue: 0.52), Color(red: 0.08, green: 0.46, blue: 0.34)]
        case .qrScanner: return [Color(red: 0.22, green: 0.78, blue: 0.94), Color(red: 0.06, green: 0.54, blue: 0.76)]
        }
    }
}

struct HomeGridItem: Identifiable, Codable, Equatable {
    var id: String
    var isFolder: Bool = false
    var toolId: String = ""
    var folderName: String = "文件夹"
    var toolIds: [String] = []
}

struct ToolCustomization: Codable, Equatable {
    var customName: String = ""
    var iconType: String = "default" // default, symbol, emoji, image
    var iconValue: String = ""
}

@MainActor
final class AppPreferences: ObservableObject {
    static let shared = AppPreferences()
    private let defaults = UserDefaults.standard

    @Published var uiStyle: AppUIStyle {
        didSet { defaults.set(uiStyle.rawValue, forKey: "ui_style") }
    }
    @Published var glassOpacity: Double {
        didSet { defaults.set(glassOpacity, forKey: "glass_opacity") }
    }
    @Published var themeMode: AppThemeMode {
        didSet { defaults.set(themeMode.rawValue, forKey: "theme_mode") }
    }
    @Published var homeColumns: Int {
        didSet { defaults.set(homeColumns, forKey: "home_columns") }
    }
    @Published var browserHomeUrl: String {
        didSet { defaults.set(browserHomeUrl, forKey: "browser_home_url") }
    }
    @Published var githubMirrorEnabled: Bool {
        didSet { defaults.set(githubMirrorEnabled, forKey: "github_mirror_enabled") }
    }
    @Published var toolOrder: [JoolsToolId] {
        didSet {
            defaults.set(toolOrder.map { $0.rawValue }, forKey: "tool_order")
            QuickActionManager.shared.syncShortcutItems(toolOrder: effectiveShortcutToolOrder)
        }
    }

    var effectiveShortcutToolOrder: [JoolsToolId] {
        var result: [JoolsToolId] = []
        let stashedSet = Set(stashedTools)
        for item in homeItems {
            let ids = item.isFolder ? item.toolIds : [item.toolId]
            for raw in ids {
                if let tid = JoolsToolId(rawValue: raw), tid != .qrScanner, !stashedSet.contains(tid), !result.contains(tid) {
                    result.append(tid)
                }
            }
        }
        for tid in toolOrder where tid != .qrScanner && !stashedSet.contains(tid) && !result.contains(tid) {
            result.append(tid)
        }
        for tid in toolOrder where tid != .qrScanner && !result.contains(tid) {
            result.append(tid)
        }
        return result
    }
    @Published var backgroundImagePath: String? {
        didSet {
            if let path = backgroundImagePath {
                defaults.set(path, forKey: "app_bg_image_path")
            } else {
                defaults.removeObject(forKey: "app_bg_image_path")
            }
        }
    }
    @Published var backgroundBlurRadius: Double {
        didSet { defaults.set(backgroundBlurRadius, forKey: "app_bg_blur_radius") }
    }
    @Published var backgroundVersion: Int = 0
    @Published var homeItems: [HomeGridItem] = []
    @Published var stashedTools: [JoolsToolId] = []
    @Published var toolCustomizations: [String: ToolCustomization] = [:]

    private init() {
        self.uiStyle = AppUIStyle(rawValue: defaults.string(forKey: "ui_style") ?? "") ?? .liquidGlass
        let savedGlass = defaults.double(forKey: "glass_opacity")
        self.glassOpacity = (savedGlass >= 0.15 && savedGlass <= 0.95) ? savedGlass : 0.55
        self.themeMode = AppThemeMode(rawValue: defaults.string(forKey: "theme_mode") ?? "") ?? .system
        let cols = defaults.integer(forKey: "home_columns")
        self.homeColumns = (1...4).contains(cols) ? cols : 3
        self.browserHomeUrl = defaults.string(forKey: "browser_home_url") ?? BookmarkManager.defaultHomeUrl
        if defaults.object(forKey: "github_mirror_enabled") == nil {
            self.githubMirrorEnabled = true
        } else {
            self.githubMirrorEnabled = defaults.bool(forKey: "github_mirror_enabled")
        }
        let homeTools = JoolsToolId.allCases.filter { $0 != .qrScanner }
        let savedOrder = defaults.stringArray(forKey: "tool_order") ?? []
        let parsed = savedOrder.compactMap { JoolsToolId(rawValue: $0) }.filter { $0 != .qrScanner }
        let missing = homeTools.filter { !parsed.contains($0) }
        self.toolOrder = parsed + missing
        let savedBgPath = defaults.string(forKey: "app_bg_image_path")
        if let savedBgPath, FileManager.default.fileExists(atPath: savedBgPath) {
            self.backgroundImagePath = savedBgPath
        } else {
            self.backgroundImagePath = nil
        }
        let savedBlur = defaults.object(forKey: "app_bg_blur_radius") as? Double
        self.backgroundBlurRadius = savedBlur ?? 0
        loadHomeLayoutState()
    }

    func saveBackgroundImage(data: Data) {
        let fm = FileManager.default
        guard let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first else { return }
        let dest = docs.appendingPathComponent("app_background.jpg")
        let finalData: Data
        if let img = UIImage(data: data), let jpeg = img.jpegData(compressionQuality: 0.9) {
            finalData = jpeg
        } else {
            finalData = data
        }
        try? finalData.write(to: dest, options: .atomic)
        backgroundImagePath = dest.path
        backgroundVersion += 1
    }

    func clearBackgroundImage() {
        if let path = backgroundImagePath {
            try? FileManager.default.removeItem(atPath: path)
        }
        backgroundImagePath = nil
        backgroundVersion += 1
    }

    func moveTool(from source: Int, to destination: Int) {
        guard toolOrder.indices.contains(source),
              toolOrder.indices.contains(destination),
              source != destination else { return }
        var copy = toolOrder
        let item = copy.remove(at: source)
        copy.insert(item, at: destination)
        toolOrder = copy
    }

    private func loadHomeLayoutState() {
        let validIds = Set(JoolsToolId.allCases.filter { $0 != .qrScanner }.map { $0.rawValue })
        let savedStashedRaw = defaults.stringArray(forKey: "stashed_tools_v1") ?? []
        var stashedOut: [JoolsToolId] = []
        for raw in savedStashedRaw {
            if let tid = JoolsToolId(rawValue: raw), tid != .qrScanner, !stashedOut.contains(tid) {
                stashedOut.append(tid)
            }
        }
        self.stashedTools = stashedOut
        let stashedSet = Set(stashedOut.map { $0.rawValue })

        var parsedItems: [HomeGridItem] = []
        if let data = defaults.data(forKey: "home_items_v1"),
           let decoded = try? JSONDecoder().decode([HomeGridItem].self, from: data) {
            for item in decoded {
                if item.isFolder {
                    let filtered = item.toolIds.filter { validIds.contains($0) && !stashedSet.contains($0) }
                    if !filtered.isEmpty {
                        var copy = item
                        copy.toolIds = filtered
                        parsedItems.append(copy)
                    }
                } else if validIds.contains(item.toolId) && !stashedSet.contains(item.toolId) {
                    parsedItems.append(HomeGridItem(id: "tool:\(item.toolId)", isFolder: false, toolId: item.toolId))
                }
            }
        }

        var present = Set<String>(stashedSet)
        for item in parsedItems {
            if item.isFolder {
                present.formUnion(item.toolIds)
            } else {
                present.insert(item.toolId)
            }
        }
        let missing = toolOrder.filter { !present.contains($0.rawValue) }
            .map { HomeGridItem(id: "tool:\($0.rawValue)", isFolder: false, toolId: $0.rawValue) }
        self.homeItems = parsedItems.isEmpty
            ? toolOrder.filter { !stashedSet.contains($0.rawValue) }.map { HomeGridItem(id: "tool:\($0.rawValue)", isFolder: false, toolId: $0.rawValue) }
            : (parsedItems + missing)

        if let cData = defaults.data(forKey: "tool_customs_v1"),
           let cDecoded = try? JSONDecoder().decode([String: ToolCustomization].self, from: cData) {
            self.toolCustomizations = cDecoded
        }
    }

    private func persistHomeLayoutState() {
        if let data = try? JSONEncoder().encode(homeItems) {
            defaults.set(data, forKey: "home_items_v1")
        }
        defaults.set(stashedTools.map { $0.rawValue }, forKey: "stashed_tools_v1")
        QuickActionManager.shared.syncShortcutItems(toolOrder: effectiveShortcutToolOrder)
    }

    func moveHomeItem(from source: Int, to destination: Int) {
        guard homeItems.indices.contains(source),
              homeItems.indices.contains(destination),
              source != destination else { return }
        var copy = homeItems
        let item = copy.remove(at: source)
        copy.insert(item, at: destination)
        homeItems = copy
        persistHomeLayoutState()
    }

    func moveToolInFolder(folderId: String, from: Int, to: Int) {
        guard let fIdx = homeItems.firstIndex(where: { $0.id == folderId && $0.isFolder }) else { return }
        var copy = homeItems
        var folder = copy[fIdx]
        guard from >= 0, from < folder.toolIds.count, to >= 0, to < folder.toolIds.count, from != to else { return }
        let moved = folder.toolIds.remove(at: from)
        folder.toolIds.insert(moved, at: to)
        copy[fIdx] = folder
        homeItems = copy
        persistHomeLayoutState()
    }

    func mergeHomeItems(draggedIndex: Int, targetIndex: Int) {
        guard homeItems.indices.contains(draggedIndex),
              homeItems.indices.contains(targetIndex),
              draggedIndex != targetIndex else { return }
        var copy = homeItems
        let dragged = copy[draggedIndex]
        let target = copy[targetIndex]
        let draggedTools = dragged.isFolder ? dragged.toolIds : [dragged.toolId]
        let targetTools = target.isFolder ? target.toolIds : [target.toolId]
        var merged: [String] = []
        for t in targetTools + draggedTools where !merged.contains(t) {
            merged.append(t)
        }
        let newFolder: HomeGridItem
        if target.isFolder {
            var updated = target
            updated.toolIds = merged
            newFolder = updated
        } else {
            newFolder = HomeGridItem(
                id: "folder_\(UUID().uuidString)",
                isFolder: true,
                folderName: "文件夹",
                toolIds: merged
            )
        }
        copy[targetIndex] = newFolder
        copy.remove(at: draggedIndex)
        homeItems = copy
        persistHomeLayoutState()
    }

    func removeFromFolder(folderId: String, toolId: String) {
        guard let fIdx = homeItems.firstIndex(where: { $0.id == folderId && $0.isFolder }) else { return }
        var copy = homeItems
        let folder = copy[fIdx]
        let remaining = folder.toolIds.filter { $0 != toolId }
        guard remaining.count != folder.toolIds.count else { return }
        if remaining.isEmpty {
            copy.remove(at: fIdx)
        } else if remaining.count == 1, let last = remaining.first {
            copy[fIdx] = HomeGridItem(id: "tool:\(last)", isFolder: false, toolId: last)
        } else {
            var updated = folder
            updated.toolIds = remaining
            copy[fIdx] = updated
        }
        let insertIdx = min(fIdx + 1, copy.count)
        copy.insert(HomeGridItem(id: "tool:\(toolId)", isFolder: false, toolId: toolId), at: insertIdx)
        homeItems = copy
        persistHomeLayoutState()
    }

    func stashHomeItem(itemId: String) {
        guard let idx = homeItems.firstIndex(where: { $0.id == itemId }) else { return }
        var copy = homeItems
        let item = copy.remove(at: idx)
        let toStash = (item.isFolder ? item.toolIds : [item.toolId]).compactMap { JoolsToolId(rawValue: $0) }
        for t in toStash where !stashedTools.contains(t) {
            stashedTools.append(t)
        }
        homeItems = copy
        persistHomeLayoutState()
    }

    func stashToolFromFolder(folderId: String, toolId: String) {
        guard let fIdx = homeItems.firstIndex(where: { $0.id == folderId && $0.isFolder }) else { return }
        var copy = homeItems
        let folder = copy[fIdx]
        let remaining = folder.toolIds.filter { $0 != toolId }
        if remaining.isEmpty {
            copy.remove(at: fIdx)
        } else if remaining.count == 1, let last = remaining.first {
            copy[fIdx] = HomeGridItem(id: "tool:\(last)", isFolder: false, toolId: last)
        } else {
            var updated = folder
            updated.toolIds = remaining
            copy[fIdx] = updated
        }
        if let tid = JoolsToolId(rawValue: toolId), !stashedTools.contains(tid) {
            stashedTools.append(tid)
        }
        homeItems = copy
        persistHomeLayoutState()
    }

    func unstashTool(_ tool: JoolsToolId) {
        stashedTools.removeAll { $0 == tool }
        let alreadyOnHome = homeItems.contains { (!$0.isFolder && $0.toolId == tool.rawValue) || ($0.isFolder && $0.toolIds.contains(tool.rawValue)) }
        if !alreadyOnHome {
            homeItems.append(HomeGridItem(id: "tool:\(tool.rawValue)", isFolder: false, toolId: tool.rawValue))
        }
        persistHomeLayoutState()
    }

    func updateItemCustomization(itemKey: String, customName: String, iconType: String, iconValue: String) {
        let clean = customName.trimmingCharacters(in: .whitespacesAndNewlines)
        if itemKey.hasPrefix("folder_") {
            homeItems = homeItems.map { item in
                var copy = item
                if copy.id == itemKey {
                    copy.folderName = clean.isEmpty ? "文件夹" : clean
                }
                return copy
            }
            persistHomeLayoutState()
        }
        if clean.isEmpty && iconType == "default" {
            toolCustomizations.removeValue(forKey: itemKey)
        } else {
            toolCustomizations[itemKey] = ToolCustomization(customName: clean, iconType: iconType, iconValue: iconValue)
        }
        if let data = try? JSONEncoder().encode(toolCustomizations) {
            defaults.set(data, forKey: "tool_customs_v1")
        }
    }

    func saveCustomToolIconImage(itemKey: String, data: Data) -> String? {
        let fm = FileManager.default
        guard let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first else { return nil }
        let dir = docs.appendingPathComponent("tool_icons", isDirectory: true)
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        let safeKey = itemKey.replacingOccurrences(of: ":", with: "_")
        let dest = dir.appendingPathComponent("\(safeKey).jpg")
        let finalData: Data
        if let img = UIImage(data: data), let compressed = img.jpegData(compressionQuality: 0.85) {
            finalData = compressed
        } else {
            finalData = data
        }
        try? finalData.write(to: dest, options: .atomic)
        return dest.path
    }
}
