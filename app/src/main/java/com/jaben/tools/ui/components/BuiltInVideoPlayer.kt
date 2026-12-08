package com.jaben.tools.ui.components

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.jaben.tools.service.VideoPlaybackService
import com.jaben.tools.service.VideoPipState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

private enum class BrowserVideoAspectMode(val label: String) {
    FIT("默认"),
    FILL("填充"),
    STRETCH("拉伸"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3")
}

private fun extractBrowserTitleAndEp(raw: String): Triple<String, String, Int> {
    var s = raw.trim()
        .replace(Regex("^(?:正在播放|正在观看|在线播放|立即播放)[：:\\s]*"), "")
        .trim()
    var epNum = 1
    var epHint = ""
    val epRegex = Regex("(?:第\\s*(\\d+)\\s*[集话期回章]|S\\d{1,2}\\s*E(\\d{1,3})|(?:EP|E)\\s*(\\d{1,3})\\b|(\\d{1,3})\\s*[集话])", RegexOption.IGNORE_CASE)
    val match = epRegex.find(s)
    if (match != null) {
        epHint = match.value.trim()
        val numStr = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }
        if (numStr != null) epNum = numStr.toIntOrNull() ?: 1
        s = s.removeRange(match.range).trim()
    }
    val parts = s.split(Regex("\\s*(?: - |\\||｜|—|_|/|-)\\s*"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val sitePattern = Regex("影视|影院|电影|视频|动漫|电视|首页|官网|在线|播放|网$|站$|TV$", RegexOption.IGNORE_CASE)
    s = when {
        parts.size >= 2 && sitePattern.containsMatchIn(parts[0]) && !sitePattern.containsMatchIn(parts[1]) -> parts[1]
        parts.isNotEmpty() -> parts[0]
        else -> s
    }
    val cleaned = s
        .replace("《", "")
        .replace("》", "")
        .replace(Regex("[\\[【(（][^\\]】)）]*(?:HD|4K|1080P|720P|BD|高清|超清|蓝光|国语|粤语|中字|双语|完整版|未删减|线路\\d*|\\d{4})[^\\]】)）]*[\\]】)）]", RegexOption.IGNORE_CASE), "")
        .replace(Regex("在线观看|在线播放|免费观看|免费播放|高清完整版|完整版|高清版|超清|高清|蓝光|全集|未删减|国语|中字|BD|HD|4K|1080P|720P", RegexOption.IGNORE_CASE), "")
        .trim()
    return Triple(cleaned, epHint, epNum)
}

@kotlin.OptIn(UnstableApi::class, ExperimentalFoundationApi::class)
@Composable
fun BuiltInVideoPlayerOverlay(
    videoUrl: String,
    pageUrl: String,
    pageTitle: String,
    posterUrl: String = "",
    userAgent: String,
    initialPositionMs: Long = 0L,
    initialAnchorInViewport: Boolean = false,
    initialCenterXRatio: Float = 0.5f,
    initialCenterYRatio: Float = 0.36f,
    webViewBounds: androidx.compose.ui.geometry.Rect? = null,
    initialFullscreen: Boolean = false,
    onDownloadVideo: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val activity = remember(context) { context.findHostActivity() }

    var isFullscreen by remember { mutableStateOf(initialFullscreen) }
    var fullscreenVideoScale by remember { mutableFloatStateOf(1f) }
    var fullscreenZoomOverlay by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(isFullscreen) {
        if (!isFullscreen) {
            fullscreenVideoScale = 1f
            fullscreenZoomOverlay = null
        }
    }
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var isFullscreenLandscape by remember { mutableStateOf(true) }
    var hasManualOrientationOverride by remember { mutableStateOf(false) }
    var isMinimized by remember { mutableStateOf(false) }
    var minimizedOnLeft by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlInteractionTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPositionMs by remember { mutableLongStateOf(initialPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableFloatStateOf(0f) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var aspectMode by remember { mutableStateOf(BrowserVideoAspectMode.FIT) }
    var longPressSeekMode by remember { mutableIntStateOf(0) } // -1 rewind 3x, 1 forward 3x, 0 none
    var wasPlayingBeforeLongPress by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var mediaController by remember { mutableStateOf<MediaController?>(null) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapSide by remember { mutableIntStateOf(0) } // -1 left, 1 right
    var pendingSingleTapJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var seekOverlaySide by remember { mutableIntStateOf(0) } // -1 left, 1 right, 0 hidden
    var seekOverlayAccumSec by remember { mutableIntStateOf(0) }
    var seekOverlayTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(seekOverlayTick) {
        if (seekOverlaySide != 0) {
            delay(900L)
            seekOverlaySide = 0
            seekOverlayAccumSec = 0
        }
    }

    fun handleVideoTap(tapX: Float, widthPx: Float) {
        val now = System.currentTimeMillis()
        val side = if (tapX < widthPx / 2f) -1 else 1
        if (now - lastTapTimeMs <= 320L && lastTapSide == side) {
            pendingSingleTapJob?.cancel()
            pendingSingleTapJob = null
            lastTapTimeMs = now
            val controller = mediaController
            if (controller != null) {
                val maxPos = if (durationMs > 0L) durationMs else (controller.currentPosition + 10_000L)
                val targetMs = (controller.currentPosition + side * 10_000L).coerceIn(0L, maxPos)
                controller.seekTo(targetMs)
                currentPositionMs = targetMs
            }
            seekOverlayAccumSec = if (seekOverlaySide == side) seekOverlayAccumSec + 10 else 10
            seekOverlaySide = side
            seekOverlayTick++
        } else {
            lastTapTimeMs = now
            lastTapSide = side
            pendingSingleTapJob?.cancel()
            pendingSingleTapJob = scope.launch {
                delay(260L)
                controlsVisible = !controlsVisible
            }
        }
    }

    val speeds = remember { listOf(0.5f, 0.75f, 1.0f, 1.28f, 1.5f, 2.0f) }

    fun isPortraitVideo(): Boolean =
        videoWidth > 0 && videoHeight > 0 && videoHeight > videoWidth

    fun applyFullscreenSystemUi(fullscreen: Boolean, landscape: Boolean = isFullscreenLandscape) {
        activity?.let { act ->
            val window = act.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (fullscreen) {
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }
            act.requestedOrientation = if (fullscreen) {
                if (landscape) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                }
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    fun closePlayer() {
        VideoPipState.isFloatingPlayerActive = false
        VideoPipState.isPlaying = false
        applyFullscreenSystemUi(false)
        runCatching {
            mediaController?.stop()
            mediaController?.clearMediaItems()
        }
        onClose()
    }

    BackHandler(enabled = true) {
        when {
            isFullscreen && initialFullscreen -> closePlayer()
            isFullscreen -> {
                isFullscreen = false
                applyFullscreenSystemUi(false)
            }
            isMinimized -> {
                isMinimized = false
            }
            else -> closePlayer()
        }
    }

    LaunchedEffect(isFullscreen, isFullscreenLandscape) {
        applyFullscreenSystemUi(isFullscreen, isFullscreenLandscape)
    }

    LaunchedEffect(longPressSeekMode) {
        if (longPressSeekMode == -1) {
            while (longPressSeekMode == -1) {
                val c = mediaController
                if (c != null) {
                    val target = (c.currentPosition - 300L).coerceAtLeast(0L)
                    c.seekTo(target)
                    currentPositionMs = target
                }
                kotlinx.coroutines.delay(100L)
            }
        }
    }

    DisposableEffect(videoUrl) {
        VideoPipState.isFloatingPlayerActive = true
        VideoPipState.isPlaying = true
        val cookie = runCatching { CookieManager.getInstance().getCookie(pageUrl) }.getOrNull().orEmpty()
        VideoPlaybackService.updateHttpHeaders(userAgent = userAgent, referer = pageUrl, cookie = cookie)

        val sessionToken = SessionToken(context, ComponentName(context, VideoPlaybackService::class.java))
        val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        var attachedListener: Player.Listener? = null

        controllerFuture.addListener({
            val controller = runCatching { controllerFuture.get() }.getOrNull() ?: return@addListener
            mediaController = controller
            playerViewRef?.player = controller

            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    isBuffering = state == Player.STATE_BUFFERING
                    if (state == Player.STATE_READY) {
                        durationMs = controller.duration.coerceAtLeast(0L)
                        val vs = controller.videoSize
                        if (vs.width > 0 && vs.height > 0) {
                            videoWidth = (vs.width * vs.pixelWidthHeightRatio).roundToInt().coerceAtLeast(1)
                            videoHeight = vs.height
                        }
                    }
                }

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        videoWidth = (videoSize.width * videoSize.pixelWidthHeightRatio).roundToInt().coerceAtLeast(1)
                        videoHeight = videoSize.height
                        if (isFullscreen && !hasManualOrientationOverride) {
                            isFullscreenLandscape = videoHeight <= videoWidth
                        }
                    }
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                    VideoPipState.isPlaying = playing
                }

                override fun onPlayerError(error: PlaybackException) {
                    isBuffering = false
                    errorMessage = "无法播放该视频（${error.errorCodeName}）"
                }
            }
            attachedListener = listener
            controller.addListener(listener)

            val metaBuilder = MediaMetadata.Builder()
                .setTitle(pageTitle.ifBlank { "网页视频" })
                .setArtist("Jools 浏览器")
            if (posterUrl.startsWith("http://") || posterUrl.startsWith("https://")) {
                metaBuilder.setArtworkUri(Uri.parse(posterUrl))
            }
            val item = MediaItem.Builder()
                .setUri(Uri.parse(videoUrl))
                .setMediaMetadata(metaBuilder.build())
                .build()
            controller.setMediaItem(item)
            if (initialPositionMs > 0L) controller.seekTo(initialPositionMs)
            controller.playWhenReady = true
            controller.prepare()
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            VideoPipState.isFloatingPlayerActive = false
            VideoPipState.isPlaying = false
            VideoPipState.isInPipMode = false
            attachedListener?.let { l -> mediaController?.removeListener(l) }
            playerViewRef?.player = null
            MediaController.releaseFuture(controllerFuture)
            mediaController = null
            applyFullscreenSystemUi(false)
        }
    }

    LaunchedEffect(mediaController, posterUrl, pageTitle) {
        val controller = mediaController ?: return@LaunchedEffect
        if (!posterUrl.startsWith("http://") && !posterUrl.startsWith("https://")) return@LaunchedEffect
        val artBytes = withContext(Dispatchers.IO) {
            fetchArtworkBytes(posterUrl, pageUrl, userAgent)
        } ?: return@LaunchedEffect
        val curItem = controller.currentMediaItem ?: return@LaunchedEffect
        val updatedMeta = curItem.mediaMetadata.buildUpon()
            .setTitle(pageTitle.ifBlank { "网页视频" })
            .setArtist("Jools 浏览器")
            .setArtworkData(artBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            .build()
        controller.replaceMediaItem(
            controller.currentMediaItemIndex,
            curItem.buildUpon().setMediaMetadata(updatedMeta).build()
        )
    }

    LaunchedEffect(mediaController, isSeeking) {
        val controller = mediaController ?: return@LaunchedEffect
        while (true) {
            if (!isSeeking) {
                val pos = controller.currentPosition.coerceAtLeast(0L)
                val dur = controller.duration.coerceAtLeast(0L)
                currentPositionMs = pos
                durationMs = dur
                sliderPosition = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            }
            delay(400)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, isSeeking, controlInteractionTick) {
        if (controlsVisible && isPlaying && !isSeeking) {
            delay(5000)
            controlsVisible = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isFullscreen) Modifier.background(Color.Black) else Modifier)
            .zIndex(25f)
    ) {
        val screenWidthPx = with(density) { maxWidth.toPx() }
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val edgeMarginPx = with(density) { 8.dp.toPx() }
        val baseWidthPx = screenWidthPx * 0.86f
        val maxRestingWidthPx = (screenWidthPx - edgeMarginPx * 2f).coerceAtLeast(baseWidthPx)
        val maxRestingScale = (maxRestingWidthPx / baseWidthPx).coerceAtLeast(1f)
        val minScale = 0.25f

        val safeTopPx = with(density) { 28.dp.toPx() }
        val safeBottomPx = with(density) { 56.dp.toPx() }
        val defaultRestHPx = baseWidthPx * (9f / 16f)
        val initOffsetX = remember(videoUrl) {
            if (initialAnchorInViewport && webViewBounds != null && webViewBounds.width > 0f) {
                val cx = webViewBounds.left + initialCenterXRatio.coerceIn(0f, 1f) * webViewBounds.width
                (cx - baseWidthPx / 2f).coerceIn(0f, (screenWidthPx - baseWidthPx).coerceAtLeast(0f))
            } else {
                (screenWidthPx - baseWidthPx) / 2f
            }
        }
        val initOffsetY = remember(videoUrl) {
            val maxY = (screenHeightPx - defaultRestHPx - safeBottomPx).coerceAtLeast(safeTopPx)
            if (initialAnchorInViewport && webViewBounds != null && webViewBounds.height > 0f) {
                val cy = webViewBounds.top + initialCenterYRatio.coerceIn(0f, 1f) * webViewBounds.height
                (cy - defaultRestHPx / 2f).coerceIn(safeTopPx, maxY)
            } else {
                (screenHeightPx * 0.36f - defaultRestHPx / 2f).coerceIn(safeTopPx, maxY)
            }
        }

        val scaleAnim = remember { Animatable(0.88f) }
        val offsetXAnim = remember { Animatable(initOffsetX) }
        val offsetYAnim = remember { Animatable(initOffsetY) }

        LaunchedEffect(Unit) {
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
            )
        }



        val minimizedWidthDp = 22.dp
        val minimizedHeightDp = 68.dp
        val minimizedWidthPx = with(density) { minimizedWidthDp.toPx() }
        val minimizedHeightPx = with(density) { minimizedHeightDp.toPx() }
        var minimizedY by remember { mutableFloatStateOf(screenHeightPx * 0.42f) }

        val inPip = VideoPipState.isInPipMode
        if (inPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val videoRatioModifier = when (aspectMode) {
                        BrowserVideoAspectMode.RATIO_16_9 -> Modifier.aspectRatio(16f / 9f)
                        BrowserVideoAspectMode.RATIO_4_3 -> Modifier.aspectRatio(4f / 3f)
                        else -> Modifier.fillMaxSize()
                    }
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = mediaController
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                playerViewRef = this
                            }
                        },
                        update = { view ->
                            if (view.player !== mediaController) {
                                view.player = mediaController
                            }
                            val targetResize = when (aspectMode) {
                                BrowserVideoAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                BrowserVideoAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                BrowserVideoAspectMode.STRETCH,
                                BrowserVideoAspectMode.RATIO_16_9,
                                BrowserVideoAspectMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            }
                            if (view.resizeMode != targetResize) {
                                view.resizeMode = targetResize
                            }
                        },
                        modifier = videoRatioModifier.graphicsLayer {
                            val s = if (isFullscreen) fullscreenVideoScale else 1f
                            scaleX = s
                            scaleY = s
                        }
                    )
                }

                if (longPressSeekMode != 0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (isFullscreen) 48.dp else 16.dp)
                    ) {
                        Text(
                            text = if (longPressSeekMode < 0) "◀◀ 3x 快退中" else "▶▶ 3x 快进中",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        } else if (isMinimized && !isFullscreen) {
            val snapX = if (minimizedOnLeft) 0 else (screenWidthPx - minimizedWidthPx).roundToInt()
            val tabShape = if (minimizedOnLeft) {
                RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp)
            } else {
                RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)
            }
            Surface(
                shape = tabShape,
                color = Color(0xFF3A3A3E).copy(alpha = 0.88f),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset(snapX, minimizedY.roundToInt()) }
                    .size(width = minimizedWidthDp, height = minimizedHeightDp)
                    .clip(tabShape)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            minimizedY = (minimizedY + dragAmount.y).coerceIn(
                                safeTopPx,
                                (screenHeightPx - minimizedHeightPx - safeBottomPx).coerceAtLeast(safeTopPx)
                            )
                        }
                    }
                    .clickable {
                        isMinimized = false
                        val restScale = scaleAnim.value.coerceIn(minScale, maxRestingScale)
                        val restW = baseWidthPx * restScale
                        val restH = restW * (9f / 16f)
                        val targetX = ((screenWidthPx - restW) / 2f).coerceAtLeast(0f)
                        val targetY = minimizedY.coerceIn(
                            safeTopPx,
                            (screenHeightPx - restH - safeBottomPx).coerceAtLeast(safeTopPx)
                        )
                        scope.launch {
                            launch {
                                scaleAnim.animateTo(
                                    restScale,
                                    spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                                )
                            }
                            launch {
                                offsetXAnim.animateTo(
                                    targetX,
                                    spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow)
                                )
                            }
                            launch {
                                offsetYAnim.animateTo(
                                    targetY,
                                    spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow)
                                )
                            }
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .width(3.5.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.90f))
                    )
                }
            }
        } else {
            val playerBoxModifier = if (isFullscreen) {
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            } else {
                val baseWidthDp = with(density) { baseWidthPx.toDp() }
                Modifier
                    .offset { IntOffset(offsetXAnim.value.roundToInt(), offsetYAnim.value.roundToInt()) }
                    .width(baseWidthDp)
                    .aspectRatio(16f / 9f)
                    .graphicsLayer {
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                    .shadow(12.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .pointerInput(screenWidthPx, screenHeightPx) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            var childConsumed = firstDown.isConsumed
                            var moved = false
                            var wasMultiTouch = false
                            var totalPanDist = 0f
                            val downTime = System.currentTimeMillis()
                            if (!childConsumed) {
                                do {
                                    val event = awaitPointerEvent()
                                    if (event.changes.any { it.isConsumed }) {
                                        childConsumed = true
                                        break
                                    }
                                if (event.changes.size > 1) wasMultiTouch = true
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()

                                if (zoomChange != 1f || panChange.x != 0f || panChange.y != 0f) {
                                    totalPanDist += kotlin.math.hypot(panChange.x, panChange.y)
                                    if (totalPanDist > 10f || zoomChange != 1f) {
                                        moved = true
                                    }
                                    scope.launch {
                                        if (zoomChange != 1f) {
                                            val nextScale = (scaleAnim.value * zoomChange)
                                                .coerceIn(minScale, maxRestingScale * 2.2f)
                                            val oldW = baseWidthPx * scaleAnim.value
                                            val newW = baseWidthPx * nextScale
                                            val oldH = oldW * (9f / 16f)
                                            val newH = newW * (9f / 16f)
                                            scaleAnim.snapTo(nextScale)
                                            offsetXAnim.snapTo(offsetXAnim.value - (newW - oldW) / 2f)
                                            offsetYAnim.snapTo(offsetYAnim.value - (newH - oldH) / 2f)
                                        }
                                        if (moved) {
                                            offsetXAnim.snapTo(offsetXAnim.value + panChange.x)
                                            offsetYAnim.snapTo(offsetYAnim.value + panChange.y)
                                        }
                                    }
                                    if (moved) {
                                        controlInteractionTick++
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                                } while (event.changes.any { it.pressed })
                            }

                            if (childConsumed) {
                                return@awaitEachGesture
                            }

                            if (!moved && !wasMultiTouch && (System.currentTimeMillis() - downTime) < 350L) {
                                val boxW = (baseWidthPx * scaleAnim.value).coerceAtLeast(1f)
                                handleVideoTap(firstDown.position.x, boxW)
                                return@awaitEachGesture
                            }

                            val curScale = scaleAnim.value
                            val clampedScale = curScale.coerceIn(minScale, maxRestingScale)
                            val finalW = baseWidthPx * clampedScale
                            val finalH = finalW * (9f / 16f)

                            var targetX = offsetXAnim.value
                            var targetY = offsetYAnim.value
                            if (clampedScale != curScale) {
                                val oldW = baseWidthPx * curScale
                                val oldH = oldW * (9f / 16f)
                                targetX -= (finalW - oldW) / 2f
                                targetY -= (finalH - oldH) / 2f
                            }

                            val hiddenLeft = -targetX
                            val hiddenRight = (targetX + finalW) - screenWidthPx
                            val twoThirdsW = finalW * (2f / 3f)

                            if (moved && (hiddenLeft > twoThirdsW || hiddenRight > twoThirdsW)) {
                                minimizedOnLeft = hiddenLeft > twoThirdsW
                                minimizedY = targetY.coerceIn(
                                    safeTopPx,
                                    (screenHeightPx - minimizedHeightPx - safeBottomPx).coerceAtLeast(safeTopPx)
                                )
                                isMinimized = true
                            } else {
                                val maxX = (screenWidthPx - finalW - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                                val maxY = (screenHeightPx - finalH - safeBottomPx).coerceAtLeast(safeTopPx)
                                val clampedX = targetX.coerceIn(edgeMarginPx, maxX)
                                val clampedY = targetY.coerceIn(safeTopPx, maxY)

                                val bounceSpec = spring<Float>(
                                    dampingRatio = 0.68f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                                scope.launch {
                                    launch { scaleAnim.animateTo(clampedScale, bounceSpec) }
                                    launch { offsetXAnim.animateTo(clampedX, bounceSpec) }
                                    launch { offsetYAnim.animateTo(clampedY, bounceSpec) }
                                }
                            }
                        }
                    }
            }

            Box(modifier = playerBoxModifier) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val videoRatioModifier = when (aspectMode) {
                        BrowserVideoAspectMode.RATIO_16_9 -> Modifier.aspectRatio(16f / 9f)
                        BrowserVideoAspectMode.RATIO_4_3 -> Modifier.aspectRatio(4f / 3f)
                        else -> Modifier.fillMaxSize()
                    }
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = mediaController
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                playerViewRef = this
                            }
                        },
                        update = { view ->
                            if (view.player !== mediaController) {
                                view.player = mediaController
                            }
                            val targetResize = when (aspectMode) {
                                BrowserVideoAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                BrowserVideoAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                BrowserVideoAspectMode.STRETCH,
                                BrowserVideoAspectMode.RATIO_16_9,
                                BrowserVideoAspectMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            }
                            if (view.resizeMode != targetResize) {
                                view.resizeMode = targetResize
                                view.requestLayout()
                            }
                        },
                        modifier = videoRatioModifier
                    )
                }

                // 全屏手势仅挂载在控制层下方的画面层，确保点击/长按控制按钮不会误触隐藏或3倍速
                if (isFullscreen) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(screenWidthPx) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = true)
                                    val boxW = size.width.toFloat().coerceAtLeast(1f)
                                    val side = if (down.position.x < boxW / 2f) -1 else 1
                                    var longPressed = false
                                    var isPinching = false
                                    val lpJob = scope.launch {
                                        delay(350L)
                                        if (!isPinching) {
                                            longPressed = true
                                            val c = mediaController
                                            wasPlayingBeforeLongPress = c?.isPlaying == true
                                            longPressSeekMode = side
                                            if (side > 0 && c != null) {
                                                c.play()
                                                c.setPlaybackSpeed(3.0f)
                                            } else if (side < 0) {
                                                c?.pause()
                                            }
                                        }
                                    }
                                    do {
                                        val event = awaitPointerEvent()
                                        val pressedCount = event.changes.count { it.pressed }
                                        if (pressedCount >= 2 || isPinching) {
                                            if (!isPinching) {
                                                isPinching = true
                                                lpJob.cancel()
                                            }
                                            val zoom = event.calculateZoom()
                                            if (kotlin.math.abs(zoom - 1f) > 0.002f) {
                                                fullscreenVideoScale = (fullscreenVideoScale * zoom).coerceIn(0.5f, 3.0f)
                                                fullscreenZoomOverlay = "画面 ${(fullscreenVideoScale * 100f).toInt()}%"
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })
                                    lpJob.cancel()
                                    if (longPressed) {
                                        longPressSeekMode = 0
                                        val c = mediaController
                                        if (c != null) {
                                            c.setPlaybackSpeed(playbackSpeed)
                                            if (wasPlayingBeforeLongPress) c.play() else c.pause()
                                        }
                                    } else if (isPinching) {
                                        fullscreenZoomOverlay = null
                                        if (fullscreenVideoScale in 0.96f..1.04f) {
                                            fullscreenVideoScale = 1f
                                        }
                                    } else {
                                        handleVideoTap(down.position.x, boxW)
                                    }
                                }
                            }
                    )
                }

                fullscreenZoomOverlay?.let { tip ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Text(
                            text = tip,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }

                if (seekOverlaySide != 0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.68f),
                        modifier = Modifier
                            .align(if (seekOverlaySide < 0) Alignment.CenterStart else Alignment.CenterEnd)
                            .padding(horizontal = if (isFullscreen) 48.dp else 18.dp)
                    ) {
                        Text(
                            text = if (seekOverlaySide < 0) "<< ${seekOverlayAccumSec}秒" else "${seekOverlayAccumSec}秒 >>",
                            color = Color.White,
                            fontSize = if (isFullscreen) 15.sp else 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }

                if (isBuffering && errorMessage == null) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(34.dp)
                    )
                }

                errorMessage?.let { msg ->
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(msg, color = Color.White, fontSize = 12.sp)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.22f),
                            modifier = Modifier.clickable { closePlayer() }
                        ) {
                            Text(
                                text = "关闭",
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Top bar: Top-left X + Video Name, Top-right Speed
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val d = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                                        d.consume()
                                        controlInteractionTick++
                                    }
                                }
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                                    )
                                )
                                .then(if (isFullscreen) Modifier.statusBarsPadding() else Modifier)
                                .padding(
                                    start = if (isFullscreen) 28.dp else 8.dp,
                                    end = if (isFullscreen) 28.dp else 8.dp,
                                    top = if (isFullscreen) 12.dp else 6.dp,
                                    bottom = 6.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { closePlayer() },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "关闭播放器",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = pageTitle.ifBlank { "视频播放" },
                                color = Color.White,
                                fontSize = if (isFullscreen) 14.sp else 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            if (isFullscreen) {
                                IconButton(
                                    onClick = {
                                        controlInteractionTick++
                                        hasManualOrientationOverride = true
                                        isFullscreenLandscape = !isFullscreenLandscape
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ScreenRotation,
                                        contentDescription = "旋转屏幕",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = if (aspectMode == BrowserVideoAspectMode.FIT) 0.2f else 0.32f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        controlInteractionTick++
                                        val entries = BrowserVideoAspectMode.entries
                                        aspectMode = entries[(entries.indexOf(aspectMode) + 1) % entries.size]
                                    }
                            ) {
                                Text(
                                    text = aspectMode.label,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val nextIdx = (speeds.indexOf(playbackSpeed) + 1) % speeds.size
                                        val nextSpeed = speeds[nextIdx]
                                        playbackSpeed = nextSpeed
                                        mediaController?.setPlaybackSpeed(nextSpeed)
                                    }
                            ) {
                                val speedLabel = if (playbackSpeed == 1.0f) "1x" else "${playbackSpeed}x"
                                Text(
                                    text = speedLabel,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // Center Play/Pause
                        if (errorMessage == null) {
                            IconButton(
                                onClick = {
                                    val c = mediaController ?: return@IconButton
                                    if (c.isPlaying) c.pause() else c.play()
                                },
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(if (isFullscreen) 56.dp else 40.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.5f))
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "暂停" else "播放",
                                    tint = Color.White,
                                    modifier = Modifier.size(if (isFullscreen) 32.dp else 24.dp)
                                )
                            }
                        }

                        // Middle-Right: Download button
                        if (errorMessage == null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 12.dp else 6.dp),
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = if (isFullscreen) 28.dp else 6.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(if (isFullscreen) 40.dp else 24.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.45f))
                                        .clickable { onDownloadVideo(videoUrl) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "下载视频",
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isFullscreen) 20.dp else 13.dp)
                                    )
                                }

                            }
                        }

                        // Bottom bar: Left time/total, Center slim expressive progress line, Right fullscreen toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val d = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                                        d.consume()
                                        controlInteractionTick++
                                    }
                                }
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                                    )
                                )
                                .then(if (isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                                .padding(
                                    start = if (isFullscreen) 28.dp else 8.dp,
                                    end = if (isFullscreen) 28.dp else 8.dp,
                                    top = 4.dp,
                                    bottom = if (isFullscreen) 14.dp else 4.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${formatVideoTime(currentPositionMs)}/${formatVideoTime(durationMs)}",
                                color = Color.White,
                                fontSize = if (isFullscreen) 12.sp else 10.sp
                            )
                            ExpressiveSlimSeekBar(
                                value = sliderPosition,
                                onValueChange = { ratio ->
                                    isSeeking = true
                                    controlInteractionTick++
                                    sliderPosition = ratio
                                    if (durationMs > 0L) {
                                        currentPositionMs = (ratio * durationMs).toLong()
                                    }
                                },
                                onValueChangeFinished = {
                                    if (durationMs > 0L) {
                                        mediaController?.seekTo((sliderPosition * durationMs).toLong())
                                    }
                                    isSeeking = false
                                    controlInteractionTick++
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                            IconButton(
                                onClick = {
                                    controlInteractionTick++
                                    if (!isFullscreen) {
                                        hasManualOrientationOverride = false
                                        isFullscreenLandscape = !isPortraitVideo()
                                        isFullscreen = true
                                    } else {
                                        isFullscreen = false
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = if (isFullscreen) "退出全屏" else "全屏播放",
                                    tint = Color.White,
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

@Composable
private fun ExpressiveSlimSeekBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    var barWidthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .height(28.dp)
            .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isDragging = true
                    onValueChange((down.position.x / barWidthPx).coerceIn(0f, 1f))
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.pressed) {
                            change.consume()
                            onValueChange((change.position.x / barWidthPx).coerceIn(0f, 1f))
                        }
                    } while (event.changes.any { it.pressed })
                    isDragging = false
                    onValueChangeFinished()
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.30f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(value.coerceIn(0f, 1f))
                .height(if (isDragging) 3.5.dp else 2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White)
        )
        val thumbSize = if (isDragging) 12.dp else 8.dp
        val density = LocalDensity.current
        val thumbOffsetPx = ((barWidthPx - with(density) { thumbSize.toPx() }) * value.coerceIn(0f, 1f))
            .coerceAtLeast(0f)
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffsetPx.roundToInt(), 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

private fun formatVideoTime(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

private fun fetchArtworkBytes(posterUrl: String, pageUrl: String, userAgent: String): ByteArray? {
    return runCatching {
        val cookie = CookieManager.getInstance().getCookie(pageUrl).orEmpty()
        val conn = (URL(posterUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 10000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent.ifBlank { "Mozilla/5.0" })
            if (pageUrl.isNotBlank()) setRequestProperty("Referer", pageUrl)
            if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val rawBytes = conn.inputStream.use { it.readBytes() }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return@runCatching null
            val maxDim = 512
            val scale = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height, 1f)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bmp
            }
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            if (scaled !== bmp) scaled.recycle()
            bmp.recycle()
            baos.toByteArray()
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
