package com.example.jmreader.ui.category

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.jmreader.data.api.JmApiClient
import com.example.jmreader.data.local.Book
import com.example.jmreader.ui.Routes
import com.example.jmreader.ui.components.ComicCard
import com.example.jmreader.ui.components.JmChip
import com.example.jmreader.ui.theme.JmSpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 分类 slug 只认这几个；其它值服务端会静默回退成「全部」（见 JmApiClient.categoriesFilter 注释）。 */
private val CATEGORIES = listOf(
    "doujin" to "同人志",
    "single" to "单本",
    "short" to "短篇",
    "hanman" to "韩漫",
    "meiman" to "美漫",
    "another" to "其他",
    "3D" to "3D",
)

/**
 * 分类页（v2.0.9）：把早已实现、却一直没接 UI 的 [JmApiClient.categoriesFilter] 接上。
 *
 * 布局：一行分类 chip + 结果网格（3 列）+ 底部「加载更多」。
 * 数据源是 `categories/filter`，与 `/search` 响应同构，因此复用 [ComicCard] 渲染。
 * 点卡片走与搜索页同一个详情路由 `detail/{albumId}?local=false`。
 */
@Composable
fun CategoryScreen(nav: NavController) {
    var selected by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<Book>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun loadMore(target: String, nextPage: Int, reset: Boolean) {
        if (loading) return
        loading = true
        failed = false
        scope.launch {
            // 接口不可用时返回 null（与 search 语义一致），这边如实显示「加载失败」而不是静默空列表
            val res = withContext(Dispatchers.IO) {
                runCatching { JmApiClient.categoriesFilter(category = target, page = nextPage) }.getOrNull()
            }
            if (res == null) {
                failed = true
                hasMore = false
            } else {
                val base = if (reset) emptyList() else items
                val seen = base.map { it.id }.toSet()
                items = base + res.filter { it.id !in seen }
                page = nextPage
                hasMore = res.isNotEmpty()
            }
            loading = false
        }
    }

    LaunchedEffect(selected) {
        val target = selected ?: return@LaunchedEffect
        items = emptyList()
        page = 1
        hasMore = true
        loading = false
        loadMore(target, 1, true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = JmSpace.pageLg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = JmSpace.pageEdge),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { nav.popBackStack() }) { Text("← 返回") }
            Text(
                text = "分类浏览",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = JmSpace.sm),
            )
        }

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = JmSpace.pageEdge),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(CATEGORIES.size) { i ->
                val (slug, label) = CATEGORIES[i]
                JmChip(label, selected = selected == slug) { selected = slug }
            }
        }

        when {
            selected == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("选一个分类开始浏览", style = MaterialTheme.typography.bodyMedium)
            }
            items.isEmpty() && loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            items.isEmpty() && failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("加载失败，换个分类或稍后再试", style = MaterialTheme.typography.bodyMedium)
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.padding(top = JmSpace.sm),
                contentPadding = PaddingValues(
                    start = JmSpace.pageEdge,
                    end = JmSpace.pageEdge,
                    bottom = 96.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(JmSpace.sm),
                verticalArrangement = Arrangement.spacedBy(JmSpace.md),
            ) {
                items(items, key = { it.id }) { book ->
                    ComicCard(
                        book = book,
                        onClick = { nav.navigate(Routes.detail(book.id)) },
                    )
                }
                if (hasMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = JmSpace.md),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (loading) CircularProgressIndicator()
                            else TextButton(onClick = { selected?.let { loadMore(it, page + 1, false) } }) {
                                Text("加载更多")
                            }
                        }
                    }
                }
            }
        }
    }
}
