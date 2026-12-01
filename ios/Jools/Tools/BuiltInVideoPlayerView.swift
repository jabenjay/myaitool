import SwiftUI
import AVFoundation
import AVKit
import MediaPlayer

enum VideoAspectMode: String, CaseIterable {
    case fit = "默认"
    case fill = "填充"
    case stretch = "拉伸"
    case ratio16_9 = "16:9"
    case ratio4_3 = "4:3"

    var gravity: AVLayerVideoGravity {
        switch self {
        case .fit: return .resizeAspect
        case .fill: return .resizeAspectFill
        case .stretch, .ratio16_9, .ratio4_3: return .resize
        }
    }

    var fixedAspect: CGFloat? {
        switch self {
        case .ratio16_9: return 16.0 / 9.0
        case .ratio4_3: return 4.0 / 3.0
        default: return nil
        }
    }
}

struct AVPlayerLayerView: UIViewRepresentable {
    let player: AVPlayer
    var videoGravity: AVLayerVideoGravity = .resizeAspect

    final class PlayerUIView: UIView {
        override static var layerClass: AnyClass { AVPlayerLayer.self }
        var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
    }

    func makeUIView(context: Context) -> PlayerUIView {
        let v = PlayerUIView()
        v.backgroundColor = .black
        v.playerLayer.player = player
        v.playerLayer.videoGravity = videoGravity
        return v
    }

    func updateUIView(_ uiView: PlayerUIView, context: Context) {
        uiView.playerLayer.player = player
        if uiView.playerLayer.videoGravity != videoGravity {
            uiView.playerLayer.videoGravity = videoGravity
        }
    }
}

private struct FullscreenLongPressOverlay: UIViewRepresentable {
    let onLongPressBegin: (CGFloat, CGFloat) -> Void
    let onLongPressEnd: () -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onBegin: onLongPressBegin, onEnd: onLongPressEnd)
    }

    func makeUIView(context: Context) -> UIView {
        let v = UIView()
        v.backgroundColor = .clear
        let lp = UILongPressGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleLongPress(_:)))
        lp.minimumPressDuration = 0.35
        lp.cancelsTouchesInView = false
        v.addGestureRecognizer(lp)
        return v
    }

    func updateUIView(_ uiView: UIView, context: Context) {
        context.coordinator.onBegin = onLongPressBegin
        context.coordinator.onEnd = onLongPressEnd
    }

    final class Coordinator: NSObject {
        var onBegin: (CGFloat, CGFloat) -> Void
        var onEnd: () -> Void
        init(onBegin: @escaping (CGFloat, CGFloat) -> Void, onEnd: @escaping () -> Void) {
            self.onBegin = onBegin
            self.onEnd = onEnd
        }

        @objc func handleLongPress(_ gr: UILongPressGestureRecognizer) {
            guard let view = gr.view else { return }
            switch gr.state {
            case .began:
                let x = gr.location(in: view).x
                onBegin(x, max(1, view.bounds.width))
            case .ended, .cancelled, .failed:
                onEnd()
            default:
                break
            }
        }
    }
}

struct VideoAnchorRect: Equatable {
    let inViewport: Bool
    let centerXRatio: CGFloat
    let centerYRatio: CGFloat
}

struct BuiltInVideoPlayerView: View {
    let videoUrl: String
    let pageTitle: String
    var videoAnchor: VideoAnchorRect? = nil
    var webViewFrame: CGRect = .zero
    let onClose: () -> Void
    let onDownload: (String) -> Void

    @StateObject private var danmakuMgr = TvBoxDanmakuManager.shared

    @State private var player: AVPlayer?
    @State private var isPlaying = true
    @State private var isFullscreen = false
    @State private var controlsVisible = true
    @State private var currentSec: Double = 0
    @State private var durationSec: Double = 0
    @State private var isSeeking = false
    @State private var playbackSpeed: Float = 1.0
    @State private var aspectMode: VideoAspectMode = .fit

    @State private var videoSize: CGSize = .zero
    @State private var isFullscreenLandscape = true
    @State private var hasManualOrientationOverride = false

    @State private var offset: CGSize = .zero
    @State private var dragStartOffset: CGSize = .zero
    @State private var scale: CGFloat = 1.0
    @State private var lastScale: CGFloat = 1.0
    @State private var lastTapTime: Date = .distantPast
    @State private var lastTapSide: Int = 0
    @State private var singleTapWorkItem: DispatchWorkItem?
    @State private var seekOverlaySide: Int = 0
    @State private var seekOverlayAccumSec: Int = 0
    @State private var seekOverlayDismissWork: DispatchWorkItem?

    // Fullscreen long-press 3x seek
    @State private var longPressSeekMode: Int = 0 // -1 rewind 3x, 1 forward 3x, 0 none
    @State private var wasPlayingBeforeLongPress: Bool = true
    @State private var rewindTimer: Timer? = nil

    // Danmaku state
    @State private var danmakuEnabled: Bool = true
    @State private var danmakuComments: [DanmakuComment] = []
    @State private var danmakuLabel: String = ""
    @State private var showDanmakuSearchSheet: Bool = false

    private let speeds: [Float] = [0.5, 0.75, 1.0, 1.25, 1.5, 2.0]

    private var isPortraitVideo: Bool {
        videoSize.width > 0 && videoSize.height > 0 && videoSize.height > videoSize.width
    }

    var body: some View {
        GeometryReader { geo in
            let w = isFullscreen ? geo.size.width : min(geo.size.width - 24, 300 * scale)
            let h = isFullscreen ? geo.size.height : w * 9.0 / 16.0

            ZStack {
                if let p = player {
                    ZStack {
                        Color.black
                        if let fixed = aspectMode.fixedAspect {
                            AVPlayerLayerView(player: p, videoGravity: aspectMode.gravity)
                                .aspectRatio(fixed, contentMode: .fit)
                                .frame(maxWidth: w, maxHeight: h)
                                .clipped()
                        } else {
                            AVPlayerLayerView(player: p, videoGravity: aspectMode.gravity)
                                .frame(width: w, height: h)
                                .clipped()
                        }
                    }
                    .frame(width: w, height: h)
                    .contentShape(Rectangle())
                    .overlay {
                        if isFullscreen {
                            FullscreenLongPressOverlay(
                                onLongPressBegin: { x, width in
                                    startLongPressSeek(side: x < width / 2.0 ? -1 : 1)
                                },
                                onLongPressEnd: {
                                    stopLongPressSeek()
                                }
                            )
                        }
                    }
                    .gesture(
                        SpatialTapGesture()
                            .onEnded { value in
                                handleVideoTap(tapX: value.location.x, width: max(1, w))
                            }
                    )
                } else {
                    Color.black.frame(width: w, height: h)
                    ProgressView().tint(.white)
                }

                if danmakuEnabled && !danmakuComments.isEmpty {
                    TvBoxDanmakuCanvasView(
                        comments: danmakuComments,
                        currentTimeSec: currentSec,
                        settings: danmakuMgr.settings,
                        isPlaying: isPlaying,
                        playbackRate: longPressSeekMode > 0 ? 3.0 : playbackSpeed
                    )
                    .frame(width: w, height: h)
                    .allowsHitTesting(false)
                }

                if longPressSeekMode != 0 {
                    VStack {
                        HStack(spacing: 6) {
                            Image(systemName: longPressSeekMode < 0 ? "backward.fill" : "forward.fill")
                                .font(.system(size: 13, weight: .bold))
                            Text(longPressSeekMode < 0 ? "3x 快退中" : "3x 快进中")
                                .font(.system(size: 13, weight: .semibold))
                        }
                        .foregroundColor(.white)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 7)
                        .background(Color.black.opacity(0.72))
                        .clipShape(Capsule())
                        .padding(.top, isFullscreen ? 54 : 16)
                        Spacer()
                    }
                    .frame(width: w, height: h)
                    .allowsHitTesting(false)
                }

                if seekOverlaySide != 0 {
                    HStack {
                        if seekOverlaySide > 0 { Spacer() }
                        Text(seekOverlaySide < 0 ? "<< \(seekOverlayAccumSec)秒" : "\(seekOverlayAccumSec)秒 >>")
                            .font(.system(size: isFullscreen ? 15 : 12, weight: .semibold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 7)
                            .background(Color.black.opacity(0.68))
                            .clipShape(Capsule())
                            .padding(.horizontal, isFullscreen ? 44 : 16)
                        if seekOverlaySide < 0 { Spacer() }
                    }
                    .frame(width: w, height: h)
                    .allowsHitTesting(false)
                }

                if controlsVisible {
                    ZStack {
                        // Top bar
                        VStack {
                            HStack(spacing: 6) {
                                Button {
                                    if isFullscreen {
                                        applyFullscreenOrientation(fullscreen: false, landscape: false)
                                    }
                                    onClose()
                                } label: {
                                    Image(systemName: "xmark")
                                        .font(.system(size: 13, weight: .bold))
                                        .foregroundColor(.white)
                                        .frame(width: 26, height: 26)
                                }
                                Text(pageTitle.isEmpty ? "视频播放" : pageTitle)
                                    .font(.system(size: isFullscreen ? 14 : 11, weight: .medium))
                                    .foregroundColor(.white)
                                    .lineLimit(1)
                                Spacer()
                                if isFullscreen {
                                    Button {
                                        hasManualOrientationOverride = true
                                        isFullscreenLandscape.toggle()
                                        applyFullscreenOrientation(fullscreen: true, landscape: isFullscreenLandscape)
                                    } label: {
                                        Image(systemName: "rotate.right")
                                            .font(.system(size: 13, weight: .semibold))
                                            .foregroundColor(.white)
                                            .frame(width: 28, height: 28)
                                            .background(Color.white.opacity(0.2))
                                            .clipShape(Circle())
                                    }
                                }
                                // 画幅 (Aspect Ratio) button to the left of speed
                                Button {
                                    let all = VideoAspectMode.allCases
                                    let idx = ((all.firstIndex(of: aspectMode) ?? 0) + 1) % all.count
                                    aspectMode = all[idx]
                                } label: {
                                    Text(aspectMode.rawValue)
                                        .font(.system(size: 11, weight: .semibold))
                                        .lineLimit(1)
                                        .foregroundColor(aspectMode == .fit ? .white : .cyan)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 3)
                                        .background(Color.white.opacity(0.2))
                                        .clipShape(Capsule())
                                }
                                Button {
                                    let idx = ((speeds.firstIndex(of: playbackSpeed) ?? 0) + 1) % speeds.count
                                    playbackSpeed = speeds[idx]
                                    player?.rate = isPlaying ? playbackSpeed : 0
                                } label: {
                                    Text(playbackSpeed == 1.0 ? "1x" : "\(playbackSpeed)x")
                                        .font(.system(size: 11, weight: .semibold))
                                        .lineLimit(1)
                                        .foregroundColor(.white)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 3)
                                        .background(Color.white.opacity(0.2))
                                        .clipShape(Capsule())
                                }
                            }
                            .padding(.horizontal, isFullscreen ? 28 : 8)
                            .padding(.top, isFullscreen ? 14 : 6)
                            .padding(.bottom, 6)
                            .background(LinearGradient(colors: [.black.opacity(0.72), .clear], startPoint: .top, endPoint: .bottom))
                            Spacer()
                        }

                        // Center Play/Pause
                        Button {
                            guard let p = player else { return }
                            if isPlaying {
                                p.pause()
                                isPlaying = false
                            } else {
                                p.play()
                                p.rate = playbackSpeed
                                isPlaying = true
                            }
                        } label: {
                            Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                                .font(.system(size: isFullscreen ? 26 : 18))
                                .foregroundColor(.white)
                                .frame(width: isFullscreen ? 54 : 38, height: isFullscreen ? 54 : 38)
                                .background(Color.black.opacity(0.5))
                                .clipShape(Circle())
                        }

                        // Middle-Right Download + Danmaku ("弹") icons
                        HStack {
                            Spacer()
                            VStack(spacing: isFullscreen ? 12 : 6) {
                                Button {
                                    onDownload(videoUrl)
                                } label: {
                                    Image(systemName: "arrow.down.to.line")
                                        .font(.system(size: isFullscreen ? 16 : 11, weight: .semibold))
                                        .foregroundColor(.white)
                                        .frame(width: isFullscreen ? 40 : 24, height: isFullscreen ? 40 : 24)
                                        .background(Color.black.opacity(0.45))
                                        .clipShape(Circle())
                                }

                                Text("弹")
                                    .font(.system(size: isFullscreen ? 14 : 10, weight: .bold))
                                    .foregroundColor(.white)
                                    .frame(width: isFullscreen ? 40 : 24, height: isFullscreen ? 40 : 24)
                                    .background(danmakuEnabled ? Color.accentColor : Color.black.opacity(0.45))
                                    .clipShape(Circle())
                                    .contentShape(Circle())
                                    .onTapGesture {
                                        danmakuEnabled.toggle()
                                    }
                                    .onLongPressGesture(minimumDuration: 0.4) {
                                        showDanmakuSearchSheet = true
                                    }
                            }
                            .padding(.trailing, isFullscreen ? 28 : 6)
                        }

                        // Bottom bar with slim seekbar
                        VStack {
                            Spacer()
                            HStack(spacing: 8) {
                                Text("\(formatSec(currentSec))/\(formatSec(durationSec))")
                                    .font(.system(size: isFullscreen ? 12 : 10, design: .monospaced))
                                    .foregroundColor(.white)
                                Slider(
                                    value: Binding(
                                        get: { durationSec > 0 ? currentSec / durationSec : 0 },
                                        set: { ratio in
                                            isSeeking = true
                                            currentSec = ratio * durationSec
                                        }
                                    ),
                                    onEditingChanged: { editing in
                                        isSeeking = editing
                                        if !editing, durationSec > 0 {
                                            let target = CMTime(seconds: currentSec, preferredTimescale: 600)
                                            player?.seek(to: target)
                                        }
                                    }
                                )
                                .tint(.white)

                                Button {
                                    if !isFullscreen {
                                        hasManualOrientationOverride = false
                                        let shouldLandscape = !isPortraitVideo
                                        isFullscreenLandscape = shouldLandscape
                                        withAnimation(.spring()) { isFullscreen = true }
                                        applyFullscreenOrientation(fullscreen: true, landscape: shouldLandscape)
                                    } else {
                                        stopLongPressSeek()
                                        withAnimation(.spring()) { isFullscreen = false }
                                        applyFullscreenOrientation(fullscreen: false, landscape: false)
                                    }
                                } label: {
                                    Image(systemName: isFullscreen ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right")
                                        .font(.system(size: 14, weight: .semibold))
                                        .foregroundColor(.white)
                                }
                            }
                            .padding(.horizontal, isFullscreen ? 28 : 8)
                            .padding(.bottom, isFullscreen ? 14 : 6)
                            .padding(.top, 4)
                            .background(LinearGradient(colors: [.clear, .black.opacity(0.78)], startPoint: .top, endPoint: .bottom))
                        }
                    }
                    .frame(width: w, height: h)
                }
            }
            .frame(width: w, height: h)
            .clipShape(RoundedRectangle(cornerRadius: isFullscreen ? 0 : 14, style: .continuous))
            .shadow(radius: isFullscreen ? 0 : 10)
            .position(
                x: {
                    if isFullscreen { return geo.size.width / 2 }
                    let baseX: CGFloat
                    if let anchor = videoAnchor, anchor.inViewport, webViewFrame.width > 0 {
                        let rawX = webViewFrame.minX + min(max(anchor.centerXRatio, 0), 1) * webViewFrame.width
                        let minX = w / 2 + 8
                        let maxX = max(minX, geo.size.width - w / 2 - 8)
                        baseX = min(max(rawX, minX), maxX)
                    } else {
                        baseX = geo.size.width / 2
                    }
                    return baseX + offset.width
                }(),
                y: {
                    if isFullscreen { return geo.size.height / 2 }
                    let minY = h / 2 + 44
                    let maxY = max(minY, geo.size.height - h / 2 - 70)
                    let baseY: CGFloat
                    if let anchor = videoAnchor, anchor.inViewport, webViewFrame.height > 0 {
                        let rawY = webViewFrame.minY + min(max(anchor.centerYRatio, 0), 1) * webViewFrame.height
                        baseY = min(max(rawY, minY), maxY)
                    } else {
                        baseY = min(max(geo.size.height * 0.36, minY), maxY)
                    }
                    return baseY + offset.height
                }()
            )
            .gesture(
                isFullscreen ? nil :
                SimultaneousGesture(
                    DragGesture()
                        .onChanged { v in
                            offset = CGSize(width: dragStartOffset.width + v.translation.width,
                                            height: dragStartOffset.height + v.translation.height)
                        }
                        .onEnded { _ in dragStartOffset = offset },
                    MagnificationGesture()
                        .onChanged { m in scale = min(max(lastScale * m, 0.5), 1.4) }
                        .onEnded { _ in lastScale = scale }
                )
            )
        }
        .background((isFullscreen ? Color.black : Color.clear).ignoresSafeArea())
        .statusBarHidden(isFullscreen)
        .sheet(isPresented: $showDanmakuSearchSheet) {
            TvBoxDanmakuSearchSheet(
                initialKeyword: Self.extractCleanTitleAndEp(pageTitle).title,
                danmakuMgr: danmakuMgr
            ) { label, comments in
                danmakuLabel = label
                danmakuComments = comments
                danmakuEnabled = true
                showDanmakuSearchSheet = false
            }
        }
        .onAppear {
            startPlayer()
            autoLoadDanmaku()
        }
        .onDisappear {
            stopLongPressSeek()
            player?.pause()
            player = nil
            applyFullscreenOrientation(fullscreen: false, landscape: false)
        }
    }

    private func startLongPressSeek(side: Int) {
        guard isFullscreen, longPressSeekMode == 0, let p = player else { return }
        wasPlayingBeforeLongPress = isPlaying
        longPressSeekMode = side
        if side > 0 {
            p.play()
            p.rate = 3.0
            isPlaying = true
        } else {
            p.pause()
            rewindTimer?.invalidate()
            rewindTimer = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { _ in
                Task { @MainActor in
                    guard let p = self.player else { return }
                    let cur = p.currentTime().seconds.isFinite ? p.currentTime().seconds : self.currentSec
                    let target = max(0.0, cur - 0.3)
                    p.seek(to: CMTime(seconds: target, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
                    self.currentSec = target
                }
            }
        }
    }

    private func stopLongPressSeek() {
        guard longPressSeekMode != 0 else { return }
        rewindTimer?.invalidate()
        rewindTimer = nil
        longPressSeekMode = 0
        guard let p = player else { return }
        if wasPlayingBeforeLongPress {
            p.play()
            p.rate = playbackSpeed
            isPlaying = true
        } else {
            p.pause()
            isPlaying = false
        }
    }

    private func autoLoadDanmaku() {
        let parsed = Self.extractCleanTitleAndEp(pageTitle)
        guard !parsed.title.isEmpty else { return }
        Task {
            let (lbl, comments) = await danmakuMgr.autoFetchDanmaku(
                vodTitle: parsed.title,
                episodeName: parsed.epHint,
                episodeIndex: max(0, parsed.epNum - 1)
            )
            danmakuLabel = lbl
            danmakuComments = comments
        }
    }

    static func extractCleanTitleAndEp(_ raw: String) -> (title: String, epHint: String, epNum: Int) {
        var s = raw
            .replacingOccurrences(of: #"^(?:正在播放|正在观看|在线播放|立即播放)[：:\s]*"#, with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        var epNum = 1
        var epHint = ""
        if let m = s.range(of: #"(?:第\s*(\d+)\s*[集话期回章]|S\d{1,2}\s*E(\d{1,3})|(?:EP|E)\s*(\d{1,3})\b|(\d{1,3})\s*[集话])"#, options: [.regularExpression, .caseInsensitive]) {
            epHint = String(s[m]).trimmingCharacters(in: .whitespacesAndNewlines)
            if let numRange = epHint.range(of: #"\d+"#, options: .regularExpression), let n = Int(epHint[numRange]) {
                epNum = n
            }
            s.removeSubrange(m)
            s = s.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        let splitSentinel = s.replacingOccurrences(of: #"\s*(?: - |\||｜|—|_|/|-)\s*"#, with: "\n", options: .regularExpression)
        let parts = splitSentinel.components(separatedBy: "\n")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        let sitePattern = #"影视|影院|电影|视频|动漫|电视|首页|官网|在线|播放|网$|站$|TV$"#
        if parts.count >= 2,
           parts[0].range(of: sitePattern, options: [.regularExpression, .caseInsensitive]) != nil,
           parts[1].range(of: sitePattern, options: [.regularExpression, .caseInsensitive]) == nil {
            s = parts[1]
        } else if let first = parts.first {
            s = first
        }
        let cleaned = s
            .replacingOccurrences(of: "《", with: "")
            .replacingOccurrences(of: "》", with: "")
            .replacingOccurrences(of: #"[\[【(（][^\]】)）]*(?:HD|4K|1080P|720P|BD|高清|超清|蓝光|国语|粤语|中字|双语|完整版|未删减|线路\d*|\d{4})[^\]】)）]*[\]】)）]"#, with: "", options: [.regularExpression, .caseInsensitive])
            .replacingOccurrences(of: "在线观看|在线播放|免费观看|免费播放|高清完整版|完整版|高清版|超清|高清|蓝光|全集|未删减|国语|中字|BD|HD|4K|1080P|720P", with: "", options: [.regularExpression, .caseInsensitive])
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return (cleaned, epHint, epNum)
    }

    private func handleVideoTap(tapX: CGFloat, width: CGFloat) {
        let now = Date()
        let side = tapX < width / 2.0 ? -1 : 1
        if now.timeIntervalSince(lastTapTime) <= 0.32 && lastTapSide == side {
            singleTapWorkItem?.cancel()
            singleTapWorkItem = nil
            lastTapTime = now
            if let p = player {
                let cur = p.currentTime().seconds.isFinite ? p.currentTime().seconds : currentSec
                let maxDur = durationSec > 0 ? durationSec : (cur + 10.0)
                let target = min(max(0.0, cur + Double(side * 10)), maxDur)
                p.seek(to: CMTime(seconds: target, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
                currentSec = target
            }
            seekOverlayAccumSec = (seekOverlaySide == side) ? (seekOverlayAccumSec + 10) : 10
            seekOverlaySide = side
            seekOverlayDismissWork?.cancel()
            let dismissWork = DispatchWorkItem {
                withAnimation(.easeOut(duration: 0.18)) {
                    seekOverlaySide = 0
                    seekOverlayAccumSec = 0
                }
            }
            seekOverlayDismissWork = dismissWork
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.9, execute: dismissWork)
        } else {
            lastTapTime = now
            lastTapSide = side
            singleTapWorkItem?.cancel()
            let work = DispatchWorkItem {
                withAnimation(.easeInOut(duration: 0.18)) {
                    controlsVisible.toggle()
                }
            }
            singleTapWorkItem = work
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.26, execute: work)
        }
    }

    private func applyFullscreenOrientation(fullscreen: Bool, landscape: Bool) {
        if fullscreen {
            let target: UIInterfaceOrientationMask = landscape ? .landscapeRight : .portrait
            let lockMask: UIInterfaceOrientationMask = landscape ? .landscape : .portrait
            OrientationManager.shared.apply(mask: lockMask, preferred: target)
        } else {
            OrientationManager.shared.apply(mask: .allButUpsideDown, preferred: .portrait)
        }
    }

    private func startPlayer() {
        guard let url = URL(string: videoUrl) else { return }
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
        try? AVAudioSession.sharedInstance().setActive(true)
        let p = AVPlayer(url: url)
        player = p
        p.play()

        var info = [String: Any]()
        info[MPMediaItemPropertyTitle] = pageTitle.isEmpty ? "Jools 视频播放" : pageTitle
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info

        p.addPeriodicTimeObserver(forInterval: CMTime(seconds: 0.5, preferredTimescale: 600), queue: .main) { time in
            if !isSeeking {
                currentSec = time.seconds.isFinite ? time.seconds : 0
            }
            if let dur = p.currentItem?.duration.seconds, dur.isFinite && dur > 0 {
                durationSec = dur
            }
            if let pSize = p.currentItem?.presentationSize, pSize.width > 0, pSize.height > 0 {
                if videoSize != pSize {
                    videoSize = pSize
                    if isFullscreen && !hasManualOrientationOverride {
                        let shouldLandscape = pSize.height <= pSize.width
                        if isFullscreenLandscape != shouldLandscape {
                            isFullscreenLandscape = shouldLandscape
                            applyFullscreenOrientation(fullscreen: true, landscape: shouldLandscape)
                        }
                    }
                }
            }
        }
    }

    private func formatSec(_ s: Double) -> String {
        let total = max(0, Int(s))
        let m = total / 60
        let sec = total % 60
        return String(format: "%02d:%02d", m, sec)
    }
}
