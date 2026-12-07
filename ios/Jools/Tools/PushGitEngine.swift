import Compression
import Foundation
import CryptoKit

struct SavedGitToken: Identifiable, Codable, Equatable {
    var id: String = UUID().uuidString
    var username: String
    var token: String
}

struct PushFileEntry: Identifiable, Equatable {
    let id = UUID().uuidString
    let relativePath: String
    let data: Data
    var sizeBytes: Int { data.count }
}

struct GitDiffSummary: Equatable {
    let headSha: String
    let baseTreeSha: String
    let addedFiles: [PushFileEntry]
    let modifiedFiles: [PushFileEntry]
    let deletedPaths: [String]
    let unchangedCount: Int

    var uploadFiles: [PushFileEntry] { addedFiles + modifiedFiles }
}

struct WorkflowInfo: Identifiable, Equatable {
    let id: Int64
    let name: String
    let path: String
}

struct WorkflowInputField: Identifiable, Equatable {
    var id: String { key }
    let key: String
    let description: String
    let required: Bool
    let defaultValue: String
    let options: [String]
}

struct LatestReleaseStatus: Equatable {
    let tagName: String
    let versionName: String
    let hasApk: Bool
    let hasIpa: Bool
    var isPartial: Bool { hasApk != hasIpa }
    var defaultBuildAndroid: Bool { isPartial ? !hasApk : true }
    var defaultBuildIos: Bool { isPartial ? !hasIpa : true }
}

struct WorkflowArtifactInfo: Identifiable, Hashable {
    let id: Int64
    let name: String
    let sizeBytes: Int64
    let archiveDownloadURL: String
    let expired: Bool
}

private final class RedirectStopperDelegate: NSObject, URLSessionTaskDelegate {
    var capturedURL: String?
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse, newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        capturedURL = request.url?.absoluteString ?? response.value(forHTTPHeaderField: "Location")
        completionHandler(nil)
    }
}

struct WorkflowRunInfo: Identifiable, Equatable {
    let id: Int64
    let runNumber: Int
    let name: String
    let status: String
    let conclusion: String
    let branch: String
    let createdAt: String
    let htmlUrl: String
    var runStartedAt: String = ""
    var updatedAt: String = ""
    var repoFullName: String = ""
}

struct RepoContentItem: Identifiable, Equatable {
    var id: String { path }
    let name: String
    let path: String
    let type: String
    let sha: String
    let size: Int64
}

@MainActor
final class PushGitEngine: ObservableObject {
    private let defaults = UserDefaults.standard
    private let keyPat = "pushgit_pat"
    private let keyRepo = "pushgit_repo"
    private let keyBranch = "pushgit_branch"
    private let keyMsg = "pushgit_msg"
    private let keyTokens = "pushgit_saved_tokens"

    func loadSavedToken() -> String { defaults.string(forKey: keyPat) ?? "" }
    func loadSavedRepo() -> String { defaults.string(forKey: keyRepo) ?? "jabenjay/myaitool" }
    func loadSavedBranch() -> String { defaults.string(forKey: keyBranch) ?? "main" }
    func loadSavedMessage() -> String { defaults.string(forKey: keyMsg) ?? "Sync project files via PushGit" }

    func saveConfig(pat: String, repo: String, branch: String, message: String) {
        defaults.set(pat.trimmingCharacters(in: .whitespacesAndNewlines), forKey: keyPat)
        defaults.set(repo.trimmingCharacters(in: .whitespacesAndNewlines), forKey: keyRepo)
        defaults.set(branch.trimmingCharacters(in: .whitespacesAndNewlines), forKey: keyBranch)
        defaults.set(message.trimmingCharacters(in: .whitespacesAndNewlines), forKey: keyMsg)
    }

    func getSavedTokens() -> [SavedGitToken] {
        guard let d = defaults.data(forKey: keyTokens),
              let list = try? JSONDecoder().decode([SavedGitToken].self, from: d) else { return [] }
        return list
    }

    func saveTokenEntry(username: String, token: String) -> [SavedGitToken] {
        let clean = token.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return getSavedTokens() }
        var list = getSavedTokens().filter { $0.token != clean }
        list.insert(SavedGitToken(username: username.isEmpty ? "GitHub User" : username, token: clean), at: 0)
        if let d = try? JSONEncoder().encode(list) { defaults.set(d, forKey: keyTokens) }
        return list
    }

    func deleteTokenEntry(id: String) -> [SavedGitToken] {
        let list = getSavedTokens().filter { $0.id != id }
        if let d = try? JSONEncoder().encode(list) { defaults.set(d, forKey: keyTokens) }
        return list
    }

    func verifyToken(_ pat: String) async throws -> String {
        let data = try await apiRequest(method: "GET", urlStr: "https://api.github.com/user", pat: pat, body: nil)
        let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        guard let login = obj?["login"] as? String, !login.isEmpty else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "无法获取用户名"])
        }
        return login
    }

    func listRepos(_ pat: String) async throws -> [String] {
        let data = try await apiRequest(method: "GET", urlStr: "https://api.github.com/user/repos?affiliation=owner,collaborator,organization_member&per_page=100&sort=updated", pat: pat, body: nil)
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.compactMap { $0["full_name"] as? String }
    }

    func createRepo(
        _ pat: String,
        name: String,
        description: String,
        isPrivate: Bool,
        autoInit: Bool = true
    ) async throws -> (fullName: String, defaultBranch: String) {
        let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanName.isEmpty else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "请输入仓库名称"])
        }
        var payload: [String: Any] = [
            "name": cleanName,
            "private": isPrivate,
            "auto_init": autoInit
        ]
        let cleanDesc = description.trimmingCharacters(in: .whitespacesAndNewlines)
        if !cleanDesc.isEmpty {
            payload["description"] = cleanDesc
        }
        let data = try await apiRequest(method: "POST", urlStr: "https://api.github.com/user/repos", pat: pat, body: payload)
        let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        guard let fullName = obj?["full_name"] as? String, !fullName.isEmpty else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "创建仓库失败：未返回仓库名称"])
        }
        let defaultBranch = ((obj?["default_branch"] as? String) ?? "").isEmpty ? "main" : (obj?["default_branch"] as? String ?? "main")
        return (fullName, defaultBranch)
    }

    func listBranches(_ pat: String, repo: String) async throws -> [String] {
        let data = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/branches?per_page=100", pat: pat, body: nil)
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.compactMap { $0["name"] as? String }
    }

    func inspectChanges(pat: String, repo: String, branch: String, files: [PushFileEntry]) async throws -> GitDiffSummary {
        let refData = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/git/ref/heads/\(branch)", pat: pat, body: nil)
        let refObj = try JSONSerialization.jsonObject(with: refData) as? [String: Any]
        let headSha = ((refObj?["object"] as? [String: Any])?["sha"] as? String) ?? ""

        let commitData = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/git/commits/\(headSha)", pat: pat, body: nil)
        let commitObj = try JSONSerialization.jsonObject(with: commitData) as? [String: Any]
        let baseTreeSha = ((commitObj?["tree"] as? [String: Any])?["sha"] as? String) ?? ""

        let treeData = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/git/trees/\(baseTreeSha)?recursive=1", pat: pat, body: nil)
        let treeObj = try JSONSerialization.jsonObject(with: treeData) as? [String: Any]
        let treeArr = (treeObj?["tree"] as? [[String: Any]]) ?? []

        var remoteMap: [String: String] = [:]
        for item in treeArr {
            if (item["type"] as? String) == "blob",
               let path = item["path"] as? String,
               let sha = item["sha"] as? String {
                remoteMap[path] = sha
            }
        }

        var added: [PushFileEntry] = []
        var modified: [PushFileEntry] = []
        var unchanged = 0
        var localPaths = Set<String>()

        for entry in files {
            localPaths.insert(entry.relativePath)
            let localSha = computeGitBlobSha1(entry.data)
            if let rSha = remoteMap[entry.relativePath] {
                if rSha == localSha { unchanged += 1 } else { modified.append(entry) }
            } else {
                added.append(entry)
            }
        }
        let deleted = remoteMap.keys.filter { !localPaths.contains($0) }.sorted()

        return GitDiffSummary(
            headSha: headSha,
            baseTreeSha: baseTreeSha,
            addedFiles: added,
            modifiedFiles: modified,
            deletedPaths: deleted,
            unchangedCount: unchanged
        )
    }

    func pushDiff(
        pat: String,
        repo: String,
        branch: String,
        message: String,
        diff: GitDiffSummary,
        syncDeletions: Bool,
        overrideFiles: [PushFileEntry]?,
        onProgress: (Int, Int, String) -> Void
    ) async throws -> String {
        let toUpload = overrideFiles ?? diff.uploadFiles
        var treeEntries: [[String: Any]] = []
        let total = toUpload.count

        for (idx, file) in toUpload.enumerated() {
            onProgress(idx + 1, max(total, 1), file.relativePath)
            let blobBody: [String: Any] = [
                "content": file.data.base64EncodedString(),
                "encoding": "base64"
            ]
            let blobResp = try await apiRequest(method: "POST", urlStr: "https://api.github.com/repos/\(repo)/git/blobs", pat: pat, body: blobBody)
            let blobObj = try JSONSerialization.jsonObject(with: blobResp) as? [String: Any]
            let blobSha = (blobObj?["sha"] as? String) ?? ""
            treeEntries.append([
                "path": file.relativePath,
                "mode": "100644",
                "type": "blob",
                "sha": blobSha
            ])
        }

        if syncDeletions {
            for delPath in diff.deletedPaths {
                treeEntries.append([
                    "path": delPath,
                    "mode": "100644",
                    "type": "blob",
                    "sha": NSNull()
                ])
            }
        }

        let treeBody: [String: Any] = [
            "base_tree": diff.baseTreeSha,
            "tree": treeEntries
        ]
        let newTreeResp = try await apiRequest(method: "POST", urlStr: "https://api.github.com/repos/\(repo)/git/trees", pat: pat, body: treeBody)
        let newTreeSha = ((try JSONSerialization.jsonObject(with: newTreeResp) as? [String: Any])?["sha"] as? String) ?? ""

        let commitBody: [String: Any] = [
            "message": message.isEmpty ? "Sync project files via PushGit" : message,
            "tree": newTreeSha,
            "parents": [diff.headSha]
        ]
        let newCommitResp = try await apiRequest(method: "POST", urlStr: "https://api.github.com/repos/\(repo)/git/commits", pat: pat, body: commitBody)
        let newCommitSha = ((try JSONSerialization.jsonObject(with: newCommitResp) as? [String: Any])?["sha"] as? String) ?? ""

        let refBody: [String: Any] = ["sha": newCommitSha, "force": false]
        _ = try await apiRequest(method: "PATCH", urlStr: "https://api.github.com/repos/\(repo)/git/refs/heads/\(branch)", pat: pat, body: refBody)
        return newCommitSha
    }

    func listWorkflows(_ pat: String, repo: String) async throws -> [WorkflowInfo] {
        let data = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/actions/workflows", pat: pat, body: nil)
        let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let arr = (obj?["workflows"] as? [[String: Any]]) ?? []
        return arr.compactMap { w in
            guard let id = w["id"] as? Int64,
                  let name = w["name"] as? String,
                  let path = w["path"] as? String else { return nil }
            return WorkflowInfo(id: id, name: name, path: path)
        }
    }

    func fetchWorkflowInputs(_ pat: String, repo: String, workflowPath: String, branch: String) async throws -> [WorkflowInputField] {
        let data = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/contents/\(workflowPath)?ref=\(branch)", pat: pat, body: nil)
        let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let b64 = (obj?["content"] as? String ?? "").replacingOccurrences(of: "\n", with: "")
        guard let raw = Data(base64Encoded: b64), let yaml = String(data: raw, encoding: .utf8) else { return [] }
        return parseWorkflowDispatchInputs(yaml)
    }

    func dispatchWorkflow(_ pat: String, repo: String, workflowId: Int64, branch: String, inputs: [String: String]) async throws {
        let body: [String: Any] = [
            "ref": branch.isEmpty ? "main" : branch,
            "inputs": inputs
        ]
        _ = try await apiRequest(method: "POST", urlStr: "https://api.github.com/repos/\(repo)/actions/workflows/\(workflowId)/dispatches", pat: pat, body: body)
    }

    func listWorkflowRuns(_ pat: String, repo: String, page: Int = 1, perPage: Int = 15) async throws -> [WorkflowRunInfo] {
        let data = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/actions/runs?per_page=\(perPage)&page=\(page)", pat: pat, body: nil)
        let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let arr = (obj?["workflow_runs"] as? [[String: Any]]) ?? []
        return arr.compactMap { r in
            guard let id = r["id"] as? Int64 else { return nil }
            return WorkflowRunInfo(
                id: id,
                runNumber: (r["run_number"] as? Int) ?? 0,
                name: (r["name"] as? String) ?? "",
                status: (r["status"] as? String) ?? "",
                conclusion: (r["conclusion"] as? String) ?? "",
                branch: (r["head_branch"] as? String) ?? "",
                createdAt: (r["created_at"] as? String) ?? "",
                htmlUrl: (r["html_url"] as? String) ?? "",
                runStartedAt: (r["run_started_at"] as? String) ?? "",
                updatedAt: (r["updated_at"] as? String) ?? "",
                repoFullName: repo
            )
        }
    }

    func listAllReposWorkflowRuns(_ pat: String, repos: [String], page: Int = 1, perRepo: Int = 8) async -> [WorkflowRunInfo] {
        var seen = Set<String>()
        let targets = repos.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty && seen.insert($0).inserted }
        guard !targets.isEmpty else { return [] }
        var merged: [WorkflowRunInfo] = []
        await withTaskGroup(of: [WorkflowRunInfo].self) { group in
            for r in targets {
                group.addTask {
                    (try? await self.listWorkflowRuns(pat, repo: r, page: page, perPage: perRepo)) ?? []
                }
            }
            for await list in group {
                merged.append(contentsOf: list)
            }
        }
        var seenIds = Set<Int64>()
        let unique = merged.filter { seenIds.insert($0.id).inserted }
        return unique.sorted { a, b in
            let aAct = a.status != "completed"
            let bAct = b.status != "completed"
            if aAct != bAct { return aAct }
            return a.createdAt > b.createdAt
        }
    }

    func getWorkflowRun(_ pat: String, repo: String, runId: Int64) async throws -> WorkflowRunInfo {
        let data = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/actions/runs/\(runId)", pat: pat, body: nil)
        guard let r = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              let id = r["id"] as? Int64 else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "解析构建状态失败"])
        }
        return WorkflowRunInfo(
            id: id,
            runNumber: (r["run_number"] as? Int) ?? 0,
            name: (r["name"] as? String) ?? "",
            status: (r["status"] as? String) ?? "",
            conclusion: (r["conclusion"] as? String) ?? "",
            branch: (r["head_branch"] as? String) ?? "",
            createdAt: (r["created_at"] as? String) ?? "",
            htmlUrl: (r["html_url"] as? String) ?? "",
            runStartedAt: (r["run_started_at"] as? String) ?? "",
            updatedAt: (r["updated_at"] as? String) ?? "",
            repoFullName: repo
        )
    }

    func listRunArtifacts(_ pat: String, repo: String, runId: Int64) async throws -> [WorkflowArtifactInfo] {
        let data = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/actions/runs/\(runId)/artifacts?per_page=50", pat: pat, body: nil)
        let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let arr = (obj?["artifacts"] as? [[String: Any]]) ?? []
        return arr.compactMap { a in
            guard let id = a["id"] as? Int64 else { return nil }
            let expired = (a["expired"] as? Bool) ?? false
            let url = (a["archive_download_url"] as? String) ?? ""
            guard !expired, !url.isEmpty else { return nil }
            let name = ((a["name"] as? String) ?? "").isEmpty ? "artifact_\(id)" : ((a["name"] as? String) ?? "")
            let size = (a["size_in_bytes"] as? Int64) ?? Int64((a["size_in_bytes"] as? Int) ?? 0)
            return WorkflowArtifactInfo(id: id, name: name, sizeBytes: size, archiveDownloadURL: url, expired: expired)
        }
    }

    func resolveArtifactDownloadURL(_ pat: String, archiveDownloadURL: String) async throws -> String {
        guard let url = URL(string: archiveDownloadURL) else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "无效的产物链接"])
        }
        var req = URLRequest(url: url, timeoutInterval: 20)
        req.setValue("Bearer \(pat.trimmingCharacters(in: .whitespacesAndNewlines))", forHTTPHeaderField: "Authorization")
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("Jools-PushGit/1.0", forHTTPHeaderField: "User-Agent")
        let delegate = RedirectStopperDelegate()
        let session = URLSession(configuration: .ephemeral, delegate: delegate, delegateQueue: nil)
        defer { session.invalidateAndCancel() }
        let (_, resp) = try await session.data(for: req)
        if let loc = delegate.capturedURL, !loc.isEmpty {
            return loc
        }
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        throw NSError(domain: "PushGit", code: code, userInfo: [NSLocalizedDescriptionKey: "获取产物直链失败 (HTTP \(code))"])
    }

    func downloadRunLogsZip(_ pat: String, repo: String, runId: Int64) async throws -> Data {
        guard let url = URL(string: "https://api.github.com/repos/\(repo)/actions/runs/\(runId)/logs") else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "无效的日志地址"])
        }
        var req = URLRequest(url: url, timeoutInterval: 120)
        req.setValue("Bearer \(pat.trimmingCharacters(in: .whitespacesAndNewlines))", forHTTPHeaderField: "Authorization")
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("Jools-PushGit/1.0", forHTTPHeaderField: "User-Agent")
        let cfg = URLSessionConfiguration.ephemeral
        cfg.timeoutIntervalForRequest = 25
        cfg.timeoutIntervalForResource = 45
        let session = URLSession(configuration: cfg)
        defer { session.finishTasksAndInvalidate() }
        let (data, resp) = try await session.data(for: req)
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        if code == 404 || code == 410 {
            throw NSError(domain: "PushGit", code: code, userInfo: [NSLocalizedDescriptionKey: "日志暂未生成或已过期"])
        }
        guard (200...299).contains(code) else {
            throw NSError(domain: "PushGit", code: code, userInfo: [NSLocalizedDescriptionKey: "获取日志失败 (HTTP \(code))"])
        }
        return data
    }

    func cancelWorkflowRun(_ pat: String, repo: String, runId: Int64) async throws {
        _ = try await apiRequest(method: "POST", urlStr: "https://api.github.com/repos/\(repo)/actions/runs/\(runId)/cancel", pat: pat, body: [:])
    }

    private func fetchSingleJobLog(_ pat: String, repo: String, jobId: Int64) async -> (text: String?, error: String?) {
        guard let url = URL(string: "https://api.github.com/repos/\(repo)/actions/jobs/\(jobId)/logs") else {
            return (nil, "无效的日志地址")
        }
        var req = URLRequest(url: url, timeoutInterval: 120)
        req.setValue("Bearer \(pat.trimmingCharacters(in: .whitespacesAndNewlines))", forHTTPHeaderField: "Authorization")
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("Jools-PushGit/1.0", forHTTPHeaderField: "User-Agent")
        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
            if (200...299).contains(code) {
                return (String(decoding: data, as: UTF8.self), nil)
            } else if code == 404 || code == 410 {
                return (nil, nil)
            } else {
                return (nil, "HTTP \(code)")
            }
        } catch {
            return (nil, error.localizedDescription)
        }
    }

    func fetchRunLog(_ pat: String, repo: String, runId: Int64) async throws -> String {
        var allJobs: [[String: Any]] = []
        var page = 1
        while true {
            let jobsData = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/actions/runs/\(runId)/jobs?per_page=100&page=\(page)", pat: pat, body: nil)
            let jobsObj = try JSONSerialization.jsonObject(with: jobsData) as? [String: Any]
            let jobs = (jobsObj?["jobs"] as? [[String: Any]]) ?? []
            allJobs.append(contentsOf: jobs)
            if jobs.count < 100 { break }
            page += 1
        }
        guard !allJobs.isEmpty else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "未找到任务日志"])
        }

        let totalJobs = allJobs.count
        var orderedSections = Array(repeating: "", count: totalJobs)
        await withTaskGroup(of: (Int, String).self) { group in
            for (idx, job) in allJobs.enumerated() {
                let jobId = (job["id"] as? Int64) ?? Int64((job["id"] as? Int) ?? 0)
                let jobName = (job["name"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
                let displayName = (jobName?.isEmpty == false) ? jobName! : "Job \(idx + 1)"
                let conclusion = (job["conclusion"] as? String) ?? ""
                let status = (job["status"] as? String) ?? ""
                let stateLabel = !conclusion.isEmpty ? conclusion : (!status.isEmpty ? status : "unknown")
                let header = "==================== [\(idx + 1)/\(totalJobs)] \(displayName) (\(stateLabel)) ===================="
                group.addTask {
                    guard jobId > 0 else {
                        return (idx, "\(header)\n(无效的任务 ID)")
                    }
                    let res = await self.fetchSingleJobLog(pat, repo: repo, jobId: jobId)
                    if let err = res.error {
                        return (idx, "\(header)\n(拉取该任务日志失败: \(err))")
                    }
                    let trimmed = res.text?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                    if trimmed.isEmpty {
                        return (idx, "\(header)\n(暂无日志，状态: \(stateLabel))")
                    }
                    return (idx, "\(header)\n\(res.text!)")
                }
            }
            for await (idx, section) in group {
                orderedSections[idx] = section
            }
        }
        return orderedSections.joined(separator: "\n\n")
    }

    private func normalizeVersionName(_ tag: String) -> String? {
        let clean = tag.trimmingCharacters(in: CharacterSet(charactersIn: "vV"))
            .split(separator: "-", maxSplits: 1)
            .first
            .map(String.init) ?? ""
        var parts = clean.split(separator: ".").compactMap { Int($0) }
        guard !parts.isEmpty else { return nil }
        while parts.count < 3 { parts.append(0) }
        return parts.map(String.init).joined(separator: ".")
    }

    private func incrementPatchVersion(_ versionName: String) -> String {
        var parts = versionName.split(separator: ".").compactMap { Int($0) }
        guard !parts.isEmpty else { return versionName }
        while parts.count < 3 { parts.append(0) }
        parts[parts.count - 1] += 1
        return parts.map(String.init).joined(separator: ".")
    }

    func fetchLatestReleaseStatus(_ pat: String, repo: String) async -> LatestReleaseStatus? {
        if let d = try? await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/releases/latest", pat: pat, body: nil),
           let obj = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
           let tag = obj["tag_name"] as? String,
           let ver = normalizeVersionName(tag) {
            let assets = (obj["assets"] as? [[String: Any]]) ?? []
            var hasApk = false
            var hasIpa = false
            for asset in assets {
                let name = (asset["name"] as? String ?? "").lowercased()
                if name.hasSuffix(".apk") { hasApk = true }
                if name.hasSuffix(".ipa") { hasIpa = true }
            }
            return LatestReleaseStatus(tagName: tag, versionName: ver, hasApk: hasApk, hasIpa: hasIpa)
        }
        if let d = try? await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/tags?per_page=1", pat: pat, body: nil),
           let arr = try? JSONSerialization.jsonObject(with: d) as? [[String: Any]],
           let tag = arr.first?["name"] as? String,
           let ver = normalizeVersionName(tag) {
            return LatestReleaseStatus(tagName: tag, versionName: ver, hasApk: false, hasIpa: false)
        }
        return nil
    }

    func fetchNextReleaseVersion(_ pat: String, repo: String) async -> String? {
        guard let status = await fetchLatestReleaseStatus(pat, repo: repo) else { return nil }
        return status.isPartial ? status.versionName : incrementPatchVersion(status.versionName)
    }

    func fetchChangelog(_ pat: String, repo: String, branch: String, file: String = "CHANGELOG_IOS.md") async -> String? {
        guard let d = try? await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/contents/\(file)?ref=\(branch)", pat: pat, body: nil),
              let obj = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
              let b64 = (obj["content"] as? String)?.replacingOccurrences(of: "\n", with: ""),
              let raw = Data(base64Encoded: b64) else { return nil }
        guard let text = String(data: raw, encoding: .utf8) else { return nil }
        let cleaned = text.components(separatedBy: .newlines)
            .drop(while: { let t = $0.trimmingCharacters(in: .whitespaces); return t.isEmpty || t.hasPrefix("# ") })
            .joined(separator: "\n")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return cleaned.isEmpty ? nil : cleaned
    }

    func listRepoContents(_ pat: String, repo: String, branch: String, path: String) async throws -> [RepoContentItem] {
        let encodedPath = path.split(separator: "/").map { String($0).addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? String($0) }.joined(separator: "/")
        let urlStr = encodedPath.isEmpty
            ? "https://api.github.com/repos/\(repo)/contents?ref=\(branch)"
            : "https://api.github.com/repos/\(repo)/contents/\(encodedPath)?ref=\(branch)"
        let data = try await apiRequest(method: "GET", urlStr: urlStr, pat: pat, body: nil)
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.compactMap { o in
            guard let name = o["name"] as? String,
                  let p = o["path"] as? String,
                  let type = o["type"] as? String,
                  let sha = o["sha"] as? String else { return nil }
            let size = (o["size"] as? NSNumber)?.int64Value ?? 0
            return RepoContentItem(name: name, path: p, type: type, sha: sha, size: size)
        }.sorted { ($0.type == "dir" ? 0 : 1, $0.name.lowercased()) < ($1.type == "dir" ? 0 : 1, $1.name.lowercased()) }
    }

    func fetchDirectoryLastModifiedMap(_ pat: String, repo: String, branch: String, paths: [String]) async -> [String: String] {
        let isoParser = DateFormatter()
        isoParser.dateFormat = "yyyy-MM-dd'T'HH:mm:ss'Z'"
        isoParser.timeZone = TimeZone(abbreviation: "UTC")
        let localFmt = DateFormatter()
        localFmt.dateFormat = "MM-dd HH:mm"
        localFmt.timeZone = TimeZone.current

        var out: [String: String] = [:]
        await withTaskGroup(of: (String, String?).self) { group in
            for p in paths.prefix(30) {
                group.addTask {
                    let q = p.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? p
                    guard let d = try? await self.apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/commits?sha=\(branch)&path=\(q)&per_page=1", pat: pat, body: nil),
                          let arr = try? JSONSerialization.jsonObject(with: d) as? [[String: Any]],
                          let iso = ((arr.first?["commit"] as? [String: Any])?["committer"] as? [String: Any])?["date"] as? String,
                          let date = isoParser.date(from: iso) else { return (p, nil) }
                    return (p, localFmt.string(from: date))
                }
            }
            for await (k, v) in group {
                if let v { out[k] = v }
            }
        }
        return out
    }

    func buildRawFileUrl(_ repo: String, branch: String, path: String) -> String {
        let cleanBranch = (branch.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "main" : branch.trimmingCharacters(in: .whitespacesAndNewlines))
            .addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? "main"
        let encodedPath = path.split(separator: "/").map { String($0).addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? String($0) }.joined(separator: "/")
        return "https://raw.githubusercontent.com/\(repo)/\(cleanBranch)/\(encodedPath)"
    }

    func fetchRepoFileText(_ pat: String, repo: String, branch: String, path: String) async throws -> (String, String) {
        let encodedPath = path.split(separator: "/").map { String($0).addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? String($0) }.joined(separator: "/")
        let data = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/contents/\(encodedPath)?ref=\(branch)", pat: pat, body: nil)
        let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let sha = (obj?["sha"] as? String) ?? ""
        var b64 = (obj?["content"] as? String ?? "").replacingOccurrences(of: "\n", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        if b64.isEmpty && !sha.isEmpty {
            let blobData = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/git/blobs/\(sha)", pat: pat, body: nil)
            let blobObj = try JSONSerialization.jsonObject(with: blobData) as? [String: Any]
            b64 = (blobObj?["content"] as? String ?? "").replacingOccurrences(of: "\n", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        }
        guard let raw = Data(base64Encoded: b64), let text = String(data: raw, encoding: .utf8) else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "无法解码文件内容"])
        }
        return (sha, text)
    }

    func uploadRepoFileBytes(_ pat: String, repo: String, branch: String, path: String, data: Data, knownSha: String? = nil, message: String = "") async throws {
        let encodedPath = path.split(separator: "/").map { String($0).addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? String($0) }.joined(separator: "/")
        let cleanBranch = branch.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "main" : branch
        var resolvedSha = knownSha
        if resolvedSha == nil || resolvedSha?.isEmpty == true {
            let refQ = cleanBranch.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? cleanBranch
            if let metaData = try? await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/contents/\(encodedPath)?ref=\(refQ)", pat: pat, body: nil),
               let obj = try? JSONSerialization.jsonObject(with: metaData) as? [String: Any],
               let sha = obj["sha"] as? String, !sha.isEmpty {
                resolvedSha = sha
            }
        }
        var body: [String: Any] = [
            "message": message.isEmpty ? "Upload \(path) via PushGit" : message,
            "content": data.base64EncodedString(),
            "branch": cleanBranch
        ]
        if let sha = resolvedSha, !sha.isEmpty { body["sha"] = sha }
        _ = try await apiRequest(method: "PUT", urlStr: "https://api.github.com/repos/\(repo)/contents/\(encodedPath)", pat: pat, body: body)
    }

    func downloadRepoDirectoryZip(_ pat: String, repo: String, branch: String, dirPath: String) async throws -> (fileName: String, data: Data) {
        let cleanBranch = branch.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "main" : branch
        let encodedBranch = cleanBranch.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? cleanBranch
        guard let url = URL(string: "https://api.github.com/repos/\(repo)/zipball/\(encodedBranch)") else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "无效的仓库地址"])
        }
        var req = URLRequest(url: url, timeoutInterval: 120)
        req.setValue("Bearer \(pat.trimmingCharacters(in: .whitespacesAndNewlines))", forHTTPHeaderField: "Authorization")
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("Jools-PushGit/1.0", forHTTPHeaderField: "User-Agent")

        let cfg = URLSessionConfiguration.ephemeral
        cfg.timeoutIntervalForRequest = 25
        cfg.timeoutIntervalForResource = 120
        let session = URLSession(configuration: cfg)
        defer { session.finishTasksAndInvalidate() }

        let (zipData, resp) = try await session.data(for: req)
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        guard (200...299).contains(code) else {
            throw NSError(domain: "PushGit", code: code, userInfo: [NSLocalizedDescriptionKey: "下载仓库压缩包失败 (HTTP \(code))"])
        }

        let bytes = [UInt8](zipData)
        guard bytes.count >= 22 else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "压缩包格式无效"])
        }

        var eocdOffset = -1
        let minOffset = max(0, bytes.count - 65557)
        for i in stride(from: bytes.count - 22, through: minOffset, by: -1) {
            if bytes[i] == 0x50 && bytes[i+1] == 0x4B && bytes[i+2] == 0x05 && bytes[i+3] == 0x06 {
                eocdOffset = i
                break
            }
        }
        guard eocdOffset >= 0 else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "解析压缩包目录失败"])
        }

        func u16(_ o: Int) -> UInt16 { UInt16(bytes[o]) | (UInt16(bytes[o+1]) << 8) }
        func u32(_ o: Int) -> UInt32 {
            UInt32(bytes[o]) | (UInt32(bytes[o+1]) << 8) | (UInt32(bytes[o+2]) << 16) | (UInt32(bytes[o+3]) << 24)
        }

        let cdOffset = Int(u32(eocdOffset + 16))
        let totalEntries = Int(u16(eocdOffset + 10))
        var cursor = cdOffset
        let cleanDir = dirPath.trimmingCharacters(in: CharacterSet(charactersIn: "/ "))
        let targetPrefix = cleanDir.isEmpty ? "" : "\(cleanDir)/"
        var packedEntries: [(name: String, data: Data)] = []

        for _ in 0..<totalEntries {
            guard cursor + 46 <= bytes.count,
                  bytes[cursor] == 0x50, bytes[cursor+1] == 0x4B, bytes[cursor+2] == 0x01, bytes[cursor+3] == 0x02 else { break }
            let method = u16(cursor + 10)
            let compSize = Int(u32(cursor + 20))
            let uncompSize = Int(u32(cursor + 24))
            let nameLen = Int(u16(cursor + 28))
            let extraLen = Int(u16(cursor + 30))
            let commentLen = Int(u16(cursor + 32))
            let localOff = Int(u32(cursor + 42))

            let nameStart = cursor + 46
            guard nameStart + nameLen <= bytes.count else { break }
            let name = String(data: Data(bytes[nameStart..<(nameStart + nameLen)]), encoding: .utf8) ?? ""
            cursor = nameStart + nameLen + extraLen + commentLen

            if name.isEmpty || name.hasSuffix("/") { continue }
            guard let slashIdx = name.firstIndex(of: "/") else { continue }
            let relFromRepo = String(name[name.index(after: slashIdx)...])
            if relFromRepo.isEmpty { continue }

            let relOut: String
            if targetPrefix.isEmpty {
                relOut = relFromRepo
            } else if relFromRepo.hasPrefix(targetPrefix) {
                relOut = String(relFromRepo.dropFirst(targetPrefix.count))
            } else {
                continue
            }
            if relOut.isEmpty { continue }

            guard localOff + 30 <= bytes.count,
                  bytes[localOff] == 0x50, bytes[localOff+1] == 0x4B, bytes[localOff+2] == 0x03, bytes[localOff+3] == 0x04 else { continue }
            let lNameLen = Int(u16(localOff + 26))
            let lExtraLen = Int(u16(localOff + 28))
            let dataStart = localOff + 30 + lNameLen + lExtraLen
            guard dataStart + compSize <= bytes.count else { continue }
            let compSlice = Data(bytes[dataStart..<(dataStart + compSize)])

            var outData: Data? = nil
            if method == 0 {
                outData = compSlice
            } else if method == 8 {
                if uncompSize == 0 {
                    outData = Data()
                } else {
                    let dstCap = max(uncompSize, compSize * 4, 65536)
                    var dst = [UInt8](repeating: 0, count: dstCap)
                    let decoded = compSlice.withUnsafeBytes { srcPtr -> Int in
                        guard let base = srcPtr.baseAddress?.assumingMemoryBound(to: UInt8.self) else { return 0 }
                        return compression_decode_buffer(&dst, dstCap, base, compSlice.count, nil, COMPRESSION_ZLIB)
                    }
                    if decoded > 0 { outData = Data(dst[0..<decoded]) }
                }
            }
            if let d = outData {
                packedEntries.append((name: relOut, data: d))
            }
        }

        guard !packedEntries.isEmpty else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "当前目录为空，无可打包文件"])
        }

        let tmpUrl = FileManager.default.temporaryDirectory.appendingPathComponent("pushgit_dir_\(UUID().uuidString).zip")
        defer { try? FileManager.default.removeItem(at: tmpUrl) }
        try SimpleZipArchive.createZip(entries: packedEntries, to: tmpUrl)
        let outZipData = try Data(contentsOf: tmpUrl)

        let rawBase = cleanDir.isEmpty ? (repo.split(separator: "/").last.map(String.init) ?? "repo") : (cleanDir.split(separator: "/").last.map(String.init) ?? "folder")
        let safeBase = rawBase.replacingOccurrences(of: "/", with: "_")
        let safeBranch = cleanBranch.replacingOccurrences(of: "/", with: "_")
        return ("\(safeBase)_\(safeBranch).zip", outZipData)
    }

    func renameRepoEntry(_ pat: String, repo: String, branch: String, oldPath: String, newPath: String, isDir: Bool) async throws {
        let cleanBranch = branch.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "main" : branch
        let cleanOld = oldPath.trimmingCharacters(in: CharacterSet(charactersIn: "/ "))
        let cleanNew = newPath.trimmingCharacters(in: CharacterSet(charactersIn: "/ "))
        guard !cleanOld.isEmpty, !cleanNew.isEmpty else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "名称不能为空"])
        }
        guard cleanOld != cleanNew else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "新名称与原名称相同"])
        }

        let encodedBranch = cleanBranch.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? cleanBranch
        let refData = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/git/ref/heads/\(encodedBranch)", pat: pat, body: nil)
        guard let refObj = try JSONSerialization.jsonObject(with: refData) as? [String: Any],
              let refObjInner = refObj["object"] as? [String: Any],
              let commitSha = refObjInner["sha"] as? String else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "读取分支引用失败"])
        }

        let commitData = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/git/commits/\(commitSha)", pat: pat, body: nil)
        guard let commitObj = try JSONSerialization.jsonObject(with: commitData) as? [String: Any],
              let treeObj = commitObj["tree"] as? [String: Any],
              let treeSha = treeObj["sha"] as? String else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "读取提交树失败"])
        }

        let treeData = try await apiRequest(method: "GET", urlStr: "https://api.github.com/repos/\(repo)/git/trees/\(treeSha)?recursive=1", pat: pat, body: nil)
        guard let treeJson = try JSONSerialization.jsonObject(with: treeData) as? [String: Any],
              let entries = treeJson["tree"] as? [[String: Any]] else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "读取仓库目录树失败"])
        }

        let oldPrefix = "\(cleanOld)/"
        let newPrefix = "\(cleanNew)/"
        for entry in entries {
            guard (entry["type"] as? String) == "blob",
                  let entryPath = entry["path"] as? String else { continue }
            if entryPath == cleanNew || entryPath.hasPrefix(newPrefix) {
                throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "目标路径已存在: \(cleanNew)"])
            }
        }

        var changes: [[String: Any]] = []
        var movedCount = 0
        for entry in entries {
            guard (entry["type"] as? String) == "blob",
                  let entryPath = entry["path"] as? String,
                  let blobSha = entry["sha"] as? String else { continue }
            let mode = (entry["mode"] as? String) ?? "100644"
            let matched = isDir ? entryPath.hasPrefix(oldPrefix) : (entryPath == cleanOld)
            if matched {
                let targetPath = isDir ? (newPrefix + String(entryPath.dropFirst(oldPrefix.count))) : cleanNew
                changes.append([
                    "path": targetPath,
                    "mode": mode,
                    "type": "blob",
                    "sha": blobSha
                ])
                changes.append([
                    "path": entryPath,
                    "mode": mode,
                    "type": "blob",
                    "sha": NSNull()
                ])
                movedCount += 1
            }
        }

        guard movedCount > 0 else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "未找到可重命名的内容"])
        }

        let newTreeData = try await apiRequest(
            method: "POST",
            urlStr: "https://api.github.com/repos/\(repo)/git/trees",
            pat: pat,
            body: ["base_tree": treeSha, "tree": changes]
        )
        guard let newTreeJson = try JSONSerialization.jsonObject(with: newTreeData) as? [String: Any],
              let newTreeSha = newTreeJson["sha"] as? String else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "创建新目录树失败"])
        }

        let newCommitData = try await apiRequest(
            method: "POST",
            urlStr: "https://api.github.com/repos/\(repo)/git/commits",
            pat: pat,
            body: [
                "message": "Rename \(cleanOld) to \(cleanNew) via PushGit",
                "tree": newTreeSha,
                "parents": [commitSha]
            ]
        )
        guard let newCommitJson = try JSONSerialization.jsonObject(with: newCommitData) as? [String: Any],
              let newCommitSha = newCommitJson["sha"] as? String else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "创建重命名提交失败"])
        }

        _ = try await apiRequest(
            method: "PATCH",
            urlStr: "https://api.github.com/repos/\(repo)/git/refs/heads/\(encodedBranch)",
            pat: pat,
            body: ["sha": newCommitSha, "force": false]
        )
    }

    func updateRepoFile(_ pat: String, repo: String, branch: String, path: String, sha: String?, content: String, message: String) async throws {
        let encodedPath = path.split(separator: "/").map { String($0).addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? String($0) }.joined(separator: "/")
        var body: [String: Any] = [
            "message": message.isEmpty ? "Update \(path) via PushGit" : message,
            "content": Data(content.utf8).base64EncodedString(),
            "branch": branch
        ]
        if let sha, !sha.isEmpty { body["sha"] = sha }
        _ = try await apiRequest(method: "PUT", urlStr: "https://api.github.com/repos/\(repo)/contents/\(encodedPath)", pat: pat, body: body)
    }

    private func computeGitBlobSha1(_ data: Data) -> String {
        let header = Data("blob \(data.count)\0".utf8)
        var hasher = Insecure.SHA1()
        hasher.update(data: header)
        hasher.update(data: data)
        return hasher.finalize().map { String(format: "%02x", $0) }.joined()
    }

    private func parseWorkflowDispatchInputs(_ yaml: String) -> [WorkflowInputField] {
        var result: [WorkflowInputField] = []
        var inDispatch = false
        var inInputs = false
        var inputsIndent = -1
        var currentKey: String?
        var keyIndent = -1
        var desc = ""
        var req = false
        var defVal = ""
        var opts: [String] = []
        var inOptions = false
        var optionsIndent = -1

        func flush() {
            guard let k = currentKey else { return }
            result.append(WorkflowInputField(key: k, description: desc, required: req, defaultValue: defVal, options: opts))
            currentKey = nil; desc = ""; req = false; defVal = ""; opts = []; inOptions = false; optionsIndent = -1
        }

        for raw in yaml.components(separatedBy: .newlines) {
            let trimmed = raw.trimmingCharacters(in: .whitespaces)
            if trimmed.isEmpty || trimmed.hasPrefix("#") { continue }
            let indent = raw.prefix(while: { $0.isWhitespace }).count

            if trimmed.hasPrefix("workflow_dispatch:") {
                inDispatch = true; inInputs = false; continue
            }
            if !inDispatch { continue }
            if trimmed.hasPrefix("inputs:") && !inInputs {
                inInputs = true; inputsIndent = indent; continue
            }
            if inInputs && indent <= inputsIndent { flush(); break }
            if !inInputs { continue }

            if keyIndent == -1 || indent == keyIndent {
                if trimmed.hasSuffix(":") {
                    flush()
                    keyIndent = indent
                    currentKey = String(trimmed.dropLast()).trimmingCharacters(in: .whitespaces)
                }
            } else if indent > keyIndent && currentKey != nil {
                if inOptions {
                    if indent > optionsIndent && trimmed.hasPrefix("-") {
                        let opt = trimmed.dropFirst().trimmingCharacters(in: CharacterSet(charactersIn: " '\""))
                        if !opt.isEmpty { opts.append(opt) }
                        continue
                    } else {
                        inOptions = false
                    }
                }
                if trimmed.hasPrefix("description:") {
                    desc = trimmed.dropFirst("description:".count).trimmingCharacters(in: CharacterSet(charactersIn: " '\""))
                } else if trimmed.hasPrefix("required:") {
                    req = trimmed.dropFirst("required:".count).trimmingCharacters(in: .whitespaces).lowercased() == "true"
                } else if trimmed.hasPrefix("default:") {
                    defVal = trimmed.dropFirst("default:".count).trimmingCharacters(in: CharacterSet(charactersIn: " '\""))
                } else if trimmed.hasPrefix("options:") {
                    inOptions = true; optionsIndent = indent
                }
            }
        }
        flush()
        return result
    }

    private func apiRequest(method: String, urlStr: String, pat: String, body: [String: Any]?) async throws -> Data {
        guard let url = URL(string: urlStr) else {
            throw NSError(domain: "PushGit", code: -1, userInfo: [NSLocalizedDescriptionKey: "无效URL"])
        }
        var req = URLRequest(url: url, timeoutInterval: 25)
        req.httpMethod = method
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("Bearer \(pat.trimmingCharacters(in: .whitespacesAndNewlines))", forHTTPHeaderField: "Authorization")
        req.setValue("Jools-PushGit-iOS/1.0", forHTTPHeaderField: "User-Agent")
        if let body {
            req.httpBody = try JSONSerialization.data(withJSONObject: body)
            req.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        }
        let (data, resp) = try await URLSession.shared.data(for: req)
        if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            let msg = (try? JSONSerialization.jsonObject(with: data) as? [String: Any])?["message"] as? String
            throw NSError(domain: "PushGit", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "GitHub API \(http.statusCode): \(msg ?? "")"])
        }
        return data
    }
}

extension PushGitEngine {
    func readZipEntries(from zipURL: URL) throws -> [PushFileEntry] {
        let data = try Data(contentsOf: zipURL)
        let bytes = [UInt8](data)
        guard bytes.count >= 22 else { return [] }

        var eocdOffset = -1
        let minOffset = max(0, bytes.count - 65557)
        for i in stride(from: bytes.count - 22, through: minOffset, by: -1) {
            if bytes[i] == 0x50 && bytes[i+1] == 0x4B && bytes[i+2] == 0x05 && bytes[i+3] == 0x06 {
                eocdOffset = i
                break
            }
        }
        guard eocdOffset >= 0 else { return [] }

        func u16(_ o: Int) -> UInt16 { UInt16(bytes[o]) | (UInt16(bytes[o+1]) << 8) }
        func u32(_ o: Int) -> UInt32 {
            UInt32(bytes[o]) | (UInt32(bytes[o+1]) << 8) | (UInt32(bytes[o+2]) << 16) | (UInt32(bytes[o+3]) << 24)
        }

        let cdOffset = Int(u32(eocdOffset + 16))
        let totalEntries = Int(u16(eocdOffset + 10))
        var cursor = cdOffset
        var rawEntries: [(path: String, data: Data)] = []

        for _ in 0..<totalEntries {
            guard cursor + 46 <= bytes.count,
                  bytes[cursor] == 0x50, bytes[cursor+1] == 0x4B, bytes[cursor+2] == 0x01, bytes[cursor+3] == 0x02 else { break }
            let method = u16(cursor + 10)
            let compSize = Int(u32(cursor + 20))
            let uncompSize = Int(u32(cursor + 24))
            let nameLen = Int(u16(cursor + 28))
            let extraLen = Int(u16(cursor + 30))
            let commentLen = Int(u16(cursor + 32))
            let localOff = Int(u32(cursor + 42))

            let nameStart = cursor + 46
            guard nameStart + nameLen <= bytes.count else { break }
            let name = String(data: Data(bytes[nameStart..<(nameStart + nameLen)]), encoding: .utf8) ?? ""
            cursor = nameStart + nameLen + extraLen + commentLen

            if name.isEmpty || name.hasSuffix("/") { continue }
            if name.contains("__MACOSX/") || name.hasPrefix(".git/") || name.contains("/.git/") ||
               name.hasPrefix(".gradle/") || name.contains("/.gradle/") || name.hasPrefix("build/") ||
               name.hasSuffix(".DS_Store") { continue }

            guard localOff + 30 <= bytes.count,
                  bytes[localOff] == 0x50, bytes[localOff+1] == 0x4B, bytes[localOff+2] == 0x03, bytes[localOff+3] == 0x04 else { continue }
            let lNameLen = Int(u16(localOff + 26))
            let lExtraLen = Int(u16(localOff + 28))
            let dataStart = localOff + 30 + lNameLen + lExtraLen
            guard dataStart + compSize <= bytes.count else { continue }
            let compSlice = Data(bytes[dataStart..<(dataStart + compSize)])

            var outData: Data? = nil
            if method == 0 {
                outData = compSlice
            } else if method == 8 {
                let dstCap = max(uncompSize, compSize * 4, 65536)
                var dst = [UInt8](repeating: 0, count: dstCap)
                let decoded = compSlice.withUnsafeBytes { srcPtr -> Int in
                    guard let base = srcPtr.baseAddress?.assumingMemoryBound(to: UInt8.self) else { return 0 }
                    return compression_decode_buffer(&dst, dstCap, base, compSlice.count, nil, COMPRESSION_ZLIB)
                }
                if decoded > 0 { outData = Data(dst[0..<decoded]) }
            }
            if let d = outData {
                rawEntries.append((name, d))
            }
        }

        let firstComponents = Set(rawEntries.compactMap { $0.path.split(separator: "/").first.map(String.init) })
        let allHaveSlash = rawEntries.allSatisfy { $0.path.contains("/") }
        let prefixToStrip: String? = (firstComponents.count == 1 && allHaveSlash) ? (firstComponents.first! + "/") : nil

        return rawEntries.map { entry in
            var rel = entry.path
            if let p = prefixToStrip, rel.hasPrefix(p) {
                rel = String(rel.dropFirst(p.count))
            }
            return PushFileEntry(relativePath: rel, data: entry.data)
        }
    }
}
