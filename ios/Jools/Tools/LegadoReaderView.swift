import SwiftUI
import PhotosUI
import UniformTypeIdentifiers

struct LegadoReaderView: View {
    @ObservedObject var prefs: AppPreferences
    let initialTab: Int
    var onOpenBrowser: ((String) -> Void)?

    // 0 = 书城 (左侧), 1 = 书架 (右侧)
    @State private var selectedTab: Int

    init(prefs: AppPreferences, initialTab: Int = 0, onOpenBrowser: ((String) -> Void)? = nil) {
        self.prefs = prefs
        self.initialTab = initialTab
        self.onOpenBrowser = onOpenBrowser
        _selectedTab = State(initialValue: initialTab)
    }
    @State private var sources: [LegadoBookSource] = []
    @State private var subscriptionUrl: String = LegadoBookSourceManager.shared.subscriptionUrl
    @State private var isSyncingSources = false

    @State private var searchQuery = ""
    @FocusState private var isSearchFocused: Bool
    @State private var legadoSearchHistory: [String] = LegadoBookSourceManager.shared.getSearchHistory()
    @State private var showLegadoSearchHistory = false
    @State private var legadoHistoryExpanded = false
    @State private var isSearching = false
    @State private var hasSearched = false
    @State private var searchResults: [LegadoSearchBook] = []
    @State private var showShelfAddMenu = false
    @State private var showLocalBookImporter = false

    private var isInSearchResultsPage: Bool {
        selectedTab == 0 && (!searchResults.isEmpty || isSearching || hasSearched)
    }

    private func exitSearchResults() {
        searchResults = []
        searchQuery = ""
        isSearching = false
        hasSearched = false
    }
    @State private var hotBoardKey: String = "yuepiao"
    @State private var hotBooks: [LegadoHotRankBook] = []
    @State private var isLoadingHotRank = false

    @State private var bookshelf: [NovelBookEntry] = []
    @State private var editingShelfBook: NovelBookEntry? = nil
    @State private var pendingDeleteShelfBook: NovelBookEntry? = nil
    @State private var editBookTitleDraft: String = ""
    @State private var editBookCoverDraft: String = ""
    @State private var pickedCoverItem: PhotosPickerItem? = nil
    @State private var showSourcesSheet = false
    @State private var settingsTab = 0
    @State private var searchThreads: Int = LegadoBookSourceManager.shared.getSearchThreads()
    @State private var maxConcurrentDownloads: Int = LegadoBookSourceManager.shared.getMaxConcurrentDownloads()
    @State private var showPasteJsonAlert = false
    @State private var showJsonFileImporter = false
    @State private var showAddSubMenu = false
    @State private var showAddSubUrlSheet = false
    @State private var savedImports: [LegadoSavedImport] = []
    @State private var orderedSubscriptions: [LegadoBookSourceManager.LegadoSubscriptionItem] = []
    @State private var activeSourceName: String = LegadoBookSourceManager.shared.activeSourceName
    @State private var showSourcePickerSheet = false
    @State private var sourcePickerOpenedAt = Date.distantPast
    @State private var pasteImportName = ""
    @State private var pasteSubUrl = ""
    @State private var isImportingSubUrl = false
    @State private var renamingImport: LegadoSavedImport?
    @State private var deletingSubscriptionTarget: LegadoBookSourceManager.LegadoSubscriptionItem? = nil
    @State private var renameImportDraft = ""
    @State private var editImportUrlDraft = ""
    @State private var editImportJsonDraft = ""
    @State private var isSavingEditedImport = false
    @State private var pasteJsonText = ""
    @State private var toastMsg: String?

    @State private var activeDetailBook: LegadoSearchBook?
    @State private var detailToc: [LegadoTocChapter] = []
    @State private var isLoadingToc = false
    @State private var expandedTocGroups: Set<Int> = []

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
                    Image(systemName: "gearshape")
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
        .navigationBarBackButtonHidden(isInSearchResultsPage)
        .toolbar {
            ToolbarItem(placement: .topBarLeading) {
                if isInSearchResultsPage {
                    Button {
                        exitSearchResults()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "chevron.left")
                            Text("书城")
                        }
                    }
                }
            }
        }
        .simultaneousGesture(
            DragGesture(minimumDistance: 24, coordinateSpace: .local)
                .onEnded { val in
                    if isInSearchResultsPage && val.startLocation.x < 44 && val.translation.width > 64 && abs(val.translation.height) < 80 {
                        exitSearchResults()
                    }
                }
        )
        .onAppear {
            activeSourceName = LegadoBookSourceManager.shared.activeSourceName
            reloadBookshelf()
            Task {
                let loadedSources = await LegadoBookSourceManager.shared.loadSourcesAsync()
                sources = loadedSources
                savedImports = await LegadoBookSourceManager.shared.loadSavedImportsAsync()
                orderedSubscriptions = LegadoBookSourceManager.shared.getOrderedSubscriptions()
                if loadedSources.isEmpty {
                    isSyncingSources = true
                    if let synced = try? await LegadoBookSourceManager.shared.syncAllPresets() {
                        sources = synced
                    }
                    isSyncingSources = false
                }
            }
        }
        .task(id: hotBoardKey) {
            isLoadingHotRank = true
            hotBooks = []
            hotBooks = await LegadoBookSourceManager.shared.fetchHotRank(boardKey: hotBoardKey)
            isLoadingHotRank = false
        }
        .onChange(of: selectedTab) { tab in
            if tab == 1 { reloadBookshelf() }
        }
        .alert("确认移出书架", isPresented: Binding(get: { pendingDeleteShelfBook != nil }, set: { if !$0 { pendingDeleteShelfBook = nil } }), presenting: pendingDeleteShelfBook) { target in
            Button("移除", role: .destructive) {
                NovelReaderManager.shared.deleteBook(bookId: target.id)
                reloadBookshelf()
                pendingDeleteShelfBook = nil
                toastMsg = "已从书架移除"
            }
            Button("取消", role: .cancel) {
                pendingDeleteShelfBook = nil
            }
        } message: { target in
            Text("确定要将《\(target.bookTitle)》从书架移除吗？")
        }
        .sheet(item: $editingShelfBook) { target in
            NavigationStack {
                Form {
                    Section("书籍名称") {
                        TextField("输入书籍名称", text: $editBookTitleDraft)
                    }
                    Section("书籍封面") {
                        TextField("输入封面图片链接（留空用默认封面）", text: $editBookCoverDraft)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled(true)
                        PhotosPicker(selection: $pickedCoverItem, matching: .images) {
                            Label("从相册选择封面图片", systemImage: "photo.on.rectangle")
                        }
                    }
                    Section {
                        Button("恢复默认书名与封面", role: .destructive) {
                            NovelReaderManager.shared.restoreBookDefaultInfo(bookId: target.id)
                            reloadBookshelf()
                            editingShelfBook = nil
                            toastMsg = "已恢复默认书名与封面"
                        }
                    }
                }
                .navigationTitle("自定义书名与封面")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("取消") { editingShelfBook = nil }
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("保存") {
                            NovelReaderManager.shared.updateBookCustomInfo(
                                bookId: target.id,
                                newTitle: editBookTitleDraft,
                                newCoverUrl: editBookCoverDraft
                            )
                            reloadBookshelf()
                            editingShelfBook = nil
                        }
                    }
                }
                .onChange(of: pickedCoverItem) { newItem in
                    guard let newItem else { return }
                    Task {
                        if let data = try? await newItem.loadTransferable(type: Data.self) {
                            let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
                            let dir = docs.appendingPathComponent("book_covers", isDirectory: true)
                            try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
                            let safe = target.id.replacingOccurrences(of: "[^A-Za-z0-9_-]", with: "_", options: .regularExpression)
                            let dest = dir.appendingPathComponent("\(safe)_\(Int(Date().timeIntervalSince1970)).jpg")
                            try? data.write(to: dest)
                            editBookCoverDraft = dest.absoluteString
                        }
                    }
                }
            }
            .presentationDetents([.medium])
        }
        .sheet(item: $activeDetailBook) { book in
            bookDetailSheet(book: book)
        }
        .sheet(isPresented: $showSourcesSheet) {
            sourcesManagementSheet
        }
        .fullScreenCover(item: $activeReaderChapter) { ch in
            NovelReaderView(
                initialBookTitle: activeReaderBookTitle,
                initialChapter: ch,
                initialToc: activeReaderToc,
                initialSource: activeReaderSource,
                onOpenWebPage: onOpenBrowser.map { openFn in
                    { url in
                        activeReaderChapter = nil
                        openFn(url)
                    }
                },
                onClose: {
                    activeReaderChapter = nil
                    reloadBookshelf()
                },
                onOpenBookshelf: {
                    activeReaderChapter = nil
                    selectedTab = 1
                    reloadBookshelf()
                }
            )
        }
        .confirmationDialog("添加书籍到书架", isPresented: $showShelfAddMenu, titleVisibility: .visible) {
            Button("本地导入 (TXT)") {
                showLocalBookImporter = true
            }
            Button("去书城找书") {
                selectedTab = 0
            }
            Button("取消", role: .cancel) {}
        }
        .fileImporter(
            isPresented: $showLocalBookImporter,
            allowedContentTypes: [.plainText],
            allowsMultipleSelection: false
        ) { result in
            guard case .success(let urls) = result, let url = urls.first else { return }
            let accessed = url.startAccessingSecurityScopedResource()
            defer { if accessed { url.stopAccessingSecurityScopedResource() } }
            let title = url.deletingPathExtension().lastPathComponent
            if let data = try? Data(contentsOf: url),
               let entry = NovelReaderManager.shared.importLocalTxtBook(title: title, data: data) {
                reloadBookshelf()
                toastMsg = "已导入《\(entry.bookTitle)》(\(entry.cachedChapters.count)章)"
            } else {
                toastMsg = "导入失败，请确认文件为 TXT 格式"
            }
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

        return VStack(spacing: 10) {
            VStack(spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .foregroundColor(.secondary)
                    TextField("搜索书名或作者", text: $searchQuery)
                        .focused($isSearchFocused)
                        .submitLabel(.search)
                        .onSubmit { runSearch() }
                        .onChange(of: isSearchFocused) { focused in
                            if focused {
                                if !legadoSearchHistory.isEmpty {
                                    showLegadoSearchHistory = true
                                    legadoHistoryExpanded = false
                                }
                            } else {
                                DispatchQueue.main.asyncAfter(deadline: .now() + 0.16) {
                                    if !isSearchFocused {
                                        showLegadoSearchHistory = false
                                    }
                                }
                            }
                        }
                        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.12) {
                                if !isSearchFocused {
                                    showLegadoSearchHistory = false
                                }
                            }
                        }
                    if !searchQuery.isEmpty {
                        Button {
                            exitSearchResults()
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
                .onTapGesture {
                    isSearchFocused = true
                    if !legadoSearchHistory.isEmpty {
                        showLegadoSearchHistory = true
                    }
                }

                if showLegadoSearchHistory && !legadoSearchHistory.isEmpty {
                    ScrollView(.vertical, showsIndicators: true) {
                        LazyVStack(spacing: 0) {
                            ForEach(Array(legadoSearchHistory.enumerated()), id: \.element) { idx, hist in
                                HStack(spacing: 8) {
                                    Button {
                                        searchQuery = hist
                                        runSearch()
                                    } label: {
                                        HStack(spacing: 8) {
                                            Image(systemName: "clock.arrow.circlepath")
                                                .font(.system(size: 12))
                                                .foregroundColor(.secondary)
                                            Text(hist)
                                                .font(.system(size: 13))
                                                .foregroundColor(.primary)
                                                .lineLimit(1)
                                            Spacer()
                                        }
                                        .contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)
                                    Button {
                                        legadoSearchHistory = LegadoBookSourceManager.shared.removeSearchHistory(hist)
                                        if legadoSearchHistory.isEmpty { showLegadoSearchHistory = false }
                                    } label: {
                                        Image(systemName: "xmark")
                                            .font(.system(size: 11.5))
                                            .foregroundColor(.secondary)
                                            .frame(width: 24, height: 24)
                                    }
                                    .buttonStyle(.plain)
                                }
                                .padding(.horizontal, 10)
                                .frame(height: 38)
                                if idx < legadoSearchHistory.count - 1 {
                                    Divider()
                                }
                            }
                        }
                    }
                    .frame(height: min(CGFloat(legadoSearchHistory.count) * 38.0, 5.0 * 38.0))
                    .background(Color.primary.opacity(0.04))
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                }

                HStack {
                    Text(isSyncingSources ? "正在同步书源..." : "已订阅 \(enabledCount)/\(sources.count) 个书源")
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

            if isSearching || isSyncingSources {
                Spacer()
                LegadoSearchLoadingView(isSyncingSources: isSyncingSources)
                Spacer()
            } else if searchResults.isEmpty {
                hotRankSection
            } else {
                HStack {
                    Button {
                        searchResults = []
                        searchQuery = ""
                    } label: {
                        Label("返回书城热榜", systemImage: "chevron.left")
                            .font(.system(size: 13, weight: .medium))
                    }
                    Spacer()
                    Text("共 \(searchResults.count) 条结果")
                        .font(.system(size: 12))
                        .foregroundColor(.secondary)
                }
                .padding(.horizontal, 16)

                ScrollView {
                    LazyVStack(spacing: 10) {
                        ForEach(searchResults) { book in
                            HStack(spacing: 12) {
                                if let curl = URL(string: book.coverUrl), !book.coverUrl.isEmpty {
                                    AsyncImage(url: curl) { phase in
                                        if let img = phase.image {
                                            img.resizable().scaledToFill()
                                        } else {
                                            bookSpine(title: book.name, width: 46, height: 64)
                                        }
                                    }
                                    .frame(width: 46, height: 64)
                                    .clipShape(RoundedRectangle(cornerRadius: 7, style: .continuous))
                                } else {
                                    bookSpine(title: book.name, width: 46, height: 64)
                                }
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
                                    toastMsg = "已加入书架"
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
                Text("已收藏与离线缓存")
                    .font(.system(size: 12))
                    .foregroundColor(.secondary)
                    .lineLimit(1)
                Spacer()
                HStack(spacing: 14) {
                    Button {
                        showLocalBookImporter = true
                    } label: {
                        Image(systemName: "plus")
                            .font(.system(size: 16, weight: .semibold))
                    }
                    Button {
                        reloadBookshelf()
                    } label: {
                        Image(systemName: "arrow.clockwise")
                            .font(.system(size: 14, weight: .semibold))
                    }
                }
            }
            .padding(.horizontal, 16)

            let rowCount = max(3, (bookshelf.count + 2) / 3)
            ScrollView {
                LazyVStack(spacing: 14) {
                    ForEach(0..<rowCount, id: \.self) { rowIdx in
                        shelfRowView(rowIdx: rowIdx)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 24)
            }
        }
    }

    @ViewBuilder
    private var hotRankSection: some View {
        ScrollView {
            LazyVStack(spacing: 10) {
                if sources.isEmpty {
                    HStack {
                        Text("尚未加载书源，同步后即可点击热榜搜书")
                            .font(.system(size: 12.5))
                            .foregroundColor(.secondary)
                        Spacer()
                        Button("同步书源") {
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
                        .controlSize(.small)
                    }
                    .padding(12)
                    .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 16)
                }

                HStack {
                    Label("起点中文网 · 阅读热榜", systemImage: "flame.fill")
                        .font(.system(size: 14.5, weight: .bold))
                        .foregroundColor(.primary)
                    Spacer()
                    Button {
                        Task {
                            isLoadingHotRank = true
                            hotBooks = await LegadoBookSourceManager.shared.fetchHotRank(boardKey: hotBoardKey)
                            isLoadingHotRank = false
                        }
                    } label: {
                        Image(systemName: "arrow.clockwise")
                            .font(.system(size: 13.5, weight: .semibold))
                    }
                }
                .padding(.top, 4)

                HStack(spacing: 8) {
                    ForEach([("yuepiao", "月票榜"), ("hotsales", "畅销榜"), ("recom", "推荐榜")], id: \.0) { key, title in
                        Button {
                            hotBoardKey = key
                        } label: {
                            Text(title)
                                .font(.system(size: 12, weight: .semibold))
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(hotBoardKey == key ? Color.accentColor : Color.primary.opacity(0.06))
                                .foregroundColor(hotBoardKey == key ? .white : .primary)
                                .clipShape(Capsule())
                        }
                    }
                    Spacer()
                }

                if isLoadingHotRank && hotBooks.isEmpty {
                    ProgressView()
                        .padding(.vertical, 28)
                } else {
                    ForEach(hotBooks) { book in
                        hotRankRow(book: book)
                            .id("\(hotBoardKey)_\(book.rank)_\(book.title)")
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 22)
        }
    }

    @ViewBuilder
    private func hotRankRow(book: LegadoHotRankBook) -> some View {
        let rankColor: Color = book.rank == 1 ? .orange : (book.rank == 2 ? .gray : (book.rank == 3 ? .brown : .accentColor))
        HStack(spacing: 10) {
            Text("\(book.rank)")
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(rankColor)
                .frame(width: 24, height: 24)
                .background(rankColor.opacity(0.15))
                .clipShape(Circle())
            SmartCoverThumbView(title: book.title, author: book.author, coverUrl: book.coverUrl, width: 38, height: 52)
            VStack(alignment: .leading, spacing: 2) {
                Text(book.title)
                    .font(.system(size: 14.5, weight: .bold))
                    .lineLimit(1)
                let meta = [book.author.isEmpty ? nil : book.author, book.category.isEmpty ? nil : book.category].compactMap { $0 }.joined(separator: " · ")
                if !meta.isEmpty {
                    Text(meta)
                        .font(.system(size: 11.5))
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                }
                if !book.intro.isEmpty {
                    Text(book.intro)
                        .font(.system(size: 11))
                        .foregroundColor(.secondary.opacity(0.8))
                        .lineLimit(1)
                }
            }
            Spacer()
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 16)
        .onTapGesture {
            searchQuery = book.title
            runSearch()
        }
    }

    @ViewBuilder
    private func shelfRowView(rowIdx: Int) -> some View {
        VStack(spacing: 6) {
            HStack(alignment: .bottom, spacing: 10) {
                ForEach(0..<3, id: \.self) { col in
                    let idx = rowIdx * 3 + col
                    if idx < bookshelf.count {
                        shelfBookSlot(item: bookshelf[idx])
                    } else {
                        shelfEmptySlot
                    }
                }
            }
            RoundedRectangle(cornerRadius: 5, style: .continuous)
                .fill(
                    LinearGradient(
                        colors: [Color(red: 0.84, green: 0.71, blue: 0.55).opacity(0.6), Color(red: 0.65, green: 0.49, blue: 0.32).opacity(0.75)],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )
                .frame(height: 10)
                .shadow(color: .black.opacity(0.15), radius: 2, y: 2)
        }
    }

    @ViewBuilder
    private func shelfBookSlot(item: NovelBookEntry) -> some View {
        VStack(spacing: 5) {
            SmartCoverThumbView(title: item.bookTitle, coverUrl: item.coverUrl ?? "", width: 82, height: 112)
                .frame(maxWidth: .infinity)
            Text(item.bookTitle)
                .font(.system(size: 11.5, weight: .semibold))
                .lineLimit(1)
        }
        .padding(7)
        .frame(maxWidth: .infinity)
        .frame(height: 150)
        .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 16)
        .onTapGesture { openShelfEntry(item) }
        .contextMenu {
            Button {
                openShelfEntry(item)
            } label: {
                Label("继续阅读", systemImage: "book")
            }

            if let webUrl = (item.currentChapterUrl.hasPrefix("http") ? item.currentChapterUrl : (item.tocUrl?.hasPrefix("http") == true ? item.tocUrl : nil)) {
                Button {
                    onOpenBrowser?(webUrl)
                } label: {
                    Label("打开原网页", systemImage: "safari")
                }
            }

            Button {
                editBookTitleDraft = item.bookTitle
                editBookCoverDraft = item.coverUrl ?? ""
                pickedCoverItem = nil
                editingShelfBook = item
            } label: {
                Label("自定义书名与封面", systemImage: "square.and.pencil")
            }

            Button(role: .destructive) {
                pendingDeleteShelfBook = item
            } label: {
                Label("从书架移除", systemImage: "trash")
            }
        }
    }

    @ViewBuilder
    private var shelfEmptySlot: some View {
        VStack(spacing: 4) {
            Image(systemName: "plus")
                .font(.system(size: 16, weight: .medium))
                .foregroundColor(.secondary.opacity(0.55))
            Text("本地导入")
                .font(.system(size: 10.5))
                .foregroundColor(.secondary.opacity(0.65))
        }
        .frame(maxWidth: .infinity)
        .frame(height: 150)
        .background(Color.primary.opacity(0.03))
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .strokeBorder(Color.secondary.opacity(0.22), lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .onTapGesture { showShelfAddMenu = true }
    }

    // MARK: - 书城详情与目录 Sheet
    private func bookDetailSheet(book: LegadoSearchBook) -> some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 10) {
                HStack(alignment: .top, spacing: 12) {
                    if let curl = URL(string: book.coverUrl), !book.coverUrl.isEmpty {
                        AsyncImage(url: curl) { phase in
                            if let img = phase.image {
                                img.resizable().scaledToFill()
                            } else {
                                bookSpine(title: book.name, width: 64, height: 88)
                            }
                        }
                        .frame(width: 64, height: 88)
                        .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                    } else {
                        bookSpine(title: book.name, width: 64, height: 88)
                    }
                    VStack(alignment: .leading, spacing: 5) {
                        Text(book.name)
                            .font(.system(size: 17.5, weight: .bold))
                            .lineLimit(2)
                        if !book.author.isEmpty {
                            Text("作者：\(book.author)")
                                .font(.system(size: 12))
                                .foregroundColor(.secondary)
                        }
                        HStack {
                            Text(book.sourceName)
                                .font(.system(size: 10.5, weight: .medium))
                                .foregroundColor(.accentColor)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2)
                                .background(Color.accentColor.opacity(0.12))
                                .clipShape(RoundedRectangle(cornerRadius: 6))
                            Spacer()
                            Button("加入书架") {
                                addBookToShelf(book, chapter: nil)
                                toastMsg = "已加入书架"
                            }
                            .buttonStyle(.bordered)
                            .controlSize(.small)
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 12)

                if !book.lastChapter.isEmpty {
                    Text("最新章节：\(book.lastChapter)")
                        .font(.system(size: 12))
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                        .padding(.horizontal, 16)
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("剧情简介")
                        .font(.system(size: 12.5, weight: .semibold))
                    Text(book.intro.isEmpty ? (isLoadingToc ? "正在加载简介..." : "该书源未提供剧情简介") : book.intro)
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                        .lineLimit(5)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(12)
                .background(Color.primary.opacity(0.05))
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .padding(.horizontal, 16)

                Text("目录章节 (共 \(detailToc.count) 章)")
                    .font(.system(size: 13.5, weight: .semibold))
                    .padding(.horizontal, 16)

                if isLoadingToc {
                    Spacer()
                    HStack { Spacer(); ProgressView("正在加载目录..."); Spacer() }
                    Spacer()
                } else if detailToc.isEmpty {
                    Spacer()
                    HStack { Spacer(); Text("未解析到目录，可切换其他书源").foregroundColor(.secondary); Spacer() }
                    Spacer()
                } else {
                    let groupCount = (detailToc.count + 99) / 100
                    List {
                        ForEach(0..<groupCount, id: \.self) { gIdx in
                            let start = gIdx * 100
                            let end = min(detailToc.count, start + 100)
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
                                    Button {
                                        openChapter(book: book, toc: detailToc, index: idx)
                                    } label: {
                                        Text(detailToc[idx].title)
                                            .font(.system(size: 13.5))
                                            .foregroundColor(.primary)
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
            .navigationTitle("书籍详情")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { activeDetailBook = nil }
                }
            }
        }
    }

    // MARK: - 订阅源管理 Sheet
    private var sourcesManagementSheet: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker("", selection: $settingsTab) {
                    Text("书源管理").tag(0)
                    Text("通用设置").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)
                .padding(.vertical, 8)

                if settingsTab == 1 {
                    Form {
                        Section {
                            VStack(alignment: .leading, spacing: 8) {
                                HStack {
                                    Text("多线程并发搜索")
                                        .font(.system(size: 14.5, weight: .semibold))
                                    Spacer()
                                    Text("\(searchThreads) 线程")
                                        .font(.system(size: 13.5, weight: .bold))
                                        .foregroundColor(.accentColor)
                                }
                                Slider(
                                    value: Binding(
                                        get: { Double(searchThreads) },
                                        set: { v in
                                            let t = max(1, min(256, Int(v.rounded())))
                                            searchThreads = t
                                            LegadoBookSourceManager.shared.setSearchThreads(t)
                                        }
                                    ),
                                    in: 1...256,
                                    step: 1
                                )
                                Stepper(
                                    "微调线程数：\(searchThreads)",
                                    value: Binding(
                                        get: { searchThreads },
                                        set: { v in
                                            let t = max(1, min(256, v))
                                            searchThreads = t
                                            LegadoBookSourceManager.shared.setSearchThreads(t)
                                        }
                                    ),
                                    in: 1...256
                                )
                                .font(.system(size: 13))
                            }
                        } header: {
                            Text("搜索性能")
                        } footer: {
                            Text("同时并发搜索多个书源站点，线程越高搜索越快（范围 1 ~ 256，默认 16）。")
                        }

                        Section {
                            Stepper(
                                "同时最大下载数量：\(maxConcurrentDownloads) 个",
                                value: Binding(
                                    get: { maxConcurrentDownloads },
                                    set: { v in
                                        let c = max(1, min(8, v))
                                        maxConcurrentDownloads = c
                                        LegadoBookSourceManager.shared.setMaxConcurrentDownloads(c)
                                    }
                                ),
                                in: 1...8
                            )
                            .font(.system(size: 14))
                        } header: {
                            Text("下载并发")
                        } footer: {
                            Text("控制小说缓存与下载时的最大同时下载任务数（范围 1 ~ 8，默认 3）。")
                        }
                    }
                } else {
                    List {
                Section {
                    Button {
                        sourcePickerOpenedAt = Date()
                        showSourcePickerSheet = true
                        Task { @MainActor in
                            orderedSubscriptions = LegadoBookSourceManager.shared.getOrderedSubscriptions()
                        }
                    } label: {
                        HStack {
                            Text("更换源地址")
                                .font(.system(size: 15, weight: .medium))
                                .foregroundColor(.primary)
                            Spacer()
                            Text(isSyncingSources ? "同步中..." : activeSourceName)
                                .font(.system(size: 13.5))
                                .foregroundColor(.accentColor)
                                .lineLimit(1)
                            Image(systemName: "chevron.right")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundColor(.secondary)
                        }
                    }
                    Button {
                        showAddSubMenu = true
                    } label: {
                        Label("添加订阅", systemImage: "plus.circle")
                            .font(.system(size: 14.5, weight: .medium))
                    }
                }

                Section {
                    ForEach(Array(sources.enumerated()), id: \.offset) { _, src in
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
                } header: {
                    HStack(spacing: 10) {
                        Text("已加载书源（\(sources.filter { $0.enabled }.count)/\(sources.count)）")
                            .lineLimit(1)
                        Spacer()
                        Button("全选") {
                            sources = LegadoBookSourceManager.shared.setAllSourcesEnabled(true)
                        }
                        .font(.system(size: 12.5, weight: .medium))
                        .lineLimit(1)
                        Button("反选") {
                            sources = LegadoBookSourceManager.shared.invertAllSourcesEnabled()
                        }
                        .font(.system(size: 12.5, weight: .medium))
                        .lineLimit(1)
                    }
                    .textCase(nil)
                }
            }
                }
            }
            .navigationTitle("书城设置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showSourcesSheet = false }
                }
            }
            .sheet(isPresented: $showSourcePickerSheet) {
                sourcePickerSheetContent
            }
            .confirmationDialog("添加订阅", isPresented: $showAddSubMenu, titleVisibility: .visible) {
                Button("选择文件") {
                    showJsonFileImporter = true
                }
                Button("添加订阅链接") {
                    pasteImportName = ""
                    pasteSubUrl = ""
                    showAddSubUrlSheet = true
                }
                Button("粘贴 JSON") {
                    pasteImportName = ""
                    pasteJsonText = ""
                    showPasteJsonAlert = true
                }
                Button("取消", role: .cancel) {}
            }
            .fileImporter(
                isPresented: $showJsonFileImporter,
                allowedContentTypes: [.json, .plainText],
                allowsMultipleSelection: false
            ) { result in
                guard case .success(let urls) = result, let url = urls.first else { return }
                let accessed = url.startAccessingSecurityScopedResource()
                defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                let fileName = url.deletingPathExtension().lastPathComponent
                if let text = try? String(contentsOf: url, encoding: .utf8), !text.isEmpty {
                    if let parsed = try? LegadoBookSourceManager.shared.importSourcesFromText(text, importName: fileName) {
                        sources = parsed
                        savedImports = LegadoBookSourceManager.shared.loadSavedImports()
            orderedSubscriptions = LegadoBookSourceManager.shared.getOrderedSubscriptions()
                        activeSourceName = LegadoBookSourceManager.shared.activeSourceName
                        pasteJsonText = ""
                        pasteImportName = ""
                        toastMsg = "已从文件导入 \(parsed.count) 条书源"
                    } else {
                        toastMsg = "文件中的 JSON 格式无效"
                    }
                } else {
                    toastMsg = "读取文件失败"
                }
            }
            .sheet(isPresented: $showAddSubUrlSheet) {
                addSubUrlSheetContent
            }
            .sheet(isPresented: $showPasteJsonAlert) {
                pasteJsonSheetContent
            }
            .sheet(item: $renamingImport) { target in
                editSavedImportSheetContent(target)
            }
        }
    }

    private var sourcePickerSheetContent: some View {
        NavigationStack {
            List {
                Section("书源列表（长按可拖动排序）") {
                    ForEach(orderedSubscriptions) { item in
                        HStack(spacing: 8) {
                            Button {
                                if let imp = item.savedImport {
                                    if let loaded = try? LegadoBookSourceManager.shared.activateSavedImport(imp) {
                                        sources = loaded
                                        LegadoBookSourceManager.shared.activeSourceName = imp.name
                                        activeSourceName = imp.name
                                        showSourcePickerSheet = false
                                        toastMsg = "已切换到「\(imp.name)」(\(loaded.count)条)"
                                    }
                                } else if let preset = item.preset {
                                    let u = preset.urls.first ?? ""
                                    subscriptionUrl = u
                                    showSourcePickerSheet = false
                                    Task {
                                        isSyncingSources = true
                                        if let loaded = try? await LegadoBookSourceManager.shared.syncSubscription(customUrl: u) {
                                            sources = loaded
                                            LegadoBookSourceManager.shared.activeSourceName = preset.name
                                            activeSourceName = preset.name
                                            toastMsg = "已切换到 \(preset.name) (\(loaded.count)条)"
                                        } else {
                                            toastMsg = "同步失败，请重试"
                                        }
                                        isSyncingSources = false
                                    }
                                }
                            } label: {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.name)
                                        .font(.system(size: 14, weight: .semibold))
                                        .foregroundColor(activeSourceName == item.name ? .accentColor : .primary)
                                        .lineLimit(1)
                                    Text(item.subtitle)
                                        .font(.system(size: 11))
                                        .foregroundColor(.secondary)
                                }
                            }
                            .buttonStyle(.plain)
                            Spacer()
                            Button {
                                if let imp = item.savedImport {
                                    if let loaded = try? LegadoBookSourceManager.shared.activateSavedImport(imp) {
                                        sources = loaded
                                        LegadoBookSourceManager.shared.activeSourceName = imp.name
                                        activeSourceName = imp.name
                                        toastMsg = "已更新「\(imp.name)」"
                                    }
                                } else if let preset = item.preset {
                                    let u = preset.urls.first ?? ""
                                    Task {
                                        isSyncingSources = true
                                        if let loaded = try? await LegadoBookSourceManager.shared.syncSubscription(customUrl: u) {
                                            sources = loaded
                                            LegadoBookSourceManager.shared.activeSourceName = preset.name
                                            activeSourceName = preset.name
                                            toastMsg = "已更新 \(preset.name)"
                                        } else {
                                            toastMsg = "更新失败"
                                        }
                                        isSyncingSources = false
                                    }
                                }
                            } label: {
                                Image(systemName: "arrow.clockwise").font(.system(size: 14))
                            }
                            .buttonStyle(.borderless)
                            Button {
                                if item.isPreset {
                                    toastMsg = "默认源不允许编辑"
                                } else if let imp = item.savedImport {
                                    renameImportDraft = imp.name
                                    editImportUrlDraft = imp.sourceUrl
                                    editImportJsonDraft = imp.jsonText.count <= 30_000 ? imp.jsonText : ""
                                    renamingImport = imp
                                }
                            } label: {
                                Image(systemName: "pencil")
                                    .font(.system(size: 14))
                                    .foregroundColor(item.isPreset ? .secondary.opacity(0.4) : .accentColor)
                            }
                            .buttonStyle(.borderless)
                            Button(role: .destructive) {
                                if Date().timeIntervalSince(sourcePickerOpenedAt) >= 0.35 {
                                    deletingSubscriptionTarget = item
                                }
                            } label: {
                                Image(systemName: "trash").font(.system(size: 14)).foregroundColor(.red)
                            }
                            .buttonStyle(.borderless)
                        }
                    }
                    .onMove { from, to in
                        orderedSubscriptions.move(fromOffsets: from, toOffset: to)
                        LegadoBookSourceManager.shared.saveSubscriptionOrder(orderedSubscriptions.map { $0.id })
                    }
                }
            }
            .navigationTitle("已保存的书源管理列表")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { showSourcePickerSheet = false }
                }
            }
            .alert(
                "确认删除订阅源",
                isPresented: Binding(
                    get: { deletingSubscriptionTarget != nil },
                    set: { if !$0 { deletingSubscriptionTarget = nil } }
                ),
                presenting: deletingSubscriptionTarget
            ) { target in
                Button("删除", role: .destructive) {
                    if target.isPreset {
                        LegadoBookSourceManager.shared.deletePresetSubscription(name: target.name)
                        orderedSubscriptions = LegadoBookSourceManager.shared.getOrderedSubscriptions()
                        toastMsg = "已删除默认源「\(target.name)」"
                    } else if let imp = target.savedImport {
                        savedImports = LegadoBookSourceManager.shared.deleteSavedImport(id: imp.id)
                        orderedSubscriptions = LegadoBookSourceManager.shared.getOrderedSubscriptions()
                        toastMsg = "已删除「\(target.name)」"
                    }
                    deletingSubscriptionTarget = nil
                }
                Button("取消", role: .cancel) {
                    deletingSubscriptionTarget = nil
                }
            } message: { target in
                Text("确定要删除「\(target.name)」吗？")
            }
        }
    }

    private var addSubUrlSheetContent: some View {
        NavigationStack {
            VStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 6) {
                    Text("订阅名称")
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                    TextField("例如：我的精选书源（选填）", text: $pasteImportName)
                        .textFieldStyle(.roundedBorder)
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text("订阅链接")
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                    TextField("https://.../bookSource.json", text: $pasteSubUrl)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .textFieldStyle(.roundedBorder)
                }

                if isImportingSubUrl {
                    VStack(spacing: 6) {
                        ProgressView("正在下载并解析书源...")
                        Text("文件较大时可能需要几十秒，请勿关闭窗口")
                            .font(.system(size: 11.5))
                            .foregroundColor(.secondary)
                    }
                }
                Spacer()
            }
            .padding(16)
            .navigationTitle("添加订阅链接")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { showAddSubUrlSheet = false }
                        .disabled(isImportingSubUrl)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(isImportingSubUrl ? "添加中..." : "添加") {
                        let subUrl = pasteSubUrl.trimmingCharacters(in: .whitespacesAndNewlines)
                        isImportingSubUrl = true
                        Task {
                            do {
                                let parsed = try await LegadoBookSourceManager.shared.importSourcesFromUrl(subUrl, importName: pasteImportName)
                                sources = parsed
                                savedImports = LegadoBookSourceManager.shared.loadSavedImports()
            orderedSubscriptions = LegadoBookSourceManager.shared.getOrderedSubscriptions()
                                activeSourceName = LegadoBookSourceManager.shared.activeSourceName
                                pasteImportName = ""
                                pasteSubUrl = ""
                                showAddSubUrlSheet = false
                                toastMsg = "已添加订阅 \(parsed.count) 条书源"
                            } catch {
                                toastMsg = "订阅添加失败: \(error.localizedDescription)"
                            }
                            isImportingSubUrl = false
                        }
                    }
                    .disabled(isImportingSubUrl || pasteSubUrl.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
        }
        .presentationDetents([.height(270)])
        .interactiveDismissDisabled(isImportingSubUrl)
    }

    private var pasteJsonSheetContent: some View {
        NavigationStack {
            VStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 6) {
                    Text("订阅名称")
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                    TextField("例如：我的精选书源（选填）", text: $pasteImportName)
                        .textFieldStyle(.roundedBorder)
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text("JSON 配置")
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                    TextEditor(text: $pasteJsonText)
                        .font(.system(size: 13))
                        .padding(8)
                        .background(Color.primary.opacity(0.05))
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .stroke(Color.secondary.opacity(0.25), lineWidth: 1)
                        )
                }
            }
            .padding(16)
            .navigationTitle("粘贴 JSON")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { showPasteJsonAlert = false }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("添加") {
                        if let parsed = try? LegadoBookSourceManager.shared.importSourcesFromText(pasteJsonText, importName: pasteImportName) {
                            sources = parsed
                            savedImports = LegadoBookSourceManager.shared.loadSavedImports()
            orderedSubscriptions = LegadoBookSourceManager.shared.getOrderedSubscriptions()
                            activeSourceName = LegadoBookSourceManager.shared.activeSourceName
                            pasteJsonText = ""
                            pasteImportName = ""
                            showPasteJsonAlert = false
                            toastMsg = "已添加 \(parsed.count) 条书源"
                        } else {
                            toastMsg = "JSON 格式无效"
                        }
                    }
                    .disabled(pasteJsonText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    @ViewBuilder
    private func editSavedImportSheetContent(_ target: LegadoSavedImport) -> some View {
        let isUrlSource = !target.sourceUrl.isEmpty
        NavigationStack {
            VStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 6) {
                    Text("订阅名称")
                        .font(.system(size: 12.5))
                        .foregroundColor(.secondary)
                    TextField("订阅名称", text: $renameImportDraft)
                        .textFieldStyle(.roundedBorder)
                }

                if isUrlSource {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("订阅链接")
                            .font(.system(size: 12.5))
                            .foregroundColor(.secondary)
                        TextField("https://.../bookSource.json", text: $editImportUrlDraft)
                            .keyboardType(.URL)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .textFieldStyle(.roundedBorder)
                    }
                    Spacer()
                } else {
                    let isLargeJson = target.jsonText.count > 30_000
                    if isLargeJson {
                        Text("原配置较大（\(target.sourceCount) 条），为防卡顿已折叠。仅改名可直接保存，或粘贴新 JSON 覆盖。")
                            .font(.system(size: 11.5))
                            .foregroundColor(.secondary)
                    }
                    VStack(alignment: .leading, spacing: 6) {
                        Text(isLargeJson ? "新 JSON 配置（留空保留原配置）" : "JSON 配置")
                            .font(.system(size: 12.5))
                            .foregroundColor(.secondary)
                        TextEditor(text: $editImportJsonDraft)
                            .font(.system(size: 13))
                            .padding(8)
                            .background(Color.primary.opacity(0.05))
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .stroke(Color.secondary.opacity(0.25), lineWidth: 1)
                            )
                    }
                }

                if isSavingEditedImport {
                    ProgressView("正在更新订阅...")
                }
            }
            .padding(16)
            .navigationTitle(isUrlSource ? "编辑订阅链接" : "编辑订阅配置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { renamingImport = nil }
                        .disabled(isSavingEditedImport)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(isSavingEditedImport ? "保存中..." : "保存") {
                        isSavingEditedImport = true
                        Task {
                            do {
                                let parsed: [LegadoBookSource]
                                if isUrlSource {
                                    parsed = try await LegadoBookSourceManager.shared.updateSavedImportFromUrl(
                                        id: target.id,
                                        newName: renameImportDraft,
                                        newUrl: editImportUrlDraft
                                    )
                                } else if target.jsonText.count > 30_000 && editImportJsonDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                    _ = LegadoBookSourceManager.shared.renameSavedImport(id: target.id, newName: renameImportDraft)
                                    parsed = sources
                                } else {
                                    parsed = try await LegadoBookSourceManager.shared.updateSavedImportConfig(
                                        id: target.id,
                                        newName: renameImportDraft,
                                        newJsonText: editImportJsonDraft
                                    )
                                }
                                if activeSourceName == target.name || activeSourceName == renameImportDraft.trimmingCharacters(in: .whitespacesAndNewlines) {
                                    sources = parsed
                                    activeSourceName = LegadoBookSourceManager.shared.activeSourceName
                                }
                                savedImports = await LegadoBookSourceManager.shared.loadSavedImportsAsync()
                                orderedSubscriptions = LegadoBookSourceManager.shared.getOrderedSubscriptions()
                                renamingImport = nil
                                toastMsg = "已更新订阅 (\(parsed.count)条)"
                            } catch {
                                toastMsg = "更新失败: \(error.localizedDescription)"
                            }
                            isSavingEditedImport = false
                        }
                    }
                    .disabled(
                        isSavingEditedImport ||
                        renameImportDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
                        (isUrlSource ? editImportUrlDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty : (target.jsonText.count <= 30_000 && editImportJsonDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty))
                    )
                }
            }
        }
        .presentationDetents(isUrlSource ? [.height(270)] : [.medium, .large])
        .interactiveDismissDisabled(isSavingEditedImport)
    }

    private func reloadBookshelf() {
        let loaded = NovelReaderManager.shared.getBookshelf()
        bookshelf = loaded
        let missing = loaded.filter { ($0.coverUrl ?? "").isEmpty && (!($0.tocUrl ?? "").isEmpty || $0.currentChapterUrl.hasPrefix("http")) }
        if !missing.isEmpty {
            Task {
                var changed = false
                for entry in missing.prefix(12) {
                    let targetUrl = (entry.tocUrl?.isEmpty == false) ? entry.tocUrl! : entry.currentChapterUrl
                    let src = sources.first { $0.bookSourceUrl == (entry.sourceUrl ?? "") }
                        ?? sources.first { !entry.sourceHost.isEmpty && $0.bookSourceUrl.contains(entry.sourceHost) }
                    var cover = await LegadoBookSourceManager.shared.fetchCoverFallback(source: src, bookUrl: targetUrl)
                    if cover.isEmpty {
                        cover = await LegadoBookSourceManager.shared.scrapeCoverUrlByTitle(title: entry.bookTitle)
                    }
                    if !cover.isEmpty {
                        NovelReaderManager.shared.updateBookMeta(bookTitle: entry.bookTitle, url: entry.currentChapterUrl, coverUrl: cover, sourceUrl: entry.sourceUrl ?? "")
                        changed = true
                    }
                }
                if changed {
                    bookshelf = NovelReaderManager.shared.getBookshelf()
                }
            }
        }
    }

    private func runSearch() {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return }
        isSearchFocused = false
        showLegadoSearchHistory = false
        legadoHistoryExpanded = false
        legadoSearchHistory = LegadoBookSourceManager.shared.addSearchHistory(q)
        Task {
            isSearching = true
            hasSearched = true
            let res = await LegadoBookSourceManager.shared.searchAllEnabled(sources: sources, keyword: q, threads: searchThreads)
            searchResults = res
            isSearching = false
            if res.isEmpty {
                toastMsg = "未搜到相关书籍，可尝试切换书源后重试"
            }
        }
    }

    private func openBookDetail(_ book: LegadoSearchBook) {
        expandedTocGroups = []
        activeDetailBook = book
        detailToc = []
        isLoadingToc = true
        let src = sources.first { $0.bookSourceUrl == book.sourceUrl }
        Task {
            if let src {
                let detail = await LegadoBookSourceManager.shared.fetchBookDetailAndToc(source: src, book: book)
                activeDetailBook = detail.book
                detailToc = detail.toc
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
        NovelReaderManager.shared.updateBookMeta(bookTitle: book.name, url: ch.url, coverUrl: book.coverUrl, sourceUrl: book.sourceUrl)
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
        let src = sources.first { $0.bookSourceUrl == (entry.sourceUrl ?? "") }
            ?? sources.first { !entry.sourceHost.isEmpty && $0.bookSourceUrl.contains(entry.sourceHost) }
        if let cached = entry.cachedChapters.first(where: { $0.url == entry.currentChapterUrl }) ?? entry.cachedChapters.last,
           !cached.paragraphs.isEmpty {
            activeReaderSource = src
            activeReaderToc = []
            activeReaderBookTitle = entry.bookTitle
            activeReaderChapter = cached
            let tocUrl = entry.tocUrl ?? cached.tocUrl ?? ""
            if !tocUrl.isEmpty {
                Task {
                    let toc = src != nil
                        ? await LegadoBookSourceManager.shared.fetchToc(source: src!, bookUrl: tocUrl)
                        : await LegadoBookSourceManager.shared.fetchTocFallback(tocUrl: tocUrl)
                    if !toc.isEmpty { activeReaderToc = toc }
                }
            }
            return
        }
        Task {
            toastMsg = "正在加载书籍内容..."
            let tocUrl = (entry.tocUrl?.isEmpty == false ? entry.tocUrl! : entry.currentChapterUrl)
            let toc: [LegadoTocChapter] = tocUrl.isEmpty ? [] : (
                src != nil
                    ? await LegadoBookSourceManager.shared.fetchToc(source: src!, bookUrl: tocUrl)
                    : await LegadoBookSourceManager.shared.fetchTocFallback(tocUrl: tocUrl)
            )
            let needsFirst = entry.currentChapterUrl == entry.tocUrl || entry.currentChapterUrl == tocUrl
            let targetIdx = needsFirst ? 0 : (toc.firstIndex(where: { $0.url == entry.currentChapterUrl }) ?? -1)
            let targetCh = (targetIdx >= 0 && targetIdx < toc.count) ? toc[targetIdx] : nil
            let targetUrl = targetCh?.url ?? (needsFirst ? "" : entry.currentChapterUrl)
            let prev = (targetIdx > 0 && targetIdx < toc.count) ? toc[targetIdx - 1].url : nil
            let next = (targetIdx >= 0 && targetIdx + 1 < toc.count) ? toc[targetIdx + 1].url : nil

            if !targetUrl.isEmpty,
               let loaded = await LegadoBookSourceManager.shared.fetchChapter(
                   source: src,
                   chapterUrl: targetUrl,
                   chapterTitleHint: targetCh?.title ?? entry.currentChapterTitle,
                   prevUrl: prev,
                   nextUrl: next,
                   tocUrl: tocUrl
               ) {
                activeReaderSource = src
                activeReaderToc = toc
                activeReaderBookTitle = entry.bookTitle
                activeReaderChapter = loaded
                NovelReaderManager.shared.updateReadingProgress(bookTitle: entry.bookTitle, chapter: loaded)
                reloadBookshelf()
            } else {
                toastMsg = "章节加载失败，请检查网络或书源"
            }
        }
    }

    private func bookSpine(title: String, width: CGFloat, height: CGFloat) -> some View {
        let idx = abs(title.hashValue) % 5
        let colors: [(Color, Color)] = [
            (.blue, .indigo), (.cyan, .blue), (.mint, .teal), (.purple, .indigo), (.orange, .red)
        ]
        let pair = colors[idx]
        return ZStack(alignment: .topLeading) {
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .fill(LinearGradient(colors: [pair.0, pair.1], startPoint: .topLeading, endPoint: .bottomTrailing))
            Text(title)
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(.white)
                .multilineTextAlignment(.leading)
                .lineLimit(3)
                .truncationMode(.tail)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(6)
        }
        .frame(width: width, height: height)
    }
}

private struct SmartCoverThumbView: View {
    let title: String
    var author: String = ""
    let coverUrl: String
    let width: CGFloat
    let height: CGFloat

    @State private var loadedImage: UIImage? = nil

    var body: some View {
        Group {
            if let img = loadedImage {
                Image(uiImage: img).resizable().scaledToFill()
            } else {
                fallbackSpine
            }
        }
        .frame(width: width, height: height)
        .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
        .task(id: "\(title)|\(coverUrl)") {
            loadedImage = nil
            if let img = await Self.fetchValidImage(urlStr: coverUrl) {
                loadedImage = img
                return
            }
            let isChap = title.range(of: "^第?\\s*[\\d零一二三四五六七八九十百千万两]+\\s*[章节回话]", options: .regularExpression) != nil
            if !isChap {
                let scraped = await LegadoBookSourceManager.shared.scrapeCoverUrlByTitle(title: title, author: author)
                if !scraped.isEmpty, scraped != coverUrl, let img = await Self.fetchValidImage(urlStr: scraped) {
                    loadedImage = img
                }
            }
        }
    }

    private static func fetchValidImage(urlStr: String) async -> UIImage? {
        let trimmed = urlStr.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        let low = trimmed.lowercased()
        let bad = ["nopic", "nocover", "noimg", "no_cover", "default_cover", "blank.gif", "spacer", "loading.gif", ".svg"]
        if bad.contains(where: { low.contains($0) }) { return nil }

        if trimmed.hasPrefix("file://"), let fileUrl = URL(string: trimmed),
           let uiImg = UIImage(contentsOfFile: fileUrl.path), isValidCoverImage(uiImg) {
            return uiImg
        }
        let candidates = trimmed.hasPrefix("http://")
            ? ["https://" + trimmed.dropFirst(7), trimmed]
            : [trimmed]
        for cand in candidates {
            guard let url = URL(string: cand) else { continue }
            var req = URLRequest(url: url, timeoutInterval: 6.0)
            req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
            if let scheme = url.scheme, let host = url.host {
                req.setValue("\(scheme)://\(host)/", forHTTPHeaderField: "Referer")
            }
            if let (data, _) = try? await URLSession.shared.data(for: req),
               let uiImg = UIImage(data: data),
               isValidCoverImage(uiImg) {
                return uiImg
            }
        }
        return nil
    }

    private static func isValidCoverImage(_ image: UIImage) -> Bool {
        guard let cg = image.cgImage, cg.width >= 24, cg.height >= 24 else { return false }
        let w = 6, h = 6
        var pixels = [UInt8](repeating: 0, count: w * h * 4)
        let colorSpace = CGColorSpaceCreateDeviceRGB()
        guard let ctx = CGContext(
            data: &pixels,
            width: w,
            height: h,
            bitsPerComponent: 8,
            bytesPerRow: w * 4,
            space: colorSpace,
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else { return true }
        ctx.draw(cg, in: CGRect(x: 0, y: 0, width: w, height: h))
        var minLum = 255
        var maxLum = 0
        var nonWhite = 0
        var opaque = 0
        for i in 0..<(w * h) {
            let r = Int(pixels[i * 4])
            let g = Int(pixels[i * 4 + 1])
            let b = Int(pixels[i * 4 + 2])
            let a = Int(pixels[i * 4 + 3])
            if a > 20 { opaque += 1 }
            let lum = (r + g + b) / 3
            if lum < minLum { minLum = lum }
            if lum > maxLum { maxLum = lum }
            if r < 242 || g < 242 || b < 242 { nonWhite += 1 }
        }
        return opaque >= 12 && nonWhite >= 4 && (maxLum - minLum) >= 8
    }

    private var fallbackSpine: some View {
        let idx = abs(title.hashValue) % 5
        let colors: [(Color, Color)] = [
            (.blue, .indigo), (.cyan, .blue), (.mint, .teal), (.purple, .indigo), (.orange, .red)
        ]
        let pair = colors[idx]
        return ZStack(alignment: .topLeading) {
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .fill(LinearGradient(colors: [pair.0, pair.1], startPoint: .topLeading, endPoint: .bottomTrailing))
            Text(title)
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(.white)
                .multilineTextAlignment(.leading)
                .lineLimit(3)
                .truncationMode(.tail)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(6)
        }
    }
}

private struct LegadoSearchLoadingView: View {
    let isSyncingSources: Bool
    @State private var showSlowHint = false

    private var hintText: String {
        if isSyncingSources { return "正在同步书源..." }
        return showSlowHint ? "书源越多搜索速度越慢，但结果可能更全" : "正在搜索各书源..."
    }

    var body: some View {
        VStack(spacing: 10) {
            ProgressView()
            Text(hintText)
                .font(.system(size: 13))
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 24)
                .id(hintText)
                .transition(.opacity)
        }
        .animation(.easeInOut(duration: 0.25), value: hintText)
        .task(id: isSyncingSources) {
            showSlowHint = false
            guard !isSyncingSources else { return }
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 5_000_000_000)
                guard !Task.isCancelled else { break }
                withAnimation(.easeInOut(duration: 0.25)) {
                    showSlowHint.toggle()
                }
            }
        }
    }
}
