import Foundation
import SwiftUI

enum DownloaderSourceMode: String, CaseIterable, Identifiable {
    case directLink = "direct"
    case twitterX = "x"
    case youtube = "youtube"
    case tiktok = "tiktok"
    case instagram = "instagram"
    case bilibili = "bilibili"
    case xiaohongshu = "xhs"
    case webParsers = "parsers"

    var id: String { rawValue }

    var label: String {
        switch self {
        case .directLink: return "链接下载"
        case .twitterX: return "X (Twitter)"
        case .youtube: return "YouTube"
        case .tiktok: return "TikTok / 抖音"
        case .instagram: return "Instagram"
        case .bilibili: return "Bilibili (B站)"
        case .xiaohongshu: return "小红书"
        case .webParsers: return "在线解析网站"
        }
    }

    var placeholder: String {
        switch self {
        case .directLink: return "粘贴 HTTP / HTML / M3U8 / 磁力 / eD2k 链接"
        case .twitterX: return "粘贴 X / 推特帖子链接，如 https://x.com/.../status/..."
        case .youtube: return "粘贴 YouTube 视频或 Shorts 链接"
        case .tiktok: return "粘贴 TikTok 或抖音分享链接"
        case .instagram: return "粘贴 Instagram Reels / 帖子链接"
        case .bilibili: return "粘贴 B站视频链接或 BV 号"
        case .xiaohongshu: return "粘贴小红书图文或视频链接"
        case .webParsers: return "选择常用第三方在线解析站"
        }
    }
}

struct ParsedMediaCandidate: Identifiable, Equatable {
    let id = UUID().uuidString
    let title: String
    let quality: String
    let type: String
    let url: String
    let fileName: String
}

struct OnlineParserSite: Identifiable {
    let id = UUID().uuidString
    let name: String
    let desc: String
    let url: String
    let platforms: String
}

enum MultiDownloadStatus: String, Codable {
    case downloading
    case paused
    case completed
    case failed
    case p2pReady
}

struct MultiDownloadTask: Identifiable, Codable, Equatable {
    var id: String = UUID().uuidString
    var fileName: String
    var url: String
    var linkType: String = "HTTP"
    var threads: Int = 8
    var totalBytes: Int64 = -1
    var downloadedBytes: Int64 = 0
    var speedBytesPerSec: Int64 = 0
    var supportsRange: Bool = false
    var status: MultiDownloadStatus = .downloading
    var savedPath: String? = nil
    var errorMessage: String? = nil
    var metaDetail: String = ""
    var createdAt: TimeInterval = Date().timeIntervalSince1970
}

@MainActor
final class UniversalDownloaderEngine: ObservableObject {
    static let shared = UniversalDownloaderEngine()

    @Published var tasks: [MultiDownloadTask] = []

    private let fm = FileManager.default
    private let defaultsKey = "jools_universal_dl_tasks_v1"
    private let aria2UrlKey = "jools_aria2_rpc_url"
    private let aria2SecretKey = "jools_aria2_rpc_secret"
    private var activeTasks: [String: Task<Void, Never>] = [:]
    private var pendingQueue: [(String, URL?)] = []

    var maxConcurrentDownloads: Int {
        let v = UserDefaults.standard.integer(forKey: "udl_max_concurrent_downloads")
        return v > 0 ? min(8, max(1, v)) : 3
    }

    func setMaxConcurrentDownloads(_ count: Int) {
        UserDefaults.standard.set(min(8, max(1, count)), forKey: "udl_max_concurrent_downloads")
        drainQueue()
    }

    private func enqueueOrLaunchHttp(task: MultiDownloadTask, customDirURL: URL?) {
        pendingQueue.removeAll { $0.0 == task.id }
        if activeTasks.count < maxConcurrentDownloads {
            launchHttpTask(task, customDirURL: customDirURL)
        } else {
            pendingQueue.append((task.id, customDirURL))
        }
    }

    private func drainQueue() {
        while activeTasks.count < maxConcurrentDownloads, !pendingQueue.isEmpty {
            let (nextId, dir) = pendingQueue.removeFirst()
            if let nextTask = tasks.first(where: { $0.id == nextId && $0.status == .downloading }) {
                launchHttpTask(nextTask, customDirURL: dir)
            }
        }
    }

    private var downloadsDir: URL {
        let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first!
        return docs.appendingPathComponent("UniversalDownloads", isDirectory: true)
    }

    let onlineParserSites: [OnlineParserSite] = [
        OnlineParserSite(name: "Cobalt Tools", desc: "支持 X / YouTube / TikTok / IG / B站等无水印解析", url: "https://cobalt.tools/", platforms: "全平台"),
        OnlineParserSite(name: "GreenVideo (小红书)", desc: "专精小红书无水印视频与高清图文原图提取", url: "https://greenvideo.cc/xiaohongshu", platforms: "小红书"),
        OnlineParserSite(name: "存图喵", desc: "小红书 / 抖音无水印视频与高清原图在线解析", url: "https://tools.emmmm.dev/media-saver", platforms: "小红书 / 抖音"),
        OnlineParserSite(name: "SnapAny", desc: "支持 B站 / 抖音 / X / YouTube 视频提取", url: "https://snapany.com/zh", platforms: "全平台"),
        OnlineParserSite(name: "SSSTwitter", desc: "专精 X (Twitter) 视频/GIF 多清晰度下载", url: "https://ssstwitter.com/", platforms: "X / Twitter"),
        OnlineParserSite(name: "TwitSave", desc: "X (Twitter) 帖子视频直链解析下载", url: "https://twitsave.com/", platforms: "X / Twitter"),
        OnlineParserSite(name: "Y2Mate", desc: "YouTube 高清视频与 MP3 音频在线转换下载", url: "https://www.y2mate.com/", platforms: "YouTube"),
        OnlineParserSite(name: "SSSTik", desc: "TikTok 无水印视频与音频提取", url: "https://ssstik.io/", platforms: "TikTok"),
        OnlineParserSite(name: "SnapInsta", desc: "Instagram Reels / 视频 / 图片下载", url: "https://snapinsta.app/", platforms: "Instagram"),
        OnlineParserSite(name: "Webtor", desc: "磁力链接 / 种子云端转直链在线播放与下载", url: "https://webtor.io/", platforms: "磁力 / BT")
    ]

    private init() {
        try? fm.createDirectory(at: downloadsDir, withIntermediateDirectories: true)
        loadTasks()
    }

    func loadAria2Config() -> (url: String, secret: String) {
        let u = UserDefaults.standard.string(forKey: aria2UrlKey) ?? ""
        let s = UserDefaults.standard.string(forKey: aria2SecretKey) ?? ""
        return (u, s)
    }

    func saveAria2Config(url: String, secret: String) {
        UserDefaults.standard.set(url.trimmingCharacters(in: .whitespacesAndNewlines), forKey: aria2UrlKey)
        UserDefaults.standard.set(secret.trimmingCharacters(in: .whitespacesAndNewlines), forKey: aria2SecretKey)
    }

    private func loadTasks() {
        guard let data = UserDefaults.standard.data(forKey: defaultsKey),
              let decoded = try? JSONDecoder().decode([MultiDownloadTask].self, from: data) else {
            return
        }
        var didMigrate = false
        tasks = decoded.map { item in
            var copy = item
            copy.speedBytesPerSec = 0
            if copy.status == .downloading {
                copy.status = .paused
                didMigrate = true
            }
            if let resolved = resolvedLocalURL(for: copy),
               copy.savedPath != resolved.path {
                copy.savedPath = resolved.path
                didMigrate = true
            }
            return copy
        }
        if didMigrate {
            saveTasks()
        }
    }

    func resolvedLocalURL(for task: MultiDownloadTask) -> URL? {
        let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first!
        if let path = task.savedPath, !path.isEmpty {
            if fm.fileExists(atPath: path) {
                return URL(fileURLWithPath: path)
            }
            if let range = path.range(of: "/Documents/", options: .backwards) {
                let rel = String(path[range.upperBound...]).trimmingCharacters(in: CharacterSet(charactersIn: "/"))
                if !rel.isEmpty {
                    let migrated = docs.appendingPathComponent(rel)
                    if fm.fileExists(atPath: migrated.path) {
                        return migrated
                    }
                }
            }
        }
        if !task.fileName.isEmpty {
            let fallback = downloadsDir.appendingPathComponent(task.fileName)
            if fm.fileExists(atPath: fallback.path) {
                return fallback
            }
        }
        return nil
    }

    private func saveTasks() {
        let slice = Array(tasks.prefix(100))
        if let data = try? JSONEncoder().encode(slice) {
            UserDefaults.standard.set(data, forKey: defaultsKey)
        }
    }

    func startOrEnqueueLink(
        rawInput: String,
        threads: Int = 8,
        customFileName: String? = nil,
        customDirURL: URL? = nil
    ) {
        let link = rawInput.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !link.isEmpty else { return }
        let lower = link.lowercased()

        if lower.hasPrefix("magnet:?") {
            let dn = extractQueryParam(link, key: "dn") ?? "磁力任务_\(Int(Date().timeIntervalSince1970))"
            let btih = firstMatch(in: link, pattern: "btih:([A-Za-z0-9]+)") ?? ""
            let trCount = link.components(separatedBy: "tr=").count - 1
            let name = (customFileName?.trimmingCharacters(in: .whitespacesAndNewlines)).flatMap { $0.isEmpty ? nil : $0 } ?? dn
            let task = MultiDownloadTask(
                fileName: name,
                url: link,
                linkType: "MAGNET",
                threads: threads,
                status: .p2pReady,
                metaDetail: "Hash: \(btih.isEmpty ? "未知" : String(btih.prefix(16))) · Tracker: \(max(0, trCount))个"
            )
            tasks.insert(task, at: 0)
            saveTasks()
            return
        }

        if lower.hasPrefix("ed2k://") {
            let parts = link.components(separatedBy: "|")
            let rawName = parts.count > 2 ? (parts[2].removingPercentEncoding ?? parts[2]) : ""
            let edName = rawName.isEmpty ? "eD2k任务_\(Int(Date().timeIntervalSince1970))" : rawName
            let edSize = parts.count > 3 ? (Int64(parts[3]) ?? -1) : -1
            let edHash = parts.count > 4 ? parts[4] : ""
            let name = (customFileName?.trimmingCharacters(in: .whitespacesAndNewlines)).flatMap { $0.isEmpty ? nil : $0 } ?? edName
            let task = MultiDownloadTask(
                fileName: name,
                url: link,
                linkType: "ED2K",
                threads: threads,
                totalBytes: edSize,
                status: .p2pReady,
                metaDetail: "eD2k Hash: \(edHash.isEmpty ? "未知" : String(edHash.prefix(16)))"
            )
            tasks.insert(task, at: 0)
            saveTasks()
            return
        }

        let urlLast = URL(string: link)?.lastPathComponent ?? ""
        let fallbackName = urlLast.isEmpty ? "download_\(Int(Date().timeIntervalSince1970))" : urlLast
        let cleanCustom = customFileName?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let finalName = (cleanCustom.isEmpty ? fallbackName : cleanCustom).replacingOccurrences(of: "/", with: "_")
        let isM3u8 = link.components(separatedBy: "?").first?.lowercased().hasSuffix(".m3u8") == true

        let task = MultiDownloadTask(
            fileName: finalName,
            url: link,
            linkType: isM3u8 ? "M3U8" : "HTTP",
            threads: max(1, min(64, threads)),
            status: .downloading
        )
        tasks.insert(task, at: 0)
        saveTasks()
        launchHttpTask(task, customDirURL: customDirURL)
    }

    func pauseTask(id: String) {
        pendingQueue.removeAll { $0.0 == id }
        activeTasks[id]?.cancel()
        activeTasks.removeValue(forKey: id)
        drainQueue()
        if let idx = tasks.firstIndex(where: { $0.id == id }) {
            if tasks[idx].status == .downloading {
                tasks[idx].status = .paused
                tasks[idx].speedBytesPerSec = 0
                saveTasks()
            }
        }
    }

    func resumeTask(id: String) {
        guard let idx = tasks.firstIndex(where: { $0.id == id }) else { return }
        if tasks[idx].linkType == "MAGNET" || tasks[idx].linkType == "ED2K" { return }
        tasks[idx].status = .downloading
        tasks[idx].errorMessage = nil
        tasks[idx].speedBytesPerSec = 0
        let t = tasks[idx]
        saveTasks()
        enqueueOrLaunchHttp(task: t, customDirURL: nil)
    }

    func removeTask(id: String, deleteLocalFile: Bool = false) {
        if deleteLocalFile, let target = tasks.first(where: { $0.id == id }),
           let localURL = resolvedLocalURL(for: target) {
            try? fm.removeItem(at: localURL)
        }
        pendingQueue.removeAll { $0.0 == id }
        activeTasks[id]?.cancel()
        activeTasks.removeValue(forKey: id)
        drainQueue()
        let partDir = fm.temporaryDirectory.appendingPathComponent("udl_\(id)", isDirectory: true)
        try? fm.removeItem(at: partDir)
        tasks.removeAll { $0.id == id }
        saveTasks()
    }

    func removeTasks(ids: Set<String>, deleteLocalFile: Bool = false) {
        for id in ids {
            if deleteLocalFile, let target = tasks.first(where: { $0.id == id }),
               let localURL = resolvedLocalURL(for: target) {
                try? fm.removeItem(at: localURL)
            }
            activeTasks[id]?.cancel()
            activeTasks.removeValue(forKey: id)
            let partDir = fm.temporaryDirectory.appendingPathComponent("udl_\(id)", isDirectory: true)
            try? fm.removeItem(at: partDir)
        }
        tasks.removeAll { ids.contains($0.id) }
        saveTasks()
    }

    private func launchHttpTask(_ task: MultiDownloadTask, customDirURL: URL?) {
        activeTasks[task.id]?.cancel()
        let taskId = task.id
        let job = Task {
            let workDir = fm.temporaryDirectory.appendingPathComponent("udl_\(taskId)", isDirectory: true)
            try? fm.createDirectory(at: workDir, withIntermediateDirectories: true)
            let mergedURL = workDir.appendingPathComponent("merged.tmp")

            do {
                guard let url = URL(string: task.url) else {
                    throw NSError(domain: "JoolsDL", code: -1, userInfo: [NSLocalizedDescriptionKey: "无效的下载链接"])
                }
                let probe = try await probeRemote(url: url)
                let supportsRange = probe.acceptRanges && probe.contentLength > 512 * 1024 && task.threads > 1

                if let idx = tasks.firstIndex(where: { $0.id == taskId }) {
                    tasks[idx].totalBytes = probe.contentLength
                    tasks[idx].supportsRange = supportsRange
                }

                if supportsRange {
                    try await downloadMultiThreaded(
                        taskId: taskId,
                        url: probe.finalURL,
                        totalBytes: probe.contentLength,
                        threads: task.threads,
                        workDir: workDir,
                        mergedURL: mergedURL
                    )
                } else {
                    try await downloadSingleThreaded(
                        taskId: taskId,
                        url: probe.finalURL,
                        knownTotal: probe.contentLength,
                        outURL: mergedURL
                    )
                }

                if Task.isCancelled { throw CancellationError() }

                var targetDir = downloadsDir
                var usingScope = false
                if let custom = customDirURL {
                    usingScope = custom.startAccessingSecurityScopedResource()
                    targetDir = custom
                }
                defer {
                    if usingScope, let custom = customDirURL {
                        custom.stopAccessingSecurityScopedResource()
                    }
                }
                try? fm.createDirectory(at: targetDir, withIntermediateDirectories: true)
                let storedName = customDirURL != nil ? task.fileName : "\(Int(Date().timeIntervalSince1970))_\(task.fileName)"
                let destURL = targetDir.appendingPathComponent(storedName)
                if fm.fileExists(atPath: destURL.path) { try? fm.removeItem(at: destURL) }
                try fm.moveItem(at: mergedURL, to: destURL)
                try? fm.removeItem(at: workDir)

                let finalSize = (try? fm.attributesOfItem(atPath: destURL.path)[.size] as? NSNumber)?.int64Value ?? 0
                if let idx = tasks.firstIndex(where: { $0.id == taskId }) {
                    tasks[idx].downloadedBytes = finalSize
                    tasks[idx].totalBytes = max(tasks[idx].totalBytes, finalSize)
                    tasks[idx].speedBytesPerSec = 0
                    tasks[idx].status = .completed
                    tasks[idx].savedPath = destURL.path
                    saveTasks()
                }
            } catch is CancellationError {
                if let idx = tasks.firstIndex(where: { $0.id == taskId }), tasks[idx].status == .downloading {
                    tasks[idx].status = .paused
                    tasks[idx].speedBytesPerSec = 0
                    saveTasks()
                }
            } catch {
                if let idx = tasks.firstIndex(where: { $0.id == taskId }) {
                    tasks[idx].status = .failed
                    tasks[idx].speedBytesPerSec = 0
                    tasks[idx].errorMessage = error.localizedDescription
                    saveTasks()
                }
            }
            activeTasks.removeValue(forKey: taskId)
            drainQueue()
        }
        activeTasks[taskId] = job
    }

    private func probeRemote(url: URL) async throws -> (finalURL: URL, contentLength: Int64, acceptRanges: Bool) {
        var req = URLRequest(url: url, timeoutInterval: 20)
        req.httpMethod = "HEAD"
        req.setValue(Self.defaultUA, forHTTPHeaderField: "User-Agent")
        let probeSession = ProxyManager.makeDownloadSession(proxyDict: ProxyManager.shared.activeConnectionProxyDictionary(), timeoutSec: 20)
        if let (_, resp) = try? await probeSession.data(for: req),
           let http = resp as? HTTPURLResponse,
           (200...299).contains(http.statusCode) {
            let len = http.expectedContentLength
            let acceptRanges = (http.value(forHTTPHeaderField: "Accept-Ranges") ?? "").lowercased().contains("bytes")
            return (http.url ?? url, len, acceptRanges)
        }
        return (url, -1, false)
    }

    private func downloadMultiThreaded(
        taskId: String,
        url: URL,
        totalBytes: Int64,
        threads: Int,
        workDir: URL,
        mergedURL: URL
    ) async throws {
        let count = max(2, min(64, threads))
        let chunkSize = totalBytes / Int64(count)
        let counter = ChunkByteCounter()

        var ranges: [(Int, Int64, Int64, URL)] = []
        for idx in 0..<count {
            let start = Int64(idx) * chunkSize
            let end = (idx == count - 1) ? (totalBytes - 1) : (start + chunkSize - 1)
            let partURL = workDir.appendingPathComponent("chunk_\(idx).part")
            let existing = (try? fm.attributesOfItem(atPath: partURL.path)[.size] as? NSNumber)?.int64Value ?? 0
            let clamped = min(existing, end - start + 1)
            await counter.add(clamped)
            ranges.append((idx, start, end, partURL))
        }

        let speedTask = Task {
            var lastBytes = await counter.value()
            var lastTime = Date()
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 500_000_000)
                if Task.isCancelled { break }
                let now = Date()
                let cur = await counter.value()
                let dt = max(0.1, now.timeIntervalSince(lastTime))
                let speed = Int64(Double(max(0, cur - lastBytes)) / dt)
                lastBytes = cur
                lastTime = now
                if let idx = self.tasks.firstIndex(where: { $0.id == taskId }) {
                    self.tasks[idx].downloadedBytes = cur
                    self.tasks[idx].speedBytesPerSec = speed
                }
            }
        }
        defer { speedTask.cancel() }

        try await withThrowingTaskGroup(of: Void.self) { group in
            for (idx, start, end, partURL) in ranges {
                group.addTask {
                    let existing = (try? FileManager.default.attributesOfItem(atPath: partURL.path)[.size] as? NSNumber)?.int64Value ?? 0
                    let reqStart = start + existing
                    if reqStart > end { return }

                    var req = URLRequest(url: url, timeoutInterval: 60)
                    req.setValue(Self.defaultUA, forHTTPHeaderField: "User-Agent")
                    req.setValue("bytes=\(reqStart)-\(end)", forHTTPHeaderField: "Range")

                    let proxyDict = await MainActor.run { ProxyManager.shared.activeConnectionProxyDictionary() }
                    let (resp, byteChunks) = try await BackgroundChunkStream().start(request: req, proxyDict: proxyDict)
                    if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
                        throw NSError(domain: "JoolsDL", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "分片 #\(idx) HTTP \(http.statusCode)"])
                    }

                    if !FileManager.default.fileExists(atPath: partURL.path) {
                        FileManager.default.createFile(atPath: partURL.path, contents: nil)
                    }
                    let handle = try FileHandle(forWritingTo: partURL)
                    defer { try? handle.close() }
                    try handle.seekToEnd()

                    var buf = Data()
                    buf.reserveCapacity(512 * 1024)
                    for try await chunk in byteChunks {
                        if Task.isCancelled { throw CancellationError() }
                        buf.append(chunk)
                        if buf.count >= 256 * 1024 {
                            try handle.write(contentsOf: buf)
                            await counter.add(Int64(buf.count))
                            buf.removeAll(keepingCapacity: true)
                        }
                    }
                    if !buf.isEmpty {
                        try handle.write(contentsOf: buf)
                        await counter.add(Int64(buf.count))
                    }
                }
            }
            try await group.waitForAll()
        }

        if Task.isCancelled { throw CancellationError() }
        if fm.fileExists(atPath: mergedURL.path) { try? fm.removeItem(at: mergedURL) }
        fm.createFile(atPath: mergedURL.path, contents: nil)
        let outHandle = try FileHandle(forWritingTo: mergedURL)
        defer { try? outHandle.close() }
        for (_, _, _, partURL) in ranges {
            let chunkData = try Data(contentsOf: partURL)
            try outHandle.write(contentsOf: chunkData)
            try? fm.removeItem(at: partURL)
        }
    }

    private func downloadSingleThreaded(
        taskId: String,
        url: URL,
        knownTotal: Int64,
        outURL: URL
    ) async throws {
        var req = URLRequest(url: url, timeoutInterval: 60)
        req.setValue(Self.defaultUA, forHTTPHeaderField: "User-Agent")
        let proxyDict = ProxyManager.shared.activeConnectionProxyDictionary()
        let (resp, byteChunks) = try await BackgroundChunkStream().start(request: req, proxyDict: proxyDict)
        if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw NSError(domain: "JoolsDL", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"])
        }
        let total = resp.expectedContentLength > 0 ? resp.expectedContentLength : knownTotal
        if fm.fileExists(atPath: outURL.path) { try? fm.removeItem(at: outURL) }
        fm.createFile(atPath: outURL.path, contents: nil)
        let handle = try FileHandle(forWritingTo: outURL)
        defer { try? handle.close() }

        let finalReceived: Int64 = try await Task.detached(priority: .userInitiated) {
            var buf = Data()
            buf.reserveCapacity(512 * 1024)
            var received: Int64 = 0
            var lastBytes: Int64 = 0
            var lastTime = Date()

            for try await chunk in byteChunks {
                if Task.isCancelled { throw CancellationError() }
                buf.append(chunk)
                received += Int64(chunk.count)
                if buf.count >= 256 * 1024 {
                    try handle.write(contentsOf: buf)
                    buf.removeAll(keepingCapacity: true)
                    let now = Date()
                    let dt = now.timeIntervalSince(lastTime)
                    if dt >= 0.4 {
                        let speed = Int64(Double(received - lastBytes) / dt)
                        lastBytes = received
                        lastTime = now
                        let snapRec = received
                        await MainActor.run {
                            if let idx = self.tasks.firstIndex(where: { $0.id == taskId }) {
                                self.tasks[idx].downloadedBytes = snapRec
                                self.tasks[idx].totalBytes = total
                                self.tasks[idx].speedBytesPerSec = speed
                            }
                        }
                    }
                }
            }
            if !buf.isEmpty {
                try handle.write(contentsOf: buf)
            }
            return received
        }.value
        if let idx = tasks.firstIndex(where: { $0.id == taskId }) {
            tasks[idx].downloadedBytes = finalReceived
            tasks[idx].totalBytes = total
        }
    }

    func pushToAria2(link: String) async throws -> String {
        let cfg = loadAria2Config()
        guard !cfg.url.isEmpty, let rpcURL = URL(string: cfg.url) else {
            throw NSError(domain: "Aria2", code: -1, userInfo: [NSLocalizedDescriptionKey: "请先配置 Aria2 RPC 地址"])
        }
        var params: [Any] = []
        if !cfg.secret.isEmpty { params.append("token:\(cfg.secret)") }
        params.append([link])
        let payload: [String: Any] = [
            "jsonrpc": "2.0",
            "id": "jools_\(Int(Date().timeIntervalSince1970))",
            "method": "aria2.addUri",
            "params": params
        ]
        var req = URLRequest(url: rpcURL, timeoutInterval: 15)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = try JSONSerialization.data(withJSONObject: payload)
        let (data, resp) = try await URLSession.shared.data(for: req)
        if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw NSError(domain: "Aria2", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "Aria2 HTTP \(http.statusCode)"])
        }
        if let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let res = obj["result"] as? String {
            return res
        }
        return "已推送"
    }

    func parsePlatformMedia(mode: DownloaderSourceMode, rawUrl: String) async throws -> [ParsedMediaCandidate] {
        let trimmed = rawUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            throw NSError(domain: "Parser", code: -1, userInfo: [NSLocalizedDescriptionKey: "请输入媒体链接"])
        }
        switch mode {
        case .twitterX:
            return try await parseTwitterX(trimmed)
        case .bilibili:
            return try await parseBilibili(trimmed)
        case .tiktok:
            return try await parseTikTokOrCobalt(trimmed)
        case .xiaohongshu:
            return try await parseXiaohongshu(trimmed)
        default:
            return try await parseViaCobalt(trimmed)
        }
    }


    private func parseXiaohongshu(_ rawInput: String) async throws -> [ParsedMediaCandidate] {
        guard let urlStr = firstMatch(in: rawInput, pattern: "(https?://[^\\s\\u4e00-\\u9fa5\"'<>]+)"),
              let url = URL(string: urlStr) else {
            throw NSError(domain: "Parser", code: -2, userInfo: [NSLocalizedDescriptionKey: "未识别到有效的小红书链接"])
        }
        var req = URLRequest(url: url)
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
        req.setValue("https://www.xiaohongshu.com/", forHTTPHeaderField: "Referer")
        let (data, _) = try await URLSession.shared.data(for: req)
        let html = String(data: data, encoding: .utf8) ?? ""
        let noteTitle = firstMatch(in: html, pattern: "<meta[^>]+(?:name|property)=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']")?
            .replacingOccurrences(of: " - 小红书", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? "小红书笔记"

        var out: [ParsedMediaCandidate] = []
        var seen = Set<String>()
        func addItem(_ rawUrl: String, type: String, quality: String, ext: String) {
            let clean = rawUrl
                .replacingOccurrences(of: "\\u002F", with: "/")
                .replacingOccurrences(of: "\\/", with: "/")
                .replacingOccurrences(of: "&amp;", with: "&")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            guard clean.hasPrefix("http"), !seen.contains(clean) else { return }
            seen.insert(clean)
            out.append(ParsedMediaCandidate(
                title: String(noteTitle.prefix(40)),
                quality: quality,
                type: type,
                url: clean,
                fileName: "xhs_\(Int(Date().timeIntervalSince1970) % 100000)_\(out.count + 1).\(ext)"
            ))
        }

        if let regex = try? NSRegularExpression(pattern: "\"originVideoKey\"\\s*:\\s*\"([^\"]+)\"") {
            let matches = regex.matches(in: html, range: NSRange(html.startIndex..., in: html))
            for m in matches {
                if let r = Range(m.range(at: 1), in: html) {
                    let key = String(html[r]).replacingOccurrences(of: "\\u002F", with: "/").replacingOccurrences(of: "\\/", with: "/")
                    if !key.isEmpty {
                        addItem("https://sns-video-bd.xhscdn.com/\(key)", type: "video", quality: "无水印原画 MP4", ext: "mp4")
                    }
                }
            }
        }
        if let regex = try? NSRegularExpression(pattern: "\"masterUrl\"\\s*:\\s*\"([^\"]+)\"") {
            let matches = regex.matches(in: html, range: NSRange(html.startIndex..., in: html))
            for m in matches {
                if let r = Range(m.range(at: 1), in: html) {
                    addItem(String(html[r]), type: "video", quality: "高清 MP4", ext: "mp4")
                }
            }
        }
        if let ogVid = firstMatch(in: html, pattern: "<meta[^>]+(?:name|property)=[\"']og:video[\"'][^>]+content=[\"']([^\"']+)[\"']") {
            addItem(ogVid, type: "video", quality: "视频 MP4", ext: "mp4")
        }
        if out.isEmpty {
            if let regex = try? NSRegularExpression(pattern: "\"urlDefault\"\\s*:\\s*\"([^\"]+)\"") {
                let matches = regex.matches(in: html, range: NSRange(html.startIndex..., in: html))
                for m in matches {
                    if let r = Range(m.range(at: 1), in: html) {
                        addItem(String(html[r]), type: "image", quality: "高清原图", ext: "jpg")
                    }
                }
            }
            if out.isEmpty, let ogImg = firstMatch(in: html, pattern: "<meta[^>]+(?:name|property)=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']") {
                addItem(ogImg, type: "image", quality: "原图", ext: "jpg")
            }
        }
        if out.isEmpty {
            throw NSError(domain: "Parser", code: -4, userInfo: [NSLocalizedDescriptionKey: "未能直接提取小红书媒体，请点击「去解析站打开」使用在线解析"])
        }
        return out
    }

    private func parseTwitterX(_ rawUrl: String) async throws -> [ParsedMediaCandidate] {
        let pattern = "(?:twitter\\.com|x\\.com)/([^/]+)/status/(\\d+)"
        guard let regex = try? NSRegularExpression(pattern: pattern),
              let m = regex.firstMatch(in: rawUrl, range: NSRange(rawUrl.startIndex..., in: rawUrl)),
              let r1 = Range(m.range(at: 1), in: rawUrl),
              let r2 = Range(m.range(at: 2), in: rawUrl) else {
            throw NSError(domain: "Parser", code: -2, userInfo: [NSLocalizedDescriptionKey: "未识别到有效的 X / Twitter 帖子链接"])
        }
        let user = String(rawUrl[r1])
        let statusId = String(rawUrl[r2])
        let vxUrl = URL(string: "https://api.vxtwitter.com/\(user)/status/\(statusId)")!
        let (data, _) = try await URLSession.shared.data(from: vxUrl)
        guard let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw NSError(domain: "Parser", code: -3, userInfo: [NSLocalizedDescriptionKey: "解析 X 响应失败"])
        }
        let text = (obj["text"] as? String ?? "X_Media_\(statusId)").prefix(40)
        var out: [ParsedMediaCandidate] = []
        if let arr = obj["media_extended"] as? [[String: Any]] {
            for (idx, item) in arr.enumerated() {
                let type = item["type"] as? String ?? "video"
                let mUrl = item["url"] as? String ?? ""
                if mUrl.isEmpty { continue }
                let ext = type == "image" ? "jpg" : "mp4"
                out.append(ParsedMediaCandidate(
                    title: text.isEmpty ? "X_Media_\(statusId)" : String(text),
                    quality: type == "image" ? "原图" : "高清 MP4",
                    type: type,
                    url: mUrl,
                    fileName: "x_\(statusId)_\(idx + 1).\(ext)"
                ))
            }
        }
        if out.isEmpty {
            throw NSError(domain: "Parser", code: -4, userInfo: [NSLocalizedDescriptionKey: "该帖子中未检测到视频或图片"])
        }
        return out
    }

    private func parseBilibili(_ rawUrl: String) async throws -> [ParsedMediaCandidate] {
        guard let bv = firstMatch(in: rawUrl, pattern: "(BV[0-9A-Za-z]{10})") else {
            throw NSError(domain: "Parser", code: -2, userInfo: [NSLocalizedDescriptionKey: "未识别到 B站 BV 号（短链接可在浏览器打开）"])
        }
        let viewUrl = URL(string: "https://api.bilibili.com/x/web-interface/view?bvid=\(bv)")!
        let (vData, _) = try await URLSession.shared.data(from: viewUrl)
        guard let vObj = try? JSONSerialization.jsonObject(with: vData) as? [String: Any],
              let dataDict = vObj["data"] as? [String: Any],
              let cid = dataDict["cid"] as? Int64 else {
            throw NSError(domain: "Parser", code: -3, userInfo: [NSLocalizedDescriptionKey: "获取 B站视频信息失败"])
        }
        let title = dataDict["title"] as? String ?? bv
        let playUrl = URL(string: "https://api.bilibili.com/x/player/playurl?bvid=\(bv)&cid=\(cid)&qn=80&fnval=1&platform=html5&high_quality=1")!
        var req = URLRequest(url: playUrl)
        req.setValue("https://www.bilibili.com/", forHTTPHeaderField: "Referer")
        let (pData, _) = try await URLSession.shared.data(for: req)
        guard let pObj = try? JSONSerialization.jsonObject(with: pData) as? [String: Any],
              let pDict = pObj["data"] as? [String: Any],
              let durl = pDict["durl"] as? [[String: Any]] else {
            throw NSError(domain: "Parser", code: -4, userInfo: [NSLocalizedDescriptionKey: "未能提取直链，请使用网页解析站"])
        }
        var out: [ParsedMediaCandidate] = []
        for (idx, d) in durl.enumerated() {
            if let u = d["url"] as? String, !u.isEmpty {
                out.append(ParsedMediaCandidate(title: title, quality: "高清 MP4", type: "video", url: u, fileName: "\(bv)_\(idx + 1).mp4"))
            }
        }
        if out.isEmpty {
            throw NSError(domain: "Parser", code: -5, userInfo: [NSLocalizedDescriptionKey: "未获取到视频直链"])
        }
        return out
    }

    private func parseTikTokOrCobalt(_ rawUrl: String) async throws -> [ParsedMediaCandidate] {
        if rawUrl.lowercased().contains("tiktok.com"),
           let encoded = rawUrl.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
           let apiUrl = URL(string: "https://www.tikwm.com/api/?url=\(encoded)"),
           let (data, _) = try? await URLSession.shared.data(from: apiUrl),
           let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let d = obj["data"] as? [String: Any],
           let play = d["play"] as? String, !play.isEmpty {
            let title = String((d["title"] as? String ?? "TikTok_Video").prefix(40))
            return [ParsedMediaCandidate(
                title: title.isEmpty ? "TikTok_Video" : title,
                quality: "无水印 MP4",
                type: "video",
                url: play,
                fileName: "tiktok_\(Int(Date().timeIntervalSince1970)).mp4"
            )]
        }
        return try await parseViaCobalt(rawUrl)
    }

    private func parseViaCobalt(_ rawUrl: String) async throws -> [ParsedMediaCandidate] {
        let apiUrl = URL(string: "https://api.cobalt.tools/")!
        var req = URLRequest(url: apiUrl, timeoutInterval: 15)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(Self.defaultUA, forHTTPHeaderField: "User-Agent")
        req.httpBody = try JSONSerialization.data(withJSONObject: ["url": rawUrl])

        let (data, resp) = try await URLSession.shared.data(for: req)
        if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw NSError(domain: "Parser", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "在线接口暂不可用 (HTTP \(http.statusCode))，可使用网页解析站"])
        }
        guard let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw NSError(domain: "Parser", code: -3, userInfo: [NSLocalizedDescriptionKey: "解析返回格式异常"])
        }
        let status = obj["status"] as? String ?? ""
        if status == "tunnel" || status == "redirect", let dlUrl = obj["url"] as? String, !dlUrl.isEmpty {
            let fn = (obj["filename"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "media_\(Int(Date().timeIntervalSince1970)).mp4"
            return [ParsedMediaCandidate(title: fn, quality: "直链", type: "video", url: dlUrl, fileName: fn)]
        } else if status == "picker", let picker = obj["picker"] as? [[String: Any]] {
            var out: [ParsedMediaCandidate] = []
            for (idx, p) in picker.enumerated() {
                let pUrl = p["url"] as? String ?? ""
                let pType = p["type"] as? String ?? "video"
                if pUrl.isEmpty { continue }
                let ext = pType == "photo" ? "jpg" : "mp4"
                out.append(ParsedMediaCandidate(
                    title: "媒体 #\(idx + 1)",
                    quality: pType,
                    type: pType == "photo" ? "image" : "video",
                    url: pUrl,
                    fileName: "media_\(Int(Date().timeIntervalSince1970))_\(idx + 1).\(ext)"
                ))
            }
            if !out.isEmpty { return out }
        }
        throw NSError(domain: "Parser", code: -4, userInfo: [NSLocalizedDescriptionKey: "解析受限，可使用下方网页解析站"])
    }

    private func extractQueryParam(_ urlStr: String, key: String) -> String? {
        guard let comps = URLComponents(string: urlStr) else { return nil }
        return comps.queryItems?.first(where: { $0.name == key })?.value
    }

    private func firstMatch(in text: String, pattern: String) -> String? {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive),
              let m = regex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)),
              m.numberOfRanges > 1,
              let r = Range(m.range(at: 1), in: text) else { return nil }
        return String(text[r])
    }

    private nonisolated static let defaultUA = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1"
}

private actor ChunkByteCounter {
    private var total: Int64 = 0
    func add(_ n: Int64) { total += n }
    func value() -> Int64 { total }
}
