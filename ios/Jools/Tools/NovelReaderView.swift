import SwiftUI
import UIKit

struct NovelReaderView: View {
    let initialBookTitle: String
    let initialChapter: NovelChapterData
    let initialToc: [LegadoTocChapter]
    let initialSource: LegadoBookSource?
    let onOpenWebPage: ((String) -> Void)?
    let onWebViewLoadChapter: ((String?, String?, @escaping (NovelChapterData?, [LegadoTocChapter]) -> Void) -> Void)?
    let onWebViewLoadToc: ((String?, @escaping ([LegadoTocChapter]) -> Void) -> Void)?
    let onClose: () -> Void
    let onOpenBookshelf: () -> Void

    @State private var bookTitle: String
    @State private var chapter: NovelChapterData
    @Environment(\.colorScheme) private var systemColorScheme
    @State private var fontSize: CGFloat = NovelReaderManager.shared.getFontSize()
    @State private var lightThemePref: NovelReaderTheme = NovelReaderManager.shared.getTheme()
    @State private var followSystemTheme: Bool = NovelReaderManager.shared.isFollowSystemTheme()
    @State private var turnMode: NovelPageTurnMode = NovelReaderManager.shared.getPageTurnMode()
    @State private var showSettingsSheet = false

    private var readerTheme: NovelReaderTheme {
        (followSystemTheme && systemColorScheme == .dark) ? .dark : lightThemePref
    }
    @State private var showControls = false
    @State private var isLoadingChapter = false
    @State private var isFavorite = false

    @State private var tocList: [LegadoTocChapter]
    @State private var tocAscending: Bool = true
    @State private var isLoadingToc = false
    @State private var triedExpandTocForKey = ""
    @State private var showTocSheet = false
    @State private var expandedTocGroups: Set<Int> = []
    @State private var currentPage = 0
    @State private var dragX: CGFloat = 0
    @State private var showCacheSheet = false
    @State private var isCaching = false
    @State private var cacheProgressText = ""
    @State private var cacheCountInput = "50"
    @State private var toastText: String?
    @StateObject private var ttsPlayer = NovelTtsPlayer()
    @State private var showCustomTtsApi = false
    @State private var customTtsUrlInput = ""
    @State private var customTtsKeyInput = ""
    @State private var showTtsSheet = false
    @State private var ttsTimerOption: NovelTtsTimerOption = .none
    @State private var ttsRemainingSec: Int = 0
    @State private var ttsCountdownTask: Task<Void, Never>? = nil

    init(
        initialBookTitle: String,
        initialChapter: NovelChapterData,
        initialToc: [LegadoTocChapter] = [],
        initialSource: LegadoBookSource? = nil,
        onOpenWebPage: ((String) -> Void)? = nil,
        onWebViewLoadChapter: ((String?, String?, @escaping (NovelChapterData?, [LegadoTocChapter]) -> Void) -> Void)? = nil,
        onWebViewLoadToc: ((String?, @escaping ([LegadoTocChapter]) -> Void) -> Void)? = nil,
        onClose: @escaping () -> Void,
        onOpenBookshelf: @escaping () -> Void
    ) {
        self.initialBookTitle = initialBookTitle
        self.initialChapter = initialChapter
        self.initialToc = initialToc
        self.initialSource = initialSource
        self.onOpenWebPage = onOpenWebPage
        self.onWebViewLoadChapter = onWebViewLoadChapter
        self.onWebViewLoadToc = onWebViewLoadToc
        self.onClose = onClose
        self.onOpenBookshelf = onOpenBookshelf
        _bookTitle = State(initialValue: initialBookTitle)
        _chapter = State(initialValue: initialChapter)
        _tocList = State(initialValue: NovelReaderManager.shared.normalizeTocAscending(initialToc))
    }

    var body: some View {
        ZStack {
            readerTheme.bgColor.ignoresSafeArea()

            VStack(spacing: 0) {
                HStack {
                    Text(chapter.title)
                        .font(.system(size: 12))
                        .foregroundColor(readerTheme.subFgColor)
                        .lineLimit(1)
                    Spacer()
                    Text(bookTitle)
                        .font(.system(size: 11.5))
                        .foregroundColor(readerTheme.subFgColor.opacity(0.75))
                        .lineLimit(1)
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 8)

                GeometryReader { geo in
                    let pages = paginateChapter(
                        title: chapter.title,
                        paragraphs: chapter.paragraphs,
                        fontSize: fontSize,
                        size: CGSize(width: max(200, geo.size.width - 40), height: max(200, geo.size.height - 16))
                    )
                    readerContent(pages: pages, width: geo.size.width)
                }
                .padding(.horizontal, 20)
            }

            if isLoadingChapter {
                Color.black.opacity(0.25).ignoresSafeArea()
                HStack(spacing: 12) {
                    ProgressView()
                    Text("正在加载章节...")
                        .font(.system(size: 14))
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 14)
                .background(.regularMaterial)
                .clipShape(RoundedRectangle(cornerRadius: 14))
            }

            if showControls {
                controlsOverlay
            }
        }
        .onAppear {
            let id = NovelReaderManager.shared.makeBookId(bookTitle: bookTitle, url: chapter.url)
            isFavorite = NovelReaderManager.shared.isFavorite(bookId: id)
            NovelReaderManager.shared.updateReadingProgress(bookTitle: bookTitle, chapter: chapter)
        }
        .overlay(alignment: .bottom) {
            if ttsPlayer.isActive && !showControls {
                ttsMiniPlayerBar
                    .padding(.horizontal, 16)
                    .padding(.bottom, 16)
            }
        }
        .sheet(isPresented: $showTtsSheet) {
            ttsSheetView
        }
        .onAppear {
            if initialSource == nil && chapter.url.hasPrefix("http") &&
                (tocList.isEmpty || NovelReaderManager.shared.looksTruncatedToc(tocList, currentChapterUrl: chapter.url)) {
                ensureTocLoaded()
            }
            customTtsUrlInput = ttsPlayer.customApiUrl
            customTtsKeyInput = ttsPlayer.customApiKey
            ttsPlayer.onError = { msg in
                toastText = msg
            }
            ttsPlayer.onChapterFinished = {
                if ttsTimerOption == .chapterEnd {
                    ttsPlayer.stop()
                    toastText = "本章朗读完毕，已定时停止"
                } else if chapter.nextUrl != nil || onWebViewLoadChapter != nil || !tocList.isEmpty {
                    loadChapter(url: chapter.nextUrl, direction: "next")
                } else {
                    ttsPlayer.stop()
                    toastText = "已到最后一章，听书结束"
                }
            }
        }
        .onDisappear {
            ttsCountdownTask?.cancel()
            ttsPlayer.stop()
        }
        .onChange(of: chapter.url) { _ in
            if ttsPlayer.isActive {
                ttsPlayer.updateChapterAndPlay(chapterTitle: chapter.title, bodyParagraphs: chapter.paragraphs)
            }
            currentPage = 0
            let id = NovelReaderManager.shared.makeBookId(bookTitle: bookTitle, url: chapter.url)
            isFavorite = NovelReaderManager.shared.isFavorite(bookId: id)
            NovelReaderManager.shared.updateReadingProgress(bookTitle: bookTitle, chapter: chapter)
        }
        .sheet(isPresented: $showSettingsSheet) {
            readerSettingsSheet
        }
        .sheet(isPresented: $showTocSheet) {
            tocSheet
        }
        .sheet(isPresented: $showCacheSheet) {
            cacheSheet
        }
        .alert(toastText ?? "", isPresented: Binding(get: { toastText != nil }, set: { if !$0 { toastText = nil } })) {
            Button("确定", role: .cancel) {}
        }
    }

    private var hasChapterTitle: Bool {
        !chapter.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    private var ttsTitleOffset: Int {
        hasChapterTitle ? 1 : 0
    }

    private var activeTtsSegment: String? {
        guard ttsPlayer.isActive else { return nil }
        let idx = ttsPlayer.currentParagraphIndex
        if hasChapterTitle && idx == 0 { return chapter.title }
        let pIdx = idx - ttsTitleOffset
        guard pIdx >= 0 && pIdx < chapter.paragraphs.count else { return nil }
        return chapter.paragraphs[pIdx]
    }

    private var ttsHighlightColor: Color {
        Color.accentColor.opacity(0.22)
    }

    private func findPageForTtsSegment(pages: [String], segment: String?) -> Int? {
        guard let raw = segment?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty, !pages.isEmpty else { return nil }
        if let exact = pages.firstIndex(where: { $0.contains(raw) }) { return exact }
        if raw.count > 14 {
            let probe = String(raw.prefix(14))
            if let partial = pages.firstIndex(where: { $0.contains(probe) }) { return partial }
        }
        return nil
    }

    private func highlightedText(_ pageText: String) -> Text {
        guard let raw = activeTtsSegment?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty, !pageText.isEmpty else {
            return Text(pageText)
        }
        var matchRange = pageText.range(of: raw)
        if matchRange == nil && raw.count > 14 {
            let probe = String(raw.prefix(14))
            if let pRange = pageText.range(of: probe) {
                if let nlRange = pageText.range(of: "\n\n", range: pRange.lowerBound..<pageText.endIndex) {
                    matchRange = pRange.lowerBound..<nlRange.lowerBound
                } else {
                    matchRange = pRange.lowerBound..<pageText.endIndex
                }
            }
        }
        guard let range = matchRange else { return Text(pageText) }
        var attr = AttributedString(pageText)
        if let aStart = AttributedString.Index(range.lowerBound, within: attr),
           let aEnd = AttributedString.Index(range.upperBound, within: attr) {
            attr[aStart..<aEnd].backgroundColor = ttsHighlightColor
        }
        return Text(attr)
    }

    @ViewBuilder
    private func readerContent(pages: [String], width: CGFloat) -> some View {
        switch turnMode {
        case .vertical:
            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 14) {
                        let isTitleSpeaking = ttsPlayer.isActive && hasChapterTitle && ttsPlayer.currentParagraphIndex == 0
                        Text(chapter.title)
                            .font(.system(size: fontSize + 4, weight: .bold))
                            .foregroundColor(readerTheme.fgColor)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, isTitleSpeaking ? 6 : 0)
                            .padding(.vertical, isTitleSpeaking ? 4 : 0)
                            .background(isTitleSpeaking ? ttsHighlightColor : Color.clear)
                            .clipShape(RoundedRectangle(cornerRadius: 8))
                            .padding(.bottom, 6)
                            .contentShape(Rectangle())
                            .onTapGesture {
                                if ttsPlayer.isActive && hasChapterTitle {
                                    ttsPlayer.jumpToParagraph(index: 0, autoPlay: true)
                                } else {
                                    withAnimation(.easeInOut(duration: 0.18)) { showControls.toggle() }
                                }
                            }
                            .id(0)
                        ForEach(Array(chapter.paragraphs.enumerated()), id: \.offset) { paraIdx, para in
                            let segIdx = paraIdx + ttsTitleOffset
                            let isSpeaking = ttsPlayer.isActive && ttsPlayer.currentParagraphIndex == segIdx
                            Text("　　\(para)")
                                .font(.system(size: fontSize))
                                .lineSpacing(fontSize * 0.55)
                                .foregroundColor(readerTheme.fgColor)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(.horizontal, isSpeaking ? 6 : 0)
                                .padding(.vertical, isSpeaking ? 3 : 0)
                                .background(isSpeaking ? ttsHighlightColor : Color.clear)
                                .clipShape(RoundedRectangle(cornerRadius: 8))
                                .contentShape(Rectangle())
                                .onTapGesture {
                                    if ttsPlayer.isActive {
                                        ttsPlayer.jumpToParagraph(index: segIdx, autoPlay: true)
                                    } else {
                                        withAnimation(.easeInOut(duration: 0.18)) { showControls.toggle() }
                                    }
                                }
                                .id(segIdx)
                        }
                    HStack {
                        Button("上一章") { loadChapter(url: chapter.prevUrl, direction: "prev") }
                            .disabled(chapter.prevUrl == nil && onWebViewLoadChapter == nil)
                        Spacer()
                        Button("下一章") { loadChapter(url: chapter.nextUrl, direction: "next") }
                            .disabled(chapter.nextUrl == nil && onWebViewLoadChapter == nil)
                    }
                        .padding(.vertical, 20)
                    }
                    .padding(.vertical, 8)
                }
                .onChange(of: ttsPlayer.currentParagraphIndex) { newIdx in
                    if ttsPlayer.isActive {
                        withAnimation(.easeInOut(duration: 0.25)) {
                            proxy.scrollTo(newIdx, anchor: .center)
                        }
                    }
                }
            }
            .contentShape(Rectangle())
            .onTapGesture {
                withAnimation(.easeInOut(duration: 0.18)) { showControls.toggle() }
            }
            .simultaneousGesture(
                DragGesture(minimumDistance: 30)
                    .onEnded { value in
                        if value.translation.width < -70 && abs(value.translation.width) > abs(value.translation.height) {
                            loadChapter(url: chapter.nextUrl, direction: "next")
                        } else if value.translation.width > 70 && abs(value.translation.width) > abs(value.translation.height) {
                            loadChapter(url: chapter.prevUrl, direction: "prev")
                        }
                    }
            )

        case .horizontal:
            ZStack(alignment: .bottomTrailing) {
                TabView(selection: $currentPage) {
                    ForEach(Array(pages.enumerated()), id: \.offset) { idx, pageText in
                        highlightedText(pageText)
                            .font(.system(size: fontSize))
                            .lineSpacing(fontSize * 0.55)
                            .foregroundColor(readerTheme.fgColor)
                            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                            .contentShape(Rectangle())
                            .onTapGesture { location in
                                if location.x < width * 0.28 {
                                    if currentPage > 0 { withAnimation { currentPage -= 1 } }
                                    else { loadChapter(url: chapter.prevUrl, direction: "prev") }
                                } else if location.x > width * 0.72 {
                                    if currentPage < pages.count - 1 { withAnimation { currentPage += 1 } }
                                    else { loadChapter(url: chapter.nextUrl, direction: "next") }
                                } else {
                                    withAnimation(.easeInOut(duration: 0.18)) { showControls.toggle() }
                                }
                            }
                            .tag(idx)
                    }
                }
                .tabViewStyle(.page(indexDisplayMode: .never))
                .onChange(of: ttsPlayer.currentParagraphIndex) { _ in
                    if ttsPlayer.isActive, let target = findPageForTtsSegment(pages: pages, segment: activeTtsSegment), target != currentPage {
                        withAnimation(.easeInOut(duration: 0.2)) { currentPage = target }
                    }
                }
                .simultaneousGesture(
                    DragGesture(minimumDistance: 24)
                        .onEnded { value in
                            if abs(value.translation.width) > abs(value.translation.height) {
                                if currentPage >= max(0, pages.count - 1) && value.translation.width < -55 {
                                    loadChapter(url: chapter.nextUrl, direction: "next")
                                } else if currentPage <= 0 && value.translation.width > 55 {
                                    loadChapter(url: chapter.prevUrl, direction: "prev")
                                }
                            }
                        }
                )

                Text("\(min(currentPage + 1, max(1, pages.count))) / \(max(1, pages.count))")
                    .font(.system(size: 11))
                    .foregroundColor(readerTheme.subFgColor)
                    .padding(.bottom, 4)
            }

        case .simulation:
            let safeIdx = min(max(0, currentPage), max(0, pages.count - 1))
            let progress = min(1, abs(dragX) / max(1, width))
            let underlying = dragX < 0 && safeIdx < pages.count - 1
                ? pages[safeIdx + 1]
                : (dragX > 0 && safeIdx > 0 ? pages[safeIdx - 1] : pages[safeIdx])

            ZStack(alignment: .bottomTrailing) {
                readerTheme.bgColor
                highlightedText(underlying)
                    .font(.system(size: fontSize))
                    .lineSpacing(fontSize * 0.55)
                    .foregroundColor(readerTheme.fgColor)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)

                ZStack(alignment: .trailing) {
                    readerTheme.bgColor
                    highlightedText(pages[safeIdx])
                        .font(.system(size: fontSize))
                        .lineSpacing(fontSize * 0.55)
                        .foregroundColor(readerTheme.fgColor)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)

                    if progress > 0.02 {
                        LinearGradient(
                            colors: [.clear, .black.opacity(0.22 * progress)],
                            startPoint: .leading,
                            endPoint: .trailing
                        )
                        .frame(width: 18)
                    }
                }
                .offset(x: dragX)
                .rotation3DEffect(
                    .degrees(dragX < 0 ? -Double(progress) * 10.0 : Double(progress) * 6.0),
                    axis: (x: 0, y: 1, z: 0)
                )
                .shadow(color: .black.opacity(0.2 * progress), radius: 8, x: -4)
                .contentShape(Rectangle())
                .onTapGesture { location in
                    if location.x < width * 0.28 {
                        goPrevSimulated(total: pages.count)
                    } else if location.x > width * 0.72 {
                        goNextSimulated(total: pages.count, width: width)
                    } else {
                        withAnimation(.easeInOut(duration: 0.18)) { showControls.toggle() }
                    }
                }
                .gesture(
                    DragGesture()
                        .onChanged { value in
                            dragX = min(width * 0.35, max(-width, value.translation.width))
                        }
                        .onEnded { value in
                            if value.translation.width < -width * 0.2 {
                                goNextSimulated(total: pages.count, width: width)
                            } else if value.translation.width > width * 0.2 {
                                withAnimation(.easeOut(duration: 0.16)) { dragX = 0 }
                                goPrevSimulated(total: pages.count)
                            } else {
                                withAnimation(.easeOut(duration: 0.18)) { dragX = 0 }
                            }
                        }
                )

                Text("\(safeIdx + 1) / \(max(1, pages.count)) · 模拟翻页")
                    .font(.system(size: 11))
                    .foregroundColor(readerTheme.subFgColor)
                    .padding(.bottom, 4)
            }
            .onChange(of: ttsPlayer.currentParagraphIndex) { _ in
                if ttsPlayer.isActive, let target = findPageForTtsSegment(pages: pages, segment: activeTtsSegment), target != currentPage {
                    currentPage = target
                }
            }
        }
    }

    private func goNextSimulated(total: Int, width: CGFloat) {
        if currentPage < total - 1 {
            withAnimation(.easeOut(duration: 0.22)) { dragX = -width }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.22) {
                currentPage += 1
                dragX = 0
            }
        } else {
            withAnimation(.easeOut(duration: 0.15)) { dragX = 0 }
            loadChapter(url: chapter.nextUrl, direction: "next")
        }
    }

    private func goPrevSimulated(total: Int) {
        if currentPage > 0 {
            withAnimation(.easeOut(duration: 0.2)) {
                currentPage -= 1
                dragX = 0
            }
        } else {
            loadChapter(url: chapter.prevUrl, direction: "prev")
        }
    }

    private func normalizeChapterUrl(_ u: String?) -> String {
        guard let u = u, !u.isEmpty else { return "" }
        let noHash = u.components(separatedBy: "#").first ?? u
        let noQuery = noHash.components(separatedBy: "?").first ?? noHash
        return noQuery.hasSuffix("/") ? String(noQuery.dropLast()) : noQuery
    }

    private func findTocIndex(in list: [LegadoTocChapter], url: String) -> Int? {
        if let exact = list.firstIndex(where: { $0.url == url }) { return exact }
        let norm = normalizeChapterUrl(url)
        guard !norm.isEmpty else { return nil }
        return list.firstIndex(where: { normalizeChapterUrl($0.url) == norm })
    }

    private func applyTocNeighbors(_ ch: NovelChapterData, list: [LegadoTocChapter]) -> NovelChapterData {
        guard !list.isEmpty, let idx = findTocIndex(in: list, url: ch.url) else { return ch }
        let p = (ch.prevUrl?.isEmpty == false) ? ch.prevUrl : (idx > 0 ? list[idx - 1].url : nil)
        let n = (ch.nextUrl?.isEmpty == false) ? ch.nextUrl : (idx + 1 < list.count ? list[idx + 1].url : nil)
        if p != ch.prevUrl || n != ch.nextUrl {
            return NovelChapterData(url: ch.url, title: ch.title, paragraphs: ch.paragraphs, prevUrl: p, nextUrl: n, tocUrl: ch.tocUrl)
        }
        return ch
    }

    private func isBetterToc(_ candidate: [LegadoTocChapter], than current: [LegadoTocChapter]) -> Bool {
        if candidate.isEmpty { return false }
        if current.isEmpty { return true }
        if candidate.count > current.count { return true }
        let candFirst = candidate.prefix(5).compactMap { NovelReaderManager.shared.extractChapterNumber(from: $0.title) }.first
        let curFirst = current.prefix(5).compactMap { NovelReaderManager.shared.extractChapterNumber(from: $0.title) }.first
        if let cf = candFirst, let uf = curFirst, cf < uf, candidate.count >= current.count { return true }
        let curHas = findTocIndex(in: current, url: chapter.url) != nil
        let candHas = findTocIndex(in: candidate, url: chapter.url) != nil
        if !curHas && candHas && candidate.count >= current.count { return true }
        return false
    }

    private func ensureTocLoaded(force: Bool = false) {
        guard !isLoadingToc else { return }
        var candidates: [String] = []
        if let t = chapter.tocUrl, !t.isEmpty { candidates.append(t) }
        if let p = NovelReaderManager.shared.deriveParentTocUrl(chapterUrl: chapter.url), !candidates.contains(p) { candidates.append(p) }
        if chapter.url.hasPrefix("http"), !candidates.contains(chapter.url) { candidates.append(chapter.url) }
        guard !candidates.isEmpty || onWebViewLoadToc != nil else { return }
        let expandKey = (candidates.first?.isEmpty == false) ? candidates.first! : chapter.url
        let truncated = NovelReaderManager.shared.looksTruncatedToc(tocList, currentChapterUrl: chapter.url)
        if !force && !tocList.isEmpty && (!truncated || triedExpandTocForKey == expandKey) { return }
        if !force && truncated { triedExpandTocForKey = expandKey }
        isLoadingToc = true
        Task {
            var loaded: [LegadoTocChapter] = []
            for u in candidates {
                if let source = initialSource {
                    loaded = await LegadoBookSourceManager.shared.fetchToc(source: source, bookUrl: u)
                } else {
                    let firstTry = await NovelReaderManager.shared.fetchToc(tocUrl: u, currentChapterUrl: chapter.url)
                    loaded = firstTry.isEmpty ? await LegadoBookSourceManager.shared.fetchTocFallback(tocUrl: u) : firstTry
                }
                if loaded.count >= 2 && !NovelReaderManager.shared.looksTruncatedToc(loaded, currentChapterUrl: chapter.url) { break }
            }
            var best = tocList
            if !loaded.isEmpty {
                let normalized = NovelReaderManager.shared.normalizeTocAscending(loaded)
                if isBetterToc(normalized, than: best) || (force && best.isEmpty) {
                    best = normalized
                    tocList = normalized
                    chapter = applyTocNeighbors(chapter, list: normalized)
                }
            }
            let stillIncomplete = best.isEmpty || NovelReaderManager.shared.looksTruncatedToc(best, currentChapterUrl: chapter.url)
            if (force || stillIncomplete), let wvTocLoader = onWebViewLoadToc {
                triedExpandTocForKey = expandKey
                wvTocLoader(candidates.first) { wvToc in
                    if !wvToc.isEmpty {
                        let fullNormalized = NovelReaderManager.shared.normalizeTocAscending(wvToc)
                        if isBetterToc(fullNormalized, than: tocList) || tocList.isEmpty {
                            tocList = fullNormalized
                            chapter = applyTocNeighbors(chapter, list: fullNormalized)
                        }
                    }
                    isLoadingToc = false
                }
                return
            }
            isLoadingToc = false
        }
    }

    private func loadChapter(url: String?, titleHint: String = "", direction: String? = nil) {
        guard !isLoadingChapter else { return }
        var resolvedTarget = (url?.isEmpty == false) ? url : nil
        if resolvedTarget == nil, !tocList.isEmpty, let dir = direction, let idx = findTocIndex(in: tocList, url: chapter.url) {
            if dir == "next", idx + 1 < tocList.count { resolvedTarget = tocList[idx + 1].url }
            else if dir == "prev", idx > 0 { resolvedTarget = tocList[idx - 1].url }
        }
        guard let target = resolvedTarget else {
            if let dir = direction, let wvLoader = onWebViewLoadChapter {
                isLoadingChapter = true
                wvLoader(nil, dir) { wvCh, wvToc in
                    isLoadingChapter = false
                    if !wvToc.isEmpty && tocList.isEmpty { tocList = NovelReaderManager.shared.normalizeTocAscending(wvToc) }
                    if let ch = wvCh, ch.url != chapter.url {
                        chapter = applyTocNeighbors(ch, list: tocList)
                    } else {
                        toastText = dir == "next" ? "已到最后一章或未找到下一章" : "已是第一章或未找到上一章"
                    }
                }
            } else {
                toastText = direction == "prev" ? "已是第一章" : "已到最后一章"
            }
            return
        }
        if let cached = NovelReaderManager.shared.getCachedChapter(url: target) {
            chapter = applyTocNeighbors(cached, list: tocList)
            return
        }
        isLoadingChapter = true
        Task {
            let idx = findTocIndex(in: tocList, url: target)
            let resolvedTitle = titleHint.isEmpty ? (idx.map { tocList[$0].title } ?? "") : titleHint
            let prevFromToc = idx.flatMap { $0 > 0 ? tocList[$0 - 1].url : nil }
            let nextFromToc = idx.flatMap { $0 + 1 < tocList.count ? tocList[$0 + 1].url : nil }
            let fetched: NovelChapterData?
            if let source = initialSource {
                fetched = await LegadoBookSourceManager.shared.fetchChapter(
                    source: source,
                    chapterUrl: target,
                    chapterTitleHint: resolvedTitle,
                    prevUrl: prevFromToc,
                    nextUrl: nextFromToc,
                    tocUrl: chapter.tocUrl
                )
            } else if let f = await NovelReaderManager.shared.fetchChapter(urlStr: target) {
                fetched = NovelChapterData(
                    url: f.url,
                    title: resolvedTitle.isEmpty ? f.title : resolvedTitle,
                    paragraphs: f.paragraphs,
                    prevUrl: prevFromToc ?? f.prevUrl,
                    nextUrl: nextFromToc ?? f.nextUrl,
                    tocUrl: chapter.tocUrl ?? f.tocUrl
                )
            } else {
                fetched = nil
            }
            if let ch = fetched {
                isLoadingChapter = false
                chapter = applyTocNeighbors(ch, list: tocList)
            } else if let wvLoader = onWebViewLoadChapter {
                wvLoader(target, direction) { wvCh, wvToc in
                    isLoadingChapter = false
                    if !wvToc.isEmpty && tocList.isEmpty { tocList = NovelReaderManager.shared.normalizeTocAscending(wvToc) }
                    if let ch = wvCh {
                        let merged = NovelChapterData(
                            url: ch.url,
                            title: resolvedTitle.isEmpty ? ch.title : resolvedTitle,
                            paragraphs: ch.paragraphs,
                            prevUrl: prevFromToc ?? ch.prevUrl,
                            nextUrl: nextFromToc ?? ch.nextUrl,
                            tocUrl: chapter.tocUrl ?? ch.tocUrl
                        )
                        chapter = applyTocNeighbors(merged, list: tocList)
                    } else {
                        toastText = "加载章节失败，请检查网络或返回原网页"
                    }
                }
            } else {
                isLoadingChapter = false
                toastText = "加载章节失败，请检查网络或返回原网页"
            }
        }
    }

    private var controlsOverlay: some View {
        VStack {
            HStack(spacing: 12) {
                Button(action: onClose) {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 17, weight: .semibold))
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(bookTitle)
                        .font(.system(size: 15, weight: .bold))
                        .lineLimit(1)
                    Text(chapter.title)
                        .font(.system(size: 11.5))
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                }
                Spacer()
                Button {
                    let oldTitle = bookTitle
                    isFavorite = NovelReaderManager.shared.toggleFavorite(bookTitle: oldTitle, chapter: chapter)
                    if isFavorite, let tocUrl = chapter.tocUrl, !tocUrl.isEmpty {
                        Task {
                            let meta = await LegadoBookSourceManager.shared.fetchBookIntroMeta(bookUrl: tocUrl)
                            let isChap = meta.title.range(of: "^第?\\s*[\\d零一二三四五六七八九十百千万两]+\\s*[章节回话]", options: .regularExpression) != nil
                            let validTitle = (!meta.title.isEmpty && !isChap) ? meta.title : nil
                            if let vt = validTitle { bookTitle = vt }
                            var finalCover = meta.cover
                            if finalCover.isEmpty, let vt = validTitle {
                                finalCover = await LegadoBookSourceManager.shared.scrapeCoverUrlByTitle(title: vt)
                            }
                            NovelReaderManager.shared.updateBookMeta(
                                bookTitle: oldTitle,
                                url: chapter.url,
                                coverUrl: finalCover,
                                sourceUrl: "",
                                newTitle: validTitle
                            )
                        }
                    }
                    toastText = isFavorite ? "已加入书架" : "已移出书架"
                } label: {
                    Image(systemName: isFavorite ? "bookmark.fill" : "bookmark")
                        .font(.system(size: 16))
                        .foregroundColor(isFavorite ? .accentColor : .primary)
                }
                if let onOpenWebPage, chapter.url.hasPrefix("http") {
                    Button {
                        showControls = false
                        onOpenWebPage(chapter.url)
                    } label: {
                        Image(systemName: "safari")
                            .font(.system(size: 16))
                    }
                }
                Button {
                    showControls = false
                    if !ttsPlayer.isActive {
                        ttsPlayer.start(chapterTitle: chapter.title, bodyParagraphs: chapter.paragraphs)
                    }
                    showTtsSheet = true
                } label: {
                    Image(systemName: "headphones")
                        .font(.system(size: 16))
                        .foregroundColor(ttsPlayer.isActive ? .accentColor : .primary)
                }
                Button { cacheCountInput = "50"; showCacheSheet = true } label: {
                    Image(systemName: "arrow.down.circle")
                        .font(.system(size: 16))
                }
                Button {
                    showControls = false
                    showSettingsSheet = true
                } label: {
                    Image(systemName: "gearshape")
                        .font(.system(size: 16))
                }
                Button {
                    showControls = false
                    onOpenBookshelf()
                } label: {
                    Image(systemName: "books.vertical")
                        .font(.system(size: 16))
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(.ultraThinMaterial)

            Spacer()

            VStack(spacing: 12) {
                HStack {
                    Button("上一章") { loadChapter(url: chapter.prevUrl, direction: "prev") }
                        .disabled(chapter.prevUrl == nil && onWebViewLoadChapter == nil)
                    Spacer()
                    Button {
                        showControls = false
                        let curIdx = max(0, tocList.firstIndex(where: { $0.url == chapter.url }) ?? 0)
                        expandedTocGroups = [curIdx / 100]
                        ensureTocLoaded()
                        showTocSheet = true
                    } label: {
                        Label("目录", systemImage: "list.bullet")
                            .font(.system(size: 13.5, weight: .medium))
                    }
                    Spacer()
                    HStack(spacing: 12) {
                        Button("A-") {
                            fontSize = max(14, fontSize - 1.5)
                            NovelReaderManager.shared.setFontSize(fontSize)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Color.primary.opacity(0.08))
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                        Text("\(Int(fontSize))")
                            .font(.system(size: 13, weight: .semibold))
                        Button("A+") {
                            fontSize = min(30, fontSize + 1.5)
                            NovelReaderManager.shared.setFontSize(fontSize)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Color.primary.opacity(0.08))
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                    }
                    Spacer()
                    Button("下一章") { loadChapter(url: chapter.nextUrl, direction: "next") }
                        .disabled(chapter.nextUrl == nil && onWebViewLoadChapter == nil)
                }

                HStack(spacing: 8) {
                    ForEach(NovelPageTurnMode.allCases, id: \.rawValue) { mode in
                        Button {
                            turnMode = mode
                            NovelReaderManager.shared.setPageTurnMode(mode)
                        } label: {
                            Text(mode.label)
                                .font(.system(size: 12.5, weight: turnMode == mode ? .bold : .medium))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                                .background(turnMode == mode ? Color.accentColor.opacity(0.18) : Color.primary.opacity(0.06))
                                .foregroundColor(turnMode == mode ? .accentColor : .primary)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                        }
                    }
                }

                HStack(spacing: 8) {
                    ForEach(NovelReaderTheme.allCases, id: \.rawValue) { t in
                        Button {
                            if t == .dark && followSystemTheme && systemColorScheme != .dark {
                                followSystemTheme = false
                                NovelReaderManager.shared.setFollowSystemTheme(false)
                            }
                            lightThemePref = t
                            NovelReaderManager.shared.setTheme(t)
                        } label: {
                            Text(t.label)
                                .font(.system(size: 11.5, weight: readerTheme == t ? .bold : .regular))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 7)
                                .background(t.bgColor)
                                .foregroundColor(t.fgColor)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10)
                                        .stroke(readerTheme == t ? Color.accentColor : Color.gray.opacity(0.35), lineWidth: readerTheme == t ? 2 : 1)
                                )
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                        }
                    }
                }
            }
            .padding(16)
            .background(.ultraThinMaterial)
        }
    }

    private var readerSettingsSheet: some View {
        NavigationView {
            List {
                Toggle(isOn: Binding(
                    get: { followSystemTheme },
                    set: { val in
                        followSystemTheme = val
                        NovelReaderManager.shared.setFollowSystemTheme(val)
                    }
                )) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("背景跟随系统")
                            .font(.system(size: 15, weight: .medium))
                        Text("浅色模式使用自选背景，深色模式自动切换夜间背景")
                            .font(.system(size: 12))
                            .foregroundColor(.secondary)
                    }
                }
            }
            .navigationTitle("阅读设置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showSettingsSheet = false }
                }
            }
        }
        .presentationDetents([.height(200)])
    }

    private var tocSheet: some View {
        NavigationView {
            Group {
                if isLoadingToc && tocList.isEmpty {
                    ProgressView("正在加载目录...")
                } else if tocList.isEmpty {
                    VStack(spacing: 12) {
                        Text("暂未识别到章节目录")
                            .font(.system(size: 14))
                            .foregroundColor(.secondary)
                        HStack(spacing: 16) {
                            Button("刷新目录") { ensureTocLoaded(force: true) }
                            if let openWeb = onOpenWebPage {
                                Button("原网页查看") {
                                    showTocSheet = false
                                    openWeb(chapter.tocUrl ?? chapter.url)
                                }
                            }
                        }
                    }
                } else {
                    let displayToc = tocAscending ? tocList : Array(tocList.reversed())
                    let groupCount = (displayToc.count + 99) / 100
                    List {
                        if isLoadingToc {
                            HStack(spacing: 8) {
                                ProgressView().controlSize(.small)
                                Text("正在展开完整目录…")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                                    .lineLimit(1)
                            }
                        }
                        ForEach(0..<groupCount, id: \.self) { gIdx in
                            let start = gIdx * 100
                            let end = min(displayToc.count, start + 100)
                            let isExp = expandedTocGroups.contains(gIdx)
                            Button {
                                if isExp { expandedTocGroups.remove(gIdx) }
                                else { expandedTocGroups.insert(gIdx) }
                            } label: {
                                HStack {
                                    Text("第 \(start + 1) - \(end) 章")
                                        .font(.system(size: 14, weight: .semibold))
                                        .foregroundColor(.primary)
                                    Spacer()
                                    Image(systemName: isExp ? "chevron.up" : "chevron.down")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(.secondary)
                                }
                            }
                            if isExp {
                                ForEach(start..<end, id: \.self) { idx in
                                    let item = displayToc[idx]
                                    let isCur = item.url == chapter.url
                                    Button {
                                        showTocSheet = false
                                        loadChapter(url: item.url, titleHint: item.title)
                                    } label: {
                                        Text(item.title)
                                            .font(.system(size: 13.5, weight: isCur ? .bold : .regular))
                                            .foregroundColor(isCur ? .accentColor : .primary)
                                            .lineLimit(1)
                                            .padding(.leading, 10)
                                    }
                                }
                            }
                        }
                    }
                    .listStyle(.plain)
                }
            }
            .navigationTitle("章节目录 (\(tocList.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { showTocSheet = false }
                }
                ToolbarItem(placement: .primaryAction) {
                    HStack(spacing: 10) {
                        Button("刷新") { ensureTocLoaded(force: true) }
                            .disabled(isLoadingToc)
                            .lineLimit(1)
                        Button(tocAscending ? "正序 ↑↓" : "倒序 ↓↑") {
                            tocAscending.toggle()
                            expandedTocGroups = [0]
                        }
                        .lineLimit(1)
                    }
                }
            }
        }
    }

    private var cacheSheet: some View {
        NavigationView {
            VStack(spacing: 16) {
                Text(isCaching ? cacheProgressText : "从当前章节起向后自动抓取并离线缓存：")
                    .font(.system(size: 14))
                    .foregroundColor(.secondary)
                    .padding(.top, 12)

                if isCaching {
                    ProgressView()
                } else {
                    VStack(spacing: 12) {
                        HStack(spacing: 8) {
                            TextField("50", text: $cacheCountInput)
                                .keyboardType(.numberPad)
                                .textFieldStyle(.roundedBorder)
                                .onChange(of: cacheCountInput) { nv in
                                    let filtered = String(nv.filter { $0.isNumber }.prefix(4))
                                    if filtered != nv { cacheCountInput = filtered }
                                }
                            Text("章")
                                .font(.system(size: 14))
                                .foregroundColor(.secondary)
                        }
                        Button {
                            let count = Int(cacheCountInput.trimmingCharacters(in: .whitespacesAndNewlines)) ?? 0
                            guard count > 0 else {
                                toastText = "请输入大于 0 的章数"
                                return
                            }
                            isCaching = true
                            cacheProgressText = "准备缓存..."
                            Task {
                                let saved = await NovelReaderManager.shared.cacheChapters(
                                    bookTitle: bookTitle,
                                    startChapter: chapter,
                                    maxCount: count
                                ) { cur, total in
                                    Task { @MainActor in
                                        cacheProgressText = "正在缓存第 \(cur) / \(total) 章..."
                                    }
                                }
                                isCaching = false
                                showCacheSheet = false
                                toastText = "已新增缓存 \(saved) 章（可在书架查看）"
                            }
                        } label: {
                            Text("开始缓存")
                                .font(.system(size: 15, weight: .semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                                .background(Color.accentColor)
                                .foregroundColor(.white)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                    }
                    .padding(.horizontal, 16)
                }
                Spacer()
            }
            .navigationTitle("缓存小说章节")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    if !isCaching {
                        Button("关闭") { showCacheSheet = false }
                    }
                }
            }
        }
        .presentationDetents([.height(220)])
    }


    private func startTtsCountdownIfNeeded(_ opt: NovelTtsTimerOption) {
        ttsCountdownTask?.cancel()
        ttsTimerOption = opt
        if opt.minutes > 0 {
            ttsRemainingSec = opt.minutes * 60
            ttsCountdownTask = Task {
                while !Task.isCancelled && ttsRemainingSec > 0 {
                    try? await Task.sleep(nanoseconds: 1_000_000_000)
                    if Task.isCancelled { break }
                    if ttsPlayer.isPlaying {
                        ttsRemainingSec -= 1
                        if ttsRemainingSec <= 0 {
                            ttsPlayer.stop()
                            toastText = "听书定时已到，已停止播放"
                            break
                        }
                    }
                }
            }
        } else {
            ttsRemainingSec = 0
        }
    }

    private var ttsMiniPlayerBar: some View {
        HStack(spacing: 10) {
            Image(systemName: "headphones")
                .font(.system(size: 16))
                .foregroundColor(.accentColor)
            VStack(alignment: .leading, spacing: 2) {
                Text("\(ttsPlayer.engineMode == .online ? "在线" : "系统") · \(ttsPlayer.selectedVoice.label) · \(String(format: "%.2g", ttsPlayer.speedMultiplier))x")
                    .font(.system(size: 13, weight: .semibold))
                    .lineLimit(1)
                let timerNote: String = {
                    if ttsTimerOption.minutes > 0 && ttsRemainingSec > 0 {
                        return " · \(ttsRemainingSec / 60):\(String(format: "%02d", ttsRemainingSec % 60))"
                    } else if ttsTimerOption == .chapterEnd {
                        return " · 听完本章"
                    }
                    return ""
                }()
                Text("第 \(ttsPlayer.currentParagraphIndex + 1)/\(max(1, ttsPlayer.totalParagraphs)) 段\(timerNote)")
                    .font(.system(size: 11))
                    .foregroundColor(.secondary)
                    .lineLimit(1)
            }
            Spacer()
            Button {
                if ttsPlayer.isPlaying { ttsPlayer.pause() } else { ttsPlayer.resume() }
            } label: {
                Image(systemName: ttsPlayer.isPlaying ? "pause.fill" : "play.fill")
                    .font(.system(size: 17))
                    .foregroundColor(.accentColor)
            }
            Button { showTtsSheet = true } label: {
                Image(systemName: "slider.horizontal.3")
                    .font(.system(size: 16))
            }
            Button { ttsPlayer.stop() } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 15))
                    .foregroundColor(.secondary)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(.ultraThinMaterial)
        .clipShape(RoundedRectangle(cornerRadius: 22))
        .shadow(color: .black.opacity(0.15), radius: 8, y: 4)
    }

    private var ttsSheetView: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text("\(chapter.title) · 第 \(ttsPlayer.currentParagraphIndex + 1)/\(max(1, ttsPlayer.totalParagraphs)) 段")
                        .font(.system(size: 13))
                        .foregroundColor(.secondary)
                        .lineLimit(1)

                    HStack(spacing: 8) {
                        ForEach(NovelTtsEngineMode.allCases, id: \.rawValue) { mode in
                            let selected = ttsPlayer.engineMode == mode
                            Button {
                                ttsPlayer.setEngineMode(mode)
                            } label: {
                                Text(mode.label)
                                    .font(.system(size: 13, weight: selected ? .bold : .medium))
                                    .lineLimit(1)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(selected ? Color.accentColor.opacity(0.16) : Color(.secondarySystemGroupedBackground))
                                    .foregroundColor(selected ? .accentColor : .primary)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    Text(ttsPlayer.engineMode == .online ? "在线神经音色（8种）" : "预置音色")
                        .font(.system(size: 14, weight: .semibold))
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 4), spacing: 8) {
                        ForEach(NovelTtsVoice.allCases, id: \.rawValue) { voice in
                            let selected = ttsPlayer.selectedVoice == voice
                            Button {
                                ttsPlayer.setVoice(voice)
                                if !ttsPlayer.isActive {
                                    ttsPlayer.start(chapterTitle: chapter.title, bodyParagraphs: chapter.paragraphs)
                                }
                            } label: {
                                VStack(spacing: 3) {
                                    Text(voice.label)
                                        .font(.system(size: 12, weight: selected ? .bold : .medium))
                                        .lineLimit(1)
                                    Text(voice.subtitle)
                                        .font(.system(size: 9.5))
                                        .foregroundColor(.secondary)
                                        .lineLimit(1)
                                }
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                                .padding(.horizontal, 4)
                                .background(selected ? Color.accentColor.opacity(0.16) : Color(.secondarySystemGroupedBackground))
                                .foregroundColor(selected ? .accentColor : .primary)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    if ttsPlayer.engineMode == .online {
                        HStack {
                            Text(ttsPlayer.customApiUrl.isEmpty ? "当前使用：内置神经语音" : "当前使用：自定义接口")
                                .font(.system(size: 11.5))
                                .foregroundColor(.secondary)
                                .lineLimit(1)
                            Spacer()
                            Button(showCustomTtsApi ? "收起接口" : "自定义接口") {
                                showCustomTtsApi.toggle()
                            }
                            .font(.system(size: 12))
                        }
                        if showCustomTtsApi {
                            VStack(spacing: 8) {
                                TextField("OpenAI 兼容接口地址（留空用内置）", text: $customTtsUrlInput)
                                    .textFieldStyle(.roundedBorder)
                                    .font(.system(size: 12.5))
                                    .autocapitalization(.none)
                                    .disableAutocorrection(true)
                                SecureField("API Key（可选）", text: $customTtsKeyInput)
                                    .textFieldStyle(.roundedBorder)
                                    .font(.system(size: 12.5))
                                HStack {
                                    Button("保存接口") {
                                        ttsPlayer.setCustomApiConfig(url: customTtsUrlInput, apiKey: customTtsKeyInput)
                                        toastText = "已保存自定义 TTS 接口"
                                    }
                                    .font(.system(size: 12.5, weight: .medium))
                                    Spacer()
                                    if !customTtsUrlInput.isEmpty || !customTtsKeyInput.isEmpty {
                                        Button("恢复内置") {
                                            customTtsUrlInput = ""
                                            customTtsKeyInput = ""
                                            ttsPlayer.setCustomApiConfig(url: "", apiKey: "")
                                        }
                                        .font(.system(size: 12.5))
                                        .foregroundColor(.red)
                                    }
                                }
                            }
                        }
                    }

                    if ttsPlayer.engineMode == .system && ttsPlayer.usingMaleFallback {
                        Text("当前设备未下载中文男声语音包，已临时回退到「\(ttsPlayer.activeVoiceLabel)」。请前往系统 设置 → 辅助功能 → 朗读内容 → 声音 → 中文 下载男声（如增强版男声），或在下方手动选择已安装语音包（对应推荐音色：\(ttsPlayer.selectedVoice.edgeNeuralId)）。")
                            .font(.system(size: 12))
                            .foregroundColor(.orange)
                            .padding(10)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color.orange.opacity(0.12))
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                    }

                    if ttsPlayer.engineMode == .system && !ttsPlayer.availableVoices.isEmpty {
                        HStack {
                            Text("系统语音包")
                                .font(.system(size: 14, weight: .semibold))
                            Spacer()
                            Text("当前：\(ttsPlayer.activeVoiceLabel)")
                                .font(.system(size: 11.5))
                                .foregroundColor(.secondary)
                                .lineLimit(1)
                        }
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                let autoSel = ttsPlayer.customVoiceId.isEmpty
                                Button {
                                    ttsPlayer.setCustomVoice("")
                                } label: {
                                    Text("自动匹配")
                                        .font(.system(size: 12, weight: autoSel ? .bold : .regular))
                                        .lineLimit(1)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 7)
                                        .background(autoSel ? Color.accentColor.opacity(0.16) : Color(.secondarySystemGroupedBackground))
                                        .foregroundColor(autoSel ? .accentColor : .primary)
                                        .clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                                .buttonStyle(.plain)

                                ForEach(ttsPlayer.availableVoices) { sysVoice in
                                    let sel = ttsPlayer.customVoiceId == sysVoice.id
                                    Button {
                                        ttsPlayer.setCustomVoice(sysVoice.id)
                                        if !ttsPlayer.isActive {
                                            ttsPlayer.start(chapterTitle: chapter.title, bodyParagraphs: chapter.paragraphs)
                                        }
                                    } label: {
                                        Text(sysVoice.label)
                                            .font(.system(size: 12, weight: sel ? .bold : .regular))
                                            .lineLimit(1)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 7)
                                            .background(sel ? Color.accentColor.opacity(0.16) : Color(.secondarySystemGroupedBackground))
                                            .foregroundColor(sel ? .accentColor : .primary)
                                            .clipShape(RoundedRectangle(cornerRadius: 10))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }

                    Text("语速")
                        .font(.system(size: 14, weight: .semibold))
                    HStack(spacing: 8) {
                        ForEach([Float(0.75), 1.0, 1.25, 1.5, 2.0], id: \.self) { sp in
                            let selected = abs(ttsPlayer.speedMultiplier - sp) < 0.05
                            Button {
                                ttsPlayer.setSpeed(sp)
                            } label: {
                                Text("\(String(format: "%.2g", sp))x")
                                    .font(.system(size: 13, weight: selected ? .bold : .medium))
                                    .lineLimit(1)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(selected ? Color.accentColor.opacity(0.16) : Color(.secondarySystemGroupedBackground))
                                    .foregroundColor(selected ? .accentColor : .primary)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    Text("定时关闭")
                        .font(.system(size: 14, weight: .semibold))
                    HStack(spacing: 6) {
                        ForEach(NovelTtsTimerOption.allCases, id: \.rawValue) { opt in
                            let selected = ttsTimerOption == opt
                            Button {
                                startTtsCountdownIfNeeded(opt)
                            } label: {
                                Text(opt.rawValue)
                                    .font(.system(size: 11.5, weight: selected ? .bold : .regular))
                                    .lineLimit(1)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(selected ? Color.accentColor.opacity(0.16) : Color(.secondarySystemGroupedBackground))
                                    .foregroundColor(selected ? .accentColor : .primary)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    HStack(spacing: 20) {
                        Button { ttsPlayer.skipParagraph(delta: -1) } label: {
                            Image(systemName: "backward.fill")
                                .font(.system(size: 18))
                        }
                        Spacer()
                        Button {
                            if ttsPlayer.isPlaying { ttsPlayer.pause() }
                            else if ttsPlayer.isActive { ttsPlayer.resume() }
                            else { ttsPlayer.start(chapterTitle: chapter.title, bodyParagraphs: chapter.paragraphs) }
                        } label: {
                            Label(ttsPlayer.isPlaying ? "暂停朗读" : "继续朗读", systemImage: ttsPlayer.isPlaying ? "pause.fill" : "play.fill")
                                .font(.system(size: 14, weight: .semibold))
                                .padding(.horizontal, 20)
                                .padding(.vertical, 10)
                                .background(Color.accentColor)
                                .foregroundColor(.white)
                                .clipShape(Capsule())
                        }
                        Spacer()
                        Button { ttsPlayer.skipParagraph(delta: 1) } label: {
                            Image(systemName: "forward.fill")
                                .font(.system(size: 18))
                        }
                        Button("停止") {
                            ttsPlayer.stop()
                            showTtsSheet = false
                        }
                        .foregroundColor(.red)
                    }
                    .padding(.top, 8)
                }
                .padding()
            }
            .navigationTitle("听书朗读")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("收起") { showTtsSheet = false }
                }
            }
        }
    }

    private func findCleanBreakIndex(in chars: [Character], maxLen: Int) -> Int {
        if maxLen >= chars.count { return chars.count }
        let hardBreaks: Set<Character> = ["。", "！", "？", "；", "”", "’", "）", "】", ".", "!", "?", ";"]
        let softBreaks: Set<Character> = ["，", "、", "：", ","]
        let minHard = max(1, Int(Double(maxLen) * 0.72))
        for i in stride(from: maxLen, through: minHard, by: -1) {
            if hardBreaks.contains(chars[i - 1]) { return i }
        }
        let minSoft = max(1, Int(Double(maxLen) * 0.80))
        for i in stride(from: maxLen, through: minSoft, by: -1) {
            if softBreaks.contains(chars[i - 1]) { return i }
        }
        return maxLen
    }

    private func paginateChapter(title: String, paragraphs: [String], fontSize: CGFloat, size: CGSize) -> [String] {
        let safeHeight = max(120, size.height - 20)
        let style = NSMutableParagraphStyle()
        style.lineSpacing = fontSize * 0.55
        let attrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.systemFont(ofSize: fontSize),
            .paragraphStyle: style
        ]
        func measure(_ s: String) -> CGFloat {
            let rect = (s as NSString).boundingRect(
                with: CGSize(width: size.width, height: .greatestFiniteMagnitude),
                options: [.usesLineFragmentOrigin, .usesFontLeading],
                attributes: attrs,
                context: nil
            )
            return rect.height
        }

        var items = [title]
        items.append(contentsOf: paragraphs.map { "　　\($0)" })
        var pages: [String] = []
        var current = ""

        for rawItem in items {
            var remaining = rawItem
            var firstChunk = true
            while !remaining.isEmpty {
                let sep = current.isEmpty ? "" : (firstChunk ? "\n\n" : "\n")
                let cand = current.isEmpty ? remaining : "\(current)\(sep)\(remaining)"
                if measure(cand) <= safeHeight {
                    current = cand
                    break
                }

                let chars = Array(remaining)
                if !current.isEmpty {
                    let base = "\(current)\(sep)"
                    var lo = 1
                    var hi = chars.count
                    var fit = 0
                    while lo <= hi {
                        let mid = (lo + hi) / 2
                        if measure(base + String(chars[0..<mid])) <= safeHeight {
                            fit = mid
                            lo = mid + 1
                        } else {
                            hi = mid - 1
                        }
                    }
                    if fit >= 16 || fit >= chars.count {
                        let cut = findCleanBreakIndex(in: chars, maxLen: fit)
                        let part = String(chars[0..<cut]).trimmingCharacters(in: .whitespacesAndNewlines)
                        if !part.isEmpty {
                            current = "\(base)\(part)"
                        }
                        pages.append(current)
                        current = ""
                        remaining = String(chars[cut..<chars.count]).trimmingCharacters(in: CharacterSet.newlines)
                        firstChunk = false
                        continue
                    }
                    pages.append(current)
                    current = ""
                }

                if measure(remaining) <= safeHeight {
                    current = remaining
                    break
                } else {
                    var lo = 1
                    var hi = chars.count
                    var best = 1
                    while lo <= hi {
                        let mid = (lo + hi) / 2
                        if measure(String(chars[0..<mid])) <= safeHeight {
                            best = mid
                            lo = mid + 1
                        } else {
                            hi = mid - 1
                        }
                    }
                    let cut = findCleanBreakIndex(in: chars, maxLen: best)
                    pages.append(String(chars[0..<cut]).trimmingCharacters(in: .whitespacesAndNewlines))
                    remaining = String(chars[cut..<chars.count]).trimmingCharacters(in: CharacterSet.newlines)
                    firstChunk = false
                }
            }
        }
        if !current.isEmpty { pages.append(current) }
        return pages.isEmpty ? [title] : pages
    }
}

struct NovelBookshelfView: View {
    let onClose: () -> Void
    let onOpenBook: (NovelBookEntry, NovelChapterData) -> Void

    @State private var books: [NovelBookEntry] = []
    @State private var filterTab = 0
    @State private var isOpening = false
    @State private var alertMsg: String?

    private var filtered: [NovelBookEntry] {
        switch filterTab {
        case 1: return books.filter { $0.isFavorite }
        case 2: return books.filter { !$0.cachedChapters.isEmpty }
        default: return books
        }
    }

    var body: some View {
        NavigationView {
            VStack(spacing: 0) {
                Picker("筛选", selection: $filterTab) {
                    Text("全部 (\(books.count))").tag(0)
                    Text("已收藏 (\(books.filter { $0.isFavorite }.count))").tag(1)
                    Text("已缓存 (\(books.filter { !$0.cachedChapters.isEmpty }.count))").tag(2)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 16)
                .padding(.vertical, 10)

                if filtered.isEmpty {
                    Spacer()
                    VStack(spacing: 10) {
                        Image(systemName: "books.vertical")
                            .font(.system(size: 40))
                            .foregroundColor(.secondary.opacity(0.5))
                        Text("书架暂无小说，在阅读模式点击收藏或缓存即可加入")
                            .font(.system(size: 13.5))
                            .foregroundColor(.secondary)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 24)
                    }
                    Spacer()
                } else {
                    List {
                        ForEach(filtered) { book in
                            Button {
                                guard !isOpening else { return }
                                if let cached = book.cachedChapters.first(where: { $0.url == book.currentChapterUrl }) ?? book.cachedChapters.first {
                                    onOpenBook(book, cached)
                                } else {
                                    isOpening = true
                                    Task {
                                        let fetched = await NovelReaderManager.shared.fetchChapter(urlStr: book.currentChapterUrl)
                                        isOpening = false
                                        if let ch = fetched {
                                            onOpenBook(book, ch)
                                        } else {
                                            alertMsg = "章节加载失败，请检查网络"
                                        }
                                    }
                                }
                            } label: {
                                HStack(spacing: 12) {
                                    Image(systemName: "book.closed.fill")
                                        .font(.system(size: 22))
                                        .foregroundColor(.accentColor)
                                        .frame(width: 38, height: 38)
                                        .background(Color.accentColor.opacity(0.12))
                                        .clipShape(Circle())
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(book.bookTitle)
                                            .font(.system(size: 15, weight: .bold))
                                            .foregroundColor(.primary)
                                            .lineLimit(1)
                                        Text("读至：\(book.currentChapterTitle)")
                                            .font(.system(size: 12))
                                            .foregroundColor(.secondary)
                                            .lineLimit(1)
                                        HStack(spacing: 8) {
                                            if book.isFavorite {
                                                Text("已收藏").font(.system(size: 11)).foregroundColor(.accentColor)
                                            }
                                            if !book.cachedChapters.isEmpty {
                                                Text("已缓存 \(book.cachedChapters.count) 章").font(.system(size: 11)).foregroundColor(.green)
                                            }
                                            if !book.sourceHost.isEmpty {
                                                Text(book.sourceHost).font(.system(size: 11)).foregroundColor(.secondary)
                                            }
                                        }
                                    }
                                }
                                .padding(.vertical, 4)
                            }
                            .swipeActions {
                                Button(role: .destructive) {
                                    NovelReaderManager.shared.deleteBook(bookId: book.id)
                                    books = NovelReaderManager.shared.getBookshelf()
                                } label: {
                                    Label("删除", systemImage: "trash")
                                }
                            }
                        }
                    }
                    .listStyle(.insetGrouped)
                }
            }
            .navigationTitle("小说书架")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭", action: onClose)
                }
            }
            .onAppear {
                books = NovelReaderManager.shared.getBookshelf()
            }
            .alert(alertMsg ?? "", isPresented: Binding(get: { alertMsg != nil }, set: { if !$0 { alertMsg = nil } })) {
                Button("确定", role: .cancel) {}
            }
        }
    }
}
