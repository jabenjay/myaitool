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

        let inboxDir = fm.temporaryDirectory
            .appendingPathComponent("JoolsInbox", isDirectory: true)
            .appendingPathComponent(UUID().uuidString, isDirectory: true)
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
        pendingFile = nil
    }

    func consumeFile(for tool: JoolsToolId) -> URL? {
        routedFiles.removeValue(forKey: tool)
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
    var mask: UIInterfaceOrientationMask = .allButUpsideDown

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
