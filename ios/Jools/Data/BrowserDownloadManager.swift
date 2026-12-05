import Foundation
import CommonCrypto
import AVFoundation

enum BrowserDownloadStatus: String, Codable {
    case downloading
    case paused
    case completed
    case failed
}

struct BrowserDownloadItem: Identifiable, Codable, Equatable {
    var id: String = UUID().uuidString
    var fileName: String
    var sourceUrl: String
    var mimeType: String
    var status: BrowserDownloadStatus
    var progress: Double
    var downloadedBytes: Int64
    var totalBytes: Int64
    var localFileName: String?
    var customSavedPath: String?
    var createdAt: TimeInterval
    var errorMessage: String?
    var importedToUnsignedIpa: Bool = false
    var speedBytesPerSec: Int64 = 0
    var customSubPath: String? = nil
    var refererUrl: String? = nil
    var threadCount: Int = 4
    var vodTitle: String = ""
    var episodeTitle: String = ""
    var siteKey: String = ""
    var siteApi: String = ""
    var vodId: String = ""

    init(
        id: String = UUID().uuidString,
        fileName: String,
        sourceUrl: String,
        mimeType: String,
        status: BrowserDownloadStatus,
        progress: Double,
        downloadedBytes: Int64,
        totalBytes: Int64,
        localFileName: String? = nil,
        customSavedPath: String? = nil,
        createdAt: TimeInterval,
        errorMessage: String? = nil,
        importedToUnsignedIpa: Bool = false,
        speedBytesPerSec: Int64 = 0,
        customSubPath: String? = nil,
        refererUrl: String? = nil,
        threadCount: Int = 4,
        vodTitle: String = "",
        episodeTitle: String = "",
        siteKey: String = "",
        siteApi: String = "",
        vodId: String = ""
    ) {
        self.id = id
        self.fileName = fileName
        self.sourceUrl = sourceUrl
        self.mimeType = mimeType
        self.status = status
        self.progress = progress
        self.downloadedBytes = downloadedBytes
        self.totalBytes = totalBytes
        self.localFileName = localFileName
        self.customSavedPath = customSavedPath
        self.createdAt = createdAt
        self.errorMessage = errorMessage
        self.importedToUnsignedIpa = importedToUnsignedIpa
        self.speedBytesPerSec = speedBytesPerSec
        self.customSubPath = customSubPath
        self.refererUrl = refererUrl
        self.threadCount = threadCount
        self.vodTitle = vodTitle
        self.episodeTitle = episodeTitle
        self.siteKey = siteKey
        self.siteApi = siteApi
        self.vodId = vodId
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        fileName = try c.decode(String.self, forKey: .fileName)
        sourceUrl = try c.decode(String.self, forKey: .sourceUrl)
        mimeType = try c.decode(String.self, forKey: .mimeType)
        status = try c.decode(BrowserDownloadStatus.self, forKey: .status)
        progress = try c.decodeIfPresent(Double.self, forKey: .progress) ?? 0
        downloadedBytes = try c.decodeIfPresent(Int64.self, forKey: .downloadedBytes) ?? 0
        totalBytes = try c.decodeIfPresent(Int64.self, forKey: .totalBytes) ?? -1
        localFileName = try c.decodeIfPresent(String.self, forKey: .localFileName)
        customSavedPath = try c.decodeIfPresent(String.self, forKey: .customSavedPath)
        createdAt = try c.decodeIfPresent(TimeInterval.self, forKey: .createdAt) ?? Date().timeIntervalSince1970
        errorMessage = try c.decodeIfPresent(String.self, forKey: .errorMessage)
        importedToUnsignedIpa = try c.decodeIfPresent(Bool.self, forKey: .importedToUnsignedIpa) ?? false
        speedBytesPerSec = try c.decodeIfPresent(Int64.self, forKey: .speedBytesPerSec) ?? 0
        customSubPath = try c.decodeIfPresent(String.self, forKey: .customSubPath)
        refererUrl = try c.decodeIfPresent(String.self, forKey: .refererUrl)
        threadCount = try c.decodeIfPresent(Int.self, forKey: .threadCount) ?? 4
        vodTitle = try c.decodeIfPresent(String.self, forKey: .vodTitle) ?? ""
        episodeTitle = try c.decodeIfPresent(String.self, forKey: .episodeTitle) ?? ""
        siteKey = try c.decodeIfPresent(String.self, forKey: .siteKey) ?? ""
        siteApi = try c.decodeIfPresent(String.self, forKey: .siteApi) ?? ""
        vodId = try c.decodeIfPresent(String.self, forKey: .vodId) ?? ""
    }
}

@MainActor
final class BrowserDownloadManager: ObservableObject {
    static let shared = BrowserDownloadManager()

    @Published var items: [BrowserDownloadItem] = []
    var pendingTvBoxPlayRequest: (folderTitle: String, items: [BrowserDownloadItem], clickedIndex: Int)? = nil

    private let fm = FileManager.default
    private var downloadsDir: URL {
        let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first!
        return docs.appendingPathComponent("Downloads", isDirectory: true)
    }
    private var metaURL: URL { downloadsDir.appendingPathComponent("downloads_meta.json") }
    private var activeTasks: [String: Task<Void, Never>] = [:]
    nonisolated private let dlSession: URLSession = ProxyManager.makeDownloadSession(timeoutSec: 15, resourceTimeoutSec: 3600)
    nonisolated private let hlsSession: URLSession = ProxyManager.makeDownloadSession(timeoutSec: 12, resourceTimeoutSec: 35)
    private var pendingQueue: [(String, URL?)] = []

    var maxConcurrentDownloads: Int {
        let v = UserDefaults.standard.integer(forKey: "browser_max_concurrent_downloads")
        return v > 0 ? min(8, max(1, v)) : 3
    }

    func setMaxConcurrentDownloads(_ count: Int) {
        UserDefaults.standard.set(min(8, max(1, count)), forKey: "browser_max_concurrent_downloads")
        drainQueue()
    }

    private func enqueueOrLaunch(item: BrowserDownloadItem, customSaveDir: URL?) {
        pendingQueue.removeAll { $0.0 == item.id }
        if activeTasks.count < maxConcurrentDownloads {
            launchDownloadTask(item: item, customDirURL: customSaveDir)
        } else {
            pendingQueue.append((item.id, customSaveDir))
        }
    }

    private func drainQueue() {
        while activeTasks.count < maxConcurrentDownloads, !pendingQueue.isEmpty {
            let (nextId, dir) = pendingQueue.removeFirst()
            if let nextItem = items.first(where: { $0.id == nextId && $0.status == .downloading }),
               !pausedIds.contains(nextId) {
                launchDownloadTask(item: nextItem, customDirURL: dir)
            }
        }
    }
    private var pausedIds = Set<String>()
    private var speedSamples: [String: (time: Date, bytes: Int64)] = [:]

    private init() {
        ensureDir()
        loadMeta()
    }

    private func ensureDir() {
        if !fm.fileExists(atPath: downloadsDir.path) {
            try? fm.createDirectory(at: downloadsDir, withIntermediateDirectories: true)
        }
    }

    private func loadMeta() {
        guard let data = try? Data(contentsOf: metaURL),
              let decoded = try? JSONDecoder().decode([BrowserDownloadItem].self, from: data) else {
            return
        }
        var didMigrate = false
        items = decoded.map { item in
            var copy = item
            if copy.status == .downloading {
                copy.status = .failed
                copy.errorMessage = "下载已中断"
                didMigrate = true
            }
            if let resolved = resolveMigratedDocumentsURL(for: copy),
               copy.customSavedPath != resolved.path {
                copy.customSavedPath = resolved.path
                if copy.localFileName == nil || copy.localFileName?.isEmpty == true {
                    copy.localFileName = resolved.lastPathComponent
                }
                didMigrate = true
            }
            return copy
        }
        if didMigrate {
            saveMeta()
        }
    }

    private func saveMeta() {
        if let data = try? JSONEncoder().encode(items) {
            try? data.write(to: metaURL, options: .atomic)
        }
    }

    var defaultDownloadsDisplayPath: String {
        "Jools/Downloads"
    }

    private func resolveMigratedDocumentsURL(for item: BrowserDownloadItem) -> URL? {
        let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first!
        if let customPath = item.customSavedPath {
            if fm.fileExists(atPath: customPath) {
                return URL(fileURLWithPath: customPath)
            }
            if let range = customPath.range(of: "/Documents/", options: .backwards) {
                let rel = String(customPath[range.upperBound...]).trimmingCharacters(in: CharacterSet(charactersIn: "/"))
                if !rel.isEmpty {
                    let migrated = docs.appendingPathComponent(rel)
                    if fm.fileExists(atPath: migrated.path) {
                        return migrated
                    }
                }
            }
        }
        if let rawSub = item.customSubPath?.trimmingCharacters(in: .whitespacesAndNewlines),
           !rawSub.isEmpty,
           rawSub != defaultDownloadsDisplayPath {
            let cleaned = rawSub
                .replacingOccurrences(of: "\\", with: "/")
                .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
                .replacingOccurrences(of: "Jools/", with: "")
            if !cleaned.isEmpty && cleaned != "Downloads" {
                let candidateNames = [item.localFileName, item.fileName].compactMap { $0 }.filter { !$0.isEmpty }
                for name in candidateNames {
                    let subURL = docs.appendingPathComponent(cleaned, isDirectory: true).appendingPathComponent(name)
                    if fm.fileExists(atPath: subURL.path) {
                        return subURL
                    }
                }
            }
        }
        return nil
    }

    func localFileURL(for item: BrowserDownloadItem) -> URL? {
        if let migrated = resolveMigratedDocumentsURL(for: item) {
            return migrated
        }
        guard let name = item.localFileName else { return nil }
        let u = downloadsDir.appendingPathComponent(name)
        return fm.fileExists(atPath: u.path) ? u : nil
    }

    func startDownload(
        urlStr: String,
        suggestedName: String? = nil,
        mimeType: String = "",
        customDirURL: URL? = nil,
        customSubPath: String? = nil,
        refererUrl: String? = nil,
        threadCount: Int = 4,
        vodTitle: String = "",
        episodeTitle: String = "",
        siteKey: String = "",
        siteApi: String = "",
        vodId: String = ""
    ) {
        ensureDir()
        guard let url = URL(string: urlStr) else { return }

        let rawName = (suggestedName?.trimmingCharacters(in: .whitespacesAndNewlines)).flatMap { $0.isEmpty ? nil : $0 }
            ?? (url.lastPathComponent.isEmpty ? "download_\(Int(Date().timeIntervalSince1970))" : url.lastPathComponent)
        let safeName = rawName.replacingOccurrences(of: "/", with: "_")
        let id = UUID().uuidString

        let item = BrowserDownloadItem(
            id: id,
            fileName: safeName,
            sourceUrl: urlStr,
            mimeType: mimeType,
            status: .downloading,
            progress: 0,
            downloadedBytes: 0,
            totalBytes: -1,
            localFileName: nil,
            createdAt: Date().timeIntervalSince1970,
            errorMessage: nil,
            importedToUnsignedIpa: false,
            speedBytesPerSec: 0,
            customSubPath: customSubPath,
            refererUrl: refererUrl,
            threadCount: max(1, min(16, threadCount)),
            vodTitle: vodTitle,
            episodeTitle: episodeTitle,
            siteKey: siteKey,
            siteApi: siteApi,
            vodId: vodId
        )
        items.insert(item, at: 0)
        saveMeta()
        enqueueOrLaunch(item: item, customSaveDir: customDirURL)
    }

    func pauseDownload(_ item: BrowserDownloadItem) {
        pausedIds.insert(item.id)
        pendingQueue.removeAll { $0.0 == item.id }
        activeTasks[item.id]?.cancel()
        activeTasks.removeValue(forKey: item.id)
        drainQueue()
        if let idx = items.firstIndex(where: { $0.id == item.id }) {
            items[idx].status = .paused
            items[idx].speedBytesPerSec = 0
            saveMeta()
        }
    }

    func resumeDownload(_ item: BrowserDownloadItem) {
        guard let idx = items.firstIndex(where: { $0.id == item.id }) else { return }
        guard items[idx].status != .downloading && items[idx].status != .completed else { return }
        pausedIds.remove(item.id)
        items[idx].status = .downloading
        items[idx].errorMessage = nil
        items[idx].speedBytesPerSec = 0
        saveMeta()
        enqueueOrLaunch(item: items[idx], customSaveDir: nil)
    }

    func retryDownload(_ item: BrowserDownloadItem) {
        resumeDownload(item)
    }

    @discardableResult
    func createPreparingTask(
        suggestedName: String,
        customSubPath: String?,
        threadCount: Int,
        vodTitle: String,
        episodeTitle: String,
        statusMessage: String = "正在搜索可用下载源..."
    ) -> BrowserDownloadItem {
        ensureDir()
        let safeName = suggestedName.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "/", with: "_")
        let id = UUID().uuidString
        let item = BrowserDownloadItem(
            id: id,
            fileName: safeName,
            sourceUrl: "",
            mimeType: "video/mp4",
            status: .downloading,
            progress: 0,
            downloadedBytes: 0,
            totalBytes: -1,
            localFileName: nil,
            createdAt: Date().timeIntervalSince1970,
            errorMessage: statusMessage,
            importedToUnsignedIpa: false,
            speedBytesPerSec: 0,
            customSubPath: customSubPath,
            refererUrl: nil,
            threadCount: max(1, min(16, threadCount)),
            vodTitle: vodTitle,
            episodeTitle: episodeTitle
        )
        items.insert(item, at: 0)
        saveMeta()
        return item
    }

    func setTaskStatusMessage(id: String, status: BrowserDownloadStatus, errorMessage: String?) {
        guard let idx = items.firstIndex(where: { $0.id == id }) else { return }
        items[idx].status = status
        items[idx].errorMessage = errorMessage
        items[idx].speedBytesPerSec = 0
        saveMeta()
    }

    func replaceSourceAndRestart(
        id: String,
        newUrl: String,
        siteKey: String,
        siteApi: String,
        vodId: String
    ) {
        guard let idx = items.firstIndex(where: { $0.id == id }) else { return }
        pausedIds.remove(id)
        pendingQueue.removeAll { $0.0 == id }
        activeTasks[id]?.cancel()
        activeTasks.removeValue(forKey: id)
        try? fm.removeItem(at: partFileURL(for: id))
        try? fm.removeItem(at: hlsSegDirURL(for: id))
        items[idx].sourceUrl = newUrl
        items[idx].siteKey = siteKey
        items[idx].siteApi = siteApi
        items[idx].vodId = vodId
        items[idx].status = .downloading
        items[idx].downloadedBytes = 0
        items[idx].totalBytes = 0
        items[idx].speedBytesPerSec = 0
        items[idx].errorMessage = nil
        items[idx].localFileName = nil
        items[idx].customSavedPath = nil
        saveMeta()
        enqueueOrLaunch(item: items[idx], customSaveDir: nil)
    }

    private func partFileURL(for id: String) -> URL {
        let cache = fm.temporaryDirectory.appendingPathComponent("jools_dl_parts", isDirectory: true)
        try? fm.createDirectory(at: cache, withIntermediateDirectories: true)
        return cache.appendingPathComponent("\(id).part")
    }

    private func hlsSegDirURL(for id: String) -> URL {
        let cache = fm.temporaryDirectory.appendingPathComponent("jools_dl_parts", isDirectory: true)
            .appendingPathComponent("hls_\(id)", isDirectory: true)
        try? fm.createDirectory(at: cache, withIntermediateDirectories: true)
        return cache
    }

    private func launchDownloadTask(item: BrowserDownloadItem, customDirURL: URL?) {
        activeTasks[item.id]?.cancel()
        pausedIds.remove(item.id)
        let id = item.id
        let urlStr = item.sourceUrl
        let safeName = item.fileName
        let mimeType = item.mimeType
        let customSubPath = item.customSubPath
        let refererUrl = item.refererUrl
        let threads = max(1, min(16, item.threadCount))

        let task = Task {
            let candidates = GitHubMirrorHelper.buildCandidateURLs(urlStr)
            var lastError: Error = NSError(domain: "JoolsDownload", code: -1, userInfo: [
                NSLocalizedDescriptionKey: "下载失败"
            ])
            var succeeded = false

            for candStr in candidates {
                guard let candURL = URL(string: candStr) else { continue }
                var destURLToClean: URL? = nil
                do {
                    let partURL = partFileURL(for: id)
                    let existingPartSize = (try? fm.attributesOfItem(atPath: partURL.path)[.size] as? NSNumber)?.int64Value ?? 0
                    var req = URLRequest(url: candURL, timeoutInterval: 60)
                    req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
                    if existingPartSize > 0 {
                        req.setValue("bytes=\(existingPartSize)-", forHTTPHeaderField: "Range")
                    }
                    if let ref = refererUrl, !ref.isEmpty {
                        req.setValue(ref, forHTTPHeaderField: "Referer")
                        if let ru = URL(string: ref), let scheme = ru.scheme, let host = ru.host {
                            let portStr = ru.port.map { ":\($0)" } ?? ""
                            req.setValue("\(scheme)://\(host)\(portStr)", forHTTPHeaderField: "Origin")
                        }
                    }

                    let proxyDict = ProxyManager.shared.activeConnectionProxyDictionary()
                    let chunkStream = BackgroundChunkStream()
                    let (response, byteChunks) = try await chunkStream.start(request: req, proxyDict: proxyDict)
                    let httpStatus = (response as? HTTPURLResponse)?.statusCode ?? 200
                    let isPartialResume = (httpStatus == 206 && existingPartSize > 0)
                    if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode), http.statusCode != 206 {
                        throw NSError(domain: "JoolsDownload", code: http.statusCode, userInfo: [
                            NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"
                        ])
                    }

                    let respMime = (response.mimeType ?? "").lowercased()
                    let extLower = (safeName as NSString).pathExtension.lowercased()
                    let requiresBinary = ["ipa", "zip", "p12", "mobileprovision", "apk"].contains(extLower)
                    if requiresBinary && respMime.contains("text/html") {
                        throw NSError(domain: "JoolsDownload", code: -2, userInfo: [
                            NSLocalizedDescriptionKey: "镜像返回了网页而非安装包"
                        ])
                    }
                    let isVideoWanted = mimeType.lowercased().hasPrefix("video/") ||
                        ["mp4", "mov", "mkv", "webm", "m4v", "ts", "m3u8"].contains(extLower)
                    if isVideoWanted && respMime.contains("text/html") {
                        throw NSError(domain: "JoolsDownload", code: -2, userInfo: [
                            NSLocalizedDescriptionKey: "服务器返回了网页而非视频文件"
                        ])
                    }

                    let expected = isPartialResume && response.expectedContentLength > 0 ? (existingPartSize + response.expectedContentLength) : response.expectedContentLength
                    var resolvedName = safeName
                    let hasExplicitMediaTitle = !item.vodTitle.isEmpty || !item.episodeTitle.isEmpty
                    if !hasExplicitMediaTitle,
                       let respName = response.suggestedFilename,
                       !respName.isEmpty,
                       respName != "Unknown",
                       !respName.lowercased().hasSuffix(".html") {
                        resolvedName = respName.replacingOccurrences(of: "/", with: "_")
                    }

                    var targetDir = downloadsDir
                    var usingSecurityScope = false
                    if let customURL = customDirURL {
                        usingSecurityScope = customURL.startAccessingSecurityScopedResource()
                        targetDir = customURL
                    } else if let rawSub = customSubPath?.trimmingCharacters(in: .whitespacesAndNewlines),
                              !rawSub.isEmpty,
                              rawSub != defaultDownloadsDisplayPath {
                        let cleaned = rawSub
                            .replacingOccurrences(of: "\\", with: "/")
                            .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
                            .replacingOccurrences(of: "Jools/", with: "")
                        if !cleaned.isEmpty && cleaned != "Downloads" {
                            let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first!
                            let subDir = docs.appendingPathComponent(cleaned, isDirectory: true)
                            try? fm.createDirectory(at: subDir, withIntermediateDirectories: true)
                            targetDir = subDir
                        }
                    }
                    defer {
                        if usingSecurityScope, let customURL = customDirURL {
                            customURL.stopAccessingSecurityScopedResource()
                        }
                    }

                    let storedName = (customDirURL != nil || targetDir != downloadsDir)
                        ? resolvedName
                        : "\(Int(Date().timeIntervalSince1970))_\(resolvedName)"
                    let destURL = targetDir.appendingPathComponent(storedName)
                    destURLToClean = destURL
                    if !isPartialResume || !fm.fileExists(atPath: partURL.path) {
                        if fm.fileExists(atPath: partURL.path) { try? fm.removeItem(at: partURL) }
                        fm.createFile(atPath: partURL.path, contents: nil)
                    }
                    let handle = try FileHandle(forWritingTo: partURL)
                    if isPartialResume { try handle.seekToEnd() }
                    defer { try? handle.close() }

                    let needsZipHeader = ["ipa", "zip"].contains((resolvedName as NSString).pathExtension.lowercased())
                    let isUrlM3u8 = candURL.pathExtension.lowercased() == "m3u8" || respMime.contains("mpegurl")
                    let initialReceived: Int64 = isPartialResume ? existingPartSize : 0
                    let streamResult: (received: Int64, detectedM3u8: Bool, m3u8Buffer: Data, trailingBuffer: Data) = try await Task.detached(priority: .userInitiated) {
                        var buffer = Data()
                        buffer.reserveCapacity(512 * 1024)
                        var received: Int64 = initialReceived
                        var lastUiUpdate = Date()
                        var headerChecked = false
                        var detectedM3u8 = isUrlM3u8
                        var m3u8Checked = isUrlM3u8
                        var m3u8Buffer = Data()

                        for try await chunk in byteChunks {
                            if Task.isCancelled { throw CancellationError() }
                            if detectedM3u8 {
                                m3u8Buffer.append(chunk)
                                received += Int64(chunk.count)
                                continue
                            }
                            buffer.append(chunk)
                            received += Int64(chunk.count)

                            if !m3u8Checked && received >= 7 {
                                m3u8Checked = true
                                let head = String(data: buffer.prefix(16), encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                                if head.hasPrefix("#EXTM3U") {
                                    detectedM3u8 = true
                                    m3u8Buffer.append(buffer)
                                    buffer.removeAll(keepingCapacity: true)
                                    continue
                                }
                            }

                            if needsZipHeader && !headerChecked && buffer.count >= 4 {
                                headerChecked = true
                                if buffer[0] != 0x50 || buffer[1] != 0x4B {
                                    throw NSError(domain: "JoolsDownload", code: -3, userInfo: [
                                        NSLocalizedDescriptionKey: "下载内容不是有效的 ZIP/IPA 安装包（可能被镜像拦截）"
                                    ])
                                }
                            }

                            if buffer.count >= 256 * 1024 {
                                try handle.write(contentsOf: buffer)
                                buffer.removeAll(keepingCapacity: true)
                                if Date().timeIntervalSince(lastUiUpdate) >= 0.25 {
                                    lastUiUpdate = Date()
                                    let snapReceived = received
                                    await MainActor.run {
                                        self.updateProgress(id: id, downloaded: snapReceived, total: expected, fileName: resolvedName)
                                    }
                                }
                            }
                        }
                        return (received, detectedM3u8, m3u8Buffer, buffer)
                    }.value
                    var received = streamResult.received
                    let detectedM3u8 = streamResult.detectedM3u8
                    let m3u8Buffer = streamResult.m3u8Buffer
                    var buffer = streamResult.trailingBuffer

                    if detectedM3u8 {
                        try handle.close()
                        let playlistStr = String(data: m3u8Buffer, encoding: .utf8) ?? ""
                        let hlsInfo = try await downloadHlsSegments(
                            id: id,
                            playlistUrl: response.url ?? candURL,
                            playlistText: playlistStr,
                            refererUrl: refererUrl ?? candStr,
                            segDir: hlsSegDirURL(for: id),
                            threads: threads,
                            destURL: destURL
                        )
                        received = (try? fm.attributesOfItem(atPath: destURL.path)[.size] as? NSNumber)?.int64Value ?? 0
                        if let audioURL = hlsInfo.audioURL {
                            let baseName = (resolvedName as NSString).deletingPathExtension
                            let mp4Name = baseName + ".mp4"
                            let tmpVid = fm.temporaryDirectory.appendingPathComponent("hls_vid_\(id).\(hlsInfo.isFmp4 ? "mp4" : "ts")")
                            try? fm.removeItem(at: tmpVid)
                            try? fm.moveItem(at: destURL, to: tmpVid)
                            let mp4Dest = targetDir.appendingPathComponent(
                                (customDirURL != nil || targetDir != downloadsDir)
                                ? mp4Name
                                : "\(Int(Date().timeIntervalSince1970))_\(mp4Name)"
                            )
                            try? fm.removeItem(at: mp4Dest)
                            let muxed = await muxVideoAndAudioToMp4(videoURL: tmpVid, audioURL: audioURL, mp4URL: mp4Dest)
                            try? fm.removeItem(at: audioURL)
                            if muxed,
                               let sz = (try? fm.attributesOfItem(atPath: mp4Dest.path)[.size] as? NSNumber)?.int64Value,
                               sz > 1024 {
                                try? fm.removeItem(at: tmpVid)
                                received = sz
                                resolvedName = mp4Name
                                destURLToClean = mp4Dest
                            } else {
                                try? fm.moveItem(at: tmpVid, to: destURL)
                            }
                        } else if !hlsInfo.isFmp4 {
                            let baseName = (resolvedName as NSString).deletingPathExtension
                            let mp4Name = baseName + ".mp4"
                            let tmpTs = fm.temporaryDirectory.appendingPathComponent("hls_\(id).ts")
                            try? fm.removeItem(at: tmpTs)
                            try? fm.moveItem(at: destURL, to: tmpTs)
                            let mp4Dest = targetDir.appendingPathComponent(
                                (customDirURL != nil || targetDir != downloadsDir)
                                ? mp4Name
                                : "\(Int(Date().timeIntervalSince1970))_\(mp4Name)"
                            )
                            try? fm.removeItem(at: mp4Dest)
                            let converted = await remuxTsToMp4(tsURL: tmpTs, mp4URL: mp4Dest)
                            if converted,
                               let sz = (try? fm.attributesOfItem(atPath: mp4Dest.path)[.size] as? NSNumber)?.int64Value,
                               sz > 1024 {
                                try? fm.removeItem(at: tmpTs)
                                received = sz
                                resolvedName = mp4Name
                                destURLToClean = mp4Dest
                            } else {
                                let tsName = baseName + ".ts"
                                let tsDest = targetDir.appendingPathComponent(
                                    (customDirURL != nil || targetDir != downloadsDir)
                                    ? tsName
                                    : "\(Int(Date().timeIntervalSince1970))_\(tsName)"
                                )
                                try? fm.removeItem(at: tsDest)
                                try? fm.moveItem(at: tmpTs, to: tsDest)
                                resolvedName = tsName
                                destURLToClean = tsDest
                            }
                        }
                    } else {
                        if !buffer.isEmpty {
                            try handle.write(contentsOf: buffer)
                        }
                        try handle.close()
                        if fm.fileExists(atPath: destURL.path) { try? fm.removeItem(at: destURL) }
                        try fm.moveItem(at: partURL, to: destURL)
                    }
                    if needsZipHeader && received < 22 {
                        throw NSError(domain: "JoolsDownload", code: -4, userInfo: [
                            NSLocalizedDescriptionKey: "下载的文件不完整（大小异常）"
                        ])
                    }

                    let importedIpa = false

                    try? fm.removeItem(at: partFileURL(for: id))
                    try? fm.removeItem(at: hlsSegDirURL(for: id))
                    if let idx = items.firstIndex(where: { $0.id == id }) {
                        items[idx].fileName = resolvedName
                        items[idx].status = .completed
                        items[idx].progress = 1.0
                        items[idx].downloadedBytes = received
                        items[idx].totalBytes = max(expected, received)
                        let finalPath = destURLToClean?.path ?? destURL.path
                        items[idx].localFileName = (finalPath as NSString).lastPathComponent
                        items[idx].customSavedPath = finalPath
                        items[idx].importedToUnsignedIpa = importedIpa
                        saveMeta()
                    }
                    succeeded = true
                    break
                } catch {
                    if let d = destURLToClean { try? fm.removeItem(at: d) }
                    lastError = error
                    if Task.isCancelled { break }
                }
            }

            if !succeeded {
                let wasPaused = pausedIds.remove(id) != nil
                if let idx = items.firstIndex(where: { $0.id == id }) {
                    items[idx].status = wasPaused ? .paused : .failed
                    items[idx].speedBytesPerSec = 0
                    items[idx].errorMessage = wasPaused ? nil : lastError.localizedDescription
                    saveMeta()
                }
            }
            activeTasks.removeValue(forKey: id)
            drainQueue()
        }
        activeTasks[id] = task
    }

    nonisolated private func fetchHlsData(url: URL, refererUrl: String?) async throws -> Data {
        var req = URLRequest(url: url, timeoutInterval: 15)
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
        if let ref = refererUrl, !ref.isEmpty {
            req.setValue(ref, forHTTPHeaderField: "Referer")
            if let ru = URL(string: ref), let scheme = ru.scheme, let host = ru.host {
                let portStr = ru.port.map { ":\($0)" } ?? ""
                req.setValue("\(scheme)://\(host)\(portStr)", forHTTPHeaderField: "Origin")
            }
        }
        let (data, resp) = try await hlsSession.data(for: req)
        if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw NSError(domain: "JoolsDownload", code: http.statusCode, userInfo: [
                NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"
            ])
        }
        return data
    }

    private func parseHlsAttr(_ line: String, key: String) -> String? {
        let pattern = "(?:^|,|\\s)\(key)=(?:\"([^\"]*)\"|([^,]*))"
        guard let regex = try? NSRegularExpression(pattern: pattern),
              let match = regex.firstMatch(in: line, range: NSRange(line.startIndex..., in: line)) else {
            return nil
        }
        if let r1 = Range(match.range(at: 1), in: line) {
            return String(line[r1]).trimmingCharacters(in: .whitespaces)
        }
        if let r2 = Range(match.range(at: 2), in: line) {
            return String(line[r2]).trimmingCharacters(in: .whitespaces)
        }
        return nil
    }

    nonisolated private func buildHlsIvData(ivHex: String?, seq: UInt64) -> Data {
        var iv = [UInt8](repeating: 0, count: 16)
        if let hex = ivHex, !hex.isEmpty {
            let clean = hex.replacingOccurrences(of: "0x", with: "", options: .caseInsensitive)
            let padded = String(repeating: "0", count: max(0, 32 - clean.count)) + clean
            let tail = String(padded.suffix(32))
            for i in 0..<16 {
                let start = tail.index(tail.startIndex, offsetBy: i * 2)
                let end = tail.index(start, offsetBy: 2)
                iv[i] = UInt8(tail[start..<end], radix: 16) ?? 0
            }
            return Data(iv)
        }
        var s = seq
        for i in stride(from: 15, through: 8, by: -1) {
            iv[i] = UInt8(s & 0xFF)
            s >>= 8
        }
        return Data(iv)
    }

    nonisolated private func decryptAes128Cbc(data: Data, key: Data, iv: Data) -> Data? {
        guard key.count == kCCKeySizeAES128, iv.count == kCCBlockSizeAES128 else { return nil }
        let outLen = data.count + kCCBlockSizeAES128
        var outBytes = [UInt8](repeating: 0, count: outLen)
        var numBytesDecrypted: size_t = 0
        let status = data.withUnsafeBytes { dataPtr in
            key.withUnsafeBytes { keyPtr in
                iv.withUnsafeBytes { ivPtr in
                    CCCrypt(
                        CCOperation(kCCDecrypt),
                        CCAlgorithm(kCCAlgorithmAES),
                        CCOptions(kCCOptionPKCS7Padding),
                        keyPtr.baseAddress, kCCKeySizeAES128,
                        ivPtr.baseAddress,
                        dataPtr.baseAddress, data.count,
                        &outBytes, outLen,
                        &numBytesDecrypted
                    )
                }
            }
        }
        guard status == kCCSuccess else { return nil }
        return Data(bytes: outBytes, count: numBytesDecrypted)
    }

    private func resolveHlsAudioUri(masterText: String, audioGroupId: String?) -> String? {
        let audioLines = masterText.components(separatedBy: .newlines)
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter {
                $0.hasPrefix("#EXT-X-MEDIA:") &&
                (parseHlsAttr($0, key: "TYPE")?.uppercased() == "AUDIO") &&
                !(parseHlsAttr($0, key: "URI") ?? "").isEmpty
            }
        guard !audioLines.isEmpty else { return nil }
        let groupMatched: [String]
        if let gid = audioGroupId, !gid.isEmpty {
            groupMatched = audioLines.filter { parseHlsAttr($0, key: "GROUP-ID") == gid }
        } else {
            groupMatched = []
        }
        let candidates = groupMatched.isEmpty ? audioLines : groupMatched
        let chosen = candidates.first(where: { parseHlsAttr($0, key: "DEFAULT")?.uppercased() == "YES" })
            ?? candidates.first(where: { parseHlsAttr($0, key: "AUTOSELECT")?.uppercased() == "YES" })
            ?? candidates.first!
        return parseHlsAttr(chosen, key: "URI")
    }

    private func downloadHlsSegments(
        id: String,
        playlistUrl: URL,
        playlistText: String,
        refererUrl: String?,
        segDir: URL,
        threads: Int,
        destURL: URL
    ) async throws -> (isFmp4: Bool, audioURL: URL?) {
        var mediaUrl = playlistUrl
        var mediaText = playlistText
        var audioPlaylistURL: URL? = nil

        if mediaText.contains("#EXT-X-STREAM-INF") {
            let lines = mediaText.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            var bestBw: Int64 = -1
            var bestUri: String?
            var bestInfLine: String?
            for i in 0..<lines.count {
                let line = lines[i]
                if line.hasPrefix("#EXT-X-STREAM-INF") {
                    let bw = Int64(parseHlsAttr(line, key: "BANDWIDTH") ?? "0") ?? 0
                    if let next = lines.dropFirst(i + 1).first(where: { !$0.isEmpty && !$0.hasPrefix("#") }), bw >= bestBw {
                        bestBw = bw
                        bestUri = next
                        bestInfLine = line
                    }
                }
            }
            guard let chosen = bestUri, let resolved = URL(string: chosen, relativeTo: mediaUrl)?.absoluteURL else {
                throw NSError(domain: "JoolsDownload", code: -5, userInfo: [NSLocalizedDescriptionKey: "未找到可用视频流"])
            }
            let audioGroupId = bestInfLine.flatMap { parseHlsAttr($0, key: "AUDIO") }
            if let audioRel = resolveHlsAudioUri(masterText: mediaText, audioGroupId: audioGroupId),
               let resolvedAudio = URL(string: audioRel, relativeTo: playlistUrl)?.absoluteURL {
                audioPlaylistURL = resolvedAudio
            }
            mediaUrl = resolved
            let subData = try await fetchHlsData(url: mediaUrl, refererUrl: refererUrl)
            mediaText = String(data: subData, encoding: .utf8) ?? ""
        }

        let videoIsFmp4 = try await downloadSingleHlsMediaPlaylist(
            id: id,
            mediaUrl: mediaUrl,
            mediaText: mediaText,
            refererUrl: refererUrl,
            segDir: segDir,
            threads: threads,
            destURL: destURL,
            reportProgress: true
        )

        var downloadedAudioURL: URL? = nil
        if let aUrl = audioPlaylistURL {
            if let aData = try? await fetchHlsData(url: aUrl, refererUrl: refererUrl),
               let aText = String(data: aData, encoding: .utf8), !aText.isEmpty {
                let isAudioFmp4 = aText.contains("#EXT-X-MAP:")
                let audioExt = isAudioFmp4 ? "m4a" : (aText.contains(".aac") ? "aac" : "ts")
                let tmpAudio = fm.temporaryDirectory.appendingPathComponent("hls_aud_\(id).\(audioExt)")
                try? fm.removeItem(at: tmpAudio)
                let aSegDir = segDir.appendingPathComponent("audio", isDirectory: true)
                _ = try? await downloadSingleHlsMediaPlaylist(
                    id: id,
                    mediaUrl: aUrl,
                    mediaText: aText,
                    refererUrl: refererUrl,
                    segDir: aSegDir,
                    threads: threads,
                    destURL: tmpAudio,
                    reportProgress: false
                )
                if let sz = (try? fm.attributesOfItem(atPath: tmpAudio.path)[.size] as? NSNumber)?.int64Value, sz > 0 {
                    downloadedAudioURL = tmpAudio
                }
            }
        }

        return (isFmp4: videoIsFmp4, audioURL: downloadedAudioURL)
    }

    private func downloadSingleHlsMediaPlaylist(
        id: String,
        mediaUrl: URL,
        mediaText: String,
        refererUrl: String?,
        segDir: URL,
        threads: Int,
        destURL: URL,
        reportProgress: Bool
    ) async throws -> Bool {

        var mediaSeq: UInt64 = 0
        var curKeyUri: URL?
        var curKeyIv: String?
        var mapUri: URL?
        var pendingDur: Double = 0
        var totalSegsParsed: UInt64 = 0
        typealias SegTuple = (url: URL, seq: UInt64, keyUri: URL?, ivHex: String?)
        var blocks: [(items: [SegTuple], durSec: Double)] = [([], 0)]

        for rawLine in mediaText.components(separatedBy: .newlines) {
            let line = rawLine.trimmingCharacters(in: .whitespacesAndNewlines)
            if line.isEmpty { continue }
            if line.hasPrefix("#EXT-X-MEDIA-SEQUENCE:") {
                mediaSeq = UInt64(line.replacingOccurrences(of: "#EXT-X-MEDIA-SEQUENCE:", with: "").trimmingCharacters(in: .whitespaces)) ?? 0
            } else if line.hasPrefix("#EXT-X-DISCONTINUITY") {
                if !blocks[blocks.count - 1].items.isEmpty {
                    blocks.append(([], 0))
                }
            } else if line.hasPrefix("#EXTINF:") {
                let after = line.replacingOccurrences(of: "#EXTINF:", with: "")
                let numStr = after.split(separator: ",").first.map(String.init)?.trimmingCharacters(in: .whitespaces) ?? ""
                pendingDur = Double(numStr) ?? 0
            } else if line.hasPrefix("#EXT-X-KEY:") {
                let method = (parseHlsAttr(line, key: "METHOD") ?? "NONE").uppercased()
                if method == "NONE" {
                    curKeyUri = nil
                    curKeyIv = nil
                } else if method == "AES-128" {
                    if let u = parseHlsAttr(line, key: "URI") {
                        curKeyUri = URL(string: u, relativeTo: mediaUrl)?.absoluteURL
                    }
                    curKeyIv = parseHlsAttr(line, key: "IV")
                }
            } else if line.hasPrefix("#EXT-X-MAP:") {
                if mapUri == nil, let u = parseHlsAttr(line, key: "URI") {
                    mapUri = URL(string: u, relativeTo: mediaUrl)?.absoluteURL
                }
            } else if !line.hasPrefix("#") {
                if let segUrl = URL(string: line, relativeTo: mediaUrl)?.absoluteURL {
                    blocks[blocks.count - 1].items.append((segUrl, mediaSeq + totalSegsParsed, curKeyUri, curKeyIv))
                    blocks[blocks.count - 1].durSec += (pendingDur > 0 ? pendingDur : 4.0)
                    pendingDur = 0
                    totalSegsParsed += 1
                }
            }
        }

        let nonEmptyBlocks = blocks.filter { !$0.items.isEmpty }
        let segments: [SegTuple]
        if nonEmptyBlocks.count >= 2 {
            let maxDur = nonEmptyBlocks.map(\.durSec).max() ?? 0
            if maxDur >= 180.0 {
                let kept = nonEmptyBlocks.filter { !($0.durSec <= 95.0 && $0.durSec < maxDur * 0.15) }
                segments = (kept.isEmpty ? nonEmptyBlocks : kept).flatMap { $0.items }
            } else {
                segments = nonEmptyBlocks.flatMap { $0.items }
            }
        } else {
            segments = nonEmptyBlocks.flatMap { $0.items }
        }

        guard !segments.isEmpty else {
            throw NSError(domain: "JoolsDownload", code: -6, userInfo: [NSLocalizedDescriptionKey: "播放列表中没有视频分片"])
        }

        try? fm.createDirectory(at: segDir, withIntermediateDirectories: true)
        var totalDownloaded: Int64 = 0
        let totalCount = segments.count

        let initFile = segDir.appendingPathComponent("init.bin")
        if let initUrl = mapUri {
            if !fm.fileExists(atPath: initFile.path) {
                let initData = try await fetchHlsData(url: initUrl, refererUrl: refererUrl)
                try initData.write(to: initFile)
            }
            totalDownloaded += (try? fm.attributesOfItem(atPath: initFile.path)[.size] as? NSNumber)?.int64Value ?? 0
        }

        // Pre-fetch unique keys with 3x retry
        var keyCache: [URL: Data] = [:]
        for seg in segments {
            if let kUrl = seg.keyUri, keyCache[kUrl] == nil {
                var fetchedKey: Data? = nil
                for ka in 0..<3 {
                    if let d = try? await fetchHlsData(url: kUrl, refererUrl: refererUrl), !d.isEmpty {
                        fetchedKey = d
                        break
                    }
                    if ka < 2 { try? await Task.sleep(nanoseconds: 250_000_000) }
                }
                if let fetchedKey {
                    keyCache[kUrl] = fetchedKey
                }
            }
        }

        let maxConcurrent = threads <= 8 ? 16 : max(1, min(24, threads))
        let maxAllowedFailures = max(2, totalCount / 50)
        var doneCount = 0
        var validSegCount = 0
        var failedSegCount = 0
        var nextIdx = 0
        let localKeyCache = keyCache
        let destName = destURL.lastPathComponent

        try await withThrowingTaskGroup(of: (Int64, Bool).self) { (group: inout ThrowingTaskGroup<(Int64, Bool), Error>) in
            let initialCount = min(maxConcurrent, segments.count)
            while nextIdx < initialCount {
                let seg = segments[nextIdx]
                let segURL = segDir.appendingPathComponent(String(format: "seg_%06d.bin", nextIdx))
                let keyData = seg.keyUri.flatMap { localKeyCache[$0] }
                group.addTask {
                    do {
                        let sz = try await self.downloadOneHlsSegment(
                            segUrl: seg.url,
                            seq: seg.seq,
                            ivHex: seg.ivHex,
                            keyData: keyData,
                            refererUrl: refererUrl,
                            segURL: segURL
                        )
                        return (sz, true)
                    } catch is CancellationError {
                        throw CancellationError()
                    } catch {
                        return (0, false)
                    }
                }
                nextIdx += 1
            }

            for try await (segSize, ok) in group {
                if Task.isCancelled { throw CancellationError() }
                doneCount += 1
                if ok && segSize > 0 {
                    validSegCount += 1
                } else if !ok {
                    failedSegCount += 1
                    if failedSegCount > maxAllowedFailures {
                        throw NSError(domain: "JoolsDownload", code: -10, userInfo: [
                            NSLocalizedDescriptionKey: "多个视频分片下载失败，请检查网络或切换播放源"
                        ])
                    }
                }
                totalDownloaded += segSize
                if reportProgress {
                    let avgBytes: Double = Double(totalDownloaded) / Double(max(1, doneCount))
                    let estTotal: Int64 = Int64(avgBytes * Double(totalCount))
                    let safeTotal: Int64 = max(estTotal, totalDownloaded)
                    updateProgress(id: id, downloaded: totalDownloaded, total: safeTotal, fileName: destName)
                }
                if nextIdx < segments.count {
                    let seg = segments[nextIdx]
                    let segURL = segDir.appendingPathComponent(String(format: "seg_%06d.bin", nextIdx))
                    let keyData = seg.keyUri.flatMap { localKeyCache[$0] }
                    group.addTask {
                        do {
                            let sz = try await self.downloadOneHlsSegment(
                                segUrl: seg.url,
                                seq: seg.seq,
                                ivHex: seg.ivHex,
                                keyData: keyData,
                                refererUrl: refererUrl,
                                segURL: segURL
                            )
                            return (sz, true)
                        } catch is CancellationError {
                            throw CancellationError()
                        } catch {
                            return (0, false)
                        }
                    }
                    nextIdx += 1
                }
            }
        }

        if Task.isCancelled { throw CancellationError() }
        if fm.fileExists(atPath: destURL.path) { try? fm.removeItem(at: destURL) }
        fm.createFile(atPath: destURL.path, contents: nil)
        let handle = try FileHandle(forWritingTo: destURL)
        defer { try? handle.close() }
        if mapUri != nil, let initData = try? Data(contentsOf: initFile) {
            try handle.write(contentsOf: initData)
        }
        var mergedBytes: Int64 = 0
        for idx in 0..<segments.count {
            if Task.isCancelled { throw CancellationError() }
            let segURL = segDir.appendingPathComponent(String(format: "seg_%06d.bin", idx))
            if let data = try? Data(contentsOf: segURL) {
                try handle.write(contentsOf: data)
                mergedBytes += Int64(data.count)
            }
        }
        if validSegCount == 0 || mergedBytes < 32 * 1024 {
            try? handle.close()
            try? fm.removeItem(at: destURL)
            throw NSError(domain: "JoolsDownload", code: -11, userInfo: [
                NSLocalizedDescriptionKey: "未获取到有效视频分片（链接可能已失效或受防盗链限制）"
            ])
        }

        return mapUri != nil
    }


    nonisolated private func downloadOneHlsSegment(
        segUrl: URL,
        seq: UInt64,
        ivHex: String?,
        keyData: Data?,
        refererUrl: String?,
        segURL: URL
    ) async throws -> Int64 {
        if Task.isCancelled { throw CancellationError() }
        if let attrs = try? FileManager.default.attributesOfItem(atPath: segURL.path),
           let szNum = attrs[.size] as? NSNumber,
           szNum.int64Value > 0 {
            return szNum.int64Value
        }
        var segDataOpt: Data? = nil
        var lastSegErr: Error? = nil
        for attempt in 0..<3 {
            if Task.isCancelled { throw CancellationError() }
            do {
                segDataOpt = try await fetchHlsData(url: segUrl, refererUrl: refererUrl)
                break
            } catch is CancellationError {
                throw CancellationError()
            } catch {
                lastSegErr = error
                if attempt < 2 {
                    try? await Task.sleep(nanoseconds: UInt64(300_000_000 * (attempt + 1)))
                }
            }
        }
        guard var segData = segDataOpt else {
            throw (lastSegErr ?? NSError(domain: "JoolsDownload", code: -12, userInfo: [NSLocalizedDescriptionKey: "分片下载超时"]))
        }
        if let keyData {
            let iv = buildHlsIvData(ivHex: ivHex, seq: seq)
            if let dec = decryptAes128Cbc(data: segData, key: keyData, iv: iv) {
                segData = dec
            }
        }
        if segData.count > 377,
           !(segData[0] == 0x47 && segData[188] == 0x47 && segData[376] == 0x47) {
            let isFmp4Head = segData.count >= 8 && segData[4] == 0x66 && segData[5] == 0x74 && segData[6] == 0x79 && segData[7] == 0x70
            if !isFmp4Head {
                var foundOff = -1
                let limit = min(segData.count - 377, 524288)
                for off in 1..<limit {
                    if segData[off] == 0x47 && segData[off + 188] == 0x47 && segData[off + 376] == 0x47 &&
                       (off + 564 >= segData.count || segData[off + 564] == 0x47) {
                        foundOff = off
                        break
                    }
                }
                if foundOff > 0 {
                    segData = segData.subdata(in: foundOff..<segData.count)
                } else {
                    segData = Data()
                }
            }
        }
        if !segData.isEmpty {
            try segData.write(to: segURL)
        }
        return Int64(segData.count)
    }

    private func updateProgress(id: String, downloaded: Int64, total: Int64, fileName: String) {
        guard let idx = items.firstIndex(where: { $0.id == id }) else { return }
        let now = Date()
        if let prev = speedSamples[id] {
            let dt = now.timeIntervalSince(prev.time)
            if dt >= 0.4 {
                items[idx].speedBytesPerSec = max(0, Int64(Double(downloaded - prev.bytes) / dt))
                speedSamples[id] = (now, downloaded)
            }
        } else {
            speedSamples[id] = (now, downloaded)
        }
        items[idx].fileName = fileName
        items[idx].downloadedBytes = downloaded
        items[idx].totalBytes = total
        items[idx].progress = total > 0 ? min(1.0, Double(downloaded) / Double(total)) : 0
    }

    private func remuxTsToMp4(tsURL: URL, mp4URL: URL) async -> Bool {
        let asset = AVURLAsset(url: tsURL)
        let srcAudioCount = (try? await asset.loadTracks(withMediaType: .audio).count) ?? 0
        let presets = [AVAssetExportPresetPassthrough]
        for preset in presets {
            guard let exporter = AVAssetExportSession(asset: asset, presetName: preset) else { continue }
            guard exporter.supportedFileTypes.contains(.mp4) else { continue }
            exporter.outputURL = mp4URL
            exporter.outputFileType = .mp4
            exporter.shouldOptimizeForNetworkUse = true
            await withCheckedContinuation { (cont: CheckedContinuation<Void, Never>) in
                exporter.exportAsynchronously {
                    cont.resume()
                }
            }
            if exporter.status == .completed {
                if srcAudioCount > 0 {
                    let outAudioCount = (try? await AVURLAsset(url: mp4URL).loadTracks(withMediaType: .audio).count) ?? 0
                    if outAudioCount == 0 {
                        try? fm.removeItem(at: mp4URL)
                        continue
                    }
                }
                return true
            }
            try? fm.removeItem(at: mp4URL)
        }
        return false
    }

    private func muxVideoAndAudioToMp4(videoURL: URL, audioURL: URL, mp4URL: URL) async -> Bool {
        let videoAsset = AVURLAsset(url: videoURL)
        let audioAsset = AVURLAsset(url: audioURL)
        let comp = AVMutableComposition()
        guard let vTracks = try? await videoAsset.loadTracks(withMediaType: .video),
              let vTrack = vTracks.first,
              let vCompTrack = comp.addMutableTrack(withMediaType: .video, preferredTrackID: kCMPersistentTrackID_Invalid) else {
            return false
        }
        let vDur = (try? await videoAsset.load(.duration)) ?? .zero
        do {
            try vCompTrack.insertTimeRange(CMTimeRange(start: .zero, duration: vDur), of: vTrack, at: .zero)
        } catch {
            return false
        }
        if let aTracks = try? await audioAsset.loadTracks(withMediaType: .audio),
           let aTrack = aTracks.first,
           let aCompTrack = comp.addMutableTrack(withMediaType: .audio, preferredTrackID: kCMPersistentTrackID_Invalid) {
            let aDur = (try? await audioAsset.load(.duration)) ?? vDur
            let targetDur = min(vDur, aDur)
            try? aCompTrack.insertTimeRange(CMTimeRange(start: .zero, duration: targetDur), of: aTrack, at: .zero)
        }
        let presets = [AVAssetExportPresetPassthrough, AVAssetExportPresetHighestQuality]
        for preset in presets {
            guard let exporter = AVAssetExportSession(asset: comp, presetName: preset) else { continue }
            guard exporter.supportedFileTypes.contains(.mp4) else { continue }
            exporter.outputURL = mp4URL
            exporter.outputFileType = .mp4
            exporter.shouldOptimizeForNetworkUse = true
            await withCheckedContinuation { (cont: CheckedContinuation<Void, Never>) in
                exporter.exportAsynchronously {
                    cont.resume()
                }
            }
            if exporter.status == .completed {
                return true
            }
            try? fm.removeItem(at: mp4URL)
        }
        return false
    }



    func deleteItem(_ item: BrowserDownloadItem, deleteLocalFile: Bool = true) {
        pausedIds.remove(item.id)
        activeTasks[item.id]?.cancel()
        activeTasks.removeValue(forKey: item.id)
        try? fm.removeItem(at: partFileURL(for: item.id))
        try? fm.removeItem(at: hlsSegDirURL(for: item.id))
        if deleteLocalFile, let local = localFileURL(for: item) {
            try? fm.removeItem(at: local)
            let parent = local.deletingLastPathComponent()
            if (parent.path.contains("/Videos/") || parent.path.contains("/TvBoxVideos/")),
               let contents = try? fm.contentsOfDirectory(atPath: parent.path),
               contents.isEmpty {
                try? fm.removeItem(at: parent)
            }
        }
        items.removeAll { $0.id == item.id }
        saveMeta()
    }

    func clearCompleted() {
        let toRemove = items.filter { $0.status != .downloading }
        for item in toRemove {
            if let local = localFileURL(for: item) {
                try? fm.removeItem(at: local)
                let parent = local.deletingLastPathComponent()
                if (parent.path.contains("/Videos/") || parent.path.contains("/TvBoxVideos/")),
                   let contents = try? fm.contentsOfDirectory(atPath: parent.path),
                   contents.isEmpty {
                    try? fm.removeItem(at: parent)
                }
            }
        }
        items.removeAll { $0.status != .downloading }
        saveMeta()
    }
}
