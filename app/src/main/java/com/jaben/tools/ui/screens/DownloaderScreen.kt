package com.jaben.tools.ui.screens

import com.jaben.tools.ui.components.isolatedVerticalBounce
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import kotlin.math.roundToInt
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaben.tools.data.BrowserDownloadManager
import com.jaben.tools.ui.components.BuiltInVideoPlayerOverlay
import com.jaben.tools.ui.components.FilePreviewThumbnail
import com.jaben.tools.data.DownloadStatus
import com.jaben.tools.data.DownloadTaskItem
import com.jaben.tools.data.OutputStorageHelper
import com.jaben.tools.data.ProxyManager
import com.jaben.tools.tools.downloader.DownloaderSourceMode
import com.jaben.tools.tools.downloader.MultiDownloadStatus
import com.jaben.tools.tools.downloader.MultiDownloadTask
import com.jaben.tools.tools.downloader.ParsedMediaCandidate
import com.jaben.tools.tools.downloader.UniversalDownloaderEngine
import com.jaben.tools.ui.theme.LocalAppThemeVisuals
import com.jaben.tools.ui.theme.liquidGlassSurface
import kotlinx.coroutines.launch

@Composable
fun DownloaderScreen(
    proxyManager: ProxyManager,
    onOpenInBrowser: (String) -> Unit,
    onOpenTvBoxPlayer: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val engine = remember(context, proxyManager) { UniversalDownloaderEngine.getInstance(context, proxyManager) }
    val browserDm = remember(context, proxyManager) { BrowserDownloadManager.getInstance(context, proxyManager) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }
    val ensureNotifPermission = remember(context) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val tasks by engine.tasks.collectAsState()
    val browserItems by browserDm.items.collectAsState()
    val isVideoBrowserItem: (DownloadTaskItem) -> Boolean = remember {
        val exts = setOf("mp4", "mkv", "ts", "mov", "m4v", "avi", "flv", "webm", "wmv", "3gp", "mpg", "mpeg")
        { item ->
            val ext = item.fileName.substringAfterLast('.', "").lowercase()
            item.vodTitle.isNotBlank() || item.mimeType.startsWith("video/", ignoreCase = true) || ext in exts
        }
    }
    val activeBrowserItems = remember(browserItems) {
        browserItems.filter { it.status != DownloadStatus.COMPLETED }
    }
    val doneBrowserItems = remember(browserItems) {
        browserItems.filter { it.status == DownloadStatus.COMPLETED }
    }
    val doneVideoItems = remember(doneBrowserItems) {
        doneBrowserItems.filter { isVideoBrowserItem(it) }
    }
    val doneOtherBrowserItems = remember(doneBrowserItems) {
        doneBrowserItems.filter { !isVideoBrowserItem(it) }
    }
    var expandedVideoFolders by remember { mutableStateOf(setOf<String>()) }

    val dlPrefs = remember { context.getSharedPreferences("jools_downloader_prefs", Context.MODE_PRIVATE) }
    var selectedMode by remember {
        mutableStateOf(
            runCatching {
                DownloaderSourceMode.valueOf(
                    dlPrefs.getString("downloader_source_mode", DownloaderSourceMode.DIRECT_LINK.name)
                        ?: DownloaderSourceMode.DIRECT_LINK.name
                )
            }.getOrDefault(DownloaderSourceMode.DIRECT_LINK)
        )
    }
    var modeMenuExpanded by remember { mutableStateOf(false) }

    var linkInput by remember { mutableStateOf("") }
    var customFileName by remember { mutableStateOf("") }
    var threadCount by remember {
        mutableIntStateOf(dlPrefs.getInt("downloader_thread_count", 8).coerceIn(1, 64))
    }
    var showThreadMenu by remember { mutableStateOf(false) }
    var customDirLabel by remember { mutableStateOf(OutputStorageHelper.getDisplayPath(context, OutputStorageHelper.SUB_FILES)) }
    var customTreeUri by remember { mutableStateOf<Uri?>(null) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val seg = treeUri.lastPathSegment.orEmpty()
                .removePrefix("primary:")
                .replace(":", "/")
                .ifBlank { "自定义目录" }
            customTreeUri = treeUri
            customDirLabel = seg
        }
    }

    var filterTab by remember { mutableIntStateOf(0) } // 0: 进行中, 1: 已下载
    var fileCheckTick by remember { mutableIntStateOf(0) }
    var playingLocalVideo by remember { mutableStateOf<Pair<String, String>?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                fileCheckTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var isParsing by remember { mutableStateOf(false) }
    var parseError by remember { mutableStateOf<String?>(null) }
    var parsedMedia by remember { mutableStateOf<List<ParsedMediaCandidate>>(emptyList()) }

    var isSelectionMode by remember { mutableStateOf(false) }
    var isInputCardCollapsed by remember { mutableStateOf(false) }
    val taskListState = rememberLazyListState()
    val collapseNestedScroll = remember(taskListState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -8f && taskListState.canScrollForward) {
                    isInputCardCollapsed = true
                } else if (available.y > 8f && !taskListState.canScrollBackward) {
                    isInputCardCollapsed = false
                }
                return Offset.Zero
            }
        }
    }
    var selectedTaskIds by remember { mutableStateOf(setOf<String>()) }
    var selectedVideoIds by remember { mutableStateOf(setOf<String>()) }
    var pendingDeleteIds by remember { mutableStateOf(setOf<String>()) }
    var pendingDeleteVideoIds by remember { mutableStateOf(setOf<String>()) }
    var deleteLocalFile by remember { mutableStateOf(false) }

    var showAria2Dialog by remember { mutableStateOf(false) }
    var maxConcurrentDownloads by remember { mutableIntStateOf(engine.getMaxConcurrentDownloads()) }
    val initialAria2 = remember { engine.loadAria2Config() }
    var aria2UrlInput by remember { mutableStateOf(initialAria2.first) }
    var aria2SecretInput by remember { mutableStateOf(initialAria2.second) }

    val filteredTasks = remember(tasks, filterTab) {
        when (filterTab) {
            1 -> tasks.filter { it.status == MultiDownloadStatus.COMPLETED }
            else -> tasks.filter { it.status != MultiDownloadStatus.COMPLETED }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar with Mode Dropdown
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { modeMenuExpanded = true }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = selectedMode.label,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "切换下载模式",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = modeMenuExpanded,
                    onDismissRequest = { modeMenuExpanded = false }
                ) {
                    DownloaderSourceMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label, maxLines = 1) },
                            onClick = {
                                selectedMode = mode
                                dlPrefs.edit().putString("downloader_source_mode", mode.name).apply()
                                modeMenuExpanded = false
                                parseError = null
                                parsedMedia = emptyList()
                            }
                        )
                    }
                }
            }
            IconButton(onClick = { showAria2Dialog = true }) {
                Icon(Icons.Rounded.Settings, contentDescription = "下载器设置")
            }
        }

        if (selectedMode == DownloaderSourceMode.WEB_PARSERS) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                item {
                    Text(
                        text = "在内置浏览器中打开以下在线解析站，配合悬浮视频嗅探可直接下载：",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                items(engine.onlineParserSites, key = { it.url }) { site ->
                    val siteVisuals = LocalAppThemeVisuals.current
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (siteVisuals.isLiquidGlass) siteVisuals.cardContainerColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentColor = siteVisuals.cardContentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .liquidGlassSurface(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Public,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(site.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = site.platforms,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = site.desc,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FilledTonalButton(
                                onClick = { onOpenInBrowser(site.url) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("打开", maxLines = 1, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
            }
        } else {
            AnimatedVisibility(
                visible = !isSelectionMode && !isInputCardCollapsed,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
            // Input & Controls Card
            val inputVisuals = LocalAppThemeVisuals.current
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (inputVisuals.isLiquidGlass) inputVisuals.cardContainerColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                contentColor = inputVisuals.cardContentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .liquidGlassSurface(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = linkInput,
                            onValueChange = { linkInput = it },
                            placeholder = { Text(selectedMode.placeholder, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(
                            onClick = {
                                val clip = clipboard.getText()?.text?.trim().orEmpty()
                                if (clip.isNotEmpty()) {
                                    linkInput = clip
                                } else {
                                    Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "粘贴")
                        }
                    }

                    if (selectedMode == DownloaderSourceMode.DIRECT_LINK) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customFileName,
                                onValueChange = { customFileName = it },
                                placeholder = { Text("自定义文件名", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customDirLabel,
                                onValueChange = {
                                    customDirLabel = it
                                    customTreeUri = null
                                },
                                placeholder = { Text("目录", fontSize = 12.sp, maxLines = 1) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalIconButton(onClick = { folderPicker.launch(null) }) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = "选择目录")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("线程:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            Box {
                                FilterChip(
                                    selected = true,
                                    onClick = { showThreadMenu = true },
                                    label = { Text("${threadCount}线程", fontSize = 12.sp, maxLines = 1) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = "选择线程数",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                )
                                DropdownMenu(
                                    expanded = showThreadMenu,
                                    onDismissRequest = { showThreadMenu = false }
                                ) {
                                    listOf(1, 4, 8, 16, 32, 64).forEach { n ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (n == 32) "32线程（推荐高速）" else if (n == 64) "64线程（极限并发）" else "${n}线程",
                                                    fontSize = 13.sp,
                                                    maxLines = 1
                                                )
                                            },
                                            onClick = {
                                                threadCount = n
                                                dlPrefs.edit().putInt("downloader_thread_count", n).apply()
                                                showThreadMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Button(
                                onClick = {
                                    val raw = linkInput.trim()
                                    if (raw.isEmpty()) {
                                        Toast.makeText(context, "请输入下载链接", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    ensureNotifPermission(); engine.startOrEnqueueLink(
                                        rawInput = raw,
                                        threads = threadCount,
                                        customFileName = customFileName,
                                        customDirPath = customDirLabel,
                                        customTreeUri = customTreeUri
                                    )
                                    linkInput = ""
                                    customFileName = ""
                                    Toast.makeText(context, "已加入下载队列", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("下载", maxLines = 1)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val raw = linkInput.trim()
                                    if (raw.isEmpty()) {
                                        Toast.makeText(context, "请先粘贴链接", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    isParsing = true
                                    parseError = null
                                    parsedMedia = emptyList()
                                    scope.launch {
                                        engine.parsePlatformMedia(selectedMode, raw)
                                            .onSuccess { list -> parsedMedia = list }
                                            .onFailure { err -> parseError = err.message ?: "解析失败" }
                                        isParsing = false
                                    }
                                },
                                enabled = !isParsing,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isParsing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                } else {
                                    Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(if (isParsing) "解析中..." else "解析媒体", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val fallbackUrl = when (selectedMode) {
                                        DownloaderSourceMode.TWITTER_X -> "https://ssstwitter.com/"
                                        DownloaderSourceMode.YOUTUBE -> "https://www.y2mate.com/"
                                        DownloaderSourceMode.TIKTOK -> "https://ssstik.io/"
                                        DownloaderSourceMode.INSTAGRAM -> "https://snapinsta.app/"
                                        DownloaderSourceMode.BILIBILI -> "https://snapany.com/zh"
                                        DownloaderSourceMode.XIAOHONGSHU -> "https://greenvideo.cc/xiaohongshu"
                                        else -> "https://cobalt.tools/"
                                    }
                                    onOpenInBrowser(fallbackUrl)
                                }
                            ) {
                                Text("网页解析站", maxLines = 1)
                            }
                        }

                        if (!parseError.isNullOrBlank()) {
                            Text(
                                text = parseError.orEmpty(),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (parsedMedia.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                parsedMedia.forEach { cand ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(cand.title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${cand.quality} · ${cand.fileName}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            FilledTonalButton(
                                                onClick = {
                                                    ensureNotifPermission(); engine.startOrEnqueueLink(
                                                        rawInput = cand.url,
                                                        threads = threadCount,
                                                        customFileName = cand.fileName,
                                                        customDirPath = customDirLabel,
                                                        customTreeUri = customTreeUri
                                                    )
                                                    Toast.makeText(context, "已开始多线程下载", Toast.LENGTH_SHORT).show()
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("下载", fontSize = 12.sp, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            }

            Spacer(modifier = Modifier.height(6.dp))

            // 1DM-style Status Tabs + 勾选管理按钮
            val doneVideoFolders = remember(doneVideoItems) {
                doneVideoItems.groupBy { item ->
                    item.vodTitle.ifBlank {
                        val base = item.fileName.substringBeforeLast('.')
                        if (base.contains("_")) base.substringBefore("_") else base
                    }
                }.entries.sortedByDescending { entry -> entry.value.maxOfOrNull { it.createdAtMs } ?: 0L }
            }
            val activeCount = tasks.count { it.status != MultiDownloadStatus.COMPLETED } + activeBrowserItems.size
            val doneCount = tasks.count { it.status == MultiDownloadStatus.COMPLETED } + doneBrowserItems.size
            TabRow(
                selectedTabIndex = filterTab,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = filterTab == 0,
                    onClick = { filterTab = 0 },
                    text = { Text("进行中 ($activeCount)", fontSize = 12.sp, maxLines = 1) }
                )
                Tab(
                    selected = filterTab == 1,
                    onClick = { filterTab = 1 },
                    text = { Text("已下载 ($doneCount)", fontSize = 12.sp, maxLines = 1) }
                )
            }

            if (isSelectionMode) {
                val visibleVideoIds = if (filterTab == 0) {
                    activeBrowserItems.map { it.id }.toSet()
                } else {
                    (doneVideoFolders.flatMap { it.value }.map { it.id } + doneOtherBrowserItems.map { it.id }).toSet()
                }
                val totalSelectedCount = selectedTaskIds.size + selectedVideoIds.size
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            selectedTaskIds = filteredTasks.map { it.id }.toSet()
                            selectedVideoIds = visibleVideoIds
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("全选", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val visibleIds = filteredTasks.map { it.id }.toSet()
                            selectedTaskIds = visibleIds - selectedTaskIds
                            selectedVideoIds = visibleVideoIds - selectedVideoIds
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("反选", fontSize = 12.sp, maxLines = 1)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            isSelectionMode = false
                            selectedTaskIds = emptySet()
                            selectedVideoIds = emptySet()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("完成", fontSize = 12.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            pendingDeleteIds = selectedTaskIds
                            pendingDeleteVideoIds = selectedVideoIds
                            deleteLocalFile = selectedVideoIds.isNotEmpty() && selectedTaskIds.isEmpty()
                        },
                        enabled = totalSelectedCount > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("删除($totalSelectedCount)", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }

            val isCurrentTabEmpty = if (filterTab == 0) {
                filteredTasks.isEmpty() && activeBrowserItems.isEmpty()
            } else {
                filteredTasks.isEmpty() && doneVideoFolders.isEmpty() && doneOtherBrowserItems.isEmpty()
            }
            if (isCurrentTabEmpty) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "暂无下载任务，支持 HTTP / M3U8 / 磁力 / eD2k 链接",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = taskListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .nestedScroll(collapseNestedScroll)
                        .isolatedVerticalBounce()
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (filterTab == 0 && activeBrowserItems.isNotEmpty()) {
                        items(activeBrowserItems, key = { "bv_${it.id}" }) { vItem ->
                            val pct = if (vItem.totalBytes > 0L) ((vItem.downloadedBytes * 100L) / vItem.totalBytes).toInt().coerceIn(0, 100) else 0
                            val statusText = when (vItem.status) {
                                DownloadStatus.DOWNLOADING -> if (vItem.speedBytesPerSec > 0L) "${pct}% · ${android.text.format.Formatter.formatFileSize(context, vItem.speedBytesPerSec)}/s" else "下载中 ${pct}%"
                                DownloadStatus.PAUSED -> "已暂停 ${pct}%"
                                DownloadStatus.FAILED -> vItem.errorMessage?.ifBlank { null } ?: "下载失败"
                                DownloadStatus.COMPLETED -> "已完成"
                                else -> "已取消"
                            }
                            val isVSelected = vItem.id in selectedVideoIds
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isVSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .combinedClickable(
                                        onClick = {
                                            if (isSelectionMode) {
                                                selectedVideoIds = if (isVSelected) selectedVideoIds - vItem.id else selectedVideoIds + vItem.id
                                            }
                                        },
                                        onLongClick = {
                                            isSelectionMode = true
                                            selectedVideoIds = selectedVideoIds + vItem.id
                                        }
                                    )
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (isSelectionMode) {
                                            Checkbox(
                                                checked = isVSelected,
                                                onCheckedChange = {
                                                    selectedVideoIds = if (isVSelected) selectedVideoIds - vItem.id else selectedVideoIds + vItem.id
                                                }
                                            )
                                        }
                                        FilePreviewThumbnail(
                                            fileName = vItem.fileName,
                                            localUri = vItem.savedUri,
                                            size = 38.dp,
                                            isFailed = vItem.status == DownloadStatus.FAILED
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (vItem.vodTitle.isNotBlank() && vItem.episodeTitle.isNotBlank()) "${vItem.vodTitle} · ${vItem.episodeTitle}" else vItem.fileName,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = statusText,
                                                fontSize = 11.5.sp,
                                                color = if (vItem.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (vItem.status == DownloadStatus.DOWNLOADING) {
                                            TextButton(onClick = { browserDm.pauseDownload(vItem.id) }) { Text("暂停", fontSize = 12.sp, maxLines = 1) }
                                        } else {
                                            TextButton(onClick = { browserDm.resumeDownload(vItem.id) }) { Text("继续", fontSize = 12.sp, maxLines = 1) }
                                        }
                                        TextButton(onClick = {
                                            pendingDeleteIds = emptySet()
                                            pendingDeleteVideoIds = setOf(vItem.id)
                                            deleteLocalFile = true
                                        }) {
                                            Text("删除", fontSize = 12.sp, color = MaterialTheme.colorScheme.error, maxLines = 1)
                                        }
                                    }
                                    if (vItem.status == DownloadStatus.DOWNLOADING) {
                                        LinearProgressIndicator(
                                            progress = { if (vItem.totalBytes > 0L) (vItem.downloadedBytes.toFloat() / vItem.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f },
                                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (filterTab == 1 && doneVideoFolders.isNotEmpty()) {
                        items(doneVideoFolders, key = { "bf_${it.key}" }) { entry ->
                            val folderTitle = entry.key
                            val eps = entry.value
                            val epIds = eps.map { it.id }.toSet()
                            val isFolderSelected = epIds.isNotEmpty() && epIds.all { it in selectedVideoIds }
                            val isExp = folderTitle in expandedVideoFolders
                            val totalSz = eps.sumOf { maxOf(it.totalBytes, it.downloadedBytes) }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isFolderSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .combinedClickable(
                                                onClick = {
                                                    if (isSelectionMode) {
                                                        selectedVideoIds = if (isFolderSelected) selectedVideoIds - epIds else selectedVideoIds + epIds
                                                    } else {
                                                        expandedVideoFolders = if (isExp) expandedVideoFolders - folderTitle else expandedVideoFolders + folderTitle
                                                    }
                                                },
                                                onLongClick = {
                                                    isSelectionMode = true
                                                    selectedVideoIds = selectedVideoIds + epIds
                                                }
                                            )
                                    ) {
                                        if (isSelectionMode) {
                                            Checkbox(
                                                checked = isFolderSelected,
                                                onCheckedChange = {
                                                    selectedVideoIds = if (isFolderSelected) selectedVideoIds - epIds else selectedVideoIds + epIds
                                                }
                                            )
                                        }
                                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(folderTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "共 ${eps.size} 集 · ${android.text.format.Formatter.formatFileSize(context, totalSz)}",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExp) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isExp) {
                                        eps.sortedBy { it.episodeTitle.ifBlank { it.fileName } }.forEach { epItem ->
                                            val sz = maxOf(epItem.totalBytes, epItem.downloadedBytes)
                                            val epExists = remember(epItem.id, epItem.savedUri, fileCheckTick, filterTab) {
                                                isLocalDownloadFileAvailable(context, epItem.savedUri)
                                            }
                                            val isEpSelected = epItem.id in selectedVideoIds
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        if (isEpSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                                        else Color.Transparent
                                                    )
                                                    .combinedClickable(
                                                        onClick = {
                                                            if (isSelectionMode) {
                                                                selectedVideoIds = if (isEpSelected) selectedVideoIds - epItem.id else selectedVideoIds + epItem.id
                                                            } else {
                                                                val uriStr = epItem.savedUri
                                                                if (!epExists || uriStr.isNullOrBlank()) {
                                                                    Toast.makeText(context, "本地文件已删除", Toast.LENGTH_SHORT).show()
                                                                } else {
                                                                    val sortedEps = eps.sortedBy { it.episodeTitle.ifBlank { it.fileName } }
                                                                    val clickedIdx = sortedEps.indexOfFirst { it.id == epItem.id }.coerceAtLeast(0)
                                                                    BrowserDownloadManager.pendingTvBoxPlayRequest = BrowserDownloadManager.PendingTvBoxPlayRequest(
                                                                        folderTitle = folderTitle,
                                                                        items = sortedEps,
                                                                        clickedIndex = clickedIdx
                                                                    )
                                                                    onOpenTvBoxPlayer()
                                                                }
                                                            }
                                                        },
                                                        onLongClick = {
                                                            isSelectionMode = true
                                                            selectedVideoIds = selectedVideoIds + epItem.id
                                                        }
                                                    )
                                                    .padding(start = 8.dp, top = 4.dp, bottom = 4.dp)
                                                    .alpha(if (epExists) 1f else 0.55f)
                                            ) {
                                                if (isSelectionMode) {
                                                    Checkbox(
                                                        checked = isEpSelected,
                                                        onCheckedChange = {
                                                            selectedVideoIds = if (isEpSelected) selectedVideoIds - epItem.id else selectedVideoIds + epItem.id
                                                        }
                                                    )
                                                }
                                                FilePreviewThumbnail(
                                                    fileName = epItem.fileName,
                                                    localUri = epItem.savedUri,
                                                    size = 38.dp,
                                                    cornerRadius = 8.dp,
                                                    isDeleted = !epExists
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        epItem.episodeTitle.ifBlank { epItem.fileName },
                                                        fontSize = 13.sp,
                                                        textDecoration = if (epExists) TextDecoration.None else TextDecoration.LineThrough,
                                                        color = if (epExists) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        if (epExists) android.text.format.Formatter.formatFileSize(context, sz)
                                                        else "${android.text.format.Formatter.formatFileSize(context, sz)} · 已删除",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    if (epExists) {
                                                        IconButton(
                                                            onClick = {
                                                                val uriStr = epItem.savedUri
                                                                if (!uriStr.isNullOrBlank()) {
                                                                    runCatching {
                                                                        val uri = Uri.parse(uriStr)
                                                                        val openUri = if (uri.scheme == "file" || uriStr.startsWith("/")) {
                                                                            val f = java.io.File(uri.path ?: uriStr)
                                                                            androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                                                        } else uri
                                                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                                                            setDataAndType(openUri, "video/*")
                                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                                        }
                                                                        context.startActivity(Intent.createChooser(intent, "用其他应用打开"))
                                                                    }.onFailure {
                                                                        Toast.makeText(context, "未找到可用应用", Toast.LENGTH_SHORT).show()
                                                                    }
                                                                }
                                                            },
                                                            modifier = Modifier.size(30.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.Share, contentDescription = "分享", modifier = Modifier.size(17.dp))
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            pendingDeleteIds = emptySet()
                                                            pendingDeleteVideoIds = setOf(epItem.id)
                                                            deleteLocalFile = true
                                                        },
                                                        modifier = Modifier.size(30.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.DeleteOutline,
                                                            contentDescription = "删除",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (filterTab == 1 && doneOtherBrowserItems.isNotEmpty()) {
                        items(doneOtherBrowserItems, key = { "bo_${it.id}" }) { bItem ->
                            val sz = maxOf(bItem.totalBytes, bItem.downloadedBytes)
                            val bExists = remember(bItem.id, bItem.savedUri, fileCheckTick, filterTab) {
                                isLocalDownloadFileAvailable(context, bItem.savedUri)
                            }
                            val isBSelected = bItem.id in selectedVideoIds
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isBSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .combinedClickable(
                                        onClick = {
                                            if (isSelectionMode) {
                                                selectedVideoIds = if (isBSelected) selectedVideoIds - bItem.id else selectedVideoIds + bItem.id
                                            }
                                        },
                                        onLongClick = {
                                            isSelectionMode = true
                                            selectedVideoIds = selectedVideoIds + bItem.id
                                        }
                                    )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    if (isSelectionMode) {
                                        Checkbox(
                                            checked = isBSelected,
                                            onCheckedChange = {
                                                selectedVideoIds = if (isBSelected) selectedVideoIds - bItem.id else selectedVideoIds + bItem.id
                                            }
                                        )
                                    }
                                    FilePreviewThumbnail(
                                        fileName = bItem.fileName,
                                        localUri = bItem.savedUri,
                                        size = 38.dp,
                                        cornerRadius = 8.dp,
                                        isDeleted = !bExists
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bItem.fileName,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            textDecoration = if (bExists) TextDecoration.None else TextDecoration.LineThrough,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (bExists) "${bItem.subFolder} · ${android.text.format.Formatter.formatFileSize(context, sz)}"
                                            else "${android.text.format.Formatter.formatFileSize(context, sz)} · 已删除",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (bExists) {
                                        TextButton(
                                            onClick = {
                                                val uriStr = bItem.savedUri
                                                if (!uriStr.isNullOrBlank()) {
                                                    runCatching {
                                                        val uri = Uri.parse(uriStr)
                                                        val openUri = if (uri.scheme == "file" || uriStr.startsWith("/")) {
                                                            val f = java.io.File(uri.path ?: uriStr)
                                                            androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                                        } else uri
                                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                                            setDataAndType(openUri, bItem.mimeType.ifBlank { "*/*" })
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        context.startActivity(Intent.createChooser(intent, "打开文件"))
                                                    }.onFailure {
                                                        Toast.makeText(context, "未找到可用应用打开该文件", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                        ) {
                                            Text("打开", fontSize = 12.sp, maxLines = 1)
                                        }
                                    }
                                    TextButton(onClick = {
                                        pendingDeleteIds = emptySet()
                                        pendingDeleteVideoIds = setOf(bItem.id)
                                        deleteLocalFile = true
                                    }) {
                                        Text("删除", fontSize = 12.sp, color = MaterialTheme.colorScheme.error, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                    items(filteredTasks, key = { it.id }) { task ->
                        val isP2pTask = task.linkType == "MAGNET" || task.linkType == "ED2K"
                        val isFileDeleted = remember(task.id, task.status, task.savedUri, fileCheckTick, filterTab) {
                            !isP2pTask && task.status == MultiDownloadStatus.COMPLETED && !isLocalDownloadFileAvailable(context, task.savedUri)
                        }
                        DownloaderTaskCard(
                            task = task,
                            isSelectionMode = isSelectionMode,
                            isSelected = task.id in selectedTaskIds,
                            onToggleSelect = {
                                selectedTaskIds = if (task.id in selectedTaskIds) {
                                    selectedTaskIds - task.id
                                } else {
                                    selectedTaskIds + task.id
                                }
                            },
                            onLongPress = {
                                if (!isSelectionMode) {
                                    isSelectionMode = true
                                }
                                selectedTaskIds = selectedTaskIds + task.id
                            },
                            onPause = { engine.pauseTask(task.id) },
                            onResume = { ensureNotifPermission(); engine.resumeTask(task.id) },
                            onDelete = {
                                pendingDeleteIds = setOf(task.id)
                                deleteLocalFile = false
                            },
                            onCopy = {
                                clipboard.setText(AnnotatedString(task.url))
                                Toast.makeText(context, "已复制链接", Toast.LENGTH_SHORT).show()
                            },
                            onOpenP2pExternal = {
                                runCatching {
                                    val i = Intent(Intent.ACTION_VIEW, Uri.parse(task.url))
                                    context.startActivity(i)
                                }.onFailure {
                                    Toast.makeText(context, "未找到支持该协议的外部应用", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onPushAria2 = {
                                scope.launch {
                                    engine.pushToAria2(task.url)
                                        .onSuccess { Toast.makeText(context, "已推送到 Aria2 ($it)", Toast.LENGTH_SHORT).show() }
                                        .onFailure { Toast.makeText(context, it.message ?: "推送失败", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            onOpenFile = {
                                val uriStr = task.savedUri ?: return@DownloaderTaskCard
                                runCatching {
                                    val i = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(Uri.parse(uriStr), task.mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(i)
                                }.onFailure {
                                    Toast.makeText(context, "无法打开该文件", Toast.LENGTH_SHORT).show()
                                }
                            },
                            isFileDeleted = isFileDeleted,
                            onShareFile = {
                                val uriStr = task.savedUri ?: return@DownloaderTaskCard
                                runCatching {
                                    val uri = Uri.parse(uriStr)
                                    val shareUri = if (uri.scheme == "file" || uriStr.startsWith("/")) {
                                        val f = java.io.File(uri.path ?: uriStr)
                                        androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                    } else uri
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = task.mimeType.ifBlank { "*/*" }
                                        putExtra(Intent.EXTRA_STREAM, shareUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "分享文件"))
                                }.onFailure {
                                    Toast.makeText(context, "无法分享该文件", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    playingLocalVideo?.let { (videoUrl, videoTitle) ->
        BuiltInVideoPlayerOverlay(
            videoUrl = videoUrl,
            pageUrl = "",
            pageTitle = videoTitle,
            userAgent = "",
            initialFullscreen = true,
            onDownloadVideo = {},
            onClose = { playingLocalVideo = null }
        )
    }

    if (pendingDeleteIds.isNotEmpty() || pendingDeleteVideoIds.isNotEmpty()) {
        val totalPendingCount = pendingDeleteIds.size + pendingDeleteVideoIds.size
        AlertDialog(
            onDismissRequest = {
                pendingDeleteIds = emptySet()
                pendingDeleteVideoIds = emptySet()
            },
            title = { Text("确认删除", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (totalPendingCount > 1) "确定要删除选中的 $totalPendingCount 条下载记录吗？" else "确定要删除这条下载记录吗？",
                        fontSize = 14.sp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deleteLocalFile = !deleteLocalFile }
                    ) {
                        Checkbox(
                            checked = deleteLocalFile,
                            onCheckedChange = { deleteLocalFile = it }
                        )
                        Text("同时删除本地文件", fontSize = 13.5.sp, maxLines = 1)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pendingDeleteIds.isNotEmpty()) {
                            engine.removeTasks(pendingDeleteIds, deleteLocalFile)
                            selectedTaskIds = selectedTaskIds - pendingDeleteIds
                            pendingDeleteIds = emptySet()
                        }
                        if (pendingDeleteVideoIds.isNotEmpty()) {
                            val toDeleteVideos = browserItems.filter { it.id in pendingDeleteVideoIds }
                            toDeleteVideos.forEach { vItem ->
                                if (deleteLocalFile) {
                                    runCatching {
                                        vItem.savedUri?.let { u ->
                                            if (u.startsWith("file://") || u.startsWith("/")) {
                                                val tf = java.io.File(Uri.parse(u).path ?: u)
                                                val pDir = tf.parentFile
                                                tf.delete()
                                                if (pDir != null && pDir.isDirectory &&
                                                    (pDir.absolutePath.contains("/TvBoxVideos/") || pDir.absolutePath.contains("/Videos/")) &&
                                                    pDir.listFiles().isNullOrEmpty()
                                                ) {
                                                    pDir.delete()
                                                }
                                            } else if (u.startsWith("content://")) {
                                                runCatching { context.contentResolver.delete(Uri.parse(u), null, null) }
                                            }
                                        }
                                    }
                                }
                                browserDm.removeRecord(vItem.id)
                            }
                            selectedVideoIds = selectedVideoIds - pendingDeleteVideoIds
                            pendingDeleteVideoIds = emptySet()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("删除", maxLines = 1)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingDeleteIds = emptySet()
                    pendingDeleteVideoIds = emptySet()
                }) {
                    Text("取消", maxLines = 1)
                }
            }
        )
    }

    if (showAria2Dialog) {
        AlertDialog(
            onDismissRequest = { showAria2Dialog = false },
            title = { Text("下载器设置", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("同时最大下载数量", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                                Text(
                                    text = "$maxConcurrentDownloads 个",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = "控制同时下载的文件数量，超出部分自动排队（范围 1 ~ 8，默认 3）。",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = maxConcurrentDownloads.toFloat(),
                                onValueChange = {
                                    val v = it.roundToInt().coerceIn(1, 8)
                                    maxConcurrentDownloads = v
                                    engine.setMaxConcurrentDownloads(v)
                                },
                                valueRange = 1f..8f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val v = (maxConcurrentDownloads - 1).coerceIn(1, 8)
                                        maxConcurrentDownloads = v
                                        engine.setMaxConcurrentDownloads(v)
                                    },
                                    enabled = maxConcurrentDownloads > 1,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) { Text("-1", maxLines = 1) }
                                TextButton(onClick = {
                                    maxConcurrentDownloads = 3
                                    engine.setMaxConcurrentDownloads(3)
                                }) { Text("默认(3)", maxLines = 1) }
                                OutlinedButton(
                                    onClick = {
                                        val v = (maxConcurrentDownloads + 1).coerceIn(1, 8)
                                        maxConcurrentDownloads = v
                                        engine.setMaxConcurrentDownloads(v)
                                    },
                                    enabled = maxConcurrentDownloads < 8,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) { Text("+1", maxLines = 1) }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    Text("Aria2 RPC 远程推送", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                    Text(
                        text = "配置 NAS / 服务器的 Aria2 JSON-RPC 地址后，可将磁力/eD2k/直链一键推送至远程下载。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = aria2UrlInput,
                        onValueChange = { aria2UrlInput = it },
                        label = { Text("RPC 地址") },
                        placeholder = { Text("http://192.168.1.10:6800/jsonrpc", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aria2SecretInput,
                        onValueChange = { aria2SecretInput = it },
                        label = { Text("RPC 密钥（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        engine.saveAria2Config(aria2UrlInput, aria2SecretInput)
                        engine.setMaxConcurrentDownloads(maxConcurrentDownloads)
                        showAria2Dialog = false
                        Toast.makeText(context, "已保存下载器设置", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("保存", maxLines = 1)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAria2Dialog = false }) {
                    Text("取消", maxLines = 1)
                }
            }
        )
    }
}

@kotlin.OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DownloaderTaskCard(
    task: MultiDownloadTask,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
    onOpenP2pExternal: () -> Unit,
    onPushAria2: () -> Unit,
    isFileDeleted: Boolean = false,
    onOpenFile: () -> Unit,
    onShareFile: () -> Unit
) {
    val context = LocalContext.current
    val isP2p = task.linkType == "MAGNET" || task.linkType == "ED2K"
    val progress = if (task.totalBytes > 0L) {
        (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val speedStr = if (task.status == MultiDownloadStatus.DOWNLOADING && task.speedBytesPerSec > 0L) {
        "${Formatter.formatShortFileSize(context, task.speedBytesPerSec)}/s"
    } else ""
    val sizeStr = buildString {
        if (isP2p) {
            if (task.totalBytes > 0L) append(Formatter.formatShortFileSize(context, task.totalBytes))
            else append("P2P 链接")
        } else if (task.status == MultiDownloadStatus.COMPLETED) {
            val realSize = if (task.totalBytes > 0L) task.totalBytes else task.downloadedBytes
            append(Formatter.formatShortFileSize(context, realSize))
        } else {
            append(Formatter.formatShortFileSize(context, task.downloadedBytes))
            if (task.totalBytes > 0L) {
                append(" / ")
                append(Formatter.formatShortFileSize(context, task.totalBytes))
            }
        }
    }

    val cardVisuals = LocalAppThemeVisuals.current
    val canOpenFile = task.status == MultiDownloadStatus.COMPLETED && !task.savedUri.isNullOrBlank() && !isFileDeleted
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (cardVisuals.isLiquidGlass) cardVisuals.cardContainerColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        contentColor = cardVisuals.cardContentColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .liquidGlassSurface(14.dp)
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) onToggleSelect()
                    else if (isFileDeleted) Toast.makeText(context, "本地文件已删除", Toast.LENGTH_SHORT).show()
                    else if (canOpenFile) onOpenFile()
                },
                onLongClick = {
                    onLongPress()
                }
            )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.alpha(if (isFileDeleted) 0.55f else 1f)
            ) {
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() }
                    )
                }
                FilePreviewThumbnail(
                    fileName = task.fileName,
                    localUri = task.savedUri,
                    size = 40.dp,
                    cornerRadius = 10.dp,
                    isFailed = task.status == MultiDownloadStatus.FAILED,
                    isDeleted = isFileDeleted
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (isFileDeleted) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (isFileDeleted) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isP2p) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = task.linkType,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = when {
                                isFileDeleted -> "$sizeStr · 已删除"
                                speedStr.isNotEmpty() -> "$sizeStr · $speedStr"
                                else -> sizeStr
                            },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (!isP2p) {
                        if (task.status == MultiDownloadStatus.DOWNLOADING) {
                            IconButton(onClick = onPause, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Pause, contentDescription = "暂停", modifier = Modifier.size(18.dp))
                            }
                        } else if (task.status == MultiDownloadStatus.PAUSED) {
                            IconButton(onClick = onResume, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "继续", modifier = Modifier.size(18.dp))
                            }
                        } else if (task.status == MultiDownloadStatus.FAILED) {
                            IconButton(onClick = onResume, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "重新下载", modifier = Modifier.size(18.dp))
                            }
                        }
                        if (canOpenFile) {
                            IconButton(onClick = onShareFile, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Share, contentDescription = "分享", modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                    if (task.url.isNotBlank()) {
                        IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "复制链接", modifier = Modifier.size(17.dp))
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (task.status == MultiDownloadStatus.DOWNLOADING) {
                if (task.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }

            if (task.status == MultiDownloadStatus.FAILED && !task.errorMessage.isNullOrBlank()) {
                Text(
                    text = task.errorMessage,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (isP2p) {
                if (task.metaDetail.isNotBlank()) {
                    Text(
                        text = task.metaDetail,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCopy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("复制", fontSize = 11.5.sp, maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onOpenP2pExternal,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("本机客户端", fontSize = 11.5.sp, maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onPushAria2,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Aria2推送", fontSize = 11.5.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

private fun isLocalDownloadFileAvailable(context: Context, savedUri: String?): Boolean {
    if (savedUri.isNullOrBlank()) return false
    return runCatching {
        val uri = Uri.parse(savedUri)
        if (uri.scheme == "file" || savedUri.startsWith("/")) {
            val f = java.io.File(uri.path ?: savedUri)
            f.exists()
        } else {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }
    }.getOrDefault(false)
}
