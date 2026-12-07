import ActivityKit
import SwiftUI
import UserNotifications
import UniformTypeIdentifiers


@MainActor
final class IosBuildMonitorManager {
    static let shared = IosBuildMonitorManager()
    private var lastKnownRunStates: [Int64: String] = [:]
    private var hasSeeded = false
    private var pollTask: Task<Void, Never>?
    private var currentActivity: Activity<JoolsBuildActivityAttributes>?
    private var sessionStartDate: Date = Date()
    private var lastSyncedSignature: String = ""

    private init() {}

    private func syncLiveActivity(repo: String, run: WorkflowRunInfo?, fallbackText: String? = nil) {
        guard IosNotificationPreferences.shared.liveActivityEnabled,
              ActivityAuthorizationInfo().areActivitiesEnabled else {
            if let act = currentActivity {
                currentActivity = nil
                Task {
                    if #available(iOS 16.2, *) {
                        await act.end(nil, dismissalPolicy: .immediate)
                    } else {
                        await act.end(dismissalPolicy: .immediate)
                    }
                }
            }
            return
        }
        let state: JoolsBuildActivityAttributes.ContentState
        if let r = run {
            let key = Self.normalizeStateKey(r)
            let isDone = r.status == "completed"
            let isOk = r.conclusion == "success"
            let badge: String
            switch key {
            case "completed:success": badge = "成功"
            case "completed:failure": badge = "失败"
            case "completed:cancelled": badge = "已取消"
            default: badge = isDone ? "完成" : "构建中"
            }
            let startIso = r.runStartedAt.isEmpty ? r.createdAt : r.runStartedAt
            let resolvedStart = Self.parseIsoDate(startIso) ?? sessionStartDate
            sessionStartDate = resolvedStart
            state = JoolsBuildActivityAttributes.ContentState(
                statusText: Self.formatStatusBody(key, branch: r.branch),
                shortBadge: badge,
                runNumber: r.runNumber,
                workflowName: r.name,
                branch: r.branch,
                isCompleted: isDone,
                isSuccess: isOk,
                startedAt: resolvedStart,
                updatedAt: Date()
            )
        } else {
            state = JoolsBuildActivityAttributes.ContentState(
                statusText: fallbackText ?? "正在等待工作流启动...",
                shortBadge: "构建中",
                runNumber: 0,
                workflowName: "GitHub Actions",
                branch: "main",
                isCompleted: false,
                isSuccess: false,
                startedAt: sessionStartDate,
                updatedAt: Date()
            )
        }
        let signature = "\(state.runNumber)|\(state.workflowName)|\(state.statusText)|\(state.shortBadge)|\(state.isCompleted)|\(state.isSuccess)|\(Int(state.startedAt.timeIntervalSince1970))"
        let activeTarget = currentActivity ?? Activity<JoolsBuildActivityAttributes>.activities.first
        if let act = activeTarget {
            currentActivity = act
            if !state.isCompleted && signature == lastSyncedSignature {
                return
            }
            lastSyncedSignature = signature
            Task {
                if state.isCompleted {
                    if #available(iOS 16.2, *) {
                        await act.end(ActivityContent(state: state, staleDate: nil), dismissalPolicy: .after(Date().addingTimeInterval(20)))
                    } else {
                        await act.end(using: state, dismissalPolicy: .after(Date().addingTimeInterval(20)))
                    }
                    await MainActor.run {
                        self.currentActivity = nil
                        self.lastSyncedSignature = ""
                    }
                } else {
                    if #available(iOS 16.2, *) {
                        await act.update(ActivityContent(state: state, staleDate: nil))
                    } else {
                        await act.update(using: state)
                    }
                }
            }
        } else if !state.isCompleted {
            let attrs = JoolsBuildActivityAttributes(repo: repo)
            do {
                let created: Activity<JoolsBuildActivityAttributes>
                if #available(iOS 16.2, *) {
                    created = try Activity.request(attributes: attrs, content: ActivityContent(state: state, staleDate: nil), pushType: nil)
                } else {
                    created = try Activity.request(attributes: attrs, contentState: state, pushType: nil)
                }
                currentActivity = created
                lastSyncedSignature = signature
            } catch {
                AppLogManager.shared.log("LiveActivity", "启动实时活动失败: \(error.localizedDescription)")
            }
        }
    }

    private static func parseIsoDate(_ iso: String) -> Date? {
        guard !iso.isEmpty else { return nil }
        let p = DateFormatter()
        p.dateFormat = "yyyy-MM-dd'T'HH:mm:ss'Z'"
        p.timeZone = TimeZone(abbreviation: "UTC")
        return p.date(from: iso)
    }

    static func normalizeStateKey(_ r: WorkflowRunInfo) -> String {
        switch r.status {
        case "queued", "waiting", "pending": return "queued"
        case "in_progress": return "in_progress"
        case "completed": return "completed:\(r.conclusion)"
        default: return "\(r.status):\(r.conclusion)"
        }
    }

    static func formatStatusBody(_ stateKey: String, branch: String) -> String {
        let label: String
        switch stateKey {
        case "queued": label = "工作流排队中"
        case "in_progress": label = "工作流构建中"
        case "completed:success": label = "工作流构建成功"
        case "completed:failure": label = "工作流构建失败"
        case "completed:cancelled": label = "工作流已取消"
        default:
            label = stateKey.hasPrefix("completed:") ? "工作流已完成" : "状态更新"
        }
        return "\(label)（\(branch)）"
    }

    func onRunsObserved(pat: String, repo: String, runs: [WorkflowRunInfo], engine: PushGitEngine) {
        if !runs.isEmpty {
            if !hasSeeded {
                for r in runs {
                    lastKnownRunStates[r.id] = Self.normalizeStateKey(r)
                }
                hasSeeded = true
            } else {
                for r in runs {
                    let newKey = Self.normalizeStateKey(r)
                    let oldKey = lastKnownRunStates[r.id]
                    if oldKey != newKey {
                        if oldKey != nil || r.status != "completed" {
                            sendNotification(
                                id: "build_\(r.id)_\(newKey)",
                                runId: r.id,
                                title: "#\(r.runNumber) · \(r.name)",
                                body: Self.formatStatusBody(newKey, branch: r.branch)
                            )
                        }
                        lastKnownRunStates[r.id] = newKey
                    }
                }
            }
        }
        if let activeRun = runs.first(where: { $0.status != "completed" }), !pat.isEmpty && !repo.isEmpty {
            syncLiveActivity(repo: repo, run: activeRun)
            ensurePolling(pat: pat, repo: repo, engine: engine, gracePolls: 0)
        }
    }

    func postTestLiveActivity() -> String {
        guard IosNotificationPreferences.shared.liveActivityEnabled else {
            return "请先开启「灵动岛与锁屏实时活动」开关"
        }
        guard ActivityAuthorizationInfo().areActivitiesEnabled else {
            return "系统「实时活动」权限未开启，请前往系统设置开启"
        }
        let state = JoolsBuildActivityAttributes.ContentState(
            statusText: "工作流构建中（测试）",
            shortBadge: "构建中",
            runNumber: 99,
            workflowName: "Build iOS IPA",
            branch: "main",
            isCompleted: false,
            isSuccess: false,
            startedAt: sessionStartDate,
            updatedAt: Date()
        )
        if let act = currentActivity ?? Activity<JoolsBuildActivityAttributes>.activities.first {
            currentActivity = act
            Task {
                if #available(iOS 16.2, *) {
                    await act.update(ActivityContent(state: state, staleDate: nil))
                } else {
                    await act.update(using: state)
                }
            }
            return "已更新测试实时活动"
        }
        do {
            let created: Activity<JoolsBuildActivityAttributes>
            if #available(iOS 16.2, *) {
                created = try Activity.request(
                    attributes: JoolsBuildActivityAttributes(repo: "jabenjay/myaitool"),
                    content: ActivityContent(state: state, staleDate: nil),
                    pushType: nil
                )
            } else {
                created = try Activity.request(
                    attributes: JoolsBuildActivityAttributes(repo: "jabenjay/myaitool"),
                    contentState: state,
                    pushType: nil
                )
            }
            currentActivity = created
            return "已触发灵动岛实时活动（请查看灵动岛或锁屏）"
        } catch {
            AppLogManager.shared.log("LiveActivity", "测试实时活动失败: \(error.localizedDescription)")
            return "触发失败：\(error.localizedDescription)"
        }
    }

    func startMonitoringAfterDispatch(pat: String, repo: String, engine: PushGitEngine) {
        guard !pat.isEmpty, !repo.isEmpty else { return }
        guard IosNotificationPreferences.shared.buildMonitorEnabled else { return }
        sessionStartDate = Date()
        syncLiveActivity(repo: repo, run: nil, fallbackText: "已触发工作流，等待启动...")
        ensurePolling(pat: pat, repo: repo, engine: engine, gracePolls: 24)
    }

    private var bgTaskId: UIBackgroundTaskIdentifier = .invalid

    private func beginBgTaskIfNeeded() {
        if bgTaskId == .invalid {
            bgTaskId = UIApplication.shared.beginBackgroundTask(withName: "JoolsBuildMonitor") { [weak self] in
                Task { @MainActor in
                    self?.endBgTask()
                }
            }
        }
    }

    private func endBgTask() {
        if bgTaskId != .invalid {
            UIApplication.shared.endBackgroundTask(bgTaskId)
            bgTaskId = .invalid
        }
    }

    private func ensurePolling(pat: String, repo: String, engine: PushGitEngine, gracePolls: Int) {
        guard pollTask == nil else { return }
        beginBgTaskIfNeeded()
        pollTask = Task { [weak self] in
            var remainingGrace = gracePolls
            var consecutiveErrors = 0
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 4_500_000_000)
                if let runs = try? await engine.listWorkflowRuns(pat, repo: repo) {
                    consecutiveErrors = 0
                    self?.onRunsObserved(pat: pat, repo: repo, runs: runs, engine: engine)
                    if let active = runs.first(where: { $0.status != "completed" }) {
                        remainingGrace = 0
                        self?.syncLiveActivity(repo: repo, run: active)
                    } else if remainingGrace > 0 {
                        remainingGrace -= 1
                    } else {
                        if let latest = runs.first {
                            self?.syncLiveActivity(repo: repo, run: latest)
                        }
                        break
                    }
                } else {
                    consecutiveErrors += 1
                    if remainingGrace > 0 {
                        remainingGrace -= 1
                    } else if consecutiveErrors >= 5 {
                        break
                    }
                }
            }
            self?.endBgTask()
            self?.pollTask = nil
        }
    }

    private func sendNotification(id: String, runId: Int64, title: String, body: String) {
        guard IosNotificationPreferences.shared.buildStatusAlertsEnabled else { return }
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        content.userInfo = ["route": "pushgit", "runId": runId]
        let req = UNNotificationRequest(identifier: id, content: content, trigger: nil)
        UNUserNotificationCenter.current().add(req)
    }
}

struct PushGitView: View {
    @ObservedObject var prefs: AppPreferences
    var onOpenDownloader: (() -> Void)? = nil
    @StateObject private var engine = PushGitEngine()

    @State private var pat = ""
    @State private var connectedUser: String?
    @State private var savedTokens: [SavedGitToken] = []
    @State private var showTokenManager = false
    @State private var newTokenInput = ""

    @State private var targetRepo = ""
    @State private var repos: [String] = []
    @State private var showRepoEditor = false
    @State private var showCreateRepoSheet = false
    @State private var newRepoName = ""
    @State private var newRepoDesc = ""
    @State private var newRepoPrivate = false
    @State private var newRepoAutoInit = true
    @State private var isCreatingRepo = false
    @State private var createRepoError: String? = nil

    @State private var branch = "main"
    @State private var branches: [String] = ["main"]
    @State private var commitMessage = ""

    @State private var selectedFiles: [PushFileEntry] = []
    @State private var diffSummary: GitDiffSummary?
    @State private var selectedUploadPaths = Set<String>()
    @State private var selectedDeletePaths = Set<String>()
    @State private var syncDeletions = false
    @State private var forceFullPush = false
    @State private var activePickMode: PushGitPickMode? = nil

    @State private var isInspecting = false
    @State private var isPushing = false
    @State private var pushDone = 0
    @State private var pushTotal = 0
    @State private var pushStatus = ""
    @State private var hasPendingBuildAfterPush = false

    @State private var workflows: [WorkflowInfo] = []
    @State private var selectedWorkflow: WorkflowInfo?
    @State private var workflowInputs: [WorkflowInputField] = []
    @State private var workflowInputValues: [String: String] = [:]
    @State private var showRunWorkflowSheet = false
    @State private var buildAndroidEnabled = true
    @State private var buildIosEnabled = true
    @State private var latestReleaseStatus: LatestReleaseStatus? = nil
    @State private var isDispatching = false

    @State private var workflowRuns: [WorkflowRunInfo] = []
    @State private var observedActiveRunIds = Set<Int64>()
    @State private var lastKnownRunStates: [Int64: String] = [:]
    @State private var hasSeededRunStates = false
    @State private var dismissedRunIds = Set<Int64>()
    @State private var pendingCancelRun: WorkflowRunInfo?

    @State private var showHistorySheet = false
    @State private var focusHistoryRunId: Int64? = nil
    @State private var focusHistoryTrigger = UUID()
    @State private var toastMsg: String?

    var body: some View {
        VStack(spacing: 0) {
            ScrollView {
                VStack(spacing: 12) {
                    accountCard
                    branchCommitCard
                    filePickerCard
                    if isPushing && pushTotal > 0 {
                        ProgressView(value: Double(pushDone), total: Double(pushTotal))
                    }
                    if !pushStatus.isEmpty {
                        Text(pushStatus).font(.system(size: 12)).foregroundColor(.secondary)
                    }
                }
                .padding(16)
            }
            bottomActionArea
        }
        .scrollContentBackground(.hidden)
        .joolsPageBackground(prefs)
        .navigationTitle("PushGit")
        .toolbar {
            ToolbarItemGroup(placement: .primaryAction) {
                Button { showTokenManager = true } label: { Image(systemName: "key.fill") }
                Button { Task { await refreshMeta(token: pat) } } label: { Image(systemName: "arrow.clockwise") }
            }
        }
        .task(id: workflowRuns.contains(where: { $0.status != "completed" })) {
            while workflowRuns.contains(where: { $0.status != "completed" }) && !pat.isEmpty {
                try? await Task.sleep(nanoseconds: 5_000_000_000)
                if let runs = try? await engine.listWorkflowRuns(pat, repo: targetRepo) {
                    workflowRuns = runs
                    runs.filter { $0.status != "completed" }.forEach { observedActiveRunIds.insert($0.id) }
                    processRunStateNotifications(runs)
                }
            }
        }
        .onAppear(perform: handleOnAppear)
        .onReceive(NotificationCenter.default.publisher(for: .joolsOpenPushGitHistory)) { note in
            let runId = (note.userInfo?["runId"] as? NSNumber)?.int64Value
                ?? (note.userInfo?["runId"] as? Int64)
            openHistoryFromNotification(runId: runId)
        }
        .sheet(item: $activePickMode) { mode in
            PushGitDocumentPicker(mode: mode) { urls in
                activePickMode = nil
                if !urls.isEmpty {
                    importPickedURLs(urls, mode: mode)
                }
            }
            .ignoresSafeArea()
        }
        .sheet(isPresented: $showTokenManager) { tokenManagerSheet }
        .sheet(isPresented: $showRunWorkflowSheet) { runWorkflowSheet }
        .sheet(isPresented: $showCreateRepoSheet) {
            NavigationStack {
                Form {
                    Section("仓库信息") {
                        TextField("仓库名称（必填）", text: $newRepoName)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .onChange(of: newRepoName) { _ in createRepoError = nil }
                        TextField("仓库介绍（可选）", text: $newRepoDesc, axis: .vertical)
                            .lineLimit(1...3)
                    }
                    Section("选项") {
                        Toggle("私有仓库（Private）", isOn: $newRepoPrivate)
                        Toggle("初始化 README（创建 main 分支）", isOn: $newRepoAutoInit)
                    }
                    if let err = createRepoError {
                        Section {
                            Text(err)
                                .foregroundColor(.red)
                                .font(.system(size: 13))
                        }
                    }
                }
                .navigationTitle("新建 GitHub 仓库")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("取消") { showCreateRepoSheet = false }
                            .disabled(isCreatingRepo)
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        if isCreatingRepo {
                            ProgressView()
                        } else {
                            Button("创建") {
                                isCreatingRepo = true
                                createRepoError = nil
                                Task {
                                    do {
                                        let created = try await engine.createRepo(
                                            pat,
                                            name: newRepoName,
                                            description: newRepoDesc,
                                            isPrivate: newRepoPrivate,
                                            autoInit: newRepoAutoInit
                                        )
                                        await MainActor.run {
                                            isCreatingRepo = false
                                            showCreateRepoSheet = false
                                            if !repos.contains(created.fullName) {
                                                repos.insert(created.fullName, at: 0)
                                            }
                                            targetRepo = created.fullName
                                            branch = created.defaultBranch
                                            branches = [created.defaultBranch]
                                            diffSummary = nil
                                            engine.saveConfig(pat: pat, repo: created.fullName, branch: created.defaultBranch, message: commitMessage)
                                            toastMsg = "已创建并切换至仓库 \(created.fullName)"
                                        }
                                    } catch {
                                        await MainActor.run {
                                            isCreatingRepo = false
                                            createRepoError = error.localizedDescription
                                        }
                                    }
                                }
                            }
                            .disabled(newRepoName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                            .fontWeight(.semibold)
                        }
                    }
                }
            }
        }
        .sheet(isPresented: $showRepoEditor) {
            RepoBrowserEditorSheet(engine: engine, pat: pat, repo: targetRepo, branch: branch)
        }
        .sheet(isPresented: $showHistorySheet) {
            BuildHistorySheet(
                engine: engine,
                pat: pat,
                repo: targetRepo,
                initialRuns: workflowRuns,
                allRepos: repos.isEmpty ? [targetRepo] : repos,
                targetRunId: focusHistoryRunId,
                focusTrigger: focusHistoryTrigger,
                onOpenDownloader: {
                    showHistorySheet = false
                    onOpenDownloader?()
                },
                onRebuild: { run in
                    showHistorySheet = false
                    if let matched = workflows.first(where: { $0.name == run.name }) ?? workflows.first {
                        selectedWorkflow = matched
                    }
                    Task {
                        if workflows.isEmpty {
                            let wfs = (try? await engine.listWorkflows(pat, repo: targetRepo)) ?? []
                            workflows = wfs
                            selectedWorkflow = wfs.first(where: { $0.name == run.name }) ?? wfs.first
                        }
                        await openWorkflowDialog()
                    }
                }
            )
        }
        .alert("确认取消构建", isPresented: Binding(get: { pendingCancelRun != nil }, set: { if !$0 { pendingCancelRun = nil } })) {
            Button("确认取消", role: .destructive) {
                if let target = pendingCancelRun {
                    pendingCancelRun = nil
                    Task {
                        try? await engine.cancelWorkflowRun(pat, repo: targetRepo, runId: target.id)
                        try? await Task.sleep(nanoseconds: 1_000_000_000)
                        if let runs = try? await engine.listWorkflowRuns(pat, repo: targetRepo) {
                            workflowRuns = runs
                        }
                    }
                }
            }
            Button("暂不取消", role: .cancel) { pendingCancelRun = nil }
        } message: {
            Text("确定要取消 #\(pendingCancelRun?.runNumber ?? 0) · \(pendingCancelRun?.name ?? "") 吗？")
        }
        .alert(toastMsg ?? "", isPresented: Binding(get: { toastMsg != nil }, set: { if !$0 { toastMsg = nil } })) {
            Button("确定", role: .cancel) {}
        }
    }

    private func handleOnAppear() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
        pat = engine.loadSavedToken()
        targetRepo = engine.loadSavedRepo()
        branch = engine.loadSavedBranch()
        commitMessage = engine.loadSavedMessage()
        savedTokens = engine.getSavedTokens()
        if !pat.isEmpty {
            Task { await refreshMeta(token: pat) }
        }
        if UserDefaults.standard.bool(forKey: "pushgit_open_history_pending") {
            let pendingId = (UserDefaults.standard.object(forKey: "pushgit_open_history_run_id") as? NSNumber)?.int64Value
            openHistoryFromNotification(runId: pendingId)
        }
        if let incomingUrl = IncomingFileRouter.shared.consumeFile(for: .pushGit) {
            importPickedURLs([incomingUrl], mode: incomingUrl.pathExtension.lowercased() == "zip" ? .zip : .files)
        }
    }

    private func openHistoryFromNotification(runId: Int64?) {
        let fallbackId = (UserDefaults.standard.object(forKey: "pushgit_open_history_run_id") as? NSNumber)?.int64Value
        let resolvedId: Int64?
        if let id = runId ?? fallbackId, id > 0 {
            resolvedId = id
        } else {
            resolvedId = nil
        }
        UserDefaults.standard.set(false, forKey: "pushgit_open_history_pending")
        UserDefaults.standard.removeObject(forKey: "pushgit_open_history_run_id")
        focusHistoryRunId = resolvedId
        focusHistoryTrigger = UUID()
        showHistorySheet = true
        if !pat.isEmpty {
            Task {
                if let runs = try? await engine.listWorkflowRuns(pat, repo: targetRepo, page: 1, perPage: 15) {
                    workflowRuns = runs
                }
            }
        }
    }

    private var accountCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("用户与目标仓库").font(.system(size: 14, weight: .bold))

            Menu {
                ForEach(savedTokens) { acc in
                    Button("@\(acc.username) (\(String(acc.token.prefix(8)))...)") {
                        pat = acc.token
                        connectedUser = acc.username
                        engine.saveConfig(pat: acc.token, repo: targetRepo, branch: branch, message: commitMessage)
                        diffSummary = nil
                        Task { await refreshMeta(token: acc.token) }
                    }
                }
                Divider()
                Button("管理 Token...") { showTokenManager = true }
            } label: {
                HStack {
                    Text(savedTokens.isEmpty ? "点击右上角钥匙图标保存 Token" : "已存账号: \(connectedUser.map { "@\($0)" } ?? "选择用户") (\(savedTokens.count))")
                        .font(.system(size: 13))
                        .foregroundColor(.primary)
                    Spacer()
                    Image(systemName: "chevron.down").font(.system(size: 11))
                }
                .padding(12)
                .frame(maxWidth: .infinity)
                .contentShape(Rectangle())
                .background(Color.primary.opacity(0.06))
                .cornerRadius(12)
            }

            HStack(spacing: 8) {
                Menu {
                    if repos.isEmpty {
                        if pat.isEmpty {
                            Button("请先配置 GitHub Token") { showTokenManager = true }
                        } else {
                            Button("刷新仓库列表") {
                                Task { await refreshMeta(token: pat) }
                            }
                            Divider()
                            Button {
                                newRepoName = ""
                                newRepoDesc = ""
                                newRepoPrivate = false
                                newRepoAutoInit = true
                                createRepoError = nil
                                showCreateRepoSheet = true
                            } label: {
                                Label("新建仓库", systemImage: "plus.circle")
                            }
                        }
                    } else {
                        ForEach(repos, id: \.self) { r in
                            Button(r) {
                                targetRepo = r
                                engine.saveConfig(pat: pat, repo: r, branch: branch, message: commitMessage)
                                diffSummary = nil
                                Task {
                                    if let bList = try? await engine.listBranches(pat, repo: r), !bList.isEmpty {
                                        branches = bList
                                        if !bList.contains(branch) {
                                            branch = bList.contains("main") ? "main" : bList[0]
                                        }
                                    }
                                }
                            }
                        }
                        Divider()
                        Button("刷新仓库列表") {
                            Task { await refreshMeta(token: pat) }
                        }
                        Button {
                            newRepoName = ""
                            newRepoDesc = ""
                            newRepoPrivate = false
                            newRepoAutoInit = true
                            createRepoError = nil
                            showCreateRepoSheet = true
                        } label: {
                            Label("新建仓库", systemImage: "plus.circle")
                        }
                    }
                } label: {
                    HStack {
                        Text(targetRepo.isEmpty ? "选择目标仓库" : targetRepo)
                            .font(.system(size: 14))
                            .foregroundColor(.accentColor)
                            .lineLimit(1)
                        Spacer()
                        Text(repos.isEmpty ? "待拉取 ▾" : "▾ (\(repos.count))")
                            .font(.system(size: 12))
                            .foregroundColor(.secondary)
                    }
                    .padding(12)
                    .frame(maxWidth: .infinity)
                    .contentShape(Rectangle())
                    .background(Color.primary.opacity(0.06))
                    .cornerRadius(12)
                }

                Button {
                    showRepoEditor = true
                } label: {
                    Label("编辑", systemImage: "pencil")
                        .font(.system(size: 13, weight: .semibold))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 11)
                }
                .buttonStyle(.bordered)
                .disabled(pat.isEmpty || targetRepo.isEmpty)
            }
        }
        .padding(14)
        .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
    }

    private var branchCommitCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("分支与提交信息").font(.system(size: 14, weight: .bold))
            Menu {
                if branches.isEmpty {
                    Button("刷新分支列表") {
                        Task {
                            if !pat.isEmpty && !targetRepo.isEmpty,
                               let bList = try? await engine.listBranches(pat, repo: targetRepo), !bList.isEmpty {
                                branches = bList
                                if !bList.contains(branch) {
                                    branch = bList.contains("main") ? "main" : bList[0]
                                }
                            }
                        }
                    }
                } else {
                    ForEach(branches, id: \.self) { b in
                        Button(b) { branch = b; diffSummary = nil }
                    }
                }
            } label: {
                HStack {
                    Text("分支: \(branch)").font(.system(size: 14)).foregroundColor(.primary)
                    Spacer()
                    Text("▾ (\(branches.count))").font(.system(size: 12)).foregroundColor(.secondary)
                }
                .padding(12)
                .frame(maxWidth: .infinity)
                .contentShape(Rectangle())
                .background(Color.primary.opacity(0.06))
                .cornerRadius(12)
            }
            TextField("Commit Message", text: $commitMessage)
                .textFieldStyle(.roundedBorder)
        }
        .padding(14)
        .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
    }

    private var filePickerCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("选择上传内容").font(.system(size: 14, weight: .bold))
            HStack(spacing: 8) {
                Button {
                    activePickMode = .zip
                } label: {
                    Label("ZIP", systemImage: "doc.zipper")
                        .font(.system(size: 13, weight: .semibold))
                        .lineLimit(1)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                }
                .buttonStyle(.borderedProminent)

                Button {
                    activePickMode = .folder
                } label: {
                    Label("文件夹", systemImage: "folder.fill")
                        .font(.system(size: 13, weight: .semibold))
                        .lineLimit(1)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                }
                .buttonStyle(.bordered)

                Button {
                    activePickMode = .files
                } label: {
                    Label("文件", systemImage: "doc.fill")
                        .font(.system(size: 13, weight: .semibold))
                        .lineLimit(1)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                }
                .buttonStyle(.bordered)
            }

            if let diff = diffSummary {
                Text("比对结果：新增 \(diff.addedFiles.count) · 修改 \(diff.modifiedFiles.count) · 远程独有 \(diff.deletedPaths.count) · 未变 \(diff.unchangedCount)")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(.accentColor)

                Toggle("全量覆盖推送", isOn: $forceFullPush).font(.system(size: 12))
                if !diff.deletedPaths.isEmpty {
                    Toggle("同步删除远程独有文件 (\(diff.deletedPaths.count))", isOn: $syncDeletions)
                        .font(.system(size: 12))
                }

                VStack(spacing: 4) {
                    ForEach(diff.addedFiles) { f in
                        diffCheckRow(label: "新增", color: .green, path: f.relativePath, checked: selectedUploadPaths.contains(f.relativePath)) { chk in
                            if chk { selectedUploadPaths.insert(f.relativePath) } else { selectedUploadPaths.remove(f.relativePath) }
                        }
                    }
                    ForEach(diff.modifiedFiles) { f in
                        diffCheckRow(label: "修改", color: .orange, path: f.relativePath, checked: selectedUploadPaths.contains(f.relativePath)) { chk in
                            if chk { selectedUploadPaths.insert(f.relativePath) } else { selectedUploadPaths.remove(f.relativePath) }
                        }
                    }
                }
            } else if !selectedFiles.isEmpty {
                Text("已就绪 \(selectedFiles.count) 个文件，请先比对差异")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(.accentColor)
            }
        }
        .padding(14)
        .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
    }

    private var readyPushCount: Int {
        guard let d = diffSummary else { return 0 }
        let u = forceFullPush ? selectedFiles.count : d.uploadFiles.filter { selectedUploadPaths.contains($0.relativePath) }.count
        let del = syncDeletions ? d.deletedPaths.filter { selectedDeletePaths.contains($0) }.count : 0
        return u + del
    }

    private var displayActiveRuns: [WorkflowRunInfo] {
        workflowRuns.filter { run in
            run.status != "completed" || (observedActiveRunIds.contains(run.id) && !dismissedRunIds.contains(run.id))
        }
    }

    private var bottomActionArea: some View {
        VStack(spacing: 8) {
            let readyCount = readyPushCount

            Button {
                engine.saveConfig(pat: pat, repo: targetRepo, branch: branch, message: commitMessage)
                if diffSummary == nil {
                    Task { await runInspect() }
                } else {
                    Task { await runPush() }
                }
            } label: {
                Text(isInspecting ? "正在比对..." : (isPushing ? "正在推送..." : (diffSummary == nil ? "比对仓库差异" : "Push 变动文件 (\(readyCount))")))
                    .font(.system(size: 15, weight: .semibold))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.borderedProminent)
            .disabled(isInspecting || isPushing || pat.isEmpty || targetRepo.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || selectedFiles.isEmpty || (diffSummary != nil && readyCount == 0))

            HStack(spacing: 8) {
                Button {
                    Task { await openWorkflowDialog() }
                } label: {
                    Label("Run Workflow", systemImage: "play.fill")
                        .font(.system(size: 14, weight: .semibold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                }
                .buttonStyle(.borderedProminent)
                .tint(hasPendingBuildAfterPush ? Color(red: 0.106, green: 0.557, blue: 0.243) : .secondary)
                .disabled(pat.isEmpty || targetRepo.isEmpty || isDispatching)

                Button {
                    Task {
                        let allTargets = repos.isEmpty ? [targetRepo] : repos
                        let runs = await engine.listAllReposWorkflowRuns(pat, repos: allTargets, page: 1, perRepo: 8)
                        if !runs.isEmpty {
                            workflowRuns = runs
                        }
                        focusHistoryRunId = nil
                        showHistorySheet = true
                    }
                } label: {
                    Text("构建历史")
                        .font(.system(size: 13, weight: .medium))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 9)
                }
                .buttonStyle(.bordered)
                .disabled(pat.isEmpty || targetRepo.isEmpty)
            }

            ForEach(displayActiveRuns) { run in
                let isRunning = run.status != "completed"
                HStack {
                    Text("#\(run.runNumber) · \(run.name) · \(Self.runStatusLabel(run))")
                        .font(.system(size: 12, weight: .medium))
                        .lineLimit(1)
                    Spacer()
                    if isRunning {
                        Button("取消") { pendingCancelRun = run }
                            .font(.system(size: 11.5, weight: .semibold))
                            .foregroundColor(.red)
                    } else {
                        Button("完成") { dismissedRunIds.insert(run.id) }
                            .font(.system(size: 11.5, weight: .semibold))
                    }
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 7)
                .background(Color.accentColor.opacity(0.12))
                .cornerRadius(10)
            }
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 12)
    }
    @ViewBuilder
    private func diffCheckRow(label: String, color: Color, path: String, checked: Bool, onToggle: @escaping (Bool) -> Void) -> some View {
        Button { onToggle(!checked) } label: {
            HStack(spacing: 6) {
                Image(systemName: checked ? "checkmark.square.fill" : "square")
                    .font(.system(size: 15))
                    .foregroundColor(checked ? .accentColor : .secondary)
                Text(label)
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(color)
                    .padding(.horizontal, 5)
                    .padding(.vertical, 2)
                    .background(color.opacity(0.15))
                    .cornerRadius(5)
                Text(path)
                    .font(.system(size: 11))
                    .foregroundColor(.primary)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
                Spacer()
            }
            .padding(.horizontal, 8)
            .padding(.vertical, 5)
            .background(Color.primary.opacity(0.05))
            .cornerRadius(8)
        }
        .buttonStyle(.plain)
    }

    private func importPickedURLs(_ urls: [URL], mode: PushGitPickMode) {
        var list: [PushFileEntry] = []
        for u in urls {
            let acc = u.startAccessingSecurityScopedResource()
            defer { if acc { u.stopAccessingSecurityScopedResource() } }
            if mode == .zip || (mode == .files && u.pathExtension.lowercased() == "zip") {
                if let entries = try? engine.readZipEntries(from: u), !entries.isEmpty {
                    list.append(contentsOf: entries)
                } else {
                    collectLocalUrl(u, base: "", into: &list, skipRootName: false)
                }
            } else if mode == .folder {
                collectLocalUrl(u, base: "", into: &list, skipRootName: true)
            } else {
                collectLocalUrl(u, base: "", into: &list, skipRootName: false)
            }
        }
        if list.isEmpty {
            toastMsg = "未能读取到有效文件，请确认所选内容有读取权限或非空目录"
        } else {
            selectedFiles = list
            diffSummary = nil
            pushStatus = "已就绪 \(list.count) 个文件，请先比对差异"
        }
    }

    private func collectLocalUrl(_ url: URL, base: String, into out: inout [PushFileEntry], skipRootName: Bool = false) {
        var isDir: ObjCBool = false
        guard FileManager.default.fileExists(atPath: url.path, isDirectory: &isDir) else { return }
        let name = url.lastPathComponent
        if name == ".git" || name == ".gradle" || name == "build" || name == ".DS_Store" { return }
        let rel = (isDir.boolValue && skipRootName && base.isEmpty) ? "" : (base.isEmpty ? name : "\(base)/\(name)")
        if isDir.boolValue {
            if let children = try? FileManager.default.contentsOfDirectory(at: url, includingPropertiesForKeys: nil) {
                for c in children { collectLocalUrl(c, base: rel, into: &out) }
            }
        } else if let d = try? Data(contentsOf: url) {
            out.append(PushFileEntry(relativePath: rel, data: d))
        }
    }

    private func refreshMeta(token: String) async {
        guard !token.isEmpty else { return }
        connectedUser = try? await engine.verifyToken(token)
        if let list = try? await engine.listRepos(token), !list.isEmpty {
            repos = list
            if targetRepo.isEmpty || !list.contains(targetRepo) { targetRepo = list[0] }
        }
        if let bList = try? await engine.listBranches(token, repo: targetRepo), !bList.isEmpty {
            branches = bList
            if !bList.contains(branch) { branch = bList.contains("main") ? "main" : bList[0] }
        }
        if let wfs = try? await engine.listWorkflows(token, repo: targetRepo) {
            workflows = wfs
            if selectedWorkflow == nil { selectedWorkflow = wfs.first }
        }
        if let runs = try? await engine.listWorkflowRuns(token, repo: targetRepo) {
            workflowRuns = runs
            runs.filter { $0.status != "completed" }.forEach { observedActiveRunIds.insert($0.id) }
            processRunStateNotifications(runs)
        }
    }


    private static func runStateKey(_ run: WorkflowRunInfo) -> String {
        "\(run.status):\(run.conclusion)"
    }

    private static func runStatusLabel(_ run: WorkflowRunInfo) -> String {
        switch run.status {
        case "queued", "waiting", "pending":
            return "排队中"
        case "in_progress":
            return "构建中"
        case "completed":
            switch run.conclusion {
            case "success": return "构建成功"
            case "failure": return "构建失败"
            case "cancelled": return "已取消"
            default: return run.conclusion.isEmpty ? "已完成" : run.conclusion
            }
        default:
            return run.status
        }
    }

    private static func labelFromStateKey(_ key: String) -> String {
        let parts = key.split(separator: ":", omittingEmptySubsequences: false).map(String.init)
        let status = parts.first ?? ""
        let conclusion = parts.count > 1 ? parts[1] : ""
        switch status {
        case "queued", "waiting", "pending": return "排队中"
        case "in_progress": return "构建中"
        case "completed":
            switch conclusion {
            case "success": return "构建成功"
            case "failure": return "构建失败"
            case "cancelled": return "已取消"
            default: return conclusion.isEmpty ? "已完成" : conclusion
            }
        default: return status
        }
    }

    private func processRunStateNotifications(_ runs: [WorkflowRunInfo]) {
        IosBuildMonitorManager.shared.onRunsObserved(pat: pat, repo: targetRepo, runs: runs, engine: engine)
    }

    private func runInspect() async {
        isInspecting = true
        defer { isInspecting = false }
        pushStatus = "正在比对仓库文件..."
        do {
            let diff = try await engine.inspectChanges(pat: pat, repo: targetRepo, branch: branch, files: selectedFiles)
            diffSummary = diff
            selectedUploadPaths = Set(diff.uploadFiles.map { $0.relativePath })
            selectedDeletePaths = Set(diff.deletedPaths)
            pushStatus = diff.uploadFiles.isEmpty && diff.deletedPaths.isEmpty
                ? "与仓库完全一致，无需推送"
                : "比对完成：\(diff.addedFiles.count) 新增，\(diff.modifiedFiles.count) 修改"
        } catch {
            pushStatus = "比对失败: \(error.localizedDescription)"
        }
    }

    private func runPush() async {
        guard let d = diffSummary else { return }
        isPushing = true
        pushDone = 0
        let filtered = GitDiffSummary(
            headSha: d.headSha,
            baseTreeSha: d.baseTreeSha,
            addedFiles: d.addedFiles.filter { selectedUploadPaths.contains($0.relativePath) },
            modifiedFiles: d.modifiedFiles.filter { selectedUploadPaths.contains($0.relativePath) },
            deletedPaths: d.deletedPaths.filter { selectedDeletePaths.contains($0) },
            unchangedCount: d.unchangedCount
        )
        pushTotal = forceFullPush ? selectedFiles.count : filtered.uploadFiles.count
        do {
            let sha = try await engine.pushDiff(
                pat: pat,
                repo: targetRepo,
                branch: branch,
                message: commitMessage,
                diff: filtered,
                syncDeletions: syncDeletions,
                overrideFiles: forceFullPush ? selectedFiles : nil
            ) { done, total, cur in
                DispatchQueue.main.async {
                    pushDone = done
                    pushTotal = total
                    pushStatus = "推送中 (\(done)/\(total)): \(cur)"
                }
            }
            pushStatus = "推送成功 (\(String(sha.prefix(7))))"
            hasPendingBuildAfterPush = true
            diffSummary = nil
        } catch {
            pushStatus = "推送失败: \(error.localizedDescription)"
        }
        isPushing = false
    }

    private func openWorkflowDialog() async {
        guard let wf = selectedWorkflow ?? workflows.first else {
            toastMsg = "未找到可用 Workflow"
            return
        }
        selectedWorkflow = wf
        let relStatus = await engine.fetchLatestReleaseStatus(pat, repo: targetRepo)
        latestReleaseStatus = relStatus
        buildAndroidEnabled = relStatus?.defaultBuildAndroid ?? true
        buildIosEnabled = relStatus?.defaultBuildIos ?? true
        let nextVer = await engine.fetchNextReleaseVersion(pat, repo: targetRepo)
        let fields = (try? await engine.fetchWorkflowInputs(pat, repo: targetRepo, workflowPath: wf.path, branch: branch)) ?? []
        workflowInputs = fields
        workflowInputValues = [:]
        for f in fields {
            let k = f.key.lowercased()
            if k == "build_android" {
                workflowInputValues[f.key] = buildAndroidEnabled ? "true" : "false"
            } else if k == "build_ios" {
                workflowInputValues[f.key] = buildIosEnabled ? "true" : "false"
            } else if !f.options.isEmpty {
                workflowInputValues[f.key] = f.options.contains(f.defaultValue) ? f.defaultValue : f.options[0]
            } else if k.contains("version"), let nextVer {
                workflowInputValues[f.key] = nextVer
            } else if k.contains("changelog") {
                workflowInputValues[f.key] = ""
            } else {
                workflowInputValues[f.key] = f.defaultValue
            }
        }
        showRunWorkflowSheet = true
    }

    private var tokenManagerSheet: some View {
        NavigationStack {
            List {
                Section("添加新 Token") {
                    HStack {
                        TextField("输入 ghp_... Token", text: $newTokenInput)
                        Button("保存") {
                            let t = newTokenInput.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard !t.isEmpty else { return }
                            Task {
                                if let uname = try? await engine.verifyToken(t) {
                                    savedTokens = engine.saveTokenEntry(username: uname, token: t)
                                    pat = t
                                    connectedUser = uname
                                    newTokenInput = ""
                                    await refreshMeta(token: t)
                                } else {
                                    toastMsg = "Token 无效"
                                }
                            }
                        }
                    }
                }
                Section("已保存账号") {
                    ForEach(savedTokens) { item in
                        Button {
                            pat = item.token
                            connectedUser = item.username
                            engine.saveConfig(pat: item.token, repo: targetRepo, branch: branch, message: commitMessage)
                            showTokenManager = false
                            Task { await refreshMeta(token: item.token) }
                        } label: {
                            VStack(alignment: .leading) {
                                Text("@\(item.username)").font(.system(size: 14, weight: .semibold))
                                Text("\(String(item.token.prefix(10)))...").font(.system(size: 11)).foregroundColor(.secondary)
                            }
                        }
                    }
                    .onDelete { idxs in
                        idxs.forEach { savedTokens = engine.deleteTokenEntry(id: savedTokens[$0].id) }
                    }
                }
            }
            .navigationTitle("管理 Token")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { showTokenManager = false }
                }
            }
        }
    }

    private var runWorkflowSheet: some View {
        NavigationStack {
            Form {
                if workflowInputs.contains(where: {
                    let k = $0.key.lowercased()
                    return k == "build_android" || k == "build_ios" || k.contains("android") || k.contains("ios")
                }) {
                    Section("构建平台") {
                        if let relStatus = latestReleaseStatus, relStatus.isPartial {
                            Text(relStatus.hasApk
                                 ? "上一版 \(relStatus.tagName) 已有 APK，缺 IPA，默认仅补充构建 iOS"
                                 : "上一版 \(relStatus.tagName) 已有 IPA，缺 APK，默认仅补充构建 Android")
                            .font(.system(size: 12))
                            .foregroundColor(.accentColor)
                        }
                        Toggle(isOn: Binding(
                            get: { buildAndroidEnabled },
                            set: { v in
                                buildAndroidEnabled = v
                                workflowInputValues["build_android"] = v ? "true" : "false"
                            }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("构建 Android (APK)").font(.system(size: 14, weight: .medium)).lineLimit(1)
                                if let relStatus = latestReleaseStatus, relStatus.isPartial, relStatus.hasApk, !buildAndroidEnabled {
                                    Text("已有安装包，默认跳过（开启可重构建）").font(.system(size: 11)).foregroundColor(.secondary).lineLimit(1)
                                }
                            }
                        }
                        Toggle(isOn: Binding(
                            get: { buildIosEnabled },
                            set: { v in
                                buildIosEnabled = v
                                workflowInputValues["build_ios"] = v ? "true" : "false"
                            }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("构建 iOS (IPA)").font(.system(size: 14, weight: .medium)).lineLimit(1)
                                if let relStatus = latestReleaseStatus, relStatus.isPartial, relStatus.hasIpa, !buildIosEnabled {
                                    Text("已有安装包，默认跳过（开启可重构建）").font(.system(size: 11)).foregroundColor(.secondary).lineLimit(1)
                                }
                            }
                        }
                    }
                }
                Section("分支: \(branch)") {
                    ForEach(workflowInputs.filter { field in
                        let fk = field.key.lowercased()
                        if fk == "build_android" || fk == "build_ios" { return false }
                        if fk.contains("android") { return buildAndroidEnabled }
                        if fk.contains("ios") { return buildIosEnabled }
                        return true
                    }.sorted { a, b in
                        func rank(_ k: String) -> Int {
                            let l = k.lowercased()
                            if l.contains("runner") { return 0 }
                            if !l.contains("changelog") { return 1 }
                            return 2
                        }
                        return rank(a.key) < rank(b.key)
                    }) { field in
                        if !field.options.isEmpty {
                            Picker(field.key, selection: Binding(
                                get: { workflowInputValues[field.key] ?? field.options[0] },
                                set: { workflowInputValues[field.key] = $0 }
                            )) {
                                ForEach(field.options, id: \.self) { opt in
                                    Text(opt).tag(opt)
                                }
                            }
                        } else if field.key.lowercased().contains("changelog") {
                            VStack(alignment: .leading, spacing: 6) {
                                Text(field.key).font(.system(size: 12, weight: .medium)).foregroundColor(.secondary)
                                TextEditor(text: Binding(
                                    get: { workflowInputValues[field.key] ?? "" },
                                    set: { workflowInputValues[field.key] = $0 }
                                ))
                                .font(.system(size: 12))
                                .frame(minHeight: 56, maxHeight: 92)
                                .padding(4)
                                .background(Color(uiColor: .secondarySystemGroupedBackground))
                                .cornerRadius(8)
                            }
                        } else {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(field.key).font(.system(size: 12)).foregroundColor(.secondary)
                                TextField(field.description, text: Binding(
                                    get: { workflowInputValues[field.key] ?? "" },
                                    set: { workflowInputValues[field.key] = $0 }
                                ))
                            }
                        }
                    }
                }
            }
            .navigationTitle(selectedWorkflow?.name ?? "Run Workflow")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { showRunWorkflowSheet = false }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(isDispatching ? "触发中..." : "Run workflow") {
                        guard let wf = selectedWorkflow else { return }
                        isDispatching = true
                        Task {
                            do {
                                var finalInputs = workflowInputValues
                                if workflowInputs.contains(where: { $0.key.lowercased() == "build_android" }) {
                                    finalInputs["build_android"] = buildAndroidEnabled ? "true" : "false"
                                }
                                if workflowInputs.contains(where: { $0.key.lowercased() == "build_ios" }) {
                                    finalInputs["build_ios"] = buildIosEnabled ? "true" : "false"
                                }
                                if !buildAndroidEnabled {
                                    for k in finalInputs.keys where k.lowercased().contains("android") && k.lowercased().contains("changelog") {
                                        finalInputs[k] = ""
                                    }
                                }
                                if !buildIosEnabled {
                                    for k in finalInputs.keys where k.lowercased().contains("ios") && k.lowercased().contains("changelog") {
                                        finalInputs[k] = ""
                                    }
                                }
                                if let dv = finalInputs.first(where: { $0.key.lowercased().contains("version") })?.value.trimmingCharacters(in: .whitespacesAndNewlines), !dv.isEmpty {
                                    UserDefaults.standard.set(dv, forKey: "pushgit_last_dispatched_version")
                                    UserDefaults.standard.set(Date().timeIntervalSince1970, forKey: "pushgit_last_dispatched_at")
                                }
                                try await engine.dispatchWorkflow(pat, repo: targetRepo, workflowId: wf.id, branch: branch, inputs: finalInputs)
                                showRunWorkflowSheet = false
                                hasPendingBuildAfterPush = false
                                toastMsg = "已触发构建"
                                IosBuildMonitorManager.shared.startMonitoringAfterDispatch(pat: pat, repo: targetRepo, engine: engine)
                                try? await Task.sleep(nanoseconds: 1_500_000_000)
                                if let runs = try? await engine.listWorkflowRuns(pat, repo: targetRepo) {
                                    workflowRuns = runs
                                    runs.filter { $0.status != "completed" }.forEach { observedActiveRunIds.insert($0.id) }
                                    processRunStateNotifications(runs)
                                }
                            } catch {
                                toastMsg = "触发失败: \(error.localizedDescription)"
                            }
                            isDispatching = false
                        }
                    }
                    .disabled(isDispatching || (!buildAndroidEnabled && !buildIosEnabled))
                }
            }
        }
    }
}

struct RepoBrowserEditorSheet: View {
    @ObservedObject var engine: PushGitEngine
    let pat: String
    let repo: String
    let branch: String
    @Environment(\.dismiss) private var dismiss

    @State private var currentPath = ""
    @State private var items: [RepoContentItem] = []
    @State private var itemDates: [String: String] = [:]
    @State private var isLoading = false

    @State private var editingPath: String?
    @State private var editingSha: String?
    @State private var editingText = ""
    @State private var isChunkedMode = false
    @State private var editorChunks: [String] = []
    @State private var currentChunkIdx = 0
    @State private var chunkSearchQuery = ""
    @State private var chunkJumpInput = ""
    @State private var commitMsg = ""
    @State private var isSaving = false
    @State private var copyToast: String? = nil
    @State private var showUploadImporter = false
    @State private var isUploadingFiles = false
    @State private var renameTarget: RepoContentItem? = nil
    @State private var renameInput = ""
    @State private var isRenaming = false
    @State private var isDownloadingDir = false
    @State private var downloadedDirZipURL: URL? = nil

    var body: some View {
        NavigationStack {
            Group {
                if let ePath = editingPath {
                    VStack(spacing: 10) {
                        HStack(spacing: 8) {
                            Text(ePath).font(.system(size: 12, weight: .semibold)).lineLimit(1)
                            Spacer()
                            Button {
                                UIPasteboard.general.string = engine.buildRawFileUrl(repo, branch: branch, path: ePath)
                                copyToast = "已复制直链"
                            } label: {
                                Label("复制直链", systemImage: "doc.on.doc")
                                    .font(.system(size: 12, weight: .medium))
                            }
                            .buttonStyle(.bordered)
                            .controlSize(.small)
                        }
                        if isChunkedMode && !editorChunks.isEmpty {
                            VStack(spacing: 6) {
                                HStack(spacing: 8) {
                                    Text("大文件分段 \(currentChunkIdx + 1)/\(editorChunks.count)")
                                        .font(.system(size: 11.5, weight: .semibold))
                                        .foregroundColor(.accentColor)
                                    Spacer()
                                    Button("上一页") { switchChunk(to: currentChunkIdx - 1) }
                                        .buttonStyle(.bordered)
                                        .controlSize(.mini)
                                        .disabled(currentChunkIdx <= 0)
                                    Button("下一页") { switchChunk(to: currentChunkIdx + 1) }
                                        .buttonStyle(.bordered)
                                        .controlSize(.mini)
                                        .disabled(currentChunkIdx >= editorChunks.count - 1)
                                }
                                HStack(spacing: 6) {
                                    TextField("搜内容", text: $chunkSearchQuery)
                                        .textFieldStyle(.roundedBorder)
                                        .font(.system(size: 11.5))
                                    Button("查找") {
                                        searchAndJumpChunk()
                                    }
                                    .buttonStyle(.bordered)
                                    .controlSize(.small)
                                    TextField("段号", text: $chunkJumpInput)
                                        .textFieldStyle(.roundedBorder)
                                        .keyboardType(.numberPad)
                                        .font(.system(size: 11.5))
                                        .frame(width: 56)
                                    Button("跳转") {
                                        if let p = Int(chunkJumpInput), p >= 1 {
                                            switchChunk(to: p - 1)
                                        }
                                    }
                                    .buttonStyle(.bordered)
                                    .controlSize(.small)
                                }
                            }
                            .padding(8)
                            .background(Color.primary.opacity(0.05))
                            .cornerRadius(10)
                        }
                        TextEditor(text: $editingText)
                            .font(.system(size: 12, design: .monospaced))
                            .padding(6)
                            .background(Color.primary.opacity(0.05))
                            .cornerRadius(10)
                        TextField("Commit Message", text: $commitMsg).textFieldStyle(.roundedBorder)
                        HStack {
                            Button("返回") { editingPath = nil }.buttonStyle(.bordered)
                            Spacer()
                            Button(isSaving ? "提交中..." : "保存提交") {
                                isSaving = true
                                let chunksSnapshot = editorChunks
                                let idxSnapshot = currentChunkIdx
                                let curTextSnapshot = editingText
                                let chunked = isChunkedMode
                                Task {
                                    let finalContent: String
                                    if chunked && !chunksSnapshot.isEmpty {
                                        finalContent = await Task.detached(priority: .userInitiated) {
                                            var updated = chunksSnapshot
                                            if idxSnapshot >= 0 && idxSnapshot < updated.count {
                                                updated[idxSnapshot] = curTextSnapshot
                                            }
                                            return updated.joined()
                                        }.value
                                    } else {
                                        finalContent = curTextSnapshot
                                    }
                                    try? await engine.updateRepoFile(pat, repo: repo, branch: branch, path: ePath, sha: editingSha, content: finalContent, message: commitMsg)
                                    isSaving = false
                                    editingPath = nil
                                    await loadDir(currentPath)
                                }
                            }
                            .buttonStyle(.borderedProminent)
                            .disabled(isSaving)
                        }
                    }
                    .padding(14)
                } else {
                    List {
                        if !currentPath.isEmpty {
                            Button(".. (返回上级)") {
                                let parent = currentPath.contains("/") ? String(currentPath.split(separator: "/").dropLast().joined(separator: "/")) : ""
                                Task { await loadDir(parent) }
                            }
                        }
                        ForEach(items) { item in
                            Button {
                                if item.type == "dir" {
                                    Task { await loadDir(item.path) }
                                } else {
                                    Task {
                                        if let (sha, text) = try? await engine.fetchRepoFileText(pat, repo: repo, branch: branch, path: item.path) {
                                            editingPath = item.path
                                            editingSha = sha
                                            chunkSearchQuery = ""
                                            chunkJumpInput = ""
                                            if text.count > 40_000 {
                                                let chunks = await Task.detached(priority: .userInitiated) {
                                                    Self.splitIntoLineChunks(text, targetSize: 20_000)
                                                }.value
                                                isChunkedMode = true
                                                editorChunks = chunks
                                                currentChunkIdx = 0
                                                editingText = chunks.first ?? ""
                                            } else {
                                                isChunkedMode = false
                                                editorChunks = []
                                                currentChunkIdx = 0
                                                editingText = text
                                            }
                                            commitMsg = "Update \(item.name) via PushGit"
                                        }
                                    }
                                }
                            } label: {
                                HStack {
                                    Image(systemName: item.type == "dir" ? "folder.fill" : "doc.text")
                                        .foregroundColor(item.type == "dir" ? .orange : .accentColor)
                                    Text(item.name).font(.system(size: 13.5)).lineLimit(1)
                                    Spacer()
                                    if let dt = itemDates[item.path] {
                                        Text(dt).font(.system(size: 10.5)).foregroundColor(.secondary)
                                    }
                                    if item.type != "dir" {
                                        Text(item.size < 1024 ? "\(item.size) B" : String(format: "%.1f KB", Double(item.size) / 1024.0))
                                            .font(.system(size: 11))
                                            .foregroundColor(.secondary)
                                    }
                                }
                            }
                            .contextMenu {
                                if item.type != "dir" {
                                    Button {
                                        UIPasteboard.general.string = engine.buildRawFileUrl(repo, branch: branch, path: item.path)
                                        copyToast = "已复制直链"
                                    } label: {
                                        Label("复制直链", systemImage: "doc.on.doc")
                                    }
                                }
                                Button {
                                    renameInput = item.name
                                    renameTarget = item
                                } label: {
                                    Label("重命名", systemImage: "pencil")
                                }
                            }
                        }
                    }
                }
            }
            .alert(copyToast ?? "", isPresented: Binding(get: { copyToast != nil }, set: { if !$0 { copyToast = nil } })) {
                Button("确定", role: .cancel) {}
            }
            .alert(
                renameTarget?.type == "dir" ? "重命名文件夹" : "重命名文件",
                isPresented: Binding(get: { renameTarget != nil }, set: { if !$0 && !isRenaming { renameTarget = nil } })
            ) {
                TextField("新名称", text: $renameInput)
                    .autocapitalization(.none)
                    .disableAutocorrection(true)
                Button("取消", role: .cancel) {
                    renameTarget = nil
                }
                Button("确认重命名") {
                    guard let target = renameTarget else { return }
                    let newName = renameInput.trimmingCharacters(in: .whitespacesAndNewlines)
                    guard !newName.isEmpty,
                          !newName.contains("/"),
                          newName != target.name,
                          newName != ".",
                          newName != ".." else {
                        copyToast = "名称无效或未更改"
                        return
                    }
                    let prefix = currentPath.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
                    let newFullPath = prefix.isEmpty ? newName : "\(prefix)/\(newName)"
                    let isDirTarget = (target.type == "dir")
                    isRenaming = true
                    Task {
                        do {
                            try await engine.renameRepoEntry(
                                pat,
                                repo: repo,
                                branch: branch,
                                oldPath: target.path,
                                newPath: newFullPath,
                                isDir: isDirTarget
                            )
                            await MainActor.run {
                                isRenaming = false
                                renameTarget = nil
                                copyToast = "重命名成功"
                            }
                            await loadDir(currentPath)
                        } catch {
                            await MainActor.run {
                                isRenaming = false
                                renameTarget = nil
                                copyToast = "重命名失败: \(error.localizedDescription)"
                            }
                        }
                    }
                }
                .disabled(isRenaming)
            }
            .navigationTitle(repo)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
                if editingPath == nil {
                    ToolbarItem(placement: .primaryAction) {
                        HStack(spacing: 10) {
                            Button {
                                isDownloadingDir = true
                                Task {
                                    do {
                                        let (fileName, data) = try await engine.downloadRepoDirectoryZip(pat, repo: repo, branch: branch, dirPath: currentPath)
                                        let outURL = FileManager.default.temporaryDirectory.appendingPathComponent(fileName)
                                        try data.write(to: outURL, options: .atomic)
                                        await MainActor.run {
                                            isDownloadingDir = false
                                            downloadedDirZipURL = outURL
                                        }
                                    } catch {
                                        await MainActor.run {
                                            isDownloadingDir = false
                                            copyToast = "打包下载失败: \(error.localizedDescription)"
                                        }
                                    }
                                }
                            } label: {
                                if isDownloadingDir {
                                    ProgressView()
                                } else {
                                    Image(systemName: "arrow.down.circle")
                                        .font(.system(size: 15))
                                }
                            }
                            .disabled(isLoading || isDownloadingDir || items.isEmpty)
                            Button {
                                showUploadImporter = true
                            } label: {
                                if isUploadingFiles {
                                    ProgressView()
                                } else {
                                    Image(systemName: "arrow.up.doc")
                                        .font(.system(size: 15))
                                }
                            }
                            .disabled(isLoading || isUploadingFiles)
                            Button {
                                Task { await loadDir(currentPath) }
                            } label: {
                                Image(systemName: "arrow.clockwise")
                                    .font(.system(size: 15))
                            }
                            .disabled(isLoading)
                        }
                    }
                }
            }
            .sheet(isPresented: Binding(get: { downloadedDirZipURL != nil }, set: { if !$0 { downloadedDirZipURL = nil } })) {
                if let zUrl = downloadedDirZipURL {
                    NavigationStack {
                        VStack(spacing: 16) {
                            Image(systemName: "doc.zipper")
                                .font(.system(size: 42))
                                .foregroundColor(.accentColor)
                            Text(zUrl.lastPathComponent)
                                .font(.system(size: 15, weight: .semibold))
                            ShareLink(item: zUrl) {
                                Label("保存 / 分享压缩包", systemImage: "square.and.arrow.up")
                                    .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.borderedProminent)
                            .padding(.horizontal, 24)
                        }
                        .padding()
                        .navigationTitle("目录打包完成")
                        .navigationBarTitleDisplayMode(.inline)
                        .toolbar {
                            ToolbarItem(placement: .cancellationAction) {
                                Button("关闭") { downloadedDirZipURL = nil }
                            }
                        }
                    }
                    .presentationDetents([.medium])
                }
            }
            .fileImporter(
                isPresented: $showUploadImporter,
                allowedContentTypes: [.item],
                allowsMultipleSelection: true
            ) { result in
                guard case .success(let urls) = result, !urls.isEmpty else { return }
                isUploadingFiles = true
                Task {
                    var uploadedCount = 0
                    var lastErr: String?
                    for url in urls {
                        let accessed = url.startAccessingSecurityScopedResource()
                        defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                        do {
                            let data = try Data(contentsOf: url)
                            let fileName = url.lastPathComponent
                            let targetPath = currentPath.isEmpty ? fileName : "\(currentPath)/\(fileName)"
                            let knownSha = items.first(where: { $0.path == targetPath })?.sha
                            try await engine.uploadRepoFileBytes(
                                pat,
                                repo: repo,
                                branch: branch,
                                path: targetPath,
                                data: data,
                                knownSha: knownSha,
                                message: "Upload \(fileName) via PushGit"
                            )
                            uploadedCount += 1
                        } catch {
                            lastErr = error.localizedDescription
                        }
                    }
                    await MainActor.run {
                        isUploadingFiles = false
                        if uploadedCount > 0 {
                            copyToast = "已上传 \(uploadedCount) 个文件到当前目录"
                        } else if let err = lastErr {
                            copyToast = "上传失败: \(err)"
                        }
                    }
                    if uploadedCount > 0 {
                        await loadDir(currentPath)
                    }
                }
            }
            .task { await loadDir("") }
        }
    }

    private static func splitIntoLineChunks(_ text: String, targetSize: Int = 20_000) -> [String] {
        guard text.count > targetSize else { return [text] }
        var out: [String] = []
        var start = text.startIndex
        while start < text.endIndex {
            let maxEnd = text.index(start, offsetBy: targetSize, limitedBy: text.endIndex) ?? text.endIndex
            var end = maxEnd
            if end < text.endIndex {
                let hardLimit = text.index(start, offsetBy: targetSize * 2, limitedBy: text.endIndex) ?? text.endIndex
                if let nl = text[end..<hardLimit].firstIndex(of: "\n") {
                    end = text.index(after: nl)
                }
            }
            out.append(String(text[start..<end]))
            start = end
        }
        return out
    }

    private func switchChunk(to targetIdx: Int) {
        guard isChunkedMode, !editorChunks.isEmpty else { return }
        let clamped = max(0, min(targetIdx, editorChunks.count - 1))
        if currentChunkIdx >= 0 && currentChunkIdx < editorChunks.count {
            editorChunks[currentChunkIdx] = editingText
        }
        currentChunkIdx = clamped
        editingText = editorChunks[clamped]
    }

    private func searchAndJumpChunk() {
        let q = chunkSearchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty, isChunkedMode, !editorChunks.isEmpty else { return }
        if currentChunkIdx >= 0 && currentChunkIdx < editorChunks.count {
            editorChunks[currentChunkIdx] = editingText
        }
        let chunksCopy = editorChunks
        let curIdx = currentChunkIdx
        Task {
            let hitIdx: Int? = await Task.detached(priority: .userInitiated) {
                let total = chunksCopy.count
                for offset in 1...total {
                    let idx = (curIdx + offset) % total
                    if chunksCopy[idx].localizedCaseInsensitiveContains(q) {
                        return idx
                    }
                }
                return nil
            }.value
            if let hitIdx {
                switchChunk(to: hitIdx)
            } else {
                copyToast = "未找到匹配内容"
            }
        }
    }

    private func loadDir(_ path: String) async {
        isLoading = true
        if let list = try? await engine.listRepoContents(pat, repo: repo, branch: branch, path: path) {
            currentPath = path
            items = list
            itemDates = await engine.fetchDirectoryLastModifiedMap(pat, repo: repo, branch: branch, paths: list.map { $0.path })
        }
        isLoading = false
    }
}

struct BuildHistorySheet: View {
    @ObservedObject var engine: PushGitEngine
    let pat: String
    let repo: String
    let initialRuns: [WorkflowRunInfo]
    var allRepos: [String] = []
    let targetRunId: Int64?
    let focusTrigger: UUID
    var onOpenDownloader: (() -> Void)? = nil
    var onRebuild: ((WorkflowRunInfo) -> Void)? = nil
    @Environment(\.dismiss) private var dismiss

    @State private var runs: [WorkflowRunInfo] = []
    @State private var page = 1
    @State private var hasMore = true
    @State private var isLoadingMore = false
    @State private var expandedRunId: Int64?
    @State private var refreshingRunId: Int64?
    @State private var cancellingRunId: Int64?
    @State private var pendingCancelRun: WorkflowRunInfo?
    @State private var fetchingLogRunId: Int64?
    @State private var pendingSaveZip: (run: WorkflowRunInfo, data: Data)?
    @State private var fetchingArtifactsRunId: Int64?
    @State private var artifactPickerRun: (run: WorkflowRunInfo, artifacts: [WorkflowArtifactInfo])?
    @State private var selectedArtifactIds: Set<Int64> = []
    @State private var isEnqueuingArtifacts = false
    @State private var showNoArtifactsAlert = false
    @State private var saveToastMessage: String?
    @State private var customLogFolderUrl: URL?
    @State private var showLogDirPicker = false
    @State private var nowDate = Date()
    @State private var pendingFocusRunId: Int64?
    @State private var flashingRunId: Int64?
    @State private var flashOpacity: Double = 0

    var body: some View {
        NavigationStack {
            ScrollViewReader { proxy in
                Group {
                    if runs.isEmpty {
                        VStack(spacing: 10) {
                            if isLoadingMore {
                                ProgressView()
                                Text("正在加载构建记录...")
                                    .font(.system(size: 13))
                                    .foregroundColor(.secondary)
                            } else {
                                Text("暂无构建记录")
                                    .font(.system(size: 13))
                                    .foregroundColor(.secondary)
                            }
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    } else {
                List {
                    ForEach(runs) { run in
                        VStack(alignment: .leading, spacing: 8) {
                            Button {
                                if expandedRunId == run.id {
                                    expandedRunId = nil
                                } else {
                                    expandedRunId = run.id
                                }
                            } label: {
                            let isActiveRun = run.status != "completed"
                            let isQueued = run.status == "queued" || run.status == "waiting"
                            let statusText = isActiveRun ? (isQueued ? "排队中" : "构建中") : (run.conclusion == "success" ? "成功" : "失败")
                            let statusColor: Color = isActiveRun ? (isQueued ? .orange : .blue) : (run.conclusion == "success" ? .green : .red)
                            let startIso = run.runStartedAt.isEmpty ? run.createdAt : run.runStartedAt
                            let startStr = formatLocalTime(startIso)
                            let endStr = formatLocalTime(run.updatedAt.isEmpty ? run.createdAt : run.updatedAt, includeDate: false)
                            let elapsedSec = max(0, Int(nowDate.timeIntervalSince(parseIsoDate(startIso) ?? nowDate)))
                            let (cleanRunName, verPart): (String, String) = {
                                var extractedVer = ""
                                var cleaned = run.name
                                if let range = run.name.range(of: #"^(v?\d+\.\d+\.\d+)\s*·\s*"#, options: .regularExpression) {
                                    let prefixStr = String(run.name[range])
                                    extractedVer = prefixStr.replacingOccurrences(of: #"\s*·\s*$"#, with: "", options: .regularExpression).trimmingCharacters(in: .whitespacesAndNewlines)
                                    let rest = String(run.name[range.upperBound...]).trimmingCharacters(in: .whitespacesAndNewlines)
                                    if !rest.isEmpty { cleaned = rest }
                                }
                                if extractedVer.isEmpty {
                                    let mapKey = "pushgit_run_ver_\(run.id)"
                                    var localVer = UserDefaults.standard.string(forKey: mapKey) ?? ""
                                    if localVer.isEmpty, let startDt = parseIsoDate(startIso) {
                                        let lastVer = UserDefaults.standard.string(forKey: "pushgit_last_dispatched_version") ?? ""
                                        let lastAt = UserDefaults.standard.double(forKey: "pushgit_last_dispatched_at")
                                        if !lastVer.isEmpty, abs(startDt.timeIntervalSince1970 - lastAt) <= 120 {
                                            localVer = lastVer
                                            UserDefaults.standard.set(lastVer, forKey: mapKey)
                                        }
                                    }
                                    extractedVer = localVer
                                }
                                if extractedVer.isEmpty { return (cleaned, "") }
                                let cleanV = extractedVer.lowercased().hasPrefix("v") ? extractedVer : "v\(extractedVer)"
                                return (cleaned, " · \(cleanV)")
                            }()
                            let runRepo = run.repoFullName.isEmpty ? repo : run.repoFullName
                            let metaLine = runRepo.isEmpty ? "\(run.branch)\(verPart)" : "\(runRepo) · \(run.branch)\(verPart)"
                            let fixedTimeLine = isActiveRun
                                ? "开始: \(startStr) · 已运行 \(elapsedSec)秒"
                                : "开始: \(startStr) · 结束: \(endStr)"

                            VStack(alignment: .leading, spacing: 6) {
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        PushGitMarqueeText(
                                            text: "#\(run.runNumber) · \(cleanRunName)",
                                            font: .system(size: 13.5, weight: .semibold),
                                            color: .primary,
                                            height: 17
                                        )
                                        PushGitMarqueeText(
                                            text: metaLine,
                                            font: .system(size: 10.5),
                                            color: .secondary,
                                            height: 14
                                        )
                                        Text(fixedTimeLine)
                                            .font(.system(size: 10.5))
                                            .foregroundColor(.secondary)
                                            .lineLimit(1)
                                    }
                                    Spacer(minLength: 6)
                                    Text(statusText)
                                        .font(.system(size: 11, weight: .bold))
                                        .foregroundColor(statusColor)
                                        .lineLimit(1)
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 3)
                                        .background(statusColor.opacity(0.14))
                                        .cornerRadius(6)
                                }
                                if isActiveRun {
                                    ProgressView()
                                        .progressViewStyle(.linear)
                                        .tint(statusColor)
                                }
                            }
                        }
                        .buttonStyle(.plain)

                        if expandedRunId == run.id {
                            let isRefreshingThis = refreshingRunId == run.id
                            let isCancellingThis = cancellingRunId == run.id
                            let isFetchingLogThis = fetchingLogRunId == run.id
                            let isFetchingArtifactsThis = fetchingArtifactsRunId == run.id
                            let isActiveRun = run.status != "completed"
                            let isQueued = run.status == "queued" || run.status == "waiting"
                            let rowTint: Color = isActiveRun ? (isQueued ? .orange : .blue) : (run.conclusion == "success" ? .green : .red)
                            VStack(alignment: .trailing, spacing: 5) {
                                if isRefreshingThis || isCancellingThis || isFetchingLogThis || isFetchingArtifactsThis {
                                    ProgressView()
                                        .progressViewStyle(.linear)
                                        .tint(rowTint)
                                }
                                HStack(spacing: 14) {
                                    Spacer()
                                    if isActiveRun {
                                        Button("取消") {
                                            pendingCancelRun = run
                                        }
                                        .font(.system(size: 12, weight: .medium))
                                        .buttonStyle(.plain)
                                        .foregroundColor(isCancellingThis ? .secondary : .red)
                                        .disabled(isCancellingThis)

                                        Button("刷新") {
                                            refreshSingleRun(run)
                                        }
                                        .font(.system(size: 12, weight: .medium))
                                        .buttonStyle(.plain)
                                        .foregroundColor(isRefreshingThis ? .secondary : .accentColor)
                                        .disabled(isRefreshingThis)
                                    } else {
                                        Button("下载成果") {
                                            fetchRunArtifacts(for: run)
                                        }
                                        .font(.system(size: 12, weight: .medium))
                                        .buttonStyle(.plain)
                                        .foregroundColor(isFetchingArtifactsThis ? .secondary : .accentColor)
                                        .disabled(isFetchingArtifactsThis)
                                    }

                                    Button("再次构建") {
                                        onRebuild?(run)
                                    }
                                    .font(.system(size: 12, weight: .medium))
                                    .buttonStyle(.plain)
                                    .foregroundColor(.accentColor)

                                    Button("获取日志") {
                                        downloadFullZipLog(for: run)
                                    }
                                    .font(.system(size: 12, weight: .medium))
                                    .buttonStyle(.plain)
                                    .foregroundColor(isFetchingLogThis ? .secondary : .accentColor)
                                    .disabled(isFetchingLogThis)
                                }
                            }
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(rowTint.opacity(0.07))
                            .cornerRadius(8)
                        }
                    }
                    .id(run.id)
                    .listRowBackground(
                        flashingRunId == run.id
                            ? Color.accentColor.opacity(flashOpacity)
                            : Color.clear
                    )
                }

                if hasMore {
                    Button {
                        guard !isLoadingMore else { return }
                        isLoadingMore = true
                        let next = page + 1
                        Task {
                            let targets = allRepos.isEmpty ? [repo] : allRepos
                            let more = await engine.listAllReposWorkflowRuns(pat, repos: targets, page: next, perRepo: 8)
                            if more.isEmpty {
                                hasMore = false
                            } else {
                                let existing = Set(runs.map { $0.id })
                                runs.append(contentsOf: more.filter { !existing.contains($0.id) })
                                page = next
                                hasMore = !more.isEmpty
                            }
                            isLoadingMore = false
                        }
                    } label: {
                        Text(isLoadingMore ? "加载中..." : "点击加载更多 (+15条)")
                            .frame(maxWidth: .infinity)
                    }
                }
            }
                    }
                }
            .navigationTitle("构建历史 (\(runs.count))")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
            .onAppear {
                runs = initialRuns
                hasMore = initialRuns.count >= 15
                pendingFocusRunId = targetRunId
                triggerFocusIfNeeded(proxy: proxy)
                let needsTargetFetch = targetRunId.map { tid in !runs.contains(where: { $0.id == tid }) } ?? false
                if (runs.isEmpty || needsTargetFetch) && !pat.isEmpty {
                    Task {
                        let targets = allRepos.isEmpty ? [repo] : allRepos
                        let fresh = await engine.listAllReposWorkflowRuns(pat, repos: targets, page: 1, perRepo: 8)
                        if !fresh.isEmpty {
                            runs = fresh
                            hasMore = true
                            triggerFocusIfNeeded(proxy: proxy)
                        }
                    }
                }
            }
            .onChange(of: runs.map { $0.id }) { _ in
                triggerFocusIfNeeded(proxy: proxy)
            }
            .onChange(of: focusTrigger) { _ in
                pendingFocusRunId = targetRunId
                triggerFocusIfNeeded(proxy: proxy)
            }
            }
            .task(id: runs.contains(where: { $0.status != "completed" })) {
                var tick = 0
                while runs.contains(where: { $0.status != "completed" }) {
                    nowDate = Date()
                    try? await Task.sleep(nanoseconds: 1_000_000_000)
                    tick += 1
                    if tick % 8 == 0 && !pat.isEmpty {
                        let targets = allRepos.isEmpty ? [repo] : allRepos
                        let fresh = await engine.listAllReposWorkflowRuns(pat, repos: targets, page: 1, perRepo: 8)
                        if !fresh.isEmpty {
                            runs = fresh
                            hasMore = true
                        }
                    }
                }
            }
            .overlay {
                if let picked = artifactPickerRun {
                    ZStack {
                        Color.black.opacity(0.38)
                            .ignoresSafeArea()
                            .onTapGesture {
                                if !isEnqueuingArtifacts { artifactPickerRun = nil }
                            }
                        VStack(alignment: .leading, spacing: 12) {
                            Text("下载成果 (#\(picked.run.runNumber))")
                                .font(.system(size: 17, weight: .semibold))
                            Text("请选择要下载的构建文件（将分别添加到下载管理）：")
                                .font(.system(size: 12.5))
                                .foregroundColor(.secondary)
                            VStack(spacing: 8) {
                                ForEach(picked.artifacts) { art in
                                    let isSel = selectedArtifactIds.contains(art.id)
                                    let sizeMb = String(format: "%.2f MB", Double(art.sizeBytes) / (1024.0 * 1024.0))
                                    Button {
                                        guard !isEnqueuingArtifacts else { return }
                                        if isSel { selectedArtifactIds.remove(art.id) }
                                        else { selectedArtifactIds.insert(art.id) }
                                    } label: {
                                        HStack(spacing: 10) {
                                            Image(systemName: isSel ? "checkmark.square.fill" : "square")
                                                .foregroundColor(isSel ? .accentColor : .secondary)
                                                .font(.system(size: 18))
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(art.name).font(.system(size: 13.5, weight: .semibold)).foregroundColor(.primary).lineLimit(1)
                                                Text(sizeMb).font(.system(size: 11)).foregroundColor(.secondary)
                                            }
                                            Spacer()
                                        }
                                        .padding(10)
                                        .background(Color(uiColor: .secondarySystemGroupedBackground))
                                        .cornerRadius(10)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            if isEnqueuingArtifacts {
                                ProgressView().progressViewStyle(.linear)
                            }
                            HStack(spacing: 12) {
                                Spacer()
                                Button("取消") {
                                    artifactPickerRun = nil
                                }
                                .foregroundColor(.secondary)
                                .disabled(isEnqueuingArtifacts)
                                Button("立即下载") {
                                    enqueueSelectedArtifacts(picked.artifacts)
                                }
                                .buttonStyle(.borderedProminent)
                                .disabled(selectedArtifactIds.isEmpty || isEnqueuingArtifacts)
                            }
                        }
                        .padding(18)
                        .background(Color(uiColor: .systemBackground))
                        .cornerRadius(18)
                        .shadow(color: .black.opacity(0.2), radius: 16, y: 6)
                        .padding(.horizontal, 24)
                    }
                }

                if let item = pendingSaveZip {
                    let fileName = "logs_\(item.run.id).zip"
                    let displayPath = customLogFolderUrl.map { "\($0.lastPathComponent)/\(fileName)" } ?? "Jools/files/\(fileName)"
                    ZStack {
                        Color.black.opacity(0.38)
                            .ignoresSafeArea()
                            .onTapGesture {
                                pendingSaveZip = nil
                                customLogFolderUrl = nil
                            }
                        VStack(alignment: .leading, spacing: 14) {
                            Text("保存完整日志")
                                .font(.system(size: 18, weight: .semibold))
                            Text("已获取完整日志压缩包（\(item.data.count / 1024) KB），是否保存到本地？")
                                .font(.system(size: 14))
                                .foregroundColor(.secondary)
                            Button {
                                showLogDirPicker = true
                            } label: {
                                HStack(spacing: 8) {
                                    Image(systemName: "folder.fill")
                                        .font(.system(size: 15))
                                        .foregroundColor(.accentColor)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text("保存路径（点击可更改）：")
                                            .font(.system(size: 11))
                                            .foregroundColor(.secondary)
                                        Text(displayPath)
                                            .font(.system(size: 12, weight: .medium))
                                            .foregroundColor(.accentColor)
                                            .multilineTextAlignment(.leading)
                                    }
                                    Spacer()
                                    Image(systemName: "chevron.right")
                                        .font(.system(size: 11))
                                        .foregroundColor(.secondary)
                                }
                                .padding(10)
                                .background(Color(uiColor: .secondarySystemGroupedBackground))
                                .cornerRadius(10)
                            }
                            .buttonStyle(.plain)

                            HStack(spacing: 12) {
                                Spacer()
                                Button("取消") {
                                    pendingSaveZip = nil
                                    customLogFolderUrl = nil
                                }
                                .foregroundColor(.secondary)
                                Button("确认保存") {
                                    if let folder = customLogFolderUrl {
                                        saveZipToCustomFolder(item.data, folderUrl: folder, fileName: fileName)
                                    } else {
                                        saveZipToAppFolder(item.data, fileName: fileName)
                                    }
                                    pendingSaveZip = nil
                                    customLogFolderUrl = nil
                                }
                                .buttonStyle(.borderedProminent)
                            }
                        }
                        .padding(20)
                        .background(Color(uiColor: .systemBackground))
                        .cornerRadius(18)
                        .shadow(color: .black.opacity(0.2), radius: 16, y: 6)
                        .padding(.horizontal, 28)
                    }
                }
            }
            .alert("提示", isPresented: $showNoArtifactsAlert) {
                Button("确定", role: .cancel) {}
            } message: {
                Text("本次构建没有成功生成任何文件。")
            }
            .sheet(isPresented: $showLogDirPicker) {
                JoolsFolderPickerView { url in
                    showLogDirPicker = false
                    if let url {
                        customLogFolderUrl = url
                    }
                }
            }
            .alert(
                "确认取消构建",
                isPresented: Binding(
                    get: { pendingCancelRun != nil },
                    set: { if !$0 { pendingCancelRun = nil } }
                )
            ) {
                Button("确认取消", role: .destructive) {
                    if let target = pendingCancelRun {
                        pendingCancelRun = nil
                        cancelSingleRun(target)
                    }
                }
                Button("暂不取消", role: .cancel) { pendingCancelRun = nil }
            } message: {
                Text("确定要取消 #\(pendingCancelRun?.runNumber ?? 0) · \(pendingCancelRun?.name ?? "") 吗？")
            }
            .alert(
                "提示",
                isPresented: Binding(
                    get: { saveToastMessage != nil },
                    set: { if !$0 { saveToastMessage = nil } }
                )
            ) {
                Button("确定", role: .cancel) { saveToastMessage = nil }
            } message: {
                Text(saveToastMessage ?? "")
            }
        }
    }

    private func fetchRunArtifacts(for run: WorkflowRunInfo) {
        guard !pat.isEmpty, fetchingArtifactsRunId == nil else { return }
        fetchingArtifactsRunId = run.id
        Task {
            do {
                let runRepo = run.repoFullName.isEmpty ? repo : run.repoFullName
                let list = try await engine.listRunArtifacts(pat, repo: runRepo, runId: run.id)
                if list.isEmpty {
                    showNoArtifactsAlert = true
                } else {
                    selectedArtifactIds = Set(list.map { $0.id })
                    artifactPickerRun = (run, list)
                }
            } catch {
                saveToastMessage = "获取构建产物失败: \(error.localizedDescription)"
            }
            if fetchingArtifactsRunId == run.id { fetchingArtifactsRunId = nil }
        }
    }

    private func enqueueSelectedArtifacts(_ artifacts: [WorkflowArtifactInfo]) {
        let chosen = artifacts.filter { selectedArtifactIds.contains($0.id) }
        guard !chosen.isEmpty, !isEnqueuingArtifacts else { return }
        isEnqueuingArtifacts = true
        Task {
            var started = 0
            for art in chosen {
                if let directUrl = try? await engine.resolveArtifactDownloadURL(pat, archiveDownloadURL: art.archiveDownloadURL),
                   !directUrl.isEmpty {
                    UniversalDownloaderEngine.shared.startOrEnqueueLink(
                        rawInput: directUrl,
                        threads: 8,
                        customFileName: "\(art.name).zip"
                    )
                    started += 1
                }
            }
            isEnqueuingArtifacts = false
            artifactPickerRun = nil
            if started > 0 {
                onOpenDownloader?()
            } else {
                saveToastMessage = "获取下载链接失败"
            }
        }
    }

    private func cancelSingleRun(_ run: WorkflowRunInfo) {
        guard !pat.isEmpty, cancellingRunId == nil else { return }
        cancellingRunId = run.id
        Task {
            do {
                let runRepo = run.repoFullName.isEmpty ? repo : run.repoFullName
                try await engine.cancelWorkflowRun(pat, repo: runRepo, runId: run.id)
                saveToastMessage = "已请求取消工作流"
                if let updated = try? await engine.getWorkflowRun(pat, repo: repo, runId: run.id),
                   let idx = runs.firstIndex(where: { $0.id == updated.id }) {
                    runs[idx] = updated
                }
            } catch {
                saveToastMessage = "取消失败: \(error.localizedDescription)"
            }
            if cancellingRunId == run.id { cancellingRunId = nil }
        }
    }

    private func refreshSingleRun(_ run: WorkflowRunInfo) {
        guard !pat.isEmpty, refreshingRunId == nil else { return }
        refreshingRunId = run.id
        Task {
            do {
                let runRepo = run.repoFullName.isEmpty ? repo : run.repoFullName
                let updated = try await engine.getWorkflowRun(pat, repo: runRepo, runId: run.id)
                if let idx = runs.firstIndex(where: { $0.id == updated.id }) {
                    runs[idx] = updated
                }
            } catch {
                saveToastMessage = "刷新状态失败: \(error.localizedDescription)"
            }
            if refreshingRunId == run.id { refreshingRunId = nil }
        }
    }

    private func downloadFullZipLog(for run: WorkflowRunInfo) {
        guard !pat.isEmpty, fetchingLogRunId == nil else { return }
        fetchingLogRunId = run.id
        Task {
            do {
                let runRepo = run.repoFullName.isEmpty ? repo : run.repoFullName
                let data = try await engine.downloadRunLogsZip(pat, repo: runRepo, runId: run.id)
                pendingSaveZip = (run, data)
            } catch {
                saveToastMessage = error.localizedDescription
            }
            if fetchingLogRunId == run.id { fetchingLogRunId = nil }
        }
    }

    private func saveZipToCustomFolder(_ data: Data, folderUrl: URL, fileName: String) {
        let acc = folderUrl.startAccessingSecurityScopedResource()
        defer { if acc { folderUrl.stopAccessingSecurityScopedResource() } }
        let outUrl = folderUrl.appendingPathComponent(fileName)
        do {
            try data.write(to: outUrl, options: .atomic)
            saveToastMessage = "已保存至 \(folderUrl.lastPathComponent)/\(fileName)"
        } catch {
            saveToastMessage = "保存失败：\(error.localizedDescription)"
        }
    }

    private func saveZipToAppFolder(_ data: Data, fileName: String) {
        let fm = FileManager.default
        let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first!
        let filesDir = docs.appendingPathComponent("files", isDirectory: true)
        let outUrl = filesDir.appendingPathComponent(fileName)
        do {
            if !fm.fileExists(atPath: filesDir.path) {
                try fm.createDirectory(at: filesDir, withIntermediateDirectories: true)
            }
            try data.write(to: outUrl, options: .atomic)
            saveToastMessage = "已保存至 文件 -> 我的 iPhone -> Jools -> files -> \(fileName)"
        } catch {
            saveToastMessage = "保存失败：\(error.localizedDescription)"
        }
    }

    private func parseIsoDate(_ iso: String) -> Date? {
        guard !iso.isEmpty else { return nil }
        let p = DateFormatter()
        p.dateFormat = "yyyy-MM-dd'T'HH:mm:ss'Z'"
        p.timeZone = TimeZone(abbreviation: "UTC")
        return p.date(from: iso)
    }

    private func triggerFocusIfNeeded(proxy: ScrollViewProxy) {
        guard let targetId = pendingFocusRunId,
              runs.contains(where: { $0.id == targetId }) else { return }
        pendingFocusRunId = nil
        expandedRunId = targetId
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 160_000_000)
            withAnimation(.easeInOut(duration: 0.35)) {
                proxy.scrollTo(targetId, anchor: .top)
            }
            try? await Task.sleep(nanoseconds: 350_000_000)
            flashingRunId = targetId
            flashOpacity = 0
            for _ in 0..<2 {
                withAnimation(.easeInOut(duration: 0.28)) {
                    flashOpacity = 0.38
                }
                try? await Task.sleep(nanoseconds: 300_000_000)
                withAnimation(.easeInOut(duration: 0.28)) {
                    flashOpacity = 0
                }
                try? await Task.sleep(nanoseconds: 260_000_000)
            }
            if flashingRunId == targetId {
                flashingRunId = nil
            }
        }
    }

    private func formatLocalTime(_ iso: String, includeDate: Bool = true) -> String {
        guard let d = parseIsoDate(iso) else { return iso.isEmpty ? "--" : iso }
        let out = DateFormatter()
        out.dateFormat = includeDate ? "yyyy-MM-dd HH:mm:ss" : "HH:mm:ss"
        out.timeZone = TimeZone.current
        return out.string(from: d)
    }
}

private enum PushGitPickMode: String, Identifiable {
    case zip, folder, files
    var id: String { rawValue }
}

private struct PushGitDocumentPicker: UIViewControllerRepresentable {
    let mode: PushGitPickMode
    let onPick: ([URL]) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onPick: onPick) }

    func makeUIViewController(context: Context) -> UIDocumentPickerViewController {
        let types: [UTType]
        let asCopy: Bool
        switch mode {
        case .zip:
            types = [.zip, .archive]
            asCopy = true
        case .folder:
            types = [.folder]
            asCopy = false
        case .files:
            types = [.item]
            asCopy = true
        }
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: types, asCopy: asCopy)
        picker.allowsMultipleSelection = (mode == .files)
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIDocumentPickerViewController, context: Context) {}

    final class Coordinator: NSObject, UIDocumentPickerDelegate {
        let onPick: ([URL]) -> Void
        init(onPick: @escaping ([URL]) -> Void) { self.onPick = onPick }

        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
            onPick(urls)
        }

        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
            onPick([])
        }
    }
}

private struct PushGitMarqueeText: View {
    let text: String
    let font: Font
    let color: Color
    let height: CGFloat

    @State private var containerWidth: CGFloat = 0
    @State private var textWidth: CGFloat = 0
    @State private var offsetX: CGFloat = 0

    var body: some View {
        let shouldScroll = textWidth > containerWidth && containerWidth > 0
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Text(text)
                    .font(font)
                    .foregroundColor(color)
                    .lineLimit(1)
                    .fixedSize(horizontal: true, vertical: false)
                    .background(
                        GeometryReader { textGeo in
                            Color.clear
                                .onAppear {
                                    textWidth = textGeo.size.width
                                    restartAnimation()
                                }
                                .onChange(of: text) { _ in
                                    textWidth = textGeo.size.width
                                    restartAnimation()
                                }
                        }
                    )
                    .offset(x: shouldScroll ? offsetX : 0)
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .leading)
            .clipped()
            .onAppear {
                containerWidth = geo.size.width
                restartAnimation()
            }
            .onChange(of: geo.size.width) { w in
                containerWidth = w
                restartAnimation()
            }
        }
        .frame(height: height)
    }

    private func restartAnimation() {
        offsetX = 0
        let overflow = textWidth - containerWidth
        guard overflow > 4 else { return }
        let duration = max(3.0, Double(overflow) / 26.0)
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) {
            withAnimation(.linear(duration: duration).repeatForever(autoreverses: true)) {
                offsetX = -overflow - 8
            }
        }
    }
}
