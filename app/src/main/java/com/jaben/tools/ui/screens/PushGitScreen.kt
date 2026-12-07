package com.jaben.tools.ui.screens

import com.jaben.tools.ui.components.isolatedVerticalBounce
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jaben.tools.R

import androidx.documentfile.provider.DocumentFile
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Date
import java.util.TimeZone
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jaben.tools.data.IncomingShareManager
import com.jaben.tools.tools.git.BuildMonitorManager
import com.jaben.tools.tools.git.GitDiffSummary
import com.jaben.tools.tools.git.PushFileEntry
import com.jaben.tools.data.OutputStorageHelper
import com.jaben.tools.tools.git.PushGitEngine
import java.io.ByteArrayInputStream
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.mutableStateMapOf
import com.jaben.tools.tools.git.RepoContentItem
import com.jaben.tools.tools.git.WorkflowInfo
import com.jaben.tools.tools.git.WorkflowInputField
import com.jaben.tools.tools.git.WorkflowRunInfo
import com.jaben.tools.tools.git.WorkflowArtifactInfo
import com.jaben.tools.tools.downloader.UniversalDownloaderEngine
import com.jaben.tools.data.ProxyManager
import com.jaben.tools.data.GfwRuleManager
import kotlinx.coroutines.delay
import com.jaben.tools.ui.theme.LocalAppThemeVisuals
import com.jaben.tools.ui.theme.liquidGlassSurface
import kotlinx.coroutines.launch

@Composable
fun PushGitScreen(
    onBack: () -> Unit,
    onOpenDownloader: () -> Unit = {},
    initialOpenHistory: Boolean = false,
    initialFocusRunId: Long? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val mainScrollState = rememberScrollState()
    var shouldStickBottom by remember { mutableStateOf(false) }
    val engine = remember(context) { PushGitEngine(context) }

    var pat by remember { mutableStateOf(engine.loadSavedToken()) }
    var connectedUser by remember { mutableStateOf<String?>(null) }

    var savedTokens by remember { mutableStateOf(engine.getSavedTokens()) }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var showTokenManagerDialog by remember { mutableStateOf(false) }
    var showRepoEditorDialog by remember { mutableStateOf(false) }
    var showCreateRepoDialog by remember { mutableStateOf(false) }
    var newRepoName by remember { mutableStateOf("") }
    var newRepoDesc by remember { mutableStateOf("") }
    var newRepoPrivate by remember { mutableStateOf(false) }
    var newRepoAutoInit by remember { mutableStateOf(true) }
    var isCreatingRepo by remember { mutableStateOf(false) }
    var createRepoError by remember { mutableStateOf<String?>(null) }
    var newTokenInput by remember { mutableStateOf("") }

    var targetRepo by remember { mutableStateOf(engine.loadSavedRepo()) }
    var repos by remember { mutableStateOf<List<String>>(emptyList()) }
    var repoMenuExpanded by remember { mutableStateOf(false) }

    var branch by remember { mutableStateOf(engine.loadSavedBranch()) }
    var branches by remember { mutableStateOf(listOf("main")) }
    var branchMenuExpanded by remember { mutableStateOf(false) }
    var commitMessage by remember { mutableStateOf(engine.loadSavedMessage()) }

    var selectedFiles by remember { mutableStateOf<List<PushFileEntry>>(emptyList()) }
    var lastPickerMode by remember { mutableStateOf(engine.loadLastPickerMode()) }
    var diffSummary by remember { mutableStateOf<GitDiffSummary?>(null) }
    var selectedUploadPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedDeletePaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var syncDeletions by remember { mutableStateOf(false) }
    var forceFullPush by remember { mutableStateOf(false) }

    var isFetchingMeta by remember { mutableStateOf(false) }
    var isInspecting by remember { mutableStateOf(false) }
    var isPushing by remember { mutableStateOf(false) }
    var pushDone by remember { mutableIntStateOf(0) }
    var pushTotal by remember { mutableIntStateOf(0) }
    var pushStatus by remember { mutableStateOf("") }

    LaunchedEffect(mainScrollState.maxValue, isInspecting, isPushing, pushDone, diffSummary, pushStatus) {
        if ((shouldStickBottom || isInspecting || isPushing) && mainScrollState.value < mainScrollState.maxValue) {
            mainScrollState.animateScrollTo(mainScrollState.maxValue)
            if (!isInspecting && !isPushing) {
                shouldStickBottom = false
            }
        }
    }

    var workflows by remember { mutableStateOf<List<WorkflowInfo>>(emptyList()) }
    var selectedWorkflow by remember { mutableStateOf<WorkflowInfo?>(null) }
    var workflowInputs by remember { mutableStateOf<List<WorkflowInputField>>(emptyList()) }
    val workflowInputValues = remember { mutableStateMapOf<String, String>() }
    var showWorkflowPickerDialog by remember { mutableStateOf(false) }
    var showRunWorkflowDialog by remember { mutableStateOf(false) }
    var buildAndroidEnabled by remember { mutableStateOf(true) }
    var buildIosEnabled by remember { mutableStateOf(true) }
    var latestReleaseStatus by remember { mutableStateOf<com.jaben.tools.tools.git.LatestReleaseStatus?>(null) }
    var isLoadingWorkflowInputs by remember { mutableStateOf(false) }
    var isDispatchingWorkflow by remember { mutableStateOf(false) }
    var hasPendingBuildAfterPush by remember { mutableStateOf(false) }
    var workflowRuns by remember { mutableStateOf<List<WorkflowRunInfo>>(emptyList()) }
    var showRunHistoryDialog by remember { mutableStateOf(false) }
    var pendingFocusRunId by remember(initialFocusRunId) { mutableStateOf(initialFocusRunId) }
    var historyRuns by remember { mutableStateOf<List<WorkflowRunInfo>>(emptyList()) }
    var historyPage by remember { mutableIntStateOf(1) }
    var hasMoreHistory by remember { mutableStateOf(true) }
    var isLoadingMoreHistory by remember { mutableStateOf(false) }
    var isFetchingRuns by remember { mutableStateOf(false) }
    val observedActiveRunIds = remember { mutableStateMapOf<Long, Boolean>() }
    val dismissedCompletedRunIds = remember { mutableStateMapOf<Long, Boolean>() }
    val lastKnownRunStates = remember { mutableStateMapOf<Long, String>() }
    var hasSeededRunStates by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(initialOpenHistory, initialFocusRunId) {
        if (initialOpenHistory) {
            pendingFocusRunId = initialFocusRunId
            showRunHistoryDialog = true
            if (pat.isNotBlank() && targetRepo.isNotBlank()) {
                isFetchingRuns = true
                engine.listWorkflowRuns(pat, targetRepo, page = 1, perPage = 15).onSuccess { runs ->
                    workflowRuns = runs
                    historyRuns = runs
                    historyPage = 1
                    hasMoreHistory = runs.size >= 15
                }
                isFetchingRuns = false
            }
        }
    }

    LaunchedEffect(Unit) {
        val sharedUris = IncomingShareManager.consumeUris("tool/pushgit")
        if (!sharedUris.isNullOrEmpty()) {
            val first = sharedUris.first()
            val isSingleZip = sharedUris.size == 1 && first.toString().lowercase().endsWith(".zip")
            val res = if (isSingleZip) engine.readZipUri(first) else engine.readFileUris(sharedUris, "")
            res.onSuccess { list ->
                selectedFiles = list
                diffSummary = null
                pushStatus = "已从外部导入 ${list.size} 个文件，请先比对差异"
            }.onFailure { err ->
                Toast.makeText(context, "导入失败: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    var isFetchingFailedLog by remember { mutableStateOf(false) }
    var pendingCancelRun by remember { mutableStateOf<WorkflowRunInfo?>(null) }

    fun refreshGitHubMeta(tokenToUse: String = pat) {
        if (tokenToUse.isBlank()) return
        scope.launch {
            isFetchingMeta = true
            engine.verifyToken(tokenToUse).onSuccess { user ->
                connectedUser = user
            }.onFailure {
                connectedUser = null
            }
            engine.listRepos(tokenToUse).onSuccess { list ->
                if (list.isNotEmpty()) {
                    repos = list
                    if (targetRepo.isBlank() || targetRepo !in list) {
                        targetRepo = list.first()
                    }
                }
            }
            engine.listBranches(tokenToUse, targetRepo).onSuccess { bList ->
                if (bList.isNotEmpty()) {
                    branches = bList
                    if (branch.isBlank() || branch !in bList) {
                        branch = if ("main" in bList) "main" else bList.first()
                    }
                }
            }
            engine.listWorkflows(tokenToUse, targetRepo).onSuccess { wfList ->
                workflows = wfList
                if (selectedWorkflow == null || wfList.none { it.id == selectedWorkflow?.id }) {
                    selectedWorkflow = wfList.firstOrNull()
                }
            }
            engine.listWorkflowRuns(tokenToUse, targetRepo).onSuccess { runs ->
                workflowRuns = runs
            }
            isFetchingMeta = false
        }
    }

    fun openWorkflowInputDialog(wf: WorkflowInfo) {
        selectedWorkflow = wf
        scope.launch {
            isLoadingWorkflowInputs = true
            val releaseStatus = engine.fetchLatestReleaseStatus(pat, targetRepo)
            latestReleaseStatus = releaseStatus
            buildAndroidEnabled = releaseStatus?.defaultBuildAndroid ?: true
            buildIosEnabled = releaseStatus?.defaultBuildIos ?: true
            val nextVer = engine.fetchNextReleaseVersion(pat, targetRepo)
            engine.fetchWorkflowInputs(pat, targetRepo, wf.path, branch)
                .onSuccess { fields ->
                    workflowInputs = fields
                    workflowInputValues.clear()
                    fields.forEach { f ->
                        val k = f.key.lowercase()
                        val prefill = when {
                            k == "build_android" -> if (buildAndroidEnabled) "true" else "false"
                            k == "build_ios" -> if (buildIosEnabled) "true" else "false"
                            f.options.isNotEmpty() -> f.defaultValue.takeIf { it in f.options } ?: f.options.first()
                            k.contains("version") && !nextVer.isNullOrBlank() -> nextVer
                            k.contains("changelog") -> ""
                            else -> f.defaultValue
                        }
                        workflowInputValues[f.key] = prefill
                    }
                    showRunWorkflowDialog = true
                }
                .onFailure {
                    workflowInputs = emptyList()
                    showRunWorkflowDialog = true
                }
            isLoadingWorkflowInputs = false
        }
    }

    LaunchedEffect(Unit) {
        if (pat.isNotBlank()) refreshGitHubMeta(pat)
    }

    val activeRuns = workflowRuns.filter { it.status != "completed" }
    LaunchedEffect(workflowRuns, pat, targetRepo) {
        workflowRuns.forEach { run ->
            if (run.status != "completed") {
                observedActiveRunIds[run.id] = true
            }
        }
        if (workflowRuns.isNotEmpty()) {
            BuildMonitorManager.onRunsObserved(context, pat, targetRepo, workflowRuns)
        }
    }
    val hasActiveRuns = activeRuns.isNotEmpty()
    LaunchedEffect(hasActiveRuns, pat, targetRepo) {
        while (hasActiveRuns && pat.isNotBlank()) {
            delay(5000)
            engine.listWorkflowRuns(pat, targetRepo).onSuccess { runs ->
                workflowRuns = runs
            }
        }
    }

    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                engine.readZipUri(uri).onSuccess { list ->
                    lastPickerMode = "zip"
                    engine.saveLastPickerMode("zip")
                    selectedFiles = list
                    diffSummary = null
                    pushStatus = ""
                    Toast.makeText(context, "已解析 ${list.size} 个文件", Toast.LENGTH_SHORT).show()
                    delay(60)
                    mainScrollState.animateScrollTo(mainScrollState.maxValue)
                }.onFailure {
                    Toast.makeText(context, "读取压缩包失败", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                engine.readFolderUri(uri).onSuccess { list ->
                    lastPickerMode = "folder"
                    engine.saveLastPickerMode("folder")
                    selectedFiles = list
                    diffSummary = null
                    pushStatus = ""
                    Toast.makeText(context, "已读取 ${list.size} 个文件", Toast.LENGTH_SHORT).show()
                    delay(60)
                    mainScrollState.animateScrollTo(mainScrollState.maxValue)
                }.onFailure {
                    Toast.makeText(context, "读取文件夹失败", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val filesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                engine.readFileUris(uris, "").onSuccess { list ->
                    lastPickerMode = "files"
                    engine.saveLastPickerMode("files")
                    selectedFiles = list
                    diffSummary = null
                    pushStatus = ""
                    Toast.makeText(context, "已选择 ${list.size} 个文件", Toast.LENGTH_SHORT).show()
                    delay(60)
                    mainScrollState.animateScrollTo(mainScrollState.maxValue)
                }.onFailure {
                    Toast.makeText(context, "读取文件失败", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "PushGit",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!connectedUser.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF1B8E3E)
                ) {
                    Text(
                        text = "@$connectedUser",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = { showTokenManagerDialog = true }) {
                Icon(
                    Icons.Rounded.Key,
                    contentDescription = "管理 Token",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = { refreshGitHubMeta(pat) },
                enabled = !isFetchingMeta
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "刷新仓库",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(mainScrollState)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card 1: Saved Account Selector + Target Repository + PAT
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = LocalAppThemeVisuals.current.cardContainerColor,
                contentColor = LocalAppThemeVisuals.current.cardContentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .liquidGlassSurface(cornerRadius = 18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("用户与目标仓库", fontSize = 14.sp, fontWeight = FontWeight.Bold)

                    // Saved Account / Token Dropdown
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (savedTokens.isNotEmpty()) accountMenuExpanded = true
                                    else showTokenManagerDialog = true
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (savedTokens.isEmpty()) {
                                        "点击右上角钥匙图标保存 Token"
                                    } else {
                                        "已存账号: ${connectedUser?.let { "@$it" } ?: "选择用户"} (${savedTokens.size})"
                                    },
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text("▾", fontSize = 12.sp)
                            }
                        }
                        DropdownMenu(
                            expanded = accountMenuExpanded,
                            onDismissRequest = { accountMenuExpanded = false }
                        ) {
                            savedTokens.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text("@${acc.username} (${acc.token.take(8)}...)") },
                                    onClick = {
                                        accountMenuExpanded = false
                                        pat = acc.token
                                        connectedUser = acc.username
                                        diffSummary = null
                                        refreshGitHubMeta(acc.token)
                                    }
                                )
                            }
                        }
                    }

                    // Target Repository Dropdown (left) + Edit Repo Button (right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { if (pat.isNotBlank()) repoMenuExpanded = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = targetRepo.ifBlank { "选择目标仓库" },
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (repos.isEmpty()) "待拉取" else "▾ (${repos.size})", fontSize = 12.sp)
                                }
                            }
                            DropdownMenu(
                                expanded = repoMenuExpanded,
                                onDismissRequest = { repoMenuExpanded = false }
                            ) {
                                repos.forEach { r ->
                                    DropdownMenuItem(
                                        text = { Text(r) },
                                        onClick = {
                                            repoMenuExpanded = false
                                            targetRepo = r
                                            engine.saveConfig(pat, r, branch, commitMessage)
                                            diffSummary = null
                                            scope.launch {
                                                engine.listBranches(pat, r).onSuccess { bList ->
                                                    if (bList.isNotEmpty()) {
                                                        branches = bList
                                                        if (branch.isBlank() || branch !in bList) {
                                                            branch = if ("main" in bList) "main" else bList.first()
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                                androidx.compose.material3.HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "新建仓库",
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        }
                                    },
                                    onClick = {
                                        repoMenuExpanded = false
                                        newRepoName = ""
                                        newRepoDesc = ""
                                        newRepoPrivate = false
                                        newRepoAutoInit = true
                                        createRepoError = null
                                        showCreateRepoDialog = true
                                    }
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = { showRepoEditorDialog = true },
                            enabled = pat.isNotBlank() && targetRepo.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "编辑仓库",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("编辑", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (!connectedUser.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF1B8E3E),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Connected as @$connectedUser",
                                fontSize = 12.sp,
                                color = Color(0xFF1B8E3E),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Card 2: Branch & Commit
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = LocalAppThemeVisuals.current.cardContainerColor,
                contentColor = LocalAppThemeVisuals.current.cardContentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .liquidGlassSurface(cornerRadius = 18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("分支与提交信息", fontSize = 14.sp, fontWeight = FontWeight.Bold)

                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { if (branches.isNotEmpty()) branchMenuExpanded = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "分支: ${branch.ifBlank { "main" }}",
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(if (branches.isEmpty()) "待拉取" else "▾ (${branches.size})", fontSize = 12.sp)
                            }
                        }
                        DropdownMenu(
                            expanded = branchMenuExpanded,
                            onDismissRequest = { branchMenuExpanded = false }
                        ) {
                            branches.forEach { b ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = b,
                                            fontWeight = if (b == branch) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        branchMenuExpanded = false
                                        branch = b
                                        diffSummary = null
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = commitMessage,
                        onValueChange = { commitMessage = it },
                        label = { Text("Commit Message") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Card 3: Native Android File Picker & Diff Preview
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = LocalAppThemeVisuals.current.cardContainerColor,
                contentColor = LocalAppThemeVisuals.current.cardContentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .liquidGlassSurface(cornerRadius = 18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("选择上传内容", fontSize = 14.sp, fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PickerModeButton(
                            label = "ZIP",
                            icon = Icons.Rounded.FolderZip,
                            selected = lastPickerMode == "zip",
                            onClick = { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                            modifier = Modifier.weight(1f)
                        )
                        PickerModeButton(
                            label = "文件夹",
                            icon = Icons.Rounded.Folder,
                            selected = lastPickerMode == "folder",
                            onClick = { folderPicker.launch(null) },
                            modifier = Modifier.weight(1f)
                        )
                        PickerModeButton(
                            label = "文件",
                            icon = Icons.Rounded.InsertDriveFile,
                            selected = lastPickerMode == "files",
                            onClick = { filesPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val diff = diffSummary
                    if (diff != null) {
                        Text(
                            text = "比对结果：新增 ${diff.addedFiles.size} · 修改 ${diff.modifiedFiles.size} · 远程独有 ${diff.deletedPaths.size} · 未变 ${diff.unchangedCount}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { forceFullPush = !forceFullPush }
                        ) {
                            Checkbox(checked = forceFullPush, onCheckedChange = { forceFullPush = it })
                            Text("全量覆盖推送（默认仅推送变动文件）", fontSize = 12.sp)
                        }
                        if (diff.deletedPaths.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { syncDeletions = !syncDeletions }
                            ) {
                                Checkbox(checked = syncDeletions, onCheckedChange = { syncDeletions = it })
                                Text("同步删除远程独有文件 (${diff.deletedPaths.size})", fontSize = 12.sp)
                            }
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .isolatedVerticalBounce()
                                .heightIn(max = 200.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(diff.addedFiles, key = { "add_${it.relativePath}" }) { f ->
                                val isChecked = f.relativePath in selectedUploadPaths
                                DiffRowItem(
                                    label = "新增",
                                    badgeColor = Color(0xFF1B8E3E),
                                    path = f.relativePath,
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedUploadPaths = if (checked) selectedUploadPaths + f.relativePath
                                        else selectedUploadPaths - f.relativePath
                                    }
                                )
                            }
                            items(diff.modifiedFiles, key = { "mod_${it.relativePath}" }) { f ->
                                val isChecked = f.relativePath in selectedUploadPaths
                                DiffRowItem(
                                    label = "修改",
                                    badgeColor = Color(0xFFD97706),
                                    path = f.relativePath,
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedUploadPaths = if (checked) selectedUploadPaths + f.relativePath
                                        else selectedUploadPaths - f.relativePath
                                    }
                                )
                            }
                            items(diff.deletedPaths, key = { "del_$it" }) { p ->
                                val isChecked = p in selectedDeletePaths
                                DiffRowItem(
                                    label = "删除",
                                    badgeColor = Color(0xFFDC2626),
                                    path = p,
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedDeletePaths = if (checked) selectedDeletePaths + p
                                        else selectedDeletePaths - p
                                    }
                                )
                            }
                        }
                    } else if (selectedFiles.isNotEmpty()) {
                        val totalKb = selectedFiles.sumOf { it.sizeBytes } / 1024.0
                        Text(
                            text = "已就绪 ${selectedFiles.size} 个文件 (${String.format("%.1f KB", totalKb)})，请先比对差异",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .isolatedVerticalBounce()
                                .heightIn(max = 160.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(selectedFiles, key = { it.relativePath }) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = entry.relativePath,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            selectedFiles = selectedFiles.filterNot { it.relativePath == entry.relativePath }
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "移除", modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isPushing && pushTotal > 0) {
                LinearProgressIndicator(
                    progress = { pushDone.toFloat() / pushTotal.toFloat() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (pushStatus.isNotEmpty()) {
                Text(
                    text = pushStatus,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Bottom Action Button: First Inspect Diff, then Push Changes
        val currentDiff = diffSummary
        val readyToPushCount = if (currentDiff != null) {
            val uploadCnt = if (forceFullPush) selectedFiles.size
            else currentDiff.uploadFiles.count { it.relativePath in selectedUploadPaths }
            val deleteCnt = if (syncDeletions) currentDiff.deletedPaths.count { it in selectedDeletePaths } else 0
            uploadCnt + deleteCnt
        } else 0

        Button(
            onClick = {
                engine.saveConfig(pat, targetRepo, branch, commitMessage)
                if (currentDiff == null) {
                    scope.launch {
                        isInspecting = true
                        shouldStickBottom = true
                        pushStatus = "正在比对仓库文件..."
                        try {
                            engine.inspectChanges(pat, targetRepo, branch, selectedFiles)
                                .onSuccess { diff ->
                                    diffSummary = diff
                                    selectedUploadPaths = diff.uploadFiles.map { it.relativePath }.toSet()
                                    selectedDeletePaths = diff.deletedPaths.toSet()
                                    pushStatus = if (diff.uploadFiles.isEmpty() && diff.deletedPaths.isEmpty()) {
                                        "与仓库完全一致，无需推送"
                                    } else {
                                        "比对完成：${diff.addedFiles.size} 新增，${diff.modifiedFiles.size} 修改"
                                    }
                                }
                                .onFailure { err ->
                                    pushStatus = "比对失败: ${err.message}"
                                    Toast.makeText(context, "比对失败", Toast.LENGTH_SHORT).show()
                                }
                        } finally {
                            isInspecting = false
                        }
                    }
                } else {
                    scope.launch {
                        isPushing = true
                        pushDone = 0
                        shouldStickBottom = true
                        try {
                            val filteredDiff = currentDiff.copy(
                                addedFiles = currentDiff.addedFiles.filter { it.relativePath in selectedUploadPaths },
                                modifiedFiles = currentDiff.modifiedFiles.filter { it.relativePath in selectedUploadPaths },
                                deletedPaths = currentDiff.deletedPaths.filter { it in selectedDeletePaths }
                            )
                            pushTotal = if (forceFullPush) selectedFiles.size else filteredDiff.uploadFiles.size
                            engine.pushDiff(
                                pat = pat,
                                ownerRepoInput = targetRepo,
                                branchInput = branch,
                                commitMessageInput = commitMessage,
                                diff = filteredDiff,
                                syncDeletions = syncDeletions,
                                overrideFiles = if (forceFullPush) selectedFiles else null
                            ) { done, total, cur ->
                                pushDone = done
                                pushTotal = total
                                pushStatus = "推送中 ($done/$total): $cur"
                            }.onSuccess { res ->
                                pushStatus = "推送成功: ${res.fileCount} 个文件 (${res.commitSha.take(7)})"
                                hasPendingBuildAfterPush = true
                                diffSummary = null
                                Toast.makeText(context, "推送成功", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                pushStatus = "推送失败: ${err.message}"
                                Toast.makeText(context, "推送失败", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isPushing = false
                        }
                    }
                }
            },
            enabled = !isInspecting && !isPushing && pat.isNotBlank() && targetRepo.isNotBlank() && selectedFiles.isNotEmpty() &&
                (currentDiff == null || readyToPushCount > 0),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(48.dp)
        ) {
            Icon(
                imageVector = if (currentDiff == null) Icons.Rounded.ManageSearch else Icons.Rounded.CloudUpload,
                contentDescription = null
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    isInspecting -> "正在比对..."
                    isPushing -> "正在推送..."
                    currentDiff == null -> "比对仓库差异"
                    else -> if (forceFullPush) "全量 Push ($readyToPushCount)" else "Push 变动文件 ($readyToPushCount)"
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    colors = if (hasPendingBuildAfterPush) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF1B8E3E),
                            contentColor = Color.White
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    onClick = {
                        scope.launch {
                            isLoadingWorkflowInputs = true
                            val wfList = engine.listWorkflows(pat, targetRepo).getOrNull()?.takeIf { it.isNotEmpty() } ?: workflows
                            workflows = wfList
                            isLoadingWorkflowInputs = false
                            when {
                                wfList.isEmpty() -> {
                                    Toast.makeText(context, "未找到可用 Workflow", Toast.LENGTH_SHORT).show()
                                }
                                wfList.size == 1 -> {
                                    openWorkflowInputDialog(wfList.first())
                                }
                                else -> {
                                    showWorkflowPickerDialog = true
                                }
                            }
                        }
                    },
                    enabled = pat.isNotBlank() && targetRepo.isNotBlank() && !isLoadingWorkflowInputs && !isDispatchingWorkflow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isLoadingWorkflowInputs) "读取参数..." else "Run Workflow",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isFetchingRuns = true
                            val allTargets = repos.ifEmpty { listOf(targetRepo) }
                            engine.listAllReposWorkflowRuns(pat, allTargets, page = 1, perRepo = 8).onSuccess { runs ->
                                historyRuns = runs
                                historyPage = 1
                                hasMoreHistory = runs.isNotEmpty()
                            }
                            isFetchingRuns = false
                            pendingFocusRunId = null
                            showRunHistoryDialog = true
                        }
                    },
                    enabled = pat.isNotBlank() && targetRepo.isNotBlank() && !isFetchingRuns,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text(
                        text = if (isFetchingRuns) "加载中..." else "构建历史",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }

            val displayRuns = workflowRuns.filter { run ->
                run.status != "completed" ||
                    (observedActiveRunIds[run.id] == true && dismissedCompletedRunIds[run.id] != true)
            }
            if (displayRuns.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    displayRuns.forEach { run ->
                        androidx.compose.runtime.key(run.id) {
                            val (badgeColor, statusText) = when {
                                run.status == "queued" || run.status == "waiting" -> Color(0xFFD97706) to "排队中"
                                run.status == "in_progress" -> Color(0xFF2563EB) to "构建中"
                                run.conclusion == "success" -> Color(0xFF1B8E3E) to "构建成功"
                                run.conclusion == "failure" -> Color(0xFFDC2626) to "构建失败"
                                else -> Color.Gray to (run.conclusion.ifBlank { run.status })
                            }
                            val isRunning = run.status != "completed"
                            var nowMs by remember(run.id) { mutableLongStateOf(System.currentTimeMillis()) }
                            LaunchedEffect(run.id, isRunning) {
                                while (isRunning) {
                                    nowMs = System.currentTimeMillis()
                                    delay(1000)
                                }
                            }
                            val createdMs = remember(run.createdAt) {
                                runCatching {
                                    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                                        timeZone = TimeZone.getTimeZone("UTC")
                                    }.parse(run.createdAt)?.time ?: 0L
                                }.getOrDefault(0L)
                            }
                            val elapsedSec = if (createdMs > 0L) ((nowMs - createdMs) / 1000L).coerceAtLeast(0L) else 0L
                            val spinAngle = if (isRunning) {
                                val inf = rememberInfiniteTransition(label = "wfSpin_${run.id}")
                                inf.animateFloat(
                                    initialValue = 0f,
                                    targetValue = 360f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(durationMillis = 1000, easing = LinearEasing),
                                        repeatMode = RepeatMode.Restart
                                    ),
                                    label = "wfSpinAngle_${run.id}"
                                ).value
                            } else {
                                0f
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(badgeColor.copy(alpha = 0.12f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${run.runNumber} · ${run.name} · $statusText",
                                    color = badgeColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isRunning) {
                                    if (createdMs > 0L) {
                                        Text(
                                            text = "${elapsedSec}s",
                                            color = badgeColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(end = 6.dp)
                                        )
                                    }
                                    TextButton(
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        onClick = { pendingCancelRun = run },
                                        modifier = Modifier.height(24.dp)
                                    ) {
                                        Text("取消", color = Color(0xFFDC2626), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                } else {
                                    TextButton(
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        onClick = { dismissedCompletedRunIds[run.id] = true },
                                        modifier = Modifier.height(24.dp)
                                    ) {
                                        Text(
                                            text = "完成",
                                            color = badgeColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            engine.listWorkflowRuns(pat, targetRepo).onSuccess { workflowRuns = it }
                                        }
                                    },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "刷新状态",
                                        tint = badgeColor,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .graphicsLayer { rotationZ = spinAngle }
                                    )
                                }
                            }

                        }
                    }
                }
            }
        }
    }

    if (showTokenManagerDialog) {
        AlertDialog(
            onDismissRequest = { showTokenManagerDialog = false },
            title = { Text("管理已保存 Token", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newTokenInput,
                            onValueChange = { newTokenInput = it },
                            placeholder = { Text("输入 ghp_... Token", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val t = newTokenInput.trim()
                                if (t.isNotEmpty()) {
                                    scope.launch {
                                        engine.verifyToken(t).onSuccess { uname ->
                                            savedTokens = engine.saveTokenEntry(uname, t)
                                            pat = t
                                            connectedUser = uname
                                            newTokenInput = ""
                                            refreshGitHubMeta(t)
                                            Toast.makeText(context, "已保存 @$uname", Toast.LENGTH_SHORT).show()
                                        }.onFailure {
                                            Toast.makeText(context, "Token 无效", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        ) {
                            Text("保存")
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .isolatedVerticalBounce()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(savedTokens, key = { it.id }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable {
                                        pat = item.token
                                        connectedUser = item.username
                                        showTokenManagerDialog = false
                                        refreshGitHubMeta(item.token)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("@${item.username}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${item.token.take(10)}...", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = { savedTokens = engine.deleteTokenEntry(item.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTokenManagerDialog = false }) { Text("关闭") }
            }
        )
    }
    if (showWorkflowPickerDialog) {
        AlertDialog(
            onDismissRequest = { showWorkflowPickerDialog = false },
            title = { Text("选择 Workflow", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .isolatedVerticalBounce()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(workflows, key = { it.id }) { wf ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showWorkflowPickerDialog = false
                                    openWorkflowInputDialog(wf)
                                }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(wf.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(wf.path, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWorkflowPickerDialog = false }) { Text("取消") }
            }
        )
    }

    if (showCreateRepoDialog) {
        AlertDialog(
            onDismissRequest = { if (!isCreatingRepo) showCreateRepoDialog = false },
            title = { Text("新建 GitHub 仓库") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newRepoName,
                        onValueChange = {
                            newRepoName = it
                            createRepoError = null
                        },
                        label = { Text("仓库名称（必填）", maxLines = 1) },
                        placeholder = { Text("例如：my-new-repo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newRepoDesc,
                        onValueChange = { newRepoDesc = it },
                        label = { Text("仓库介绍（可选）", maxLines = 1) },
                        placeholder = { Text("简要描述仓库用途") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("私有仓库（Private）", fontSize = 14.sp)
                        Switch(
                            checked = newRepoPrivate,
                            onCheckedChange = { newRepoPrivate = it }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("初始化 README（创建 main 分支）", fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = newRepoAutoInit,
                            onCheckedChange = { newRepoAutoInit = it }
                        )
                    }
                    createRepoError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = newRepoName.isNotBlank() && !isCreatingRepo,
                    onClick = {
                        isCreatingRepo = true
                        createRepoError = null
                        scope.launch {
                            engine.createRepo(
                                pat = pat,
                                name = newRepoName,
                                description = newRepoDesc,
                                isPrivate = newRepoPrivate,
                                autoInit = newRepoAutoInit
                            ).onSuccess { (fullName, defaultBranch) ->
                                isCreatingRepo = false
                                showCreateRepoDialog = false
                                if (fullName !in repos) {
                                    repos = listOf(fullName) + repos
                                }
                                targetRepo = fullName
                                branch = defaultBranch
                                branches = listOf(defaultBranch)
                                diffSummary = null
                                engine.saveConfig(pat, fullName, defaultBranch, commitMessage)
                                Toast.makeText(context, "已创建并切换至仓库 $fullName", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                isCreatingRepo = false
                                createRepoError = err.message ?: "创建仓库失败"
                            }
                        }
                    }
                ) {
                    if (isCreatingRepo) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("创建", maxLines = 1)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isCreatingRepo,
                    onClick = { showCreateRepoDialog = false }
                ) {
                    Text("取消", maxLines = 1)
                }
            }
        )
    }

    if (showRepoEditorDialog) {
        RepoBrowserEditorDialog(
            engine = engine,
            pat = pat,
            repo = targetRepo,
            branch = branch,
            onDismiss = { showRepoEditorDialog = false }
        )
    }

    val cancelTarget = pendingCancelRun
    if (cancelTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingCancelRun = null },
            title = { Text("确认取消构建", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定要取消 #${cancelTarget.runNumber} · ${cancelTarget.name} 吗？",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCancelRun = null
                        scope.launch {
                            engine.cancelWorkflowRun(pat, targetRepo, cancelTarget.id)
                                .onSuccess {
                                    Toast.makeText(context, "已取消构建", Toast.LENGTH_SHORT).show()
                                    delay(1000)
                                    engine.listWorkflowRuns(pat, targetRepo).onSuccess { workflowRuns = it }
                                }
                                .onFailure {
                                    Toast.makeText(context, "取消失败", Toast.LENGTH_SHORT).show()
                                }
                        }
                    }
                ) {
                    Text("确认取消")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancelRun = null }) { Text("暂不取消") }
            }
        )
    }

    if (showRunHistoryDialog) {
        var expandedHistoryRunId by remember { mutableStateOf<Long?>(null) }
        var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
        val hasActiveHistoryRun = historyRuns.any { it.status != "completed" }
        LaunchedEffect(showRunHistoryDialog, hasActiveHistoryRun) {
            var tick = 0
            while (showRunHistoryDialog && hasActiveHistoryRun) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
                tick++
                if (tick % 8 == 0 && pat.isNotBlank() && targetRepo.isNotBlank()) {
                    val allTargets = repos.ifEmpty { listOf(targetRepo) }
                    engine.listAllReposWorkflowRuns(pat, allTargets, page = 1, perRepo = 8).onSuccess { runs ->
                        historyRuns = runs
                        historyPage = 1
                        hasMoreHistory = runs.isNotEmpty()
                    }
                }
            }
        }
        var refreshingRunId by remember { mutableStateOf<Long?>(null) }
        var cancellingRunId by remember { mutableStateOf<Long?>(null) }
        var pendingCancelHistoryRun by remember { mutableStateOf<WorkflowRunInfo?>(null) }
        var loadingLogRunId by remember { mutableStateOf<Long?>(null) }
        val historyListState = rememberLazyListState()
        var flashingRunId by remember { mutableStateOf<Long?>(null) }
        val flashAlpha = remember { Animatable(0f) }
        var pendingSaveZipRun by remember { mutableStateOf<Pair<WorkflowRunInfo, ByteArray>?>(null) }
        var fetchingArtifactsRunId by remember { mutableStateOf<Long?>(null) }
        var artifactPickerRun by remember { mutableStateOf<Pair<WorkflowRunInfo, List<WorkflowArtifactInfo>>?>(null) }
        var selectedArtifactIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
        var isEnqueuingArtifacts by remember { mutableStateOf(false) }
        var noArtifactsAlertRun by remember { mutableStateOf<WorkflowRunInfo?>(null) }
        var customLogTreeUri by remember { mutableStateOf<Uri?>(null) }
        var customLogDirLabel by remember { mutableStateOf<String?>(null) }
        val logDirPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree()
        ) { treeUri: Uri? ->
            if (treeUri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }
                val rawSeg = treeUri.lastPathSegment.orEmpty()
                val friendly = rawSeg
                    .removePrefix("primary:")
                    .replace(":", "/")
                    .ifBlank { "自定义文件夹" }
                customLogTreeUri = treeUri
                customLogDirLabel = friendly
            }
        }

        LaunchedEffect(showRunHistoryDialog, pendingFocusRunId, historyRuns) {
            val targetId = pendingFocusRunId ?: return@LaunchedEffect
            if (!showRunHistoryDialog) return@LaunchedEffect
            val targetIndex = historyRuns.indexOfFirst { it.id == targetId }
            if (targetIndex < 0) return@LaunchedEffect
            pendingFocusRunId = null
            expandedHistoryRunId = targetId
            scope.launch {
                runCatching { historyListState.animateScrollToItem(targetIndex) }
                kotlinx.coroutines.delay(180)
                flashingRunId = targetId
                flashAlpha.snapTo(0f)
                repeat(2) {
                    flashAlpha.animateTo(0.38f, animationSpec = tween(durationMillis = 280))
                    flashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 280))
                }
                if (flashingRunId == targetId) {
                    flashingRunId = null
                }
            }

        }

        Dialog(
            onDismissRequest = { showRunHistoryDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.84f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "构建历史 (${historyRuns.size})",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "点击任意记录可展开操作选项",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { showRunHistoryDialog = false }) {
                            Text("关闭", fontSize = 13.sp)
                        }
                    }

                    if (historyRuns.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isFetchingRuns) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text("正在加载构建记录...", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                Text("暂无构建记录", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        LazyColumn(
                            state = historyListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .isolatedVerticalBounce()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(historyRuns, key = { _, it -> it.id }) { _, run ->
                                val (stateLabel, stateColor) = when {
                                    run.status == "queued" || run.status == "waiting" -> "排队中" to Color(0xFFD97706)
                                    run.status != "completed" -> "构建中" to Color(0xFF2563EB)
                                    run.conclusion == "success" -> "成功" to Color(0xFF1B8E3E)
                                    run.conclusion == "failure" -> "失败" to Color(0xFFDC2626)
                                    run.conclusion.isNotBlank() -> run.conclusion to Color.Gray
                                    else -> run.status to Color.Gray
                                }
                                val isExpanded = expandedHistoryRunId == run.id
                                val isRefreshingThis = refreshingRunId == run.id
                                val isCancellingThis = cancellingRunId == run.id
                                val isFetchingThisLog = loadingLogRunId == run.id
                                val isFetchingThisArtifacts = fetchingArtifactsRunId == run.id

                                val isActiveRun = run.status != "completed"
                                val startIso = run.runStartedAt.ifBlank { run.createdAt }
                                val startMs = remember(startIso) { parseIsoUtcMs(startIso) }
                                val startLocalStr = remember(startIso) { formatIsoToLocal(startIso, withDate = true) }
                                val endLocalStr = remember(run.updatedAt, run.createdAt) {
                                    formatIsoToLocal(run.updatedAt.ifBlank { run.createdAt }, withDate = false)
                                }
                                val verMatch = Regex("^(v?\\d+\\.\\d+\\.\\d+)\\s*·\\s*(.+)$").find(run.name.trim())
                                val cleanRunName = verMatch?.groupValues?.getOrNull(2)?.trim()?.ifBlank { run.name } ?: run.name
                                val verPref = context.getSharedPreferences("pushgit_prefs", android.content.Context.MODE_PRIVATE)
                                val savedMapKey = "run_ver_${run.id}"
                                var rawVer = verMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
                                if (rawVer.isBlank()) {
                                    rawVer = verPref.getString(savedMapKey, null).orEmpty()
                                    if (rawVer.isBlank() && startMs != null) {
                                        val lastVer = verPref.getString("last_dispatched_version", null).orEmpty()
                                        val lastAt = verPref.getLong("last_dispatched_at", 0L)
                                        if (lastVer.isNotBlank() && kotlin.math.abs(startMs - lastAt) <= 120_000L) {
                                            rawVer = lastVer
                                            verPref.edit().putString(savedMapKey, lastVer).apply()
                                        }
                                    }
                                }
                                val verPart = if (rawVer.isNotBlank()) {
                                    val cleanV = if (rawVer.startsWith("v", ignoreCase = true)) rawVer else "v$rawVer"
                                    " · $cleanV"
                                } else ""
                                val runRepo = run.repoFullName.ifBlank { targetRepo }
                                val metaSubtitle = if (runRepo.isNotBlank()) "$runRepo · ${run.branch}$verPart" else "${run.branch}$verPart"
                                val fixedTimeLine = if (isActiveRun) {
                                    val elapsedSec = if (startMs != null) ((nowMs - startMs) / 1000L).coerceAtLeast(0L) else 0L
                                    "开始: $startLocalStr · 已运行 ${elapsedSec}秒"
                                } else {
                                    "开始: $startLocalStr · 结束: $endLocalStr"
                                }

                                val highlightAlpha = if (flashingRunId == run.id) flashAlpha.value else 0f
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(stateColor.copy(alpha = (0.08f + highlightAlpha).coerceAtMost(0.45f)))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedHistoryRunId = if (isExpanded) null else run.id
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "#${run.runNumber} · $cleanRunName",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                modifier = Modifier.basicMarquee(
                                                    iterations = Int.MAX_VALUE,
                                                    initialDelayMillis = 1500,
                                                    repeatDelayMillis = 1500
                                                )
                                            )
                                            Text(
                                                text = metaSubtitle,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.basicMarquee(
                                                    iterations = Int.MAX_VALUE,
                                                    initialDelayMillis = 1500,
                                                    repeatDelayMillis = 1500
                                                )
                                            )
                                            Text(
                                                text = fixedTimeLine,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = stateColor.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = stateLabel,
                                                color = stateColor,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                modifier = Modifier.padding(
                                                    horizontal = 7.dp,
                                                    vertical = 3.dp
                                                )
                                            )
                                        }
                                    }
                                    if (isActiveRun) {
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(2.5.dp),
                                            color = stateColor,
                                            trackColor = stateColor.copy(alpha = 0.16f)
                                        )
                                    }

                                    if (isExpanded) {
                                        Surface(
                                            shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                                            color = stateColor.copy(alpha = 0.04f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 2.dp, bottom = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (isRefreshingThis || isCancellingThis || isFetchingThisLog || isFetchingThisArtifacts) {
                                                    LinearProgressIndicator(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(2.dp),
                                                        color = stateColor,
                                                        trackColor = stateColor.copy(alpha = 0.16f)
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (isActiveRun) {
                                                        Text(
                                                            text = "取消",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = if (isCancellingThis) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                                            maxLines = 1,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .clickable(enabled = !isCancellingThis) {
                                                                    if (pat.isNotBlank()) {
                                                                        pendingCancelHistoryRun = run
                                                                    }
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                        Text(
                                                            text = "刷新",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = if (isRefreshingThis) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .clickable(enabled = !isRefreshingThis) {
                                                                    if (pat.isNotBlank()) {
                                                                        refreshingRunId = run.id
                                                                        scope.launch {
                                                                            engine.getWorkflowRun(pat, runRepo, run.id)
                                                                                .onSuccess { updated ->
                                                                                    historyRuns = historyRuns.map { if (it.id == updated.id) updated else it }
                                                                                }
                                                                                .onFailure { err ->
                                                                                    Toast.makeText(context, "刷新状态失败: ${err.message}", Toast.LENGTH_SHORT).show()
                                                                                }
                                                                            if (refreshingRunId == run.id) refreshingRunId = null
                                                                        }
                                                                    }
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    } else {
                                                        Text(
                                                            text = "下载成果",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = if (isFetchingThisArtifacts) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .clickable(enabled = !isFetchingThisArtifacts) {
                                                                    if (pat.isNotBlank()) {
                                                                        fetchingArtifactsRunId = run.id
                                                                        scope.launch {
                                                                            engine.listRunArtifacts(pat, runRepo, run.id)
                                                                                .onSuccess { list ->
                                                                                    if (list.isEmpty()) {
                                                                                        noArtifactsAlertRun = run
                                                                                    } else {
                                                                                        selectedArtifactIds = list.map { it.id }.toSet()
                                                                                        artifactPickerRun = run to list
                                                                                    }
                                                                                }
                                                                                .onFailure { err ->
                                                                                    Toast.makeText(context, "获取构建产物失败: ${err.message}", Toast.LENGTH_SHORT).show()
                                                                                }
                                                                            if (fetchingArtifactsRunId == run.id) fetchingArtifactsRunId = null
                                                                        }
                                                                    }
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "再次构建",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .clickable {
                                                                showRunHistoryDialog = false
                                                                val matchedWf = workflows.firstOrNull { it.name == run.name } ?: workflows.firstOrNull()
                                                                if (matchedWf != null) {
                                                                    openWorkflowInputDialog(matchedWf)
                                                                } else if (pat.isNotBlank()) {
                                                                    scope.launch {
                                                                        val wfList = engine.listWorkflows(pat, runRepo).getOrDefault(emptyList())
                                                                        if (wfList.isNotEmpty()) {
                                                                            workflows = wfList
                                                                            val targetWf = wfList.firstOrNull { it.name == run.name } ?: wfList.first()
                                                                            openWorkflowInputDialog(targetWf)
                                                                        } else {
                                                                            Toast.makeText(context, "未找到可用 Workflow", Toast.LENGTH_SHORT).show()
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "获取日志",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = if (isFetchingThisLog) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .clickable(enabled = !isFetchingThisLog) {
                                                                if (pat.isNotBlank()) {
                                                                    loadingLogRunId = run.id
                                                                    scope.launch {
                                                                        engine.downloadRunLogsZip(pat, runRepo, run.id)
                                                                            .onSuccess { zipBytes ->
                                                                                pendingSaveZipRun = run to zipBytes
                                                                            }
                                                                            .onFailure { err ->
                                                                                Toast.makeText(context, err.message ?: "获取日志失败", Toast.LENGTH_SHORT).show()
                                                                            }
                                                                        if (loadingLogRunId == run.id) loadingLogRunId = null
                                                                    }
                                                                }
                                                            }
                                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "load_more_history") {
                                if (hasMoreHistory) {
                                    FilledTonalButton(
                                        onClick = {
                                            if (!isLoadingMoreHistory) {
                                                isLoadingMoreHistory = true
                                                val nextPage = historyPage + 1
                                                scope.launch {
                                                    val allTargets = repos.ifEmpty { listOf(targetRepo) }
                                                    engine.listAllReposWorkflowRuns(pat, allTargets, page = nextPage, perRepo = 8)
                                                        .onSuccess { more ->
                                                            if (more.isEmpty()) {
                                                                hasMoreHistory = false
                                                            } else {
                                                                historyRuns = (historyRuns + more).distinctBy { it.id }
                                                                historyPage = nextPage
                                                                hasMoreHistory = more.isNotEmpty()
                                                            }
                                                        }
                                                        .onFailure {
                                                            Toast.makeText(context, "加载失败", Toast.LENGTH_SHORT).show()
                                                        }
                                                    isLoadingMoreHistory = false
                                                }
                                            }
                                        },
                                        enabled = !isLoadingMoreHistory,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (isLoadingMoreHistory) "加载中..." else "点击加载更多 (+15条)",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "已加载全部记录",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        noArtifactsAlertRun?.let {
            AlertDialog(
                onDismissRequest = { noArtifactsAlertRun = null },
                title = { Text("提示") },
                text = { Text("本次构建没有成功生成任何文件。") },
                confirmButton = {
                    TextButton(onClick = { noArtifactsAlertRun = null }) { Text("确定") }
                }
            )
        }

        val historyCancelTarget = pendingCancelHistoryRun
        if (historyCancelTarget != null) {
            AlertDialog(
                onDismissRequest = { pendingCancelHistoryRun = null },
                title = { Text("确认取消构建", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "确定要取消 #${historyCancelTarget.runNumber} · ${historyCancelTarget.name} 吗？",
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val run = historyCancelTarget
                            pendingCancelHistoryRun = null
                            cancellingRunId = run.id
                            scope.launch {
                                val cancelRepo = run.repoFullName.ifBlank { targetRepo }
                                engine.cancelWorkflowRun(pat, cancelRepo, run.id)
                                    .onSuccess {
                                        Toast.makeText(context, "已请求取消工作流", Toast.LENGTH_SHORT).show()
                                        engine.getWorkflowRun(pat, cancelRepo, run.id).onSuccess { updated ->
                                            historyRuns = historyRuns.map { if (it.id == updated.id) updated else it }
                                        }
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(context, "取消失败: ${err.message}", Toast.LENGTH_SHORT).show()
                                    }
                                if (cancellingRunId == run.id) cancellingRunId = null
                            }
                        }
                    ) {
                        Text("确认取消", maxLines = 1)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingCancelHistoryRun = null }) {
                        Text("暂不取消", maxLines = 1)
                    }
                }
            )
        }

        artifactPickerRun?.let { (run, artifacts) ->
            AlertDialog(
                onDismissRequest = { if (!isEnqueuingArtifacts) artifactPickerRun = null },
                title = { Text("下载成果 (#${run.runNumber})") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "请选择要下载的构建文件（将分别添加到下载管理）：",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        artifacts.forEach { art ->
                            val checked = art.id in selectedArtifactIds
                            val sizeMb = String.format(java.util.Locale.US, "%.2f MB", art.sizeBytes / (1024.0 * 1024.0))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isEnqueuingArtifacts) {
                                        selectedArtifactIds = if (checked) {
                                            selectedArtifactIds - art.id
                                        } else {
                                            selectedArtifactIds + art.id
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { on ->
                                            if (!isEnqueuingArtifacts) {
                                                selectedArtifactIds = if (on) selectedArtifactIds + art.id else selectedArtifactIds - art.id
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(art.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(sizeMb, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        if (isEnqueuingArtifacts) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.5.dp))
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = selectedArtifactIds.isNotEmpty() && !isEnqueuingArtifacts,
                        onClick = {
                            val chosen = artifacts.filter { it.id in selectedArtifactIds }
                            isEnqueuingArtifacts = true
                            scope.launch {
                                val appCtx = context.applicationContext
                                val dlEngine = UniversalDownloaderEngine.getInstance(
                                    appCtx,
                                    ProxyManager(appCtx, GfwRuleManager(appCtx))
                                )
                                var startedCount = 0
                                for (art in chosen) {
                                    val directUrl = engine.resolveArtifactDownloadUrl(pat, art.archiveDownloadUrl).getOrNull()
                                    if (!directUrl.isNullOrBlank()) {
                                        dlEngine.startOrEnqueueLink(
                                            rawInput = directUrl,
                                            threads = 8,
                                            customFileName = "${art.name}.zip"
                                        )
                                        startedCount++
                                    }
                                }
                                isEnqueuingArtifacts = false
                                artifactPickerRun = null
                                if (startedCount > 0) {
                                    showRunHistoryDialog = false
                                    onOpenDownloader()
                                } else {
                                    Toast.makeText(context, "获取下载链接失败", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) {
                        Text("立即下载")
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isEnqueuingArtifacts,
                        onClick = { artifactPickerRun = null }
                    ) {
                        Text("取消")
                    }
                }
            )
        }

        pendingSaveZipRun?.let { (run, zipBytes) ->
            val fileName = "logs_${run.id}.zip"
            val defaultSaveDir = OutputStorageHelper.getDisplayPath(context, OutputStorageHelper.SUB_FILES)
            val activeSaveDir = customLogDirLabel ?: defaultSaveDir
            val displayFullPath = "$activeSaveDir/$fileName"
            AlertDialog(
                onDismissRequest = {
                    pendingSaveZipRun = null
                    customLogTreeUri = null
                    customLogDirLabel = null
                },
                title = { Text("保存完整日志") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("已获取完整日志压缩包（${zipBytes.size / 1024} KB），是否保存到本地？")
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { logDirPicker.launch(null) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = "选择保存路径",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "保存路径（点击可更改）：",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = displayFullPath,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val selectedUri = customLogTreeUri
                            val savedOk = if (selectedUri != null) {
                                runCatching {
                                    val dirDoc = DocumentFile.fromTreeUri(context, selectedUri) ?: return@runCatching false
                                    dirDoc.findFile(fileName)?.delete()
                                    val outDoc = dirDoc.createFile("application/zip", fileName) ?: return@runCatching false
                                    context.contentResolver.openOutputStream(outDoc.uri)?.use { out ->
                                        out.write(zipBytes)
                                    } ?: return@runCatching false
                                    true
                                }.getOrDefault(false)
                            } else {
                                OutputStorageHelper.saveStream(
                                    context = context,
                                    subFolder = OutputStorageHelper.SUB_FILES,
                                    fileName = fileName,
                                    mimeType = "application/zip",
                                    inputStream = ByteArrayInputStream(zipBytes)
                                ) != null
                            }
                            Toast.makeText(
                                context,
                                if (savedOk) "已保存到 $displayFullPath" else "保存失败",
                                Toast.LENGTH_SHORT
                            ).show()
                            pendingSaveZipRun = null
                            customLogTreeUri = null
                            customLogDirLabel = null
                        }
                    ) {
                        Text("确认保存")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            pendingSaveZipRun = null
                            customLogTreeUri = null
                            customLogDirLabel = null
                        }
                    ) {
                        Text("取消")
                    }
                }
            )
        }
    }

    if (showRunWorkflowDialog) {
        val wf = selectedWorkflow
        Dialog(
            onDismissRequest = { showRunWorkflowDialog = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = wf?.name ?: "Run Workflow",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                    Text(
                        text = "分支: $branch",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (workflowInputs.isEmpty()) {
                        Text("该工作流无需额外参数，可直接运行。", fontSize = 13.sp)
                    } else {
                        val hasPlatformToggles = workflowInputs.any {
                            val k = it.key.lowercase()
                            k == "build_android" || k == "build_ios" || k.contains("android") || k.contains("ios")
                        }
                        if (hasPlatformToggles) {
                            val relStatus = latestReleaseStatus
                            if (relStatus != null && relStatus.isPartial) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (relStatus.hasApk) {
                                            "上一版 ${relStatus.tagName} 已有 APK，缺 IPA，默认仅补充构建 iOS"
                                        } else {
                                            "上一版 ${relStatus.tagName} 已有 IPA，缺 APK，默认仅补充构建 Android"
                                        },
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("构建 Android (APK)", fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                            if (relStatus?.isPartial == true && relStatus.hasApk && !buildAndroidEnabled) {
                                                Text("已有安装包，默认跳过（开启可重构建）", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                            }
                                        }
                                        Switch(
                                            checked = buildAndroidEnabled,
                                            onCheckedChange = { checked ->
                                                buildAndroidEnabled = checked
                                                workflowInputValues["build_android"] = if (checked) "true" else "false"
                                            }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("构建 iOS (IPA)", fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                            if (relStatus?.isPartial == true && relStatus.hasIpa && !buildIosEnabled) {
                                                Text("已有安装包，默认跳过（开启可重构建）", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                            }
                                        }
                                        Switch(
                                            checked = buildIosEnabled,
                                            onCheckedChange = { checked ->
                                                buildIosEnabled = checked
                                                workflowInputValues["build_ios"] = if (checked) "true" else "false"
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        val sortedDisplayInputs = workflowInputs.sortedBy { f ->
                            val k = f.key.lowercase()
                            when {
                                k.contains("runner") -> 0
                                !k.contains("changelog") -> 1
                                else -> 2
                            }
                        }
                        sortedDisplayInputs.forEach { field ->
                            val fk = field.key.lowercase()
                            if (fk == "build_android" || fk == "build_ios") return@forEach
                            val isFieldVisible = when {
                                fk.contains("android") -> buildAndroidEnabled
                                fk.contains("ios") -> buildIosEnabled
                                else -> true
                            }
                            AnimatedVisibility(visible = isFieldVisible) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                            if (field.options.isNotEmpty()) {
                                var expanded by remember(field.key) { mutableStateOf(false) }
                                val currentVal = workflowInputValues[field.key] ?: field.defaultValue.ifBlank { field.options.first() }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (field.required) "${field.key} *" else field.key,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { expanded = true }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = currentVal,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.ArrowDropDown,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = expanded,
                                            onDismissRequest = { expanded = false }
                                        ) {
                                            field.options.forEach { opt ->
                                                DropdownMenuItem(
                                                    text = { Text(opt, fontSize = 14.sp) },
                                                    onClick = {
                                                        workflowInputValues[field.key] = opt
                                                        expanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    if (field.description.isNotBlank()) {
                                        Text(
                                            text = field.description,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = workflowInputValues[field.key] ?: "",
                                    onValueChange = { workflowInputValues[field.key] = it },
                                    label = {
                                        Text(
                                            text = if (field.required) "${field.key} *" else field.key,
                                            fontSize = 12.sp
                                        )
                                    },
                                    supportingText = if (field.description.isNotBlank()) {
                                        { Text(field.description, fontSize = 11.sp) }
                                    } else null,
                                    singleLine = !field.key.contains("changelog", ignoreCase = true),
                                    minLines = if (field.key.contains("changelog", ignoreCase = true)) 2 else 1,
                                    maxLines = if (field.key.contains("changelog", ignoreCase = true)) 4 else 1,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            }
                            }
                        }
                    }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showRunWorkflowDialog = false }) { Text("取消") }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                    enabled = !isDispatchingWorkflow && wf != null && (buildAndroidEnabled || buildIosEnabled),
                    onClick = {
                        val targetWf = wf ?: return@Button
                        scope.launch {
                            isDispatchingWorkflow = true
                            val inputsMap = workflowInputValues.toMutableMap().apply {
                                if (workflowInputs.any { it.key.equals("build_android", true) }) {
                                    put("build_android", if (buildAndroidEnabled) "true" else "false")
                                }
                                if (workflowInputs.any { it.key.equals("build_ios", true) }) {
                                    put("build_ios", if (buildIosEnabled) "true" else "false")
                                }
                                if (!buildAndroidEnabled) {
                                    keys.filter { it.lowercase().contains("android") && it.lowercase().contains("changelog") }
                                        .forEach { put(it, "") }
                                }
                                if (!buildIosEnabled) {
                                    keys.filter { it.lowercase().contains("ios") && it.lowercase().contains("changelog") }
                                        .forEach { put(it, "") }
                                }
                            }
                            val dispatchedVer = inputsMap.entries.firstOrNull { it.key.lowercase().contains("version") }?.value?.trim().orEmpty()
                                    if (dispatchedVer.isNotBlank()) {
                                        context.getSharedPreferences("pushgit_prefs", android.content.Context.MODE_PRIVATE)
                                            .edit()
                                            .putString("last_dispatched_version", dispatchedVer)
                                            .putLong("last_dispatched_at", System.currentTimeMillis())
                                            .apply()
                                    }
                                    engine.dispatchWorkflow(pat, targetRepo, targetWf.id, branch, inputsMap)
                                .onSuccess {
                                    showRunWorkflowDialog = false
                                    hasPendingBuildAfterPush = false
                                    Toast.makeText(context, "已触发 Run workflow", Toast.LENGTH_SHORT).show()
                                    BuildMonitorManager.startMonitoringAfterDispatch(context, pat, targetRepo)
                                    if (android.os.Build.VERSION.SDK_INT >= 36 &&
                                        com.jaben.tools.data.NotificationPreferences.isFluidCloudEnabled(context) &&
                                        !com.jaben.tools.data.NotificationPreferences.canPostPromotedNotifications(context)
                                    ) {
                                        Toast.makeText(
                                            context,
                                            "未开启「实时更新/流体云」系统权限，请到设置 -> 通知与后台监听中开启",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                    delay(1500)
                                    engine.listWorkflowRuns(pat, targetRepo).onSuccess { workflowRuns = it }
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, "触发失败: ${err.message}", Toast.LENGTH_SHORT).show()
                                }
                            isDispatchingWorkflow = false
                        }
                    }
                            ) {
                                Text(if (isDispatchingWorkflow) "触发中..." else "Run workflow")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiffRowItem(
    label: String,
    badgeColor: Color,
    path: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (checked) MaterialTheme.colorScheme.primary else Color.Transparent)
                .border(
                    width = 1.4.dp,
                    color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(4.dp)
                )
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        Surface(shape = RoundedCornerShape(6.dp), color = badgeColor.copy(alpha = 0.16f)) {
            Text(
                text = label,
                color = badgeColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
        Text(
            text = path,
            fontSize = 11.sp,
            lineHeight = 13.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PickerModeButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selected) {
        Button(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            modifier = modifier
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(label, fontSize = 13.sp, maxLines = 1)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            modifier = modifier
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(label, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RepoBrowserEditorDialog(
    engine: PushGitEngine,
    pat: String,
    repo: String,
    branch: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentPath by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<RepoContentItem>>(emptyList()) }
    var itemDates by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val clipboard = LocalClipboardManager.current
    var menuTargetPath by remember { mutableStateOf<String?>(null) }
    var editingPath by remember { mutableStateOf<String?>(null) }
    var editingSha by remember { mutableStateOf<String?>(null) }
    var editingText by remember { mutableStateOf("") }
    var commitMsg by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<com.jaben.tools.tools.git.RepoContentItem?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var isRenaming by remember { mutableStateOf(false) }

    fun loadDirectory(path: String) {
        scope.launch {
            isLoading = true
            errorMsg = null
            engine.listRepoContents(pat, repo, branch, path)
                .onSuccess {
                    currentPath = path
                    items = it
                    itemDates = emptyMap()
                    scope.launch {
                        itemDates = engine.fetchDirectoryLastModifiedMap(pat, repo, branch, it.map { entry -> entry.path })
                    }
                }
                .onFailure { err ->
                    errorMsg = err.message ?: "拉取目录失败"
                }
            isLoading = false
        }
    }

    var isUploadingFiles by remember { mutableStateOf(false) }
    var isDownloadingDir by remember { mutableStateOf(false) }
    val uploadRepoFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        isUploadingFiles = true
        scope.launch {
            var uploadedCount = 0
            var lastError: String? = null
            for (uri in uris) {
                val filePair = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        var displayName = ""
                        context.contentResolver.query(
                            uri,
                            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                                if (idx >= 0) displayName = cursor.getString(idx).orEmpty()
                            }
                        }
                        if (displayName.isBlank()) {
                            displayName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null }
                                ?: "upload_${System.currentTimeMillis()}"
                        }
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IllegalStateException("无法读取文件 $displayName")
                        displayName to bytes
                    }.getOrElse { err ->
                        lastError = err.message
                        null
                    }
                } ?: continue
                val (fileName, bytes) = filePair
                val targetPath = if (currentPath.isBlank()) fileName else "$currentPath/$fileName"
                val knownSha = items.firstOrNull { it.path == targetPath }?.sha
                engine.uploadRepoFileBytes(
                    pat = pat,
                    ownerRepoInput = repo,
                    branch = branch,
                    path = targetPath,
                    bytes = bytes,
                    knownSha = knownSha,
                    message = "Upload $fileName via PushGit"
                ).onSuccess {
                    uploadedCount++
                }.onFailure { err ->
                    lastError = err.message ?: "上传失败"
                }
            }
            isUploadingFiles = false
            if (uploadedCount > 0) {
                Toast.makeText(context, "已上传 $uploadedCount 个文件到当前目录", Toast.LENGTH_SHORT).show()
                loadDirectory(currentPath)
            } else if (!lastError.isNullOrBlank()) {
                Toast.makeText(context, "上传失败: $lastError", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var isChunkedMode by remember { mutableStateOf(false) }
    var editorChunks by remember { mutableStateOf<List<String>>(emptyList()) }
    var currentChunkIdx by remember { mutableStateOf(0) }
    var chunkSearchQuery by remember { mutableStateOf("") }
    var chunkJumpInput by remember { mutableStateOf("") }

    fun splitIntoLineChunks(text: String, targetSize: Int = 20_000): List<String> {
        if (text.length <= targetSize) return listOf(text)
        val out = ArrayList<String>((text.length / targetSize) + 2)
        var start = 0
        val n = text.length
        while (start < n) {
            var end = (start + targetSize).coerceAtMost(n)
            if (end < n) {
                val nl = text.indexOf('\n', end)
                end = if (nl != -1 && nl - start <= targetSize * 2) nl + 1 else end
            }
            out.add(text.substring(start, end))
            start = end
        }
        return out
    }

    fun switchChunk(targetIdx: Int) {
        if (!isChunkedMode || editorChunks.isEmpty()) return
        val clamped = targetIdx.coerceIn(0, editorChunks.lastIndex)
        val updated = editorChunks.toMutableList()
        if (currentChunkIdx in updated.indices) {
            updated[currentChunkIdx] = editingText
        }
        editorChunks = updated
        currentChunkIdx = clamped
        editingText = updated[clamped]
    }

    fun openFile(path: String) {
        scope.launch {
            isLoading = true
            errorMsg = null
            engine.fetchRepoFileText(pat, repo, branch, path)
                .onSuccess { (sha, text) ->
                    editingPath = path
                    editingSha = sha
                    chunkSearchQuery = ""
                    chunkJumpInput = ""
                    if (text.length > 40_000) {
                        val chunks = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            splitIntoLineChunks(text, 20_000)
                        }
                        isChunkedMode = true
                        editorChunks = chunks
                        currentChunkIdx = 0
                        editingText = chunks.firstOrNull().orEmpty()
                    } else {
                        isChunkedMode = false
                        editorChunks = emptyList()
                        currentChunkIdx = 0
                        editingText = text
                    }
                    val name = path.substringAfterLast('/')
                    commitMsg = "Update $name via PushGit"
                }
                .onFailure { err ->
                    Toast.makeText(context, err.message ?: "读取失败", Toast.LENGTH_SHORT).show()
                }
            isLoading = false
        }
    }

    LaunchedEffect(repo, branch) {
        loadDirectory("")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = repo,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "分支: $branch",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (editingPath == null) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isLoading && !isDownloadingDir && items.isNotEmpty()) {
                                        isDownloadingDir = true
                                        scope.launch {
                                            engine.downloadRepoDirectoryZip(pat, repo, branch, currentPath)
                                                .onSuccess { (zipName, zipBytes) ->
                                                    val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                        OutputStorageHelper.saveStream(
                                                            context = context,
                                                            subFolder = OutputStorageHelper.SUB_FILES,
                                                            fileName = zipName,
                                                            mimeType = "application/zip",
                                                            inputStream = ByteArrayInputStream(zipBytes)
                                                        )
                                                    }
                                                    if (saved != null) {
                                                        val disp = OutputStorageHelper.getDisplayPath(context, OutputStorageHelper.SUB_FILES)
                                                        Toast.makeText(context, "已打包保存至 $disp/$zipName", Toast.LENGTH_LONG).show()
                                                    } else {
                                                        Toast.makeText(context, "保存压缩包失败", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                                .onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "打包下载失败", Toast.LENGTH_LONG).show()
                                                }
                                            isDownloadingDir = false
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isDownloadingDir) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Download,
                                        contentDescription = "打包下载当前目录",
                                        tint = if (!isLoading && items.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isLoading && !isUploadingFiles) {
                                        uploadRepoFileLauncher.launch(arrayOf("*/*"))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isUploadingFiles) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Upload,
                                        contentDescription = "上传文件",
                                        tint = if (!isLoading) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        newFileName = ""
                                        showNewFileDialog = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = "新建文件",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isLoading) {
                                        loadDirectory(currentPath)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "刷新",
                                    tint = if (!isLoading) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onDismiss)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "关闭",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (editingPath == null) {
                    // Breadcrumb / Back bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (currentPath.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val parent = currentPath.substringBeforeLast('/', "")
                                    loadDirectory(parent)
                                },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "返回上级",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = if (currentPath.isEmpty()) "/ (根目录)" else "/$currentPath",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (isLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg.orEmpty(),
                            color = Color(0xFFDC2626),
                            fontSize = 12.sp
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .isolatedVerticalBounce()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(items, key = { it.path }) { item ->
                            val isDir = item.type == "dir"
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                        .combinedClickable(
                                            onClick = {
                                                if (isDir) loadDirectory(item.path) else openFile(item.path)
                                            },
                                            onLongClick = {
                                                menuTargetPath = item.path
                                            }
                                        )
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDir) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = if (isDir) Color(0xFFD97706) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = item.name,
                                        fontSize = 13.sp,
                                        fontWeight = if (isDir) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val updatedLabel = itemDates[item.path]
                                    if (!updatedLabel.isNullOrBlank()) {
                                        Text(
                                            text = updatedLabel,
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                        )
                                    }
                                    if (!isDir) {
                                        val sizeLabel = if (item.size < 1024) "${item.size} B"
                                        else String.format("%.1f KB", item.size / 1024.0)
                                        Text(
                                            text = sizeLabel,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = menuTargetPath == item.path,
                                    onDismissRequest = { menuTargetPath = null }
                                ) {
                                    if (!isDir) {
                                        DropdownMenuItem(
                                            text = { Text("复制直链", maxLines = 1) },
                                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            onClick = {
                                                val rawUrl = engine.buildRawFileUrl(repo, branch, item.path)
                                                clipboard.setText(AnnotatedString(rawUrl))
                                                menuTargetPath = null
                                                Toast.makeText(context, "已复制直链", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("重命名", maxLines = 1) },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            menuTargetPath = null
                                            renameInput = item.name
                                            renameTarget = item
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // File Editor View
                    val curFile = editingPath.orEmpty()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = { editingPath = null },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回目录", modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = curFile,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                val rawUrl = engine.buildRawFileUrl(repo, branch, curFile)
                                clipboard.setText(AnnotatedString(rawUrl))
                                Toast.makeText(context, "已复制直链", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("复制直链", fontSize = 12.sp, maxLines = 1)
                        }
                    }

                    if (isChunkedMode && editorChunks.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "大文件分段 ${currentChunkIdx + 1}/${editorChunks.size}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { switchChunk(currentChunkIdx - 1) },
                                    enabled = currentChunkIdx > 0,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("上一页", fontSize = 11.sp, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { switchChunk(currentChunkIdx + 1) },
                                    enabled = currentChunkIdx < editorChunks.lastIndex,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("下一页", fontSize = 11.sp, maxLines = 1)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.weight(1f).height(34.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.CenterStart,
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 9.dp)
                                    ) {
                                        if (chunkSearchQuery.isEmpty()) {
                                            Text(
                                                text = "搜内容",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        androidx.compose.foundation.text.BasicTextField(
                                            value = chunkSearchQuery,
                                            onValueChange = { chunkSearchQuery = it },
                                            singleLine = true,
                                            textStyle = androidx.compose.ui.text.TextStyle(
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        val q = chunkSearchQuery.trim()
                                        if (q.isEmpty()) return@TextButton
                                        val updated = editorChunks.toMutableList()
                                        if (currentChunkIdx in updated.indices) updated[currentChunkIdx] = editingText
                                        editorChunks = updated
                                        scope.launch {
                                            val hitIdx = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                val total = updated.size
                                                (1..total).firstNotNullOfOrNull { offset ->
                                                    val idx = (currentChunkIdx + offset) % total
                                                    if (updated[idx].contains(q, ignoreCase = true)) idx else null
                                                }
                                            }
                                            if (hitIdx != null) {
                                                switchChunk(hitIdx)
                                            } else {
                                                Toast.makeText(context, "未找到匹配内容", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("查找", fontSize = 11.5.sp, maxLines = 1)
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.width(54.dp).height(34.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp)
                                    ) {
                                        if (chunkJumpInput.isEmpty()) {
                                            Text(
                                                text = "段号",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        androidx.compose.foundation.text.BasicTextField(
                                            value = chunkJumpInput,
                                            onValueChange = { s -> chunkJumpInput = s.filter { it.isDigit() } },
                                            singleLine = true,
                                            textStyle = androidx.compose.ui.text.TextStyle(
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                            ),
                                            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        val p = chunkJumpInput.toIntOrNull()
                                        if (p != null && p >= 1) {
                                            switchChunk(p - 1)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("跳转", fontSize = 11.5.sp, maxLines = 1)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = editingText,
                        onValueChange = { editingText = it },
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    OutlinedTextField(
                        value = commitMsg,
                        onValueChange = { commitMsg = it },
                        label = { Text("Commit Message", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!editingSha.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                enabled = !isSaving,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("删除", color = Color(0xFFDC2626), fontSize = 13.sp)
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { editingPath = null },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("返回", fontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    isSaving = true
                                    val finalContent = if (isChunkedMode && editorChunks.isNotEmpty()) {
                                        val updated = editorChunks.toMutableList()
                                        if (currentChunkIdx in updated.indices) updated[currentChunkIdx] = editingText
                                        editorChunks = updated
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                            updated.joinToString("")
                                        }
                                    } else {
                                        editingText
                                    }
                                    engine.updateRepoFile(
                                        pat = pat,
                                        ownerRepoInput = repo,
                                        branch = branch,
                                        path = curFile,
                                        sha = editingSha,
                                        content = finalContent,
                                        message = commitMsg
                                    ).onSuccess {
                                        Toast.makeText(context, "已提交修改", Toast.LENGTH_SHORT).show()
                                        editingPath = null
                                        loadDirectory(currentPath)
                                    }.onFailure { err ->
                                        Toast.makeText(context, "提交失败: ${err.message}", Toast.LENGTH_SHORT).show()
                                    }
                                    isSaving = false
                                }
                            },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (isSaving) "提交中..." else "保存提交", fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("新建文件", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    label = { Text("文件名 (可含子路径)", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newFileName.trim().isNotEmpty(),
                    onClick = {
                        val cleanName = newFileName.trim().trimStart('/')
                        val fullPath = if (currentPath.isEmpty()) cleanName else "$currentPath/$cleanName"
                        showNewFileDialog = false
                        editingPath = fullPath
                        editingSha = null
                        editingText = ""
                        commitMsg = "Create $cleanName via PushGit"
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("取消") }
            }
        )
    }

    if (showDeleteConfirm && editingPath != null && !editingSha.isNullOrBlank()) {
        val targetPath = editingPath.orEmpty()
        val targetSha = editingSha.orEmpty()
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除文件", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("确定要从分支 $branch 中删除 $targetPath 吗？", fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            isSaving = true
                            engine.deleteRepoFile(
                                pat = pat,
                                ownerRepoInput = repo,
                                branch = branch,
                                path = targetPath,
                                sha = targetSha,
                                message = "Delete ${targetPath.substringAfterLast('/')} via PushGit"
                            ).onSuccess {
                                Toast.makeText(context, "已删除", Toast.LENGTH_SHORT).show()
                                editingPath = null
                                loadDirectory(currentPath)
                            }.onFailure { err ->
                                Toast.makeText(context, "删除失败: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                            isSaving = false
                        }
                    }
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            }
        )
    }

    renameTarget?.let { target ->
        val isDirTarget = target.type == "dir"
        AlertDialog(
            onDismissRequest = { if (!isRenaming) renameTarget = null },
            title = { Text(if (isDirTarget) "重命名文件夹" else "重命名文件", maxLines = 1) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("新名称", maxLines = 1) },
                    singleLine = true,
                    enabled = !isRenaming,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = !isRenaming && renameInput.trim().isNotEmpty() &&
                        !renameInput.contains("/") &&
                        renameInput.trim() != target.name &&
                        renameInput.trim() != "." &&
                        renameInput.trim() != "..",
                    onClick = {
                        val newName = renameInput.trim()
                        val parentPrefix = if (currentPath.isBlank()) "" else "${currentPath.trim('/')}/"
                        val newFullPath = "$parentPrefix$newName"
                        isRenaming = true
                        scope.launch {
                            engine.renameRepoEntry(
                                pat = pat,
                                ownerRepoInput = repo,
                                branch = branch,
                                oldPath = target.path,
                                newPath = newFullPath,
                                isDir = isDirTarget
                            ).onSuccess {
                                renameTarget = null
                                Toast.makeText(context, "重命名成功", Toast.LENGTH_SHORT).show()
                                loadDirectory(currentPath)
                            }.onFailure { err ->
                                Toast.makeText(context, "重命名失败: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                            isRenaming = false
                        }
                    }
                ) {
                    Text(if (isRenaming) "重命名中..." else "确认重命名", maxLines = 1)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isRenaming,
                    onClick = { renameTarget = null }
                ) {
                    Text("取消", maxLines = 1)
                }
            }
        )
    }
}





private fun parseIsoUtcMs(iso: String): Long? {
    if (iso.isBlank()) return null
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(iso)?.time
    }.getOrNull()
}

private fun formatIsoToLocal(iso: String, withDate: Boolean): String {
    if (iso.isBlank()) return "--"
    return runCatching {
        val ms = parseIsoUtcMs(iso)
        if (ms != null) {
            val pattern = if (withDate) "yyyy-MM-dd HH:mm:ss" else "HH:mm:ss"
            SimpleDateFormat(pattern, Locale.getDefault()).apply {
                timeZone = TimeZone.getDefault()
            }.format(Date(ms))
        } else {
            iso.replace("T", " ").removeSuffix("Z")
        }
    }.getOrElse {
        iso.replace("T", " ").removeSuffix("Z")
    }
}
