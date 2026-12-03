import SwiftUI
import PhotosUI
import AVFoundation
import CoreMedia
import ImageIO
import UniformTypeIdentifiers

enum ImageTargetFormat: String, CaseIterable, Identifiable {
    case png = "PNG"
    case jpeg = "JPEG"
    case heic = "HEIC"
    var id: String { rawValue }
}

private enum MediaTargetFormat: String, CaseIterable, Identifiable {
    case mp4H264 = "MP4 (H.264)"
    case mp4Hevc = "MP4 (HEVC)"
    case mkv = "MKV"
    case avi = "AVI"
    case flv = "FLV"
    case ts = "TS"
    case mov = "MOV"
    case m4v = "M4V"
    case gif = "GIF 动图"
    case m4a = "提取 M4A"

    var id: String { rawValue }

    var ext: String {
        switch self {
        case .mp4H264, .mp4Hevc: return "mp4"
        case .mkv: return "mkv"
        case .avi: return "avi"
        case .flv: return "flv"
        case .ts: return "ts"
        case .mov: return "mov"
        case .m4v: return "m4v"
        case .gif: return "gif"
        case .m4a: return "m4a"
        }
    }

    var desc: String {
        switch self {
        case .mp4H264: return "全平台兼容"
        case .mp4Hevc: return "H.265 高压缩"
        case .mkv: return "Matroska 通用封装"
        case .avi: return "RIFF 经典格式"
        case .flv: return "流媒体封装"
        case .ts: return "MPEG-TS 传输流"
        case .mov: return "苹果生态封装"
        case .m4v: return "iTunes / MP4"
        case .gif: return "表情 / 动图"
        case .m4a: return "提取 AAC 音轨"
        }
    }

    var supportsResolution: Bool {
        switch self {
        case .gif, .m4a: return false
        default: return true
        }
    }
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

private enum DetectedMediaKind: String {
    case image = "图片"
    case video = "视频"
    case audio = "音频"
}

struct FileProcessorView: View {
    @ObservedObject var prefs: AppPreferences
    var initialTab: Int = 0
    @State private var selectedTab: Int = 0
    @State private var incomingCompressorUrl: URL?
    @State private var incomingFactoryUrl: URL?

    var body: some View {
        VStack(spacing: 0) {
            Picker("文件处理模式", selection: $selectedTab) {
                Text("文件压缩").tag(0)
                Text("格式工厂").tag(1)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 16)
            .padding(.top, 8)
            .padding(.bottom, 6)

            TabView(selection: $selectedTab) {
                FileCompressorView(prefs: prefs, embedded: true, incomingUrl: $incomingCompressorUrl)
                    .tag(0)
                FormatFactoryView(prefs: prefs, embedded: true, incomingUrl: $incomingFactoryUrl)
                    .tag(1)
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
        }
        .joolsPageBackground(prefs)
        .navigationTitle("文件处理")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            selectedTab = initialTab
            if let url = IncomingFileRouter.shared.consumeFile(for: .fileProcessor) {
                if initialTab == 1 {
                    incomingFactoryUrl = url
                } else {
                    incomingCompressorUrl = url
                }
            }
        }
    }
}

struct FormatFactoryView: View {
    @ObservedObject var prefs: AppPreferences
    var embedded: Bool = false
    @Binding var incomingUrl: URL?

    init(prefs: AppPreferences, embedded: Bool = false, incomingUrl: Binding<URL?> = .constant(nil)) {
        self.prefs = prefs
        self.embedded = embedded
        self._incomingUrl = incomingUrl
    }
    @State private var detectedKind: DetectedMediaKind? = nil
    @State private var selectedAsset: PhotosPickerItem?
    @State private var sourceImage: UIImage?
    @State private var sourceImageName: String = ""
    @State private var targetImageFormat: ImageTargetFormat = .png
    @State private var quality: Double = 0.9
    @State private var exportedFileURL: URL?

    @State private var showMediaImporter = false
    @State private var mediaInputURL: URL?
    @State private var mediaDurationSec: Double = 0
    @State private var targetMediaFormat: MediaTargetFormat = .mp4H264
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
                unifiedPickerCard

                if detectedKind == .image {
                    imageTabCard
                } else if detectedKind == .video || detectedKind == .audio {
                    mediaTabCard
                } else {
                    Text("选择图片、视频或音频后，将自动识别类别并展示对应转换选项")
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                        .frame(maxWidth: .infinity, alignment: .center)
                        .padding(.vertical, 18)
                }

                if isProcessing && (detectedKind == .video || detectedKind == .audio) {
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
        .joolsPageBackground(prefs)
        .navigationTitle(embedded ? "文件处理" : "格式工厂")
        .onChange(of: selectedAsset) { item in
            guard let item else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self) {
                    if let img = UIImage(data: data), !item.supportedContentTypes.contains(where: { $0.conforms(to: .movie) || $0.conforms(to: .video) }) {
                        await MainActor.run {
                            detectedKind = .image
                            sourceImage = img
                            sourceImageName = "相册图片"
                            mediaInputURL = nil
                            exportedFileURL = nil
                            statusMsg = "已识别为图片 (\(Int(img.size.width))×\(Int(img.size.height)))"
                        }
                    } else {
                        let tmp = FileManager.default.temporaryDirectory
                            .appendingPathComponent("Jools_src_\(Int(Date().timeIntervalSince1970)).mp4")
                        try? FileManager.default.removeItem(at: tmp)
                        try? data.write(to: tmp)
                        await detectAndLoadURL(tmp, displayName: "相册视频.mp4")
                    }
                }
            }
        }
        .onAppear {
            if let url = incomingUrl ?? IncomingFileRouter.shared.consumeFile(for: .fileProcessor) {
                incomingUrl = nil
                Task { await detectAndLoadURL(url, displayName: url.lastPathComponent) }
            }
        }
        .onChange(of: incomingUrl) { url in
            if let url = url {
                incomingUrl = nil
                Task { await detectAndLoadURL(url, displayName: url.lastPathComponent) }
            }
        }
        .fileImporter(isPresented: $showMediaImporter, allowedContentTypes: [.image, .movie, .audio, .mpeg4Movie, .mp3, .wav]) { res in
            if case .success(let url) = res {
                let accessed = url.startAccessingSecurityScopedResource()
                let tmp = FileManager.default.temporaryDirectory.appendingPathComponent(url.lastPathComponent)
                try? FileManager.default.removeItem(at: tmp)
                try? FileManager.default.copyItem(at: url, to: tmp)
                if accessed { url.stopAccessingSecurityScopedResource() }
                Task {
                    await detectAndLoadURL(tmp, displayName: url.lastPathComponent)
                }
            }
        }
    }

    private func detectAndLoadURL(_ url: URL, displayName: String) async {
        let ext = url.pathExtension.lowercased()
        let isImgExt = ["jpg", "jpeg", "png", "webp", "heic", "heif", "bmp", "gif", "tiff"].contains(ext)
        if isImgExt, let data = try? Data(contentsOf: url), let img = UIImage(data: data) {
            await MainActor.run {
                detectedKind = .image
                sourceImage = img
                sourceImageName = displayName
                mediaInputURL = nil
                exportedFileURL = nil
                statusMsg = "已识别为图片 (\(Int(img.size.width))×\(Int(img.size.height)))"
            }
            return
        }
        let asset = AVURLAsset(url: url)
        let hasVideo = ((try? await asset.loadTracks(withMediaType: .video)) ?? []).isEmpty == false
        let isAudioExt = ["mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma", "aiff"].contains(ext)
        await MainActor.run {
            sourceImage = nil
            if hasVideo && !isAudioExt {
                detectedKind = .video
            } else {
                detectedKind = .audio
                if targetMediaFormat.supportsResolution || targetMediaFormat == .gif {
                    targetMediaFormat = .m4a
                }
            }
        }
        await loadMediaFile(url, displayName: displayName)
    }

    private var unifiedPickerCard: some View {
        VStack(spacing: 10) {
            HStack(spacing: 8) {
                PhotosPicker(selection: $selectedAsset, matching: .any(of: [.images, .videos])) {
                    Label("相册图片/视频", systemImage: "photo.on.rectangle")
                        .lineLimit(1)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                }
                .buttonStyle(.bordered)
                .disabled(isProcessing)

                Button {
                    showMediaImporter = true
                } label: {
                    Label("从文件选择", systemImage: "folder")
                        .lineLimit(1)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                }
                .buttonStyle(.bordered)
                .disabled(isProcessing)
            }

            if let kind = detectedKind {
                HStack(spacing: 8) {
                    Text(kind.rawValue)
                        .font(.system(size: 11, weight: .semibold))
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(Color.accentColor.opacity(0.15))
                        .foregroundColor(.accentColor)
                        .clipShape(RoundedRectangle(cornerRadius: 6))
                    Text(kind == .image ? (sourceImageName.isEmpty ? "已选图片" : sourceImageName) : (mediaInputURL?.lastPathComponent ?? "已选媒体"))
                        .font(.system(size: 13, weight: .medium))
                        .lineLimit(1)
                    Spacer()
                    if kind != .image && mediaDurationSec > 0 {
                        Text(String(format: "%.1fs", mediaDurationSec))
                            .font(.system(size: 12))
                            .foregroundColor(.secondary)
                    }
                }
            }
        }
        .padding(14)
        .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
    }

    private var imageTabCard: some View {
        VStack(spacing: 12) {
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


            Menu {
                ForEach(MediaTargetFormat.allCases.filter { detectedKind != .audio || (!$0.supportsResolution && $0 != .gif) }) { fmt in
                    Button {
                        targetMediaFormat = fmt
                        exportedFileURL = nil
                    } label: {
                        if fmt == targetMediaFormat {
                            Label("\(fmt.rawValue) · \(fmt.desc)", systemImage: "checkmark")
                        } else {
                            Text("\(fmt.rawValue) · \(fmt.desc)")
                        }
                    }
                }
            } label: {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("目标格式")
                            .font(.system(size: 11.5))
                            .foregroundColor(.secondary)
                        Text("\(targetMediaFormat.rawValue) · \(targetMediaFormat.desc)")
                            .font(.system(size: 14.5, weight: .semibold))
                            .foregroundColor(.primary)
                            .lineLimit(1)
                    }
                    Spacer()
                    Image(systemName: "chevron.up.chevron.down")
                        .font(.system(size: 13))
                        .foregroundColor(.secondary)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(Color.secondary.opacity(0.09))
                .cornerRadius(12)
            }
            .disabled(isProcessing)

            if targetMediaFormat.supportsResolution {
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
            } else if targetMediaFormat == .gif {
                gifSpecsSection
            }

            Button {
                if targetMediaFormat == .gif {
                    convertVideoToGif()
                } else {
                    transcodeMedia()
                }
            } label: {
                Text(isProcessing ? "处理中..." : "开始转换为 \(targetMediaFormat.rawValue)")
                    .lineLimit(1)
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
        progressValue = 0.05
        exportedFileURL = nil
        statusMsg = "正在转码..."

        let target = targetMediaFormat
        let maxH = mp4MaxHeight

        // Native AVAssetExportSession path for MP4, MOV, M4V, M4A
        if target == .mp4H264 || target == .mp4Hevc || target == .mov || target == .m4v || target == .m4a {
            let asset = AVURLAsset(url: inUrl)
            let preset: String
            let fileType: AVFileType
            switch target {
            case .m4a:
                preset = AVAssetExportPresetAppleM4A
                fileType = .m4a
            case .mp4Hevc:
                preset = AVAssetExportPresetHEVCHighestQuality
                fileType = .mp4
            case .mov:
                preset = exportPresetForHeight(maxH, defaultPreset: AVAssetExportPresetHighestQuality)
                fileType = .mov
            case .m4v:
                preset = exportPresetForHeight(maxH, defaultPreset: AVAssetExportPresetHighestQuality)
                fileType = .m4v
            default:
                preset = exportPresetForHeight(maxH, defaultPreset: AVAssetExportPresetMediumQuality)
                fileType = .mp4
            }
            let outUrl = FileManager.default.temporaryDirectory
                .appendingPathComponent("Jools_\(Int(Date().timeIntervalSince1970)).\(target.ext)")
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
                    progressValue = 1.0
                    if exporter.status == .completed {
                        exportedFileURL = outUrl
                        let bytes = (try? Data(contentsOf: outUrl).count) ?? 0
                        statusMsg = "转码完成 (\(bytes / 1024) KB)"
                    } else {
                        statusMsg = "转码失败: \(exporter.error?.localizedDescription ?? "未知错误")"
                    }
                }
            }
            return
        }

        // Container muxer path for MKV, AVI, FLV, TS:
        // Step 1: Export clean H.264 + AAC intermediate MP4
        let tempMp4 = FileManager.default.temporaryDirectory
            .appendingPathComponent("Jools_tmp_h264_\(Int(Date().timeIntervalSince1970)).mp4")
        let outUrl = FileManager.default.temporaryDirectory
            .appendingPathComponent("Jools_\(Int(Date().timeIntervalSince1970)).\(target.ext)")
        try? FileManager.default.removeItem(at: tempMp4)
        try? FileManager.default.removeItem(at: outUrl)

        let asset = AVURLAsset(url: inUrl)
        let preset = exportPresetForHeight(maxH, defaultPreset: AVAssetExportPreset1280x720)
        guard let exporter = AVAssetExportSession(asset: asset, presetName: preset) ??
                AVAssetExportSession(asset: asset, presetName: AVAssetExportPresetMediumQuality) else {
            isProcessing = false
            statusMsg = "当前视频不支持转码"
            return
        }
        exporter.outputURL = tempMp4
        exporter.outputFileType = .mp4
        exporter.exportAsynchronously {
            if exporter.status != .completed {
                DispatchQueue.main.async {
                    isProcessing = false
                    statusMsg = "转码失败: \(exporter.error?.localizedDescription ?? "未知错误")"
                }
                return
            }
            DispatchQueue.main.async {
                progressValue = 0.65
                statusMsg = "正在封装 \(target.rawValue)..."
            }
            Task.detached(priority: .userInitiated) {
                defer { try? FileManager.default.removeItem(at: tempMp4) }
                do {
                    switch target {
                    case .mkv:
                        try await IosVideoContainerMuxer.remuxMp4ToMkv(mp4URL: tempMp4, outURL: outUrl)
                    case .flv:
                        try await IosVideoContainerMuxer.remuxMp4ToFlv(mp4URL: tempMp4, outURL: outUrl)
                    case .ts:
                        try await IosVideoContainerMuxer.remuxMp4ToTs(mp4URL: tempMp4, outURL: outUrl)
                    case .avi:
                        try await IosVideoContainerMuxer.remuxMp4ToAvi(mp4URL: tempMp4, outURL: outUrl)
                    default:
                        break
                    }
                    let bytes = (try? Data(contentsOf: outUrl).count) ?? 0
                    await MainActor.run {
                        isProcessing = false
                        progressValue = 1.0
                        exportedFileURL = outUrl
                        statusMsg = "\(target.rawValue) 转换完成 (\(bytes / 1024) KB)"
                    }
                } catch {
                    await MainActor.run {
                        isProcessing = false
                        statusMsg = "\(target.rawValue) 封装失败: \(error.localizedDescription)"
                    }
                }
            }
        }
    }

    private func exportPresetForHeight(_ maxH: Int, defaultPreset: String) -> String {
        switch maxH {
        case 1080: return AVAssetExportPreset1920x1080
        case 720: return AVAssetExportPreset1280x720
        case 480: return AVAssetExportPreset640x480
        default: return defaultPreset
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
                let actualFrameCount = renderedFrames.count
                await MainActor.run {
                    isProcessing = false
                    progressValue = 1.0
                    exportedFileURL = outUrl
                    statusMsg = "GIF 生成成功 (\(w)×\(h) · \(actualFrameCount)帧 · \(fileSize / 1024) KB)"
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

// MARK: - Pure Swift Video Container Muxer (MKV / AVI / FLV / MPEG-TS)

private enum IosVideoContainerMuxer {

    private struct ExtractedTracks {
        let width: Int
        let height: Int
        let fps: Int
        let durationSec: Double
        let sps: Data
        let pps: Data
        let avcConfig: Data
        let aacConfig: Data?
        let sampleRate: Int
        let channels: Int
        let samples: [(isVideo: Bool, ptsMs: Int64, isKey: Bool, data: Data)]
    }

    private static func readCompressedTracks(mp4URL: URL) async throws -> ExtractedTracks {
        let asset = AVURLAsset(url: mp4URL)
        let vTracks = try await asset.loadTracks(withMediaType: .video)
        guard let vTrack = vTracks.first else {
            throw NSError(domain: "Muxer", code: -1, userInfo: [NSLocalizedDescriptionKey: "未找到视频轨道"])
        }
        let aTracks = try await asset.loadTracks(withMediaType: .audio)
        let aTrack = aTracks.first

        let durTime = try await asset.load(.duration)
        let durSec = max(0.1, CMTimeGetSeconds(durTime))
        let nominalRate = (try? await vTrack.load(.nominalFrameRate)) ?? 30
        let fps = max(1, min(120, Int(nominalRate.rounded())))

        let reader = try AVAssetReader(asset: asset)
        let vOutput = AVAssetReaderTrackOutput(track: vTrack, outputSettings: nil)
        vOutput.alwaysCopiesSampleData = false
        reader.add(vOutput)

        var aOutput: AVAssetReaderTrackOutput?
        if let aTrack {
            let ao = AVAssetReaderTrackOutput(track: aTrack, outputSettings: nil)
            ao.alwaysCopiesSampleData = false
            reader.add(ao)
            aOutput = ao
        }

        guard reader.startReading() else {
            throw reader.error ?? NSError(domain: "Muxer", code: -2, userInfo: [NSLocalizedDescriptionKey: "无法读取视频流"])
        }

        var width = 1280
        var height = 720
        var sps = Data()
        var pps = Data()
        var avcConfig = Data()
        var aacConfig: Data?
        var sampleRate = 44100
        var channels = 2
        var samples: [(isVideo: Bool, ptsMs: Int64, isKey: Bool, data: Data)] = []

        var vSample = vOutput.copyNextSampleBuffer()
        var aSample = aOutput?.copyNextSampleBuffer()

        while vSample != nil || aSample != nil {
            let takeVideo: Bool
            if let vs = vSample, let asmp = aSample {
                takeVideo = CMTimeCompare(CMSampleBufferGetPresentationTimeStamp(vs), CMSampleBufferGetPresentationTimeStamp(asmp)) <= 0
            } else {
                takeVideo = vSample != nil
            }

            if takeVideo, let sb = vSample {
                if avcConfig.isEmpty, let desc = CMSampleBufferGetFormatDescription(sb) {
                    let dims = CMVideoFormatDescriptionGetDimensions(desc)
                    if dims.width > 0 && dims.height > 0 {
                        width = Int(dims.width)
                        height = Int(dims.height)
                    }
                    (sps, pps, avcConfig) = extractH264Config(desc)
                }
                if let data = copySampleBytes(sb) {
                    let pts = CMSampleBufferGetPresentationTimeStamp(sb)
                    let ptsMs = max(0, Int64((CMTimeGetSeconds(pts) * 1000.0).rounded()))
                    let isKey = isKeyFrame(sb)
                    samples.append((true, ptsMs, isKey, data))
                }
                vSample = vOutput.copyNextSampleBuffer()
            } else if let sb = aSample {
                if aacConfig == nil, let desc = CMSampleBufferGetFormatDescription(sb) {
                    if let asbd = CMAudioFormatDescriptionGetStreamBasicDescription(desc) {
                        sampleRate = max(8000, Int(asbd.pointee.mSampleRate))
                        channels = max(1, Int(asbd.pointee.mChannelsPerFrame))
                    }
                    aacConfig = buildAudioSpecificConfig(sampleRate: sampleRate, channels: channels)
                }
                if let data = copySampleBytes(sb) {
                    let pts = CMSampleBufferGetPresentationTimeStamp(sb)
                    let ptsMs = max(0, Int64((CMTimeGetSeconds(pts) * 1000.0).rounded()))
                    samples.append((false, ptsMs, true, data))
                }
                aSample = aOutput?.copyNextSampleBuffer()
            }
        }

        return ExtractedTracks(
            width: width, height: height, fps: fps, durationSec: durSec,
            sps: sps, pps: pps, avcConfig: avcConfig,
            aacConfig: aacConfig, sampleRate: sampleRate, channels: channels,
            samples: samples
        )
    }

    static func remuxMp4ToFlv(mp4URL: URL, outURL: URL) async throws {
        let tracks = try await readCompressedTracks(mp4URL: mp4URL)
        var out = Data()
        let hasAudio = tracks.aacConfig != nil
        out.append(contentsOf: [0x46, 0x4C, 0x56, 0x01, hasAudio ? 0x05 : 0x01, 0x00, 0x00, 0x00, 0x09])
        appendBE32(&out, 0)

        var vSeq = Data([0x17, 0x00, 0x00, 0x00, 0x00])
        vSeq.append(tracks.avcConfig)
        appendFlvTag(&out, type: 9, tsMs: 0, payload: vSeq)

        if let aacCfg = tracks.aacConfig {
            var aSeq = Data([0xAF, 0x00])
            aSeq.append(aacCfg)
            appendFlvTag(&out, type: 8, tsMs: 0, payload: aSeq)
        }

        for s in tracks.samples {
            let ts = Int32(clamping: s.ptsMs)
            if s.isVideo {
                var tag = Data([s.isKey ? 0x17 : 0x27, 0x01, 0x00, 0x00, 0x00])
                tag.append(s.data)
                appendFlvTag(&out, type: 9, tsMs: ts, payload: tag)
            } else if hasAudio {
                var tag = Data([0xAF, 0x01])
                tag.append(s.data)
                appendFlvTag(&out, type: 8, tsMs: ts, payload: tag)
            }
        }
        try out.write(to: outURL)
    }

    static func remuxMp4ToMkv(mp4URL: URL, outURL: URL) async throws {
        let tracks = try await readCompressedTracks(mp4URL: mp4URL)
        var out = Data()

        var ebml = Data()
        appendEbmlUInt(&ebml, id: 0x4286, value: 1)
        appendEbmlUInt(&ebml, id: 0x42F7, value: 1)
        appendEbmlUInt(&ebml, id: 0x42F2, value: 4)
        appendEbmlUInt(&ebml, id: 0x42F3, value: 8)
        appendEbmlString(&ebml, id: 0x4282, str: "matroska")
        appendEbmlUInt(&ebml, id: 0x4287, value: 2)
        appendEbmlUInt(&ebml, id: 0x4285, value: 2)
        appendEbmlElement(&out, id: 0x1A45DFA3, data: ebml)

        out.append(contentsOf: [0x18, 0x53, 0x80, 0x67, 0x01, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF])

        var info = Data()
        appendEbmlUInt(&info, id: 0x2AD7B1, value: 1_000_000)
        appendEbmlFloat64(&info, id: 0x4489, value: tracks.durationSec * 1000.0)
        appendEbmlString(&info, id: 0x4D80, str: "JoolsMuxer")
        appendEbmlString(&info, id: 0x5741, str: "JoolsMuxer")
        appendEbmlElement(&out, id: 0x1549A966, data: info)

        var tracksBody = Data()
        var vPixel = Data()
        appendEbmlUInt(&vPixel, id: 0xB0, value: UInt64(tracks.width))
        appendEbmlUInt(&vPixel, id: 0xBA, value: UInt64(tracks.height))
        var vEntry = Data()
        appendEbmlUInt(&vEntry, id: 0xD7, value: 1)
        appendEbmlUInt(&vEntry, id: 0x73C5, value: 1)
        appendEbmlUInt(&vEntry, id: 0x83, value: 1)
        appendEbmlString(&vEntry, id: 0x86, str: "V_MPEG4/ISO/AVC")
        appendEbmlElement(&vEntry, id: 0x63A2, data: tracks.avcConfig)
        appendEbmlElement(&vEntry, id: 0xE0, data: vPixel)
        appendEbmlElement(&tracksBody, id: 0xAE, data: vEntry)

        if let aacCfg = tracks.aacConfig {
            var aAudio = Data()
            appendEbmlFloat64(&aAudio, id: 0xB5, value: Double(tracks.sampleRate))
            appendEbmlUInt(&aAudio, id: 0x9F, value: UInt64(tracks.channels))
            var aEntry = Data()
            appendEbmlUInt(&aEntry, id: 0xD7, value: 2)
            appendEbmlUInt(&aEntry, id: 0x73C5, value: 2)
            appendEbmlUInt(&aEntry, id: 0x83, value: 2)
            appendEbmlString(&aEntry, id: 0x86, str: "A_AAC")
            appendEbmlElement(&aEntry, id: 0x63A2, data: aacCfg)
            appendEbmlElement(&aEntry, id: 0xE1, data: aAudio)
            appendEbmlElement(&tracksBody, id: 0xAE, data: aEntry)
        }
        appendEbmlElement(&out, id: 0x1654AE6B, data: tracksBody)

        var clusterStartMs: Int64 = -1
        var clusterBuf = Data()
        func flushCluster() {
            if !clusterBuf.isEmpty && clusterStartMs >= 0 {
                var body = Data()
                appendEbmlUInt(&body, id: 0xE7, value: UInt64(clusterStartMs))
                body.append(clusterBuf)
                appendEbmlElement(&out, id: 0x1F43B675, data: body)
                clusterBuf.removeAll(keepingCapacity: true)
            }
        }

        for s in tracks.samples {
            if clusterStartMs < 0 || (s.isVideo && s.isKey && s.ptsMs - clusterStartMs >= 2000) || (s.ptsMs - clusterStartMs >= 5000) {
                flushCluster()
                clusterStartMs = s.ptsMs
            }
            let relTs = Int16(clamping: s.ptsMs - clusterStartMs)
            let trackNum: UInt8 = s.isVideo ? 1 : 2
            var block = Data()
            block.append(0x80 | trackNum)
            block.append(UInt8((relTs >> 8) & 0xFF))
            block.append(UInt8(relTs & 0xFF))
            block.append(s.isVideo && s.isKey ? 0x80 : 0x00)
            block.append(s.data)
            appendEbmlElement(&clusterBuf, id: 0xA3, data: block)
        }
        flushCluster()
        try out.write(to: outURL)
    }

    static func remuxMp4ToTs(mp4URL: URL, outURL: URL) async throws {
        let tracks = try await readCompressedTracks(mp4URL: mp4URL)
        var out = Data()
        let hasAudio = tracks.aacConfig != nil
        var patCc = 0, pmtCc = 0, vCc = 0, aCc = 0
        var lastPsiMs: Int64 = -2000

        func writePsi() {
            appendTsPat(&out, cc: patCc); patCc += 1
            appendTsPmt(&out, cc: pmtCc, hasAudio: hasAudio); pmtCc += 1
        }
        writePsi()

        for s in tracks.samples {
            let pts90k = s.ptsMs * 90
            if s.isVideo {
                if s.isKey && s.ptsMs - lastPsiMs >= 1000 {
                    writePsi()
                    lastPsiMs = s.ptsMs
                }
                var frame = Data()
                if s.isKey && !tracks.sps.isEmpty {
                    frame.append(contentsOf: [0, 0, 0, 1]); frame.append(tracks.sps)
                    frame.append(contentsOf: [0, 0, 0, 1]); frame.append(tracks.pps)
                }
                frame.append(avccToAnnexB(s.data))
                let pes = buildPesPacket(streamId: 0xE0, pts90k: pts90k, payload: frame)
                vCc = appendTsPesPackets(&out, pid: 0x0100, pes: pes, startCc: vCc, pcr90k: s.isKey ? pts90k : -1)
            } else if hasAudio {
                let adts = addAdtsHeader(aac: s.data, sampleRate: tracks.sampleRate, channels: tracks.channels)
                let pes = buildPesPacket(streamId: 0xC0, pts90k: pts90k, payload: adts)
                aCc = appendTsPesPackets(&out, pid: 0x0101, pes: pes, startCc: aCc, pcr90k: -1)
            }
        }
        try out.write(to: outURL)
    }

    static func remuxMp4ToAvi(mp4URL: URL, outURL: URL) async throws {
        let tracks = try await readCompressedTracks(mp4URL: mp4URL)

        // Read decoded 16-bit PCM audio if audio track exists
        let asset = AVURLAsset(url: mp4URL)
        let aTracks = (try? await asset.loadTracks(withMediaType: .audio)) ?? []
        var pcmChunks: [(ptsMs: Int64, data: Data)] = []
        var pcmRate = tracks.sampleRate
        var pcmChannels = tracks.channels

        if let aTrack = aTracks.first {
            let reader = try AVAssetReader(asset: asset)
            let settings: [String: Any] = [
                AVFormatIDKey: kAudioFormatLinearPCM,
                AVLinearPCMBitDepthKey: 16,
                AVLinearPCMIsFloatKey: false,
                AVLinearPCMIsBigEndianKey: false,
                AVLinearPCMIsNonInterleaved: false
            ]
            let ao = AVAssetReaderTrackOutput(track: aTrack, outputSettings: settings)
            reader.add(ao)
            if reader.startReading() {
                while let sb = ao.copyNextSampleBuffer() {
                    if let desc = CMSampleBufferGetFormatDescription(sb),
                       let asbd = CMAudioFormatDescriptionGetStreamBasicDescription(desc) {
                        pcmRate = Int(asbd.pointee.mSampleRate)
                        pcmChannels = Int(asbd.pointee.mChannelsPerFrame)
                    }
                    if let d = copySampleBytes(sb) {
                        let ptsMs = max(0, Int64((CMTimeGetSeconds(CMSampleBufferGetPresentationTimeStamp(sb)) * 1000.0).rounded()))
                        pcmChunks.append((ptsMs, d))
                    }
                }
            }
        }

        let hasAudio = !pcmChunks.isEmpty
        let videoSamples = tracks.samples.filter { $0.isVideo }
        let totalFrames = videoSamples.count

        var moviBody = Data("movi".utf8)
        var idxEntries: [(fourCC: String, flags: UInt32, offset: UInt32, size: UInt32)] = []
        var audioIdx = 0

        for v in videoSamples {
            while audioIdx < pcmChunks.count && pcmChunks[audioIdx].ptsMs <= v.ptsMs {
                let pcm = pcmChunks[audioIdx].data
                let off = UInt32(moviBody.count)
                idxEntries.append(("01wb", 0x10, off, UInt32(pcm.count)))
                moviBody.append(contentsOf: "01wb".utf8)
                appendLE32(&moviBody, UInt32(pcm.count))
                moviBody.append(pcm)
                if (pcm.count & 1) != 0 { moviBody.append(0) }
                audioIdx += 1
            }

            var frame = Data()
            if v.isKey && !tracks.sps.isEmpty {
                frame.append(contentsOf: [0, 0, 0, 1]); frame.append(tracks.sps)
                frame.append(contentsOf: [0, 0, 0, 1]); frame.append(tracks.pps)
            }
            frame.append(avccToAnnexB(v.data))
            let off = UInt32(moviBody.count)
            idxEntries.append(("00dc", v.isKey ? 0x10 : 0x00, off, UInt32(frame.count)))
            moviBody.append(contentsOf: "00dc".utf8)
            appendLE32(&moviBody, UInt32(frame.count))
            moviBody.append(frame)
            if (frame.count & 1) != 0 { moviBody.append(0) }
        }

        while audioIdx < pcmChunks.count {
            let pcm = pcmChunks[audioIdx].data
            let off = UInt32(moviBody.count)
            idxEntries.append(("01wb", 0x10, off, UInt32(pcm.count)))
            moviBody.append(contentsOf: "01wb".utf8)
            appendLE32(&moviBody, UInt32(pcm.count))
            moviBody.append(pcm)
            if (pcm.count & 1) != 0 { moviBody.append(0) }
            audioIdx += 1
        }

        let hdrl = buildAviHdrl(
            width: tracks.width, height: tracks.height, fps: tracks.fps,
            totalFrames: totalFrames, hasAudio: hasAudio,
            sampleRate: pcmRate, channels: pcmChannels
        )
        var idx1 = Data("idx1".utf8)
        appendLE32(&idx1, UInt32(idxEntries.count * 16))
        for e in idxEntries {
            idx1.append(contentsOf: e.fourCC.utf8)
            appendLE32(&idx1, e.flags)
            appendLE32(&idx1, e.offset)
            appendLE32(&idx1, e.size)
        }

        var riffBody = Data("AVI ".utf8)
        riffBody.append(hdrl)
        riffBody.append(contentsOf: "LIST".utf8)
        appendLE32(&riffBody, UInt32(moviBody.count))
        riffBody.append(moviBody)
        riffBody.append(idx1)

        var out = Data("RIFF".utf8)
        appendLE32(&out, UInt32(riffBody.count))
        out.append(riffBody)
        try out.write(to: outURL)
    }

    // MARK: - Low-level helpers

    private static func extractH264Config(_ desc: CMFormatDescription) -> (Data, Data, Data) {
        var spsData = Data()
        var ppsData = Data()
        var spsPtr: UnsafePointer<UInt8>?
        var spsSize = 0
        if CMVideoFormatDescriptionGetH264ParameterSetAtIndex(desc, parameterSetIndex: 0, parameterSetPointerOut: &spsPtr, parameterSetSizeOut: &spsSize, parameterSetCountOut: nil, nalUnitHeaderLengthOut: nil) == noErr,
           let ptr = spsPtr {
            spsData = Data(bytes: ptr, count: spsSize)
        }
        var ppsPtr: UnsafePointer<UInt8>?
        var ppsSize = 0
        if CMVideoFormatDescriptionGetH264ParameterSetAtIndex(desc, parameterSetIndex: 1, parameterSetPointerOut: &ppsPtr, parameterSetSizeOut: &ppsSize, parameterSetCountOut: nil, nalUnitHeaderLengthOut: nil) == noErr,
           let ptr = ppsPtr {
            ppsData = Data(bytes: ptr, count: ppsSize)
        }
        var cfg = Data()
        if spsData.count >= 4 {
            cfg.append(1)
            cfg.append(spsData[1])
            cfg.append(spsData[2])
            cfg.append(spsData[3])
            cfg.append(0xFF)
            cfg.append(0xE1)
            cfg.append(UInt8((spsData.count >> 8) & 0xFF))
            cfg.append(UInt8(spsData.count & 0xFF))
            cfg.append(spsData)
            cfg.append(1)
            cfg.append(UInt8((ppsData.count >> 8) & 0xFF))
            cfg.append(UInt8(ppsData.count & 0xFF))
            cfg.append(ppsData)
        }
        return (spsData, ppsData, cfg)
    }

    private static func buildAudioSpecificConfig(sampleRate: Int, channels: Int) -> Data {
        let freqIdx: Int = {
            switch sampleRate {
            case 96000: return 0; case 88200: return 1; case 64000: return 2; case 48000: return 3
            case 44100: return 4; case 32000: return 5; case 24000: return 6; case 22050: return 7
            case 16000: return 8; case 12000: return 9; case 11025: return 10; case 8000: return 11
            default: return 4
            }
        }()
        let val = UInt16((2 << 11) | (freqIdx << 7) | ((channels & 0x0F) << 3))
        return Data([UInt8(val >> 8), UInt8(val & 0xFF)])
    }

    private static func copySampleBytes(_ sb: CMSampleBuffer) -> Data? {
        guard let block = CMSampleBufferGetDataBuffer(sb) else { return nil }
        let len = CMBlockBufferGetDataLength(block)
        guard len > 0 else { return nil }
        var data = Data(count: len)
        data.withUnsafeMutableBytes { rawBuf in
            if let base = rawBuf.baseAddress {
                CMBlockBufferCopyDataBytes(block, atOffset: 0, dataLength: len, destination: base)
            }
        }
        return data
    }

    private static func isKeyFrame(_ sb: CMSampleBuffer) -> Bool {
        guard let arr = CMSampleBufferGetSampleAttachmentsArray(sb, createIfNecessary: false) as? [[CFString: Any]],
              let first = arr.first else {
            return true
        }
        return !(first[kCMSampleAttachmentKey_NotSync] as? Bool ?? false)
    }

    private static func avccToAnnexB(_ data: Data) -> Data {
        var out = Data()
        var off = 0
        let bytes = [UInt8](data)
        while off + 4 <= bytes.count {
            let len = (Int(bytes[off]) << 24) | (Int(bytes[off + 1]) << 16) | (Int(bytes[off + 2]) << 8) | Int(bytes[off + 3])
            off += 4
            if len <= 0 || off + len > bytes.count { break }
            out.append(contentsOf: [0, 0, 0, 1])
            out.append(contentsOf: bytes[off..<(off + len)])
            off += len
        }
        return out
    }

    private static func appendFlvTag(_ out: inout Data, type: UInt8, tsMs: Int32, payload: Data) {
        let len = payload.count
        let ts = UInt32(bitPattern: tsMs)
        out.append(type & 0x1F)
        out.append(UInt8((len >> 16) & 0xFF))
        out.append(UInt8((len >> 8) & 0xFF))
        out.append(UInt8(len & 0xFF))
        out.append(UInt8((ts >> 16) & 0xFF))
        out.append(UInt8((ts >> 8) & 0xFF))
        out.append(UInt8(ts & 0xFF))
        out.append(UInt8((ts >> 24) & 0xFF))
        out.append(contentsOf: [0, 0, 0])
        out.append(payload)
        appendBE32(&out, UInt32(11 + len))
    }

    private static func appendEbmlElement(_ out: inout Data, id: UInt32, data: Data) {
        if id <= 0xFF { out.append(UInt8(id)) }
        else if id <= 0xFFFF { out.append(UInt8((id >> 8) & 0xFF)); out.append(UInt8(id & 0xFF)) }
        else if id <= 0xFFFFFF { out.append(UInt8((id >> 16) & 0xFF)); out.append(UInt8((id >> 8) & 0xFF)); out.append(UInt8(id & 0xFF)) }
        else { appendBE32(&out, id) }

        let size = data.count
        if size < 0x7F {
            out.append(UInt8(0x80 | size))
        } else if size < 0x3FFF {
            out.append(UInt8(0x40 | (size >> 8))); out.append(UInt8(size & 0xFF))
        } else if size < 0x1FFFFF {
            out.append(UInt8(0x20 | (size >> 16))); out.append(UInt8((size >> 8) & 0xFF)); out.append(UInt8(size & 0xFF))
        } else {
            out.append(UInt8(0x10 | (size >> 24))); out.append(UInt8((size >> 16) & 0xFF)); out.append(UInt8((size >> 8) & 0xFF)); out.append(UInt8(size & 0xFF))
        }
        out.append(data)
    }

    private static func appendEbmlUInt(_ out: inout Data, id: UInt32, value: UInt64) {
        var bytes: [UInt8] = []
        var v = value
        repeat {
            bytes.insert(UInt8(v & 0xFF), at: 0)
            v >>= 8
        } while v > 0
        appendEbmlElement(&out, id: id, data: Data(bytes))
    }

    private static func appendEbmlString(_ out: inout Data, id: UInt32, str: String) {
        appendEbmlElement(&out, id: id, data: Data(str.utf8))
    }

    private static func appendEbmlFloat64(_ out: inout Data, id: UInt32, value: Double) {
        var bits = value.bitPattern.bigEndian
        let d = withUnsafeBytes(of: &bits) { Data($0) }
        appendEbmlElement(&out, id: id, data: d)
    }

    private static func appendTsPat(_ out: inout Data, cc: Int) {
        let sec: [UInt8] = [0x00, 0x00, 0xB0, 0x0D, 0x00, 0x01, 0xC1, 0x00, 0x00, 0x00, 0x01, 0xF0, 0x00]
        let crc = crc32Mpeg2(sec, offset: 1, len: sec.count - 1)
        var pkt = [UInt8](repeating: 0xFF, count: 188)
        pkt[0] = 0x47; pkt[1] = 0x40; pkt[2] = 0x00; pkt[3] = UInt8(0x10 | (cc & 0x0F))
        for i in 0..<sec.count { pkt[4 + i] = sec[i] }
        let c = 4 + sec.count
        pkt[c] = UInt8((crc >> 24) & 0xFF); pkt[c + 1] = UInt8((crc >> 16) & 0xFF)
        pkt[c + 2] = UInt8((crc >> 8) & 0xFF); pkt[c + 3] = UInt8(crc & 0xFF)
        out.append(contentsOf: pkt)
    }

    private static func appendTsPmt(_ out: inout Data, cc: Int, hasAudio: Bool) {
        var sec: [UInt8] = [0x00, 0x02]
        let secLen = hasAudio ? 23 : 18
        sec.append(UInt8(0xB0 | ((secLen >> 8) & 0x0F)))
        sec.append(UInt8(secLen & 0xFF))
        sec.append(contentsOf: [0x00, 0x01, 0xC1, 0x00, 0x00, 0xE1, 0x00, 0xF0, 0x00, 0x1B, 0xE1, 0x00, 0xF0, 0x00])
        if hasAudio {
            sec.append(contentsOf: [0x0F, 0xE1, 0x01, 0xF0, 0x00])
        }
        let crc = crc32Mpeg2(sec, offset: 1, len: sec.count - 1)
        var pkt = [UInt8](repeating: 0xFF, count: 188)
        pkt[0] = 0x47; pkt[1] = 0x50; pkt[2] = 0x00; pkt[3] = UInt8(0x10 | (cc & 0x0F))
        for i in 0..<sec.count { pkt[4 + i] = sec[i] }
        let c = 4 + sec.count
        pkt[c] = UInt8((crc >> 24) & 0xFF); pkt[c + 1] = UInt8((crc >> 16) & 0xFF)
        pkt[c + 2] = UInt8((crc >> 8) & 0xFF); pkt[c + 3] = UInt8(crc & 0xFF)
        out.append(contentsOf: pkt)
    }

    private static func buildPesPacket(streamId: UInt8, pts90k: Int64, payload: Data) -> Data {
        let lenField = (streamId != 0xE0 && payload.count + 8 <= 0xFFFF) ? (payload.count + 8) : 0
        var pes = Data([0x00, 0x00, 0x01, streamId, UInt8((lenField >> 8) & 0xFF), UInt8(lenField & 0xFF), 0x80, 0x80, 5])
        pes.append(UInt8(0x21 | Int(((pts90k >> 30) & 0x07) << 1)))
        pes.append(UInt8((pts90k >> 22) & 0xFF))
        pes.append(UInt8(0x01 | Int(((pts90k >> 15) & 0x7F) << 1)))
        pes.append(UInt8((pts90k >> 7) & 0xFF))
        pes.append(UInt8(0x01 | Int((pts90k & 0x7F) << 1)))
        pes.append(payload)
        return pes
    }

    private static func appendTsPesPackets(_ out: inout Data, pid: Int, pes: Data, startCc: Int, pcr90k: Int64) -> Int {
        var cc = startCc
        var off = 0
        var first = true
        let pesBytes = [UInt8](pes)
        while off < pesBytes.count {
            var pkt = [UInt8](repeating: 0xFF, count: 188)
            pkt[0] = 0x47
            pkt[1] = UInt8((first ? 0x40 : 0x00) | ((pid >> 8) & 0x1F))
            pkt[2] = UInt8(pid & 0xFF)
            let needPcr = first && pcr90k >= 0
            let rem = pesBytes.count - off
            if needPcr {
                let pLen = min(rem, 176)
                let adapt = 184 - pLen
                pkt[3] = UInt8(0x30 | (cc & 0x0F))
                pkt[4] = UInt8(adapt - 1)
                pkt[5] = 0x10
                pkt[6] = UInt8((pcr90k >> 25) & 0xFF)
                pkt[7] = UInt8((pcr90k >> 17) & 0xFF)
                pkt[8] = UInt8((pcr90k >> 9) & 0xFF)
                pkt[9] = UInt8((pcr90k >> 1) & 0xFF)
                pkt[10] = UInt8(((pcr90k & 1) << 7) | 0x7E)
                pkt[11] = 0x00
                for i in 0..<pLen { pkt[188 - pLen + i] = pesBytes[off + i] }
                off += pLen
            } else if rem < 184 {
                let adapt = 184 - rem
                pkt[3] = UInt8(0x30 | (cc & 0x0F))
                pkt[4] = UInt8(adapt - 1)
                if adapt >= 2 { pkt[5] = 0x00 }
                for i in 0..<rem { pkt[4 + adapt + i] = pesBytes[off + i] }
                off += rem
            } else {
                pkt[3] = UInt8(0x10 | (cc & 0x0F))
                for i in 0..<184 { pkt[4 + i] = pesBytes[off + i] }
                off += 184
            }
            out.append(contentsOf: pkt)
            cc = (cc + 1) & 0x0F
            first = false
        }
        return cc
    }

    private static func addAdtsHeader(aac: Data, sampleRate: Int, channels: Int) -> Data {
        let freqIdx: Int = {
            switch sampleRate {
            case 96000: return 0; case 88200: return 1; case 64000: return 2; case 48000: return 3
            case 44100: return 4; case 32000: return 5; case 24000: return 6; case 22050: return 7
            case 16000: return 8; case 12000: return 9; case 11025: return 10; case 8000: return 11
            default: return 4
            }
        }()
        let frameLen = aac.count + 7
        var adts = Data(count: 7)
        adts[0] = 0xFF
        adts[1] = 0xF1
        adts[2] = UInt8((1 << 6) | (freqIdx << 2) | (channels >> 2))
        adts[3] = UInt8(((channels & 3) << 6) | (frameLen >> 11))
        adts[4] = UInt8((frameLen >> 3) & 0xFF)
        adts[5] = UInt8(((frameLen & 7) << 5) | 0x1F)
        adts[6] = 0xFC
        adts.append(aac)
        return adts
    }

    private static func crc32Mpeg2(_ data: [UInt8], offset: Int, len: Int) -> UInt32 {
        var crc: UInt32 = 0xFFFF_FFFF
        for i in offset..<(offset + len) {
            crc ^= UInt32(data[i]) << 24
            for _ in 0..<8 {
                crc = (crc & 0x8000_0000) != 0 ? (crc << 1) ^ 0x04C1_1DB7 : (crc << 1)
            }
        }
        return crc
    }

    private static func buildAviHdrl(
        width: Int, height: Int, fps: Int, totalFrames: Int,
        hasAudio: Bool, sampleRate: Int, channels: Int
    ) -> Data {
        var avih = Data()
        appendLE32(&avih, UInt32(1_000_000 / max(1, fps)))
        appendLE32(&avih, 0); appendLE32(&avih, 0); appendLE32(&avih, 0x10)
        appendLE32(&avih, UInt32(totalFrames)); appendLE32(&avih, 0)
        appendLE32(&avih, hasAudio ? 2 : 1); appendLE32(&avih, 0)
        appendLE32(&avih, UInt32(width)); appendLE32(&avih, UInt32(height))
        for _ in 0..<4 { appendLE32(&avih, 0) }

        var vStrh = Data("vidsH264".utf8)
        appendLE32(&vStrh, 0); appendLE16(&vStrh, 0); appendLE16(&vStrh, 0); appendLE32(&vStrh, 0)
        appendLE32(&vStrh, 1); appendLE32(&vStrh, UInt32(fps)); appendLE32(&vStrh, 0)
        appendLE32(&vStrh, UInt32(totalFrames)); appendLE32(&vStrh, 0); appendLE32(&vStrh, 0xFFFF_FFFF)
        appendLE32(&vStrh, 0)
        appendLE16(&vStrh, 0); appendLE16(&vStrh, 0); appendLE16(&vStrh, UInt16(width)); appendLE16(&vStrh, UInt16(height))

        var vStrf = Data()
        appendLE32(&vStrf, 40); appendLE32(&vStrf, UInt32(width)); appendLE32(&vStrf, UInt32(height))
        appendLE16(&vStrf, 1); appendLE16(&vStrf, 24)
        vStrf.append(contentsOf: "H264".utf8)
        appendLE32(&vStrf, UInt32(width * height * 3))
        for _ in 0..<4 { appendLE32(&vStrf, 0) }

        var vStrl = Data("strl".utf8)
        vStrl.append(contentsOf: "strh".utf8); appendLE32(&vStrl, UInt32(vStrh.count)); vStrl.append(vStrh)
        vStrl.append(contentsOf: "strf".utf8); appendLE32(&vStrl, UInt32(vStrf.count)); vStrl.append(vStrf)

        var hdrlBody = Data("hdrl".utf8)
        hdrlBody.append(contentsOf: "avih".utf8); appendLE32(&hdrlBody, UInt32(avih.count)); hdrlBody.append(avih)
        hdrlBody.append(contentsOf: "LIST".utf8); appendLE32(&hdrlBody, UInt32(vStrl.count)); hdrlBody.append(vStrl)

        if hasAudio {
            let blockAlign = channels * 2
            let avgBytes = sampleRate * blockAlign
            var aStrh = Data("auds".utf8)
            appendLE32(&aStrh, 0); appendLE32(&aStrh, 0); appendLE16(&aStrh, 0); appendLE16(&aStrh, 0); appendLE32(&aStrh, 0)
            appendLE32(&aStrh, UInt32(blockAlign)); appendLE32(&aStrh, UInt32(avgBytes))
            appendLE32(&aStrh, 0); appendLE32(&aStrh, 0); appendLE32(&aStrh, 0); appendLE32(&aStrh, 0xFFFF_FFFF)
            appendLE32(&aStrh, UInt32(blockAlign))
            appendLE16(&aStrh, 0); appendLE16(&aStrh, 0); appendLE16(&aStrh, 0); appendLE16(&aStrh, 0)

            var aStrf = Data()
            appendLE16(&aStrf, 1); appendLE16(&aStrf, UInt16(channels))
            appendLE32(&aStrf, UInt32(sampleRate)); appendLE32(&aStrf, UInt32(avgBytes))
            appendLE16(&aStrf, UInt16(blockAlign)); appendLE16(&aStrf, 16); appendLE16(&aStrf, 0)

            var aStrl = Data("strl".utf8)
            aStrl.append(contentsOf: "strh".utf8); appendLE32(&aStrl, UInt32(aStrh.count)); aStrl.append(aStrh)
            aStrl.append(contentsOf: "strf".utf8); appendLE32(&aStrl, UInt32(aStrf.count)); aStrl.append(aStrf)
            hdrlBody.append(contentsOf: "LIST".utf8); appendLE32(&hdrlBody, UInt32(aStrl.count)); hdrlBody.append(aStrl)
        }

        var hdrl = Data("LIST".utf8)
        appendLE32(&hdrl, UInt32(hdrlBody.count))
        hdrl.append(hdrlBody)
        return hdrl
    }

    private static func appendBE32(_ out: inout Data, _ v: UInt32) {
        out.append(UInt8((v >> 24) & 0xFF))
        out.append(UInt8((v >> 16) & 0xFF))
        out.append(UInt8((v >> 8) & 0xFF))
        out.append(UInt8(v & 0xFF))
    }

    private static func appendLE32(_ out: inout Data, _ v: UInt32) {
        out.append(UInt8(v & 0xFF))
        out.append(UInt8((v >> 8) & 0xFF))
        out.append(UInt8((v >> 16) & 0xFF))
        out.append(UInt8((v >> 24) & 0xFF))
    }

    private static func appendLE16(_ out: inout Data, _ v: UInt16) {
        out.append(UInt8(v & 0xFF))
        out.append(UInt8((v >> 8) & 0xFF))
    }
}
