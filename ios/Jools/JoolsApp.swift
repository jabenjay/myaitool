extension Notification.Name {
    static let joolsOpenPushGit = Notification.Name("JoolsOpenPushGit")
    static let joolsOpenPushGitHistory = Notification.Name("JoolsOpenPushGitHistory")
    static let joolsOpenTool = Notification.Name("JoolsOpenTool")
}

import SwiftUI
import UIKit
import UserNotifications


struct IncomingFileItem: Identifiable, Equatable {
    let id = UUID()
    let url: URL
    let fileName: String
    let fileSize: Int64
}

@MainActor
final class IncomingFileRouter: ObservableObject {
    static let shared = IncomingFileRouter()
    @Published var pendingFile: IncomingFileItem?
    private var routedFiles: [JoolsToolId: URL] = [:]
    private var preferredFileProcessorTab: Int = 0

    private init() {}

    nonisolated func handleIncomingURL(_ url: URL) {
        guard url.isFileURL else { return }
        let fm = FileManager.default
        let accessed = url.startAccessingSecurityScopedResource()
        defer { if accessed { url.stopAccessingSecurityScopedResource() } }

        let inboxRoot = fm.temporaryDirectory.appendingPathComponent("JoolsInbox", isDirectory: true)
        if let subs = try? fm.contentsOfDirectory(at: inboxRoot, includingPropertiesForKeys: [.contentModificationDateKey], options: .skipsHiddenFiles) {
            let cutoff = Date().addingTimeInterval(-3600)
            for sub in subs {
                if let mdate = (try? sub.resourceValues(forKeys: [.contentModificationDateKey]))?.contentModificationDate, mdate < cutoff {
                    try? fm.removeItem(at: sub)
                }
            }
        }
        let inboxDir = inboxRoot.appendingPathComponent(UUID().uuidString, isDirectory: true)
        try? fm.createDirectory(at: inboxDir, withIntermediateDirectories: true)
        let dest = inboxDir.appendingPathComponent(url.lastPathComponent)
        try? fm.removeItem(at: dest)
        do {
            try fm.copyItem(at: url, to: dest)
        } catch {
            if let data = try? Data(contentsOf: url) {
                try? data.write(to: dest, options: .atomic)
            } else {
                return
            }
        }
        let size = (try? fm.attributesOfItem(atPath: dest.path)[.size] as? NSNumber)?.int64Value ?? 0
        Task { @MainActor in
            self.pendingFile = IncomingFileItem(url: dest, fileName: url.lastPathComponent, fileSize: size)
        }
    }

    func selectModule(_ tool: JoolsToolId) {
        guard let item = pendingFile else { return }
        routedFiles[tool] = item.url
        pendingFile = nil
        NotificationCenter.default.post(name: .joolsOpenTool, object: tool)
    }

    func selectFileProcessor(tab: Int) {
        preferredFileProcessorTab = tab
        selectModule(.fileProcessor)
    }

    func consumePreferredFileProcessorTab() -> Int {
        let t = preferredFileProcessorTab
        preferredFileProcessorTab = 0
        return t
    }

    func dismissPending() {
        let item = pendingFile
        pendingFile = nil
        if let url = item?.url, url.path.contains("JoolsInbox") {
            let fm = FileManager.default
            try? fm.removeItem(at: url)
            let parent = url.deletingLastPathComponent()
            if parent.lastPathComponent != "JoolsInbox" {
                try? fm.removeItem(at: parent)
            }
        }
    }

    func consumeFile(for tool: JoolsToolId) -> URL? {
        routedFiles.removeValue(forKey: tool)
    }

    func activeInboxPaths() -> Set<String> {
        var set = Set<String>()
        if let p = pendingFile?.url.path { set.insert(p) }
        for u in routedFiles.values { set.insert(u.path) }
        return set
    }
}

final class QuickActionManager {
    static let shared = QuickActionManager()
    private var pendingTool: JoolsToolId?
    private let prefix = "jools.tool."

    private init() {}

    func syncShortcutItems(toolOrder: [JoolsToolId]) {
        DispatchQueue.main.async {
            var items: [UIApplicationShortcutItem] = [
                UIApplicationShortcutItem(
                    type: self.prefix + JoolsToolId.qrScanner.rawValue,
                    localizedTitle: "扫描二维码",
                    localizedSubtitle: nil,
                    icon: UIApplicationShortcutIcon(systemImageName: "qrcode.viewfinder"),
                    userInfo: nil
                )
            ]
            for tool in toolOrder.filter({ $0 != .qrScanner }).prefix(3) {
                items.append(
                    UIApplicationShortcutItem(
                        type: self.prefix + tool.rawValue,
                        localizedTitle: tool.title,
                        localizedSubtitle: nil,
                        icon: UIApplicationShortcutIcon(systemImageName: tool.systemIcon),
                        userInfo: nil
                    )
                )
            }
            UIApplication.shared.shortcutItems = items
        }
    }

    @discardableResult
    func handleShortcutItem(_ shortcutItem: UIApplicationShortcutItem) -> Bool {
        guard shortcutItem.type.hasPrefix(prefix) else { return false }
        let raw = String(shortcutItem.type.dropFirst(prefix.count))
        guard let tool = JoolsToolId(rawValue: raw) else { return false }
        DispatchQueue.main.async {
            self.pendingTool = tool
            NotificationCenter.default.post(name: .joolsOpenTool, object: tool)
        }
        return true
    }

    func consumePendingTool() -> JoolsToolId? {
        let t = pendingTool
        pendingTool = nil
        return t
    }
}

final class OrientationManager {
    static let shared = OrientationManager()
    var mask: UIInterfaceOrientationMask = UIDevice.current.userInterfaceIdiom == .pad ? .all : .allButUpsideDown

    func apply(mask: UIInterfaceOrientationMask, preferred: UIInterfaceOrientationMask? = nil) {
        self.mask = mask
        DispatchQueue.main.async {
            guard let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene else { return }
            for window in scene.windows {
                window.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
            }
            if let target = preferred {
                scene.requestGeometryUpdate(.iOS(interfaceOrientations: target)) { _ in }
            }
            UIViewController.attemptRotationToDeviceOrientation()
        }
    }

    func restoreDefault() {
        if UIDevice.current.userInterfaceIdiom == .pad {
            apply(mask: .all, preferred: nil)
        } else {
            apply(mask: .allButUpsideDown, preferred: .portrait)
        }
    }
}

final class JoolsSceneDelegate: NSObject, UIWindowSceneDelegate {
    func scene(
        _ scene: UIScene,
        willConnectTo session: UISceneSession,
        options connectionOptions: UIScene.ConnectionOptions
    ) {
        if let shortcutItem = connectionOptions.shortcutItem {
            QuickActionManager.shared.handleShortcutItem(shortcutItem)
        }
        if let url = connectionOptions.urlContexts.first?.url {
            IncomingFileRouter.shared.handleIncomingURL(url)
        }
    }

    func windowScene(
        _ windowScene: UIWindowScene,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        completionHandler(QuickActionManager.shared.handleShortcutItem(shortcutItem))
    }

    func scene(_ scene: UIScene, openURLContexts URLContexts: Set<UIOpenURLContext>) {
        if let url = URLContexts.first?.url {
            IncomingFileRouter.shared.handleIncomingURL(url)
        }
    }
}

final class JoolsAppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        AppCacheCleaner.scheduleAutoCleanup()
        QuickActionManager.shared.syncShortcutItems(toolOrder: AppPreferences.shared.effectiveShortcutToolOrder)
        if let shortcutItem = launchOptions?[.shortcutItem] as? UIApplicationShortcutItem {
            QuickActionManager.shared.handleShortcutItem(shortcutItem)
        }
        return true
    }

    func application(
        _ application: UIApplication,
        configurationForConnecting connectingSceneSession: UISceneSession,
        options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        let config = UISceneConfiguration(name: nil, sessionRole: connectingSceneSession.role)
        config.delegateClass = JoolsSceneDelegate.self
        return config
    }

    func application(
        _ app: UIApplication,
        open url: URL,
        options: [UIApplication.OpenURLOptionsKey: Any] = [:]
    ) -> Bool {
        IncomingFileRouter.shared.handleIncomingURL(url)
        return true
    }

    func application(
        _ application: UIApplication,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        completionHandler(QuickActionManager.shared.handleShortcutItem(shortcutItem))
    }

    func application(
        _ application: UIApplication,
        supportedInterfaceOrientationsFor window: UIWindow?
    ) -> UIInterfaceOrientationMask {
        OrientationManager.shared.mask
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .sound])
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let userInfo = response.notification.request.content.userInfo
        if let route = userInfo["route"] as? String, route == "pushgit" {
            let runId = (userInfo["runId"] as? NSNumber)?.int64Value
                ?? (userInfo["runId"] as? Int64)
                ?? 0
            UserDefaults.standard.set(true, forKey: "pushgit_open_history_pending")
            if runId > 0 {
                UserDefaults.standard.set(runId, forKey: "pushgit_open_history_run_id")
            } else {
                UserDefaults.standard.removeObject(forKey: "pushgit_open_history_run_id")
            }
            DispatchQueue.main.async {
                NotificationCenter.default.post(name: .joolsOpenPushGit, object: nil)
                NotificationCenter.default.post(
                    name: .joolsOpenPushGitHistory,
                    object: nil,
                    userInfo: runId > 0 ? ["runId": runId] : nil
                )
            }
        }
        completionHandler()
    }
}

@main
struct JoolsApp: App {
    @UIApplicationDelegateAdaptor(JoolsAppDelegate.self) var appDelegate
    @StateObject private var prefs = AppPreferences.shared
    @StateObject private var logger = AppLogManager.shared

    var body: some Scene {
        WindowGroup {
            MainTabView(prefs: prefs)
                .environmentObject(logger)
        }
    }
}


enum AppCacheCleaner {
    private static let lastCleanKey = "jools_last_cache_clean_ts"
    private static let autoInterval: TimeInterval = 6 * 3600
    private static let maxCacheBytes: Int64 = 180 * 1024 * 1024
    private static let targetCacheBytes: Int64 = 80 * 1024 * 1024

    static func scheduleAutoCleanup() {
        URLCache.shared.diskCapacity = 50 * 1024 * 1024
        Task.detached(priority: .utility) {
            let active = await MainActor.run { IncomingFileRouter.shared.activeInboxPaths() }
            cleanupIfNeeded(activePaths: active)
        }
    }

    static func cleanupIfNeeded(activePaths: Set<String>) {
        let now = Date().timeIntervalSince1970
        let last = UserDefaults.standard.double(forKey: lastCleanKey)
        let currentSize = calculateCacheSizeBytes()
        if now - last < autoInterval && currentSize < maxCacheBytes {
            return
        }

        let fm = FileManager.default
        let tmp = fm.temporaryDirectory
        let cutoff2h = Date().addingTimeInterval(-2 * 3600)
        let cutoff24h = Date().addingTimeInterval(-24 * 3600)

        let inboxRoot = tmp.appendingPathComponent("JoolsInbox", isDirectory: true)
        if let subs = try? fm.contentsOfDirectory(at: inboxRoot, includingPropertiesForKeys: [.contentModificationDateKey], options: .skipsHiddenFiles) {
            for sub in subs {
                if activePaths.contains(where: { $0 == sub.path || $0.hasPrefix(sub.path + "/") }) { continue }
                if let mdate = (try? sub.resourceValues(forKeys: [.contentModificationDateKey]))?.contentModificationDate, mdate < cutoff2h {
                    try? fm.removeItem(at: sub)
                }
            }
        }

        if let items = try? fm.contentsOfDirectory(at: tmp, includingPropertiesForKeys: [.contentModificationDateKey], options: .skipsHiddenFiles) {
            for item in items {
                let name = item.lastPathComponent
                if name == "JoolsInbox" { continue }
                let mdate = (try? item.resourceValues(forKeys: [.contentModificationDateKey]))?.contentModificationDate ?? Date.distantPast
                if name.hasPrefix("Jools_") && mdate < cutoff2h {
                    try? fm.removeItem(at: item)
                } else if (name == "jools_dl_parts" || name.hasPrefix("hls_") || name.hasPrefix("udl_")) && mdate < cutoff24h {
                    try? fm.removeItem(at: item)
                }
            }
        }

        let afterSize = calculateCacheSizeBytes()
        if afterSize > maxCacheBytes {
            pruneOldestCacheFiles(bytesToFree: afterSize - targetCacheBytes, activePaths: activePaths)
        }
        UserDefaults.standard.set(now, forKey: lastCleanKey)
    }

    static func calculateCacheSizeBytes() -> Int64 {
        let fm = FileManager.default
        var total: Int64 = dirSize(fm.temporaryDirectory)
        if let caches = fm.urls(for: .cachesDirectory, in: .userDomainMask).first {
            total += dirSize(caches)
        }
        return total
    }

    static func clearAllCache(activePaths: Set<String>) -> Int64 {
        let before = calculateCacheSizeBytes()
        let fm = FileManager.default
        for root in [fm.temporaryDirectory, fm.urls(for: .cachesDirectory, in: .userDomainMask).first].compactMap({ $0 }) {
            if let children = try? fm.contentsOfDirectory(at: root, includingPropertiesForKeys: nil, options: []) {
                for child in children {
                    if activePaths.contains(where: { $0 == child.path || $0.hasPrefix(child.path + "/") }) { continue }
                    try? fm.removeItem(at: child)
                }
            }
        }
        URLCache.shared.removeAllCachedResponses()
        UserDefaults.standard.set(Date().timeIntervalSince1970, forKey: lastCleanKey)
        let after = calculateCacheSizeBytes()
        return max(0, before - after)
    }

    private static func pruneOldestCacheFiles(bytesToFree: Int64, activePaths: Set<String>) {
        guard bytesToFree > 0 else { return }
        let fm = FileManager.default
        var candidates: [(url: URL, size: Int64, date: Date)] = []
        for root in [fm.temporaryDirectory, fm.urls(for: .cachesDirectory, in: .userDomainMask).first].compactMap({ $0 }) {
            if let en = fm.enumerator(at: root, includingPropertiesForKeys: [.isRegularFileKey, .fileSizeKey, .contentModificationDateKey], options: []) {
                for case let url as URL in en {
                    guard let vals = try? url.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey, .contentModificationDateKey]),
                          vals.isRegularFile == true else { continue }
                    if activePaths.contains(url.path) { continue }
                    candidates.append((url, Int64(vals.fileSize ?? 0), vals.contentModificationDate ?? Date.distantPast))
                }
            }
        }
        candidates.sort { $0.date < $1.date }
        var freed: Int64 = 0
        for c in candidates {
            if freed >= bytesToFree { break }
            if (try? fm.removeItem(at: c.url)) != nil {
                freed += c.size
            }
        }
    }

    private static func dirSize(_ url: URL) -> Int64 {
        let fm = FileManager.default
        var sum: Int64 = 0
        if let en = fm.enumerator(at: url, includingPropertiesForKeys: [.isRegularFileKey, .fileSizeKey], options: []) {
            for case let fileURL as URL in en {
                if let vals = try? fileURL.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey]),
                   vals.isRegularFile == true {
                    sum += Int64(vals.fileSize ?? 0)
                }
            }
        }
        return sum
    }
}
