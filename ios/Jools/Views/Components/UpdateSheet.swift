import SwiftUI
import UIKit

struct UpdateSheet: View {
    let current: String
    let latest: String
    let name: String
    let notes: String
    let downloadUrl: String
    var onOpenInBrowser: ((String) -> Void)? = nil
    var onStartDownloader: ((String) -> Void)? = nil
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            Color.black.opacity(0.38)
                .ignoresSafeArea()
                .onTapGesture { dismiss() }

            VStack(alignment: .leading, spacing: 12) {
                HStack(alignment: .top, spacing: 8) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 11, style: .continuous)
                            .fill(Color.accentColor.opacity(0.14))
                            .frame(width: 36, height: 36)
                        Image(systemName: "arrow.down.circle.fill")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundColor(.accentColor)
                    }

                    VStack(alignment: .leading, spacing: 3) {
                        Text("发现新版本")
                            .font(.system(size: 15.5, weight: .bold))
                            .lineLimit(1)
                        Text("v\(current) → \(latest)")
                            .font(.system(size: 11.5, weight: .medium))
                            .foregroundColor(.accentColor)
                            .lineLimit(1)
                    }
                    .layoutPriority(0)

                    Spacer(minLength: 4)

                    Button {
                        AppUpdateChecker.ignoreVersion(latest)
                        dismiss()
                    } label: {
                        Text("此版本更新不再提示")
                            .font(.system(size: 10.5, weight: .medium))
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 5)
                            .background(Color(uiColor: .tertiarySystemFill))
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }

                if !name.isEmpty && name != latest {
                    Text(name)
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(.primary)
                        .lineLimit(2)
                }

                Divider()

                ScrollView(.vertical, showsIndicators: true) {
                    Text(notes.isEmpty ? "暂无更新说明" : notes)
                        .font(.system(size: 13))
                        .lineSpacing(3)
                        .foregroundColor(.secondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                .frame(maxHeight: 190)
                .fixedSize(horizontal: false, vertical: true)

                HStack(spacing: 10) {
                    Button {
                        dismiss()
                    } label: {
                        Text("稍后")
                            .font(.system(size: 14, weight: .medium))
                            .lineLimit(1)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(Color(uiColor: .tertiarySystemFill))
                            .foregroundColor(.primary)
                            .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                    }
                    .buttonStyle(.plain)

                    Button {
                        let target = GitHubMirrorHelper.buildCandidateURLs(downloadUrl).first ?? downloadUrl
                        UniversalDownloaderEngine.shared.startOrEnqueueLink(rawInput: target, threads: 8)
                        dismiss()
                        if let onStartDownloader {
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                                onStartDownloader(target)
                            }
                        } else if let onOpenInBrowser {
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                                onOpenInBrowser(target)
                            }
                        } else if let u = URL(string: target) {
                            UIApplication.shared.open(u)
                        }
                    } label: {
                        Text("前往更新")
                            .font(.system(size: 14, weight: .semibold))
                            .lineLimit(1)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(Color.accentColor)
                            .foregroundColor(.white)
                            .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.top, 2)
            }
            .padding(18)
            .frame(maxWidth: 344)
            .background(Color(uiColor: .secondarySystemGroupedBackground))
            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .stroke(Color.primary.opacity(0.08), lineWidth: 0.8)
            )
            .shadow(color: .black.opacity(0.22), radius: 20, y: 8)
            .padding(.horizontal, 28)
        }
        .modifier(ClearPresentationBackgroundCompat())
    }
}

private struct ClearPresentationBackgroundCompat: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 16.4, *) {
            content.presentationBackground(.clear)
        } else {
            content
        }
    }
}
