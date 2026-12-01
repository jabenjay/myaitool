import ActivityKit
import SwiftUI
import WidgetKit

@main
struct JoolsWidgetsBundle: WidgetBundle {
    var body: some Widget {
        JoolsBuildLiveActivityWidget()
    }
}

struct JoolsBuildLiveActivityWidget: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: JoolsBuildActivityAttributes.self) { context in
            // 锁屏 / 横幅卡片
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("PushGit \(context.state.shortBadge)")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(.white)
                        .lineLimit(1)

                    Text(workflowLine(for: context.state))
                        .font(.system(size: 12.5, weight: .medium))
                        .foregroundColor(.white.opacity(0.88))
                        .lineLimit(3)
                        .fixedSize(horizontal: false, vertical: true)

                    HStack(spacing: 4) {
                        Text("\(context.state.shortBadge) · \(formatTime(context.state.updatedAt)) · 已构建")
                            .font(.system(size: 12))
                            .foregroundColor(.white.opacity(0.72))
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                        if context.state.isCompleted {
                            Text("\(max(0, Int(context.state.updatedAt.timeIntervalSince(context.state.startedAt))))秒")
                                .font(.system(size: 12, weight: .medium).monospacedDigit())
                                .foregroundColor(.white.opacity(0.72))
                        } else {
                            Text(context.state.startedAt, style: .timer)
                                .font(.system(size: 12, weight: .medium).monospacedDigit())
                                .foregroundColor(.white.opacity(0.88))
                                .frame(minWidth: 36, alignment: .leading)
                        }
                    }

                    buildProgressBar(for: context.state)
                        .padding(.top, 2)
                }

                Spacer(minLength: 8)

                Image(systemName: "briefcase.fill")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundColor(.white.opacity(0.9))
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
            .activityBackgroundTint(Color.black.opacity(0.86))
            .activitySystemActionForegroundColor(.white)
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    HStack(spacing: 6) {
                        Image(systemName: statusIcon(for: context.state))
                            .foregroundColor(statusColor(for: context.state))
                        Text("PushGit \(context.state.shortBadge)")
                            .font(.system(size: 14, weight: .bold))
                            .lineLimit(1)
                    }
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Text(context.state.shortBadge)
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(statusColor(for: context.state))
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(workflowLine(for: context.state))
                            .font(.system(size: 12.5, weight: .semibold))
                            .lineLimit(3)
                            .fixedSize(horizontal: false, vertical: true)
                        HStack(spacing: 4) {
                            Text("\(context.state.shortBadge) · \(formatTime(context.state.updatedAt)) · 已构建")
                                .font(.system(size: 11.5))
                                .foregroundColor(.secondary)
                                .lineLimit(1)
                            if context.state.isCompleted {
                                Text("\(max(0, Int(context.state.updatedAt.timeIntervalSince(context.state.startedAt))))秒")
                                    .font(.system(size: 11.5, weight: .medium).monospacedDigit())
                                    .foregroundColor(.secondary)
                            } else {
                                Text(context.state.startedAt, style: .timer)
                                    .font(.system(size: 11.5, weight: .medium).monospacedDigit())
                                    .foregroundColor(.primary)
                                    .frame(minWidth: 34, alignment: .leading)
                            }
                        }

                        buildProgressBar(for: context.state)
                            .padding(.top, 2)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            } compactLeading: {
                Image(systemName: statusIcon(for: context.state))
                    .foregroundColor(statusColor(for: context.state))
            } compactTrailing: {
                if context.state.isCompleted {
                    Text(context.state.shortBadge)
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(statusColor(for: context.state))
                } else {
                    Text(context.state.startedAt, style: .timer)
                        .font(.system(size: 11, weight: .semibold).monospacedDigit())
                        .foregroundColor(statusColor(for: context.state))
                        .frame(maxWidth: 42)
                }
            } minimal: {
                Image(systemName: statusIcon(for: context.state))
                    .foregroundColor(statusColor(for: context.state))
            }
        }
    }

    @ViewBuilder
    private func buildProgressBar(for state: JoolsBuildActivityAttributes.ContentState) -> some View {
        if state.isCompleted {
            ProgressView(value: 1.0)
                .tint(statusColor(for: state))
        } else if state.updatedAt.timeIntervalSince(state.startedAt) >= 800 {
            ProgressView(value: 0.95)
                .tint(statusColor(for: state))
        } else {
            ProgressView(
                timerInterval: state.startedAt...state.startedAt.addingTimeInterval(842),
                countsDown: false
            ) {
                EmptyView()
            } currentValueLabel: {
                EmptyView()
            }
            .tint(statusColor(for: state))
        }
    }

    private func workflowLine(for state: JoolsBuildActivityAttributes.ContentState) -> String {
        let fullName = state.workflowName.trimmingCharacters(in: .whitespacesAndNewlines)
        let prefix = state.runNumber > 0 ? "#\(state.runNumber) · " : ""
        let branchSuffix = state.branch.isEmpty ? "" : "（\(state.branch)）"
        return "\(prefix)\(fullName)\(branchSuffix)"
    }

    private func formatTime(_ date: Date) -> String {
        let f = DateFormatter()
        f.dateFormat = "HH:mm:ss"
        return f.string(from: date)
    }

    private func statusIcon(for state: JoolsBuildActivityAttributes.ContentState) -> String {
        if state.isCompleted {
            return state.isSuccess ? "checkmark.circle.fill" : "xmark.circle.fill"
        }
        return "hammer.circle.fill"
    }

    private func statusColor(for state: JoolsBuildActivityAttributes.ContentState) -> Color {
        if state.isCompleted {
            return state.isSuccess ? .green : .red
        }
        return .cyan
    }
}
