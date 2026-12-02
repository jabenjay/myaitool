import Foundation
import CommonCrypto
import AVFoundation

enum BrowserDownloadStatus: String, Codable {
    case downloading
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
        speedBytesPerSec: Int64 = 0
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
    }
}

@MainActor
final class BrowserDownloadManager: ObservableObject {
    static let shared = BrowserDownloadManager()

    @Published var items: [BrowserDownloadItem] = []

    private let fm = FileManager.default
    private var downloadsDir: URL {
        let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first!
        return docs.appendingPathComponent("Downloads", isDirectory: true)
    }
    private var metaURL: URL { downloadsDir.appendingPathComponent("downloads_meta.json") }
    private var activeTasks: [String: Task<Void, Never>] = [:]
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
        items = decoded.map { item in
            if item.status == .downloading {
                var copy = item
                copy.status = .failed
                copy.errorMessage = "下载已中断"
                return copy
            }
            return item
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

    func localFileURL(for item: BrowserDownloadItem) -> URL? {
        if let customPath = item.customSavedPath, fm.fileExists(atPath: customPath) {
            return URL(fileURLWithPath: customPath)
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
        refererUrl: String? = nil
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
            importedToUnsignedIpa: false
        )
        items.insert(item, at: 0)
        saveMeta()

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
                    var req = URLRequest(url: candURL, timeoutInterval: 60)
                    req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
                    if let ref = refererUrl, !ref.isEmpty {
                        req.setValue(ref, forHTTPHeaderField: "Referer")
                        if let ru = URL(string: ref), let scheme = ru.scheme, let host = ru.host {
                            let portStr = ru.port.map { ":\($0)" } ?? ""
                            req.setValue("\(scheme)://\(host)\(portStr)", forHTTPHeaderField: "Origin")
                        }
                    }

                    let (bytes, response) = try await URLSession.shared.bytes(for: req)
                    if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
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

                    let expected = response.expectedContentLength
                    var resolvedName = safeName
                    if let respName = response.suggestedFilename, !respName.isEmpty, respName != "Unknown", !respName.lowercased().hasSuffix(".html") {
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
                    if fm.fileExists(atPath: destURL.path) { try? fm.removeItem(at: destURL) }
                    fm.createFile(atPath: destURL.path, contents: nil)
                    let handle = try FileHandle(forWritingTo: destURL)
                    defer { try? handle.close() }

                    var buffer = Data()
                    buffer.reserveCapacity(64 * 1024)
                    var received: Int64 = 0
                    var lastUiUpdate = Date()
                    var headerChecked = false
                    let needsZipHeader = ["ipa", "zip"].contains((resolvedName as NSString).pathExtension.lowercased())

                    let isUrlM3u8 = candURL.pathExtension.lowercased() == "m3u8" || respMime.contains("mpegurl")
                    var detectedM3u8 = isUrlM3u8
                    var m3u8Checked = isUrlM3u8
                    var m3u8Buffer = Data()

                    for try await byte in bytes {
                        if Task.isCancelled { throw CancellationError() }
                        if detectedM3u8 {
                            m3u8Buffer.append(byte)
                            received += 1
                            continue
                        }
                        buffer.append(byte)
                        received += 1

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

                        if needsZipHeader && !headerChecked && received >= 4 {
                            headerChecked = true
                            if buffer[0] != 0x50 || buffer[1] != 0x4B {
                                throw NSError(domain: "JoolsDownload", code: -3, userInfo: [
                                    NSLocalizedDescriptionKey: "下载内容不是有效的 ZIP/IPA 安装包（可能被镜像拦截）"
                                ])
                            }
                        }

                        if buffer.count >= 32 * 1024 {
                            try handle.write(contentsOf: buffer)
                            buffer.removeAll(keepingCapacity: true)
                            if Date().timeIntervalSince(lastUiUpdate) >= 0.25 {
                                lastUiUpdate = Date()
                                updateProgress(id: id, downloaded: received, total: expected, fileName: resolvedName)
                            }
                        }
                    }

                    if detectedM3u8 {
                        try handle.close()
                        let playlistStr = String(data: m3u8Buffer, encoding: .utf8) ?? ""
                        let hlsInfo = try await downloadHlsSegments(
                            id: id,
                            playlistUrl: response.url ?? candURL,
                            playlistText: playlistStr,
                            refererUrl: refererUrl ?? candStr,
                            destURL: destURL
                        )
                        received = (try? fm.attributesOfItem(atPath: destURL.path)[.size] as? NSNumber)?.int64Value ?? 0
                        if !hlsInfo.isFmp4 {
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
                    } else if !buffer.isEmpty {
                        try handle.write(contentsOf: buffer)
                    }
                    if needsZipHeader && received < 22 {
                        throw NSError(domain: "JoolsDownload", code: -4, userInfo: [
                            NSLocalizedDescriptionKey: "下载的文件不完整（大小异常）"
                        ])
                    }

                    let importedIpa = false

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
                if let idx = items.firstIndex(where: { $0.id == id }) {
                    items[idx].status = .failed
                    items[idx].errorMessage = lastError.localizedDescription
                    saveMeta()
                }
            }
            activeTasks.removeValue(forKey: id)
        }
        activeTasks[id] = task
    }

    private func fetchHlsData(url: URL, refererUrl: String?) async throws -> Data {
        var req = URLRequest(url: url, timeoutInterval: 45)
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
        if let ref = refererUrl, !ref.isEmpty {
            req.setValue(ref, forHTTPHeaderField: "Referer")
            if let ru = URL(string: ref), let scheme = ru.scheme, let host = ru.host {
                let portStr = ru.port.map { ":\($0)" } ?? ""
                req.setValue("\(scheme)://\(host)\(portStr)", forHTTPHeaderField: "Origin")
            }
        }
        let (data, resp) = try await URLSession.shared.data(for: req)
        if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw NSError(domain: "JoolsDownload", code: http.statusCode, userInfo: [
                NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"
            ])
        }
        return data
    }

    private func parseHlsAttr(_ line: String, key: String) -> String? {
        let pattern = "\(key)=(?:\"([^\"]*)\"|([^,]*))"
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

    private func buildHlsIvData(ivHex: String?, seq: UInt64) -> Data {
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

    private func decryptAes128Cbc(data: Data, key: Data, iv: Data) -> Data? {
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

    private func downloadHlsSegments(
        id: String,
        playlistUrl: URL,
        playlistText: String,
        refererUrl: String?,
        destURL: URL
    ) async throws -> (isFmp4: Bool, Void) {
        var mediaUrl = playlistUrl
        var mediaText = playlistText

        if mediaText.contains("#EXT-X-STREAM-INF") {
            let lines = mediaText.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            var bestBw: Int64 = -1
            var bestUri: String?
            for i in 0..<lines.count {
                let line = lines[i]
                if line.hasPrefix("#EXT-X-STREAM-INF") {
                    let bw = Int64(parseHlsAttr(line, key: "BANDWIDTH") ?? "0") ?? 0
                    if let next = lines.dropFirst(i + 1).first(where: { !$0.isEmpty && !$0.hasPrefix("#") }), bw >= bestBw {
                        bestBw = bw
                        bestUri = next
                    }
                }
            }
            guard let chosen = bestUri, let resolved = URL(string: chosen, relativeTo: mediaUrl)?.absoluteURL else {
                throw NSError(domain: "JoolsDownload", code: -5, userInfo: [NSLocalizedDescriptionKey: "未找到可用视频流"])
            }
            mediaUrl = resolved
            let subData = try await fetchHlsData(url: mediaUrl, refererUrl: refererUrl)
            mediaText = String(data: subData, encoding: .utf8) ?? ""
        }

        var mediaSeq: UInt64 = 0
        var curKeyUri: URL?
        var curKeyIv: String?
        var mapUri: URL?
        var segments: [(url: URL, seq: UInt64, keyUri: URL?, ivHex: String?)] = []

        for rawLine in mediaText.components(separatedBy: .newlines) {
            let line = rawLine.trimmingCharacters(in: .whitespacesAndNewlines)
            if line.isEmpty { continue }
            if line.hasPrefix("#EXT-X-MEDIA-SEQUENCE:") {
                mediaSeq = UInt64(line.replacingOccurrences(of: "#EXT-X-MEDIA-SEQUENCE:", with: "").trimmingCharacters(in: .whitespaces)) ?? 0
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
                    segments.append((segUrl, mediaSeq + UInt64(segments.count), curKeyUri, curKeyIv))
                }
            }
        }

        guard !segments.isEmpty else {
            throw NSError(domain: "JoolsDownload", code: -6, userInfo: [NSLocalizedDescriptionKey: "播放列表中没有视频分片"])
        }

        if fm.fileExists(atPath: destURL.path) { try? fm.removeItem(at: destURL) }
        fm.createFile(atPath: destURL.path, contents: nil)
        let handle = try FileHandle(forWritingTo: destURL)
        defer { try? handle.close() }

        var keyCache: [URL: Data] = [:]
        var totalDownloaded: Int64 = 0
        let totalCount = segments.count

        if let initUrl = mapUri {
            let initData = try await fetchHlsData(url: initUrl, refererUrl: refererUrl)
            try handle.write(contentsOf: initData)
            totalDownloaded += Int64(initData.count)
        }

        for (idx, seg) in segments.enumerated() {
            if Task.isCancelled { throw CancellationError() }
            var segData = try await fetchHlsData(url: seg.url, refererUrl: refererUrl)
            if let kUrl = seg.keyUri {
                let keyData: Data
                if let cached = keyCache[kUrl] {
                    keyData = cached
                } else {
                    let fetched = try await fetchHlsData(url: kUrl, refererUrl: refererUrl)
                    keyCache[kUrl] = fetched
                    keyData = fetched
                }
                let iv = buildHlsIvData(ivHex: seg.ivHex, seq: seg.seq)
                if let dec = decryptAes128Cbc(data: segData, key: keyData, iv: iv) {
                    segData = dec
                }
            }
            try handle.write(contentsOf: segData)
            totalDownloaded += Int64(segData.count)
            let estTotal = Int64((Double(totalDownloaded) / Double(idx + 1)) * Double(totalCount))
            updateProgress(id: id, downloaded: totalDownloaded, total: max(estTotal, totalDownloaded), fileName: (destURL.lastPathComponent))
        }

        return (mapUri != nil, ())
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
        let presets = [AVAssetExportPresetPassthrough, AVAssetExportPresetHighestQuality]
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
                return true
            }
            try? fm.removeItem(at: mp4URL)
        }
        return false
    }



    func deleteItem(_ item: BrowserDownloadItem) {
        activeTasks[item.id]?.cancel()
        activeTasks.removeValue(forKey: item.id)
        if let local = localFileURL(for: item) {
            try? fm.removeItem(at: local)
        }
        items.removeAll { $0.id == item.id }
        saveMeta()
    }

    func clearCompleted() {
        let toRemove = items.filter { $0.status != .downloading }
        for item in toRemove {
            if let local = localFileURL(for: item) {
                try? fm.removeItem(at: local)
            }
        }
        items.removeAll { $0.status != .downloading }
        saveMeta()
    }
}
