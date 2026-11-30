import SwiftUI
import UIKit

struct NovelReaderView: View {
    let initialBookTitle: String
    let initialChapter: NovelChapterData
    let initialToc: [LegadoTocChapter]
    let initialSource: LegadoBookSource?
    let onOpenWebPage: ((String) -> Void)?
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
    @State private var isLoadingToc = false
    @State private var showTocSheet = false
    @State private var expandedTocGroups: Set<Int> = []
    @State private var currentPage = 0
    @State private var dragX: CGFloat = 0
    @State private var showCacheSheet = false
    @State private var isCaching = false
    @State private var cacheProgressText = ""
    @State private var cacheCountInput = "50"
    @State private var toastText: String?

    init(
        initialBookTitle: String,
        initialChapter: NovelChapterData,
        initialToc: [LegadoTocChapter] = [],
        initialSource: LegadoBookSource? = nil,
        onOpenWebPage: ((String) -> Void)? = nil,
        onClose: @escaping () -> Void,
        onOpenBookshelf: @escaping () -> Void
    ) {
        self.initialBookTitle = initialBookTitle
        self.initialChapter = initialChapter
        self.initialToc = initialToc
        self.initialSource = initialSource
        self.onOpenWebPage = onOpenWebPage
        self.onClose = onClose
        self.onOpenBookshelf = onOpenBookshelf
        _bookTitle = State(initialValue: initialBookTitle)
        _chapter = State(initialValue: initialChapter)
        _tocList = State(initialValue: initialToc)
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
        .onChange(of: chapter.url) { _, _ in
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

    @ViewBuilder
    private func readerContent(pages: [String], width: CGFloat) -> some View {
        switch turnMode {
        case .vertical:
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 14) {
                    Text(chapter.title)
                        .font(.system(size: fontSize + 4, weight: .bold))
                        .foregroundColor(readerTheme.fgColor)
                        .padding(.bottom, 6)
                    ForEach(Array(chapter.paragraphs.enumerated()), id: \.offset) { _, para in
                        Text("　　\(para)")
                            .font(.system(size: fontSize))
                            .lineSpacing(fontSize * 0.55)
                            .foregroundColor(readerTheme.fgColor)
                    }
                    HStack {
                        Button("上一章") { loadChapter(url: chapter.prevUrl) }
                            .disabled(chapter.prevUrl == nil)
                        Spacer()
                        Button("下一章") { loadChapter(url: chapter.nextUrl) }
                            .disabled(chapter.nextUrl == nil)
                    }
                    .padding(.vertical, 20)
                }
                .padding(.vertical, 8)
            }
            .contentShape(Rectangle())
            .onTapGesture {
                withAnimation(.easeInOut(duration: 0.18)) { showControls.toggle() }
            }
            .simultaneousGesture(
                DragGesture(minimumDistance: 30)
                    .onEnded { value in
                        if value.translation.width < -70 && abs(value.translation.width) > abs(value.translation.height) {
                            loadChapter(url: chapter.nextUrl)
                        } else if value.translation.width > 70 && abs(value.translation.width) > abs(value.translation.height) {
                            loadChapter(url: chapter.prevUrl)
                        }
                    }
            )

        case .horizontal:
            ZStack(alignment: .bottomTrailing) {
                TabView(selection: $currentPage) {
                    ForEach(Array(pages.enumerated()), id: \.offset) { idx, pageText in
                        Text(pageText)
                            .font(.system(size: fontSize))
                            .lineSpacing(fontSize * 0.55)
                            .foregroundColor(readerTheme.fgColor)
                            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                            .contentShape(Rectangle())
                            .onTapGesture { location in
                                if location.x < width * 0.28 {
                                    if currentPage > 0 { withAnimation { currentPage -= 1 } }
                                    else { loadChapter(url: chapter.prevUrl) }
                                } else if location.x > width * 0.72 {
                                    if currentPage < pages.count - 1 { withAnimation { currentPage += 1 } }
                                    else { loadChapter(url: chapter.nextUrl) }
                                } else {
                                    withAnimation(.easeInOut(duration: 0.18)) { showControls.toggle() }
                                }
                            }
                            .tag(idx)
                    }
                }
                .tabViewStyle(.page(indexDisplayMode: .never))
                .simultaneousGesture(
                    DragGesture(minimumDistance: 24)
                        .onEnded { value in
                            if abs(value.translation.width) > abs(value.translation.height) {
                                if currentPage >= max(0, pages.count - 1) && value.translation.width < -55 {
                                    loadChapter(url: chapter.nextUrl)
                                } else if currentPage <= 0 && value.translation.width > 55 {
                                    loadChapter(url: chapter.prevUrl)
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
                Text(underlying)
                    .font(.system(size: fontSize))
                    .lineSpacing(fontSize * 0.55)
                    .foregroundColor(readerTheme.fgColor)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)

                ZStack(alignment: .trailing) {
                    readerTheme.bgColor
                    Text(pages[safeIdx])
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
            loadChapter(url: chapter.nextUrl)
        }
    }

    private func goPrevSimulated(total: Int) {
        if currentPage > 0 {
            withAnimation(.easeOut(duration: 0.2)) {
                currentPage -= 1
                dragX = 0
            }
        } else {
            loadChapter(url: chapter.prevUrl)
        }
    }

    private func ensureTocLoaded() {
        guard tocList.isEmpty, !isLoadingToc, let tocUrl = chapter.tocUrl, !tocUrl.isEmpty else { return }
        isLoadingToc = true
        Task {
            let loaded: [LegadoTocChapter]
            if let source = initialSource {
                loaded = await LegadoBookSourceManager.shared.fetchToc(source: source, bookUrl: tocUrl)
            } else {
                loaded = await LegadoBookSourceManager.shared.fetchTocFallback(tocUrl: tocUrl)
            }
            if !loaded.isEmpty {
                tocList = loaded
            }
            isLoadingToc = false
        }
    }

    private func loadChapter(url: String?, titleHint: String = "") {
        guard let target = url, !target.isEmpty, !isLoadingChapter else { return }
        if let cached = NovelReaderManager.shared.getCachedChapter(url: target) {
            chapter = cached
            return
        }
        isLoadingChapter = true
        Task {
            let idx = tocList.firstIndex(where: { $0.url == target })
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
            isLoadingChapter = false
            if let ch = fetched {
                chapter = ch
            } else {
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
                        .font(.system(size: 18))
                        .foregroundColor(isFavorite ? .accentColor : .primary)
                }
                if let onOpenWebPage, chapter.url.hasPrefix("http") {
                    Button {
                        showControls = false
                        onOpenWebPage(chapter.url)
                    } label: {
                        Image(systemName: "safari")
                            .font(.system(size: 18))
                    }
                }
                Button { cacheCountInput = "50"; showCacheSheet = true } label: {
                    Image(systemName: "arrow.down.circle")
                        .font(.system(size: 18))
                }
                Button {
                    showControls = false
                    showSettingsSheet = true
                } label: {
                    Image(systemName: "gearshape")
                        .font(.system(size: 18))
                }
                Button {
                    showControls = false
                    onOpenBookshelf()
                } label: {
                    Image(systemName: "books.vertical")
                        .font(.system(size: 18))
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .background(.ultraThinMaterial)

            Spacer()

            VStack(spacing: 12) {
                HStack {
                    Button("上一章") { loadChapter(url: chapter.prevUrl) }
                        .disabled(chapter.prevUrl == nil)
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
                    Button("下一章") { loadChapter(url: chapter.nextUrl) }
                        .disabled(chapter.nextUrl == nil)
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
                if isLoadingToc {
                    ProgressView("正在加载目录...")
                } else if tocList.isEmpty {
                    Text("暂无章节目录")
                        .font(.system(size: 14))
                        .foregroundColor(.secondary)
                } else {
                    let groupCount = (tocList.count + 99) / 100
                    List {
                        ForEach(0..<groupCount, id: \.self) { gIdx in
                            let start = gIdx * 100
                            let end = min(tocList.count, start + 100)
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
                                    let item = tocList[idx]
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
                                .onChange(of: cacheCountInput) { _, nv in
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

    private func paginateChapter(title: String, paragraphs: [String], fontSize: CGFloat, size: CGSize) -> [String] {
        let safeHeight = max(120, size.height - 24)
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

        for item in items {
            let cand = current.isEmpty ? item : "\(current)\n\n\(item)"
            if measure(cand) <= safeHeight {
                current = cand
            } else {
                if !current.isEmpty {
                    pages.append(current)
                    current = ""
                }
                if measure(item) <= safeHeight {
                    current = item
                } else {
                    let chars = Array(item)
                    var start = 0
                    while start < chars.count {
                        var lo = 1
                        var hi = chars.count - start
                        var best = 1
                        while lo <= hi {
                            let mid = (lo + hi) / 2
                            let sub = String(chars[start..<(start + mid)])
                            if measure(sub) <= safeHeight {
                                best = mid
                                lo = mid + 1
                            } else {
                                hi = mid - 1
                            }
                        }
                        pages.append(String(chars[start..<(start + best)]))
                        start += best
                    }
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
