package com.jaben.tools.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * 隔离二层滑动框的垂直滚动：
 * 1. 滑到顶/底继续拖动时呈现极轻微的阻尼反馈；
 * 2. 离手瞬间（onPreFling）立即回弹归位，避免等待惯性结束造成的卡顿感；
 * 3. 完全消费剩余垂直滚动与惯性，绝不触发外层容器联动滑动。
 */
fun Modifier.isolatedVerticalBounce(): Modifier = composed {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxBouncePx = with(density) { 5.dp.toPx() }
    val bounceOffset = remember { Animatable(0f) }

    val connection = remember(maxBouncePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val cur = bounceOffset.value
                if (cur > 0f && available.y < 0f) {
                    val next = (cur + available.y).coerceAtLeast(0f)
                    val consumedY = next - cur
                    scope.launch { bounceOffset.snapTo(next) }
                    return Offset(0f, consumedY)
                } else if (cur < 0f && available.y > 0f) {
                    val next = (cur + available.y).coerceAtMost(0f)
                    val consumedY = next - cur
                    scope.launch { bounceOffset.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y != 0f) {
                    if (source == NestedScrollSource.UserInput) {
                        val cur = bounceOffset.value
                        val resistance = 1f - (kotlin.math.abs(cur) / maxBouncePx).coerceIn(0f, 0.92f)
                        val delta = available.y * 0.14f * resistance
                        val next = (cur + delta).coerceIn(-maxBouncePx, maxBouncePx)
                        scope.launch { bounceOffset.snapTo(next) }
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (bounceOffset.value != 0f) {
                    bounceOffset.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 12, easing = LinearEasing)
                    )
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (bounceOffset.value != 0f) {
                    bounceOffset.snapTo(0f)
                }
                return Velocity(0f, available.y)
            }
        }
    }

    this
        .clipToBounds()
        .nestedScroll(connection)
        .graphicsLayer {
            translationY = bounceOffset.value
        }
}
