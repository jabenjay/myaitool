import SwiftUI

struct LegadoReaderView: View {
    @ObservedObject var prefs: AppPreferences

    // 0 = 书城 (左侧), 1 = 书架 (右侧)
    @State private var selectedTab: Int = 0
    @State private var sources: [LegadoBookSource] = []
    @State private var subscriptionUrl: String = LegadoBookSourceManager.shared.subscriptionUrl
    @State private var isSyncingSources = false

    @State private var searchQuery = ""
    @State private var isSearching = false
    @State private var searchResults: [LegadoSearchBook] = []

    @State private var bookshelf: [NovelBookEntry] = []
    @State private var showSourcesSheet = false
    @State private var showPasteJsonAlert = false
    @State private var pasteJsonText = ""
    @State private var toastMsg: String?

    @State private var activeDetailBook: LegadoSearchBook?
    @State private var detailToc: [LegadoTocChapter] = []
    @State private var isLoadingToc = false

    @State private var activeReaderBookTitle: String = ""
    @State private var activeReaderChapter: NovelChapterData?
    @State private var activeReaderSource: LegadoBookSource?
    @State private var activeReaderToc: [LegadoTocChapter] = []

    var body: some View {
        VStack(spacing: 12) {
            // 顶部：左侧书城 / 右侧书架 分段切换 + 书源管理
            HStack(spacing: 10) {
                Picker("", selection: $selectedTab) {
                    Text("书城").tag(0)
                    Text("书架 (\(bookshelf.count))").tag(1)
                }
                .pickerStyle(.segmented)

                Button {
                    showSourcesSheet = true
                } label: {
                    Image(systemName: "dot.radiowaves.left.and.right")
                        .font(.system(size: 16, weight: .semibold))
                        .frame(width: 34, height: 34)
                        .background(Color.accentColor.opacity(0.14))
                        .foregroundColor(.accentColor)
                        .clipShape(Circle())
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)

            if selectedTab == 0 {
                bookstoreView
            } else {
                bookshelfView
            }
        }
        .joolsPageBackground(prefs)
        .navigationTitle("阅读")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            sources = LegadoBookSourceManager.shared.loadSources()
            reloadBookshelf()
            if sources.isEmpty {
                Task {
                    isSyncingSources = true
                    if let loaded = try? await LegadoBookSourceManager.shared.syncSubscription() {
                        sources = loaded
                    }
                    isSyncingSources = false
                }
            }
        }
        .onChange(of: selectedTab) { _, tab in
            if tab == 1 { reloadBookshelf() }
        }
        .sheet(item: $activeDetailBook) { book in
            bookDetailSheet(book: book)
        }
        .sheet(isPresented: $showSourcesSheet) {
            sourcesManagementSheet
        }
        .fullScreenCover(item: $activeReaderChapter) { ch in
            NovelReaderView(
                bookTitle: activeReaderBookTitle,
                initialChapter: ch,
                onFetchChapter: { url in
                    if let idx = activeReaderToc.firstIndex(where: { $0.url == url }) {
                        let prev = idx > 0 ? activeReaderToc[idx - 1].url : nil
                        let next = idx + 1 < activeReaderToc.count ? activeReaderToc[idx + 1].url : nil
                        return await LegadoBookSourceManager.shared.fetchChapter(
                            source: activeReaderSource,
                            chapterUrl: url,
                            chapterTitleHint: activeReaderToc[idx].title,
                            prevUrl: prev,
                            nextUrl: next,
                            tocUrl: ch.tocUrl
                        )
                    }
                    return await NovelReaderManager.shared.fetchChapter(from: url)
                },
                onOpenToc: { _ in
                    toastMsg = "请在书城详情页切换章节"
                },
                onBookshelfChanged: { reloadBookshelf() },
                onClose: {
                    activeReaderChapter = nil
                    reloadBookshelf()
                }
            )
        }
        .overlay(alignment: .bottom) {
            if let msg = toastMsg {
                Text(msg)
                    .font(.system(size: 13, weight: .medium))
                    .foregroundColor(.white)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(Color.black.opacity(0.78))
                    .clipShape(Capsule())
                    .padding(.bottom, 22)
                    .onAppear {
                        DispatchQueue.main.asyncAfter(deadline: .now() + 2.0) {
                            if toastMsg == msg { toastMsg = nil }
                        }
                    }
            }
        }
    }

    // MARK: - 左侧书城
    private var bookstoreView: some View {
        let enabledCount = sources.filter { $0.enabled }.count
        let exploreSources = sources.filter { $0.enabled && !$0.exploreUrl.isEmpty }

        return VStack(spacing: 10) {
            VStack(spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .foregroundColor(.secondary)
                    TextField("搜索书名或作者（\(enabledCount) 个书源）", text: $searchQuery)
                        .submitLabel(.search)
                        .onSubmit { runSearch() }
                    if !searchQuery.isEmpty {
                        Button {
                            searchQuery = ""
                            searchResults = []
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundColor(.secondary)
                        }
                    }
                    Button("搜索") { runSearch() }
                        .font(.system(size: 13.5, weight: .semibold))
                        .disabled(isSearching || searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 9)
                .background(Color.primary.opacity(0.05))
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                HStack {
                    Text(isSyncingSources ? "正在同步 XIU2 阅读 3.0 书源..." : "已订阅 \(enabledCount)/\(sources.count) 个阅读 3.0 书源")
                        .font(.system(size: 11.5))
                        .foregroundColor(.secondary)
                    Spacer()
                    Button("管理订阅") { showSourcesSheet = true }
                        .font(.system(size: 12, weight: .medium))
                }
            }
            .padding(12)
            .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
            .padding(.horizontal, 16)

            if let firstExp = exploreSources.first {
                let cats = Array(LegadoBookSourceManager.shared.parseExploreCategories(source: firstExp).prefix(10))
                if !cats.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(cats) { cat in
                                Button {
                                    Task {
                                        isSearching = true
                                        searchResults = await LegadoBookSourceManager.shared.fetchExploreBooks(source: firstExp, categoryUrl: cat.url)
                                        isSearching = false
                                    }
                                } label: {
                                    Text("\(firstExp.bookSourceName) · \(cat.title)")
                                        .font(.system(size: 12, weight: .medium))
                                        .padding(.horizontal, 11)
                                        .padding(.vertical, 6)
                                        .background(Color.accentColor.opacity(0.12))
                                        .foregroundColor(.accentColor)
                                        .clipShape(Capsule())
                                }
                            }
                        }
                        .padding(.horizontal, 16)
                    }
                }
            }

            if isSearching || isSyncingSources {
                Spacer()
                ProgressView(isSyncingSources ? "正在同步阅读 3.0 书源..." : "正在搜索书源...")
                Spacer()
            } else if searchResults.isEmpty {
                Spacer()
                VStack(spacing: 10) {
                    Image(systemName: "books.vertical")
                        .font(.system(size: 40))
                        .foregroundColor(.accentColor.opacity(0.75))
                    Text(sources.isEmpty ? "尚未加载书源，请点击下方同步订阅" : "输入书名/作者搜索，或点击上方书城分类")
                        .font(.system(size: 13.5))
                        .foregroundColor(.secondary)
                    if sources.isEmpty {
                        Button("同步默认阅读 3.0 书源") {
                            Task {
                                isSyncingSources = true
                                if let loaded = try? await LegadoBookSourceManager.shared.syncSubscription() {
                                    sources = loaded
                                } else {
                                    toastMsg = "书源同步失败，请检查网络"
                                }
                                isSyncingSources = false
                            }
                        }
                        .buttonStyle(.borderedProminent)
                    }
                }
                .padding()
                Spacer()
            } else {
                ScrollView {
                    LazyVStack(spacing: 10) {
                        ForEach(searchResults) { book in
                            HStack(spacing: 12) {
                                bookSpine(title: book.name, width: 46, height: 64)
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(book.name)
                                        .font(.system(size: 15, weight: .bold))
                                        .lineLimit(1)
                                    if !book.author.isEmpty {
                                        Text("作者：\(book.author)")
                                            .font(.system(size: 12))
                                            .foregroundColor(.secondary)
                                            .lineLimit(1)
                                    }
                                    if !book.lastChapter.isEmpty {
                                        Text("最新：\(book.lastChapter)")
                                            .font(.system(size: 11.5))
                                            .foregroundColor(.secondary)
                                            .lineLimit(1)
                                    }
                                    Text(book.sourceName)
                                        .font(.system(size: 10.5, weight: .medium))
                                        .foregroundColor(.accentColor)
                                        .padding(.horizontal, 6)
                                        .padding(.vertical, 2)
                                        .background(Color.accentColor.opacity(0.12))
                                        .clipShape(RoundedRectangle(cornerRadius: 6))
                                }
                                Spacer()
                                Button {
                                    addBookToShelf(book, chapter: nil)
                                    toastMsg = "已加入书架（与浏览器阅读模式互通）"
                                } label: {
                                    Label("书架", systemImage: "plus")
                                        .font(.system(size: 12, weight: .semibold))
                                        .lineLimit(1)
                                }
                                .buttonStyle(.bordered)
                            }
                            .padding(12)
                            .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
                            .onTapGesture {
                                openBookDetail(book)
                            }
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.bottom, 20)
                }
            }
        }
    }

    // MARK: - 右侧书架（与浏览器长按阅读模式互通）
    private var bookshelfView: some View {
        VStack(spacing: 10) {
            HStack {
                Text("已收藏与离线缓存（与浏览器长按阅读模式互通）")
                    .font(.system(size: 12))
                    .foregroundColor(.secondary)
                    .lineLimit(1)
                Spacer()
                Button {
                    reloadBookshelf()
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.system(size: 14, weight: .semibold))
                }
            }
            .padding(.horizontal, 16)

            if bookshelf.isEmpty {
                Spacer()
                VStack(spacing: 10) {
                    Image(systemName: "book.closed")
                        .font(.system(size: 40))
                        .foregroundColor(.accentColor.opacity(0.65))
                    Text("书架暂无书籍")
                        .font(.system(size: 14.5, weight: .medium))
                        .foregroundColor(.secondary)
                    Text("可在左侧书城搜索添加，或在浏览器阅读模式中收藏/缓存")
                        .font(.system(size: 12))
                        .foregroundColor(.secondary.opacity(0.8))
                        .multilineTextAlignment(.center)
                }
                .padding()
                Spacer()
            } else {
                ScrollView {
                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                        ForEach(bookshelf) { item in
                            VStack(alignment: .leading, spacing: 8) {
                                HStack(alignment: .top) {
                                    bookSpine(title: item.bookTitle, width: 42, height: 56)
                                    Spacer()
                                    HStack(spacing: 6) {
                                        Button {
                                            NovelReaderManager.shared.toggleFavorite(id: item.id)
                                            reloadBookshelf()
                                        } label: {
                                            Image(systemName: item.isFavorite ? "star.fill" : "star")
                                                .font(.system(size: 14))
                                                .foregroundColor(item.isFavorite ? .orange : .secondary)
                                        }
                                        Button {
                                            NovelReaderManager.shared.removeBook(id: item.id)
                                            reloadBookshelf()
                                        } label: {
                                            Image(systemName: "trash")
                                                .font(.system(size: 13.5))
                                                .foregroundColor(.secondary)
                                        }
                                    }
                                }
                                Text(item.bookTitle)
                                    .font(.system(size: 14, weight: .bold))
                                    .lineLimit(1)
                                Text(item.currentChapterTitle.isEmpty ? "点击继续阅读" : item.currentChapterTitle)
                                    .font(.system(size: 11.5))
                                    .foregroundColor(.secondary)
                                    .lineLimit(1)
                                HStack {
                                    Text(item.sourceHost)
                                        .font(.system(size: 10.5))
                                        .foregroundColor(.secondary)
                                        .lineLimit(1)
                                    Spacer()
                                    if !item.cachedChapters.isEmpty {
                                        Text("缓存\(item.cachedChapters.count)章")
                                            .font(.system(size: 10, weight: .semibold))
                                            .foregroundColor(.accentColor)
                                            .padding(.horizontal, 5)
                                            .padding(.vertical, 1.5)
                                            .background(Color.accentColor.opacity(0.12))
                                            .clipShape(RoundedRectangle(cornerRadius: 5))
                                    }
                                }
                            }
                            .padding(12)
                            .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
                            .onTapGesture { openShelfEntry(item) }
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.bottom, 22)
                }
            }
        }
    }

    // MARK: - 书城详情与目录 Sheet
    private func bookDetailSheet(book: LegadoSearchBook) -> some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(book.name).font(.system(size: 18, weight: .bold))
                        Text([book.author.isEmpty ? nil : "作者：\(book.author)", "书源：\(book.sourceName)"].compactMap { $0 }.joined(separator: " · "))
                            .font(.system(size: 12))
                            .foregroundColor(.secondary)
                    }
                    Spacer()
                    Button("加入书架") {
                        addBookToShelf(book, chapter: nil)
                        toastMsg = "已加入书架"
                    }
                    .buttonStyle(.bordered)
                }
                .padding(.horizontal, 16)
                .padding(.top, 12)

                if !book.intro.isEmpty {
                    Text(book.intro)
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                        .lineLimit(3)
                        .padding(.horizontal, 16)
                }

                if isLoadingToc {
                    Spacer()
                    HStack { Spacer(); ProgressView("正在加载目录..."); Spacer() }
                    Spacer()
                } else if detailToc.isEmpty {
                    Spacer()
                    HStack { Spacer(); Text("未解析到目录，可切换其他书源").foregroundColor(.secondary); Spacer() }
                    Spacer()
                } else {
                    List(Array(detailToc.enumerated()), id: \.offset) { idx, ch in
                        Button {
                            openChapter(book: book, toc: detailToc, index: idx)
                        } label: {
                            Text(ch.title)
                                .font(.system(size: 14))
                                .foregroundColor(.primary)
                                .lineLimit(1)
                        }
                    }
                    .listStyle(.plain)
                }
            }
            .navigationTitle("书籍详情")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { activeDetailBook = nil }
                }
            }
        }
    }

    // MARK: - 书源订阅管理 Sheet
    private var sourcesManagementSheet: some View {
        NavigationStack {
            List {
                Section("阅读 3.0 书源订阅地址") {
                    TextField("书源订阅 JSON URL", text: $subscriptionUrl)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    HStack {
                        Button(isSyncingSources ? "同步中..." : "同步订阅") {
                            Task {
                                isSyncingSources = true
                                do {
                                    sources = try await LegadoBookSourceManager.shared.syncSubscription(customUrl: subscriptionUrl)
                                    toastMsg = "已同步 \(sources.count) 条书源"
                                } catch {
                                    toastMsg = "同步失败：\(error.localizedDescription)"
                                }
                                isSyncingSources = false
                            }
                        }
                        .buttonStyle(.borderedProminent)
                        .disabled(isSyncingSources)

                        Button("粘贴 JSON") {
                            showPasteJsonAlert = true
                        }
                        .buttonStyle(.bordered)
                    }
                }

                Section("已加载书源（\(sources.filter { $0.enabled }.count)/\(sources.count)）") {
                    ForEach(sources) { src in
                        Toggle(isOn: Binding(
                            get: { src.enabled },
                            set: { val in
                                sources = LegadoBookSourceManager.shared.toggleSource(url: src.bookSourceUrl, enabled: val)
                            }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(src.bookSourceName).font(.system(size: 14, weight: .medium))
                                Text(src.bookSourceUrl).font(.system(size: 11)).foregroundColor(.secondary).lineLimit(1)
                            }
                        }
                    }
                }
            }
            .navigationTitle("书源管理")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showSourcesSheet = false }
                }
            }
            .alert("粘贴阅读 3.0 书源 JSON", isPresented: $showPasteJsonAlert) {
                TextField("[{\"bookSourceName\": ...}]", text: $pasteJsonText)
                Button("导入") {
                    if let parsed = try? LegadoBookSourceManager.shared.importSourcesFromText(pasteJsonText) {
                        sources = parsed
                        pasteJsonText = ""
                        toastMsg = "已导入 \(parsed.count) 条书源"
                    } else {
                        toastMsg = "JSON 格式无效"
                    }
                }
                Button("取消", role: .cancel) {}
            }
        }
    }

    private func reloadBookshelf() {
        bookshelf = NovelReaderManager.shared.loadBookshelf()
    }

    private func runSearch() {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return }
        Task {
            isSearching = true
            searchResults = await LegadoBookSourceManager.shared.searchAllEnabled(sources: sources, keyword: q)
            isSearching = false
        }
    }

    private func openBookDetail(_ book: LegadoSearchBook) {
        activeDetailBook = book
        detailToc = []
        isLoadingToc = true
        let src = sources.first { $0.bookSourceUrl == book.sourceUrl }
        Task {
            if let src {
                detailToc = await LegadoBookSourceManager.shared.fetchToc(source: src, bookUrl: book.bookUrl)
            }
            isLoadingToc = false
        }
    }

    private func addBookToShelf(_ book: LegadoSearchBook, chapter: NovelChapterData?) {
        let host = URL(string: book.bookUrl)?.host ?? book.sourceName
        let ch = chapter ?? NovelChapterData(
            url: book.bookUrl,
            title: book.lastChapter.isEmpty ? "目录" : book.lastChapter,
            paragraphs: [],
            prevUrl: nil,
            nextUrl: nil,
            tocUrl: book.bookUrl
        )
        NovelReaderManager.shared.saveBookProgress(
            bookTitle: book.name,
            sourceHost: host,
            chapter: ch,
            setFavorite: true
        )
        reloadBookshelf()
    }

    private func openChapter(book: LegadoSearchBook, toc: [LegadoTocChapter], index: Int) {
        guard index >= 0, index < toc.count else { return }
        let ch = toc[index]
        let src = sources.first { $0.bookSourceUrl == book.sourceUrl }
        let prev = index > 0 ? toc[index - 1].url : nil
        let next = index + 1 < toc.count ? toc[index + 1].url : nil
        Task {
            toastMsg = "正在加载章节..."
            if let loaded = await LegadoBookSourceManager.shared.fetchChapter(
                source: src,
                chapterUrl: ch.url,
                chapterTitleHint: ch.title,
                prevUrl: prev,
                nextUrl: next,
                tocUrl: book.bookUrl
            ) {
                activeDetailBook = nil
                activeReaderSource = src
                activeReaderToc = toc
                activeReaderBookTitle = book.name
                activeReaderChapter = loaded
                addBookToShelf(book, chapter: loaded)
            } else {
                toastMsg = "章节正文解析失败，请切换书源重试"
            }
        }
    }

    private func openShelfEntry(_ entry: NovelBookEntry) {
        if let cached = entry.cachedChapters.first(where: { $0.url == entry.currentChapterUrl }) ?? entry.cachedChapters.last,
           !cached.paragraphs.isEmpty {
            activeReaderSource = nil
            activeReaderToc = []
            activeReaderBookTitle = entry.bookTitle
            activeReaderChapter = cached
            return
        }
        Task {
            toastMsg = "正在加载章节..."
            if let fetched = await NovelReaderManager.shared.fetchChapter(from: entry.currentChapterUrl) {
                activeReaderSource = nil
                activeReaderToc = []
                activeReaderBookTitle = entry.bookTitle
                activeReaderChapter = fetched
            } else {
                toastMsg = "离线缓存为空且网络加载失败"
            }
        }
    }

    private func bookSpine(title: String, width: CGFloat, height: CGFloat) -> some View {
        let idx = abs(title.hashValue) % 5
        let colors: [(Color, Color)] = [
            (.blue, .indigo), (.cyan, .blue), (.mint, .teal), (.purple, .indigo), (.orange, .red)
        ]
        let pair = colors[idx]
        return ZStack {
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .fill(LinearGradient(colors: [pair.0, pair.1], startPoint: .topLeading, endPoint: .bottomTrailing))
            Text(String(title.prefix(4)))
                .font(.system(size: 10, weight: .bold))
                .foregroundColor(.white)
                .multilineTextAlignment(.center)
                .padding(4)
        }
        .frame(width: width, height: height)
    }
}
