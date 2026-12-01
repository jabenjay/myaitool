import SwiftUI
import UIKit
import UniformTypeIdentifiers

private struct HomeTileFramePrefKey: PreferenceKey {
    static var defaultValue: [String: CGRect] = [:]
    static func reduce(value: inout [String: CGRect], nextValue: () -> [String: CGRect]) {
        value.merge(nextValue(), uniquingKeysWith: { _, new in new })
    }
}

private struct FolderGridFramePrefKey: PreferenceKey {
    static var defaultValue: CGRect = .zero
    static func reduce(value: inout CGRect, nextValue: () -> CGRect) {
        let next = nextValue()
        if next != .zero { value = next }
    }
}

private let builtinSfSymbols: [(id: String, sf: String)] = [
    ("star", "star.fill"),
    ("favorite", "heart.fill"),
    ("rocket", "paperplane.fill"),
    ("bolt", "bolt.fill"),
    ("sparkles", "sparkles"),
    ("bookmark", "bookmark.fill"),
    ("build", "wrench.and.screwdriver.fill"),
    ("code", "chevron.left.forwardslash.chevron.right"),
    ("terminal", "terminal.fill"),
    ("cloud", "cloud.fill"),
    ("explore", "safari.fill"),
    ("home", "house.fill"),
    ("key", "key.fill"),
    ("lock", "lock.fill"),
    ("security", "shield.fill"),
    ("wifi", "wifi"),
    ("language", "globe"),
    ("link", "link"),
    ("search", "magnifyingglass"),
    ("camera", "camera.fill"),
    ("music", "music.note"),
    ("video", "video.fill"),
    ("mic", "mic.fill"),
    ("palette", "paintpalette.fill"),
    ("games", "gamecontroller.fill"),
    ("extension", "puzzlepiece.fill"),
    ("memory", "cpu.fill"),
    ("devices", "laptopcomputer.and.iphone"),
    ("calc", "plus.forwardslash.minus"),
    ("alarm", "alarm.fill"),
    ("bell", "bell.fill"),
    ("email", "envelope.fill"),
    ("location", "location.fill"),
    ("flight", "airplane"),
    ("work", "briefcase.fill"),
    ("bag", "bag.fill"),
    ("tag", "tag.fill"),
    ("attach", "paperclip"),
    ("edit", "pencil"),
    ("sun", "sun.max.fill"),
    ("moon", "moon.fill"),
    ("user", "person.circle.fill"),
    ("settings", "gearshape.fill"),
    ("folder", "folder.fill")
]

struct ToolboxHomeView: View {
    @ObservedObject var prefs: AppPreferences
    let onOpenTool: (JoolsToolId) -> Void
    let onOpenScanner: () -> Void

    @State private var isEditMode: Bool = false

    @State private var tileFrames: [String: CGRect] = [:]
    @State private var draggedItemId: String? = nil
    @State private var dragStartCenter: CGPoint? = nil
    @State private var dragTranslation: CGSize = .zero
    @State private var mergeTargetId: String? = nil
    @State private var mergeReadyTargetId: String? = nil
    @State private var mergeBlinkStep: Int = 0
    @State private var lastSwapTime: Date = .distantPast
    @State private var edgeHoverTargetId: String? = nil
    @State private var edgeHoverStartTime: Date = .distantPast
    @State private var gapHoverTargetId: String? = nil
    @State private var gapHoverStartTime: Date = .distantPast

    @State private var openedFolderId: String? = nil
    @State private var folderDraggedToolId: String? = nil
    @State private var folderDragOffset: CGSize = .zero
    @State private var folderEntryLongPressToolId: String? = nil
    @State private var folderGridFrame: CGRect = .zero
    @State private var isRenamingFolderTitle: Bool = false
    @State private var folderTitleDraft: String = ""
    @FocusState private var isFolderTitleFocused: Bool

    @State private var showStashedSheet: Bool = false

    @State private var editingItemKey: String? = nil
    @State private var editNameDraft: String = ""
    @State private var editIconType: String = "default"
    @State private var editIconValue: String = ""
    @State private var showIconImageImporter: Bool = false

    var body: some View {
        let colsCount = max(1, min(4, prefs.homeColumns))
        let columns = Array(
            repeating: GridItem(.flexible(), spacing: colsCount >= 3 ? 10 : 12),
            count: colsCount
        )

        ZStack(alignment: .bottom) {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    // 顶部栏
                    HStack(alignment: .center, spacing: 10) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Jools")
                                .font(.system(size: 32, weight: .bold, design: .rounded))
                            Text(isEditMode ? "拖动重排或叠放合并文件夹，点击可改名换图标" : "轻量、纯粹的个人工具箱")
                                .font(.system(size: 12.5))
                                .foregroundColor(isEditMode ? .accentColor : .secondary)
                                .lineLimit(1)
                        }

                        Spacer()

                        if isEditMode {
                            Button {
                                withAnimation(.spring(response: 0.3, dampingFraction: 0.78)) {
                                    isEditMode = false
                                    draggedItemId = nil
                                    dragStartCenter = nil
                                    dragTranslation = .zero
                                    mergeTargetId = nil
                                    mergeReadyTargetId = nil
                                }
                                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            } label: {
                                HStack(spacing: 4) {
                                    Image(systemName: "checkmark")
                                        .font(.system(size: 12.5, weight: .semibold))
                                    Text("完成")
                                        .font(.system(size: 13, weight: .semibold))
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 7)
                                .background(Color.accentColor)
                                .foregroundColor(.white)
                                .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        } else {
                            Button {
                                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                onOpenScanner()
                            } label: {
                                Image(systemName: "qrcode.viewfinder")
                                    .font(.system(size: 17, weight: .semibold))
                                    .frame(width: 36, height: 36)
                                    .background(Color.primary.opacity(0.07))
                                    .foregroundColor(.primary)
                                    .clipShape(Circle())
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("扫一扫")
                        }
                    }
                    .padding(.horizontal, 4)
                    .padding(.top, 6)

                    ZStack(alignment: .topLeading) {
                        LazyVGrid(columns: columns, spacing: colsCount >= 3 ? 10 : 12) {
                            ForEach(Array(prefs.homeItems.enumerated()), id: \.element.id) { idx, item in
                                homeTileView(item: item, index: idx, colsCount: colsCount)
                            }
                        }

                        if let did = draggedItemId,
                           let dItem = prefs.homeItems.first(where: { $0.id == did }),
                           let startCenter = dragStartCenter,
                           let startFrame = tileFrames[did] {
                            let custom = prefs.toolCustomizations[dItem.id]
                            let tool = dItem.isFolder ? nil : JoolsToolId(rawValue: dItem.toolId)
                            let title = dItem.isFolder
                                ? ((custom?.customName.isEmpty == false) ? custom!.customName : dItem.folderName)
                                : ((custom?.customName.isEmpty == false) ? custom!.customName : (tool?.title ?? dItem.toolId))
                            let subtitle = dItem.isFolder ? "\(dItem.toolIds.count) 个工具" : (tool?.subtitle ?? "")
                            let corner: CGFloat = colsCount >= 3 ? 20 : 24

                            tileCardBody(
                                item: dItem,
                                title: title,
                                subtitle: subtitle,
                                custom: custom,
                                colsCount: colsCount,
                                corner: corner,
                                isMergeTarget: false
                            )
                            .frame(width: startFrame.width, height: startFrame.height)
                            .scaleEffect(1.06)
                            .shadow(color: .black.opacity(0.22), radius: 12, x: 0, y: 6)
                            .position(
                                x: startCenter.x + dragTranslation.width,
                                y: startCenter.y + dragTranslation.height
                            )
                            .allowsHitTesting(false)
                            .zIndex(100)
                        }
                    }
                    .coordinateSpace(name: "HomeGridSpace")
                    .onPreferenceChange(HomeTileFramePrefKey.self) { frames in
                        let validIds = Set(prefs.homeItems.map { $0.id })
                        tileFrames = frames.filter { validIds.contains($0.key) }
                    }
                    .simultaneousGesture(
                        isEditMode
                        ? LongPressGesture(minimumDuration: 0.18, maximumDistance: 10)
                            .sequenced(before: DragGesture(minimumDistance: 0, coordinateSpace: .named("HomeGridSpace")))
                            .onChanged { value in
                                switch value {
                                case .second(true, let drag):
                                    if let drag = drag {
                                        if draggedItemId == nil {
                                            if let hit = tileFrames.first(where: { $0.value.contains(drag.startLocation) }) {
                                                draggedItemId = hit.key
                                                dragStartCenter = CGPoint(x: hit.value.midX, y: hit.value.midY)
                                                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                            }
                                        }
                                        if let did = draggedItemId {
                                            handleHomeDragChanged(itemId: did, translation: drag.translation)
                                        }
                                    }
                                default:
                                    break
                                }
                            }
                            .onEnded { _ in
                                if let did = draggedItemId {
                                    handleHomeDragEnded(itemId: did)
                                } else {
                                    dragStartCenter = nil
                                    dragTranslation = .zero
                                }
                            }
                        : nil
                    )

                    if !isEditMode {
                        Text("提示：长按任意工具图标进入编辑（晃动后松手可拖动或合并）")
                            .font(.system(size: 11.5))
                            .foregroundColor(.secondary.opacity(0.75))
                            .frame(maxWidth: .infinity, alignment: .center)
                            .padding(.top, 4)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 12)
                .padding(.bottom, (prefs.stashedTools.isEmpty && !isEditMode) ? 20 : 80)
            }
            .scrollDisabled(draggedItemId != nil)

            // 主页最下方正中央：已收纳工具药丸图标
            if !prefs.stashedTools.isEmpty || isEditMode {
                Button {
                    showStashedSheet = true
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "archivebox.fill")
                            .font(.system(size: 13.5))
                        Text("已收纳工具 (\(prefs.stashedTools.count))")
                            .font(.system(size: 13, weight: .semibold))
                            .lineLimit(1)
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 9)
                    .background(.ultraThinMaterial)
                    .background(Color.accentColor.opacity(0.14))
                    .foregroundColor(.primary)
                    .clipShape(Capsule())
                    .shadow(color: .black.opacity(0.14), radius: 8, x: 0, y: 4)
                }
                .buttonStyle(.plain)
                .padding(.bottom, 12)
            }
        }
        .joolsPageBackground(prefs)
        .task(id: mergeTargetId) {
            guard let target = mergeTargetId else {
                mergeBlinkStep = 0
                mergeReadyTargetId = nil
                return
            }
            mergeReadyTargetId = nil
            mergeBlinkStep = 1
            try? await Task.sleep(nanoseconds: 95_000_000)
            guard !Task.isCancelled, mergeTargetId == target else { return }
            mergeBlinkStep = 2
            try? await Task.sleep(nanoseconds: 95_000_000)
            guard !Task.isCancelled, mergeTargetId == target else { return }
            mergeBlinkStep = 3
            try? await Task.sleep(nanoseconds: 95_000_000)
            guard !Task.isCancelled, mergeTargetId == target else { return }
            mergeBlinkStep = 4
            try? await Task.sleep(nanoseconds: 95_000_000)
            guard !Task.isCancelled, mergeTargetId == target else { return }
            mergeBlinkStep = 5
            mergeReadyTargetId = target
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        }

        .sheet(isPresented: Binding(
            get: { openedFolderId != nil },
            set: { if !$0 { openedFolderId = nil } }
        )) {
            if let fid = openedFolderId,
               let folder = prefs.homeItems.first(where: { $0.id == fid && $0.isFolder }) {
                folderDetailSheet(folder)
            }
        }
        .sheet(isPresented: $showStashedSheet) {
            stashedToolsSheet
        }
        .sheet(isPresented: Binding(
            get: { openedFolderId == nil && editingItemKey != nil },
            set: { if !$0 { editingItemKey = nil } }
        )) {
            customizeItemSheet
        }
    }

    @ViewBuilder
    private func homeTileView(item: HomeGridItem, index: Int, colsCount: Int) -> some View {
        let corner: CGFloat = colsCount >= 3 ? 20 : 24
        let isDragging = draggedItemId == item.id
        let isBlinkingDim = mergeTargetId == item.id && (mergeBlinkStep == 1 || mergeBlinkStep == 3)
        let isMergeTarget = mergeReadyTargetId == item.id
        let draggedItemObj = draggedItemId.flatMap { did in prefs.homeItems.first(where: { $0.id == did }) }
        let previewItem: HomeGridItem = {
            guard isMergeTarget, let dObj = draggedItemObj else { return item }
            let existingIds = item.isFolder ? item.toolIds : [item.toolId]
            let addIds = dObj.isFolder ? dObj.toolIds : [dObj.toolId]
            var merged: [String] = []
            for t in existingIds + addIds where !merged.contains(t) { merged.append(t) }
            return HomeGridItem(
                id: item.id,
                isFolder: true,
                folderName: item.isFolder ? item.folderName : "文件夹",
                toolIds: merged
            )
        }()
        let sign: Double = (index % 2 == 0) ? 1.0 : -1.0
        let custom = prefs.toolCustomizations[item.id]
        let tool = item.isFolder ? nil : JoolsToolId(rawValue: item.toolId)
        let title = item.isFolder
            ? ((custom?.customName.isEmpty == false) ? custom!.customName : item.folderName)
            : ((custom?.customName.isEmpty == false) ? custom!.customName : (tool?.title ?? item.toolId))
        let subtitle = item.isFolder ? "\(item.toolIds.count) 个工具" : (tool?.subtitle ?? "")

        ZStack(alignment: .topTrailing) {
            tileCardBody(
                item: previewItem,
                title: title,
                subtitle: subtitle,
                custom: custom,
                colsCount: colsCount,
                corner: corner,
                isMergeTarget: isMergeTarget
            )
            .contentShape(Rectangle())
            .onTapGesture {
                if isEditMode {
                    if item.isFolder {
                        openedFolderId = item.id
                    } else {
                        openCustomize(key: item.id, defaultTitle: title)
                    }
                } else {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    if item.isFolder {
                        openedFolderId = item.id
                    } else if let tid = tool {
                        onOpenTool(tid)
                    }
                }
            }
            .simultaneousGesture(
                LongPressGesture(minimumDuration: 0.45, maximumDistance: 8)
                    .onEnded { _ in
                        if !isEditMode {
                            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                            withAnimation(.spring(response: 0.3, dampingFraction: 0.78)) {
                                isEditMode = true
                            }
                        }
                    }
            )

            if isEditMode && !isDragging {
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    withAnimation(.spring(response: 0.3, dampingFraction: 0.78)) {
                        prefs.stashHomeItem(itemId: item.id)
                    }
                } label: {
                    Text("收纳")
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(Color.accentColor)
                        .clipShape(Capsule())
                        .shadow(radius: 2)
                }
                .buttonStyle(.plain)
                .offset(x: 4, y: -4)
            }
        }
        .background(
            GeometryReader { geo in
                Color.clear.preference(
                    key: HomeTileFramePrefKey.self,
                    value: [item.id: geo.frame(in: .named("HomeGridSpace"))]
                )
            }
        )
        .opacity(isDragging ? 0.0 : (isBlinkingDim ? 0.25 : 1.0))
        .scaleEffect(isMergeTarget ? 1.08 : 1.0)
        .animation(.easeInOut(duration: 0.085), value: isBlinkingDim)
        .animation(.spring(response: 0.26, dampingFraction: 0.76), value: isMergeTarget)
        .modifier(HomeJiggleModifier(active: isEditMode && !isDragging, sign: sign))
    }

    private func handleHomeDragChanged(itemId: String, translation: CGSize) {
        dragTranslation = translation
        guard let startCenter = dragStartCenter ?? tileFrames[itemId].map({ CGPoint(x: $0.midX, y: $0.midY) }),
              let myFrame = tileFrames[itemId] else { return }
        let center = CGPoint(
            x: startCenter.x + translation.width,
            y: startCenter.y + translation.height
        )
        let now = Date()
        if let (tId, tFrame) = tileFrames.first(where: { $0.key != itemId && $0.value.contains(center) }) {
            gapHoverTargetId = nil
            let inMergeCenter = abs(center.x - tFrame.midX) <= tFrame.width * 0.38 &&
                                abs(center.y - tFrame.midY) <= tFrame.height * 0.38
            if inMergeCenter {
                if mergeTargetId != tId {
                    mergeTargetId = tId
                    UISelectionFeedbackGenerator().selectionChanged()
                }
                edgeHoverTargetId = nil
            } else {
                mergeTargetId = nil
                if edgeHoverTargetId != tId {
                    edgeHoverTargetId = tId
                    edgeHoverStartTime = now
                } else if now.timeIntervalSince(edgeHoverStartTime) >= 0.22,
                          now.timeIntervalSince(lastSwapTime) > 0.20,
                          let fromIdx = prefs.homeItems.firstIndex(where: { $0.id == itemId }),
                          let toIdx = prefs.homeItems.firstIndex(where: { $0.id == tId }) {
                    lastSwapTime = now
                    edgeHoverTargetId = nil
                    withAnimation(.spring(response: 0.28, dampingFraction: 0.78)) {
                        prefs.moveHomeItem(from: fromIdx, to: toIdx)
                    }
                    UISelectionFeedbackGenerator().selectionChanged()
                }
            }
        } else {
            mergeTargetId = nil
            edgeHoverTargetId = nil
            if now.timeIntervalSince(lastSwapTime) > 0.20,
               let nearest = tileFrames.filter({ $0.key != itemId }).min(by: {
                   hypot(center.x - $0.value.midX, center.y - $0.value.midY) <
                   hypot(center.x - $1.value.midX, center.y - $1.value.midY)
               }) {
                let distNearest = hypot(center.x - nearest.value.midX, center.y - nearest.value.midY)
                let distSelf = hypot(center.x - myFrame.midX, center.y - myFrame.midY)
                if distNearest < distSelf {
                    if gapHoverTargetId != nearest.key {
                        gapHoverTargetId = nearest.key
                        gapHoverStartTime = now
                    } else if now.timeIntervalSince(gapHoverStartTime) >= 0.18,
                              let fromIdx = prefs.homeItems.firstIndex(where: { $0.id == itemId }),
                              let toIdx = prefs.homeItems.firstIndex(where: { $0.id == nearest.key }) {
                        lastSwapTime = now
                        gapHoverTargetId = nil
                        withAnimation(.spring(response: 0.28, dampingFraction: 0.78)) {
                            prefs.moveHomeItem(from: fromIdx, to: toIdx)
                        }
                        UISelectionFeedbackGenerator().selectionChanged()
                    }
                } else {
                    gapHoverTargetId = nil
                }
            } else {
                gapHoverTargetId = nil
            }
        }
    }

    private func handleHomeDragEnded(itemId: String) {
        if let targetM = mergeReadyTargetId,
           let fromIdx = prefs.homeItems.firstIndex(where: { $0.id == itemId }),
           let toIdx = prefs.homeItems.firstIndex(where: { $0.id == targetM }) {
            withAnimation(.spring(response: 0.3, dampingFraction: 0.78)) {
                prefs.mergeHomeItems(draggedIndex: fromIdx, targetIndex: toIdx)
            }
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        }
        draggedItemId = nil
        dragStartCenter = nil
        mergeTargetId = nil
        mergeReadyTargetId = nil
        edgeHoverTargetId = nil
        gapHoverTargetId = nil
        dragTranslation = .zero
    }

    @ViewBuilder
    private func tileCardBody(
        item: HomeGridItem,
        title: String,
        subtitle: String,
        custom: ToolCustomization?,
        colsCount: Int,
        corner: CGFloat,
        isMergeTarget: Bool
    ) -> some View {
        Group {
            if colsCount == 1 {
                HStack(spacing: 14) {
                    homeIconView(item: item, custom: custom, size: 50, iconSize: 22, radius: 14)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(title)
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundColor(.primary)
                            .lineLimit(1)
                        Text(subtitle)
                            .font(.system(size: 12.5))
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    Image(systemName: "chevron.right")
                        .font(.system(size: 13.5, weight: .semibold))
                        .foregroundColor(.secondary)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 14)
                .frame(maxWidth: .infinity)
                .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: corner)
            } else {
                VStack(spacing: colsCount == 4 ? 7 : 10) {
                    homeIconView(
                        item: item,
                        custom: custom,
                        size: colsCount == 4 ? 42 : 48,
                        iconSize: colsCount == 4 ? 19 : 21,
                        radius: colsCount == 4 ? 12 : 14
                    )
                    VStack(spacing: 3) {
                        Text(title)
                            .font(.system(size: colsCount == 4 ? 12 : 14, weight: .semibold))
                            .foregroundColor(.primary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.78)
                        if colsCount == 2 {
                            Text(subtitle)
                                .font(.system(size: 11))
                                .foregroundColor(.secondary)
                                .multilineTextAlignment(.center)
                                .lineLimit(2)
                        }
                    }
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, colsCount == 4 ? 14 : 16)
                .padding(.horizontal, colsCount == 4 ? 6 : 10)
                .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: corner)
            }
        }
        .overlay(
            RoundedRectangle(cornerRadius: corner, style: .continuous)
                .stroke(isMergeTarget ? Color.accentColor : Color.clear, lineWidth: 2.5)
        )
    }

    @ViewBuilder
    private func homeIconView(
        item: HomeGridItem,
        custom: ToolCustomization?,
        size: CGFloat,
        iconSize: CGFloat,
        radius: CGFloat
    ) -> some View {
        let iconType = custom?.iconType ?? "default"
        let iconValue = custom?.iconValue ?? ""
        let baseTool = JoolsToolId(rawValue: item.toolId)

        ZStack {
            RoundedRectangle(cornerRadius: radius, style: .continuous)
                .fill(
                    LinearGradient(
                        colors: baseTool?.gradientColors ?? [Color.accentColor, Color.accentColor.opacity(0.75)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
                .frame(width: size, height: size)
                .shadow(color: (baseTool?.accentColor ?? .accentColor).opacity(0.25), radius: 4, x: 0, y: 2)

            if iconType == "image", !iconValue.isEmpty, let uiImg = UIImage(contentsOfFile: iconValue) {
                Image(uiImage: uiImg)
                    .resizable()
                    .scaledToFill()
                    .frame(width: size, height: size)
                    .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
            } else if iconType == "emoji", !iconValue.isEmpty {
                let scaleFactor: CGFloat = iconValue.count <= 2 ? 0.50 : (iconValue.count <= 4 ? 0.34 : 0.26)
                Text(iconValue)
                    .font(.system(size: size * scaleFactor, weight: .bold))
                    .foregroundColor(.white)
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
                    .padding(.horizontal, 2)
            } else if iconType == "symbol", !iconValue.isEmpty {
                let sf = builtinSfSymbols.first(where: { $0.id == iconValue })?.sf ?? "star.fill"
                Image(systemName: sf)
                    .font(.system(size: iconSize, weight: .semibold))
                    .foregroundColor(.white)
            } else if item.isFolder {
                let previewTools = item.toolIds.prefix(4).compactMap { JoolsToolId(rawValue: $0) }
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 2), GridItem(.flexible(), spacing: 2)], spacing: 2) {
                    ForEach(previewTools, id: \.rawValue) { t in
                        Image(systemName: t.systemIcon)
                            .font(.system(size: size * 0.24, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: size * 0.34, height: size * 0.34)
                    }
                }
                .padding(size * 0.14)
                .frame(width: size, height: size)
            } else {
                Image(systemName: baseTool?.systemIcon ?? "wrench.fill")
                    .font(.system(size: iconSize, weight: .semibold))
                    .foregroundColor(.white)
            }
        }
    }

    private func openCustomize(key: String, defaultTitle: String) {
        let custom = prefs.toolCustomizations[key]
        editingItemKey = key
        editNameDraft = (custom?.customName.isEmpty == false) ? custom!.customName : defaultTitle
        editIconType = custom?.iconType ?? "default"
        editIconValue = custom?.iconValue ?? ""
    }

    private func commitFolderRename(folder: HomeGridItem) {
        let custom = prefs.toolCustomizations[folder.id]
        prefs.updateItemCustomization(
            itemKey: folder.id,
            customName: folderTitleDraft,
            iconType: custom?.iconType ?? "default",
            iconValue: custom?.iconValue ?? ""
        )
        isRenamingFolderTitle = false
        isFolderTitleFocused = false
    }

    private func handleFolderToolDragEnded(folder: HomeGridItem, toolId: String, val: DragGesture.Value) {
        let dist = hypot(val.translation.width, val.translation.height)
        let outsideGrid = folderGridFrame != .zero && !folderGridFrame.insetBy(dx: -16, dy: -16).contains(val.location)
        if dist >= 95 || outsideGrid {
            prefs.removeFromFolder(folderId: folder.id, toolId: toolId)
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            openedFolderId = nil
        }
        folderDraggedToolId = nil
        folderDragOffset = .zero
    }

    @ViewBuilder
    private func folderDetailSheet(_ folder: HomeGridItem) -> some View {
        let fCustom = prefs.toolCustomizations[folder.id]
        let fTitle = (fCustom?.customName.isEmpty == false) ? fCustom!.customName : folder.folderName

        NavigationStack {
            VStack(spacing: 14) {
                if isEditMode {
                    Text("拖动图标至文件夹外即可移出并关闭文件夹")
                        .font(.system(size: 12))
                        .foregroundColor(.accentColor)
                }

                LazyVGrid(columns: [GridItem(.adaptive(minimum: 84), spacing: 14)], spacing: 14) {
                    ForEach(Array(folder.toolIds.enumerated()), id: \.element) { idx, tid in
                        if let tool = JoolsToolId(rawValue: tid) {
                            let tKey = "tool:\(tid)"
                            let tCustom = prefs.toolCustomizations[tKey]
                            let tTitle = (tCustom?.customName.isEmpty == false) ? tCustom!.customName : tool.title
                            let isFDragging = folderDraggedToolId == tid
                            let sign: Double = (idx % 2 == 0) ? 1.0 : -1.0

                            ZStack(alignment: .topTrailing) {
                                VStack(spacing: 6) {
                                    homeIconView(
                                        item: HomeGridItem(id: tKey, isFolder: false, toolId: tid),
                                        custom: tCustom,
                                        size: 48,
                                        iconSize: 21,
                                        radius: 14
                                    )
                                    Text(tTitle)
                                        .font(.system(size: 12, weight: .medium))
                                        .lineLimit(1)
                                }
                                .frame(width: 82)
                                .padding(.vertical, 6)
                                .contentShape(Rectangle())
                                .onTapGesture {
                                    if isRenamingFolderTitle {
                                        commitFolderRename(folder: folder)
                                        return
                                    }
                                    if isEditMode {
                                        openCustomize(key: tKey, defaultTitle: tTitle)
                                    } else {
                                        openedFolderId = nil
                                        onOpenTool(tool)
                                    }
                                }

                                if isEditMode && !isFDragging {
                                    Button {
                                        prefs.stashToolFromFolder(folderId: folder.id, toolId: tid)
                                        if folder.toolIds.count <= 2 { openedFolderId = nil }
                                    } label: {
                                        Text("收纳")
                                            .font(.system(size: 9, weight: .semibold))
                                            .foregroundColor(.white)
                                            .padding(.horizontal, 5)
                                            .padding(.vertical, 2)
                                            .background(Color.accentColor)
                                            .clipShape(Capsule())
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .offset(isFDragging ? folderDragOffset : .zero)
                            .modifier(HomeJiggleModifier(active: isEditMode && !isFDragging, sign: sign))
                            .zIndex(isFDragging ? 10 : 0)
                            .gesture(
                                (isEditMode && folderEntryLongPressToolId != tid)
                                ? AnyGesture(
                                    DragGesture(minimumDistance: 6, coordinateSpace: .named("FolderSheetSpace"))
                                        .onChanged { val in
                                            folderDraggedToolId = tid
                                            folderDragOffset = val.translation
                                        }
                                        .onEnded { val in
                                            handleFolderToolDragEnded(folder: folder, toolId: tid, val: val)
                                        }
                                        .map { _ in () }
                                )
                                : AnyGesture(
                                    LongPressGesture(minimumDuration: 0.4)
                                        .sequenced(before: DragGesture(minimumDistance: 0, coordinateSpace: .named("FolderSheetSpace")))
                                        .onChanged { value in
                                            switch value {
                                            case .second(true, let drag):
                                                if !isEditMode {
                                                    folderEntryLongPressToolId = tid
                                                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                                                    withAnimation(.spring(response: 0.3, dampingFraction: 0.78)) {
                                                        isEditMode = true
                                                    }
                                                }
                                                if let drag = drag,
                                                   folderDraggedToolId == tid || hypot(drag.translation.width, drag.translation.height) > 6 {
                                                    folderDraggedToolId = tid
                                                    folderDragOffset = drag.translation
                                                }
                                            default:
                                                break
                                            }
                                        }
                                        .onEnded { value in
                                            if case .second(true, let drag?) = value, folderDraggedToolId == tid {
                                                handleFolderToolDragEnded(folder: folder, toolId: tid, val: drag)
                                            } else {
                                                folderDraggedToolId = nil
                                                folderDragOffset = .zero
                                            }
                                            folderEntryLongPressToolId = nil
                                        }
                                        .map { _ in () }
                                )
                            )
                        }
                    }
                }
                .padding()
                .background(
                    GeometryReader { geo in
                        Color.clear.preference(
                            key: FolderGridFramePrefKey.self,
                            value: geo.frame(in: .named("FolderSheetSpace"))
                        )
                    }
                )
                Spacer()
            }
            .coordinateSpace(name: "FolderSheetSpace")
            .onPreferenceChange(FolderGridFramePrefKey.self) { frame in
                folderGridFrame = frame
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if isEditMode {
                    ToolbarItem(placement: .topBarLeading) {
                        Button("改名/图标") {
                            if isRenamingFolderTitle {
                                commitFolderRename(folder: folder)
                            }
                            openCustomize(key: folder.id, defaultTitle: fTitle)
                        }
                    }
                }
                ToolbarItem(placement: .principal) {
                    if isRenamingFolderTitle {
                        TextField("文件夹名称", text: $folderTitleDraft)
                            .textFieldStyle(.roundedBorder)
                            .font(.system(size: 15, weight: .semibold))
                            .multilineTextAlignment(.center)
                            .frame(minWidth: 130, maxWidth: 210)
                            .focused($isFolderTitleFocused)
                            .submitLabel(.done)
                            .onSubmit {
                                commitFolderRename(folder: folder)
                            }
                    } else {
                        Button {
                            folderTitleDraft = fTitle
                            isRenamingFolderTitle = true
                            DispatchQueue.main.async {
                                isFolderTitleFocused = true
                            }
                        } label: {
                            HStack(spacing: 4) {
                                Text(fTitle)
                                    .font(.headline)
                                    .foregroundColor(.primary)
                                    .lineLimit(1)
                                Image(systemName: "pencil")
                                    .font(.system(size: 11, weight: .medium))
                                    .foregroundColor(.secondary)
                            }
                        }
                        .buttonStyle(.plain)
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("关闭") {
                        if isRenamingFolderTitle {
                            commitFolderRename(folder: folder)
                        }
                        openedFolderId = nil
                    }
                }
            }
            .onChange(of: isFolderTitleFocused) { _, focused in
                if !focused && isRenamingFolderTitle {
                    commitFolderRename(folder: folder)
                }
            }
            .onDisappear {
                if isRenamingFolderTitle {
                    commitFolderRename(folder: folder)
                }
                folderEntryLongPressToolId = nil
                folderDraggedToolId = nil
                folderDragOffset = .zero
                folderGridFrame = .zero
            }
            .sheet(isPresented: Binding(
                get: { editingItemKey != nil },
                set: { if !$0 { editingItemKey = nil } }
            )) {
                customizeItemSheet
            }
        }
        .presentationDetents([.medium])
    }

    private var stashedToolsSheet: some View {
        NavigationStack {
            List {
                if prefs.stashedTools.isEmpty {
                    Text("暂无已收纳的工具")
                        .foregroundColor(.secondary)
                } else {
                    ForEach(prefs.stashedTools) { tool in
                        let tKey = "tool:\(tool.rawValue)"
                        let tCustom = prefs.toolCustomizations[tKey]
                        let tTitle = (tCustom?.customName.isEmpty == false) ? tCustom!.customName : tool.title
                        HStack(spacing: 12) {
                            Button {
                                showStashedSheet = false
                                onOpenTool(tool)
                            } label: {
                                HStack(spacing: 12) {
                                    homeIconView(
                                        item: HomeGridItem(id: tKey, isFolder: false, toolId: tool.rawValue),
                                        custom: tCustom,
                                        size: 40,
                                        iconSize: 18,
                                        radius: 11
                                    )
                                    Text(tTitle)
                                        .font(.system(size: 15, weight: .semibold))
                                        .foregroundColor(.primary)
                                        .lineLimit(1)
                                }
                            }
                            .buttonStyle(.plain)
                            Spacer()
                            Button("移回主页") {
                                prefs.unstashTool(tool)
                            }
                            .font(.system(size: 13))
                        }
                    }
                }
            }
            .navigationTitle("已收纳工具 (\(prefs.stashedTools.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showStashedSheet = false }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private var customizeItemSheet: some View {
        NavigationStack {
            Form {
                Section("重命名") {
                    TextField("输入自定义名称", text: $editNameDraft)
                }

                Section("更改图标") {
                    Picker("图标类型", selection: $editIconType) {
                        Text("默认").tag("default")
                        Text("图片").tag("image")
                        Text("符号").tag("symbol")
                        Text("自定义文本或表情").tag("emoji")
                    }
                    .pickerStyle(.segmented)

                    if editIconType == "image" {
                        Button {
                            showIconImageImporter = true
                        } label: {
                            Label(editIconValue.isEmpty ? "从文件/相册选择图片" : "重新选择图片", systemImage: "photo")
                        }
                    } else if editIconType == "symbol" {
                        LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 6), spacing: 10) {
                            ForEach(builtinSfSymbols, id: \.id) { sym in
                                Button {
                                    editIconValue = sym.id
                                } label: {
                                    Image(systemName: sym.sf)
                                        .font(.system(size: 18))
                                        .frame(width: 40, height: 40)
                                        .background(editIconValue == sym.id ? Color.accentColor.opacity(0.22) : Color.secondary.opacity(0.1))
                                        .foregroundColor(editIconValue == sym.id ? .accentColor : .primary)
                                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.vertical, 4)
                    } else if editIconType == "emoji" {
                        TextField("输入自定义文本或表情（如：书、SSH、🚀）", text: $editIconValue)
                    }
                }
            }
            .navigationTitle("自定义图标与名称")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { editingItemKey = nil }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        if let key = editingItemKey {
                            prefs.updateItemCustomization(
                                itemKey: key,
                                customName: editNameDraft,
                                iconType: editIconType,
                                iconValue: editIconValue
                            )
                        }
                        editingItemKey = nil
                    }
                }
            }
        }
        .fileImporter(
            isPresented: $showIconImageImporter,
            allowedContentTypes: [.image],
            allowsMultipleSelection: false
        ) { res in
            if case .success(let urls) = res,
               let u = urls.first,
               let key = editingItemKey {
                let acc = u.startAccessingSecurityScopedResource()
                defer { if acc { u.stopAccessingSecurityScopedResource() } }
                if let data = try? Data(contentsOf: u),
                   let saved = prefs.saveCustomToolIconImage(itemKey: key, data: data) {
                    editIconType = "image"
                    editIconValue = saved
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

private struct HomeJiggleModifier: ViewModifier {
    let active: Bool
    let sign: Double
    @State private var phase: Bool = false

    func body(content: Content) -> some View {
        content
            .rotationEffect(.degrees(active ? (phase ? 1.7 * sign : -1.7 * sign) : 0.0))
            .animation(
                active
                    ? .easeInOut(duration: 0.14).repeatForever(autoreverses: true)
                    : .easeOut(duration: 0.12),
                value: active ? phase : false
            )
            .onAppear {
                if active {
                    phase = false
                    DispatchQueue.main.async {
                        phase = true
                    }
                }
            }
            .onChange(of: active) { _, nowActive in
                if nowActive {
                    phase = false
                    DispatchQueue.main.async {
                        phase = true
                    }
                } else {
                    phase = false
                }
            }
    }
}
