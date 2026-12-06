import SwiftUI
import CoreLocation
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

private struct FolderItemFramePrefKey: PreferenceKey {
    static var defaultValue: [String: CGRect] = [:]
    static func reduce(value: inout [String: CGRect], nextValue: () -> [String: CGRect]) {
        value.merge(nextValue(), uniquingKeysWith: { _, new in new })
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
    @State private var folderDragStartCenter: CGPoint? = nil
    @State private var folderItemFrames: [String: CGRect] = [:]
    @State private var folderLastSwapTime: Date = .distantPast
    @State private var folderGridFrame: CGRect = .zero
    @State private var folderExitedToHome: Bool = false
    @State private var cachedOpenedFolder: HomeGridItem? = nil
    @State private var homeGridGlobalOrigin: CGPoint = .zero
    @State private var folderOverlayGlobalOrigin: CGPoint = .zero
    @State private var homeLongPressDuration: Double = 0.38
    @State private var folderLongPressDuration: Double = 0.36
    @State private var isRenamingFolderTitle: Bool = false
    @State private var folderTitleDraft: String = ""
    @FocusState private var isFolderTitleFocused: Bool

    @State private var showStashedSheet: Bool = false
    @State private var weatherLocations: [SavedWeatherLocation] = HomeWeatherFetcher.loadSavedLocations()
    @State private var weatherSlideDir: Int = 1
    @State private var selectedWeatherIdx: Int = HomeWeatherFetcher.loadSelectedLocationIndex()
    @State private var homeWeather: HomeWeatherSnapshot? = {
        let locs = HomeWeatherFetcher.loadSavedLocations()
        let idx = min(max(0, HomeWeatherFetcher.loadSelectedLocationIndex()), max(0, locs.count - 1))
        let id = locs.indices.contains(idx) ? locs[idx].id : SavedWeatherLocation.auto.id
        return HomeWeatherFetcher.loadCached(locId: id)
    }()
    @State private var isLoadingWeather: Bool = false
    @State private var showWeatherSheet: Bool = false
    @Environment(\.scenePhase) private var scenePhase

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
                    VStack(alignment: .leading, spacing: 4) {
                        HStack(alignment: .center, spacing: 10) {
                            Text("Jools")
                                .font(.system(size: 32, weight: .bold, design: .rounded))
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

                        if isEditMode {
                            Text("拖动重排或叠放合并文件夹，点击可改名换图标")
                                .font(.system(size: 12.5))
                                .foregroundColor(.accentColor)
                                .lineLimit(1)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        } else {
                            HStack(spacing: 4) {
                                    ZStack(alignment: .leading) {
                                        Group {
                                            if homeWeather == nil && isLoadingWeather {
                                                HomeLocatingPulseLabel()
                                            } else {
                                                let availW = max(UIScreen.main.bounds.width - (weatherLocations.count > 1 ? 102.0 : 66.0), 160.0)
                                                let label: String = {
                                                    if let w = homeWeather {
                                                        let today = w.days.first
                                                        let tempRange = today != nil ? "\(today!.minC)~\(today!.maxC)°C" : "\(w.tempC)°C"
                                                        let cond: String = {
                                                            if let t = today, t.desc != w.desc, !t.desc.isEmpty, !w.desc.isEmpty {
                                                                return "\(w.desc)到\(t.desc)"
                                                            }
                                                            return w.desc
                                                        }()
                                                        let fullText = "\(w.icon) \(w.city) · \(tempRange) \(cond)"
                                                        let noIconText = "\(w.city) · \(tempRange) \(cond)"
                                                        let districtOnly: String = {
                                                            let parts = w.city.split(separator: " ")
                                                            if parts.count > 1, let last = parts.last { return String(last) }
                                                            return w.city
                                                        }()
                                                        let noCityText = "\(districtOnly) · \(tempRange) \(cond)"
                                                        let font = UIFont.systemFont(ofSize: 12.5)
                                                        for cand in [fullText, noIconText, noCityText] {
                                                            let wPx = (cand as NSString).size(withAttributes: [.font: font]).width
                                                            if wPx <= availW { return cand }
                                                        }
                                                        return noCityText
                                                    }
                                                    return "🌤️ 点击查看当地天气"
                                                }()
                                                Text(label)
                                                    .font(.system(size: 12.5))
                                                    .foregroundColor(.secondary)
                                                    .lineLimit(1)
                                                    .truncationMode(.tail)
                                            }
                                        }
                                        .id(selectedWeatherIdx)
                                        .transition(
                                            .asymmetric(
                                                insertion: .move(edge: weatherSlideDir >= 0 ? .trailing : .leading).combined(with: .opacity),
                                                removal: .move(edge: weatherSlideDir >= 0 ? .leading : .trailing).combined(with: .opacity)
                                            )
                                        )
                                    }
                                    .clipped()
                                    .contentShape(Rectangle())
                                    .onTapGesture {
                                        showWeatherSheet = true
                                        if homeWeather == nil {
                                            Task { await refreshHomeWeather(force: true) }
                                        }
                                    }

                                    if weatherLocations.count > 1 {
                                        let totalDots = weatherLocations.count
                                        let visibleCount = min(totalDots, 3)
                                        let windowStart = totalDots <= 3 ? 0 : min(max(0, selectedWeatherIdx - 1), totalDots - 3)
                                        let slotW: CGFloat = 9
                                        HStack(spacing: 0) {
                                            ForEach(0..<totalDots, id: \.self) { dotIdx in
                                                let dist = abs(dotIdx - selectedWeatherIdx)
                                                let dotSz: CGFloat = dist == 0 ? 6 : (dist == 1 ? 4 : 2.8)
                                                Circle()
                                                    .fill(dist == 0 ? Color.accentColor : Color.secondary.opacity(dist == 1 ? 0.42 : 0.25))
                                                    .frame(width: dotSz, height: dotSz)
                                                    .frame(width: slotW, height: 10)
                                            }
                                        }
                                        .offset(x: -CGFloat(windowStart) * slotW)
                                        .animation(.easeInOut(duration: 0.24), value: selectedWeatherIdx)
                                        .frame(width: slotW * CGFloat(visibleCount), height: 10, alignment: .leading)
                                        .clipped()
                                        .padding(.horizontal, 2)
                                    }

                                    if !(homeWeather == nil && isLoadingWeather) {
                                        Button {
                                            Task { await refreshHomeWeather(force: true) }
                                        } label: {
                                            if isLoadingWeather {
                                                ProgressView()
                                                    .controlSize(.mini)
                                                    .frame(width: 18, height: 18)
                                            } else {
                                                Image(systemName: "arrow.clockwise")
                                                    .font(.system(size: 11.5, weight: .medium))
                                                    .foregroundColor(.secondary)
                                                    .frame(width: 20, height: 20)
                                                    .contentShape(Rectangle())
                                            }
                                        }
                                        .buttonStyle(.plain)
                                        .disabled(isLoadingWeather)
                                    }
                                }
                                .padding(.vertical, 6)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .contentShape(Rectangle())
                                .highPriorityGesture(
                                    DragGesture(minimumDistance: 12, coordinateSpace: .local)
                                        .onEnded { val in
                                            guard weatherLocations.count > 1,
                                                  abs(val.translation.width) > abs(val.translation.height),
                                                  abs(val.translation.width) > 18 else { return }
                                            let count = weatherLocations.count
                                            let dir = val.translation.width < 0 ? 1 : -1
                                            let nextIdx = dir > 0
                                                ? (selectedWeatherIdx + 1) % count
                                                : (selectedWeatherIdx - 1 + count) % count
                                            selectWeatherLocation(index: nextIdx, dir: dir)
                                        }
                                )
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

                        if !folderExitedToHome, let did = draggedItemId,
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
                    .background(
                        GeometryReader { geo in
                            Color.clear
                                .onAppear { homeGridGlobalOrigin = geo.frame(in: .global).origin }
                                .onChange(of: geo.frame(in: .global)) { f in homeGridGlobalOrigin = f.origin }
                        }
                    )
                    .onPreferenceChange(HomeTileFramePrefKey.self) { frames in
                        let validIds = Set(prefs.homeItems.map { $0.id })
                        tileFrames = frames.filter { validIds.contains($0.key) }
                    }
                    .simultaneousGesture(
                        LongPressGesture(minimumDuration: homeLongPressDuration, maximumDistance: 12)
                            .sequenced(before: DragGesture(minimumDistance: 0, coordinateSpace: .named("HomeGridSpace")))
                            .onChanged { value in
                                switch value {
                                case .second(true, let drag):
                                    if !isEditMode {
                                        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                                        withAnimation(.spring(response: 0.3, dampingFraction: 0.78)) {
                                            isEditMode = true
                                        }
                                    }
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
                                homeLongPressDuration = isEditMode ? 0.10 : 0.38
                            }
                    )

                    if !isEditMode {
                        Text("提示：长按任意工具图标即可直接拖动排序或合并")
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

            if let fid = openedFolderId,
               let folder = prefs.homeItems.first(where: { $0.id == fid && $0.isFolder }) ?? (folderExitedToHome ? cachedOpenedFolder : nil) {
                folderDetailOverlay(folder)
                    .transition(.opacity.combined(with: .scale(scale: 0.90)))
                    .zIndex(500)
            }
        }
        .animation(.spring(response: 0.28, dampingFraction: 0.84), value: openedFolderId)
        .joolsPageBackground(prefs)
        .task(id: mergeTargetId) {
            guard let target = mergeTargetId else {
                mergeBlinkStep = 0
                mergeReadyTargetId = nil
                return
            }
            mergeReadyTargetId = nil
            mergeBlinkStep = 1
            try? await Task.sleep(nanoseconds: 65_000_000)
            guard !Task.isCancelled, mergeTargetId == target else { return }
            mergeBlinkStep = 2
            try? await Task.sleep(nanoseconds: 65_000_000)
            guard !Task.isCancelled, mergeTargetId == target else { return }
            mergeBlinkStep = 3
            try? await Task.sleep(nanoseconds: 65_000_000)
            guard !Task.isCancelled, mergeTargetId == target else { return }
            mergeBlinkStep = 4
            try? await Task.sleep(nanoseconds: 65_000_000)
            guard !Task.isCancelled, mergeTargetId == target else { return }
            mergeBlinkStep = 5
            mergeReadyTargetId = target
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        }

        .onAppear {
            HomeWeatherFetcher.ensureLocationAuthorization()
        }
        .task {
            await refreshHomeWeather()
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                Task { await refreshHomeWeather() }
            }
        }
        .sheet(isPresented: $showWeatherSheet) {
            HomeWeatherForecastSheet(
                weather: homeWeather,
                isLoading: isLoadingWeather,
                locations: weatherLocations,
                selectedIndex: selectedWeatherIdx,
                onSelectLocation: { idx in
                    selectWeatherLocation(index: idx)
                },
                onAddLocation: { cand in
                    let newLoc = SavedWeatherLocation(
                        id: "\(cand.lat)_\(cand.lon)",
                        name: cand.displayName,
                        lat: cand.lat,
                        lon: cand.lon
                    )
                    if let existing = weatherLocations.firstIndex(where: { $0.id == newLoc.id || $0.name == newLoc.name }) {
                        selectWeatherLocation(index: existing)
                    } else {
                        weatherLocations.append(newLoc)
                        HomeWeatherFetcher.saveLocations(weatherLocations)
                        selectWeatherLocation(index: weatherLocations.count - 1)
                    }
                },
                onRemoveLocation: { idx in
                    guard weatherLocations.indices.contains(idx), !weatherLocations[idx].isAuto else { return }
                    let activeId = activeWeatherLocation().id
                    weatherLocations.remove(at: idx)
                    HomeWeatherFetcher.saveLocations(weatherLocations)
                    let nextIdx = weatherLocations.firstIndex(where: { $0.id == activeId })
                        ?? min(max(0, selectedWeatherIdx), max(0, weatherLocations.count - 1))
                    selectWeatherLocation(index: nextIdx)
                },
                onMoveLocation: { fromIdx, toIdx in
                    guard weatherLocations.indices.contains(fromIdx),
                          weatherLocations.indices.contains(toIdx),
                          fromIdx != toIdx else { return }
                    let activeId = activeWeatherLocation().id
                    let moved = weatherLocations.remove(at: fromIdx)
                    weatherLocations.insert(moved, at: toIdx)
                    HomeWeatherFetcher.saveLocations(weatherLocations)
                    if let nextIdx = weatherLocations.firstIndex(where: { $0.id == activeId }) {
                        selectedWeatherIdx = nextIdx
                        HomeWeatherFetcher.saveSelectedLocationIndex(nextIdx)
                    }
                },
                onRefresh: { Task { await refreshHomeWeather(force: true) } }
            )
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $showStashedSheet) {
            stashedToolsSheet
        }
        .sheet(isPresented: Binding(
            get: { editingItemKey != nil },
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
        guard let startCenter = dragStartCenter ?? tileFrames[itemId].map({ CGPoint(x: $0.midX, y: $0.midY) }) else { return }
        let myMid = tileFrames[itemId].map({ CGPoint(x: $0.midX, y: $0.midY) }) ?? startCenter
        let center = CGPoint(
            x: startCenter.x + translation.width,
            y: startCenter.y + translation.height
        )
        let now = Date()
        if let (tId, tFrame) = tileFrames.first(where: { $0.key != itemId && $0.value.contains(center) }) {
            gapHoverTargetId = nil
            let inMergeCenter = abs(center.x - tFrame.midX) <= tFrame.width * 0.31 &&
                                abs(center.y - tFrame.midY) <= tFrame.height * 0.31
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
                } else if now.timeIntervalSince(edgeHoverStartTime) >= 0.12,
                          now.timeIntervalSince(lastSwapTime) > 0.14,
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
            if now.timeIntervalSince(lastSwapTime) > 0.14,
               let nearest = tileFrames.filter({ $0.key != itemId }).min(by: {
                   hypot(center.x - $0.value.midX, center.y - $0.value.midY) <
                   hypot(center.x - $1.value.midX, center.y - $1.value.midY)
               }) {
                let distNearest = hypot(center.x - nearest.value.midX, center.y - nearest.value.midY)
                let distSelf = hypot(center.x - myMid.x, center.y - myMid.y)
                if distNearest < distSelf {
                    if gapHoverTargetId != nearest.key {
                        gapHoverTargetId = nearest.key
                        gapHoverStartTime = now
                    } else if now.timeIntervalSince(gapHoverStartTime) >= 0.08,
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
                            .lineLimit(item.isFolder ? 2 : 1)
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
                        if item.isFolder {
                            let baseSize: CGFloat = colsCount == 4 ? 12 : 14
                            ViewThatFits(in: .horizontal) {
                                Text(title)
                                    .font(.system(size: baseSize, weight: .semibold))
                                    .foregroundColor(.primary)
                                    .lineLimit(1)
                                    .fixedSize(horizontal: true, vertical: false)
                                Text(title)
                                    .font(.system(size: baseSize * 0.78, weight: .semibold))
                                    .foregroundColor(.primary)
                                    .lineLimit(1)
                                    .fixedSize(horizontal: true, vertical: false)
                                Text(title)
                                    .font(.system(size: baseSize * 0.82, weight: .semibold))
                                    .foregroundColor(.primary)
                                    .multilineTextAlignment(.center)
                                    .lineLimit(2)
                            }
                        } else {
                            Text(title)
                                .font(.system(size: colsCount == 4 ? 12 : 14, weight: .semibold))
                                .foregroundColor(.primary)
                                .lineLimit(1)
                                .minimumScaleFactor(0.78)
                        }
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
                .frame(height: colsCount == 4 ? 112 : (colsCount == 3 ? 124 : 148), alignment: .top)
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

    @MainActor
    private func activeWeatherLocation() -> SavedWeatherLocation {
        let safeIdx = min(max(0, selectedWeatherIdx), max(0, weatherLocations.count - 1))
        return weatherLocations.indices.contains(safeIdx) ? weatherLocations[safeIdx] : .auto
    }

    private func selectWeatherLocation(index: Int, dir: Int = 1) {
        let safeIdx = min(max(0, index), max(0, weatherLocations.count - 1))
        weatherSlideDir = dir
        withAnimation(.easeInOut(duration: 0.26)) {
            selectedWeatherIdx = safeIdx
            let loc = weatherLocations.indices.contains(safeIdx) ? weatherLocations[safeIdx] : .auto
            homeWeather = HomeWeatherFetcher.loadCached(locId: loc.id)
        }
        HomeWeatherFetcher.saveSelectedLocationIndex(safeIdx)
        Task { await refreshHomeWeather(force: homeWeather == nil) }
    }

    private func refreshHomeWeather(force: Bool = false) async {
        let loc = activeWeatherLocation()
        let cached = HomeWeatherFetcher.loadCached(locId: loc.id)
        if !force && !HomeWeatherFetcher.shouldRefresh(locId: loc.id), let cached, !(cached.hours ?? []).isEmpty {
            homeWeather = cached
            return
        }
        guard !isLoadingWeather else { return }
        isLoadingWeather = true
        let fetched = await HomeWeatherFetcher.fetch(target: loc)
        if let fetched, activeWeatherLocation().id == loc.id {
            homeWeather = fetched
            HomeWeatherFetcher.saveCached(fetched, locId: loc.id)
        } else if let fetched {
            HomeWeatherFetcher.saveCached(fetched, locId: loc.id)
        }
        isLoadingWeather = false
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

    private func resetFolderDragState() {
        folderDraggedToolId = nil
        folderDragOffset = .zero
        folderDragStartCenter = nil
        folderExitedToHome = false
        cachedOpenedFolder = nil
    }

    private func handleFolderToolDragChanged(folder: HomeGridItem, toolId: String, translation: CGSize) {
        folderDragOffset = translation
        guard let startCenter = folderDragStartCenter ?? folderItemFrames[toolId].map({ CGPoint(x: $0.midX, y: $0.midY) }) else { return }
        let center = CGPoint(x: startCenter.x + translation.width, y: startCenter.y + translation.height)
        let homeToolId = "tool:\(toolId)"

        if folderExitedToHome {
            handleHomeDragChanged(itemId: homeToolId, translation: translation)
            return
        }

        // 拖出文件夹卡片外围即刻隐藏文件夹并无缝移交到桌面网格继续拖动/合并
        if folderGridFrame != .zero && !folderGridFrame.insetBy(dx: -18, dy: -18).contains(center) {
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            cachedOpenedFolder = folder
            folderExitedToHome = true
            let homeStart = CGPoint(
                x: startCenter.x + folderOverlayGlobalOrigin.x - homeGridGlobalOrigin.x,
                y: startCenter.y + folderOverlayGlobalOrigin.y - homeGridGlobalOrigin.y
            )
            draggedItemId = homeToolId
            dragStartCenter = homeStart
            withAnimation(.easeOut(duration: 0.16)) {
                prefs.removeFromFolder(folderId: folder.id, toolId: toolId)
            }
            handleHomeDragChanged(itemId: homeToolId, translation: translation)
            return
        }

        // 文件夹内部拖动换位
        let now = Date()
        if now.timeIntervalSince(folderLastSwapTime) > 0.14,
           let (targetId, _) = folderItemFrames.first(where: { $0.key != toolId && $0.value.contains(center) }),
           let fromIdx = folder.toolIds.firstIndex(of: toolId),
           let toIdx = folder.toolIds.firstIndex(of: targetId) {
            folderLastSwapTime = now
            withAnimation(.spring(response: 0.26, dampingFraction: 0.78)) {
                prefs.moveToolInFolder(folderId: folder.id, from: fromIdx, to: toIdx)
            }
            UISelectionFeedbackGenerator().selectionChanged()
        }
    }

    private func handleFolderToolDragEnded(folder: HomeGridItem, toolId: String, translation: CGSize) {
        let homeToolId = "tool:\(toolId)"
        if folderExitedToHome {
            handleHomeDragEnded(itemId: homeToolId)
            openedFolderId = nil
            resetFolderDragState()
            return
        }
        if let startCenter = folderDragStartCenter ?? folderItemFrames[toolId].map({ CGPoint(x: $0.midX, y: $0.midY) }) {
            let center = CGPoint(x: startCenter.x + translation.width, y: startCenter.y + translation.height)
            let dist = hypot(translation.width, translation.height)
            let outsideGrid = folderGridFrame != .zero && !folderGridFrame.insetBy(dx: -14, dy: -14).contains(center)
            if dist >= 115 || outsideGrid {
                UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                withAnimation(.spring(response: 0.28, dampingFraction: 0.82)) {
                    prefs.removeFromFolder(folderId: folder.id, toolId: toolId)
                    openedFolderId = nil
                }
            }
        }
        resetFolderDragState()
    }

    @ViewBuilder
    private func folderDetailOverlay(_ folder: HomeGridItem) -> some View {
        let fCustom = prefs.toolCustomizations[folder.id]
        let fTitle = (fCustom?.customName.isEmpty == false) ? fCustom!.customName : folder.folderName

        ZStack {
            // iOS 桌面文件夹全屏毛玻璃背景，拖出到桌面时自动隐去，露出桌面网格
            Color.clear
                .contentShape(Rectangle())
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .ignoresSafeArea(.all)
                .opacity(folderExitedToHome ? 0.0 : 1.0)
                .allowsHitTesting(!folderExitedToHome)
                .onTapGesture {
                    if isRenamingFolderTitle {
                        commitFolderRename(folder: folder)
                    } else {
                        openedFolderId = nil
                    }
                }

            VStack(spacing: 14) {
                // 文件夹标题与提示统一包含在文件夹卡片背景内部
                VStack(spacing: 6) {
                    if isRenamingFolderTitle {
                        TextField("文件夹名称", text: $folderTitleDraft)
                            .font(.system(size: 24, weight: .semibold))
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 6)
                            .background(.regularMaterial)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .frame(maxWidth: 260)
                            .focused($isFolderTitleFocused)
                            .submitLabel(.done)
                            .onSubmit {
                                commitFolderRename(folder: folder)
                            }
                    } else {
                        Button {
                            folderTitleDraft = (fTitle == "文件夹") ? "" : fTitle
                            isRenamingFolderTitle = true
                            DispatchQueue.main.async {
                                isFolderTitleFocused = true
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Text(fTitle)
                                    .font(.system(size: 26, weight: .semibold))
                                    .foregroundColor(.primary)
                                    .lineLimit(1)
                                if isEditMode {
                                    Image(systemName: "pencil.circle.fill")
                                        .font(.system(size: 16))
                                        .foregroundColor(.secondary)
                                }
                            }
                        }
                        .buttonStyle(.plain)
                    }

                    if isEditMode {
                        HStack(spacing: 10) {
                            Button("改名/图标") {
                                if isRenamingFolderTitle {
                                    commitFolderRename(folder: folder)
                                }
                                openCustomize(key: folder.id, defaultTitle: fTitle)
                            }
                            .font(.system(size: 11.5, weight: .medium))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background(.regularMaterial)
                            .clipShape(Capsule())

                            Text("拖出卡片外即刻移出")
                                .font(.system(size: 11.5))
                                .foregroundColor(.secondary)
                        }
                    }
                }

                // 居中的圆角玻璃文件夹卡片
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 14), count: 3), spacing: 16) {
                    ForEach(Array(folder.toolIds.enumerated()), id: \.element) { idx, tid in
                        if let tool = JoolsToolId(rawValue: tid) {
                            let tKey = "tool:\(tid)"
                            let tCustom = prefs.toolCustomizations[tKey]
                            let tTitle = (tCustom?.customName.isEmpty == false) ? tCustom!.customName : tool.title
                            let isFDragging = folderDraggedToolId == tid
                            let sign: Double = (idx % 2 == 0) ? 1.0 : -1.0

                            ZStack(alignment: .topTrailing) {
                                VStack(spacing: 7) {
                                    homeIconView(
                                        item: HomeGridItem(id: tKey, isFolder: false, toolId: tid),
                                        custom: tCustom,
                                        size: 56,
                                        iconSize: 24,
                                        radius: 16
                                    )
                                    Text(tTitle)
                                        .font(.system(size: 12, weight: .medium))
                                        .foregroundColor(.primary)
                                        .lineLimit(1)
                                }
                                .frame(maxWidth: .infinity)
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
                                            .font(.system(size: 9.5, weight: .semibold))
                                            .foregroundColor(.white)
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 2.5)
                                            .background(Color.accentColor)
                                            .clipShape(Capsule())
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .background(
                                GeometryReader { geo in
                                    Color.clear.preference(
                                        key: FolderItemFramePrefKey.self,
                                        value: [tid: geo.frame(in: .named("FolderOverlaySpace"))]
                                    )
                                }
                            )
                            .opacity(isFDragging ? 0.0 : 1.0)
                            .modifier(HomeJiggleModifier(active: isEditMode && !isFDragging, sign: sign))
                        }
                    }
                }
            }
            .padding(20)
            .frame(maxWidth: 340)
            .background(.regularMaterial)
            .clipShape(RoundedRectangle(cornerRadius: 32, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 32, style: .continuous)
                    .strokeBorder(Color.white.opacity(0.24), lineWidth: 1)
            )
            .shadow(color: .black.opacity(0.20), radius: 24, x: 0, y: 10)
            .background(
                GeometryReader { geo in
                    Color.clear.preference(
                        key: FolderGridFramePrefKey.self,
                        value: geo.frame(in: .named("FolderOverlaySpace"))
                    )
                }
            )
            .padding(.horizontal, 24)
            .opacity(folderExitedToHome ? 0.0 : 1.0)
            .allowsHitTesting(!folderExitedToHome)

            // 悬浮层：随手指移动的图标（不裁剪、不卡顿）
            if let did = folderDraggedToolId,
               let tool = JoolsToolId(rawValue: did),
               let startCenter = folderDragStartCenter ?? folderItemFrames[did].map({ CGPoint(x: $0.midX, y: $0.midY) }) {
                let tKey = "tool:\(did)"
                let tCustom = prefs.toolCustomizations[tKey]
                let tTitle = (tCustom?.customName.isEmpty == false) ? tCustom!.customName : tool.title
                VStack(spacing: 7) {
                    homeIconView(
                        item: HomeGridItem(id: tKey, isFolder: false, toolId: did),
                        custom: tCustom,
                        size: 56,
                        iconSize: 24,
                        radius: 16
                    )
                    Text(tTitle)
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(.primary)
                        .lineLimit(1)
                }
                .scaleEffect(1.08)
                .shadow(color: .black.opacity(0.26), radius: 14, x: 0, y: 6)
                .position(
                    x: startCenter.x + folderDragOffset.width,
                    y: startCenter.y + folderDragOffset.height
                )
                .allowsHitTesting(false)
                .zIndex(200)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .ignoresSafeArea(.all)
        .coordinateSpace(name: "FolderOverlaySpace")
        .background(
            GeometryReader { geo in
                Color.clear
                    .onAppear { folderOverlayGlobalOrigin = geo.frame(in: .global).origin }
                    .onChange(of: geo.frame(in: .global)) { f in folderOverlayGlobalOrigin = f.origin }
            }
        )
        .onPreferenceChange(FolderGridFramePrefKey.self) { frame in
            folderGridFrame = frame
        }
        .onPreferenceChange(FolderItemFramePrefKey.self) { frames in
            let validIds = Set(folder.toolIds)
            folderItemFrames = frames.filter { validIds.contains($0.key) }
        }
        .simultaneousGesture(
            LongPressGesture(minimumDuration: folderLongPressDuration, maximumDistance: 14)
                .sequenced(before: DragGesture(minimumDistance: 0, coordinateSpace: .named("FolderOverlaySpace")))
                .onChanged { value in
                    switch value {
                    case .second(true, let drag):
                        if !isEditMode {
                            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                            withAnimation(.spring(response: 0.3, dampingFraction: 0.78)) {
                                isEditMode = true
                            }
                        }
                        if let drag = drag {
                            if folderDraggedToolId == nil {
                                if let hit = folderItemFrames.first(where: { $0.value.contains(drag.startLocation) }) {
                                    folderDraggedToolId = hit.key
                                    folderDragStartCenter = CGPoint(x: hit.value.midX, y: hit.value.midY)
                                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                }
                            }
                            if let did = folderDraggedToolId {
                                handleFolderToolDragChanged(folder: folder, toolId: did, translation: drag.translation)
                            }
                        }
                    default:
                        break
                    }
                }
                .onEnded { value in
                    if let did = folderDraggedToolId {
                        if case .second(true, let drag?) = value {
                            handleFolderToolDragEnded(folder: folder, toolId: did, translation: drag.translation)
                        } else {
                            resetFolderDragState()
                        }
                    } else {
                        resetFolderDragState()
                    }
                    folderLongPressDuration = isEditMode ? 0.08 : 0.36
                }
        )
        .onAppear {
            folderLongPressDuration = isEditMode ? 0.08 : 0.36
            homeLongPressDuration = isEditMode ? 0.10 : 0.38
        }
        .onChange(of: isEditMode) { editing in
            if folderDraggedToolId == nil {
                folderLongPressDuration = editing ? 0.08 : 0.36
            }
            if draggedItemId == nil {
                homeLongPressDuration = editing ? 0.10 : 0.38
            }
        }
        .onChange(of: isFolderTitleFocused) { focused in
            if !focused && isRenamingFolderTitle {
                commitFolderRename(folder: folder)
            }
        }
        .onDisappear {
            if isRenamingFolderTitle {
                commitFolderRename(folder: folder)
            }
            resetFolderDragState()
            folderItemFrames = [:]
            folderGridFrame = .zero
        }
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

    func body(content: Content) -> some View {
        if active {
            TimelineView(.animation(minimumInterval: 1.0 / 60.0, paused: false)) { timeline in
                let t = timeline.date.timeIntervalSinceReferenceDate
                let angle = sin(t * 22.0 + (sign > 0 ? 0.0 : .pi)) * 1.7
                content.rotationEffect(.degrees(angle))
            }
        } else {
            content.rotationEffect(.degrees(0.0))
        }
    }
}

private struct HomeWeatherDay: Identifiable, Codable {
    let id: String
    let dayLabel: String
    let icon: String
    let desc: String
    let minC: Int
    let maxC: Int
    let precipProb: Int
    var apparentMinC: Int = 0
    var apparentMaxC: Int = 0
    var precipMm: Double = 0.0
    var windMaxKmh: Int = 0
    var uvMax: Double = 0.0
    var sunrise: String = "--:--"
    var sunset: String = "--:--"
}

private struct HomeWeatherHour: Identifiable, Codable {
    let id: String
    let timeLabel: String
    let icon: String
    let desc: String
    let tempC: Int
    let precipProb: Int
}

private struct HomeWeatherSnapshot: Codable {
    let city: String
    let tempC: Int
    let feelsLikeC: Int
    let humidity: Int
    let windKmh: Int
    var pressureHpa: Int = 1013
    var cloudCover: Int = 0
    let icon: String
    let desc: String
    let days: [HomeWeatherDay]
    var hours: [HomeWeatherHour]? = nil
}

private struct SavedWeatherLocation: Identifiable, Codable, Equatable {
    let id: String
    let name: String
    let lat: Double?
    let lon: Double?

    var isAuto: Bool { id == "__auto__" }
    static let auto = SavedWeatherLocation(id: "__auto__", name: "当前定位", lat: nil, lon: nil)
}

private enum HomeWeatherFetcher {
    private static let cacheDataKey = "jools_home_weather_cache_json"
    private static let lastFetchTsKey = "jools_home_weather_last_fetch_ts"
    private static let locationsKey = "jools_weather_locations_json"
    private static let selectedIdxKey = "jools_weather_selected_idx"

    static func loadSavedLocations() -> [SavedWeatherLocation] {
        var list: [SavedWeatherLocation] = []
        var hasAuto = false
        let ud = UserDefaults.standard
        if let data = ud.data(forKey: locationsKey),
           let decoded = try? JSONDecoder().decode([SavedWeatherLocation].self, from: data) {
            for loc in decoded {
                if loc.isAuto {
                    if !hasAuto {
                        list.append(.auto)
                        hasAuto = true
                    }
                } else if loc.lat != nil && loc.lon != nil {
                    list.append(loc)
                }
            }
        } else if let legacy = loadCustomLocation() {
            list.append(.auto)
            hasAuto = true
            let migrated = SavedWeatherLocation(id: "\(legacy.1)_\(legacy.2)", name: legacy.0, lat: legacy.1, lon: legacy.2)
            list.append(migrated)
            saveLocations(list)
        }
        if !hasAuto {
            list.insert(.auto, at: 0)
        }
        return list
    }

    static func saveLocations(_ list: [SavedWeatherLocation]) {
        let valid = list.filter { $0.isAuto || ($0.lat != nil && $0.lon != nil) }
        if let data = try? JSONEncoder().encode(valid) {
            UserDefaults.standard.set(data, forKey: locationsKey)
        }
    }

    static func loadSelectedLocationIndex() -> Int {
        UserDefaults.standard.integer(forKey: selectedIdxKey)
    }

    static func saveSelectedLocationIndex(_ idx: Int) {
        UserDefaults.standard.set(max(0, idx), forKey: selectedIdxKey)
    }

    static func shouldRefresh(locId: String = "__auto__") -> Bool {
        let ud = UserDefaults.standard
        let last = ud.double(forKey: "\(lastFetchTsKey)_\(locId)")
        guard let cached = loadCached(locId: locId), !(cached.hours ?? []).isEmpty else { return true }
        return Date().timeIntervalSince1970 - last >= 3600
    }

    static func saveCached(_ snap: HomeWeatherSnapshot, locId: String = "__auto__") {
        if let data = try? JSONEncoder().encode(snap) {
            let ud = UserDefaults.standard
            ud.set(data, forKey: "\(cacheDataKey)_\(locId)")
            ud.set(Date().timeIntervalSince1970, forKey: "\(lastFetchTsKey)_\(locId)")
        }
    }

    static func loadCached(locId: String = "__auto__") -> HomeWeatherSnapshot? {
        let ud = UserDefaults.standard
        let data = ud.data(forKey: "\(cacheDataKey)_\(locId)")
            ?? (locId == "__auto__" ? ud.data(forKey: cacheDataKey) : nil)
        guard let data else { return nil }
        return try? JSONDecoder().decode(HomeWeatherSnapshot.self, from: data)
    }
    static func mapWmo(_ code: Int) -> (String, String) {
        switch code {
        case 0: return ("☀️", "晴")
        case 1: return ("🌤️", "大部晴朗")
        case 2: return ("⛅️", "多云")
        case 3: return ("☁️", "阴")
        case 45: return ("🌫️", "大雾")
        case 48: return ("🌫️", "冻雾")
        case 51, 53, 55: return ("🌦️", "毛毛雨")
        case 56, 57: return ("🌧️", "冻毛毛雨")
        case 61: return ("🌧️", "小雨")
        case 63: return ("🌧️", "中雨")
        case 65: return ("🌧️", "大雨")
        case 66, 67: return ("🌧️", "冻雨")
        case 71: return ("🌨️", "小雪")
        case 73: return ("🌨️", "中雪")
        case 75: return ("❄️", "大雪")
        case 77: return ("🌨️", "冰粒")
        case 80, 81, 82: return ("🌦️", "阵雨")
        case 85, 86: return ("🌨️", "阵雪")
        case 95: return ("⛈️", "雷阵雨")
        case 96, 99: return ("⛈️", "雷暴冰雹")
        default: return ("🌤️", "晴间多云")
        }
    }

    static func dayLabel(_ dateStr: String, index: Int) -> String {
        if index == 0 { return "今天" }
        if index == 1 { return "明天" }
        let df = DateFormatter()
        df.locale = Locale(identifier: "en_US_POSIX")
        df.dateFormat = "yyyy-MM-dd"
        guard let dt = df.date(from: dateStr) else { return dateStr }
        let wd = Calendar.current.component(.weekday, from: dt)
        let names = ["", "周日", "周一", "周二", "周三", "周四", "周五", "周六"]
        let w = (wd >= 1 && wd <= 7) ? names[wd] : ""
        let short = dateStr.count >= 10 ? String(dateStr.dropFirst(5)) : dateStr
        return "\(w) \(short)"
    }

    static func getJSON(_ urlStr: String) async -> [String: Any]? {
        guard let url = URL(string: urlStr) else { return nil }
        var req = URLRequest(url: url, timeoutInterval: 8)
        req.setValue("Jools-Weather/1.0", forHTTPHeaderField: "User-Agent")
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse,
              (200...299).contains(http.statusCode),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return nil
        }
        return obj
    }

    @MainActor
    static func ensureLocationAuthorization() {
        LocationFixHelper.shared.ensureAuthorization()
    }

    @MainActor
    private final class LocationFixHelper: NSObject, CLLocationManagerDelegate {
        static let shared = LocationFixHelper()
        private let manager = CLLocationManager()
        private var continuation: CheckedContinuation<CLLocation?, Never>?
        private var timeoutTask: Task<Void, Never>?

        override private init() {
            super.init()
            manager.delegate = self
            manager.desiredAccuracy = kCLLocationAccuracyKilometer
        }

        func ensureAuthorization() {
            if manager.authorizationStatus == .notDetermined {
                manager.requestWhenInUseAuthorization()
            }
        }

        func requestLocation() async -> CLLocation? {
            let status = manager.authorizationStatus
            if status == .denied || status == .restricted {
                return nil
            }
            if let existing = manager.location,
               abs(existing.timestamp.timeIntervalSinceNow) < 1800 {
                return existing
            }
            if continuation != nil {
                return manager.location
            }
            return await withCheckedContinuation { cont in
                self.continuation = cont
                self.manager.delegate = self
                let timeoutNs: UInt64 = (status == .notDetermined) ? 15_000_000_000 : 5_000_000_000
                self.timeoutTask = Task { @MainActor in
                    try? await Task.sleep(nanoseconds: timeoutNs)
                    self.finish(with: self.manager.location)
                }
                if status == .notDetermined {
                    self.manager.requestWhenInUseAuthorization()
                } else {
                    self.manager.requestLocation()
                }
            }
        }

        private func finish(with location: CLLocation?) {
            timeoutTask?.cancel()
            timeoutTask = nil
            guard let cont = continuation else { return }
            continuation = nil
            cont.resume(returning: location)
        }

        nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
            Task { @MainActor in
                let status = manager.authorizationStatus
                if status == .authorizedWhenInUse || status == .authorizedAlways {
                    manager.requestLocation()
                } else if status == .denied || status == .restricted {
                    self.finish(with: nil)
                }
            }
        }

        nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
            let loc = locations.last
            Task { @MainActor in
                self.finish(with: loc)
            }
        }

        nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
            let fallback = manager.location
            Task { @MainActor in
                self.finish(with: fallback)
            }
        }
    }

    private static func reverseGeocode(_ location: CLLocation) async -> String {
        let geocoder = CLGeocoder()
        guard let placemarks = try? await geocoder.reverseGeocodeLocation(location, preferredLocale: Locale(identifier: "zh_CN")),
              let p = placemarks.first else {
            return ""
        }
        let city = (p.locality ?? p.administrativeArea ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let dist = (p.subLocality ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if !city.isEmpty && !dist.isEmpty && city != dist {
            return "\(city) \(dist)"
        }
        if !city.isEmpty { return city }
        return dist
    }

    struct WeatherLocationCandidate: Identifiable {
        let id: String
        let displayName: String
        let subtitle: String
        let lat: Double
        let lon: Double
    }

    static func saveCustomLocation(name: String?, lat: Double?, lon: Double?) {
        let ud = UserDefaults.standard
        if let name = name, !name.isEmpty, let lat = lat, let lon = lon {
            ud.set(name, forKey: "custom_weather_name")
            ud.set(lat, forKey: "custom_weather_lat")
            ud.set(lon, forKey: "custom_weather_lon")
        } else {
            ud.removeObject(forKey: "custom_weather_name")
            ud.removeObject(forKey: "custom_weather_lat")
            ud.removeObject(forKey: "custom_weather_lon")
        }
    }

    static func loadCustomLocation() -> (String, Double, Double)? {
        let ud = UserDefaults.standard
        guard let name = ud.string(forKey: "custom_weather_name"), !name.isEmpty,
              ud.object(forKey: "custom_weather_lat") != nil,
              ud.object(forKey: "custom_weather_lon") != nil else {
            return nil
        }
        return (name, ud.double(forKey: "custom_weather_lat"), ud.double(forKey: "custom_weather_lon"))
    }

    static func searchDistricts(_ query: String) async -> [WeatherLocationCandidate] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return [] }
        var results: [WeatherLocationCandidate] = []
        var seen = Set<String>()

        if let encoded = q.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
           let root = await getJSON("https://geocoding-api.open-meteo.com/v1/search?name=\(encoded)&count=15&language=zh&format=json"),
           let arr = root["results"] as? [[String: Any]] {
            for item in arr {
                let name = ((item["name"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let admin1 = ((item["admin1"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let admin2 = ((item["admin2"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let admin3 = ((item["admin3"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let country = ((item["country"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                guard !name.isEmpty,
                      let la = item["latitude"] as? Double,
                      let lo = item["longitude"] as? Double else { continue }
                let parentCity = !admin2.isEmpty ? admin2 : admin1
                let display = (!parentCity.isEmpty && parentCity != name) ? "\(parentCity) \(name)" : name
                var subParts: [String] = []
                for p in [country, admin1, admin2, admin3] {
                    if !p.isEmpty && p != name && !subParts.contains(p) { subParts.append(p) }
                }
                let subtitle = subParts.joined(separator: " · ")
                let key = "\(display)|\(String(format: "%.2f,%.2f", la, lo))"
                if seen.insert(key).inserted {
                    results.append(WeatherLocationCandidate(id: key, displayName: display, subtitle: subtitle, lat: la, lon: lo))
                }
            }
        }

        if results.isEmpty {
            let geocoder = CLGeocoder()
            if let placemarks = try? await geocoder.geocodeAddressString(q, in: nil, preferredLocale: Locale(identifier: "zh_CN")) {
                for p in placemarks {
                    guard let loc = p.location else { continue }
                    let city = (p.locality ?? p.administrativeArea ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    let dist = (p.subLocality ?? p.name ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    let display: String
                    if !city.isEmpty && !dist.isEmpty && city != dist {
                        display = "\(city) \(dist)"
                    } else if !dist.isEmpty {
                        display = dist
                    } else if !city.isEmpty {
                        display = city
                    } else {
                        display = q
                    }
                    var subParts: [String] = []
                    for s in [p.country, p.administrativeArea, p.locality].compactMap({ $0?.trimmingCharacters(in: .whitespacesAndNewlines) }) {
                        if !s.isEmpty && !subParts.contains(s) { subParts.append(s) }
                    }
                    let key = "\(display)|\(String(format: "%.2f,%.2f", loc.coordinate.latitude, loc.coordinate.longitude))"
                    if seen.insert(key).inserted {
                        results.append(WeatherLocationCandidate(id: key, displayName: display, subtitle: subParts.joined(separator: " · "), lat: loc.coordinate.latitude, lon: loc.coordinate.longitude))
                    }
                }
            }
        }
        return results
    }

    static func mapChinaWeatherIcon(_ desc: String) -> String {
        if desc.contains("雷") { return "⛈️" }
        if desc.contains("暴雪") || desc.contains("大雪") { return "❄️" }
        if desc.contains("雪") || desc.contains("冰粒") || desc.contains("雨夹雪") { return "🌨️" }
        if desc.contains("暴雨") || desc.contains("大雨") || desc.contains("中雨") || desc.contains("小雨") || desc.contains("冻雨") { return "🌧️" }
        if desc.contains("阵雨") || desc.contains("雨") { return "🌦️" }
        if desc.contains("雾") || desc.contains("霾") || desc.contains("沙") || desc.contains("尘") { return "🌫️" }
        if desc.contains("阴") { return "☁️" }
        if desc.contains("多云") { return "⛅️" }
        if desc.contains("晴") { return "☀️" }
        return "🌤️"
    }

    static func windPowerToKmh(_ power: String) -> Int {
        let digits = power.filter { $0.isNumber }
        guard let lvl = Int(digits) else { return 0 }
        switch lvl {
        case ...0: return 2
        case 1: return 5
        case 2: return 10
        case 3: return 16
        case 4: return 24
        case 5: return 34
        case 6: return 45
        default: return 56
        }
    }

    static func fetchTencentChinaWeather(province: String, city: String, county: String) async -> [String: Any]? {
        let p = province.trimmingCharacters(in: .whitespacesAndNewlines)
        let c = city.trimmingCharacters(in: .whitespacesAndNewlines)
        let d = county.trimmingCharacters(in: .whitespacesAndNewlines)
        if p.isEmpty && c.isEmpty { return nil }
        let encP = (p.isEmpty ? c : p).addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        let encC = (c.isEmpty ? p : c).addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        let encD = d.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        var urls: [String] = []
        if !d.isEmpty {
            urls.append("https://wis.qq.com/weather/common?source=pc&weather_type=observe|forecast_24h&province=\(encP)&city=\(encC)&county=\(encD)")
        }
        urls.append("https://wis.qq.com/weather/common?source=pc&weather_type=observe|forecast_24h&province=\(encP)&city=\(encC)")
        for u in urls {
            if let root = await getJSON(u),
               (root["status"] as? Int) == 200,
               let data = root["data"] as? [String: Any],
               let obs = data["observe"] as? [String: Any],
               let weather = obs["weather"] as? String, !weather.isEmpty,
               let degree = obs["degree"] as? String, !degree.isEmpty {
                return data
            }
        }
        return nil
    }

    static func fetch(target: SavedWeatherLocation = .auto) async -> HomeWeatherSnapshot? {
        var lat: Double?
        var lon: Double?
        var city = "本地"
        var cnProvince = ""
        var cnCity = ""
        var cnCounty = ""

        if !target.isAuto, let la = target.lat, let lo = target.lon {
            city = target.name
            lat = la
            lon = lo
        }

        if lat == nil || lon == nil, let loc = await LocationFixHelper.shared.requestLocation() {
            lat = loc.coordinate.latitude
            lon = loc.coordinate.longitude
            let geo = await reverseGeocode(loc)
            if !geo.isEmpty {
                city = geo
            }
        }

        // 1. 优先使用国内高精度 IP 定位接口
        if lat == nil || lon == nil,
           let root = await getJSON("https://ip9.com.cn/get"),
           (root["ret"] as? Int) == 200,
           let d = root["data"] as? [String: Any] {
            let la = (d["lat"] as? Double) ?? Double((d["lat"] as? String) ?? "")
            let lo = (d["lng"] as? Double) ?? Double((d["lng"] as? String) ?? "")
            if let la, let lo {
                lat = la
                lon = lo
                cnProvince = ((d["prov"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                cnCity = ((d["city"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                cnCounty = ((d["district"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                if !cnCity.isEmpty && !cnCounty.isEmpty && cnCity != cnCounty {
                    city = "\(cnCity) \(cnCounty)"
                } else if !cnCity.isEmpty {
                    city = cnCity
                } else if !cnProvince.isEmpty {
                    city = cnProvince
                }
            }
        }

        if (lat == nil || lon == nil),
           let obj = await getJSON("https://ipwho.is/?lang=zh-CN"),
           (obj["success"] as? Bool) ?? true,
           let la = obj["latitude"] as? Double,
           let lo = obj["longitude"] as? Double {
            lat = la
            lon = lo
            let c = (obj["city"] as? String) ?? ""
            let r = (obj["region"] as? String) ?? ""
            city = !c.isEmpty ? c : (!r.isEmpty ? r : "本地")
        }
        if lat == nil || lon == nil,
           let obj = await getJSON("https://ipapi.co/json/"),
           let la = obj["latitude"] as? Double,
           let lo = obj["longitude"] as? Double {
            lat = la
            lon = lo
            let c = (obj["city"] as? String) ?? ""
            let r = (obj["region"] as? String) ?? ""
            city = !c.isEmpty ? c : (!r.isEmpty ? r : "本地")
        }
        guard let la = lat, let lo = lon else { return nil }
        let inChina = (la >= 15.0 && la <= 55.0) && (lo >= 70.0 && lo <= 138.0)
        let needRev = (city == "本地" || !city.contains(" ")) || (inChina && (cnProvince.isEmpty || cnCity.isEmpty))
        if needRev, let rev = await getJSON("https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=\(la)&longitude=\(lo)&localityLanguage=zh") {
            let revProv = ((rev["principalSubdivision"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let revCity = ((rev["city"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let revDist = ((rev["locality"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if cnProvince.isEmpty && !revProv.isEmpty { cnProvince = revProv }
            if cnCity.isEmpty && !revCity.isEmpty { cnCity = revCity }
            if cnCounty.isEmpty && !revDist.isEmpty && revDist != revCity { cnCounty = revDist }
            if city == "本地" || !city.contains(" ") {
                if !revCity.isEmpty && !revDist.isEmpty && revCity != revDist {
                    city = "\(revCity) \(revDist)"
                } else if !revCity.isEmpty {
                    city = revCity
                } else if !revDist.isEmpty {
                    city = revDist
                }
            }
        }
        if inChina && cnCity.isEmpty && city != "本地" {
            let parts = city.split(separator: " ").map(String.init)
            if let first = parts.first { cnCity = first }
            if parts.count > 1 && cnCounty.isEmpty { cnCounty = parts[1] }
        }

        let urlStr = "https://api.open-meteo.com/v1/forecast?latitude=\(la)&longitude=\(lo)&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,surface_pressure,cloud_cover&hourly=temperature_2m,weather_code,precipitation_probability&daily=weather_code,temperature_2m_max,temperature_2m_min,apparent_temperature_max,apparent_temperature_min,precipitation_probability_max,precipitation_sum,wind_speed_10m_max,uv_index_max,sunrise,sunset&timezone=auto&forecast_days=15"
        guard let root = await getJSON(urlStr),
              let cur = root["current"] as? [String: Any],
              let daily = root["daily"] as? [String: Any],
              let dates = daily["time"] as? [String],
              let codes = daily["weather_code"] as? [Int],
              let maxs = daily["temperature_2m_max"] as? [Double],
              let mins = daily["temperature_2m_min"] as? [Double] else {
            return nil
        }
        let probs = (daily["precipitation_probability_max"] as? [Int]) ?? []
        let appMins = (daily["apparent_temperature_min"] as? [Double]) ?? []
        let appMaxs = (daily["apparent_temperature_max"] as? [Double]) ?? []
        let precipSums = (daily["precipitation_sum"] as? [Double]) ?? []
        let windMaxs = (daily["wind_speed_10m_max"] as? [Double]) ?? []
        let uvMaxs = (daily["uv_index_max"] as? [Double]) ?? []
        let sunrises = (daily["sunrise"] as? [String]) ?? []
        let sunsets = (daily["sunset"] as? [String]) ?? []
        let curCode = (cur["weather_code"] as? Int) ?? 0
        let (curIcon, curDesc) = mapWmo(curCode)
        var days: [HomeWeatherDay] = []
        for i in 0..<dates.count {
            let dStr = dates[i]
            let code = i < codes.count ? codes[i] : 0
            let (dIcon, dDesc) = mapWmo(code)
            let minV = i < mins.count ? Int(mins[i].rounded()) : 0
            let maxV = i < maxs.count ? Int(maxs[i].rounded()) : 0
            let prob = i < probs.count ? probs[i] : 0
            let aMin = i < appMins.count ? Int(appMins[i].rounded()) : minV
            let aMax = i < appMaxs.count ? Int(appMaxs[i].rounded()) : maxV
            let pMm = i < precipSums.count ? precipSums[i] : 0.0
            let wMax = i < windMaxs.count ? Int(windMaxs[i].rounded()) : 0
            let uv = i < uvMaxs.count ? uvMaxs[i] : 0.0
            let srRaw = i < sunrises.count ? sunrises[i] : ""
            let ssRaw = i < sunsets.count ? sunsets[i] : ""
            let sr = srRaw.split(separator: "T").last.map { String($0.prefix(5)) } ?? "--:--"
            let ss = ssRaw.split(separator: "T").last.map { String($0.prefix(5)) } ?? "--:--"
            days.append(HomeWeatherDay(
                id: dStr,
                dayLabel: dayLabel(dStr, index: i),
                icon: dIcon,
                desc: dDesc,
                minC: minV,
                maxC: maxV,
                precipProb: prob,
                apparentMinC: aMin,
                apparentMaxC: aMax,
                precipMm: pMm,
                windMaxKmh: wMax,
                uvMax: uv,
                sunrise: sr.isEmpty ? "--:--" : sr,
                sunset: ss.isEmpty ? "--:--" : ss
            ))
        }
        let curTimePrefix = String(((cur["time"] as? String) ?? "").prefix(13))
        var hours: [HomeWeatherHour] = []
        if let hourly = root["hourly"] as? [String: Any],
           let hTimes = hourly["time"] as? [String],
           let hTemps = hourly["temperature_2m"] as? [Double] {
            let hCodes = (hourly["weather_code"] as? [Int]) ?? []
            let hProbs = (hourly["precipitation_probability"] as? [Int]) ?? []
            var startIdx = 0
            if !curTimePrefix.isEmpty {
                if let found = hTimes.firstIndex(where: { String($0.prefix(13)) >= curTimePrefix }) {
                    startIdx = found
                }
            }
            let endIdx = min(hTimes.count, startIdx + 24)
            for i in startIdx..<endIdx {
                let tIso = hTimes[i]
                let hCode = i < hCodes.count ? hCodes[i] : 0
                let (hIcon, hDesc) = mapWmo(hCode)
                let tLabel: String = {
                    if i == startIdx { return "现在" }
                    if let tail = tIso.split(separator: "T").last {
                        return String(tail.prefix(5))
                    }
                    return "--:--"
                }()
                let tVal = i < hTemps.count ? Int(hTemps[i].rounded()) : 0
                let pVal = i < hProbs.count ? hProbs[i] : 0
                hours.append(HomeWeatherHour(
                    id: tIso,
                    timeLabel: tLabel,
                    icon: hIcon,
                    desc: hDesc,
                    tempC: tVal,
                    precipProb: pVal
                ))
            }
        }
        var snap = HomeWeatherSnapshot(
            city: city,
            tempC: Int(((cur["temperature_2m"] as? Double) ?? 0).rounded()),
            feelsLikeC: Int(((cur["apparent_temperature"] as? Double) ?? 0).rounded()),
            humidity: (cur["relative_humidity_2m"] as? Int) ?? 0,
            windKmh: Int(((cur["wind_speed_10m"] as? Double) ?? 0).rounded()),
            pressureHpa: Int(((cur["surface_pressure"] as? Double) ?? 1013).rounded()),
            cloudCover: (cur["cloud_cover"] as? Int) ?? 0,
            icon: curIcon,
            desc: curDesc,
            days: days,
            hours: hours
        )

        // 2. 中国大陆地区优先叠加中国气象局/腾讯天气实况与未来 7 天官方预报
        if inChina, let qqData = await fetchTencentChinaWeather(province: cnProvince, city: cnCity, county: cnCounty),
           let obs = qqData["observe"] as? [String: Any] {
            let qqTemp = Int((obs["degree"] as? String) ?? "") ?? snap.tempC
            let delta = qqTemp - snap.tempC
            let qqHumidity = Int((obs["humidity"] as? String) ?? "") ?? snap.humidity
            let qqPressure = Int((obs["pressure"] as? String) ?? "") ?? snap.pressureHpa
            let rawDesc = ((obs["weather"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let qqDesc = rawDesc.isEmpty ? snap.desc : rawDesc
            let qqIcon = mapChinaWeatherIcon(qqDesc)
            let qqWindVal = windPowerToKmh((obs["wind_power"] as? String) ?? "")
            let qqWind = qqWindVal > 0 ? qqWindVal : snap.windKmh

            var qqByDate: [String: [String: Any]] = [:]
            if let f24 = qqData["forecast_24h"] as? [String: Any] {
                for (_, val) in f24 {
                    if let item = val as? [String: Any],
                       let t = (item["time"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
                       !t.isEmpty {
                        qqByDate[t] = item
                    }
                }
            }
            let mergedDays = snap.days.map { d -> HomeWeatherDay in
                guard let qd = qqByDate[d.id] else { return d }
                let qRaw = ((qd["day_weather"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let qDesc = qRaw.isEmpty ? d.desc : qRaw
                let qMin = Int((qd["min_degree"] as? String) ?? "") ?? d.minC
                let qMax = Int((qd["max_degree"] as? String) ?? "") ?? d.maxC
                let qWind = windPowerToKmh((qd["day_wind_power"] as? String) ?? "")
                return HomeWeatherDay(
                    id: d.id,
                    dayLabel: d.dayLabel,
                    icon: mapChinaWeatherIcon(qDesc),
                    desc: qDesc,
                    minC: qMin,
                    maxC: qMax,
                    precipProb: d.precipProb,
                    apparentMinC: d.apparentMinC,
                    apparentMaxC: d.apparentMaxC,
                    precipMm: d.precipMm,
                    windMaxKmh: qWind > 0 ? qWind : d.windMaxKmh,
                    uvMax: d.uvMax,
                    sunrise: d.sunrise,
                    sunset: d.sunset
                )
            }
            let mergedHours = (snap.hours ?? []).enumerated().map { idx, h -> HomeWeatherHour in
                if idx == 0 {
                    return HomeWeatherHour(id: h.id, timeLabel: h.timeLabel, icon: qqIcon, desc: qqDesc, tempC: qqTemp, precipProb: h.precipProb)
                }
                return h
            }
            snap = HomeWeatherSnapshot(
                city: snap.city,
                tempC: qqTemp,
                feelsLikeC: snap.feelsLikeC + delta,
                humidity: qqHumidity,
                windKmh: qqWind,
                pressureHpa: qqPressure,
                cloudCover: snap.cloudCover,
                icon: qqIcon,
                desc: qqDesc,
                days: mergedDays,
                hours: mergedHours
            )
        }
        return snap
    }
}

private struct HomeWeatherForecastSheet: View {
    let weather: HomeWeatherSnapshot?
    let isLoading: Bool
    let locations: [SavedWeatherLocation]
    let selectedIndex: Int
    let onSelectLocation: (Int) -> Void
    let onAddLocation: (HomeWeatherFetcher.WeatherLocationCandidate) -> Void
    let onRemoveLocation: (Int) -> Void
    let onMoveLocation: (Int, Int) -> Void
    let onRefresh: () -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var showLocationPicker = false
    @State private var searchQuery = ""
    @State private var isSearching = false
    @State private var hasSearched = false
    @State private var searchResults: [HomeWeatherFetcher.WeatherLocationCandidate] = []
    @State private var expandedDayId: String? = nil
    @State private var draggingLocId: String? = nil

    private func runDistrictSearch() {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty, !isSearching else { return }
        isSearching = true
        hasSearched = true
        Task {
            let found = await HomeWeatherFetcher.searchDistricts(q)
            await MainActor.run {
                searchResults = found
                isSearching = false
            }
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if showLocationPicker {
                        VStack(alignment: .leading, spacing: 10) {
                            HStack(spacing: 8) {
                                TextField("输入城市或区县（如 玄武区、朝阳区）", text: $searchQuery)
                                    .textFieldStyle(.roundedBorder)
                                    .submitLabel(.search)
                                    .onSubmit { runDistrictSearch() }
                                Button("搜索") {
                                    runDistrictSearch()
                                }
                                .buttonStyle(.borderedProminent)
                                .disabled(isSearching || searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                            }

                            if !locations.isEmpty {
                                Text("已添加地区（长按拖动可调序，首页同步）")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                                ScrollView(.horizontal, showsIndicators: false) {
                                    HStack(spacing: 6) {
                                        ForEach(Array(locations.enumerated()), id: \.element.id) { idx, loc in
                                            let isSel = idx == selectedIndex
                                            HStack(spacing: 4) {
                                                Button {
                                                    onSelectLocation(idx)
                                                    showLocationPicker = false
                                                } label: {
                                                    HStack(spacing: 4) {
                                                        if loc.isAuto {
                                                            Image(systemName: "location.fill")
                                                                .font(.system(size: 11))
                                                        }
                                                        Text(loc.name)
                                                            .font(.system(size: 12.5, weight: isSel ? .semibold : .regular))
                                                            .lineLimit(1)
                                                    }
                                                }
                                                .buttonStyle(.plain)
                                                if !loc.isAuto {
                                                    Button {
                                                        onRemoveLocation(idx)
                                                    } label: {
                                                        Image(systemName: "xmark.circle.fill")
                                                            .font(.system(size: 13))
                                                            .foregroundColor(isSel ? .white.opacity(0.85) : .secondary)
                                                    }
                                                    .buttonStyle(.plain)
                                                }
                                            }
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 6)
                                            .background(isSel ? Color.accentColor : Color(.tertiarySystemGroupedBackground))
                                            .foregroundColor(isSel ? .white : .primary)
                                            .clipShape(Capsule())
                                            .opacity(draggingLocId == loc.id ? 0.5 : 1.0)
                                            .onDrag {
                                                draggingLocId = loc.id
                                                return NSItemProvider(object: loc.id as NSString)
                                            }
                                            .onDrop(of: [.text], delegate: WeatherLocationDropDelegate(
                                                targetId: loc.id,
                                                locations: locations,
                                                draggingId: $draggingLocId,
                                                onMove: onMoveLocation
                                            ))
                                        }
                                    }
                                    .animation(.spring(response: 0.25, dampingFraction: 0.8), value: locations.map(\.id))
                                }
                            }

                            if isSearching {
                                Text("正在搜索区县...")
                                    .font(.system(size: 12.5))
                                    .foregroundColor(.secondary)
                            } else if hasSearched && searchResults.isEmpty {
                                Text("未找到匹配地区，请尝试输入完整城市或区县名称")
                                    .font(.system(size: 12.5))
                                    .foregroundColor(.secondary)
                            } else if !searchResults.isEmpty {
                                VStack(spacing: 6) {
                                    ForEach(searchResults) { cand in
                                        Button {
                                            onAddLocation(cand)
                                            showLocationPicker = false
                                        } label: {
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(cand.displayName)
                                                    .font(.system(size: 13.5, weight: .semibold))
                                                    .foregroundColor(.primary)
                                                if !cand.subtitle.isEmpty {
                                                    Text(cand.subtitle)
                                                        .font(.system(size: 11.5))
                                                        .foregroundColor(.secondary)
                                                        .lineLimit(1)
                                                }
                                            }
                                            .frame(maxWidth: .infinity, alignment: .leading)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 8)
                                            .background(Color(.tertiarySystemGroupedBackground))
                                            .clipShape(RoundedRectangle(cornerRadius: 8))
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                        }
                        .padding(12)
                        .background(Color(.secondarySystemGroupedBackground))
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                    }

                    if let w = weather {
                        let today = w.days.first
                        VStack(alignment: .leading, spacing: 6) {
                            HStack {
                                HStack(spacing: 10) {
                                    Text(w.icon).font(.system(size: 36))
                                    Text("\(w.tempC)°C").font(.system(size: 30, weight: .bold))
                                    Text(w.desc).font(.system(size: 16)).foregroundColor(.secondary)
                                }
                                Spacer()
                                if let t = today {
                                    Text("今日 \(t.minC)~\(t.maxC)°C")
                                        .font(.system(size: 13, weight: .semibold))
                                        .foregroundColor(.accentColor)
                                }
                            }
                            Text("体感 \(w.feelsLikeC)°C · 湿度 \(w.humidity)% · 风速 \(w.windKmh) km/h")
                                .font(.system(size: 12.5))
                                .foregroundColor(.secondary)
                            if let t = today {
                                Text("紫外线 UV \(String(format: "%.1f", t.uvMax)) · 降水 \(t.precipProb)% (\(String(format: "%.1f", t.precipMm)) mm)")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                                Text("气压 \(w.pressureHpa) hPa · 云量 \(w.cloudCover)% · 日出 \(t.sunrise) / 日落 \(t.sunset)")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(14)
                        .background(Color.accentColor.opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 14))

                        if CLLocationManager().authorizationStatus == .denied || CLLocationManager().authorizationStatus == .restricted {
                            HStack(spacing: 8) {
                                Image(systemName: "location.slash.fill")
                                    .font(.system(size: 12.5))
                                    .foregroundColor(.orange)
                                Text("未开启系统定位，当前为网络 IP 估算位置")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                                Spacer()
                                Button("去设置") {
                                    if let url = URL(string: UIApplication.openSettingsURLString) {
                                        UIApplication.shared.open(url)
                                    }
                                }
                                .font(.system(size: 12, weight: .semibold))
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(Color.orange.opacity(0.10))
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                        }

                        if let hours = w.hours, !hours.isEmpty {
                            Text("24 小时预报")
                                .font(.system(size: 14, weight: .semibold))

                            ScrollView(.horizontal, showsIndicators: false) {
                                LazyHStack(spacing: 6) {
                                    ForEach(hours) { h in
                                        let isNow = h.timeLabel == "现在"
                                        VStack(spacing: 5) {
                                            Text(h.timeLabel)
                                                .font(.system(size: 11.5, weight: isNow ? .bold : .medium))
                                                .foregroundColor(isNow ? .accentColor : .secondary)
                                                .lineLimit(1)
                                            Text(h.icon)
                                                .font(.system(size: 20))
                                            Text("\(h.precipProb)%")
                                                .font(.system(size: 10, weight: .medium))
                                                .foregroundColor(h.precipProb >= 15 ? .accentColor : .secondary.opacity(0.75))
                                                .lineLimit(1)
                                            Text("\(h.tempC)°")
                                                .font(.system(size: 13.5, weight: .semibold))
                                                .lineLimit(1)
                                        }
                                        .frame(width: 54)
                                        .padding(.vertical, 8)
                                        .background(isNow ? Color.accentColor.opacity(0.14) : Color.clear)
                                        .clipShape(RoundedRectangle(cornerRadius: 10))
                                    }
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 8)
                            }
                            .background(Color.primary.opacity(0.06))
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                            .overlay(
                                RoundedRectangle(cornerRadius: 14)
                                    .stroke(Color.primary.opacity(0.12), lineWidth: 0.8)
                            )
                        }

                        Text("最近 15 天预报")
                            .font(.system(size: 14, weight: .semibold))

                        VStack(spacing: 8) {
                            ForEach(w.days) { day in
                                let isExp = expandedDayId == day.id
                                Button {
                                    withAnimation(.easeInOut(duration: 0.2)) {
                                        expandedDayId = isExp ? nil : day.id
                                    }
                                } label: {
                                    VStack(alignment: .leading, spacing: 6) {
                                        HStack {
                                            Text(day.dayLabel)
                                                .font(.system(size: 13, weight: .medium))
                                                .foregroundColor(.primary)
                                                .frame(width: 72, alignment: .leading)
                                            HStack(spacing: 6) {
                                                Text(day.icon).font(.system(size: 16))
                                                Text(day.desc)
                                                    .font(.system(size: 13))
                                                    .foregroundColor(.primary)
                                                    .lineLimit(1)
                                                if day.precipProb >= 20 {
                                                    Text("\(day.precipProb)%")
                                                        .font(.system(size: 11.5))
                                                        .foregroundColor(.accentColor)
                                                }
                                            }
                                            Spacer()
                                            HStack(spacing: 4) {
                                                Text("\(day.minC)° ~ \(day.maxC)°C")
                                                    .font(.system(size: 13, weight: .semibold))
                                                    .foregroundColor(.primary)
                                                Image(systemName: isExp ? "chevron.up" : "chevron.down")
                                                    .font(.system(size: 10.5, weight: .semibold))
                                                    .foregroundColor(.secondary)
                                            }
                                        }

                                        if isExp {
                                            VStack(alignment: .leading, spacing: 3) {
                                                Text("体感 \(day.apparentMinC)~\(day.apparentMaxC)°C · 紫外线 UV \(String(format: "%.1f", day.uvMax))")
                                                    .font(.system(size: 11.5))
                                                    .foregroundColor(.secondary)
                                                Text("最大风速 \(day.windMaxKmh) km/h · 降水 \(day.precipProb)% (\(String(format: "%.1f", day.precipMm)) mm)")
                                                    .font(.system(size: 11.5))
                                                    .foregroundColor(.secondary)
                                                Text("日出 \(day.sunrise) · 日落 \(day.sunset)")
                                                    .font(.system(size: 11.5))
                                                    .foregroundColor(.secondary)
                                            }
                                            .frame(maxWidth: .infinity, alignment: .leading)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 7)
                                            .background(Color(.tertiarySystemGroupedBackground))
                                            .clipShape(RoundedRectangle(cornerRadius: 8))
                                        }
                                    }
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 9)
                                    .background(Color(.secondarySystemGroupedBackground))
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    } else {
                        Text(isLoading ? "正在获取当前位置天气..." : "暂未获取到天气信息，请点击右上角刷新重试")
                            .font(.system(size: 14))
                            .foregroundColor(.secondary)
                            .frame(maxWidth: .infinity, alignment: .center)
                            .padding(.vertical, 36)
                    }
                }
                .padding(16)
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .principal) {
                    Button {
                        withAnimation(.easeInOut(duration: 0.2)) {
                            showLocationPicker.toggle()
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "location.fill")
                                .font(.system(size: 12))
                                .foregroundColor(.accentColor)
                            Text(weather != nil ? weather!.city : "当地天气")
                                .font(.system(size: 16, weight: .semibold))
                                .foregroundColor(.primary)
                                .lineLimit(1)
                            Image(systemName: "chevron.down")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundColor(.secondary)
                        }
                    }
                    .buttonStyle(.plain)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(isLoading ? "刷新中..." : "刷新") { onRefresh() }
                        .disabled(isLoading)
                }
            }
        }
    }
}

private struct HomeLocatingPulseLabel: View {
    @State private var pulse = false

    var body: some View {
        HStack(spacing: 4) {
            Image(systemName: "location.fill")
                .font(.system(size: 11))
                .foregroundColor(.accentColor)
            Text("正在获取当前位置")
                .font(.system(size: 12.5))
                .foregroundColor(.secondary)
                .lineLimit(1)
        }
        .opacity(pulse ? 0.38 : 1.0)
        .onAppear {
            withAnimation(.easeInOut(duration: 0.85).repeatForever(autoreverses: true)) {
                pulse = true
            }
        }
    }
}

private struct WeatherLocationDropDelegate: DropDelegate {
    let targetId: String
    let locations: [SavedWeatherLocation]
    @Binding var draggingId: String?
    let onMove: (Int, Int) -> Void

    func dropEntered(info: DropInfo) {
        guard let dragId = draggingId,
              dragId != targetId,
              let fromIdx = locations.firstIndex(where: { $0.id == dragId }),
              let toIdx = locations.firstIndex(where: { $0.id == targetId }) else { return }
        withAnimation(.spring(response: 0.25, dampingFraction: 0.8)) {
            onMove(fromIdx, toIdx)
        }
    }

    func dropUpdated(info: DropInfo) -> DropProposal? {
        DropProposal(operation: .move)
    }

    func performDrop(info: DropInfo) -> Bool {
        draggingId = nil
        return true
    }
}
