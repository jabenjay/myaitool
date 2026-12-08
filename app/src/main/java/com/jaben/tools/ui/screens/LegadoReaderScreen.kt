package com.jaben.tools.ui.screens

import com.jaben.tools.ui.components.isolatedVerticalBounce
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import kotlin.math.roundToInt
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaben.tools.data.LegadoBookSource
import com.jaben.tools.data.LegadoBookSourceManager
import com.jaben.tools.data.LegadoHotRankBook
import com.jaben.tools.data.LegadoSavedImport
import com.jaben.tools.data.LegadoSearchBook
import com.jaben.tools.data.LegadoTocChapter
import com.jaben.tools.data.NovelBookEntry
import com.jaben.tools.data.NovelChapterData
import com.jaben.tools.data.NovelReaderManager
import com.jaben.tools.ui.components.NovelReaderOverlay
import com.jaben.tools.ui.theme.LocalAppThemeVisuals
import com.jaben.tools.ui.theme.liquidGlassSurface
import com.jaben.tools.ui.theme.liquidPress
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LegadoReaderScreen(
    initialTab: Int = 0,
    onOpenBrowser: ((String) -> Unit)? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val visuals = LocalAppThemeVisuals.current

    // 0 = 书城 (左侧), 1 = 书架 (右侧)
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var sources by remember { mutableStateOf<List<LegadoBookSource>>(emptyList()) }
    var subscriptionUrl by remember { mutableStateOf(LegadoBookSourceManager.getSubscriptionUrl(context)) }
    var activeSourceName by remember { mutableStateOf(LegadoBookSourceManager.getActiveSourceName(context)) }
    var showSourcePickerDialog by remember { mutableStateOf(false) }
    var isSyncingSources by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var legadoSearchHistory by remember { mutableStateOf(LegadoBookSourceManager.getSearchHistory(context)) }
    var showLegadoSearchHistory by remember { mutableStateOf(false) }
    var isLegadoSearchFocused by remember { mutableStateOf(false) }
    val isLegadoImeVisible = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    var prevLegadoImeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isLegadoImeVisible) {
        if (isLegadoImeVisible && !prevLegadoImeVisible) {
            if (isLegadoSearchFocused && legadoSearchHistory.isNotEmpty()) {
                showLegadoSearchHistory = true
            }
        } else if (!isLegadoImeVisible && prevLegadoImeVisible) {
            showLegadoSearchHistory = false
            if (isLegadoSearchFocused) {
                focusManager.clearFocus()
            }
        }
        prevLegadoImeVisible = isLegadoImeVisible
    }
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<LegadoSearchBook>>(emptyList()) }
    var showShelfAddMenu by remember { mutableStateOf(false) }
    var selectedExploreSourceIdx by remember { mutableIntStateOf(0) }
    var hotBoardKey by remember { mutableStateOf("yuepiao") }
    var hotBooks by remember { mutableStateOf<List<LegadoHotRankBook>>(emptyList()) }
    var isLoadingHotRank by remember { mutableStateOf(false) }

    var bookshelf by remember { mutableStateOf<List<NovelBookEntry>>(emptyList()) }
    var shelfMenuBook by remember { mutableStateOf<NovelBookEntry?>(null) }
    var editingShelfBook by remember { mutableStateOf<NovelBookEntry?>(null) }
    var pendingDeleteShelfBook by remember { mutableStateOf<NovelBookEntry?>(null) }
    var editBookTitleDraft by remember { mutableStateOf("") }
    var editBookCoverDraft by remember { mutableStateOf("") }
    val coverImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val target = editingShelfBook
        if (uri != null && target != null) {
            runCatching {
                val dir = java.io.File(context.filesDir, "book_covers").apply { mkdirs() }
                val safeName = target.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val dest = java.io.File(dir, "${safeName}_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                if (dest.exists() && dest.length() > 0L) {
                    editBookCoverDraft = "file://${dest.absolutePath}"
                }
            }
        }
    }

    val localBookPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val rawName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull().orEmpty().ifBlank { uri.lastPathSegment.orEmpty().substringAfterLast('/') }
            val isEpub = rawName.lowercase(java.util.Locale.ROOT).endsWith(".epub")
            val bookTitle = rawName.replace(Regex("\\.(txt|epub)$", RegexOption.IGNORE_CASE), "").trim()
            scope.launch {
                val entry = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                        if (bytes.isEmpty()) null
                        else NovelReaderManager.importLocalBook(context, bookTitle, bytes, isEpub = isEpub)
                    }.getOrNull()
                }
                if (entry != null) {
                    bookshelf = NovelReaderManager.getBookshelf(context)
                    Toast.makeText(context, "已导入《${entry.bookTitle}》(${entry.cachedChapters.size}章)", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "导入失败，请确认文件为 TXT 或 EPUB 格式", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val isInSearchResultsPage = selectedTab == 0 && (searchResults.isNotEmpty() || isSearching || hasSearched)
    BackHandler(enabled = isInSearchResultsPage) {
        searchResults = emptyList()
        searchQuery = ""
        isSearching = false
        hasSearched = false
    }
    var showSourcesSheet by remember { mutableStateOf(false) }
    var searchThreads by remember { mutableIntStateOf(LegadoBookSourceManager.getSearchThreads(context)) }
    var maxConcurrentDownloads by remember { mutableIntStateOf(LegadoBookSourceManager.getMaxConcurrentDownloads(context)) }
    var showAddSubMenuDialog by remember { mutableStateOf(false) }
    var showAddSubUrlDialog by remember { mutableStateOf(false) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var savedImports by remember { mutableStateOf<List<LegadoSavedImport>>(emptyList()) }
    var orderedSubscriptions by remember { mutableStateOf<List<LegadoBookSourceManager.LegadoSubscriptionItem>>(emptyList()) }
    var pasteImportName by remember { mutableStateOf("") }
    var pasteSubUrl by remember { mutableStateOf("") }
    var isImportingSubUrl by remember { mutableStateOf(false) }
    var subImportStatusText by remember { mutableStateOf("") }
    var subImportJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var pasteJsonText by remember { mutableStateOf("") }
    var renamingImport by remember { mutableStateOf<LegadoSavedImport?>(null) }
    var deletingSubscriptionTarget by remember { mutableStateOf<LegadoBookSourceManager.LegadoSubscriptionItem?>(null) }
    var renameImportDraft by remember { mutableStateOf("") }
    var editImportUrlDraft by remember { mutableStateOf("") }
    var editImportJsonDraft by remember { mutableStateOf("") }
    var isSavingEditedImport by remember { mutableStateOf(false) }
    var editImportStatusText by remember { mutableStateOf("") }
    val jsonFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileDisplayName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull().orEmpty()
                .ifBlank { uri.lastPathSegment.orEmpty().substringAfterLast('/') }
                .replace(Regex("\\.(json|txt)$", RegexOption.IGNORE_CASE), "")
                .trim()
            scope.launch {
                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                        require(text.isNotBlank()) { "所选文件内容为空" }
                        text to LegadoBookSourceManager.importSourcesFromText(context, text, fileDisplayName.ifBlank { null }).getOrThrow()
                    }
                }
                res.onSuccess { (_, parsed) ->
                    sources = parsed
                    val (imp, ord) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        LegadoBookSourceManager.loadSavedImports(context) to LegadoBookSourceManager.getOrderedSubscriptions(context)
                    }
                    savedImports = imp
                    orderedSubscriptions = ord
                    imp.firstOrNull()?.let { LegadoBookSourceManager.setActiveSourceName(context, it.name); activeSourceName = it.name }
                    showPasteJsonDialog = false
                    pasteJsonText = ""
                    pasteImportName = ""
                    Toast.makeText(context, "已从文件导入 ${parsed.size} 条书源", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, "导入失败: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var activeDetailBook by remember { mutableStateOf<LegadoSearchBook?>(null) }
    var expandedTocGroups by remember(activeDetailBook?.bookUrl) { mutableStateOf<Set<Int>>(emptySet()) }
    var detailToc by remember { mutableStateOf<List<LegadoTocChapter>>(emptyList()) }
    var isLoadingToc by remember { mutableStateOf(false) }

    var activeReaderBookTitle by remember { mutableStateOf("") }
    var activeReaderChapter by remember { mutableStateOf<NovelChapterData?>(null) }
    var activeReaderSource by remember { mutableStateOf<LegadoBookSource?>(null) }
    var activeReaderToc by remember { mutableStateOf<List<LegadoTocChapter>>(emptyList()) }

    fun reloadBookshelf() {
        val loaded = NovelReaderManager.getBookshelf(context)
        bookshelf = loaded
        val missing = loaded.filter { it.coverUrl.isBlank() && (!it.tocUrl.isNullOrBlank() || it.currentChapterUrl.startsWith("http")) }
        if (missing.isNotEmpty()) {
            scope.launch {
                var changed = false
                for (entry in missing.take(12)) {
                    val targetUrl = entry.tocUrl?.takeIf { it.isNotBlank() } ?: entry.currentChapterUrl
                    val src = sources.firstOrNull { it.bookSourceUrl == entry.sourceUrl }
                        ?: sources.firstOrNull { entry.sourceHost.isNotBlank() && it.bookSourceUrl.contains(entry.sourceHost) }
                    val cover = LegadoBookSourceManager.fetchCoverFallback(src, targetUrl)
                        .ifBlank { LegadoBookSourceManager.scrapeCoverUrlByTitle(entry.bookTitle) }
                    if (cover.isNotBlank()) {
                        NovelReaderManager.updateBookCover(context, entry.id, cover)
                        changed = true
                    }
                }
                if (changed) {
                    bookshelf = NovelReaderManager.getBookshelf(context)
                }
            }
        }
    }

    LaunchedEffect(hotBoardKey) {
        isLoadingHotRank = true
        hotBooks = emptyList()
        hotBooks = LegadoBookSourceManager.fetchHotRank(hotBoardKey)
        isLoadingHotRank = false
    }

    LaunchedEffect(Unit) {
        val (initSources, initShelf, initImports, initOrdered) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            listOf(
                LegadoBookSourceManager.loadSources(context),
                NovelReaderManager.getBookshelf(context),
                LegadoBookSourceManager.loadSavedImports(context),
                LegadoBookSourceManager.getOrderedSubscriptions(context)
            )
        }
        @Suppress("UNCHECKED_CAST")
        sources = initSources as List<LegadoBookSource>
        @Suppress("UNCHECKED_CAST")
        bookshelf = initShelf as List<NovelBookEntry>
        @Suppress("UNCHECKED_CAST")
        savedImports = initImports as List<LegadoSavedImport>
        @Suppress("UNCHECKED_CAST")
        orderedSubscriptions = initOrdered as List<LegadoBookSourceManager.LegadoSubscriptionItem>
        if (sources.isEmpty()) {
            isSyncingSources = true
            LegadoBookSourceManager.syncAllPresets(context)
                .onSuccess { loaded ->
                    sources = loaded
                    subscriptionUrl = LegadoBookSourceManager.getSubscriptionUrl(context)
                }
            isSyncingSources = false
        }
    }

    fun openBookDetail(book: LegadoSearchBook) {
        activeDetailBook = book
        detailToc = emptyList()
        isLoadingToc = true
        val src = sources.firstOrNull { it.bookSourceUrl == book.sourceUrl }
        scope.launch {
            if (src != null) {
                val detail = LegadoBookSourceManager.fetchBookDetailAndToc(src, book)
                activeDetailBook = detail.book
                detailToc = detail.toc
            }
            isLoadingToc = false
        }
    }

    fun addBookToShelf(book: LegadoSearchBook, chapter: NovelChapterData?) {
        val ch = chapter ?: NovelChapterData(
            url = book.bookUrl,
            title = book.lastChapter.ifBlank { "目录" },
            paragraphs = emptyList(),
            tocUrl = book.bookUrl
        )
        val bookId = NovelReaderManager.makeBookId(book.name, ch.url)
        if (!NovelReaderManager.isFavorite(context, bookId)) {
            NovelReaderManager.toggleFavorite(context, book.name, ch, coverUrl = book.coverUrl, sourceUrl = book.sourceUrl)
        } else {
            NovelReaderManager.updateReadingProgress(context, book.name, ch, coverUrl = book.coverUrl, sourceUrl = book.sourceUrl)
        }
        reloadBookshelf()
    }

    fun openChapterInReader(book: LegadoSearchBook, toc: List<LegadoTocChapter>, index: Int) {
        val ch = toc.getOrNull(index) ?: return
        val src = sources.firstOrNull { it.bookSourceUrl == book.sourceUrl }
        val prev = toc.getOrNull(index - 1)?.url
        val next = toc.getOrNull(index + 1)?.url
        scope.launch {
            Toast.makeText(context, "正在加载章节...", Toast.LENGTH_SHORT).show()
            val loaded = LegadoBookSourceManager.fetchChapter(
                source = src,
                chapterUrl = ch.url,
                chapterTitleHint = ch.title,
                prevUrl = prev,
                nextUrl = next,
                tocUrl = book.bookUrl
            )
            if (loaded != null) {
                activeDetailBook = null
                activeReaderSource = src
                activeReaderToc = toc
                activeReaderBookTitle = book.name
                activeReaderChapter = loaded
                addBookToShelf(book, loaded)
            } else {
                Toast.makeText(context, "章节正文解析失败，请切换书源重试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openShelfEntry(entry: NovelBookEntry) {
        val src = sources.firstOrNull { it.bookSourceUrl == entry.sourceUrl }
            ?: sources.firstOrNull { entry.sourceHost.isNotBlank() && it.bookSourceUrl.contains(entry.sourceHost) }
        val cached = entry.cachedChapters.firstOrNull { it.url == entry.currentChapterUrl }
            ?: entry.cachedChapters.lastOrNull()
        if (cached != null && cached.paragraphs.isNotEmpty()) {
            activeReaderSource = src
            activeReaderToc = emptyList()
            activeReaderBookTitle = entry.bookTitle
            activeReaderChapter = cached
            val tocUrl = entry.tocUrl ?: cached.tocUrl
            if (!tocUrl.isNullOrBlank()) {
                scope.launch {
                    val toc = if (src != null) LegadoBookSourceManager.fetchToc(src, tocUrl) else LegadoBookSourceManager.fetchTocFallback(tocUrl)
                    if (toc.isNotEmpty()) activeReaderToc = toc
                }
            }
            return
        }
        scope.launch {
            Toast.makeText(context, "正在加载书籍内容...", Toast.LENGTH_SHORT).show()
            val tocUrl = entry.tocUrl?.takeIf { it.isNotBlank() } ?: entry.currentChapterUrl
            val toc = if (tocUrl.isNotBlank()) {
                if (src != null) LegadoBookSourceManager.fetchToc(src, tocUrl) else LegadoBookSourceManager.fetchTocFallback(tocUrl)
            } else emptyList()

            val needsFirstChapter = entry.currentChapterUrl == entry.tocUrl || entry.currentChapterUrl == tocUrl
            val targetIdx = if (needsFirstChapter) 0 else toc.indexOfFirst { it.url == entry.currentChapterUrl }
            val targetCh = toc.getOrNull(targetIdx)
            val targetUrl = targetCh?.url ?: if (!needsFirstChapter) entry.currentChapterUrl else ""

            val loaded = if (targetUrl.isNotBlank()) {
                LegadoBookSourceManager.fetchChapter(
                    source = src,
                    chapterUrl = targetUrl,
                    chapterTitleHint = targetCh?.title ?: entry.currentChapterTitle,
                    prevUrl = if (targetIdx > 0) toc.getOrNull(targetIdx - 1)?.url else null,
                    nextUrl = if (targetIdx >= 0) toc.getOrNull(targetIdx + 1)?.url else null,
                    tocUrl = tocUrl
                )
            } else null

            if (loaded != null) {
                activeReaderSource = src
                activeReaderToc = toc
                activeReaderBookTitle = entry.bookTitle
                activeReaderChapter = loaded
                NovelReaderManager.updateReadingProgress(context, entry.bookTitle, loaded, coverUrl = entry.coverUrl, sourceUrl = entry.sourceUrl)
                reloadBookshelf()
            } else {
                Toast.makeText(context, "章节加载失败，请检查网络或书源", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 顶部栏：返回 + 左侧书城/右侧书架切换 + 书源管理
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (isInSearchResultsPage) {
                        searchResults = emptyList()
                        searchQuery = ""
                        isSearching = false
                        hasSearched = false
                    } else {
                        onBack()
                    }
                },
                modifier = Modifier.liquidPress()
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }

            // 左侧书城 / 右侧书架 分段胶囊
            Surface(
                shape = CircleShape,
                color = visuals.cardContainerColor,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .height(42.dp)
                    .liquidGlassSurface(21.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0 to "书城", 1 to "书架 (${bookshelf.size})").forEach { (idx, label) ->
                        val active = selectedTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                                )
                                .clickable {
                                    selectedTab = idx
                                    if (idx == 1) reloadBookshelf()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else visuals.cardContentColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = { showSourcesSheet = true },
                modifier = Modifier.liquidPress()
            ) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = "书城设置",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        AnimatedContent(
            targetState = selectedTab,
            label = "legadoTabContent",
            modifier = Modifier.weight(1f)
        ) { tab ->
            if (tab == 0) {
                // 左侧：书城
                val enabledCount = sources.count { it.enabled }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 搜索框 + 状态条
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = visuals.cardContainerColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(22.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("搜索书名或作者", fontSize = 13.sp) },
                                    singleLine = true,
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    trailingIcon = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (searchQuery.isNotEmpty()) {
                                                IconButton(onClick = {
                                                    searchQuery = ""
                                                    searchResults = emptyList()
                                                    isSearching = false
                                                    hasSearched = false
                                                }) {
                                                    Icon(Icons.Rounded.Close, contentDescription = "清空")
                                                }
                                            }
                                            TextButton(
                                                enabled = !isSearching && searchQuery.isNotBlank(),
                                                onClick = {
                                                    showLegadoSearchHistory = false
                                                                                                        legadoSearchHistory = LegadoBookSourceManager.addSearchHistory(context, searchQuery)
                                                    focusManager.clearFocus()
                                                    scope.launch {
                                                        isSearching = true
                                                        hasSearched = true
                                                        val res = LegadoBookSourceManager.searchAllEnabled(sources, searchQuery, threads = searchThreads)
                                                        searchResults = res
                                                        isSearching = false
                                                        if (res.isEmpty()) {
                                                            Toast.makeText(context, "未搜到相关书籍，可尝试切换书源后重试", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                }
                                            ) {
                                                Text("搜索", fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            showLegadoSearchHistory = false
                                                                                        focusManager.clearFocus()
                                            if (searchQuery.isNotBlank()) {
                                                legadoSearchHistory = LegadoBookSourceManager.addSearchHistory(context, searchQuery)
                                                scope.launch {
                                                    isSearching = true
                                                        hasSearched = true
                                                    val res = LegadoBookSourceManager.searchAllEnabled(sources, searchQuery, threads = searchThreads)
                                                    searchResults = res
                                                    isSearching = false
                                                    if (res.isEmpty()) {
                                                        Toast.makeText(context, "未搜到相关书籍，可尝试切换书源后重试", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                        }
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { fs ->
                                            isLegadoSearchFocused = fs.isFocused
                                            if (fs.isFocused && legadoSearchHistory.isNotEmpty()) {
                                                showLegadoSearchHistory = true
                                            } else if (!fs.isFocused) {
                                                showLegadoSearchHistory = false
                                            }
                                        }
                                )
                                val qTrimHist = searchQuery.trim()
                                val matchedLegadoHistory = if (qTrimHist.isEmpty()) legadoSearchHistory else legadoSearchHistory.filter { it.contains(qTrimHist, ignoreCase = true) }
                                if (showLegadoSearchHistory && matchedLegadoHistory.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp)
                                            .heightIn(max = (matchedLegadoHistory.size.coerceAtMost(5) * 40).dp)
                                    ) {
                                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                                            items(matchedLegadoHistory.size) { idx ->
                                                val hist = matchedLegadoHistory[idx]
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            searchQuery = hist
                                                            showLegadoSearchHistory = false
                                                            legadoSearchHistory = LegadoBookSourceManager.addSearchHistory(context, hist)
                                                            focusManager.clearFocus()
                                                            scope.launch {
                                                                isSearching = true
                                                                hasSearched = true
                                                                val res = LegadoBookSourceManager.searchAllEnabled(sources, hist, threads = searchThreads)
                                                                searchResults = res
                                                                isSearching = false
                                                                if (res.isEmpty()) {
                                                                    Toast.makeText(context, "未搜到相关书籍，可尝试切换书源后重试", Toast.LENGTH_SHORT).show()
                                                                }
                                                            }
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                                            legadoSearchHistory = LegadoBookSourceManager.removeSearchHistory(context, hist)
                                                            if (legadoSearchHistory.isEmpty()) showLegadoSearchHistory = false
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
                                                if (idx < matchedLegadoHistory.lastIndex) {
                                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isSyncingSources) "正在同步书源..." else "已订阅 $enabledCount/${sources.size} 个书源",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { showSourcesSheet = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("管理订阅", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    if (isSearching || isSyncingSources) {
                        var showSlowHint by remember(isSearching, isSyncingSources) { mutableStateOf(false) }
                        LaunchedEffect(isSearching, isSyncingSources) {
                            if (isSearching && !isSyncingSources) {
                                showSlowHint = false
                                while (true) {
                                    kotlinx.coroutines.delay(5000L)
                                    showSlowHint = !showSlowHint
                                }
                            } else {
                                showSlowHint = false
                            }
                        }
                        val loadingHint = when {
                            isSyncingSources -> "正在拉取书源订阅..."
                            showSlowHint -> "书源越多搜索速度越慢，但结果可能更全"
                            else -> "正在搜索各书源..."
                        }
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 24.dp)
                            ) {
                                CircularProgressIndicator()
                                AnimatedContent(targetState = loadingHint, label = "legado_search_hint") { hint ->
                                    Text(
                                        text = hint,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else if (searchResults.isEmpty()) {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (sources.isEmpty()) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = visuals.cardContainerColor,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .liquidGlassSurface(18.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "尚未加载书源，同步后即可点击热榜搜书",
                                                fontSize = 12.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        isSyncingSources = true
                                                        LegadoBookSourceManager.syncSubscription(context)
                                                            .onSuccess { sources = it }
                                                            .onFailure { Toast.makeText(context, "同步失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                                        isSyncingSources = false
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text("同步书源", fontSize = 12.sp, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "起点中文网 · 阅读热榜",
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = visuals.cardContentColor
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                isLoadingHotRank = true
                                                hotBooks = LegadoBookSourceManager.fetchHotRank(hotBoardKey)
                                                isLoadingHotRank = false
                                            }
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新热榜", modifier = Modifier.size(17.dp))
                                    }
                                }
                            }

                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "yuepiao" to "月票榜",
                                        "hotsales" to "畅销榜",
                                        "recom" to "推荐榜"
                                    ).forEach { (key, title) ->
                                        FilterChip(
                                            selected = hotBoardKey == key,
                                            onClick = { hotBoardKey = key },
                                            label = { Text(title, fontSize = 12.sp, maxLines = 1) }
                                        )
                                    }
                                }
                            }

                            if (isLoadingHotRank && hotBooks.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                    }
                                }
                            } else {
                                items(hotBooks, key = { "${hotBoardKey}_${it.rank}_${it.title}" }) { item ->
                                    val badgeColor = when (item.rank) {
                                        1 -> Color(0xFFF59E0B)
                                        2 -> Color(0xFF94A3B8)
                                        3 -> Color(0xFFD97706)
                                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = visuals.cardContainerColor,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .liquidPress(pressedScale = 0.985f)
                                            .liquidGlassSurface(18.dp)
                                            .clickable {
                                                focusManager.clearFocus()
                                                searchQuery = item.title
                                                scope.launch {
                                                    isSearching = true
                                                        hasSearched = true
                                                    val res = LegadoBookSourceManager.searchAllEnabled(sources, item.title, threads = searchThreads)
                                                    searchResults = res
                                                    isSearching = false
                                                    if (res.isEmpty()) {
                                                        Toast.makeText(context, "未搜到相关书籍，可尝试切换书源后重试", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(badgeColor.copy(alpha = 0.16f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${item.rank}",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor
                                                )
                                            }
                                            HotBookCoverThumb(
                                                title = item.title,
                                                author = item.author,
                                                coverUrl = item.coverUrl,
                                                modifier = Modifier.size(width = 38.dp, height = 52.dp)
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = item.title,
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = visuals.cardContentColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val meta = listOfNotNull(
                                                    item.author.takeIf { it.isNotBlank() },
                                                    item.category.takeIf { it.isNotBlank() }
                                                ).joinToString(" · ")
                                                if (meta.isNotBlank()) {
                                                    Text(
                                                        text = meta,
                                                        fontSize = 11.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (item.intro.isNotBlank()) {
                                                    Text(
                                                        text = item.intro,
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 20.dp)
                        ) {
                            items(searchResults) { book ->
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = visuals.cardContainerColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidPress(pressedScale = 0.985f)
                                        .liquidGlassSurface(20.dp)
                                        .clickable { openBookDetail(book) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        HotBookCoverThumb(title = book.name, coverUrl = book.coverUrl, modifier = Modifier.size(width = 48.dp, height = 66.dp))
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = book.name,
                                                fontSize = 15.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = visuals.cardContentColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (book.author.isNotBlank()) {
                                                Text(
                                                    text = "作者：${book.author}",
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (book.lastChapter.isNotBlank()) {
                                                Text(
                                                    text = "最新：${book.lastChapter}",
                                                    fontSize = 11.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                            ) {
                                                Text(
                                                    text = book.sourceName,
                                                    fontSize = 10.5.sp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                addBookToShelf(book, null)
                                                Toast.makeText(context, "已加入书架", Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(2.dp))
                                            Text("书架", fontSize = 12.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // 右侧：书架（与浏览器长按阅读模式完全互通）
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已收藏与离线缓存",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                localBookPicker.launch(arrayOf("text/plain", "application/epub+zip", "*/*"))
                            }) {
                                Icon(Icons.Rounded.Add, contentDescription = "本地导入", modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { reloadBookshelf() }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "刷新书架", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    val shelfRowCount = maxOf(3, (bookshelf.size + 2) / 3)
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(bottom = 26.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(shelfRowCount) { rowIdx ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    for (col in 0 until 3) {
                                        val index = rowIdx * 3 + col
                                        val item = bookshelf.getOrNull(index)
                                        if (item != null) {
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = visuals.cardContainerColor,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(150.dp)
                                                    .liquidPress(pressedScale = 0.97f)
                                                    .liquidGlassSurface(16.dp)
                                                    .combinedClickable(
                                                        onClick = { openShelfEntry(item) },
                                                        onLongClick = { shelfMenuBook = item }
                                                    )
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(7.dp),
                                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    HotBookCoverThumb(
                                                        title = item.bookTitle,
                                                        coverUrl = item.coverUrl,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .weight(1f)
                                                    )
                                                    Text(
                                                        text = item.bookTitle,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = visuals.cardContentColor,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(150.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .border(
                                                        width = 1.dp,
                                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                                        shape = RoundedCornerShape(16.dp)
                                                    )
                                                    .background(visuals.cardContainerColor.copy(alpha = 0.35f))
                                                    .clickable { showShelfAddMenu = true },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Add,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Text(
                                                        text = "本地导入",
                                                        fontSize = 10.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                // 书架层板分隔栏
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color(0xFFD6B48C).copy(alpha = 0.55f),
                                                    Color(0xFFA67C52).copy(alpha = 0.72f)
                                                )
                                            )
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 书籍目录与详情 Sheet
    activeDetailBook?.let { book ->
        ModalBottomSheet(
            onDismissRequest = { activeDetailBook = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    HotBookCoverThumb(
                        title = book.name,
                        coverUrl = book.coverUrl,
                        modifier = Modifier.size(width = 64.dp, height = 88.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(book.name, fontSize = 17.5.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (book.author.isNotBlank()) {
                            Text("作者：${book.author}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = book.sourceName,
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    addBookToShelf(book, null)
                                    Toast.makeText(context, "已加入书架", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("加入书架", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
                if (book.lastChapter.isNotBlank()) {
                    Text(
                        text = "最新章节：${book.lastChapter}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("剧情简介", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = book.intro.ifBlank { if (isLoadingToc) "正在加载简介..." else "该书源未提供剧情简介" },
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text("目录章节 (共 ${detailToc.size} 章)", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                if (isLoadingToc) {
                    Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (detailToc.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                        Text("未解析到目录，可切换其他书源", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    val groupCount = (detailToc.size + 99) / 100
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .isolatedVerticalBounce()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (gIdx in 0 until groupCount) {
                            val start = gIdx * 100
                            val end = minOf(detailToc.size, start + 100)
                            val isExpanded = gIdx in expandedTocGroups
                            item(key = "toc_group_$gIdx") {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedTocGroups = if (isExpanded) expandedTocGroups - gIdx else expandedTocGroups + gIdx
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
                                items(end - start, key = { offset -> "toc_ch_${start + offset}" }) { offset ->
                                    val idx = start + offset
                                    val ch = detailToc[idx]
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { openChapterInReader(book, detailToc, idx) }
                                    ) {
                                        Text(
                                            text = ch.title,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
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

    // 订阅源管理 Sheet
    if (showSourcesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSourcesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                var settingsTab by remember { mutableIntStateOf(0) }
                Text("书城设置", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                TabRow(selectedTabIndex = settingsTab) {
                    Tab(selected = settingsTab == 0, onClick = { settingsTab = 0 }, text = { Text("书源管理", maxLines = 1) })
                    Tab(selected = settingsTab == 1, onClick = { settingsTab = 1 }, text = { Text("通用设置", maxLines = 1) })
                }
                if (settingsTab == 1) {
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
                                text = "同时并发搜索多个书源站点，线程越高搜索越快（范围 1 ~ 256，默认 16）。",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = searchThreads.toFloat(),
                                onValueChange = { v ->
                                    val t = v.roundToInt().coerceIn(1, 256)
                                    searchThreads = t
                                    LegadoBookSourceManager.setSearchThreads(context, t)
                                },
                                valueRange = 1f..256f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val t = (searchThreads - 1).coerceIn(1, 256)
                                        searchThreads = t
                                        LegadoBookSourceManager.setSearchThreads(context, t)
                                    },
                                    enabled = searchThreads > 1
                                ) { Text("-1") }
                                TextButton(onClick = {
                                    searchThreads = 16
                                    LegadoBookSourceManager.setSearchThreads(context, 16)
                                }) {
                                    Text("恢复默认 (16)")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val t = (searchThreads + 1).coerceIn(1, 256)
                                        searchThreads = t
                                        LegadoBookSourceManager.setSearchThreads(context, t)
                                    },
                                    enabled = searchThreads < 256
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
                                text = "控制小说缓存与下载时的最大同时下载任务数（范围 1 ~ 8，默认 3）。",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = maxConcurrentDownloads.toFloat(),
                                onValueChange = { v ->
                                    val c = v.roundToInt().coerceIn(1, 8)
                                    maxConcurrentDownloads = c
                                    LegadoBookSourceManager.setMaxConcurrentDownloads(context, c)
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
                                        val c = (maxConcurrentDownloads - 1).coerceIn(1, 8)
                                        maxConcurrentDownloads = c
                                        LegadoBookSourceManager.setMaxConcurrentDownloads(context, c)
                                    },
                                    enabled = maxConcurrentDownloads > 1
                                ) { Text("-1") }
                                TextButton(onClick = {
                                    maxConcurrentDownloads = 3
                                    LegadoBookSourceManager.setMaxConcurrentDownloads(context, 3)
                                }) {
                                    Text("恢复默认 (3)")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val c = (maxConcurrentDownloads + 1).coerceIn(1, 8)
                                        maxConcurrentDownloads = c
                                        LegadoBookSourceManager.setMaxConcurrentDownloads(context, c)
                                    },
                                    enabled = maxConcurrentDownloads < 8
                                ) { Text("+1") }
                            }
                        }
                    }
                } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSourcePickerDialog = true; scope.launch(kotlinx.coroutines.Dispatchers.IO) { val list = LegadoBookSourceManager.getOrderedSubscriptions(context); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { orderedSubscriptions = list } } }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("更换源地址", fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isSyncingSources) "同步中..." else activeSourceName,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { showAddSubMenuDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("添加订阅", maxLines = 1)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "已加载书源 (${sources.count { it.enabled }}/${sources.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { sources = LegadoBookSourceManager.setAllSourcesEnabled(context, true) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("全选", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    TextButton(
                        onClick = { sources = LegadoBookSourceManager.invertAllSourcesEnabled(context) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("反选", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .isolatedVerticalBounce()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(sources.size, key = { idx -> "${idx}_${sources[idx].bookSourceUrl}" }) { idx ->
                        val src = sources[idx]
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(src.bookSourceName, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(src.bookSourceUrl, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Switch(
                                    checked = src.enabled,
                                    onCheckedChange = { checked ->
                                        sources = LegadoBookSourceManager.toggleSourceEnabled(context, src.bookSourceUrl, checked)
                                    }
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }

    LaunchedEffect(showSourcesSheet) {
        if (showSourcesSheet) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                LegadoBookSourceManager.getOrderedSubscriptions(context)
            }.let { orderedSubscriptions = it }
        }
    }

    if (showSourcePickerDialog) {
        val sourcePickerOpenedAtMs = remember { System.currentTimeMillis() }
        val listState = rememberLazyListState()
        val haptic = LocalHapticFeedback.current
        var draggingKey by remember { mutableStateOf<String?>(null) }
        var dragOffsetY by remember { mutableStateOf(0f) }

        AlertDialog(
            onDismissRequest = { showSourcePickerDialog = false },
            title = {
                Column {
                    Text("已保存的书源管理列表")
                    Text(
                        "长按条目可拖动排序",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                LaunchedEffect(draggingKey) {
                    val activeKey = draggingKey ?: return@LaunchedEffect
                    while (draggingKey == activeKey) {
                        val layoutInfo = listState.layoutInfo
                        val curInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
                        if (curInfo != null) {
                            val vpStart = layoutInfo.viewportStartOffset.toFloat()
                            val vpEnd = layoutInfo.viewportEndOffset.toFloat()
                            val edgeZone = ((vpEnd - vpStart) * 0.18f).coerceIn(48f, 120f)
                            val visualTop = curInfo.offset.toFloat() + dragOffsetY
                            val visualBottom = visualTop + curInfo.size.toFloat()
                            val scrollDelta = when {
                                visualBottom > vpEnd - edgeZone && listState.canScrollForward -> {
                                    val ratio = ((visualBottom - (vpEnd - edgeZone)) / edgeZone).coerceIn(0.15f, 1f)
                                    14f * ratio
                                }
                                visualTop < vpStart + edgeZone && listState.canScrollBackward -> {
                                    val ratio = ((vpStart + edgeZone - visualTop) / edgeZone).coerceIn(0.15f, 1f)
                                    -14f * ratio
                                }
                                else -> 0f
                            }
                            if (scrollDelta != 0f) {
                                val consumed = listState.scrollBy(scrollDelta)
                                if (consumed != 0f) {
                                    val curIdx = orderedSubscriptions.indexOfFirst { it.key == activeKey }
                                    if (curIdx >= 0) {
                                        dragOffsetY += consumed
                                        val step = curInfo.size.toFloat() + layoutInfo.mainAxisItemSpacing.toFloat()
                                        val firstVisIdx = listState.firstVisibleItemIndex
                                        val firstVisOff = listState.firstVisibleItemScrollOffset
                                        if (dragOffsetY > step * 0.55f && curIdx < orderedSubscriptions.lastIndex) {
                                            val mutable = orderedSubscriptions.toMutableList()
                                            val moved = mutable.removeAt(curIdx)
                                            mutable.add(curIdx + 1, moved)
                                            orderedSubscriptions = mutable
                                            dragOffsetY -= step
                                            if (curIdx == 0 || curIdx + 1 == firstVisIdx) {
                                                listState.requestScrollToItem(firstVisIdx, firstVisOff)
                                            }
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } else if (dragOffsetY < -step * 0.55f && curIdx > 0) {
                                            val mutable = orderedSubscriptions.toMutableList()
                                            val moved = mutable.removeAt(curIdx)
                                            mutable.add(curIdx - 1, moved)
                                            orderedSubscriptions = mutable
                                            dragOffsetY += step
                                            if (curIdx - 1 <= firstVisIdx) {
                                                listState.requestScrollToItem((curIdx - 1).coerceAtLeast(0), 0)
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
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (draggingKey == null) Modifier.isolatedVerticalBounce() else Modifier)
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                        offset.y >= info.offset && offset.y <= info.offset + info.size
                                    }
                                    val key = hit?.key as? String ?: return@detectDragGesturesAfterLongPress
                                    draggingKey = key
                                    dragOffsetY = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, dragAmount ->
                                    val activeKey = draggingKey ?: return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    val curIdx = orderedSubscriptions.indexOfFirst { it.key == activeKey }
                                    if (curIdx >= 0) {
                                        val minOff = if (curIdx == 0 && !listState.canScrollBackward) 0f else Float.NEGATIVE_INFINITY
                                        val maxOff = if (curIdx == orderedSubscriptions.lastIndex && !listState.canScrollForward) 0f else Float.POSITIVE_INFINITY
                                        dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(minOff, maxOff)
                                        val layoutInfo = listState.layoutInfo
                                        val curInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
                                        val itemH = (curInfo?.size ?: 140).toFloat()
                                        if (curInfo != null) {
                                            val vpMin = layoutInfo.viewportStartOffset.toFloat() - curInfo.offset.toFloat()
                                            val vpMax = (layoutInfo.viewportEndOffset.toFloat() - itemH) - curInfo.offset.toFloat()
                                            if (vpMin <= vpMax) {
                                                dragOffsetY = dragOffsetY.coerceIn(vpMin, vpMax)
                                            }
                                        }
                                        val spacing = layoutInfo.mainAxisItemSpacing.toFloat()
                                        val step = itemH + spacing
                                        val firstVisIdx = listState.firstVisibleItemIndex
                                        val firstVisOff = listState.firstVisibleItemScrollOffset
                                        if (dragOffsetY > step * 0.55f && curIdx < orderedSubscriptions.lastIndex) {
                                            val mutable = orderedSubscriptions.toMutableList()
                                            val moved = mutable.removeAt(curIdx)
                                            mutable.add(curIdx + 1, moved)
                                            orderedSubscriptions = mutable
                                            dragOffsetY = (dragOffsetY - step).coerceIn(
                                                if (curIdx + 1 == 0 && !listState.canScrollBackward) 0f else Float.NEGATIVE_INFINITY,
                                                if (curIdx + 1 == mutable.lastIndex && !listState.canScrollForward) 0f else Float.POSITIVE_INFINITY
                                            )
                                            if (curIdx == 0 || curIdx + 1 == firstVisIdx) {
                                                listState.requestScrollToItem(firstVisIdx, firstVisOff)
                                            }
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } else if (dragOffsetY < -step * 0.55f && curIdx > 0) {
                                            val mutable = orderedSubscriptions.toMutableList()
                                            val moved = mutable.removeAt(curIdx)
                                            mutable.add(curIdx - 1, moved)
                                            orderedSubscriptions = mutable
                                            dragOffsetY = (dragOffsetY + step).coerceIn(
                                                if (curIdx - 1 == 0 && !listState.canScrollBackward) 0f else Float.NEGATIVE_INFINITY,
                                                if (curIdx - 1 == mutable.lastIndex && !listState.canScrollForward) 0f else Float.POSITIVE_INFINITY
                                            )
                                            if (curIdx - 1 <= firstVisIdx) {
                                                listState.requestScrollToItem((curIdx - 1).coerceAtLeast(0), 0)
                                            }
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                },
                                onDragEnd = {
                                    if (draggingKey != null) {
                                        draggingKey = null
                                        dragOffsetY = 0f
                                        LegadoBookSourceManager.saveSubscriptionOrder(context, orderedSubscriptions.map { it.key })
                                    }
                                },
                                onDragCancel = {
                                    if (draggingKey != null) {
                                        draggingKey = null
                                        dragOffsetY = 0f
                                        LegadoBookSourceManager.saveSubscriptionOrder(context, orderedSubscriptions.map { it.key })
                                    }
                                }
                            )
                        }
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(orderedSubscriptions.size, key = { idx -> orderedSubscriptions[idx].key }) { idx ->
                        val item = orderedSubscriptions[idx]
                        val isDragging = draggingKey == item.key
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            shadowElevation = if (isDragging) 8.dp else 0.dp,
                            color = if (activeSourceName == item.name) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (!isDragging) Modifier.animateItem() else Modifier)
                                .zIndex(if (isDragging) 100f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDragging) dragOffsetY else 0f
                                    if (isDragging) {
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                        alpha = 0.96f
                                    }
                                }
                                .clickable {
                                    val imp = item.savedImport
                                    val preset = item.preset
                                    if (imp != null) {
                                        LegadoBookSourceManager.activateSavedImport(context, imp)
                                            .onSuccess {
                                                sources = it
                                                LegadoBookSourceManager.setActiveSourceName(context, imp.name)
                                                activeSourceName = imp.name
                                                showSourcePickerDialog = false
                                                Toast.makeText(context, "已切换到「${imp.name}」(${it.size}条)", Toast.LENGTH_SHORT).show()
                                            }
                                            .onFailure { err ->
                                                Toast.makeText(context, "切换失败: ${err.message}", Toast.LENGTH_SHORT).show()
                                            }
                                    } else if (preset != null) {
                                        val u = preset.urls.firstOrNull().orEmpty()
                                        subscriptionUrl = u
                                        showSourcePickerDialog = false
                                        scope.launch {
                                            isSyncingSources = true
                                            LegadoBookSourceManager.syncSubscription(context, u)
                                                .onSuccess {
                                                    sources = it
                                                    LegadoBookSourceManager.setActiveSourceName(context, preset.name)
                                                    activeSourceName = preset.name
                                                    Toast.makeText(context, "已切换到 ${preset.name} (${it.size}条)", Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure {
                                                    Toast.makeText(context, "同步失败: ${it.message}", Toast.LENGTH_SHORT).show()
                                                }
                                            isSyncingSources = false
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = {
                                        val imp = item.savedImport
                                        val preset = item.preset
                                        if (imp != null) {
                                            LegadoBookSourceManager.activateSavedImport(context, imp)
                                                .onSuccess {
                                                    sources = it
                                                    LegadoBookSourceManager.setActiveSourceName(context, imp.name)
                                                    activeSourceName = imp.name
                                                    Toast.makeText(context, "已刷新「${imp.name}」", Toast.LENGTH_SHORT).show()
                                                }
                                        } else if (preset != null) {
                                            val u = preset.urls.firstOrNull().orEmpty()
                                            scope.launch {
                                                isSyncingSources = true
                                                LegadoBookSourceManager.syncSubscription(context, u)
                                                    .onSuccess {
                                                        sources = it
                                                        LegadoBookSourceManager.setActiveSourceName(context, preset.name)
                                                        activeSourceName = preset.name
                                                        Toast.makeText(context, "已更新 ${preset.name} (${it.size}条)", Toast.LENGTH_SHORT).show()
                                                    }
                                                    .onFailure {
                                                        Toast.makeText(context, "更新失败: ${it.message}", Toast.LENGTH_SHORT).show()
                                                    }
                                                isSyncingSources = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "更新", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = {
                                        if (item.isPreset) {
                                            Toast.makeText(context, "默认源不允许编辑", Toast.LENGTH_SHORT).show()
                                        } else if (item.savedImport != null) {
                                            renamingImport = item.savedImport
                                            renameImportDraft = item.savedImport.name
                                            editImportUrlDraft = item.savedImport.sourceUrl
                                            editImportJsonDraft = if (item.savedImport.jsonText.length <= 30_000) item.savedImport.jsonText else ""
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "编辑",
                                        modifier = Modifier.size(16.dp),
                                        tint = if (item.isPreset) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (System.currentTimeMillis() - sourcePickerOpenedAtMs >= 350L) {
                                            deletingSubscriptionTarget = item
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", modifier = Modifier.size(16.dp), tint = Color(0xFFEF4444))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSourcePickerDialog = false }) { Text("关闭") }
            }
        )
    }

    deletingSubscriptionTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingSubscriptionTarget = null },
            title = { Text("确认删除订阅源") },
            text = { Text("确定要删除「${target.name}」吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (target.isPreset) {
                            LegadoBookSourceManager.deletePresetSubscription(context, target.name)
                            orderedSubscriptions = LegadoBookSourceManager.getOrderedSubscriptions(context)
                            Toast.makeText(context, "已删除默认源「${target.name}」", Toast.LENGTH_SHORT).show()
                        } else if (target.savedImport != null) {
                            savedImports = LegadoBookSourceManager.deleteSavedImport(context, target.savedImport.id)
                            orderedSubscriptions = LegadoBookSourceManager.getOrderedSubscriptions(context)
                            Toast.makeText(context, "已删除「${target.name}」", Toast.LENGTH_SHORT).show()
                        }
                        deletingSubscriptionTarget = null
                    }
                ) {
                    Text("删除", color = Color(0xFFEF4444))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSubscriptionTarget = null }) { Text("取消") }
            }
        )
    }

    renamingImport?.let { target ->
        val isUrlSource = target.sourceUrl.isNotBlank()
        AlertDialog(
            onDismissRequest = { if (!isSavingEditedImport) renamingImport = null },
            title = { Text(if (isUrlSource) "编辑订阅链接" else "编辑订阅配置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = renameImportDraft,
                        onValueChange = { renameImportDraft = it },
                        label = { Text("订阅名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isUrlSource) {
                        OutlinedTextField(
                            value = editImportUrlDraft,
                            onValueChange = { editImportUrlDraft = it },
                            label = { Text("订阅链接") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        val isLargeJson = target.jsonText.length > 30_000
                        if (isLargeJson) {
                            val sizeMb = String.format(java.util.Locale.US, "%.2f MB", target.jsonText.length / (1024.0 * 1024.0))
                            Text(
                                text = "原配置较大（约 $sizeMb / ${target.sourceCount} 条），为防卡顿已折叠。仅改名可直接保存，或粘贴新 JSON 覆盖。",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = editImportJsonDraft,
                            onValueChange = { editImportJsonDraft = it },
                            label = { Text(if (isLargeJson) "新 JSON 配置（留空保留原配置）" else "JSON 配置") },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (isSavingEditedImport) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        if (editImportStatusText.isNotBlank()) {
                            Text(
                                text = editImportStatusText,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSavingEditedImport && renameImportDraft.isNotBlank() &&
                        (if (isUrlSource) editImportUrlDraft.isNotBlank() else (target.jsonText.length > 30_000 || editImportJsonDraft.isNotBlank())),
                    onClick = {
                        if (isUrlSource) {
                            isSavingEditedImport = true
                            editImportStatusText = "准备拉取订阅..."
                            scope.launch {
                                LegadoBookSourceManager.updateSavedImportFromUrl(
                                    context = context,
                                    id = target.id,
                                    newName = renameImportDraft,
                                    newUrl = editImportUrlDraft,
                                    onStatus = { st -> scope.launch { editImportStatusText = st } }
                                ).onSuccess { parsed ->
                                    if (activeSourceName == target.name || activeSourceName == renameImportDraft.trim()) {
                                        sources = parsed
                                        activeSourceName = LegadoBookSourceManager.getActiveSourceName(context)
                                    }
                                    savedImports = LegadoBookSourceManager.loadSavedImports(context)
                                    orderedSubscriptions = LegadoBookSourceManager.getOrderedSubscriptions(context)
                                    renamingImport = null
                                    Toast.makeText(context, "已更新订阅 (${parsed.size}条)", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, "更新失败: ${err.message}", Toast.LENGTH_SHORT).show()
                                }
                                isSavingEditedImport = false
                                editImportStatusText = ""
                            }
                        } else {
                            isSavingEditedImport = true
                            scope.launch {
                                val effectiveJson = if (target.jsonText.length > 30_000 && editImportJsonDraft.isBlank()) {
                                    target.jsonText
                                } else {
                                    editImportJsonDraft
                                }
                                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    if (target.jsonText.length > 30_000 && editImportJsonDraft.isBlank()) {
                                        LegadoBookSourceManager.renameSavedImport(context, target.id, renameImportDraft)
                                        Result.success(sources)
                                    } else {
                                        LegadoBookSourceManager.updateSavedImportConfig(
                                            context = context,
                                            id = target.id,
                                            newName = renameImportDraft,
                                            newJsonText = effectiveJson
                                        )
                                    }
                                }
                                res.onSuccess { parsed ->
                                    if (activeSourceName == target.name || activeSourceName == renameImportDraft.trim()) {
                                        sources = parsed
                                        activeSourceName = LegadoBookSourceManager.getActiveSourceName(context)
                                    }
                                    savedImports = LegadoBookSourceManager.loadSavedImports(context)
                                    orderedSubscriptions = LegadoBookSourceManager.getOrderedSubscriptions(context)
                                    renamingImport = null
                                    Toast.makeText(context, "已更新配置 (${parsed.size}条)", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, "配置无效: ${err.message}", Toast.LENGTH_SHORT).show()
                                }
                                isSavingEditedImport = false
                            }
                        }
                    }
                ) { Text(if (isSavingEditedImport) "保存中..." else "保存") }
            },
            dismissButton = {
                if (!isSavingEditedImport) {
                    TextButton(onClick = { renamingImport = null }) { Text("取消") }
                }
            }
        )
    }

    if (showAddSubMenuDialog) {
        AlertDialog(
            onDismissRequest = { showAddSubMenuDialog = false },
            title = { Text("添加订阅") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showAddSubMenuDialog = false
                                jsonFilePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("选择文件", fontSize = 14.5.sp)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showAddSubMenuDialog = false
                                pasteImportName = ""
                                pasteSubUrl = ""
                                showAddSubUrlDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("添加订阅链接", fontSize = 14.5.sp)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showAddSubMenuDialog = false
                                pasteImportName = ""
                                pasteJsonText = ""
                                showPasteJsonDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("粘贴 JSON", fontSize = 14.5.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddSubMenuDialog = false }) { Text("取消") }
            }
        )
    }

    if (showAddSubUrlDialog) {
        AlertDialog(
            onDismissRequest = { if (!isImportingSubUrl) showAddSubUrlDialog = false },
            title = { Text("添加订阅链接") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pasteImportName,
                        onValueChange = { pasteImportName = it },
                        label = { Text("订阅名称") },
                        placeholder = { Text("例如：我的精选书源（选填）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pasteSubUrl,
                        onValueChange = { pasteSubUrl = it },
                        label = { Text("订阅链接") },
                        placeholder = { Text("https://.../bookSource.json") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isImportingSubUrl) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        if (subImportStatusText.isNotBlank()) {
                            Text(
                                text = subImportStatusText,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isImportingSubUrl && pasteSubUrl.trim().isNotBlank(),
                    onClick = {
                        val subUrl = pasteSubUrl.trim()
                        isImportingSubUrl = true
                        subImportStatusText = "准备下载..."
                        subImportJob = scope.launch {
                            try {
                                LegadoBookSourceManager.importSourcesFromUrl(
                                    context = context,
                                    url = subUrl,
                                    importName = pasteImportName,
                                    onStatus = { status ->
                                        scope.launch { subImportStatusText = status }
                                    }
                                )
                                    .onSuccess {
                                        sources = it
                                        savedImports = LegadoBookSourceManager.loadSavedImports(context)
                                        orderedSubscriptions = LegadoBookSourceManager.getOrderedSubscriptions(context)
                                        savedImports.firstOrNull()?.let { LegadoBookSourceManager.setActiveSourceName(context, it.name); activeSourceName = it.name }
                                        showAddSubUrlDialog = false
                                        pasteImportName = ""
                                        pasteSubUrl = ""
                                        Toast.makeText(context, "已添加订阅 ${it.size} 条书源", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { err ->
                                        if (err !is kotlinx.coroutines.CancellationException) {
                                            Toast.makeText(context, "订阅添加失败: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                            } finally {
                                isImportingSubUrl = false
                                subImportStatusText = ""
                                subImportJob = null
                            }
                        }
                    }
                ) {
                    Text(if (isImportingSubUrl) "添加中..." else "添加")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (isImportingSubUrl) {
                        subImportJob?.cancel()
                        subImportJob = null
                        isImportingSubUrl = false
                        subImportStatusText = ""
                    } else {
                        showAddSubUrlDialog = false
                    }
                }) { Text("取消") }
            }
        )
    }

    if (showPasteJsonDialog) {
        AlertDialog(
            onDismissRequest = { showPasteJsonDialog = false },
            title = { Text("粘贴 JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pasteImportName,
                        onValueChange = { pasteImportName = it },
                        label = { Text("订阅名称") },
                        placeholder = { Text("例如：我的精选书源（选填）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pasteJsonText,
                        onValueChange = { pasteJsonText = it },
                        label = { Text("JSON 配置") },
                        placeholder = { Text("[{\"bookSourceName\": ...}]") },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pasteJsonText.trim().isNotBlank(),
                    onClick = {
                        LegadoBookSourceManager.importSourcesFromText(context, pasteJsonText, pasteImportName)
                            .onSuccess {
                                sources = it
                                savedImports = LegadoBookSourceManager.loadSavedImports(context)
                                    orderedSubscriptions = LegadoBookSourceManager.getOrderedSubscriptions(context)
                                savedImports.firstOrNull()?.let { LegadoBookSourceManager.setActiveSourceName(context, it.name); activeSourceName = it.name }
                                showPasteJsonDialog = false
                                pasteJsonText = ""
                                pasteImportName = ""
                                Toast.makeText(context, "已添加 ${it.size} 条书源", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure {
                                Toast.makeText(context, "添加失败: ${it.message}", Toast.LENGTH_SHORT).show()
                            }
                    }
                ) {
                    Text("添加")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteJsonDialog = false }) { Text("取消") }
            }
        )
    }

    if (showShelfAddMenu) {
        AlertDialog(
            onDismissRequest = { showShelfAddMenu = false },
            title = { Text("添加书籍到书架") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            showShelfAddMenu = false
                            localBookPicker.launch(arrayOf("text/plain", "application/epub+zip", "*/*"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("本地导入 (TXT / EPUB)", modifier = Modifier.fillMaxWidth())
                    }
                    TextButton(
                        onClick = {
                            showShelfAddMenu = false
                            selectedTab = 0
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("去书城找书", modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShelfAddMenu = false }) { Text("取消") }
            }
        )
    }

    shelfMenuBook?.let { entry ->
        AlertDialog(
            onDismissRequest = { shelfMenuBook = null },
            title = { Text(entry.bookTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                shelfMenuBook = null
                                openShelfEntry(entry)
                            }
                    ) {
                        Text("继续阅读", fontSize = 14.5.sp, modifier = Modifier.padding(14.dp))
                    }

                    val rawWebUrl = entry.currentChapterUrl.takeIf { it.startsWith("http") }
                        ?: entry.tocUrl?.takeIf { it.startsWith("http") }
                    if (rawWebUrl != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    shelfMenuBook = null
                                    onOpenBrowser?.invoke(rawWebUrl)
                                }
                        ) {
                            Text("打开原网页", fontSize = 14.5.sp, modifier = Modifier.padding(14.dp))
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editBookTitleDraft = entry.bookTitle
                                editBookCoverDraft = entry.coverUrl
                                editingShelfBook = entry
                                shelfMenuBook = null
                            }
                    ) {
                        Text("自定义书名与封面", fontSize = 14.5.sp, modifier = Modifier.padding(14.dp))
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFEF4444).copy(alpha = 0.10f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                pendingDeleteShelfBook = entry
                                shelfMenuBook = null
                            }
                    ) {
                        Text(
                            text = "从书架移除",
                            fontSize = 14.5.sp,
                            color = Color(0xFFEF4444),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { shelfMenuBook = null }) { Text("取消") }
            }
        )
    }

    pendingDeleteShelfBook?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteShelfBook = null },
            title = { Text("确认移出书架") },
            text = { Text("确定要将《${target.bookTitle}》从书架移除吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        NovelReaderManager.deleteBook(context, target.id)
                        reloadBookshelf()
                        pendingDeleteShelfBook = null
                        Toast.makeText(context, "已从书架移除", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("移除", color = Color(0xFFEF4444))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteShelfBook = null }) { Text("取消") }
            }
        )
    }

    editingShelfBook?.let { target ->
        AlertDialog(
            onDismissRequest = { editingShelfBook = null },
            title = { Text("自定义书名与封面") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editBookTitleDraft,
                        onValueChange = { editBookTitleDraft = it },
                        label = { Text("书籍名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = editBookCoverDraft,
                            onValueChange = { editBookCoverDraft = it },
                            label = { Text("封面链接或本地图片") },
                            placeholder = { Text("留空则使用默认封面") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { coverImagePicker.launch("image/*") },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("选图", maxLines = 1)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        NovelReaderManager.updateBookCustomInfo(
                            context = context,
                            bookId = target.id,
                            newTitle = editBookTitleDraft,
                            newCoverUrl = editBookCoverDraft
                        )
                        reloadBookshelf()
                        editingShelfBook = null
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            NovelReaderManager.restoreBookDefaultInfo(context, target.id)
                            reloadBookshelf()
                            editingShelfBook = null
                            Toast.makeText(context, "已恢复默认书名与封面", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("恢复默认", color = MaterialTheme.colorScheme.secondary)
                    }
                    TextButton(onClick = { editingShelfBook = null }) { Text("取消") }
                }
            }
        )
    }

    // 全屏沉浸阅读器（复用 NovelReaderOverlay，书架进度完全互通）
    activeReaderChapter?.let { ch ->
        NovelReaderOverlay(
            initialBookTitle = activeReaderBookTitle,
            initialChapter = ch,
            initialToc = activeReaderToc,
            initialSource = activeReaderSource,
            onOpenWebPage = onOpenBrowser?.let { openFn ->
                { url ->
                    activeReaderChapter = null
                    openFn(url)
                }
            },
            onClose = {
                activeReaderChapter = null
                reloadBookshelf()
            },
            onOpenBookshelf = {
                activeReaderChapter = null
                selectedTab = 1
                reloadBookshelf()
            }
        )
    }
}

@Composable
private fun BookSpineCover(title: String, modifier: Modifier = Modifier) {
    val palette = remember(title) {
        val hash = title.hashCode()
        val colors = listOf(
            Color(0xFF2563EB) to Color(0xFF1E40AF),
            Color(0xFF0EA5E9) to Color(0xFF0369A1),
            Color(0xFF10B981) to Color(0xFF047857),
            Color(0xFF8B5CF6) to Color(0xFF5B21B6),
            Color(0xFFF59E0B) to Color(0xFFB45309)
        )
        colors[kotlin.math.abs(hash) % colors.size]
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.linearGradient(listOf(palette.first, palette.second)))
            .border(0.6.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(6.dp),
        contentAlignment = Alignment.TopStart
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Start,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HotBookCoverThumb(
    title: String,
    author: String = "",
    coverUrl: String,
    modifier: Modifier = Modifier
) {
    var bmp by remember(title, author, coverUrl) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(title, author, coverUrl) {
        bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            fun isValidCoverBitmap(b: android.graphics.Bitmap?): Boolean {
                if (b == null || b.width < 24 || b.height < 24) return false
                var minLum = 255
                var maxLum = 0
                var nonWhite = 0
                var opaque = 0
                for (gx in 1..5) {
                    val px = (b.width * gx) / 6
                    for (gy in 1..5) {
                        val py = (b.height * gy) / 6
                        val c = b.getPixel(px, py)
                        val a = android.graphics.Color.alpha(c)
                        if (a > 20) opaque++
                        val r = android.graphics.Color.red(c)
                        val g = android.graphics.Color.green(c)
                        val bl = android.graphics.Color.blue(c)
                        val lum = (r + g + bl) / 3
                        if (lum < minLum) minLum = lum
                        if (lum > maxLum) maxLum = lum
                        if (r < 242 || g < 242 || bl < 242) nonWhite++
                    }
                }
                return opaque >= 10 && nonWhite >= 3 && (maxLum - minLum) >= 8
            }
            fun tryDecode(url: String): android.graphics.Bitmap? {
                if (url.isBlank()) return null
                val low = url.trim().lowercase()
                if (listOf("nopic", "nocover", "noimg", "no_cover", "default_cover", "blank.gif", "spacer", "loading.gif", ".svg").any { low.contains(it) }) {
                    return null
                }
                if (url.startsWith("file://") || url.startsWith("/")) {
                    val path = url.removePrefix("file://")
                    val b = runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
                    return if (isValidCoverBitmap(b)) b else null
                }
                val tryUrls = if (url.startsWith("http://")) {
                    listOf("https://" + url.removePrefix("http://"), url)
                } else listOf(url)
                for (u in tryUrls) {
                    val b = runCatching {
                        val parsed = java.net.URL(u)
                        val conn = (parsed.openConnection() as java.net.HttpURLConnection).apply {
                            connectTimeout = 5000
                            readTimeout = 6000
                            instanceFollowRedirects = true
                            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
                            setRequestProperty("Referer", "${parsed.protocol}://${parsed.host}/")
                        }
                        conn.inputStream.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                    if (isValidCoverBitmap(b)) return b
                }
                return null
            }
            var decoded = tryDecode(coverUrl)
            if (decoded == null && title.isNotBlank() && !Regex("^第?\\s*[\\d零一二三四五六七八九十百千万两]+\\s*[章节回话]").containsMatchIn(title)) {
                val scraped = LegadoBookSourceManager.scrapeCoverUrlByTitle(title, author)
                if (scraped.isNotBlank() && scraped != coverUrl) {
                    decoded = tryDecode(scraped)
                }
            }
            decoded
        }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp!!.asImageBitmap(),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(RoundedCornerShape(8.dp))
        )
    } else {
        BookSpineCover(title = title, modifier = modifier)
    }
}
