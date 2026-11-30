import ActivityKit
import Foundation

struct JoolsBuildActivityAttributes: ActivityAttributes {
    public struct ContentState: Codable, Hashable {
        var statusText: String
        var shortBadge: String
        var runNumber: Int
        var workflowName: String
        var branch: String
        var isCompleted: Bool
        var isSuccess: Bool
        var updatedAt: Date
    }

    var repo: String
}
