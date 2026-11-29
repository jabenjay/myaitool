import SwiftUI
import PhotosUI
import AVFoundation
import ImageIO
import UniformTypeIdentifiers

enum ImageTargetFormat: String, CaseIterable, Identifiable {
    case png = "PNG"
    case jpeg = "JPEG"
    case heic = "HEIC"
    var id: String { rawValue }
}

private enum GifAspectRatioOption: String, CaseIterable, Identifiable {
    case original = "original"
    case square = "1:1"
    case landscape16x9 = "16:9"
    case portrait9x16 = "9:16"
    case landscape4x3 = "4:3"
    case portrait3x4 = "3:4"

    var id: String { rawValue }
    var label: String {
        switch self {
        case .original: return "原比例"
        default: return rawValue
        }
    }

    var ratio: CGFloat? {
        switch self {
        case .original: return nil
        case .square: return 1.0
        case .landscape16x9: return 16.0 / 9.0
        case .portrait9x16: return 9.0 / 16.0
        case .landscape4x3: return 4.0 / 3.0
        case .portrait3x4: return 3.0 / 4.0
        }
    }
}

private enum GifQualityOption: String, CaseIterable, Identifiable {
    case high = "high"
    case medium = "medium"
    case low = "low"

    var id: String { rawValue }
    var label: String {
        switch self {
        case .high: return "高清"
        case .medium: return "均衡"
        case .low: return "省流"
        }
    }
}

struct FormatFactoryView: View {
    @ObservedObject var prefs: AppPreferences
    @State private var tab = 0 // 0: 图片转换, 1: 音视频转码
    @State private var selectedPhoto: PhotosPickerItem?
    @State private var sourceImage: UIImage?
    @State private var targetImageFormat: ImageTargetFormat = .png
    @State private var quality: Double = 0.9
    @State private var exportedFileURL: URL?

    @State private var showMediaImporter = false
    @State private var selectedVideoPhoto: PhotosPickerItem?
    @State private var mediaInputURL: URL?
    @State private var mediaDurationSec: Double = 0
    @State private var mediaPreset = 0 // 0: MP4, 1: M4A, 2: GIF 动图
    @State private var mp4MaxHeight = 0 // 0: 原画, 1080, 720, 480

    // GIF 成品规格
    @State private var gifMaxDimension = 480 // 320, 480, 640, 720, 0(原尺寸上限960)
    @State private var gifAspectRatio: GifAspectRatioOption = .original
    @State private var gifQuality: GifQualityOption = .high
    @State private var gifFps = 12
    @State private var gifDurationSec = 10
    @State private var gifStartSec: Double = 0
    @State private var gifSpeed: Double = 1.0

    @State private var isProcessing = false
    @State private var progressValue: Double = 0
    @State private var statusMsg = ""

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                Picker("类型", selection: $tab) {
                    Text("图片格式转换").tag(0)
                    Text("音视频转码").tag(1)
                }
                .pickerStyle(.segmented)

                if tab == 0 {
                    imageTabCard
                } else {
                    mediaTabCard
                }

                if isProcessing && mediaPreset == 2 && tab == 1 {
                    ProgressView(value: progressValue)
                        .progressViewStyle(.linear)
                }

                if !statusMsg.isEmpty {
                    Text(statusMsg)
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                }

                if let outUrl = exportedFileURL {
                    ShareLink(item: outUrl) {
                        Label("导出 / 分享结果文件", systemImage: "square.and.arrow.up")
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                    }
                    .buttonStyle(.borderedProminent)
                }
            }
            .padding(16)
        }
        .navigationTitle("格式工厂")
        .onChange(of: selectedPhoto) { _, item in
            Task {
                if let data = try? await item?.loadTransferable(type: Data.self),
                   let img = UIImage(data: data) {
                    sourceImage = img
                    exportedFileURL = nil
                    statusMsg = "已载入图片 (\(Int(img.size.width))×\(Int(img.size.height)))"
                }
            }
        }
        .onChange(of: selectedVideoPhoto) { _, item in
            guard let item else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self) {
                    let tmp = FileManager.default.temporaryDirectory
                        .appendingPathComponent("Jools_src_\(Int(Date().timeIntervalSince1970)).mp4")
                    try? FileManager.default.removeItem(at: tmp)
                    try? data.write(to: tmp)
                    await loadMediaFile(tmp, displayName: "相册视频.mp4")
                }
            }
        }
        .onAppear {
            if let url = IncomingFileRouter.shared.consumeFile(for: .formatFactory) {
                if let data = try? Data(contentsOf: url), let img = UIImage(data: data) {
                    tab = 0
                    sourceImage = img
                    exportedFileURL = nil
                    statusMsg = "已载入图片 (\(Int(img.size.width))×\(Int(img.size.height)))"
                } else {
                    tab = 1
                    Task {
                        await loadMediaFile(url, displayName: url.lastPathComponent)
                    }
                }
            }
        }
        .fileImporter(isPresented: $showMediaImporter, allowedContentTypes: [.movie, .audio, .mpeg4Movie]) { res in
            if case .success(let url) = res {
                let accessed = url.startAccessingSecurityScopedResource()
                let tmp = FileManager.default.temporaryDirectory.appendingPathComponent(url.lastPathComponent)
                try? FileManager.default.removeItem(at: tmp)
                try? FileManager.default.copyItem(at: url, to: tmp)
                if accessed { url.stopAccessingSecurityScopedResource() }
                Task {
                    await loadMediaFile(tmp, displayName: url.lastPathComponent)
                }
            }
        }
    }

    private var imageTabCard: some View {
        VStack(spacing: 12) {
            PhotosPicker(selection: $selectedPhoto, matching: .images) {
                Label(sourceImage == nil ? "从相册选择图片" : "重新选择图片", systemImage: "photo.on.rectangle")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.bordered)

            if let img = sourceImage {
                Image(uiImage: img)
                    .resizable()
                    .scaledToFit()
                    .frame(maxHeight: 200)
                    .cornerRadius(12)
            }

            Picker("目标格式", selection: $targetImageFormat) {
                ForEach(ImageTargetFormat.allCases) { f in
                    Text(f.rawValue).tag(f)
                }
            }
            .pickerStyle(.segmented)

            if targetImageFormat != .png {
                let pct = Int(quality * 100)
                VStack(alignment: .leading) {
                    Text("压缩质量: \(pct)%")
                        .font(.system(size: 12))
                    Slider(value: $quality, in: 0.1...1.0)
                }
            }

            Button {
                convertImage()
            } label: {
                Text("开始转换")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.borderedProminent)
            .disabled(sourceImage == nil)
        }
        .padding(14)
        .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
    }

    private var mediaTabCard: some View {
        VStack(spacing: 12) {
            HStack(spacing: 8) {
                PhotosPicker(selection: $selectedVideoPhoto, matching: .videos) {
                    Label("相册视频", systemImage: "video")
                        .lineLimit(1)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                }
                .buttonStyle(.bordered)
                .disabled(isProcessing)

                Button {
                    showMediaImporter = true
                } label: {
                    Label("文件选择", systemImage: "folder")
                        .lineLimit(1)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                }
                .buttonStyle(.bordered)
                .disabled(isProcessing)
            }

            if let inputUrl = mediaInputURL {
                HStack {
                    Image(systemName: "film")
                        .foregroundColor(.accentColor)
                    Text(inputUrl.lastPathComponent)
                        .font(.system(size: 13, weight: .medium))
                        .lineLimit(1)
                    Spacer()
                    if mediaDurationSec > 0 {
                        Text(String(format: "%.1fs", mediaDurationSec))
                            .font(.system(size: 12))
                            .foregroundColor(.secondary)
                    }
                }
                .padding(.horizontal, 4)
            }

            Picker("输出格式", selection: $mediaPreset) {
                Text("MP4 视频").tag(0)
                Text("M4A 音频").tag(1)
                Text("GIF 动图").tag(2)
            }
            .pickerStyle(.segmented)
            .disabled(isProcessing)

            if mediaPreset == 0 {
                VStack(alignment: .leading, spacing: 6) {
                    Text("输出分辨率")
                        .font(.system(size: 13, weight: .semibold))
                    Picker("输出分辨率", selection: $mp4MaxHeight) {
                        Text("原画").tag(0)
                        Text("1080P").tag(1080)
                        Text("720P").tag(720)
                        Text("480P").tag(480)
                    }
                    .pickerStyle(.segmented)
                    .disabled(isProcessing)
                }
            } else if mediaPreset == 2 {
                gifSpecsSection
            }

            Button {
                if mediaPreset == 2 {
                    convertVideoToGif()
                } else {
                    transcodeMedia()
                }
            } label: {
                Text(isProcessing ? "处理中..." : (mediaPreset == 2 ? "生成 GIF 动图" : "开始转码"))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.borderedProminent)
            .disabled(mediaInputURL == nil || isProcessing)
        }
        .padding(14)
        .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
    }

    private var gifSpecsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("GIF 成品规格")
                    .font(.system(size: 13.5, weight: .semibold))
                Spacer()
                Text("精确帧采样")
                    .font(.system(size: 11.5))
                    .foregroundColor(.accentColor)
            }

            specChipRow(title: "输出尺寸 (长边)") {
                ForEach([320, 480, 640, 720, 0], id: \.self) { dim in
                    specChip(
                        title: dim == 0 ? "原尺寸" : "\(dim)px",
                        selected: gifMaxDimension == dim
                    ) { gifMaxDimension = dim }
                }
            }

            specChipRow(title: "画面比例") {
                ForEach(GifAspectRatioOption.allCases) { opt in
                    specChip(
                        title: opt.label,
                        selected: gifAspectRatio == opt
                    ) { gifAspectRatio = opt }
                }
            }

            specChipRow(title: "画面质量") {
                ForEach(GifQualityOption.allCases) { q in
                    specChip(
                        title: q.label,
                        selected: gifQuality == q
                    ) { gifQuality = q }
                }
            }

            specChipRow(title: "帧率 (FPS)") {
                ForEach([8, 12, 15, 20], id: \.self) { f in
                    specChip(
                        title: "\(f) 帧",
                        selected: gifFps == f
                    ) { gifFps = f }
                }
            }

            specChipRow(title: "截取时长") {
                ForEach([5, 10, 15, 30], id: \.self) { sec in
                    specChip(
                        title: "\(sec) 秒",
                        selected: gifDurationSec == sec
                    ) { gifDurationSec = sec }
                }
            }

            if mediaDurationSec > 1.0 {
                let maxStart = max(0.5, mediaDurationSec - 0.5)
                let clamped = min(max(0, gifStartSec), maxStart)
                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text("起始时间")
                            .font(.system(size: 12.5, weight: .medium))
                        Spacer()
                        Text(String(format: "%.1f 秒 / %.1f 秒", clamped, mediaDurationSec))
                            .font(.system(size: 12))
                            .foregroundColor(.accentColor)
                    }
                    Slider(value: $gifStartSec, in: 0...maxStart)
                        .disabled(isProcessing)
                }
            }

            specChipRow(title: "播放倍速") {
                ForEach([0.5, 1.0, 1.5, 2.0], id: \.self) { spd in
                    specChip(
                        title: String(format: "%.1fx", spd),
                        selected: abs(gifSpeed - spd) < 0.01
                    ) { gifSpeed = spd }
                }
            }
        }
        .padding(10)
        .background(Color.secondary.opacity(0.08))
        .cornerRadius(12)
    }

    @ViewBuilder
    private func specChipRow<Content: View>(title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.system(size: 12.5, weight: .medium))
                .foregroundColor(.secondary)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    content()
                }
            }
        }
    }

    private func specChip(title: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 12.5, weight: selected ? .semibold : .regular))
                .lineLimit(1)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(selected ? Color.accentColor : Color.secondary.opacity(0.14))
                .foregroundColor(selected ? .white : .primary)
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
        .disabled(isProcessing)
    }

    private func loadMediaFile(_ url: URL, displayName: String) async {
        mediaInputURL = url
        exportedFileURL = nil
        gifStartSec = 0
        let asset = AVURLAsset(url: url)
        let dur = (try? await asset.load(.duration)) ?? .zero
        let secs = CMTimeGetSeconds(dur)
        mediaDurationSec = secs.isFinite && secs > 0 ? secs : 0
        statusMsg = mediaDurationSec > 0
            ? String(format: "已就绪: %@ (%.1f 秒)", displayName, mediaDurationSec)
            : "已就绪: \(displayName)"
    }

    private func convertImage() {
        guard let img = sourceImage else { return }
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
        let ext = targetImageFormat.rawValue.lowercased()
        let outUrl = docs.appendingPathComponent("Jools_\(Int(Date().timeIntervalSince1970)).\(ext)")
        var outData: Data?
        switch targetImageFormat {
        case .png:
            outData = img.pngData()
        case .jpeg:
            outData = img.jpegData(compressionQuality: quality)
        case .heic:
            if let cg = img.cgImage {
                let mData = NSMutableData()
                if let dest = CGImageDestinationCreateWithData(mData, UTType.heic.identifier as CFString, 1, nil) {
                    CGImageDestinationAddImage(dest, cg, [kCGImageDestinationLossyCompressionQuality: quality] as CFDictionary)
                    if CGImageDestinationFinalize(dest) { outData = mData as Data }
                }
            }
        }
        if let d = outData {
            try? d.write(to: outUrl)
            exportedFileURL = outUrl
            statusMsg = "转换成功 (\(d.count / 1024) KB)"
        } else {
            statusMsg = "转换失败"
        }
    }

    private func transcodeMedia() {
        guard let inUrl = mediaInputURL else { return }
        isProcessing = true
        statusMsg = "正在转码..."
        let asset = AVURLAsset(url: inUrl)
        let preset: String
        if mediaPreset == 1 {
            preset = AVAssetExportPresetAppleM4A
        } else {
            switch mp4MaxHeight {
            case 1080: preset = AVAssetExportPreset1920x1080
            case 720: preset = AVAssetExportPreset1280x720
            case 480: preset = AVAssetExportPreset640x480
            default: preset = AVAssetExportPresetHighestQuality
            }
        }
        let fileType: AVFileType = mediaPreset == 0 ? .mp4 : .m4a
        let ext = mediaPreset == 0 ? "mp4" : "m4a"
        let outUrl = FileManager.default.temporaryDirectory.appendingPathComponent("Jools_\(Int(Date().timeIntervalSince1970)).\(ext)")
        try? FileManager.default.removeItem(at: outUrl)

        guard let exporter = AVAssetExportSession(asset: asset, presetName: preset) ??
                AVAssetExportSession(asset: asset, presetName: AVAssetExportPresetMediumQuality) else {
            isProcessing = false
            statusMsg = "当前文件不支持该预设"
            return
        }
        exporter.outputURL = outUrl
        exporter.outputFileType = fileType
        exporter.exportAsynchronously {
            DispatchQueue.main.async {
                isProcessing = false
                if exporter.status == .completed {
                    exportedFileURL = outUrl
                    let bytes = (try? Data(contentsOf: outUrl).count) ?? 0
                    statusMsg = "转码完成 (\(bytes / 1024) KB)"
                } else {
                    statusMsg = "转码失败: \(exporter.error?.localizedDescription ?? "未知错误")"
                }
            }
        }
    }

    private func convertVideoToGif() {
        guard let inUrl = mediaInputURL else { return }
        isProcessing = true
        progressValue = 0
        exportedFileURL = nil
        statusMsg = "正在采样并生成 GIF..."

        let maxDim = gifMaxDimension > 0 ? gifMaxDimension : 960
        let targetRatio = gifAspectRatio.ratio
        let fps = gifFps
        let durSec = gifDurationSec
        let startSec = gifStartSec
        let speed = gifSpeed
        let qualityMode = gifQuality

        Task.detached(priority: .userInitiated) {
            do {
                let asset = AVURLAsset(url: inUrl)
                let durTime = try await asset.load(.duration)
                let totalDur = max(0.3, CMTimeGetSeconds(durTime))
                let safeStart = min(max(0.0, startSec), max(0.0, totalDur - 0.3))
                let remaining = max(0.3, totalDur - safeStart)
                let outDur = min(remaining / speed, Double(durSec))
                let frameCount = max(1, min(240, Int((outDur * Double(fps)).rounded())))
                let frameDelay = 1.0 / Double(fps)

                let generator = AVAssetImageGenerator(asset: asset)
                generator.appliesPreferredTrackTransform = true
                generator.requestedTimeToleranceBefore = .zero
                generator.requestedTimeToleranceAfter = .zero

                let maxEdge = CGFloat(maxDim)
                var renderedFrames: [CGImage] = []
                renderedFrames.reserveCapacity(frameCount)

                for i in 0..<frameCount {
                    let srcSec = safeStart + Double(i) * frameDelay * speed
                    let cmTime = CMTime(seconds: srcSec, preferredTimescale: 600)
                    if let rawCG = try? generator.copyCGImage(at: cmTime, actualTime: nil),
                       let processed = FormatFactoryView.cropAndResize(cgImage: rawCG, targetRatio: targetRatio, maxEdge: maxEdge) {
                        renderedFrames.append(processed)
                    }
                    let prog = Double(i + 1) / Double(frameCount) * 0.75
                    await MainActor.run { progressValue = prog }
                }

                guard !renderedFrames.isEmpty else {
                    throw NSError(domain: "FormatFactory", code: -1, userInfo: [NSLocalizedDescriptionKey: "无法从视频中提取画面"])
                }

                let outUrl = FileManager.default.temporaryDirectory.appendingPathComponent("Jools_\(Int(Date().timeIntervalSince1970)).gif")
                try? FileManager.default.removeItem(at: outUrl)

                guard let dest = CGImageDestinationCreateWithURL(outUrl as CFURL, UTType.gif.identifier as CFString, renderedFrames.count, nil) else {
                    throw NSError(domain: "FormatFactory", code: -2, userInfo: [NSLocalizedDescriptionKey: "无法创建 GIF 输出流"])
                }

                let gifProps: [CFString: Any] = [
                    kCGImagePropertyGIFDictionary: [kCGImagePropertyGIFLoopCount: 0]
                ]
                CGImageDestinationSetProperties(dest, gifProps as CFDictionary)

                let lossyQuality: Double = {
                    switch qualityMode {
                    case .high: return 0.95
                    case .medium: return 0.75
                    case .low: return 0.45
                    }
                }()
                let frameProps: [CFString: Any] = [
                    kCGImagePropertyGIFDictionary: [
                        kCGImagePropertyGIFDelayTime: frameDelay,
                        kCGImagePropertyGIFUnclampedDelayTime: frameDelay
                    ],
                    kCGImageDestinationLossyCompressionQuality: lossyQuality
                ]

                for (idx, cg) in renderedFrames.enumerated() {
                    CGImageDestinationAddImage(dest, cg, frameProps as CFDictionary)
                    let prog = 0.75 + Double(idx + 1) / Double(renderedFrames.count) * 0.25
                    await MainActor.run { progressValue = prog }
                }

                guard CGImageDestinationFinalize(dest) else {
                    throw NSError(domain: "FormatFactory", code: -3, userInfo: [NSLocalizedDescriptionKey: "GIF 编码失败"])
                }

                let fileSize = (try? Data(contentsOf: outUrl).count) ?? 0
                let w = renderedFrames.first?.width ?? 0
                let h = renderedFrames.first?.height ?? 0
                await MainActor.run {
                    isProcessing = false
                    progressValue = 1.0
                    exportedFileURL = outUrl
                    statusMsg = "GIF 生成成功 (\(w)×\(h) · \(renderedFrames.count)帧 · \(fileSize / 1024) KB)"
                }
            } catch {
                await MainActor.run {
                    isProcessing = false
                    statusMsg = "GIF 生成失败: \(error.localizedDescription)"
                }
            }
        }
    }

    nonisolated private static func cropAndResize(cgImage: CGImage, targetRatio: CGFloat?, maxEdge: CGFloat) -> CGImage? {
        var source = cgImage
        if let targetRatio {
            let sw = CGFloat(source.width)
            let sh = CGFloat(source.height)
            let srcRatio = sw / sh
            let cropRect: CGRect
            if srcRatio > targetRatio {
                let cw = sh * targetRatio
                cropRect = CGRect(x: (sw - cw) / 2.0, y: 0, width: cw, height: sh).integral
            } else {
                let ch = sw / targetRatio
                cropRect = CGRect(x: 0, y: (sh - ch) / 2.0, width: sw, height: ch).integral
            }
            if let cropped = source.cropping(to: cropRect) {
                source = cropped
            }
        }

        let w = CGFloat(source.width)
        let h = CGFloat(source.height)
        let scale = min(maxEdge / w, maxEdge / h, 1.0)
        let outW = max(1, Int((w * scale).rounded()))
        let outH = max(1, Int((h * scale).rounded()))
        if outW == source.width && outH == source.height {
            return source
        }

        let colorSpace = CGColorSpaceCreateDeviceRGB()
        guard let ctx = CGContext(
            data: nil,
            width: outW,
            height: outH,
            bitsPerComponent: 8,
            bytesPerRow: outW * 4,
            space: colorSpace,
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else {
            return source
        }
        ctx.interpolationQuality = .high
        ctx.draw(source, in: CGRect(x: 0, y: 0, width: outW, height: outH))
        return ctx.makeImage()
    }
}
