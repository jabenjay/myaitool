import SwiftUI
import ActivityKit
import UIKit

struct NotificationSettingsView: View {
    @ObservedObject var prefs: AppPreferences
    @ObservedObject private var notifPrefs = IosNotificationPreferences.shared

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text("实时活动与灵动岛")
                    .font(.system(size: 12.5, weight: .semibold))
                    .foregroundColor(.accentColor)
                    .padding(.horizontal, 4)

                VStack(alignment: .leading, spacing: 10) {
                    Toggle(isOn: $notifPrefs.liveActivityEnabled) {
                        HStack(spacing: 12) {
                            Image(systemName: "bolt.circle.fill")
                                .foregroundColor(.accentColor)
                                .font(.system(size: 20))
                            VStack(alignment: .leading, spacing: 2) {
                                Text("灵动岛与锁屏实时活动")
                                    .font(.system(size: 15, weight: .medium))
                                    .lineLimit(1)
                                Text("在灵动岛和锁屏界面实时展示 PushGit 构建进度与状态")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                            }
                        }
                    }

                    let systemAllowed = ActivityAuthorizationInfo().areActivitiesEnabled
                    Text(systemAllowed ? "系统实时活动权限：已允许" : "系统实时活动权限：未开启（请在系统设置中允许“实时活动”）")
                        .font(.system(size: 12))
                        .foregroundColor(systemAllowed ? .accentColor : .secondary)

                    Button {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    } label: {
                        HStack {
                            Image(systemName: "arrow.up.right.square")
                            Text("前往系统通知 / 实时活动设置")
                                .lineLimit(1)
                        }
                        .font(.system(size: 13.5, weight: .medium))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                    }
                    .buttonStyle(.bordered)
                }
                .padding(16)
                .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 20)

                Text("应用消息通知")
                    .font(.system(size: 12.5, weight: .semibold))
                    .foregroundColor(.accentColor)
                    .padding(.horizontal, 4)
                    .padding(.top, 4)

                VStack(spacing: 12) {
                    Toggle(isOn: $notifPrefs.buildMonitorEnabled) {
                        HStack(spacing: 12) {
                            Image(systemName: "antenna.radiowaves.left.and.right")
                                .foregroundColor(.accentColor)
                                .font(.system(size: 19))
                            VStack(alignment: .leading, spacing: 2) {
                                Text("PushGit 后台轮询监听")
                                    .font(.system(size: 15, weight: .medium))
                                    .lineLimit(1)
                                Text("触发工作流后自动轮询构建状态并同步更新实时活动")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                            }
                        }
                    }
                    .padding(16)
                    .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 20)

                    Toggle(isOn: $notifPrefs.buildStatusAlertsEnabled) {
                        HStack(spacing: 12) {
                            Image(systemName: "bell.badge.fill")
                                .foregroundColor(.accentColor)
                                .font(.system(size: 19))
                            VStack(alignment: .leading, spacing: 2) {
                                Text("PushGit 构建结果通知")
                                    .font(.system(size: 15, weight: .medium))
                                    .lineLimit(1)
                                Text("工作流开始、构建成功、失败或取消时发送本地推送提醒")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                            }
                        }
                    }
                    .padding(16)
                    .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 20)
                }
            }
            .padding(16)
        }
        .joolsPageBackground(prefs)
        .navigationTitle("消息通知")
        .navigationBarTitleDisplayMode(.inline)
    }
}
