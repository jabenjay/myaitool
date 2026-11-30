package com.jaben.tools.ui.screens

import android.os.SystemClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material3.IconButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.jaben.tools.ui.components.SmoothCollapsingHeader
import com.jaben.tools.ui.components.rememberSmoothHeaderScrollState
import com.jaben.tools.ui.theme.LocalAppThemeVisuals
import com.jaben.tools.ui.theme.liquidGlassSurface
import com.jaben.tools.ui.theme.liquidPress

data class ToolboxModule(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

@Composable
fun ToolboxHomeScreen(
    homeColumns: Int,
    toolOrder: List<String>,
    bottomExtraPadding: Dp = 0.dp,
    onMoveTool: (Int, Int) -> Unit,
    onDragActiveChange: (Boolean) -> Unit = {},
    onOpenTool: (String) -> Unit,
    onOpenScanner: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val headerState = rememberSmoothHeaderScrollState()
    val gridState = rememberLazyGridState()
    val visuals = LocalAppThemeVisuals.current
    val haptic = LocalHapticFeedback.current
    val columns = homeColumns.coerceIn(1, 4)

    val catalog = remember {
        mapOf(
            "downloader" to ToolboxModule(
                id = "downloader",
                title = "全能下载器",
                subtitle = "多平台解析、1DM风格多线程与磁力",
                icon = Icons.Rounded.Download
            ),
            "browser" to ToolboxModule(
                id = "browser",
                title = "轻量浏览器",
                subtitle = "轻量网页浏览，支持应用内代理",
                icon = Icons.Rounded.Public
            ),
            "novel_reader" to ToolboxModule(
                id = "novel_reader",
                title = "阅读",
                subtitle = "书城订阅与书架",
                icon = Icons.AutoMirrored.Rounded.MenuBook
            ),
            "base64" to ToolboxModule(
                id = "base64",
                title = "Base64编码",
                subtitle = "长文本分段换行、行号定位与双指缩放",
                icon = Icons.Rounded.Code
            ),
            "qr" to ToolboxModule(
                id = "qr",
                title = "二维码工具",
                subtitle = "生成美化、保存相册与相册识别",
                icon = Icons.Rounded.QrCode2
            ),
            "format_factory" to ToolboxModule(
                id = "format_factory",
                title = "格式工厂",
                subtitle = "图片、视频、音频全能格式转换",
                icon = Icons.Rounded.Transform
            ),
            "compressor" to ToolboxModule(
                id = "compressor",
                title = "文件压缩",
                subtitle = "视频、图片、音频及文件压缩",
                icon = Icons.Rounded.Compress
            ),
            "pushgit" to ToolboxModule(
                id = "pushgit",
                title = "PushGit",
                subtitle = "上传压缩包、文件夹或文件至 GitHub",
                icon = Icons.Rounded.CloudUpload
            ),
            "ssh" to ToolboxModule(
                id = "ssh",
                title = "SSH 工具",
                subtitle = "服务器管理、SFTP 文件与终端",
                icon = Icons.Rounded.Terminal
            )
        )
    }

    val orderedTools = remember(toolOrder) {
        val list = toolOrder.mapNotNull { catalog[it] }.toMutableList()
        catalog.values.forEach { item ->
            if (list.none { it.id == item.id }) list.add(item)
        }
        list.toList()
    }

    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var lastSwapTimeMs by remember { mutableLongStateOf(0L) }

    val latestOnMove by rememberUpdatedState(onMoveTool)

    Column(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(headerState.nestedScrollConnection)
    ) {
        SmoothCollapsingHeader(
            title = "主页",
            collapseProgress = headerState.progress,
            trailingAction = {
                IconButton(onClick = onOpenScanner, modifier = Modifier.liquidPress()) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = "扫描二维码",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        )

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            userScrollEnabled = draggedId == null,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 16.dp + bottomExtraPadding
            ),
            horizontalArrangement = Arrangement.spacedBy(if (columns >= 3) 10.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (columns >= 3) 10.dp else 12.dp)
        ) {
            itemsIndexed(orderedTools, key = { _, item -> item.id }) { _, tool ->
                val interactionSource = remember { MutableInteractionSource() }
                val corner = if (columns >= 3) 20.dp else 26.dp
                val isDragging = draggedId == tool.id

                val floatScale by animateFloatAsState(
                    targetValue = if (isDragging) 1.04f else 1f,
                    animationSpec = spring(
                        dampingRatio = 0.68f,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "toolFloatScale"
                )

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
                        .pointerInput(tool.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggedId = tool.id
                                    onDragActiveChange(true)
                                    dragOffset = Offset.Zero
                                    lastSwapTimeMs = 0L
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragEnd = {
                                    draggedId = null
                                    onDragActiveChange(false)
                                    dragOffset = Offset.Zero
                                },
                                onDragCancel = {
                                    draggedId = null
                                    onDragActiveChange(false)
                                    dragOffset = Offset.Zero
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffset += dragAmount

                                    val visibleItems = gridState.layoutInfo.visibleItemsInfo
                                    val draggedInfo = visibleItems.firstOrNull { it.key == tool.id }
                                        ?: return@detectDragGesturesAfterLongPress

                                    val draggedCenter = Offset(
                                        x = draggedInfo.offset.x + draggedInfo.size.width / 2f + dragOffset.x,
                                        y = draggedInfo.offset.y + draggedInfo.size.height / 2f + dragOffset.y
                                    )

                                    val targetInfo = visibleItems.firstOrNull { info ->
                                        info.key != tool.id &&
                                            draggedCenter.x >= info.offset.x &&
                                            draggedCenter.x <= info.offset.x + info.size.width &&
                                            draggedCenter.y >= info.offset.y &&
                                            draggedCenter.y <= info.offset.y + info.size.height
                                    }

                                    val now = SystemClock.elapsedRealtime()
                                    if (targetInfo != null &&
                                        targetInfo.index != draggedInfo.index &&
                                        now - lastSwapTimeMs > 200L
                                    ) {
                                        lastSwapTimeMs = now
                                        latestOnMove(draggedInfo.index, targetInfo.index)
                                        dragOffset += Offset(
                                            x = (draggedInfo.offset.x - targetInfo.offset.x).toFloat(),
                                            y = (draggedInfo.offset.y - targetInfo.offset.y).toFloat()
                                        )
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            )
                        }
                ) {
                    Card(
                        onClick = { if (draggedId == null) onOpenTool(tool.id) },
                        interactionSource = interactionSource,
                        shape = RoundedCornerShape(corner),
                        colors = CardDefaults.cardColors(
                            containerColor = visuals.cardContainerColor,
                            contentColor = visuals.cardContentColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                if (isDragging) {
                                    translationX = dragOffset.x
                                    translationY = dragOffset.y
                                }
                                scaleX = floatScale
                                scaleY = floatScale
                            }
                            .liquidPress(interactionSource, pressedScale = 0.96f)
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
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Icon(
                                        imageVector = tool.icon,
                                        contentDescription = tool.title,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(13.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tool.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = visuals.cardContentColor
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = tool.subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                Surface(
                                    shape = RoundedCornerShape(if (columns >= 3) 14.dp else 16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(if (columns == 4) 42.dp else 48.dp)
                                ) {
                                    Icon(
                                        imageVector = tool.icon,
                                        contentDescription = tool.title,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(if (columns == 4) 10.dp else 12.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(if (columns == 4) 8.dp else 10.dp))

                                SingleLineAutoScaleMarqueeText(
                                    text = tool.title,
                                    baseStyle = if (columns >= 3) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                                    color = visuals.cardContentColor,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (columns == 2) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = tool.subtitle,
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
                }
            }
        }
    }
}

@Composable
private fun SingleLineAutoScaleMarqueeText(
    text: String,
    baseStyle: TextStyle,
    color: androidx.compose.ui.graphics.Color,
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
