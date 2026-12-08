package com.jaben.tools.ui.screens

import com.jaben.tools.ui.components.FilePreviewThumbnail
import com.jaben.tools.ui.components.isolatedVerticalBounce
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.jaben.tools.data.DanmakuAnimeResult
import com.jaben.tools.data.DanmakuComment
import com.jaben.tools.data.DanmakuEpisodeResult
import com.jaben.tools.data.DanmakuSettings
import com.jaben.tools.data.TvBoxDanmakuManager
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.input.pointer.pointerInput
import com.jaben.tools.data.GfwRuleManager
import com.jaben.tools.data.VodEpisode
import com.jaben.tools.data.VodPlayLine
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.jaben.tools.data.BrowserDownloadManager
import com.jaben.tools.data.DownloadStatus
import com.jaben.tools.data.DownloadTaskItem
import com.jaben.tools.data.ProxyManager
import java.io.File
import com.jaben.tools.data.TvBoxParsedConfig
import com.jaben.tools.data.TvBoxRepoEntry
import com.jaben.tools.data.TvBoxRepository
import com.jaben.tools.data.TvBoxSite
import com.jaben.tools.data.TvBoxSubscription
import com.jaben.tools.data.TvBoxWatchHistory
import com.jaben.tools.data.VodCategory
import com.jaben.tools.data.VodDetail
import com.jaben.tools.data.VodItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

private val tvBoxImageCache = object : android.util.LruCache<String, Bitmap>(160) {}
private val tvBoxTitlePosterCache = object : android.util.LruCache<String, Bitmap>(120) {}
private val tvBoxScrapedUrlCache = java.util.concurrent.ConcurrentHashMap<String, String>()

private fun cleanPosterQueryTitle(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return raw.trim()
        .replace(Regex("\\[[^\\]]*\\]|【[^】]*】|\\([^)]*\\)|（[^）]*）"), " ")
        .replace(Regex("\\b(4k|2k|1080p|720p|hd|bd|ts|tc|国语|粤语|中字|双语|抢先版|完结)\\b", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}

private fun scrapePosterUrlMultiChannel(title: String): String? {
    val clean = cleanPosterQueryTitle(title)
    if (clean.isBlank()) return null
    tvBoxScrapedUrlCache[clean]?.let { return it.ifBlank { null } }

    val baseNoSeason = clean.replace(Regex("第[一二三四五六七八九十百0-9]+[季部辑].*$"), "").trim()
    val queries = listOf(clean, baseNoSeason).filter { it.isNotBlank() }.distinct()

    fun httpText(urlStr: String, referer: String? = null): String? = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 5_000
            readTimeout = 6_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
            if (!referer.isNullOrBlank()) setRequestProperty("Referer", referer)
        }
        try {
            if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    for (q in queries) {
        val enc = java.net.URLEncoder.encode(q, "UTF-8")
        // 1. 豆瓣影视建议
        val dbRaw = httpText("https://movie.douban.com/j/subject_suggest?q=$enc", "https://movie.douban.com/")
        if (!dbRaw.isNullOrBlank()) {
            val dbUrl = runCatching {
                val arr = org.json.JSONArray(dbRaw)
                (0 until arr.length()).firstNotNullOfOrNull { idx ->
                    arr.optJSONObject(idx)?.optString("img")?.trim()?.takeIf { it.startsWith("http") }
                }
            }.getOrNull()
            if (!dbUrl.isNullOrBlank()) {
                tvBoxScrapedUrlCache[clean] = dbUrl
                return dbUrl
            }
        }

        // 2. Bangumi 番剧/动漫库
        val bgmRaw = httpText("https://api.bgm.tv/search/subject/$enc?type=2&responseGroup=medium&max_results=5")
        if (!bgmRaw.isNullOrBlank()) {
            val bgmUrl = runCatching {
                val obj = org.json.JSONObject(bgmRaw)
                val list = obj.optJSONArray("list")
                if (list != null && list.length() > 0) {
                    (0 until list.length()).firstNotNullOfOrNull { idx ->
                        val imgs = list.optJSONObject(idx)?.optJSONObject("images")
                        (imgs?.optString("large")?.takeIf { it.startsWith("http") }
                            ?: imgs?.optString("common")?.takeIf { it.startsWith("http") }
                            ?: imgs?.optString("medium")?.takeIf { it.startsWith("http") })
                    }
                } else null
            }.getOrNull()
            if (!bgmUrl.isNullOrBlank()) {
                tvBoxScrapedUrlCache[clean] = bgmUrl
                return bgmUrl
            }
        }

        // 3. Bing 图片海报兜底
        val bingEnc = java.net.URLEncoder.encode("$q 海报", "UTF-8")
        val bingHtml = httpText("https://cn.bing.com/images/search?q=$bingEnc&first=1", "https://cn.bing.com/")
        if (!bingHtml.isNullOrBlank()) {
            val m = Regex("https://tse[0-9]+\\.mm\\.bing\\.net/th/id/[^\"'&\\s<>]+").find(bingHtml)
            val bingUrl = m?.value?.replace("&amp;", "&")
            if (!bingUrl.isNullOrBlank()) {
                tvBoxScrapedUrlCache[clean] = bingUrl
                return bingUrl
            }
        }
    }

    tvBoxScrapedUrlCache[clean] = ""
    return null
}

@Composable
private fun TvBoxPosterImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val cleanTitle = cleanPosterQueryTitle(contentDescription)
    val cacheKey = url.ifBlank { "title:$cleanTitle" }
    var bmp by remember(cacheKey, cleanTitle) {
        mutableStateOf(
            (if (cacheKey.isNotBlank()) tvBoxImageCache.get(cacheKey) else null)
                ?: (if (cleanTitle.isNotBlank()) tvBoxTitlePosterCache.get(cleanTitle) else null)
        )
    }
    LaunchedEffect(cacheKey, cleanTitle) {
        if (bmp == null) {
            val loaded = withContext(Dispatchers.IO) {
                fun fetchBmp(raw: String): android.graphics.Bitmap? {
                    var clean = raw.trim()
                    if (clean.isBlank()) return null
                    if (clean.startsWith("//")) clean = "https:$clean"
                    val tries = if (clean.startsWith("http://", ignoreCase = true)) {
                        listOf("https://" + clean.drop(7), clean)
                    } else listOf(clean)
                    for (cand in tries) {
                        val b = runCatching {
                            val parsed = URL(cand)
                            val host = parsed.host.lowercase()
                            val ref = if (host.contains("douban")) "https://movie.douban.com/" else "${parsed.protocol}://${parsed.host}/"
                            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                                instanceFollowRedirects = true
                                connectTimeout = 8_000
                                readTimeout = 10_000
                                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
                                setRequestProperty("Referer", ref)
                            }
                            try {
                                if (conn.responseCode in 200..299) {
                                    conn.inputStream.use { BitmapFactory.decodeStream(it) }
                                } else null
                            } finally {
                                conn.disconnect()
                            }
                        }.getOrNull()
                        if (b != null && b.width >= 16 && b.height >= 16) return b
                    }
                    return null
                }
                var img = fetchBmp(url)
                if (img == null && cleanTitle.isNotBlank()) {
                    img = tvBoxTitlePosterCache.get(cleanTitle)
                }
                if (img == null && !contentDescription.isNullOrBlank()) {
                    val scraped = scrapePosterUrlMultiChannel(contentDescription)
                    if (!scraped.isNullOrBlank()) {
                        img = fetchBmp(scraped)
                    }
                }
                img
            }
            if (loaded != null) {
                if (cacheKey.isNotBlank()) tvBoxImageCache.put(cacheKey, loaded)
                if (cleanTitle.isNotBlank()) tvBoxTitlePosterCache.put(cleanTitle, loaded)
                bmp = loaded
            }
        }
    }

    if (bmp != null) {
        Image(
            bitmap = bmp!!.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvBoxScreen(
    downloadManager: BrowserDownloadManager? = null,
    onOpenBrowser: (String) -> Unit = {},
    onOpenDownloader: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val repo = remember { TvBoxRepository(context) }
    val danmakuMgr = remember { TvBoxDanmakuManager(context) }
    val sharedExoPlayer = remember {
        val sslFactory = runCatching {
            val tm = arrayOf<javax.net.ssl.TrustManager>(object : javax.net.ssl.X509TrustManager {
                override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            })
            val sc = javax.net.ssl.SSLContext.getInstance("TLS")
            sc.init(null, tm, java.security.SecureRandom())
            sc.socketFactory
        }.getOrNull()
        val safeDns = object : okhttp3.Dns {
            private val cache = java.util.concurrent.ConcurrentHashMap<String, List<java.net.InetAddress>>()
            override fun lookup(hostname: String): List<java.net.InetAddress> {
                val sys = runCatching { okhttp3.Dns.SYSTEM.lookup(hostname) }.getOrNull().orEmpty()
                    .filter { !it.isAnyLocalAddress && !it.isLoopbackAddress }
                if (sys.isNotEmpty()) return sys
                cache[hostname]?.let { if (it.isNotEmpty()) return it }
                val dohList = runCatching {
                    val conn = java.net.URL("https://223.5.5.5/resolve?name=${java.net.URLEncoder.encode(hostname, "UTF-8")}&type=A")
                        .openConnection() as java.net.HttpURLConnection
                    conn.connectTimeout = 2500
                    conn.readTimeout = 2500
                    val text = conn.inputStream.bufferedReader().readText()
                    val ans = org.json.JSONObject(text).optJSONArray("Answer") ?: return@runCatching emptyList()
                    buildList {
                        for (i in 0 until ans.length()) {
                            val obj = ans.optJSONObject(i) ?: continue
                            if (obj.optInt("type") == 1) {
                                val ip = obj.optString("data").trim()
                                if (ip.isNotBlank() && ip != "0.0.0.0" && ip != "127.0.0.1") {
                                    add(java.net.InetAddress.getByName(ip))
                                }
                            }
                        }
                    }
                }.getOrNull().orEmpty()
                if (dohList.isNotEmpty()) {
                    cache[hostname] = dohList
                    return dohList
                }
                throw java.net.UnknownHostException("DNS blocked or unreachable: $hostname")
            }
        }
        val okClientBuilder = okhttp3.OkHttpClient.Builder()
            .dns(safeDns)
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectionPool(okhttp3.ConnectionPool(16, 15, java.util.concurrent.TimeUnit.SECONDS))
            .hostnameVerifier { _, _ -> true }
        if (sslFactory != null) {
            val tm = object : javax.net.ssl.X509TrustManager {
                override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            }
            okClientBuilder.sslSocketFactory(sslFactory, tm)
        }
        val okClient = okClientBuilder.build()
        val ua = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        val httpFactory = androidx.media3.datasource.DataSource.Factory {
            object : androidx.media3.datasource.BaseDataSource(true) {
                private var response: okhttp3.Response? = null
                private var stream: java.io.InputStream? = null
                private var openedUri: android.net.Uri? = null
                private var bytesRemaining: Long = 0L

                override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
                    transferInitializing(dataSpec)
                    val urlStr = dataSpec.uri.toString()
                    val reqBuilder = okhttp3.Request.Builder()
                        .url(urlStr)
                        .header("User-Agent", ua)
                        .header("Accept", "*/*")
                    runCatching {
                        val u = java.net.URL(urlStr)
                        val origin = "${u.protocol}://${u.authority}"
                        reqBuilder.header("Referer", "$origin/")
                        reqBuilder.header("Origin", origin)
                    }
                    dataSpec.httpRequestHeaders.forEach { (k, v) ->
                        reqBuilder.header(k, v)
                    }
                    if (dataSpec.position > 0L || dataSpec.length != androidx.media3.common.C.LENGTH_UNSET.toLong()) {
                        val end = if (dataSpec.length != androidx.media3.common.C.LENGTH_UNSET.toLong()) {
                            (dataSpec.position + dataSpec.length - 1).toString()
                        } else ""
                        reqBuilder.header("Range", "bytes=${dataSpec.position}-$end")
                    }
                    val resp = okClient.newCall(reqBuilder.build()).execute()
                    response = resp
                    if (!resp.isSuccessful) {
                        val code = resp.code
                        resp.close()
                        throw androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException(
                            code,
                            resp.message,
                            null,
                            resp.headers.toMultimap(),
                            dataSpec,
                            ByteArray(0)
                        )
                    }
                    val body = resp.body ?: throw java.io.IOException("Empty body")
                    stream = body.byteStream()
                    openedUri = dataSpec.uri
                    val contentLen = body.contentLength()
                    bytesRemaining = if (dataSpec.length != androidx.media3.common.C.LENGTH_UNSET.toLong()) {
                        dataSpec.length
                    } else if (contentLen >= 0L) {
                        contentLen
                    } else {
                        androidx.media3.common.C.LENGTH_UNSET.toLong()
                    }
                    transferStarted(dataSpec)
                    return bytesRemaining
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    if (length == 0) return 0
                    if (bytesRemaining == 0L) return androidx.media3.common.C.RESULT_END_OF_INPUT
                    val toRead = if (bytesRemaining == androidx.media3.common.C.LENGTH_UNSET.toLong()) {
                        length
                    } else {
                        minOf(length.toLong(), bytesRemaining).toInt()
                    }
                    val n = stream?.read(buffer, offset, toRead) ?: -1
                    if (n == -1) return androidx.media3.common.C.RESULT_END_OF_INPUT
                    if (bytesRemaining != androidx.media3.common.C.LENGTH_UNSET.toLong()) {
                        bytesRemaining -= n
                    }
                    bytesTransferred(n)
                    return n
                }

                override fun getUri(): android.net.Uri? = openedUri

                override fun close() {
                    openedUri = null
                    runCatching { stream?.close() }
                    runCatching { response?.close() }
                    stream = null
                    response = null
                    transferEnded()
                }
            }
        }
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(30_000, 90_000, 800, 1_500)
            .setTargetBufferBytes(64 * 1024 * 1024)
            .setBackBuffer(15_000, true)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val audioAttrs = androidx.media3.common.AudioAttributes.Builder()
            .setUsage(androidx.media3.common.C.USAGE_MEDIA)
            .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val swFlag = java.util.concurrent.atomic.AtomicBoolean(false)
        val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                val all = androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder
                )
                if (swFlag.get() && mimeType.startsWith("video/", ignoreCase = true)) {
                    val sw = all.filter {
                        val n = it.name.lowercase()
                        it.softwareOnly || n.startsWith("c2.android.") || n.startsWith("omx.google.")
                    }
                    sw.ifEmpty { all }
                } else {
                    all
                }
            }
        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
            .apply {
                tvBoxSoftwareDecoderFlags[this] = swFlag
                setAudioAttributes(audioAttrs, true)
                playWhenReady = true
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
            }
    }
    val localExoPlayer = remember {
        val baseFactory = DefaultDataSource.Factory(context)
        val skipOffsetCache = java.util.concurrent.ConcurrentHashMap<String, Long>()
        val dataSourceFactory = androidx.media3.datasource.DataSource.Factory {
            val inner = baseFactory.createDataSource()
            object : androidx.media3.datasource.DataSource {
                private var skipOffset = 0L
                override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
                    inner.addTransferListener(transferListener)
                }
                override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
                    val uriLower = dataSpec.uri.toString().lowercase()
                    val isDirectContainer = uriLower.endsWith(".mp4") || uriLower.endsWith(".mkv") ||
                        uriLower.endsWith(".mov") || uriLower.endsWith(".m4v") ||
                        uriLower.endsWith(".webm") || uriLower.endsWith(".flv")
                    if (isDirectContainer) {
                        return inner.open(dataSpec)
                    }
                    if (dataSpec.position == 0L) {
                        val quickLen = 512
                        val quickBuf = ByteArray(quickLen)
                        var qRead = 0
                        runCatching {
                            inner.open(dataSpec.buildUpon().setLength(quickLen.toLong()).build())
                            while (qRead < quickLen) {
                                val r = inner.read(quickBuf, qRead, quickLen - qRead)
                                if (r <= 0) break
                                qRead += r
                            }
                        }
                        runCatching { inner.close() }
                        val isKnownClean = (qRead > 376 && quickBuf[0] == 0x47.toByte() && quickBuf[188] == 0x47.toByte() && quickBuf[376] == 0x47.toByte()) ||
                            (qRead >= 8 && quickBuf[4] == 'f'.code.toByte() && quickBuf[5] == 't'.code.toByte()) ||
                            (qRead >= 3 && quickBuf[0] == 'F'.code.toByte() && quickBuf[1] == 'L'.code.toByte() && quickBuf[2] == 'V'.code.toByte()) ||
                            (qRead >= 4 && quickBuf[0] == 0x1A.toByte() && quickBuf[1] == 0x45.toByte())
                        var foundSync = 0
                        if (!isKnownClean && qRead > 0) {
                            val probeLen = 524288
                            val probeBuf = ByteArray(probeLen)
                            var readTotal = 0
                            runCatching {
                                inner.open(dataSpec.buildUpon().setLength(probeLen.toLong()).build())
                                while (readTotal < probeLen) {
                                    val r = inner.read(probeBuf, readTotal, probeLen - readTotal)
                                    if (r <= 0) break
                                    readTotal += r
                                }
                            }
                            runCatching { inner.close() }
                            if (readTotal > 376) {
                                for (idx in 0 until (readTotal - 376)) {
                                    if (probeBuf[idx] == 0x47.toByte() &&
                                        probeBuf[idx + 188] == 0x47.toByte() &&
                                        probeBuf[idx + 376] == 0x47.toByte() &&
                                        (idx + 564 >= readTotal || probeBuf[idx + 564] == 0x47.toByte())
                                    ) {
                                        foundSync = idx
                                        break
                                    }
                                }
                            }
                        }
                        skipOffset = foundSync.toLong()
                        skipOffsetCache[dataSpec.uri.toString()] = skipOffset
                        val realSpec = if (skipOffset > 0L) {
                            dataSpec.buildUpon().setPosition(skipOffset).build()
                        } else dataSpec
                        return inner.open(realSpec)
                    }
                    val effectiveOffset = if (skipOffset > 0L) skipOffset else (skipOffsetCache[dataSpec.uri.toString()] ?: 0L)
                    val adjSpec = if (effectiveOffset > 0L) {
                        dataSpec.buildUpon().setPosition(dataSpec.position + effectiveOffset).build()
                    } else dataSpec
                    return inner.open(adjSpec)
                }
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = inner.read(buffer, offset, length)
                override fun getUri(): android.net.Uri? = inner.uri
                override fun getResponseHeaders(): Map<String, List<String>> = inner.responseHeaders
                override fun close() = inner.close()
            }
        }
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setTsExtractorFlags(
                androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
            )
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
        val localLoadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_000, 15_000, 300, 800)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val audioAttrs = androidx.media3.common.AudioAttributes.Builder()
            .setUsage(androidx.media3.common.C.USAGE_MEDIA)
            .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val swFlag = java.util.concurrent.atomic.AtomicBoolean(false)
        val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                val all = androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder
                )
                if (swFlag.get() && mimeType.startsWith("video/", ignoreCase = true)) {
                    val sw = all.filter {
                        val n = it.name.lowercase()
                        it.softwareOnly || n.startsWith("c2.android.") || n.startsWith("omx.google.")
                    }
                    sw.ifEmpty { all }
                } else {
                    all
                }
            }
        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(localLoadControl)
            .build()
            .apply {
                tvBoxSoftwareDecoderFlags[this] = swFlag
                setAudioAttributes(audioAttrs, true)
                playWhenReady = true
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
            }
    }

    var userPaused by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, sharedExoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                userPaused = true
                sharedExoPlayer.playWhenReady = false
                sharedExoPlayer.pause()
                localExoPlayer.playWhenReady = false
                localExoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            sharedExoPlayer.release()
            localExoPlayer.release()
        }
    }
    val dm = remember(downloadManager, context) {
        downloadManager ?: BrowserDownloadManager.getInstance(context, ProxyManager(context, GfwRuleManager(context)))
    }
    val allDownloadItems by dm.items.collectAsState()
    var homeTab by remember { mutableIntStateOf(0) } // 0 = 影视库, 1 = 已下载
    var showEpisodeDownloadDialog by remember { mutableStateOf(false) }
    var showDownloadNoticeDialog by remember { mutableStateOf(false) }
    fun openEpisodeDownload() {
        if (TvBoxDownloadNoticePrefs.shouldShow(context)) {
            sharedExoPlayer.pause()
            localExoPlayer.pause()
            showDownloadNoticeDialog = true
        } else {
            showEpisodeDownloadDialog = true
        }
    }

    var subscriptions by remember { mutableStateOf(repo.getSubscriptions()) }
    var activeSubId by remember { mutableStateOf(repo.getActiveSubscriptionId()) }
    var parsedConfig by remember { mutableStateOf<TvBoxParsedConfig?>(repo.getCachedConfig(activeSubId)) }
    val knownSitesByKey = remember { mutableStateMapOf<String, TvBoxSite>() }
    val knownSitesByApi = remember { mutableStateMapOf<String, TvBoxSite>() }
    var activeRepoEntry by remember { mutableStateOf<TvBoxRepoEntry?>(null) }
    var isLoadingConfig by remember { mutableStateOf(false) }
    var configError by remember { mutableStateOf<String?>(null) }

    val initialCachedWall = remember { repo.getCachedHomeWall() }
    var activeSite by remember { mutableStateOf<TvBoxSite?>(null) }
    var categories by remember { mutableStateOf(initialCachedWall?.categories.orEmpty()) }
    var selectedCategoryId by remember { mutableStateOf(initialCachedWall?.selectedCategoryId.orEmpty()) }
    val orderedCategories = remember(categories, selectedCategoryId) {
        if (selectedCategoryId.isBlank()) categories
        else {
            val sel = categories.firstOrNull { it.typeId == selectedCategoryId }
            if (sel == null) categories else listOf(sel) + categories.filterNot { it.typeId == selectedCategoryId }
        }
    }
    var vodItems by remember { mutableStateOf(initialCachedWall?.items.orEmpty()) }
    var isLoadingVod by remember { mutableStateOf(false) }
    var wallRefreshTriggeredToday by remember { mutableStateOf(false) }
    var activeProbeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var vodMessage by remember { mutableStateOf<String?>(null) }
    var currentPage by remember { mutableIntStateOf(1) }

    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var isProbingMetrics by remember { mutableStateOf(false) }
    var isShowingSearchResults by remember { mutableStateOf(false) }
    var tvSearchHistory by remember { mutableStateOf(repo.getSearchHistory()) }
    var showTvSearchHistory by remember { mutableStateOf(false) }
    val isImeVisible = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    var prevImeVisible by remember { mutableStateOf(false) }
    var isTvSearchFocused by remember { mutableStateOf(false) }
    var tvHistoryExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(isImeVisible) {
        if (isImeVisible && !prevImeVisible) {
            if (isTvSearchFocused && tvSearchHistory.isNotEmpty()) {
                showTvSearchHistory = true
                tvHistoryExpanded = false
            }
        } else if (!isImeVisible && prevImeVisible) {
            showTvSearchHistory = false
            tvHistoryExpanded = false
            if (isTvSearchFocused) {
                focusManager.clearFocus()
            }
        }
        prevImeVisible = isImeVisible
    }
    var searchResultItems by remember { mutableStateOf<List<VodItem>>(emptyList()) }
    var showSearchLogDialog by remember { mutableStateOf(false) }
    var searchLogText by remember { mutableStateOf("") }
    var activeSearchKeyword by remember { mutableStateOf("") }
    val searchGridState = remember(activeSearchKeyword) { LazyGridState() }
    var searchSelectedSiteKey by remember(activeSearchKeyword) { mutableStateOf("") }

    var selectedDetail by remember { mutableStateOf<VodDetail?>(null) }
    var isLoadingDetail by remember { mutableStateOf(false) }
    var browserFallbackItem by remember { mutableStateOf<VodItem?>(null) }

    var currentLineIndex by remember { mutableIntStateOf(0) }
    var currentEpisodeIndex by remember { mutableIntStateOf(0) }
    var failoverJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var activePlaybackToken by remember { mutableLongStateOf(0L) }
    val triedLineIndices = remember { mutableSetOf<Int>() }
    val triedSiteKeys = remember { mutableSetOf<String>() }
    val triedSubIds = remember { mutableSetOf<String>() }
    var showFullscreenSourcePicker by remember { mutableStateOf(false) }
    var showFullscreenEpisodePicker by remember { mutableStateOf(false) }
    var fullscreenSourceCandidates by remember { mutableStateOf<List<VodItem>>(emptyList()) }
    var isLoadingFullscreenSources by remember { mutableStateOf(false) }
    var resolvedStreamUrl by remember { mutableStateOf("") }
    var useNativeForUrl by remember(resolvedStreamUrl) { mutableStateOf(false) }
    val activeExoPlayer = if (
        resolvedStreamUrl.startsWith("file://", ignoreCase = true) ||
        resolvedStreamUrl.startsWith("content://", ignoreCase = true)
    ) localExoPlayer else sharedExoPlayer
    var sniffingWebUrl by remember { mutableStateOf<String?>(null) }
    var initialSeekMs by remember { mutableLongStateOf(0L) }
    var isFullscreen by remember { mutableStateOf(false) }


    // 弹幕状态
    var danmakuSources by remember { mutableStateOf(danmakuMgr.getSources()) }
    var activeDanmakuSourceId by remember { mutableStateOf(danmakuMgr.getActiveSourceId()) }
    var danmakuSettings by remember { mutableStateOf(danmakuMgr.getSettings()) }
    var danmakuComments by remember { mutableStateOf<List<DanmakuComment>>(emptyList()) }
    var danmakuCacheVersion by remember { mutableIntStateOf(0) }
    var danmakuLabel by remember { mutableStateOf("") }
    var isLoadingDanmaku by remember { mutableStateOf(false) }

    // 弹窗状态
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showHomeCloudDriveDialog by remember { mutableStateOf(false) }
    var tvSearchThreads by remember { mutableIntStateOf(repo.getSearchThreads()) }
    var tvDownloadThreads by remember { mutableIntStateOf(repo.getDownloadThreads()) }
    var tvShowInGallery by remember { mutableStateOf(repo.getShowDownloadedInGallery()) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showDownloadsDialog by remember { mutableStateOf(false) }
    var showOrganizeDialog by remember { mutableStateOf(false) }
    val organizeState by repo.organizeState.collectAsState()
    LaunchedEffect(organizeState.finishedAtMs) {
        if (organizeState.finishedAtMs > 0L) {
            repo.loadMergedSitePool().forEach { s ->
                knownSitesByKey[s.key] = s
                knownSitesByApi[s.effectiveApi] = s
            }
        }
    }
    var showDanmakuSearchDialog by remember { mutableStateOf(false) }
    var showDanmakuStyleDialog by remember { mutableStateOf(false) }
    var wasPlayingBeforeDanmakuModal by remember { mutableStateOf(false) }

    val anyDanmakuModalOpen = showDanmakuSearchDialog || showDanmakuStyleDialog || showDownloadsDialog || showEpisodeDownloadDialog
    LaunchedEffect(anyDanmakuModalOpen) {
        if (anyDanmakuModalOpen) {
            if (selectedDetail != null && !wasPlayingBeforeDanmakuModal) {
                wasPlayingBeforeDanmakuModal = !userPaused
            }
            if (selectedDetail != null) {
                userPaused = true
            }
        } else if (wasPlayingBeforeDanmakuModal) {
            wasPlayingBeforeDanmakuModal = false
            if (selectedDetail != null) {
                userPaused = false
            }
        }
    }
    var watchHistory by remember { mutableStateOf(repo.getWatchHistory()) }

    fun triggerDailyWallBackgroundRefreshIfNeeded() {
        if (wallRefreshTriggeredToday) return
        val cached = repo.getCachedHomeWall()
        val today = repo.todayDateString()
        if (cached != null && cached.lastRefreshDate == today) {
            wallRefreshTriggeredToday = true
            return
        }
        val targetSite = activeSite ?: return
        val targetCatId = selectedCategoryId
        wallRefreshTriggeredToday = true
        scope.launch {
            if (targetSite.isAnySupported) {
                val res = runCatching {
                    if (targetCatId.isNotBlank() && cached?.isDoubanFallback != true) {
                        val pageItems = repo.fetchCategoryPage(targetSite, targetCatId, 1)
                        categories to pageItems
                    } else {
                        repo.fetchHomeAndCategories(targetSite, fastTimeout = false)
                    }
                }.getOrNull()
                if (res != null && res.second.isNotEmpty()) {
                    val (cats, items) = res
                    val finalCats = if (cats.isNotEmpty()) cats else categories
                    repo.saveCachedHomeWall(targetSite, targetCatId, finalCats, items, isDoubanFallback = false, refreshDate = today)
                    if (activeSite?.key == targetSite.key) {
                        categories = finalCats
                        vodItems = items
                        vodMessage = null
                    }
                }
            } else {
                val doubanType = targetCatId.ifBlank { "tv" }
                val hot = runCatching { repo.fetchDoubanHot(doubanType) }.getOrDefault(emptyList())
                if (hot.isNotEmpty()) {
                    val finalCats = listOf(VodCategory("tv", "热门剧集"), VodCategory("movie", "热门电影"))
                    repo.saveCachedHomeWall(targetSite, doubanType, finalCats, hot, isDoubanFallback = true, refreshDate = today)
                    if (activeSite?.key == targetSite.key) {
                        categories = finalCats
                        vodItems = hot
                        vodMessage = null
                    }
                }
            }
        }
    }

    fun selectAndLoadSite(site: TvBoxSite?) {
        activeSite = site
        if (site == null) return
        repo.saveActiveSiteKey(site.key)
        val rememberedCatId = repo.getSavedSiteCategoryId(site.key)
        selectedCategoryId = rememberedCatId
        currentPage = 1
        scope.launch {
            isLoadingVod = true
            vodMessage = null
            if (site.isAnySupported) {
                val res = runCatching { repo.fetchHomeAndCategories(site) }
                if (res.isSuccess) {
                    val (cats, homeItems) = res.getOrThrow()
                    categories = cats
                    val validRemembered = rememberedCatId.isNotBlank() && cats.any { it.typeId == rememberedCatId }
                    val finalCatId = if (validRemembered) rememberedCatId else ""
                    selectedCategoryId = finalCatId
                    val finalItems = if (validRemembered) {
                        runCatching { repo.fetchCategoryPage(site, finalCatId, 1) }.getOrDefault(emptyList()).ifEmpty { homeItems }
                    } else {
                        homeItems
                    }
                    vodItems = finalItems
                    if (finalItems.isEmpty()) {
                        vodMessage = "该站点暂无返回影片，可尝试搜索或切换站点"
                    } else {
                        repo.saveCachedHomeWall(site, finalCatId, cats, finalItems, isDoubanFallback = false)
                    }
                } else {
                    val doubanCat = if (rememberedCatId == "movie" || rememberedCatId == "tv") rememberedCatId else "tv"
                    val hot = runCatching { repo.fetchDoubanHot(doubanCat) }.getOrDefault(emptyList())
                    if (hot.isNotEmpty()) {
                        val fallbackCats = listOf(VodCategory("tv", "热门剧集"), VodCategory("movie", "热门电影"))
                        categories = fallbackCats
                        selectedCategoryId = doubanCat
                        vodItems = hot
                        vodMessage = null
                        repo.saveCachedHomeWall(site, doubanCat, fallbackCats, hot, isDoubanFallback = true)
                    } else {
                        categories = emptyList()
                        vodItems = emptyList()
                        vodMessage = res.exceptionOrNull()?.message ?: "加载站点失败"
                    }
                }
            } else {
                // 插件扩展源（如饭太硬内的 csp_*）：展示豆瓣热门片单，点击即可跨站搜索播放
                val fallbackCats = listOf(VodCategory("tv", "热门剧集"), VodCategory("movie", "热门电影"))
                val doubanCat = if (rememberedCatId == "movie" || rememberedCatId == "tv") rememberedCatId else "tv"
                categories = fallbackCats
                selectedCategoryId = doubanCat
                val hot = repo.fetchDoubanHot(doubanCat)
                vodItems = hot
                vodMessage = null
                if (hot.isNotEmpty()) {
                    repo.saveCachedHomeWall(site, doubanCat, fallbackCats, hot, isDoubanFallback = true)
                }
            }
            isLoadingVod = false
        }
    }

    fun applyLoadedConfig(cfg: TvBoxParsedConfig, preferFirstSite: Boolean = false) {
        parsedConfig = cfg
        cfg.sites.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
        val savedKey = if (preferFirstSite) "" else repo.getSavedActiveSiteKey()
        val doubanDefault = cfg.sites.firstOrNull { it.name.contains("豆瓣 | 搜索·插件") }
            ?: cfg.sites.firstOrNull { it.name.contains("豆瓣") }
        val savedSite = if (savedKey.isNotEmpty()) cfg.sites.firstOrNull { it.key == savedKey } else doubanDefault
        val preferred = savedSite ?: cfg.sites.firstOrNull()
        val orderedHttpSites = cfg.sites.filter { it.isHttpDirectSupported }
        if (orderedHttpSites.isEmpty() && savedSite == null) {
            selectAndLoadSite(preferred)
            return
        }
        val cachedWall = repo.getCachedHomeWall()
        if (!preferFirstSite && savedSite != null && cachedWall != null &&
            cachedWall.siteKey == savedSite.key && cachedWall.items.isNotEmpty()
        ) {
            activeProbeJob?.cancel()
            activeSite = savedSite
            repo.saveActiveSiteKey(savedSite.key)
            categories = cachedWall.categories
            selectedCategoryId = cachedWall.selectedCategoryId
            vodItems = cachedWall.items
            vodMessage = null
            isLoadingVod = false
            return
        }
        if (!preferFirstSite && savedSite != null && activeSite?.key == savedSite.key && vodItems.isNotEmpty()) {
            isLoadingVod = false
            return
        }
        activeSite = savedSite ?: orderedHttpSites.firstOrNull() ?: preferred
        selectedCategoryId = ""
        currentPage = 1
        activeProbeJob?.cancel()
        activeProbeJob = scope.launch {
            isLoadingVod = true
            vodMessage = null
            var matched = false

            // 1. 优先尝试上次选中的站点；若加载成功则保留为默认，否则再从第一个站点开始探测
            if (savedSite != null) {
                val rememberedCatId = repo.getSavedSiteCategoryId(savedSite.key)
                if (savedSite.isAnySupported) {
                    val savedRes = runCatching { repo.fetchHomeAndCategories(savedSite, fastTimeout = false) }.getOrNull()
                    if (savedRes != null && savedRes.second.isNotEmpty()) {
                        activeSite = savedSite
                        repo.saveActiveSiteKey(savedSite.key)
                        categories = savedRes.first
                        val validRemembered = rememberedCatId.isNotBlank() && savedRes.first.any { it.typeId == rememberedCatId }
                        val finalCatId = if (validRemembered) rememberedCatId else ""
                        selectedCategoryId = finalCatId
                        val finalItems = if (validRemembered) {
                            runCatching { repo.fetchCategoryPage(savedSite, finalCatId, 1) }.getOrDefault(emptyList()).ifEmpty { savedRes.second }
                        } else {
                            savedRes.second
                        }
                        vodItems = finalItems
                        vodMessage = null
                        repo.saveCachedHomeWall(savedSite, finalCatId, savedRes.first, finalItems, isDoubanFallback = false)
                        matched = true
                    }
                } else {
                    val doubanCat = if (rememberedCatId == "movie" || rememberedCatId == "tv") rememberedCatId else "tv"
                    val hot = runCatching { repo.fetchDoubanHot(doubanCat) }.getOrDefault(emptyList())
                    if (hot.isNotEmpty()) {
                        val fallbackCats = listOf(VodCategory("tv", "热门剧集"), VodCategory("movie", "热门电影"))
                        activeSite = savedSite
                        repo.saveActiveSiteKey(savedSite.key)
                        categories = fallbackCats
                        selectedCategoryId = doubanCat
                        vodItems = hot
                        vodMessage = null
                        repo.saveCachedHomeWall(savedSite, doubanCat, fallbackCats, hot, isDoubanFallback = true)
                        matched = true
                    }
                }
            }

            // 2. 若未命中（首次进入或上次选中的站点加载失败），从第一个可直连站点开始按顺序探测
            if (!matched) {
                val fallbackCandidates = orderedHttpSites.filter { it.key != savedSite?.key }
                for (batch in fallbackCandidates.chunked(6)) {
                    val results = coroutineScope {
                        batch.map { candidate ->
                            async {
                                candidate to runCatching { repo.fetchHomeAndCategories(candidate, fastTimeout = true) }.getOrNull()
                            }
                        }.awaitAll()
                    }
                    val hit = results.firstOrNull { (_, pair) -> pair != null && pair.second.isNotEmpty() }
                    if (hit != null) {
                        val (winner, pair) = hit
                        val (cats, items) = pair!!
                        activeSite = winner
                        repo.saveActiveSiteKey(winner.key)
                        categories = cats
                        vodItems = items
                        vodMessage = null
                        repo.saveCachedHomeWall(winner, "", cats, items, isDoubanFallback = false)
                        matched = true
                        break
                    }
                }
            }

            if (!matched && repo.getEnableJarSpider()) {
                val pluginCandidates = cfg.sites.filter { !it.isHttpDirectSupported && it.isAnySupported }.take(3)
                for (candidate in pluginCandidates) {
                    val pair = runCatching { repo.fetchHomeAndCategories(candidate, fastTimeout = true) }.getOrNull()
                    if (pair != null && (pair.first.isNotEmpty() || pair.second.isNotEmpty())) {
                        activeSite = candidate
                        repo.saveActiveSiteKey(candidate.key)
                        categories = pair.first
                        vodItems = pair.second
                        vodMessage = null
                        matched = true
                        break
                    }
                }
            }
            if (!matched) {
                val fallback = preferred ?: cfg.sites.firstOrNull()
                if (fallback != null && !fallback.isHttpDirectSupported) {
                    activeSite = fallback
                    repo.saveActiveSiteKey(fallback.key)
                    categories = listOf(VodCategory("tv", "热门剧集"), VodCategory("movie", "热门电影"))
                    selectedCategoryId = "tv"
                    vodItems = repo.fetchDoubanHot("tv")
                    vodMessage = null
                } else {
                    categories = emptyList()
                    vodItems = emptyList()
                    vodMessage = "该站点暂无返回影片，可尝试搜索或切换站点"
                }
            }
            isLoadingVod = false
        }
    }

    fun loadSubscription(sub: TvBoxSubscription, subRepo: TvBoxRepoEntry? = null, preferFirstSite: Boolean = false) {
        scope.launch {
            isLoadingConfig = true
            configError = null
            if (subRepo != null) {
                repo.saveActiveRepoUrl(subRepo.url)
            } else {
                activeRepoEntry = null
                val cachedSubCfg = repo.getCachedConfig(sub.id)
                if (cachedSubCfg != null && cachedSubCfg.sites.isNotEmpty()) {
                    applyLoadedConfig(cachedSubCfg, preferFirstSite = preferFirstSite)
                } else {
                    parsedConfig = null
                    vodItems = emptyList()
                    categories = emptyList()
                }
            }
            val res = runCatching { repo.loadConfig(sub, overrideUrl = subRepo?.url) }
            if (res.isSuccess) {
                val cfg = res.getOrThrow()
                if (subRepo == null && cfg.repos.isNotEmpty() && cfg.sites.isEmpty()) {
                    // 多仓模式：先保留全部集成源到左上角下拉菜单；若未强制重置，优先尝试上次选中的子仓，失败再从第一个开始试
                    parsedConfig = cfg
                    val savedRepoUrl = if (preferFirstSite) "" else repo.getSavedActiveRepoUrl()
                    val savedEntry = if (savedRepoUrl.isNotEmpty()) cfg.repos.firstOrNull { it.url == savedRepoUrl } else null
                    val candidateRepos = buildList {
                        if (savedEntry != null) add(savedEntry)
                        cfg.repos.filter { it.url != savedEntry?.url }.take(5).forEach { add(it) }
                    }
                    var loadedInner: TvBoxParsedConfig? = null
                    var chosenEntry: TvBoxRepoEntry? = null
                    for (candidate in candidateRepos) {
                        val inner = runCatching { repo.loadConfig(sub, overrideUrl = candidate.url) }.getOrNull()
                        if (inner != null) {
                            if (inner.sites.isNotEmpty()) {
                                loadedInner = inner
                                chosenEntry = candidate
                                break
                            } else if (inner.repos.isNotEmpty()) {
                                val nestedFirst = inner.repos.first()
                                val deep = runCatching { repo.loadConfig(sub, overrideUrl = nestedFirst.url) }.getOrNull()
                                if (deep != null && deep.sites.isNotEmpty()) {
                                    loadedInner = deep.copy(repos = inner.repos)
                                    chosenEntry = nestedFirst
                                    break
                                }
                            }
                        }
                    }
                    if (loadedInner != null && chosenEntry != null) {
                        activeRepoEntry = chosenEntry
                        repo.saveActiveRepoUrl(chosenEntry.url)
                        val finalRepos = if (loadedInner.repos.isEmpty()) cfg.repos else loadedInner.repos
                        val useSavedSite = !preferFirstSite && savedEntry != null && chosenEntry.url == savedEntry.url
                        applyLoadedConfig(loadedInner.copy(repos = finalRepos), preferFirstSite = !useSavedSite)
                    } else {
                        activeRepoEntry = cfg.repos.first()
                        configError = "多仓已加载（共 ${cfg.repos.size} 个源），请点击左上角切换其他集成源"
                    }
                } else {
                    activeRepoEntry = subRepo
                    val preservedRepos = if (subRepo != null && cfg.repos.isEmpty()) parsedConfig?.repos.orEmpty() else cfg.repos
                    applyLoadedConfig(cfg.copy(repos = preservedRepos), preferFirstSite = preferFirstSite)
                }
            } else {
                val errMsg = res.exceptionOrNull()?.message ?: "配置加载失败"
                if (parsedConfig == null) {
                    val fallbackCfg = TvBoxParsedConfig(sites = TvBoxRepository.BUILTIN_DIRECT_CMS_SITES)
                    applyLoadedConfig(fallbackCfg, preferFirstSite = true)
                    configError = "$errMsg（已自动切换内置直连片源）"
                } else {
                    configError = errMsg
                }
            }
            isLoadingConfig = false
        }
    }

    LaunchedEffect(Unit) {
        val activeSub = subscriptions.firstOrNull { it.id == activeSubId } ?: subscriptions.first()
        val cached = parsedConfig
        if (cached != null) {
            if (cached.sites.isNotEmpty()) {
                applyLoadedConfig(cached)
            } else if (cached.repos.isNotEmpty()) {
                parsedConfig = cached
            }
        }
        val bgSync = scope.launch {
            val merged = repo.syncMergedSitePoolInBackground(parsedConfig?.sites.orEmpty(), forceRefreshSubs = true)
            merged.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
        }
        loadSubscription(activeSub)
        bgSync.join()
    }

    fun isDirectMediaUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.ROOT)
        if (lower.startsWith("content://") || lower.startsWith("file://") || lower.startsWith("/")) {
            return true
        }
        val cleanPath = lower.substringBefore('?').substringBefore('#')
        val exts = listOf(".m3u8", ".mp4", ".mkv", ".ts", ".mov", ".m4v", ".avi", ".flv", ".webm", ".wmv", ".3gp", ".mpg", ".mpeg", ".rmvb", ".rm", ".vob")
        return exts.any { cleanPath.endsWith(it) || lower.contains("$it?") }
    }


    fun playEpisode(detail: VodDetail, lineIdx: Int, epIdx: Int, seekMs: Long = 0L, isAutoFailover: Boolean = false) {
        triggerDailyWallBackgroundRefreshIfNeeded()
        val lines = detail.playLines
        if (lines.isEmpty()) return
        var safeLine = lineIdx.coerceIn(0, lines.lastIndex)
        if (!isAutoFailover && lineIdx == 0 && lines.size > 1 && lines[0].flag != "本地文件") {
            val firstEps = lines[0].episodes
            val firstUrl = firstEps.getOrNull(epIdx.coerceIn(0, (firstEps.size - 1).coerceAtLeast(0)))?.url.orEmpty()
            if (!isDirectMediaUrl(firstUrl)) {
                val directIdx = lines.indices.firstOrNull { li ->
                    val epsLi = lines[li].episodes
                    epsLi.isNotEmpty() && isDirectMediaUrl(epsLi[epIdx.coerceIn(0, epsLi.lastIndex)].url)
                }
                if (directIdx != null) safeLine = directIdx
            }
        }
        val eps = lines[safeLine].episodes
        if (eps.isEmpty()) return
        val safeEp = epIdx.coerceIn(0, eps.lastIndex)
        val ep = eps[safeEp]

        if (!isAutoFailover) {
            triedLineIndices.clear()
            userPaused = false
        } else if (!userPaused) {
            sharedExoPlayer.playWhenReady = true
            sharedExoPlayer.play()
        }
        triedLineIndices.add(safeLine)
        triedSiteKeys.add(detail.item.siteKey)

        val effectiveSeekMs = if (!isAutoFailover && seekMs <= 0L) {
            repo.findSavedEpisodePosition(detail.item.vodName, ep.name, safeEp)
        } else {
            seekMs
        }
        currentLineIndex = safeLine
        currentEpisodeIndex = safeEp
        initialSeekMs = effectiveSeekMs

        val token = ++activePlaybackToken
        failoverJob?.cancel()

        val rawUrl = ep.url.trim()
        val curPlaySite = parsedConfig?.sites?.firstOrNull { it.key == detail.item.siteKey }
            ?: knownSitesByKey[detail.item.siteKey]
            ?: activeSite
        if (detail.item.siteKey == "__local__" || isDirectMediaUrl(rawUrl)) {
            sniffingWebUrl = null
            resolvedStreamUrl = if (rawUrl.startsWith("/")) android.net.Uri.fromFile(java.io.File(rawUrl)).toString() else rawUrl
        } else if (curPlaySite != null && curPlaySite.isSpiderPlugin && !curPlaySite.isHttpDirectSupported) {
            sharedExoPlayer.stop()
            sharedExoPlayer.clearMediaItems()
            resolvedStreamUrl = ""
            sniffingWebUrl = null
            val lineFlag = lines[safeLine].flag
            scope.launch {
                val spUrl = repo.resolveSpiderPlayUrl(curPlaySite, lineFlag, rawUrl)
                if (activePlaybackToken == token) {
                    if (!spUrl.isNullOrBlank()) {
                        resolvedStreamUrl = spUrl
                    } else {
                        val parsePrefix = parsedConfig?.parses?.firstOrNull { it.type == 0 || it.type == 1 }?.url
                            ?: curPlaySite.playUrl.takeIf { it.isNotBlank() }
                        sniffingWebUrl = if (!parsePrefix.isNullOrBlank() && !rawUrl.startsWith(parsePrefix)) "$parsePrefix$rawUrl" else rawUrl
                    }
                }
            }
        } else {
            val parsePrefix = parsedConfig?.parses?.firstOrNull { it.type == 0 || it.type == 1 }?.url
                ?: activeSite?.playUrl?.takeIf { it.isNotBlank() }
            val snifferTarget = if (!parsePrefix.isNullOrBlank() && !rawUrl.startsWith(parsePrefix)) {
                "$parsePrefix$rawUrl"
            } else {
                rawUrl
            }
            sharedExoPlayer.stop()
            sharedExoPlayer.clearMediaItems()
            resolvedStreamUrl = ""
            sniffingWebUrl = snifferTarget
        }

        if (detail.item.siteKey == "__local__") {
            failoverJob = null
        } else failoverJob = scope.launch {
            // 未加载出影片时长时 15s 触发换源；若已解析出影片时长或已有缓冲进度，额外宽限至最多 35s 等待起播
            for (step in 0 until 30) {
                kotlinx.coroutines.delay(500L)
                if (activePlaybackToken != token || selectedDetail == null || userPaused) return@launch
                if (sharedExoPlayer.isPlaying || (sharedExoPlayer.playbackState == Player.STATE_READY && sharedExoPlayer.currentPosition > 300L)) {
                    return@launch
                }
            }
            if (activePlaybackToken != token || selectedDetail == null || userPaused) return@launch
            val hasDurationOrBuffer = sharedExoPlayer.duration > 0L || sharedExoPlayer.bufferedPosition > 500L
            if (hasDurationOrBuffer) {
                for (extra in 0 until 40) {
                    kotlinx.coroutines.delay(500L)
                    if (activePlaybackToken != token || selectedDetail == null || userPaused) return@launch
                    if (sharedExoPlayer.isPlaying || (sharedExoPlayer.playbackState == Player.STATE_READY && sharedExoPlayer.currentPosition > 300L)) {
                        return@launch
                    }
                }
            }
            if (activePlaybackToken != token || selectedDetail == null) return@launch

            // 1. 先自动切换当前站点下一线路（优先直连线路）
            val untriedLines = lines.indices.filter { it !in triedLineIndices }
            val nextLine = untriedLines.firstOrNull { li ->
                val epsLi = lines[li].episodes
                epsLi.isNotEmpty() && isDirectMediaUrl(epsLi[safeEp.coerceIn(0, epsLi.lastIndex)].url)
            } ?: untriedLines.firstOrNull()
            if (nextLine != null) {
                Toast.makeText(context, "当前线路加载超时，自动切换线路 ${nextLine + 1}", Toast.LENGTH_SHORT).show()
                playEpisode(detail, nextLine, safeEp, seekMs, isAutoFailover = true)
                return@launch
            }

            // 2. 线路均不可用 -> 自动切换当前搜索/站内同片名其他站点
            val title = detail.item.vodName.trim()
            var siteCandidates = searchResultItems.filter {
                it.vodName.trim().equals(title, ignoreCase = true) && it.siteKey !in triedSiteKeys
            }
            if (siteCandidates.isEmpty()) {
                val httpSites = repo.collectHttpDirectSites(parsedConfig?.sites.orEmpty())
                val found = repo.searchSitesConcurrently(sites = httpSites.take(24), keyword = title, threads = tvSearchThreads)
                siteCandidates = found.filter {
                    it.vodName.trim().equals(title, ignoreCase = true) && it.siteKey !in triedSiteKeys
                }
            }
            for (cand in siteCandidates.take(4)) {
                triedSiteKeys.add(cand.siteKey)
                val candSite = parsedConfig?.sites?.firstOrNull { it.key == cand.siteKey }
                    ?: knownSitesByKey[cand.siteKey]
                    ?: TvBoxRepository.BUILTIN_DIRECT_CMS_SITES.firstOrNull { it.key == cand.siteKey }
                    ?: continue
                val nextDetail = runCatching { repo.fetchVodDetail(candSite, cand.vodId) }.getOrNull()
                if (nextDetail != null && nextDetail.playLines.isNotEmpty()) {
                    if (activePlaybackToken != token || selectedDetail == null) return@launch
                    triedLineIndices.clear()
                    selectedDetail = nextDetail
                    Toast.makeText(context, "当前站点较慢，已切换「${cand.siteName.ifBlank { cand.siteKey }}」", Toast.LENGTH_SHORT).show()
                    playEpisode(nextDetail, 0, safeEp, seekMs, isAutoFailover = true)
                    return@launch
                }
            }

            // 3. 站内站点均不可用 -> 自动切换其他订阅源（含多仓子仓）
            for (sub in subscriptions) {
                if (sub.id in triedSubIds) continue
                triedSubIds.add(sub.id)
                val cfg = runCatching { repo.loadConfig(sub) }.getOrNull() ?: continue
                val candidateConfigs = buildList {
                    if (cfg.sites.isNotEmpty()) add(sub.name to cfg)
                    for (r in cfg.repos.take(4)) {
                        val inner = runCatching { repo.loadConfig(sub, overrideUrl = r.url) }.getOrNull()
                        if (inner != null && inner.sites.isNotEmpty()) {
                            add("${sub.name}·${r.name}" to inner)
                        }
                    }
                }
                for ((label, subCfg) in candidateConfigs) {
                    val subSites = subCfg.sites.filter { it.isHttpDirectSupported && it.searchable && it.key !in triedSiteKeys }
                    if (subSites.isEmpty()) continue
                    val found = repo.searchSitesConcurrently(sites = subSites.take(20), keyword = title, threads = tvSearchThreads)
                        .filter { it.vodName.trim().equals(title, ignoreCase = true) }
                    for (cand in found.take(3)) {
                        triedSiteKeys.add(cand.siteKey)
                        val candSite = subSites.firstOrNull { it.key == cand.siteKey } ?: continue
                        knownSitesByKey[candSite.key] = candSite
                        val nextDetail = runCatching { repo.fetchVodDetail(candSite, cand.vodId) }.getOrNull()
                        if (nextDetail != null && nextDetail.playLines.isNotEmpty()) {
                            if (activePlaybackToken != token || selectedDetail == null) return@launch
                            triedLineIndices.clear()
                            selectedDetail = nextDetail
                            Toast.makeText(context, "已自动切换片源「$label」", Toast.LENGTH_SHORT).show()
                            playEpisode(nextDetail, 0, safeEp, seekMs, isAutoFailover = true)
                            return@launch
                        }
                    }
                }
            }
        }

        // 记录历史
        repo.saveWatchHistory(
            TvBoxWatchHistory(
                siteKey = detail.item.siteKey,
                siteName = detail.item.siteName,
                vodId = detail.item.vodId,
                vodName = detail.item.vodName,
                vodPic = detail.item.vodPic,
                episodeName = ep.name,
                lineIndex = safeLine,
                episodeIndex = safeEp,
                positionMs = seekMs,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        watchHistory = repo.getWatchHistory()

        // 本地已下载视频优先加载本地缓存弹幕
        if (detail.item.siteKey == "__local__") {
            val cleanVod = detail.item.vodName.replace(Regex("[\\/:*?\"<>|]"), "_").trim()
            val cleanEp = ep.name.replace(Regex("[\\/:*?\"<>|]"), "_").trim()
            val ext = ep.url.substringAfterLast('.', "mp4").substringBefore('?').lowercase().ifBlank { "mp4" }
            val primaryKey = "${cleanVod}_${cleanEp}.$ext"
            val dmKeyCandidates = listOf(primaryKey, "${cleanVod}_${cleanEp}.mp4", "${cleanVod}_${cleanEp}.ts", ep.name)
            val localDm = dmKeyCandidates.firstNotNullOfOrNull { k ->
                danmakuMgr.loadLocalDanmaku(k).takeIf { it.isNotEmpty() }
            }.orEmpty()
            danmakuComments = localDm
            danmakuLabel = if (localDm.isNotEmpty()) "本地弹幕 (${localDm.size}条)" else ""
            isLoadingDanmaku = false
            if (localDm.isEmpty()) {
                scope.launch {
                    isLoadingDanmaku = true
                    val res = runCatching {
                        danmakuMgr.autoFetchDanmaku(detail.item.vodName, ep.name, safeEp)
                    }.getOrNull()
                    if (res != null && res.second.isNotEmpty()) {
                        danmakuMgr.saveLocalDanmaku(primaryKey, res.second)
                        danmakuComments = res.second
                        danmakuLabel = res.first.ifBlank { "本地弹幕 (${res.second.size}条)" }
                    }
                    isLoadingDanmaku = false
                }
            }
            return
        }

        // 自动匹配并加载 LogVar 弹幕
        scope.launch {
            isLoadingDanmaku = true
            danmakuComments = emptyList()
            danmakuLabel = ""
            val res = runCatching {
                danmakuMgr.autoFetchDanmaku(detail.item.vodName, ep.name, safeEp)
            }.getOrNull()
            if (res != null) {
                danmakuLabel = res.first
                danmakuComments = res.second
            }
            isLoadingDanmaku = false
        }
    }

    fun normalizeEpKey(name: String): String {
        val clean = name.trim().lowercase(Locale.ROOT)
        val num = Regex("\\d+").find(clean)?.value?.toIntOrNull()
        return if (num != null) "ep_$num" else clean
    }

    fun openDownloadedFolder(folderTitle: String, folderItems: List<DownloadTaskItem>, clickedIdx: Int) {
        val valid = folderItems.filter { !it.savedUri.isNullOrBlank() }
        val safeIdx = clickedIdx.coerceIn(0, (valid.size - 1).coerceAtLeast(0))
        val clicked = valid.getOrNull(safeIdx) ?: return
        val localEps = valid.map { d ->
            val epLabel = d.episodeTitle.ifBlank {
                d.fileName.substringBeforeLast('.').substringAfter('_', d.fileName.substringBeforeLast('.'))
            }
            VodEpisode(name = epLabel, url = d.savedUri!!)
        }
        val fakeVod = VodItem(
            vodId = valid.firstNotNullOfOrNull { it.vodId.takeIf { id -> id.isNotBlank() } } ?: "local_${folderTitle.hashCode()}",
            vodName = folderTitle,
            vodPic = "",
            vodRemarks = "本地已下载 (${localEps.size}集)",
            siteKey = "__local__",
            siteName = "本地下载"
        )
        val initialDetail = VodDetail(
            item = fakeVod,
            playLines = listOf(VodPlayLine(flag = "本地文件", episodes = localEps))
        )
        selectedDetail = initialDetail
        triedLineIndices.clear()
        triedSiteKeys.clear()
        triedSubIds.clear()
        sharedExoPlayer.pause()
        sharedExoPlayer.clearMediaItems()
        val savedPos = repo.findSavedEpisodePosition(fakeVod.vodId, folderTitle, safeIdx)
        playEpisode(initialDetail, 0, safeIdx, savedPos)
        if (danmakuComments.isEmpty()) {
            val localDm = danmakuMgr.loadLocalDanmaku(clicked.fileName)
            if (localDm.isNotEmpty()) {
                danmakuComments = localDm
                danmakuLabel = "本地弹幕 (${localDm.size}条)"
            }
        }
    }

    LaunchedEffect(Unit) {
        val req = BrowserDownloadManager.pendingTvBoxPlayRequest
        if (req != null) {
            BrowserDownloadManager.pendingTvBoxPlayRequest = null
            openDownloadedFolder(req.folderTitle, req.items, req.clickedIndex)
        }
    }

    fun openVodItem(item: VodItem, resumeLine: Int = 0, resumeEp: Int = 0, resumePosMs: Long = 0L) {
        failoverJob?.cancel()
        activePlaybackToken++
        sharedExoPlayer.stop()
        sharedExoPlayer.clearMediaItems()
        localExoPlayer.stop()
        localExoPlayer.clearMediaItems()
        resolvedStreamUrl = ""
        sniffingWebUrl = null
        triedLineIndices.clear()
        triedSiteKeys.clear()
        triedSiteKeys.add(item.siteKey)
        triedSubIds.clear()
        triedSubIds.add(activeSubId)
        scope.launch {
            isLoadingDetail = true
            if (item.siteKey == "__douban_hot__") {
                // 豆瓣热门片单：自动跨站聚合搜索可直连站点
                val httpSites = repo.collectHttpDirectSites(parsedConfig?.sites.orEmpty())
                httpSites.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
                if (httpSites.isEmpty()) {
                    isLoadingDetail = false
                    browserFallbackItem = item
                    return@launch
                }
                val aggregated = coroutineScope {
                    httpSites.take(20).map { s ->
                        async { runCatching { repo.searchSite(s, item.vodName) }.getOrDefault(emptyList()) }
                    }.awaitAll().flatten()
                }
                val match = aggregated.firstOrNull {
                    it.vodName.equals(item.vodName, ignoreCase = true) ||
                        it.vodName.contains(item.vodName, ignoreCase = true) ||
                        (it.vodName.length >= 2 && item.vodName.contains(it.vodName, ignoreCase = true))
                }
                if (match == null) {
                    isLoadingDetail = false
                    browserFallbackItem = item
                    return@launch
                }
                val matchSite = (if (match.siteApi.isNotEmpty()) httpSites.firstOrNull { it.effectiveApi == match.siteApi } else null) ?: httpSites.firstOrNull { it.key == match.siteKey } ?: httpSites.first()
                val detailRes = runCatching { repo.fetchVodDetail(matchSite, match.vodId) }
                isLoadingDetail = false
                if (detailRes.isSuccess) {
                    val d = detailRes.getOrThrow()
                    selectedDetail = d
                    playEpisode(d, 0, 0, 0L)
                } else {
                    Toast.makeText(context, detailRes.exceptionOrNull()?.message ?: "获取详情失败", Toast.LENGTH_SHORT).show()
                }
            } else {
                var site = (if (item.siteApi.isNotEmpty()) {
                    parsedConfig?.sites?.firstOrNull { it.effectiveApi == item.siteApi }
                        ?: knownSitesByApi[item.siteApi]
                        ?: TvBoxRepository.BUILTIN_DIRECT_CMS_SITES.firstOrNull { it.effectiveApi == item.siteApi }
                } else null)
                    ?: parsedConfig?.sites?.firstOrNull { it.key == item.siteKey }
                    ?: knownSitesByKey[item.siteKey]
                    ?: TvBoxRepository.BUILTIN_DIRECT_CMS_SITES.firstOrNull { it.key == item.siteKey }
                if (site == null) {
                    val collected = repo.collectHttpDirectSites(parsedConfig?.sites.orEmpty())
                    collected.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
                    site = collected.firstOrNull { it.key == item.siteKey }
                }
                if (site == null) {
                    site = activeSite
                }
                if (site == null) {
                    isLoadingDetail = false
                    return@launch
                }
                var detail = runCatching { repo.fetchVodDetail(site, item.vodId) }.getOrNull()?.takeIf { it.playLines.isNotEmpty() }
                var lastErr: Throwable? = null
                if (detail == null) {
                    val alts = searchResultItems.filter {
                        it.vodName.equals(item.vodName, ignoreCase = true) && it.siteKey != item.siteKey
                    }.take(4)
                    for (alt in alts) {
                        val altSite = parsedConfig?.sites?.firstOrNull { it.key == alt.siteKey }
                            ?: knownSitesByKey[alt.siteKey]
                            ?: TvBoxRepository.BUILTIN_DIRECT_CMS_SITES.firstOrNull { it.key == alt.siteKey }
                            ?: continue
                        val altRes = runCatching { repo.fetchVodDetail(altSite, alt.vodId) }
                        val altDetail = altRes.getOrNull()
                        if (altDetail != null && altDetail.playLines.isNotEmpty()) {
                            detail = altDetail
                            break
                        } else {
                            lastErr = altRes.exceptionOrNull()
                        }
                    }
                }
                isLoadingDetail = false
                val isCloudConfigItem = site.name.contains("云盘") ||
                    site.name.contains("配置") ||
                    site.api.contains("Config", ignoreCase = true) ||
                    item.vodName.contains("网盘") ||
                    item.vodName.contains("登入") ||
                    item.vodName.contains("Cookie", ignoreCase = true) ||
                    item.vodName.contains("token", ignoreCase = true) ||
                    item.vodName.contains("清除")
                if (detail != null) {
                    selectedDetail = detail
                    playEpisode(detail, resumeLine, resumeEp, resumePosMs)
                } else if (isCloudConfigItem) {
                    val vName = item.vodName
                    val clearedDrive = when {
                        vName.contains("清除") && (vName.contains("阿里") || vName.contains("阿狸")) ->
                            com.jaben.tools.data.CloudDriveType.ALI
                        vName.contains("清除") && vName.contains("夸") ->
                            com.jaben.tools.data.CloudDriveType.QUARK
                        vName.contains("清除") && (vName.contains("优") || vName.contains("UC", ignoreCase = true)) ->
                            com.jaben.tools.data.CloudDriveType.UC
                        vName.contains("清除") && (vName.contains("百") || vName.contains("嘟")) ->
                            com.jaben.tools.data.CloudDriveType.BAIDU
                        else -> null
                    }
                    if (clearedDrive != null) {
                        com.jaben.tools.data.TvBoxCloudDriveAuthManager.clearCredential(context, clearedDrive)
                        Toast.makeText(context, "已清除${clearedDrive.displayName}登录凭证", Toast.LENGTH_SHORT).show()
                    } else {
                        showHomeCloudDriveDialog = true
                    }
                } else {
                    Toast.makeText(context, lastErr?.message ?: "该站点暂不可用，请切换其他片源", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var activeSearchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun performSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        activeSearchJob?.cancel()
        triggerDailyWallBackgroundRefreshIfNeeded()
        showTvSearchHistory = false
        tvHistoryExpanded = false
        focusManager.clearFocus()
        tvSearchHistory = repo.addSearchHistory(q)
        activeSearchKeyword = q
        selectedDetail = null
        homeTab = 0
        isShowingSearchResults = true
        searchResultItems = emptyList()
        activeSearchJob = scope.launch {
            isSearching = true
            repo.clearSearchLogs()
            repo.appendSearchLog("UI发起搜索: \"$q\", activeSub=${activeSubId}, parsedSites=${parsedConfig?.sites?.size ?: 0}")
            val httpSites = repo.collectHttpDirectSites(parsedConfig?.sites.orEmpty())
            httpSites.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
            val cur = activeSite
            val orderedSites = if (cur != null && cur.isAnySupported) {
                listOf(cur) + httpSites.filterNot { it.key == cur.key }
            } else {
                httpSites
            }
            val results = repo.searchSitesConcurrently(
                sites = orderedSites,
                keyword = q,
                threads = tvSearchThreads.coerceIn(16, 32),
                onPartialResults = { partial ->
                    withContext(Dispatchers.Main) {
                        if (activeSearchKeyword == q && partial.isNotEmpty()) {
                            searchResultItems = partial
                            isSearching = false
                        }
                    }
                }
            )
            val finalResults = if (results.isEmpty()) {
                repo.appendSearchLog("CMS结果为空，回退至豆瓣搜索")
                val db = repo.searchDoubanSuggest(q)
                repo.appendSearchLog("豆瓣搜索返回 ${db.size} 条")
                db
            } else results
            if (activeSearchKeyword == q) {
                searchResultItems = finalResults
            }
            isSearching = false
            if (results.isNotEmpty() && activeSearchKeyword == q) {
                isProbingMetrics = true
                try {
                    repo.probeSearchResultsMetrics(
                        items = finalResults,
                        sites = orderedSites,
                        keyword = q,
                        onUpdated = { enriched ->
                            withContext(Dispatchers.Main) {
                                if (activeSearchKeyword == q) {
                                    searchResultItems = enriched
                                }
                            }
                        }
                    )
                } finally {
                    if (activeSearchKeyword == q) {
                        isProbingMetrics = false
                    }
                }
            } else {
                isProbingMetrics = false
            }
        }
    }

    // 处理全屏方向与系统栏
    val activity = remember(context) { context.findActivity() }
    DisposableEffect(isFullscreen) {
        val window = activity?.window
        if (activity != null && window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                    }
                }
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (activity != null && window != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    fun sortSourceCandidatesBySpeed(items: List<VodItem>): List<VodItem> {
        return items.sortedWith(
            compareByDescending<VodItem> { if (it.speedKbps > 0.0) it.speedKbps else -1.0 }
                .thenBy { if (it.latencyMs > 0) it.latencyMs else Int.MAX_VALUE }
        )
    }

    suspend fun probeDownloadableMediaUrl(url: String): Boolean = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext false
        val isM3u8Url = url.contains(".m3u8", ignoreCase = true)
        runCatching {
            val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                if (!isM3u8Url) {
                    setRequestProperty("Range", "bytes=0-1023")
                }
            }
            val code = conn.responseCode
            val ctype = (conn.contentType ?: "").lowercase()
            if (code !in 200..299 && code != 206) {
                conn.disconnect()
                return@withContext false
            }
            if (ctype.contains("text/html")) {
                conn.disconnect()
                return@withContext false
            }
            val headBytes = ByteArray(4096)
            val n = conn.inputStream.use { it.read(headBytes) }
            conn.disconnect()
            if (n <= 0) return@withContext false
            val headText = String(headBytes, 0, n, Charsets.UTF_8).trim()
            if (headText.startsWith("<html", ignoreCase = true) || headText.startsWith("<!doctype", ignoreCase = true)) {
                return@withContext false
            }
            if (isM3u8Url || headText.startsWith("#EXTM3U")) {
                return@withContext headText.contains("#EXTINF") || headText.contains("#EXT-X-STREAM-INF")
            }
            true
        }.getOrDefault(false)
    }

    val sessionActiveDownloadIds = remember { mutableSetOf<String>() }
    val autoSwitchAttemptsById = remember { mutableMapOf<String, Int>() }
    val activeAutoSwitchIds = remember { mutableSetOf<String>() }
    val triedUrlsById = remember { mutableMapOf<String, MutableSet<String>>() }

    suspend fun autoSwitchDownloadSource(item: DownloadTaskItem, isManual: Boolean = false) {
        if (!activeAutoSwitchIds.add(item.id)) return
        try {
            if (isManual) {
                autoSwitchAttemptsById[item.id] = 0
            }
            val triedSet = triedUrlsById.getOrPut(item.id) { mutableSetOf() }
            if (item.url.isNotBlank()) triedSet.add(item.url)

            val vodTitle = item.vodTitle.ifBlank {
                val base = item.fileName.substringBeforeLast('.')
                if (base.contains('_')) base.substringBeforeLast('_') else base
            }.trim()
            val epTarget = item.episodeTitle.ifBlank {
                val base = item.fileName.substringBeforeLast('.')
                base.substringAfter('_', base)
            }.trim()
            val targetKey = normalizeEpKey(epTarget)
            val targetNum = Regex("\\d+").find(epTarget)?.value?.toIntOrNull()

            dm.setTaskStatusMessage(item.id, DownloadStatus.DOWNLOADING, "正在测速匹配可用下载源...")
            val httpSites = repo.collectHttpDirectSites(parsedConfig?.sites.orEmpty())
            httpSites.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
            if (httpSites.isEmpty()) {
                dm.setTaskStatusMessage(item.id, DownloadStatus.FAILED, "暂无有效下载源，请换个时间再试")
                return
            }
            val searched = repo.searchSitesConcurrently(sites = httpSites, keyword = vodTitle, threads = tvSearchThreads)
            val exact = searched.filter { it.vodName.trim().equals(vodTitle, ignoreCase = true) }
            val fuzzy = searched.filter { it !in exact && it.vodName.contains(vodTitle, ignoreCase = true) }
            val pool = exact + fuzzy
            if (pool.isEmpty()) {
                dm.setTaskStatusMessage(item.id, DownloadStatus.FAILED, "暂无有效下载源，请换个时间再试")
                return
            }
            val probed = repo.probeSearchResultsMetrics(items = pool, sites = httpSites, keyword = vodTitle, onUpdated = {})
            val ranked = sortSourceCandidatesBySpeed(probed).let { list ->
                val others = list.filter { !(it.siteKey == item.siteKey && it.vodId == item.vodId) }
                val same = list.filter { it.siteKey == item.siteKey && it.vodId == item.vodId }
                others + same
            }.filter { it.speedKbps > 0.0 || it.latencyMs > 0 }
                .ifEmpty { sortSourceCandidatesBySpeed(probed) }

            for ((idx, cand) in ranked.withIndex()) {
                dm.setTaskStatusMessage(
                    item.id,
                    DownloadStatus.DOWNLOADING,
                    "尝试换源 ${idx + 1}/${ranked.size}: ${cand.siteName.ifBlank { cand.siteKey }}"
                )
                val candSite = httpSites.firstOrNull { it.key == cand.siteKey }
                    ?: knownSitesByKey[cand.siteKey]
                    ?: continue
                val detail = runCatching { repo.fetchVodDetail(candSite, cand.vodId) }.getOrNull() ?: continue
                for (line in detail.playLines) {
                    val matchedEp = line.episodes.firstOrNull { normalizeEpKey(it.name) == targetKey }
                        ?: if (targetNum != null) {
                            line.episodes.firstOrNull { Regex("\\d+").find(it.name)?.value?.toIntOrNull() == targetNum }
                                ?: line.episodes.getOrNull((targetNum - 1).coerceAtLeast(0))
                        } else null
                    if (matchedEp == null || matchedEp.url.isBlank()) continue
                    val resolved = matchedEp.url
                    if (resolved.isBlank() || resolved in triedSet) continue
                    if (probeDownloadableMediaUrl(resolved)) {
                        triedSet.add(resolved)
                        dm.replaceSourceAndRestart(
                            id = item.id,
                            newUrl = resolved,
                            siteKey = cand.siteKey,
                            siteApi = cand.siteApi,
                            vodId = cand.vodId
                        )
                        return
                    }
                    triedSet.add(resolved)
                }
            }
            dm.setTaskStatusMessage(item.id, DownloadStatus.FAILED, "暂无有效下载源，请换个时间再试")
        } finally {
            activeAutoSwitchIds.remove(item.id)
        }
    }

    LaunchedEffect(allDownloadItems) {
        for (dlItem in allDownloadItems) {
            val isTvItem = dlItem.vodTitle.isNotBlank() ||
                (dlItem.customDirPath?.contains("TvBoxVideos") == true) ||
                (dlItem.customDirPath?.contains("/Videos/") == true)
            if (!isTvItem) continue
            if (dlItem.status == DownloadStatus.DOWNLOADING) {
                sessionActiveDownloadIds.add(dlItem.id)
            } else if (
                dlItem.status == DownloadStatus.FAILED &&
                dlItem.id in sessionActiveDownloadIds &&
                dlItem.id !in activeAutoSwitchIds &&
                (autoSwitchAttemptsById[dlItem.id] ?: 0) < 6 &&
                dlItem.errorMessage != "暂无有效下载源，请换个时间再试"
            ) {
                autoSwitchAttemptsById[dlItem.id] = (autoSwitchAttemptsById[dlItem.id] ?: 0) + 1
                scope.launch { autoSwitchDownloadSource(dlItem, isManual = false) }
            }
        }
    }

    suspend fun prepareCacheMoreData(folderName: String, folderItems: List<DownloadTaskItem>): TvBoxCacheMoreData? {
        val cleanTitle = folderName.trim()
        if (cleanTitle.isBlank()) return null
        val httpSites = repo.collectHttpDirectSites(parsedConfig?.sites.orEmpty())
        httpSites.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
        if (httpSites.isEmpty()) return null

        var chosenDetail: VodDetail? = null
        var chosenEps: List<VodEpisode> = emptyList()

        // 快速路径：优先直接使用已下载剧集保存的原站点 ID 秒开详情与剧集列表
        val meta = folderItems.firstOrNull { it.vodId.isNotBlank() && (it.siteKey.isNotBlank() || it.siteApi.isNotBlank()) }
        if (meta != null) {
            val directSite = httpSites.firstOrNull { it.effectiveApi == meta.siteApi && meta.siteApi.isNotBlank() }
                ?: httpSites.firstOrNull { it.key == meta.siteKey && meta.siteKey.isNotBlank() }
                ?: knownSitesByKey[meta.siteKey]
            if (directSite != null) {
                val d = runCatching { repo.fetchVodDetail(directSite, meta.vodId) }.getOrNull()
                val bestLine = d?.playLines?.maxByOrNull { it.episodes.size }
                if (d != null && bestLine != null && bestLine.episodes.isNotEmpty()) {
                    chosenDetail = d
                    chosenEps = bestLine.episodes
                }
            }
        }

        // 若无原站点或已失效，仅并发搜索前 12 个直连站并取首个命中剧集立即弹窗（不做耗时测速）
        if (chosenDetail == null) {
            val searched = repo.searchSitesConcurrently(sites = httpSites.take(12), keyword = cleanTitle, threads = tvSearchThreads)
            val exact = searched.filter { it.vodName.trim().equals(cleanTitle, ignoreCase = true) }
            val pool = exact.ifEmpty { searched.filter { it.vodName.contains(cleanTitle, ignoreCase = true) } }
            for (cand in pool) {
                val candSite = httpSites.firstOrNull { it.key == cand.siteKey } ?: knownSitesByKey[cand.siteKey] ?: continue
                val d = runCatching { repo.fetchVodDetail(candSite, cand.vodId) }.getOrNull() ?: continue
                val bestLine = d.playLines.maxByOrNull { it.episodes.size } ?: continue
                if (bestLine.episodes.isNotEmpty()) {
                    chosenDetail = d
                    chosenEps = bestLine.episodes
                    break
                }
            }
        }

        val finalDetail = chosenDetail ?: return null
        val allForShow = dm.items.value.filter {
            it.status != DownloadStatus.FAILED &&
                it.status != DownloadStatus.CANCELLED &&
                (it.vodTitle.equals(cleanTitle, ignoreCase = true) ||
                    it.fileName.startsWith("${cleanTitle}_", ignoreCase = true))
        }
        val cachedKeys = (folderItems + allForShow)
            .map { it.episodeTitle.ifBlank { it.fileName.substringBeforeLast('.').substringAfter('_', it.fileName.substringBeforeLast('.')) } }
            .map { normalizeEpKey(it) }
            .toSet()
        return TvBoxCacheMoreData(
            folderName = cleanTitle,
            detail = finalDetail,
            episodes = chosenEps,
            rankedCandidates = emptyList(),
            sites = httpSites,
            cachedEpKeys = cachedKeys
        )
    }

    suspend fun startCacheMoreDownload(data: TvBoxCacheMoreData, selectedEps: List<VodEpisode>, downloadDanmaku: Boolean): Int {
        val cleanVod = data.folderName.replace('/', '_').trim()
        val customDir = if (tvShowInGallery) "Download/Jools/Videos/$cleanVod" else "app_private://TvBoxVideos/$cleanVod"
        val liveExistingKeys = dm.items.value.filter {
            it.status != DownloadStatus.FAILED &&
                it.status != DownloadStatus.CANCELLED &&
                (it.vodTitle.equals(cleanVod, ignoreCase = true) ||
                    it.vodTitle.equals(data.folderName, ignoreCase = true) ||
                    it.fileName.startsWith("${cleanVod}_", ignoreCase = true))
        }.map {
            normalizeEpKey(it.episodeTitle.ifBlank { it.fileName.substringBeforeLast('.').substringAfter('_', it.fileName.substringBeforeLast('.')) })
        }.toSet()
        val filteredEps = selectedEps.filter { normalizeEpKey(it.name) !in liveExistingKeys }
        val skippedDupCount = selectedEps.size - filteredEps.size
        if (skippedDupCount > 0) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (filteredEps.isEmpty()) "所选剧集均已存在下载记录" else "已跳过 $skippedDupCount 集已存在下载记录的剧集",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        if (filteredEps.isEmpty()) return 0

        // 立即为每一集创建可见下载记录（状态：正在搜索可用下载源...），用户无需等待
        val placeholderTasks = filteredEps.map { ep ->
            val cleanEp = ep.name.replace('/', '_').trim()
            val placeholderName = "${cleanVod}_${cleanEp}.mp4"
            val task = dm.createPreparingTask(
                fileName = placeholderName,
                customDirPath = customDir,
                threadCount = tvDownloadThreads,
                vodTitle = cleanVod,
                episodeTitle = cleanEp,
                statusMessage = "正在搜索可用下载源..."
            )
            Triple(ep, task, placeholderName)
        }

        // 后台执行全站搜索与测速排序
        val searched = repo.searchSitesConcurrently(sites = data.sites, keyword = data.folderName, threads = tvSearchThreads)
        val exact = searched.filter { it.vodName.trim().equals(data.folderName, ignoreCase = true) }
        val pool = exact.ifEmpty { searched.filter { it.vodName.contains(data.folderName, ignoreCase = true) } }
        val ranked = if (pool.isNotEmpty()) {
            placeholderTasks.forEach { (_, t, _) ->
                dm.setTaskStatusMessage(t.id, DownloadStatus.DOWNLOADING, "正在测速匹配下载源...")
            }
            val probed = repo.probeSearchResultsMetrics(items = pool, sites = data.sites, keyword = data.folderName, onUpdated = {})
            sortSourceCandidatesBySpeed(probed)
                .filter { it.speedKbps > 0.0 || it.latencyMs > 0 }
                .ifEmpty { sortSourceCandidatesBySpeed(probed) }
        } else {
            data.rankedCandidates
        }
        val detailCache = HashMap<String, VodDetail>()
        var enqueued = 0
        val dmTasks = mutableListOf<Triple<Int, String, String>>()

        for ((ep, placeholderTask, fileName) in placeholderTasks) {
            val epKey = normalizeEpKey(ep.name)
            val epNum = Regex("\\d+").find(ep.name)?.value?.toIntOrNull()
            var pickedUrl = ""
            var pickedCand: VodItem? = null

            for (cand in ranked) {
                val candSite = data.sites.firstOrNull { it.key == cand.siteKey } ?: knownSitesByKey[cand.siteKey] ?: continue
                val cacheKey = "${cand.siteKey}|${cand.vodId}"
                val d = detailCache[cacheKey] ?: runCatching { repo.fetchVodDetail(candSite, cand.vodId) }.getOrNull()?.also {
                    detailCache[cacheKey] = it
                } ?: continue

                for (line in d.playLines) {
                    val matched = line.episodes.firstOrNull { normalizeEpKey(it.name) == epKey }
                        ?: if (epNum != null) {
                            line.episodes.firstOrNull { Regex("\\d+").find(it.name)?.value?.toIntOrNull() == epNum }
                                ?: line.episodes.getOrNull((epNum - 1).coerceAtLeast(0))
                        } else null
                    val rawUrl = matched?.url?.trim().orEmpty()
                    if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) continue
                    if (probeDownloadableMediaUrl(rawUrl)) {
                        pickedUrl = rawUrl
                        pickedCand = cand
                        break
                    }
                }
                if (pickedUrl.isNotBlank()) break
            }

            if (pickedUrl.isBlank()) {
                val fallbackRaw = ep.url.trim()
                if (fallbackRaw.startsWith("http://") || fallbackRaw.startsWith("https://")) {
                    pickedUrl = fallbackRaw
                    pickedCand = ranked.firstOrNull()
                }
            }
            if (pickedUrl.isBlank()) {
                dm.setTaskStatusMessage(placeholderTask.id, DownloadStatus.FAILED, "暂无有效下载源，请换个时间再试")
                continue
            }

            dm.replaceSourceAndRestart(
                id = placeholderTask.id,
                newUrl = pickedUrl,
                siteKey = pickedCand?.siteKey.orEmpty(),
                siteApi = pickedCand?.siteApi.orEmpty(),
                vodId = pickedCand?.vodId.orEmpty()
            )
            if (downloadDanmaku) {
                dmTasks.add(Triple(enqueued, ep.name, fileName))
            }
            enqueued++
        }

        if (dmTasks.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                var savedAny = false
                for ((pos, taskItem) in dmTasks.withIndex()) {
                    val (idx, epName, fileName) = taskItem
                    if (pos > 0) kotlinx.coroutines.delay(250L)
                    val comments = runCatching { danmakuMgr.autoFetchDanmaku(data.folderName, epName, idx).second }.getOrNull().orEmpty()
                    if (comments.isNotEmpty()) {
                        danmakuMgr.saveLocalDanmaku(fileName, comments)
                        savedAny = true
                    }
                }
                if (savedAny) {
                    withContext(Dispatchers.Main) { danmakuCacheVersion++ }
                }
            }
        }
        return enqueued
    }

    fun refreshFullscreenSourcePicker(detail: VodDetail) {
        if (isLoadingFullscreenSources) return
        val title = detail.item.vodName
        scope.launch {
            isLoadingFullscreenSources = true
            val httpSites = repo.collectHttpDirectSites(parsedConfig?.sites.orEmpty())
            httpSites.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
            val searched = repo.searchSitesConcurrently(sites = httpSites, keyword = title, threads = tvSearchThreads)
            val cleanTitle = title.trim()
            val exact = searched.filter {
                it.vodName.trim().equals(cleanTitle, ignoreCase = true)
            }
            val curEpCount = detail.playLines.maxOfOrNull { it.episodes.size } ?: detail.item.episodeCount
            val curItemWithEp = if (curEpCount > 0) detail.item.copy(episodeCount = curEpCount) else detail.item
            val probed = repo.probeSearchResultsMetrics(
                items = exact,
                sites = httpSites,
                keyword = title,
                onUpdated = { updated ->
                    withContext(Dispatchers.Main) {
                        val list = updated.toMutableList()
                        if (list.none { it.siteKey == detail.item.siteKey && it.vodId == detail.item.vodId }) {
                            list.add(0, curItemWithEp)
                        }
                        fullscreenSourceCandidates = sortSourceCandidatesBySpeed(list)
                    }
                }
            )
            val finalList = probed.toMutableList()
            if (finalList.none { it.siteKey == detail.item.siteKey && it.vodId == detail.item.vodId }) {
                finalList.add(0, curItemWithEp)
            }
            fullscreenSourceCandidates = sortSourceCandidatesBySpeed(finalList)
            isLoadingFullscreenSources = false
        }
    }

    LaunchedEffect(searchResultItems, showFullscreenSourcePicker, selectedDetail) {
        val curD = selectedDetail ?: return@LaunchedEffect
        if (!showFullscreenSourcePicker) return@LaunchedEffect
        val cleanTitle = curD.item.vodName.trim()
        val liveMatches = searchResultItems.filter {
            it.vodName.trim().equals(cleanTitle, ignoreCase = true) && it.siteKey != "__douban_hot__"
        }
        if (liveMatches.isNotEmpty()) {
            val merged = (fullscreenSourceCandidates + liveMatches)
                .distinctBy { "${it.siteKey}_${it.vodId}" }
                .sortedWith(
                    compareByDescending<VodItem> { if (it.speedKbps > 0.0) it.speedKbps else -1.0 }
                        .thenBy { if (it.latencyMs > 0) it.latencyMs else Int.MAX_VALUE }
                )
            fullscreenSourceCandidates = merged
        }
    }

    fun openFullscreenSourcePicker(detail: VodDetail) {
        val title = detail.item.vodName
        val cleanTitle = title.trim()
        val existing = searchResultItems.filter {
            it.vodName.trim().equals(cleanTitle, ignoreCase = true) && it.siteKey != "__douban_hot__"
        }
        val curEpCount = detail.playLines.maxOfOrNull { it.episodes.size } ?: detail.item.episodeCount
        val curItemWithEp = if (curEpCount > 0) detail.item.copy(episodeCount = curEpCount) else detail.item
        val initialList = sortSourceCandidatesBySpeed(existing).toMutableList()
        if (initialList.none { it.siteKey == detail.item.siteKey && it.vodId == detail.item.vodId }) {
            initialList.add(0, curItemWithEp)
        }
        fullscreenSourceCandidates = initialList
        showFullscreenSourcePicker = true
        refreshFullscreenSourcePicker(detail)
    }

    fun switchToSourceCandidate(cand: VodItem) {
        val keepPosMs = sharedExoPlayer.currentPosition.coerceAtLeast(0L)
        val keepEp = currentEpisodeIndex
        scope.launch {
            isLoadingDetail = true
            val site = (if (cand.siteApi.isNotEmpty()) {
                parsedConfig?.sites?.firstOrNull { it.effectiveApi == cand.siteApi }
                    ?: knownSitesByApi[cand.siteApi]
                    ?: TvBoxRepository.BUILTIN_DIRECT_CMS_SITES.firstOrNull { it.effectiveApi == cand.siteApi }
            } else null)
                ?: parsedConfig?.sites?.firstOrNull { it.key == cand.siteKey }
                ?: knownSitesByKey[cand.siteKey]
                ?: TvBoxRepository.BUILTIN_DIRECT_CMS_SITES.firstOrNull { it.key == cand.siteKey }
            val nextDetail = if (site != null) runCatching { repo.fetchVodDetail(site, cand.vodId) }.getOrNull() else null
            isLoadingDetail = false
            if (nextDetail != null && nextDetail.playLines.isNotEmpty()) {
                triedLineIndices.clear()
                triedSiteKeys.add(cand.siteKey)
                selectedDetail = nextDetail
                playEpisode(nextDetail, 0, keepEp, keepPosMs)
            } else {
                Toast.makeText(context, "切换片源失败，请尝试其他源", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun exitDetailPlayer() {
        failoverJob?.cancel()
        failoverJob = null
        activePlaybackToken++
        userPaused = true
        runCatching {
            sharedExoPlayer.playWhenReady = false
            sharedExoPlayer.stop()
            sharedExoPlayer.clearMediaItems()
        }
        runCatching {
            localExoPlayer.playWhenReady = false
            localExoPlayer.stop()
            localExoPlayer.clearMediaItems()
        }
        selectedDetail = null
        resolvedStreamUrl = ""
        sniffingWebUrl = null
        danmakuComments = emptyList()
        danmakuLabel = ""
    }

    BackHandler(enabled = isFullscreen || selectedDetail != null || isShowingSearchResults) {
        when {
            isFullscreen -> isFullscreen = false
            selectedDetail != null -> exitDetailPlayer()
            isShowingSearchResults -> {
                isShowingSearchResults = false
            }
        }
    }

    // 隐藏式 WebView 视频嗅探器
    if (sniffingWebUrl != null) {
        val targetSniff = sniffingWebUrl!!
        Box(modifier = Modifier.size(1.dp).clipToBounds()) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                val u = request?.url?.toString().orEmpty()
                                val lower = u.lowercase(Locale.ROOT)
                                if (lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains(".flv")) {
                                    post {
                                        if (sniffingWebUrl == targetSniff) {
                                            sniffingWebUrl = null
                                            resolvedStreamUrl = u
                                        }
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }
                        }
                        loadUrl(targetSniff)
                    }
                },
                update = { wv ->
                    if (wv.url != targetSniff) wv.loadUrl(targetSniff)
                }
            )
        }
    }

    val activeSub = subscriptions.firstOrNull { it.id == activeSubId } ?: subscriptions.first()

    if (isFullscreen && selectedDetail != null) {
        val detail = selectedDetail!!
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            TvBoxPlayerSection(
                exoPlayer = activeExoPlayer,
                streamUrl = resolvedStreamUrl,
                isSniffing = sniffingWebUrl != null,
                initialSeekMs = initialSeekMs,
                title = "${detail.item.vodName} · ${detail.playLines.getOrNull(currentLineIndex)?.episodes?.getOrNull(currentEpisodeIndex)?.name.orEmpty()}",
                isFullscreen = true,
                userPaused = userPaused,
                onUserPausedChange = { userPaused = it },
                forceNativePlayer = useNativeForUrl,
                onNativePlayerActivated = { useNativeForUrl = true },
                danmakuComments = danmakuComments,
                danmakuSettings = danmakuSettings,
                danmakuLabel = danmakuLabel,
                isLoadingDanmaku = isLoadingDanmaku,
                onToggleFullscreen = { isFullscreen = false },
                onToggleDanmaku = {
                    val updated = danmakuSettings.copy(enabled = !danmakuSettings.enabled)
                    danmakuSettings = updated
                    danmakuMgr.saveSettings(updated)
                },
                onOpenDanmakuSearch = { showDanmakuSearchDialog = true },
                onOpenDanmakuStyle = { showDanmakuStyleDialog = true },
                onOpenSourcePicker = {
                    showFullscreenEpisodePicker = false
                    openFullscreenSourcePicker(detail)
                },
                onOpenEpisodePicker = {
                    showFullscreenSourcePicker = false
                    showFullscreenEpisodePicker = !showFullscreenEpisodePicker
                },
                onOpenDownloadDialog = { openEpisodeDownload() },
                onOpenDownloader = onOpenDownloader,
                onLocalErrorFallback = {
                    val curDetail = selectedDetail
                    if (curDetail != null && curDetail.playLines.size > 1) {
                        val targetLine = (1 until curDetail.playLines.size).firstOrNull { li ->
                            val epUrl = curDetail.playLines[li].episodes.getOrNull(currentEpisodeIndex)?.url.orEmpty()
                            isDirectMediaUrl(epUrl)
                        } ?: 1
                        android.widget.Toast.makeText(context, "本地文件格式异常，已自动切换在线播放", android.widget.Toast.LENGTH_SHORT).show()
                        playEpisode(curDetail, targetLine, currentEpisodeIndex, 0L)
                    } else {
                        android.widget.Toast.makeText(context, "本地文件索引异常，请删除后重新下载", android.widget.Toast.LENGTH_LONG).show()
                    }
                },
                onNextEpisode = {
                    val eps = detail.playLines.getOrNull(currentLineIndex)?.episodes.orEmpty()
                    if (currentEpisodeIndex + 1 < eps.size) {
                        playEpisode(detail, currentLineIndex, currentEpisodeIndex + 1, 0L)
                    }
                },
                onPositionUpdate = { pos ->
                    if (pos > 0L) initialSeekMs = pos
                    val ep = detail.playLines.getOrNull(currentLineIndex)?.episodes?.getOrNull(currentEpisodeIndex)
                    if (ep != null && pos > 3000L) {
                        repo.saveEpisodeProgress(detail.item.vodName, ep.name, currentEpisodeIndex, pos)
                        repo.saveWatchHistory(
                            TvBoxWatchHistory(
                                siteKey = detail.item.siteKey,
                                siteName = detail.item.siteName,
                                vodId = detail.item.vodId,
                                vodName = detail.item.vodName,
                                vodPic = detail.item.vodPic,
                                episodeName = ep.name,
                                lineIndex = currentLineIndex,
                                episodeIndex = currentEpisodeIndex,
                                positionMs = pos,
                                updatedAtMs = System.currentTimeMillis()
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            if (showFullscreenEpisodePicker) {
                val fsEpisodes = detail.playLines.getOrNull(currentLineIndex)?.episodes.orEmpty()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showFullscreenEpisodePicker = false }
                ) {
                    Surface(
                        color = Color(0xC2383A40),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 16.dp, top = 16.dp, bottom = 16.dp)
                            .width(340.dp)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {}
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "选集（共 ${fsEpisodes.size} 集）",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { showFullscreenEpisodePicker = false },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TvBoxCollapsibleEpisodeGrid(
                                    episodes = fsEpisodes,
                                    currentEpisodeIndex = currentEpisodeIndex,
                                    darkOverlay = true,
                                    onSelectEpisode = { eIdx ->
                                        showFullscreenEpisodePicker = false
                                        playEpisode(detail, currentLineIndex, eIdx, 0L)
                                    }
                                )
                            }
                        }
                    }
                }
            }
            if (showFullscreenSourcePicker) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showFullscreenSourcePicker = false }
                ) {
                    Surface(
                        color = Color(0xC2383A40),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 16.dp, top = 16.dp, bottom = 16.dp)
                            .width(340.dp)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {}
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "切换片源 (${fullscreenSourceCandidates.size})",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isLoadingFullscreenSources) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                } else {
                                    IconButton(
                                        onClick = { refreshFullscreenSourcePicker(detail) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新测速", tint = Color.White, modifier = Modifier.size(17.dp))
                                    }
                                }
                                IconButton(
                                    onClick = { showFullscreenSourcePicker = false },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (fullscreenSourceCandidates.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (isLoadingFullscreenSources) "正在搜索并测速可用片源..." else "暂无其他可用片源",
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 12.sp
                                    )
                                }
                            } else {
                                val sourceListState = rememberLazyListState()
                                val pullRefreshConn = remember(detail, isLoadingFullscreenSources) {
                                    object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                                        override fun onPostScroll(
                                            consumed: Offset,
                                            available: Offset,
                                            source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
                                        ): Offset {
                                            if (available.y > 24f &&
                                                sourceListState.firstVisibleItemIndex == 0 &&
                                                sourceListState.firstVisibleItemScrollOffset == 0 &&
                                                !isLoadingFullscreenSources
                                            ) {
                                                refreshFullscreenSourcePicker(detail)
                                            }
                                            return Offset.Zero
                                        }
                                    }
                                }
                                LazyColumn(
                                    state = sourceListState,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .nestedScroll(pullRefreshConn)
                                ) {
                                    itemsIndexed(fullscreenSourceCandidates) { _, cand ->
                                        val isCurrent = cand.siteKey == detail.item.siteKey && cand.vodId == detail.item.vodId
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isCurrent) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
                                                .clickable {
                                                    showFullscreenSourcePicker = false
                                                    switchToSourceCandidate(cand)
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = cand.siteName.ifBlank { cand.siteKey },
                                                        color = if (isCurrent) Color(0xFF73D1FF) else Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (isCurrent) {
                                                        Surface(
                                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                                            shape = RoundedCornerShape(4.dp)
                                                        ) {
                                                            Text(
                                                                text = "当前",
                                                                color = Color.White,
                                                                fontSize = 9.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                val epInfoText = when {
                                                    cand.episodeCount > 0 -> "共${cand.episodeCount}集"
                                                    cand.vodRemarks.isNotBlank() -> cand.vodRemarks
                                                    else -> ""
                                                }
                                                if (epInfoText.isNotBlank()) {
                                                    Text(
                                                        text = epInfoText,
                                                        color = Color.White.copy(alpha = 0.78f),
                                                        fontSize = 10.5.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.widthIn(max = 78.dp)
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    if (cand.resolutionLabel.isNotBlank()) {
                                                        Surface(
                                                            color = Color(0xCC1E6FE6),
                                                            shape = RoundedCornerShape(4.dp)
                                                        ) {
                                                            Text(
                                                                text = cand.resolutionLabel,
                                                                color = Color.White,
                                                                fontSize = 9.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                    if (cand.speedKbps > 0.0) {
                                                        val spdStr = if (cand.speedKbps >= 1024.0) {
                                                            String.format(java.util.Locale.US, "%.1fMB/s", cand.speedKbps / 1024.0)
                                                        } else {
                                                            "${cand.speedKbps.toInt()}KB/s"
                                                        }
                                                        val spdColor = when {
                                                            cand.speedKbps >= 1024.0 -> Color(0xFF4CD964)
                                                            cand.speedKbps >= 300.0 -> Color(0xFFFFA726)
                                                            else -> Color.White.copy(alpha = 0.8f)
                                                        }
                                                        Text(spdStr, color = spdColor, fontSize = 10.sp, maxLines = 1)
                                                    }
                                                    if (cand.latencyMs > 0) {
                                                        val latStr = if (cand.latencyMs >= 1000) {
                                                            String.format(java.util.Locale.US, "%.1fs", cand.latencyMs / 1000f)
                                                        } else {
                                                            "${cand.latencyMs}ms"
                                                        }
                                                        val latColor = when {
                                                            cand.latencyMs < 600 -> Color(0xFF4CD964)
                                                            cand.latencyMs < 1500 -> Color(0xFFFFA726)
                                                            else -> Color.White.copy(alpha = 0.78f)
                                                        }
                                                        Text(latStr, color = latColor, fontSize = 10.sp, maxLines = 1)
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
            }
        }
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = {
                            if (selectedDetail != null) {
                                exitDetailPlayer()
                            } else if (isShowingSearchResults) {
                                isShowingSearchResults = false
                            } else {
                                onBack()
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                        }
                    },
                    title = {
                        var showTopRepoMenu by remember { mutableStateOf(false) }
                        Box {
                            Column(
                                modifier = if (selectedDetail == null) {
                                    Modifier.clickable { showTopRepoMenu = true }
                                } else Modifier
                            ) {
                                Text(
                                    text = selectedDetail?.item?.vodName ?: "影视",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (selectedDetail != null) {
                                            "${selectedDetail!!.item.siteName} · ${if (danmakuComments.isNotEmpty()) "弹幕 ${danmakuComments.size} 条" else "弹幕待匹配"}"
                                        } else {
                                            activeRepoEntry?.let { "${activeSub.name} / ${it.name}" } ?: activeSub.name
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 11.sp,
                                        color = if (selectedDetail == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (selectedDetail == null) {
                                        Icon(
                                            Icons.Rounded.ArrowDropDown,
                                            contentDescription = "切换源",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            if (selectedDetail == null) {
                                DropdownMenu(
                                    expanded = showTopRepoMenu,
                                    onDismissRequest = { showTopRepoMenu = false }
                                ) {
                                    val reposList = parsedConfig?.repos.orEmpty()
                                    if (reposList.isNotEmpty()) {
                                        reposList.forEach { r ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        r.name,
                                                        fontWeight = if (activeRepoEntry?.url == r.url) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                },
                                                onClick = {
                                                    showTopRepoMenu = false
                                                    loadSubscription(activeSub, r, preferFirstSite = true)
                                                }
                                            )
                                        }
                                        HorizontalDivider()
                                    }
                                    subscriptions.forEach { s ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    s.name,
                                                    fontWeight = if (s.id == activeSubId) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                showTopRepoMenu = false
                                                repo.setActiveSubscriptionId(s.id)
                                                activeSubId = s.id
                                                activeRepoEntry = null
                                                loadSubscription(s, preferFirstSite = true)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        if (selectedDetail == null) {
                            IconButton(onClick = { loadSubscription(activeSub, activeRepoEntry) }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "刷新源")
                            }
                        }
                        IconButton(onClick = {
                            showDownloadsDialog = true
                        }) {
                            Icon(Icons.Rounded.Download, contentDescription = "下载管理")
                        }
                        IconButton(onClick = {
                            watchHistory = repo.getWatchHistory()
                            showHistoryDialog = true
                        }) {
                            Icon(Icons.Rounded.History, contentDescription = "观看历史")
                        }
                        IconButton(onClick = { showSettingsDialog = true }) {
                            Icon(Icons.Rounded.Tune, contentDescription = "源与弹幕设置")
                        }
                    }
                )
            }
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val isTablet = maxWidth >= 600.dp
                val isWideTablet = maxWidth >= 820.dp
                val videoExts = setOf("mp4", "mkv", "ts", "mov", "m4v", "avi", "flv", "webm", "wmv", "3gp", "mpg", "mpeg", "rmvb", "rm", "vob", "m3u8")
                val videoDownloads = allDownloadItems.filter { item ->
                    val ext = item.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    item.subFolder == "Videos" ||
                        item.mimeType.startsWith("video/", ignoreCase = true) ||
                        ext in videoExts
                }

                if (showOrganizeDialog) {
                    AlertDialog(
                        onDismissRequest = {
                            showOrganizeDialog = false
                            if (organizeState.isRunning) {
                                Toast.makeText(context, "已最小化，正在后台继续整理", Toast.LENGTH_SHORT).show()
                            }
                        },
                        title = {
                            Text(
                                text = if (organizeState.isRunning) "正在整理全部影视源" else "影视源整理",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        },
                        text = {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val pct = (organizeState.progress * 100f).toInt().coerceIn(0, 100)
                                if (organizeState.isRunning && organizeState.totalSteps <= 0) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                } else {
                                    LinearProgressIndicator(
                                        progress = { organizeState.progress },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "进度 ${organizeState.completedSteps}/${organizeState.totalSteps}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "$pct%",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = organizeState.currentLabel.ifBlank { "准备整理内置与自建订阅源..." },
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "内置 ${organizeState.builtinSubCount} · 自建 ${organizeState.customSubCount} · 保留 ${organizeState.collectedSiteCount} 站（已去重 ${organizeState.duplicateSkippedCount}）",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (organizeState.subLogs.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 200.dp)
                                    ) {
                                        LazyColumn(
                                            contentPadding = PaddingValues(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            items(organizeState.subLogs.reversed()) { line ->
                                                Text(
                                                    text = line,
                                                    fontSize = 11.5.sp,
                                                    color = if (line.startsWith("[失败]")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            if (organizeState.isRunning) {
                                Button(
                                    onClick = {
                                        showOrganizeDialog = false
                                        Toast.makeText(context, "已最小化，正在后台继续整理", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Text("最小化", maxLines = 1)
                                }
                            } else {
                                Button(onClick = { showOrganizeDialog = false }) {
                                    Text("完成", maxLines = 1)
                                }
                            }
                        },
                        dismissButton = {
                            if (!organizeState.isRunning) {
                                TextButton(
                                    onClick = {
                                        repo.startOrganizeAllSubscriptions(parsedConfig?.sites.orEmpty(), forceRestart = true)
                                    }
                                ) {
                                    Text("重新整理", maxLines = 1)
                                }
                            }
                        }
                    )
                }
                if (showDownloadsDialog) {
                    androidx.compose.ui.window.Dialog(
                        onDismissRequest = { showDownloadsDialog = false },
                        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth(0.94f)
                                .fillMaxHeight(0.80f)
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (videoDownloads.isNotEmpty()) "下载管理 (${videoDownloads.size})" else "下载管理",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    TextButton(onClick = { showDownloadsDialog = false }) {
                                        Text("关闭", maxLines = 1)
                                    }
                                }
                                HorizontalDivider()
                                TvBoxDownloadedTab(
                                    items = videoDownloads,
                                    danmakuMgr = danmakuMgr,
                                    danmakuVersion = danmakuCacheVersion,
                                    onDanmakuSaved = { danmakuCacheVersion++ },
                                    onPlayDownloaded = { folderTitle, folderItems, clickedIdx ->
                                        showDownloadsDialog = false
                                        openDownloadedFolder(folderTitle, folderItems, clickedIdx)
                                    },
                                    onPauseDownload = { dlItem -> dm.pauseDownload(dlItem.id) },
                                    onSwitchDownloadSource = { dlItem -> scope.launch { autoSwitchDownloadSource(dlItem, isManual = true) } },
                                    onSearchCacheMore = { fName, fItems -> prepareCacheMoreData(fName, fItems) },
                                    onStartCacheMoreDownload = { cData, eps, dlDm -> startCacheMoreDownload(cData, eps, dlDm) },
                                    onResumeDownload = { dlItem -> dm.resumeDownload(dlItem.id) },
                                    onDeleteDownloaded = { dlItem, deleteLocalFile ->
                                        if (deleteLocalFile && !dlItem.savedUri.isNullOrBlank()) {
                                            runCatching {
                                                val u = android.net.Uri.parse(dlItem.savedUri)
                                                if (u.scheme == "file" && u.path != null) {
                                                    val tf = File(u.path!!)
                                                    val pDir = tf.parentFile
                                                    tf.delete()
                                                    if (pDir != null && pDir.isDirectory &&
                                                        (pDir.absolutePath.contains("/TvBoxVideos/") || pDir.absolutePath.contains("/Videos/")) &&
                                                        pDir.listFiles().isNullOrEmpty()
                                                    ) {
                                                        pDir.delete()
                                                    }
                                                } else if (u.scheme == "content") {
                                                    context.contentResolver.delete(u, null, null)
                                                }
                                            }
                                            danmakuMgr.deleteLocalDanmaku(dlItem.fileName)
                                        }
                                        dm.removeRecord(dlItem.id)
                                    },
                                    onOpenDownloader = {
                                        showDownloadsDialog = false
                                        onOpenDownloader()
                                    },
                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                if (selectedDetail != null) {
                    val detail = selectedDetail!!
                    if (isTablet) {
                        // 平板 / 横屏：左播右选集分栏布局
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1.35f)
                                    .fillMaxHeight()
                                    .isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TvBoxPlayerSection(
                                    exoPlayer = activeExoPlayer,
                                    streamUrl = resolvedStreamUrl,
                                    isSniffing = sniffingWebUrl != null,
                                    initialSeekMs = initialSeekMs,
                                    title = "${detail.item.vodName} · ${detail.playLines.getOrNull(currentLineIndex)?.episodes?.getOrNull(currentEpisodeIndex)?.name.orEmpty()}",
                                    isFullscreen = false,
                                    userPaused = userPaused,
                                    onUserPausedChange = { userPaused = it },
                                    forceNativePlayer = useNativeForUrl,
                                    onNativePlayerActivated = { useNativeForUrl = true },
                                    danmakuComments = danmakuComments,
                                    danmakuSettings = danmakuSettings,
                                    danmakuLabel = danmakuLabel,
                                    isLoadingDanmaku = isLoadingDanmaku,
                                    onToggleFullscreen = { isFullscreen = true },
                                    onToggleDanmaku = {
                                        val updated = danmakuSettings.copy(enabled = !danmakuSettings.enabled)
                                        danmakuSettings = updated
                                        danmakuMgr.saveSettings(updated)
                                    },
                                    onOpenDanmakuSearch = { showDanmakuSearchDialog = true },
                                    onOpenDanmakuStyle = { showDanmakuStyleDialog = true },
                                    onOpenDownloadDialog = { openEpisodeDownload() },
                                    onOpenDownloader = onOpenDownloader,
                                    onLocalErrorFallback = {
                                        val curDetail = selectedDetail
                                        if (curDetail != null && curDetail.playLines.size > 1) {
                                            android.widget.Toast.makeText(context, "本地文件格式异常，已自动切换在线播放", android.widget.Toast.LENGTH_SHORT).show()
                                            playEpisode(curDetail, 1, currentEpisodeIndex, 0L)
                                        } else {
                                            android.widget.Toast.makeText(context, "本地文件索引异常，请删除后重新下载", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    },
                                    onNextEpisode = {
                                        val eps = detail.playLines.getOrNull(currentLineIndex)?.episodes.orEmpty()
                                        if (currentEpisodeIndex + 1 < eps.size) {
                                            playEpisode(detail, currentLineIndex, currentEpisodeIndex + 1, 0L)
                                        }
                                    },
                                    onPositionUpdate = { pos ->
                                        if (pos > 0L) initialSeekMs = pos
                                        val ep = detail.playLines.getOrNull(currentLineIndex)?.episodes?.getOrNull(currentEpisodeIndex)
                                        if (ep != null && pos > 3000L) {
                        repo.saveEpisodeProgress(detail.item.vodName, ep.name, currentEpisodeIndex, pos)
                                            repo.saveWatchHistory(
                                                TvBoxWatchHistory(
                                                    siteKey = detail.item.siteKey,
                                                    siteName = detail.item.siteName,
                                                    vodId = detail.item.vodId,
                                                    vodName = detail.item.vodName,
                                                    vodPic = detail.item.vodPic,
                                                    episodeName = ep.name,
                                                    lineIndex = currentLineIndex,
                                                    episodeIndex = currentEpisodeIndex,
                                                    positionMs = pos,
                                                    updatedAtMs = System.currentTimeMillis()
                                                )
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(16.dp))
                                )
                                TvBoxVodMetaCard(detail = detail)
                            }
                            TvBoxEpisodeSelectorPane(
                                detail = detail,
                                currentLineIndex = currentLineIndex,
                                currentEpisodeIndex = currentEpisodeIndex,
                                onSelectLine = { lIdx ->
                                    currentLineIndex = lIdx
                                    playEpisode(detail, lIdx, 0, 0L)
                                },
                                onSelectEpisode = { eIdx ->
                                    playEpisode(detail, currentLineIndex, eIdx, 0L)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        // 手机竖屏：播放器置顶固定，下方信息与选集独立滚动
                        Column(modifier = Modifier.fillMaxSize()) {
                            TvBoxPlayerSection(
                                exoPlayer = activeExoPlayer,
                                streamUrl = resolvedStreamUrl,
                                isSniffing = sniffingWebUrl != null,
                                initialSeekMs = initialSeekMs,
                                title = "${detail.item.vodName} · ${detail.playLines.getOrNull(currentLineIndex)?.episodes?.getOrNull(currentEpisodeIndex)?.name.orEmpty()}",
                                isFullscreen = false,
                                userPaused = userPaused,
                                onUserPausedChange = { userPaused = it },
                                forceNativePlayer = useNativeForUrl,
                                onNativePlayerActivated = { useNativeForUrl = true },
                                danmakuComments = danmakuComments,
                                danmakuSettings = danmakuSettings,
                                danmakuLabel = danmakuLabel,
                                isLoadingDanmaku = isLoadingDanmaku,
                                onToggleFullscreen = { isFullscreen = true },
                                onToggleDanmaku = {
                                    val updated = danmakuSettings.copy(enabled = !danmakuSettings.enabled)
                                    danmakuSettings = updated
                                    danmakuMgr.saveSettings(updated)
                                },
                                onOpenDanmakuSearch = { showDanmakuSearchDialog = true },
                                onOpenDanmakuStyle = { showDanmakuStyleDialog = true },
                                onOpenSourcePicker = {
                                    if (showFullscreenSourcePicker) showFullscreenSourcePicker = false
                                    else openFullscreenSourcePicker(detail)
                                },
                                onOpenDownloadDialog = { openEpisodeDownload() },
                                onOpenDownloader = onOpenDownloader,
                                    onLocalErrorFallback = {
                                        val curDetail = selectedDetail
                                        if (curDetail != null && curDetail.playLines.size > 1) {
                                            android.widget.Toast.makeText(context, "本地文件格式异常，已自动切换在线播放", android.widget.Toast.LENGTH_SHORT).show()
                                            playEpisode(curDetail, 1, currentEpisodeIndex, 0L)
                                        } else {
                                            android.widget.Toast.makeText(context, "本地文件索引异常，请删除后重新下载", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    },
                                onNextEpisode = {
                                    val eps = detail.playLines.getOrNull(currentLineIndex)?.episodes.orEmpty()
                                    if (currentEpisodeIndex + 1 < eps.size) {
                                        playEpisode(detail, currentLineIndex, currentEpisodeIndex + 1, 0L)
                                    }
                                },
                                onPositionUpdate = { pos ->
                                    if (pos > 0L) initialSeekMs = pos
                                    val ep = detail.playLines.getOrNull(currentLineIndex)?.episodes?.getOrNull(currentEpisodeIndex)
                                    if (ep != null && pos > 3000L) {
                        repo.saveEpisodeProgress(detail.item.vodName, ep.name, currentEpisodeIndex, pos)
                                        repo.saveWatchHistory(
                                            TvBoxWatchHistory(
                                                siteKey = detail.item.siteKey,
                                                siteName = detail.item.siteName,
                                                vodId = detail.item.vodId,
                                                vodName = detail.item.vodName,
                                                vodPic = detail.item.vodPic,
                                                episodeName = ep.name,
                                                lineIndex = currentLineIndex,
                                                episodeIndex = currentEpisodeIndex,
                                                positionMs = pos,
                                                updatedAtMs = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .isolatedVerticalBounce()
                                    .verticalScroll(rememberScrollState())
                            ) {
                            if (showFullscreenSourcePicker) {
                                Surface(
                                    color = Color(0xD6383A40),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "切换片源 (${fullscreenSourceCandidates.size})",
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isLoadingFullscreenSources) {
                                                CircularProgressIndicator(
                                                    color = Color.White,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                            } else {
                                                IconButton(
                                                    onClick = { refreshFullscreenSourcePicker(detail) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Refresh, contentDescription = "刷新测速", tint = Color.White, modifier = Modifier.size(17.dp))
                                                }
                                            }
                                            IconButton(
                                                onClick = { showFullscreenSourcePicker = false },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        if (fullscreenSourceCandidates.isEmpty()) {
                                            Box(
                                                modifier = Modifier.fillMaxWidth().height(80.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = if (isLoadingFullscreenSources) "正在搜索并测速可用片源..." else "暂无其他可用片源",
                                                    color = Color.White.copy(alpha = 0.78f),
                                                    fontSize = 12.sp
                                                )
                                            }
                                        } else {
                                            val inlineListState = rememberLazyListState()
                                            val inlinePullConn = remember(detail, isLoadingFullscreenSources) {
                                                object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                                                    override fun onPostScroll(
                                                        consumed: Offset,
                                                        available: Offset,
                                                        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
                                                    ): Offset {
                                                        if (available.y > 24f &&
                                                            inlineListState.firstVisibleItemIndex == 0 &&
                                                            inlineListState.firstVisibleItemScrollOffset == 0 &&
                                                            !isLoadingFullscreenSources
                                                        ) {
                                                            refreshFullscreenSourcePicker(detail)
                                                        }
                                                        return Offset.Zero
                                                    }
                                                }
                                            }
                                            LazyColumn(
                                                state = inlineListState,
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(max = 240.dp)
                                                    .nestedScroll(inlinePullConn)
                                            ) {
                                                itemsIndexed(fullscreenSourceCandidates) { _, cand ->
                                                    val isCurrent = cand.siteKey == detail.item.siteKey && cand.vodId == detail.item.vodId
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(if (isCurrent) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
                                                            .clickable {
                                                                showFullscreenSourcePicker = false
                                                                switchToSourceCandidate(cand)
                                                            }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.weight(1f),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                Text(
                                                                    text = cand.siteName.ifBlank { cand.siteKey },
                                                                    color = if (isCurrent) Color(0xFF73D1FF) else Color.White,
                                                                    fontSize = 12.sp,
                                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.weight(1f, fill = false)
                                                                )
                                                                if (isCurrent) {
                                                                    Surface(
                                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                                                        shape = RoundedCornerShape(4.dp)
                                                                    ) {
                                                                        Text(
                                                                            text = "当前",
                                                                            color = Color.White,
                                                                            fontSize = 9.5.sp,
                                                                            fontWeight = FontWeight.SemiBold,
                                                                            maxLines = 1,
                                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            val epInfoText = when {
                                                                cand.episodeCount > 0 -> "共${cand.episodeCount}集"
                                                                cand.vodRemarks.isNotBlank() -> cand.vodRemarks
                                                                else -> ""
                                                            }
                                                            if (epInfoText.isNotBlank()) {
                                                                Text(
                                                                    text = epInfoText,
                                                                    color = Color.White.copy(alpha = 0.78f),
                                                                    fontSize = 10.5.sp,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.widthIn(max = 78.dp)
                                                                )
                                                            }
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                            ) {
                                                                if (cand.resolutionLabel.isNotBlank()) {
                                                                    Surface(color = Color(0xCC1E6FE6), shape = RoundedCornerShape(4.dp)) {
                                                                        Text(
                                                                            text = cand.resolutionLabel,
                                                                            color = Color.White,
                                                                            fontSize = 9.5.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            maxLines = 1,
                                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                                        )
                                                                    }
                                                                }
                                                                if (cand.speedKbps > 0.0) {
                                                                    val spdStr = if (cand.speedKbps >= 1024.0) {
                                                                        String.format(java.util.Locale.US, "%.1fMB/s", cand.speedKbps / 1024.0)
                                                                    } else "${cand.speedKbps.toInt()}KB/s"
                                                                    val spdColor = when {
                                                                        cand.speedKbps >= 1024.0 -> Color(0xFF4CD964)
                                                                        cand.speedKbps >= 300.0 -> Color(0xFFFFA726)
                                                                        else -> Color.White.copy(alpha = 0.8f)
                                                                    }
                                                                    Text(spdStr, color = spdColor, fontSize = 10.sp, maxLines = 1)
                                                                }
                                                                if (cand.latencyMs > 0) {
                                                                    val latStr = if (cand.latencyMs >= 1000) {
                                                                        String.format(java.util.Locale.US, "%.1fs", cand.latencyMs / 1000f)
                                                                    } else "${cand.latencyMs}ms"
                                                                    val latColor = when {
                                                                        cand.latencyMs < 600 -> Color(0xFF4CD964)
                                                                        cand.latencyMs < 1500 -> Color(0xFFFFA726)
                                                                        else -> Color.White.copy(alpha = 0.78f)
                                                                    }
                                                                    Text(latStr, color = latColor, fontSize = 10.sp, maxLines = 1)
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
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TvBoxVodMetaCard(detail = detail)
                                TvBoxEpisodeSelectorPane(
                                    detail = detail,
                                    currentLineIndex = currentLineIndex,
                                    currentEpisodeIndex = currentEpisodeIndex,
                                    onSelectLine = { lIdx ->
                                        currentLineIndex = lIdx
                                        playEpisode(detail, lIdx, 0, 0L)
                                    },
                                    onSelectEpisode = { eIdx ->
                                        playEpisode(detail, currentLineIndex, eIdx, 0L)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            }
                        }
                    }
                } else {
                    // 浏览主界面（影视库 | 已下载）
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!isShowingSearchResults || homeTab == 1) {
                            TabRow(
                                selectedTabIndex = homeTab,
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                Tab(
                                    selected = homeTab == 0,
                                    onClick = { homeTab = 0 },
                                    text = { Text("影视库", maxLines = 1) }
                                )
                                Tab(
                                    selected = homeTab == 1,
                                    onClick = { homeTab = 1 },
                                    text = {
                                        Text(
                                            if (videoDownloads.isNotEmpty()) "下载管理 (${videoDownloads.size})" else "下载管理",
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                        if (isShowingSearchResults) {
                            TvBoxSearchResultsPage(
                                keyword = activeSearchKeyword,
                                items = searchResultItems,
                                isSearching = isSearching,
                                isProbingMetrics = isProbingMetrics,
                                searchThreads = tvSearchThreads,
                                isTablet = isTablet,
                                gridState = searchGridState,
                                selectedSiteKey = searchSelectedSiteKey,
                                onSelectSiteKey = { searchSelectedSiteKey = it },
                                onBackToLibrary = { isShowingSearchResults = false },
                                onClickItem = { openVodItem(it) },
                                onShowLogs = {
                                    searchLogText = repo.getSearchLogsText()
                                    showSearchLogDialog = true
                                },
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                        } else if (homeTab == 1) {
                            TvBoxDownloadedTab(
                                items = videoDownloads,
                                danmakuMgr = danmakuMgr,
                                danmakuVersion = danmakuCacheVersion,
                                onDanmakuSaved = { danmakuCacheVersion++ },
                                onPlayDownloaded = { folderTitle, folderItems, clickedIdx ->
                                    openDownloadedFolder(folderTitle, folderItems, clickedIdx)
                                },
                                onPauseDownload = { dlItem -> dm.pauseDownload(dlItem.id) },
                                onResumeDownload = { dlItem -> dm.resumeDownload(dlItem.id) },
                                onDeleteDownloaded = { dlItem, deleteLocalFile ->
                                    if (deleteLocalFile && !dlItem.savedUri.isNullOrBlank()) {
                                        runCatching {
                                            val u = android.net.Uri.parse(dlItem.savedUri)
                                            if (u.scheme == "file" && u.path != null) {
                                                val tf = File(u.path!!)
                                                    val pDir = tf.parentFile
                                                    tf.delete()
                                                    if (pDir != null && pDir.isDirectory &&
                                                        (pDir.absolutePath.contains("/TvBoxVideos/") || pDir.absolutePath.contains("/Videos/")) &&
                                                        pDir.listFiles().isNullOrEmpty()
                                                    ) {
                                                        pDir.delete()
                                                    }
                                            } else if (u.scheme == "content") {
                                                context.contentResolver.delete(u, null, null)
                                            }
                                        }
                                        danmakuMgr.deleteLocalDanmaku(dlItem.fileName)
                                    }
                                    dm.removeRecord(dlItem.id)
                                },
                                onSearchCacheMore = { fName, fItems -> prepareCacheMoreData(fName, fItems) },
                                onStartCacheMoreDownload = { cData, eps, dlDm -> startCacheMoreDownload(cData, eps, dlDm) },
                                onOpenDownloader = onOpenDownloader,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                        } else {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (isWideTablet) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .width(230.dp)
                                    .fillMaxHeight()
                            ) {
                                LazyColumn(
                                    contentPadding = PaddingValues(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val repos = parsedConfig?.repos.orEmpty()
                                    if (repos.isNotEmpty()) {
                                        item {
                                            Text("多仓线路", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        items(repos) { r ->
                                            FilterChip(
                                                selected = activeRepoEntry?.url == r.url,
                                                onClick = { loadSubscription(activeSub, r, preferFirstSite = true) },
                                                label = { Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        item { HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp)) }
                                    }
                                    item {
                                        Text("影视站点", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                    }
                                    items(parsedConfig?.sites.orEmpty()) { site ->
                                        val selected = activeSite?.key == site.key
                                        Surface(
                                            onClick = { selectAndLoadSite(site) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = site.name,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = if (site.isHttpDirectSupported) "直连" else "插件",
                                                    fontSize = 10.sp,
                                                    color = if (site.isHttpDirectSupported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    if (categories.isNotEmpty()) {
                                        item { HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp)) }
                                        item {
                                            Text("分类", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        items(orderedCategories) { cat ->
                                            val sel = selectedCategoryId == cat.typeId
                                            Surface(
                                                onClick = {
                                                    selectedCategoryId = cat.typeId
                                                    currentPage = 1
                                                    activeSite?.let { repo.saveSiteCategoryId(it.key, cat.typeId) }
                                                    scope.launch {
                                                        isLoadingVod = true
                                                        val loadedCatItems = if (activeSite?.isAnySupported == true) {
                                                            repo.fetchCategoryPage(activeSite!!, cat.typeId, 1)
                                                        } else {
                                                            repo.fetchDoubanHot(cat.typeId)
                                                        }
                                                        vodItems = loadedCatItems
                                                        activeSite?.let { s ->
                                                            if (loadedCatItems.isNotEmpty()) {
                                                                repo.saveCachedHomeWall(
                                                                    s,
                                                                    cat.typeId,
                                                                    categories,
                                                                    loadedCatItems,
                                                                    isDoubanFallback = !s.isAnySupported
                                                                )
                                                            }
                                                        }
                                                        isLoadingVod = false
                                                    }
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (sel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = cat.typeName,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            // 紧凑搜索栏
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                            if (searchQuery.isEmpty()) {
                                                Text(
                                                    "搜索片名、剧集或演员...",
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                            androidx.compose.foundation.text.BasicTextField(
                                                value = searchQuery,
                                                onValueChange = {
                                                    searchQuery = it
                                                    if (tvSearchHistory.isNotEmpty()) {
                                                        showTvSearchHistory = true
                                                    }
                                                },
                                                singleLine = true,
                                                textStyle = androidx.compose.ui.text.TextStyle(
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 13.5.sp
                                                ),
                                                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                                keyboardActions = KeyboardActions(onSearch = { performSearch(searchQuery) }),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .onFocusChanged { fs ->
                                                        isTvSearchFocused = fs.isFocused
                                                        if (fs.isFocused && tvSearchHistory.isNotEmpty()) {
                                                            showTvSearchHistory = true
                                                            tvHistoryExpanded = false
                                                        } else if (!fs.isFocused) {
                                                            showTvSearchHistory = false
                                                            tvHistoryExpanded = false
                                                        }
                                                    }
                                            )
                                        }
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = {
                                                searchQuery = ""
                                                if (tvSearchHistory.isNotEmpty()) showTvSearchHistory = true
                                            }, modifier = Modifier.size(26.dp)) {
                                                Icon(Icons.Rounded.Close, contentDescription = "清空", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { performSearch(searchQuery) },
                                    enabled = searchQuery.isNotBlank() && !isSearching,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.height(40.dp)
                                ) {
                                    Text("搜索", fontSize = 13.sp, maxLines = 1)
                                }
                            }

                            val qTrimHist = searchQuery.trim()
                            val matchedTvHistory = if (qTrimHist.isEmpty()) tvSearchHistory else tvSearchHistory.filter { it.contains(qTrimHist, ignoreCase = true) }
                            if (showTvSearchHistory && matchedTvHistory.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 4.dp,
                                    shadowElevation = 6.dp,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 220.dp)
                                    ) {
                                        items(matchedTvHistory, key = { it }) { hist ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(44.dp)
                                                    .clickable {
                                                        searchQuery = hist
                                                        performSearch(hist)
                                                    }
                                                    .padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Rounded.History,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = hist,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = {
                                                        tvSearchHistory = repo.removeSearchHistory(hist)
                                                        if (tvSearchHistory.isEmpty()) showTvSearchHistory = false
                                                    },
                                                    modifier = Modifier.size(26.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Close,
                                                        contentDescription = "删除",
                                                        modifier = Modifier.size(15.dp),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 手机 / 窄屏平板：单行紧凑展示「站点下拉 + 分类」，把更多空间留给海报网格
                            if (!isWideTablet) {
                                val sites = parsedConfig?.sites.orEmpty()
                                if (sites.isNotEmpty() || categories.isNotEmpty()) {
                                    var showSiteMenu by remember { mutableStateOf(false) }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (sites.isNotEmpty()) {
                                            item(key = "__site_picker__") {
                                                Box {
                                                    FilterChip(
                                                        selected = true,
                                                        onClick = { showSiteMenu = true },
                                                        label = {
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                Text(
                                                                    text = activeSite?.name ?: "选择站点",
                                                                    fontSize = 12.sp,
                                                                    maxLines = 1
                                                                )
                                                                Icon(
                                                                    Icons.Rounded.ArrowDropDown,
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }
                                                    )
                                                    DropdownMenu(
                                                        expanded = showSiteMenu,
                                                        onDismissRequest = { showSiteMenu = false }
                                                    ) {
                                                        sites.forEach { site ->
                                                            DropdownMenuItem(
                                                                text = {
                                                                    Text(
                                                                        text = if (site.isHttpDirectSupported) site.name else "${site.name} · 插件",
                                                                        fontWeight = if (activeSite?.key == site.key) FontWeight.Bold else FontWeight.Normal,
                                                                        maxLines = 1
                                                                    )
                                                                },
                                                                onClick = {
                                                                    showSiteMenu = false
                                                                    selectAndLoadSite(site)
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        items(orderedCategories) { cat ->
                                            FilterChip(
                                                selected = selectedCategoryId == cat.typeId,
                                                onClick = {
                                                    selectedCategoryId = cat.typeId
                                                    currentPage = 1
                                                    activeSite?.let { repo.saveSiteCategoryId(it.key, cat.typeId) }
                                                    scope.launch {
                                                        isLoadingVod = true
                                                        val loadedCatItems = if (activeSite?.isAnySupported == true) {
                                                            repo.fetchCategoryPage(activeSite!!, cat.typeId, 1)
                                                        } else {
                                                            repo.fetchDoubanHot(cat.typeId)
                                                        }
                                                        vodItems = loadedCatItems
                                                        activeSite?.let { s ->
                                                            if (loadedCatItems.isNotEmpty()) {
                                                                repo.saveCachedHomeWall(
                                                                    s,
                                                                    cat.typeId,
                                                                    categories,
                                                                    loadedCatItems,
                                                                    isDoubanFallback = !s.isAnySupported
                                                                )
                                                            }
                                                        }
                                                        isLoadingVod = false
                                                    }
                                                },
                                                label = { Text(cat.typeName, fontSize = 12.sp, maxLines = 1) }
                                            )
                                        }
                                    }
                                }
                            }

                            if (isLoadingConfig || isLoadingVod || isLoadingDetail) {
                                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        Text(
                                            text = when {
                                                isLoadingConfig -> "正在拉取影视源配置..."
                                                isLoadingDetail -> "正在获取影片详情与播放线路..."
                                                else -> "正在加载片源..."
                                            },
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            val hasAnyData = (parsedConfig?.sites?.isNotEmpty() == true) || vodItems.isNotEmpty()
                            if (!hasAnyData) configError?.let { err ->
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "配置加载提示：$err",
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            vodMessage?.let { msg ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = msg,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }

                            val posterGridScrollConn = remember {
                                object : NestedScrollConnection {
                                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                        if (kotlin.math.abs(available.y) > 1f && (showTvSearchHistory || isTvSearchFocused)) {
                                            showTvSearchHistory = false
                                            tvHistoryExpanded = false
                                            focusManager.clearFocus()
                                        }
                                        return Offset.Zero
                                    }
                                }
                            }
                            LazyVerticalGrid(
                                columns = if (isTablet) GridCells.Adaptive(minSize = 136.dp) else GridCells.Fixed(3),
                                contentPadding = PaddingValues(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f).nestedScroll(posterGridScrollConn)
                            ) {
                                items(vodItems, key = { "${it.siteKey}_${it.vodId}_${it.vodName}" }) { item ->
                                    Card(
                                        onClick = { openVodItem(item) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    ) {
                                        Column {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(0.72f)
                                            ) {
                                                TvBoxPosterImage(
                                                    url = item.vodPic,
                                                    contentDescription = item.vodName,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (item.vodRemarks.isNotBlank()) {
                                                    Surface(
                                                        color = Color.Black.copy(alpha = 0.68f),
                                                        shape = RoundedCornerShape(topStart = 8.dp),
                                                        modifier = Modifier.align(Alignment.BottomEnd)
                                                    ) {
                                                        Text(
                                                            text = item.vodRemarks,
                                                            color = Color.White,
                                                            fontSize = 10.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = item.vodName,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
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
        }
    }

    LaunchedEffect(showEpisodeDownloadDialog) {
        if (showEpisodeDownloadDialog) {
            sharedExoPlayer.pause()
            localExoPlayer.pause()
        } else if (!userPaused && selectedDetail != null) {
            activeExoPlayer.playWhenReady = true
            activeExoPlayer.play()
        }
    }
    if (showDownloadNoticeDialog) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = {
                showDownloadNoticeDialog = false
                showEpisodeDownloadDialog = true
            }
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "以后不再提示",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable {
                                    TvBoxDownloadNoticePrefs.dismissForever(context)
                                    showDownloadNoticeDialog = false
                                    showEpisodeDownloadDialog = true
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "离线下载提示",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "因各站点可能存在限制，建议先下载 1 集并确认可以正常离线观看后，再下载更多剧集。\n\n若当前节点下载的剧集无法观看，请尝试更换其他节点进行下载。",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            showDownloadNoticeDialog = false
                            showEpisodeDownloadDialog = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        Text("我已知晓", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    if (showEpisodeDownloadDialog && selectedDetail != null) {
        val detail = selectedDetail!!
        val line = detail.playLines.getOrNull(currentLineIndex)
        if (line != null) {
            val resolvedDownloadSite = parsedConfig?.sites?.firstOrNull { it.key == detail.item.siteKey } ?: activeSite
            TvBoxEpisodeDownloadDialog(
                vodName = detail.item.vodName,
                site = resolvedDownloadSite,
                siteKey = detail.item.siteKey.ifBlank { resolvedDownloadSite?.key.orEmpty() },
                siteApi = detail.item.siteApi.ifBlank { resolvedDownloadSite?.effectiveApi.orEmpty() },
                vodId = detail.item.vodId,
                episodes = line.episodes,
                currentEpisodeIndex = currentEpisodeIndex,
                currentDanmakuComments = danmakuComments,
                repo = repo,
                danmakuMgr = danmakuMgr,
                downloadManager = dm,
                downloadThreads = tvDownloadThreads,
                showInGallery = tvShowInGallery,
                onDanmakuSaved = { danmakuCacheVersion++ },
                onDismiss = { showEpisodeDownloadDialog = false }
            )
        } else {
            showEpisodeDownloadDialog = false
        }
    }

    // ==================== 源与弹幕管理弹窗 ====================
    if (showSearchLogDialog) {
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = { showSearchLogDialog = false },
            title = { Text("搜索诊断日志", maxLines = 1) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(
                            text = searchLogText,
                            fontSize = 11.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            lineHeight = 15.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(searchLogText))
                        Toast.makeText(context, "已复制搜索日志", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("复制", maxLines = 1) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { searchLogText = repo.getSearchLogsText() }) {
                        Text("刷新", maxLines = 1)
                    }
                    TextButton(onClick = { showSearchLogDialog = false }) {
                        Text("关闭", maxLines = 1)
                    }
                }
            }
        )
    }

    if (showHomeCloudDriveDialog) {
        TvBoxCloudDriveLoginDialog(
            onDismiss = { showHomeCloudDriveDialog = false },
            onCredentialChanged = {
                repo.clearSpiderInstances()
            }
        )
    }

    if (showSettingsDialog) {
        TvBoxSettingsDialog(
            downloadManager = dm,
            onCloudDriveAuthUpdated = { repo.clearSpiderInstances() },
            subscriptions = subscriptions,
            activeSubId = activeSubId,
            danmakuSources = danmakuSources,
            activeDanmakuSourceId = activeDanmakuSourceId,
            searchThreads = tvSearchThreads,
            onSearchThreadsChange = { t ->
                tvSearchThreads = t
                repo.setSearchThreads(t)
            },
            downloadThreads = tvDownloadThreads,
            onDownloadThreadsChange = { t ->
                tvDownloadThreads = t
                repo.setDownloadThreads(t)
            },
            showDownloadedInGallery = tvShowInGallery,
            onShowDownloadedInGalleryChange = { show ->
                tvShowInGallery = show
                repo.setShowDownloadedInGallery(show)
            },
            onDismiss = { showSettingsDialog = false },
            onSelectSub = { sub ->
                repo.setActiveSubscriptionId(sub.id)
                activeSubId = sub.id
                showSettingsDialog = false
                loadSubscription(sub, preferFirstSite = true)
            },
            onAddSub = { name, url ->
                val created = repo.addSubscription(name, url)
                subscriptions = repo.getSubscriptions()
                                scope.launch {
                                    val merged = repo.syncMergedSitePoolInBackground(parsedConfig?.sites.orEmpty(), forceRefreshSubs = true)
                                    merged.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
                                }
                activeSubId = created.id
                loadSubscription(created, preferFirstSite = true)
            },
            onEditSub = { id, name, url ->
                repo.updateSubscription(id, name, url)
                subscriptions = repo.getSubscriptions()
                                scope.launch {
                                    val merged = repo.syncMergedSitePoolInBackground(parsedConfig?.sites.orEmpty(), forceRefreshSubs = true)
                                    merged.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
                                }
                if (activeSubId == id) {
                    subscriptions.firstOrNull { it.id == id }?.let { loadSubscription(it, preferFirstSite = true) }
                }
            },
            onDeleteSub = { id ->
                repo.deleteSubscription(id)
                subscriptions = repo.getSubscriptions()
                                scope.launch {
                                    val merged = repo.syncMergedSitePoolInBackground(parsedConfig?.sites.orEmpty(), forceRefreshSubs = true)
                                    merged.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
                                }
                activeSubId = repo.getActiveSubscriptionId()
            },
            onSelectDanmaku = { id ->
                danmakuMgr.setActiveSourceId(id)
                activeDanmakuSourceId = id
            },
            onAddDanmaku = { name, url ->
                val added = danmakuMgr.addCustomSource(name, url)
                danmakuSources = danmakuMgr.getSources()
                activeDanmakuSourceId = added.id
            },
            onEditDanmaku = { id, name, url ->
                danmakuMgr.updateCustomSource(id, name, url)
                danmakuSources = danmakuMgr.getSources()
            },
            onDeleteDanmaku = { id ->
                danmakuMgr.deleteCustomSource(id)
                danmakuSources = danmakuMgr.getSources()
                activeDanmakuSourceId = danmakuMgr.getActiveSourceId()
            },
            onReorderSubs = { orderedIds ->
                repo.saveSubscriptionOrder(orderedIds)
                subscriptions = repo.getSubscriptions()
                                scope.launch {
                                    val merged = repo.syncMergedSitePoolInBackground(parsedConfig?.sites.orEmpty(), forceRefreshSubs = true)
                                    merged.forEach { knownSitesByKey[it.key] = it; knownSitesByApi[it.effectiveApi] = it }
                                }
            },
            onReorderDanmaku = { orderedIds ->
                danmakuMgr.saveSourceOrder(orderedIds)
                danmakuSources = danmakuMgr.getSources()
            },
            organizeState = organizeState,
            onRefreshSub = { sub ->
                val res = repo.refreshSingleSubscription(sub)
                if (res.isSuccess) {
                    repo.loadMergedSitePool().forEach { s ->
                        knownSitesByKey[s.key] = s
                        knownSitesByApi[s.effectiveApi] = s
                    }
                    if (sub.id == activeSubId) {
                        loadSubscription(sub, preferFirstSite = false)
                    }
                }
                res
            },
            onRefreshAllSubs = {
                repo.startOrganizeAllSubscriptions(parsedConfig?.sites.orEmpty(), forceRestart = true)
            },
            onOpenOrganize = {
                if (!organizeState.isRunning && !organizeState.hasRun) {
                    repo.startOrganizeAllSubscriptions(parsedConfig?.sites.orEmpty())
                }
                showOrganizeDialog = true
            }
        )
    }

    browserFallbackItem?.let { fb ->
        AlertDialog(
            onDismissRequest = { browserFallbackItem = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(fb.vodName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Text(
                    "当前配置中未匹配到可直连播放的 HTTP/CMS 片源（部分纯 JAR 插件源暂不支持直接解析），可在内置浏览器中搜索在线观看并自动嗅探视频。",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(onClick = {
                    val q = URLEncoder.encode("${fb.vodName} 在线观看", "UTF-8")
                    browserFallbackItem = null
                    onOpenBrowser("https://www.bing.com/search?q=$q")
                }) {
                    Text("浏览器搜索观看")
                }
            },
            dismissButton = {
                TextButton(onClick = { browserFallbackItem = null }) {
                    Text("关闭")
                }
            }
        )
    }

    // ==================== 观看历史弹窗 ====================
    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("观看历史", fontWeight = FontWeight.Bold)
                    if (watchHistory.isNotEmpty()) {
                        TextButton(onClick = {
                            repo.clearWatchHistory()
                            watchHistory = emptyList()
                        }) {
                            Text("清空")
                        }
                    }
                }
            },
            text = {
                if (watchHistory.isEmpty()) {
                    Text("暂无观看记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .isolatedVerticalBounce()
                            .height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(watchHistory) { h ->
                            Surface(
                                onClick = {
                                    showHistoryDialog = false
                                    openVodItem(
                                        VodItem(
                                            vodId = h.vodId,
                                            vodName = h.vodName,
                                            vodPic = h.vodPic,
                                            siteKey = h.siteKey,
                                            siteName = h.siteName
                                        ),
                                        resumeLine = h.lineIndex,
                                        resumeEp = h.episodeIndex,
                                        resumePosMs = h.positionMs
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(h.vodName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${h.siteName} · ${h.episodeName}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text("关闭") }
            }
        )
    }

    // ==================== 手动搜索弹幕弹窗 ====================
    if (showDanmakuSearchDialog) {
        TvBoxDanmakuSearchDialog(
            initialKeyword = selectedDetail?.item?.vodName.orEmpty(),
            danmakuMgr = danmakuMgr,
            onDismiss = { showDanmakuSearchDialog = false },
            onPicked = { label, comments ->
                danmakuLabel = label
                danmakuComments = comments
                val curDetail = selectedDetail
                if (curDetail?.item?.siteKey == "__local__" && comments.isNotEmpty()) {
                    val ep = curDetail.playLines.getOrNull(currentLineIndex)?.episodes?.getOrNull(currentEpisodeIndex)
                    if (ep != null) {
                        val cleanVod = curDetail.item.vodName.replace(Regex("[\\/:*?\"<>|]"), "_").trim()
                        val cleanEp = ep.name.replace(Regex("[\\/:*?\"<>|]"), "_").trim()
                        val ext = ep.url.substringAfterLast('.', "mp4").substringBefore('?').lowercase().ifBlank { "mp4" }
                        danmakuMgr.saveLocalDanmaku("${cleanVod}_${cleanEp}.$ext", comments)
                        danmakuCacheVersion++
                    }
                }
                showDanmakuSearchDialog = false
                Toast.makeText(context, "已加载 ${comments.size} 条弹幕", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // ==================== 弹幕外观设置弹窗 ====================
    if (showDanmakuStyleDialog) {
        TvBoxDanmakuStyleDialog(
            settings = danmakuSettings,
            onChange = { updated ->
                danmakuSettings = updated
                danmakuMgr.saveSettings(updated)
            },
            onDismiss = { showDanmakuStyleDialog = false }
        )
    }
}

private val tvBoxSoftwareDecoderFlags = java.util.Collections.synchronizedMap(
    java.util.WeakHashMap<ExoPlayer, java.util.concurrent.atomic.AtomicBoolean>()
)

@kotlin.OptIn(UnstableApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TvBoxPlayerSection(
    exoPlayer: ExoPlayer,
    streamUrl: String,
    isSniffing: Boolean,
    initialSeekMs: Long,
    title: String,
    isFullscreen: Boolean,
    userPaused: Boolean = false,
    onUserPausedChange: (Boolean) -> Unit = {},
    forceNativePlayer: Boolean = false,
    onNativePlayerActivated: () -> Unit = {},
    danmakuComments: List<DanmakuComment>,
    danmakuSettings: DanmakuSettings,
    danmakuLabel: String,
    isLoadingDanmaku: Boolean,
    onToggleFullscreen: () -> Unit,
    onToggleDanmaku: () -> Unit,
    onOpenDanmakuSearch: () -> Unit,
    onOpenDanmakuStyle: () -> Unit,
    onOpenSourcePicker: () -> Unit = {},
    onOpenEpisodePicker: (() -> Unit)? = null,
    onOpenDownloadDialog: () -> Unit = {},
    onOpenDownloader: () -> Unit = {},
    onLocalErrorFallback: (() -> Unit)? = null,
    onNextEpisode: () -> Unit,
    onPositionUpdate: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()


    val isLocalMedia = streamUrl.startsWith("file://", ignoreCase = true) || streamUrl.startsWith("content://", ignoreCase = true)
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var playerError by remember { mutableStateOf<String?>(null) }

    var fillZoomMode by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var controlTick by remember { mutableIntStateOf(0) }

    var longPressSeekMode by remember { mutableIntStateOf(0) }
    var wasPlayingBeforeLongPress by remember { mutableStateOf(true) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapZone by remember { mutableIntStateOf(0) }
    var pendingSingleTapJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var adjustOverlayText by remember { mutableStateOf<String?>(null) }
    val audioManager = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager }

    LaunchedEffect(adjustOverlayText) {
        if (adjustOverlayText != null) {
            delay(750L)
            adjustOverlayText = null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val act = context as? android.app.Activity
            act?.window?.let { w ->
                w.attributes = w.attributes.apply {
                    screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }
    var seekOverlaySide by remember { mutableIntStateOf(0) }
    var seekOverlayAccumSec by remember { mutableIntStateOf(0) }
    var seekOverlayTick by remember { mutableIntStateOf(0) }
    var centerToastText by remember { mutableStateOf<String?>(null) }
    var centerToastTick by remember { mutableIntStateOf(0) }
    var isHorizontalDragging by remember { mutableStateOf(false) }
    var dragSeekTargetMs by remember { mutableLongStateOf(0L) }
    var isBarSeeking by remember { mutableStateOf(false) }
    var barSliderRatio by remember { mutableFloatStateOf(0f) }
    var seekHoldUntilMs by remember { mutableLongStateOf(0L) }
    var useNativeMediaPlayer by remember(streamUrl) { mutableStateOf(forceNativePlayer) }
    LaunchedEffect(forceNativePlayer) {
        if (forceNativePlayer) useNativeMediaPlayer = true
    }
    var nativeMediaPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var nativePrepared by remember { mutableStateOf(false) }
    var nativeVideoWidth by remember { mutableIntStateOf(0) }
    var nativeVideoHeight by remember { mutableIntStateOf(0) }
    var nativePendingSeekMs by remember { mutableLongStateOf(0L) }
    val latestOnPosUpdateImmediate by rememberUpdatedState(onPositionUpdate)
    val latestOnNativeActivated by rememberUpdatedState(onNativePlayerActivated)
    val speeds = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }
    fun doPlay() {
        if (useNativeMediaPlayer) {
            val mp = nativeMediaPlayer
            if (mp != null && nativePrepared) {
                runCatching { mp.start() }
                isPlaying = true
                isBuffering = false
            }
        } else {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        }
    }
    fun doPause() {
        val curPos = if (useNativeMediaPlayer) {
            val mp = nativeMediaPlayer
            if (mp != null && nativePrepared) runCatching { mp.currentPosition.toLong() }.getOrDefault(currentPosMs) else currentPosMs
        } else exoPlayer.currentPosition.coerceAtLeast(0L)
        if (curPos > 0L) latestOnPosUpdateImmediate(curPos)
        if (useNativeMediaPlayer) {
            val mp = nativeMediaPlayer
            if (mp != null && nativePrepared) {
                runCatching { if (mp.isPlaying) mp.pause() }
            }
            isPlaying = false
        } else {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        }
    }
    fun doSeekTo(ms: Long) {
        val safe = ms.coerceAtLeast(0L).let { if (durationMs > 0L) it.coerceAtMost(durationMs) else it }
        seekHoldUntilMs = System.currentTimeMillis() + 1_200L
        currentPosMs = safe
        if (durationMs > 0L) {
            barSliderRatio = (safe.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
        if (safe > 0L) latestOnPosUpdateImmediate(safe)
        if (useNativeMediaPlayer) {
            val mp = nativeMediaPlayer
            if (mp != null && nativePrepared) {
                runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        mp.seekTo(safe, android.media.MediaPlayer.SEEK_CLOSEST)
                    } else {
                        mp.seekTo(safe.toInt())
                    }
                }
            } else {
                nativePendingSeekMs = safe
            }
        } else {
            exoPlayer.seekTo(safe)
        }
    }
    fun doSetSpeed(spd: Float) {
        if (useNativeMediaPlayer) {
            val mp = nativeMediaPlayer
            if (mp != null && nativePrepared) {
                runCatching { mp.playbackParams = mp.playbackParams.setSpeed(spd) }
            }
        } else {
            exoPlayer.setPlaybackSpeed(spd)
        }
    }
    fun currentPlaybackPosMs(): Long = if (useNativeMediaPlayer) {
        val mp = nativeMediaPlayer
        if (mp != null && nativePrepared) runCatching { mp.currentPosition.toLong() }.getOrDefault(currentPosMs) else currentPosMs
    } else {
        exoPlayer.currentPosition
    }
    fun isCurrentlyPlaying(): Boolean = if (useNativeMediaPlayer) {
        val mp = nativeMediaPlayer
        mp != null && nativePrepared && runCatching { mp.isPlaying }.getOrDefault(false)
    } else {
        exoPlayer.isPlaying
    }

    LaunchedEffect(seekOverlayTick) {
        if (seekOverlaySide != 0) {
            delay(900L)
            seekOverlaySide = 0
            seekOverlayAccumSec = 0
        }
    }

    LaunchedEffect(centerToastTick) {
        if (centerToastText != null) {
            delay(850L)
            centerToastText = null
        }
    }

    LaunchedEffect(longPressSeekMode) {
        if (longPressSeekMode == -1) {
            while (longPressSeekMode == -1) {
                val target = (currentPlaybackPosMs() - 300L).coerceAtLeast(0L)
                doSeekTo(target)
                currentPosMs = target
                delay(100L)
            }
        }
    }

    fun handleTapGesture(tapX: Float, widthPx: Float) {
        val now = System.currentTimeMillis()
        val zone = when {
            tapX < widthPx / 3f -> -1
            tapX > widthPx * 2f / 3f -> 1
            else -> 0
        }
        if (now - lastTapTimeMs <= 320L && lastTapZone == zone) {
            pendingSingleTapJob?.cancel()
            pendingSingleTapJob = null
            lastTapTimeMs = now
            if (zone == 0) {
                if (isCurrentlyPlaying()) {
                    onUserPausedChange(true)
                    doPause()
                    centerToastText = "已暂停"
                } else {
                    onUserPausedChange(false)
                    doPlay()
                    centerToastText = "继续播放"
                }
                centerToastTick++
            } else {
                val cur = currentPlaybackPosMs()
                val maxPos = if (durationMs > 0L) durationMs else (cur + 10_000L)
                val targetMs = (cur + zone * 10_000L).coerceIn(0L, maxPos)
                doSeekTo(targetMs)
                currentPosMs = targetMs
                seekOverlayAccumSec = if (seekOverlaySide == zone) seekOverlayAccumSec + 10 else 10
                seekOverlaySide = zone
                seekOverlayTick++
            }
        } else {
            lastTapTimeMs = now
            lastTapZone = zone
            pendingSingleTapJob?.cancel()
            pendingSingleTapJob = scope.launch {
                delay(260L)
                showControls = !showControls
                if (showControls) controlTick++
            }
        }
    }

    val latestLocalFallback by rememberUpdatedState(onLocalErrorFallback)
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) isBuffering = false
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING && !exoPlayer.isPlaying
            }
            override fun onPlayerError(error: PlaybackException) {
                val isDecoderFailure = error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                    (error.message?.contains("Decoder failed", ignoreCase = true) == true) ||
                    (error.cause?.message?.contains("Decoder failed", ignoreCase = true) == true)
                val swFlag = tvBoxSoftwareDecoderFlags[exoPlayer]
                if (isDecoderFailure && swFlag != null && swFlag.compareAndSet(false, true)) {
                    playerError = null
                    isBuffering = true
                    val resumeMs = exoPlayer.currentPosition.coerceAtLeast(initialSeekMs)
                    exoPlayer.stop()
                    if (resumeMs > 0L) exoPlayer.seekTo(resumeMs)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = !userPaused
                    return
                }
                isBuffering = false
                if (isLocalMedia && !useNativeMediaPlayer) {
                    playerError = null
                    nativePendingSeekMs = currentPosMs.coerceAtLeast(initialSeekMs)
                    useNativeMediaPlayer = true
                    latestOnNativeActivated()
                    return
                }
                if (isLocalMedia && latestLocalFallback != null) {
                    playerError = null
                    latestLocalFallback?.invoke()
                    return
                }
                val causeMsg = error.cause?.message?.takeIf { it.isNotBlank() }
                val baseMsg = error.localizedMessage ?: "视频播放失败"
                playerError = if (causeMsg != null && !baseMsg.contains(causeMsg)) "$baseMsg ($causeMsg)" else baseMsg
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    val latestUserPaused by rememberUpdatedState(userPaused)
    val latestInitialSeekMs by rememberUpdatedState(initialSeekMs)
    val latestOnPosForDispose by rememberUpdatedState(onPositionUpdate)
    val lifecycleOwnerPlayer = LocalLifecycleOwner.current
    val latestOnUserPausedChange by rememberUpdatedState(onUserPausedChange)

    LaunchedEffect(streamUrl) {
        tvBoxSoftwareDecoderFlags[exoPlayer]?.set(false)
    }
    var prevUserPausedProp by remember { mutableStateOf(userPaused) }
    LaunchedEffect(userPaused) {
        if (prevUserPausedProp != userPaused) {
            prevUserPausedProp = userPaused
            if (streamUrl.isNotBlank()) {
                if (userPaused) {
                    doPause()
                } else {
                    doPlay()
                }
            }
        }
    }

    DisposableEffect(useNativeMediaPlayer, streamUrl) {
        if (!useNativeMediaPlayer || streamUrl.isBlank()) {
            onDispose { }
        } else {
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            isBuffering = true
            nativePrepared = false
            val resumeAtMs = if (nativePendingSeekMs > 0L) nativePendingSeekMs else currentPosMs.coerceAtLeast(initialSeekMs)
            val mp = android.media.MediaPlayer()
            nativeMediaPlayer = mp
            runCatching {
                mp.setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                mp.setDataSource(context, android.net.Uri.parse(streamUrl))
                mp.setOnVideoSizeChangedListener { _, w, h ->
                    if (w > 0 && h > 0) {
                        nativeVideoWidth = w
                        nativeVideoHeight = h
                    }
                }
                mp.setOnPreparedListener { preparedMp ->
                    nativePrepared = true
                    isBuffering = false
                    durationMs = runCatching { preparedMp.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
                    if (resumeAtMs > 0L) {
                        runCatching {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                preparedMp.seekTo(resumeAtMs, android.media.MediaPlayer.SEEK_CLOSEST)
                            } else {
                                preparedMp.seekTo(resumeAtMs.toInt())
                            }
                        }
                        currentPosMs = resumeAtMs
                    }
                    if (playbackSpeed != 1.0f) {
                        runCatching { preparedMp.playbackParams = preparedMp.playbackParams.setSpeed(playbackSpeed) }
                    }
                    if (!latestUserPaused) {
                        runCatching { preparedMp.start() }
                        isPlaying = true
                    }
                }
                mp.setOnCompletionListener {
                    isPlaying = false
                    isBuffering = false
                }
                mp.setOnErrorListener { _, _, _ ->
                    isBuffering = false
                    isPlaying = false
                    if (latestLocalFallback != null) {
                        latestLocalFallback?.invoke()
                    } else {
                        playerError = "本地视频播放失败"
                    }
                    true
                }
                mp.prepareAsync()
            }.onFailure {
                isBuffering = false
                if (latestLocalFallback != null) {
                    latestLocalFallback?.invoke()
                } else {
                    playerError = "本地视频打开失败"
                }
            }
            onDispose {
                val cur = if (nativePrepared) runCatching { mp.currentPosition.toLong() }.getOrDefault(currentPosMs) else currentPosMs
                if (cur > 0L) latestOnPosUpdateImmediate(cur)
                nativePrepared = false
                nativeMediaPlayer = null
                runCatching { mp.stop() }
                runCatching { mp.release() }
            }
        }
    }

    LaunchedEffect(exoPlayer, streamUrl, isLocalMedia) {
        playerError = null
        if (streamUrl.isNotBlank() && !useNativeMediaPlayer) {
            val currentUri = exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
            if (currentUri != streamUrl) {
                playbackSpeed = 1.0f
                longPressSeekMode = 0
                exoPlayer.setPlaybackSpeed(1.0f)
                exoPlayer.volume = 1.0f
                exoPlayer.setMediaItem(MediaItem.fromUri(android.net.Uri.parse(streamUrl)))
                exoPlayer.prepare()
                if (initialSeekMs > 0L) {
                    exoPlayer.seekTo(initialSeekMs)
                }
                exoPlayer.playWhenReady = !userPaused
                if (!userPaused) exoPlayer.play()
            } else if (!userPaused && !exoPlayer.isPlaying) {
                exoPlayer.playWhenReady = true
                exoPlayer.play()
            }
        }
    }

    val latestOnPositionUpdate by rememberUpdatedState(onPositionUpdate)
    DisposableEffect(lifecycleOwnerPlayer, streamUrl, isLocalMedia) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                val pos = currentPlaybackPosMs()
                if (pos > 0L) latestOnPositionUpdate(pos)
                latestOnUserPausedChange(true)
                runCatching {
                    if (useNativeMediaPlayer) {
                        nativeMediaPlayer?.let { if (nativePrepared && it.isPlaying) it.pause() }
                    } else {
                        exoPlayer.playWhenReady = false
                        exoPlayer.pause()
                    }
                }
                isPlaying = false
            }
        }
        lifecycleOwnerPlayer.lifecycle.addObserver(observer)
        onDispose {
            val pos = currentPlaybackPosMs()
            if (pos > 0L) latestOnPositionUpdate(pos)
            lifecycleOwnerPlayer.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(exoPlayer, streamUrl, isLocalMedia, useNativeMediaPlayer) {
        var lastSaved = 0L
        var localStallTicks = 0
        while (true) {
            if (useNativeMediaPlayer) {
                val mp = nativeMediaPlayer
                val holdActive = System.currentTimeMillis() < seekHoldUntilMs
                if (!isBarSeeking && !isHorizontalDragging && !holdActive && mp != null && nativePrepared) {
                    val pos = runCatching { mp.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(currentPosMs)
                    val dur = runCatching { mp.duration.toLong().coerceAtLeast(0L) }.getOrDefault(durationMs)
                    currentPosMs = pos
                    if (dur > 0L) durationMs = dur
                    barSliderRatio = if (durationMs > 0L) (pos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                }
                val npPlaying = mp != null && nativePrepared && runCatching { mp.isPlaying }.getOrDefault(false)
                isPlaying = npPlaying
                isBuffering = !nativePrepared
            } else {
                val holdActive = System.currentTimeMillis() < seekHoldUntilMs
                if (!isBarSeeking && !isHorizontalDragging && !holdActive) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val dur = exoPlayer.duration.coerceAtLeast(0L)
                    currentPosMs = pos
                    durationMs = dur
                    barSliderRatio = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                }
                if (!latestUserPaused && !exoPlayer.isPlaying && exoPlayer.playbackState == Player.STATE_READY && streamUrl.isNotBlank() && !isSniffing && !isBarSeeking && !isHorizontalDragging) {
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }
                isPlaying = exoPlayer.isPlaying
                isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING && !isPlaying
                if (isLocalMedia && isBuffering && !latestUserPaused && !isBarSeeking && !isHorizontalDragging && streamUrl.isNotBlank()) {
                    localStallTicks++
                    if (localStallTicks >= 12) {
                        localStallTicks = 0
                        nativePendingSeekMs = currentPosMs.coerceAtLeast(initialSeekMs)
                        useNativeMediaPlayer = true
                        latestOnNativeActivated()
                    }
                } else {
                    localStallTicks = 0
                }
            }
            if (isPlaying && currentPosMs - lastSaved > 8_000L) {
                lastSaved = currentPosMs
                onPositionUpdate(currentPosMs)
            }
            delay(200L)
        }
    }

    var fullscreenVideoScale by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(isFullscreen) {
        if (!isFullscreen) fullscreenVideoScale = 1f
    }

    LaunchedEffect(showControls, isPlaying, isBarSeeking, isHorizontalDragging, controlTick) {
        if (showControls && isPlaying && !isBarSeeking && !isHorizontalDragging) {
            delay(4_500L)
            showControls = false
        }
    }

    Box(
        modifier = modifier.background(Color.Black).clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        val activeResizeMode = if (fillZoomMode) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        } else {
            AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        if (useNativeMediaPlayer) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val boxW = maxWidth
                val boxH = maxHeight
                val videoRatio = if (nativeVideoWidth > 0 && nativeVideoHeight > 0) {
                    nativeVideoWidth.toFloat() / nativeVideoHeight.toFloat()
                } else {
                    16f / 9f
                }
                val boxRatio = if (boxH.value > 0f) boxW.value / boxH.value else 16f / 9f
                val videoModifier = if (fillZoomMode) {
                    if (videoRatio > boxRatio) {
                        Modifier.fillMaxHeight().aspectRatio(videoRatio)
                    } else {
                        Modifier.fillMaxWidth().aspectRatio(videoRatio)
                    }
                } else {
                    if (videoRatio > boxRatio) {
                        Modifier.fillMaxWidth().aspectRatio(videoRatio)
                    } else {
                        Modifier.fillMaxHeight().aspectRatio(videoRatio)
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        android.view.SurfaceView(ctx).apply {
                            keepScreenOn = true
                            holder.addCallback(object : android.view.SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                                    runCatching { nativeMediaPlayer?.setDisplay(holder) }
                                }
                                override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {}
                                override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
                                    runCatching { nativeMediaPlayer?.setDisplay(null) }
                                }
                            })
                        }
                    },
                    update = { sv ->
                        val mp = nativeMediaPlayer
                        if (sv.holder.surface.isValid && mp != null && sv.tag !== mp) {
                            sv.tag = mp
                            runCatching { mp.setDisplay(sv.holder) }
                        }
                    },
                    modifier = videoModifier.graphicsLayer {
                        val s = if (isFullscreen) fullscreenVideoScale else 1f
                        scaleX = s
                        scaleY = s
                    }
                )
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = activeResizeMode
                        keepScreenOn = true
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { pv ->
                    if (pv.player !== exoPlayer) pv.player = exoPlayer
                    if (pv.resizeMode != activeResizeMode) {
                        pv.resizeMode = activeResizeMode
                        pv.requestLayout()
                    }
                },
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val s = if (isFullscreen) fullscreenVideoScale else 1f
                    scaleX = s
                    scaleY = s
                }
            )
        }

        if (danmakuSettings.enabled && danmakuComments.isNotEmpty()) {
            TvBoxDanmakuOverlay(
                comments = danmakuComments,
                currentPositionMs = currentPosMs,
                settings = danmakuSettings,
                isPlaying = isPlaying && !isBuffering,
                playbackSpeed = if (longPressSeekMode > 0) 3.0f else if (longPressSeekMode < 0) -3.0f else playbackSpeed,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isSniffing || (streamUrl.isBlank() && playerError == null)) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    Text("正在解析播放地址...", color = Color.White, fontSize = 12.sp)
                }
            }
        }

        if (longPressSeekMode != 0) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isFullscreen) 46.dp else 14.dp)
            ) {
                Text(
                    text = if (longPressSeekMode < 0) "◀◀ 3x 快退中" else "▶▶ 3x 快进中",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        if (isHorizontalDragging) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.74f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = "${formatMs(dragSeekTargetMs)} / ${formatMs(durationMs)}",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        } else if (centerToastText != null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.70f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = centerToastText!!,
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
                    .padding(horizontal = if (isFullscreen) 44.dp else 16.dp)
            ) {
                Text(
                    text = if (seekOverlaySide < 0) "<< ${seekOverlayAccumSec}秒" else "${seekOverlayAccumSec}秒 >>",
                    color = Color.White,
                    fontSize = if (isFullscreen) 14.sp else 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        adjustOverlayText?.let { tip ->
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = tip,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        playerError?.let { err ->
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)), contentAlignment = Alignment.Center) {
                Text("播放出错：$err", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            }
        }

        val latestDurationMs by rememberUpdatedState(durationMs)
        val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)
        val latestDoPlay by rememberUpdatedState { doPlay() }
        val latestDoPause by rememberUpdatedState { doPause() }
        val latestDoSeekTo by rememberUpdatedState { ms: Long -> doSeekTo(ms) }
        val latestDoSetSpeed by rememberUpdatedState { spd: Float -> doSetSpeed(spd) }
        val latestCurrentPlaybackPosMs by rememberUpdatedState { currentPlaybackPosMs() }
        val latestIsCurrentlyPlaying by rememberUpdatedState { isCurrentlyPlaying() }
        val latestHandleTapGesture by rememberUpdatedState { x: Float, w: Float -> handleTapGesture(x, w) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(streamUrl, isLocalMedia, isFullscreen) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val boxW = size.width.toFloat().coerceAtLeast(1f)
                        val side = if (down.position.x < boxW / 2f) -1 else 1
                        val boxH = size.height.toFloat().coerceAtLeast(1f)
                        var longPressed = false
                        var movedHorizontally = false
                        var movedVertically = false
                        var isPinching = false
                        var totalDx = 0f
                        var totalDy = 0f
                        val startPosMs = latestCurrentPlaybackPosMs().coerceAtLeast(0L)
                        val act = context as? android.app.Activity
                        val startBrightness = act?.window?.attributes?.screenBrightness?.takeIf { it >= 0f }
                            ?: runCatching {
                                android.provider.Settings.System.getInt(
                                    context.contentResolver,
                                    android.provider.Settings.System.SCREEN_BRIGHTNESS
                                ) / 255f
                            }.getOrDefault(0.5f)
                        val maxVol = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val startVolRatio = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat()

                        val lpJob = scope.launch {
                            delay(350L)
                            if (!movedHorizontally && !movedVertically) {
                                longPressed = true
                                wasPlayingBeforeLongPress = latestIsCurrentlyPlaying()
                                longPressSeekMode = side
                                if (side > 0) {
                                    latestDoPlay()
                                    latestDoSetSpeed(3.0f)
                                } else {
                                    latestDoPause()
                                }
                            }
                        }

                        var gestureEndedNormally = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (isFullscreen && (pressedCount >= 2 || isPinching)) {
                                    if (!isPinching) {
                                        isPinching = true
                                        lpJob.cancel()
                                        isHorizontalDragging = false
                                    }
                                    if (pressedCount == 0) {
                                        adjustOverlayText = null
                                        break
                                    }
                                    val zoom = event.calculateZoom()
                                    if (kotlin.math.abs(zoom - 1f) > 0.002f) {
                                        fullscreenVideoScale = (fullscreenVideoScale * zoom).coerceIn(0.5f, 3.0f)
                                        adjustOverlayText = "画面 ${(fullscreenVideoScale * 100f).toInt()}%"
                                    }
                                    event.changes.forEach { it.consume() }
                                    continue
                                }
                                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) {
                                    gestureEndedNormally = true
                                    break
                                }
                                val delta = change.position - change.previousPosition
                                totalDx += delta.x
                                totalDy += delta.y
                                if (!longPressed && !movedHorizontally && !movedVertically) {
                                    if (kotlin.math.abs(totalDx) > 18f && kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy)) {
                                        movedHorizontally = true
                                        lpJob.cancel()
                                        isHorizontalDragging = true
                                    } else if (kotlin.math.abs(totalDy) > 20f && kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx)) {
                                        movedVertically = true
                                        lpJob.cancel()
                                    }
                                }
                                if (movedHorizontally) {
                                    change.consume()
                                    val dur = latestDurationMs
                                    val spanMs = if (dur > 0L) dur else 120_000L
                                    val deltaMs = ((totalDx / boxW) * spanMs * 0.65f).toLong()
                                    val maxPos = if (dur > 0L) dur else (startPosMs + 120_000L)
                                    dragSeekTargetMs = (startPosMs + deltaMs).coerceIn(0L, maxPos)
                                    currentPosMs = dragSeekTargetMs
                                    if (dur > 0L) {
                                        barSliderRatio = (dragSeekTargetMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                                    }
                                } else if (movedVertically) {
                                    change.consume()
                                    val ratioDelta = -totalDy / (boxH * 0.65f)
                                    if (side < 0) {
                                        val newBri = (startBrightness + ratioDelta).coerceIn(0.02f, 1.0f)
                                        act?.window?.let { w ->
                                            w.attributes = w.attributes.apply { screenBrightness = newBri }
                                        }
                                        adjustOverlayText = "亮度 ${(newBri * 100f).toInt()}%"
                                    } else {
                                        val newRatio = (startVolRatio + ratioDelta).coerceIn(0f, 1f)
                                        val targetVol = kotlin.math.round(newRatio * maxVol).toInt().coerceIn(0, maxVol)
                                        audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, targetVol, 0)
                                        adjustOverlayText = "音量 ${(newRatio * 100f).toInt()}%"
                                    }
                                }
                            }
                        } finally {
                            lpJob.cancel()
                            if (longPressed) {
                                longPressSeekMode = 0
                                latestDoSetSpeed(latestPlaybackSpeed)
                                if (wasPlayingBeforeLongPress) latestDoPlay() else latestDoPause()
                            } else if (movedHorizontally) {
                                latestDoSeekTo(dragSeekTargetMs)
                                currentPosMs = dragSeekTargetMs
                                isHorizontalDragging = false
                            } else if (isPinching) {
                                adjustOverlayText = null
                                if (fullscreenVideoScale in 0.96f..1.04f) {
                                    fullscreenVideoScale = 1f
                                }
                            } else if (gestureEndedNormally && !movedVertically) {
                                latestHandleTapGesture(down.position.x, boxW)
                            }
                        }
                    }
                }
        )

        if (showControls) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.62f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
                    .then(if (isFullscreen) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { controlTick++ }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isFullscreen) {
                            IconButton(
                                onClick = {
                                    controlTick++
                                    onToggleFullscreen()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "退出全屏",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(2.dp))
                        }
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { controlTick++; onOpenDanmakuSearch() }) {
                            Text(
                                text = when {
                                    isLoadingDanmaku -> "匹配弹幕中..."
                                    danmakuComments.isNotEmpty() -> "搜弹幕(${danmakuComments.size})"
                                    else -> "搜弹幕"
                                },
                                color = Color.White,
                                fontSize = 11.5.sp,
                                maxLines = 1
                            )
                        }
                        IconButton(onClick = { controlTick++; onToggleDanmaku() }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Subtitles,
                                contentDescription = "弹幕开关",
                                tint = if (danmakuSettings.enabled) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.5f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = { controlTick++; onOpenDanmakuStyle() }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Settings, contentDescription = "弹幕设置", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (!isSniffing && streamUrl.isNotBlank() && playerError == null && !isHorizontalDragging && centerToastText == null) {
                    IconButton(
                        onClick = {
                            controlTick++
                            if (isCurrentlyPlaying()) {
                                onUserPausedChange(true)
                                doPause()
                            } else {
                                onUserPausedChange(false)
                                doPlay()
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(if (isFullscreen) 56.dp else 42.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                    ) {
                        if (isBuffering && !isPlaying && !userPaused) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(if (isFullscreen) 26.dp else 20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "暂停" else "播放",
                                tint = Color.White,
                                modifier = Modifier.size(if (isFullscreen) 32.dp else 24.dp)
                            )
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { controlTick++ }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    if (durationMs > 0L) {
                        TvBoxSlimSeekBar(
                            value = barSliderRatio,
                            onValueChange = { frac ->
                                isBarSeeking = true
                                controlTick++
                                barSliderRatio = frac
                                currentPosMs = (frac * durationMs).toLong()
                            },
                            onValueChangeFinished = {
                                doSeekTo((barSliderRatio * durationMs).toLong())
                                isBarSeeking = false
                                controlTick++
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            IconButton(
                                onClick = {
                                    controlTick++
                                    if (isCurrentlyPlaying()) {
                                        onUserPausedChange(true)
                                        doPause()
                                    } else {
                                        onUserPausedChange(false)
                                        doPlay()
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "播放/暂停",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { controlTick++; onNextEpisode() }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "下一集", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Text(
                                text = "${formatMs(currentPosMs)}/${formatMs(durationMs)}",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!isLocalMedia) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .combinedClickable(
                                            onClick = {
                                                controlTick++
                                                onOpenDownloadDialog()
                                            },
                                            onLongClick = {
                                                controlTick++
                                                onOpenDownloader()
                                            }
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "下载集数（长按进入下载管理）",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            controlTick++
                                            onOpenSourcePicker()
                                        }
                                        .padding(horizontal = 6.dp)
                                ) {
                                    Text("换源", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        controlTick++
                                        fillZoomMode = !fillZoomMode
                                    }
                                    .padding(horizontal = 6.dp)
                            ) {
                                Text(if (fillZoomMode) "填充" else "适应", color = Color.White, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        controlTick++
                                        val nextIdx = (speeds.indexOf(playbackSpeed) + 1) % speeds.size
                                        val next = speeds[nextIdx]
                                        playbackSpeed = next
                                        exoPlayer.setPlaybackSpeed(next)
                                    }
                                    .padding(horizontal = 6.dp)
                            ) {
                                val speedLabel = if (playbackSpeed == 1.0f) "1x" else "${playbackSpeed}x"
                                Text(speedLabel, color = Color.White, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                            }
                            if (isFullscreen && onOpenEpisodePicker != null) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            controlTick++
                                            onOpenEpisodePicker()
                                        }
                                        .padding(horizontal = 6.dp)
                                ) {
                                    Text("选集", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
                            }
                            IconButton(onClick = { controlTick++; onToggleFullscreen() }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = "全屏切换",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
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
private fun TvBoxSlimSeekBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    var barWidthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .height(14.dp)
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
                .height(if (isDragging) 3.5.dp else 2.2.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.28f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(value.coerceIn(0f, 1f))
                .height(if (isDragging) 3.5.dp else 2.2.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF38BDF8))
        )
        val thumbSize = if (isDragging) 10.dp else 6.5.dp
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

@Composable
fun TvBoxDanmakuOverlay(
    comments: List<DanmakuComment>,
    currentPositionMs: Long,
    settings: DanmakuSettings,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    playbackSpeed: Float = 1.0f
) {
    val density = LocalDensity.current
    val latestPosMs by rememberUpdatedState(currentPositionMs)
    val latestSpeed by rememberUpdatedState(playbackSpeed)
    var smoothPosMs by remember { mutableLongStateOf(currentPositionMs) }

    LaunchedEffect(isPlaying, playbackSpeed < 0f) {
        if (!isPlaying && playbackSpeed >= 0f) {
            smoothPosMs = latestPosMs
            return@LaunchedEffect
        }
        var lastFrameMs = 0L
        var lastObservedPosMs = latestPosMs
        var staleFrames = 0
        smoothPosMs = latestPosMs
        while (isPlaying || latestSpeed < 0f) {
            withFrameMillis { frameMs ->
                if (lastFrameMs == 0L) {
                    lastFrameMs = frameMs
                } else {
                    val dt = (frameMs - lastFrameMs).coerceIn(0L, 100L)
                    lastFrameMs = frameMs
                    if (latestPosMs == lastObservedPosMs && latestSpeed >= 0f) {
                        staleFrames++
                    } else {
                        lastObservedPosMs = latestPosMs
                        staleFrames = 0
                    }
                    // 若播放器进度超过约 0.5 秒未实际推进，暂停弹幕插值，避免刚冒头又退回
                    if (staleFrames < 30 || latestSpeed < 0f) {
                        smoothPosMs = (smoothPosMs + (dt * latestSpeed).toLong()).coerceAtLeast(0L)
                    }
                    if (kotlin.math.abs(latestPosMs - smoothPosMs) > 650L) {
                        smoothPosMs = latestPosMs
                    }
                }
            }
        }
    }

    val fontPx = with(density) { settings.fontSizeSp.sp.toPx() }
    val lineHeightPx = with(density) { (settings.fontSizeSp + 8f).sp.toPx() }
    val textPaint = remember(fontPx, settings.opacity) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fontPx
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setShadowLayer(3.5f, 1.5f, 1.5f, android.graphics.Color.argb((215 * settings.opacity).toInt().coerceIn(0, 255), 0, 0, 0))
        }
    }
    val widthCache = remember(comments, fontPx) { HashMap<Int, Float>(comments.size.coerceAtLeast(16)) }
    var canvasWidthPx by remember { mutableFloatStateOf(0f) }
    var canvasHeightPx by remember { mutableFloatStateOf(0f) }

    val scrollDuration = 7.0f / settings.speedFactor.coerceAtLeast(0.1f)
    val fixedDuration = 4.0f
    val maxTracks = if (canvasHeightPx > 0f) ((canvasHeightPx * settings.areaFraction) / lineHeightPx).toInt().coerceAtLeast(2) else 8
    val halfTracks = (maxTracks / 2).coerceAtLeast(1)

    // 按时间顺序预先为每条弹幕分配固定轨道，播放或倍速滚动中绝不跳轨/串文字
    val assignedTracks = remember(comments, fontPx, scrollDuration, maxTracks, settings.preventOverlap, canvasWidthPx) {
        val tracks = IntArray(comments.size) { -1 }
        if (comments.isEmpty() || canvasWidthPx <= 0f) return@remember tracks
        val trackTailClearT = FloatArray(maxTracks) { Float.NEGATIVE_INFINITY }
        val trackExitT = FloatArray(maxTracks) { Float.NEGATIVE_INFINITY }
        val topFreeAt = FloatArray(halfTracks) { Float.NEGATIVE_INFINITY }
        val bottomFreeAt = FloatArray(halfTracks) { Float.NEGATIVE_INFINITY }

        for (i in comments.indices) {
            val c = comments[i]
            val tw = widthCache.getOrPut(i) { textPaint.measureText(c.text) }
            when (c.mode) {
                5 -> {
                    var chosen = -1
                    if (settings.preventOverlap) {
                        for (t in 0 until halfTracks) {
                            if (c.timeSec >= topFreeAt[t]) { chosen = t; break }
                        }
                    } else {
                        chosen = i % halfTracks
                    }
                    if (chosen >= 0) {
                        topFreeAt[chosen] = c.timeSec + fixedDuration
                        tracks[i] = chosen
                    }
                }
                4 -> {
                    var chosen = -1
                    if (settings.preventOverlap) {
                        for (t in 0 until halfTracks) {
                            if (c.timeSec >= bottomFreeAt[t]) { chosen = t; break }
                        }
                    } else {
                        chosen = i % halfTracks
                    }
                    if (chosen >= 0) {
                        bottomFreeAt[chosen] = c.timeSec + fixedDuration
                        tracks[i] = chosen
                    }
                }
                else -> {
                    val v = (canvasWidthPx + tw + 32f) / scrollDuration
                    val tailClearT = c.timeSec + (tw + 18f) / v
                    val exitT = c.timeSec + scrollDuration
                    var chosen = -1
                    if (settings.preventOverlap) {
                        for (t in 0 until maxTracks) {
                            if (c.timeSec >= trackTailClearT[t] && exitT >= trackExitT[t]) {
                                chosen = t
                                break
                            }
                        }
                    } else {
                        chosen = i % maxTracks
                    }
                    if (chosen >= 0) {
                        trackTailClearT[chosen] = tailClearT
                        trackExitT[chosen] = exitT
                        tracks[i] = chosen
                    }
                }
            }
        }
        tracks
    }

    // 已入场弹幕集合：保证每条已出现的弹幕必须完整飘出屏幕左侧（age > maxAge）才退场，绝不在半路被新弹幕挤掉
    val activeIndices = remember(comments, fontPx, scrollDuration, maxTracks, settings.preventOverlap, canvasWidthPx) {
        HashSet<Int>()
    }

    Canvas(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { sz ->
                canvasWidthPx = sz.width.toFloat()
                canvasHeightPx = sz.height.toFloat()
            }
    ) {
        if (size.width <= 0f || size.height <= 0f || comments.isEmpty()) return@Canvas
        val curSec = smoothPosMs / 1000f + settings.offsetSec
        val effectiveMaxCount = if (settings.maxCount > 0) settings.maxCount else (maxTracks * 3).coerceIn(12, 48)

        val minT = curSec - maxOf(scrollDuration, fixedDuration)
        var l = 0
        var r = comments.size
        while (l < r) {
            val m = (l + r) ushr 1
            if (comments[m].timeSec < minT) l = m + 1 else r = m
        }

        var hiL = l
        var hiR = comments.size
        while (hiL < hiR) {
            val m = (hiL + hiR) ushr 1
            if (comments[m].timeSec <= curSec + 0.1f) hiL = m + 1 else hiR = m
        }
        val endIdx = hiL - 1

        // 1. 清理已完整飘出左侧或被拖动进度跳过的弹幕
        val iter = activeIndices.iterator()
        while (iter.hasNext()) {
            val idx = iter.next()
            if (idx !in comments.indices || idx !in assignedTracks.indices || assignedTracks[idx] < 0) {
                iter.remove()
                continue
            }
            val c = comments[idx]
            val maxAge = if (c.mode == 4 || c.mode == 5) fixedDuration else scrollDuration
            val age = curSec - c.timeSec
            if (age !in 0f..maxAge) {
                iter.remove()
            }
        }

        // 2. 仅对新入场弹幕应用同屏上限，绝不中途淘汰已在屏幕上的弹幕
        if (endIdx >= l) {
            var i = endIdx
            while (i >= l && activeIndices.size < effectiveMaxCount) {
                if (i !in activeIndices && i in assignedTracks.indices && assignedTracks[i] >= 0) {
                    val c = comments[i]
                    val isFixed = (c.mode == 4 || c.mode == 5)
                    val entryWindow = if (isFixed) 0.8f else 0.45f
                    val age = curSec - c.timeSec
                    if (age in 0f..entryWindow) {
                        activeIndices.add(i)
                    }
                }
                i--
            }
        }

        if (activeIndices.isEmpty()) return@Canvas

        val nativeCanvas = drawContext.canvas.nativeCanvas
        val alphaInt = (255 * settings.opacity).toInt().coerceIn(0, 255)
        for (idx in activeIndices) {
            val track = assignedTracks[idx]
            val c = comments[idx]
            val age = curSec - c.timeSec
            val tw = widthCache.getOrPut(idx) { textPaint.measureText(c.text) }
            textPaint.color = (c.colorInt and 0x00FFFFFF) or (alphaInt shl 24)
            when (c.mode) {
                5 -> {
                    val x = (size.width - tw) * 0.5f
                    val y = track * lineHeightPx + fontPx + 8f
                    nativeCanvas.drawText(c.text, x, y, textPaint)
                }
                4 -> {
                    val x = (size.width - tw) * 0.5f
                    val y = size.height - track * lineHeightPx - 16f
                    nativeCanvas.drawText(c.text, x, y, textPaint)
                }
                else -> {
                    val progress = (age / scrollDuration).coerceIn(0f, 1f)
                    val x = size.width - progress * (size.width + tw + 32f)
                    val y = track * lineHeightPx + fontPx + 8f
                    nativeCanvas.drawText(c.text, x, y, textPaint)
                }
            }
        }
    }
}

@Composable
private fun TvBoxVodMetaCard(detail: VodDetail) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(detail.item.vodName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            val meta = listOf(detail.item.typeName, detail.item.vodYear, detail.item.vodArea, detail.item.vodRemarks)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            }
            if (detail.item.vodActor.isNotBlank()) {
                Text("主演：${detail.item.vodActor}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (detail.item.vodContent.isNotBlank()) {
                Text(detail.item.vodContent, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TvBoxEpisodeSelectorPane(
    detail: VodDetail,
    currentLineIndex: Int,
    currentEpisodeIndex: Int,
    onSelectLine: (Int) -> Unit,
    onSelectEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (detail.item.siteKey != "__local__") {
                Text("播放线路", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(detail.playLines) { idx, line ->
                        FilterChip(
                            selected = idx == currentLineIndex,
                            onClick = { onSelectLine(idx) },
                            label = { Text(line.flag, maxLines = 1) }
                        )
                    }
                }
            }
            val episodes = detail.playLines.getOrNull(currentLineIndex)?.episodes.orEmpty()
            Text("选集（共 ${episodes.size} 集）", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            TvBoxCollapsibleEpisodeGrid(
                episodes = episodes,
                currentEpisodeIndex = currentEpisodeIndex,
                darkOverlay = false,
                onSelectEpisode = onSelectEpisode
            )
        }
    }
}

@Composable
private fun TvBoxCollapsibleEpisodeGrid(
    episodes: List<VodEpisode>,
    currentEpisodeIndex: Int,
    darkOverlay: Boolean,
    onSelectEpisode: (Int) -> Unit
) {
    val groupSize = 50
    val activeGroup = (currentEpisodeIndex.coerceAtLeast(0)) / groupSize
    var expandedGroups by remember(episodes.size, currentEpisodeIndex) {
        mutableStateOf(setOf(activeGroup))
    }

    if (episodes.size <= groupSize) {
        TvBoxEpisodeRows(
            indexedEpisodes = episodes.withIndex().toList(),
            currentEpisodeIndex = currentEpisodeIndex,
            darkOverlay = darkOverlay,
            onSelectEpisode = onSelectEpisode
        )
        return
    }

    val totalGroups = (episodes.size + groupSize - 1) / groupSize
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        for (g in 0 until totalGroups) {
            val start = g * groupSize
            val end = minOf(start + groupSize, episodes.size)
            val isExpanded = expandedGroups.contains(g)
            val hasActive = currentEpisodeIndex in start until end
            Surface(
                onClick = {
                    expandedGroups = if (isExpanded) expandedGroups - g else expandedGroups + g
                },
                shape = RoundedCornerShape(10.dp),
                color = when {
                    darkOverlay && hasActive -> Color(0xFF2D6CE0).copy(alpha = 0.35f)
                    darkOverlay -> Color.White.copy(alpha = 0.12f)
                    hasActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "第 ${start + 1} - $end 集",
                        fontSize = 12.5.sp,
                        fontWeight = if (hasActive) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (darkOverlay) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isExpanded) "收起 ▲" else "展开 ▼",
                        fontSize = 11.5.sp,
                        color = if (darkOverlay) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isExpanded) {
                TvBoxEpisodeRows(
                    indexedEpisodes = episodes.withIndex().toList().subList(start, end),
                    currentEpisodeIndex = currentEpisodeIndex,
                    darkOverlay = darkOverlay,
                    onSelectEpisode = onSelectEpisode
                )
            }
        }
    }
}

@Composable
private fun TvBoxEpisodeRows(
    indexedEpisodes: List<IndexedValue<VodEpisode>>,
    currentEpisodeIndex: Int,
    darkOverlay: Boolean,
    onSelectEpisode: (Int) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        val chunked = indexedEpisodes.chunked(4)
        chunked.forEach { rowEps ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowEps.forEach { (eIdx, ep) ->
                    val selected = eIdx == currentEpisodeIndex
                    Surface(
                        onClick = { onSelectEpisode(eIdx) },
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            selected -> MaterialTheme.colorScheme.primary
                            darkOverlay -> Color.White.copy(alpha = 0.12f)
                            else -> MaterialTheme.colorScheme.surface
                        },
                        border = if (darkOverlay) null else BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = ep.name,
                            fontSize = 12.sp,
                            color = when {
                                selected -> MaterialTheme.colorScheme.onPrimary
                                darkOverlay -> Color.White
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                        )
                    }
                }
                repeat(4 - rowEps.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TvBoxSettingsDialog(
    downloadManager: BrowserDownloadManager,
    onCloudDriveAuthUpdated: () -> Unit = {},
    subscriptions: List<TvBoxSubscription>,
    activeSubId: String,
    danmakuSources: List<com.jaben.tools.data.DanmakuSource>,
    activeDanmakuSourceId: String,
    searchThreads: Int,
    onSearchThreadsChange: (Int) -> Unit,
    downloadThreads: Int,
    onDownloadThreadsChange: (Int) -> Unit,
    showDownloadedInGallery: Boolean = false,
    onShowDownloadedInGalleryChange: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    onSelectSub: (TvBoxSubscription) -> Unit,
    onAddSub: (String, String) -> Unit,
    onEditSub: (String, String, String) -> Unit,
    onDeleteSub: (String) -> Unit,
    onSelectDanmaku: (String) -> Unit,
    onAddDanmaku: (String, String) -> Unit,
    onEditDanmaku: (String, String, String) -> Unit,
    onDeleteDanmaku: (String) -> Unit,
    onReorderSubs: (List<String>) -> Unit,
    onReorderDanmaku: (List<String>) -> Unit,
    organizeState: com.jaben.tools.data.TvBoxOrganizeState = com.jaben.tools.data.TvBoxOrganizeState(),
    onRefreshSub: suspend (TvBoxSubscription) -> Result<Int> = { Result.success(0) },
    onRefreshAllSubs: () -> Unit = {},
    onOpenOrganize: () -> Unit = {}
) {
    var tab by remember { mutableIntStateOf(0) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var draftName by remember { mutableStateOf("") }
    var draftUrl by remember { mutableStateOf("") }
    var showCloudDriveLoginDialog by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    var cloudLoggedCount by remember { mutableIntStateOf(com.jaben.tools.data.TvBoxCloudDriveAuthManager.loggedInCount(ctx)) }
    val bdm = downloadManager
    var maxConcurrentDownloads by remember { mutableIntStateOf(bdm.getMaxConcurrentDownloads()) }
    val settingsScope = rememberCoroutineScope()
    val updatingSubIds = remember { mutableStateMapOf<String, Boolean>() }
    val subUpdateNotes = remember { mutableStateMapOf<String, String>() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .heightIn(min = 380.dp, max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "影视源与弹幕源管理",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
                    }
                }

                TabRow(
                    selectedTabIndex = tab,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("影视源 (${subscriptions.size})", maxLines = 1) })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("弹幕源 (${danmakuSources.size})", maxLines = 1) })
                    Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("通用设置", maxLines = 1) })
                }

                if (tab == 2) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            onClick = { showCloudDriveLoginDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text("网盘扫码登录", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                                    Text(
                                        text = "已登录 $cloudLoggedCount/4 个网盘（阿里 · 夸克 · UC · 百度）",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("多线程并发搜索", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                                    Text(
                                        text = "$searchThreads 线程",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "同时并发搜索多个影视站点，线程越高搜索越快（范围 1 ~ 64，默认 16）。",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Slider(
                                    value = searchThreads.toFloat(),
                                    onValueChange = { onSearchThreadsChange(it.roundToInt().coerceIn(1, 64)) },
                                    valueRange = 1f..64f
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { onSearchThreadsChange((searchThreads - 1).coerceIn(1, 64)) },
                                        enabled = searchThreads > 1
                                    ) { Text("-1") }
                                    TextButton(onClick = { onSearchThreadsChange(16) }) {
                                        Text("恢复默认 (16)")
                                    }
                                    OutlinedButton(
                                        onClick = { onSearchThreadsChange((searchThreads + 1).coerceIn(1, 64)) },
                                        enabled = searchThreads < 64
                                    ) { Text("+1") }
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("下载线程", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                                    Text(
                                        text = "$downloadThreads 线程",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "默认多线程并发下载影视分片与资源，线程越高下载越快（范围 1 ~ 16，默认 4）。",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Slider(
                                    value = downloadThreads.toFloat(),
                                    onValueChange = { onDownloadThreadsChange(it.roundToInt().coerceIn(1, 16)) },
                                    valueRange = 1f..16f
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { onDownloadThreadsChange((downloadThreads - 1).coerceIn(1, 16)) },
                                        enabled = downloadThreads > 1
                                    ) { Text("-1") }
                                    TextButton(onClick = { onDownloadThreadsChange(4) }) {
                                        Text("恢复默认 (4)")
                                    }
                                    OutlinedButton(
                                        onClick = { onDownloadThreadsChange((downloadThreads + 1).coerceIn(1, 16)) },
                                        enabled = downloadThreads < 16
                                    ) { Text("+1") }
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("同时最大下载数量", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                                    Text(
                                        text = "$maxConcurrentDownloads 个",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "控制同时下载的影视文件数量，超出部分自动排队（范围 1 ~ 8，默认 3）。",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Slider(
                                    value = maxConcurrentDownloads.toFloat(),
                                    onValueChange = {
                                        val v = it.roundToInt().coerceIn(1, 8)
                                        maxConcurrentDownloads = v
                                        bdm.setMaxConcurrentDownloads(v)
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
                                            bdm.setMaxConcurrentDownloads(v)
                                        },
                                        enabled = maxConcurrentDownloads > 1
                                    ) { Text("-1") }
                                    TextButton(onClick = {
                                        maxConcurrentDownloads = 3
                                        bdm.setMaxConcurrentDownloads(3)
                                    }) {
                                        Text("恢复默认 (3)")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val v = (maxConcurrentDownloads + 1).coerceIn(1, 8)
                                            maxConcurrentDownloads = v
                                            bdm.setMaxConcurrentDownloads(v)
                                        },
                                        enabled = maxConcurrentDownloads < 8
                                    ) { Text("+1") }
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("相册显示已下载视频", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, maxLines = 1)
                                    Text(
                                        text = "关闭时保存在应用私有目录，避免相册杂乱或误删（新下载生效）。",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = showDownloadedInGallery,
                                    onCheckedChange = onShowDownloadedInGalleryChange
                                )
                            }
                        }
                    }
                } else if (tab == 0) {
                    val subListState = rememberLazyListState()
                    val haptic = LocalHapticFeedback.current
                    var orderedSubs by remember(subscriptions) { mutableStateOf(subscriptions) }
                    var draggingSubId by remember { mutableStateOf<String?>(null) }
                    var dragSubOffsetY by remember { mutableStateOf(0f) }

                    LaunchedEffect(draggingSubId) {
                        val activeKey = draggingSubId ?: return@LaunchedEffect
                        while (draggingSubId == activeKey) {
                            val layoutInfo = subListState.layoutInfo
                            val curInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
                            if (curInfo != null) {
                                val vpStart = layoutInfo.viewportStartOffset.toFloat()
                                val vpEnd = layoutInfo.viewportEndOffset.toFloat()
                                val edgeZone = ((vpEnd - vpStart) * 0.18f).coerceIn(48f, 120f)
                                val visualTop = curInfo.offset.toFloat() + dragSubOffsetY
                                val visualBottom = visualTop + curInfo.size.toFloat()
                                val scrollDelta = when {
                                    visualBottom > vpEnd - edgeZone && subListState.canScrollForward -> {
                                        val ratio = ((visualBottom - (vpEnd - edgeZone)) / edgeZone).coerceIn(0.15f, 1f)
                                        14f * ratio
                                    }
                                    visualTop < vpStart + edgeZone && subListState.canScrollBackward -> {
                                        val ratio = ((vpStart + edgeZone - visualTop) / edgeZone).coerceIn(0.15f, 1f)
                                        -14f * ratio
                                    }
                                    else -> 0f
                                }
                                if (scrollDelta != 0f) {
                                    val consumed = subListState.scrollBy(scrollDelta)
                                    if (consumed != 0f) {
                                        val curIdx = orderedSubs.indexOfFirst { it.id == activeKey }
                                        if (curIdx >= 0) {
                                            dragSubOffsetY += consumed
                                            val step = curInfo.size.toFloat() + layoutInfo.mainAxisItemSpacing.toFloat()
                                            val firstVisIdx = subListState.firstVisibleItemIndex
                                            val firstVisOff = subListState.firstVisibleItemScrollOffset
                                            if (dragSubOffsetY > step * 0.55f && curIdx < orderedSubs.lastIndex) {
                                                val mutable = orderedSubs.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx + 1, moved)
                                                orderedSubs = mutable
                                                dragSubOffsetY -= step
                                                if (curIdx == 0 || curIdx + 1 == firstVisIdx) {
                                                    subListState.requestScrollToItem(firstVisIdx, firstVisOff)
                                                }
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (dragSubOffsetY < -step * 0.55f && curIdx > 0) {
                                                val mutable = orderedSubs.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx - 1, moved)
                                                orderedSubs = mutable
                                                dragSubOffsetY += step
                                                if (curIdx - 1 <= firstVisIdx) {
                                                    subListState.requestScrollToItem((curIdx - 1).coerceAtLeast(0), 0)
                                                }
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                }
                            }
                            kotlinx.coroutines.delay(16L)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "长按条目可拖动排序",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            if (organizeState.isRunning) {
                                Text(
                                    text = "全部更新中 ${organizeState.completedSteps}/${organizeState.totalSteps} · 已整合 ${organizeState.collectedSiteCount} 站",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (organizeState.hasRun) {
                                Text(
                                    text = "上次整理：共 ${organizeState.collectedSiteCount} 个可搜站点",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onOpenOrganize,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                if (organizeState.isRunning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(12.dp),
                                        strokeWidth = 1.6.dp
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("整理中", fontSize = 12.sp, maxLines = 1)
                                } else {
                                    Text("整理", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                            FilledTonalButton(
                                onClick = { onRefreshAllSubs() },
                            enabled = !organizeState.isRunning,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            if (organizeState.isRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.6.dp
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("更新中", fontSize = 12.sp, maxLines = 1)
                            } else {
                                Text("全部更新", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                        }
                    }
                    LazyColumn(
                        state = subListState,
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (draggingSubId == null) Modifier.isolatedVerticalBounce() else Modifier)
                            .pointerInput(Unit) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { offset ->
                                        val hit = subListState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                            offset.y >= info.offset && offset.y <= info.offset + info.size
                                        }
                                        val key = hit?.key as? String ?: return@detectDragGesturesAfterLongPress
                                        draggingSubId = key
                                        dragSubOffsetY = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, dragAmount ->
                                        val activeKey = draggingSubId ?: return@detectDragGesturesAfterLongPress
                                        change.consume()
                                        val curIdx = orderedSubs.indexOfFirst { it.id == activeKey }
                                        if (curIdx >= 0) {
                                            val minOff = if (curIdx == 0 && !subListState.canScrollBackward) 0f else Float.NEGATIVE_INFINITY
                                            val maxOff = if (curIdx == orderedSubs.lastIndex && !subListState.canScrollForward) 0f else Float.POSITIVE_INFINITY
                                            dragSubOffsetY = (dragSubOffsetY + dragAmount.y).coerceIn(minOff, maxOff)
                                            val layoutInfo = subListState.layoutInfo
                                            val curInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
                                            val itemH = (curInfo?.size ?: 140).toFloat()
                                            if (curInfo != null) {
                                                val vpMin = layoutInfo.viewportStartOffset.toFloat() - curInfo.offset.toFloat()
                                                val vpMax = (layoutInfo.viewportEndOffset.toFloat() - itemH) - curInfo.offset.toFloat()
                                                if (vpMin <= vpMax) {
                                                    dragSubOffsetY = dragSubOffsetY.coerceIn(vpMin, vpMax)
                                                }
                                            }
                                            val step = itemH + layoutInfo.mainAxisItemSpacing.toFloat()
                                            val firstVisIdx = subListState.firstVisibleItemIndex
                                            val firstVisOff = subListState.firstVisibleItemScrollOffset
                                            if (dragSubOffsetY > step * 0.55f && curIdx < orderedSubs.lastIndex) {
                                                val mutable = orderedSubs.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx + 1, moved)
                                                orderedSubs = mutable
                                                dragSubOffsetY = (dragSubOffsetY - step).coerceIn(
                                                    if (curIdx + 1 == 0 && !subListState.canScrollBackward) 0f else Float.NEGATIVE_INFINITY,
                                                    if (curIdx + 1 == mutable.lastIndex && !subListState.canScrollForward) 0f else Float.POSITIVE_INFINITY
                                                )
                                                if (curIdx == 0 && firstVisIdx == 0 && firstVisOff == 0) {
                                                    subListState.requestScrollToItem(0, 0)
                                                }
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (dragSubOffsetY < -step * 0.55f && curIdx > 0) {
                                                val mutable = orderedSubs.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx - 1, moved)
                                                orderedSubs = mutable
                                                dragSubOffsetY = (dragSubOffsetY + step).coerceIn(
                                                    if (curIdx - 1 == 0 && !subListState.canScrollBackward) 0f else Float.NEGATIVE_INFINITY,
                                                    if (curIdx - 1 == mutable.lastIndex && !subListState.canScrollForward) 0f else Float.POSITIVE_INFINITY
                                                )
                                                if (curIdx - 1 <= firstVisIdx) {
                                                    subListState.requestScrollToItem((curIdx - 1).coerceAtLeast(0), 0)
                                                }
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        if (draggingSubId != null) {
                                            draggingSubId = null
                                            dragSubOffsetY = 0f
                                            onReorderSubs(orderedSubs.map { it.id })
                                        }
                                    },
                                    onDragCancel = {
                                        if (draggingSubId != null) {
                                            draggingSubId = null
                                            dragSubOffsetY = 0f
                                            onReorderSubs(orderedSubs.map { it.id })
                                        }
                                    }
                                )
                            }
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(orderedSubs, key = { it.id }) { sub ->
                            val selected = sub.id == activeSubId
                            val isDragging = draggingSubId == sub.id
                            Surface(
                                onClick = { onSelectSub(sub) },
                                shape = RoundedCornerShape(12.dp),
                                shadowElevation = if (isDragging) 8.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (!isDragging) Modifier.animateItem() else Modifier)
                                    .zIndex(if (isDragging) 100f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragSubOffsetY else 0f
                                        if (isDragging) {
                                            scaleX = 1.02f
                                            scaleY = 1.02f
                                            alpha = 0.96f
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sub.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(sub.url, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        subUpdateNotes[sub.id]?.let { note ->
                                            Text(
                                                text = note,
                                                fontSize = 11.sp,
                                                color = if (note.contains("失败")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    val isRowUpdating = updatingSubIds[sub.id] == true
                                    TextButton(
                                        onClick = {
                                            if (isRowUpdating) return@TextButton
                                            updatingSubIds[sub.id] = true
                                            subUpdateNotes[sub.id] = "正在更新..."
                                            settingsScope.launch {
                                                val res = onRefreshSub(sub)
                                                updatingSubIds[sub.id] = false
                                                subUpdateNotes[sub.id] = res.fold(
                                                    onSuccess = { cnt -> "已更新 · ${cnt} 站" },
                                                    onFailure = { "更新失败，请检查地址或网络" }
                                                )
                                            }
                                        },
                                        enabled = !isRowUpdating,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        if (isRowUpdating) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(12.dp),
                                                strokeWidth = 1.6.dp
                                            )
                                        } else {
                                            Text("更新", fontSize = 12.sp, maxLines = 1)
                                        }
                                    }
                                    if (!sub.isPreset) {
                                        IconButton(
                                            onClick = {
                                                editingId = sub.id
                                                draftName = sub.name
                                                draftUrl = sub.url
                                                showEditorDialog = true
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "编辑", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { onDeleteSub(sub.id) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "删除", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val dmListState = rememberLazyListState()
                    val haptic = LocalHapticFeedback.current
                    var orderedDm by remember(danmakuSources) { mutableStateOf(danmakuSources) }
                    var draggingDmId by remember { mutableStateOf<String?>(null) }
                    var dragDmOffsetY by remember { mutableStateOf(0f) }

                    LaunchedEffect(draggingDmId) {
                        val activeKey = draggingDmId ?: return@LaunchedEffect
                        while (draggingDmId == activeKey) {
                            val layoutInfo = dmListState.layoutInfo
                            val curInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
                            if (curInfo != null) {
                                val vpStart = layoutInfo.viewportStartOffset.toFloat()
                                val vpEnd = layoutInfo.viewportEndOffset.toFloat()
                                val edgeZone = ((vpEnd - vpStart) * 0.18f).coerceIn(48f, 120f)
                                val visualTop = curInfo.offset.toFloat() + dragDmOffsetY
                                val visualBottom = visualTop + curInfo.size.toFloat()
                                val scrollDelta = when {
                                    visualBottom > vpEnd - edgeZone && dmListState.canScrollForward -> {
                                        val ratio = ((visualBottom - (vpEnd - edgeZone)) / edgeZone).coerceIn(0.15f, 1f)
                                        14f * ratio
                                    }
                                    visualTop < vpStart + edgeZone && dmListState.canScrollBackward -> {
                                        val ratio = ((vpStart + edgeZone - visualTop) / edgeZone).coerceIn(0.15f, 1f)
                                        -14f * ratio
                                    }
                                    else -> 0f
                                }
                                if (scrollDelta != 0f) {
                                    val consumed = dmListState.scrollBy(scrollDelta)
                                    if (consumed != 0f) {
                                        val curIdx = orderedDm.indexOfFirst { it.id == activeKey }
                                        if (curIdx >= 0) {
                                            dragDmOffsetY += consumed
                                            val step = curInfo.size.toFloat() + layoutInfo.mainAxisItemSpacing.toFloat()
                                            val firstVisIdx = dmListState.firstVisibleItemIndex
                                            val firstVisOff = dmListState.firstVisibleItemScrollOffset
                                            if (dragDmOffsetY > step * 0.55f && curIdx < orderedDm.lastIndex) {
                                                val mutable = orderedDm.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx + 1, moved)
                                                orderedDm = mutable
                                                dragDmOffsetY -= step
                                                if (curIdx == 0 || curIdx + 1 == firstVisIdx) {
                                                    dmListState.requestScrollToItem(firstVisIdx, firstVisOff)
                                                }
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (dragDmOffsetY < -step * 0.55f && curIdx > 0) {
                                                val mutable = orderedDm.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx - 1, moved)
                                                orderedDm = mutable
                                                dragDmOffsetY += step
                                                if (curIdx - 1 <= firstVisIdx) {
                                                    dmListState.requestScrollToItem((curIdx - 1).coerceAtLeast(0), 0)
                                                }
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                }
                            }
                            kotlinx.coroutines.delay(16L)
                        }
                    }
                    Text(
                        text = "长按条目可拖动排序",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        state = dmListState,
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (draggingDmId == null) Modifier.isolatedVerticalBounce() else Modifier)
                            .pointerInput(Unit) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { offset ->
                                        val hit = dmListState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                            offset.y >= info.offset && offset.y <= info.offset + info.size
                                        }
                                        val key = hit?.key as? String ?: return@detectDragGesturesAfterLongPress
                                        draggingDmId = key
                                        dragDmOffsetY = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, dragAmount ->
                                        val activeKey = draggingDmId ?: return@detectDragGesturesAfterLongPress
                                        change.consume()
                                        val curIdx = orderedDm.indexOfFirst { it.id == activeKey }
                                        if (curIdx >= 0) {
                                            val minOff = if (curIdx == 0 && !dmListState.canScrollBackward) 0f else Float.NEGATIVE_INFINITY
                                            val maxOff = if (curIdx == orderedDm.lastIndex && !dmListState.canScrollForward) 0f else Float.POSITIVE_INFINITY
                                            dragDmOffsetY = (dragDmOffsetY + dragAmount.y).coerceIn(minOff, maxOff)
                                            val layoutInfo = dmListState.layoutInfo
                                            val curInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
                                            val itemH = (curInfo?.size ?: 140).toFloat()
                                            if (curInfo != null) {
                                                val vpMin = layoutInfo.viewportStartOffset.toFloat() - curInfo.offset.toFloat()
                                                val vpMax = (layoutInfo.viewportEndOffset.toFloat() - itemH) - curInfo.offset.toFloat()
                                                if (vpMin <= vpMax) {
                                                    dragDmOffsetY = dragDmOffsetY.coerceIn(vpMin, vpMax)
                                                }
                                            }
                                            val step = itemH + layoutInfo.mainAxisItemSpacing.toFloat()
                                            val firstVisIdx = dmListState.firstVisibleItemIndex
                                            val firstVisOff = dmListState.firstVisibleItemScrollOffset
                                            if (dragDmOffsetY > step * 0.55f && curIdx < orderedDm.lastIndex) {
                                                val mutable = orderedDm.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx + 1, moved)
                                                orderedDm = mutable
                                                dragDmOffsetY = (dragDmOffsetY - step).coerceIn(
                                                    if (curIdx + 1 == 0 && !dmListState.canScrollBackward) 0f else Float.NEGATIVE_INFINITY,
                                                    if (curIdx + 1 == mutable.lastIndex && !dmListState.canScrollForward) 0f else Float.POSITIVE_INFINITY
                                                )
                                                if (curIdx == 0 && firstVisIdx == 0 && firstVisOff == 0) {
                                                    dmListState.requestScrollToItem(0, 0)
                                                }
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (dragDmOffsetY < -step * 0.55f && curIdx > 0) {
                                                val mutable = orderedDm.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx - 1, moved)
                                                orderedDm = mutable
                                                dragDmOffsetY = (dragDmOffsetY + step).coerceIn(
                                                    if (curIdx - 1 == 0 && !dmListState.canScrollBackward) 0f else Float.NEGATIVE_INFINITY,
                                                    if (curIdx - 1 == mutable.lastIndex && !dmListState.canScrollForward) 0f else Float.POSITIVE_INFINITY
                                                )
                                                if (curIdx - 1 <= firstVisIdx) {
                                                    dmListState.requestScrollToItem((curIdx - 1).coerceAtLeast(0), 0)
                                                }
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        if (draggingDmId != null) {
                                            draggingDmId = null
                                            dragDmOffsetY = 0f
                                            onReorderDanmaku(orderedDm.map { it.id })
                                        }
                                    },
                                    onDragCancel = {
                                        if (draggingDmId != null) {
                                            draggingDmId = null
                                            dragDmOffsetY = 0f
                                            onReorderDanmaku(orderedDm.map { it.id })
                                        }
                                    }
                                )
                            }
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(orderedDm, key = { it.id }) { src ->
                            val selected = src.id == activeDanmakuSourceId
                            val isDragging = draggingDmId == src.id
                            Surface(
                                onClick = { onSelectDanmaku(src.id) },
                                shape = RoundedCornerShape(12.dp),
                                shadowElevation = if (isDragging) 8.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (!isDragging) Modifier.animateItem() else Modifier)
                                    .zIndex(if (isDragging) 100f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragDmOffsetY else 0f
                                        if (isDragging) {
                                            scaleX = 1.02f
                                            scaleY = 1.02f
                                            alpha = 0.96f
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (src.isBuiltinHidden) {
                                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                            }
                                            Text(src.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (!src.isBuiltinHidden) {
                                            Text(
                                                text = src.url,
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (!src.isBuiltinHidden) {
                                        IconButton(
                                            onClick = {
                                                editingId = src.id
                                                draftName = src.name
                                                draftUrl = src.url
                                                showEditorDialog = true
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "编辑", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { onDeleteDanmaku(src.id) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "删除", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tab != 2) {
                    FilledTonalButton(
                        onClick = {
                            editingId = null
                            draftName = ""
                            draftUrl = ""
                            showEditorDialog = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (tab == 0) "添加影视源" else "添加弹幕源", maxLines = 1)
                    }
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(if (tab == 2) 1f else 0.7f)
                ) {
                    Text("完成", maxLines = 1)
                }
            }
        }
    }

    if (showEditorDialog) {
        val isEdit = editingId != null
        AlertDialog(
            onDismissRequest = { showEditorDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = if (tab == 0) (if (isEdit) "编辑影视源" else "添加影视源") else (if (isEdit) "编辑弹幕源" else "添加弹幕源"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text(if (tab == 0) "影视源名称（可选）" else "弹幕源名称（可选）", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftUrl,
                        onValueChange = { draftUrl = it },
                        label = { Text(if (tab == 0) "TVBox 配置接口 URL" else "LogVar 弹幕接口 URL", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (draftUrl.isNotBlank()) {
                            val eid = editingId
                            if (tab == 0) {
                                if (eid != null) onEditSub(eid, draftName, draftUrl) else onAddSub(draftName, draftUrl)
                            } else {
                                if (eid != null) onEditDanmaku(eid, draftName, draftUrl) else onAddDanmaku(draftName, draftUrl)
                            }
                            showEditorDialog = false
                        }
                    },
                    enabled = draftUrl.isNotBlank()
                ) {
                    Text(if (isEdit) "保存" else "添加")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditorDialog = false }) { Text("取消") }
            }
        )
    }

    if (showCloudDriveLoginDialog) {
        TvBoxCloudDriveLoginDialog(
            onDismiss = {
                cloudLoggedCount = com.jaben.tools.data.TvBoxCloudDriveAuthManager.loggedInCount(ctx)
                showCloudDriveLoginDialog = false
            },
            onCredentialChanged = {
                cloudLoggedCount = com.jaben.tools.data.TvBoxCloudDriveAuthManager.loggedInCount(ctx)
                onCloudDriveAuthUpdated()
            }
        )
    }
}

@Composable
private fun TvBoxCloudDriveLoginDialog(
    onDismiss: () -> Unit,
    onCredentialChanged: () -> Unit
) {
    val context = LocalContext.current
    var selectedDrive by remember { mutableStateOf(com.jaben.tools.data.CloudDriveType.ALI) }
    var session by remember { mutableStateOf<com.jaben.tools.data.CloudDriveQrSession?>(null) }
    var qrBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var statusText by remember { mutableStateOf("正在获取登录二维码...") }
    var isLoadingQr by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var isLoggedIn by remember { mutableStateOf(com.jaben.tools.data.TvBoxCloudDriveAuthManager.isLoggedIn(context, selectedDrive)) }
    var showManualInput by remember { mutableStateOf(false) }
    var manualDraft by remember { mutableStateOf("") }

    LaunchedEffect(selectedDrive, refreshTrigger) {
        isLoggedIn = com.jaben.tools.data.TvBoxCloudDriveAuthManager.isLoggedIn(context, selectedDrive)
        manualDraft = com.jaben.tools.data.TvBoxCloudDriveAuthManager.getCredential(context, selectedDrive)
        isLoadingQr = true
        qrBitmap = null
        session = null
        statusText = "正在获取${selectedDrive.displayName}二维码..."
        val res = com.jaben.tools.data.TvBoxCloudDriveAuthManager.generateQrSession(selectedDrive)
        isLoadingQr = false
        if (res.isSuccess) {
            val s = res.getOrThrow()
            session = s
            qrBitmap = com.jaben.tools.tools.qr.QrCodeHelper.generateStyledQrBitmap(content = s.qrContent, sizePx = 560)
            statusText = selectedDrive.appHint
        } else {
            statusText = "获取二维码失败：${res.exceptionOrNull()?.message ?: "请检查网络"}"
        }
    }

    LaunchedEffect(session) {
        val activeSession = session ?: return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(2000L)
            when (val poll = com.jaben.tools.data.TvBoxCloudDriveAuthManager.pollQrStatus(activeSession)) {
                is com.jaben.tools.data.CloudDrivePollResult.Waiting -> Unit
                is com.jaben.tools.data.CloudDrivePollResult.Scanned -> {
                    statusText = "已扫码，请在手机上点击确认登录"
                }
                is com.jaben.tools.data.CloudDrivePollResult.Expired -> {
                    statusText = "二维码已过期，请点击下方「刷新二维码」"
                    break
                }
                is com.jaben.tools.data.CloudDrivePollResult.Success -> {
                    com.jaben.tools.data.TvBoxCloudDriveAuthManager.saveCredential(context, activeSession.drive, poll.credential)
                    isLoggedIn = true
                    manualDraft = poll.credential
                    statusText = "${activeSession.drive.displayName}登录成功！已自动保存凭证"
                    onCredentialChanged()
                    Toast.makeText(context, "${activeSession.drive.displayName}登录成功", Toast.LENGTH_SHORT).show()
                    break
                }
                is com.jaben.tools.data.CloudDrivePollResult.Error -> {
                    statusText = poll.message
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("网盘扫码登录", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (isLoggedIn) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF22C55E).copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "已登录",
                            fontSize = 11.sp,
                            color = Color(0xFF16A34A),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.jaben.tools.data.CloudDriveType.entries.forEach { drive ->
                        val active = selectedDrive == drive
                        val logged = com.jaben.tools.data.TvBoxCloudDriveAuthManager.isLoggedIn(context, drive)
                        FilterChip(
                            selected = active,
                            onClick = { selectedDrive = drive },
                            label = {
                                Text(
                                    text = if (logged) "✓ ${drive.displayName}" else drive.displayName,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(210.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (isLoadingQr) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                        } else if (qrBitmap != null) {
                            androidx.compose.foundation.Image(
                                bitmap = qrBitmap!!.asImageBitmap(),
                                contentDescription = selectedDrive.displayName,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp)
                            )
                        } else {
                            Text("暂无二维码", color = Color.Gray, fontSize = 13.sp)
                        }
                    }
                }

                Text(
                    text = statusText,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { refreshTrigger++ },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("刷新二维码", fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                    }
                    if (isLoggedIn) {
                        OutlinedButton(
                            onClick = {
                                com.jaben.tools.data.TvBoxCloudDriveAuthManager.clearCredential(context, selectedDrive)
                                isLoggedIn = false
                                manualDraft = ""
                                onCredentialChanged()
                                Toast.makeText(context, "已清除${selectedDrive.displayName}登录凭证", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("清除凭证", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                        }
                    }
                }

                TextButton(onClick = { showManualInput = !showManualInput }) {
                    Text(if (showManualInput) "收起手动输入" else "手动粘贴 Token / Cookie", fontSize = 12.sp)
                }

                if (showManualInput) {
                    OutlinedTextField(
                        value = manualDraft,
                        onValueChange = { manualDraft = it },
                        label = { Text("${selectedDrive.displayName} Token / Cookie") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            com.jaben.tools.data.TvBoxCloudDriveAuthManager.saveCredential(context, selectedDrive, manualDraft)
                            isLoggedIn = manualDraft.isNotBlank()
                            onCredentialChanged()
                            Toast.makeText(context, "已保存${selectedDrive.displayName}凭证", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("保存凭证", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        }
    )
}

@Composable
fun TvBoxDanmakuSearchDialog(
    initialKeyword: String,
    danmakuMgr: TvBoxDanmakuManager,
    onDismiss: () -> Unit,
    onPicked: (String, List<DanmakuComment>) -> Unit
) {
    val scope = rememberCoroutineScope()
    var keyword by remember { mutableStateOf(initialKeyword) }
    var animes by remember { mutableStateOf<List<DanmakuAnimeResult>>(emptyList()) }
    var selectedAnime by remember { mutableStateOf<DanmakuAnimeResult?>(null) }
    var episodes by remember { mutableStateOf<List<DanmakuEpisodeResult>>(emptyList()) }
    var isBusy by remember { mutableStateOf(false) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (keyword.isNotBlank()) {
            isBusy = true
            animes = runCatching { danmakuMgr.searchAnime(keyword) }.getOrDefault(emptyList())
            isBusy = false
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "手动搜索弹幕",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        label = { Text("输入剧名", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(onClick = {
                        scope.launch {
                            isBusy = true; errMsg = null; selectedAnime = null; episodes = emptyList()
                            val res = runCatching { danmakuMgr.searchAnime(keyword) }
                            if (res.isSuccess) animes = res.getOrThrow() else errMsg = res.exceptionOrNull()?.message
                            isBusy = false
                        }
                    }) { Text("搜索", maxLines = 1) }
                }

                if (isBusy) {
                    Box(modifier = Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                }
                errMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }

                if (selectedAnime != null) {
                    TextButton(
                        onClick = { selectedAnime = null; episodes = emptyList() },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text("← 返回剧集列表 (${selectedAnime!!.title})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().isolatedVerticalBounce().weight(1f, fill = false).heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(episodes) { ep ->
                            Surface(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        val res = runCatching { danmakuMgr.fetchCommentsByEpisodeId(ep.episodeId) }
                                        isBusy = false
                                        if (res.isSuccess) {
                                            onPicked("${selectedAnime!!.title} · ${ep.episodeTitle}", res.getOrThrow())
                                        } else {
                                            errMsg = res.exceptionOrNull()?.message
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(ep.episodeTitle, fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().isolatedVerticalBounce().weight(1f, fill = false).heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(animes) { a ->
                            Surface(
                                onClick = {
                                    selectedAnime = a
                                    scope.launch {
                                        isBusy = true
                                        val res = runCatching { danmakuMgr.getEpisodes(a.animeId) }
                                        isBusy = false
                                        if (res.isSuccess) episodes = res.getOrThrow() else errMsg = res.exceptionOrNull()?.message
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(a.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (a.typeDesc.isNotBlank() || a.episodeCount > 0) {
                                        Text("${a.typeDesc} · ${a.episodeCount} 集", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@Composable
private fun TvBoxDanmakuStyleDialog(
    settings: DanmakuSettings,
    onChange: (DanmakuSettings) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("弹幕显示设置", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("完成") }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .isolatedVerticalBounce()
                                .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("开启弹幕", fontSize = 13.5.sp)
                        Switch(checked = settings.enabled, onCheckedChange = { onChange(settings.copy(enabled = it)) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("弹幕防遮挡", fontSize = 13.5.sp)
                        Switch(checked = settings.preventOverlap, onCheckedChange = { onChange(settings.copy(preventOverlap = it)) })
                    }
                    Text("同屏弹幕数量：${if (settings.maxCount <= 0) "自动优化" else "${settings.maxCount} 条"}", fontSize = 12.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "自动", 15 to "15条", 30 to "30条", 50 to "50条", 80 to "80条").forEach { (cnt, lbl) ->
                            FilterChip(
                                selected = settings.maxCount == cnt,
                                onClick = { onChange(settings.copy(maxCount = cnt)) },
                                label = { Text(lbl, fontSize = 11.5.sp, maxLines = 1) }
                            )
                        }
                    }
                    Text("透明度：${(settings.opacity * 100).roundToInt()}%", fontSize = 12.sp)
                    Slider(value = settings.opacity, onValueChange = { onChange(settings.copy(opacity = it)) }, valueRange = 0.2f..1.0f)

                    Text("字号：${settings.fontSizeSp.roundToInt()}sp", fontSize = 12.sp)
                    Slider(value = settings.fontSizeSp, onValueChange = { onChange(settings.copy(fontSizeSp = it)) }, valueRange = 12f..24f)

                    Text("显示区域：${(settings.areaFraction * 100).roundToInt()}%", fontSize = 12.sp)
                    Slider(value = settings.areaFraction, onValueChange = { onChange(settings.copy(areaFraction = it)) }, valueRange = 0.25f..1.0f)

                    Text("弹幕速度：${String.format(Locale.US, "%.1fx", settings.speedFactor)}", fontSize = 12.sp)
                    Slider(
                        value = settings.speedFactor,
                        onValueChange = {
                            val stepped = ((it * 10f).roundToInt() / 10f).coerceIn(0.1f, 2.0f)
                            onChange(settings.copy(speedFactor = stepped))
                        },
                        valueRange = 0.1f..2.0f,
                        steps = 18
                    )

                    Text("时间偏移：${String.format(Locale.US, "%+.1fs", settings.offsetSec)}", fontSize = 12.sp)
                    Slider(value = settings.offsetSec, onValueChange = { onChange(settings.copy(offsetSec = it)) }, valueRange = -15f..15f)
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}


@Composable
private fun TvBoxEpisodeDownloadDialog(
    vodName: String,
    site: TvBoxSite?,
    siteKey: String = "",
    siteApi: String = "",
    vodId: String = "",
    episodes: List<VodEpisode>,
    currentEpisodeIndex: Int,
    currentDanmakuComments: List<DanmakuComment> = emptyList(),
    repo: TvBoxRepository,
    danmakuMgr: TvBoxDanmakuManager,
    downloadManager: BrowserDownloadManager,
    downloadThreads: Int = 4,
    showInGallery: Boolean = false,
    onDanmakuSaved: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cleanVodKey = remember(vodName) { vodName.replace('/', '_').trim() }
    val dmItemsSnapshot by downloadManager.items.collectAsState()
    val existingEpKeys = remember(dmItemsSnapshot, cleanVodKey) {
        dmItemsSnapshot.filter {
            it.status != DownloadStatus.FAILED &&
                it.status != DownloadStatus.CANCELLED &&
                (it.vodTitle.equals(cleanVodKey, ignoreCase = true) ||
                    it.vodTitle.equals(vodName.trim(), ignoreCase = true) ||
                    it.fileName.startsWith("${cleanVodKey}_", ignoreCase = true))
        }.map {
            val raw = it.episodeTitle.ifBlank { it.fileName.substringBeforeLast('.').substringAfter('_', it.fileName.substringBeforeLast('.')) }
                .trim().lowercase()
            val num = Regex("\\d+").find(raw)?.value?.toIntOrNull()
            if (num != null) "ep_$num" else raw
        }.toSet()
    }
    fun epKeyOf(name: String): String {
        val raw = name.trim().lowercase()
        val num = Regex("\\d+").find(raw)?.value?.toIntOrNull()
        return if (num != null) "ep_$num" else raw
    }
    val uncachedEpIndices = remember(episodes, existingEpKeys) {
        episodes.indices.filter { epKeyOf(episodes[it].name) !in existingEpKeys }
    }
    var selectedIndices by remember {
        mutableStateOf(
            if (currentEpisodeIndex in episodes.indices && epKeyOf(episodes[currentEpisodeIndex].name) !in existingEpKeys) {
                setOf(currentEpisodeIndex)
            } else emptySet()
        )
    }
    var downloadDanmaku by remember { mutableStateOf(true) }
    var isSubmitting by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "选择下载集数",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { if (!isSubmitting) onDismiss() }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
                    }
                }

                Surface(
                    onClick = { downloadDanmaku = !downloadDanmaku },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = downloadDanmaku, onCheckedChange = { downloadDanmaku = it })
                        Text("同时下载弹幕", fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "已选 ${selectedIndices.size} / ${episodes.size} 集",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        enabled = uncachedEpIndices.isNotEmpty(),
                        onClick = {
                            selectedIndices = if (selectedIndices.size >= uncachedEpIndices.size) {
                                emptySet()
                            } else {
                                uncachedEpIndices.toSet()
                            }
                        }
                    ) {
                        Text(
                            when {
                                uncachedEpIndices.isEmpty() -> "已全部缓存"
                                selectedIndices.size >= uncachedEpIndices.size -> "取消全选"
                                else -> "全选"
                            },
                            fontSize = 12.5.sp
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .isolatedVerticalBounce()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(episodes.size) { idx ->
                        val ep = episodes[idx]
                        val isCached = epKeyOf(ep.name) in existingEpKeys
                        val checked = !isCached && selectedIndices.contains(idx)
                        Surface(
                            onClick = {
                                if (isCached) {
                                    android.widget.Toast.makeText(context, "「${ep.name}」已存在下载记录", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    selectedIndices = if (checked) selectedIndices - idx else selectedIndices + idx
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                isCached -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
                                checked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    enabled = !isCached,
                                    onCheckedChange = {
                                        if (!isCached) {
                                            selectedIndices = if (checked) selectedIndices - idx else selectedIndices + idx
                                        }
                                    }
                                )
                                Text(
                                    text = ep.name,
                                    fontSize = 13.5.sp,
                                    color = if (isCached) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isCached) {
                                    Text(
                                        text = "已存在",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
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
                    TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = selectedIndices.isNotEmpty() && !isSubmitting,
                        onClick = {
                            isSubmitting = true
                            val targets = selectedIndices.sorted()
                            val dmTasks = mutableListOf<Triple<Int, String, String>>()
                            var enqueued = 0
                            for (idx in targets) {
                                val ep = episodes.getOrNull(idx) ?: continue
                                val rawUrl = ep.url.trim()
                                val resolved = if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://") && !site?.playUrl.isNullOrBlank()) {
                                    "${site!!.playUrl}$rawUrl"
                                } else rawUrl
                                if (resolved.startsWith("http://") || resolved.startsWith("https://")) {
                                    val cleanVod = vodName.replace(Regex("[\\/:*?\"<>|]"), "_").trim()
                                    val cleanEp = ep.name.replace(Regex("[\\/:*?\"<>|]"), "_").trim()
                                    val ext = when {
                                        resolved.contains(".mkv", ignoreCase = true) -> "mkv"
                                        resolved.contains(".ts", ignoreCase = true) && !resolved.contains(".m3u8", ignoreCase = true) -> "ts"
                                        else -> "mp4"
                                    }
                                    val fileName = "${cleanVod}_${cleanEp}.$ext"
                                    downloadManager.startDownload(
                                        url = resolved,
                                        userAgent = "Mozilla/5.0",
                                        contentDisposition = null,
                                        mimeType = "video/mp4",
                                        contentLength = -1L,
                                        customFileName = fileName,
                                        customDirPath = if (showInGallery) "Download/Jools/Videos/$cleanVod" else "app_private://TvBoxVideos/$cleanVod",
                                        threadCount = downloadThreads,
                                        vodTitle = cleanVod,
                                        episodeTitle = cleanEp,
                                        siteKey = siteKey.ifBlank { site?.key.orEmpty() },
                                        siteApi = siteApi.ifBlank { site?.effectiveApi.orEmpty() },
                                        vodId = vodId
                                    )
                                    if (downloadDanmaku) {
                                        if (idx == currentEpisodeIndex && currentDanmakuComments.isNotEmpty()) {
                                            danmakuMgr.saveLocalDanmaku(fileName, currentDanmakuComments)
                                            onDanmakuSaved()
                                        } else {
                                            dmTasks.add(Triple(idx, ep.name, fileName))
                                        }
                                    }
                                    enqueued++
                                }
                            }
                            android.widget.Toast.makeText(
                                context,
                                if (enqueued > 0) "已添加 $enqueued 个下载任务到下载管理" else "未能解析到可下载的视频直链",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                            isSubmitting = false
                            onDismiss()
                            if (dmTasks.isNotEmpty()) {
                                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                    var savedAny = false
                                    for ((pos, taskItem) in dmTasks.withIndex()) {
                                        val (idx, epName, fileName) = taskItem
                                        if (pos > 0) kotlinx.coroutines.delay(250L)
                                        var comments = runCatching { danmakuMgr.autoFetchDanmaku(vodName, epName, idx).second }.getOrNull().orEmpty()
                                        if (comments.isEmpty()) {
                                            kotlinx.coroutines.delay(1200L)
                                            comments = runCatching { danmakuMgr.autoFetchDanmaku(vodName, epName, idx).second }.getOrNull().orEmpty()
                                        }
                                        if (comments.isNotEmpty()) {
                                            danmakuMgr.saveLocalDanmaku(fileName, comments)
                                            savedAny = true
                                        }
                                    }
                                    if (savedAny) {
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                            onDanmakuSaved()
                                        }
                                    }
                                }
                            }
                        }
                    ) {
                        Text(if (isSubmitting) "解析中..." else "开始下载 (${selectedIndices.size})")
                    }
                }
            }
        }
    }
}

@Composable
private fun TvBoxDownloadedTab(
    items: List<DownloadTaskItem>,
    danmakuMgr: TvBoxDanmakuManager,
    danmakuVersion: Int = 0,
    onDanmakuSaved: () -> Unit = {},
    onPlayDownloaded: (String, List<DownloadTaskItem>, Int) -> Unit,
    onPauseDownload: (DownloadTaskItem) -> Unit,
    onSwitchDownloadSource: (DownloadTaskItem) -> Unit = {},
    onSearchCacheMore: (suspend (String, List<DownloadTaskItem>) -> TvBoxCacheMoreData?)? = null,
    onStartCacheMoreDownload: (suspend (TvBoxCacheMoreData, List<VodEpisode>, Boolean) -> Int)? = null,
    onResumeDownload: (DownloadTaskItem) -> Unit,
    onDeleteDownloaded: (DownloadTaskItem, Boolean) -> Unit,
    onOpenDownloader: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dlScope = rememberCoroutineScope()
    val dlContext = LocalContext.current
    var pendingDeleteItem by remember { mutableStateOf<DownloadTaskItem?>(null) }
    var deleteLocalFile by remember { mutableStateOf(true) }
    var fetchingDanmakuItemIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var manualDanmakuTarget by remember { mutableStateOf<Triple<String, String, DownloadTaskItem>?>(null) }
    var pendingDeleteDanmaku by remember { mutableStateOf<Pair<String, DownloadTaskItem>?>(null) }
    var expandedFolders by remember { mutableStateOf<Set<String>>(emptySet()) }
    var folderMenuTarget by remember { mutableStateOf<String?>(null) }
    var pendingDeleteFolder by remember { mutableStateOf<Pair<String, List<DownloadTaskItem>>?>(null) }
    var loadingCacheMoreFolder by remember { mutableStateOf<String?>(null) }
    var cacheMoreData by remember { mutableStateOf<TvBoxCacheMoreData?>(null) }
    var deleteFolderLocalFiles by remember { mutableStateOf(true) }

    fun fmtBytes(b: Long): String = when {
        b >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", b / (1024.0 * 1024.0 * 1024.0))
        b >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", b / (1024.0 * 1024.0))
        b >= 1024L -> String.format(Locale.US, "%.0f KB", b / 1024.0)
        else -> "${b} B"
    }

    fun resolveShowFolder(item: DownloadTaskItem): String {
        if (item.vodTitle.isNotBlank()) return item.vodTitle
        val dirTail = item.customDirPath?.trim()?.trim('/')?.substringAfterLast('/')?.trim().orEmpty()
        if (dirTail.isNotBlank() && !dirTail.equals("Videos", ignoreCase = true) && !dirTail.equals("Jools", ignoreCase = true)) {
            return dirTail
        }
        val base = item.fileName.substringBeforeLast('.')
        return if (base.contains('_')) base.substringBeforeLast('_') else base
    }

    val pendingItems = remember(items) {
        items.filter { it.status != DownloadStatus.COMPLETED || it.savedUri.isNullOrBlank() }
    }
    val completedItems = remember(items) {
        items.filter { it.status == DownloadStatus.COMPLETED && !it.savedUri.isNullOrBlank() }
    }
    fun extractEpOrder(item: DownloadTaskItem): Int {
        val epText = item.episodeTitle.ifBlank {
            item.fileName.substringBeforeLast('.').substringAfter('_', item.fileName.substringBeforeLast('.'))
        }
        return Regex("\\d+").find(epText)?.value?.toIntOrNull() ?: Int.MAX_VALUE
    }

    val groupedFolders = remember(completedItems) {
        completedItems.groupBy { resolveShowFolder(it) }.entries.map { (folder, list) ->
            folder to list.sortedWith(
                compareBy<DownloadTaskItem>(
                    { extractEpOrder(it) },
                    { it.episodeTitle },
                    { it.createdAtMs }
                )
            )
        }
    }

    Column(modifier = modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "下载管理 (${items.size})",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            TextButton(onClick = onOpenDownloader) {
                Text("浏览器下载", fontSize = 12.5.sp)
            }
        }

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(36.dp)
                    )
                    Text("暂无下载任务或已下载视频", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.5.sp)
                    Text("在播放器倍速左侧点击下载按钮即可缓存", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), fontSize = 11.5.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (pendingItems.isNotEmpty()) {
                    item(key = "__hdr_pending__") {
                        Text(
                            text = "进行中 / 未完成 (${pendingItems.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    items(pendingItems, key = { "pending_${it.id}" }) { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilePreviewThumbnail(
                                    fileName = item.fileName,
                                    localUri = item.savedUri,
                                    size = 38.dp,
                                    cornerRadius = 8.dp,
                                    isFailed = item.status == DownloadStatus.FAILED
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = item.fileName,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sizeText = buildString {
                                        if (item.downloadedBytes > 0L || item.totalBytes > 0L) {
                                            if (item.totalBytes > 0L) {
                                                append("${fmtBytes(item.downloadedBytes)} / ${fmtBytes(item.totalBytes)}")
                                            } else {
                                                append(fmtBytes(item.downloadedBytes))
                                            }
                                        }
                                        if (item.status == DownloadStatus.DOWNLOADING && item.speedBytesPerSec > 0L) {
                                            if (isNotEmpty()) append(" · ")
                                            append("${fmtBytes(item.speedBytesPerSec)}/s")
                                        }
                                    }
                                    val statusText = when (item.status) {
                                        DownloadStatus.DOWNLOADING -> if (!item.errorMessage.isNullOrBlank()) {
                                            item.errorMessage!!
                                        } else if (item.totalBytes > 0L) {
                                            val pct = ((item.downloadedBytes * 100L) / item.totalBytes).coerceIn(0L, 100L)
                                            "下载中 $pct%"
                                        } else "下载中"
                                        DownloadStatus.PAUSED -> "已暂停"
                                        DownloadStatus.FAILED -> if (item.errorMessage == "暂无有效下载源，请换个时间再试") item.errorMessage!! else "下载失败${if (!item.errorMessage.isNullOrBlank()) ": ${item.errorMessage}" else ""}"
                                        DownloadStatus.CANCELLED -> "未完成"
                                        DownloadStatus.COMPLETED -> "已完成"
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = statusText,
                                            fontSize = 11.5.sp,
                                            color = if (item.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (sizeText.isNotBlank()) {
                                            Text(text = sizeText, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                    }
                                    if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED) {
                                        if (item.totalBytes > 0L) {
                                            val frac = (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
                                            LinearProgressIndicator(
                                                progress = { frac },
                                                modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(RoundedCornerShape(2.dp))
                                            )
                                        } else if (item.status == DownloadStatus.DOWNLOADING) {
                                            LinearProgressIndicator(
                                                modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(RoundedCornerShape(2.dp))
                                            )
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    IconButton(
                                        onClick = { onSwitchDownloadSource(item) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = "换源下载",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    if (item.status == DownloadStatus.DOWNLOADING) {
                                        IconButton(
                                            onClick = { onPauseDownload(item) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Pause,
                                                contentDescription = "暂停",
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    } else {
                                        IconButton(
                                            onClick = { onResumeDownload(item) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (item.status == DownloadStatus.FAILED) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
                                                contentDescription = if (item.status == DownloadStatus.FAILED) "重试" else "继续",
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            deleteLocalFile = true
                                            pendingDeleteItem = item
                                        },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "删除", modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                if (groupedFolders.isNotEmpty()) {
                    item(key = "__hdr_done__") {
                        Text(
                            text = "已下载 · 剧集文件夹 (${groupedFolders.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                    }
                    items(groupedFolders, key = { "folder_${it.first}" }) { (folderName, folderItems) ->
                        val isExpanded = folderName in expandedFolders
                        val totalSize = folderItems.sumOf { maxOf(it.totalBytes, it.downloadedBytes, 0L) }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    expandedFolders = if (folderName in expandedFolders) {
                                                        expandedFolders - folderName
                                                    } else {
                                                        expandedFolders + folderName
                                                    }
                                                },
                                                onLongClick = {
                                                    folderMenuTarget = folderName
                                                }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = folderName,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "共 ${folderItems.size} 集${if (totalSize > 0L) " · ${fmtBytes(totalSize)}" else ""}",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    }
                                    DropdownMenu(
                                        expanded = folderMenuTarget == folderName,
                                        onDismissRequest = { folderMenuTarget = null }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("删除整部影片", color = MaterialTheme.colorScheme.error, maxLines = 1) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                folderMenuTarget = null
                                                deleteFolderLocalFiles = true
                                                pendingDeleteFolder = folderName to folderItems
                                            }
                                        )
                                    }
                                }
                                if (isExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        folderItems.forEachIndexed { idx, epItem ->
                                            val hasDm = remember(epItem.fileName, epItem.status, danmakuVersion) { danmakuMgr.hasLocalDanmaku(epItem.fileName) }
                                            val epTitle = epItem.episodeTitle.ifBlank {
                                                epItem.fileName.substringBeforeLast('.').substringAfter('_', epItem.fileName.substringBeforeLast('.'))
                                            }
                                            Surface(
                                                onClick = { onPlayDownloaded(folderName, folderItems, idx) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    FilePreviewThumbnail(
                                                        fileName = epItem.fileName,
                                                        localUri = epItem.savedUri,
                                                        size = 38.dp,
                                                        cornerRadius = 8.dp
                                                    )
                                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(
                                                            text = epTitle,
                                                            fontSize = 13.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                            val sz = maxOf(epItem.totalBytes, epItem.downloadedBytes)
                                                            if (sz > 0L) {
                                                                Text(fmtBytes(sz), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                            }
                                                        }
                                                    }
                                                    val isFetchingThis = epItem.id in fetchingDanmakuItemIds
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .size(26.dp)
                                                            .clip(CircleShape)
                                                            .then(
                                                                when {
                                                                    isFetchingThis -> Modifier
                                                                    hasDm -> Modifier.background(MaterialTheme.colorScheme.primary)
                                                                    else -> Modifier.border(
                                                                        width = 1.2.dp,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                                                        shape = CircleShape
                                                                    )
                                                                }
                                                            )
                                                            .clickable(enabled = !isFetchingThis) {
                                                                if (hasDm) {
                                                                    pendingDeleteDanmaku = epTitle to epItem
                                                                } else {
                                                                    fetchingDanmakuItemIds = fetchingDanmakuItemIds + epItem.id
                                                                    dlScope.launch {
                                                                        val res = runCatching {
                                                                            danmakuMgr.autoFetchDanmaku(folderName, epTitle, idx)
                                                                        }.getOrNull()
                                                                        val comments = res?.second.orEmpty()
                                                                        if (comments.isNotEmpty()) {
                                                                            danmakuMgr.saveLocalDanmaku(epItem.fileName, comments)
                                                                            onDanmakuSaved()
                                                                            android.widget.Toast.makeText(dlContext, "已下载 ${comments.size} 条弹幕", android.widget.Toast.LENGTH_SHORT).show()
                                                                        } else {
                                                                            manualDanmakuTarget = Triple(folderName, epTitle, epItem)
                                                                        }
                                                                        fetchingDanmakuItemIds = fetchingDanmakuItemIds - epItem.id
                                                                    }
                                                                }
                                                            }
                                                    ) {
                                                        if (isFetchingThis) {
                                                            CircularProgressIndicator(
                                                                strokeWidth = 1.8.dp,
                                                                modifier = Modifier.size(24.dp)
                                                            )
                                                        }
                                                        Text(
                                                            text = "弹",
                                                            fontSize = 11.sp,
                                                            fontWeight = if (hasDm) FontWeight.SemiBold else FontWeight.Normal,
                                                            color = if (hasDm && !isFetchingThis) {
                                                                MaterialTheme.colorScheme.onPrimary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            }
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            deleteLocalFile = true
                                                            pendingDeleteItem = epItem
                                                        },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Delete, contentDescription = "删除", modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }
                                        }
                                        if (onSearchCacheMore != null) {
                                            val isSearchingThis = loadingCacheMoreFolder == folderName
                                            Surface(
                                                onClick = {
                                                    if (loadingCacheMoreFolder == null) {
                                                        loadingCacheMoreFolder = folderName
                                                        dlScope.launch {
                                                            val res = runCatching { onSearchCacheMore(folderName, folderItems) }.getOrNull()
                                                            loadingCacheMoreFolder = null
                                                            if (res != null) {
                                                                cacheMoreData = res
                                                            } else {
                                                                android.widget.Toast.makeText(dlContext, "暂未搜到该剧集在线信息", android.widget.Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 4.dp)
                                                    .height(32.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxSize(),
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (isSearchingThis) {
                                                        CircularProgressIndicator(strokeWidth = 1.6.dp, modifier = Modifier.size(13.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("正在搜索剧集...", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Download,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Text("缓存更多剧集", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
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
            }
        }
    }

    cacheMoreData?.let { cData ->
        var selectedEpIndices by remember(cData) { mutableStateOf(emptySet<Int>()) }
        var dlDanmaku by remember(cData) { mutableStateOf(true) }
        var isSubmittingMore by remember(cData) { mutableStateOf(false) }
        val uncachedIndices = remember(cData) {
            cData.episodes.indices.filter { idx ->
                val k = idx.let {
                    val raw = cData.episodes[it].name.trim().lowercase()
                    val num = Regex("\\d+").find(raw)?.value?.toIntOrNull()
                    if (num != null) "ep_$num" else raw
                }
                k !in cData.cachedEpKeys
            }
        }
        Dialog(onDismissRequest = { if (!isSubmittingMore) cacheMoreData = null }) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = cData.folderName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { if (!isSubmittingMore) cacheMoreData = null }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
                        }
                    }
                    val metaText = listOf(cData.detail.item.vodYear, cData.detail.item.vodArea, cData.detail.item.vodRemarks)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    if (metaText.isNotBlank() || cData.detail.item.vodContent.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (metaText.isNotBlank()) {
                                Text(metaText, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (cData.detail.item.vodContent.isNotBlank()) {
                                Text(cData.detail.item.vodContent, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Surface(
                        onClick = { dlDanmaku = !dlDanmaku },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = dlDanmaku, onCheckedChange = { dlDanmaku = it })
                            Text("同时下载弹幕", fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已选 ${selectedEpIndices.size} / ${cData.episodes.size} 集",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            enabled = uncachedIndices.isNotEmpty(),
                            onClick = {
                                selectedEpIndices = if (selectedEpIndices.size >= uncachedIndices.size) emptySet() else uncachedIndices.toSet()
                            }
                        ) {
                            Text(
                                when {
                                    uncachedIndices.isEmpty() -> "已全部缓存"
                                    selectedEpIndices.size >= uncachedIndices.size -> "取消全选"
                                    else -> "全选未缓存"
                                },
                                fontSize = 12.5.sp
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .isolatedVerticalBounce()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(cData.episodes.size) { idx ->
                            val ep = cData.episodes[idx]
                            val epKey = run {
                                val raw = ep.name.trim().lowercase()
                                val num = Regex("\\d+").find(raw)?.value?.toIntOrNull()
                                if (num != null) "ep_$num" else raw
                            }
                            val isCached = epKey in cData.cachedEpKeys
                            val checked = !isCached && selectedEpIndices.contains(idx)
                            Surface(
                                onClick = {
                                    if (isCached) {
                                        android.widget.Toast.makeText(dlContext, "「${ep.name}」已存在下载记录", android.widget.Toast.LENGTH_SHORT).show()
                                    } else {
                                        selectedEpIndices = if (checked) selectedEpIndices - idx else selectedEpIndices + idx
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    isCached -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
                                    checked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = !isCached,
                                        onCheckedChange = {
                                            if (!isCached) {
                                                selectedEpIndices = if (checked) selectedEpIndices - idx else selectedEpIndices + idx
                                            }
                                        }
                                    )
                                    Text(
                                        text = ep.name,
                                        fontSize = 13.5.sp,
                                        color = if (isCached) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isCached) {
                                        Text(
                                            text = "已存在",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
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
                        TextButton(onClick = { cacheMoreData = null }, enabled = !isSubmittingMore) {
                            Text("取消")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = selectedEpIndices.isNotEmpty() && !isSubmittingMore && onStartCacheMoreDownload != null,
                            onClick = {
                                val epsToDl = selectedEpIndices.sorted().mapNotNull { cData.episodes.getOrNull(it) }
                                cacheMoreData = null
                                android.widget.Toast.makeText(
                                    dlContext,
                                    "已提交 ${epsToDl.size} 集，正在后台测速选源下载",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                dlScope.launch {
                                    runCatching { onStartCacheMoreDownload?.invoke(cData, epsToDl, dlDanmaku) }
                                }
                            }
                        ) {
                            Text("开始下载 (${selectedEpIndices.size})")
                        }
                    }
                }
            }
        }
    }

    manualDanmakuTarget?.let { (folderName, _, targetItem) ->
        TvBoxDanmakuSearchDialog(
            initialKeyword = folderName,
            danmakuMgr = danmakuMgr,
            onDismiss = { manualDanmakuTarget = null },
            onPicked = { _, comments ->
                if (comments.isNotEmpty()) {
                    danmakuMgr.saveLocalDanmaku(targetItem.fileName, comments)
                    onDanmakuSaved()
                    android.widget.Toast.makeText(dlContext, "已保存 ${comments.size} 条弹幕到本地", android.widget.Toast.LENGTH_SHORT).show()
                }
                manualDanmakuTarget = null
            }
        )
    }

    pendingDeleteDanmaku?.let { (epTitle, targetItem) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDanmaku = null },
            title = { Text("删除弹幕") },
            text = { Text("确定要删除「${epTitle}」的本地弹幕吗？") },
            confirmButton = {
                TextButton(onClick = {
                    danmakuMgr.deleteLocalDanmaku(targetItem.fileName)
                    onDanmakuSaved()
                    pendingDeleteDanmaku = null
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDanmaku = null }) {
                    Text("取消")
                }
            }
        )
    }

    pendingDeleteItem?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("确认删除") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("确定要删除「${target.fileName}」吗？")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { deleteLocalFile = !deleteLocalFile }
                    ) {
                        Checkbox(checked = deleteLocalFile, onCheckedChange = { deleteLocalFile = it })
                        Text("同时删除本地文件", fontSize = 13.5.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteDownloaded(target, deleteLocalFile)
                    pendingDeleteItem = null
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text("取消")
                }
            }
        )
    }

    pendingDeleteFolder?.let { (folderName, folderItems) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFolder = null },
            title = { Text("确认删除整部影片") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("确定要批量删除「${folderName}」的全部 ${folderItems.size} 集吗？")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { deleteFolderLocalFiles = !deleteFolderLocalFiles }
                    ) {
                        Checkbox(checked = deleteFolderLocalFiles, onCheckedChange = { deleteFolderLocalFiles = it })
                        Text("同时删除本地视频及弹幕文件", fontSize = 13.5.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    folderItems.forEach { ep ->
                        if (deleteFolderLocalFiles) {
                            danmakuMgr.deleteLocalDanmaku(ep.fileName)
                        }
                        onDeleteDownloaded(ep, deleteFolderLocalFiles)
                    }
                    expandedFolders = expandedFolders - folderName
                    onDanmakuSaved()
                    pendingDeleteFolder = null
                }) {
                    Text("确认删除", color = MaterialTheme.colorScheme.error, maxLines = 1)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteFolder = null }) {
                    Text("取消", maxLines = 1)
                }
            }
        )
    }
}

@Composable
private fun TvBoxSearchResultsPage(
    keyword: String,
    items: List<VodItem>,
    isSearching: Boolean,
    isProbingMetrics: Boolean = false,
    searchThreads: Int,
    isTablet: Boolean,
    gridState: LazyGridState = rememberLazyGridState(),
    selectedSiteKey: String = "",
    onSelectSiteKey: (String) -> Unit = {},
    onBackToLibrary: () -> Unit,
    onClickItem: (VodItem) -> Unit,
    onShowLogs: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showSiteFilterMenu by remember { mutableStateOf(false) }
    val siteOptions = remember(items) {
        items.groupBy { it.siteKey to it.siteName }
            .map { (keyPair, list) -> Triple(keyPair.first, keyPair.second.ifBlank { keyPair.first }, list.size) }
    }
    val filteredItems = remember(items, selectedSiteKey) {
        if (selectedSiteKey.isEmpty()) items else items.filter { it.siteKey == selectedSiteKey }
    }
    val activeFilterLabel = remember(selectedSiteKey, siteOptions, items.size) {
        if (selectedSiteKey.isEmpty()) "全部站点"
        else siteOptions.firstOrNull { it.first == selectedSiteKey }?.second ?: "全部站点"
    }

    Column(modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                FilterChip(
                    selected = true,
                    onClick = { showSiteFilterMenu = true },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = activeFilterLabel,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                            Icon(
                                Icons.Rounded.ArrowDropDown,
                                contentDescription = "筛选站点",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                )
                DropdownMenu(
                    expanded = showSiteFilterMenu,
                    onDismissRequest = { showSiteFilterMenu = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "全部站点 (${items.size})",
                                fontWeight = if (selectedSiteKey.isEmpty()) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        onClick = {
                            onSelectSiteKey("")
                            showSiteFilterMenu = false
                        }
                    )
                    siteOptions.forEach { (sKey, sName, sCount) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "$sName ($sCount)",
                                    fontWeight = if (selectedSiteKey == sKey) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            },
                            onClick = {
                                onSelectSiteKey(sKey)
                                showSiteFilterMenu = false
                            }
                        )
                    }
                }
            }
            Text(
                text = "搜索结果：$keyword",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .basicMarquee()
            )

        }

        if (!isSearching && items.isNotEmpty()) {
            Text(
                text = "共 ${filteredItems.size} 条",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }

        if (isSearching && items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 2.6.dp)
                    Text("正在搜索中...", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (filteredItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("未找到「$keyword」相关影片", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = if (isTablet) GridCells.Adaptive(minSize = 136.dp) else GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredItems, key = { "${it.siteKey}_${it.vodId}_${it.vodName}" }) { item ->
                    Card(
                        onClick = { onClickItem(item) },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f)
                            ) {
                                TvBoxPosterImage(
                                    url = item.vodPic,
                                    contentDescription = item.vodName,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (item.vodRemarks.isNotBlank()) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.68f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(5.dp)
                                    ) {
                                        Text(
                                            text = item.vodRemarks,
                                            color = Color.White,
                                            fontSize = 9.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (item.resolutionLabel.isNotBlank()) {
                                    Surface(
                                        color = if (item.resolutionLabel == "4K" || item.resolutionLabel == "1080P") {
                                            Color(0xCC1E6FE6)
                                        } else {
                                            Color.Black.copy(alpha = 0.68f)
                                        },
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(5.dp)
                                    ) {
                                        Text(
                                            text = item.resolutionLabel,
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)) {
                                Text(
                                    text = item.vodName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.siteName,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.speedKbps > 0.0 || (!isProbingMetrics && item.latencyMs > 0) || (isProbingMetrics && item.siteKey != "__douban_hot__")) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (item.speedKbps > 0.0) {
                                            val rateText = if (item.speedKbps >= 1024.0) {
                                                String.format(java.util.Locale.US, "%.1fMB/s", item.speedKbps / 1024.0)
                                            } else {
                                                "${item.speedKbps.toInt()}KB/s"
                                            }
                                            val rateColor = when {
                                                item.speedKbps >= 1024.0 -> Color(0xFF2E9E5B)
                                                item.speedKbps >= 300.0 -> Color(0xFFD9822B)
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            Text(
                                                text = rateText,
                                                fontSize = 9.sp,
                                                color = rateColor,
                                                maxLines = 1
                                            )
                                            if (item.latencyMs > 0) {
                                                val latText = if (item.latencyMs >= 1000) {
                                                    String.format(java.util.Locale.US, "%.1fs", item.latencyMs / 1000f)
                                                } else {
                                                    "${item.latencyMs}ms"
                                                }
                                                val latColor = when {
                                                    item.latencyMs < 600 -> Color(0xFF2E9E5B)
                                                    item.latencyMs < 1500 -> Color(0xFFD9822B)
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                                Text(
                                                    text = latText,
                                                    fontSize = 9.sp,
                                                    color = latColor,
                                                    maxLines = 1
                                                )
                                            }
                                        } else if (isProbingMetrics && item.siteKey != "__douban_hot__") {
                                            Text(
                                                text = "测速中",
                                                fontSize = 9.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        } else if (item.latencyMs > 0) {
                                            val latText = if (item.latencyMs >= 1000) {
                                                String.format(java.util.Locale.US, "%.1fs", item.latencyMs / 1000f)
                                            } else {
                                                "${item.latencyMs}ms"
                                            }
                                            val latColor = when {
                                                item.latencyMs < 600 -> Color(0xFF2E9E5B)
                                                item.latencyMs < 1500 -> Color(0xFFD9822B)
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            Text(
                                                text = latText,
                                                fontSize = 9.sp,
                                                color = latColor,
                                                maxLines = 1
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
}


private object TvBoxDownloadNoticePrefs {
    @Volatile
    private var shownThisLaunch = false
    private const val PREF_NAME = "jools_tvbox_prefs"
    private const val KEY_DISMISSED_FOREVER = "tvbox_download_notice_dismissed_forever"

    fun shouldShow(context: android.content.Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DISMISSED_FOREVER, false) || shownThisLaunch) {
            return false
        }
        shownThisLaunch = true
        return true
    }

    fun dismissForever(context: android.content.Context) {
        context.getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DISMISSED_FOREVER, true)
            .apply()
    }
}


private data class TvBoxCacheMoreData(
    val folderName: String,
    val detail: VodDetail,
    val episodes: List<VodEpisode>,
    val rankedCandidates: List<VodItem>,
    val sites: List<TvBoxSite>,
    val cachedEpKeys: Set<String>
)
