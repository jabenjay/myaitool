import Foundation
import Combine

final class IosNotificationPreferences: ObservableObject {
    static let shared = IosNotificationPreferences()

    private let defaults = UserDefaults.standard
    private let keyLiveActivity = "jools_notif_live_activity"
    private let keyBuildMonitor = "jools_notif_build_monitor"
    private let keyBuildAlerts = "jools_notif_build_alerts"

    @Published var liveActivityEnabled: Bool {
        didSet { defaults.set(liveActivityEnabled, forKey: keyLiveActivity) }
    }
    @Published var buildMonitorEnabled: Bool {
        didSet { defaults.set(buildMonitorEnabled, forKey: keyBuildMonitor) }
    }
    @Published var buildStatusAlertsEnabled: Bool {
        didSet { defaults.set(buildStatusAlertsEnabled, forKey: keyBuildAlerts) }
    }

    private init() {
        if defaults.object(forKey: keyLiveActivity) == nil {
            defaults.set(true, forKey: keyLiveActivity)
        }
        if defaults.object(forKey: keyBuildMonitor) == nil {
            defaults.set(true, forKey: keyBuildMonitor)
        }
        if defaults.object(forKey: keyBuildAlerts) == nil {
            defaults.set(true, forKey: keyBuildAlerts)
        }
        self.liveActivityEnabled = defaults.bool(forKey: keyLiveActivity)
        self.buildMonitorEnabled = defaults.bool(forKey: keyBuildMonitor)
        self.buildStatusAlertsEnabled = defaults.bool(forKey: keyBuildAlerts)
    }
}
