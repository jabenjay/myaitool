package com.jaben.tools.ui.screens

import com.jaben.tools.ui.components.isolatedVerticalBounce
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.jaben.tools.data.HomeGridItem
import com.jaben.tools.data.ToolCustomization
import com.jaben.tools.ui.components.SmoothCollapsingHeader
import com.jaben.tools.ui.components.rememberSmoothHeaderScrollState
import com.jaben.tools.ui.theme.LocalAppThemeVisuals
import com.jaben.tools.ui.theme.liquidGlassSurface
import com.jaben.tools.ui.theme.liquidPress
import java.io.File

data class ToolboxModule(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

private val BUILTIN_SYMBOLS: List<Pair<String, ImageVector>> = listOf(
    "star" to Icons.Rounded.Star,
    "favorite" to Icons.Rounded.Favorite,
    "rocket" to Icons.Rounded.RocketLaunch,
    "bolt" to Icons.Rounded.Bolt,
    "sparkles" to Icons.Rounded.AutoAwesome,
    "bookmark" to Icons.Rounded.Bookmark,
    "build" to Icons.Rounded.Build,
    "code" to Icons.Rounded.Code,
    "terminal" to Icons.Rounded.Terminal,
    "cloud" to Icons.Rounded.Cloud,
    "explore" to Icons.Rounded.Explore,
    "home" to Icons.Rounded.Home,
    "key" to Icons.Rounded.Key,
    "lock" to Icons.Rounded.Lock,
    "security" to Icons.Rounded.Security,
    "wifi" to Icons.Rounded.Wifi,
    "language" to Icons.Rounded.Language,
    "link" to Icons.Rounded.Link,
    "search" to Icons.Rounded.Search,
    "camera" to Icons.Rounded.CameraAlt,
    "music" to Icons.Rounded.MusicNote,
    "video" to Icons.Rounded.Videocam,
    "mic" to Icons.Rounded.Mic,
    "palette" to Icons.Rounded.Palette,
    "games" to Icons.Rounded.SportsEsports,
    "extension" to Icons.Rounded.Extension,
    "memory" to Icons.Rounded.Memory,
    "devices" to Icons.Rounded.Devices,
    "calc" to Icons.Rounded.Calculate,
    "alarm" to Icons.Rounded.Alarm,
    "bell" to Icons.Rounded.Notifications,
    "email" to Icons.Rounded.Email,
    "location" to Icons.Rounded.LocationOn,
    "flight" to Icons.Rounded.Flight,
    "work" to Icons.Rounded.Work,
    "bag" to Icons.Rounded.ShoppingBag,
    "tag" to Icons.Rounded.Tag,
    "attach" to Icons.Rounded.AttachFile,
    "edit" to Icons.Rounded.Edit,
    "sun" to Icons.Rounded.LightMode,
    "moon" to Icons.Rounded.DarkMode,
    "user" to Icons.Rounded.AccountCircle,
    "settings" to Icons.Rounded.Settings,
    "folder" to Icons.Rounded.Folder
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolboxHomeScreen(
    homeColumns: Int,
    toolOrder: List<String>,
    homeItems: List<HomeGridItem> = emptyList(),
    stashedTools: List<String> = emptyList(),
    toolCustomizations: Map<String, ToolCustomization> = emptyMap(),
    bottomExtraPadding: Dp = 0.dp,
    onMoveTool: (Int, Int) -> Unit,
    onMoveHomeItem: (Int, Int) -> Unit = onMoveTool,
    onMergeHomeItems: (Int, Int) -> Unit = { _, _ -> },
    onRemoveFromFolder: (String, String) -> Unit = { _, _ -> },
    onStashHomeItem: (String) -> Unit = {},
    onStashToolFromFolder: (String, String) -> Unit = { _, _ -> },
    onUnstashTool: (String) -> Unit = {},
    onUpdateCustomization: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onSaveCustomIconImage: (String, Uri) -> String? = { _, _ -> null },
    onDragActiveChange: (Boolean) -> Unit = {},
    onOpenTool: (String) -> Unit,
    onOpenScanner: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val headerState = rememberSmoothHeaderScrollState()
    val gridState = rememberLazyGridState()
    val visuals = LocalAppThemeVisuals.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val columns = homeColumns.coerceIn(1, 4)

    val catalog = remember {
        mapOf(
            "downloader" to ToolboxModule("downloader", "全能下载器", "多平台解析、1DM风格多线程与磁力", Icons.Rounded.Download),
            "browser" to ToolboxModule("browser", "轻量浏览器", "轻量网页浏览，支持应用内代理", Icons.Rounded.Public),
            "tvbox" to ToolboxModule("tvbox", "影视", "TVBox 多源点播与弹幕播放", Icons.Rounded.LiveTv),
            "novel_reader" to ToolboxModule("novel_reader", "阅读", "书城订阅与书架", Icons.AutoMirrored.Rounded.MenuBook),
            "base64" to ToolboxModule("base64", "Base64编码", "长文本分段换行、行号定位与双指缩放", Icons.Rounded.Code),
            "qr" to ToolboxModule("qr", "二维码工具", "生成美化、保存相册与相册识别", Icons.Rounded.QrCode2),
            "file_processor" to ToolboxModule("file_processor", "文件处理", "文件压缩与格式工厂二合一", Icons.Rounded.Transform),
            "pushgit" to ToolboxModule("pushgit", "PushGit", "上传压缩包、文件夹或文件至 GitHub", Icons.Rounded.CloudUpload),
            "ssh" to ToolboxModule("ssh", "SSH 工具", "服务器管理、SFTP 文件与终端", Icons.Rounded.Terminal)
        )
    }

    val effectiveItems = remember(homeItems, toolOrder, stashedTools) {
        if (homeItems.isNotEmpty() || stashedTools.isNotEmpty()) {
            homeItems
        } else {
            val list = toolOrder.mapNotNull { catalog[it] }.toMutableList()
            catalog.values.forEach { item ->
                if (list.none { it.id == item.id }) list.add(item)
            }
            list.map { HomeGridItem(id = "tool:${it.id}", isFolder = false, toolId = it.id) }
        }
    }

    var isEditMode by remember { mutableStateOf(false) }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var mergeTargetId by remember { mutableStateOf<String?>(null) }
    var mergeReadyTargetId by remember { mutableStateOf<String?>(null) }
    var mergeBlinkStep by remember { mutableIntStateOf(0) }
    var lastSwapTimeMs by remember { mutableLongStateOf(0L) }
    var edgeHoverTargetId by remember { mutableStateOf<String?>(null) }
    var edgeHoverStartMs by remember { mutableLongStateOf(0L) }
    var gapHoverTargetId by remember { mutableStateOf<String?>(null) }
    var gapHoverStartMs by remember { mutableLongStateOf(0L) }

    var openedFolderId by remember { mutableStateOf<String?>(null) }
    var cachedActiveFolder by remember { mutableStateOf<HomeGridItem?>(null) }
    var folderExitedToHome by remember { mutableStateOf(false) }
    var homeGridRootOrigin by remember { mutableStateOf(Offset.Zero) }
    var showStashedSheet by remember { mutableStateOf(false) }
    var weatherLocations by remember { mutableStateOf(loadSavedWeatherLocations(context)) }
    var weatherSlideDir by remember { mutableIntStateOf(1) }
    var selectedWeatherIdx by remember {
        mutableIntStateOf(loadSelectedWeatherLocationIndex(context).coerceIn(0, (weatherLocations.size - 1).coerceAtLeast(0)))
    }
    val activeWeatherLoc = weatherLocations.getOrElse(selectedWeatherIdx) { SavedWeatherLocation.AUTO }
    var homeWeather by remember { mutableStateOf<HomeWeatherSnapshot?>(loadCachedHomeWeather(context, activeWeatherLoc.id)) }
    var isLoadingWeather by remember { mutableStateOf(false) }
    var showWeatherDialog by remember { mutableStateOf(false) }
    var weatherRefreshTick by remember { mutableIntStateOf(0) }
    var forceWeatherRefresh by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        forceWeatherRefresh = true
        weatherRefreshTick++
    }

    LaunchedEffect(Unit) {
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasCoarse && !hasFine) {
            val prefs = context.getSharedPreferences("jools_weather_prefs", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("asked_location_perm", false)) {
                prefs.edit().putBoolean("asked_location_perm", true).apply()
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }
    }

    LaunchedEffect(activeWeatherLoc.id, weatherRefreshTick) {
        val cachedForLoc = loadCachedHomeWeather(context, activeWeatherLoc.id)
        homeWeather = cachedForLoc
        val force = forceWeatherRefresh
        forceWeatherRefresh = false
        if (!force && !shouldRefreshHomeWeather(context, activeWeatherLoc.id) && cachedForLoc != null && cachedForLoc.hours.isNotEmpty()) {
            return@LaunchedEffect
        }
        isLoadingWeather = true
        val fetched = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            fetchHomeWeatherSnapshot(context, activeWeatherLoc)
        }
        if (fetched != null) {
            homeWeather = fetched
            saveCachedHomeWeather(context, activeWeatherLoc.id, fetched)
        }
        isLoadingWeather = false
    }
    var editingItemKey by remember { mutableStateOf<String?>(null) }
    var editNameDraft by remember { mutableStateOf("") }
    var editIconType by remember { mutableStateOf("default") }
    var editIconValue by remember { mutableStateOf("") }

    val iconImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val key = editingItemKey ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            onSaveCustomIconImage(key, uri)?.let { savedPath ->
                editIconType = "image"
                editIconValue = savedPath
            }
        }
    }

    BackHandler(enabled = isEditMode) {
        isEditMode = false
        draggedId = null
        mergeTargetId = null
        mergeReadyTargetId = null
        onDragActiveChange(false)
    }

    val jiggleTransition = rememberInfiniteTransition(label = "homeJiggle")
    val jiggleAngle by jiggleTransition.animateFloat(
        initialValue = -1.7f,
        targetValue = 1.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 155, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "jiggleAngle"
    )

    LaunchedEffect(mergeTargetId) {
        val target = mergeTargetId
        if (target == null) {
            mergeBlinkStep = 0
            mergeReadyTargetId = null
        } else {
            mergeReadyTargetId = null
            mergeBlinkStep = 1
            kotlinx.coroutines.delay(95L)
            mergeBlinkStep = 2
            kotlinx.coroutines.delay(95L)
            mergeBlinkStep = 3
            kotlinx.coroutines.delay(95L)
            mergeBlinkStep = 4
            kotlinx.coroutines.delay(95L)
            mergeBlinkStep = 5
            mergeReadyTargetId = target
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val latestOnMove by rememberUpdatedState(onMoveHomeItem)
    val latestOnMerge by rememberUpdatedState(onMergeHomeItems)

    fun openCustomizeFor(key: String, defaultTitle: String) {
        val custom = toolCustomizations[key]
        editingItemKey = key
        editNameDraft = custom?.customName?.ifBlank { defaultTitle } ?: defaultTitle
        editIconType = custom?.iconType ?: "default"
        editIconValue = custom?.iconValue ?: ""
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(headerState.nestedScrollConnection)
        ) {
            SmoothCollapsingHeader(
                title = if (isEditMode) "编辑主页" else "Jools",
                collapseProgress = headerState.progress,
                subtitleFullWidth = true,
                subtitleContent = {
                    if (isEditMode) {
                        Text(
                            text = "拖动重排或叠放合并，点击改名换图标",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        val w = homeWeather
                        if (w == null && isLoadingWeather) {
                            val pulseTransition = rememberInfiniteTransition(label = "weatherLocPulse")
                            val pulseAlpha by pulseTransition.animateFloat(
                                initialValue = 0.38f,
                                targetValue = 1.0f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "weatherLocAlpha"
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .graphicsLayer { alpha = pulseAlpha }
                                    .clickable { showWeatherDialog = true }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "正在获取当前位置",
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            val textMeasurer = rememberTextMeasurer()
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val density = androidx.compose.ui.platform.LocalDensity.current
                                val availTextPx = with(density) { (maxWidth - (if (weatherLocations.size > 1) 66.dp else 30.dp)).coerceAtLeast(40.dp).toPx() }
                                val label = if (w != null) {
                                    val today = w.days.firstOrNull()
                                    val tempRange = if (today != null) "${today.minC}~${today.maxC}°C" else "${w.tempC}°C"
                                    val cond = if (today != null && today.desc != w.desc && today.desc.isNotBlank() && w.desc.isNotBlank()) {
                                        "${w.desc}到${today.desc}"
                                    } else {
                                        w.desc
                                    }
                                    val fullText = "${w.icon} ${w.city} · $tempRange $cond"
                                    val noIconText = "${w.city} · $tempRange $cond"
                                    val districtOnly = if (w.city.contains(" ")) {
                                        w.city.substringAfterLast(" ").trim().ifBlank { w.city }
                                    } else {
                                        w.city
                                    }
                                    val noCityText = "$districtOnly · $tempRange $cond"
                                    val style = TextStyle(fontSize = 12.5.sp)
                                    val candidates = listOf(fullText, noIconText, noCityText)
                                    candidates.firstOrNull { cand ->
                                        textMeasurer.measure(cand, style = style, maxLines = 1).size.width <= availTextPx
                                    } ?: noCityText
                                } else {
                                    "🌤️ 点击查看当地天气"
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .pointerInput(weatherLocations.size, selectedWeatherIdx) {
                                            if (weatherLocations.size <= 1) return@pointerInput
                                            var totalDragX = 0f
                                            var switched = false
                                            detectHorizontalDragGestures(
                                                onDragStart = {
                                                    totalDragX = 0f
                                                    switched = false
                                                },
                                                onHorizontalDrag = { change, dragAmount ->
                                                    totalDragX += dragAmount
                                                    if (!switched && kotlin.math.abs(totalDragX) > 26f) {
                                                        switched = true
                                                        change.consume()
                                                        val count = weatherLocations.size
                                                        val nextIdx = if (totalDragX < 0f) {
                                                            weatherSlideDir = 1
                                                            (selectedWeatherIdx + 1) % count
                                                        } else {
                                                            weatherSlideDir = -1
                                                            (selectedWeatherIdx - 1 + count) % count
                                                        }
                                                        selectedWeatherIdx = nextIdx
                                                        saveSelectedWeatherLocationIndex(context, nextIdx)
                                                    }
                                                }
                                            )
                                        }
                                ) {
                                    AnimatedContent(
                                        targetState = selectedWeatherIdx,
                                        transitionSpec = {
                                            val forward = weatherSlideDir >= 0
                                            (slideInHorizontally(animationSpec = tween(260)) { fullW ->
                                                if (forward) fullW else -fullW
                                            } + fadeIn(animationSpec = tween(220))).togetherWith(
                                                slideOutHorizontally(animationSpec = tween(260)) { fullW ->
                                                    if (forward) -fullW else fullW
                                                } + fadeOut(animationSpec = tween(180))
                                            )
                                        },
                                        label = "weatherCarousel",
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .clipToBounds()
                                            .clickable {
                                                showWeatherDialog = true
                                                if (homeWeather == null) {
                                                    forceWeatherRefresh = true
                                                    weatherRefreshTick++
                                                }
                                            }
                                    ) { _ ->
                                        Text(
                                            text = label,
                                            fontSize = 12.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                if (weatherLocations.size > 1) {
                                    val totalDots = weatherLocations.size
                                    val visibleCount = totalDots.coerceAtMost(3)
                                    val windowStart = if (totalDots <= 3) 0 else (selectedWeatherIdx - 1).coerceIn(0, totalDots - 3)
                                    val slotWidth = 9.dp
                                    val scrollOffset by animateDpAsState(
                                        targetValue = -(slotWidth * windowStart),
                                        animationSpec = tween(durationMillis = 240),
                                        label = "weatherDotsScroll"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 2.dp)
                                            .width(slotWidth * visibleCount)
                                            .height(10.dp)
                                            .clipToBounds(),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.offset(x = scrollOffset)
                                        ) {
                                            for (dotIdx in 0 until totalDots) {
                                                val dist = kotlin.math.abs(dotIdx - selectedWeatherIdx)
                                                val dotSize by animateDpAsState(
                                                    targetValue = when (dist) {
                                                        0 -> 6.dp
                                                        1 -> 4.dp
                                                        else -> 2.8.dp
                                                    },
                                                    animationSpec = tween(durationMillis = 220),
                                                    label = "weatherDotSize"
                                                )
                                                Box(
                                                    modifier = Modifier.width(slotWidth),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(dotSize)
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (dist == 0) MaterialTheme.colorScheme.primary
                                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                                    alpha = if (dist == 1) 0.42f else 0.25f
                                                                )
                                                            )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !isLoadingWeather) {
                                            forceWeatherRefresh = true
                                            weatherRefreshTick++
                                        }
                                ) {
                                    if (isLoadingWeather) {
                                        CircularProgressIndicator(
                                            strokeWidth = 1.6.dp,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "刷新天气",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                }
                            }
                        }
                    }
                },
                trailingAction = {
                    if (isEditMode) {
                        FilledTonalButton(
                            onClick = {
                                isEditMode = false
                                draggedId = null
                                mergeTargetId = null
                                mergeReadyTargetId = null
                                onDragActiveChange(false)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("完成", maxLines = 1)
                        }
                    } else {
                        IconButton(onClick = onOpenScanner, modifier = Modifier.liquidPress()) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = "扫描二维码",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            )

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns),
                userScrollEnabled = draggedId == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onGloballyPositioned { homeGridRootOrigin = it.positionInRoot() },
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = (if (stashedTools.isNotEmpty()) 78.dp else 16.dp) + bottomExtraPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(if (columns >= 3) 10.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (columns >= 3) 10.dp else 12.dp)
            ) {
                itemsIndexed(effectiveItems, key = { _, item -> item.id }) { idx, item ->
                    val corner = if (columns >= 3) 20.dp else 26.dp
                    val isDragging = draggedId == item.id
                    val isBlinkingDim = mergeTargetId == item.id && (mergeBlinkStep == 1 || mergeBlinkStep == 3)
                    val isMergeTarget = mergeReadyTargetId == item.id
                    val draggedToolForPreview = draggedId?.let { dId -> effectiveItems.firstOrNull { it.id == dId } }
                    val previewItem = if (isMergeTarget && draggedToolForPreview != null) {
                        val existingIds = if (item.isFolder) item.toolIds else listOf(item.toolId)
                        val addIds = if (draggedToolForPreview.isFolder) draggedToolForPreview.toolIds else listOf(draggedToolForPreview.toolId)
                        HomeGridItem(
                            id = item.id,
                            isFolder = true,
                            folderName = if (item.isFolder) item.folderName else "文件夹",
                            toolIds = (existingIds + addIds).distinct()
                        )
                    } else item

                    val custom = toolCustomizations[item.id]
                    val tool = if (!item.isFolder) catalog[item.toolId] else null
                    val displayTitle = if (item.isFolder) {
                        custom?.customName?.ifBlank { item.folderName } ?: item.folderName
                    } else {
                        custom?.customName?.ifBlank { tool?.title ?: item.toolId } ?: (tool?.title ?: item.toolId)
                    }
                    val displaySubtitle = if (item.isFolder) {
                        "${item.toolIds.size} 个已合并工具"
                    } else {
                        tool?.subtitle ?: ""
                    }

                    val floatScale by animateFloatAsState(
                        targetValue = when {
                            isDragging -> 1.06f
                            isMergeTarget -> 1.08f
                            else -> 1f
                        },
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                        label = "toolFloatScale"
                    )
                    val blinkAlpha by animateFloatAsState(
                        targetValue = if (isBlinkingDim) 0.25f else 1f,
                        animationSpec = tween(durationMillis = 80, easing = FastOutSlowInEasing),
                        label = "toolBlinkAlpha"
                    )

                    val latestItem by rememberUpdatedState(item)
                    val latestDisplayTitle by rememberUpdatedState(displayTitle)
                    val phaseSign = if (idx % 2 == 0) 1f else -1f

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 10f else 0f)
                            .then(
                                if (!isDragging) {
                                    Modifier.animateItem(
                                        placementSpec = spring(
                                            dampingRatio = 0.76f,
                                            stiffness = Spring.StiffnessMediumLow,
                                            visibilityThreshold = IntOffset(1, 1)
                                        )
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            // 统一手势：未编辑时短按打开、长按进入编辑且不松手可直接拖动；编辑态下短按改名/开文件夹、拖动排序或合并
                            .pointerInput(item.id) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val touchSlop = viewConfiguration.touchSlop
                                    var pointerId = down.id
                                    var totalDelta = Offset.Zero
                                    var startedDrag = false
                                    var upChange: PointerInputChange? = null

                                    if (!isEditMode) {
                                        val timedOut = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == pointerId }
                                                    ?: event.changes.firstOrNull { it.pressed }
                                                if (change == null || !change.pressed) {
                                                    upChange = change
                                                    return@withTimeoutOrNull false
                                                }
                                                pointerId = change.id
                                                totalDelta += change.positionChange()
                                                if (totalDelta.getDistance() > touchSlop) {
                                                    return@withTimeoutOrNull false
                                                }
                                            }
                                            @Suppress("UNREACHABLE_CODE")
                                            false
                                        }

                                        if (timedOut == null) {
                                            isEditMode = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                                            var dragTriggerDelta = Offset.Zero
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == pointerId }
                                                    ?: event.changes.firstOrNull { it.pressed }
                                                if (change == null || !change.pressed) {
                                                    break
                                                }
                                                pointerId = change.id
                                                dragTriggerDelta += change.positionChange()
                                                if (dragTriggerDelta.getDistance() > touchSlop * 0.6f) {
                                                    change.consume()
                                                    startedDrag = true
                                                    break
                                                }
                                            }
                                        } else {
                                            val up = upChange
                                            if (up != null && !up.isConsumed && totalDelta.getDistance() <= touchSlop) {
                                                if (item.isFolder) {
                                                    openedFolderId = item.id
                                                } else {
                                                    onOpenTool(latestItem.toolId)
                                                }
                                            }
                                            return@awaitEachGesture
                                        }
                                    } else {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                                ?: event.changes.firstOrNull { it.pressed }
                                            if (change == null || !change.pressed) {
                                                upChange = change
                                                break
                                            }
                                            pointerId = change.id
                                            totalDelta += change.positionChange()
                                            if (totalDelta.getDistance() > touchSlop) {
                                                change.consume()
                                                startedDrag = true
                                                break
                                            }
                                        }

                                        if (!startedDrag) {
                                            val up = upChange
                                            if (up != null && !up.isConsumed && draggedId == null) {
                                                if (item.isFolder) {
                                                    openedFolderId = item.id
                                                } else {
                                                    openCustomizeFor(latestItem.id, latestDisplayTitle)
                                                }
                                            }
                                            return@awaitEachGesture
                                        }
                                    }

                                    if (!startedDrag) return@awaitEachGesture

                                    draggedId = item.id
                                    onDragActiveChange(true)
                                    dragOffset = Offset.Zero
                                    mergeTargetId = null
                                    mergeReadyTargetId = null
                                    edgeHoverTargetId = null
                                    gapHoverTargetId = null
                                    lastSwapTimeMs = 0L
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                                ?: event.changes.firstOrNull { it.pressed }
                                            if (change == null || !change.pressed) {
                                                val targetM = mergeReadyTargetId
                                                val visibleItems = gridState.layoutInfo.visibleItemsInfo
                                                val dInfo = visibleItems.firstOrNull { it.key == item.id }
                                                val tInfo = targetM?.let { tid -> visibleItems.firstOrNull { it.key == tid } }
                                                if (dInfo != null && tInfo != null && dInfo.index != tInfo.index) {
                                                    latestOnMerge(dInfo.index, tInfo.index)
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                                break
                                            }
                                            pointerId = change.id
                                            val dragAmount = change.positionChange()
                                            if (dragAmount != Offset.Zero) {
                                                change.consume()
                                                dragOffset += dragAmount

                                                val visibleItems = gridState.layoutInfo.visibleItemsInfo
                                                val draggedInfo = visibleItems.firstOrNull { it.key == item.id } ?: continue

                                                val draggedCenter = Offset(
                                                    x = draggedInfo.offset.x + draggedInfo.size.width / 2f + dragOffset.x,
                                                    y = draggedInfo.offset.y + draggedInfo.size.height / 2f + dragOffset.y
                                                )

                                                val targetInfo = visibleItems.firstOrNull { info ->
                                                    info.key != item.id &&
                                                        draggedCenter.x >= info.offset.x &&
                                                        draggedCenter.x <= info.offset.x + info.size.width &&
                                                        draggedCenter.y >= info.offset.y &&
                                                        draggedCenter.y <= info.offset.y + info.size.height
                                                }

                                                val now = SystemClock.elapsedRealtime()
                                                if (targetInfo != null) {
                                                    gapHoverTargetId = null
                                                    val tKey = targetInfo.key as? String
                                                    val cx = targetInfo.offset.x + targetInfo.size.width / 2f
                                                    val cy = targetInfo.offset.y + targetInfo.size.height / 2f
                                                    val inCenterMergeZone =
                                                        kotlin.math.abs(draggedCenter.x - cx) <= targetInfo.size.width * 0.38f &&
                                                        kotlin.math.abs(draggedCenter.y - cy) <= targetInfo.size.height * 0.38f

                                                    if (inCenterMergeZone) {
                                                        if (mergeTargetId != tKey) {
                                                            mergeTargetId = tKey
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                        edgeHoverTargetId = null
                                                    } else {
                                                        mergeTargetId = null
                                                        if (edgeHoverTargetId != tKey) {
                                                            edgeHoverTargetId = tKey
                                                            edgeHoverStartMs = now
                                                        } else if (targetInfo.index != draggedInfo.index &&
                                                            now - edgeHoverStartMs >= 220L &&
                                                            now - lastSwapTimeMs > 200L
                                                        ) {
                                                            lastSwapTimeMs = now
                                                            edgeHoverTargetId = null
                                                            latestOnMove(draggedInfo.index, targetInfo.index)
                                                            dragOffset += Offset(
                                                                x = (draggedInfo.offset.x - targetInfo.offset.x).toFloat(),
                                                                y = (draggedInfo.offset.y - targetInfo.offset.y).toFloat()
                                                            )
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                } else {
                                                    mergeTargetId = null
                                                    edgeHoverTargetId = null
                                                    if (now - lastSwapTimeMs > 200L) {
                                                        val nearest = visibleItems
                                                            .filter { it.key != item.id }
                                                            .minByOrNull { info ->
                                                                val cx = info.offset.x + info.size.width / 2f
                                                                val cy = info.offset.y + info.size.height / 2f
                                                                kotlin.math.hypot((draggedCenter.x - cx).toDouble(), (draggedCenter.y - cy).toDouble())
                                                            }
                                                        if (nearest != null && nearest.index != draggedInfo.index) {
                                                            val nKey = nearest.key as? String
                                                            val ncx = nearest.offset.x + nearest.size.width / 2f
                                                            val ncy = nearest.offset.y + nearest.size.height / 2f
                                                            val dcx = draggedInfo.offset.x + draggedInfo.size.width / 2f
                                                            val dcy = draggedInfo.offset.y + draggedInfo.size.height / 2f
                                                            val distToNearest = kotlin.math.hypot((draggedCenter.x - ncx).toDouble(), (draggedCenter.y - ncy).toDouble())
                                                            val distToSelf = kotlin.math.hypot((draggedCenter.x - dcx).toDouble(), (draggedCenter.y - dcy).toDouble())
                                                            if (distToNearest < distToSelf) {
                                                                if (gapHoverTargetId != nKey) {
                                                                    gapHoverTargetId = nKey
                                                                    gapHoverStartMs = now
                                                                } else if (now - gapHoverStartMs >= 180L) {
                                                                    lastSwapTimeMs = now
                                                                    gapHoverTargetId = null
                                                                    latestOnMove(draggedInfo.index, nearest.index)
                                                                    dragOffset += Offset(
                                                                        x = (draggedInfo.offset.x - nearest.offset.x).toFloat(),
                                                                        y = (draggedInfo.offset.y - nearest.offset.y).toFloat()
                                                                    )
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                }
                                                            } else {
                                                                gapHoverTargetId = null
                                                            }
                                                        } else {
                                                            gapHoverTargetId = null
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } finally {
                                        draggedId = null
                                        mergeTargetId = null
                                        mergeReadyTargetId = null
                                        edgeHoverTargetId = null
                                        gapHoverTargetId = null
                                        onDragActiveChange(false)
                                        dragOffset = Offset.Zero
                                    }
                                }
                            }
                    ) {
                        Card(
                            shape = RoundedCornerShape(corner),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isMergeTarget) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f) else visuals.cardContainerColor,
                                contentColor = visuals.cardContentColor
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (columns >= 2) {
                                        Modifier.height(
                                            when (columns) {
                                                4 -> 114.dp
                                                3 -> 124.dp
                                                else -> 146.dp
                                            }
                                        )
                                    } else Modifier
                                )
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationX = dragOffset.x
                                        translationY = dragOffset.y
                                    }
                                    if (isEditMode && !isDragging) {
                                        rotationZ = jiggleAngle * phaseSign
                                    }
                                    alpha = if (isDragging && folderExitedToHome) 0f else blinkAlpha
                                    scaleX = floatScale
                                    scaleY = floatScale
                                }
                                .then(
                                    if (isMergeTarget) {
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(corner))
                                    } else Modifier
                                )
                                .clip(RoundedCornerShape(corner))
                                .liquidGlassSurface(corner)
                        ) {
                            if (columns == 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HomeItemIconBox(
                                        item = previewItem,
                                        catalog = catalog,
                                        customization = custom,
                                        size = 52.dp,
                                        corner = 16.dp
                                    )
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayTitle,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = visuals.cardContentColor,
                                            maxLines = if (item.isFolder) 2 else 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = displaySubtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = if (columns == 4) 8.dp else 14.dp,
                                            vertical = if (columns == 4) 14.dp else 16.dp
                                        ),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    HomeItemIconBox(
                                        item = previewItem,
                                        catalog = catalog,
                                        customization = custom,
                                        size = if (columns == 4) 42.dp else 48.dp,
                                        corner = if (columns >= 3) 14.dp else 16.dp
                                    )
                                    Spacer(modifier = Modifier.height(if (columns == 4) 8.dp else 10.dp))
                                    SingleLineAutoScaleMarqueeText(
                                        text = displayTitle,
                                        baseStyle = if (columns >= 3) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                                        color = visuals.cardContentColor,
                                        allowTwoLineFallback = item.isFolder,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (columns == 2) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = displaySubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // 编辑模式下右上角显示「收纳」按钮
                        if (isEditMode && !isDragging) {
                            Surface(
                                onClick = {
                                    onStashHomeItem(item.id)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 4.dp, y = (-4).dp)
                            ) {
                                Text(
                                    text = "收纳",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 主页最下方正中央：已收纳工具药丸图标
        if (stashedTools.isNotEmpty() || isEditMode) {
            Surface(
                onClick = {
                    showStashedSheet = true
                },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp + bottomExtraPadding)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (stashedTools.isEmpty()) "已收纳工具 (0)" else "已收纳工具 (${stashedTools.size})",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1
                    )
                }
            }
        }
    

    // 文件夹展开浮层（同窗口全屏无裁剪，拖出文件夹后立即自动隐去并无缝在桌面继续拖动排序或合并）
    val liveActiveFolder = effectiveItems.firstOrNull { it.id == openedFolderId && it.isFolder }
    if (liveActiveFolder != null) {
        cachedActiveFolder = liveActiveFolder
    }
    val activeFolder = liveActiveFolder ?: if (folderExitedToHome) cachedActiveFolder else null
    if (openedFolderId != null && activeFolder != null) {
        var folderCardBounds by remember(activeFolder.id) { mutableStateOf<Rect?>(null) }
        var folderToolBounds by remember(activeFolder.id) { mutableStateOf<Map<String, Rect>>(emptyMap()) }
        var folderDraggedTool by remember { mutableStateOf<String?>(null) }
        var folderDragOffset by remember { mutableStateOf(Offset.Zero) }
        val folderCustom = toolCustomizations[activeFolder.id]
        val folderDisplayTitle = folderCustom?.customName?.ifBlank { activeFolder.folderName } ?: activeFolder.folderName
        var isRenamingFolder by remember(activeFolder.id) { mutableStateOf(false) }
        var folderRenameDraft by remember(activeFolder.id) { mutableStateOf(folderDisplayTitle) }
        val folderTitleFocusRequester = remember { FocusRequester() }

        fun commitFolderRename() {
            if (isRenamingFolder) {
                onUpdateCustomization(
                    activeFolder.id,
                    folderRenameDraft,
                    folderCustom?.iconType ?: "default",
                    folderCustom?.iconValue ?: ""
                )
                isRenamingFolder = false
            }
        }

        fun updateExitedHomeDrag(homeKey: String, draggedCenterInRoot: Offset) {
            val draggedCenter = draggedCenterInRoot - homeGridRootOrigin
            val visibleItems = gridState.layoutInfo.visibleItemsInfo
            val targetInfo = visibleItems.firstOrNull { info ->
                info.key != homeKey &&
                    draggedCenter.x >= info.offset.x &&
                    draggedCenter.x <= info.offset.x + info.size.width &&
                    draggedCenter.y >= info.offset.y &&
                    draggedCenter.y <= info.offset.y + info.size.height
            }
            val now = SystemClock.elapsedRealtime()
            if (targetInfo != null) {
                gapHoverTargetId = null
                val tKey = targetInfo.key as? String
                val cx = targetInfo.offset.x + targetInfo.size.width / 2f
                val cy = targetInfo.offset.y + targetInfo.size.height / 2f
                val inCenterMergeZone =
                    kotlin.math.abs(draggedCenter.x - cx) <= targetInfo.size.width * 0.34f &&
                    kotlin.math.abs(draggedCenter.y - cy) <= targetInfo.size.height * 0.34f
                if (inCenterMergeZone) {
                    if (mergeTargetId != tKey) {
                        mergeTargetId = tKey
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    edgeHoverTargetId = null
                } else {
                    mergeTargetId = null
                    if (edgeHoverTargetId != tKey) {
                        edgeHoverTargetId = tKey
                        edgeHoverStartMs = now
                    } else if (now - edgeHoverStartMs >= 130L && now - lastSwapTimeMs > 160L) {
                        val dInfo = visibleItems.firstOrNull { it.key == homeKey }
                        if (dInfo != null && dInfo.index != targetInfo.index) {
                            lastSwapTimeMs = now
                            edgeHoverTargetId = null
                            latestOnMove(dInfo.index, targetInfo.index)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
            } else {
                mergeTargetId = null
                edgeHoverTargetId = null
                if (now - lastSwapTimeMs > 160L) {
                    val dInfo = visibleItems.firstOrNull { it.key == homeKey }
                    val nearest = visibleItems
                        .filter { it.key != homeKey }
                        .minByOrNull { info ->
                            val cx = info.offset.x + info.size.width / 2f
                            val cy = info.offset.y + info.size.height / 2f
                            kotlin.math.hypot((draggedCenter.x - cx).toDouble(), (draggedCenter.y - cy).toDouble())
                        }
                    if (dInfo != null && nearest != null) {
                        val nCx = nearest.offset.x + nearest.size.width / 2f
                        val nCy = nearest.offset.y + nearest.size.height / 2f
                        val dCx = dInfo.offset.x + dInfo.size.width / 2f
                        val dCy = dInfo.offset.y + dInfo.size.height / 2f
                        val distNearest = kotlin.math.hypot((draggedCenter.x - nCx).toDouble(), (draggedCenter.y - nCy).toDouble())
                        val distSelf = kotlin.math.hypot((draggedCenter.x - dCx).toDouble(), (draggedCenter.y - dCy).toDouble())
                        if (distNearest < distSelf) {
                            val nKey = nearest.key as? String
                            if (gapHoverTargetId != nKey) {
                                gapHoverTargetId = nKey
                                gapHoverStartMs = now
                            } else if (now - gapHoverStartMs >= 100L) {
                                lastSwapTimeMs = now
                                gapHoverTargetId = null
                                latestOnMove(dInfo.index, nearest.index)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        } else {
                            gapHoverTargetId = null
                        }
                    } else {
                        gapHoverTargetId = null
                    }
                }
            }
        }

        LaunchedEffect(isRenamingFolder) {
            if (isRenamingFolder) {
                folderTitleFocusRequester.requestFocus()
            }
        }

        var overlayRootOrigin by remember { mutableStateOf(Offset.Zero) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(200f)
                .onGloballyPositioned { overlayRootOrigin = it.positionInRoot() }
        ) {
            val bgInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (folderExitedToHome) 0f else 1f }
                    .background(androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(
                        enabled = !folderExitedToHome,
                        interactionSource = bgInteraction,
                        indication = null
                    ) {
                        if (folderDraggedTool == null) {
                            commitFolderRename()
                            openedFolderId = null
                            cachedActiveFolder = null
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .onGloballyPositioned { coords ->
                            folderCardBounds = coords.boundsInRoot()
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* 阻止点击卡片空白处误关闭 */ }
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isRenamingFolder) {
                                OutlinedTextField(
                                    value = folderRenameDraft,
                                    onValueChange = { folderRenameDraft = it },
                                    singleLine = true,
                                    placeholder = { Text("文件夹名称") },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { commitFolderRename() }),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(folderTitleFocusRequester)
                                )
                                IconButton(onClick = { commitFolderRename() }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Check, contentDescription = "保存名称", modifier = Modifier.size(18.dp))
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            folderRenameDraft = if (folderDisplayTitle == "文件夹") "" else folderDisplayTitle
                                            isRenamingFolder = true
                                        }
                                ) {
                                    Text(
                                        text = folderDisplayTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "重命名文件夹",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            if (isEditMode && !isRenamingFolder) {
                                TextButton(onClick = { openCustomizeFor(activeFolder.id, folderDisplayTitle) }) {
                                    Text("改名/图标", maxLines = 1)
                                }
                            }
                            IconButton(
                                onClick = {
                                    commitFolderRename()
                                    openedFolderId = null
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
                            }
                        }

                        if (isEditMode) {
                            Text(
                                text = "拖动图标至文件夹外即可移出并关闭文件夹",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            activeFolder.toolIds.forEachIndexed { fIdx, tid ->
                                val t = catalog[tid] ?: return@forEachIndexed
                                val tKey = "tool:$tid"
                                val tCustom = toolCustomizations[tKey]
                                val tTitle = tCustom?.customName?.ifBlank { t.title } ?: t.title
                                val isFDragging = folderDraggedTool == tid
                                val sign = if (fIdx % 2 == 0) 1f else -1f

                                Box(
                                    modifier = Modifier
                                        .width(82.dp)
                                        .onGloballyPositioned { coords ->
                                            folderToolBounds = folderToolBounds + (tid to coords.boundsInRoot())
                                        }
                                        .graphicsLayer {
                                            alpha = if (isFDragging) 0f else 1f
                                            if (isEditMode && !isFDragging) {
                                                rotationZ = jiggleAngle * sign
                                            }
                                        }
                                        .pointerInput(tid) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                val touchSlop = viewConfiguration.touchSlop
                                                var pointerId = down.id
                                                var totalDelta = Offset.Zero
                                                var startedDrag = false
                                                var upChange: PointerInputChange? = null

                                                if (!isEditMode) {
                                                    val timedOut = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                                        while (true) {
                                                            val event = awaitPointerEvent()
                                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                                                ?: event.changes.firstOrNull { it.pressed }
                                                            if (change == null || !change.pressed) {
                                                                upChange = change
                                                                return@withTimeoutOrNull false
                                                            }
                                                            pointerId = change.id
                                                            totalDelta += change.positionChange()
                                                            if (totalDelta.getDistance() > touchSlop) {
                                                                return@withTimeoutOrNull false
                                                            }
                                                        }
                                                        @Suppress("UNREACHABLE_CODE")
                                                        false
                                                    }
                                                    if (timedOut == null) {
                                                        isEditMode = true
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        var dragTriggerDelta = Offset.Zero
                                                        while (true) {
                                                            val event = awaitPointerEvent()
                                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                                                ?: event.changes.firstOrNull { it.pressed }
                                                            if (change == null || !change.pressed) break
                                                            pointerId = change.id
                                                            dragTriggerDelta += change.positionChange()
                                                            if (dragTriggerDelta.getDistance() > touchSlop * 0.6f) {
                                                                change.consume()
                                                                startedDrag = true
                                                                break
                                                            }
                                                        }
                                                    } else {
                                                        val up = upChange
                                                        if (up != null && !up.isConsumed && totalDelta.getDistance() <= touchSlop) {
                                                            up.consume()
                                                            if (isRenamingFolder) {
                                                                commitFolderRename()
                                                            } else {
                                                                openedFolderId = null
                                                                cachedActiveFolder = null
                                                                onOpenTool(tid)
                                                            }
                                                        }
                                                        return@awaitEachGesture
                                                    }
                                                } else {
                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                                            ?: event.changes.firstOrNull { it.pressed }
                                                        if (change == null || !change.pressed) {
                                                            upChange = change
                                                            break
                                                        }
                                                        pointerId = change.id
                                                        totalDelta += change.positionChange()
                                                        if (totalDelta.getDistance() > touchSlop * 0.6f) {
                                                            change.consume()
                                                            startedDrag = true
                                                            break
                                                        }
                                                    }
                                                    if (!startedDrag) {
                                                        val up = upChange
                                                        if (up != null && !up.isConsumed && totalDelta.getDistance() <= touchSlop) {
                                                            up.consume()
                                                            commitFolderRename()
                                                            openCustomizeFor(tKey, tTitle)
                                                        }
                                                        return@awaitEachGesture
                                                    }
                                                }

                                                if (!startedDrag) return@awaitEachGesture

                                                folderDraggedTool = tid
                                                folderDragOffset = Offset.Zero
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                                                try {
                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                                            ?: event.changes.firstOrNull { it.pressed }
                                                        if (change == null || !change.pressed) {
                                                            val homeKey = "tool:$tid"
                                                            if (folderExitedToHome) {
                                                                val targetM = mergeReadyTargetId
                                                                val visibleItems = gridState.layoutInfo.visibleItemsInfo
                                                                val dInfo = visibleItems.firstOrNull { it.key == homeKey }
                                                                val tInfo = targetM?.let { mKey -> visibleItems.firstOrNull { it.key == mKey } }
                                                                if (dInfo != null && tInfo != null && dInfo.index != tInfo.index) {
                                                                    latestOnMerge(dInfo.index, tInfo.index)
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                }
                                                                draggedId = null
                                                                mergeTargetId = null
                                                                mergeReadyTargetId = null
                                                                edgeHoverTargetId = null
                                                                gapHoverTargetId = null
                                                                onDragActiveChange(false)
                                                                openedFolderId = null
                                                                cachedActiveFolder = null
                                                                folderExitedToHome = false
                                                            } else {
                                                                val cardRect = folderCardBounds
                                                                val itemRect = folderToolBounds[tid]
                                                                val draggedCenter = itemRect?.let {
                                                                    Offset(it.center.x + folderDragOffset.x, it.center.y + folderDragOffset.y)
                                                                }
                                                                val dist = kotlin.math.hypot(folderDragOffset.x.toDouble(), folderDragOffset.y.toDouble())
                                                                val isOutside = if (cardRect != null && draggedCenter != null) {
                                                                    !cardRect.contains(draggedCenter)
                                                                } else {
                                                                    dist >= 160.0
                                                                }
                                                                if (isOutside) {
                                                                    onRemoveFromFolder(activeFolder.id, tid)
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    openedFolderId = null
                                                                    cachedActiveFolder = null
                                                                }
                                                            }
                                                            break
                                                        }
                                                        pointerId = change.id
                                                        val amt = change.positionChange()
                                                        if (amt != Offset.Zero) {
                                                            change.consume()
                                                            folderDragOffset += amt
                                                            val cardRect = folderCardBounds
                                                            val itemRect = folderToolBounds[tid]
                                                            val draggedCenter = itemRect?.let {
                                                                Offset(it.center.x + folderDragOffset.x, it.center.y + folderDragOffset.y)
                                                            }
                                                            val homeKey = "tool:$tid"
                                                            if (!folderExitedToHome && cardRect != null && draggedCenter != null && !cardRect.contains(draggedCenter)) {
                                                                folderExitedToHome = true
                                                                draggedId = homeKey
                                                                onDragActiveChange(true)
                                                                onRemoveFromFolder(activeFolder.id, tid)
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            }
                                                            if (folderExitedToHome && draggedCenter != null) {
                                                                updateExitedHomeDrag(homeKey, draggedCenter)
                                                            }
                                                        }
                                                    }
                                                } finally {
                                                    if (folderExitedToHome) {
                                                        draggedId = null
                                                        mergeTargetId = null
                                                        mergeReadyTargetId = null
                                                        onDragActiveChange(false)
                                                        openedFolderId = null
                                                        cachedActiveFolder = null
                                                        folderExitedToHome = false
                                                    }
                                                    folderDraggedTool = null
                                                    folderDragOffset = Offset.Zero
                                                }
                                            }
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        HomeItemIconBox(
                                            item = HomeGridItem(id = tKey, isFolder = false, toolId = tid),
                                            catalog = catalog,
                                            customization = tCustom,
                                            size = 46.dp,
                                            corner = 14.dp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = tTitle,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    if (isEditMode && !isFDragging) {
                                        Surface(
                                            onClick = {
                                                onStashToolFromFolder(activeFolder.id, tid)
                                                if (activeFolder.toolIds.size <= 2) openedFolderId = null
                                            },
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp)
                                        ) {
                                            Text(
                                                text = "收纳",
                                                fontSize = 9.sp,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

            }

            // 顶层无裁剪浮层渲染正在拖动的图标（独立于文件夹背景 alpha，拖出到桌面后依然清晰跟随手指）
            val activeDragTid = folderDraggedTool
            val activeDragBounds = activeDragTid?.let { folderToolBounds[it] }
            val activeDragTool = activeDragTid?.let { catalog[it] }
            if (activeDragTid != null && activeDragBounds != null && activeDragTool != null) {
                val tKey = "tool:$activeDragTid"
                val tCustom = toolCustomizations[tKey]
                val tTitle = tCustom?.customName?.ifBlank { activeDragTool.title } ?: activeDragTool.title
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                (activeDragBounds.left - overlayRootOrigin.x + folderDragOffset.x).roundToInt(),
                                (activeDragBounds.top - overlayRootOrigin.y + folderDragOffset.y).roundToInt()
                            )
                        }
                        .width(82.dp)
                        .graphicsLayer {
                            scaleX = 1.08f
                            scaleY = 1.08f
                        }
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        HomeItemIconBox(
                            item = HomeGridItem(id = tKey, isFolder = false, toolId = activeDragTid),
                            catalog = catalog,
                            customization = tCustom,
                            size = 46.dp,
                            corner = 14.dp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tTitle,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    // 取消编辑后点击底部药丸展开：已收纳工具列表
    }

    if (showStashedSheet) {
        AlertDialog(
            onDismissRequest = { showStashedSheet = false },
            title = { Text("已收纳工具 (${stashedTools.size})") },
            text = {
                if (stashedTools.isEmpty()) {
                    Text("暂无已收纳的工具", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        stashedTools.forEach { tid ->
                            val t = catalog[tid] ?: return@forEach
                            val tKey = "tool:$tid"
                            val tCustom = toolCustomizations[tKey]
                            val tTitle = tCustom?.customName?.ifBlank { t.title } ?: t.title
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showStashedSheet = false
                                        onOpenTool(tid)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HomeItemIconBox(
                                        item = HomeGridItem(id = tKey, isFolder = false, toolId = tid),
                                        catalog = catalog,
                                        customization = tCustom,
                                        size = 38.dp,
                                        corner = 10.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = tTitle,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    TextButton(onClick = { onUnstashTool(tid) }) {
                                        Text("移回主页", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStashedSheet = false }) { Text("关闭") }
            }
        )
    }

    // 编辑模式下点击图标：重命名 & 更改图标（图片 / 符号 / Emoji / 默认）
    if (showWeatherDialog) {
        HomeWeatherForecastDialog(
            weather = homeWeather,
            isLoading = isLoadingWeather,
            locations = weatherLocations,
            selectedIndex = selectedWeatherIdx,
            onSelectLocation = { idx ->
                val safeIdx = idx.coerceIn(0, (weatherLocations.size - 1).coerceAtLeast(0))
                selectedWeatherIdx = safeIdx
                saveSelectedWeatherLocationIndex(context, safeIdx)
            },
            onAddLocation = { cand ->
                val newLoc = SavedWeatherLocation(
                    id = "${cand.lat}_${cand.lon}",
                    name = cand.displayName,
                    lat = cand.lat,
                    lon = cand.lon
                )
                val existingIdx = weatherLocations.indexOfFirst { it.id == newLoc.id || it.name == newLoc.name }
                if (existingIdx >= 0) {
                    selectedWeatherIdx = existingIdx
                    saveSelectedWeatherLocationIndex(context, existingIdx)
                } else {
                    val updated = weatherLocations + newLoc
                    weatherLocations = updated
                    saveWeatherLocations(context, updated)
                    val idx = updated.lastIndex
                    selectedWeatherIdx = idx
                    saveSelectedWeatherLocationIndex(context, idx)
                }
            },
            onRemoveLocation = { idx ->
                if (idx in weatherLocations.indices && !weatherLocations[idx].isAuto) {
                    val activeId = weatherLocations.getOrNull(selectedWeatherIdx)?.id
                    val updated = weatherLocations.toMutableList().apply { removeAt(idx) }
                    weatherLocations = updated
                    saveWeatherLocations(context, updated)
                    val nextIdx = updated.indexOfFirst { it.id == activeId }
                        .takeIf { it >= 0 }
                        ?: selectedWeatherIdx.coerceIn(0, (updated.size - 1).coerceAtLeast(0))
                    selectedWeatherIdx = nextIdx
                    saveSelectedWeatherLocationIndex(context, nextIdx)
                }
            },
            onMoveLocation = { fromIdx, toIdx ->
                if (fromIdx in weatherLocations.indices && toIdx in weatherLocations.indices && fromIdx != toIdx) {
                    val activeId = weatherLocations.getOrNull(selectedWeatherIdx)?.id
                    val updated = weatherLocations.toMutableList()
                    val moved = updated.removeAt(fromIdx)
                    updated.add(toIdx, moved)
                    weatherLocations = updated
                    saveWeatherLocations(context, updated)
                    val nextIdx = updated.indexOfFirst { it.id == activeId }
                    if (nextIdx >= 0) {
                        selectedWeatherIdx = nextIdx
                        saveSelectedWeatherLocationIndex(context, nextIdx)
                    }
                }
            },
            onRefresh = { forceWeatherRefresh = true; weatherRefreshTick++ },
            onDismiss = { showWeatherDialog = false }
        )
    }

    editingItemKey?.let { key ->
        AlertDialog(
            onDismissRequest = { editingItemKey = null },
            title = { Text("自定义图标与名称") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = editNameDraft,
                        onValueChange = { editNameDraft = it },
                        label = { Text("自定义名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("图标类型", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "default" to "默认",
                            "image" to "自定义图片",
                            "symbol" to "符号",
                            "emoji" to "自定义文本或表情"
                        ).forEach { (type, label) ->
                            FilterChip(
                                selected = editIconType == type,
                                onClick = {
                                    editIconType = type
                                    if (type == "default") editIconValue = ""
                                    if (type == "image") iconImagePicker.launch("image/*")
                                },
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }

                    when (editIconType) {
                        "image" -> {
                            OutlinedButton(
                                onClick = { iconImagePicker.launch("image/*") },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (editIconValue.isNotBlank()) "重新选择图片" else "从相册/文件选择图片")
                            }
                        }
                        "symbol" -> {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BUILTIN_SYMBOLS.forEach { (symKey, symVec) ->
                                    val sel = editIconValue == symKey
                                    Surface(
                                        onClick = { editIconValue = symKey },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = symVec,
                                            contentDescription = symKey,
                                            tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(9.dp)
                                        )
                                    }
                                }
                            }
                        }
                        "emoji" -> {
                            OutlinedTextField(
                                value = editIconValue,
                                onValueChange = { editIconValue = it.take(8) },
                                label = { Text("输入自定义文本或表情") },
                                placeholder = { Text("例如：书、SSH、🚀") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateCustomization(key, editNameDraft, editIconType, editIconValue)
                    editingItemKey = null
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingItemKey = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun HomeItemIconBox(
    item: HomeGridItem,
    catalog: Map<String, ToolboxModule>,
    customization: ToolCustomization?,
    size: Dp,
    corner: Dp
) {
    val iconType = customization?.iconType ?: "default"
    val iconValue = customization?.iconValue ?: ""

    Surface(
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(size)
    ) {
        when {
            iconType == "image" && iconValue.isNotBlank() && File(iconValue).exists() -> {
                val bmp = remember(iconValue) { BitmapFactory.decodeFile(iconValue) }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.padding(10.dp))
                }
            }
            iconType == "emoji" && iconValue.isNotBlank() -> {
                val scaleFactor = when {
                    iconValue.length <= 2 -> 0.50f
                    iconValue.length <= 4 -> 0.34f
                    else -> 0.26f
                }
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp)) {
                    Text(
                        text = iconValue,
                        fontSize = (size.value * scaleFactor).sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            iconType == "symbol" && iconValue.isNotBlank() -> {
                val vec = BUILTIN_SYMBOLS.firstOrNull { it.first == iconValue }?.second ?: Icons.Rounded.Star
                Icon(
                    imageVector = vec,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(size * 0.24f)
                )
            }
            item.isFolder -> {
                // 文件夹默认显示内部前 4 个小图标网格预览
                Column(
                    modifier = Modifier.fillMaxSize().padding(size * 0.16f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val previewIds = item.toolIds.take(4)
                    for (row in 0..1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            for (col in 0..1) {
                                val pIdx = row * 2 + col
                                val tid = previewIds.getOrNull(pIdx)
                                val mod = tid?.let { catalog[it] }
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (mod != null) {
                                        Icon(
                                            imageVector = mod.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(size * 0.28f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                val tool = catalog[item.toolId]
                Icon(
                    imageVector = tool?.icon ?: Icons.Rounded.Build,
                    contentDescription = tool?.title,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(size * 0.24f)
                )
            }
        }
    }
}

@Composable
private fun SingleLineAutoScaleMarqueeText(
    text: String,
    baseStyle: TextStyle,
    color: androidx.compose.ui.graphics.Color,
    allowTwoLineFallback: Boolean = false,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val maxWidthPx = constraints.maxWidth
        val styledBase = baseStyle.copy(fontWeight = FontWeight.SemiBold)

        val (fittedStyle, needsMarquee) = remember(text, styledBase, maxWidthPx) {
            if (maxWidthPx <= 0) {
                styledBase to false
            } else {
                var chosenScale = 1.0f
                var fits = false
                var s = 1.0f
                while (s >= 0.799f) {
                    val candidate = styledBase.copy(fontSize = styledBase.fontSize * s)
                    val measured = textMeasurer.measure(
                        text = text,
                        style = candidate,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (measured.size.width <= maxWidthPx) {
                        chosenScale = s
                        fits = true
                        break
                    }
                    s -= 0.02f
                }
                if (fits) {
                    styledBase.copy(fontSize = styledBase.fontSize * chosenScale) to false
                } else {
                    styledBase.copy(fontSize = styledBase.fontSize * 0.80f) to true
                }
            }
        }

        if (needsMarquee && allowTwoLineFallback) {
            Text(
                text = text,
                style = fittedStyle.copy(lineHeight = fittedStyle.fontSize * 1.25f),
                color = color,
                textAlign = TextAlign.Center,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = text,
                style = fittedStyle,
                color = color,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = if (needsMarquee) {
                    Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE,
                        repeatDelayMillis = 1500,
                        initialDelayMillis = 1000,
                        velocity = 22.dp
                    )
                } else {
                    Modifier
                }
            )
        }
    }
}

private data class HomeWeatherDay(
    val date: String,
    val dayLabel: String,
    val icon: String,
    val desc: String,
    val minC: Int,
    val maxC: Int,
    val precipProb: Int,
    val apparentMinC: Int = 0,
    val apparentMaxC: Int = 0,
    val precipMm: Double = 0.0,
    val windMaxKmh: Int = 0,
    val uvMax: Double = 0.0,
    val sunrise: String = "--:--",
    val sunset: String = "--:--"
)

private data class HomeWeatherHour(
    val timeIso: String,
    val timeLabel: String,
    val icon: String,
    val desc: String,
    val tempC: Int,
    val precipProb: Int = 0
)

private data class HomeWeatherSnapshot(
    val city: String,
    val tempC: Int,
    val feelsLikeC: Int,
    val humidity: Int,
    val windKmh: Int,
    val pressureHpa: Int = 1013,
    val cloudCover: Int = 0,
    val icon: String,
    val desc: String,
    val days: List<HomeWeatherDay>,
    val hours: List<HomeWeatherHour> = emptyList()
)

private fun mapWmoWeather(code: Int): Pair<String, String> = when (code) {
    0 -> "☀️" to "晴"
    1 -> "🌤️" to "大部晴朗"
    2 -> "⛅️" to "多云"
    3 -> "☁️" to "阴"
    45 -> "🌫️" to "大雾"
    48 -> "🌫️" to "冻雾"
    51, 53, 55 -> "🌦️" to "毛毛雨"
    56, 57 -> "🌧️" to "冻毛毛雨"
    61 -> "🌧️" to "小雨"
    63 -> "🌧️" to "中雨"
    65 -> "🌧️" to "大雨"
    66, 67 -> "🌧️" to "冻雨"
    71 -> "🌨️" to "小雪"
    73 -> "🌨️" to "中雪"
    75 -> "❄️" to "大雪"
    77 -> "🌨️" to "冰粒"
    80, 81, 82 -> "🌦️" to "阵雨"
    85, 86 -> "🌨️" to "阵雪"
    95 -> "⛈️" to "雷阵雨"
    96, 99 -> "⛈️" to "雷暴冰雹"
    else -> "🌤️" to "晴间多云"
}

private fun formatWeatherDayLabel(dateStr: String, index: Int): String {
    if (index == 0) return "今天"
    if (index == 1) return "明天"
    return runCatching {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val dt = sdf.parse(dateStr) ?: return dateStr
        val cal = java.util.Calendar.getInstance().apply { time = dt }
        val w = when (cal.get(java.util.Calendar.DAY_OF_WEEK)) {
            java.util.Calendar.SUNDAY -> "周日"
            java.util.Calendar.MONDAY -> "周一"
            java.util.Calendar.TUESDAY -> "周二"
            java.util.Calendar.WEDNESDAY -> "周三"
            java.util.Calendar.THURSDAY -> "周四"
            java.util.Calendar.FRIDAY -> "周五"
            java.util.Calendar.SATURDAY -> "周六"
            else -> ""
        }
        val shortDate = dateStr.substring(5)
        "$w $shortDate"
    }.getOrDefault(dateStr)
}

private fun httpGetTextQuick(urlStr: String): String? {
    return runCatching {
        val conn = (java.net.URL(urlStr).openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", "Jools-Weather/1.0")
        }
        try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

@SuppressLint("MissingPermission")
private fun resolveDeviceLocation(context: Context): Location? {
    val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!hasCoarse && !hasFine) return null

    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.PASSIVE_PROVIDER)
    }.filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

    var bestLast: Location? = null
    val now = System.currentTimeMillis()
    for (p in providers) {
        val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
        if (bestLast == null || loc.time > bestLast.time) {
            bestLast = loc
        }
    }
    if (bestLast != null && now - bestLast.time <= 30L * 60L * 1000L) {
        return bestLast
    }

    val activeProvider = providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER } ?: return bestLast
    val latch = java.util.concurrent.CountDownLatch(1)
    var fresh: Location? = null
    val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            fresh = location
            latch.countDown()
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }
    runCatching {
        val mainHandler = android.os.Handler(Looper.getMainLooper())
        mainHandler.post {
            runCatching {
                lm.requestLocationUpdates(activeProvider, 0L, 0f, listener, Looper.getMainLooper())
            }.onFailure { latch.countDown() }
        }
        latch.await(4500L, java.util.concurrent.TimeUnit.MILLISECONDS)
        mainHandler.post { runCatching { lm.removeUpdates(listener) } }
    }
    return fresh ?: bestLast
}

@Suppress("DEPRECATION")
private fun reverseGeocodeCityDistrict(context: Context, lat: Double, lon: Double): String {
    return runCatching {
        if (!Geocoder.isPresent()) return@runCatching ""
        val geocoder = Geocoder(context, java.util.Locale.CHINA)
        val list = geocoder.getFromLocation(lat, lon, 1)
        val addr = list?.firstOrNull() ?: return@runCatching ""
        val city = (addr.locality ?: addr.adminArea ?: "").trim()
        val dist = (addr.subLocality ?: "").trim()
        when {
            city.isNotBlank() && dist.isNotBlank() && city != dist -> "$city $dist"
            city.isNotBlank() -> city
            dist.isNotBlank() -> dist
            else -> ""
        }
    }.getOrDefault("")
}

private data class WeatherLocationCandidate(
    val displayName: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double
)

private data class SavedWeatherLocation(
    val id: String,
    val name: String,
    val lat: Double?,
    val lon: Double?
) {
    val isAuto: Boolean get() = id == "__auto__"
    companion object {
        val AUTO = SavedWeatherLocation("__auto__", "当前定位", null, null)
    }
}

private fun loadSavedWeatherLocations(context: Context): List<SavedWeatherLocation> {
    val prefs = context.getSharedPreferences("jools_weather_prefs", Context.MODE_PRIVATE)
    val raw = prefs.getString("weather_locations_json", null)
    val list = mutableListOf<SavedWeatherLocation>()
    var hasAuto = false
    if (!raw.isNullOrBlank()) {
        runCatching {
            val arr = org.json.JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim()
                if (id == "__auto__") {
                    if (!hasAuto) {
                        list.add(SavedWeatherLocation.AUTO)
                        hasAuto = true
                    }
                    continue
                }
                if (id.isBlank() || name.isBlank()) continue
                val lat = obj.optDouble("lat", Double.NaN)
                val lon = obj.optDouble("lon", Double.NaN)
                if (!lat.isNaN() && !lon.isNaN()) {
                    list.add(SavedWeatherLocation(id, name, lat, lon))
                }
            }
        }
    } else {
        val legacy = loadCustomWeatherLocation(context)
        if (legacy != null) {
            list.add(SavedWeatherLocation.AUTO)
            hasAuto = true
            list.add(SavedWeatherLocation("${legacy.second}_${legacy.third}", legacy.first, legacy.second, legacy.third))
            saveWeatherLocations(context, list)
        }
    }
    if (!hasAuto) {
        list.add(0, SavedWeatherLocation.AUTO)
    }
    return list
}

private fun saveWeatherLocations(context: Context, list: List<SavedWeatherLocation>) {
    val arr = org.json.JSONArray()
    list.forEach { loc ->
        if (loc.isAuto) {
            arr.put(org.json.JSONObject().apply {
                put("id", loc.id)
                put("name", loc.name)
            })
        } else if (loc.lat != null && loc.lon != null) {
            arr.put(org.json.JSONObject().apply {
                put("id", loc.id)
                put("name", loc.name)
                put("lat", loc.lat)
                put("lon", loc.lon)
            })
        }
    }
    context.getSharedPreferences("jools_weather_prefs", Context.MODE_PRIVATE).edit()
        .putString("weather_locations_json", arr.toString())
        .apply()
}

private fun loadSelectedWeatherLocationIndex(context: Context): Int {
    return context.getSharedPreferences("jools_weather_prefs", Context.MODE_PRIVATE)
        .getInt("weather_selected_idx", 0)
}

private fun saveSelectedWeatherLocationIndex(context: Context, idx: Int) {
    context.getSharedPreferences("jools_weather_prefs", Context.MODE_PRIVATE).edit()
        .putInt("weather_selected_idx", idx.coerceAtLeast(0))
        .apply()
}

private fun shouldRefreshHomeWeather(context: Context, locId: String = "__auto__"): Boolean {
    val prefs = context.getSharedPreferences("jools_weather_prefs", Context.MODE_PRIVATE)
    val lastMs = prefs.getLong("weather_last_fetch_ms_$locId", 0L)
    val cached = loadCachedHomeWeather(context, locId)
    if (cached == null || cached.hours.isEmpty()) return true
    return System.currentTimeMillis() - lastMs >= 60L * 60L * 1000L
}

private fun saveCachedHomeWeather(context: Context, locId: String, snap: HomeWeatherSnapshot) {
    runCatching {
        val root = org.json.JSONObject().apply {
            put("city", snap.city)
            put("tempC", snap.tempC)
            put("feelsLikeC", snap.feelsLikeC)
            put("humidity", snap.humidity)
            put("windKmh", snap.windKmh)
            put("pressureHpa", snap.pressureHpa)
            put("cloudCover", snap.cloudCover)
            put("icon", snap.icon)
            put("desc", snap.desc)
            val arr = org.json.JSONArray()
            snap.days.forEach { d ->
                arr.put(org.json.JSONObject().apply {
                    put("date", d.date)
                    put("dayLabel", d.dayLabel)
                    put("icon", d.icon)
                    put("desc", d.desc)
                    put("minC", d.minC)
                    put("maxC", d.maxC)
                    put("precipProb", d.precipProb)
                    put("apparentMinC", d.apparentMinC)
                    put("apparentMaxC", d.apparentMaxC)
                    put("precipMm", d.precipMm)
                    put("windMaxKmh", d.windMaxKmh)
                    put("uvMax", d.uvMax)
                    put("sunrise", d.sunrise)
                    put("sunset", d.sunset)
                })
            }
            put("days", arr)
            val hArr = org.json.JSONArray()
            snap.hours.forEach { h ->
                hArr.put(org.json.JSONObject().apply {
                    put("timeIso", h.timeIso)
                    put("timeLabel", h.timeLabel)
                    put("icon", h.icon)
                    put("desc", h.desc)
                    put("tempC", h.tempC)
                    put("precipProb", h.precipProb)
                })
            }
            put("hours", hArr)
        }
        context.getSharedPreferences("jools_weather_prefs", Context.MODE_PRIVATE).edit()
            .putString("weather_cache_json_$locId", root.toString())
            .putLong("weather_last_fetch_ms_$locId", System.currentTimeMillis())
            .apply()
    }
}

private fun loadCachedHomeWeather(context: Context, locId: String = "__auto__"): HomeWeatherSnapshot? {
    val prefs = context.getSharedPreferences("jools_weather_prefs", Context.MODE_PRIVATE)
    val raw = prefs.getString("weather_cache_json_$locId", null)
        ?: if (locId == "__auto__") prefs.getString("weather_cache_json", null) else null
    if (raw.isNullOrBlank()) return null
    return runCatching {
        val o = org.json.JSONObject(raw)
        val arr = o.optJSONArray("days") ?: org.json.JSONArray()
        val days = buildList {
            for (i in 0 until arr.length()) {
                val d = arr.getJSONObject(i)
                add(HomeWeatherDay(
                    date = d.optString("date"),
                    dayLabel = d.optString("dayLabel"),
                    icon = d.optString("icon"),
                    desc = d.optString("desc"),
                    minC = d.optInt("minC"),
                    maxC = d.optInt("maxC"),
                    precipProb = d.optInt("precipProb"),
                    apparentMinC = d.optInt("apparentMinC"),
                    apparentMaxC = d.optInt("apparentMaxC"),
                    precipMm = d.optDouble("precipMm", 0.0),
                    windMaxKmh = d.optInt("windMaxKmh"),
                    uvMax = d.optDouble("uvMax", 0.0),
                    sunrise = d.optString("sunrise", "--:--"),
                    sunset = d.optString("sunset", "--:--")
                ))
            }
        }
        val hArr = o.optJSONArray("hours") ?: org.json.JSONArray()
        val hours = buildList {
            for (i in 0 until hArr.length()) {
                val h = hArr.getJSONObject(i)
                add(HomeWeatherHour(
                    timeIso = h.optString("timeIso"),
                    timeLabel = h.optString("timeLabel"),
                    icon = h.optString("icon"),
                    desc = h.optString("desc"),
                    tempC = h.optInt("tempC"),
                    precipProb = h.optInt("precipProb")
                ))
            }
        }
        HomeWeatherSnapshot(
            city = o.optString("city"),
            tempC = o.optInt("tempC"),
            feelsLikeC = o.optInt("feelsLikeC"),
            humidity = o.optInt("humidity"),
            windKmh = o.optInt("windKmh"),
            pressureHpa = o.optInt("pressureHpa", 1013),
            cloudCover = o.optInt("cloudCover", 0),
            icon = o.optString("icon"),
            desc = o.optString("desc"),
            days = days,
            hours = hours
        )
    }.getOrNull()
}

private fun saveCustomWeatherLocation(context: Context, name: String?, lat: Double?, lon: Double?) {
    val prefs = context.getSharedPreferences("jools_weather_prefs", Context.MODE_PRIVATE).edit()
    if (name.isNullOrBlank() || lat == null || lon == null) {
        prefs.remove("custom_weather_name")
            .remove("custom_weather_lat")
            .remove("custom_weather_lon")
            .apply()
    } else {
        prefs.putString("custom_weather_name", name)
            .putString("custom_weather_lat", lat.toString())
            .putString("custom_weather_lon", lon.toString())
            .apply()
    }
}

private fun loadCustomWeatherLocation(context: Context): Triple<String, Double, Double>? {
    val prefs = context.getSharedPreferences("jools_weather_prefs", Context.MODE_PRIVATE)
    val name = prefs.getString("custom_weather_name", null)?.trim().orEmpty()
    val lat = prefs.getString("custom_weather_lat", null)?.toDoubleOrNull()
    val lon = prefs.getString("custom_weather_lon", null)?.toDoubleOrNull()
    return if (name.isNotBlank() && lat != null && lon != null) Triple(name, lat, lon) else null
}

@Suppress("DEPRECATION")
private fun searchWeatherDistricts(context: Context, query: String): List<WeatherLocationCandidate> {
    val q = query.trim()
    if (q.isBlank()) return emptyList()
    val results = mutableListOf<WeatherLocationCandidate>()
    val seen = mutableSetOf<String>()

    val encoded = java.net.URLEncoder.encode(q, "UTF-8")
    val raw = httpGetTextQuick("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=15&language=zh&format=json")
    if (!raw.isNullOrBlank()) {
        runCatching {
            val root = org.json.JSONObject(raw)
            val arr = root.optJSONArray("results") ?: org.json.JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val name = item.optString("name").trim()
                val admin1 = item.optString("admin1").trim()
                val admin2 = item.optString("admin2").trim()
                val admin3 = item.optString("admin3").trim()
                val country = item.optString("country").trim()
                val la = item.optDouble("latitude", Double.NaN)
                val lo = item.optDouble("longitude", Double.NaN)
                if (name.isBlank() || la.isNaN() || lo.isNaN()) continue
                val parentCity = admin2.ifBlank { admin1 }
                val display = if (parentCity.isNotBlank() && parentCity != name) "$parentCity $name" else name
                val subParts = listOf(country, admin1, admin2, admin3).filter { it.isNotBlank() && it != name }.distinct()
                val subtitle = subParts.joinToString(" · ")
                val key = "$display|${String.format(java.util.Locale.US, "%.2f,%.2f", la, lo)}"
                if (seen.add(key)) {
                    results.add(WeatherLocationCandidate(displayName = display, subtitle = subtitle, lat = la, lon = lo))
                }
            }
        }
    }

    if (results.isEmpty() && Geocoder.isPresent()) {
        runCatching {
            val geocoder = Geocoder(context, java.util.Locale.CHINA)
            val list = geocoder.getFromLocationName(q, 8).orEmpty()
            for (addr in list) {
                val city = (addr.locality ?: addr.adminArea ?: "").trim()
                val dist = (addr.subLocality ?: addr.featureName ?: "").trim()
                val display = when {
                    city.isNotBlank() && dist.isNotBlank() && city != dist -> "$city $dist"
                    dist.isNotBlank() -> dist
                    city.isNotBlank() -> city
                    else -> q
                }
                val sub = listOfNotNull(addr.countryName, addr.adminArea, addr.locality)
                    .map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(" · ")
                val key = "$display|${String.format(java.util.Locale.US, "%.2f,%.2f", addr.latitude, addr.longitude)}"
                if (seen.add(key)) {
                    results.add(WeatherLocationCandidate(displayName = display, subtitle = sub, lat = addr.latitude, lon = addr.longitude))
                }
            }
        }
    }
    return results
}

private fun mapChinaWeatherIcon(desc: String): String = when {
    desc.contains("雷") -> "⛈️"
    desc.contains("暴雪") || desc.contains("大雪") -> "❄️"
    desc.contains("雪") || desc.contains("冰粒") || desc.contains("雨夹雪") -> "🌨️"
    desc.contains("暴雨") || desc.contains("大雨") || desc.contains("中雨") || desc.contains("小雨") || desc.contains("冻雨") -> "🌧️"
    desc.contains("阵雨") || desc.contains("雨") -> "🌦️"
    desc.contains("雾") || desc.contains("霾") || desc.contains("沙") || desc.contains("尘") -> "🌫️"
    desc.contains("阴") -> "☁️"
    desc.contains("多云") -> "⛅️"
    desc.contains("晴") -> "☀️"
    else -> "🌤️"
}

private fun windPowerToKmh(powerStr: String): Int {
    val lvl = Regex("\\d+").find(powerStr)?.value?.toIntOrNull() ?: return 0
    return when {
        lvl <= 0 -> 2
        lvl == 1 -> 5
        lvl == 2 -> 10
        lvl == 3 -> 16
        lvl == 4 -> 24
        lvl == 5 -> 34
        lvl == 6 -> 45
        else -> 56
    }
}

private fun fetchTencentChinaWeather(province: String, city: String, county: String): org.json.JSONObject? {
    val p = province.trim()
    val c = city.trim()
    if (p.isBlank() && c.isBlank()) return null
    val encP = java.net.URLEncoder.encode(p.ifBlank { c }, "UTF-8")
    val encC = java.net.URLEncoder.encode(c.ifBlank { p }, "UTF-8")
    val encD = java.net.URLEncoder.encode(county.trim(), "UTF-8")
    val urls = buildList {
        if (county.isNotBlank()) {
            add("https://wis.qq.com/weather/common?source=pc&weather_type=observe|forecast_24h&province=$encP&city=$encC&county=$encD")
        }
        add("https://wis.qq.com/weather/common?source=pc&weather_type=observe|forecast_24h&province=$encP&city=$encC")
    }
    for (u in urls) {
        val raw = httpGetTextQuick(u) ?: continue
        val parsed = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: continue
        if (parsed.optInt("status", 0) == 200) {
            val data = parsed.optJSONObject("data")
            val obs = data?.optJSONObject("observe")
            if (obs != null && obs.optString("weather").isNotBlank() && obs.optString("degree").isNotBlank()) {
                return data
            }
        }
    }
    return null
}

private fun fetchHomeWeatherSnapshot(context: Context, target: SavedWeatherLocation = SavedWeatherLocation.AUTO): HomeWeatherSnapshot? {
    var lat: Double? = null
    var lon: Double? = null
    var city = "本地"
    var cnProvince = ""
    var cnCity = ""
    var cnCounty = ""

    if (!target.isAuto && target.lat != null && target.lon != null) {
        city = target.name
        lat = target.lat
        lon = target.lon
    }

    val deviceLoc = if (lat == null || lon == null) resolveDeviceLocation(context) else null
    if (deviceLoc != null) {
        lat = deviceLoc.latitude
        lon = deviceLoc.longitude
        val geoCity = reverseGeocodeCityDistrict(context, deviceLoc.latitude, deviceLoc.longitude)
        if (geoCity.isNotBlank()) city = geoCity
    }

    // 1. 优先使用国内高精度 IP 定位接口（避免海外 IP 库在国内城市/区县定位偏差）
    if (lat == null || lon == null) {
        val ip9Raw = httpGetTextQuick("https://ip9.com.cn/get")
        if (!ip9Raw.isNullOrBlank()) {
            runCatching {
                val root = org.json.JSONObject(ip9Raw)
                if (root.optInt("ret", 0) == 200) {
                    val d = root.optJSONObject("data")
                    if (d != null) {
                        val la = d.optString("lat").toDoubleOrNull() ?: d.optDouble("lat", Double.NaN)
                        val lo = d.optString("lng").toDoubleOrNull() ?: d.optDouble("lng", Double.NaN)
                        if (!la.isNaN() && !lo.isNaN()) {
                            lat = la
                            lon = lo
                            cnProvince = d.optString("prov").trim()
                            cnCity = d.optString("city").trim()
                            cnCounty = d.optString("district").trim()
                            city = when {
                                cnCity.isNotBlank() && cnCounty.isNotBlank() && cnCity != cnCounty -> "$cnCity $cnCounty"
                                cnCity.isNotBlank() -> cnCity
                                cnProvince.isNotBlank() -> cnProvince
                                else -> "本地"
                            }
                        }
                    }
                }
            }
        }
    }

    val ipWhoRaw = if (lat == null || lon == null) httpGetTextQuick("https://ipwho.is/?lang=zh-CN") else null
    if (!ipWhoRaw.isNullOrBlank()) {
        runCatching {
            val obj = org.json.JSONObject(ipWhoRaw)
            if (obj.optBoolean("success", true)) {
                val la = obj.optDouble("latitude", Double.NaN)
                val lo = obj.optDouble("longitude", Double.NaN)
                if (!la.isNaN() && !lo.isNaN()) {
                    lat = la
                    lon = lo
                    city = obj.optString("city").ifBlank { obj.optString("region") }.ifBlank { "本地" }
                }
            }
        }
    }
    if (lat == null || lon == null) {
        val ipApiRaw = httpGetTextQuick("https://ipapi.co/json/")
        if (!ipApiRaw.isNullOrBlank()) {
            runCatching {
                val obj = org.json.JSONObject(ipApiRaw)
                val la = obj.optDouble("latitude", Double.NaN)
                val lo = obj.optDouble("longitude", Double.NaN)
                if (!la.isNaN() && !lo.isNaN()) {
                    lat = la
                    lon = lo
                    city = obj.optString("city").ifBlank { obj.optString("region") }.ifBlank { "本地" }
                }
            }
        }
    }
    val la = lat ?: return null
    val lo = lon ?: return null
    val inChina = la in 15.0..55.0 && lo in 70.0..138.0
    val needRev = city == "本地" || !city.contains(" ") || (inChina && (cnProvince.isBlank() || cnCity.isBlank()))
    val revRaw = if (needRev) httpGetTextQuick("https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=$la&longitude=$lo&localityLanguage=zh") else null
    if (!revRaw.isNullOrBlank()) {
        runCatching {
            val rev = org.json.JSONObject(revRaw)
            val revProv = rev.optString("principalSubdivision").trim()
            val revCity = rev.optString("city").trim()
            val revDist = rev.optString("locality").trim()
            if (cnProvince.isBlank() && revProv.isNotBlank()) cnProvince = revProv
            if (cnCity.isBlank() && revCity.isNotBlank()) cnCity = revCity
            if (cnCounty.isBlank() && revDist.isNotBlank() && revDist != revCity) cnCounty = revDist
            if (city == "本地" || !city.contains(" ")) {
                val formatted = when {
                    revCity.isNotBlank() && revDist.isNotBlank() && revCity != revDist -> "$revCity $revDist"
                    revCity.isNotBlank() -> revCity
                    revDist.isNotBlank() -> revDist
                    else -> ""
                }
                if (formatted.isNotBlank()) city = formatted
            }
        }
    }
    if (inChina && cnCity.isBlank() && city != "本地") {
        val parts = city.split(" ").filter { it.isNotBlank() }
        if (parts.isNotEmpty()) cnCity = parts[0]
        if (parts.size > 1 && cnCounty.isBlank()) cnCounty = parts[1]
    }

    val url = "https://api.open-meteo.com/v1/forecast?latitude=$la&longitude=$lo&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,surface_pressure,cloud_cover&hourly=temperature_2m,weather_code,precipitation_probability&daily=weather_code,temperature_2m_max,temperature_2m_min,apparent_temperature_max,apparent_temperature_min,precipitation_probability_max,precipitation_sum,wind_speed_10m_max,uv_index_max,sunrise,sunset&timezone=auto&forecast_days=15"
    val meteoRaw = httpGetTextQuick(url) ?: return null
    val baseSnap = runCatching {
        val root = org.json.JSONObject(meteoRaw)
        val cur = root.getJSONObject("current")
        val curCode = cur.optInt("weather_code", 0)
        val (curIcon, curDesc) = mapWmoWeather(curCode)
        val daily = root.getJSONObject("daily")
        val dates = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val maxs = daily.getJSONArray("temperature_2m_max")
        val mins = daily.getJSONArray("temperature_2m_min")
        val probs = daily.optJSONArray("precipitation_probability_max")
        val appMins = daily.optJSONArray("apparent_temperature_min")
        val appMaxs = daily.optJSONArray("apparent_temperature_max")
        val precipSums = daily.optJSONArray("precipitation_sum")
        val windMaxs = daily.optJSONArray("wind_speed_10m_max")
        val uvMaxs = daily.optJSONArray("uv_index_max")
        val sunrises = daily.optJSONArray("sunrise")
        val sunsets = daily.optJSONArray("sunset")
        val days = buildList {
            for (i in 0 until dates.length()) {
                val dStr = dates.optString(i)
                val (dIcon, dDesc) = mapWmoWeather(codes.optInt(i, 0))
                val sr = sunrises?.optString(i).orEmpty().substringAfter('T', "--:--").take(5)
                val ss = sunsets?.optString(i).orEmpty().substringAfter('T', "--:--").take(5)
                add(
                    HomeWeatherDay(
                        date = dStr,
                        dayLabel = formatWeatherDayLabel(dStr, i),
                        icon = dIcon,
                        desc = dDesc,
                        minC = kotlin.math.round(mins.optDouble(i, 0.0)).toInt(),
                        maxC = kotlin.math.round(maxs.optDouble(i, 0.0)).toInt(),
                        precipProb = probs?.optInt(i, 0) ?: 0,
                        apparentMinC = kotlin.math.round(appMins?.optDouble(i, mins.optDouble(i, 0.0)) ?: 0.0).toInt(),
                        apparentMaxC = kotlin.math.round(appMaxs?.optDouble(i, maxs.optDouble(i, 0.0)) ?: 0.0).toInt(),
                        precipMm = precipSums?.optDouble(i, 0.0) ?: 0.0,
                        windMaxKmh = kotlin.math.round(windMaxs?.optDouble(i, 0.0) ?: 0.0).toInt(),
                        uvMax = uvMaxs?.optDouble(i, 0.0) ?: 0.0,
                        sunrise = sr.ifBlank { "--:--" },
                        sunset = ss.ifBlank { "--:--" }
                    )
                )
            }
        }
        val curTimePrefix = cur.optString("time", "").take(13)
        val hourlyObj = root.optJSONObject("hourly")
        val hTimes = hourlyObj?.optJSONArray("time")
        val hTemps = hourlyObj?.optJSONArray("temperature_2m")
        val hCodes = hourlyObj?.optJSONArray("weather_code")
        val hProbs = hourlyObj?.optJSONArray("precipitation_probability")
        val hours = buildList {
            if (hTimes != null && hTemps != null) {
                var startIdx = 0
                if (curTimePrefix.isNotBlank()) {
                    for (i in 0 until hTimes.length()) {
                        val t = hTimes.optString(i)
                        if (t.take(13) >= curTimePrefix) {
                            startIdx = i
                            break
                        }
                    }
                }
                val endIdx = minOf(hTimes.length(), startIdx + 24)
                for (i in startIdx until endIdx) {
                    val tIso = hTimes.optString(i)
                    val (hIcon, hDesc) = mapWmoWeather(hCodes?.optInt(i, 0) ?: 0)
                    val lbl = if (i == startIdx) "现在" else tIso.substringAfter('T', "").take(5).ifBlank { "--:--" }
                    add(
                        HomeWeatherHour(
                            timeIso = tIso,
                            timeLabel = lbl,
                            icon = hIcon,
                            desc = hDesc,
                            tempC = kotlin.math.round(hTemps.optDouble(i, 0.0)).toInt(),
                            precipProb = hProbs?.optInt(i, 0) ?: 0
                        )
                    )
                }
            }
        }
        HomeWeatherSnapshot(
            city = city,
            tempC = kotlin.math.round(cur.optDouble("temperature_2m", 0.0)).toInt(),
            feelsLikeC = kotlin.math.round(cur.optDouble("apparent_temperature", 0.0)).toInt(),
            humidity = cur.optInt("relative_humidity_2m", 0),
            windKmh = kotlin.math.round(cur.optDouble("wind_speed_10m", 0.0)).toInt(),
            pressureHpa = kotlin.math.round(cur.optDouble("surface_pressure", 1013.0)).toInt(),
            cloudCover = cur.optInt("cloud_cover", 0),
            icon = curIcon,
            desc = curDesc,
            days = days,
            hours = hours
        )
    }.getOrNull() ?: return null

    // 2. 中国大陆地区优先叠加中国气象局/腾讯天气实况与未来 7 天官方预报
    if (!inChina) return baseSnap
    val qqData = fetchTencentChinaWeather(cnProvince, cnCity, cnCounty) ?: return baseSnap
    return runCatching {
        val obs = qqData.getJSONObject("observe")
        val qqTemp = obs.optString("degree").toIntOrNull() ?: baseSnap.tempC
        val delta = qqTemp - baseSnap.tempC
        val qqHumidity = obs.optString("humidity").toIntOrNull() ?: baseSnap.humidity
        val qqPressure = obs.optString("pressure").toIntOrNull() ?: baseSnap.pressureHpa
        val qqDesc = obs.optString("weather").trim().ifBlank { baseSnap.desc }
        val qqIcon = mapChinaWeatherIcon(qqDesc)
        val qqWind = windPowerToKmh(obs.optString("wind_power")).let { if (it > 0) it else baseSnap.windKmh }

        val f24 = qqData.optJSONObject("forecast_24h")
        val qqByDate = HashMap<String, org.json.JSONObject>()
        if (f24 != null) {
            val keys = f24.keys()
            while (keys.hasNext()) {
                val item = f24.optJSONObject(keys.next()) ?: continue
                val t = item.optString("time").trim()
                if (t.isNotBlank()) qqByDate[t] = item
            }
        }
        val mergedDays = baseSnap.days.map { d ->
            val qd = qqByDate[d.date] ?: return@map d
            val qDesc = qd.optString("day_weather").trim().ifBlank { d.desc }
            val qMin = qd.optString("min_degree").toIntOrNull() ?: d.minC
            val qMax = qd.optString("max_degree").toIntOrNull() ?: d.maxC
            d.copy(
                icon = mapChinaWeatherIcon(qDesc),
                desc = qDesc,
                minC = qMin,
                maxC = qMax,
                windMaxKmh = windPowerToKmh(qd.optString("day_wind_power")).let { if (it > 0) it else d.windMaxKmh }
            )
        }
        val mergedHours = baseSnap.hours.mapIndexed { idx, h ->
            if (idx == 0) h.copy(icon = qqIcon, desc = qqDesc, tempC = qqTemp) else h
        }
        baseSnap.copy(
            tempC = qqTemp,
            feelsLikeC = baseSnap.feelsLikeC + delta,
            humidity = qqHumidity,
            windKmh = qqWind,
            pressureHpa = qqPressure,
            icon = qqIcon,
            desc = qqDesc,
            days = mergedDays,
            hours = mergedHours
        )
    }.getOrDefault(baseSnap)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeWeatherForecastDialog(
    weather: HomeWeatherSnapshot?,
    isLoading: Boolean,
    locations: List<SavedWeatherLocation>,
    selectedIndex: Int,
    onSelectLocation: (Int) -> Unit,
    onAddLocation: (WeatherLocationCandidate) -> Unit,
    onRemoveLocation: (Int) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showLocationPicker by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<WeatherLocationCandidate>>(emptyList()) }
    var hasSearched by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showLocationPicker = !showLocationPicker }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (weather != null) weather.city else "正在定位...",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "切换地区",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                TextButton(onClick = onRefresh, enabled = !isLoading) {
                    Text(if (isLoading) "刷新中..." else "刷新", fontSize = 13.sp)
                }
            }

            if (showLocationPicker) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("输入城市或区县（如 玄武区、朝阳区）", fontSize = 13.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = {
                                    if (searchQuery.isNotBlank() && !isSearching) {
                                        scope.launch {
                                            isSearching = true
                                            hasSearched = true
                                            searchResults = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                searchWeatherDistricts(context, searchQuery)
                                            }
                                            isSearching = false
                                        }
                                    }
                                })
                            )
                            FilledTonalButton(
                                onClick = {
                                    if (searchQuery.isNotBlank() && !isSearching) {
                                        scope.launch {
                                            isSearching = true
                                            hasSearched = true
                                            searchResults = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                searchWeatherDistricts(context, searchQuery)
                                            }
                                            isSearching = false
                                        }
                                    }
                                },
                                enabled = !isSearching && searchQuery.isNotBlank()
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("搜索", maxLines = 1)
                            }
                        }

                        if (locations.isNotEmpty()) {
                            Text("已添加地区（长按拖动可调序，首页同步）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val locScrollState = rememberScrollState()
                            val chipBounds = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
                            var draggingLocId by remember { mutableStateOf<String?>(null) }
                            var dragOffsetX by remember { mutableFloatStateOf(0f) }
                            val latestLocations by rememberUpdatedState(locations)
                            val latestOnMove by rememberUpdatedState(onMoveLocation)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(locScrollState)
                            ) {
                                locations.forEachIndexed { idx, loc ->
                                    val isSel = idx == selectedIndex
                                    val isDragging = draggingLocId == loc.id
                                    androidx.compose.runtime.key(loc.id) {
                                        Box(
                                            modifier = Modifier
                                                .zIndex(if (isDragging) 10f else 0f)
                                                .onGloballyPositioned { coords ->
                                                    val pos = coords.positionInParent().x
                                                    val w = coords.size.width.toFloat()
                                                    chipBounds[loc.id] = pos to (pos + w)
                                                }
                                                .offset {
                                                    IntOffset(
                                                        x = if (isDragging) dragOffsetX.roundToInt() else 0,
                                                        y = 0
                                                    )
                                                }
                                                .graphicsLayer {
                                                    scaleX = if (isDragging) 1.06f else 1f
                                                    scaleY = if (isDragging) 1.06f else 1f
                                                    alpha = if (isDragging) 0.92f else 1f
                                                }
                                                .pointerInput(loc.id) {
                                                    detectDragGesturesAfterLongPress(
                                                        onDragStart = {
                                                            draggingLocId = loc.id
                                                            dragOffsetX = 0f
                                                        },
                                                        onDragEnd = {
                                                            draggingLocId = null
                                                            dragOffsetX = 0f
                                                        },
                                                        onDragCancel = {
                                                            draggingLocId = null
                                                            dragOffsetX = 0f
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            dragOffsetX += dragAmount.x
                                                            val curList = latestLocations
                                                            val curIdx = curList.indexOfFirst { it.id == loc.id }
                                                            val curBounds = chipBounds[loc.id]
                                                            if (curIdx >= 0 && curBounds != null) {
                                                                val curCenter = (curBounds.first + curBounds.second) / 2f + dragOffsetX
                                                                if (dragOffsetX > 0f && curIdx < curList.lastIndex) {
                                                                    val nextLoc = curList[curIdx + 1]
                                                                    val nb = chipBounds[nextLoc.id]
                                                                    if (nb != null) {
                                                                        val nextMid = (nb.first + nb.second) / 2f
                                                                        if (curCenter > nextMid) {
                                                                            latestOnMove(curIdx, curIdx + 1)
                                                                            dragOffsetX -= (nb.second - nb.first)
                                                                        }
                                                                    }
                                                                } else if (dragOffsetX < 0f && curIdx > 0) {
                                                                    val prevLoc = curList[curIdx - 1]
                                                                    val pb = chipBounds[prevLoc.id]
                                                                    if (pb != null) {
                                                                        val prevMid = (pb.first + pb.second) / 2f
                                                                        if (curCenter < prevMid) {
                                                                            latestOnMove(curIdx, curIdx - 1)
                                                                            dragOffsetX += (pb.second - pb.first)
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                        ) {
                                            FilterChip(
                                                selected = isSel,
                                                onClick = {
                                                    if (draggingLocId == null) {
                                                        onSelectLocation(idx)
                                                        showLocationPicker = false
                                                    }
                                                },
                                                label = {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        if (loc.isAuto) {
                                                            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(13.dp))
                                                        }
                                                        Text(loc.name, fontSize = 12.5.sp, maxLines = 1)
                                                        if (!loc.isAuto) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Close,
                                                                contentDescription = "删除地区",
                                                                modifier = Modifier
                                                                    .size(14.dp)
                                                                    .clickable { onRemoveLocation(idx) }
                                                            )
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isSearching) {
                            Text("正在搜索区县...", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else if (hasSearched && searchResults.isEmpty()) {
                            Text("未找到匹配地区，请尝试输入完整城市或区县名称", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else if (searchResults.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                searchResults.forEach { cand ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                onAddLocation(cand)
                                                showLocationPicker = false
                                            }
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                            Text(cand.displayName, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                            if (cand.subtitle.isNotBlank()) {
                                                Text(cand.subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (weather == null) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isLoading) "正在获取当前位置与天气..." else "暂未获取到天气信息，请点击右上角刷新重试",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val today = weather.days.firstOrNull()
                var expandedDayDate by remember { mutableStateOf<String?>(null) }
                val listState = rememberLazyListState()
                val smoothSheetConnection = remember(listState) {
                    object : NestedScrollConnection {
                        override fun onPostScroll(
                            consumed: Offset,
                            available: Offset,
                            source: NestedScrollSource
                        ): Offset {
                            if (available.y < 0f) return Offset(0f, available.y)
                            val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                            return if (!atTop && available.y > 0f) Offset(0f, available.y) else Offset.Zero
                        }

                        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                            if (available.y < 0f) return Velocity(0f, available.y)
                            val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                            return if (!atTop && available.y > 0f) Velocity(0f, available.y) else Velocity.Zero
                        }
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .nestedScroll(smoothSheetConnection),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "today_summary") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(weather.icon, fontSize = 32.sp)
                                        Text("${weather.tempC}°C", fontSize = 27.sp, fontWeight = FontWeight.Bold)
                                        Text(weather.desc, fontSize = 14.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (today != null) {
                                        Text(
                                            text = "今日 ${today.minC}~${today.maxC}°C",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Text(
                                    text = "体感 ${weather.feelsLikeC}°C · 湿度 ${weather.humidity}% · 风速 ${weather.windKmh} km/h",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (today != null) {
                                    Text(
                                        text = "紫外线 UV ${String.format(java.util.Locale.US, "%.1f", today.uvMax)} · 降水 ${today.precipProb}% (${String.format(java.util.Locale.US, "%.1f", today.precipMm)} mm)",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "气压 ${weather.pressureHpa} hPa · 云量 ${weather.cloudCover}% · 日出 ${today.sunrise} / 日落 ${today.sunset}",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }
                    if (weather.hours.isNotEmpty()) {
                        item(key = "hourly_header") {
                            Text(
                                text = "24 小时预报",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        item(key = "hourly_row") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = androidx.compose.foundation.BorderStroke(
                                    0.8.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                androidx.compose.foundation.lazy.LazyRow(
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(weather.hours, key = { it.timeIso }) { h ->
                                        val isNow = h.timeLabel == "现在"
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .width(54.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (isNow) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                    else androidx.compose.ui.graphics.Color.Transparent
                                                )
                                                .padding(vertical = 6.dp, horizontal = 2.dp)
                                        ) {
                                            Text(
                                                text = h.timeLabel,
                                                fontSize = 11.5.sp,
                                                fontWeight = if (isNow) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                            Text(h.icon, fontSize = 20.sp)
                                            Text(
                                                text = "${h.precipProb}%",
                                                fontSize = 10.sp,
                                                color = if (h.precipProb >= 15) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "${h.tempC}°",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "forecast_header") {
                        Text(
                            text = "最近 15 天预报",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(weather.days, key = { it.date }) { day ->
                        val isDayExpanded = expandedDayDate == day.date
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    expandedDayDate = if (isDayExpanded) null else day.date
                                }
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(day.dayLabel, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(72.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(day.icon, fontSize = 15.sp)
                                        Text(day.desc, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (day.precipProb >= 20) {
                                            Text("${day.precipProb}%", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "${day.minC}° ~ ${day.maxC}°C",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (isDayExpanded) "▴" else "▾",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isDayExpanded) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "体感 ${day.apparentMinC}~${day.apparentMaxC}°C · 紫外线 UV ${String.format(java.util.Locale.US, "%.1f", day.uvMax)}",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "最大风速 ${day.windMaxKmh} km/h · 降水 ${day.precipProb}% (${String.format(java.util.Locale.US, "%.1f", day.precipMm)} mm)",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "日出 ${day.sunrise} · 日落 ${day.sunset}",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
}
