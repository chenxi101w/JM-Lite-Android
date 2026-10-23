package com.example.jmreader.ui.components

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.Disposable
import coil.request.ImageRequest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

/**
 * v2.0.8：封面预加载（照知识库 `PreloadCovers.kt`）。
 *
 * 为什么要预加载：LazyGrid 只会在卡片进入视口时才组合 AsyncImage，
 * 快速滑动时新卡片先出占位色再等网络/解码 —— 主观上就是「封面跟不上手指」。
 * 知识库会在视口外按滚动速度提前 6/12/24/36 张预取；这里保持同样的思路，
 * 但把上限收敛到 16（我们的 Coil 内存缓存是 64MB，预取太多会互相挤掉）。
 *
 * 显式 [rememberCardImageSize]：预加载请求和卡片展示请求必须用**同一个 size**，
 * 否则 Coil 的内存缓存 key 不同，预加载等于白做。
 */
@Composable
fun rememberCardImageSize(columns: Int = 2): Pair<Int, Int> {
    val context = LocalContext.current
    return remember(columns) {
        val dm = context.resources.displayMetrics
        val density = dm.density
        // 页面左右各 20dp + 列间距 12dp（与 ComicGrid 的布局一致）
        val pagePaddingPx = (20 * 2 * density).toInt()
        val gapsPx = (12 * (columns - 1).coerceAtLeast(0) * density).toInt()
        val cardWidthPx = ((dm.widthPixels - pagePaddingPx - gapsPx) / columns).coerceAtLeast(1)
        val cardHeightPx = (cardWidthPx / 0.75f).toInt()
        cardWidthPx to cardHeightPx
    }
}

/**
 * 按滚动位置/速度预取封面。
 *
 * @param coversByIndex 与 LazyGrid 的 item index 一一对应；header / 分隔线 / footer
 *                      这些非封面项放 null（保持 index 对齐）。
 */
@Composable
fun PreloadCovers(
    gridState: LazyGridState,
    coversByIndex: List<String?>,
    columns: Int = 2,
    baseCount: Int = 4,
) {
    val context = LocalContext.current
    val loader = context.imageLoader
    val active = remember { mutableMapOf<String, Disposable>() }
    val size = rememberCardImageSize(columns)

    DisposableEffect(Unit) {
        onDispose {
            active.values.forEach { it.dispose() }
            active.clear()
        }
    }

    LaunchedEffect(gridState, coversByIndex) {
        var prevLast = -1
        var prevTimeNs = 0L

        snapshotFlow {
            val info = gridState.layoutInfo
            val first = info.visibleItemsInfo.minOfOrNull { it.index } ?: -1
            val last = info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
            first to last
        }.distinctUntilChanged().conflate().collect { (first, last) ->
            if (first < 0 || last < 0 || coversByIndex.isEmpty()) return@collect

            // 滚动速度（项/秒）→ 预取数量。慢滑 4、正常 8、快滑 12、极快 16。
            val nowNs = System.nanoTime()
            val dtMs = if (prevTimeNs > 0) (nowNs - prevTimeNs) / 1_000_000 else 0L
            val moved = if (prevLast >= 0) abs(last - prevLast) else 0
            val itemsPerSec = if (dtMs > 0) (moved.toFloat() / dtMs * 1000).toInt() else 0
            val count = when {
                itemsPerSec <= 3 -> baseCount
                itemsPerSec <= 10 -> baseCount * 2
                itemsPerSec <= 20 -> baseCount * 3
                else -> baseCount * 4
            }

            val scrollingDown = prevLast < 0 || last >= prevLast
            prevLast = last
            prevTimeNs = nowNs

            active.entries.removeAll { it.value.isDisposed }

            val start: Int
            val end: Int
            if (scrollingDown) {
                start = last + 1
                end = minOf(last + count, coversByIndex.lastIndex)
            } else {
                start = maxOf(0, first - count)
                end = first - 1
            }
            if (start > end) return@collect

            val wanted = (start..end).mapNotNull { i ->
                coversByIndex.getOrNull(i)?.takeIf { it.isNotBlank() }
            }.toSet()

            // 只取消离开预取窗口的请求；仍在窗口内的继续跑
            active.keys.filter { it !in wanted }.forEach { url ->
                active.remove(url)?.dispose()
            }

            for (i in start..end) {
                val url = coversByIndex.getOrNull(i)?.takeIf { it.isNotBlank() } ?: continue
                if (url in active) continue
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(size.first, size.second)
                    .build()
                active[url] = loader.enqueue(request)
            }
        }
    }
}
