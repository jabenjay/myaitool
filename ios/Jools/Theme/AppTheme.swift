import SwiftUI
import AVFoundation
import ImageIO

enum AppUIStyle: String, CaseIterable, Identifiable {
    case standard = "STANDARD"
    case liquidGlass = "LIQUID_GLASS"

    var id: String { rawValue }
    var label: String {
        switch self {
        case .standard: return "标准材质"
        case .liquidGlass: return "透明材质"
        }
    }
}

enum AppThemeMode: String, CaseIterable, Identifiable {
    case system = "SYSTEM"
    case light = "LIGHT"
    case dark = "DARK"

    var id: String { rawValue }
    var label: String {
        switch self {
        case .system: return "跟随系统"
        case .light: return "浅色"
        case .dark: return "深色"
        }
    }

    var colorScheme: ColorScheme? {
        switch self {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }
}

struct JoolsCardModifier: ViewModifier {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject private var prefs = AppPreferences.shared
    let uiStyle: AppUIStyle
    let cornerRadius: CGFloat

    func body(content: Content) -> some View {
        let isGlass = uiStyle == .liquidGlass
        let opacity = prefs.glassOpacity
        let glassTint: Color = colorScheme == .dark
            ? Color(red: 0.11, green: 0.11, blue: 0.14).opacity(opacity)
            : Color.white.opacity(opacity)
        let stdBg = Color(uiColor: .secondarySystemGroupedBackground)

        content
            .background(
                ZStack {
                    if isGlass {
                        RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                            .fill(.ultraThinMaterial)
                        RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                            .fill(glassTint)
                    } else {
                        RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                            .fill(stdBg)
                    }
                }
            )
            .overlay {
                if isGlass {
                    GeometryReader { geo in
                        let minY = geo.frame(in: .global).minY
                        let norm = max(0.0, min(1.0, (minY.truncatingRemainder(dividingBy: 800) + 800).truncatingRemainder(dividingBy: 800) / 800.0))
                        ZStack {
                            // 滑动透视折射光泽
                            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                                .fill(
                                    LinearGradient(
                                        colors: [
                                            .clear,
                                            Color.white.opacity(colorScheme == .dark ? 0.09 : 0.24),
                                            .clear
                                        ],
                                        startPoint: UnitPoint(x: norm - 0.3, y: 0),
                                        endPoint: UnitPoint(x: norm + 0.5, y: 1)
                                    )
                                )
                            // 顶部高光倒影
                            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                                .fill(
                                    LinearGradient(
                                        colors: [
                                            Color.white.opacity(colorScheme == .dark ? 0.14 : 0.34),
                                            .clear
                                        ],
                                        startPoint: .top,
                                        endPoint: .center
                                    )
                                )
                            // 动态高光描边
                            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                                .stroke(
                                    LinearGradient(
                                        colors: [
                                            colorScheme == .dark ? Color.white.opacity(0.32) : Color.white.opacity(0.95),
                                            colorScheme == .dark ? Color.white.opacity(0.06) : Color.black.opacity(0.06),
                                            colorScheme == .dark ? Color.white.opacity(0.18) : Color.white.opacity(0.55)
                                        ],
                                        startPoint: UnitPoint(x: 0, y: norm * 0.4),
                                        endPoint: UnitPoint(x: 1, y: 1 - norm * 0.3)
                                    ),
                                    lineWidth: 0.9
                                )
                        }
                    }
                    .allowsHitTesting(false)
                } else {
                    RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                        .stroke(
                            LinearGradient(
                                colors: [
                                    colorScheme == .dark ? Color.white.opacity(0.08) : Color.white.opacity(0.9),
                                    colorScheme == .dark ? Color.white.opacity(0.04) : Color.black.opacity(0.06)
                                ],
                                startPoint: .topLeading,
                                endPoint: .bottomTrailing
                            ),
                            lineWidth: 0.75
                        )
                        .allowsHitTesting(false)
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .shadow(
                color: Color.black.opacity(colorScheme == .dark ? 0.25 : 0.05),
                radius: isGlass ? 10 : 6,
                x: 0,
                y: 3
            )
    }
}

struct JoolsScaleButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.96 : 1.0)
            .opacity(configuration.isPressed ? 0.92 : 1.0)
            .animation(.spring(response: 0.28, dampingFraction: 0.52), value: configuration.isPressed)
    }
}

extension View {
    func joolsCard(uiStyle: AppUIStyle, cornerRadius: CGFloat = 20) -> some View {
        modifier(JoolsCardModifier(uiStyle: uiStyle, cornerRadius: cornerRadius))
    }
}


struct JoolsPageBackgroundModifier: ViewModifier {
    @ObservedObject var prefs: AppPreferences
    @Environment(\.colorScheme) private var colorScheme

    func body(content: Content) -> some View {
        content
            .background {
                if let path = prefs.backgroundImagePath,
                   let uiImage = UIImage(contentsOfFile: path) {
                    GeometryReader { geo in
                        ZStack {
                            Image(uiImage: uiImage)
                                .resizable()
                                .scaledToFill()
                                .frame(width: geo.size.width, height: geo.size.height)
                                .clipped()
                                .blur(radius: prefs.backgroundBlurRadius)
                            Color(uiColor: .systemBackground)
                                .opacity(colorScheme == .dark ? 0.35 : 0.22)
                        }
                        .id(prefs.backgroundVersion)
                    }
                    .ignoresSafeArea()
                } else {
                    Color(uiColor: .systemGroupedBackground)
                        .ignoresSafeArea()
                }
            }
    }
}

extension View {
    func joolsPageBackground(_ prefs: AppPreferences) -> some View {
        modifier(JoolsPageBackgroundModifier(prefs: prefs))
    }
}


private final class FilePreviewImageCache {
    static let shared: NSCache<NSString, UIImage> = {
        let c = NSCache<NSString, UIImage>()
        c.countLimit = 128
        return c
    }()
}

struct FilePreviewThumbnail: View {
    let fileName: String
    var localURL: URL? = nil
    var size: CGFloat = 38
    var cornerRadius: CGFloat = 9
    var showPlayBadge: Bool = true
    var isFailed: Bool = false
    var isDeleted: Bool = false

    @State private var thumbImage: UIImage? = nil

    private static let videoExts: Set<String> = ["mp4", "mkv", "mov", "avi", "ts", "webm", "m4v", "flv", "3gp", "m3u8"]
    private static let imageExts: Set<String> = ["jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif"]
    private static let audioExts: Set<String> = ["mp3", "aac", "flac", "wav", "m4a", "ogg", "opus", "wma"]
    private static let textExts: Set<String> = ["txt", "md", "log", "json", "xml", "csv", "ini", "yaml", "yml", "conf", "sh", "py", "kt", "swift", "js", "html", "css"]
    private static let archiveExts: Set<String> = ["zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz"]
    private static let bookExts: Set<String> = ["epub", "mobi", "azw3"]

    private var ext: String {
        (fileName as NSString).pathExtension.lowercased()
    }

    private var isVideo: Bool { Self.videoExts.contains(ext) }
    private var isImage: Bool { Self.imageExts.contains(ext) }

    private var iconStyle: (name: String, tint: Color, bg: Color) {
        if isFailed {
            return ("exclamationmark.triangle.fill", .red, Color.red.opacity(0.14))
        }
        if isDeleted {
            return ("doc.fill", .secondary.opacity(0.6), Color.secondary.opacity(0.12))
        }
        if Self.videoExts.contains(ext) {
            return ("film", .blue, Color.blue.opacity(0.14))
        }
        if Self.audioExts.contains(ext) {
            return ("music.note", .purple, Color.purple.opacity(0.14))
        }
        if Self.imageExts.contains(ext) {
            return ("photo.fill", .teal, Color.teal.opacity(0.14))
        }
        if ext == "apk" {
            return ("app.badge.fill", .green, Color.green.opacity(0.14))
        }
        if ext == "ipa" {
            return ("shippingbox.fill", .accentColor, Color.accentColor.opacity(0.14))
        }
        if ext == "pdf" {
            return ("doc.richtext.fill", .red, Color.red.opacity(0.14))
        }
        if Self.textExts.contains(ext) {
            return ("doc.text.fill", .indigo, Color.indigo.opacity(0.14))
        }
        if Self.archiveExts.contains(ext) {
            return ("doc.zipper", .orange, Color.orange.opacity(0.15))
        }
        if Self.bookExts.contains(ext) {
            return ("book.fill", .purple, Color.purple.opacity(0.14))
        }
        return ("doc.fill", .accentColor, Color.accentColor.opacity(0.12))
    }

    var body: some View {
        let style = iconStyle
        let taskKey = "\(ext)|\(localURL?.path ?? "")|\(isDeleted)|\(isFailed)"
        ZStack {
            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                .fill(style.bg)
            if let img = thumbImage {
                Image(uiImage: img)
                    .resizable()
                    .scaledToFill()
                    .frame(width: size, height: size)
                    .clipped()
                if isVideo && showPlayBadge {
                    ZStack {
                        Circle()
                            .fill(Color.black.opacity(0.5))
                            .frame(width: 18, height: 18)
                        Image(systemName: "play.fill")
                            .font(.system(size: 8.5, weight: .bold))
                            .foregroundColor(.white)
                            .offset(x: 0.5)
                    }
                }
            } else {
                Image(systemName: style.name)
                    .font(.system(size: size * 0.45, weight: .medium))
                    .foregroundColor(style.tint)
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        .task(id: taskKey) {
            guard !isDeleted, !isFailed, let url = localURL, (isVideo || isImage) else {
                thumbImage = nil
                return
            }
            let cacheKey = "\(ext)|\(url.path)" as NSString
            if let cached = FilePreviewImageCache.shared.object(forKey: cacheKey) {
                thumbImage = cached
                return
            }
            let extracted: UIImage? = await Task.detached(priority: .utility) {
                if Self.imageExts.contains(ext) {
                    guard let src = CGImageSourceCreateWithURL(url as CFURL, nil) else { return nil }
                    let opts: [CFString: Any] = [
                        kCGImageSourceThumbnailMaxPixelSize: 144,
                        kCGImageSourceCreateThumbnailFromImageAlways: true,
                        kCGImageSourceCreateThumbnailWithTransform: true
                    ]
                    if let cg = CGImageSourceCreateThumbnailAtIndex(src, 0, opts as CFDictionary) {
                        return UIImage(cgImage: cg)
                    }
                    return nil
                }
                if Self.videoExts.contains(ext) {
                    let asset = AVURLAsset(url: url)
                    let gen = AVAssetImageGenerator(asset: asset)
                    gen.appliesPreferredTrackTransform = true
                    gen.maximumSize = CGSize(width: 144, height: 144)
                    gen.requestedTimeToleranceBefore = .zero
                    gen.requestedTimeToleranceAfter = CMTime(seconds: 2, preferredTimescale: 600)
                    let t1 = CMTime(seconds: 1, preferredTimescale: 600)
                    if let cg = try? gen.copyCGImage(at: t1, actualTime: nil) {
                        return UIImage(cgImage: cg)
                    }
                    if let cg0 = try? gen.copyCGImage(at: .zero, actualTime: nil) {
                        return UIImage(cgImage: cg0)
                    }
                    return nil
                }
                return nil
            }.value
            if let extracted {
                FilePreviewImageCache.shared.setObject(extracted, forKey: cacheKey)
                thumbImage = extracted
            }
        }
    }
}
