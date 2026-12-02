import SwiftUI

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
