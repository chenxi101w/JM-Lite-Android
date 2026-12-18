package com.example.jmreader.ui.discover

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.jmreader.ui.MainScaffold
import com.example.jmreader.ui.Routes
import com.example.jmreader.ui.search.SearchBody
import com.example.jmreader.ui.search.SearchViewModel
import com.example.jmreader.ui.theme.JmSpace
import com.example.jmreader.ui.topLevelRouteOf

/**
 * 「发现」页（v1.0.0 轻量版）：**只保留搜索**。
 * 删除：推荐流 / 订阅作者新作区块 / 搜索态-推荐态切换。进页即搜索框，回车搜索，
 * 结果网格点卡片进详情、可下载。返回键交给系统（无拦截）。
 *
 * 带参进来（详情页点作者/标签，历史遗留引用）时直接作为关键词搜索。
 */
@Composable
fun DiscoverScreen(
    nav: NavController,
    searchVm: SearchViewModel,
    initialQuery: String? = null,
    initialMode: String = "keyword"
) {
    MainScaffold(
        currentRoute = topLevelRouteOf(Routes.SEARCH),
        nav = nav,

    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            SearchBody(
                // 20261019 布局重构规范 §1.1①：页边距 16 → 20（JmSpace.pageLg，对齐参考）。
                // v2.0.8：bottom 12 → 0 —— MainScaffold 已经按 tabBarTotal 做了底部避让，
                // 这里再留 12dp 会在导航栏上方露出一条页面灰底（用户反馈「导航栏上面一小块灰色」）。
                // v2.0.9：pageLg(20dp) → pageEdge(12dp)。原来左右各一条 20dp 空白带太显眼，
                // 内容整体向两侧各扩 8dp（搜索栏 / 分类行 / 网格一起扩，保持左缘互相对齐）。
                // 底部导航胶囊不在此处，维持原样。
                padding = PaddingValues(
                    start = JmSpace.pageEdge, end = JmSpace.pageEdge, top = 0.dp, bottom = 0.dp
                ),
                nav = nav,
                vm = searchVm,
                // v1.2.2：不再按 mode 丢弃 query ——
                // 此前非 keyword 模式一律传 null，导致「详情页点作者 / 标签搜索」点了没反应。
                initialQuery = initialQuery,
                initialMode = initialMode
            )
        }
    }
}