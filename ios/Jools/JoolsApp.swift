extension Notification.Name {
    static let joolsOpenPushGit = Notification.Name("JoolsOpenPushGit")
    static let joolsOpenTool = Notification.Name("JoolsOpenTool")
}

import SwiftUI
import UIKit
import UserNotifications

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
    }

    func windowScene(
        _ windowScene: UIWindowScene,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        completionHandler(QuickActionManager.shared.handleShortcutItem(shortcutItem))
    }
}

final class JoolsAppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        QuickActionManager.shared.syncShortcutItems(toolOrder: AppPreferences.shared.toolOrder)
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
        if let route = response.notification.request.content.userInfo["route"] as? String,
           route == "pushgit" {
            DispatchQueue.main.async {
                NotificationCenter.default.post(name: .joolsOpenPushGit, object: nil)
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
