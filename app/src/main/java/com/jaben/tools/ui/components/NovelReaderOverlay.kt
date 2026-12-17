package com.jaben.tools.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.jaben.tools.data.LegadoBookSource
import com.jaben.tools.data.LegadoBookSourceManager
import com.jaben.tools.data.LegadoTocChapter
import com.jaben.tools.data.NovelBookEntry
import com.jaben.tools.data.NovelChapterData
import com.jaben.tools.data.NovelPageTurnMode
import com.jaben.tools.data.NovelReaderManager
import com.jaben.tools.data.NovelReaderTheme
import com.jaben.tools.data.NovelTtsEngineMode
import com.jaben.tools.data.NovelTtsPlayer
import com.jaben.tools.data.NovelTtsSystemVoice
import com.jaben.tools.data.NovelTtsTimerOption
import com.jaben.tools.data.NovelTtsVoice
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelReaderOverlay(
    initialBookTitle: String,
    initialChapter: NovelChapterData,
    initialToc: List<LegadoTocChapter> = emptyList(),
    initialSource: LegadoBookSource? = null,
    onOpenWebPage: ((String) -> Unit)? = null,
    onWebViewLoadChapter: ((targetUrl: String?, direction: String?, onResult: (NovelChapterData?, List<LegadoTocChapter>) -> Unit) -> Unit)? = null,
    onWebViewLoadToc: ((tocUrl: String?, onResult: (List<LegadoTocChapter>) -> Unit) -> Unit)? = null,
    onClose: () -> Unit,
    onOpenBookshelf: () -> Unit
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var bookTitle by remember(initialBookTitle) { mutableStateOf(initialBookTitle) }
    var chapter by remember(initialChapter.url) { mutableStateOf(initialChapter) }
    var fontSizeSp by remember { mutableFloatStateOf(NovelReaderManager.getFontSizeSp(context)) }
    var lightThemePref by remember { mutableStateOf(NovelReaderManager.getTheme(context)) }
    var followSystemTheme by remember { mutableStateOf(NovelReaderManager.isFollowSystemTheme(context)) }
    val isSystemDark = isSystemInDarkTheme()
    val readerTheme = if (followSystemTheme && isSystemDark) NovelReaderTheme.DARK else lightThemePref
    var turnMode by remember { mutableStateOf(NovelReaderManager.getPageTurnMode(context)) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(false) }
    var isLoadingChapter by remember { mutableStateOf(false) }
    var isFavorite by remember(bookTitle, chapter.url) {
        mutableStateOf(
            NovelReaderManager.isFavorite(
                context,
                NovelReaderManager.makeBookId(bookTitle, chapter.url)
            )
        )
    }

    var tocList by remember(initialToc) { mutableStateOf(NovelReaderManager.normalizeTocAscending(initialToc)) }
    var tocAscending by remember { mutableStateOf(true) }
    var isLoadingToc by remember { mutableStateOf(false) }
    var triedExpandTocForKey by remember { mutableStateOf("") }
    var showTocSheet by remember { mutableStateOf(false) }
    var showCacheDialog by remember { mutableStateOf(false) }
    var isCaching by remember { mutableStateOf(false) }
    var cacheProgressText by remember { mutableStateOf("") }

    var ttsIsPlaying by remember { mutableStateOf(false) }
    var ttsIsActive by remember { mutableStateOf(false) }
    var ttsParagraphIdx by remember { mutableIntStateOf(0) }
    var ttsEngineMode by remember { mutableStateOf(NovelTtsPlayer.getSavedEngineMode(context)) }
    var ttsCustomApiUrl by remember { mutableStateOf(NovelTtsPlayer.getSavedCustomApiUrl(context)) }
    var ttsCustomApiKey by remember { mutableStateOf(NovelTtsPlayer.getSavedCustomApiKey(context)) }
    var showCustomTtsApi by remember { mutableStateOf(false) }
    var ttsVoice by remember { mutableStateOf(NovelTtsPlayer.getSavedVoice(context)) }
    var ttsCustomVoice by remember { mutableStateOf(NovelTtsPlayer.getSavedCustomVoice(context)) }
    var ttsSystemVoices by remember { mutableStateOf<List<NovelTtsSystemVoice>>(emptyList()) }
    var ttsUsingMaleFallback by remember { mutableStateOf(false) }
    var ttsActiveVoiceLabel by remember { mutableStateOf("系统默认") }
    var ttsSpeed by remember { mutableFloatStateOf(NovelTtsPlayer.getSavedSpeed(context)) }
    var ttsTimerOption by remember { mutableStateOf(NovelTtsTimerOption.NONE) }
    var ttsRemainingSec by remember { mutableIntStateOf(0) }
    var showTtsSheet by remember { mutableStateOf(false) }
    val latestChapter by rememberUpdatedState(chapter)
    val latestTimerOption by rememberUpdatedState(ttsTimerOption)

    fun normalizeChapterUrl(u: String?): String {
        if (u.isNullOrBlank()) return ""
        return u.substringBefore('#').substringBefore('?').trimEnd('/')
    }

    fun findTocIndex(list: List<LegadoTocChapter>, url: String): Int {
        val exact = list.indexOfFirst { it.url == url }
        if (exact >= 0) return exact
        val norm = normalizeChapterUrl(url)
        if (norm.isEmpty()) return -1
        return list.indexOfFirst { normalizeChapterUrl(it.url) == norm }
    }

    fun applyTocNeighbors(ch: NovelChapterData, list: List<LegadoTocChapter>): NovelChapterData {
        if (list.isEmpty()) return ch
        val idx = findTocIndex(list, ch.url)
        if (idx < 0) return ch
        val p = ch.prevUrl?.takeIf { it.isNotBlank() } ?: list.getOrNull(idx - 1)?.url
        val n = ch.nextUrl?.takeIf { it.isNotBlank() } ?: list.getOrNull(idx + 1)?.url
        return if (p != ch.prevUrl || n != ch.nextUrl) ch.copy(prevUrl = p, nextUrl = n) else ch
    }

    LaunchedEffect(chapter.url, tocList.size) {
        NovelReaderManager.updateReadingProgress(context, bookTitle, chapter)
        if (tocList.isNotEmpty()) {
            val synced = applyTocNeighbors(chapter, tocList)
            if (synced != chapter) chapter = synced
        }
    }

    fun enrichFromIntroPageIfNeeded(currentBookId: String) {
        val tocUrl = chapter.tocUrl ?: return
        scope.launch {
            val (realTitle, realCover) = LegadoBookSourceManager.fetchBookIntroMeta(tocUrl)
            val isChapterLike = Regex("^第?\\s*[\\d零一二三四五六七八九十百千万两]+\\s*[章节回话]").containsMatchIn(realTitle)
            val validTitle = realTitle.takeIf { it.isNotBlank() && !isChapterLike }
            if (validTitle != null) bookTitle = validTitle
            val finalCover = realCover.ifBlank {
                validTitle?.let { LegadoBookSourceManager.scrapeCoverUrlByTitle(it) }.orEmpty()
            }
            if (validTitle != null || finalCover.isNotBlank()) {
                NovelReaderManager.updateBookMeta(context, currentBookId, newTitle = validTitle, newCover = finalCover)
            }
        }
    }

    fun isBetterToc(candidate: List<LegadoTocChapter>, current: List<LegadoTocChapter>): Boolean {
        if (candidate.isEmpty()) return false
        if (current.isEmpty()) return true
        if (candidate.size > current.size) return true
        val candFirst = candidate.take(5).firstNotNullOfOrNull { NovelReaderManager.extractChapterNumber(it.title) }
        val curFirst = current.take(5).firstNotNullOfOrNull { NovelReaderManager.extractChapterNumber(it.title) }
        if (candFirst != null && curFirst != null && candFirst < curFirst && candidate.size >= current.size) return true
        val curHas = findTocIndex(current, chapter.url) >= 0
        val candHas = findTocIndex(candidate, chapter.url) >= 0
        if (!curHas && candHas && candidate.size >= current.size) return true
        return false
    }

    fun ensureTocLoaded(force: Boolean = false) {
        if (isLoadingToc) return
        val candidateTocUrls = buildList {
            chapter.tocUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            NovelReaderManager.deriveParentTocUrl(chapter.url)?.let { if (!contains(it)) add(it) }
            if (chapter.url.startsWith("http") && !contains(chapter.url)) add(chapter.url)
        }
        if (candidateTocUrls.isEmpty() && onWebViewLoadToc == null) return
        val expandKey = candidateTocUrls.firstOrNull().orEmpty().ifBlank { chapter.url }
        val truncated = NovelReaderManager.looksTruncatedToc(tocList, chapter.url)
        if (!force && tocList.isNotEmpty() && (!truncated || triedExpandTocForKey == expandKey)) return
        if (!force && truncated) triedExpandTocForKey = expandKey
        isLoadingToc = true
        scope.launch {
            var loaded: List<LegadoTocChapter> = emptyList()
            for (u in candidateTocUrls) {
                loaded = if (initialSource != null) {
                    LegadoBookSourceManager.fetchToc(initialSource, u)
                } else {
                    NovelReaderManager.fetchToc(u, chapter.url).ifEmpty {
                        LegadoBookSourceManager.fetchTocFallback(u)
                    }
                }
                if (loaded.size >= 2 && !NovelReaderManager.looksTruncatedToc(loaded, chapter.url)) break
            }
            var best = tocList
            if (loaded.isNotEmpty()) {
                val normalized = NovelReaderManager.normalizeTocAscending(loaded)
                if (isBetterToc(normalized, best) || (force && best.isEmpty())) {
                    best = normalized
                    tocList = normalized
                    chapter = applyTocNeighbors(chapter, normalized)
                }
            }
            val stillIncomplete = best.isEmpty() || NovelReaderManager.looksTruncatedToc(best, chapter.url)
            if ((force || stillIncomplete) && onWebViewLoadToc != null) {
                triedExpandTocForKey = expandKey
                onWebViewLoadToc.invoke(candidateTocUrls.firstOrNull()) { wvToc ->
                    if (wvToc.isNotEmpty()) {
                        val fullNormalized = NovelReaderManager.normalizeTocAscending(wvToc)
                        if (isBetterToc(fullNormalized, tocList) || tocList.isEmpty()) {
                            tocList = fullNormalized
                            chapter = applyTocNeighbors(chapter, fullNormalized)
                        }
                    }
                    isLoadingToc = false
                }
                return@launch
            }
            isLoadingToc = false
        }
    }

    LaunchedEffect(chapter.url) {
        if (initialSource == null && chapter.url.startsWith("http") &&
            (tocList.isEmpty() || NovelReaderManager.looksTruncatedToc(tocList, chapter.url))
        ) {
            ensureTocLoaded()
        }
    }

    fun loadChapterByUrl(targetUrl: String?, titleHint: String = "", direction: String? = null) {
        if (isLoadingChapter) return
        var resolvedTarget = targetUrl?.takeIf { it.isNotBlank() }
        if (resolvedTarget == null && tocList.isNotEmpty() && direction != null) {
            val curIdx = findTocIndex(tocList, chapter.url)
            if (curIdx >= 0) {
                resolvedTarget = when (direction) {
                    "next" -> tocList.getOrNull(curIdx + 1)?.url
                    "prev" -> tocList.getOrNull(curIdx - 1)?.url
                    else -> null
                }
            }
        }
        if (resolvedTarget == null) {
            if (direction != null && onWebViewLoadChapter != null) {
                isLoadingChapter = true
                onWebViewLoadChapter.invoke(null, direction) { wvCh, wvToc ->
                    isLoadingChapter = false
                    if (wvToc.isNotEmpty() && tocList.isEmpty()) tocList = NovelReaderManager.normalizeTocAscending(wvToc)
                    if (wvCh != null && wvCh.url != chapter.url) {
                        chapter = applyTocNeighbors(wvCh, tocList)
                    } else {
                        Toast.makeText(
                            context,
                            if (direction == "next") "已到最后一章或未找到下一章" else "已是第一章或未找到上一章",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else {
                Toast.makeText(
                    context,
                    if (direction == "prev") "已是第一章" else "已到最后一章",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }
        val cached = NovelReaderManager.getCachedChapter(context, resolvedTarget)
        if (cached != null) {
            chapter = applyTocNeighbors(cached, tocList)
            return
        }
        isLoadingChapter = true
        scope.launch {
            val idx = findTocIndex(tocList, resolvedTarget)
            val resolvedTitle = titleHint.ifBlank { tocList.getOrNull(idx)?.title.orEmpty() }
            val prevFromToc = if (idx > 0) tocList[idx - 1].url else null
            val nextFromToc = if (idx >= 0 && idx + 1 < tocList.size) tocList[idx + 1].url else null
            val fetched = if (initialSource != null) {
                LegadoBookSourceManager.fetchChapter(
                    source = initialSource,
                    chapterUrl = resolvedTarget,
                    chapterTitleHint = resolvedTitle,
                    prevUrl = prevFromToc,
                    nextUrl = nextFromToc,
                    tocUrl = chapter.tocUrl
                )
            } else {
                NovelReaderManager.fetchChapter(resolvedTarget)?.let { ch ->
                    ch.copy(
                        title = resolvedTitle.ifBlank { ch.title },
                        prevUrl = prevFromToc ?: ch.prevUrl,
                        nextUrl = nextFromToc ?: ch.nextUrl,
                        tocUrl = chapter.tocUrl ?: ch.tocUrl
                    )
                }
            }
            if (fetched != null) {
                isLoadingChapter = false
                chapter = applyTocNeighbors(fetched, tocList)
            } else if (onWebViewLoadChapter != null) {
                onWebViewLoadChapter.invoke(resolvedTarget, direction) { wvCh, wvToc ->
                    isLoadingChapter = false
                    if (wvToc.isNotEmpty() && tocList.isEmpty()) tocList = NovelReaderManager.normalizeTocAscending(wvToc)
                    if (wvCh != null) {
                        chapter = applyTocNeighbors(
                            wvCh.copy(
                                title = resolvedTitle.ifBlank { wvCh.title },
                                prevUrl = prevFromToc ?: wvCh.prevUrl,
                                nextUrl = nextFromToc ?: wvCh.nextUrl,
                                tocUrl = chapter.tocUrl ?: wvCh.tocUrl
                            ),
                            tocList
                        )
                    } else {
                        Toast.makeText(context, "加载章节失败，请检查网络或返回原网页", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                isLoadingChapter = false
                Toast.makeText(context, "加载章节失败，请检查网络或返回原网页", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val ttsPlayer = remember {
        NovelTtsPlayer(
            context = context,
            onParagraphChanged = { idx -> ttsParagraphIdx = idx },
            onChapterFinished = {
                if (latestTimerOption == NovelTtsTimerOption.CHAPTER_END) {
                    ttsIsPlaying = false
                    ttsIsActive = false
                    Toast.makeText(context, "本章朗读完毕，已定时停止", Toast.LENGTH_SHORT).show()
                } else {
                    val cur = latestChapter
                    if (!cur.nextUrl.isNullOrBlank() || onWebViewLoadChapter != null || tocList.isNotEmpty()) {
                        loadChapterByUrl(cur.nextUrl, direction = "next")
                    } else {
                        ttsIsPlaying = false
                        ttsIsActive = false
                        Toast.makeText(context, "已到最后一章，听书结束", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onStateChanged = { playing, active ->
                ttsIsPlaying = playing
                ttsIsActive = active
            },
            onError = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onVoicesUpdated = { voices, usingFallback, activeLabel ->
                ttsSystemVoices = voices
                ttsUsingMaleFallback = usingFallback
                ttsActiveVoiceLabel = activeLabel
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose { ttsPlayer.release() }
    }

    LaunchedEffect(chapter.url) {
        if (ttsIsActive) {
            ttsPlayer.updateChapterAndPlay(chapter.title, chapter.paragraphs)
        }
    }

    LaunchedEffect(showTtsSheet) {
        if (showTtsSheet) ttsPlayer.refreshVoices()
    }

    LaunchedEffect(ttsIsPlaying, ttsTimerOption, ttsRemainingSec) {
        if (ttsIsPlaying && ttsTimerOption.minutes > 0 && ttsRemainingSec > 0) {
            kotlinx.coroutines.delay(1000L)
            val next = ttsRemainingSec - 1
            ttsRemainingSec = next
            if (next <= 0) {
                ttsPlayer.stop()
                Toast.makeText(context, "听书定时已到，已停止播放", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val bgColor = Color(readerTheme.bgColor)
    val fgColor = Color(readerTheme.textColor)
    val subColor = Color(readerTheme.secondaryTextColor)
    val ttsHighlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val hasChapterTitle = chapter.title.isNotBlank()
    val ttsTitleOffset = if (hasChapterTitle) 1 else 0
    val activeTtsSegment: String? = remember(ttsIsActive, ttsParagraphIdx, chapter.title, chapter.paragraphs) {
        if (!ttsIsActive) null
        else if (hasChapterTitle && ttsParagraphIdx == 0) chapter.title
        else chapter.paragraphs.getOrNull(ttsParagraphIdx - ttsTitleOffset)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .zIndex(50f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 顶部极简章节信息栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = chapter.title,
                    fontSize = 12.sp,
                    color = subColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = bookTitle,
                    fontSize = 11.5.sp,
                    color = subColor.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 正文阅读区域
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp)
            ) {
                val density = LocalDensity.current
                val maxWidthPx = with(density) { maxWidth.toPx().toInt() }.coerceAtLeast(200)
                val maxHeightPx = with(density) { maxHeight.toPx().toInt() }.coerceAtLeast(200)
                val textMeasurer = rememberTextMeasurer()

                val bodyStyle = TextStyle(
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.65f).sp,
                    color = fgColor
                )

                val pages = remember(chapter.url, chapter.paragraphs, fontSizeSp, maxWidthPx, maxHeightPx) {
                    paginateChapter(
                        title = chapter.title,
                        paragraphs = chapter.paragraphs,
                        style = bodyStyle,
                        maxWidthPx = maxWidthPx,
                        maxHeightPx = maxHeightPx,
                        measure = { text ->
                            textMeasurer.measure(
                                text = text,
                                style = bodyStyle,
                                constraints = Constraints(maxWidth = maxWidthPx)
                            ).size.height
                        }
                    )
                }

                when (turnMode) {
                    NovelPageTurnMode.VERTICAL -> {
                        val listState = rememberLazyListState()
                        LaunchedEffect(chapter.url) { listState.scrollToItem(0) }
                        LaunchedEffect(ttsIsActive, ttsParagraphIdx, chapter.url) {
                            if (ttsIsActive) {
                                val targetIdx = if (hasChapterTitle && ttsParagraphIdx == 0) 0 else (ttsParagraphIdx - ttsTitleOffset + 1)
                                val maxIdx = chapter.paragraphs.size + 1
                                runCatching { listState.animateScrollToItem(targetIdx.coerceIn(0, maxIdx)) }
                            }
                        }
                        var bottomOverscroll by remember(chapter.url) { mutableFloatStateOf(0f) }
                        val verticalOverscrollConnection = remember(chapter.url, chapter.nextUrl) {
                            object : NestedScrollConnection {
                                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                                    if (!listState.canScrollForward && available.y < 0f && source == NestedScrollSource.UserInput) {
                                        bottomOverscroll += -available.y
                                        if (bottomOverscroll > 110f && (!chapter.nextUrl.isNullOrBlank() || onWebViewLoadChapter != null)) {
                                            bottomOverscroll = 0f
                                            loadChapterByUrl(chapter.nextUrl, direction = "next")
                                        }
                                    } else {
                                        bottomOverscroll = 0f
                                    }
                                    return Offset.Zero
                                }
                            }
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(verticalOverscrollConnection)
                                .pointerInput(chapter.url, chapter.nextUrl, chapter.prevUrl) {
                                    var totalDragX = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { totalDragX = 0f },
                                        onDragEnd = {
                                            if (totalDragX < -90f && (!chapter.nextUrl.isNullOrBlank() || onWebViewLoadChapter != null)) {
                                                loadChapterByUrl(chapter.nextUrl, direction = "next")
                                            } else if (totalDragX > 90f && (!chapter.prevUrl.isNullOrBlank() || onWebViewLoadChapter != null)) {
                                                loadChapterByUrl(chapter.prevUrl, direction = "prev")
                                            }
                                            totalDragX = 0f
                                        },
                                        onHorizontalDrag = { _, dragAmount ->
                                            totalDragX += dragAmount
                                        }
                                    )
                                }
                                .pointerInput(Unit) {
                                    detectTapGestures(onTap = { showControls = !showControls })
                                },
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                val isTitleSpeaking = ttsIsActive && hasChapterTitle && ttsParagraphIdx == 0
                                Text(
                                    text = chapter.title,
                                    fontSize = (fontSizeSp + 4f).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = fgColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isTitleSpeaking) ttsHighlightColor else Color.Transparent)
                                        .clickable(enabled = ttsIsActive && hasChapterTitle) {
                                            ttsPlayer.jumpToParagraph(0, autoPlay = true)
                                        }
                                        .padding(horizontal = if (isTitleSpeaking) 6.dp else 0.dp, vertical = if (isTitleSpeaking) 4.dp else 0.dp)
                                        .padding(bottom = 8.dp)
                                )
                            }
                            itemsIndexed(chapter.paragraphs) { paraIdx, para ->
                                val isSpeaking = ttsIsActive && ttsParagraphIdx == (paraIdx + ttsTitleOffset)
                                Text(
                                    text = "　　$para",
                                    style = bodyStyle,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSpeaking) ttsHighlightColor else Color.Transparent)
                                        .clickable(enabled = ttsIsActive) {
                                            ttsPlayer.jumpToParagraph(paraIdx + ttsTitleOffset, autoPlay = true)
                                        }
                                        .padding(horizontal = if (isSpeaking) 6.dp else 0.dp, vertical = if (isSpeaking) 3.dp else 0.dp)
                                )
                            }
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(
                                        onClick = { loadChapterByUrl(chapter.prevUrl, direction = "prev") },
                                        enabled = !chapter.prevUrl.isNullOrBlank() || onWebViewLoadChapter != null
                                    ) {
                                        Text("上一章", color = fgColor)
                                    }
                                    TextButton(
                                        onClick = { loadChapterByUrl(chapter.nextUrl, direction = "next") },
                                        enabled = !chapter.nextUrl.isNullOrBlank() || onWebViewLoadChapter != null
                                    ) {
                                        Text("下一章", color = fgColor)
                                    }
                                }
                            }
                        }
                    }

                    NovelPageTurnMode.HORIZONTAL -> {
                        val pagerState = rememberPagerState(
                            initialPage = 0,
                            pageCount = { pages.size.coerceAtLeast(1) }
                        )
                        LaunchedEffect(chapter.url) {
                            pagerState.scrollToPage(0)
                        }
                        LaunchedEffect(ttsIsActive, ttsParagraphIdx, pages) {
                            if (ttsIsActive) {
                                val targetPage = findPageForTtsSegment(pages, activeTtsSegment)
                                if (targetPage != null && targetPage in pages.indices && targetPage != pagerState.currentPage) {
                                    runCatching { pagerState.animateScrollToPage(targetPage) }
                                }
                            }
                        }
                        var edgeDragSum by remember(chapter.url, pages.size) { mutableFloatStateOf(0f) }
                        val pagerEdgeNestedScroll = remember(chapter.url, pages.size, chapter.prevUrl, chapter.nextUrl) {
                            object : NestedScrollConnection {
                                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                                    if (source == NestedScrollSource.UserInput) {
                                        if (pagerState.currentPage >= pages.lastIndex && available.x < 0f) {
                                            edgeDragSum += available.x
                                            if (edgeDragSum < -95f && (!chapter.nextUrl.isNullOrBlank() || onWebViewLoadChapter != null)) {
                                                edgeDragSum = 0f
                                                loadChapterByUrl(chapter.nextUrl, direction = "next")
                                            }
                                        } else if (pagerState.currentPage == 0 && available.x > 0f) {
                                            edgeDragSum += available.x
                                            if (edgeDragSum > 95f && (!chapter.prevUrl.isNullOrBlank() || onWebViewLoadChapter != null)) {
                                                edgeDragSum = 0f
                                                loadChapterByUrl(chapter.prevUrl, direction = "prev")
                                            }
                                        } else {
                                            edgeDragSum = 0f
                                        }
                                    }
                                    return Offset.Zero
                                }
                            }
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .nestedScroll(pagerEdgeNestedScroll)
                            ) { pageIdx ->
                                val pageText = pages.getOrNull(pageIdx).orEmpty()
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(pageIdx, pages.size, chapter.prevUrl, chapter.nextUrl) {
                                            detectTapGestures { offset ->
                                                val w = size.width.toFloat()
                                                when {
                                                    offset.x < w * 0.3f -> {
                                                        if (pageIdx > 0) {
                                                            scope.launch { pagerState.animateScrollToPage(pageIdx - 1) }
                                                        } else {
                                                            loadChapterByUrl(chapter.prevUrl, direction = "prev")
                                                        }
                                                    }
                                                    offset.x > w * 0.7f -> {
                                                        if (pageIdx < pages.lastIndex) {
                                                            scope.launch { pagerState.animateScrollToPage(pageIdx + 1) }
                                                        } else {
                                                            loadChapterByUrl(chapter.nextUrl, direction = "next")
                                                        }
                                                    }
                                                    else -> showControls = !showControls
                                                }
                                            }
                                        }
                                ) {
                                    Text(
                                        text = buildHighlightedPageText(pageText, activeTtsSegment, ttsHighlightColor),
                                        style = bodyStyle,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Text(
                                text = "${pagerState.currentPage + 1} / ${pages.size.coerceAtLeast(1)}",
                                fontSize = 11.sp,
                                color = subColor,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(bottom = 4.dp)
                            )
                        }
                    }

                    NovelPageTurnMode.SIMULATION -> {
                        var currentPage by remember(chapter.url, pages.size) { mutableIntStateOf(0) }
                        LaunchedEffect(ttsIsActive, ttsParagraphIdx, pages) {
                            if (ttsIsActive) {
                                val targetPage = findPageForTtsSegment(pages, activeTtsSegment)
                                if (targetPage != null && targetPage in pages.indices) {
                                    currentPage = targetPage
                                }
                            }
                        }
                        val dragOffset = remember { Animatable(0f) }
                        val widthPx = maxWidthPx.toFloat().coerceAtLeast(1f)

                        fun goNextPage() {
                            if (currentPage < pages.lastIndex) {
                                scope.launch {
                                    dragOffset.animateTo(-widthPx, tween(220))
                                    currentPage += 1
                                    dragOffset.snapTo(0f)
                                }
                            } else {
                                loadChapterByUrl(chapter.nextUrl, direction = "next")
                            }
                        }

                        fun goPrevPage() {
                            if (currentPage > 0) {
                                scope.launch {
                                    dragOffset.snapTo(-widthPx)
                                    currentPage -= 1
                                    dragOffset.animateTo(0f, tween(220))
                                }
                            } else {
                                loadChapterByUrl(chapter.prevUrl, direction = "prev")
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(chapter.url, currentPage, pages.size) {
                                    detectTapGestures { offset ->
                                        when {
                                            offset.x < widthPx * 0.3f -> goPrevPage()
                                            offset.x > widthPx * 0.7f -> goNextPage()
                                            else -> showControls = !showControls
                                        }
                                    }
                                }
                                .pointerInput(chapter.url, currentPage, pages.size) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            val cur = dragOffset.value
                                            scope.launch {
                                                if (cur < -widthPx * 0.22f) {
                                                    goNextPage()
                                                } else if (cur > widthPx * 0.22f) {
                                                    dragOffset.animateTo(0f, tween(160))
                                                    goPrevPage()
                                                } else {
                                                    dragOffset.animateTo(0f, tween(180))
                                                }
                                            }
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            scope.launch {
                                                val next = (dragOffset.value + dragAmount).coerceIn(-widthPx, widthPx * 0.35f)
                                                dragOffset.snapTo(next)
                                            }
                                        }
                                    )
                                }
                        ) {
                            // 底层下一页预览
                            val underlyingText = if (dragOffset.value < 0f && currentPage < pages.lastIndex) {
                                pages[currentPage + 1]
                            } else if (dragOffset.value > 0f && currentPage > 0) {
                                pages[currentPage - 1]
                            } else {
                                pages.getOrNull(currentPage).orEmpty()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(bgColor)
                            ) {
                                Text(text = buildHighlightedPageText(underlyingText, activeTtsSegment, ttsHighlightColor), style = bodyStyle)
                            }

                            // 顶层当前页（带模拟翻页阴影与卷边折叠感）
                            val curDrag = dragOffset.value
                            val progress = (abs(curDrag) / widthPx).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .offset { IntOffset(curDrag.roundToInt(), 0) }
                                    .graphicsLayer {
                                        rotationY = if (curDrag < 0f) -progress * 10f else progress * 6f
                                        cameraDistance = 12f * density.density
                                    }
                                    .shadow(elevation = (10f * progress).dp)
                                    .background(bgColor)
                            ) {
                                Text(
                                    text = buildHighlightedPageText(pages.getOrNull(currentPage).orEmpty(), activeTtsSegment, ttsHighlightColor),
                                    style = bodyStyle,
                                    modifier = Modifier.fillMaxSize()
                                )
                                // 书脊/翻页边缘高光阴影
                                if (progress > 0.02f) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .width(18.dp)
                                            .fillMaxHeight()
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.22f * progress))
                                                )
                                            )
                                    )
                                }
                            }

                            Text(
                                text = "${currentPage + 1} / ${pages.size.coerceAtLeast(1)} · 模拟翻页",
                                fontSize = 11.sp,
                                color = subColor,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(bottom = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 加载中遮罩
        if (isLoadingChapter) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("正在加载章节...", fontSize = 14.sp)
                    }
                }
            }
        }

        // 顶部控制栏
        AnimatedVisibility(
            visible = showControls,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp)
                    ) {
                        Text(
                            text = bookTitle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = chapter.title,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            isFavorite = NovelReaderManager.toggleFavorite(context, bookTitle, chapter)
                            if (isFavorite) {
                                enrichFromIntroPageIfNeeded(NovelReaderManager.makeBookId(bookTitle, chapter.url))
                            }
                            Toast.makeText(
                                context,
                                if (isFavorite) "已加入书架" else "已移出书架",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "收藏",
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    if (onOpenWebPage != null && chapter.url.startsWith("http")) {
                        IconButton(
                            onClick = {
                                showControls = false
                                onOpenWebPage(chapter.url)
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = "返回原网页", modifier = Modifier.size(19.dp))
                        }
                    }
                    IconButton(
                        onClick = {
                            showControls = false
                            if (!ttsIsActive) {
                                ttsPlayer.start(chapter.title, chapter.paragraphs)
                            }
                            showTtsSheet = true
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = "听书",
                            tint = if (ttsIsActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = { showCacheDialog = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "缓存小说", modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = {
                            showControls = false
                            showSettingsDialog = true
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "阅读设置", modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = {
                            showControls = false
                            onOpenBookshelf()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.CollectionsBookmark, contentDescription = "书架", modifier = Modifier.size(19.dp))
                    }
                }
            }
        }

        // 底部控制栏
        AnimatedVisibility(
            visible = showControls,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 上一章 / 目录 / 字号 / 下一章
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(
                            onClick = { loadChapterByUrl(chapter.prevUrl, direction = "prev") },
                            enabled = !chapter.prevUrl.isNullOrBlank() || onWebViewLoadChapter != null
                        ) {
                            Text("上一章")
                        }
                        TextButton(
                            onClick = {
                                showControls = false
                                ensureTocLoaded()
                                showTocSheet = true
                            }
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.FormatListBulleted,
                                contentDescription = "目录",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("目录")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val next = (fontSizeSp - 1.5f).coerceAtLeast(14f)
                                        fontSizeSp = next
                                        NovelReaderManager.setFontSizeSp(context, next)
                                    }
                            ) {
                                Text("A-", fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                            Text("${fontSizeSp.toInt()}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val next = (fontSizeSp + 1.5f).coerceAtMost(30f)
                                        fontSizeSp = next
                                        NovelReaderManager.setFontSizeSp(context, next)
                                    }
                            ) {
                                Text("A+", fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                        TextButton(
                            onClick = { loadChapterByUrl(chapter.nextUrl, direction = "next") },
                            enabled = !chapter.nextUrl.isNullOrBlank() || onWebViewLoadChapter != null
                        ) {
                            Text("下一章")
                        }
                    }

                    // 翻页方式切换
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NovelPageTurnMode.entries.forEach { mode ->
                            val selected = turnMode == mode
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        turnMode = mode
                                        NovelReaderManager.setPageTurnMode(context, mode)
                                    }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = mode.label,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // 主题色切换
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NovelReaderTheme.entries.forEach { t ->
                            val selected = readerTheme == t
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(t.bgColor))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        if (t == NovelReaderTheme.DARK && followSystemTheme && !isSystemDark) {
                                            followSystemTheme = false
                                            NovelReaderManager.setFollowSystemTheme(context, false)
                                        }
                                        lightThemePref = t
                                        NovelReaderManager.setTheme(context, t)
                                    }
                                    .padding(vertical = 7.dp)
                            ) {
                                Text(
                                    text = t.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = Color(t.textColor)
                                )
                            }
                        }
                    }
                }
            }
        }
        if (ttsIsActive && !showControls) {
            val totalSegs = (chapter.paragraphs.size + if (chapter.title.isNotBlank()) 1 else 0).coerceAtLeast(1)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (ttsEngineMode == NovelTtsEngineMode.ONLINE) "在线" else "系统"} · ${ttsVoice.label} · ${String.format("%.2g", ttsSpeed)}x",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val timerNote = if (ttsTimerOption.minutes > 0 && ttsRemainingSec > 0) {
                            " · ${ttsRemainingSec / 60}:${String.format("%02d", ttsRemainingSec % 60)}"
                        } else if (ttsTimerOption == NovelTtsTimerOption.CHAPTER_END) {
                            " · 听完本章"
                        } else ""
                        Text(
                            text = "第 ${ttsParagraphIdx + 1}/$totalSegs 段$timerNote",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = { if (ttsIsPlaying) ttsPlayer.pause() else ttsPlayer.resume() },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (ttsIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (ttsIsPlaying) "暂停" else "播放",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { showTtsSheet = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "听书设置", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { ttsPlayer.stop() },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "停止听书", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }


    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("阅读设置") },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("背景跟随系统", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "浅色模式使用自选背景，深色模式自动切换夜间背景",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = followSystemTheme,
                        onCheckedChange = { checked ->
                            followSystemTheme = checked
                            NovelReaderManager.setFollowSystemTheme(context, checked)
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) { Text("完成") }
            }
        )
    }

    if (showTocSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$bookTitle · 章节目录 (${tocList.size})",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        TextButton(
                            onClick = { ensureTocLoaded(force = true) },
                            enabled = !isLoadingToc,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text("刷新", maxLines = 1)
                        }
                        TextButton(
                            onClick = { tocAscending = !tocAscending },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(if (tocAscending) "正序 ↑↓" else "倒序 ↓↑", maxLines = 1)
                        }
                        TextButton(
                            onClick = { showTocSheet = false },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text("关闭", maxLines = 1)
                        }
                    }
                }
                if (isLoadingToc && tocList.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text("正在展开完整目录…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                if (isLoadingToc && tocList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (tocList.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("暂未识别到章节目录", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TextButton(onClick = { ensureTocLoaded(force = true) }) {
                                Text("刷新目录", maxLines = 1)
                            }
                            if (onOpenWebPage != null) {
                                TextButton(onClick = {
                                    showTocSheet = false
                                    onOpenWebPage.invoke(chapter.tocUrl ?: chapter.url)
                                }) {
                                    Text("原网页查看", maxLines = 1)
                                }
                            }
                        }
                    }
                } else {
                    val displayToc = remember(tocList, tocAscending) {
                        if (tocAscending) tocList else tocList.reversed()
                    }
                    val curIdx = findTocIndex(displayToc, chapter.url).coerceAtLeast(0)
                    val curGroup = curIdx / 100
                    var expandedGroups by remember(chapter.url, displayToc.size, tocAscending) {
                        mutableStateOf(setOf(curGroup))
                    }
                    val groupCount = (displayToc.size + 99) / 100
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (gIdx in 0 until groupCount) {
                            val start = gIdx * 100
                            val end = minOf(displayToc.size, start + 100)
                            val isExpanded = gIdx in expandedGroups
                            item(key = "reader_toc_group_$gIdx") {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedGroups = if (isExpanded) expandedGroups - gIdx else expandedGroups + gIdx
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "第 ${start + 1} - $end 章",
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (isExpanded) {
                                items(end - start, key = { offset -> "reader_toc_ch_${start + offset}" }) { offset ->
                                    val idx = start + offset
                                    val item = displayToc[idx]
                                    val isCur = item.url == chapter.url || normalizeChapterUrl(item.url) == normalizeChapterUrl(chapter.url)
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCur) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                showTocSheet = false
                                                loadChapterByUrl(item.url, item.title)
                                            }
                                    ) {
                                        Text(
                                            text = item.title,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isCur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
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

    if (showTtsSheet) {
        val totalSegs = (chapter.paragraphs.size + if (chapter.title.isNotBlank()) 1 else 0).coerceAtLeast(1)
        val ttsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTtsSheet = false },
            sheetState = ttsSheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("听书朗读", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(
                            text = "${chapter.title} · 第 ${ttsParagraphIdx + 1}/$totalSegs 段",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = { showTtsSheet = false }) { Text("收起", maxLines = 1) }
                }

                // 朗读引擎
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NovelTtsEngineMode.entries.forEach { mode ->
                        val selected = ttsEngineMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    ttsEngineMode = mode
                                    ttsPlayer.setEngineMode(mode)
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(
                                    text = mode.label,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // 音色选择（4列×2行）
                Text(
                    text = if (ttsEngineMode == NovelTtsEngineMode.ONLINE) "在线神经音色（8种）" else "预置音色",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NovelTtsVoice.entries.chunked(4).forEach { rowVoices ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowVoices.forEach { voice ->
                                val selected = ttsVoice == voice
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            ttsVoice = voice
                                            ttsPlayer.setVoice(voice)
                                            if (!ttsIsActive) ttsPlayer.start(chapter.title, chapter.paragraphs)
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = voice.label,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = voice.subtitle,
                                            fontSize = 9.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (ttsEngineMode == NovelTtsEngineMode.ONLINE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (ttsCustomApiUrl.isNotBlank()) "当前使用：自定义接口" else "当前使用：内置神经语音",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showCustomTtsApi = !showCustomTtsApi }) {
                            Text(if (showCustomTtsApi) "收起接口" else "自定义接口", fontSize = 11.5.sp, maxLines = 1)
                        }
                    }
                    if (showCustomTtsApi) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = ttsCustomApiUrl,
                                onValueChange = { ttsCustomApiUrl = it },
                                label = { Text("OpenAI 兼容接口地址（留空用内置）", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = ttsCustomApiKey,
                                onValueChange = { ttsCustomApiKey = it },
                                label = { Text("API Key（可选）", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    ttsPlayer.setCustomApiConfig(ttsCustomApiUrl, ttsCustomApiKey)
                                    Toast.makeText(context, "已保存自定义 TTS 接口", Toast.LENGTH_SHORT).show()
                                }) { Text("保存接口", maxLines = 1) }
                                if (ttsCustomApiUrl.isNotBlank() || ttsCustomApiKey.isNotBlank()) {
                                    TextButton(onClick = {
                                        ttsCustomApiUrl = ""
                                        ttsCustomApiKey = ""
                                        ttsPlayer.setCustomApiConfig("", "")
                                    }) { Text("恢复内置", color = MaterialTheme.colorScheme.error, maxLines = 1) }
                                }
                            }
                        }
                    }
                }

                if (ttsEngineMode == NovelTtsEngineMode.SYSTEM && ttsUsingMaleFallback) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "当前设备系统 TTS 未检测到中文男声语音包，已临时回退到「$ttsActiveVoiceLabel」。可在系统设置→文字转语音中下载/切换男声引擎，或在下方手动选择已安装语音包（对应推荐音色：${ttsVoice.edgeNeuralId}）。",
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
                if (ttsEngineMode == NovelTtsEngineMode.SYSTEM && ttsSystemVoices.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("系统语音包", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("当前：$ttsActiveVoiceLabel", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val autoSelected = ttsCustomVoice.isBlank()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (autoSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    ttsCustomVoice = ""
                                    ttsPlayer.setCustomVoice("")
                                }
                        ) {
                            Text(
                                text = "自动匹配",
                                fontSize = 11.5.sp,
                                fontWeight = if (autoSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (autoSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                        ttsSystemVoices.forEach { sysVoice ->
                            val selected = ttsCustomVoice == sysVoice.name
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        ttsCustomVoice = sysVoice.name
                                        ttsPlayer.setCustomVoice(sysVoice.name)
                                        if (!ttsIsActive) ttsPlayer.start(chapter.title, chapter.paragraphs)
                                    }
                            ) {
                                Text(
                                    text = sysVoice.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // 语速
                Text("语速", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { sp ->
                        val selected = abs(ttsSpeed - sp) < 0.05f
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    ttsSpeed = sp
                                    ttsPlayer.setSpeed(sp)
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(
                                    text = "${sp.toString().trimEnd('0').trimEnd('.')}x",
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // 定时关闭
                Text("定时关闭", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NovelTtsTimerOption.entries.forEach { opt ->
                        val selected = ttsTimerOption == opt
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    ttsTimerOption = opt
                                    ttsRemainingSec = if (opt.minutes > 0) opt.minutes * 60 else 0
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(
                                    text = opt.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // 播放控制
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { ttsPlayer.skipParagraph(-1) }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一段")
                    }
                    Button(
                        onClick = {
                            if (ttsIsPlaying) ttsPlayer.pause()
                            else if (ttsIsActive) ttsPlayer.resume()
                            else ttsPlayer.start(chapter.title, chapter.paragraphs)
                        },
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Icon(
                            imageVector = if (ttsIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (ttsIsPlaying) "暂停朗读" else "继续朗读", maxLines = 1)
                    }
                    IconButton(onClick = { ttsPlayer.skipParagraph(1) }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "下一段")
                    }
                    TextButton(onClick = {
                        ttsPlayer.stop()
                        showTtsSheet = false
                    }) {
                        Text("停止", color = MaterialTheme.colorScheme.error, maxLines = 1)
                    }
                }
            }
        }
    }

    if (showCacheDialog) {
        var cacheCountInput by remember(showCacheDialog) { mutableStateOf("50") }
        AlertDialog(
            onDismissRequest = { if (!isCaching) showCacheDialog = false },
            title = { Text("缓存小说章节") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isCaching) cacheProgressText else "从当前章节起向后自动抓取并离线缓存：",
                        fontSize = 13.5.sp
                    )
                    if (isCaching) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        OutlinedTextField(
                            value = cacheCountInput,
                            onValueChange = { v -> cacheCountInput = v.filter { it.isDigit() }.take(4) },
                            label = { Text("缓存章数") },
                            suffix = { Text("章") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (!isCaching) {
                    TextButton(onClick = {
                        val count = cacheCountInput.trim().toIntOrNull() ?: 0
                        if (count <= 0) {
                            Toast.makeText(context, "请输入大于 0 的章数", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        isCaching = true
                        cacheProgressText = "准备缓存..."
                        scope.launch {
                            val saved = NovelReaderManager.cacheChapters(
                                context = context,
                                bookTitle = bookTitle,
                                startChapter = chapter,
                                maxCount = count,
                                onProgress = { cur, total ->
                                    cacheProgressText = "正在缓存第 $cur / $total 章..."
                                }
                            )
                            isCaching = false
                            showCacheDialog = false
                            Toast.makeText(context, "已新增缓存 $saved 章（可在书架查看）", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("开始缓存") }
                }
            },
            dismissButton = {
                if (!isCaching) {
                    TextButton(onClick = { showCacheDialog = false }) { Text("关闭") }
                }
            }
        )
    }
}

@Composable
fun NovelBookshelfOverlay(
    onClose: () -> Unit,
    onOpenBook: (NovelBookEntry, NovelChapterData) -> Unit
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var books by remember { mutableStateOf(NovelReaderManager.getBookshelf(context)) }
    var filterTab by remember { mutableIntStateOf(0) } // 0: 全部, 1: 已收藏, 2: 已缓存
    var isOpening by remember { mutableStateOf(false) }

    val filtered = remember(books, filterTab) {
        when (filterTab) {
            1 -> books.filter { it.isFavorite }
            2 -> books.filter { it.cachedChapters.isNotEmpty() }
            else -> books
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(55f),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                }
                Text(
                    text = "小说书架",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("全部 (${books.size})", "已收藏 (${books.count { it.isFavorite }})", "已缓存 (${books.count { it.cachedChapters.isNotEmpty() }})").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = filterTab == idx,
                        onClick = { filterTab = idx },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Rounded.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "书架暂无小说，在阅读模式点击收藏或缓存即可加入",
                            fontSize = 13.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { book ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    if (isOpening) return@clickable
                                    val cachedMatch = book.cachedChapters.firstOrNull { it.url == book.currentChapterUrl }
                                        ?: book.cachedChapters.firstOrNull()
                                    if (cachedMatch != null) {
                                        onOpenBook(book, cachedMatch)
                                    } else {
                                        isOpening = true
                                        scope.launch {
                                            val fetched = NovelReaderManager.fetchChapter(book.currentChapterUrl)
                                            isOpening = false
                                            if (fetched != null) {
                                                onOpenBook(book, fetched)
                                            } else {
                                                Toast.makeText(context, "章节加载失败，请检查网络", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.MenuBook,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = book.bookTitle,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "读至：${book.currentChapterTitle}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (book.isFavorite) {
                                            Text("已收藏", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                        }
                                        if (book.cachedChapters.isNotEmpty()) {
                                            Text("已缓存 ${book.cachedChapters.size} 章", fontSize = 11.sp, color = MaterialTheme.colorScheme.tertiary)
                                        }
                                        if (book.sourceHost.isNotBlank()) {
                                            Text(book.sourceHost, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                IconButton(onClick = {
                                    NovelReaderManager.deleteBook(context, book.id)
                                    books = NovelReaderManager.getBookshelf(context)
                                }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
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

private fun findCleanBreakIndex(text: String, maxLen: Int): Int {
    if (maxLen >= text.length) return text.length
    val breakChars = setOf('。', '！', '？', '；', '”', '’', '）', '】', '.', '!', '?', ';')
    val softChars = setOf('，', '、', '：', ',')
    val minHard = (maxLen * 0.72f).toInt().coerceAtLeast(1)
    for (i in maxLen downTo minHard) {
        if (text[i - 1] in breakChars) return i
    }
    val minSoft = (maxLen * 0.80f).toInt().coerceAtLeast(1)
    for (i in maxLen downTo minSoft) {
        if (text[i - 1] in softChars) return i
    }
    return maxLen
}

private fun paginateChapter(
    title: String,
    paragraphs: List<String>,
    style: TextStyle,
    maxWidthPx: Int,
    maxHeightPx: Int,
    measure: (String) -> Int
): List<String> {
    val safeHeight = (maxHeightPx - 20).coerceAtLeast(120)
    val items = buildList {
        add(title)
        paragraphs.forEach { add("　　$it") }
    }
    val pages = mutableListOf<String>()
    val current = StringBuilder()

    for (rawItem in items) {
        var remaining = rawItem
        var firstChunk = true
        while (remaining.isNotEmpty()) {
            val sep = if (current.isEmpty()) "" else if (firstChunk) "\n\n" else "\n"
            val candidate = if (current.isEmpty()) remaining else "${current}$sep$remaining"
            if (measure(candidate) <= safeHeight) {
                current.append(sep).append(remaining)
                break
            }

            // 尝试将当前段落的前半部分填入本页剩余空间，避免留下大片空白
            if (current.isNotEmpty()) {
                val base = "${current}$sep"
                var lo = 1
                var hi = remaining.length
                var fit = 0
                while (lo <= hi) {
                    val mid = (lo + hi) / 2
                    if (measure(base + remaining.substring(0, mid)) <= safeHeight) {
                        fit = mid
                        lo = mid + 1
                    } else {
                        hi = mid - 1
                    }
                }
                if (fit >= 16 || fit >= remaining.length) {
                    val cut = findCleanBreakIndex(remaining, fit)
                    val part = remaining.substring(0, cut).trimEnd()
                    if (part.isNotEmpty()) {
                        current.append(sep).append(part)
                    }
                    pages.add(current.toString())
                    current.clear()
                    remaining = remaining.substring(cut).trimStart('\n')
                    firstChunk = false
                    continue
                }
                pages.add(current.toString())
                current.clear()
            }

            // 当前页为空：整段放得下直接放入，否则按字符二分并优先标点断句
            if (measure(remaining) <= safeHeight) {
                current.append(remaining)
                break
            } else {
                var lo = 1
                var hi = remaining.length
                var best = 1
                while (lo <= hi) {
                    val mid = (lo + hi) / 2
                    if (measure(remaining.substring(0, mid)) <= safeHeight) {
                        best = mid
                        lo = mid + 1
                    } else {
                        hi = mid - 1
                    }
                }
                val cut = findCleanBreakIndex(remaining, best)
                pages.add(remaining.substring(0, cut).trimEnd())
                remaining = remaining.substring(cut).trimStart('\n')
                firstChunk = false
            }
        }
    }
    if (current.isNotEmpty()) {
        pages.add(current.toString())
    }
    return if (pages.isEmpty()) listOf(title) else pages
}

private fun findPageForTtsSegment(pages: List<String>, activeSegment: String?): Int? {
    val seg = activeSegment?.trim().orEmpty()
    if (seg.isEmpty() || pages.isEmpty()) return null
    val exactIdx = pages.indexOfFirst { it.contains(seg) }
    if (exactIdx >= 0) return exactIdx
    if (seg.length > 14) {
        val probe = seg.take(14)
        val partialIdx = pages.indexOfFirst { it.contains(probe) }
        if (partialIdx >= 0) return partialIdx
    }
    return null
}

private fun buildHighlightedPageText(
    pageText: String,
    activeSegment: String?,
    highlightColor: Color
): AnnotatedString {
    val seg = activeSegment?.trim().orEmpty()
    if (seg.isEmpty() || pageText.isEmpty()) return AnnotatedString(pageText)
    var start = pageText.indexOf(seg)
    var length = seg.length
    if (start < 0 && seg.length > 14) {
        val probe = seg.take(14)
        start = pageText.indexOf(probe)
        if (start >= 0) {
            val endNl = pageText.indexOf("\n\n", start)
            length = if (endNl > start) (endNl - start) else (pageText.length - start)
        }
    }
    if (start < 0 || start + length > pageText.length) return AnnotatedString(pageText)
    return buildAnnotatedString {
        append(pageText.substring(0, start))
        withStyle(SpanStyle(background = highlightColor)) {
            append(pageText.substring(start, start + length))
        }
        append(pageText.substring(start + length))
    }
}
