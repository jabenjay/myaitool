package com.jaben.tools.ui.screens

import com.jaben.tools.ui.components.isolatedVerticalBounce
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.View
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import android.os.Message
import android.webkit.JsPromptResult
import android.webkit.JsResult
import androidx.compose.material.icons.rounded.AutoAwesome
import com.jaben.tools.data.AdBlockManager
import com.jaben.tools.data.ProxyManager
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.MenuBook
import com.jaben.tools.data.NovelChapterData
import com.jaben.tools.data.NovelReaderManager
import com.jaben.tools.ui.components.NovelBookshelfOverlay
import com.jaben.tools.ui.components.NovelReaderOverlay
import com.jaben.tools.data.GitHubMirrorHelper
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Checkbox
import com.jaben.tools.data.BrowserHistoryItem
import com.jaben.tools.data.BrowserHistoryManager
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Tab
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TabRow
import androidx.compose.runtime.rememberCoroutineScope
import com.jaben.tools.data.AdBlockSubscription
import com.jaben.tools.data.CompiledAdBlockRules
import com.jaben.tools.ui.components.BuiltInVideoPlayerOverlay
import com.jaben.tools.ui.components.FilePreviewThumbnail
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.graphics.Bitmap
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.CookieManager
import android.content.Intent
import android.net.Uri
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.jaben.tools.data.AppLogManager
import com.jaben.tools.data.BookmarkItem
import com.jaben.tools.data.ProxyLatency
import com.jaben.tools.data.DownloadStatus
import com.jaben.tools.data.DownloadTaskItem
import com.jaben.tools.data.OutputStorageHelper
import com.jaben.tools.data.ProxyState
import com.jaben.tools.ui.theme.LocalAppThemeVisuals
import com.jaben.tools.ui.theme.liquidPress

private data class BrowserTabState(
    val id: String,
    val title: String = "新标签页",
    val url: String
)

private const val DEFAULT_HOME_URL = "https://bing.com"
private const val BLANK_TAB_URL = "about:blank"

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
private data class DetectedPageVideo(
    val url: String,
    val title: String = "",
    val durationSec: Double = 0.0,
    val width: Int = 0,
    val height: Int = 0,
    val posterUrl: String = "",
    val posMs: Long = 0L,
    val inViewport: Boolean = false,
    val centerXRatio: Float = 0.5f,
    val centerYRatio: Float = 0.36f
)

private fun formatVideoDuration(sec: Double): String {
    if (sec.isNaN() || sec <= 0.0) return "未知时长"
    val total = sec.toLong()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    proxyManager: ProxyManager? = null,
    initialUrl: String = DEFAULT_HOME_URL,
    onOpenNovelBookshelf: () -> Unit = {},
    onOpenDownloader: () -> Unit = {},
    homeUrl: String = DEFAULT_HOME_URL,
    bookmarks: List<BookmarkItem>,
    proxyState: ProxyState,
    onToggleProxy: (Boolean) -> Unit,
    onSelectProxy: (String) -> Unit,
    onTestProxyNode: (String) -> Unit,
    onTestAllProxies: () -> Unit,
    downloadItems: List<DownloadTaskItem>,
    onStartDownload: (url: String, userAgent: String?, contentDisposition: String?, mimeType: String?, contentLength: Long, customFileName: String?, customDirPath: String?, customTreeUri: Uri?, refererUrl: String?) -> Unit,
    onCancelDownload: (String) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onClearFinishedDownloads: () -> Unit,
    onSetHomeUrl: (String) -> Unit,
    onAddBookmark: (String, String) -> Unit,
    onUpdateBookmark: (String, String, String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onMoveBookmark: (Int, Int) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visuals = LocalAppThemeVisuals.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current

    val barBg = if (visuals.isDark) Color(0xFF14161C) else Color(0xFFFFFFFF)
    val pillBg = if (visuals.isDark) Color(0xFF232732) else Color(0xFFEEF1F6)
    val barFg = if (visuals.isDark) Color(0xFFF5F5F7) else Color(0xFF1C1C1E)
    val menuBg = if (visuals.isDark) Color(0xFF1C1F28) else Color(0xFFFFFFFF)

    val browserStatePrefs = remember(context) {
        context.getSharedPreferences("jools_browser_state", android.content.Context.MODE_PRIVATE)
    }
    val tabWebViews = remember { mutableMapOf<String, WebView>() }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showTabsSheet by remember { mutableStateOf(false) }
    val startUrl = remember(initialUrl) {
        val t = initialUrl.trim()
        val lastSaved = browserStatePrefs.getString("last_visited_url", "").orEmpty().trim()
        when {
            t.isNotEmpty() -> when {
                t.startsWith("http://") || t.startsWith("https://") -> t
                t.contains(".") && !t.contains(" ") -> "https://$t"
                else -> "https://www.bing.com/search?q=${android.net.Uri.encode(t)}"
            }
            lastSaved.startsWith("http://") || lastSaved.startsWith("https://") -> lastSaved
            else -> homeUrl
        }
    }
    var tabs by remember {
        mutableStateOf(
            listOf(
                BrowserTabState(
                    id = java.util.UUID.randomUUID().toString(),
                    title = "新标签页",
                    url = startUrl
                )
            )
        )
    }
    var activeTabId by remember { mutableStateOf(tabs.first().id) }
    val currentActiveTabId by rememberUpdatedState(activeTabId)
    var urlInput by remember { mutableStateOf(startUrl) }
    var showBookmarks by remember { mutableStateOf(false) }
    var hasTypedInAddress by remember { mutableStateOf(false) }
    val addressTextState = rememberTextFieldState(initialText = startUrl)
    val addressScrollState = rememberScrollState()
    LaunchedEffect(urlInput) {
        if (addressTextState.text.toString() != urlInput) {
            addressTextState.setTextAndPlaceCursorAtEnd(urlInput)
        }
    }
    LaunchedEffect(addressTextState) {
        snapshotFlow { addressTextState.text.toString() }
            .collect { newText ->
                if (urlInput != newText) {
                    urlInput = newText
                    hasTypedInAddress = true
                    if (newText.isNotBlank()) showBookmarks = false
                }
            }
    }
    var progress by remember { mutableIntStateOf(0) }
    var pageTitle by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(startUrl != BLANK_TAB_URL) }
    var showLoadingOverlay by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(6000); showLoadingOverlay = false }
    LaunchedEffect(proxyState.enabled, proxyState.selectedId) {
        val sid = proxyState.selectedId
        if (proxyState.enabled && sid != null && proxyState.latencies[sid] == null) {
            onTestProxyNode(sid)
        }
    }

    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }

    var editingBookmark by remember { mutableStateOf<BookmarkItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showProxyDialog by remember { mutableStateOf(false) }
    var showDownloadsDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var showDownloadsOverlay by remember { mutableStateOf(false) }
    var isHistoryMultiSelect by remember { mutableStateOf(false) }
    var selectedHistoryIds by remember { mutableStateOf(setOf<String>()) }
    var isAddressFocused by remember { mutableStateOf(false) }
    val historyManager = remember(context) { BrowserHistoryManager(context) }
    var historyItems by remember { mutableStateOf(historyManager.getHistory()) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var showAdBlockRulesDialog by remember { mutableStateOf(false) }
    var showDevToolsDialog by remember { mutableStateOf(false) }
    var extractedCookiesText by remember { mutableStateOf<String?>(null) }
    var adBlockDialogTab by remember { mutableIntStateOf(0) }
    var newSubNameInput by remember { mutableStateOf("") }
    var newSubUrlInput by remember { mutableStateOf("") }
    var newDomainInput by remember { mutableStateOf("") }
    var isRefreshingSubs by remember { mutableStateOf(false) }
    var blockedRecordsVersion by remember { mutableIntStateOf(0) }
    var undoBlockedBanner by remember { mutableStateOf<Pair<String, String>?>(null) }
    var downloadStartedBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(undoBlockedBanner) {
        if (undoBlockedBanner != null) {
            kotlinx.coroutines.delay(4500L)
            undoBlockedBanner = null
        }
    }
    LaunchedEffect(downloadStartedBanner) {
        if (downloadStartedBanner != null) {
            kotlinx.coroutines.delay(4500L)
            downloadStartedBanner = null
        }
    }
    val coroutineScope = rememberCoroutineScope()

    val adBlockManager = remember(context) { AdBlockManager(context) }
    var adBlockEnabled by remember { mutableStateOf(adBlockManager.isEnabled()) }
    var adBlockSubscriptions by remember { mutableStateOf(adBlockManager.getSubscriptions()) }
    var customDomains by remember { mutableStateOf(adBlockManager.getCustomDomains()) }
    var compiledAdRules by remember { mutableStateOf(adBlockManager.compileActiveRules()) }
    val currentAdBlockEnabled by rememberUpdatedState(adBlockEnabled)
    var activeNovelChapter by remember { mutableStateOf<NovelChapterData?>(null) }
    var activeNovelToc by remember { mutableStateOf<List<com.jaben.tools.data.LegadoTocChapter>>(emptyList()) }
    var detectedNovelChapter by remember { mutableStateOf<NovelChapterData?>(null) }
    var detectedNovelToc by remember { mutableStateOf<List<com.jaben.tools.data.LegadoTocChapter>>(emptyList()) }
    var detectedNovelBookTitle by remember { mutableStateOf("") }
    LaunchedEffect(activeTabId) {
        detectedNovelChapter = null
        detectedNovelToc = emptyList()
        detectedNovelBookTitle = ""
    }
    var activeNovelBookTitle by remember { mutableStateOf("小说阅读") }
    var showNovelBookshelf by remember { mutableStateOf(false) }
    val currentCompiledAdRules by rememberUpdatedState(compiledAdRules)

    var detectedVideoUrl by remember { mutableStateOf<String?>(null) }
    var detectedVideoPosMs by remember { mutableStateOf(0L) }
    var detectedVideoTitle by remember { mutableStateOf("") }
    var detectedVideoPosterUrl by remember { mutableStateOf("") }
    var detectedVideoInViewport by remember { mutableStateOf(false) }
    var detectedVideoCenterXRatio by remember { mutableStateOf(0.5f) }
    var detectedVideoCenterYRatio by remember { mutableStateOf(0.36f) }
    var detectedVideos by remember { mutableStateOf<List<DetectedPageVideo>>(emptyList()) }
    var showVideoPickerDialog by remember { mutableStateOf(false) }
    var webContainerWidthPx by remember { mutableFloatStateOf(0f) }
    var webContainerHeightPx by remember { mutableFloatStateOf(0f) }
    var floatingBtnOffsetX by remember { mutableFloatStateOf(0f) }
    var floatingBtnOffsetY by remember { mutableFloatStateOf(0f) }
    fun upsertDetectedVideo(item: DetectedPageVideo) {
        val current = detectedVideos.toMutableList()
        val idx = current.indexOfFirst { it.url == item.url }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(
                title = item.title.ifBlank { prev.title },
                durationSec = if (item.durationSec > 0.0) item.durationSec else prev.durationSec,
                width = if (item.width > 0) item.width else prev.width,
                height = if (item.height > 0) item.height else prev.height,
                posterUrl = item.posterUrl.ifBlank { prev.posterUrl },
                posMs = if (item.posMs > 0L) item.posMs else prev.posMs,
                inViewport = item.inViewport || prev.inViewport,
                centerXRatio = item.centerXRatio,
                centerYRatio = item.centerYRatio
            )
        } else {
            current.add(item)
        }
        detectedVideos = current
    }
    var webViewBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var longPressTarget by remember { mutableStateOf<BrowserLongPressTarget?>(null) }
    var pendingDownloadReq by remember { mutableStateOf<PendingDownloadRequest?>(null) }
    var pendingDownloadName by remember { mutableStateOf("") }
    var pendingDownloadDir by remember { mutableStateOf("") }
    var pendingDownloadTreeUri by remember { mutableStateOf<Uri?>(null) }
    val downloadFolderPicker = rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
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
                .ifBlank { "自定义目录" }
            pendingDownloadTreeUri = treeUri
            pendingDownloadDir = friendly
        }
    }

    fun requestDownloadConfirmation(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long
    ) {
        val cleanMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: "application/octet-stream"
        val guessed = android.webkit.URLUtil.guessFileName(url, contentDisposition, cleanMime)
            .ifBlank { "download_${System.currentTimeMillis()}" }
        val ext = guessed.substringAfterLast('.', "").lowercase()
        val mimeLower = cleanMime.lowercase()
        val sub = when {
            mimeLower.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "ico", "tif", "tiff", "svg") ->
                OutputStorageHelper.SUB_PICTURES
            mimeLower.startsWith("video/") || ext in setOf("mp4", "mov", "mkv", "webm", "avi", "3gp", "m4v", "ts", "flv") ->
                OutputStorageHelper.SUB_VIDEOS
            mimeLower.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "amr", "aiff") ->
                OutputStorageHelper.SUB_SOUNDS
            else -> OutputStorageHelper.SUB_FILES
        }
        pendingDownloadName = guessed
        pendingDownloadDir = OutputStorageHelper.getDisplayPath(context, sub)
        pendingDownloadTreeUri = null
        pendingDownloadReq = PendingDownloadRequest(
            url = url,
            userAgent = userAgent,
            contentDisposition = contentDisposition,
            mimeType = cleanMime,
            contentLength = contentLength,
            refererUrl = urlInput.takeIf { it.startsWith("http") }
        )
    }
    val clipboardManager = LocalClipboardManager.current
    var activeBuiltInVideoUrl by remember { mutableStateOf<String?>(null) }
    var activeBuiltInVideoPageUrl by remember { mutableStateOf("") }
    var userDismissedFloatingForPage by remember { mutableStateOf(false) }
    var lastVideoPageUrl by remember { mutableStateOf("") }
    var webViewUserAgent by remember { mutableStateOf("Mozilla/5.0") }

    LaunchedEffect(Unit) {
        val subs = adBlockManager.getSubscriptions()
        val needsInitialFetch = subs.any { it.enabled && it.lastUpdatedMs == 0L }
        if (needsInitialFetch) {
            isRefreshingSubs = true
            adBlockManager.refreshAllEnabled()
            adBlockSubscriptions = adBlockManager.getSubscriptions()
            compiledAdRules = adBlockManager.compileActiveRules()
            isRefreshingSubs = false
        }
    }

    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var isLandscapeFullscreen by remember { mutableStateOf(true) }

    val hostActivity = remember(context) { context.findActivity() }

    fun setSystemBarsVisible(visible: Boolean) {
        val act = hostActivity ?: return
        val window = act.window ?: return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun exitVideoFullscreen() {
        runCatching { customViewCallback?.onCustomViewHidden() }
        customVideoView = null
        customViewCallback = null
        isLandscapeFullscreen = true
        setSystemBarsVisible(true)
        hostActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    fun navigateTo(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val target = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.bing.com/search?q=${android.net.Uri.encode(trimmed)}"
        }
        urlInput = target
        tabs = tabs.map { t -> if (t.id == activeTabId) t.copy(url = target) else t }
        hasTypedInAddress = false
        showBookmarks = false
        runCatching {
            webViewRef?.stopLoading()
            AppLogManager.log("BROWSER", "访问: $target")
            webViewRef?.loadUrl(target)
        }
        runCatching { focusManager.clearFocus() }
    }

    fun updateTabMeta(tabId: String, newTitle: String? = null, newUrl: String? = null) {
        tabs = tabs.map { t ->
            if (t.id == tabId) {
                t.copy(
                    title = newTitle?.takeIf { it.isNotBlank() } ?: t.title,
                    url = newUrl?.takeIf { it.isNotBlank() } ?: t.url
                )
            } else t
        }
    }

    fun switchToTab(tabId: String) {
        activeTabId = tabId
        val wv = tabWebViews[tabId]
        webViewRef = wv
        val tabMeta = tabs.firstOrNull { it.id == tabId }
        val rawUrl = wv?.url?.takeIf { it.isNotBlank() && it != BLANK_TAB_URL } ?: tabMeta?.url.orEmpty()
        urlInput = if (rawUrl == BLANK_TAB_URL) "" else rawUrl
        pageTitle = wv?.title?.takeIf { it.isNotBlank() } ?: tabMeta?.title.orEmpty()
        canGoBack = wv?.canGoBack() == true
        canGoForward = wv?.canGoForward() == true
        isLoading = false
        showTabsSheet = false
    }

    fun openNewTab(targetUrl: String = BLANK_TAB_URL) {
        val newId = java.util.UUID.randomUUID().toString()
        val newTab = BrowserTabState(id = newId, title = "新标签页", url = targetUrl)
        tabs = tabs + newTab
        activeTabId = newId
        urlInput = if (targetUrl == BLANK_TAB_URL) "" else targetUrl
        pageTitle = ""
        canGoBack = false
        canGoForward = false
        isLoading = targetUrl != BLANK_TAB_URL
        showTabsSheet = false
    }

    fun closeTab(tabId: String) {
        val removedWv = tabWebViews.remove(tabId)
        runCatching {
            removedWv?.tag = "destroyed"
            removedWv?.stopLoading()
            removedWv?.onPause()
            (removedWv?.parent as? android.view.ViewGroup)?.removeView(removedWv)
            removedWv?.removeAllViews()
            removedWv?.destroy()
        }
        if (tabs.size <= 1) {
            val freshId = java.util.UUID.randomUUID().toString()
            tabs = listOf(BrowserTabState(id = freshId, title = "新标签页", url = homeUrl))
            switchToTab(freshId)
        } else {
            val idx = tabs.indexOfFirst { it.id == tabId }
            val remaining = tabs.filterNot { it.id == tabId }
            tabs = remaining
            if (activeTabId == tabId) {
                val nextIdx = idx.coerceAtMost(remaining.lastIndex).coerceAtLeast(0)
                switchToTab(remaining[nextIdx].id)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val lastUrl = (tabWebViews[activeTabId]?.url ?: webViewRef?.url)?.trim().orEmpty()
            if (lastUrl.startsWith("http://") || lastUrl.startsWith("https://")) {
                browserStatePrefs.edit().putString("last_visited_url", lastUrl).apply()
            }
    if (customVideoView != null) {
                exitVideoFullscreen()
            }
            runCatching {
                tabWebViews.values.forEach { wv ->
                    runCatching {
                        wv.tag = "destroyed"
                        wv.stopLoading()
                        wv.onPause()
                        (wv.parent as? android.view.ViewGroup)?.removeView(wv)
                        wv.removeAllViews()
                        wv.destroy()
                    }
                }
                tabWebViews.clear()
                webViewRef = null
            }
        }
    }

    BackHandler(enabled = customVideoView != null || showMenuSheet || showBookmarks || canGoBack) {
        when {
            customVideoView != null -> exitVideoFullscreen()
            showMenuSheet -> showMenuSheet = false
            showBookmarks -> {
                showBookmarks = false
                focusManager.clearFocus()
            }
            else -> runCatching { webViewRef?.goBack() }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(barBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // High-contrast Via-style address bar
        Surface(
            color = barBg,
            contentColor = barFg,
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(2f)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = pillBg,
                        contentColor = barFg,
                        border = BorderStroke(1.dp, barFg.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(24.dp)
                                    .clipToBounds(),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                BasicTextField(
                                    state = addressTextState,
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                    scrollState = addressScrollState,
                                    textStyle = TextStyle(
                                        color = barFg,
                                        fontSize = 13.5.sp
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Go
                                    ),
                                    onKeyboardAction = { _ ->
                                        navigateTo(addressTextState.text.toString())
                                    },
                                    decorator = TextFieldDecorator { innerTextField ->
                                        Box(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (addressTextState.text.isEmpty()) {
                                                Text(
                                                    text = "输入网址或搜索...",
                                                    fontSize = 13.5.sp,
                                                    color = barFg.copy(alpha = 0.5f),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { focusState ->
                                            isAddressFocused = focusState.isFocused
                                            if (!focusState.isFocused) hasTypedInAddress = false
                                            if (focusState.isFocused) {
                                                showBookmarks = false
                                            }
                                        }
                                )
                            }
                            if (urlInput.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        urlInput = ""
                                        addressTextState.clearText()
                                    },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "清空",
                                        tint = barFg.copy(alpha = 0.6f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    val activeLatency = proxyState.selectedId?.let { proxyState.latencies[it] }
                    val proxyIconTint = when {
                        !proxyState.enabled -> barFg.copy(alpha = 0.72f)
                        activeLatency is ProxyLatency.Success && activeLatency.ms < 600L -> Color(0xFF22C55E)
                        activeLatency is ProxyLatency.Success -> Color(0xFFF59E0B)
                        activeLatency is ProxyLatency.Failed -> Color(0xFFEF4444)
                        else -> MaterialTheme.colorScheme.primary
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .liquidPress()
                            .combinedClickable(
                                onClick = {
                                    val next = !proxyState.enabled
                                    onToggleProxy(next)
                                    if (next) {
                                        proxyState.selectedId?.let { onTestProxyNode(it) }
                                        Toast.makeText(context, "代理已开启", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "代理已关闭", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showProxyDialog = true
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (proxyState.enabled) Icons.Rounded.Public else Icons.Outlined.Public,
                            contentDescription = "代理开关（长按配置）",
                            tint = proxyIconTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    val isCurrentBlank = tabs.firstOrNull { it.id == activeTabId }?.url == BLANK_TAB_URL
                    IconButton(
                        onClick = {
                            if (isLoading && !isCurrentBlank) {
                                runCatching { webViewRef?.stopLoading() }
                                isLoading = false
                                showLoadingOverlay = false
                                progress = 100
                            } else if (!isCurrentBlank) {
                                runCatching { webViewRef?.reload() }
                            }
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .liquidPress()
                    ) {
                        Icon(
                            imageVector = if (isLoading && !isCurrentBlank) Icons.Rounded.Close else Icons.Rounded.Refresh,
                            contentDescription = if (isLoading && !isCurrentBlank) "停止加载" else "刷新",
                            tint = barFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    val normalizedCurrent = urlInput.trim().removeSuffix("/")
                    val existingBookmark = bookmarks.firstOrNull {
                        it.url.trim().removeSuffix("/").equals(normalizedCurrent, ignoreCase = true)
                    }
                    val isBookmarked = existingBookmark != null

                    IconButton(
                        onClick = {
                            if (existingBookmark != null) {
                                onDeleteBookmark(existingBookmark.id)
                                Toast.makeText(context, "已取消收藏", Toast.LENGTH_SHORT).show()
                            } else if (urlInput.isNotBlank()) {
                                val title = pageTitle.ifBlank {
                                    urlInput.removePrefix("https://").removePrefix("http://").substringBefore("/")
                                }
                                onAddBookmark(title, urlInput)
                                Toast.makeText(context, "已收藏到书签", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .liquidPress()
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "收藏为书签",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else barFg,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                if (isLoading && progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                }
            }
        }

        // Main content area: WebView + overlaid bookmark dropdown menu
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .zIndex(0f)
                .clipToBounds()
                .onSizeChanged { size ->
                    webContainerWidthPx = size.width.toFloat()
                    webContainerHeightPx = size.height.toFloat()
                }
        ) {
            fun createTabWebView(ctx: android.content.Context, tabId: String, initialTabUrl: String): WebView {
                return WebView(ctx).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.allowFileAccess = true
                        settings.allowContentAccess = true
                        settings.loadsImagesAutomatically = true
                        settings.textZoom = 100
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.setSupportMultipleWindows(false)
                        val cleanUa = (settings.userAgentString ?: "Mozilla/5.0")
                            .replace("; wv)", ")")
                            .replace("Version/4.0 ", "")
                        settings.userAgentString = cleanUa
                        webViewUserAgent = cleanUa
                        val currentWebView = this
                        android.webkit.CookieManager.getInstance().apply {
                            setAcceptCookie(true)
                            setAcceptThirdPartyCookies(currentWebView, true)
                        }
                        addJavascriptInterface(object {
                            private fun parseRect(rectJson: String?): Triple<Boolean, Float, Float> {
                                if (rectJson.isNullOrBlank()) return Triple(false, 0.5f, 0.36f)
                                return runCatching {
                                    val o = JSONObject(rectJson)
                                    val inVp = o.optBoolean("inVp", false)
                                    val cx = o.optDouble("cx", 0.5).toFloat().coerceIn(0f, 1f)
                                    val cy = o.optDouble("cy", 0.36).toFloat().coerceIn(0f, 1f)
                                    Triple(inVp, cx, cy)
                                }.getOrElse { Triple(false, 0.5f, 0.36f) }
                            }

                            @JavascriptInterface
                            fun onVideosFound(jsonStr: String?) {
                                if (jsonStr.isNullOrBlank()) return
                                val parsed = runCatching {
                                    val arr = org.json.JSONArray(jsonStr)
                                    val list = mutableListOf<DetectedPageVideo>()
                                    for (i in 0 until arr.length()) {
                                        val o = arr.optJSONObject(i) ?: continue
                                        val u = o.optString("url", "").trim()
                                        if (!u.startsWith("http://") && !u.startsWith("https://")) continue
                                        list.add(
                                            DetectedPageVideo(
                                                url = u,
                                                title = o.optString("title", "").trim(),
                                                durationSec = o.optDouble("duration", 0.0),
                                                width = o.optInt("width", 0),
                                                height = o.optInt("height", 0),
                                                posterUrl = o.optString("poster", "").trim(),
                                                posMs = (o.optDouble("posSec", 0.0) * 1000.0).toLong().coerceAtLeast(0L),
                                                inViewport = o.optBoolean("inVp", false),
                                                centerXRatio = o.optDouble("cx", 0.5).toFloat().coerceIn(0f, 1f),
                                                centerYRatio = o.optDouble("cy", 0.36).toFloat().coerceIn(0f, 1f)
                                            )
                                        )
                                    }
                                    list
                                }.getOrNull() ?: return
                                if (parsed.isEmpty()) return
                                post {
                                    parsed.forEach { upsertDetectedVideo(it) }
                                    val first = parsed.first()
                                    if (detectedVideoUrl == null) {
                                        detectedVideoUrl = first.url
                                        detectedVideoPosMs = first.posMs
                                        if (first.title.isNotBlank()) detectedVideoTitle = first.title
                                        if (first.posterUrl.isNotBlank()) detectedVideoPosterUrl = first.posterUrl
                                        detectedVideoInViewport = first.inViewport
                                        detectedVideoCenterXRatio = first.centerXRatio
                                        detectedVideoCenterYRatio = first.centerYRatio
                                    }
                                }
                            }

                            @JavascriptInterface
                            fun onVideoFound(src: String?, posSec: Double, title: String?, poster: String?, rectJson: String? = null) {
                                val clean = src?.trim().orEmpty()
                                if (clean.startsWith("http://") || clean.startsWith("https://")) {
                                    val (inVp, cx, cy) = parseRect(rectJson)
                                    val posMs = (posSec * 1000.0).toLong().coerceAtLeast(0L)
                                    post {
                                        upsertDetectedVideo(
                                            DetectedPageVideo(
                                                url = clean,
                                                title = title?.trim().orEmpty(),
                                                posterUrl = poster?.trim().orEmpty(),
                                                posMs = posMs,
                                                inViewport = inVp,
                                                centerXRatio = cx,
                                                centerYRatio = cy
                                            )
                                        )
                                        detectedVideoUrl = clean
                                        detectedVideoPosMs = posMs
                                        if (!title.isNullOrBlank()) detectedVideoTitle = title.trim()
                                        if (!poster.isNullOrBlank()) detectedVideoPosterUrl = poster.trim()
                                        detectedVideoInViewport = inVp
                                        detectedVideoCenterXRatio = cx
                                        detectedVideoCenterYRatio = cy
                                    }
                                }
                            }

                            @JavascriptInterface
                            fun onVideoPlayRequested(src: String?, posSec: Double, title: String?, poster: String?, rectJson: String? = null) {
                                val raw = src?.trim().orEmpty()
                                val (inVp, cx, cy) = parseRect(rectJson)
                                post {
                                    val resolved = when {
                                        raw.startsWith("http://") || raw.startsWith("https://") -> raw
                                        raw.startsWith("blob:") -> detectedVideoUrl.orEmpty()
                                        else -> ""
                                    }
                                    if (resolved.startsWith("http://") || resolved.startsWith("https://")) {
                                        upsertDetectedVideo(
                                            DetectedPageVideo(
                                                url = resolved,
                                                title = title?.trim().orEmpty(),
                                                posterUrl = poster?.trim().orEmpty(),
                                                posMs = (posSec * 1000.0).toLong().coerceAtLeast(0L),
                                                inViewport = inVp,
                                                centerXRatio = cx,
                                                centerYRatio = cy
                                            )
                                        )
                                        detectedVideoUrl = resolved
                                        val posMs = (posSec * 1000.0).toLong().coerceAtLeast(0L)
                                        detectedVideoPosMs = posMs
                                        if (!title.isNullOrBlank()) detectedVideoTitle = title.trim()
                                        if (!poster.isNullOrBlank()) detectedVideoPosterUrl = poster.trim()
                                        detectedVideoInViewport = inVp
                                        detectedVideoCenterXRatio = cx
                                        detectedVideoCenterYRatio = cy
                                        if (!userDismissedFloatingForPage && activeBuiltInVideoUrl == null) {
                                            evaluateJavascript(
                                                "window.__joolsLockPause=true;document.querySelectorAll('video').forEach(function(v){try{v.pause();}catch(e){}});",
                                                null
                                            )
                                            activeBuiltInVideoPageUrl = urlInput
                                            activeBuiltInVideoUrl = resolved
                                        }
                                    }
                                }
                            }
                        }, "JoolsVideoBridge")
                        clipToOutline = true
                        setBackgroundColor(barBg.toArgb())
                        isLongClickable = true
                        isHapticFeedbackEnabled = true
                        var lastTouchX = -1f
                        var lastTouchY = -1f
                        setOnTouchListener { _, event ->
                            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                                lastTouchX = event.x
                                lastTouchY = event.y
                            }
                            false
                        }
                        setOnLongClickListener { _ ->
                            if (currentWebView.tag == "destroyed" || !currentWebView.isAttachedToWindow) {
                                return@setOnLongClickListener false
                            }
                            runCatching {
                                currentWebView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                            }
                            val hit = runCatching { currentWebView.hitTestResult }.getOrNull()
                            val hitExtra = hit?.extra?.trim().orEmpty()
                            val hitType = hit?.type ?: WebView.HitTestResult.UNKNOWN_TYPE
                            val hitLinkUrl = when (hitType) {
                                WebView.HitTestResult.SRC_ANCHOR_TYPE -> hitExtra
                                WebView.HitTestResult.EMAIL_TYPE -> if (hitExtra.startsWith("mailto:", true)) hitExtra else "mailto:$hitExtra"
                                WebView.HitTestResult.PHONE_TYPE -> if (hitExtra.startsWith("tel:", true)) hitExtra else "tel:$hitExtra"
                                WebView.HitTestResult.GEO_TYPE -> hitExtra
                                else -> ""
                            }
                            val hitImageUrl = when (hitType) {
                                WebView.HitTestResult.IMAGE_TYPE,
                                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> hitExtra
                                else -> ""
                            }
                            val pageUrlSnapshot = runCatching { currentWebView.url }.getOrNull()
                            val pageHost = runCatching { Uri.parse(pageUrlSnapshot.orEmpty()).host.orEmpty() }.getOrDefault("")
                            val xr = if (lastTouchX >= 0f) (lastTouchX / currentWebView.width.coerceAtLeast(1)).coerceIn(0f, 1f) else 0.5f
                            val yr = if (lastTouchY >= 0f) (lastTouchY / currentWebView.height.coerceAtLeast(1)).coerceIn(0f, 1f) else 0.5f
                            val handled = java.util.concurrent.atomic.AtomicBoolean(false)

                            fun buildFallbackTarget(): BrowserLongPressTarget? {
                                if (hitLinkUrl.isBlank() && hitImageUrl.isBlank()) return null
                                val fallbackSelector = when {
                                    hitImageUrl.isNotBlank() && hitImageUrl.length < 180 && !hitImageUrl.startsWith("data:") ->
                                        "img[src*=\"${hitImageUrl.substringAfterLast('/').substringBefore('?').take(60)}\"]"
                                    hitLinkUrl.isNotBlank() && hitLinkUrl.length < 180 ->
                                        "a[href*=\"${hitLinkUrl.substringAfter("://").take(60)}\"]"
                                    else -> ""
                                }
                                return BrowserLongPressTarget(
                                    linkUrl = hitLinkUrl,
                                    imageUrl = hitImageUrl,
                                    text = "",
                                    adSelector = fallbackSelector,
                                    host = pageHost,
                                    tagName = if (hitImageUrl.isNotBlank()) "IMG" else "A"
                                )
                            }

                            currentWebView.postDelayed({
                                if (currentWebView.tag != "destroyed" && handled.compareAndSet(false, true)) {
                                    buildFallbackTarget()?.let { longPressTarget = it }
                                }
                            }, 450)

                            currentWebView.post {
                                if (currentWebView.tag == "destroyed") return@post
                                runCatching {
                                    currentWebView.evaluateJavascript(buildInspectElementJs(xr, yr)) { rawJson ->
                                        if (currentWebView.tag == "destroyed") return@evaluateJavascript
                                        if (!handled.compareAndSet(false, true)) return@evaluateJavascript
                                        val parsed = parseLongPressTargetJson(rawJson, pageUrlSnapshot)
                                        val merged = when {
                                            parsed != null -> parsed.copy(
                                                linkUrl = parsed.linkUrl.ifBlank { hitLinkUrl },
                                                imageUrl = parsed.imageUrl.ifBlank { hitImageUrl },
                                                host = parsed.host.ifBlank { pageHost }
                                            )
                                            else -> buildFallbackTarget()
                                        }
                                        if (merged != null) {
                                            longPressTarget = merged
                                        }
                                    }
                                }.onFailure {
                                    if (handled.compareAndSet(false, true)) {
                                        buildFallbackTarget()?.let { longPressTarget = it }
                                    }
                                }
                            }
                            true
                        }
                        setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
                            if (!url.isNullOrBlank()) {
                                requestDownloadConfirmation(
                                    url = GitHubMirrorHelper.accelerateUrl(context, url),
                                    userAgent = userAgent,
                                    contentDisposition = contentDisposition,
                                    mimeType = mimetype,
                                    contentLength = contentLength
                                )
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): android.webkit.WebResourceResponse? {
                                val reqUrl = request?.url?.toString().orEmpty()
                                if (currentAdBlockEnabled && request != null && !request.isForMainFrame) {
                                    if (adBlockManager.shouldBlock(reqUrl, currentCompiledAdRules)) {
                                        return AdBlockManager.emptyResponse()
                                    }
                                }
                                if (reqUrl.startsWith("http://") || reqUrl.startsWith("https://")) {
                                    val pathLower = reqUrl.substringBefore('?').lowercase()
                                    if (pathLower.endsWith(".m3u8") || pathLower.endsWith(".mp4") || pathLower.endsWith(".webm")) {
                                        view?.post {
                                            upsertDetectedVideo(DetectedPageVideo(url = reqUrl))
                                            if (detectedVideoUrl == null) {
                                                detectedVideoUrl = reqUrl
                                                detectedVideoPosMs = 0L
                                            }
                                        }
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                val cleanUrl = url.orEmpty()
                                if (cleanUrl.isNotEmpty() && cleanUrl != lastVideoPageUrl) {
                                    lastVideoPageUrl = cleanUrl
                                    detectedVideoUrl = null
                                detectedNovelChapter = null
                                    detectedNovelChapter = null
                                    detectedVideos = emptyList()
                                    showVideoPickerDialog = false
                                    detectedVideoPosMs = 0L
                                    detectedVideoTitle = ""
                                    detectedVideoPosterUrl = ""
                                    userDismissedFloatingForPage = false
                                    activeBuiltInVideoUrl = null
                                    if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                                        urlInput = cleanUrl
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                    view?.postDelayed({
                                        view.evaluateJavascript(VIDEO_DETECTOR_JS, null)
                                    }, 600)
                                }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val scheme = request?.url?.scheme?.lowercase() ?: return true
                                if (scheme != "http" && scheme != "https") return true
                                return false
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                if (!url.isNullOrEmpty()) lastVideoPageUrl = url
                                detectedVideoUrl = null
                                detectedNovelChapter = null
                                detectedVideos = emptyList()
                                showVideoPickerDialog = false
                                detectedVideoPosMs = 0L
                                detectedVideoTitle = ""
                                detectedVideoPosterUrl = ""
                                userDismissedFloatingForPage = false
                                activeBuiltInVideoUrl = null
                                if (!url.isNullOrEmpty() && (url.startsWith("http://") || url.startsWith("https://"))) {
                                    urlInput = url
                                    historyItems = historyManager.recordVisit(view?.title.orEmpty(), url)
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                if (currentAdBlockEnabled) {
                                    view?.evaluateJavascript(AdBlockManager.COSMETIC_JS, null)
                                }
                                val duvhHost = runCatching { Uri.parse(url.orEmpty()).host.orEmpty() }.getOrDefault("")
                                val duvhBlockedJs = adBlockManager.buildApplyBlockedSelectorsJs(duvhHost)
                                if (duvhBlockedJs.isNotEmpty()) {
                                    view?.evaluateJavascript(duvhBlockedJs, null)
                                }
                                view?.evaluateJavascript(VIDEO_DETECTOR_JS, null)
                            }

                            override fun onPageCommitVisible(view: WebView?, url: String?) {
                                showLoadingOverlay = false
                                val host = runCatching { Uri.parse(url.orEmpty()).host.orEmpty() }.getOrDefault("")
                                val blockedJs = adBlockManager.buildApplyBlockedSelectorsJs(host)
                                if (blockedJs.isNotEmpty()) {
                                    view?.evaluateJavascript(blockedJs, null)
                                }
                                view?.evaluateJavascript(VIDEO_DETECTOR_JS, null)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                showLoadingOverlay = false
                                if (!url.isNullOrEmpty() && (url.startsWith("http://") || url.startsWith("https://"))) {
                                    updateTabMeta(tabId, newTitle = view?.title, newUrl = url)
                                    if (currentActiveTabId == tabId) {
                                        urlInput = url
                                        browserStatePrefs.edit().putString("last_visited_url", url).apply()
                                    }
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                val finishedHost = runCatching { Uri.parse(url.orEmpty()).host.orEmpty() }.getOrDefault("")
                                val finishedBlockedJs = adBlockManager.buildApplyBlockedSelectorsJs(finishedHost)
                                if (finishedBlockedJs.isNotEmpty()) {
                                    view?.evaluateJavascript(finishedBlockedJs, null)
                                }
                                if (currentActiveTabId == tabId && !url.isNullOrEmpty() && (url.startsWith("http://") || url.startsWith("https://"))) {
                                    view?.evaluateJavascript(NovelReaderManager.EXTRACT_NOVEL_JS) { raw ->
                                        val ch = NovelReaderManager.parseExtractedJson(raw)
                                        val isNovelSite = ch != null && (
                                            ch.prevUrl != null ||
                                            ch.nextUrl != null ||
                                            ch.tocUrl != null ||
                                            Regex("^第?\\s*[\\d零一二三四五六七八九十百千万两]+\\s*[章节回话]").containsMatchIn(ch.title) ||
                                            ch.paragraphs.sumOf { it.length } >= 600
                                        )
                                        if (isNovelSite && ch != null) {
                                            detectedNovelBookTitle = NovelReaderManager.parseBookTitleFromJson(raw)
                                            detectedNovelToc = NovelReaderManager.parseInlineTocFromJson(raw)
                                            detectedNovelChapter = ch
                                        } else {
                                            detectedNovelChapter = null
                                            detectedNovelToc = emptyList()
                                        }
                                    }
                                } else if (currentActiveTabId == tabId) {
                                    detectedNovelChapter = null
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    isLoading = false
                                    showLoadingOverlay = false
                                    AppLogManager.log("BROWSER", "加载失败: ${error?.description} (${error?.errorCode})")
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                AppLogManager.log("BROWSER", "WebView渲染进程异常退出，已拦截防闪退")
                                view?.post {
                                    runCatching {
                                        view.tag = "destroyed"
                                        tabWebViews.entries.removeAll { it.value === view }
                                        (view.parent as? android.view.ViewGroup)?.removeView(view)
                                        view.removeAllViews()
                                        view.destroy()
                                        if (webViewRef === view) {
                                            webViewRef = null
                                        }
                                    }
                                    Toast.makeText(context, "网页渲染进程已重置，请刷新页面", Toast.LENGTH_SHORT).show()
                                }
                                return true
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                                if (newProgress >= 75) showLoadingOverlay = false
                                if (newProgress >= 100) isLoading = false
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view == null) return
                                if (customVideoView != null) {
                                    callback?.onCustomViewHidden()
                                    return
                                }
                                customVideoView = view
                                customViewCallback = callback
                                isLandscapeFullscreen = true
                                hostActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                setSystemBarsVisible(false)
                            }

                            override fun onHideCustomView() {
                                exitVideoFullscreen()
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                return super.onCreateWindow(view, isDialog, isUserGesture, resultMsg)
                            }

                            override fun onJsAlert(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                return super.onJsAlert(view, url, message, result)
                            }

                            override fun onJsConfirm(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                return super.onJsConfirm(view, url, message, result)
                            }

                            override fun onJsPrompt(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                defaultValue: String?,
                                result: JsPromptResult?
                            ): Boolean {
                                return super.onJsPrompt(view, url, message, defaultValue, result)
                            }
                        }

                        if (initialTabUrl != BLANK_TAB_URL) {
                            AppLogManager.log("BROWSER", "初始化WebView并加载页面: $initialTabUrl")
                            loadUrl(initialTabUrl)
                        }
                    }
            }

            AndroidView(
                factory = { ctx ->
                    android.widget.FrameLayout(ctx).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { container ->
                    val currentTab = tabs.firstOrNull { it.id == activeTabId } ?: return@AndroidView
                    val targetWv = tabWebViews.getOrPut(currentTab.id) {
                        createTabWebView(container.context, currentTab.id, currentTab.url).also { wv ->
                            container.addView(
                                wv,
                                android.widget.FrameLayout.LayoutParams(
                                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    }
                    if (targetWv.parent !== container) {
                        (targetWv.parent as? android.view.ViewGroup)?.removeView(targetWv)
                        container.addView(
                            targetWv,
                            android.widget.FrameLayout.LayoutParams(
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                    for (i in 0 until container.childCount) {
                        val child = container.getChildAt(i)
                        child.visibility = if (child === targetWv) android.view.View.VISIBLE else android.view.View.GONE
                    }
                    if (webViewRef !== targetWv) {
                        container.post { webViewRef = targetWv }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        val p = coords.positionInRoot()
                        webViewBoundsInRoot = Rect(
                            p.x,
                            p.y,
                            p.x + coords.size.width.toFloat(),
                            p.y + coords.size.height.toFloat()
                        )
                    }
            )

            // Clean Blank Page (New Tab) with Browser Icon + Input Box
            val isBlankTab = tabs.firstOrNull { it.id == activeTabId }?.url == BLANK_TAB_URL
            if (isBlankTab) {
                var blankInput by remember(activeTabId) { mutableStateOf("") }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Light Browser",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        androidx.compose.material3.OutlinedTextField(
                            value = blankInput,
                            onValueChange = { blankInput = it },
                            placeholder = { Text("搜索或输入网址", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                if (blankInput.isNotBlank()) {
                                    androidx.compose.material3.IconButton(
                                        onClick = { navigateTo(blankInput) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = "前往"
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(26.dp),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                imeAction = androidx.compose.ui.text.input.ImeAction.Go
                            ),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                onGo = { navigateTo(blankInput) }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Themed loading animation page while WebView prepares first paint
            androidx.compose.animation.AnimatedVisibility(
                visible = showLoadingOverlay && !isBlankTab,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(260))
            ) {
                val infiniteTransition = rememberInfiniteTransition(label = "browserSplash")
                val pulseScale by infiniteTransition.animateFloat(
                    initialValue = 0.92f,
                    targetValue = 1.08f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulseScale"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .size(76.dp)
                                .graphicsLayer {
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Text(
                            text = "正在加载页面...",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = barFg
                        )
                    }
                }
            }

            // Scrim to dismiss bookmark menu when tapping outside
            androidx.compose.animation.AnimatedVisibility(
                visible = showBookmarks,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            showBookmarks = false
                            focusManager.clearFocus()
                        }
                )
            }

            // Floating novel reading mode trigger (auto-shown when novel page is detected)
            androidx.compose.animation.AnimatedVisibility(
                visible = detectedNovelChapter != null && !showBookmarks,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 14.dp,
                        bottom = if (detectedVideoUrl != null || detectedVideos.isNotEmpty()) 70.dp else 14.dp
                    )
                    .zIndex(2f)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .clickable {
                            detectedNovelChapter?.let { ch ->
                                activeNovelBookTitle = detectedNovelBookTitle
                                activeNovelToc = detectedNovelToc
                                activeNovelChapter = ch
                            }
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MenuBook,
                            contentDescription = "阅读模式",
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "阅读模式",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Floating built-in video player trigger (draggable, supports multi-video picker)
            androidx.compose.animation.AnimatedVisibility(
                visible = (detectedVideoUrl != null || detectedVideos.isNotEmpty()) && !showBookmarks,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 14.dp)
                    .offset { IntOffset(floatingBtnOffsetX.roundToInt(), floatingBtnOffsetY.roundToInt()) }
                    .zIndex(2f)
            ) {
                val density = LocalDensity.current
                val btnEdgePx = with(density) { 46.dp.toPx() }
                val marginPx = with(density) { 20.dp.toPx() }
                Box(contentAlignment = Alignment.TopEnd) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .pointerInput(webContainerWidthPx, webContainerHeightPx) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val minX = -(webContainerWidthPx - btnEdgePx - marginPx).coerceAtLeast(0f)
                                    val minY = -(webContainerHeightPx - btnEdgePx - marginPx).coerceAtLeast(0f)
                                    floatingBtnOffsetX = (floatingBtnOffsetX + dragAmount.x).coerceIn(minX, 0f)
                                    floatingBtnOffsetY = (floatingBtnOffsetY + dragAmount.y).coerceIn(minY, 0f)
                                }
                            }
                            .clickable {
                                if (detectedVideos.size > 1) {
                                    showVideoPickerDialog = true
                                } else {
                                    val target = detectedVideos.firstOrNull()
                                    val vUrl = target?.url ?: detectedVideoUrl ?: return@clickable
                                    if (target != null) {
                                        detectedVideoUrl = target.url
                                        if (target.title.isNotBlank()) detectedVideoTitle = target.title
                                        if (target.posterUrl.isNotBlank()) detectedVideoPosterUrl = target.posterUrl
                                        detectedVideoPosMs = target.posMs
                                        detectedVideoInViewport = target.inViewport
                                        detectedVideoCenterXRatio = target.centerXRatio
                                        detectedVideoCenterYRatio = target.centerYRatio
                                    }
                                    runCatching {
                                        webViewRef?.evaluateJavascript(
                                            "window.__joolsLockPause=true;document.querySelectorAll('video').forEach(function(v){try{v.pause();}catch(e){}});",
                                            null
                                        )
                                    }
                                    activeBuiltInVideoPageUrl = urlInput
                                    activeBuiltInVideoUrl = vUrl
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircle,
                                contentDescription = "内置播放器",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    if (detectedVideos.size > 1) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.error,
                            contentColor = Color.White,
                            modifier = Modifier.size(18.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${detectedVideos.size.coerceAtMost(99)}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Live bookmark & history keyword suggestions when typing in address bar
            val matchedBookmarks = remember(urlInput, hasTypedInAddress, isAddressFocused, bookmarks) {
                if (isAddressFocused && hasTypedInAddress && urlInput.isNotBlank()) {
                    val q = urlInput.trim().lowercase()
                    bookmarks.filter {
                        it.name.lowercase().contains(q) || it.url.lowercase().contains(q)
                    }.take(4)
                } else {
                    emptyList()
                }
            }
            val matchedHistory = remember(urlInput, hasTypedInAddress, isAddressFocused, historyItems) {
                if (isAddressFocused && hasTypedInAddress && urlInput.isNotBlank()) {
                    historyManager.search(urlInput).take(6)
                } else {
                    emptyList()
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = matchedBookmarks.isNotEmpty() || matchedHistory.isNotEmpty(),
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(120)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(3f)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = menuBg,
                    contentColor = barFg,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .isolatedVerticalBounce()
                            .heightIn(max = 280.dp)
                    ) {
                        itemsIndexed(matchedBookmarks, key = { _, b -> "bm_${b.id}" }) { _, bItem ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        hasTypedInAddress = false
                                        navigateTo(bItem.url)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = Color(0xFFFF9800),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bItem.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = bItem.url,
                                        fontSize = 11.sp,
                                        color = barFg.copy(alpha = 0.55f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        itemsIndexed(matchedHistory, key = { _, h -> "his_${h.id}" }) { _, hItem ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        hasTypedInAddress = false
                                        navigateTo(hItem.url)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = barFg.copy(alpha = 0.65f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = hItem.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = hItem.url,
                                        fontSize = 11.sp,
                                        color = barFg.copy(alpha = 0.55f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Smooth Bookmark Dropdown Menu right below the address bar
            androidx.compose.animation.AnimatedVisibility(
                visible = showBookmarks,
                enter = fadeIn(tween(180)) + expandVertically(
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMedium
                    ),
                    expandFrom = Alignment.Top
                ),
                exit = fadeOut(tween(140)) + shrinkVertically(
                    animationSpec = tween(160),
                    shrinkTowards = Alignment.Top
                )
            ) {
                BookmarkDropdownPanel(
                    bookmarks = bookmarks,
                    homeUrl = homeUrl,
                    panelBg = menuBg,
                    panelFg = barFg,
                    onSelectBookmark = { navigateTo(it.url) },
                    onSetHome = { item ->
                        onSetHomeUrl(item.url)
                        Toast.makeText(context, "已设为主页", Toast.LENGTH_SHORT).show()
                    },
                    onEditBookmark = { editingBookmark = it },
                    onMoveBookmark = onMoveBookmark,
                    onAddClick = { showAddDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = downloadStartedBanner != null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .zIndex(6f)
            ) {
                if (downloadStartedBanner != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "已开始下载",
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = {
                                    downloadStartedBanner = null
                                    onOpenDownloader()
                                }
                            ) {
                                Text(
                                    text = "点击查看",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.inversePrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = undoBlockedBanner != null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .zIndex(5f)
            ) {
                val bannerItem = undoBlockedBanner
                if (bannerItem != null) {
                    var bannerDragX by remember(bannerItem) { mutableFloatStateOf(0f) }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset { IntOffset(bannerDragX.roundToInt(), 0) }
                            .graphicsLayer {
                                alpha = (1f - abs(bannerDragX) / 360f).coerceIn(0.25f, 1f)
                            }
                            .pointerInput(bannerItem) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (abs(bannerDragX) > 110f) {
                                            undoBlockedBanner = null
                                        } else {
                                            bannerDragX = 0f
                                        }
                                    },
                                    onDragCancel = { bannerDragX = 0f }
                                ) { change, dragAmount ->
                                    change.consume()
                                    bannerDragX += dragAmount
                                }
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "已屏蔽该则广告",
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = {
                                    val (bHost, bSel) = bannerItem
                                    undoBlockedBanner = null
                                    if (bHost.isNotBlank()) {
                                        adBlockManager.removeBlockedSelector(bHost, bSel)
                                        blockedRecordsVersion++
                                    }
                                    val restoreJs = adBlockManager.buildRestoreSelectorJs(bHost, bSel)
                                    webViewRef?.evaluateJavascript(restoreJs, null)
                                    Toast.makeText(context, "已撤销屏蔽", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text(
                                    text = "撤销",
                                    color = MaterialTheme.colorScheme.inversePrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Minimal Via-style bottom toolbar
        Surface(
            color = barBg,
            contentColor = barFg,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .zIndex(2f)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { runCatching { webViewRef?.goBack() } },
                    enabled = canGoBack,
                    modifier = Modifier.liquidPress()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "后退",
                        tint = if (canGoBack) barFg else barFg.copy(alpha = 0.3f),
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(
                    onClick = { runCatching { webViewRef?.goForward() } },
                    enabled = canGoForward,
                    modifier = Modifier.liquidPress()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "前进",
                        tint = if (canGoForward) barFg else barFg.copy(alpha = 0.3f),
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(
                    onClick = { navigateTo(homeUrl) },
                    modifier = Modifier.liquidPress()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = "主页",
                        tint = barFg,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(
                    onClick = { showTabsSheet = true },
                    modifier = Modifier.liquidPress()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(20.dp)
                            .border(1.7.dp, barFg, RoundedCornerShape(5.dp))
                    ) {
                        Text(
                            text = tabs.size.toString(),
                            color = barFg,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                val activeDownloadCount = downloadItems.count { it.status == DownloadStatus.DOWNLOADING }
                Box(contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = { showMenuSheet = true },
                        modifier = Modifier.liquidPress()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "菜单",
                            tint = if (activeDownloadCount > 0) MaterialTheme.colorScheme.primary else barFg,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    if (activeDownloadCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                IconButton(
                    onClick = onExit,
                    modifier = Modifier.liquidPress()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "退出浏览器",
                        tint = barFg,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }

    if (showDownloadsDialog) {
        val activeRootLabel = OutputStorageHelper.getDisplayPath(context, "").trimEnd('/')
        AlertDialog(
            onDismissRequest = { showDownloadsDialog = false },
            title = {
                Column {
                    Text("下载管理", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "保存目录: $activeRootLabel/<分类>",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            text = {
                if (downloadItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "暂无下载记录",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        downloadItems.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilePreviewThumbnail(
                                            fileName = item.fileName,
                                            localUri = item.savedUri,
                                            size = 36.dp,
                                            cornerRadius = 8.dp,
                                            isFailed = item.status == DownloadStatus.FAILED
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.fileName,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val statusText = when (item.status) {
                                                DownloadStatus.DOWNLOADING -> {
                                                    if (item.totalBytes > 0L) {
                                                        "${formatDlBytes(item.downloadedBytes)} / ${formatDlBytes(item.totalBytes)}"
                                                    } else {
                                                        "已下载 ${formatDlBytes(item.downloadedBytes)}"
                                                    }
                                                }
                                                DownloadStatus.COMPLETED -> "${item.subFolder} · ${formatDlBytes(item.downloadedBytes)}"
                                                DownloadStatus.FAILED -> "失败: ${item.errorMessage ?: "未知错误"}"
                                                DownloadStatus.PAUSED -> "已暂停"
                                                DownloadStatus.CANCELLED -> "已取消"
                                            }
                                            Text(
                                                text = statusText,
                                                fontSize = 11.5.sp,
                                                color = if (item.status == DownloadStatus.FAILED) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        if (item.status == DownloadStatus.DOWNLOADING) {
                                            IconButton(
                                                onClick = { onCancelDownload(item.id) },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "取消",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else {
                                            if (item.status == DownloadStatus.COMPLETED && item.savedUri != null) {
                                                IconButton(
                                                    onClick = {
                                                        val uri = Uri.parse(item.savedUri)
                                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                            type = item.mimeType
                                                            putExtra(Intent.EXTRA_STREAM, uri)
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        context.startActivity(Intent.createChooser(shareIntent, "分享文件"))
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Share,
                                                        contentDescription = "分享",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { onRemoveDownload(item.id) },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "删除记录",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (item.status == DownloadStatus.DOWNLOADING) {
                                        if (item.totalBytes > 0L) {
                                            LinearProgressIndicator(
                                                progress = { (item.downloadedBytes.toFloat() / item.totalBytes).coerceIn(0f, 1f) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(3.dp)
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(3.dp)
                                            )
                                        }
                                    } else if (item.status == DownloadStatus.COMPLETED && item.savedUri != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    runCatching {
                                                        val uri = Uri.parse(item.savedUri)
                                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                            setDataAndType(uri, item.mimeType)
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        context.startActivity(viewIntent)
                                                    }.onFailure {
                                                        Toast.makeText(context, "无法打开该文件", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            ) {
                                                Text("打开文件", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDownloadsDialog = false }) {
                    Text("关闭")
                }
            },
            dismissButton = {
                if (downloadItems.any { it.status != DownloadStatus.DOWNLOADING }) {
                    TextButton(onClick = onClearFinishedDownloads) {
                        Text("清空已完成")
                    }
                }
            }
        )
    }

    if (showProxyDialog) {
        AlertDialog(
            onDismissRequest = { showProxyDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("网络代理", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = proxyState.statusMessage,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = proxyState.enabled,
                        onCheckedChange = { next ->
                            onToggleProxy(next)
                            if (next) {
                                proxyState.selectedId?.let { onTestProxyNode(it) }
                            }
                        }
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    proxyState.nodes.forEach { node ->
                        val isSelected = node.id == proxyState.selectedId
                        val lat = proxyState.latencies[node.id]
                        val (latText, latColor) = when (lat) {
                            is ProxyLatency.Testing -> "测速中..." to MaterialTheme.colorScheme.primary
                            is ProxyLatency.Success -> "${lat.ms} ms" to (if (lat.ms < 600L) Color(0xFF22C55E) else Color(0xFFF59E0B))
                            is ProxyLatency.Failed -> "不可用" to Color(0xFFEF4444)
                            null -> "未测速" to MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectProxy(node.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { onSelectProxy(node.id) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = node.name,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = node.summary()
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = latText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = latColor
                                )
                                IconButton(
                                    onClick = { onTestProxyNode(node.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Speed,
                                        contentDescription = "测速",
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProxyDialog = false }) {
                    Text("完成")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onTestAllProxies,
                    enabled = !proxyState.isTestingAll
                ) {
                    Text(if (proxyState.isTestingAll) "测速中..." else "全部测速")
                }
            }
        )
    }

    if (showAddDialog) {
        BookmarkEditDialog(
            title = "添加书签",
            initialName = "",
            initialUrl = "",
            onDismiss = { showAddDialog = false },
            onDelete = null,
            onSave = { name, url ->
                onAddBookmark(name, url)
                showAddDialog = false
            }
        )
    }

    editingBookmark?.let { target ->
        BookmarkEditDialog(
            title = "编辑书签",
            initialName = target.name,
            initialUrl = target.url,
            onDismiss = { editingBookmark = null },
            onDelete = {
                onDeleteBookmark(target.id)
                editingBookmark = null
            },
            onSave = { name, url ->
                onUpdateBookmark(target.id, name, url)
                editingBookmark = null
            }
        )
    }

    if (showTabsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTabsSheet = false },
            containerColor = menuBg,
            contentColor = barFg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "标签页 (${tabs.size})",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { openNewTab(BLANK_TAB_URL) }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("新建标签页", fontSize = 13.sp)
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .isolatedVerticalBounce()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(tabs, key = { _, t -> t.id }) { _, tab ->
                        val isActive = tab.id == activeTabId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            else barFg.copy(alpha = 0.06f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { switchToTab(tab.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tab.title.ifBlank { "新标签页" },
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isActive) MaterialTheme.colorScheme.primary else barFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (tab.url == BLANK_TAB_URL) "空白页" else tab.url,
                                        fontSize = 11.sp,
                                        color = barFg.copy(alpha = 0.6f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { closeTab(tab.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "关闭标签页",
                                        tint = barFg.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    if (showMenuSheet) {
        val activeDownloadCount = downloadItems.count { it.status == DownloadStatus.DOWNLOADING }
        ModalBottomSheet(
            onDismissRequest = { showMenuSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Row 1 (4 columns: 下载管理, 屏蔽广告, 预留空位 x2)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1. 下载管理
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMenuSheet = false
                                if (proxyManager != null) {
                                    showDownloadsOverlay = true
                                } else {
                                    onOpenDownloader()
                                }
                            }
                            .padding(vertical = 10.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "下载管理",
                                        tint = if (activeDownloadCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            if (activeDownloadCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "下载管理",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 2. 屏蔽广告（点击开关，长按管理订阅与域名）
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = {
                                    val next = !adBlockEnabled
                                    adBlockEnabled = next
                                    adBlockManager.setEnabled(next)
                                    Toast.makeText(
                                        context,
                                        if (next) "已开启广告屏蔽" else "已关闭广告屏蔽",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    runCatching {
                                        webViewRef?.clearCache(true)
                                        if (!next) {
                                            webViewRef?.evaluateJavascript(
                                                "document.getElementById('jools-adblock-style')?.remove();",
                                                null
                                            )
                                        }
                                        webViewRef?.reload()
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showMenuSheet = false
                                    showAdBlockRulesDialog = true
                                }
                            )
                            .padding(vertical = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (adBlockEnabled) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Block,
                                    contentDescription = "屏蔽广告",
                                    tint = if (adBlockEnabled) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (adBlockEnabled) "屏蔽广告·开" else "屏蔽广告·关",
                            fontSize = 12.sp,
                            color = if (adBlockEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 3. 历史记录
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMenuSheet = false
                                isHistoryMultiSelect = false
                                selectedHistoryIds = emptySet()
                                historyItems = historyManager.getHistory()
                                showHistoryDialog = true
                            }
                            .padding(vertical = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = "历史记录",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "历史记录",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 4. 阅读模式（点击进入阅读，长按进入书架）
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = {
                                    showMenuSheet = false
                                    val wv = webViewRef
                                    val isBlankTab = tabs.firstOrNull { it.id == activeTabId }?.url == BLANK_TAB_URL
                                    if (wv == null || isBlankTab) {
                                        Toast.makeText(context, "请先打开小说章节网页", Toast.LENGTH_SHORT).show()
                                        return@combinedClickable
                                    }
                                    wv.evaluateJavascript(NovelReaderManager.EXTRACT_NOVEL_JS) { raw ->
                                        val chapter = NovelReaderManager.parseExtractedJson(raw)
                                        if (chapter != null) {
                                            activeNovelBookTitle = NovelReaderManager.parseBookTitleFromJson(raw)
                                            activeNovelToc = NovelReaderManager.parseInlineTocFromJson(raw)
                                            activeNovelChapter = chapter
                                        } else {
                                            Toast.makeText(context, "当前页面未检测到小说正文（长按可打开书架）", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onLongClick = {
                                    showMenuSheet = false
                                    activeNovelChapter = null; onOpenNovelBookshelf()
                                }
                            )
                            .padding(vertical = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MenuBook,
                                    contentDescription = "阅读模式",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "阅读模式",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Row 2
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMenuSheet = false
                                extractedCookiesText = null
                                showDevToolsDialog = true
                            }
                            .padding(vertical = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Code,
                                    contentDescription = "开发者工具",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "开发者工具",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // 书签
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMenuSheet = false
                                showBookmarksDialog = true
                            }
                            .padding(vertical = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmarks,
                                    contentDescription = "书签",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "书签",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // 设为主页
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMenuSheet = false
                                val curUrl = tabs.firstOrNull { it.id == activeTabId }?.url.orEmpty().trim()
                                if (curUrl.isNotBlank() && curUrl != BLANK_TAB_URL && (curUrl.startsWith("http://") || curUrl.startsWith("https://"))) {
                                    onSetHomeUrl(curUrl)
                                    Toast.makeText(context, "已将当前页设为默认主页", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "请先打开要设为主页的网页", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(vertical = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Home,
                                    contentDescription = "设为主页",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "设为主页",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    if (showBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "书签 (${bookmarks.size})",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            showBookmarksDialog = false
                            val curTab = tabs.firstOrNull { it.id == activeTabId }
                            val curUrl = curTab?.url.orEmpty()
                            if (curUrl.isNotBlank() && curUrl != BLANK_TAB_URL) {
                                onAddBookmark(curTab?.title.orEmpty().ifBlank { curUrl }, curUrl)
                                Toast.makeText(context, "已收藏当前网页", Toast.LENGTH_SHORT).show()
                            } else {
                                showAddDialog = true
                            }
                        }
                    ) {
                        Text(if (tabs.firstOrNull { it.id == activeTabId }?.url.let { !it.isNullOrBlank() && it != BLANK_TAB_URL }) "收藏当前页" else "添加书签")
                    }
                }
            },
            text = {
                if (bookmarks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("暂无书签", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .isolatedVerticalBounce()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(bookmarks, key = { _, item -> item.id }) { _, bItem ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showBookmarksDialog = false
                                        navigateTo(bItem.url)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bItem.name.ifBlank { bItem.url },
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = bItem.url,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val isCurrentHome = bItem.url.trim().removeSuffix("/")
                                        .equals(homeUrl.trim().removeSuffix("/"), ignoreCase = true)
                                    IconButton(
                                        onClick = {
                                            onSetHomeUrl(bItem.url)
                                            Toast.makeText(context, "已设为默认主页", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isCurrentHome) Icons.Rounded.Home else Icons.Outlined.Home,
                                            contentDescription = "设为主页",
                                            tint = if (isCurrentHome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            showBookmarksDialog = false
                                            editingBookmark = bItem
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "编辑",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteBookmark(bItem.id) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "删除",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarksDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }

    if (showDownloadsOverlay && proxyManager != null) {
        androidx.activity.compose.BackHandler(enabled = true) {
            showDownloadsOverlay = false
        }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            DownloaderScreen(
                proxyManager = proxyManager,
                onOpenInBrowser = { targetUrl ->
                    showDownloadsOverlay = false
                    navigateTo(targetUrl)
                },
                onBack = { showDownloadsOverlay = false }
            )
        }
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = {
                showHistoryDialog = false
                isHistoryMultiSelect = false
                selectedHistoryIds = emptySet()
            },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isHistoryMultiSelect) "已选 ${selectedHistoryIds.size} 条" else "历史记录 (14天)",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (isHistoryMultiSelect) {
                        TextButton(
                            enabled = selectedHistoryIds.isNotEmpty(),
                            onClick = {
                                historyItems = historyManager.deleteItems(selectedHistoryIds)
                                isHistoryMultiSelect = false
                                selectedHistoryIds = emptySet()
                            }
                        ) {
                            Text("删除所选", color = MaterialTheme.colorScheme.error)
                        }
                    } else if (historyItems.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                historyItems = historyManager.clearAll()
                                Toast.makeText(context, "已清空历史记录", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("全部删除", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            text = {
                if (historyItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("暂无历史记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .isolatedVerticalBounce()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(historyItems, key = { _, item -> item.id }) { _, hItem ->
                            val isSelected = hItem.id in selectedHistoryIds
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .combinedClickable(
                                        onClick = {
                                            if (isHistoryMultiSelect) {
                                                selectedHistoryIds = if (isSelected) {
                                                    selectedHistoryIds - hItem.id
                                                } else {
                                                    selectedHistoryIds + hItem.id
                                                }
                                            } else {
                                                showHistoryDialog = false
                                                navigateTo(hItem.url)
                                            }
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            isHistoryMultiSelect = true
                                            selectedHistoryIds = selectedHistoryIds + hItem.id
                                        }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isHistoryMultiSelect) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { checked ->
                                                selectedHistoryIds = if (checked) {
                                                    selectedHistoryIds + hItem.id
                                                } else {
                                                    selectedHistoryIds - hItem.id
                                                }
                                            }
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = hItem.title,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val timeStr = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getDefault() }
                                            .format(Date(hItem.visitedAtMs))
                                        Text(
                                            text = "$timeStr · ${hItem.url}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!isHistoryMultiSelect) {
                                        IconButton(
                                            onClick = {
                                                historyItems = historyManager.deleteItem(hItem.id)
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "删除记录",
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isHistoryMultiSelect) {
                            isHistoryMultiSelect = false
                            selectedHistoryIds = emptySet()
                        } else {
                            showHistoryDialog = false
                        }
                    }
                ) {
                    Text(if (isHistoryMultiSelect) "取消多选" else "关闭")
                }
            }
        )
    }

    if (showDevToolsDialog) {
        val currentPageUrl = webViewRef?.url?.takeIf { it.startsWith("http") } ?: urlInput
        AlertDialog(
            onDismissRequest = { showDevToolsDialog = false },
            title = { Text("开发者工具", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val raw = runCatching {
                                    CookieManager.getInstance().getCookie(currentPageUrl).orEmpty()
                                }.getOrDefault("")
                                if (raw.isNotBlank()) {
                                    extractedCookiesText = raw
                                } else {
                                    webViewRef?.evaluateJavascript("document.cookie") { jsRes ->
                                        val cleaned = jsRes?.trim('"')?.replace("\\\"", "\"") ?: ""
                                        extractedCookiesText = cleaned.ifBlank { "(当前页面暂无 Cookies)" }
                                    } ?: run {
                                        extractedCookiesText = "(当前页面暂无 Cookies)"
                                    }
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("提取当前网页 Cookies", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text("包含 Cookie 键值并支持一键复制", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }

                    val cookieResult = extractedCookiesText
                    if (cookieResult != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = cookieResult,
                                    fontSize = 11.5.sp,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 200.dp)
                                        .isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState())
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(cookieResult))
                                            Toast.makeText(context, "已复制 Cookies", Toast.LENGTH_SHORT).show()
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text("复制 Cookies", fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDevToolsDialog = false }) {
                    Text("关闭", maxLines = 1)
                }
            }
        )
    }

    if (showAdBlockRulesDialog) {
        AlertDialog(
            onDismissRequest = { showAdBlockRulesDialog = false },
            title = { Text("广告屏蔽订阅与规则", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val blockedRecords = remember(blockedRecordsVersion, showAdBlockRulesDialog) {
                        adBlockManager.getAllBlockedSelectors().flatMap { (h, list) ->
                            list.map { sel -> h to sel }
                        }
                    }
                    TabRow(selectedTabIndex = adBlockDialogTab.coerceIn(0, 2)) {
                        Tab(
                            selected = adBlockDialogTab == 0,
                            onClick = { adBlockDialogTab = 0 },
                            text = { Text("订阅 (${adBlockSubscriptions.size})", fontSize = 12.sp, maxLines = 1) }
                        )
                        Tab(
                            selected = adBlockDialogTab == 1,
                            onClick = { adBlockDialogTab = 1 },
                            text = { Text("域名 (${customDomains.size})", fontSize = 12.sp, maxLines = 1) }
                        )
                        Tab(
                            selected = adBlockDialogTab == 2,
                            onClick = { adBlockDialogTab = 2 },
                            text = { Text("记录 (${blockedRecords.size})", fontSize = 12.sp, maxLines = 1) }
                        )
                    }

                    if (adBlockDialogTab == 0) {
                        OutlinedTextField(
                            value = newSubNameInput,
                            onValueChange = { newSubNameInput = it },
                            placeholder = { Text("订阅名称（可选）", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newSubUrlInput,
                                onValueChange = { newSubUrlInput = it },
                                placeholder = { Text("订阅链接 https://...", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = {
                                    val urlStr = newSubUrlInput.trim()
                                    if (urlStr.startsWith("http://") || urlStr.startsWith("https://")) {
                                        val updated = adBlockManager.addSubscription(newSubNameInput, urlStr)
                                        adBlockSubscriptions = updated
                                        newSubNameInput = ""
                                        newSubUrlInput = ""
                                        val added = updated.lastOrNull { it.url.equals(urlStr, ignoreCase = true) }
                                        if (added != null) {
                                            coroutineScope.launch {
                                                isRefreshingSubs = true
                                                adBlockManager.refreshSubscription(added.id)
                                                adBlockSubscriptions = adBlockManager.getSubscriptions()
                                                compiledAdRules = adBlockManager.compileActiveRules()
                                                isRefreshingSubs = false
                                            }
                                        }
                                    } else {
                                        Toast.makeText(context, "请输入有效订阅链接", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Text("添加")
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .isolatedVerticalBounce()
                                .heightIn(max = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(adBlockSubscriptions, key = { _, s -> s.id }) { _, sub ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = sub.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val timeText = if (sub.lastUpdatedMs > 0L) {
                                                SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getDefault() }.format(Date(sub.lastUpdatedMs))
                                            } else {
                                                "未更新(内置基础)"
                                            }
                                            Text(
                                                text = "${sub.ruleCount} 条 · $timeText",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    isRefreshingSubs = true
                                                    val res = adBlockManager.refreshSubscription(sub.id)
                                                    adBlockSubscriptions = adBlockManager.getSubscriptions()
                                                    compiledAdRules = adBlockManager.compileActiveRules()
                                                    isRefreshingSubs = false
                                                    Toast.makeText(
                                                        context,
                                                        if (res.isSuccess) "更新成功" else "更新失败",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "更新订阅",
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        if (!sub.isBuiltIn) {
                                            IconButton(
                                                onClick = {
                                                    adBlockSubscriptions = adBlockManager.removeSubscription(sub.id)
                                                    compiledAdRules = adBlockManager.compileActiveRules()
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "删除订阅",
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = sub.enabled,
                                            onCheckedChange = { checked ->
                                                adBlockSubscriptions = adBlockManager.toggleSubscription(sub.id, checked)
                                                compiledAdRules = adBlockManager.compileActiveRules()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    } else if (adBlockDialogTab == 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newDomainInput,
                                onValueChange = { newDomainInput = it },
                                placeholder = { Text("输入屏蔽域名，如 ads.example.com", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = {
                                    val trimmed = newDomainInput.trim()
                                    if (trimmed.isNotEmpty()) {
                                        customDomains = adBlockManager.addCustomDomain(trimmed)
                                        compiledAdRules = adBlockManager.compileActiveRules()
                                        newDomainInput = ""
                                    }
                                }
                            ) {
                                Text("添加")
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .isolatedVerticalBounce()
                                .heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(customDomains, key = { idx, item -> "${idx}_$item" }) { _, domain ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = domain,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                customDomains = adBlockManager.removeCustomDomain(domain)
                                                compiledAdRules = adBlockManager.compileActiveRules()
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "删除域名",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (blockedRecords.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "暂无手动屏蔽记录",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "长按网页元素屏蔽的规则会自动记忆",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        val curHost = runCatching { Uri.parse(urlInput).host.orEmpty() }.getOrDefault("")
                                        adBlockManager.clearAllBlockedSelectors()
                                        blockedRecordsVersion++
                                        if (curHost.isNotBlank()) {
                                            webViewRef?.evaluateJavascript(
                                                "document.getElementById('jools-user-blocked-style')?.remove();window.__joolsBlockedSelectors=[];",
                                                null
                                            )
                                            runCatching { webViewRef?.reload() }
                                        }
                                        Toast.makeText(context, "已清空屏蔽记录", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Text("清空", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .isolatedVerticalBounce()
                                    .heightIn(max = 260.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(blockedRecords, key = { idx, item -> "${idx}_${item.first}_${item.second}" }) { _, (recHost, recSel) ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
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
                                                Text(
                                                    text = recHost,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = recSel,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            TextButton(
                                                onClick = {
                                                    adBlockManager.removeBlockedSelector(recHost, recSel)
                                                    blockedRecordsVersion++
                                                    val curHost = runCatching { Uri.parse(urlInput).host.orEmpty() }.getOrDefault("")
                                                    if (curHost.equals(recHost, ignoreCase = true) ||
                                                        curHost.removePrefix("www.").equals(recHost.removePrefix("www."), ignoreCase = true)
                                                    ) {
                                                        val restoreJs = adBlockManager.buildRestoreSelectorJs(curHost, recSel)
                                                        webViewRef?.evaluateJavascript(restoreJs, null)
                                                    }
                                                    Toast.makeText(context, "已取消屏蔽", Toast.LENGTH_SHORT).show()
                                                }
                                            ) {
                                                Text("取消屏蔽", fontSize = 12.sp, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAdBlockRulesDialog = false
                        if (adBlockEnabled) {
                            runCatching { webViewRef?.reload() }
                        }
                    }
                ) {
                    Text("完成")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isRefreshingSubs,
                    onClick = {
                        coroutineScope.launch {
                            isRefreshingSubs = true
                            val ok = adBlockManager.refreshAllEnabled()
                            adBlockSubscriptions = adBlockManager.getSubscriptions()
                            compiledAdRules = adBlockManager.compileActiveRules()
                            isRefreshingSubs = false
                            Toast.makeText(
                                context,
                                if (ok > 0) "已更新 $ok 个订阅" else "更新失败",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) {
                    Text(if (isRefreshingSubs) "更新中..." else "全部更新")
                }
            }
        )
    }

    if (showVideoPickerDialog && detectedVideos.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showVideoPickerDialog = false },
            title = {
                Text("选择要播放的视频（${detectedVideos.size}）", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    detectedVideos.forEachIndexed { idx, item ->
                        val resLabel = if (item.height > 0) "${item.height}p" else ""
                        val durLabel = formatVideoDuration(item.durationSec)
                        val fmtLabel = if (item.url.substringBefore('?').lowercase().endsWith(".m3u8")) "HLS" else "视频"
                        val subInfo = listOfNotNull(
                            durLabel,
                            resLabel.takeIf { it.isNotBlank() },
                            fmtLabel
                        ).joinToString(" · ")
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    showVideoPickerDialog = false
                                    detectedVideoUrl = item.url
                                    if (item.title.isNotBlank()) detectedVideoTitle = item.title
                                    if (item.posterUrl.isNotBlank()) detectedVideoPosterUrl = item.posterUrl
                                    detectedVideoPosMs = item.posMs
                                    detectedVideoInViewport = item.inViewport
                                    detectedVideoCenterXRatio = item.centerXRatio
                                    detectedVideoCenterYRatio = item.centerYRatio
                                    runCatching {
                                        webViewRef?.evaluateJavascript(
                                            "window.__joolsLockPause=true;document.querySelectorAll('video').forEach(function(v){try{v.pause();}catch(e){}});",
                                            null
                                        )
                                    }
                                    activeBuiltInVideoPageUrl = urlInput
                                    activeBuiltInVideoUrl = item.url
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title.ifBlank { "视频 ${idx + 1}" },
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = subInfo,
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVideoPickerDialog = false }) {
                    Text("取消", maxLines = 1)
                }
            }
        )
    }

    activeNovelChapter?.let { ch ->
        NovelReaderOverlay(
            initialBookTitle = activeNovelBookTitle,
            initialChapter = ch,
            initialToc = activeNovelToc,
            onOpenWebPage = { target ->
                activeNovelChapter = null
                if (target.startsWith("http")) webViewRef?.loadUrl(target)
            },
            onWebViewLoadChapter = { targetUrl, direction, onResult ->
                val wv = webViewRef
                if (wv == null) {
                    onResult(null, emptyList())
                } else {
                    val prevUrl = wv.url.orEmpty()
                    if (!targetUrl.isNullOrBlank()) {
                        wv.loadUrl(targetUrl)
                    } else {
                        val dirKey = if (direction == "prev") "prev" else "next"
                        val clickJs = """
                            (function() {
                                var dir = '$dirKey';
                                var re = dir === 'prev'
                                    ? /(上一章|上一页|上章|上一节|prev|previous)/i
                                    : /(下一章|下一页|下章|下一节|next)/i;
                                var opp = dir === 'prev' ? /下一/ : /上一/;
                                var els = document.querySelectorAll('a, button, [role="button"], span, div');
                                for (var i = 0; i < els.length; i++) {
                                    var el = els[i];
                                    if (el.children.length > 3) continue;
                                    var t = (el.innerText || el.textContent || '').trim();
                                    if (t.length > 0 && t.length <= 16 && re.test(t) && !opp.test(t)) {
                                        el.click();
                                        return 'clicked';
                                    }
                                }
                                return 'none';
                            })();
                        """.trimIndent()
                        wv.evaluateJavascript(clickJs, null)
                    }
                    coroutineScope.launch {
                        var attempts = 0
                        var extractedCh: NovelChapterData? = null
                        var extractedToc: List<com.jaben.tools.data.LegadoTocChapter> = emptyList()
                        while (attempts < 12) {
                            kotlinx.coroutines.delay(if (attempts == 0) 700L else 450L)
                            attempts++
                            val curUrl = wv.url.orEmpty()
                            if (!targetUrl.isNullOrBlank() || curUrl != prevUrl || attempts >= 3) {
                                val raw = kotlinx.coroutines.suspendCancellableCoroutine<String?> { cont ->
                                    wv.evaluateJavascript(NovelReaderManager.EXTRACT_NOVEL_JS) { res ->
                                        if (cont.isActive) cont.resume(res) {}
                                    }
                                }
                                val parsed = NovelReaderManager.parseExtractedJson(raw)
                                val tocParsed = NovelReaderManager.parseInlineTocFromJson(raw)
                                if (parsed != null && (parsed.url != ch.url || parsed.paragraphs.firstOrNull() != ch.paragraphs.firstOrNull())) {
                                    extractedCh = parsed
                                    extractedToc = tocParsed
                                    break
                                }
                            }
                        }
                        onResult(extractedCh, extractedToc)
                    }
                }
            },
            onWebViewLoadToc = { tocUrl, onResult ->
                val wv = webViewRef
                if (wv == null) {
                    onResult(emptyList())
                } else {
                    val savedChapterUrl = wv.url.orEmpty()
                    val navigatedToToc = !tocUrl.isNullOrBlank() && tocUrl != savedChapterUrl
                    if (navigatedToToc) {
                        wv.loadUrl(tocUrl!!)
                    } else {
                        val clickTocJs = """
                            (function() {
                                var re = /(^目录$|章节目录|章节列表|返回目录|全部章节|查看目录|回目录)/;
                                var els = document.querySelectorAll('a, button, [role="button"], span, div');
                                for (var i = 0; i < els.length; i++) {
                                    var el = els[i];
                                    if (el.children.length > 3) continue;
                                    var t = (el.innerText || el.textContent || '').trim();
                                    if (t.length > 0 && t.length <= 14 && re.test(t)) {
                                        el.click();
                                        try { el.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })); } catch (e) {}
                                        return 'clicked';
                                    }
                                }
                                return 'none';
                            })();
                        """.trimIndent()
                        wv.evaluateJavascript(clickTocJs, null)
                    }
                    coroutineScope.launch {
                        if (navigatedToToc) {
                            val targetNorm = tocUrl!!.substringBefore("#").trimEnd('/')
                            for (w in 0 until 20) {
                                kotlinx.coroutines.delay(400L)
                                val readyRaw = kotlinx.coroutines.suspendCancellableCoroutine<String?> { cont ->
                                    wv.evaluateJavascript("(function(){return JSON.stringify({u:location.href||'',r:document.readyState||''});})();") { res ->
                                        if (cont.isActive) cont.resume(res) {}
                                    }
                                }
                                val ok = runCatching {
                                    val c = if (readyRaw != null && readyRaw.startsWith("\"") && readyRaw.endsWith("\"")) {
                                        org.json.JSONObject("{\"v\":$readyRaw}").getString("v")
                                    } else readyRaw.orEmpty()
                                    val o = org.json.JSONObject(c)
                                    val cu = o.optString("u").substringBefore("#").trimEnd('/')
                                    val r = o.optString("r")
                                    r == "complete" && (cu == targetNorm || cu != savedChapterUrl.substringBefore("#").trimEnd('/'))
                                }.getOrDefault(false)
                                if (ok) break
                            }
                        }
                        var found: List<com.jaben.tools.data.LegadoTocChapter> = emptyList()
                        val extractTocJs = """
                            (function() {
                                var jsonOut = [];
                                var seenJson = {};
                                function addJsonList(list) {
                                    if (!Array.isArray(list)) return;
                                    list.forEach(function(vol) {
                                        var arr = Array.isArray(vol) ? vol : [vol];
                                        arr.forEach(function(it) {
                                            if (it && it.itemId && it.title) {
                                                var u = location.origin + '/reader/' + it.itemId;
                                                if (!seenJson[u]) { seenJson[u] = true; jsonOut.push({ title: String(it.title), url: u }); }
                                            }
                                        });
                                    });
                                }
                                try {
                                    var st = window.__INITIAL_STATE__ || null;
                                    if (st) {
                                        if (st.reader) { addJsonList(st.reader.chapterListWithVolume); addJsonList(st.reader.chapterList); }
                                        if (st.page) { addJsonList(st.page.chapterListWithVolume); addJsonList(st.page.chapterList); }
                                        if (st.directory) { addJsonList(st.directory.chapterListWithVolume); addJsonList(st.directory.chapterList); }
                                    }
                                } catch (e) {}
                                var domOut = [];
                                var seenDom = {};
                                var navEx = /^(首页|主页|书架|登录|注册|返回|上一页|下一页|开始阅读|TXT下载|加入书架|升序|降序|正序|倒序|查看更多|加载更多|展开全部|最新章节)$/;
                                var chapRe = /(第[\s\d零〇一二三四五六七八九十百千万两]+[章节回卷话]|^Chapter\s+\d+|前言|序言|序章|楔子|引子|尾声|后记|番外|终章|\/reader\/|\/chapter)/i;
                                var links = document.querySelectorAll('a[href]');
                                for (var i = 0; i < links.length && domOut.length < 5000; i++) {
                                    var a = links[i];
                                    var href = a.href || '';
                                    var t = (a.innerText || a.textContent || '').replace(/\s+/g, ' ').trim();
                                    if (!href || href.indexOf('javascript:') === 0 || !t || t.length > 60 || navEx.test(t)) continue;
                                    if (chapRe.test(t + ' ' + href)) {
                                        if (!seenDom[href]) { seenDom[href] = true; domOut.push({ title: t, url: href }); }
                                    }
                                }
                                return JSON.stringify(domOut.length > jsonOut.length ? domOut : jsonOut);
                            })();
                        """.trimIndent()
                        val clickLoadMoreJs = """
                            (function() {
                                var re = /(查看更多|加载更多|展开全部|显示更多|展开更多|查看全部|展开目录|加载全部|剩余章节|更多章节)/;
                                var els = document.querySelectorAll('a, button, [role="button"], div, span, p');
                                for (var i = els.length - 1; i >= 0; i--) {
                                    var el = els[i];
                                    if (el.children.length > 2) continue;
                                    var rect = el.getBoundingClientRect();
                                    if (rect.width === 0 || rect.height === 0) continue;
                                    var t = (el.innerText || el.textContent || '').replace(/\s+/g, '').trim();
                                    if (t.length >= 2 && t.length <= 16 && re.test(t) && !/(APP|下载|打开|客户端|登录|注册)/.test(t)) {
                                        el.scrollIntoView({ block: 'center' });
                                        el.click();
                                        try { el.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })); } catch (e) {}
                                        return 'clicked:' + t;
                                    }
                                }
                                return 'none';
                            })();
                        """.trimIndent()
                        if ((wv.url.orEmpty()).contains("fanqienovel.com", ignoreCase = true) ||
                            (tocUrl.orEmpty()).contains("fanqienovel.com", ignoreCase = true)
                        ) {
                            val fqBookIdRaw = kotlinx.coroutines.suspendCancellableCoroutine<String?> { cont ->
                                wv.evaluateJavascript(
                                    """
                                    (function(){
                                        try {
                                            var m = (location.href || '').match(/\/page\/(\d+)|[?&]bookId=(\d+)/i);
                                            if (m) return m[1] || m[2] || '';
                                            var st = window.__INITIAL_STATE__ || {};
                                            if (st.page && st.page.bookId) return String(st.page.bookId);
                                            if (st.reader && st.reader.chapterData && st.reader.chapterData.bookId) return String(st.reader.chapterData.bookId);
                                            if (st.reader && st.reader.bookId) return String(st.reader.bookId);
                                            var hm = (document.documentElement.innerHTML || '').match(/"(?:bookId|book_id)"\s*:\s*"?(\d{10,})"?/);
                                            return hm ? hm[1] : '';
                                        } catch(e) { return ''; }
                                    })();
                                    """.trimIndent()
                                ) { res ->
                                    if (cont.isActive) cont.resume(res) {}
                                }
                            }
                            val fqBookId = fqBookIdRaw?.trim()?.trim('"').orEmpty()
                            if (fqBookId.isNotEmpty() && fqBookId.all { it.isDigit() }) {
                                val apiToc = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    NovelReaderManager.fetchToc("https://fanqienovel.com/page/$fqBookId", savedChapterUrl)
                                }
                                if (apiToc.isNotEmpty()) {
                                    val normalizedApi = NovelReaderManager.normalizeTocAscending(apiToc)
                                    activeNovelToc = normalizedApi
                                    onResult(normalizedApi)
                                    return@launch
                                }
                            }
                        }
                        var stableRounds = 0
                        for (attempt in 0 until 20) {
                            kotlinx.coroutines.delay(if (attempt == 0) 700L else 550L)
                            val raw = kotlinx.coroutines.suspendCancellableCoroutine<String?> { cont ->
                                wv.evaluateJavascript(extractTocJs) { res ->
                                    if (cont.isActive) cont.resume(res) {}
                                }
                            }
                            val parsed = runCatching {
                                val cleaned = if (raw != null && raw.startsWith("\"") && raw.endsWith("\"")) {
                                    org.json.JSONObject("{\"v\":$raw}").getString("v")
                                } else raw.orEmpty()
                                val arr = org.json.JSONArray(cleaned)
                                buildList {
                                    for (i in 0 until arr.length()) {
                                        val o = arr.optJSONObject(i) ?: continue
                                        val t = NovelReaderManager.decodeObfuscatedText(o.optString("title")).trim()
                                        val u = o.optString("url").trim()
                                        if (t.isNotEmpty() && u.startsWith("http")) {
                                            add(com.jaben.tools.data.LegadoTocChapter(title = t, url = u))
                                        }
                                    }
                                }
                            }.getOrDefault(emptyList())
                            val grew = parsed.size > found.size
                            if (parsed.size >= found.size) found = parsed
                            val clickedMore = kotlinx.coroutines.suspendCancellableCoroutine<String?> { cont ->
                                wv.evaluateJavascript(clickLoadMoreJs) { res ->
                                    if (cont.isActive) cont.resume(res) {}
                                }
                            } ?: ""
                            val hasMoreBtn = clickedMore.contains("clicked:")
                            if (!hasMoreBtn && found.size >= 3) {
                                stableRounds++
                                if (stableRounds >= 2) break
                            } else if (grew) {
                                stableRounds = 0
                            }
                        }
                        found = NovelReaderManager.normalizeTocAscending(found)
                        if (found.isNotEmpty()) activeNovelToc = found
                        onResult(found)
                    }
                }
            },
            onClose = { activeNovelChapter = null },
            onOpenBookshelf = { activeNovelChapter = null; onOpenNovelBookshelf() }
        )
    }

    if (showNovelBookshelf) {
        NovelBookshelfOverlay(
            onClose = { showNovelBookshelf = false },
            onOpenBook = { book, chapter ->
                showNovelBookshelf = false
                activeNovelBookTitle = book.bookTitle
                activeNovelChapter = chapter
            }
        )
    }

    activeBuiltInVideoUrl?.let { vUrl ->
        BuiltInVideoPlayerOverlay(
            videoUrl = vUrl,
            pageUrl = activeBuiltInVideoPageUrl.ifBlank { urlInput },
            pageTitle = run {
                val cand = detectedVideoTitle.trim()
                val isGeneric = cand.isBlank() ||
                    cand.equals("video", ignoreCase = true) ||
                    cand.equals("play", ignoreCase = true) ||
                    cand.equals("player", ignoreCase = true) ||
                    cand.startsWith("视频") ||
                    cand.endsWith(".m3u8", ignoreCase = true) ||
                    cand.endsWith(".mp4", ignoreCase = true)
                if (isGeneric) pageTitle else cand
            },
            posterUrl = detectedVideoPosterUrl,
            userAgent = webViewUserAgent,
            initialPositionMs = detectedVideoPosMs,
            initialAnchorInViewport = detectedVideoInViewport,
            initialCenterXRatio = detectedVideoCenterXRatio,
            initialCenterYRatio = detectedVideoCenterYRatio,
            webViewBounds = webViewBoundsInRoot,
            onDownloadVideo = { downloadUrl ->
                requestDownloadConfirmation(
                    url = downloadUrl,
                    userAgent = webViewUserAgent,
                    contentDisposition = null,
                    mimeType = "video/mp4",
                    contentLength = -1L
                )
            },
            onClose = {
                activeBuiltInVideoUrl = null
                userDismissedFloatingForPage = true
                runCatching {
                    webViewRef?.evaluateJavascript("window.__joolsLockPause = false; window.__joolsAutoHijack = false;", null)
                }
            }
        )
    }

    pendingDownloadReq?.let { req ->
        AlertDialog(
            onDismissRequest = { pendingDownloadReq = null },
            title = {
                Text(
                    text = "确认下载",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = pendingDownloadName,
                        onValueChange = { pendingDownloadName = it },
                        label = { Text("文件名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = pendingDownloadDir,
                            onValueChange = {
                                pendingDownloadDir = it
                                pendingDownloadTreeUri = null
                            },
                            label = { Text("保存目录") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(
                            onClick = { downloadFolderPicker.launch(null) },
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = "选择目录"
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = pendingDownloadName.trim().ifBlank { "download_${System.currentTimeMillis()}" }
                        val finalDir = pendingDownloadDir.trim()
                        val treeUri = pendingDownloadTreeUri
                        pendingDownloadReq = null
                        onStartDownload(
                            req.url,
                            req.userAgent,
                            req.contentDisposition,
                            req.mimeType,
                            req.contentLength,
                            finalName,
                            finalDir,
                            treeUri,
                            req.refererUrl
                        )
                        downloadStartedBanner = finalName
                    }
                ) {
                    Text("开始下载", maxLines = 1)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDownloadReq = null }) {
                    Text("取消", maxLines = 1)
                }
            }
        )
    }

    longPressTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { longPressTarget = null },
            title = {
                Text(
                    text = "网页元素操作",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState())
                ) {
                    val previewUrl = target.linkUrl.ifBlank { target.imageUrl }
                    if (previewUrl.isNotBlank()) {
                        Text(
                            text = previewUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (target.text.isNotBlank()) {
                        Text(
                            text = target.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (target.linkUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val urlToOpen = target.linkUrl
                                longPressTarget = null
                                openNewTab(urlToOpen)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("在新标签页打开", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(target.linkUrl))
                                longPressTarget = null
                                Toast.makeText(context, "已复制链接", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("复制链接", maxLines = 1)
                        }
                    }

                    if (target.imageUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val imgUrl = target.imageUrl
                                val ua = webViewUserAgent
                                val ref = urlInput
                                longPressTarget = null
                                coroutineScope.launch {
                                    val saved = saveWebImageToGallery(context, imgUrl, ua, ref)
                                    Toast.makeText(
                                        context,
                                        if (saved) "图片已保存到相册" else "图片保存失败",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("保存图片到本地", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(target.imageUrl))
                                longPressTarget = null
                                Toast.makeText(context, "已复制图片链接", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("复制图片链接", maxLines = 1)
                        }
                    }

                    if (target.text.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(target.text))
                                longPressTarget = null
                                Toast.makeText(context, "已复制文本", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("复制文本", maxLines = 1)
                        }
                    }

                    if (target.adSelector.isNotBlank()) {
                        Button(
                            onClick = {
                                val host = target.host
                                val sel = target.adSelector
                                longPressTarget = null
                                if (host.isNotBlank()) {
                                    adBlockManager.addBlockedSelector(host, sel)
                                    blockedRecordsVersion++
                                    val applyJs = adBlockManager.buildApplyBlockedSelectorsJs(host)
                                    if (applyJs.isNotEmpty()) {
                                        webViewRef?.evaluateJavascript(applyJs, null)
                                    }
                                } else {
                                    val escapedSel = JSONObject.quote(sel)
                                    webViewRef?.evaluateJavascript(
                                        "(function(){try{document.querySelectorAll($escapedSel).forEach(function(e){e.style.setProperty('display','none','important');e.style.setProperty('visibility','hidden','important');e.style.setProperty('height','0','important');e.style.setProperty('pointer-events','none','important');});}catch(err){}})();",
                                        null
                                    )
                                }
                                undoBlockedBanner = host to sel
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("屏蔽该则广告", maxLines = 1)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { longPressTarget = null }) {
                    Text("取消", maxLines = 1)
                }
            }
        )
    }

    if (customVideoView != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .zIndex(20f)
        ) {
            AndroidView(
                factory = { customVideoView!! },
                modifier = Modifier.fillMaxSize()
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val nextLandscape = !isLandscapeFullscreen
                        isLandscapeFullscreen = nextLandscape
                        hostActivity?.requestedOrientation = if (nextLandscape) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenRotation,
                        contentDescription = "旋转屏幕",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { exitVideoFullscreen() },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = "退出全屏",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}



@Composable
private fun BookmarkDropdownPanel(
    bookmarks: List<BookmarkItem>,
    homeUrl: String,
    panelBg: Color,
    panelFg: Color,
    onSelectBookmark: (BookmarkItem) -> Unit,
    onSetHome: (BookmarkItem) -> Unit,
    onEditBookmark: (BookmarkItem) -> Unit,
    onMoveBookmark: (Int, Int) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(140f) }

    val latestBookmarks by rememberUpdatedState(bookmarks)
    val latestOnMove by rememberUpdatedState(onMoveBookmark)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = panelBg,
        contentColor = panelFg,
        shadowElevation = 10.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .isolatedVerticalBounce()
                    .heightIn(max = 320.dp)
                    .clipToBounds()
            ) {
                itemsIndexed(bookmarks, key = { _, item -> item.id }) { index, item ->
                    val isDragging = draggedId == item.id
                    val scale by animateFloatAsState(
                        targetValue = if (isDragging) 1.015f else 1f,
                        animationSpec = spring(
                            dampingRatio = 0.76f,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "bookmarkFloatScale"
                    )
                    val elevation by animateDpAsState(
                        targetValue = if (isDragging) 12.dp else 0.dp,
                        label = "bookmarkFloatElevation"
                    )
                    val isDarkPanel = panelBg.red < 0.5f
                    val rowBg = if (isDragging) {
                        if (isDarkPanel) Color(0xFF2B3140) else Color(0xFFF0F4FA)
                    } else {
                        panelBg
                    }

                    Surface(
                        color = rowBg,
                        contentColor = panelFg,
                        shadowElevation = elevation,
                        shape = RoundedCornerShape(if (isDragging) 14.dp else 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 10f else 0f)
                            .then(if (!isDragging) Modifier.animateItem() else Modifier)
                            .onSizeChanged { size ->
                                if (size.height > 0) rowHeightPx = size.height.toFloat()
                            }
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragOffsetY
                                }
                                scaleX = scale
                                scaleY = scale
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectBookmark(item) }
                                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = panelFg,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.url.removePrefix("https://").removePrefix("http://"),
                                    fontSize = 11.5.sp,
                                    color = panelFg.copy(alpha = 0.6f),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Pencil edit button
                            IconButton(
                                onClick = { onEditBookmark(item) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "编辑书签",
                                    tint = panelFg.copy(alpha = 0.72f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // Home button between edit and sort buttons (filled if current homepage)
                            val isCurrentHome = item.url.trim().removeSuffix("/")
                                .equals(homeUrl.trim().removeSuffix("/"), ignoreCase = true)
                            IconButton(
                                onClick = { onSetHome(item) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCurrentHome) Icons.Rounded.Home else Icons.Outlined.Home,
                                    contentDescription = "设为主页",
                                    tint = if (isCurrentHome) MaterialTheme.colorScheme.primary else panelFg.copy(alpha = 0.65f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            // Drag handle button to the right of home button
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .pointerInput(item.id) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggedId = item.id
                                                dragOffsetY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDragEnd = {
                                                draggedId = null
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggedId = null
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                val currentList = latestBookmarks
                                                val currentIdx = currentList.indexOfFirst { it.id == item.id }
                                                if (currentIdx != -1) {
                                                    val threshold = rowHeightPx * 0.55f
                                                    if (dragOffsetY > threshold && currentIdx < currentList.lastIndex) {
                                                        latestOnMove(currentIdx, currentIdx + 1)
                                                        dragOffsetY -= rowHeightPx
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    } else if (dragOffsetY < -threshold && currentIdx > 0) {
                                                        latestOnMove(currentIdx, currentIdx - 1)
                                                        dragOffsetY += rowHeightPx
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                }
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "拖动排序",
                                    tint = if (isDragging) MaterialTheme.colorScheme.primary else panelFg.copy(alpha = 0.6f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = panelFg.copy(alpha = 0.1f))

            // Bottom row: Add Bookmark
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onAddClick)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "添加书签",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun BookmarkEditDialog(
    title: String,
    initialName: String,
    initialUrl: String,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var url by remember { mutableStateOf(initialUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 1, softWrap = false) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("书签名称", maxLines = 1, softWrap = false) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("网址（例如 www.baidu.com）", maxLines = 1, softWrap = false) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("删除", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                    }
                }
                FilledTonalButton(
                    enabled = url.isNotBlank(),
                    onClick = { onSave(name, url) }
                ) {
                    Text("保存", maxLines = 1, softWrap = false)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", maxLines = 1, softWrap = false)
            }
        }
    )

}
private fun formatDlBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    return when {
        bytes < 1024 -> "${bytes} B"
        bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
        else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
    }
}


private const val VIDEO_DETECTOR_JS = """
(function() {
  function getVideoSrc(v) {
    var src = v.currentSrc || v.src || '';
    if (!src) {
      var s = v.querySelector('source');
      if (s) src = s.src || '';
    }
    return src;
  }
  function resolveUrl(raw) {
    if (!raw) return '';
    try { return new URL(raw, location.href).href; } catch (e) { return raw; }
  }
  function getVideoTitle(v) {
    var og = document.querySelector('meta[property="og:title"]');
    if (og && og.content) return og.content.trim();
    var tw = document.querySelector('meta[name="twitter:title"]');
    if (tw && tw.content) return tw.content.trim();
    if (v && v.title) return v.title.trim();
    return (document.title || '').trim();
  }
  function getVideoPoster(v) {
    if (v && v.poster) return resolveUrl(v.poster);
    var og = document.querySelector('meta[property="og:image"]');
    if (og && og.content) return resolveUrl(og.content.trim());
    var tw = document.querySelector('meta[name="twitter:image"]');
    if (tw && tw.content) return resolveUrl(tw.content.trim());
    var link = document.querySelector('link[rel="image_src"]');
    if (link && link.href) return resolveUrl(link.href);
    return '';
  }
  function getVideoRectInfo(v) {
    try {
      var r = v.getBoundingClientRect();
      var vw = window.innerWidth || document.documentElement.clientWidth || 1;
      var vh = window.innerHeight || document.documentElement.clientHeight || 1;
      var inVp = r.width > 20 && r.height > 20 && r.bottom > 0 && r.top < vh && r.right > 0 && r.left < vw;
      var cx = (r.left + r.width / 2) / vw;
      var cy = (r.top + r.height / 2) / vh;
      return JSON.stringify({ inVp: !!inVp, cx: cx, cy: cy });
    } catch (e) { return ''; }
  }
  function pauseAllVideos() {
    try {
      document.querySelectorAll('video').forEach(function(v) { try { v.pause(); } catch(e) {} });
    } catch(e) {}
  }
  function collectVideoItem(v, idx) {
    var src = getVideoSrc(v);
    if (!src || (src.indexOf('http://') !== 0 && src.indexOf('https://') !== 0)) return null;
    var rect = {};
    try { rect = JSON.parse(getVideoRectInfo(v) || '{}'); } catch (e) {}
    var dur = (typeof v.duration === 'number' && isFinite(v.duration) && v.duration > 0) ? v.duration : 0;
    var title = getVideoTitle(v) || ('视频 ' + (idx + 1));
    return {
      url: src,
      posSec: v.currentTime || 0,
      title: title,
      poster: getVideoPoster(v) || '',
      duration: dur,
      width: v.videoWidth || 0,
      height: v.videoHeight || 0,
      inVp: !!rect.inVp,
      cx: typeof rect.cx === 'number' ? rect.cx : 0.5,
      cy: typeof rect.cy === 'number' ? rect.cy : 0.36
    };
  }
  function scanVideos() {
    try {
      var list = [];
      var seen = {};
      var vids = document.querySelectorAll('video');
      for (var i = 0; i < vids.length; i++) {
        var item = collectVideoItem(vids[i], list.length);
        if (item && !seen[item.url]) {
          seen[item.url] = true;
          list.push(item);
        }
      }
      var iframes = document.querySelectorAll('iframe');
      for (var j = 0; j < iframes.length; j++) {
        try {
          var ivs = iframes[j].contentDocument && iframes[j].contentDocument.querySelectorAll('video');
          if (ivs) {
            for (var k = 0; k < ivs.length; k++) {
              var iitem = collectVideoItem(ivs[k], list.length);
              if (iitem && !seen[iitem.url]) {
                seen[iitem.url] = true;
                list.push(iitem);
              }
            }
          }
        } catch (e) {}
      }
      if (list.length > 0) {
        if (window.JoolsVideoBridge && window.JoolsVideoBridge.onVideosFound) {
          window.JoolsVideoBridge.onVideosFound(JSON.stringify(list));
        } else if (window.JoolsVideoBridge) {
          var f = list[0];
          window.JoolsVideoBridge.onVideoFound(f.url, f.posSec, f.title, f.poster, JSON.stringify({inVp: f.inVp, cx: f.cx, cy: f.cy}));
        }
      }
    } catch (e) {}
  }
  function handlePlayEvent(e) {
    var v = e.target;
    if (!v || v.tagName !== 'VIDEO') return;
    if (window.__joolsLockPause) {
      try { v.pause(); } catch(err) {}
      return;
    }
    var src = getVideoSrc(v);
    if (src && (src.indexOf('http://') === 0 || src.indexOf('https://') === 0 || src.indexOf('blob:') === 0)) {
      if (window.__joolsAutoHijack !== false && window.JoolsVideoBridge) {
        try { v.pause(); } catch(err) {}
        window.JoolsVideoBridge.onVideoPlayRequested(src, v.currentTime || 0, getVideoTitle(v), getVideoPoster(v), getVideoRectInfo(v));
      } else if (window.JoolsVideoBridge && src.indexOf('http') === 0) {
        window.JoolsVideoBridge.onVideoFound(src, v.currentTime || 0, getVideoTitle(v), getVideoPoster(v), getVideoRectInfo(v));
      }
    }
  }
  if (!window.__joolsVideoHooked) {
    window.__joolsVideoHooked = true;
    window.__joolsAutoHijack = true;
    window.__joolsLockPause = false;
    var origPlay = HTMLMediaElement.prototype.play;
    HTMLMediaElement.prototype.play = function() {
      try {
        if (this.tagName === 'VIDEO') {
          if (window.__joolsLockPause) {
            try { this.pause(); } catch(e) {}
            return Promise.resolve();
          }
          var src = getVideoSrc(this);
          if (src && (src.indexOf('http://') === 0 || src.indexOf('https://') === 0 || src.indexOf('blob:') === 0)) {
            if (window.__joolsAutoHijack !== false && window.JoolsVideoBridge) {
              try { this.pause(); } catch(e) {}
              window.JoolsVideoBridge.onVideoPlayRequested(src, this.currentTime || 0, getVideoTitle(this), getVideoPoster(this), getVideoRectInfo(this));
              return Promise.resolve();
            }
          }
        }
      } catch(e) {}
      return origPlay.apply(this, arguments);
    };
    document.addEventListener('play', handlePlayEvent, true);
    document.addEventListener('playing', handlePlayEvent, true);
    document.addEventListener('timeupdate', function(e) {
      if (window.__joolsLockPause && e.target && e.target.tagName === 'VIDEO') {
        try { e.target.pause(); } catch(err) {}
      }
    }, true);
    try {
      var obs = new MutationObserver(function() {
        if (window.__joolsLockPause) pauseAllVideos();
        scanVideos();
      });
      if (document.body) obs.observe(document.body, { childList: true, subtree: true });
    } catch (e) {}
  }
  scanVideos();
  setTimeout(scanVideos, 800);
  setTimeout(scanVideos, 2500);
})();
"""

private data class PendingDownloadRequest(
    val url: String,
    val userAgent: String?,
    val contentDisposition: String?,
    val mimeType: String?,
    val contentLength: Long,
    val refererUrl: String? = null
)

private data class BrowserLongPressTarget(
    val linkUrl: String,
    val imageUrl: String,
    val text: String,
    val adSelector: String,
    val host: String,
    val tagName: String
)

private fun buildInspectElementJs(xRatio: Float, yRatio: Float): String {
    return """
        (function() {
          try {
            var x = $xRatio * (window.innerWidth || 1);
            var y = $yRatio * (window.innerHeight || 1);
            var el = document.elementFromPoint(x, y);
            if (!el) return '';
            var linkUrl = '';
            var imageUrl = '';
            var childCount = el.children ? el.children.length : 0;
            var rawText = childCount <= 12 ? (el.innerText || el.textContent || '') : (el.getAttribute && (el.getAttribute('alt') || el.getAttribute('title') || el.getAttribute('aria-label')) || '');
            var text = String(rawText).replace(/\s+/g, ' ').trim().slice(0, 120);

            var cur = el;
            for (var i = 0; i < 6 && cur; i++) {
              if (!linkUrl && cur.tagName === 'A') {
                var h = cur.getAttribute('href') || '';
                if (h && h !== '#' && h.indexOf('javascript:') !== 0) {
                  try { linkUrl = new URL(h, location.href).href; } catch(e) { linkUrl = h; }
                }
              }
              if (!imageUrl && cur.tagName === 'IMG') {
                var s = cur.currentSrc || cur.getAttribute('src') || cur.getAttribute('data-src') || '';
                if (s) {
                  try { imageUrl = new URL(s, location.href).href; } catch(e) { imageUrl = s; }
                }
              }
              if (!imageUrl && cur.style && cur.style.backgroundImage) {
                var m = cur.style.backgroundImage.match(/url\(["']?([^"')]+)["']?\)/i);
                if (m && m[1]) {
                  try { imageUrl = new URL(m[1], location.href).href; } catch(e) { imageUrl = m[1]; }
                }
              }
              cur = cur.parentElement;
            }
            if (!imageUrl && el.querySelector) {
              var innerImg = el.querySelector('img');
              if (innerImg) {
                var isrc = innerImg.currentSrc || innerImg.getAttribute('src') || innerImg.getAttribute('data-src') || '';
                if (isrc) {
                  try { imageUrl = new URL(isrc, location.href).href; } catch(e) { imageUrl = isrc; }
                }
              }
            }

            // Pick best ad-block container element
            var adEl = el;
            var p = el;
            var vw = window.innerWidth || 360;
            var vh = window.innerHeight || 640;
            for (var k = 0; k < 5 && p && p.tagName !== 'BODY' && p.tagName !== 'HTML' && p.tagName !== 'MAIN'; k++) {
              var idCls = ((p.id || '') + ' ' + (typeof p.className === 'string' ? p.className : '')).toLowerCase();
              var rect = p.getBoundingClientRect ? p.getBoundingClientRect() : { width: 0, height: 0 };
              var reasonableSize = rect.width < vw * 0.98 || rect.height < vh * 0.65;
              if (reasonableSize && (p.tagName === 'INS' || p.tagName === 'IFRAME' || /(^|[-_ ])(ad|ads|advert|banner|popup|float|gg|tuiguang|guanggao|sponsor)([-_ ]|$)/.test(idCls))) {
                adEl = p;
                break;
              }
              if (p.tagName === 'A' && reasonableSize) {
                adEl = p;
              }
              p = p.parentElement;
            }

            function isStableId(id) {
              if (!id || !/^[A-Za-z_][A-Za-z0-9_-]*$/.test(id)) return false;
              if (/\d{4,}/.test(id) || /[0-9a-f]{8,}/i.test(id)) return false;
              return true;
            }
            function attrSelector(tag, attr, val) {
              if (!val) return '';
              var qIdx = val.indexOf('?');
              var clean = (qIdx > 0 ? val.slice(0, qIdx) : val).replace(/[\r\n]/g, '');
              if (!clean || clean.length >= 180) return '';
              var esc = clean.replace(/\\/g, '\\\\').replace(/"/g, '\\"');
              return tag + '[' + attr + (qIdx > 0 ? '^="' : '="') + esc + '"]';
            }
            function buildSelector(node) {
              if (!node || node.tagName === 'BODY' || node.tagName === 'HTML') return '';
              if (isStableId(node.id)) {
                return '#' + node.id;
              }
              if (node.tagName === 'IMG') {
                var rawSrc = node.getAttribute('src') || node.getAttribute('data-src') || '';
                if (rawSrc && rawSrc.indexOf('data:') !== 0) {
                  var s1 = attrSelector('img', 'src', rawSrc);
                  if (s1) return s1;
                }
              }
              if (node.tagName === 'IFRAME') {
                var fSrc = node.getAttribute('src') || '';
                var s2 = attrSelector('iframe', 'src', fSrc);
                if (s2) return s2;
              }
              if (node.tagName === 'A') {
                var aHref = node.getAttribute('href') || '';
                if (aHref && aHref !== '#' && aHref.indexOf('javascript:') !== 0) {
                  var s3 = attrSelector('a', 'href', aHref);
                  if (s3) return s3;
                }
              }
              var parts = [];
              var n = node;
              for (var depth = 0; depth < 6 && n && n.nodeType === 1 && n.tagName !== 'HTML'; depth++) {
                var seg = n.tagName.toLowerCase();
                if (isStableId(n.id)) {
                  parts.unshift('#' + n.id);
                  break;
                }
                var sib = n.previousElementSibling;
                var idx = 1;
                while (sib) {
                  if (sib.tagName === n.tagName) idx++;
                  sib = sib.previousElementSibling;
                }
                if (n.tagName !== 'BODY') {
                  seg += ':nth-of-type(' + idx + ')';
                }
                parts.unshift(seg);
                n = n.parentElement;
              }
              return parts.join(' > ');
            }

            var adSelector = buildSelector(adEl);
            return JSON.stringify({
              linkUrl: linkUrl,
              imageUrl: imageUrl,
              text: text,
              adSelector: adSelector,
              host: location.hostname || '',
              tagName: el.tagName || ''
            });
          } catch (e) {
            return '';
          }
        })();
    """.trimIndent()
}

private fun parseLongPressTargetJson(rawResult: String?, fallbackUrl: String?): BrowserLongPressTarget? {
    if (rawResult.isNullOrBlank() || rawResult == "null" || rawResult == "\"\"") return null
    val unwrapped = runCatching {
        if (rawResult.startsWith("\"")) JSONObject("{\"v\":$rawResult}").getString("v") else rawResult
    }.getOrElse { rawResult }
    if (unwrapped.isBlank()) return null
    return runCatching {
        val obj = JSONObject(unwrapped)
        val linkUrl = obj.optString("linkUrl", "").trim()
        val imageUrl = obj.optString("imageUrl", "").trim()
        val text = obj.optString("text", "").trim()
        val adSelector = obj.optString("adSelector", "").trim()
        val host = obj.optString("host", "").trim().ifBlank {
            runCatching { Uri.parse(fallbackUrl.orEmpty()).host.orEmpty() }.getOrDefault("")
        }
        val tagName = obj.optString("tagName", "").trim()
        if (linkUrl.isEmpty() && imageUrl.isEmpty() && text.isEmpty() && adSelector.isEmpty()) {
            null
        } else {
            BrowserLongPressTarget(
                linkUrl = linkUrl,
                imageUrl = imageUrl,
                text = text,
                adSelector = adSelector,
                host = host,
                tagName = tagName
            )
        }
    }.getOrNull()
}

private suspend fun saveWebImageToGallery(
    context: Context,
    imageUrl: String,
    userAgent: String,
    referer: String
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val bytes: ByteArray
        var mime = "image/jpeg"
        var ext = "jpg"
        if (imageUrl.startsWith("data:image/", ignoreCase = true)) {
            val header = imageUrl.substringBefore(",")
            val b64 = imageUrl.substringAfter(",", "")
            if (b64.isEmpty()) return@runCatching false
            if (header.contains("png", ignoreCase = true)) {
                mime = "image/png"; ext = "png"
            } else if (header.contains("webp", ignoreCase = true)) {
                mime = "image/webp"; ext = "webp"
            } else if (header.contains("gif", ignoreCase = true)) {
                mime = "image/gif"; ext = "gif"
            }
            bytes = Base64.decode(b64, Base64.DEFAULT)
        } else {
            val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                instanceFollowRedirects = true
                if (userAgent.isNotBlank()) setRequestProperty("User-Agent", userAgent)
                if (referer.isNotBlank()) setRequestProperty("Referer", referer)
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching false
                val ct = conn.contentType.orEmpty().lowercase()
                when {
                    ct.contains("png") || imageUrl.lowercase().contains(".png") -> { mime = "image/png"; ext = "png" }
                    ct.contains("webp") || imageUrl.lowercase().contains(".webp") -> { mime = "image/webp"; ext = "webp" }
                    ct.contains("gif") || imageUrl.lowercase().contains(".gif") -> { mime = "image/gif"; ext = "gif" }
                }
                bytes = conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }
        if (bytes.isEmpty()) return@runCatching false
        val fileName = "Jools_${System.currentTimeMillis()}.$ext"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Jools")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@runCatching false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
        } ?: return@runCatching false
        true
    }.getOrDefault(false)
}
