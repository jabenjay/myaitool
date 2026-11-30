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
            // Lock screen / banner UI
            HStack(spacing: 12) {
                Image(systemName: statusIcon(for: context.state))
                    .font(.system(size: 22, weight: .semibold))
                    .foregroundColor(statusColor(for: context.state))

                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 6) {
                        Text(context.attributes.repo)
                            .font(.system(size: 13, weight: .bold))
                            .lineLimit(1)
                        if context.state.runNumber > 0 {
                            Text("#\(context.state.runNumber)")
                                .font(.system(size: 11.5, weight: .semibold))
                                .foregroundColor(.secondary)
                        }
                    }
                    Text(context.state.statusText)
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                }

                Spacer()

                Text(context.state.shortBadge)
                    .font(.system(size: 11.5, weight: .bold))
                    .padding(.horizontal, 9)
                    .padding(.vertical, 4)
                    .background(statusColor(for: context.state).opacity(0.18))
                    .foregroundColor(statusColor(for: context.state))
                    .clipShape(Capsule())
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
            .activityBackgroundTint(Color.black.opacity(0.82))
            .activitySystemActionForegroundColor(.white)
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    HStack(spacing: 6) {
                        Image(systemName: statusIcon(for: context.state))
                            .foregroundColor(statusColor(for: context.state))
                        Text(context.state.runNumber > 0 ? "#\(context.state.runNumber)" : "PushGit")
                            .font(.system(size: 13, weight: .bold))
                    }
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Text(context.state.shortBadge)
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(statusColor(for: context.state))
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("\(context.attributes.repo) · \(context.state.workflowName)")
                            .font(.system(size: 12, weight: .semibold))
                            .lineLimit(1)
                        Text(context.state.statusText)
                            .font(.system(size: 11.5))
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            } compactLeading: {
                Image(systemName: statusIcon(for: context.state))
                    .foregroundColor(statusColor(for: context.state))
            } compactTrailing: {
                Text(context.state.shortBadge)
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(statusColor(for: context.state))
            } minimal: {
                Image(systemName: statusIcon(for: context.state))
                    .foregroundColor(statusColor(for: context.state))
            }
        }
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
